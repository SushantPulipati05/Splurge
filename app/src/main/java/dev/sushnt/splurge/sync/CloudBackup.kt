package dev.sushnt.splurge.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.room.withTransaction
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import dev.sushnt.splurge.Prefs
import dev.sushnt.splurge.auth.AuthRepository
import dev.sushnt.splurge.data.BudgetEntity
import dev.sushnt.splurge.data.CategoryLimitEntity
import dev.sushnt.splurge.data.PersonEntity
import dev.sushnt.splurge.data.SettlementEntity
import dev.sushnt.splurge.data.ShareEntity
import dev.sushnt.splurge.data.SmsTemplateEntity
import dev.sushnt.splurge.data.SplurgeDatabase
import dev.sushnt.splurge.data.TransactionEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Backs up everything to the signed-in account in Firestore, and brings it back on a new install.
 *
 * Layout, one set per account (security rules keep each account to its own):
 *   users/{uid}/backup/meta        when, how much, how many chunks
 *   users/{uid}/backupChunks/{n}   the data as JSON, split into pieces under Firestore's 1 MB limit
 *
 * The phone's own database stays the one the app reads from; this is a copy that follows you.
 * Nothing is uploaded until this phone has been checked against the account's backup
 * ([Prefs.backupOwner]), so a fresh install can never overwrite a good backup with nothing.
 */
class CloudBackup(
    context: Context,
    private val db: SplurgeDatabase,
    private val prefs: Prefs,
    private val auth: AuthRepository,
) {
    private val app = context.applicationContext
    private val dao = db.dao()
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance().apply {
            // No offline write queue: uploads either reach the server or are retried later by us,
            // so a long time offline can't pile up stale copies on the phone.
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()
        }
    }

    sealed interface Status {
        /** This phone isn't backing up yet (not signed in, or not checked against the account). */
        data object Off : Status
        data object Uploading : Status
        data class Saved(val at: Long) : Status
        /** A change is waiting for internet. */
        data object Waiting : Status
        data class Failed(val message: String) : Status
    }

    private val _status = MutableStateFlow(initialStatus())
    val status: StateFlow<Status> = _status

    private fun initialStatus(): Status = when {
        !isOwner() -> Status.Off
        prefs.backupDirty -> Status.Waiting
        prefs.lastBackupAt > 0 -> Status.Saved(prefs.lastBackupAt)
        else -> Status.Waiting
    }

    /** True when this phone's data belongs to the signed-in account and may be uploaded. */
    fun isOwner(): Boolean {
        val uid = auth.user?.uid ?: return false
        return prefs.backupOwner == uid
    }

    fun refreshStatus() { _status.value = initialStatus() }

    // ------------------------------------------------------------------ Upload

    /** Called after every data change (debounced). Uploads now if it can, otherwise remembers to. */
    suspend fun onDataChanged() {
        if (!isOwner()) return
        prefs.backupDirty = true
        upload()
    }

    /** Called when the app comes to the front: send anything that couldn't go earlier. */
    suspend fun uploadIfPending() {
        if (isOwner() && prefs.backupDirty) upload()
    }

    /** Uploads the whole backup. Returns true when it reached the server. */
    suspend fun upload(): Boolean = lock.withLock {
        val uid = auth.user?.uid
        if (uid == null || prefs.backupOwner != uid) { _status.value = Status.Off; return false }
        if (!online()) { _status.value = Status.Waiting; return false }
        _status.value = Status.Uploading
        try {
            val data = readLocal()
            val text = json.encodeToString(BackupData.serializer(), data)
            val parts = text.chunked(CHUNK_CHARS)
            val previous = prefs.backupChunks
            val now = System.currentTimeMillis()

            val batch = firestore.batch()
            parts.forEachIndexed { i, part -> batch.set(chunk(uid, i), mapOf("d" to part)) }
            for (i in parts.size until previous) batch.delete(chunk(uid, i))
            batch.set(
                meta(uid),
                mapOf(
                    "v" to FORMAT,
                    "updatedAt" to now,
                    "chunks" to parts.size,
                    "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
                    "transactions" to data.transactions.size,
                    "people" to data.people.size,
                    "splits" to data.shares.map { it.transactionId }.distinct().size + data.settlements.size,
                    "budgets" to (if (data.budget != null) 1 else 0) + data.limits.size,
                ),
            )
            withTimeout(30_000) { batch.commit().await() }

            prefs.backupChunks = parts.size
            prefs.lastBackupAt = now
            prefs.backupDirty = false
            _status.value = Status.Saved(now)
            true
        } catch (e: Exception) {
            _status.value = Status.Failed(friendly(e))
            false
        }
    }

    // ------------------------------------------------------------------ Check and restore

    /** What's in the account's backup, read from the server. Null if there isn't one. */
    suspend fun fetchInfo(): BackupInfo? {
        val uid = auth.user?.uid ?: error("Not signed in")
        val doc = withTimeout(20_000) { meta(uid).get(Source.SERVER).await() }
        if (!doc.exists()) return null
        return BackupInfo(
            updatedAt = doc.getLong("updatedAt") ?: 0L,
            chunks = (doc.getLong("chunks") ?: 0L).toInt(),
            device = doc.getString("device").orEmpty(),
            transactions = (doc.getLong("transactions") ?: 0L).toInt(),
            people = (doc.getLong("people") ?: 0L).toInt(),
            splits = (doc.getLong("splits") ?: 0L).toInt(),
            budgets = (doc.getLong("budgets") ?: 0L).toInt(),
        )
    }

    /** Counts of what's on this phone right now, for the "which one do you keep" choice. */
    suspend fun localCounts(): Pair<Int, Int> = dao.countTransactions() to dao.countPeople()

    suspend fun localHasData(): Boolean = dao.countTransactions() > 0 || dao.countPeople() > 0

    /**
     * This phone's data is the one to keep for the signed-in account (no backup yet, or the user chose it).
     * Call [upload] afterwards (in the background) to send it.
     */
    fun adoptLocal(existing: BackupInfo?) {
        val uid = auth.user?.uid ?: return
        prefs.backupOwner = uid
        prefs.backupChunks = existing?.chunks ?: 0
        prefs.backupDirty = true
        refreshStatus()
    }

    /** Replaces everything on this phone with the account's backup. [onProgress] goes 0..1. */
    suspend fun restore(info: BackupInfo, onProgress: (Float) -> Unit) {
        val uid = auth.user?.uid ?: error("Not signed in")
        val text = StringBuilder()
        for (i in 0 until info.chunks) {
            val doc = withTimeout(30_000) { chunk(uid, i).get(Source.SERVER).await() }
            text.append(doc.getString("d") ?: error("Part of your backup is missing"))
            onProgress((i + 1f) / (info.chunks + 1))
        }
        val data = json.decodeFromString(BackupData.serializer(), text.toString())

        db.withTransaction {
            dao.clearShares(); dao.clearSettlements(); dao.clearTransactions(); dao.clearPeople()
            dao.clearBudget(); dao.clearLimits(); dao.clearPending(); dao.clearTemplates()
            dao.restorePeople(data.people)
            dao.restoreTransactions(data.transactions)
            dao.restoreShares(data.shares)
            dao.restoreSettlements(data.settlements)
            data.budget?.let { dao.upsertBudget(it) }
            if (data.limits.isNotEmpty()) dao.insertLimits(data.limits)
            dao.restoreTemplates(data.templates)
        }
        data.settings.applyTo(prefs)
        // Bank SMS from before the backup are already in it; only look for newer ones.
        prefs.lastSmsCheck = info.updatedAt

        prefs.backupOwner = uid
        prefs.backupChunks = info.chunks
        prefs.lastBackupAt = info.updatedAt
        prefs.backupDirty = false
        refreshStatus()
        onProgress(1f)
    }

    // ------------------------------------------------------------------ Helpers

    private suspend fun readLocal() = BackupData(
        transactions = dao.allTransactions(),
        people = dao.getPeople(),
        shares = dao.getAllShares(),
        settlements = dao.allSettlements(),
        budget = dao.getBudget(),
        limits = dao.getLimits(),
        templates = dao.getTemplates(),
        settings = BackupSettings.from(prefs),
    )

    private fun meta(uid: String) = firestore.collection("users").document(uid).collection("backup").document("meta")
    private fun chunk(uid: String, n: Int) = firestore.collection("users").document(uid).collection("backupChunks").document(n.toString())

    private fun online(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        private const val FORMAT = 1
        /** Characters per chunk. Even if every character took 3 bytes this stays under 1 MB. */
        private const val CHUNK_CHARS = 300_000

        fun friendly(e: Exception): String {
            val m = e.message.orEmpty()
            return when {
                e is kotlinx.coroutines.TimeoutCancellationException -> "Couldn't reach the server. Check your internet."
                "PERMISSION_DENIED" in m || "permission" in m.lowercase() -> "Backup isn't set up in Firebase yet (security rules)."
                "NOT_FOUND" in m && "database" in m.lowercase() -> "The Firestore database hasn't been created yet."
                "UNAVAILABLE" in m || "offline" in m.lowercase() -> "You're offline. It'll back up when you're connected."
                else -> "Backup failed. It'll try again on your next change."
            }
        }
    }
}

/** What the account's backup holds, without downloading it. */
data class BackupInfo(
    val updatedAt: Long,
    val chunks: Int,
    val device: String,
    val transactions: Int,
    val people: Int,
    val splits: Int,
    val budgets: Int,
)

@Serializable
data class BackupData(
    val transactions: List<TransactionEntity> = emptyList(),
    val people: List<PersonEntity> = emptyList(),
    val shares: List<ShareEntity> = emptyList(),
    val settlements: List<SettlementEntity> = emptyList(),
    val budget: BudgetEntity? = null,
    val limits: List<CategoryLimitEntity> = emptyList(),
    val templates: List<SmsTemplateEntity> = emptyList(),
    val settings: BackupSettings = BackupSettings(),
)

/**
 * Settings that follow you to a new phone. Things tied to this phone (app lock, onboarding,
 * permissions, the SMS checkpoint) are left out on purpose.
 */
@Serializable
data class BackupSettings(
    val upiId: String = "",
    val defaultSplit: String = "EQUAL",
    val excludedAccounts: Set<String> = emptySet(),
    val hideAmounts: Boolean = false,
    val notifyNewTransactions: Boolean = true,
    val notifyBudget: Boolean = true,
    val smsEnabled: Boolean = true,
    val tourSeen: Boolean = false,
) {
    fun applyTo(p: Prefs) {
        p.upiId = upiId
        p.defaultSplit = defaultSplit
        p.excludedAccounts = excludedAccounts
        p.hideAmounts = hideAmounts
        p.notifyNewTransactions = notifyNewTransactions
        p.notifyBudget = notifyBudget
        p.smsEnabled = smsEnabled
        p.tourSeen = tourSeen
    }

    companion object {
        fun from(p: Prefs) = BackupSettings(
            upiId = p.upiId,
            defaultSplit = p.defaultSplit,
            excludedAccounts = p.excludedAccounts,
            hideAmounts = p.hideAmounts,
            notifyNewTransactions = p.notifyNewTransactions,
            notifyBudget = p.notifyBudget,
            smsEnabled = p.smsEnabled,
            tourSeen = p.tourSeen,
        )
    }
}
