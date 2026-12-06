package dev.sushnt.splurge

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import dev.sushnt.splurge.sync.CloudBackup
import dev.sushnt.splurge.suggest.Suggestions
import kotlinx.coroutines.FlowPreview
import dev.sushnt.splurge.widget.SplurgeWidgets
import android.app.Application
import android.content.Context
import androidx.room.Room
import dev.sushnt.splurge.auth.AuthRepository
import dev.sushnt.splurge.data.MIGRATION_1_2
import dev.sushnt.splurge.data.MIGRATION_2_3
import dev.sushnt.splurge.data.SplurgeDatabase
import dev.sushnt.splurge.data.SplurgeRepository
import dev.sushnt.splurge.sms.Notifier
import dev.sushnt.splurge.sms.SmsImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@OptIn(FlowPreview::class)
class SplurgeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Now and then, suggest optional features that are off (once every few days at most).
        Suggestions.schedule(this)
        container = AppContainer(this)
        container.notifier.createChannels()
        // Keep the home-screen widgets in step with the data, a moment after each change.
        container.appScope.launch {
            container.repo.snapshot.debounce(1500).collect { SplurgeWidgets.updateAll(this@SplurgeApp) }
        }
        // Cloud backup: a few seconds after the data settles, send a copy to your account.
        // drop(1) skips the first value, which is just the data loading when the app opens.
        container.appScope.launch {
            container.repo.snapshot.distinctUntilChanged().drop(1).debounce(4000).collect { container.backup.onDataChanged() }
        }
    }
}

/** Hand-rolled dependency container: one place that builds everything the app needs. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs = Prefs(context)
    val notifier = Notifier(context)
    private val db = Room.databaseBuilder(context, SplurgeDatabase::class.java, "splurge.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
        .build()
    val repo = SplurgeRepository(db, notifier, prefs) { account -> account == null || account !in prefs.excludedAccounts }
    val smsImporter = SmsImporter(context, repo)
    val auth = AuthRepository(context.applicationContext)
    val backup = CloudBackup(context, db, prefs, auth)
}

val Context.container: AppContainer get() = (applicationContext as SplurgeApp).container

/** [settled]: the UPI app already reported success, so only the bank's copy of the payment is still to come. */
data class PendingPay(val personId: Long, val amountPaise: Long, val startedAt: Long, val settled: Boolean)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("splurge", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(value) = sp.edit().putBoolean("onboarded", value).apply()

    var smsImported: Boolean
        get() = sp.getBoolean("sms_imported", false)
        set(value) = sp.edit().putBoolean("sms_imported", value).apply()

    /**
     * A UPI payment to a friend that was started from Settle up and is waiting for the bank's
     * confirmation (SMS or UPI app notification). Stored so it survives the app being closed.
     */
    var pendingPay: PendingPay?
        get() = sp.getString("pending_pay", null)?.split('|')?.takeIf { it.size == 4 }?.let {
            PendingPay(it[0].toLong(), it[1].toLong(), it[2].toLong(), it[3] == "1")
        }
        set(value) = sp.edit().putString("pending_pay", value?.let { "${it.personId}|${it.amountPaise}|${it.startedAt}|${if (it.settled) 1 else 0}" }).apply()

    /** When the inbox was last checked for bank SMS the app may have missed. */
    var lastSmsCheck: Long
        get() = sp.getLong("last_sms_check", 0L)
        set(value) = sp.edit().putLong("last_sms_check", value).apply()

    /** The first-run tour has been shown (or skipped). */
    var tourSeen: Boolean
        get() = sp.getBoolean("tour_seen", false)
        set(value) = sp.edit().putBoolean("tour_seen", value).apply()

    /** Read bank SMS as they arrive. */
    var smsEnabled: Boolean
        get() = sp.getBoolean("sms_enabled", true)
        set(value) = sp.edit().putBoolean("sms_enabled", value).apply()

    var notifyNewTransactions: Boolean
        get() = sp.getBoolean("notify_new_txn", true)
        set(value) = sp.edit().putBoolean("notify_new_txn", value).apply()

    var notifyBudget: Boolean
        get() = sp.getBoolean("notify_budget", true)
        set(value) = sp.edit().putBoolean("notify_budget", value).apply()

    /** Show ₹ •••• on Home until tapped. */
    var hideAmounts: Boolean
        get() = sp.getBoolean("hide_amounts", false)
        set(value) = sp.edit().putBoolean("hide_amounts", value).apply()

    // ---- Suggestions (optional features)
    /** Suggest optional features (SMS reading, UPI notifications, app lock…) now and then. */
    var suggestionsOn: Boolean
        get() = sp.getBoolean("suggestions_on", true)
        set(value) = sp.edit().putBoolean("suggestions_on", value).apply()

    /** When the last suggestion notification went out. */
    var lastSuggestionAt: Long
        get() = sp.getLong("last_suggestion_at", 0L)
        set(value) = sp.edit().putLong("last_suggestion_at", value).apply()

    /** A suggestion stays quiet until this time ("Later" or "No thanks"). */
    fun suggestUntil(id: String): Long = sp.getLong("suggest_until_$id", 0L)
    fun setSuggestUntil(id: String, at: Long) = sp.edit().putLong("suggest_until_$id", at).apply()

    // ---- Cloud backup
    /** The account this phone's data belongs to. Uploads only happen while it matches the signed-in account. */
    var backupOwner: String?
        get() = sp.getString("backup_owner", null)
        set(value) = sp.edit().putString("backup_owner", value).apply()

    /** How many chunks the last upload used, so leftovers can be removed when the data shrinks. */
    var backupChunks: Int
        get() = sp.getInt("backup_chunks", 0)
        set(value) = sp.edit().putInt("backup_chunks", value).apply()

    var lastBackupAt: Long
        get() = sp.getLong("last_backup_at", 0L)
        set(value) = sp.edit().putLong("last_backup_at", value).apply()

    /** A change hasn't reached the backup yet (e.g. made while offline). */
    var backupDirty: Boolean
        get() = sp.getBoolean("backup_dirty", false)
        set(value) = sp.edit().putBoolean("backup_dirty", value).apply()

    /** Ask for fingerprint or screen lock to open Splurge. */
    var appLock: Boolean
        get() = sp.getBoolean("app_lock", false)
        set(value) = sp.edit().putBoolean("app_lock", value).apply()

    /** Your UPI ID, added to reminders as a pay link. */
    var upiId: String
        get() = sp.getString("upi_id", "") ?: ""
        set(value) = sp.edit().putString("upi_id", value.trim()).apply()

    /** EQUAL, EXACT or PERCENT: how new splits start. */
    var defaultSplit: String
        get() = sp.getString("default_split", "EQUAL") ?: "EQUAL"
        set(value) = sp.edit().putString("default_split", value).apply()

    /** Accounts (like "••4821") whose spending is kept out of the budget. */
    var excludedAccounts: Set<String>
        get() = sp.getStringSet("excluded_accounts", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("excluded_accounts", value).apply()
}
