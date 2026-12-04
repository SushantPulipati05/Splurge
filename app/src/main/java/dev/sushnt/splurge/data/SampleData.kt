package dev.sushnt.splurge.data

import androidx.room.withTransaction

/** Realistic demo data so every screen and animation can be tried without real SMS. */
object SampleData {
    private const val HOUR = 60 * 60 * 1000L
    private const val DAY = 24 * HOUR

    suspend fun seed(db: SplurgeDatabase, dao: SplurgeDao) = db.withTransaction {
        val now = System.currentTimeMillis()

        val rohan = dao.insertPerson(PersonEntity(name = "Rohan Mehta", phone = "9876543210"))
        val aditi = dao.insertPerson(PersonEntity(name = "Aditi Rao", phone = "9876501234"))
        val kabir = dao.insertPerson(PersonEntity(name = "Kabir Shah", phone = "9811122233"))
        val neha = dao.insertPerson(PersonEntity(name = "Neha Iyer", phone = "9822233344"))
        dao.insertPerson(PersonEntity(name = "Arjun Kulkarni", phone = "9833344455"))

        suspend fun txn(
            paise: Long, merchant: String, cat: Category, ago: Long,
            source: TxnSource = TxnSource.SMS, paidBy: Long? = null, type: TxnType = TxnType.DEBIT,
            account: String? = "HDFC ••4821", ref: String? = null, raw: String? = null, review: Boolean = false,
        ): Long = dao.insertTransaction(
            TransactionEntity(
                amountPaise = paise, merchant = merchant, category = cat, type = type,
                timestamp = now - ago, source = source, account = account, reference = ref,
                rawSms = raw, smsSender = if (raw != null) "VM-HDFCBK" else null,
                paidByPersonId = paidBy, countInBudget = type == TxnType.DEBIT, needsReview = review,
            )
        )

        suspend fun split(txnId: Long, vararg shares: Pair<Long?, Long>) =
            dao.insertShares(shares.map { (p, a) -> ShareEntity(transactionId = txnId, personId = p, amountPaise = a) })

        txn(
            48600, "Swiggy Instamart", Category.GROCERIES, 20 * 60 * 1000L, review = true,
            ref = "433812907777",
            raw = "Rs.486.00 debited from A/c XX4821 to VPA swiggyinstamart@icici on 04-12-26. UPI Ref 433812907777. Not you? Call 18002586161",
        )
        val swiggy = txn(
            124000, "Swiggy", Category.DINING, 3 * HOUR, ref = "433812907615",
            raw = "Rs.1240.00 debited from A/c XX4821 to VPA swiggy@icici on 04-12-26. UPI Ref 433812907615.",
        )
        split(swiggy, null to 31000L, rohan to 31000L, aditi to 31000L, neha to 31000L)
        txn(18600, "Uber", Category.TRANSPORT, 9 * HOUR, ref = "433812901234")
        txn(43200, "Blinkit", Category.GROCERIES, DAY + 2 * HOUR, account = "SBI ••0937", ref = "433700001111")
        txn(29900, "Airtel recharge", Category.BILLS, 2 * DAY, ref = "433600002222")
        val movie = txn(148000, "PVR Cinemas", Category.ENTERTAINMENT, 6 * DAY, ref = "433100003333")
        split(movie, null to 74000L, rohan to 74000L)
        val cab = txn(100000, "Cab to airport", Category.TRAVEL, 14 * DAY, source = TxnSource.MANUAL, account = null)
        split(cab, null to 0L, rohan to 100000L)
        val dinner = txn(164000, "Toit", Category.DINING, 4 * DAY, source = TxnSource.MANUAL, account = null, paidBy = kabir)
        split(dinner, null to 82000L, kabir to 82000L)
        txn(1200000, "Rent", Category.RENT, 3 * DAY, account = "HDFC ••4821", ref = "433300004444")
        txn(2500000, "Stipend", Category.INCOME, 3 * DAY + HOUR, type = TxnType.CREDIT, ref = "433300005555")
        val groceries = txn(124000, "DMart", Category.GROCERIES, 8 * DAY, ref = "433000006666")
        split(groceries, null to 62000L, aditi to 62000L)
        val trip = txn(132000, "Zoomcar", Category.TRAVEL, 10 * DAY, ref = "432900007777")
        split(trip, null to 66000L, neha to 66000L)

        dao.insertSettlement(
            SettlementEntity(
                personId = rohan, amountPaise = 50000L, direction = SettleDirection.THEY_PAID_ME,
                method = PayMethod.APP, timestamp = now - 3 * DAY,
            )
        )

        dao.upsertBudget(BudgetEntity(monthlyPaise = 2500000L, alertAt80 = true, resetDay = 1))
        dao.insertLimits(
            listOf(
                CategoryLimitEntity(Category.DINING.name, 400000L),
                CategoryLimitEntity(Category.GROCERIES.name, 500000L),
                CategoryLimitEntity(Category.TRANSPORT.name, 200000L),
                CategoryLimitEntity(Category.RENT.name, 1200000L),
            )
        )

        dao.insertPending(
            PendingSmsEntity(
                sender = "BK-ALERTS",
                body = "ALERT: Acct *4821 txn INR 231.00 at BLUE TOKAI COFFEE 04/12. Avl bal 21,405.55",
                receivedAt = now - 5 * HOUR,
                guessAmountPaise = 23100L,
                guessMerchant = "Blue Tokai Coffee",
            )
        )
    }
}
