package dev.sushnt.splurge

import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.SmsTemplateEntity
import dev.sushnt.splurge.data.TxnType
import dev.sushnt.splurge.data.splitEqually
import dev.sushnt.splurge.sms.ParseResult
import dev.sushnt.splurge.sms.SmsParser
import dev.sushnt.splurge.sms.SmsTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Add every real bank SMS format you receive here. Run with ./gradlew test */
class SmsParserTest {

    private fun parsed(sender: String, body: String) = SmsParser.parse(sender, body) as ParseResult.Parsed

    @Test fun upiDebitToVpa() {
        val r = parsed("VM-HDFCBK", "Rs.1240.00 debited from A/c XX4821 to VPA swiggy@icici on 04-12-26. UPI Ref 433812907615.")
        assertEquals(124000L, r.amountPaise)
        assertEquals(TxnType.DEBIT, r.type)
        assertEquals("Swiggy", r.merchant)
        assertEquals(Category.DINING, r.category)
        assertEquals("HDFC ••4821", r.account)
        assertEquals("433812907615", r.reference)
    }

    @Test fun cardSpendAtMerchant() {
        val r = parsed("AD-ICICIB", "INR 2,345.67 spent on ICICI Bank Card XX9876 on 03-Dec-26 at AMAZON PAY INDIA. Avl Lmt: INR 1,20,000.00")
        assertEquals(234567L, r.amountPaise)
        assertEquals("Amazon Pay India", r.merchant)
        assertEquals(Category.SHOPPING, r.category)
    }

    @Test fun sentToPerson() {
        val r = parsed("VM-HDFCBK", "Sent Rs.250.00 From HDFC Bank A/C *4821 To RAHUL SHARMA On 04/12/26 Ref 433812345678 Not You? Call 18002586161")
        assertEquals(25000L, r.amountPaise)
        assertEquals("Rahul Sharma", r.merchant)
    }

    @Test fun debitForSubscription() {
        val r = parsed("CP-SBIINB", "Dear Customer, your A/c XX1234 is debited for Rs.499.00 on 03-Dec-26 trf to NETFLIX. Ref No 433100099999 -SBI")
        assertEquals(49900L, r.amountPaise)
        assertEquals("Netflix", r.merchant)
        assertEquals(Category.ENTERTAINMENT, r.category)
    }

    @Test fun salaryCredit() {
        val r = parsed("VM-HDFCBK", "Your A/c XX4821 has been credited with Rs.25,000.00 on 01-12-26 by NEFT from MIT WPU. Avl Bal Rs.45,000")
        assertEquals(TxnType.CREDIT, r.type)
        assertEquals(2500000L, r.amountPaise)
        assertEquals(Category.INCOME, r.category)
    }

    @Test fun otpAndMandatesAreIgnored() {
        assertTrue(SmsParser.parse("VM-HDFCBK", "Your OTP for transaction of Rs.500 is 123456") is ParseResult.Ignored)
        assertTrue(SmsParser.parse("VM-HDFCBK", "Rs.5000 will be debited from your account on 05-12 for SIP") is ParseResult.Ignored)
    }

    @Test fun personalNumbersAreIgnored() {
        assertTrue(SmsParser.parse("+919876543210", "Paid you Rs.200 for chai") is ParseResult.Ignored)
    }

    @Test fun unknownFormatGoesToReview() {
        val r = SmsParser.parse("BK-ALERTS", "ALERT: Acct *4821 txn INR 231.00 at BLUE TOKAI COFFEE 04/12. Avl bal 21,405.55")
        assertTrue(r is ParseResult.Unreadable)
        assertEquals(23100L, (r as ParseResult.Unreadable).guessAmountPaise)
    }

    @Test fun learnedTemplateReadsTheNextMessage() {
        val first = "ALERT: Acct *4821 txn INR 231.00 at BLUE TOKAI COFFEE 04/12. Avl bal 21,405.55"
        val pattern = SmsTemplates.learn(first, "231.00", "BLUE TOKAI COFFEE")
        assertNotNull(pattern)
        val template = SmsTemplateEntity(sender = "ALERTS", pattern = pattern!!, type = TxnType.DEBIT, category = Category.DINING)
        val next = SmsParser.parse("BK-ALERTS", "ALERT: Acct *4821 txn INR 1,150.50 at THIRD WAVE 05/12. Avl bal 20,255.05", listOf(template))
        val r = next as ParseResult.Parsed
        assertEquals(115050L, r.amountPaise)
        assertEquals("Third Wave", r.merchant)
    }

    @Test fun moneyFormatting() {
        assertEquals("₹1,86,000.00", Money.format(18600000L))
        assertEquals("-₹96.00", Money.format(-9600L))
        assertEquals("+₹84.20", Money.format(8420L, showSign = true))
        assertEquals(8420L, Money.parse("84.2"))
        assertEquals(234567L, Money.parse("2,345.67"))
    }

    @Test fun equalSplitNeverLosesAPaisa() {
        val shares = splitEqually(8420L, listOf(null, 1L, 2L))
        assertEquals(8420L, shares.values.sum())
        assertEquals(2806L, shares[null])
        assertEquals(2807L, shares[1L])
    }

    @Test fun friendSentYouIsCredit() {
        val r = parsed("JD-HDFCBK", "Rohan Mehta has sent you Rs.500.00 via UPI to A/c XX4821. UPI Ref 433812907999")
        assertEquals(TxnType.CREDIT, r.type)
        assertEquals(50000L, r.amountPaise)
    }

    @Test fun paidYouIsCredit() {
        assertEquals(TxnType.CREDIT, parsed("VM-SBIUPI", "Aditi Rao paid you Rs 1,200 to your A/c XX7702 on 04-12-26").type)
    }

    @Test fun youPaidStillDebit() {
        assertEquals(TxnType.DEBIT, parsed("VM-HDFCBK", "You paid Rs.250 to kabir@okaxis from A/c XX4821. UPI Ref 433812908001").type)
    }
}
