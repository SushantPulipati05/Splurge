package dev.sushnt.splurge.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import androidx.compose.runtime.produceState
import dev.sushnt.splurge.ui.components.AppTour
import dev.sushnt.splurge.ui.components.LocalTour
import dev.sushnt.splurge.ui.components.TourController
import dev.sushnt.splurge.ui.components.TourOverlay
import dev.sushnt.splurge.ui.components.tourTarget
import androidx.compose.material.icons.outlined.Person
import dev.sushnt.splurge.ui.AccountsRoute
import dev.sushnt.splurge.ui.WelcomeRoute
import dev.sushnt.splurge.container
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.sushnt.splurge.sms.BackgroundAccess
import dev.sushnt.splurge.sms.UpiNotificationListener
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import dev.sushnt.splurge.ui.components.Glow
import dev.sushnt.splurge.ui.components.glowCard
import dev.sushnt.splurge.ui.components.pageGlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.ui.components.GlassHeaderLayout
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.Snapshot
import dev.sushnt.splurge.data.TransactionEntity
import dev.sushnt.splurge.data.TxnType
import dev.sushnt.splurge.data.initialsOf
import dev.sushnt.splurge.ui.AddExpenseRoute
import dev.sushnt.splurge.ui.BudgetRoute
import dev.sushnt.splurge.ui.Dates
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.OpenRequest
import dev.sushnt.splurge.ui.PersonRoute
import dev.sushnt.splurge.ui.ReviewRoute
import dev.sushnt.splurge.ui.SplitRoute
import dev.sushnt.splurge.ui.TxnRoute
import dev.sushnt.splurge.ui.components.AmountColumn
import dev.sushnt.splurge.ui.components.AnimatedMoney
import dev.sushnt.splurge.ui.components.Avatar
import dev.sushnt.splurge.ui.components.Banner
import dev.sushnt.splurge.ui.components.CategoryIcon
import dev.sushnt.splurge.ui.components.Chip
import dev.sushnt.splurge.ui.components.DayHeader
import dev.sushnt.splurge.ui.components.EmptyState
import dev.sushnt.splurge.ui.components.HeroAmount
import dev.sushnt.splurge.ui.components.IconCircleButton
import dev.sushnt.splurge.ui.components.ListRow
import dev.sushnt.splurge.ui.components.Motion
import dev.sushnt.splurge.ui.components.ProgressBar
import dev.sushnt.splurge.ui.components.SegmentedControl
import dev.sushnt.splurge.ui.components.SmallPill
import dev.sushnt.splurge.ui.components.TextAction
import dev.sushnt.splurge.ui.components.appear
import dev.sushnt.splurge.ui.components.bottomHairline
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.Geist
import dev.sushnt.splurge.ui.theme.T
import kotlin.math.abs

private val HeaderLabel = TextStyle(fontFamily = Geist, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, letterSpacing = 0.2.sp)

@Composable
fun HomeScreen(vm: MainViewModel, nav: NavHostController) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var iouSide by rememberSaveable { mutableIntStateOf(0) }
    var settleFor by remember { mutableStateOf<Long?>(null) }
    var detectedId by remember { mutableStateOf<Long?>(null) }

    val s = snap
    val prefs = vm.container.prefs
    val tour = remember { TourController() }
    // First time on Home after setting up: start the tour once the screen has settled.
    LaunchedEffect(s != null) {
        if (s != null && !prefs.tourSeen) {
            delay(700)
            tour.start()
        }
    }
    // Each tour stop shows the tab it talks about.
    LaunchedEffect(tour.index) { if (tour.active) tab = AppTour[tour.index].tab }

    // A notification asked to open a transaction: show the "New from SMS" sheet, or its detail.
    LaunchedEffect(vm.openRequest, s) {
        val req = vm.openRequest
        if (req is OpenRequest.Transaction && s != null) {
            val t = s.txnById[req.id]
            if (t?.needsReview == true) detectedId = t.id else if (t != null) nav.navigate(TxnRoute(t.id))
            vm.openRequest = null
        }
    }

    CompositionLocalProvider(LocalTour provides tour) {
    Box(Modifier.fillMaxSize().background(G.Ground)) {
        if (s != null) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    (fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.985f)) togetherWith fadeOut(tween(140))
                },
                label = "tabs",
            ) { t ->
                when (t) {
                    0 -> OverviewTab(
                        s = s,
                        onAdd = { nav.navigate(AddExpenseRoute) },
                        onBudget = { nav.navigate(BudgetRoute) },
                        onIous = { side -> iouSide = side; tab = 1 },
                        onAllTransactions = { tab = 2 },
                        onTxn = { nav.navigate(TxnRoute(it)) },
                        onDetected = { detectedId = it },
                        onReview = { nav.navigate(ReviewRoute(it)) },
                    )
                    1 -> IousTab(
                        s = s,
                        side = iouSide,
                        onSide = { iouSide = it },
                        onAdd = { nav.navigate(AddExpenseRoute) },
                        onPerson = { nav.navigate(PersonRoute(it)) },
                        onSettle = { settleFor = it },
                    )
                    2 -> TransactionsTab(
                        s = s,
                        onAdd = { nav.navigate(AddExpenseRoute) },
                        onTxn = { nav.navigate(TxnRoute(it)) },
                        onReview = { nav.navigate(ReviewRoute(it)) },
                    )
                    else -> ProfileTab(
                        vm = vm,
                        s = s,
                        onBudget = { nav.navigate(BudgetRoute) },
                        onAccounts = { nav.navigate(AccountsRoute) },
                        onSignedOut = { nav.navigate(WelcomeRoute) { popUpTo(nav.graph.id) { inclusive = true } } },
                        onTour = { tour.start() },
                    )
                }
            }
        }
        // Content fades out under the floating tab bar, like iOS.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, G.Ground.copy(alpha = 0.92f)))),
        )
        FloatingTabBar(
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
        )
        TourOverlay(
            tour = tour,
            firstName = vm.container.auth.user?.displayName?.substringBefore(' ')?.takeIf { it.isNotBlank() },
            onFinished = {
                prefs.tourSeen = true
                tab = 0
            },
        )
    }
    }

    if (s != null) {
        settleFor?.let { pid -> SettleUpSheet(vm, s, pid) { settleFor = null } }
        detectedId?.let { id ->
            s.txnById[id]?.let { t ->
                NewDetectedSheet(
                    vm = vm,
                    txn = t,
                    onSplit = { nav.navigate(SplitRoute(id)) },
                    onDismiss = { detectedId = null },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Floating tab bar

private data class TabItem(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("Overview", Icons.Outlined.DonutLarge),
    TabItem("IOUs", Icons.Outlined.Group),
    TabItem("Transactions", Icons.AutoMirrored.Outlined.ReceiptLong),
    TabItem("Profile", Icons.Outlined.Person),
)

@Composable
fun FloatingTabBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(64.dp)
            .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Color(0xF21E2028))
            .border(1.dp, Color(0x14FFFFFF), shape)
            .padding(4.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth / tabs.size
            val x by animateDpAsState(w * selected, Motion.slide, label = "tabIndicator")
            Box(Modifier.offset(x = x).width(w).fillMaxHeight().background(G.AccentWash, RoundedCornerShape(28.dp)))
            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { i, item ->
                    val active = i == selected
                    val color by animateColorAsState(if (active) G.Accent else G.TextSecondary, label = "tabColor")
                    val scale by animateFloatAsState(if (active) 1.08f else 1f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "tabScale")
                    Column(
                        Modifier.weight(1f).fillMaxHeight().tourTarget("tab_$i").bounceClick(pressedScale = 0.9f, haptic = false) {
                            if (!active) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(i)
                            }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(item.icon, null, tint = color, modifier = Modifier.size(20.dp).graphicsLayer { scaleX = scale; scaleY = scale })
                        Spacer(Modifier.height(2.dp))
                        Text(item.label, style = if (active) T.Tab.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) else T.Tab, color = color)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Shared rows

@Composable
private fun listPadding(top: Dp) = PaddingValues(
    start = 20.dp, end = 20.dp,
    top = top + 8.dp,
    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 112.dp,
)

/** Today's date and the time, e.g. "Sun, 6 Dec · 3:26 PM". Ticks over on every new minute. */
@Composable
private fun rememberClock(): String {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(60_000L - value % 60_000L)
        }
    }
    return remember(now / 60_000L) { SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(Date(now)) }
}

/** Spacing around a tab's header inside the glass bar. */
@Composable
private fun TabHeaderBar(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp)) { content() }
}

@Composable
private fun TabHeader(title: String, big: Boolean, onAdd: () -> Unit, addTourKey: String? = null, subtitle: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = if (big) T.Heading else HeaderLabel, color = if (big) G.Text else G.TextSecondary)
            if (subtitle != null) Text(subtitle, style = T.Caption, color = G.TextTertiary)
        }
        Box(if (addTourKey != null) Modifier.tourTarget(addTourKey) else Modifier) {
            IconCircleButton(Icons.Outlined.Add, "Add expense", onAdd, accent = true)
        }
    }
}

/** One transaction row, as on the Stitch screens, with split and payer details. */
@Composable
fun TxnRow(s: Snapshot, t: TransactionEntity, divider: Boolean, onClick: () -> Unit) {
    val shares = s.sharesByTxn[t.id].orEmpty()
    val others = shares.mapNotNull { it.personId }.mapNotNull { s.peopleById[it] }
    val payer = t.paidByPersonId?.let { s.peopleById[it] }
    val subtitle = when {
        t.type == TxnType.CREDIT -> "Received · ${Dates.time(t.timestamp)}"
        payer != null -> "Paid by ${payer.name.substringBefore(' ')}"
        others.size == 1 -> "Split with ${others[0].name.substringBefore(' ')}"
        others.size > 1 -> "Split with ${others.size}"
        else -> Dates.time(t.timestamp)
    }
    val (sub, subColor) = when {
        t.type == TxnType.CREDIT -> null to G.Positive
        payer != null -> "you owe ${Money.format(s.myShare(t))}" to G.Negative
        others.isNotEmpty() -> "+${Money.format(shares.filter { it.personId != null }.sumOf { it.amountPaise })} owed" to G.Positive
        else -> null to G.Positive
    }
    ListRow(
        title = t.merchant,
        subtitle = subtitle,
        divider = divider,
        onClick = onClick,
        leading = { CategoryIcon(t.category) },
    ) {
        AmountColumn(
            amount = if (t.type == TxnType.CREDIT) Money.format(t.amountPaise, showSign = true) else Money.format(t.amountPaise),
            color = if (t.type == TxnType.CREDIT) G.Positive else G.Text,
            sub = sub,
            subColor = subColor,
        )
    }
}

private data class DayGroup(val label: String, val total: Long, val items: List<TransactionEntity>)

private fun groupByDay(s: Snapshot, txns: List<TransactionEntity>): List<DayGroup> =
    txns.groupBy { Dates.day(it.timestamp) }.map { (label, list) ->
        DayGroup(label, list.filter { s.countsAsSpending(it) }.sumOf { s.myShare(it) }, list)
    }

// ---------------------------------------------------------------- Overview

@Composable
private fun OverviewTab(
    s: Snapshot,
    onAdd: () -> Unit,
    onBudget: () -> Unit,
    onIous: (side: Int) -> Unit,
    onAllTransactions: () -> Unit,
    onTxn: (Long) -> Unit,
    onDetected: (Long) -> Unit,
    onReview: (Long) -> Unit,
) {
    val seen = remember { mutableSetOf<Any>() }
    val context = LocalContext.current
    // Checked again every time you come back to the app, e.g. from the settings screen.
    var notifAccess by remember { mutableStateOf(UpiNotificationListener.isEnabled(context)) }
    var bgAllowed by remember { mutableStateOf(BackgroundAccess.isAllowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifAccess = UpiNotificationListener.isEnabled(context)
        bgAllowed = BackgroundAccess.isAllowed(context)
    }
    val showBgBanner = !bgAllowed && context.container.prefs.smsEnabled
    val budget = s.budget?.monthlyPaise ?: 0L
    val spent = s.spentThisPeriod
    val over = budget in 1 until spent
    val recent = s.transactions.take(6)

    // Blue glow from the top right; turns coral and moves to the centre when you go over budget.
    // The header stays pinned; the list scrolls behind it through frosted glass.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().pageGlow(if (over) Glow.Owe else Glow.Spend, x = if (over) 0.5f else 0.85f),
        header = { TabHeaderBar { TabHeader(Dates.monthLabel(), big = false, onAdd = onAdd, addTourKey = "add", subtitle = rememberClock()) } },
    ) { top ->
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = listPadding(top)) {
        item(key = "hero") {
            Column(
                Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 28.dp).appear(1, "hero", seen).tourTarget("hero"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Spent this month", style = T.BodyMedium, color = G.TextSecondary)
                // Profile › Hide amounts on Home: show ₹ •••• until tapped.
                val hidden = remember { context.container.prefs.hideAmounts }
                var revealed by remember { mutableStateOf(false) }
                AnimatedContent(hidden && !revealed, label = "hideAmount") { masked ->
                    if (masked) {
                        Text("₹ ••••", style = T.Hero, color = G.Text, modifier = Modifier.bounceClick { revealed = true })
                    } else {
                        HeroAmount(spent, modifier = if (hidden) Modifier.bounceClick { revealed = false } else Modifier)
                    }
                }
                Column(
                    Modifier.width(208.dp).padding(top = 23.dp).bounceClick(pressedScale = 0.97f, onClick = onBudget),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (budget > 0) {
                        ProgressBar(spent.toFloat() / budget, if (over) G.Negative else G.Accent)
                        Text(
                            if (over) "${Money.format(spent - budget)} over your ${Money.format(budget)} budget"
                            else "${Money.format(budget - spent)} left of ${Money.format(budget)}",
                            style = if (over) T.CaptionStrong else T.Caption,
                            color = if (over) G.Negative else G.TextSecondary,
                        )
                    } else {
                        Text("Set a monthly budget", style = T.CaptionStrong, color = G.Accent)
                    }
                }
            }
        }
        val worst = s.worstOverLimit
        if (worst != null || over) {
            item(key = "over") {
                Box(Modifier.padding(bottom = 28.dp).appear(2, "over", seen)) {
                    Banner(
                        text = if (worst != null) "${worst.first.label} is ${Money.format(worst.second, decimals = false)} over its limit" else "You're over budget",
                        sub = "${s.period.daysLeft} days left this month",
                        action = "Adjust",
                        tone = G.Negative,
                        background = G.NegativeWash,
                        onClick = onBudget,
                        leading = {
                            Box(Modifier.size(36.dp).background(G.Negative.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.WarningAmber, null, tint = G.Negative, modifier = Modifier.size(16.dp))
                            }
                        },
                    )
                }
            }
        }
        val review = s.needsReview
        if (review.isNotEmpty()) {
            item(key = "new") {
                Box(Modifier.padding(bottom = 12.dp).animateItem().appear(3, "new", seen)) {
                    Banner(
                        text = if (review.size == 1) "New payment: ${review[0].merchant}" else "${review.size} new payments",
                        sub = if (review.size == 1) Money.format(review[0].amountPaise) + " · check the category or split it" else "Check the categories or split them",
                        action = "Review",
                        onClick = { onDetected(review[0].id) },
                        leading = {
                            Box(Modifier.size(36.dp).background(G.AccentWash, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Sms, null, tint = G.Accent, modifier = Modifier.size(16.dp))
                            }
                        },
                    )
                }
            }
        }
        if (s.pending.isNotEmpty()) {
            item(key = "pending") {
                Box(Modifier.padding(bottom = 12.dp).animateItem().appear(3, "pending", seen)) {
                    Banner(
                        text = if (s.pending.size == 1) "1 bank message needs a look" else "${s.pending.size} bank messages need a look",
                        action = "Review",
                        onClick = { onReview(s.pending[0].id) },
                    )
                }
            }
        }
        if (!notifAccess) {
            item(key = "notif") {
                Box(Modifier.padding(bottom = 12.dp).animateItem().appear(3, "notif", seen)) {
                    Banner(
                        text = "Catch payments that get no SMS",
                        sub = "Let Splurge read payment notifications from your UPI app",
                        action = "Allow",
                        onClick = { UpiNotificationListener.openSettings(context) },
                    )
                }
            }
        }
        if (showBgBanner) {
            item(key = "background") {
                Box(Modifier.padding(bottom = 12.dp).animateItem().appear(3, "background", seen)) {
                    Banner(
                        text = "Splurge can miss bank SMS",
                        sub = "Your phone stops it running in the background. Allow it so payments show up straight away.",
                        action = "Allow",
                        onClick = { BackgroundAccess.request(context) },
                    )
                }
            }
        }
        if (review.isNotEmpty() || s.pending.isNotEmpty() || !notifAccess || showBgBanner) item(key = "gap") { Spacer(Modifier.height(16.dp)) }
        item(key = "cards") {
            Row(Modifier.padding(bottom = 28.dp).fillMaxWidth().tourTarget("balances").appear(4, "cards", seen), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BalanceCard("Owed to you", s.owedToYou, true, "${s.owedCount} ${if (s.owedCount == 1) "person" else "people"}", Icons.Outlined.ArrowDownward, Modifier.weight(1f)) { onIous(0) }
                BalanceCard("You owe", s.youOwe, false, "${s.oweCount} ${if (s.oweCount == 1) "person" else "people"}", Icons.Outlined.ArrowUpward, Modifier.weight(1f)) { onIous(1) }
            }
        }
        if (recent.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.appear(5, "empty", seen)) {
                    EmptyState(
                        icon = Icons.Outlined.Add,
                        title = "Log your first expense",
                        body = "Add one yourself, or let bank SMS fill this in for you.",
                        action = "Add expense",
                        onAction = onAdd,
                    )
                }
            }
        } else {
            groupByDay(s, recent).forEachIndexed { gi, g ->
                item(key = "day-${g.label}") {
                    Box(Modifier.padding(top = if (gi == 0) 0.dp else 16.dp).appear(5 + gi, "day-${g.label}", seen)) {
                        if (gi == 0) {
                            DayHeader(g.label, trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(Money.format(g.total), style = T.Caption, color = G.TextTertiary)
                                }
                            })
                        } else DayHeader(g.label, Money.format(g.total))
                    }
                }
                items(g.items, key = { "r-${it.id}" }) { t ->
                    Box(Modifier.animateItem().appear(6 + gi, "r-${t.id}", seen)) {
                        TxnRow(s, t, divider = t != g.items.first()) { onTxn(t.id) }
                    }
                }
            }
            item(key = "seeall") {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    TextAction("See all transactions", onAllTransactions)
                }
            }
        }
    }
    }
}

@Composable
private fun BalanceCard(
    label: String, paise: Long, positive: Boolean, sub: String, icon: ImageVector,
    modifier: Modifier, onClick: () -> Unit,
) {
    Column(
        modifier.bounceClick(onClick = onClick)
            .glowCard(if (paise == 0L) G.Outline else if (positive) Glow.Owed else Glow.Owe, RoundedCornerShape(20.dp), alpha = if (paise == 0L) 0.08f else 0.18f)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = T.Caption, color = G.TextSecondary)
            Icon(icon, null, tint = G.TextSecondary, modifier = Modifier.size(16.dp))
        }
        AnimatedMoney(
            paise = if (positive) paise else -paise,
            style = T.HeroSmall,
            color = if (paise == 0L) G.TextSecondary else if (positive) G.Positive else G.Negative,
            showSign = true,
        )
        Text(sub, style = T.Caption, color = G.TextSecondary)
    }
}

// ---------------------------------------------------------------- IOUs

@Composable
private fun IousTab(
    s: Snapshot,
    side: Int,
    onSide: (Int) -> Unit,
    onAdd: () -> Unit,
    onPerson: (Long) -> Unit,
    onSettle: (Long) -> Unit,
) {
    val seen = remember { mutableSetOf<Any>() }
    val net = s.owedToYou - s.youOwe
    val owed = s.people.filter { s.balanceOf(it.id) > 0 }.sortedByDescending { s.balanceOf(it.id) }
    val owe = s.people.filter { s.balanceOf(it.id) < 0 }.sortedBy { s.balanceOf(it.id) }
    val allSquare = owed.isEmpty() && owe.isEmpty()

    // Green glow when you're owed overall, coral when you owe.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().pageGlow(if (net < 0) Glow.Owe else Glow.Owed, x = 0.15f),
        header = { TabHeaderBar { TabHeader("Shared balances", big = false, onAdd = onAdd) } },
    ) { top ->
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = listPadding(top)) {
        item(key = "hero") {
            Column(
                Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 28.dp).appear(1, "hero", seen),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    when {
                        net > 0 -> "Net balance owed to you"
                        net < 0 -> "Net balance you owe"
                        else -> "Net balance"
                    },
                    style = T.BodyMedium, color = G.TextSecondary,
                )
                val c = when { net > 0 -> G.Positive; net < 0 -> G.Negative; else -> G.Text }
                HeroAmount(abs(net), color = c, sign = when { net > 0 -> "+"; net < 0 -> "-"; else -> "" }, prefixColor = if (net == 0L) G.TextTertiary else c)
                Text(
                    if (allSquare) "Nobody owes anybody"
                    else "${Money.format(s.owedToYou, showSign = true)} owed to you · ${Money.format(-s.youOwe)} you owe",
                    style = T.Caption, color = G.TextSecondary, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        if (allSquare) {
            item(key = "square") {
                Box(Modifier.appear(2, "square", seen)) {
                    EmptyState(
                        icon = Icons.Outlined.Check,
                        title = "You're all square",
                        body = "When you split an expense, who owes what shows up here.",
                        action = "Split an expense",
                        onAction = onAdd,
                    )
                }
            }
        } else {
            item(key = "tabs") {
                Box(Modifier.padding(bottom = 16.dp).appear(2, "tabs", seen)) {
                    SegmentedControl(listOf("Owed to you (${owed.size})", "You owe (${owe.size})"), side, onSide)
                }
            }
            item(key = "list") {
                AnimatedContent(
                    targetState = side,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(300)) { it / 6 * dir } + fadeIn(tween(300))) togetherWith
                            (slideOutHorizontally(tween(200)) { -it / 6 * dir } + fadeOut(tween(160)))
                    },
                    label = "iouSide",
                ) { sd ->
                    val list = if (sd == 0) owed else owe
                    Column(Modifier.fillMaxWidth().appear(3, "list", seen)) {
                        if (list.isEmpty()) {
                            Text(
                                if (sd == 0) "Nobody owes you right now." else "You don't owe anyone. Nice.",
                                style = T.Body, color = G.TextSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            )
                        }
                        list.forEachIndexed { i, p ->
                            val bal = s.balanceOf(p.id)
                            val last = s.lastSharedWith(p.id)
                            ListRow(
                                title = p.name,
                                subtitle = last?.let { "${it.merchant} · ${Dates.shortDay(it.timestamp)}" },
                                divider = true,
                                modifier = Modifier.then(if (i == list.lastIndex) Modifier.bottomHairline() else Modifier),
                                onClick = { onPerson(p.id) },
                                leading = { Avatar(initialsOf(p.name)) },
                            ) {
                                Text(Money.format(bal, showSign = true), style = T.Row, color = if (bal > 0) G.Positive else G.Negative)
                                SmallPill(if (bal > 0) "Settle" else "Pay") { onSettle(p.id) }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

// ---------------------------------------------------------------- Transactions

@Composable
private fun TransactionsTab(s: Snapshot, onAdd: () -> Unit, onTxn: (Long) -> Unit, onReview: (Long) -> Unit) {
    val seen = remember { mutableSetOf<Any>() }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val cats: List<Category> = remember(s.transactions) { s.transactions.map { it.category }.distinct().sortedBy { it.ordinal } }
    val shown = s.transactions.filter { filter == null || it.category.name == filter }
    val groups = groupByDay(s, shown)

    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize(),
        header = { TabHeaderBar { TabHeader("Transactions", big = true, onAdd = onAdd) } },
    ) { top ->
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = listPadding(top)) {
        item(key = "chips") {
            LazyRow(
                Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp).appear(1, "chips", seen),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { Chip("All", filter == null, { filter = null }) }
                items(cats, key = { it.name }) { c -> Chip(c.label, filter == c.name, { filter = if (filter == c.name) null else c.name }) }
            }
        }
        if (s.pending.isNotEmpty()) {
            item(key = "pending") {
                Box(Modifier.padding(bottom = 16.dp).animateItem().appear(2, "pending", seen)) {
                    Banner(
                        text = if (s.pending.size == 1) "1 bank message needs a look" else "${s.pending.size} bank messages need a look",
                        action = "Review",
                        onClick = { onReview(s.pending[0].id) },
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            item(key = "none") {
                Text(
                    if (filter == null) "No transactions yet. Add one with the + button." else "Nothing in this category yet.",
                    style = T.Body, color = G.TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp).animateItem(),
                )
            }
        }
        groups.forEachIndexed { gi, g ->
            item(key = "d-${g.label}") {
                Box(Modifier.padding(top = if (gi == 0) 0.dp else 16.dp).animateItem().appear(3 + gi, "d-${g.label}", seen)) {
                    DayHeader(g.label, Money.format(g.total))
                }
            }
            items(g.items, key = { "t-${it.id}" }) { t ->
                Box(Modifier.animateItem().appear(4 + gi, "t-${t.id}", seen)) {
                    TxnRow(s, t, divider = t != g.items.first()) { onTxn(t.id) }
                }
            }
        }
    }
    }
}

@Composable
internal fun ExpandIn(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(),
        exit = shrinkVertically(tween(220)) + fadeOut(tween(150)),
    ) { content() }
}
