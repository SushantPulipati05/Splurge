package dev.sushnt.splurge.ui.screens

import androidx.compose.animation.AnimatedContent
import dev.sushnt.splurge.ui.components.GlassHeaderLayout
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.SplurgeRepository
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.Snapshot
import dev.sushnt.splurge.data.TransactionEntity
import dev.sushnt.splurge.data.TxnSource
import dev.sushnt.splurge.data.initialsOf
import dev.sushnt.splurge.data.splitEqually
import dev.sushnt.splurge.sms.SmsParser
import dev.sushnt.splurge.ui.Dates
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.SplitDoneRoute
import dev.sushnt.splurge.ui.SplitRoute
import dev.sushnt.splurge.ui.components.AmountInput
import dev.sushnt.splurge.ui.components.AnimatedMoney
import dev.sushnt.splurge.ui.components.Avatar
import dev.sushnt.splurge.ui.components.CategoryIcon
import dev.sushnt.splurge.ui.components.Chip
import dev.sushnt.splurge.ui.components.ContextHeader
import dev.sushnt.splurge.ui.components.DetailRow
import dev.sushnt.splurge.ui.components.IconCircleButton
import dev.sushnt.splurge.ui.components.InlineField
import dev.sushnt.splurge.ui.components.ListRow
import dev.sushnt.splurge.ui.components.PrimaryButton
import dev.sushnt.splurge.ui.components.SectionLabel
import dev.sushnt.splurge.ui.components.SegmentedControl
import dev.sushnt.splurge.ui.components.SmallAmountField
import dev.sushnt.splurge.ui.components.TextAction
import dev.sushnt.splurge.ui.components.appear
import dev.sushnt.splurge.ui.components.bottomHairline
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.components.topHairline
import dev.sushnt.splurge.ui.goBack
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "You" in the participant list. Real people use their database id. */
const val YOU = -1L

private fun Long.orNullIfYou(): Long? = if (this == YOU) null else this

enum class SplitMode(val label: String) { EQUAL("Equally"), EXACT("Exact"), PERCENT("Percent") }

/** Holds the Add expense / Split expense form. Survives rotation and the people picker. */
class ExpenseEditorViewModel(
    private val repo: SplurgeRepository,
    val existingId: Long?,
    defaultMode: SplitMode = SplitMode.EQUAL,
) : ViewModel() {
    var existing by mutableStateOf<TransactionEntity?>(null)
        private set
    var loaded by mutableStateOf(existingId == null)
        private set
    var amountText by mutableStateOf("")
    var description by mutableStateOf("")
        private set
    var category by mutableStateOf(Category.OTHER)
        private set
    private var categoryTouched = false
    var timestamp by mutableLongStateOf(System.currentTimeMillis())
    var paidBy by mutableStateOf<Long?>(null)
        private set
    val people = mutableStateListOf(YOU)
    var mode by mutableStateOf(defaultMode)
        private set
    val exact = mutableStateMapOf<Long, String>()
    val percent = mutableStateMapOf<Long, String>()

    /** Who has had their percentage typed in, oldest first. Those are left alone when others give way. */
    private val percentEdits = mutableListOf<Long>()

    /** Same for exact amounts. */
    private val exactEdits = mutableListOf<Long>()
    var saving by mutableStateOf(false)
        private set

    init {
        if (existingId != null) viewModelScope.launch { load(existingId) }
    }

    private suspend fun load(id: Long) {
        val t = repo.getTransaction(id) ?: return
        existing = t
        paidBy = t.paidByPersonId
        category = t.category
        description = t.merchant
        val sh = repo.sharesFor(id)
        if (sh.size > 1) {
            people.clear()
            people.addAll(sh.map { it.personId ?: YOU }.sortedBy { if (it == YOU) 0 else 1 })
            val equal = splitEqually(t.amountPaise, sh.map { it.personId })
            if (sh.any { equal[it.personId] != it.amountPaise }) {
                mode = SplitMode.EXACT
                sh.forEach { exact[it.personId ?: YOU] = Money.toInput(it.amountPaise) }
            }
        } else {
            t.paidByPersonId?.let { if (it !in people) people.add(it) }
        }
        loaded = true
    }

    val total: Long get() = existing?.amountPaise ?: (Money.parse(amountText) ?: 0L)
    val isSplit: Boolean get() = people.size > 1

    private fun hundredths(text: String?): Long = Money.parse(text ?: "") ?: 0L

    val shares: Map<Long, Long>
        get() = when (mode) {
            SplitMode.EQUAL -> splitEqually(total, people.map { it.orNullIfYou() }).mapKeys { it.key ?: YOU }
            SplitMode.EXACT -> people.associateWith { Money.parse(exact[it] ?: "") ?: 0L }
            SplitMode.PERCENT -> {
                val h = people.associateWith { hundredths(percent[it]) }
                val raw = h.mapValues { (_, v) -> total * v / 10_000 }
                if (h.values.sum() == 10_000L) {
                    val diff = total - raw.values.sum()
                    raw.mapValues { (k, v) -> if (k == YOU) v + diff else v }
                } else raw
            }
        }

    val remaining: Long get() = total - shares.values.sum()
    val remainingPercent: Long get() = 10_000L - people.sumOf { hundredths(percent[it]) }

    val canSave: Boolean
        get() = !saving && loaded && total > 0 &&
            (!isSplit || remaining == 0L) &&
            (paidBy == null || isSplit)

    fun onDescription(v: String) {
        description = v
        if (!categoryTouched && existing == null) {
            val c = SmsParser.categoryFor(v, "")
            if (c != Category.OTHER) category = c
        }
    }

    fun pickCategory(c: Category) {
        category = c
        categoryTouched = true
    }

    fun setPeople(ids: Set<Long>) {
        people.clear()
        people.add(YOU)
        people.addAll(ids.filter { it != YOU })
        paidBy?.let { if (it !in people) people.add(it) }
        resetValues()
    }

    fun setPayer(p: Long?) {
        paidBy = p
        if (p != null && p !in people) {
            people.add(p)
            resetValues()
        }
    }

    fun changeMode(m: SplitMode) {
        mode = m
        resetValues()
    }

    /** Pre-fills Exact and Percent with an equal split, so switching modes never starts from zero. */
    private fun resetValues() {
        exact.clear()
        percent.clear()
        percentEdits.clear()
        exactEdits.clear()
        val eq = splitEqually(total, people.map { it.orNullIfYou() })
        people.forEach { p -> exact[p] = Money.toInput(eq[p.orNullIfYou()] ?: 0L) }
        val eqPct = splitEqually(10_000L, people.map { it.orNullIfYou() })
        people.forEach { p -> percent[p] = Money.toInput(eqPct[p.orNullIfYou()] ?: 0L) }
    }

    /**
     * Sets one person's percentage and moves the others so the total stays at 100%.
     * People you haven't typed a number for give way first; if that's not enough room,
     * everyone else shrinks in proportion. 50/50 → type 70 → the other becomes 30.
     */
    fun setPercent(id: Long, text: String) {
        val typed = hundredths(text)
        val value = typed.coerceIn(0L, 10_000L)
        percent[id] = if (typed > 10_000L) "100" else text
        percentEdits.remove(id)
        percentEdits.add(id)

        val others = people.filter { it != id }
        if (others.isEmpty()) return
        val room = 10_000L - value

        // Give way: people not typed in yet; if everyone has been, the one typed longest ago.
        var flexible = others.filter { it !in percentEdits }
        if (flexible.isEmpty()) flexible = listOfNotNull(percentEdits.firstOrNull { it != id })
        val fixedTotal = (others - flexible.toSet()).sumOf { hundredths(percent[it]) }
        var available = room - fixedTotal
        if (available < 0) {
            // Not enough room even with them at zero: everyone else shrinks together.
            flexible = others
            available = room
        }
        spread(available, flexible).forEach { (p, v) -> percent[p] = Money.toInput(v) }
    }

    /** Shares [amount] between [who], keeping their current proportions (equal if they're all at zero). */
    private fun spread(amount: Long, who: List<Long>): Map<Long, Long> {
        if (who.isEmpty()) return emptyMap()
        val current = who.associateWith { hundredths(percent[it]).coerceAtLeast(0L) }
        val sum = current.values.sum()
        if (sum == 0L) return splitEqually(amount, who.map { it.orNullIfYou() }).mapKeys { it.key ?: YOU }
        val out = current.mapValues { (_, v) -> amount * v / sum }.toMutableMap()
        var leftover = amount - out.values.sum()
        // Hand out the rounding leftovers one hundredth at a time, biggest share first.
        for (p in who.sortedByDescending { current[it] }) {
            if (leftover == 0L) break
            out[p] = out.getValue(p) + 1
            leftover--
        }
        return out
    }

    /**
     * Sets one person's exact amount and moves the others so the shares still add up to the total.
     * Works like [setPercent]: people you haven't typed an amount for give way, sharing the change
     * equally. ₹300 each for 3 → type ₹400 → the other two become ₹250 each.
     * If that's not enough room, everyone else shrinks in proportion.
     */
    fun setExact(id: Long, text: String) {
        val amount = total
        val typed = Money.parse(text) ?: 0L
        if (amount <= 0L) { exact[id] = text; return } // no amount yet: nothing to balance against
        val value = typed.coerceIn(0L, amount)
        exact[id] = if (typed > amount) Money.toInput(amount) else text
        exactEdits.remove(id)
        exactEdits.add(id)

        val others = people.filter { it != id }
        if (others.isEmpty()) return
        val room = amount - value

        var flexible = others.filter { it !in exactEdits }
        if (flexible.isEmpty()) flexible = listOfNotNull(exactEdits.firstOrNull { it != id })
        val fixedTotal = (others - flexible.toSet()).sumOf { Money.parse(exact[it] ?: "") ?: 0L }
        val available = room - fixedTotal
        val result: Map<Long, Long> = if (available >= 0) {
            // The people giving way share what's left equally.
            splitEqually(available, flexible.map { it.orNullIfYou() }).mapKeys { it.key ?: YOU }
        } else {
            // Not enough room even with them at zero: everyone else shrinks together, in proportion.
            spreadBy(room, others) { Money.parse(exact[it] ?: "") ?: 0L }
        }
        result.forEach { (p, v) -> exact[p] = Money.toInput(v) }
    }

    /** Shares [amount] between [who] in proportion to [current] (equally if they're all at zero). */
    private fun spreadBy(amount: Long, who: List<Long>, current: (Long) -> Long): Map<Long, Long> {
        if (who.isEmpty()) return emptyMap()
        val cur = who.associateWith { current(it).coerceAtLeast(0L) }
        val sum = cur.values.sum()
        if (sum == 0L) return splitEqually(amount, who.map { it.orNullIfYou() }).mapKeys { it.key ?: YOU }
        val out = cur.mapValues { (_, v) -> amount * v / sum }.toMutableMap()
        var leftover = amount - out.values.sum()
        for (p in who.sortedByDescending { cur[it] }) {
            if (leftover == 0L) break
            out[p] = out.getValue(p) + 1
            leftover--
        }
        return out
    }

    fun splitRestEqually() {
        val rem = remaining
        if (rem <= 0 || mode != SplitMode.EXACT) return
        val extra = splitEqually(rem, people.map { it.orNullIfYou() })
        people.forEach { p ->
            val cur = Money.parse(exact[p] ?: "") ?: 0L
            exact[p] = Money.toInput(cur + (extra[p.orNullIfYou()] ?: 0L))
        }
    }

    fun save(onSaved: (Long) -> Unit) {
        if (!canSave) return
        saving = true
        val map: Map<Long?, Long>? = if (isSplit) shares.mapKeys { it.key.orNullIfYou() } else null
        viewModelScope.launch {
            val ex = existing
            val id = if (ex == null) {
                repo.addExpense(total, description.trim(), category, timestamp, paidBy, map)
            } else {
                repo.saveSplit(ex.id, map, paidBy)
                ex.id
            }
            onSaved(id)
        }
    }
}

/** Add expense (existingTxnId = null) and Split an existing expense share this screen. */
@Composable
fun ExpenseEditorScreen(vm: MainViewModel, nav: NavHostController, existingTxnId: Long?) {
    val ed: ExpenseEditorViewModel = viewModel(
        key = "editor-$existingTxnId",
        factory = viewModelFactory { initializer { ExpenseEditorViewModel(vm.repo, existingTxnId, SplitMode.entries.firstOrNull { it.name == vm.container.prefs.defaultSplit } ?: SplitMode.EQUAL) } },
    )
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: Snapshot.Empty
    var showPicker by remember { mutableStateOf(false) }
    var showPayer by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val adding = existingTxnId == null

    LaunchedEffect(Unit) {
        if (adding) {
            delay(450) // let the slide-up finish first
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }

    fun nameOf(id: Long): String = if (id == YOU) "You" else s.peopleById[id]?.name ?: "Someone"

    // The header stays pinned; the list scrolls behind it through frosted glass.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().background(G.Ground).imePadding(),
        header = {
            ContextHeader(
                if (adding) "Add expense" else "Split expense",
                leading = { IconCircleButton(Icons.Outlined.Close, "Close", { nav.goBack() }) },
            )
        },
    ) { top ->
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 28.dp, bottom = 24.dp)) {
            if (adding) {
                item(key = "amount") {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp).appear(0),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Amount", style = T.BodyMedium, color = G.TextSecondary)
                        AmountInput(ed.amountText, { ed.amountText = it }, focusRequester = focus)
                        val summary = when {
                            !ed.isSplit -> "Just for you"
                            ed.mode == SplitMode.EQUAL && ed.total > 0 ->
                                "Split ${ed.people.size} ways · ${Money.format(ed.shares[YOU] ?: 0L)} each"
                            else -> "Split ${ed.people.size} ways"
                        }
                        AnimatedContent(
                            targetState = summary,
                            transitionSpec = {
                                (slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(220))) togetherWith
                                    (slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(120)))
                            },
                            label = "summary",
                        ) { Text(it, style = T.Caption, color = G.TextSecondary) }
                    }
                }
                item(key = "fields") {
                    Column(Modifier.padding(top = 28.dp).topHairline().appear(1)) {
                        InlineField("Description", ed.description, ed::onDescription, placeholder = "What was it for?")
                        DetailRow("Date", Dates.dayTime(ed.timestamp), onClick = { showDate = true })
                    }
                }
                item(key = "category") {
                    Column(Modifier.padding(top = 28.dp).appear(2), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionLabel("Category")
                        CategoryChips(ed.category, ed::pickCategory)
                    }
                }
            } else {
                item(key = "locked") {
                    val t = ed.existing
                    Row(
                        Modifier.fillMaxWidth().appear(0).background(G.Card, RoundedCornerShape(16.dp)).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (t != null) CategoryIcon(t.category)
                        Column(Modifier.weight(1f)) {
                            Text(t?.merchant ?: " ", style = T.Row, color = G.Text)
                            Text(t?.let { listOfNotNull(Dates.shortDay(it.timestamp), it.account).joinToString(" · ") } ?: "", style = T.Caption, color = G.TextSecondary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Money.format(ed.total), style = T.HeroSmall, color = G.Text)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Outlined.Lock, null, tint = G.TextTertiary, modifier = Modifier.size(11.dp))
                                Text(if (t?.source == TxnSource.SMS) "From SMS" else "Saved", style = T.Caption, color = G.TextTertiary)
                            }
                        }
                    }
                }
            }
            item(key = "payer") {
                PayerPicker(ed, ::nameOf, onSomeoneElse = { showPayer = true }, modifier = Modifier.padding(top = 28.dp).appear(3))
            }
            item(key = "split") {
                Column(Modifier.padding(top = 28.dp).appear(4), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Split with")
                        TextAction(if (ed.isSplit) "Edit people" else "Add people", { showPicker = true })
                    }
                    ExpandIn(!ed.isSplit) {
                        Row(
                            Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f) { showPicker = true }
                                .border(1.dp, G.Hairline, RoundedCornerShape(16.dp)).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(36.dp).background(G.Card, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.PersonAdd, null, tint = G.TextSecondary, modifier = Modifier.size(16.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Just you", style = T.BodyMedium, color = G.Text)
                                Text("Shared it? Add the people you split it with.", style = T.Caption, color = G.TextSecondary)
                            }
                        }
                    }
                    ExpandIn(ed.isSplit) {
                        Column {
                            SegmentedControl(SplitMode.entries.map { it.label }, ed.mode.ordinal, { ed.changeMode(SplitMode.entries[it]) })
                            Column(Modifier.padding(top = 8.dp)) {
                                ed.people.forEachIndexed { i, id ->
                                    ParticipantRow(ed, s, id, nameOf(id), divider = i > 0)
                                }
                            }
                        }
                    }
                    ExpandIn(ed.isSplit && ed.total > 0 && (ed.remaining != 0L || (ed.mode == SplitMode.PERCENT && ed.remainingPercent != 0L))) {
                        RemainingBanner(ed)
                    }
                }
            }
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            PrimaryButton(
                text = if (adding) "Save expense" else "Save split",
                enabled = ed.canSave,
                onClick = {
                    ed.save { id ->
                        if (!adding && ed.isSplit) {
                            nav.navigate(SplitDoneRoute(id)) { popUpTo<SplitRoute> { inclusive = true } }
                        } else nav.goBack()
                    }
                },
            )
        }
    }

    if (showPicker) {
        PeoplePickerSheet(
            vm = vm, s = s,
            initial = ed.people.filter { it != YOU }.toSet(),
            onDone = { ed.setPeople(it) },
            onDismiss = { showPicker = false },
        )
    }
    if (showPayer) {
        PaidBySheet(
            s = s,
            current = ed.paidBy,
            preview = { choice ->
                if (choice == null || ed.total <= 0) null else {
                    val n = ed.people.size + if (choice in ed.people) 0 else 1
                    val first = nameOf(choice).substringBefore(' ')
                    "$first paid ${Money.format(ed.total)}. You'll owe $first about ${Money.format(ed.total / n)}."
                }
            },
            onPick = { ed.setPayer(it) },
            onDismiss = { showPayer = false },
        )
    }
    if (showDate) {
        GDatePicker(ed.timestamp, onPick = { ed.timestamp = it }, onDismiss = { showDate = false })
    }
}

/** "Who paid?": You, the people in the split, or anyone else from your friends. */
@Composable
private fun PayerPicker(ed: ExpenseEditorViewModel, nameOf: (Long) -> String, onSomeoneElse: () -> Unit, modifier: Modifier = Modifier) {
    val payer = ed.paidBy
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel("Who paid?")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("You", payer == null, { ed.setPayer(null) })
            ed.people.filter { it != YOU }.forEach { id ->
                Chip(nameOf(id).substringBefore(' '), payer == id, { ed.setPayer(id) })
            }
            Chip("Someone else…", false, onSomeoneElse)
        }
        val first = payer?.let { nameOf(it).substringBefore(' ') }
        val mine = ed.shares[YOU] ?: 0L
        val hint = when {
            payer == null && ed.isSplit -> "You paid. The others will owe you their share."
            payer == null -> "You paid for this."
            ed.total <= 0L -> "$first paid for this."
            else -> "$first paid ${Money.format(ed.total)}. You'll owe $first ${Money.format(mine)}."
        }
        AnimatedContent(
            targetState = hint,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
            label = "payerHint",
        ) { Text(it, style = T.Caption, color = if (payer == null) G.TextSecondary else G.Negative) }
    }
}

@Composable
private fun ParticipantRow(ed: ExpenseEditorViewModel, s: Snapshot, id: Long, name: String, divider: Boolean) {
    val share = ed.shares[id] ?: 0L
    val payer = ed.paidBy
    val payerFirst = payer?.let { s.peopleById[it]?.name?.substringBefore(' ') }
    val subtitle = when {
        id == YOU && payer == null -> "Paid"
        id == payer -> "Paid ${Money.format(ed.total)}"
        id == YOU -> "Will owe $payerFirst"
        payer == null -> "Will owe you"
        else -> null
    }
    val subColor = when {
        id == YOU && payer != null -> G.Negative
        id != YOU && payer == null -> G.Positive
        else -> G.TextSecondary
    }
    ListRow(
        title = name,
        subtitle = subtitle,
        subtitleColor = subColor,
        divider = divider,
        leading = { Avatar(if (id == YOU) "You" else initialsOf(name), highlighted = id == YOU) },
    ) {
        when (ed.mode) {
            SplitMode.EQUAL -> AnimatedMoney(share, T.Row, G.Text)
            SplitMode.EXACT -> SmallAmountField(ed.exact[id] ?: "", { ed.setExact(id, it) })
            SplitMode.PERCENT -> Column(horizontalAlignment = Alignment.End) {
                SmallAmountField(ed.percent[id] ?: "", { ed.setPercent(id, it) }, prefix = "", suffix = "%")
                Text(Money.format(share), style = T.Caption, color = G.TextTertiary)
            }
        }
    }
}

@Composable
private fun RemainingBanner(ed: ExpenseEditorViewModel) {
    val percentMode = ed.mode == SplitMode.PERCENT
    val rem = ed.remaining
    val text = when {
        percentMode && ed.remainingPercent > 0 -> "${Money.toInput(ed.remainingPercent)}% left to assign"
        percentMode && ed.remainingPercent < 0 -> "${Money.toInput(-ed.remainingPercent)}% too much"
        rem > 0 -> "${Money.format(rem)} left to assign"
        else -> "${Money.format(-rem)} too much"
    }
    Row(
        Modifier.fillMaxWidth().background(G.NegativeWash, RoundedCornerShape(16.dp)).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.ErrorOutline, null, tint = G.Negative, modifier = Modifier.size(16.dp))
        Text(text, style = T.BodyMedium, color = G.Negative, modifier = Modifier.weight(1f))
        if (ed.mode == SplitMode.EXACT && rem > 0) TextAction("Split rest equally", ed::splitRestEqually, color = G.Text)
        else TextAction("Reset", { ed.changeMode(SplitMode.EQUAL) }, color = G.Text)
    }
}
