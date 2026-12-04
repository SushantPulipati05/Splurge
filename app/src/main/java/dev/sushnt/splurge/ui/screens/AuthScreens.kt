package dev.sushnt.splurge.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sushnt.splurge.R
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.initialsOf
import dev.sushnt.splurge.ui.AuthViewModel
import dev.sushnt.splurge.ui.components.Avatar
import dev.sushnt.splurge.ui.components.BackButton
import dev.sushnt.splurge.ui.components.CategoryIcon
import dev.sushnt.splurge.ui.components.CheckCircle
import dev.sushnt.splurge.ui.components.PrimaryButton
import dev.sushnt.splurge.ui.components.ProgressBar
import dev.sushnt.splurge.ui.components.TextAction
import dev.sushnt.splurge.ui.components.appear
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =================================================================== Shared pieces

private val FieldBorder = Color(0xFF26282F)
private val CardShape = RoundedCornerShape(18.dp)

fun Context.findActivity(): Activity {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    error("Sign-in needs to run inside an Activity")
}

/** Full-screen column that keeps clear of the status bar, gesture bar and keyboard. */
@Composable
private fun AuthPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(G.Ground).systemBarsPadding().imePadding().padding(horizontal = 20.dp),
        content = content,
    )
}

@Composable
private fun LogoTile(modifier: Modifier = Modifier) {
    Box(
        modifier.size(56.dp).background(G.Card, RoundedCornerShape(16.dp)).border(1.dp, FieldBorder, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = "Splurge", modifier = Modifier.size(56.dp))
    }
}

/** Heading block used at the top of every form. */
@Composable
private fun FormHeading(title: String, subtitle: String, startIndex: Int = 0) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = T.Large, color = G.Text, modifier = Modifier.appear(startIndex))
        Text(subtitle, style = T.Body.copy(fontSize = 15.sp, lineHeight = 22.sp), color = G.TextSecondary, modifier = Modifier.appear(startIndex + 1))
    }
}

/**
 * "Continue with Google", styled to Google's dark button spec.
 * The round "G" is a stand-in: swap in the official logo from Google's sign-in branding page.
 */
@Composable
private fun GoogleButton(onClick: () -> Unit, busy: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(48.dp)
            .bounceClick(enabled = !busy, onClick = onClick)
            .background(Color(0xFF131314), RoundedCornerShape(24.dp))
            .border(1.dp, Color(0xFF8E918F), RoundedCornerShape(24.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Color(0xFFE3E3E3), strokeWidth = 2.dp)
        } else {
            Box(Modifier.size(20.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Text("G", style = T.Caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), color = Color(0xFF131314))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text("Continue with Google", style = T.BodyStrong.copy(fontSize = 15.sp), color = Color(0xFFE3E3E3))
    }
}

@Composable
private fun OrDivider(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).height(1.dp).background(FieldBorder))
        Text(text, style = T.Caption, color = G.TextTertiary)
        Box(Modifier.weight(1f).height(1.dp).background(FieldBorder))
    }
}

/** Big pill button that swaps its label for a spinner while something is loading. */
@Composable
private fun SubmitButton(text: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        PrimaryButton(if (busy) "" else text, onClick = { if (!busy) onClick() }, enabled = enabled || busy)
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = G.AccentInk, strokeWidth = 2.dp)
    }
}

@Composable
private fun OutlineButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(48.dp).bounceClick(onClick = onClick).border(1.dp, FieldBorder, RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = T.BodyStrong.copy(fontSize = 15.sp), color = G.Text) }
}

/** Error in coral or a confirmation in green, sliding in above the buttons. */
@Composable
private fun StatusLine(error: String?, info: String?) {
    val message = error ?: info
    AnimatedVisibility(message != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Text(
            message.orEmpty(),
            style = T.Body,
            color = if (error != null) G.Negative else G.Positive,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        )
    }
}

/** Labelled input box. The border turns blue while you're typing in it. */
@Composable
private fun AuthField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
    prefix: String? = null,
    password: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    var reveal by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(if (focused) G.Accent else FieldBorder, tween(180), label = "fieldBorder")
    val borderWidth by animateDpAsState(if (focused) 1.5.dp else 1.dp, tween(180), label = "fieldWidth")
    val focus = LocalFocusManager.current

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = T.Caption, color = G.TextSecondary)
        Row(
            Modifier.fillMaxWidth().height(52.dp)
                .background(G.Card, RoundedCornerShape(14.dp))
                .border(borderWidth, borderColor, RoundedCornerShape(14.dp))
                .padding(start = 16.dp, end = if (password) 4.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (prefix != null) {
                Text(prefix, style = T.Row, color = G.TextSecondary)
                Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(24.dp).background(G.Hairline))
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = T.Row.copy(color = G.Text, fontWeight = FontWeight.Normal),
                cursorBrush = SolidColor(G.Accent),
                visualTransformation = if (password && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = keyboardType, imeAction = imeAction),
                keyboardActions = KeyboardActions(
                    onNext = { focus.moveFocus(FocusDirection.Down) },
                    onDone = { focus.clearFocus(); onDone() },
                ),
                modifier = Modifier.weight(1f)
                    .let { m -> if (focusRequester != null) m.focusRequester(focusRequester) else m }
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(placeholder, style = T.Row.copy(fontWeight = FontWeight.Normal), color = G.TextTertiary)
                        inner()
                    }
                },
            )
            if (password) {
                Box(Modifier.size(44.dp).bounceClick(pressedScale = 0.85f) { reveal = !reveal }, contentAlignment = Alignment.Center) {
                    Icon(
                        if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (reveal) "Hide password" else "Show password",
                        tint = G.TextTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Keeps only digits, at most [max] of them. */
private fun digits(raw: String, max: Int) = raw.filter { it.isDigit() }.take(max)

private fun looksLikeEmail(s: String) = s.trim().let { it.length > 4 && "@" in it && "." in it.substringAfter("@") }

// =================================================================== Welcome

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit, onLogIn: () -> Unit) {
    AuthPage {
        Column(Modifier.weight(1f).padding(top = 24.dp), verticalArrangement = Arrangement.Center) {
            FloatingCards()
            Spacer(Modifier.height(36.dp))
            LogoTile(Modifier.appear(3))
            Spacer(Modifier.height(20.dp))
            Text(
                "Splurge",
                style = T.Large.copy(fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1.5).sp),
                color = G.Text,
                modifier = Modifier.appear(4),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Spend freely. Know exactly where it went.",
                style = T.Body.copy(fontSize = 17.sp, lineHeight = 24.sp),
                color = G.TextSecondary,
                modifier = Modifier.appear(5),
            )
        }
        Column(Modifier.padding(top = 24.dp, bottom = 24.dp).appear(6), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Get started", onGetStarted)
            Box(
                Modifier.fillMaxWidth().height(48.dp).bounceClick(onClick = onLogIn),
                contentAlignment = Alignment.Center,
            ) { Text("I already have an account", style = T.BodyStrong.copy(fontSize = 15.sp), color = G.Text) }
        }
    }
}

/** Three tilted cards that drift up and down, showing what the app does. */
@Composable
private fun FloatingCards() {
    val drift = rememberInfiniteTransition(label = "drift")
    val a by drift.animateFloat(-1f, 1f, infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
    val b by drift.animateFloat(1f, -1f, infiniteRepeatable(tween(4100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")

    Box(Modifier.fillMaxWidth().height(300.dp)) {
        MiniCard(
            Modifier.offset(4.dp, 16.dp).width(252.dp).appear(0).graphicsLayer { rotationZ = -6f; translationY = a * 6.dp.toPx() },
        ) {
            CategoryIcon(Category.DINING)
            Column(Modifier.weight(1f)) {
                Text("Swiggy", style = T.BodyMedium.copy(fontSize = 15.sp), color = G.Text)
                Text("Split with 3", style = T.Caption, color = G.TextSecondary)
            }
            Text("₹1,240", style = T.BodyMedium.copy(fontSize = 15.sp), color = G.Text)
        }
        MiniCard(
            Modifier.align(Alignment.TopEnd).offset(0.dp, 108.dp).width(252.dp).appear(1)
                .graphicsLayer { rotationZ = 4f; translationY = b * 6.dp.toPx() },
        ) {
            Avatar("RM")
            Column(Modifier.weight(1f)) {
                Text("Rohan Mehta", style = T.BodyMedium.copy(fontSize = 15.sp), color = G.Text)
                Text("owes you", style = T.Caption, color = G.TextSecondary)
            }
            Text("+₹1,550", style = T.BodyStrong.copy(fontSize = 15.sp), color = G.Positive)
        }
        Column(
            Modifier.offset(28.dp, 204.dp).width(244.dp).appear(2)
                .graphicsLayer { rotationZ = -2f; translationY = a * 4.dp.toPx() }
                .shadow(12.dp, CardShape)
                .background(G.Card, CardShape).border(1.dp, FieldBorder, CardShape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row {
                Text("December budget", style = T.Caption, color = G.TextSecondary, modifier = Modifier.weight(1f))
                Text("₹6,760 left", style = T.CaptionStrong, color = G.Accent)
            }
            ProgressBar(0.73f, G.Accent)
        }
    }
}

@Composable
private fun MiniCard(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier.shadow(12.dp, CardShape).background(G.Card, CardShape).border(1.dp, FieldBorder, CardShape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

// =================================================================== Intro pages

private data class IntroText(val title: String, val body: String)

private val introPages = listOf(
    IntroText("Every rupee, logged for you", "Splurge reads your bank SMS and turns each alert into a clean transaction. No typing, no spreadsheets."),
    IntroText("Split without the awkward maths", "Split any bill in seconds. Splurge keeps track of who owes what, and sends the reminder so you don't have to."),
    IntroText("A budget that keeps up", "Set a monthly limit, see what's safe to spend, and get a heads-up before you go over."),
)

@Composable
fun IntroScreen(onCreateAccount: () -> Unit, onLogIn: () -> Unit) {
    val pager = rememberPagerState { introPages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == introPages.lastIndex

    Column(Modifier.fillMaxSize().background(G.Ground).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${pager.currentPage + 1} of ${introPages.size}", style = T.CaptionStrong, color = G.TextTertiary, modifier = Modifier.weight(1f))
            AnimatedVisibility(!last, enter = fadeIn(), exit = fadeOut()) {
                TextAction("Skip", onCreateAccount, color = G.TextSecondary, style = T.BodyStrong)
            }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            IntroPage(page, active = pager.settledPage == page)
        }
        PageDots(pager.currentPage, introPages.size, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp))
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            PrimaryButton(
                if (last) "Create account" else "Next",
                onClick = { if (last) onCreateAccount() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            )
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(last, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                    TextAction("I already have an account", onLogIn, color = G.Text, style = T.BodyStrong)
                }
            }
        }
    }
}

@Composable
private fun PageDots(current: Int, count: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            val width by animateDpAsState(if (i == current) 20.dp else 6.dp, spring(dampingRatio = 0.7f, stiffness = 500f), label = "dot")
            val color by animateColorAsState(if (i == current) G.Accent else G.Raised, label = "dotColor")
            Box(Modifier.height(6.dp).width(width).background(color, CircleShape))
        }
    }
}

@Composable
private fun IntroPage(page: Int, active: Boolean) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (page) {
                0 -> SmsIllustration(active)
                1 -> SplitIllustration(active)
                else -> BudgetIllustration(active)
            }
        }
        Text(introPages[page].title, style = T.Large, color = G.Text)
        Spacer(Modifier.height(8.dp))
        Text(introPages[page].body, style = T.Body.copy(fontSize = 15.sp, lineHeight = 22.sp), color = G.TextSecondary)
    }
}

/** Counts 0, 1, 2, 3… each [stepMs] while the page is on screen, and resets when it leaves. */
@Composable
private fun stepper(active: Boolean, steps: Int, stepMs: Long): Int {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(active) {
        step = 0
        if (!active) return@LaunchedEffect
        repeat(steps) {
            delay(stepMs)
            step = it + 1
        }
    }
    return step
}

@Composable
private fun SmsIllustration(active: Boolean) {
    val step = stepper(active, 4, 380)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(step >= 1, enter = slideInVertically(spring(dampingRatio = 0.7f)) { -it / 2 } + fadeIn()) {
            Column(
                Modifier.fillMaxWidth().background(G.Card, CardShape).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("VM-HDFCBK · just now", style = T.Caption, color = G.TextTertiary)
                Text("Rs.486.00 debited from A/c XX4821 to VPA swiggyinstamart@icici. UPI Ref 433812907777", style = T.Mono, color = G.TextSecondary)
            }
        }
        AnimatedVisibility(step >= 2, enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn()) {
            Icon(Icons.Outlined.ArrowDownward, null, tint = G.TextTertiary, modifier = Modifier.size(18.dp))
        }
        AnimatedVisibility(step >= 3, enter = slideInVertically(spring(dampingRatio = 0.7f)) { it / 2 } + fadeIn()) {
            MiniCard(Modifier.fillMaxWidth()) {
                CategoryIcon(Category.GROCERIES)
                Column(Modifier.weight(1f)) {
                    Text("Swiggy Instamart", style = T.Row, color = G.Text)
                    Text("Groceries · HDFC ••4821", style = T.Caption, color = G.TextSecondary)
                }
                Text("₹486.00", style = T.Row, color = G.Text)
            }
        }
        AnimatedVisibility(step >= 4, enter = scaleIn(spring(dampingRatio = 0.5f), initialScale = 0.6f) + fadeIn()) {
            Row(
                Modifier.background(G.PositiveWash, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Check, null, tint = G.Positive, modifier = Modifier.size(14.dp))
                Text("Added automatically", style = T.CaptionStrong, color = G.Positive)
            }
        }
    }
}

@Composable
private fun SplitIllustration(active: Boolean) {
    val step = stepper(active, 5, 260)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.fillMaxWidth().background(G.Card, CardShape).border(1.dp, FieldBorder, CardShape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CategoryIcon(Category.DINING)
                Column(Modifier.weight(1f)) {
                    Text("Dinner at Toit", style = T.Row, color = G.Text)
                    Text("Split 3 ways · equally", style = T.Caption, color = G.TextSecondary)
                }
                Text("₹2,460", style = T.Row, color = G.Text)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(FieldBorder))
            SplitRow(step >= 1, "You", null, highlighted = true, color = G.Text)
            SplitRow(step >= 2, "Rohan Mehta", "owes you", color = G.Positive)
            SplitRow(step >= 3, "Aditi Rao", "owes you", color = G.Positive)
        }
        AnimatedVisibility(step >= 5, enter = slideInVertically(spring(dampingRatio = 0.6f)) { it } + fadeIn()) {
            Row(
                Modifier.background(G.Raised, CircleShape).padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(22.dp).background(G.Positive, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Check, null, tint = Color(0xFF0B3326), modifier = Modifier.size(14.dp))
                }
                Text("Kabir paid you back", style = T.BodyMedium, color = G.Text)
                Text("₹500", style = T.BodyStrong, color = G.Positive)
            }
        }
    }
}

@Composable
private fun SplitRow(visible: Boolean, name: String, sub: String?, color: Color, highlighted: Boolean = false) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(300), label = "rowAlpha")
    Row(
        Modifier.graphicsLayer { this.alpha = alpha; translationX = (1f - alpha) * 16.dp.toPx() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(if (name == "You") "You" else initialsOf(name), highlighted = highlighted)
        Column(Modifier.weight(1f)) {
            Text(name, style = T.BodyMedium, color = G.Text)
            if (sub != null) Text(sub, style = T.Caption, color = G.TextSecondary)
        }
        Text("₹820", style = T.BodyStrong, color = color)
    }
}

@Composable
private fun BudgetIllustration(active: Boolean) {
    val ring by animateFloatAsState(if (active) 0.73f else 0f, tween(1100, easing = FastOutSlowInEasing), label = "ring")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(G.Raised, -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                drawArc(G.Accent, -90f, 360f * ring, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("₹6,760", style = T.HeroSmall.copy(fontSize = 28.sp, lineHeight = 34.sp), color = G.Text)
                Text("left this month", style = T.Caption, color = G.TextSecondary)
            }
        }
        Column(
            Modifier.fillMaxWidth().background(G.Card, CardShape).border(1.dp, FieldBorder, CardShape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BudgetBar(active, "Dining", "₹2,800 of ₹4,000", 0.70f, G.Accent, G.TextSecondary)
            BudgetBar(active, "Groceries", "₹2,250 of ₹5,000", 0.45f, G.Accent, G.TextSecondary)
            BudgetBar(active, "Transport", "Almost at limit", 0.92f, G.Negative, G.Negative)
        }
    }
}

@Composable
private fun BudgetBar(active: Boolean, label: String, detail: String, fraction: Float, color: Color, detailColor: Color) {
    val shown by animateFloatAsState(if (active) fraction else 0f, tween(900, delayMillis = 200, easing = FastOutSlowInEasing), label = "bar")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(label, style = T.BodyMedium, color = G.Text, modifier = Modifier.weight(1f))
            Text(detail, style = T.Caption, color = detailColor)
        }
        ProgressBar(shown, color)
    }
}

// =================================================================== Sign up

@Composable
fun SignUpScreen(
    vm: AuthViewModel,
    onBack: () -> Unit,
    onSignedInWithGoogle: () -> Unit,
    onCodeSent: () -> Unit,
    onVerified: () -> Unit,
    onLogIn: () -> Unit,
) {
    val activity = LocalContext.current.findActivity()
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var googleBusy by remember { mutableStateOf(false) }

    val canSubmit = name.isNotBlank() && vm.phone.length == 10 && looksLikeEmail(email) && password.length >= 6 && agreed

    fun submit() {
        if (!canSubmit) return
        vm.run({ signUpWithEmail(name, email, password) }) {
            vm.sendCode(activity, onSent = onCodeSent, onVerified = onVerified)
        }
    }

    LaunchedEffect(Unit) { vm.clearMessages() }

    AuthPage {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
            Box(Modifier.offset(x = (-6).dp)) { BackButton(onBack) }
            Spacer(Modifier.height(16.dp))
            FormHeading("Create your account", "Takes less than a minute.")
            Spacer(Modifier.height(28.dp))
            GoogleButton(
                onClick = {
                    googleBusy = true
                    vm.run({ signInWithGoogle(activity) }, onSignedInWithGoogle)
                },
                busy = googleBusy && vm.busy,
                modifier = Modifier.appear(2),
            )
            Spacer(Modifier.height(20.dp))
            OrDivider("or sign up with email", Modifier.appear(3))
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AuthField("Full name", name, { name = it }, Modifier.appear(4), placeholder = "Aarav Shah", capitalization = KeyboardCapitalization.Words)
                AuthField("Phone number", vm.phone, { vm.phone = digits(it, 10) }, Modifier.appear(5), placeholder = "98765 43210", keyboardType = KeyboardType.Phone, prefix = "+91")
                AuthField("Email", email, { email = it.trim() }, Modifier.appear(6), placeholder = "you@example.com", keyboardType = KeyboardType.Email)
                Column(Modifier.appear(7), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AuthField("Password", password, { password = it }, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, onDone = ::submit, password = true)
                    StrengthMeter(password)
                }
                Row(
                    Modifier.appear(8).bounceClick(pressedScale = 0.98f) { agreed = !agreed }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CheckCircle(agreed)
                    Text("I agree to the Terms and Privacy Policy", style = T.Body.copy(fontSize = 13.sp), color = G.TextSecondary)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.padding(top = 8.dp, bottom = 16.dp)) {
            StatusLine(vm.error, vm.info)
            SubmitButton("Create account", busy = vm.busy && !googleBusy, enabled = canSubmit) { googleBusy = false; submit() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("Already have an account?", style = T.Body, color = G.TextSecondary)
                TextAction("Log in", onLogIn, style = T.BodyStrong)
            }
        }
    }
}

/** Four bars that fill as the password gets stronger. */
@Composable
private fun StrengthMeter(password: String) {
    val score = when {
        password.isEmpty() -> 0
        else -> listOf(
            password.length >= 8,
            password.any { it.isDigit() },
            password.any { it.isUpperCase() } || password.any { !it.isLetterOrDigit() },
            password.length >= 12,
        ).count { it }.coerceAtLeast(1)
    }
    val (label, color) = when (score) {
        0 -> "" to G.Raised
        1 -> "Weak" to G.Negative
        2 -> "Okay" to Color(0xFFF5C26B)
        3 -> "Strong" to G.Positive
        else -> "Very strong" to G.Positive
    }
    AnimatedVisibility(password.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(4) { i ->
                    val fill by animateColorAsState(if (i < score) color else G.Raised, tween(220), label = "seg")
                    Box(Modifier.weight(1f).height(4.dp).background(fill, RoundedCornerShape(2.dp)))
                }
            }
            Text(label, style = T.CaptionStrong, color = color)
        }
    }
}

// =================================================================== Log in

@Composable
fun LogInScreen(
    vm: AuthViewModel,
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    onUseCode: () -> Unit,
    onCreateAccount: () -> Unit,
) {
    val activity = LocalContext.current.findActivity()
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var googleBusy by remember { mutableStateOf(false) }
    val canSubmit = looksLikeEmail(email) && password.isNotEmpty()

    fun submit() {
        if (canSubmit) vm.run({ logInWithEmail(email, password) }, onSignedIn)
    }

    LaunchedEffect(Unit) { vm.clearMessages() }

    AuthPage {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
            Box(Modifier.offset(x = (-6).dp)) { BackButton(onBack) }
            Spacer(Modifier.height(16.dp))
            LogoTile(Modifier.appear(0))
            Spacer(Modifier.height(16.dp))
            FormHeading("Welcome back", "Log in to see where your money went.", startIndex = 1)
            Spacer(Modifier.height(28.dp))
            GoogleButton(
                onClick = {
                    googleBusy = true
                    vm.run({ signInWithGoogle(activity) }, onSignedIn)
                },
                busy = googleBusy && vm.busy,
                modifier = Modifier.appear(3),
            )
            Spacer(Modifier.height(20.dp))
            OrDivider("or log in with email", Modifier.appear(4))
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AuthField("Email", email, { email = it.trim() }, Modifier.appear(5), placeholder = "you@example.com", keyboardType = KeyboardType.Email)
                AuthField("Password", password, { password = it }, Modifier.appear(6), keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, onDone = ::submit, password = true)
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                TextAction("Forgot password?", {
                    if (looksLikeEmail(email)) {
                        googleBusy = false
                        vm.run({ sendPasswordReset(email) }) { vm.info = "Reset link sent to ${email.trim()}" }
                    } else {
                        vm.error = "Type your email above first, then tap Forgot password."
                    }
                })
            }
            Spacer(Modifier.height(8.dp))
            StatusLine(vm.error, vm.info)
            SubmitButton("Log in", busy = vm.busy && !googleBusy, enabled = canSubmit) { googleBusy = false; submit() }
            Spacer(Modifier.height(12.dp))
            OutlineButton("Log in with a one-time code", onUseCode)
            Spacer(Modifier.height(16.dp))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("New to Splurge?", style = T.Body, color = G.TextSecondary)
            TextAction("Create account", onCreateAccount, style = T.BodyStrong)
        }
    }
}

// =================================================================== Phone number

/**
 * Two jobs: after Google sign-in it asks for the phone number to attach ([forLogin] = false);
 * from "Log in with a one-time code" it is the whole log-in ([forLogin] = true).
 */
@Composable
fun PhoneScreen(
    vm: AuthViewModel,
    forLogin: Boolean,
    onBack: () -> Unit,
    onCodeSent: () -> Unit,
    onVerified: () -> Unit,
    onUseAnotherAccount: () -> Unit,
) {
    val activity = LocalContext.current.findActivity()
    val focus = remember { FocusRequester() }
    val user = vm.auth.user
    val canSend = vm.phone.length == 10

    fun send() {
        if (canSend) vm.sendCode(activity, onSent = onCodeSent, onVerified = onVerified)
    }

    LaunchedEffect(Unit) {
        vm.clearMessages()
        delay(350)
        runCatching { focus.requestFocus() }
    }

    AuthPage {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
            Box(Modifier.offset(x = (-6).dp)) { BackButton(onBack) }
            if (!forLogin && user != null) {
                Spacer(Modifier.height(16.dp))
                SignedInCard(
                    name = user.displayName?.takeIf { it.isNotBlank() } ?: "Your account",
                    email = user.email.orEmpty(),
                    modifier = Modifier.appear(0),
                )
            }
            Spacer(Modifier.height(if (forLogin) 16.dp else 32.dp))
            if (forLogin) {
                FormHeading("Log in with your phone", "We'll text a 6-digit code to the number on your account.", startIndex = 1)
            } else {
                FormHeading(
                    "Add your phone number",
                    "Splurge finds your friends in contacts by their number. We'll text you a code to confirm this one is yours.",
                    startIndex = 1,
                )
            }
            Spacer(Modifier.height(28.dp))
            AuthField(
                "Phone number", vm.phone, { vm.phone = digits(it, 10) }, Modifier.appear(3),
                placeholder = "98765 43210", keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done,
                onDone = ::send, prefix = "+91", focusRequester = focus,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.appear(4), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Lock, null, tint = G.TextTertiary, modifier = Modifier.size(16.dp).padding(top = 1.dp))
                Text("Only used for sign-in and matching friends. Never shared or used for marketing.", style = T.Body.copy(fontSize = 13.sp, lineHeight = 18.sp), color = G.TextTertiary)
            }
        }
        Column(Modifier.padding(top = 8.dp, bottom = 16.dp)) {
            StatusLine(vm.error, vm.info)
            SubmitButton("Send code", busy = vm.busy, enabled = canSend, onClick = ::send)
            if (!forLogin) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text("Not you?", style = T.Body, color = G.TextSecondary)
                    TextAction("Use another account", onUseAnotherAccount, style = T.BodyStrong)
                }
            }
        }
    }
}

@Composable
private fun SignedInCard(name: String, email: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(G.Card, CardShape).border(1.dp, FieldBorder, CardShape).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box {
            Avatar(initialsOf(name), size = 44.dp, highlighted = true)
            Box(
                Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp).size(20.dp)
                    .background(G.Card, CircleShape).padding(2.dp).background(G.Positive, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Check, null, tint = Color(0xFF0B3326), modifier = Modifier.size(11.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = T.BodyMedium.copy(fontSize = 15.sp), color = G.Text)
            if (email.isNotBlank()) Text(email, style = T.Body.copy(fontSize = 13.sp), color = G.TextSecondary, maxLines = 1)
        }
        Text("Signed in", style = T.CaptionStrong, color = G.Positive)
    }
}

// =================================================================== Verify

private const val RESEND_AFTER_S = 30

@Composable
fun VerifyScreen(vm: AuthViewModel, onBack: () -> Unit, onVerified: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    val haptic = LocalHapticFeedback.current
    val focus = remember { FocusRequester() }
    var code by rememberSaveable { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    var secondsLeft by remember { mutableIntStateOf(RESEND_AFTER_S) }

    // Countdown to "Resend", restarting whenever a new code goes out.
    LaunchedEffect(vm.codeSentAt) {
        while (true) {
            val elapsed = ((SystemClock.elapsedRealtime() - vm.codeSentAt) / 1000).toInt()
            secondsLeft = (RESEND_AFTER_S - elapsed).coerceAtLeast(0)
            if (secondsLeft == 0) break
            delay(1000)
        }
    }
    // Android read the SMS itself: show the code filling in.
    LaunchedEffect(vm.autoCode) { vm.autoCode?.let { code = it } }
    // Wrong code: shake the boxes and clear them.
    LaunchedEffect(vm.error) {
        if (vm.error != null && code.length == 6) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            for (x in listOf(12f, -10f, 8f, -5f, 0f)) shake.animateTo(x, tween(45))
            code = ""
        }
    }
    LaunchedEffect(Unit) {
        delay(350)
        runCatching { focus.requestFocus() }
    }

    fun submit(value: String) {
        if (value.length == 6) vm.verifyCode(value, onVerified)
    }

    AuthPage {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
            Box(Modifier.offset(x = (-6).dp)) { BackButton(onBack) }
            Spacer(Modifier.height(16.dp))
            Text("Verify your number", style = T.Large, color = G.Text, modifier = Modifier.appear(0))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.appear(1), verticalAlignment = Alignment.CenterVertically) {
                Text("Code sent to ", style = T.Body.copy(fontSize = 15.sp), color = G.TextSecondary)
                Text(vm.phoneDisplay, style = T.BodyStrong.copy(fontSize = 15.sp), color = G.Text)
                TextAction("Change", onBack)
            }
            Spacer(Modifier.height(28.dp))
            BasicTextField(
                value = code,
                onValueChange = {
                    val next = digits(it, 6)
                    if (next != code) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    code = next
                    if (next.length == 6) submit(next)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit(code) }),
                modifier = Modifier.focusRequester(focus).appear(2).graphicsLayer { translationX = shake.value.dp.toPx() },
                decorationBox = {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(6) { i -> CodeBox(code.getOrNull(i), active = i == code.length, error = vm.error != null, modifier = Modifier.weight(1f)) }
                    }
                },
            )
            Spacer(Modifier.height(20.dp))
            Row(Modifier.appear(3), verticalAlignment = Alignment.CenterVertically) {
                if (secondsLeft > 0) {
                    Text("Didn't get it? Resend in ", style = T.Body, color = G.TextSecondary)
                    Text("0:%02d".format(secondsLeft), style = T.BodyStrong, color = G.Text)
                } else {
                    Text("Didn't get it?", style = T.Body, color = G.TextSecondary)
                    TextAction("Resend code", { code = ""; vm.sendCode(activity, resend = true, onSent = {}, onVerified = onVerified) })
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("The code fills in by itself when the SMS arrives.", style = T.Caption, color = G.TextTertiary, modifier = Modifier.appear(4))
        }
        Column(Modifier.padding(top = 8.dp, bottom = 16.dp)) {
            StatusLine(vm.error, vm.info)
            SubmitButton("Verify", busy = vm.busy, enabled = code.length == 6) { submit(code) }
        }
    }
}

@Composable
private fun CodeBox(digit: Char?, active: Boolean, error: Boolean, modifier: Modifier = Modifier) {
    val border by animateColorAsState(
        when {
            error -> G.Negative
            active -> G.Accent
            digit != null -> G.Hairline
            else -> FieldBorder
        },
        tween(150), label = "codeBorder",
    )
    val pop by animateFloatAsState(if (digit != null) 1f else 0.6f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "pop")
    Box(
        modifier.height(56.dp).background(G.Card, RoundedCornerShape(14.dp))
            .border(if (active) 1.5.dp else 1.dp, border, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (digit != null) {
            Text(
                digit.toString(),
                style = T.Heading,
                color = G.Text,
                modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop },
            )
        }
    }
}
