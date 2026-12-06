package dev.sushnt.splurge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.unit.Dp
import dev.sushnt.splurge.ui.components.GlassHeaderLayout
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.PendingSmsEntity
import dev.sushnt.splurge.data.TxnSource
import dev.sushnt.splurge.data.TxnType
import dev.sushnt.splurge.sms.SmsParser
import dev.sushnt.splurge.ui.Dates
import dev.sushnt.splurge.ui.HomeRoute
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.components.AmountInput
import dev.sushnt.splurge.ui.components.BackButton
import dev.sushnt.splurge.ui.components.CategoryIcon
import dev.sushnt.splurge.ui.components.ContextHeader
import dev.sushnt.splurge.ui.components.DangerButton
import dev.sushnt.splurge.ui.components.DayHeader
import dev.sushnt.splurge.ui.components.DetailRow
import dev.sushnt.splurge.ui.components.GSwitch
import dev.sushnt.splurge.ui.components.IconCircleButton
import dev.sushnt.splurge.ui.components.InlineField
import dev.sushnt.splurge.ui.components.PrimaryButton
import dev.sushnt.splurge.ui.components.ProgressBar
import dev.sushnt.splurge.ui.components.SectionLabel
import dev.sushnt.splurge.ui.components.SegmentedControl
import dev.sushnt.splurge.ui.components.SmallAmountField
import dev.sushnt.splurge.ui.components.TextAction
import dev.sushnt.splurge.ui.components.appear
import dev.sushnt.splurge.ui.components.bottomHairline
import dev.sushnt.splurge.ui.components.topHairline
import dev.sushnt.splurge.ui.goBack
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T

// ---------------------------------------------------------------- Shared bits

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GDatePicker(ts: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = Dates.toPicker(ts))
    val colors = DatePickerDefaults.colors(
        containerColor = G.Card,
        selectedDayContainerColor = G.Accent,
        selectedDayContentColor = G.AccentInk,
        todayDateBorderColor = G.Accent,
        todayContentColor = G.Accent,
        selectedYearContainerColor = G.Accent,
        selectedYearContentColor = G.AccentInk,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextAction("Done", {
                state.selectedDateMillis?.let { onPick(Dates.fromPicker(it, ts)) }
                onDismiss()
            })
        },
        dismissButton = { TextAction("Cancel", onDismiss, color = G.TextSecondary) },
        colors = colors,
    ) {
        DatePicker(state = state, colors = colors)
    }
}

@Composable
private fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().bottomHairline().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = T.Row, color = G.Text)
            if (sub != null) Text(sub, style = T.Caption, color = G.TextSecondary)
        }
        GSwitch(checked, onChange)
    }
}

private fun ordinal(n: Int) = n.toString() + when {
    n in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

// ---------------------------------------------------------------- Budget

@Composable
fun BudgetScreen(vm: MainViewModel, nav: NavHostController) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    var monthly by remember { mutableStateOf(s.budget?.monthlyPaise?.let { Money.toInput(it) } ?: "") }
    val limits = remember { mutableStateMapOf<Category, String>().apply { s.limits.forEach { (c, v) -> put(c, Money.toInput(v)) } } }
    var alert by remember { mutableStateOf(s.budget?.alertAt80 ?: true) }
    var resetDay by remember { mutableIntStateOf(s.budget?.resetDay ?: 1) }
    var dayMenu by remember { mutableStateOf(false) }
    val monthlyPaise = Money.parse(monthly) ?: 0L
    val assigned = limits.values.sumOf { Money.parse(it) ?: 0L }
    val unassigned = monthlyPaise - assigned

    // The header stays pinned; the list scrolls behind it through frosted glass.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().background(G.Ground).imePadding(),
        header = {
            ContextHeader("Budget", leading = { BackButton { nav.goBack() } })
        },
    ) { top ->
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 28.dp, bottom = 24.dp)) {
            item(key = "hero") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp).appear(0),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Monthly budget", style = T.BodyMedium, color = G.TextSecondary)
                    AmountInput(monthly, { monthly = it })
                    Text("${Money.format(s.spentThisPeriod)} spent so far this month", style = T.Caption, color = G.TextSecondary)
                }
            }
            item(key = "limitsHeader") {
                Box(Modifier.padding(top = 28.dp).appear(1)) {
                    DayHeader("Category limits", "${Money.format(assigned, decimals = false)} of ${Money.format(monthlyPaise, decimals = false)}")
                }
            }
            items(Category.spending, key = { it.name }) { c ->
                val spent = s.spentByCategory[c] ?: 0L
                val limit = Money.parse(limits[c] ?: "") ?: 0L
                Row(
                    Modifier.fillMaxWidth().then(if (c != Category.spending.first()) Modifier.topHairline() else Modifier)
                        .padding(vertical = 12.dp).appear(2 + c.ordinal, c.name),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CategoryIcon(c)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(c.label, style = T.Row, color = G.Text)
                            Text("${Money.format(spent, decimals = false)} spent", style = T.Caption, color = if (limit in 1 until spent) G.Negative else G.TextSecondary)
                        }
                        ProgressBar(
                            if (limit > 0) spent.toFloat() / limit else 0f,
                            if (limit in 1 until spent) G.Negative else G.Accent,
                            height = 4.dp,
                        )
                    }
                    SmallAmountField(limits[c] ?: "", { limits[c] = it })
                }
            }
            item(key = "unassigned") {
                Box(Modifier.topHairline()) {
                    DetailRow(
                        if (unassigned >= 0) "Unassigned" else "Limits are over budget by",
                        Money.format(kotlin.math.abs(unassigned)),
                        valueColor = if (unassigned >= 0) G.Text else G.Negative,
                    )
                }
            }
            item(key = "settings") {
                Column(Modifier.padding(top = 28.dp).topHairline()) {
                    SwitchRow("Alert at 80%", "Get a notification before you go over", alert) { alert = it }
                    Box {
                        DetailRow("Resets on", "${ordinal(resetDay)} of every month", onClick = { dayMenu = true })
                        DropdownMenu(dayMenu, { dayMenu = false }, Modifier.background(G.Card)) {
                            listOf(1, 5, 7, 10, 15, 20, 25, 28).forEach { d ->
                                DropdownMenuItem(
                                    text = { Text("${ordinal(d)} of the month", style = T.Body, color = if (d == resetDay) G.Accent else G.Text) },
                                    onClick = { resetDay = d; dayMenu = false },
                                )
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            PrimaryButton("Save budget", enabled = monthlyPaise > 0, onClick = {
                val parsed = limits.mapValues { Money.parse(it.value) ?: 0L }
                vm.run { saveBudget(monthlyPaise, alert, resetDay, parsed) }
                nav.goBack()
            })
        }
    }
}

// ---------------------------------------------------------------- Edit transaction

@Composable
fun EditTransactionScreen(vm: MainViewModel, nav: NavHostController, id: Long) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val t = s.txnById[id]
    LaunchedEffect(t == null) { if (t == null) nav.goBack() }
    if (t == null) return

    var amount by remember(t.id) { mutableStateOf(Money.toInput(t.amountPaise)) }
    var name by remember(t.id) { mutableStateOf(t.merchant) }
    var category by remember(t.id) { mutableStateOf(t.category) }
    var timestamp by remember(t.id) { mutableLongStateOf(t.timestamp) }
    var note by remember(t.id) { mutableStateOf(t.note) }
    var countIn by remember(t.id) { mutableStateOf(t.countInBudget) }
    var transfer by remember(t.id) { mutableStateOf(t.isTransfer) }
    var type by remember(t.id) { mutableStateOf(t.type) }
    var showDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val amountPaise = Money.parse(amount) ?: 0L
    val split = s.isSplit(t)

    fun save() {
        if (amountPaise <= 0) return
        vm.run {
            updateTransaction(
                t.copy(
                    amountPaise = amountPaise,
                    merchant = name.trim().ifBlank { category.label },
                    category = category,
                    timestamp = timestamp,
                    note = note.trim(),
                    type = type,
                    countInBudget = type == TxnType.DEBIT && countIn && !transfer,
                    isTransfer = transfer,
                )
            )
        }
        nav.goBack()
    }

    // The header stays pinned; the list scrolls behind it through frosted glass.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().background(G.Ground).imePadding(),
        header = {
            ContextHeader(
                "Edit transaction",
                leading = { IconCircleButton(Icons.Outlined.Close, "Cancel", { nav.goBack() }) },
                trailing = { TextAction("Save", { save() }, style = T.BodyStrong) },
            )
        },
    ) { top ->
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 28.dp, bottom = 32.dp)) {
            item(key = "hero") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp).appear(0),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Fix a payment that was read the wrong way round, e.g. "Rohan paid you" logged as spending.
                    SegmentedControl(
                        listOf("Money out", "Money in"),
                        if (type == TxnType.DEBIT) 0 else 1,
                        onSelect = { i ->
                            val newType = if (i == 0) TxnType.DEBIT else TxnType.CREDIT
                            if (newType != type) {
                                type = newType
                                category = if (newType == TxnType.CREDIT) Category.INCOME else if (category == Category.INCOME) Category.OTHER else category
                            }
                        },
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    Text("Amount", style = T.BodyMedium, color = G.TextSecondary)
                    AmountInput(amount, { amount = it })
                    Text(
                        if (t.source == TxnSource.SMS) "From your bank SMS · change it if you added a tip" else "Added by you",
                        style = T.Caption, color = G.TextSecondary,
                    )
                    ExpandIn(split && amountPaise != t.amountPaise) {
                        Text("The split will be re-shared equally", style = T.Caption, color = G.Accent)
                    }
                }
            }
            item(key = "fields") {
                Column(Modifier.padding(top = 28.dp).topHairline().appear(1)) {
                    InlineField("Name", name, { name = it }, placeholder = "Merchant or note")
                    DetailRow("Date", Dates.dayTime(timestamp), onClick = { showDate = true })
                    InlineField("Note", note, { note = it }, placeholder = "Add a note")
                }
            }
            item(key = "category") {
                Column(Modifier.padding(top = 28.dp).appear(2), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionLabel("Category")
                    CategoryChips(category, { category = it }, includeIncome = type == TxnType.CREDIT)
                }
            }
            if (type == TxnType.DEBIT) {
                item(key = "switches") {
                    Column(Modifier.padding(top = 20.dp).topHairline().appear(3)) {
                        SwitchRow(
                            "Count toward budget",
                            if (split) "Only your ${Money.format(s.myShare(t))} share counts" else "Include it in this month's spending",
                            countIn && !transfer,
                        ) { countIn = it; if (it) transfer = false }
                        SwitchRow("Not spending", "Mark as a transfer or refund", transfer) { transfer = it }
                    }
                }
            }
            item(key = "delete") {
                DangerButton("Delete transaction", { confirmDelete = true }, Modifier.padding(top = 28.dp).appear(4))
            }
        }
    }

    if (showDate) GDatePicker(timestamp, onPick = { timestamp = it }, onDismiss = { showDate = false })
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = G.Card,
            title = { Text("Delete this transaction?", style = T.Title, color = G.Text) },
            text = {
                Text(
                    if (split) "Its split goes too, so the balances with your friends will change. This can't be undone."
                    else "This can't be undone.",
                    style = T.Body, color = G.TextSecondary,
                )
            },
            confirmButton = {
                TextAction("Delete", {
                    confirmDelete = false
                    vm.run { deleteTransaction(t.id) }
                    nav.popBackStack<HomeRoute>(inclusive = false)
                }, color = G.Negative, style = T.BodyStrong)
            },
            dismissButton = { TextAction("Keep it", { confirmDelete = false }, color = G.Text, style = T.BodyStrong) },
        )
    }
}

// ---------------------------------------------------------------- Review an SMS

private val rawAmountRx = Regex("""(?i)(?:rs\.?|inr|usd|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")

@Composable
fun ReviewSmsScreen(vm: MainViewModel, nav: NavHostController, pendingId: Long) {
    val pending by produceState<PendingSmsEntity?>(null, pendingId) { value = vm.repo.getPending(pendingId) }
    // The header stays pinned; the message scrolls behind it through frosted glass.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().background(G.Ground).imePadding(),
        header = { ContextHeader("Review message", leading = { BackButton { nav.goBack() } }) },
    ) { top ->
        val p = pending
        if (p != null) ReviewBody(vm, nav, p, listState, top)
    }
}

@Composable
private fun ReviewBody(vm: MainViewModel, nav: NavHostController, p: PendingSmsEntity, listState: LazyListState, top: Dp) {
    var kind by remember { mutableIntStateOf(0) } // 0 money out, 1 money in, 2 neither
    var amount by remember { mutableStateOf(p.guessAmountPaise?.let { Money.toInput(it) } ?: "") }
    var name by remember { mutableStateOf(p.guessMerchant ?: "") }
    var category by remember { mutableStateOf(SmsParser.categoryFor(p.guessMerchant ?: "", p.body)) }
    var learn by remember { mutableStateOf(true) }
    val amountPaise = Money.parse(amount) ?: 0L

    val rawAmount = rawAmountRx.find(p.body)?.groups?.get(1)
    val nameAt = if (name.length >= 2) p.body.indexOf(name, ignoreCase = true) else -1
    val highlighted = buildAnnotatedString {
        append(p.body)
        val style = SpanStyle(background = G.AccentWash, color = G.Text)
        rawAmount?.let { addStyle(style, it.range.first, it.range.last + 1) }
        if (nameAt >= 0) addStyle(style, nameAt, nameAt + name.length)
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 28.dp, bottom = 24.dp)) {
            item(key = "intro") {
                Column(Modifier.appear(0), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("We couldn't read this one. Check our guess and we'll learn this format.", style = T.Body, color = G.TextSecondary)
                    Column(
                        Modifier.fillMaxWidth().background(G.Card, RoundedCornerShape(16.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("From ${p.sender} · ${Dates.dayTime(p.receivedAt)}", style = T.CaptionStrong, color = G.TextTertiary)
                        Text(highlighted, style = T.Mono, color = G.Text)
                    }
                }
            }
            item(key = "kind") {
                Column(Modifier.padding(top = 28.dp).appear(1), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("This message is")
                    SegmentedControl(listOf("Money out", "Money in", "Neither"), kind, { kind = it })
                }
            }
            item(key = "fields") {
                ExpandIn(kind != 2) {
                    Column(Modifier.padding(top = 28.dp)) {
                        Column(Modifier.topHairline()) {
                            InlineField("Amount", amount, { amount = Money.sanitizeInput(it) }, placeholder = "0.00", keyboardType = KeyboardType.Decimal)
                            InlineField("Name", name, { name = it }, placeholder = "Who was it?")
                        }
                        if (kind == 0) {
                            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SectionLabel("Category")
                                CategoryChips(category, { category = it })
                            }
                        }
                        Column(Modifier.padding(top = 12.dp).topHairline()) {
                            SwitchRow("Learn this format", "Read future ${p.sender} messages the same way", learn) { learn = it }
                        }
                    }
                }
            }
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            PrimaryButton(
                text = if (kind == 2) "Not a transaction" else "Save transaction",
                enabled = kind == 2 || amountPaise > 0,
                onClick = {
                    if (kind == 2) {
                        vm.run { dismissPending(p.id) }
                    } else {
                        // Learn from the exact text in the SMS, so the pattern matches next time.
                        val amountInSms = when {
                            rawAmount != null && Money.parse(rawAmount.value) == amountPaise -> rawAmount.value
                            amount.isNotEmpty() && p.body.contains(amount) -> amount
                            else -> null
                        }
                        val merchantInSms = if (nameAt >= 0) p.body.substring(nameAt, nameAt + name.length) else null
                        val type = if (kind == 0) TxnType.DEBIT else TxnType.CREDIT
                        vm.run {
                            resolvePending(
                                p.id, type, amountPaise, name,
                                if (type == TxnType.CREDIT) Category.INCOME else category,
                                learn, amountInSms, merchantInSms,
                            )
                        }
                    }
                    nav.goBack()
                },
            )
        }
    }
}
