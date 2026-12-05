package dev.sushnt.splurge.sms

import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.SmsTemplateEntity
import dev.sushnt.splurge.data.TxnType
import java.util.regex.Pattern

sealed interface ParseResult {
    data class Parsed(
        val amountPaise: Long,
        val type: TxnType,
        val merchant: String,
        val category: Category,
        val account: String?,
        val reference: String?,
    ) : ParseResult

    /** Looks like a bank message, but we could not read it reliably. */
    data class Unreadable(val guessAmountPaise: Long?, val guessMerchant: String?) : ParseResult

    data object Ignored : ParseResult
}

/**
 * Reads Indian bank and UPI alert SMS. Pure Kotlin with no Android imports,
 * so it is covered by plain JUnit tests (see SmsParserTest).
 */
object SmsParser {

    private val amountRx = Regex("""(?i)(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val debitRx = Regex("""(?i)\b(debited|spent|paid|withdrawn|sent|purchase|deducted|charged)\b""")
    private val creditRx = Regex("""(?i)\b(credited|received|deposited|refunded|refund)\b""")

    /** Phrases that settle the direction on their own: "Rohan paid you" is money in, though it says "paid". */
    private val clearlyInRx = Regex("""(?i)\b(paid you|sent you|has sent you|have sent you|paid to you|sent to you|transferred to you|you(?:'ve| have)? received|you(?:'ve| have)? got|money received|credited (?:to|in|into) your)\b""")
    private val clearlyOutRx = Regex("""(?i)\b(you paid|you sent|you have paid|you've paid|you have sent|you've sent|debited from your|paid to|sent to)\b""")
    private val ignoreRx = Regex(
        """(?i)(\botp\b|one[ -]time password|verification code|will be debited|is due|due on|due date|""" +
            """min(?:imum)? amount due|total amount due|statement|has requested|collect request|request of|""" +
            """\boffer\b|cashback upto|pre-?approved|apply now|loan of|\bemi of\b.*\bwill\b|""" +
            """\bfailed\b|\bdeclined\b|\breversed\b)"""
    )
    private val bankishRx = Regex("""(?i)(\ba/c\b|\bacct\b|\baccount\b|\bcard\b|\bupi\b|\bbank\b|\btxn\b|\bvpa\b|avl bal|available balance)""")
    private val accountRx = Regex("""(?i)(?:a/c|acct|account|card)\s*(?:no\.?|number)?\s*(?:ending(?:\s+with|\s+in)?)?\s*[xX*•.]*\s*(\d{3,6})\b""")
    private val refRx = Regex("""(?i)(?:upi\s*ref(?:erence)?(?:\s*no)?|ref(?:erence)?\s*(?:no|number|#)?|rrn|txn\s*id|transaction\s*id|utr)[\s.:#-]*([A-Za-z0-9]{6,})""")
    private val vpaRx = Regex("""(?i)\b(?:to|from|by)\s+(?:vpa\s+)?([a-z0-9._-]+@[a-z]+)""")
    private val atRx = Regex("""(?i)\bat\s+([A-Za-z0-9&'*. -]{2,40}?)(?=\s+(?:on|via|ref|using|for|avl|txn|upi)\b|\s+\d{1,2}[/-]|[.,]|$)""")
    private val toRx = Regex("""(?i)\b(?:to|towards|for)\s+([A-Za-z][A-Za-z0-9&'. -]{1,40}?)(?=\s+(?:on|via|ref|using|upi|avl|a/c)\b|\s+\d{1,2}[/-]|[.,]|$)""")
    private val fromRx = Regex("""(?i)\b(?:from|by)\s+([A-Za-z][A-Za-z0-9&'. -]{1,40}?)(?=\s+(?:on|via|ref|upi|a/c|avl)\b|\s+\d|[.,]|$)""")

    private val bankCodes = mapOf(
        "HDFCBK" to "HDFC", "HDFCBN" to "HDFC", "SBIUPI" to "SBI", "SBIINB" to "SBI", "SBIPSG" to "SBI",
        "CBSSBI" to "SBI", "ATMSBI" to "SBI", "ICICIB" to "ICICI", "ICICIT" to "ICICI", "AXISBK" to "Axis",
        "KOTAKB" to "Kotak", "PAYTMB" to "Paytm", "YESBNK" to "Yes Bank", "IDFCFB" to "IDFC",
        "INDUSB" to "IndusInd", "PNBSMS" to "PNB", "BOBTXN" to "BoB", "CANBNK" to "Canara",
        "UNIONB" to "Union", "FEDBNK" to "Federal", "AUBANK" to "AU", "SCBANK" to "StanChart",
    )

    private val categoryKeywords = listOf(
        Category.DINING to listOf("swiggy", "zomato", "restaurant", "cafe", "coffee", "dominos", "pizza", "mcdonald", "kfc", "starbucks", "eatsure", "burger", "chai", "food"),
        Category.GROCERIES to listOf("blinkit", "zepto", "bigbasket", "instamart", "dmart", "grofers", "jiomart", "more retail", "reliance fresh", "nature's basket", "grocery", "supermarket"),
        Category.TRANSPORT to listOf("uber", "ola", "rapido", "metro", "irctc", "redbus", "fuel", "petrol", "hpcl", "iocl", "bpcl", "fastag", "parking"),
        Category.SHOPPING to listOf("amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "croma", "decathlon", "ikea"),
        Category.BILLS to listOf("airtel", "jio", "vodafone", "vi ", "bescom", "electricity", "broadband", "act fibernet", "gas", "recharge", "bill"),
        Category.ENTERTAINMENT to listOf("netflix", "spotify", "hotstar", "prime video", "bookmyshow", "pvr", "inox", "youtube", "steam"),
        Category.HEALTH to listOf("pharmeasy", "1mg", "apollo", "netmeds", "hospital", "clinic", "medical", "pharmacy"),
        Category.TRAVEL to listOf("makemytrip", "goibibo", "indigo", "air india", "vistara", "oyo", "airbnb", "cleartrip", "zoomcar"),
        Category.RENT to listOf("rent", "nobroker", "housing"),
    )

    /** "VM-HDFCBK" -> "HDFCBK", "AD-ICICIB-S" -> "ICICIB". */
    fun normalizeSender(sender: String): String {
        val parts = sender.uppercase().split('-').filter { it.isNotBlank() }
        return when {
            parts.size >= 2 && parts[0].length == 2 -> parts[1]
            parts.isNotEmpty() -> parts[0]
            else -> sender.uppercase()
        }
    }

    /** Bank alerts come from alphanumeric sender IDs, not personal phone numbers. */
    fun isBankSender(sender: String) = sender.any { it.isLetter() }

    fun parse(sender: String, body: String, templates: List<SmsTemplateEntity> = emptyList()): ParseResult {
        if (!isBankSender(sender)) return ParseResult.Ignored
        val text = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (ignoreRx.containsMatchIn(text)) return ParseResult.Ignored

        val code = normalizeSender(sender)
        templates.filter { it.sender == code }.forEach { t ->
            matchTemplate(t, text)?.let { return it.copy(account = accountOf(text, code), reference = referenceOf(text)) }
        }

        val amountMatch = amountRx.find(text)
        val amount = amountMatch?.groupValues?.get(1)?.let { Money.parse(it) }
        val debitAt = debitRx.find(text)?.range?.first
        val creditAt = creditRx.find(text)?.range?.first
        val type = when {
            clearlyInRx.containsMatchIn(text) -> TxnType.CREDIT
            clearlyOutRx.containsMatchIn(text) -> TxnType.DEBIT
            debitAt != null && creditAt != null -> if (debitAt < creditAt) TxnType.DEBIT else TxnType.CREDIT
            debitAt != null -> TxnType.DEBIT
            creditAt != null -> TxnType.CREDIT
            else -> null
        }

        if (amount == null || amount <= 0 || type == null) {
            return if ((amount != null || type != null) && bankishRx.containsMatchIn(text)) {
                ParseResult.Unreadable(amount, merchantOf(text, type ?: TxnType.DEBIT))
            } else ParseResult.Ignored
        }

        val merchant = merchantOf(text, type)
        val category = if (type == TxnType.CREDIT) Category.INCOME else categoryFor(merchant ?: "", text)
        val fallback = when {
            type == TxnType.CREDIT -> "Money received"
            text.contains("upi", ignoreCase = true) -> "UPI payment"
            text.contains("card", ignoreCase = true) -> "Card payment"
            else -> "Bank payment"
        }
        return ParseResult.Parsed(
            amountPaise = amount,
            type = type,
            merchant = merchant ?: fallback,
            category = category,
            account = accountOf(text, code),
            reference = referenceOf(text),
        )
    }

    private fun matchTemplate(t: SmsTemplateEntity, text: String): ParseResult.Parsed? = try {
        val m = Pattern.compile(t.pattern).matcher(text)
        if (!m.find()) null else {
            val amount = Money.parse(m.group("amount"))
            val merchant = try { m.group("merchant") } catch (e: IllegalArgumentException) { null }
            if (amount == null) null else ParseResult.Parsed(
                amountPaise = amount,
                type = t.type,
                merchant = merchant?.let { cleanMerchant(it) } ?: t.category.label,
                category = t.category,
                account = null,
                reference = null,
            )
        }
    } catch (e: Exception) {
        null
    }

    fun accountOf(text: String, senderCode: String): String? {
        val digits = accountRx.find(text)?.groupValues?.get(1)?.takeLast(4) ?: return null
        val bank = bankCodes[senderCode]
        return if (bank != null) "$bank ••$digits" else "••$digits"
    }

    fun referenceOf(text: String): String? =
        refRx.findAll(text).map { it.groupValues[1] }.firstOrNull { ref -> ref.count { it.isDigit() } >= 6 }

    fun merchantOf(text: String, type: TxnType): String? {
        vpaRx.find(text)?.groupValues?.get(1)?.let { vpa -> prettyVpa(vpa)?.let { return it } }
        atRx.find(text)?.groupValues?.get(1)?.let { m -> cleanMerchant(m)?.let { return it } }
        val rx = if (type == TxnType.CREDIT) fromRx else toRx
        rx.findAll(text).map { it.groupValues[1] }.forEach { m ->
            val lower = m.lowercase()
            val skip = listOf("a/c", "acct", "account", "your", "you", "vpa", "beneficiary", "the ", "rs", "inr", "₹")
            if (skip.none { lower.startsWith(it) }) cleanMerchant(m)?.let { return it }
        }
        return null
    }

    /** "swiggy.food@icici" -> "Swiggy Food". Opaque handles like "q81234@ybl" return null. */
    fun prettyVpa(vpa: String): String? {
        val handle = vpa.substringBefore('@')
        val words = handle.split('.', '_', '-').map { it.trimEnd { c -> c.isDigit() } }.filter { it.length >= 3 && it.any(Char::isLetter) }
        if (words.isEmpty()) return null
        val name = words.joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
        return if (name.count { it.isLetter() } < 3 || handle.count { it.isDigit() } > 6) null else name
    }

    fun cleanMerchant(raw: String): String? {
        var m = raw.trim()
            .replace(Regex("""(?i)^(sq \*|sq\*|pos |upi[-/]|paytm[-/ ]|razorpay[-/ ]|bharatpe[-/ ])"""), "")
            .replace(Regex("""(?i)^(neft|imps|rtgs|upi)\s+(from\s+)?"""), "")
            .replace(Regex("""(?i)\s+(pvt\.?|private)?\s*(ltd\.?|limited)$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', '-', '*')
        if (m.length < 2 || m.none { it.isLetter() }) return null
        if (m == m.uppercase()) {
            m = m.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        }
        return m.take(32)
    }

    /** Looks at the merchant name first, then the rest of the message. */
    fun categoryFor(merchant: String, text: String): Category {
        for (hay in listOf(merchant.lowercase(), text.lowercase())) {
            for ((cat, words) in categoryKeywords) if (words.any { hay.contains(it) }) return cat
        }
        return Category.OTHER
    }
}

/** Turns one reviewed SMS into a reusable pattern for that bank's future messages. */
object SmsTemplates {
    private const val AMOUNT = "(?<amount>[0-9][0-9,]*(?:\\.[0-9]{1,2})?)"
    private const val MERCHANT = "(?<merchant>.+?)"

    /** [amountText] and [merchantText] must appear verbatim in [body]. Returns a Java regex or null. */
    fun learn(body: String, amountText: String, merchantText: String?): String? {
        val text = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        val a = text.indexOf(amountText)
        if (a < 0) return null
        val marks = mutableListOf(Triple(a, a + amountText.length, AMOUNT))
        if (!merchantText.isNullOrBlank()) {
            val m = text.indexOf(merchantText)
            if (m >= 0 && (m + merchantText.length <= a || m >= a + amountText.length)) {
                marks += Triple(m, m + merchantText.length, MERCHANT)
            }
        }
        marks.sortBy { it.first }
        val sb = StringBuilder()
        var cursor = 0
        for ((start, end, group) in marks) {
            sb.append(literal(text.substring(cursor, start)))
            sb.append(group)
            cursor = end
        }
        // Only keep a short tail after the last field, so changing balances don't break the match.
        sb.append(literal(text.substring(cursor).take(12)))
        return sb.toString()
    }

    /** Quotes text, but lets any run of digits vary (dates, balances, account numbers). */
    private fun literal(s: String): String {
        val sb = StringBuilder()
        val chunk = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i].isDigit()) {
                if (chunk.isNotEmpty()) { sb.append(Pattern.quote(chunk.toString())); chunk.clear() }
                while (i < s.length && (s[i].isDigit() || s[i] == ',' || s[i] == '.') && (s[i].isDigit() || (i + 1 < s.length && s[i + 1].isDigit()))) i++
                sb.append("[0-9][0-9,.]*")
            } else {
                chunk.append(s[i]); i++
            }
        }
        if (chunk.isNotEmpty()) sb.append(Pattern.quote(chunk.toString()))
        return sb.toString()
    }
}
