package dev.sushnt.splurge.ui.screens

import android.content.Intent
import dev.sushnt.splurge.ui.components.GlassHeaderLayout
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.TxnSource
import dev.sushnt.splurge.data.TxnType
import dev.sushnt.splurge.data.initialsOf
import dev.sushnt.splurge.ui.Dates
import dev.sushnt.splurge.ui.EditTxnRoute
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.PersonRoute
import dev.sushnt.splurge.ui.SplitRoute
import dev.sushnt.splurge.ui.TxnRoute
import dev.sushnt.splurge.ui.components.AnimatedMoney
import dev.sushnt.splurge.ui.components.Glow
import dev.sushnt.splurge.ui.components.pageGlow
import dev.sushnt.splurge.ui.components.Avatar
import dev.sushnt.splurge.ui.components.BackButton
import dev.sushnt.splurge.ui.components.CategoryIcon
import dev.sushnt.splurge.ui.components.ContextHeader
import dev.sushnt.splurge.ui.components.DayHeader
import dev.sushnt.splurge.ui.components.DetailRow
import dev.sushnt.splurge.ui.components.HeroAmount
import dev.sushnt.splurge.ui.components.IconCircleButton
import dev.sushnt.splurge.ui.components.ListRow
import dev.sushnt.splurge.ui.components.PrimaryButton
import dev.sushnt.splurge.ui.components.SecondaryButton
import dev.sushnt.splurge.ui.components.SectionLabel
import dev.sushnt.splurge.ui.components.SmallPill
import dev.sushnt.splurge.ui.components.SuccessCheck
import dev.sushnt.splurge.ui.components.TextAction
import dev.sushnt.splurge.ui.components.appear
import dev.sushnt.splurge.ui.components.bottomHairline
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.components.topHairline
import dev.sushnt.splurge.ui.goBack
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlin.math.abs

@Composable
private fun bottomSpace() = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 32.dp

// ---------------------------------------------------------------- Transaction detail

@Composable
fun TransactionScreen(vm: MainViewModel, nav: NavHostController, id: Long) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val t = s.txnById[id]
    LaunchedEffect(t == null) { if (t == null) nav.goBack() }
    if (t == null) return

    val seen = remember { mutableSetOf<Any>() }
    var smsOpen by remember { mutableStateOf(false) }
    var settleFor by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    val shares = s.sharesByTxn[t.id].orEmpty()
    val split = shares.size > 1
    val payer = t.paidByPersonId?.let { s.peopleById[it] }
    val others = shares.filter { it.personId != null }

    // Blue glow centred behind the amount (green for money in).
    // The header stays pinned; the list scrolls behind it through frosted glass.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().background(G.Ground).pageGlow(if (t.type == TxnType.CREDIT) Glow.Owed else Glow.Spend),
        header = {
            ContextHeader(
                "Transaction",
                leading = { BackButton { nav.goBack() } },
                trailing = { IconCircleButton(Icons.Outlined.Edit, "Edit transaction", { nav.navigate(EditTxnRoute(t.id)) }) },
            )
        },
    ) { top ->
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 32.dp, bottom = bottomSpace())) {
            item(key = "summary") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp).appear(0, "summary", seen),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CategoryIcon(t.category, size = 48.dp, iconSize = 22.dp)
                    Text(t.merchant, style = T.Heading, color = G.Text)
                    val credit = t.type == TxnType.CREDIT
                    HeroAmount(t.amountPaise, color = if (credit) G.Positive else G.Text, sign = if (credit) "+" else "", prefixColor = if (credit) G.Positive else G.TextTertiary)
                    Text(Dates.full(t.timestamp), style = T.Caption, color = G.TextSecondary)
                }
            }
            item(key = "details") {
                Column(Modifier.padding(top = 28.dp).topHairline().appear(1, "details", seen)) {
                    DetailRow("Category", t.category.label)
                    DetailRow("Paid with", t.account ?: if (t.source == TxnSource.MANUAL) "Added by you" else "Bank account")
                    if (payer != null) DetailRow("Paid by", payer.name)
                    if (split) DetailRow("Your share", Money.format(s.myShare(t)), valueStyle = T.BodyStrong)
                    if (t.isTransfer) DetailRow("Counted as", "Not spending")
                    else if (!t.countInBudget && t.type == TxnType.DEBIT) DetailRow("Budget", "Not counted")
                    if (t.note.isNotBlank()) DetailRow("Note", t.note)
                    t.reference?.let { DetailRow("Reference", it, valueStyle = T.Mono, valueColor = G.TextSecondary) }
                }
            }
            t.rawSms?.let { raw ->
                item(key = "sms") {
                    val rot by animateFloatAsState(if (smsOpen) 180f else 0f, spring(dampingRatio = 0.7f), label = "chev")
                    Column(
                        Modifier.padding(top = 20.dp).fillMaxWidth()
                            .border(1.dp, G.Hairline, RoundedCornerShape(14.dp))
                            .bounceClick(pressedScale = 0.98f) { smsOpen = !smsOpen }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .appear(2, "sms", seen),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Sms, null, tint = G.TextSecondary, modifier = Modifier.size(15.dp))
                            Text("Original SMS", style = T.BodyMedium, color = G.TextSecondary, modifier = Modifier.weight(1f))
                            Icon(Icons.Outlined.ExpandMore, null, tint = G.TextTertiary, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rot })
                        }
                        AnimatedVisibility(
                            smsOpen,
                            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 400f)) + fadeIn(),
                            exit = shrinkVertically(tween(200)) + fadeOut(tween(120)),
                        ) {
                            Text(raw, style = T.Mono, color = G.TextSecondary, modifier = Modifier.padding(top = 10.dp))
                        }
                    }
                }
            }
            if (t.type == TxnType.DEBIT) {
                item(key = "split") {
                    Column(Modifier.padding(top = 28.dp).appear(3, "split", seen), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionLabel(if (split) "Split with" else "Split")
                            if (split) TextAction("Edit split", { nav.navigate(SplitRoute(t.id)) })
                        }
                        if (!split) {
                            Row(
                                Modifier.fillMaxWidth().border(1.dp, G.Hairline, RoundedCornerShape(16.dp)).padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(Modifier.size(36.dp).background(G.Card, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.PersonAdd, null, tint = G.TextSecondary, modifier = Modifier.size(16.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Only you paid for this", style = T.BodyMedium, color = G.Text)
                                    Text("Shared it with someone? Split it and we'll track who owes what.", style = T.Caption, color = G.TextSecondary)
                                }
                            }
                        } else {
                            if (payer != null) {
                                val mine = s.myShare(t)
                                ListRow(
                                    title = payer.name,
                                    subtitle = "You owe ${Money.format(mine)}",
                                    subtitleColor = G.Negative,
                                    modifier = Modifier.bottomHairline(),
                                    onClick = { nav.navigate(PersonRoute(payer.id)) },
                                    leading = { Avatar(initialsOf(payer.name)) },
                                ) { SmallPill("Pay") { settleFor = payer.id to mine } }
                            } else {
                                others.forEach { sh ->
                                    val p = sh.personId?.let { pid -> s.peopleById[pid] } ?: return@forEach
                                    val pct = if (t.amountPaise > 0) (sh.amountPaise * 100 / t.amountPaise) else 0
                                    ListRow(
                                        title = p.name,
                                        subtitle = "Owes you ${Money.format(sh.amountPaise)}",
                                        subtitleColor = G.Positive,
                                        modifier = Modifier.bottomHairline(),
                                        onClick = { nav.navigate(PersonRoute(p.id)) },
                                        leading = { Avatar(initialsOf(p.name)) },
                                    ) {
                                        Box(Modifier.background(G.Raised, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                            Text("$pct%", style = T.Caption, color = G.TextSecondary)
                                        }
                                        if (s.balanceOf(p.id) > 0) SmallPill("Settle") { settleFor = p.id to sh.amountPaise }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!split) {
                    item(key = "cta") {
                        PrimaryButton("Split this expense", { nav.navigate(SplitRoute(t.id)) }, Modifier.padding(top = 28.dp).appear(4, "cta", seen))
                    }
                }
            }
        }
    }
    settleFor?.let { (pid, amount) -> SettleUpSheet(vm, s, pid, presetPaise = amount) { settleFor = null } }
}

// ---------------------------------------------------------------- Person ledger

@Composable
fun PersonLedgerScreen(vm: MainViewModel, nav: NavHostController, personId: Long) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val p = s.peopleById[personId] ?: return
    val seen = remember { mutableSetOf<Any>() }
    var settle by remember { mutableStateOf(false) }
    var remind by remember { mutableStateOf(false) }
    val bal = s.balanceOf(personId)
    val history = s.historyFor(personId)
    val sharedCount = history.count { !it.isSettlement }

    // The header stays pinned; the list scrolls behind it through frosted glass.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().background(G.Ground),
        header = {
            ContextHeader(p.name, leading = { BackButton { nav.goBack() } })
        },
    ) { top ->
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 32.dp, bottom = bottomSpace())) {
            item(key = "hero") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp).appear(0, "hero", seen),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Avatar(initialsOf(p.name), size = 48.dp, style = T.BodyStrong)
                    Text(
                        when { bal > 0 -> "Owes you"; bal < 0 -> "You owe"; else -> "All square" },
                        style = T.BodyMedium, color = G.TextSecondary,
                    )
                    val c = when { bal > 0 -> G.Positive; bal < 0 -> G.Negative; else -> G.Text }
                    HeroAmount(abs(bal), color = c, sign = when { bal > 0 -> "+"; bal < 0 -> "-"; else -> "" }, prefixColor = if (bal == 0L) G.TextTertiary else c)
                    Text(
                        "Across $sharedCount shared ${if (sharedCount == 1) "expense" else "expenses"}",
                        style = T.Caption, color = G.TextSecondary,
                    )
                }
            }
            item(key = "actions") {
                Row(Modifier.padding(top = 28.dp).appear(1, "actions", seen), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (bal != 0L) PrimaryButton(if (bal > 0) "Settle up" else "Pay back", { settle = true }, Modifier.weight(1f))
                    if (bal > 0) SecondaryButton("Remind", { remind = true }, Modifier.weight(1f))
                }
            }
            item(key = "historyHeader") {
                Box(Modifier.padding(top = 28.dp).appear(2, "historyHeader", seen)) {
                    DayHeader("History", Money.format(bal, showSign = true))
                }
            }
            if (history.isEmpty()) {
                item(key = "nohistory") {
                    Text("Nothing shared with ${p.name.substringBefore(' ')} yet.", style = T.Body, color = G.TextSecondary, modifier = Modifier.padding(vertical = 20.dp))
                }
            }
            itemsIndexed(history, key = { i, e -> "${e.transactionId ?: "s"}-${e.timestamp}-$i" }) { i, e ->
                Box(Modifier.animateItem().appear(3 + i, "h-$i-${e.timestamp}", seen)) {
                    ListRow(
                        title = e.title,
                        subtitle = "${Dates.shortDay(e.timestamp)} · ${e.subtitle}",
                        divider = i > 0,
                        onClick = e.transactionId?.let { tid -> { nav.navigate(TxnRoute(tid)) } },
                        leading = {
                            if (e.isSettlement) {
                                Box(Modifier.size(36.dp).background(G.PositiveWash, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Check, null, tint = G.Positive, modifier = Modifier.size(16.dp))
                                }
                            } else e.category?.let { CategoryIcon(it) }
                        },
                    ) {
                        Text(
                            Money.format(e.delta, showSign = true),
                            style = T.Row,
                            color = if (e.isSettlement) G.TextSecondary else if (e.delta > 0) G.Positive else G.Negative,
                        )
                    }
                }
            }
        }
    }
    if (settle) SettleUpSheet(vm, s, personId) { settle = false }
    if (remind) RemindSheet(s, personId) { remind = false }
}

// ---------------------------------------------------------------- Split saved

@Composable
fun SplitDoneScreen(vm: MainViewModel, nav: NavHostController, txnId: Long) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val t = s.txnById[txnId] ?: return
    val context = LocalContext.current
    val shares = s.sharesByTxn[t.id].orEmpty()
    val others = shares.filter { it.personId != null }
    val payer = t.paidByPersonId?.let { s.peopleById[it] }

    Column(
        Modifier.fillMaxSize().background(G.Ground).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SuccessCheck()
                Spacer(Modifier.height(8.dp))
                Text("Split saved", style = T.Heading, color = G.Text, modifier = Modifier.appear(1))
                Text(
                    "${t.merchant} · ${Money.format(t.amountPaise)} split ${shares.size} ways",
                    style = T.BodyMedium, color = G.TextSecondary, modifier = Modifier.appear(2),
                )
            }
            Column(Modifier.padding(top = 28.dp).topHairline()) {
                if (payer != null) {
                    Box(Modifier.appear(3)) {
                        ListRow(
                            title = payer.name, subtitle = "You now owe ${Money.format(-s.balanceOf(payer.id))} in total",
                            modifier = Modifier.bottomHairline(), leading = { Avatar(initialsOf(payer.name)) },
                        ) { AnimatedMoney(-s.myShare(t), T.Row, G.Negative, showSign = true) }
                    }
                } else {
                    others.forEachIndexed { i, sh ->
                        val p = sh.personId?.let { pid -> s.peopleById[pid] } ?: return@forEachIndexed
                        Box(Modifier.appear(3 + i)) {
                            ListRow(
                                title = p.name,
                                subtitle = "Now owes you ${Money.format(s.balanceOf(p.id))} in total",
                                modifier = Modifier.bottomHairline(),
                                leading = { Avatar(initialsOf(p.name)) },
                            ) { AnimatedMoney(sh.amountPaise, T.Row, G.Positive, showSign = true) }
                        }
                    }
                }
                Box(Modifier.appear(4 + others.size)) {
                    DetailRow("Your share", Money.format(s.myShare(t)), valueStyle = T.BodyStrong)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (payer == null && others.isNotEmpty()) {
                SecondaryButton("Let them know", {
                    val lines = others.mapNotNull { sh -> sh.personId?.let { pid -> s.peopleById[pid] }?.let { "${it.name.substringBefore(' ')}: ${Money.format(sh.amountPaise)}" } }
                    val text = "Split ${t.merchant} (${Money.format(t.amountPaise)}):\n" + lines.joinToString("\n") + "\nThanks!"
                    context.startActivity(
                        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Let them know")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                })
            }
            PrimaryButton("Done", { nav.goBack() })
        }
    }
}
