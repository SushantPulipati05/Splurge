package dev.sushnt.splurge.sms

import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.TxnType

/**
 * Banks don't always send an SMS: some skip UPI payments under ₹500. Payment apps still
 * show a notification for every payment, so Splurge reads those too.
 */
object UpiNotificationParser {

    /** Payment apps we read. Package name → the name we show. */
    val apps = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "com.dreamplug.androidapp" to "CRED",
        "com.mobikwik_new" to "MobiKwik",
        "com.naviapp" to "Navi",
    )

    fun appName(pkg: String): String? = apps[pkg]

    sealed interface Result {
        data class Payment(
            val amountPaise: Long,
            val type: TxnType,
            val merchant: String,
            val category: Category,
            val reference: String?,
        ) : Result

        /** Mentions money but we can't tell if it went out or came in. Goes to review. */
        data class Unclear(val amountPaise: Long, val merchant: String?) : Result

        data object NotAPayment : Result
    }

    private val amountRx = Regex("""(?i)(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val outRx = Regex("""(?i)\b(paid|sent|debited|transferred|you paid|payment (?:of .{0,20})?(?:successful|completed|done|sent))\b""")
    /** "Rohan paid you ₹500" is money in even though it says "paid"; these phrases decide on their own. */
    private val clearlyInRx = Regex("""(?i)\b(paid you|sent you|has sent you|have sent you|paid to you|sent to you|transferred to you|you(?:'ve| have)? received|you(?:'ve| have)? got|money received|credited (?:to|in|into) your)\b""")
    private val clearlyOutRx = Regex("""(?i)\b(you paid|you sent|you have paid|you've paid|you have sent|you've sent|debited from your|paid to|sent to)\b""")
    /** The name in "Rohan Mehta paid you ₹500". */
    private val payerRx = Regex("""(?i)^\s*([A-Za-z][A-Za-z .'-]{1,40}?)\s+(?:has\s+)?(?:paid|sent)\s+you\b""")
    private val inRx = Regex("""(?i)\b(received|credited|got|deposited|refund(?:ed)?|added to your)\b""")
    private val skipRx = Regex(
        """(?i)\b(request(?:s|ed|ing)?|collect|remind(?:er)?|due|pending|failed|declined|unsuccessful|cancel(?:led|ed)?|""" +
            """cashback|reward|scratch|offer|coupon|won|win|autopay|mandate|kyc|otp|expir(?:e|es|ed|ing)|limit|check balance|balance is)\b"""
    )
    private val stop = """(?:on|via|using|from|with|in|ref|upi|is|was|has|successful(?:ly)?|completed|done)"""
    private val toRx = Regex("""(?i)\b(?:to|at)\s+([A-Za-z0-9][A-Za-z0-9&'@._ -]{1,40}?)(?=\s+$stop\b|\s*(?:[,!|•·]|\.(?:\s|$))|\s*$)""")
    private val fromRx = Regex("""(?i)\bfrom\s+([A-Za-z0-9][A-Za-z0-9&'@._ -]{1,40}?)(?=\s+$stop\b|\s*(?:[,!|•·]|\.(?:\s|$))|\s*$)""")
    private val genericTitle = Regex(
        """(?i)^(payment (?:successful|completed|sent|received)|money (?:sent|received)|paid|sent|received|transaction successful|google pay|phonepe|paytm|bhim|cred|mobikwik|navi|upi)\b"""
    )

    fun parse(appName: String, title: String, text: String): Result {
        val all = "$title. $text".replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        val amountMatch = amountRx.find(all) ?: return Result.NotAPayment
        val amount = Money.parse(amountMatch.groupValues[1]) ?: return Result.NotAPayment
        if (amount <= 0) return Result.NotAPayment
        if (skipRx.containsMatchIn(all)) return Result.NotAPayment

        val isOut = outRx.containsMatchIn(all)
        val isIn = inRx.containsMatchIn(all)
        val type = when {
            clearlyInRx.containsMatchIn(all) -> TxnType.CREDIT
            clearlyOutRx.containsMatchIn(all) -> TxnType.DEBIT
            isOut && !isIn -> TxnType.DEBIT
            isIn && !isOut -> TxnType.CREDIT
            else -> null
        }

        // Who it went to: "to X" in the text, else the title when it's a name rather than "Payment successful".
        val named = when (type) {
            TxnType.CREDIT -> (payerRx.find(text) ?: payerRx.find(title) ?: fromRx.find(all))?.groupValues?.get(1)
            else -> toRx.find(all)?.groupValues?.get(1)
        }?.let(::tidy)
        val fromTitle = title.trim().takeIf { it.isNotBlank() && !amountRx.containsMatchIn(it) && !genericTitle.containsMatchIn(it) }
        val merchant = named ?: fromTitle

        if (type == null) return Result.Unclear(amount, merchant)
        val name = merchant ?: appName
        return Result.Payment(
            amountPaise = amount,
            type = type,
            merchant = name,
            category = if (type == TxnType.CREDIT) Category.INCOME else SmsParser.categoryFor(name, all),
            reference = SmsParser.referenceOf(all),
        )
    }

    /** "rohan.mehta@okhdfc" → "rohan.mehta"; trims spaces and stray words. */
    private fun tidy(raw: String): String? {
        var s = raw.trim().trimEnd('.', ',', '-')
        if ('@' in s && ' ' !in s) s = s.substringBefore('@')
        s = s.replace(Regex("""(?i)^(your |the )"""), "").trim()
        return s.takeIf { it.length >= 2 && !it.equals("you", ignoreCase = true) }
    }
}
