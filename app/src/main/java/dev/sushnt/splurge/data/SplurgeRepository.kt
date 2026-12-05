package dev.sushnt.splurge.data

import androidx.room.withTransaction
import dev.sushnt.splurge.PendingPay
import dev.sushnt.splurge.Prefs
import dev.sushnt.splurge.sms.Notifier
import dev.sushnt.splurge.sms.ParseResult
import dev.sushnt.splurge.sms.SmsParser
import dev.sushnt.splurge.sms.SmsTemplates
import dev.sushnt.splurge.sms.UpiNotificationParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.combine

sealed interface IngestResult {
    data class Inserted(val transaction: TransactionEntity) : IngestResult
    data class NeedsReview(val pendingId: Long) : IngestResult
    data object Skipped : IngestResult
}

class SplurgeRepository(
    private val db: SplurgeDatabase,
    private val notifier: Notifier,
    private val prefs: Prefs? = null,
    /** False for accounts the user keeps out of the budget (Profile › Accounts). */
    private val countsInBudget: (account: String?) -> Boolean = { true },
) {
    private val dao = db.dao()

    val snapshot: Flow<Snapshot> = combine(
        dao.observeTransactions(),
        dao.observePeople(),
        dao.observeShares(),
        dao.observeSettlements(),
        dao.observeBudget(),
    ) { txns, people, shares, settlements, budget ->
        Snapshot(txns, people, shares, settlements, budget, emptyMap(), emptyList())
    }.combine(dao.observeLimits()) { snap, limits ->
        snap.copy(limits = limits.mapNotNull { l ->
            Category.entries.firstOrNull { it.name == l.category }?.let { it to l.limitPaise }
        }.toMap())
    }.combine(dao.observePending()) { snap, pending -> snap.copy(pending = pending) }

    // ---------- Expenses ----------

    /**
     * Saves a new expense. [shares] maps participant (null = you) to paise; pass null
     * or a single participant for a plain, unsplit expense.
     */
    suspend fun addExpense(
        amountPaise: Long,
        merchant: String,
        category: Category,
        timestamp: Long,
        paidByPersonId: Long?,
        shares: Map<Long?, Long>?,
        note: String = "",
    ): Long {
        val id = db.withTransaction {
            val txnId = dao.insertTransaction(
                TransactionEntity(
                    amountPaise = amountPaise,
                    merchant = merchant.ifBlank { category.label },
                    category = category,
                    type = TxnType.DEBIT,
                    timestamp = timestamp,
                    source = TxnSource.MANUAL,
                    note = note,
                    paidByPersonId = paidByPersonId,
                )
            )
            if (shares != null && shares.size > 1) {
                dao.insertShares(shares.map { (p, a) -> ShareEntity(transactionId = txnId, personId = p, amountPaise = a) })
            }
            txnId
        }
        checkBudgetAlert()
        return id
    }

    /** Replaces the split on a transaction. null or a single participant removes the split. */
    /** Saves who shares an expense and who paid for it. [paidByPersonId] null means you paid. */
    suspend fun saveSplit(txnId: Long, shares: Map<Long?, Long>?, paidByPersonId: Long? = null) {
        db.withTransaction {
            dao.deleteSharesFor(txnId)
            if (shares != null && shares.size > 1) {
                dao.insertShares(shares.map { (p, a) -> ShareEntity(transactionId = txnId, personId = p, amountPaise = a) })
            }
            dao.getTransaction(txnId)?.let {
                if (it.needsReview || it.paidByPersonId != paidByPersonId) {
                    dao.updateTransaction(it.copy(needsReview = false, paidByPersonId = paidByPersonId))
                }
            }
        }
    }

    suspend fun updateTransaction(updated: TransactionEntity) {
        db.withTransaction {
            val old = dao.getTransaction(updated.id) ?: return@withTransaction
            dao.updateTransaction(updated.copy(needsReview = false))
            if (old.amountPaise != updated.amountPaise) {
                // Keep the split adding up: re-split equally between the same people.
                val existing = dao.sharesFor(updated.id)
                if (existing.size > 1) {
                    val people = existing.map { it.personId }
                    val fresh = splitEqually(updated.amountPaise, people)
                    dao.deleteSharesFor(updated.id)
                    dao.insertShares(fresh.map { (p, a) -> ShareEntity(transactionId = updated.id, personId = p, amountPaise = a) })
                }
            }
        }
        checkBudgetAlert()
    }

    suspend fun deleteTransaction(id: Long) {
        db.withTransaction {
            dao.deleteSharesFor(id)
            dao.deleteTransaction(id)
        }
    }

    suspend fun getTransaction(id: Long) = dao.getTransaction(id)
    suspend fun sharesFor(id: Long) = dao.sharesFor(id)

    suspend fun markReviewed(id: Long, category: Category) {
        val t = dao.getTransaction(id) ?: return
        dao.updateTransaction(t.copy(needsReview = false, category = category))
    }

    /** "Not a purchase? Ignore it": keep the record but stop counting it as spending. */
    suspend fun ignoreTransaction(id: Long) {
        val t = dao.getTransaction(id) ?: return
        dao.updateTransaction(t.copy(needsReview = false, isTransfer = true, countInBudget = false))
    }

    // ---------- People ----------

    /** Adds a person, or returns the existing one with the same phone number or name. */
    suspend fun addPerson(name: String, phone: String? = null): Long {
        val cleanPhone = phone?.filter { it.isDigit() }?.takeLast(10)?.ifEmpty { null }
        val existing = dao.getPeople().firstOrNull { p ->
            (cleanPhone != null && p.phone == cleanPhone) || p.name.equals(name.trim(), ignoreCase = true)
        }
        return existing?.id ?: dao.insertPerson(PersonEntity(name = name.trim(), phone = cleanPhone))
    }

    suspend fun recordSettlement(personId: Long, amountPaise: Long, direction: SettleDirection, method: PayMethod, note: String) {
        dao.insertSettlement(
            SettlementEntity(
                personId = personId,
                amountPaise = amountPaise,
                direction = direction,
                method = method,
                timestamp = System.currentTimeMillis(),
                note = note.trim(),
            )
        )
    }

    // ---------- Paying friends by UPI ----------

    suspend fun setPersonUpi(personId: Long, upiId: String?) = dao.setPersonUpi(personId, upiId?.trim()?.ifBlank { null })

    /** You're about to pay [personId] from your UPI app. Remember it so the bank's message can confirm it. */
    fun startUpiPayment(personId: Long, amountPaise: Long) {
        prefs?.pendingPay = PendingPay(personId, amountPaise, System.currentTimeMillis(), settled = false)
    }

    /**
     * What the UPI app said when it came back. true = success: settle now. false = failed: forget it.
     * null = it didn't say: keep waiting for the SMS or notification.
     */
    suspend fun finishUpiPayment(success: Boolean?) {
        val prefs = prefs ?: return
        val p = prefs.pendingPay ?: return
        when (success) {
            true -> if (!p.settled) {
                recordSettlement(p.personId, p.amountPaise, SettleDirection.I_PAID_THEM, PayMethod.APP, "Paid with UPI")
                prefs.pendingPay = p.copy(settled = true)
            }
            false -> prefs.pendingPay = null
            null -> Unit
        }
    }

    /**
     * A new debit just came in. If it's the UPI payment you started from Settle up (same amount,
     * within 30 minutes), mark the debt settled and keep the payment out of your spending.
     */
    private suspend fun matchPendingPay(txn: TransactionEntity): Boolean {
        val prefs = prefs ?: return false
        val p = prefs.pendingPay ?: return false
        if (System.currentTimeMillis() - p.startedAt > PAY_WINDOW) { prefs.pendingPay = null; return false }
        if (txn.type != TxnType.DEBIT || txn.amountPaise != p.amountPaise) return false
        if (txn.timestamp < p.startedAt - 60_000L || txn.timestamp > p.startedAt + PAY_WINDOW) return false
        val name = dao.personById(p.personId)?.name ?: "friend"
        dao.updateTransaction(
            txn.copy(merchant = "Paid $name back", isTransfer = true, countInBudget = false, needsReview = false, note = "Settle up")
        )
        if (!p.settled) recordSettlement(p.personId, p.amountPaise, SettleDirection.I_PAID_THEM, PayMethod.APP, "Paid with UPI")
        prefs.pendingPay = null
        notifier.paymentConfirmed(name, p.amountPaise)
        return true
    }

    // ---------- Budget ----------

    suspend fun saveBudget(monthlyPaise: Long, alertAt80: Boolean, resetDay: Int, limits: Map<Category, Long>) {
        db.withTransaction {
            val old = dao.getBudget()
            dao.upsertBudget(
                BudgetEntity(
                    monthlyPaise = monthlyPaise,
                    alertAt80 = alertAt80,
                    resetDay = resetDay,
                    lastAlertPeriod = old?.lastAlertPeriod ?: -1,
                )
            )
            dao.clearLimits()
            dao.insertLimits(limits.filterValues { it > 0 }.map { (c, v) -> CategoryLimitEntity(c.name, v) })
        }
        checkBudgetAlert()
    }

    private suspend fun checkBudgetAlert() {
        val budget = dao.getBudget() ?: return
        if (!budget.alertAt80 || budget.monthlyPaise <= 0) return
        val period = currentPeriod(budget.resetDay)
        if (budget.lastAlertPeriod == period.key) return
        val snap = Snapshot(
            transactions = dbTransactionsInPeriod(period),
            people = emptyList(),
            shares = dao.getAllShares(),
            settlements = emptyList(),
            budget = budget,
            limits = emptyMap(),
            pending = emptyList(),
        )
        val spent = snap.spentThisPeriod
        if (spent * 100 >= budget.monthlyPaise * 80) {
            dao.upsertBudget(budget.copy(lastAlertPeriod = period.key))
            notifier.budgetAlert(spent, budget.monthlyPaise)
        }
    }

    private suspend fun dbTransactionsInPeriod(period: Period): List<TransactionEntity> =
        dao.transactionsBetween(period.start, period.endExclusive)

    // ---------- SMS ----------

    /**
     * Reads one SMS. Bank messages become transactions; bank-looking messages we cannot
     * read go to the review queue; everything else is skipped.
     * [live] is true for messages arriving now (they get the "New from SMS" prompt).
     */
    /** One payment message at a time, so the live receiver and the catch-up never add the same SMS twice. */
    private val ingestLock = kotlinx.coroutines.sync.Mutex()

    suspend fun ingestSms(sender: String, body: String, timestamp: Long, live: Boolean): IngestResult = ingestLock.withLock { ingestSmsLocked(sender, body, timestamp, live) }

    private suspend fun ingestSmsLocked(sender: String, body: String, timestamp: Long, live: Boolean): IngestResult {
        val templates = dao.getTemplates()
        return when (val r = SmsParser.parse(sender, body, templates)) {
            is ParseResult.Parsed -> {
                val ref = r.reference
                if (ref != null) {
                    dao.findByReference(ref)?.let { same ->
                        // Seen in a UPI app first: add the bank details to it instead of a second copy.
                        if (same.source == TxnSource.NOTIFICATION && same.rawSms == null) {
                            dao.updateTransaction(same.copy(account = r.account, rawSms = body, smsSender = sender))
                        }
                        return IngestResult.Skipped
                    }
                }
                val window = 10 * 60 * 1000L
                dao.findNotificationToMerge(r.amountPaise, r.type.name, timestamp - window, timestamp + window, timestamp)?.let { seen ->
                    dao.updateTransaction(seen.copy(account = r.account, reference = ref ?: seen.reference, rawSms = body, smsSender = sender))
                    return IngestResult.Skipped
                }
                val twoMin = 2 * 60 * 1000L
                if (dao.findSimilar(r.amountPaise, r.type.name, timestamp - twoMin, timestamp + twoMin) != null) {
                    return IngestResult.Skipped
                }
                val txn = TransactionEntity(
                    amountPaise = r.amountPaise,
                    merchant = r.merchant,
                    category = r.category,
                    type = r.type,
                    timestamp = timestamp,
                    source = TxnSource.SMS,
                    account = r.account,
                    reference = ref,
                    rawSms = body,
                    smsSender = sender,
                    countInBudget = r.type == TxnType.DEBIT && countsInBudget(r.account),
                    needsReview = live && r.type == TxnType.DEBIT,
                )
                val id = dao.insertTransaction(txn)
                if (matchPendingPay(txn.copy(id = id))) return IngestResult.Skipped
                if (r.type == TxnType.DEBIT) checkBudgetAlert()
                IngestResult.Inserted(txn.copy(id = id))
            }
            is ParseResult.Unreadable -> {
                if (dao.countPending(body, timestamp) > 0) return IngestResult.Skipped
                val id = dao.insertPending(
                    PendingSmsEntity(
                        sender = sender,
                        body = body,
                        receivedAt = timestamp,
                        guessAmountPaise = r.guessAmountPaise,
                        guessMerchant = r.guessMerchant,
                    )
                )
                IngestResult.NeedsReview(id)
            }
            ParseResult.Ignored -> IngestResult.Skipped
        }
    }

    /**
     * A payment notification from a UPI app. Merges with the bank SMS for the same payment
     * (same amount, within 10 minutes) so it's never counted twice.
     */
    suspend fun ingestNotification(pkg: String, appName: String, title: String, text: String, timestamp: Long): IngestResult = ingestLock.withLock { ingestNotificationLocked(pkg, appName, title, text, timestamp) }

    private suspend fun ingestNotificationLocked(pkg: String, appName: String, title: String, text: String, timestamp: Long): IngestResult {
        return when (val r = UpiNotificationParser.parse(appName, title, text)) {
            is UpiNotificationParser.Result.Payment -> {
                val type = r.type.name
                if (r.reference != null && dao.findByReference(r.reference) != null) return IngestResult.Skipped
                if (dao.findFromApp(pkg, r.amountPaise, type, timestamp - 90_000L, timestamp + 90_000L) != null) return IngestResult.Skipped
                val window = 10 * 60 * 1000L
                dao.findSmsToMerge(r.amountPaise, type, timestamp - window, timestamp + window, timestamp)?.let { sms ->
                    // The app usually knows the payee's name; the SMS often only has a UPI ID.
                    val better = if ('@' in sms.merchant || sms.merchant.isBlank()) r.merchant else sms.merchant
                    dao.updateTransaction(sms.copy(notificationApp = pkg, merchant = better))
                    return IngestResult.Skipped
                }
                val txn = TransactionEntity(
                    amountPaise = r.amountPaise,
                    merchant = r.merchant,
                    category = r.category,
                    type = r.type,
                    timestamp = timestamp,
                    source = TxnSource.NOTIFICATION,
                    reference = r.reference,
                    countInBudget = r.type == TxnType.DEBIT,
                    needsReview = r.type == TxnType.DEBIT,
                    notificationApp = pkg,
                )
                val id = dao.insertTransaction(txn)
                if (matchPendingPay(txn.copy(id = id))) return IngestResult.Skipped
                if (r.type == TxnType.DEBIT) checkBudgetAlert()
                IngestResult.Inserted(txn.copy(id = id))
            }
            is UpiNotificationParser.Result.Unclear -> {
                val body = listOf(title, text).filter { it.isNotBlank() }.joinToString(" · ")
                if (dao.countPending(body, timestamp) > 0) return IngestResult.Skipped
                IngestResult.NeedsReview(
                    dao.insertPending(
                        PendingSmsEntity(sender = appName, body = body, receivedAt = timestamp, guessAmountPaise = r.amountPaise, guessMerchant = r.merchant)
                    )
                )
            }
            UpiNotificationParser.Result.NotAPayment -> IngestResult.Skipped
        }
    }

    /** Keeps an account's spending in or out of the budget, past and future. */
    suspend fun setAccountCounted(account: String, counted: Boolean) {
        dao.setAccountCounted(account, counted)
    }

    suspend fun setBudgetAlert(on: Boolean) {
        dao.getBudget()?.let { dao.upsertBudget(it.copy(alertAt80 = on)) }
    }

    suspend fun allTransactions() = dao.allTransactions()

    suspend fun getPending(id: Long) = dao.getPending(id)
    suspend fun dismissPending(id: Long) = dao.dismissPending(id)

    /** Saves a reviewed SMS as a transaction and, if asked, learns the bank's format. */
    suspend fun resolvePending(
        pendingId: Long,
        type: TxnType,
        amountPaise: Long,
        merchant: String,
        category: Category,
        learn: Boolean,
        amountTextInSms: String?,
        merchantTextInSms: String?,
    ) {
        val p = dao.getPending(pendingId) ?: return
        db.withTransaction {
            dao.insertTransaction(
                TransactionEntity(
                    amountPaise = amountPaise,
                    merchant = merchant.ifBlank { category.label },
                    category = category,
                    type = type,
                    timestamp = p.receivedAt,
                    source = TxnSource.SMS,
                    rawSms = p.body,
                    smsSender = p.sender,
                    countInBudget = type == TxnType.DEBIT,
                )
            )
            dao.dismissPending(pendingId)
            if (learn && amountTextInSms != null) {
                SmsTemplates.learn(p.body, amountTextInSms, merchantTextInSms)?.let { pattern ->
                    dao.insertTemplate(
                        SmsTemplateEntity(sender = SmsParser.normalizeSender(p.sender), pattern = pattern, type = type, category = category)
                    )
                }
            }
        }
        if (type == TxnType.DEBIT) checkBudgetAlert()
    }

    // ---------- Sample data ----------

    suspend fun hasData() = dao.countTransactions() > 0

    suspend fun seedSampleData() = SampleData.seed(db, dao)
}

/** How long after starting a UPI payment we wait for the bank to confirm it. */
private const val PAY_WINDOW = 30 * 60 * 1000L
