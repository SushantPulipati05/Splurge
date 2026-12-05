package dev.sushnt.splurge

import dev.sushnt.splurge.data.TxnType
import dev.sushnt.splurge.sms.UpiNotificationParser
import dev.sushnt.splurge.sms.UpiNotificationParser.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiNotificationParserTest {
    private fun pay(title: String, text: String, app: String = "Google Pay"): Result.Payment {
        val r = UpiNotificationParser.parse(app, title, text)
        assertTrue(r is Result.Payment)
        return r as Result.Payment
    }

    @Test fun amountInTitle() {
        val r = pay("₹40.00 paid to Chai Point", "Payment successful")
        assertEquals(4000L, r.amountPaise)
        assertEquals(TxnType.DEBIT, r.type)
        assertEquals("Chai Point", r.merchant)
    }

    @Test fun debitWithBankLine() {
        val r = pay("Paid ₹486 to Swiggy Instamart", "Debited from HDFC Bank - 4821", "PhonePe")
        assertEquals(48600L, r.amountPaise)
        assertEquals("Swiggy Instamart", r.merchant)
    }

    @Test fun moneyReceivedUsesTitleName() {
        val r = pay("Rohan Mehta", "Received ₹500 in your bank account", "Paytm")
        assertEquals(TxnType.CREDIT, r.type)
        assertEquals("Rohan Mehta", r.merchant)
        assertEquals(50000L, r.amountPaise)
    }

    @Test fun paymentOfWithCommas() {
        val r = pay("Payment successful", "Payment of ₹1,240.50 to Toit successful")
        assertEquals(124050L, r.amountPaise)
        assertEquals("Toit", r.merchant)
    }

    @Test fun upiIdBecomesName() {
        assertEquals("rohan.m", pay("Money sent", "Sent ₹200 to rohan.m@okhdfc").merchant)
    }

    @Test fun keepsReference() {
        assertEquals("433812907777", pay("Paid ₹99 to Netflix", "UPI Ref No 433812907777").reference)
    }

    @Test fun genericTitleFallsBackToAppName() {
        assertEquals("Google Pay", pay("Payment successful", "You paid ₹150").merchant)
    }

    @Test fun ignoresRequestsAndCashback() {
        assertTrue(UpiNotificationParser.parse("Google Pay", "Aditi Rao requested ₹820", "Tap to pay") is Result.NotAPayment)
        assertTrue(UpiNotificationParser.parse("PhonePe", "You won ₹10 cashback", "Scratch now") is Result.NotAPayment)
        assertTrue(UpiNotificationParser.parse("Paytm", "Payment failed", "₹300 to Uber could not be sent") is Result.NotAPayment)
        assertTrue(UpiNotificationParser.parse("Paytm", "Electricity bill due", "Pay ₹1,200 by 10 Dec") is Result.NotAPayment)
    }

    @Test fun unclearGoesToReview() {
        assertTrue(UpiNotificationParser.parse("CRED", "₹250", "Tap to view details") is Result.Unclear)
    }

    @Test fun noAmountIsIgnored() {
        assertTrue(UpiNotificationParser.parse("PhonePe", "Your KYC is complete", "Enjoy UPI") is Result.NotAPayment)
    }

    @Test fun friendPaidYouIsMoneyIn() {
        val r = pay("Rohan Mehta", "Paid you ₹500")
        assertEquals(TxnType.CREDIT, r.type)
        assertEquals("Rohan Mehta", r.merchant)
        assertEquals(50000L, r.amountPaise)
    }

    @Test fun nameInTextPaidYou() {
        val r = pay("Google Pay", "Aditi Rao paid you ₹1,200")
        assertEquals(TxnType.CREDIT, r.type)
        assertEquals("Aditi Rao", r.merchant)
    }

    @Test fun sentYouIsMoneyIn() {
        assertEquals(TxnType.CREDIT, pay("Money received", "Kabir has sent you ₹250", "PhonePe").type)
    }

    @Test fun youPaidStillMoneyOut() {
        assertEquals(TxnType.DEBIT, pay("Payment successful", "You paid ₹250 to Kabir").type)
    }
}
