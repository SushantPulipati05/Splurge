package dev.sushnt.splurge.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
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
    version = 1,
    exportSchema = true,
)
abstract class SplurgeDatabase : RoomDatabase() {
    abstract fun dao(): SplurgeDao
}
