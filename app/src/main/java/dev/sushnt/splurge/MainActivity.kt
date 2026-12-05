package dev.sushnt.splurge

import kotlinx.coroutines.launch
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import dev.sushnt.splurge.ui.theme.SplurgeTheme

class MainActivity : ComponentActivity() {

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
        setContent {
            SplurgeTheme {
                SplurgeNavHost(vm, authVm)
            }
        }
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
        intent.removeExtra(Notifier.EXTRA_TXN)
        intent.removeExtra(Notifier.EXTRA_PENDING)
    }

    /** Every time Splurge comes to the front, pick up any bank SMS it missed while it couldn't run. */
    override fun onResume() {
        super.onResume()
        container.appScope.launch { container.smsImporter.catchUp(container.prefs) }
    }
}
