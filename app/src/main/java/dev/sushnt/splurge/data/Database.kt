package dev.sushnt.splurge.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface SplurgeDao {
    // Transactions
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getTransaction(id: Long): TransactionEntity?

    @Insert
    suspend fun insertTransaction(t: TransactionEntity): Long

    @Update
    suspend fun updateTransaction(t: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: Long)

    @Query("SELECT * FROM transactions WHERE reference = :ref LIMIT 1")
    suspend fun findByReference(ref: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE amountPaise = :amount AND type = :type AND timestamp BETWEEN :startMs AND :endMs LIMIT 1")
    suspend fun findSimilar(amount: Long, type: String, startMs: Long, endMs: Long): TransactionEntity?

    @Query("UPDATE transactions SET countInBudget = :counted WHERE account = :account AND type = 'DEBIT' AND isTransfer = 0")
    suspend fun setAccountCounted(account: String, counted: Boolean)

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun allTransactions(): List<TransactionEntity>

    /** A bank SMS for this payment that no app notification has been matched to yet. */
    @Query("SELECT * FROM transactions WHERE source = 'SMS' AND notificationApp IS NULL AND amountPaise = :amount AND type = :type AND timestamp BETWEEN :startMs AND :endMs ORDER BY ABS(timestamp - :atMs) LIMIT 1")
    suspend fun findSmsToMerge(amount: Long, type: String, startMs: Long, endMs: Long, atMs: Long): TransactionEntity?

    /** A payment seen only in an app notification, still waiting for its bank SMS. */
    @Query("SELECT * FROM transactions WHERE source = 'NOTIFICATION' AND rawSms IS NULL AND amountPaise = :amount AND type = :type AND timestamp BETWEEN :startMs AND :endMs ORDER BY ABS(timestamp - :atMs) LIMIT 1")
    suspend fun findNotificationToMerge(amount: Long, type: String, startMs: Long, endMs: Long, atMs: Long): TransactionEntity?

    /** The same app already reported this amount moments ago (apps re-post notifications). */
    @Query("SELECT * FROM transactions WHERE notificationApp = :pkg AND amountPaise = :amount AND type = :type AND timestamp BETWEEN :startMs AND :endMs LIMIT 1")
    suspend fun findFromApp(pkg: String, amount: Long, type: String, startMs: Long, endMs: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE timestamp >= :startMs AND timestamp < :endMs")
    suspend fun transactionsBetween(startMs: Long, endMs: Long): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun countTransactions(): Int

    // People
    @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE")
    fun observePeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people")
    suspend fun getPeople(): List<PersonEntity>

    @Insert
    suspend fun insertPerson(p: PersonEntity): Long

    @Query("UPDATE people SET upiId = :upiId WHERE id = :id")
    suspend fun setPersonUpi(id: Long, upiId: String?)

    @Query("SELECT * FROM people WHERE id = :id")
    suspend fun personById(id: Long): PersonEntity?

    // Shares
    @Query("SELECT * FROM shares")
    fun observeShares(): Flow<List<ShareEntity>>

    @Query("SELECT * FROM shares")
    suspend fun getAllShares(): List<ShareEntity>

    @Query("SELECT * FROM shares WHERE transactionId = :txnId")
    suspend fun sharesFor(txnId: Long): List<ShareEntity>

    @Query("DELETE FROM shares WHERE transactionId = :txnId")
    suspend fun deleteSharesFor(txnId: Long)

    @Insert
    suspend fun insertShares(shares: List<ShareEntity>)

    // Settlements
    @Query("SELECT * FROM settlements ORDER BY timestamp DESC")
    fun observeSettlements(): Flow<List<SettlementEntity>>

    @Insert
    suspend fun insertSettlement(s: SettlementEntity): Long

    // Budget
    @Query("SELECT * FROM budget WHERE id = 1")
    fun observeBudget(): Flow<BudgetEntity?>

    @Query("SELECT * FROM budget WHERE id = 1")
    suspend fun getBudget(): BudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(b: BudgetEntity)

    @Query("SELECT * FROM category_limits")
    fun observeLimits(): Flow<List<CategoryLimitEntity>>

    @Query("SELECT * FROM category_limits")
    suspend fun getLimits(): List<CategoryLimitEntity>

    @Query("DELETE FROM category_limits")
    suspend fun clearLimits()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLimits(limits: List<CategoryLimitEntity>)

    // Pending SMS
    @Query("SELECT * FROM pending_sms WHERE dismissed = 0 ORDER BY receivedAt DESC")
    fun observePending(): Flow<List<PendingSmsEntity>>

    @Query("SELECT * FROM pending_sms WHERE id = :id")
    suspend fun getPending(id: Long): PendingSmsEntity?

    @Query("SELECT COUNT(*) FROM pending_sms WHERE body = :body AND receivedAt = :at")
    suspend fun countPending(body: String, at: Long): Int

    @Insert
    suspend fun insertPending(p: PendingSmsEntity): Long

    @Query("UPDATE pending_sms SET dismissed = 1 WHERE id = :id")
    suspend fun dismissPending(id: Long)

    // Learned SMS formats
    @Query("SELECT * FROM sms_templates")
    suspend fun getTemplates(): List<SmsTemplateEntity>

    @Insert
    suspend fun insertTemplate(t: SmsTemplateEntity): Long

    // Cloud backup: read everything, and replace everything on restore
    @Query("SELECT * FROM settlements")
    suspend fun allSettlements(): List<SettlementEntity>

    @Query("SELECT COUNT(*) FROM people")
    suspend fun countPeople(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreTransactions(rows: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restorePeople(rows: List<PersonEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreShares(rows: List<ShareEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreSettlements(rows: List<SettlementEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreTemplates(rows: List<SmsTemplateEntity>)

    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM people") suspend fun clearPeople()
    @Query("DELETE FROM shares") suspend fun clearShares()
    @Query("DELETE FROM settlements") suspend fun clearSettlements()
    @Query("DELETE FROM budget") suspend fun clearBudget()
    @Query("DELETE FROM pending_sms") suspend fun clearPending()
    @Query("DELETE FROM sms_templates") suspend fun clearTemplates()
}

@Database(
    entities = [
        TransactionEntity::class,
        PersonEntity::class,
        ShareEntity::class,
        SettlementEntity::class,
        BudgetEntity::class,
        CategoryLimitEntity::class,
        PendingSmsEntity::class,
        SmsTemplateEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class SplurgeDatabase : RoomDatabase() {
    abstract fun dao(): SplurgeDao
}

/** Version 3 remembers each friend's UPI ID, for paying them back. Existing data is kept. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE people ADD COLUMN upiId TEXT")
    }
}

/** Version 2 remembers which UPI app's notification a payment came from. Existing data is kept. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN notificationApp TEXT")
    }
}
