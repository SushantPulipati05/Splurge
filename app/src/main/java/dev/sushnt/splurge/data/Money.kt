package dev.sushnt.splurge.data

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/** Money helpers. Everything works in paise so rounding never drifts. */
object Money {

    /** 18600000 -> "1,86,000" (Indian digit grouping). */
    fun groupIndian(rupees: Long): String {
        val s = abs(rupees).toString()
        if (s.length <= 3) return s
        val last3 = s.takeLast(3)
        val rest = s.dropLast(3)
        val sb = StringBuilder()
        rest.reversed().chunked(2).forEachIndexed { i, chunk ->
            if (i > 0) sb.append(',')
            sb.append(chunk)
        }
        return sb.reverse().toString() + "," + last3
    }

    /** 8420 -> "₹84.20"; with sign "+₹84.20" or "-₹84.20". */
    fun format(paise: Long, showSign: Boolean = false, decimals: Boolean = true): String {
        val sign = when {
            paise < 0 -> "-"
            showSign && paise > 0 -> "+"
            else -> ""
        }
        val a = abs(paise)
        val whole = groupIndian(a / 100)
        val frac = (a % 100).toString().padStart(2, '0')
        return if (decimals) "$sign₹$whole.$frac" else "$sign₹$whole"
    }

    /** Parts for the big hero number: ("1,860", ".00"). */
    fun heroParts(paise: Long): Pair<String, String> {
        val a = abs(paise)
        return groupIndian(a / 100) to "." + (a % 100).toString().padStart(2, '0')
    }

    /** "1,240.50", "₹ 84", "84.2" -> paise. Returns null if it is not a valid amount. */
    fun parse(text: String): Long? {
        val clean = text.replace(",", "").replace("₹", "").replace("Rs", "", ignoreCase = true).trim()
        if (clean.isEmpty()) return null
        return try {
            BigDecimal(clean).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
        } catch (e: Exception) {
            null
        }
    }

    /** Keeps an amount being typed tidy: digits, one dot, at most two decimals. */
    fun sanitizeInput(raw: String, maxDigits: Int = 9): String {
        val sb = StringBuilder()
        var dot = false
        var decimals = 0
        var digits = 0
        for (c in raw) {
            when {
                c.isDigit() && !dot && digits < maxDigits -> { sb.append(c); digits++ }
                c.isDigit() && dot && decimals < 2 -> { sb.append(c); decimals++ }
                c == '.' && !dot -> { if (sb.isEmpty()) sb.append('0'); sb.append('.'); dot = true }
            }
        }
        return sb.toString()
    }

    /** Paise -> editable text: 2806 -> "28.06", 2800 -> "28". */
    fun toInput(paise: Long): String {
        val whole = paise / 100
        val frac = paise % 100
        return if (frac == 0L) whole.toString() else "$whole.${frac.toString().padStart(2, '0')}"
    }
}
