package dev.sushnt.splurge.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.R
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** One stop on the tour. [target] is a [tourTarget] key to spotlight (null = a card in the middle); [tab] is the Home tab to show. */
data class TourStep(val target: String?, val tab: Int, val title: String, val body: String)

val AppTour = listOf(
    TourStep(null, 0, "Welcome to Splurge", "Here's a quick look around. It takes about 30 seconds."),
    TourStep("hero", 0, "Your month at a glance", "What you've spent this month and how much of your budget is left. Tap the bar to set or change your budget."),
    TourStep("add", 0, "Add anything in two taps", "Cash, a bill a friend paid, or anything Splurge missed. You can split it with friends as you add it."),
    TourStep("balances", 0, "Who owes who", "What friends owe you and what you owe them, always up to date."),
    TourStep("tab_1", 1, "Settle up and remind", "Tap a friend to record a payment or send a reminder with a UPI link, so they can pay you in one tap."),
    TourStep("tab_2", 2, "Every payment, logged for you", "Splurge reads your bank SMS and UPI app notifications. A blue dot means a payment needs a quick look."),
    TourStep("tab_3", 3, "Make it yours", "Set your budget, UPI ID and alerts, turn on UPI notifications, or export everything as a spreadsheet."),
    TourStep(null, 0, "You're all set", "Make a payment and watch it show up here. You can replay this tour from Profile any time."),
)

/** Where each spotlight target sits on screen, and which step the tour is on (-1 = not running). */
class TourController {
    internal val rects = mutableStateMapOf<String, Rect>()
    var index by mutableIntStateOf(-1)
        private set
    val active: Boolean get() = index >= 0

    fun start() { index = 0 }
    fun next() { index = if (index + 1 < AppTour.size) index + 1 else -1 }
    fun back() { if (index > 0) index-- }
    fun stop() { index = -1 }
}

val LocalTour = staticCompositionLocalOf<TourController?> { null }

/** Marks something the tour can spotlight. Does nothing outside a tour. */
fun Modifier.tourTarget(key: String): Modifier = composed {
    val tour = LocalTour.current
    if (tour == null) this else onGloballyPositioned { c ->
        val r = c.boundsInRoot()
        if (tour.rects[key] != r) tour.rects[key] = r
    }
}

/**
 * Dims the screen, cuts a glowing hole around the current target, and shows a card that explains it.
 * The hole glides from target to target; the card sits above or below it, whichever has room.
 */
@Composable
fun TourOverlay(tour: TourController, firstName: String?, onFinished: () -> Unit) {
    val i = tour.index
    if (i < 0) return
    val step = AppTour[i]
    val last = AppTour.lastIndex
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    fun go(next: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        next()
        if (!tour.active) onFinished()
    }
    BackHandler { if (tour.index > 0) go { tour.back() } else go { tour.stop() } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val pad = with(density) { 8.dp.toPx() }
        val target = step.target?.let { tour.rects[it] }?.inflate(pad)
        val goal = target ?: Rect(Offset(w / 2, h / 2), Size.Zero)

        // The spotlight's four edges, each on a spring so the hole glides.
        val l = remember { Animatable(goal.left) }
        val t = remember { Animatable(goal.top) }
        val r = remember { Animatable(goal.right) }
        val b = remember { Animatable(goal.bottom) }
        LaunchedEffect(goal) {
            val spec = spring<Float>(dampingRatio = 0.82f, stiffness = 260f)
            kotlinx.coroutines.coroutineScope {
                launch { l.animateTo(goal.left, spec) }
                launch { t.animateTo(goal.top, spec) }
                launch { r.animateTo(goal.right, spec) }
                launch { b.animateTo(goal.bottom, spec) }
            }
        }
        val fade = remember { Animatable(0f) }
        LaunchedEffect(Unit) { fade.animateTo(1f, tween(380)) }
        val ring by animateFloatAsState(if (target != null) 1f else 0f, tween(250), label = "ring")
        val pulse = rememberInfiniteTransition(label = "pulse")
        val p by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1500), RepeatMode.Restart), label = "p")
        val corner = with(density) { 22.dp.toPx() }
        val accent = G.Accent

        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = fade.value }
                .pointerInput(i, target) {
                    // Swallow taps so the app underneath stays still; a tap on the spotlight moves on.
                    detectTapGestures { pos -> if (target != null && target.contains(pos)) go { tour.next() } }
                }
                .drawBehind {
                    drawRect(Color(0xE0070910))
                    val hole = Rect(l.value, t.value, r.value, b.value)
                    if (hole.width > 1f && hole.height > 1f) {
                        drawRoundRect(Color.Black, hole.topLeft, hole.size, CornerRadius(corner), blendMode = BlendMode.Clear)
                        val grow = p * 14.dp.toPx()
                        drawRoundRect(
                            accent.copy(alpha = ring * (1f - p) * 0.7f),
                            Offset(hole.left - grow, hole.top - grow),
                            Size(hole.width + grow * 2, hole.height + grow * 2),
                            CornerRadius(corner + grow),
                            style = Stroke(2.dp.toPx()),
                        )
                        drawRoundRect(accent.copy(alpha = ring), hole.topLeft, hole.size, CornerRadius(corner), style = Stroke(1.5.dp.toPx()))
                    }
                },
        )

        // The card: above the spotlight if it's in the lower half, below it otherwise, centred if there's none.
        var cardH by remember { mutableIntStateOf(0) }
        val gap = with(density) { 20.dp.toPx() }
        val topSafe = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() + 12.dp.toPx() }
        val bottomSafe = with(density) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx() + 12.dp.toPx() }
        val wantY = when {
            target == null -> (h - cardH) / 2
            target.center.y > h / 2 -> target.top - gap - cardH
            else -> target.bottom + gap
        }.coerceIn(topSafe, (h - cardH - bottomSafe).coerceAtLeast(topSafe))
        val y by animateIntAsState(wantY.roundToInt(), spring(dampingRatio = 0.85f, stiffness = 300f), label = "cardY")

        Box(
            Modifier.fillMaxWidth().offset { IntOffset(0, y) }.onSizeChanged { cardH = it.height }.graphicsLayer { alpha = fade.value },
            contentAlignment = Alignment.TopCenter,
        ) {
            TourCard(
                index = i,
                firstName = firstName,
                onNext = { go { tour.next() } },
                onBack = { go { tour.back() } },
                onSkip = { go { tour.stop() } },
            )
        }
    }
}

@Composable
private fun TourCard(index: Int, firstName: String?, onNext: () -> Unit, onBack: () -> Unit, onSkip: () -> Unit) {
    val last = AppTour.lastIndex
    val shape = RoundedCornerShape(24.dp)
    var forward by remember { mutableIntStateOf(index) }
    val dir = if (index >= forward) 1 else -1
    LaunchedEffect(index) { forward = index }

    Column(
        Modifier.padding(horizontal = 20.dp).widthIn(max = 380.dp).fillMaxWidth()
            .shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .background(Color(0xFF1C1E25), shape)
            .border(1.dp, Color(0x14FFFFFF), shape)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (index == 0 || index == last) "Tour" else "$index of ${last - 1}",
                style = T.CaptionStrong, color = G.TextTertiary, modifier = Modifier.weight(1f),
            )
            if (index < last) TextAction("Skip", onSkip, color = G.TextSecondary)
        }
        AnimatedContent(
            targetState = index,
            transitionSpec = {
                (fadeIn(tween(260, delayMillis = 60)) + slideInHorizontally(tween(320)) { dir * it / 8 }) togetherWith fadeOut(tween(120))
            },
            label = "tourText",
        ) { idx ->
            val st = AppTour[idx]
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (idx == 0 || idx == last) {
                    Box(Modifier.padding(bottom = 6.dp).size(52.dp).background(G.Ground, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(52.dp))
                    }
                }
                val title = if (idx == 0 && !firstName.isNullOrBlank()) "${st.title}, $firstName" else st.title
                Text(title, style = T.Title, color = G.Text)
                Text(st.body, style = T.Body.copy(lineHeight = T.Row.lineHeight), color = G.TextSecondary)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TourDots(index, Modifier.weight(1f))
            if (index in 1 until last) TextAction("Back", onBack, color = G.TextSecondary)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.height(40.dp).bounceClick(onClick = onNext).background(G.Accent, CircleShape).padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (index) { 0 -> "Show me around"; last -> "Start using Splurge"; else -> "Next" },
                    style = T.BodyStrong, color = G.AccentInk,
                )
            }
        }
    }
}

@Composable
private fun TourDots(index: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        AppTour.indices.forEach { d ->
            val width by animateDpAsState(if (d == index) 16.dp else 5.dp, spring(dampingRatio = 0.7f, stiffness = 500f), label = "dot")
            val color by animateColorAsState(if (d <= index) G.Accent else G.Raised, label = "dotColor")
            Box(Modifier.height(5.dp).width(width).background(color, CircleShape))
        }
    }
}
