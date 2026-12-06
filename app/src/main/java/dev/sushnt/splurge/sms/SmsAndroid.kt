package dev.sushnt.splurge.sms

import android.Manifest
import dev.sushnt.splurge.suggest.SuggestionActionReceiver
import dev.sushnt.splurge.suggest.Suggestion
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.sushnt.splurge.MainActivity
import dev.sushnt.splurge.R
import dev.sushnt.splurge.container
import dev.sushnt.splurge.data.SplurgeRepository
import dev.sushnt.splurge.data.IngestResult
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.TransactionEntity
import dev.sushnt.splurge.data.TxnType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reads the SMS inbox once, the first time access is allowed. */
class SmsImporter(private val context: Context, private val repo: SplurgeRepository) {

    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    /** Returns how many transactions were added. [onProgress] gets 0f..1f. */
    suspend fun importRecent(days: Int = 90, onProgress: (Float) -> Unit = {}): Int =
        importSince(System.currentTimeMillis() - days * 24L * 60 * 60 * 1000, live = false, onProgress)

    /**
     * Picks up bank SMS that arrived while the phone wasn't letting Splurge run (battery savers,
     * Force stop, Stop in Android Studio). Runs each time the app opens; duplicates are skipped.
     */
    suspend fun catchUp(prefs: dev.sushnt.splurge.Prefs): Int {
        if (!prefs.onboarded || !prefs.smsEnabled || !hasPermission()) return 0
        val now = System.currentTimeMillis()
        val threeDays = 3 * 24L * 60 * 60 * 1000
        val since = (prefs.lastSmsCheck.takeIf { it > 0 } ?: (now - threeDays)).coerceAtLeast(now - threeDays) - 10 * 60 * 1000L
        val added = importSince(since, live = true)
        prefs.lastSmsCheck = now
        return added
    }

    private suspend fun importSince(since: Long, live: Boolean, onProgress: (Float) -> Unit = {}): Int = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext 0
        val rows = ArrayList<Triple<String, String, Long>>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} >= ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            val a = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val b = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val d = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (c.moveToNext()) {
                val sender = c.getString(a) ?: continue
                val body = c.getString(b) ?: continue
                rows += Triple(sender, body, c.getLong(d))
            }
        }
        var added = 0
        rows.forEachIndexed { i, (sender, body, date) ->
            if (repo.ingestSms(sender, body, date, live = live) is IngestResult.Inserted) added++
            if (i % 20 == 0) onProgress(i / rows.size.coerceAtLeast(1).toFloat())
        }
        onProgress(1f)
        added
    }
}

/** Catches bank SMS the moment they arrive. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val container = context.container
        if (!container.prefs.onboarded || !container.prefs.smsEnabled) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val bySender = messages.filterNotNull().groupBy { it.originatingAddress ?: "" }
        val result = goAsync()
        container.appScope.launch {
            try {
                for ((sender, parts) in bySender) {
                    if (sender.isBlank()) continue
                    val body = parts.joinToString("") { it.messageBody ?: "" }
                    val time = parts.first().timestampMillis
                    when (val r = container.repo.ingestSms(sender, body, time, live = true)) {
                        is IngestResult.Inserted -> if (r.transaction.type == TxnType.DEBIT) container.notifier.newTransaction(r.transaction)
                        is IngestResult.NeedsReview -> container.notifier.reviewNeeded(r.pendingId)
                        IngestResult.Skipped -> Unit
                    }
                }
            } finally {
                result.finish()
            }
        }
    }
}

class Notifier(private val context: Context) {

    fun createChannels() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_TXN, "New transactions", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_BUDGET, "Budget alerts", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SUGGEST, "Suggestions", NotificationManager.IMPORTANCE_LOW))
    }

    private fun canPost(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(extraKey: String?, id: Long, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (extraKey != null) putExtra(extraKey, id)
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    @SuppressLint("MissingPermission")
    private fun post(id: Int, builder: NotificationCompat.Builder) {
        if (!canPost()) return
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    private val prefs = dev.sushnt.splurge.Prefs(context)

    fun newTransaction(t: TransactionEntity) {
        if (!prefs.notifyNewTransactions) return
        post(
            (t.id % Int.MAX_VALUE).toInt(),
            NotificationCompat.Builder(context, CH_TXN)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("${Money.format(t.amountPaise)} at ${t.merchant}")
                .setContentText("Tap to check the category or split it")
                .setAutoCancel(true)
                .setContentIntent(open(EXTRA_TXN, t.id, (t.id % 100000).toInt())),
        )
    }

    /** A gentle nudge about an optional feature, with "Turn on" and "No thanks". */
    fun suggestion(item: Suggestion) {
        val (title, body) = when (item) {
            Suggestion.Sms -> "Let Splurge log payments for you" to
                "Turn on bank SMS reading and new payments show up by themselves. Rather add them yourself? That works too."
            Suggestion.UpiNotifications -> "Catch payments that get no SMS" to
                "Small UPI payments often skip the bank SMS. Let Splurge read your UPI app's notifications to catch them."
            Suggestion.Background -> "Get payments the moment they happen" to
                "Let Splurge run in the background so bank SMS are picked up straight away."
            Suggestion.AppLock -> "Lock Splurge with your fingerprint" to
                "Keep your spending private, one touch to open."
        }
        val turnOn = PendingIntent.getActivity(
            context, 4100 + item.ordinal,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_SUGGEST, item.id)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val noThanks = PendingIntent.getBroadcast(
            context, 4200 + item.ordinal,
            Intent(context, SuggestionActionReceiver::class.java).putExtra(SuggestionActionReceiver.EXTRA_ID, item.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        post(
            SuggestionActionReceiver.NOTIFICATION_ID,
            NotificationCompat.Builder(context, CH_SUGGEST)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(turnOn)
                .addAction(0, "Turn on", turnOn)
                .addAction(0, "No thanks", noThanks),
        )
    }

    fun reviewNeeded(pendingId: Long) {
        post(
            200000 + (pendingId % 100000).toInt(),
            NotificationCompat.Builder(context, CH_TXN)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("A bank message needs a look")
                .setContentText("We couldn't read it. Check our guess in a few seconds.")
                .setAutoCancel(true)
                .setContentIntent(open(EXTRA_PENDING, pendingId, 200000 + (pendingId % 100000).toInt())),
        )
    }

    fun budgetAlert(spentPaise: Long, budgetPaise: Long) {
        if (!prefs.notifyBudget) return
        val pct = (spentPaise * 100 / budgetPaise.coerceAtLeast(1)).toInt()
        post(
            900001,
            NotificationCompat.Builder(context, CH_BUDGET)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("You've used $pct% of your budget")
                .setContentText("${Money.format(spentPaise)} of ${Money.format(budgetPaise)} spent this month")
                .setAutoCancel(true)
                .setContentIntent(open(null, 0, 900001)),
        )
    }

    /** The UPI payment you made from Settle up has been confirmed by your bank. */
    fun paymentConfirmed(name: String, amountPaise: Long) {
        val first = name.substringBefore(' ')
        post(
            900100,
            NotificationCompat.Builder(context, CH_TXN)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Paid $first ${Money.format(amountPaise)}")
                .setContentText("Your bank confirmed it, so it's marked as settled.")
                .setAutoCancel(true)
                .setContentIntent(open(null, 0, 900100)),
        )
    }

    companion object {
        const val CH_TXN = "transactions"
        const val CH_BUDGET = "budget"
        const val EXTRA_TXN = "open_transaction"
        const val EXTRA_PENDING = "open_pending_sms"
        const val CH_SUGGEST = "suggestions"
        const val EXTRA_SUGGEST = "open_suggestion"
    }
}
