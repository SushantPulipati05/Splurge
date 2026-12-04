package dev.sushnt.splurge.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A budget period, e.g. 1 Dec to 31 Dec, or 5 Dec to 4 Jan if it resets on the 5th. */
data class Period(val start: Long, val endExclusive: Long, val key: Int, val daysLeft: Int)

fun currentPeriod(resetDay: Int, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Period {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val day = resetDay.coerceIn(1, 28)
    val startDate: LocalDate = if (today.dayOfMonth >= day) today.withDayOfMonth(day)
    else today.minusMonths(1).withDayOfMonth(day)
    val endDate = startDate.plusMonths(1)
    val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = endDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val daysLeft = (endDate.toEpochDay() - today.toEpochDay()).toInt()
    return Period(start, end, startDate.year * 100 + startDate.monthValue, daysLeft)
}

/** One line in a person's history. delta > 0 means it increased what they owe you. */
data class LedgerEntry(
    val title: String,
    val subtitle: String,
    val timestamp: Long,
    val delta: Long,
    val transactionId: Long?,
    val category: Category?,
    val isSettlement: Boolean,
)

/** Everything in the database at one moment, plus the maths the screens need. */
data class Snapshot(
    val transactions: List<TransactionEntity>,
    val people: List<PersonEntity>,
    val shares: List<ShareEntity>,
    val settlements: List<SettlementEntity>,
    val budget: BudgetEntity?,
    val limits: Map<Category, Long>,
    val pending: List<PendingSmsEntity>,
) {
    val sharesByTxn: Map<Long, List<ShareEntity>> = shares.groupBy { it.transactionId }
    val peopleById: Map<Long, PersonEntity> = people.associateBy { it.id }
    val txnById: Map<Long, TransactionEntity> = transactions.associateBy { it.id }

    fun isSplit(t: TransactionEntity) = !sharesByTxn[t.id].isNullOrEmpty()

    /** How much of this transaction is yours to bear. */
    fun myShare(t: TransactionEntity): Long {
        val s = sharesByTxn[t.id]
        if (s.isNullOrEmpty()) return if (t.paidByPersonId == null) t.amountPaise else 0L
        return s.filter { it.personId == null }.sumOf { it.amountPaise }
    }

    fun countsAsSpending(t: TransactionEntity) =
        t.type == TxnType.DEBIT && t.countInBudget && !t.isTransfer

    /** Positive: they owe you. Negative: you owe them. */
    val balances: Map<Long, Long> by lazy {
        val bal = HashMap<Long, Long>()
        for (t in transactions) {
            if (t.type != TxnType.DEBIT) continue
            val s = sharesByTxn[t.id] ?: continue
            val payer = t.paidByPersonId
            if (payer == null) {
                s.forEach { sh -> sh.personId?.let { bal[it] = (bal[it] ?: 0L) + sh.amountPaise } }
            } else {
                val mine = s.filter { it.personId == null }.sumOf { it.amountPaise }
                bal[payer] = (bal[payer] ?: 0L) - mine
            }
        }
        for (st in settlements) {
            val d = if (st.direction == SettleDirection.THEY_PAID_ME) -st.amountPaise else st.amountPaise
            bal[st.personId] = (bal[st.personId] ?: 0L) + d
        }
        bal
    }

    fun balanceOf(personId: Long) = balances[personId] ?: 0L
    val owedToYou: Long get() = balances.values.filter { it > 0 }.sum()
    val youOwe: Long get() = -balances.values.filter { it < 0 }.sum()
    val owedCount: Int get() = balances.values.count { it > 0 }
    val oweCount: Int get() = balances.values.count { it < 0 }

    val period: Period by lazy { currentPeriod(budget?.resetDay ?: 1) }

    fun inPeriod(t: TransactionEntity) = t.timestamp >= period.start && t.timestamp < period.endExclusive

    val spentThisPeriod: Long by lazy {
        transactions.filter { countsAsSpending(it) && inPeriod(it) }.sumOf { myShare(it) }
    }

    val spentByCategory: Map<Category, Long> by lazy {
        transactions.filter { countsAsSpending(it) && inPeriod(it) }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { myShare(it) } }
    }

    /** The category that is furthest over its limit, if any. */
    val worstOverLimit: Pair<Category, Long>? by lazy {
        limits.mapNotNull { (cat, limit) ->
            val over = (spentByCategory[cat] ?: 0L) - limit
            if (limit > 0 && over > 0) cat to over else null
        }.maxByOrNull { it.second }
    }

    val needsReview: List<TransactionEntity> get() = transactions.filter { it.needsReview }

    /** A person's history, newest first. */
    fun historyFor(personId: Long): List<LedgerEntry> {
        val out = ArrayList<LedgerEntry>()
        for (t in transactions) {
            if (t.type != TxnType.DEBIT) continue
            val s = sharesByTxn[t.id] ?: continue
            if (t.paidByPersonId == null) {
                val theirs = s.filter { it.personId == personId }.sumOf { it.amountPaise }
                if (theirs > 0) out += LedgerEntry(t.merchant, "you paid ${Money.format(t.amountPaise)}", t.timestamp, theirs, t.id, t.category, false)
            } else if (t.paidByPersonId == personId) {
                val mine = s.filter { it.personId == null }.sumOf { it.amountPaise }
                if (mine > 0) out += LedgerEntry(t.merchant, "they paid ${Money.format(t.amountPaise)}", t.timestamp, -mine, t.id, t.category, false)
            }
        }
        for (st in settlements.filter { it.personId == personId }) {
            val theyPaid = st.direction == SettleDirection.THEY_PAID_ME
            out += LedgerEntry(
                title = if (theyPaid) "Paid you back" else "You paid them",
                subtitle = st.method.label + if (st.note.isNotBlank()) " · ${st.note}" else "",
                timestamp = st.timestamp,
                delta = if (theyPaid) -st.amountPaise else st.amountPaise,
                transactionId = null,
                category = null,
                isSettlement = true,
            )
        }
        return out.sortedByDescending { it.timestamp }
    }

    /** The most recent shared expense with this person, for the subtitle on the IOUs list. */
    fun lastSharedWith(personId: Long): TransactionEntity? = transactions.firstOrNull { t ->
        val s = sharesByTxn[t.id] ?: return@firstOrNull false
        s.any { it.personId == personId } || t.paidByPersonId == personId
    }

    companion object {
        val Empty = Snapshot(emptyList(), emptyList(), emptyList(), emptyList(), null, emptyMap(), emptyList())
    }
}

/** Splits [total] across [count] people. Leftover paise go to the first [count]-1 people (your friends), not you. */
fun splitEqually(total: Long, participants: List<Long?>): Map<Long?, Long> {
    if (participants.isEmpty()) return emptyMap()
    val n = participants.size
    val base = total / n
    var rem = total - base * n
    // Hand the leftover paise to friends first, so your own share is never rounded up.
    val ordered = participants.sortedBy { if (it == null) 1 else 0 }
    val out = LinkedHashMap<Long?, Long>()
    for (p in ordered) {
        val extra = if (rem > 0) 1L else 0L
        rem -= extra
        out[p] = base + extra
    }
    return participants.associateWith { out[it] ?: 0L }
}

fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts.last().take(1)).uppercase()
    }
}
