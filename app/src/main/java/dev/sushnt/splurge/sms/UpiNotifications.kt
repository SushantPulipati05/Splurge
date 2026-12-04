package dev.sushnt.splurge.sms

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import dev.sushnt.splurge.container
import dev.sushnt.splurge.data.IngestResult
import dev.sushnt.splurge.data.TxnType
import kotlinx.coroutines.launch

/** Android calls this for every notification once the user allows notification access. */
class UpiNotificationListener : NotificationListenerService() {
    private val seen = LinkedHashSet<String>()

    /** When access is first switched on, pick up payment notifications still in the shade. */
    override fun onListenerConnected() {
        runCatching { activeNotifications }.getOrNull()?.forEach { handle(it, live = false) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn, live = true)

    private fun handle(sbn: StatusBarNotification, live: Boolean) {
        val app = UpiNotificationParser.appName(sbn.packageName) ?: return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        // Apps often re-post the same notification; handle each one once.
        val key = "${sbn.packageName}|${sbn.postTime}|$title|$text"
        synchronized(seen) {
            if (!seen.add(key)) return
            if (seen.size > 300) seen.remove(seen.first())
        }

        val c = applicationContext.container
        if (!c.prefs.onboarded) return
        c.appScope.launch {
            val r = c.repo.ingestNotification(sbn.packageName, app, title, text, sbn.postTime)
            if (live && r is IngestResult.Inserted && r.transaction.type == TxnType.DEBIT) c.notifier.newTransaction(r.transaction)
        }
    }

    companion object {
        fun isEnabled(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        /** Opens the system screen where the user switches notification access on for Splurge. */
        fun openSettings(context: Context) {
            val component = ComponentName(context, UpiNotificationListener::class.java).flattenToString()
            val detail = if (Build.VERSION.SDK_INT >= 30) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
            } else null
            val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            for (intent in listOfNotNull(detail, list)) {
                val ok = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
                if (ok) return
            }
        }
    }
}
