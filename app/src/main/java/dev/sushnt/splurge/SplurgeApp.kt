package dev.sushnt.splurge

import android.app.Application
import android.content.Context
import androidx.room.Room
import dev.sushnt.splurge.auth.AuthRepository
import dev.sushnt.splurge.data.MIGRATION_1_2
import dev.sushnt.splurge.data.SplurgeDatabase
import dev.sushnt.splurge.data.SplurgeRepository
import dev.sushnt.splurge.sms.Notifier
import dev.sushnt.splurge.sms.SmsImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class SplurgeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.createChannels()
    }
}

/** Hand-rolled dependency container: one place that builds everything the app needs. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs = Prefs(context)
    val notifier = Notifier(context)
    private val db = Room.databaseBuilder(context, SplurgeDatabase::class.java, "splurge.db")
        .addMigrations(MIGRATION_1_2)
        .build()
    val repo = SplurgeRepository(db, notifier) { account -> account == null || account !in prefs.excludedAccounts }
    val smsImporter = SmsImporter(context, repo)
    val auth = AuthRepository(context.applicationContext)
}

val Context.container: AppContainer get() = (applicationContext as SplurgeApp).container

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("splurge", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(value) = sp.edit().putBoolean("onboarded", value).apply()

    var smsImported: Boolean
        get() = sp.getBoolean("sms_imported", false)
        set(value) = sp.edit().putBoolean("sms_imported", value).apply()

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
