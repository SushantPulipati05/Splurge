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
    val repo = SplurgeRepository(db, notifier)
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
}
