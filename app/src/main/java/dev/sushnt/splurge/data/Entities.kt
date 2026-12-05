package dev.sushnt.splurge.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class Category(val label: String) {
    DINING("Dining"),
    GROCERIES("Groceries"),
    TRANSPORT("Transport"),
    SHOPPING("Shopping"),
    BILLS("Bills"),
    RENT("Rent"),
    ENTERTAINMENT("Fun"),
    HEALTH("Health"),
    TRAVEL("Travel"),
    INCOME("Income"),
    OTHER("Other");

    companion object {
        /** Categories you can spend money in (Income is only for money coming in). */
        val spending = entries.filter { it != INCOME }
    }
}

enum class TxnType { DEBIT, CREDIT }
/** NOTIFICATION: seen in a UPI app's notification (no bank SMS, or not yet). */
enum class TxnSource { MANUAL, SMS, NOTIFICATION }
enum class SettleDirection { THEY_PAID_ME, I_PAID_THEM }

enum class PayMethod(val label: String) {
    APP("Payment app"),
    BANK("Bank transfer"),
    CASH("Cash"),
}

/** All money is stored as whole paise in a Long. Never use Float or Double for money. */
@Serializable
@Entity(tableName = "transactions", indices = [Index("reference"), Index("timestamp")])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long,
    val merchant: String,
    val category: Category,
    val type: TxnType,
    val timestamp: Long,
    val source: TxnSource,
    val account: String? = null,
    val reference: String? = null,
    val rawSms: String? = null,
    val smsSender: String? = null,
    val note: String = "",
    /** null means you paid. Otherwise the id of the person who paid. */
    val paidByPersonId: Long? = null,
    val countInBudget: Boolean = true,
    val isTransfer: Boolean = false,
    /** True for transactions that arrived by SMS and have not been looked at yet. */
    val needsReview: Boolean = false,
    /** Package of the UPI app whose notification showed this payment, if any. */
    val notificationApp: String? = null,
)

@Serializable
@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Their UPI ID, for paying them back from the Settle up sheet. */
    val upiId: String? = null,
)

/**
 * One row per participant of a split transaction. personId null is you.
 * A transaction with no shares is not split: the payer carries the whole amount.
 */
@Serializable
@Entity(tableName = "shares", indices = [Index("transactionId"), Index("personId")])
data class ShareEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val personId: Long?,
    val amountPaise: Long,
)

@Serializable
@Entity(tableName = "settlements", indices = [Index("personId")])
data class SettlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val amountPaise: Long,
    val direction: SettleDirection,
    val method: PayMethod,
    val timestamp: Long,
    val note: String = "",
)

@Serializable
@Entity(tableName = "budget")
data class BudgetEntity(
    @PrimaryKey val id: Int = 1,
    val monthlyPaise: Long,
    val alertAt80: Boolean = true,
    val resetDay: Int = 1,
    /** Period key (yyyymm) we last sent the 80% alert for, so it fires once per period. */
    val lastAlertPeriod: Int = -1,
)

@Serializable
@Entity(tableName = "category_limits")
data class CategoryLimitEntity(
    /** Category.name, stored as text. */
    @PrimaryKey val category: String,
    val limitPaise: Long,
)

/** A bank-looking SMS the parser could not read. Shown on the Review message screen. */
@Serializable
@Entity(tableName = "pending_sms")
data class PendingSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val guessAmountPaise: Long? = null,
    val guessMerchant: String? = null,
    val dismissed: Boolean = false,
)

/** A format learned from a reviewed SMS. pattern uses the named groups amount and merchant. */
@Serializable
@Entity(tableName = "sms_templates", indices = [Index("sender")])
data class SmsTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val pattern: String,
    val type: TxnType,
    val category: Category,
)
