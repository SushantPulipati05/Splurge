package dev.sushnt.splurge

import kotlinx.coroutines.launch
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import dev.sushnt.splurge.security.AppLock
import dev.sushnt.splurge.ui.screens.LockScreen
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.sushnt.splurge.sms.Notifier
import dev.sushnt.splurge.ui.AuthViewModel
import dev.sushnt.splurge.ui.SplurgeNavHost
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.OpenRequest
import dev.sushnt.splurge.suggest.Suggestions
import dev.sushnt.splurge.suggest.Suggestion
import dev.sushnt.splurge.ui.theme.SplurgeTheme

class MainActivity : FragmentActivity() {

    // App lock: locked on a fresh open, and again after more than AppLock.GRACE_MS away.
    // Kept in the view model so screens can tell the lock is up (e.g. to wait before asking for permissions).
    private var locked: Boolean
        get() = !vm.unlocked
        set(value) { vm.unlocked = !value }
    private var lockMessage by mutableStateOf<String?>(null)
    private var promptOpen = false
    private var leftAt = 0L

    private val vm: MainViewModel by viewModels {
        viewModelFactory { initializer { MainViewModel(container) } }
    }
    private val authVm: AuthViewModel by viewModels {
        viewModelFactory { initializer { AuthViewModel(container.auth) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the status and gesture bars; screens add their own padding.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        handle(intent)
        // Rotating the phone recreates the activity: don't lock again for that.
        locked = container.prefs.appLock && savedInstanceState?.getBoolean(KEY_UNLOCKED) != true
        setContent {
            SplurgeTheme {
                Box(Modifier.fillMaxSize()) {
                    SplurgeNavHost(vm, authVm)
                    AnimatedVisibility(locked, enter = fadeIn(), exit = fadeOut()) {
                        LockScreen(lockMessage, onUnlock = ::askToUnlock)
                    }
                }
            }
        }
    }

    private fun askToUnlock() {
        if (!locked || promptOpen) return
        // Fingerprint or screen lock removed since the lock was turned on: don't trap the user.
        if (AppLock.unavailableReason(this) != null) {
            container.prefs.appLock = false
            locked = false
            return
        }
        promptOpen = true
        lockMessage = null
        AppLock.prompt(
            this, title = "Unlock Splurge", subtitle = "Use your fingerprint",
            onSuccess = { promptOpen = false; locked = false },
            onError = { msg -> promptOpen = false; lockMessage = msg },
        )
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) leftAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        val away = leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > AppLock.GRACE_MS
        if (container.prefs.appLock && away && !locked) {
            locked = true
            lockMessage = null
        }
        leftAt = 0L
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Only carry "unlocked" across a rotation. Android also saves this state when it closes
        // the app in the background to free memory, and restoring "unlocked" then would skip the lock.
        outState.putBoolean(KEY_UNLOCKED, !locked && isChangingConfigurations)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** Opens whatever a notification pointed at. */
    private fun handle(intent: Intent?) {
        intent ?: return
        val txn = intent.getLongExtra(Notifier.EXTRA_TXN, -1L)
        val pending = intent.getLongExtra(Notifier.EXTRA_PENDING, -1L)
        when {
            txn > 0 -> vm.openRequest = OpenRequest.Transaction(txn)
            pending > 0 -> vm.openRequest = OpenRequest.PendingSms(pending)
        }
        // Widget taps: splurge://add or splurge://split/<id>
        intent.data?.takeIf { it.scheme == "splurge" }?.let { uri ->
            when (uri.host) {
                "add" -> vm.openRequest = OpenRequest.AddExpense
                "split" -> uri.lastPathSegment?.toLongOrNull()?.let { vm.openRequest = OpenRequest.Split(it) }
            }
            intent.data = null
        }
        // "Turn on" on a suggestion notification: show it on Home and start turning it on.
        Suggestion.from(intent.getStringExtra(Notifier.EXTRA_SUGGEST))?.let { item ->
            Suggestions.showNow(container.prefs, item)
            vm.pendingSuggestion = item.id
        }
        intent.removeExtra(Notifier.EXTRA_TXN)
        intent.removeExtra(Notifier.EXTRA_PENDING)
        intent.removeExtra(Notifier.EXTRA_SUGGEST)
    }

    /** Every time Splurge comes to the front, pick up any bank SMS it missed while it couldn't run. */
    override fun onResume() {
        super.onResume()
        container.appScope.launch { container.smsImporter.catchUp(container.prefs) }
        container.appScope.launch { container.backup.uploadIfPending() }
    }

    private companion object {
        const val KEY_UNLOCKED = "unlocked"
    }
}
