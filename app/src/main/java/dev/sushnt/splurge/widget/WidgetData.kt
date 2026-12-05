package dev.sushnt.splurge.widget

import android.content.Context
import dev.sushnt.splurge.container
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.PersonEntity
import dev.sushnt.splurge.data.TransactionEntity
import dev.sushnt.splurge.data.TxnType
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** A small payment you make often, like chai or an auto ride. */
data class Repeat(val merchant: String, val amountPaise: Long, val category: Category, val times: Int)

/** Everything the widgets show, worked out once from the app's data. */
data class WidgetData(
    val ready: Boolean,
    val hasBudget: Boolean,
    val budgetPaise: Long,
    val spentPaise: Long,
    val leftPaise: Long,
    val overPaise: Long,
    val safeTodayPaise: Long,
    val daysInPeriod: Int,
    val todayIndex: Int,
    val daysLeft: Int,
    val monthLabel: String,
    val categories: List<Pair<Category, Long>>,
    val week: List<Pair<String, Long>>,
    val weekTotalPaise: Long,
    val dailyLimitPaise: Long,
    val repeats: List<Repeat>,
    val justPaid: TransactionEntity?,
    val splitFriends: List<PersonEntity>,
) {
    companion object {
        private const val DAY = 24L * 60 * 60 * 1000

        suspend fun load(context: Context): WidgetData {
            val c = context.container
            val ready = c.auth.isSignedIn && c.prefs.onboarded
            val s = c.repo.snapshot.first()
            val zone = ZoneId.systemDefault()
            val now = System.currentTimeMillis()

            val budget = s.budget?.monthlyPaise ?: 0L
            val spent = s.spentThisPeriod
            val p = s.period
            val daysInPeriod = (((p.endExclusive - p.start) + DAY / 2) / DAY).toInt().coerceAtLeast(1)
            val daysLeft = p.daysLeft.coerceAtLeast(1)
            val todayIndex = (daysInPeriod - daysLeft + 1).coerceIn(1, daysInPeriod)
            val left = budget - spent

            // Top four categories, the rest as Other.
            val byCat = s.spentByCategory.filterValues { it > 0 }.toList().sortedByDescending { it.second }
            val categories = if (byCat.size <= 5) byCat
            else byCat.take(4) + (Category.OTHER to byCat.drop(4).sumOf { it.second })

            // The last seven days, oldest first.
            val today = LocalDate.now(zone)
            val week = (6 downTo 0).map { back ->
                val day = today.minusDays(back.toLong())
                val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
                val to = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val total = s.transactions.filter { it.timestamp in from until to && s.countsAsSpending(it) }.sumOf { s.myShare(it) }
                day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) to total
            }

            // Repeats: the same place and amount, at least twice in 60 days, under ₹1,000.
            val repeats = s.transactions
                .filter { it.type == TxnType.DEBIT && !it.isTransfer && !s.isSplit(it) && it.amountPaise <= 100_000 && now - it.timestamp < 60 * DAY }
                .groupBy { it.merchant.trim().lowercase() to it.amountPaise }
                .filterValues { it.size >= 2 }
                .values
                .sortedWith(compareByDescending<List<TransactionEntity>> { it.size }.thenByDescending { list -> list.maxOf { it.timestamp } })
                .take(4)
                .map { list -> val t = list.maxBy { it.timestamp }; Repeat(t.merchant, t.amountPaise, t.category, list.size) }

            // Just paid: your latest unsplit payment from the last three hours.
            val justPaid = s.transactions
                .filter { it.type == TxnType.DEBIT && !it.isTransfer && it.paidByPersonId == null && !s.isSplit(it) && now - it.timestamp < 3 * 60 * 60 * 1000L }
                .maxByOrNull { it.timestamp }

            // The friends you split with most.
            val splitFriends = s.sharesByTxn.values.flatten().mapNotNull { it.personId }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
                .mapNotNull { s.peopleById[it.key] }.take(3)

            return WidgetData(
                ready = ready,
                hasBudget = budget > 0,
                budgetPaise = budget,
                spentPaise = spent,
                leftPaise = left,
                overPaise = (spent - budget).coerceAtLeast(0L).takeIf { budget > 0 } ?: 0L,
                safeTodayPaise = if (budget > 0 && left > 0) left / daysLeft else 0L,
                daysInPeriod = daysInPeriod,
                todayIndex = todayIndex,
                daysLeft = daysLeft,
                monthLabel = Instant.ofEpochMilli(now).atZone(zone).month.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                categories = categories,
                week = week,
                weekTotalPaise = week.sumOf { it.second },
                dailyLimitPaise = if (budget > 0) budget / daysInPeriod else 0L,
                repeats = repeats,
                justPaid = justPaid,
                splitFriends = splitFriends,
            )
        }
    }
}
