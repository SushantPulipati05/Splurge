package dev.sushnt.splurge.suggest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.sushnt.splurge.Prefs
import dev.sushnt.splurge.container
import dev.sushnt.splurge.security.AppLock
import dev.sushnt.splurge.sms.BackgroundAccess
import dev.sushnt.splurge.sms.UpiNotificationListener
import java.util.concurrent.TimeUnit

/**
 * Optional features Splurge can suggest. None of them are required: someone who'd rather add
 * every payment by hand can. Suggestions are just a nudge that the feature exists.
 */
enum class Suggestion(val id: String) {
    Sms("sms"),
    UpiNotifications("upi"),
    Background("background"),
    AppLock("lock");

    companion object {
        fun from(id: String?) = entries.firstOrNull { it.id == id }
    }
}

object Suggestions {
    private const val DAY = 24L * 60 * 60 * 1000

    /** "Later", or a suggestion that was shown and ignored: ask again in 3 days. */
    const val LATER_MS = 3 * DAY

    /** "No thanks": leave it alone for a month, then mention it once more. */
    const val NO_THANKS_MS = 30 * DAY

    /** Background notifications are at least this far apart, and only one at a time. */
    const val NOTIFY_GAP_MS = 3 * DAY

    private fun smsPermission(context: Context) = context.container.smsImporter.hasPermission()

    /** Features that aren't on right now, whatever the reason. */
    fun available(context: Context, prefs: Prefs): List<Suggestion> = buildList {
        val smsOn = prefs.smsEnabled && smsPermission(context)
        if (!smsOn) add(Suggestion.Sms)
        if (!UpiNotificationListener.isEnabled(context)) add(Suggestion.UpiNotifications)
        // Only matters when Splurge is reading SMS.
        if (smsOn && !BackgroundAccess.isAllowed(context)) add(Suggestion.Background)
        if (!prefs.appLock && AppLock.unavailableReason(context) == null) add(Suggestion.AppLock)
    }

    /** What to show right now: not on, not snoozed, and suggestions not switched off. */
    fun due(context: Context, prefs: Prefs, now: Long = System.currentTimeMillis()): List<Suggestion> {
        if (!prefs.suggestionsOn) return emptyList()
        return available(context, prefs).filter { prefs.suggestUntil(it.id) <= now }
    }

    fun later(prefs: Prefs, items: List<Suggestion>, now: Long = System.currentTimeMillis()) {
        items.forEach { prefs.setSuggestUntil(it.id, now + LATER_MS) }
    }

    fun noThanks(prefs: Prefs, item: Suggestion, now: Long = System.currentTimeMillis()) {
        prefs.setSuggestUntil(item.id, now + NO_THANKS_MS)
    }

    /** Makes a suggestion show straight away (e.g. after tapping its notification). */
    fun showNow(prefs: Prefs, item: Suggestion) = prefs.setSuggestUntil(item.id, 0L)

    /** Checks once a day; the 3-day gap is enforced in the worker. */
    fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "suggestions",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SuggestionWorker>(1, TimeUnit.DAYS).build(),
        )
    }
}

/** Posts at most one suggestion notification every few days, even if the app isn't opened. */
class SuggestionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = applicationContext.container
        val prefs = container.prefs
        val now = System.currentTimeMillis()
        if (!prefs.onboarded || !container.auth.isSignedIn) return Result.success()
        if (now - prefs.lastSuggestionAt < Suggestions.NOTIFY_GAP_MS) return Result.success()
        val next = Suggestions.due(applicationContext, prefs, now).firstOrNull() ?: return Result.success()
        container.notifier.suggestion(next)
        prefs.lastSuggestionAt = now
        // Ignoring the notification counts as "later": the next one can be a different feature.
        Suggestions.later(prefs, listOf(next), now)
        return Result.success()
    }
}

/** "No thanks" on a suggestion notification. */
class SuggestionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val item = Suggestion.from(intent.getStringExtra(EXTRA_ID)) ?: return
        Suggestions.noThanks(context.container.prefs, item)
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    companion object {
        const val EXTRA_ID = "suggestion"
        const val NOTIFICATION_ID = 4001
    }
}
