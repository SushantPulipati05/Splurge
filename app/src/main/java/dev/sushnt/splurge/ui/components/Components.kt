package dev.sushnt.splurge.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Icons

fun Category.icon(): ImageVector = when (this) {
    Category.DINING -> Icons.Outlined.Restaurant
    Category.GROCERIES -> Icons.Outlined.ShoppingCart
    Category.TRANSPORT -> Icons.Outlined.DirectionsCar
    Category.SHOPPING -> Icons.Outlined.ShoppingBag
    Category.BILLS -> Icons.Outlined.Bolt
    Category.RENT -> Icons.Outlined.Home
    Category.ENTERTAINMENT -> Icons.Outlined.Movie
    Category.HEALTH -> Icons.Outlined.MedicalServices
    Category.TRAVEL -> Icons.Outlined.Flight
    Category.INCOME -> Icons.Outlined.Payments
    Category.OTHER -> Icons.Outlined.MoreHoriz
}

@Composable
fun CategoryIcon(category: Category, size: Dp = 36.dp, iconSize: Dp = 16.dp) {
    Box(Modifier.size(size).background(G.Raised, CircleShape), contentAlignment = Alignment.Center) {
        Icon(category.icon(), contentDescription = null, tint = G.TextSecondary, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun Avatar(initials: String, size: Dp = 36.dp, highlighted: Boolean = false, style: TextStyle = T.CaptionStrong) {
    Box(
        Modifier.size(size).background(if (highlighted) G.Accent else G.Raised, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, style = style, color = if (highlighted) G.AccentInk else G.Text)
    }
}

// ---------------------------------------------------------------- Buttons

@Composable
fun IconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    accent: Boolean = false,
    size: Dp = 36.dp,
) {
    // The visible circle stays 36dp, but the touch area is 48dp.
    Box(
        Modifier.size(48.dp).bounceClick(pressedScale = 0.9f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size).background(if (accent) G.Accent else G.Card, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription, tint = if (accent) G.AccentInk else G.Text, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun BackButton(onClick: () -> Unit) =
    IconCircleButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onClick)

/** Primary pill button. When disabled, tapping it shakes instead of doing nothing. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val bg by animateColorAsState(if (enabled) G.Accent else G.Raised, tween(250), label = "btnBg")
    val fg by animateColorAsState(if (enabled) G.AccentInk else G.TextTertiary, tween(250), label = "btnFg")
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .graphicsLayer { translationX = shake.value.dp.toPx() }
            .bounceClick(haptic = enabled) {
                if (enabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                } else {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        for (x in listOf(10f, -8f, 6f, -4f, 0f)) shake.animateTo(x, tween(45))
                    }
                }
            }
            .background(bg, RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = T.BodyStrong, color = fg)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, background: Color = G.Card) {
    Box(
        modifier.fillMaxWidth().height(48.dp).bounceClick(onClick = onClick).background(background, RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = T.BodyStrong, color = G.Text) }
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(48.dp).bounceClick(onClick = onClick)
            .border(BorderStroke(1.dp, G.Negative.copy(alpha = 0.4f)), RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = T.BodyStrong, color = G.Negative) }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, color: Color = G.Accent, style: TextStyle = T.CaptionStrong) {
    Box(Modifier.height(48.dp).bounceClick(pressedScale = 0.92f, onClick = onClick).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        Text(text, style = style, color = color)
    }
}

@Composable
fun SmallPill(text: String, onClick: () -> Unit) {
    Box(Modifier.height(48.dp).bounceClick(pressedScale = 0.9f, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.height(24.dp).background(G.Raised, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(text, style = T.Caption, color = G.Text)
        }
    }
}

// ---------------------------------------------------------------- Controls

/** iOS-style segmented control with a thumb that slides between options. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    track: Color = G.Card,
    thumb: Color = G.Raised,
) {
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).background(track).padding(4.dp),
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * selected, Motion.slide, label = "segment")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().background(thumb, RoundedCornerShape(18.dp)))
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                val color by animateColorAsState(if (i == selected) G.Text else G.TextSecondary, label = "segText")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (i != selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(i)
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = T.BodyMedium, color = color, maxLines = 1) }
            }
        }
    }
}

@Composable
fun GSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val track by animateColorAsState(if (checked) G.Accent else G.Hairline, label = "switchTrack")
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, spring(dampingRatio = 0.6f, stiffness = 500f), label = "switchThumb")
    Box(
        Modifier
            .size(51.dp, 31.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(track)
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            }
            .padding(2.dp),
    ) {
        Box(Modifier.offset(x = x).size(27.dp).background(Color.White, CircleShape))
    }
}

/** A round tick that pops in when checked. Purely visual: the row handles the tap. */
@Composable
fun CheckCircle(checked: Boolean, ringBackground: Color = G.Ground) {
    val border by animateColorAsState(if (checked) G.Accent else G.Outline, label = "checkBorder")
    val dot by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "checkDot")
    Box(Modifier.size(22.dp).border(2.dp, border, CircleShape).background(ringBackground, CircleShape).padding(4.dp)) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = dot; scaleY = dot }.background(G.Accent, CircleShape))
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, idle: Color = G.Card) {
    val bg by animateColorAsState(if (selected) G.Accent else idle, label = "chipBg")
    val fg by animateColorAsState(if (selected) G.AccentInk else G.TextSecondary, label = "chipFg")
    Box(Modifier.height(48.dp).bounceClick(pressedScale = 0.92f, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.height(32.dp).background(bg, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, style = if (selected) T.CaptionStrong else T.Caption, color = fg)
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(dampingRatio = 0.85f, stiffness = 90f), label = "progress")
    val c by animateColorAsState(color, label = "progressColor")
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(G.Raised)) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(c, RoundedCornerShape(height / 2)))
    }
}

// ---------------------------------------------------------------- Money display

/** The big "₹ 1,860 .00" number, counting smoothly whenever the value changes. */
@Composable
fun HeroAmount(
    paise: Long,
    modifier: Modifier = Modifier,
    color: Color = G.Text,
    sign: String = "",
    prefixColor: Color = G.TextTertiary,
) {
    val shown = animatedPaise(paise)
    val (whole, frac) = Money.heroParts(shown)
    Row(modifier, verticalAlignment = Alignment.Top) {
        Text(sign + "₹", style = T.HeroSmall, color = prefixColor, modifier = Modifier.padding(top = 8.dp, end = 4.dp))
        Text(whole, style = T.Hero, color = color)
        Text(frac, style = T.HeroSmall, color = color, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
    }
}

@Composable
fun AnimatedMoney(paise: Long, style: TextStyle, color: Color, showSign: Boolean = false) {
    Text(Money.format(animatedPaise(paise), showSign = showSign), style = style, color = color, maxLines = 1)
}

// ---------------------------------------------------------------- Layout pieces

fun Modifier.topHairline(color: Color = G.Hairline): Modifier = drawBehind {
    drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
}

fun Modifier.bottomHairline(color: Color = G.Hairline): Modifier = drawBehind {
    drawLine(color, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = T.Caption, color = G.TextTertiary, modifier = modifier)
}

/** "Today ........ ₹6.75" with a line underneath, inset like the Stitch design. */
@Composable
fun DayHeader(left: String, right: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().bottomHairline().padding(start = 16.dp, top = 8.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(left, style = T.Caption, color = G.TextTertiary)
        if (trailing != null) trailing() else if (right != null) Text(right, style = T.Caption, color = G.TextTertiary)
    }
}

@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color = G.TextSecondary,
    leading: (@Composable () -> Unit)? = null,
    divider: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val base = modifier.fillMaxWidth().let { if (divider) it.topHairline() else it }
    Row(
        (if (onClick != null) base.bounceClick(pressedScale = 0.98f, onClick = onClick) else base).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = T.Row, color = G.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = T.Caption, color = subtitleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke(this)
    }
}

@Composable
fun AmountColumn(amount: String, color: Color = G.Text, sub: String? = null, subColor: Color = G.Positive) {
    Column(horizontalAlignment = Alignment.End) {
        Text(amount, style = T.Row, color = color, maxLines = 1)
        if (sub != null) Text(sub, style = T.Caption, color = subColor, maxLines = 1)
    }
}

@Composable
fun DetailRow(label: String, value: String, valueStyle: TextStyle = T.BodyMedium, valueColor: Color = G.Text, onClick: (() -> Unit)? = null) {
    val m = Modifier.fillMaxWidth().bottomHairline()
    Row(
        (if (onClick != null) m.bounceClick(pressedScale = 0.98f, onClick = onClick) else m).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = T.Body, color = G.TextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = valueStyle, color = valueColor)
            if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = G.TextTertiary, modifier = Modifier.size(18.dp))
        }
    }
}

/** Header with a back/close button, centred title and an optional action. */
@Composable
fun ContextHeader(title: String, leading: @Composable () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { leading() }
        Text(title, style = T.Title, color = G.Text, modifier = Modifier.align(Alignment.Center))
        if (trailing != null) Box(Modifier.align(Alignment.CenterEnd)) { trailing() }
    }
}

@Composable
fun Banner(
    text: String,
    action: String,
    onClick: () -> Unit,
    tone: Color = G.Accent,
    background: Color = G.Card,
    sub: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f, onClick = onClick)
            .background(background, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leading != null) leading() else Box(Modifier.size(8.dp).background(tone, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(text, style = T.BodyMedium, color = G.Text)
            if (sub != null) Text(sub, style = T.Caption, color = G.TextSecondary)
        }
        Text(action, style = T.CaptionStrong, color = tone)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().background(G.Card, RoundedCornerShape(16.dp)).padding(horizontal = 24.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(56.dp).background(G.PositiveWash, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = G.Positive, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(title, style = T.Title, color = G.Text)
        Text(body, style = T.Body, color = G.TextSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.bounceClick(onClick = onAction).background(G.Raised, RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 9.dp)) {
                Text(action, style = T.BodyStrong, color = G.Text)
            }
        }
    }
}

// ---------------------------------------------------------------- Inputs

/** Label on the left, editable value on the right, as on the Stitch detail rows. */
@Composable
fun InlineField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    Row(
        Modifier.fillMaxWidth().bottomHairline().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(label, style = T.Body, color = G.TextSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = T.BodyMedium.copy(color = G.Text, textAlign = TextAlign.End),
            cursorBrush = SolidColor(G.Accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) Text(placeholder, style = T.BodyMedium, color = G.TextTertiary)
                    inner()
                }
            },
        )
    }
}

/** The big editable amount. The field grows with the number and gives a tiny bump on every keystroke. */
@Composable
fun AmountInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    color: Color = G.Text,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val shownText = value.ifEmpty { "0" }
    val targetWidth = with(density) { measurer.measure(shownText, T.Hero).size.width.toDp() } + 6.dp
    val width by animateDpAsState(targetWidth, spring(dampingRatio = 0.8f, stiffness = 600f), label = "amountWidth")
    val bump = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(value) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        bump.snapTo(1.05f)
        bump.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 900f))
    }
    Row(modifier.graphicsLayer { scaleX = bump.value; scaleY = bump.value }, verticalAlignment = Alignment.Top) {
        Text("₹", style = T.HeroSmall, color = G.TextTertiary, modifier = Modifier.padding(top = 8.dp, end = 4.dp))
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(Money.sanitizeInput(it)) },
            singleLine = true,
            textStyle = T.Hero.copy(color = color),
            cursorBrush = SolidColor(G.Accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(width).let { if (focusRequester != null) it.focusRequester(focusRequester) else it },
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text("0", style = T.Hero, color = G.TextTertiary)
                    inner()
                }
            },
        )
    }
}

/** Small boxed amount field used for exact shares and category limits. */
@Composable
fun SmallAmountField(value: String, onValueChange: (String) -> Unit, highlighted: Boolean = false, suffix: String? = null, prefix: String = "₹") {
    val ring by animateColorAsState(if (highlighted) G.Accent else Color.Transparent, label = "fieldRing")
    Row(
        Modifier.height(36.dp).background(G.Card, RoundedCornerShape(12.dp)).border(1.5.dp, ring, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (prefix.isNotEmpty()) Text(prefix, style = T.Row, color = G.TextTertiary)
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(Money.sanitizeInput(it, 7)) },
            singleLine = true,
            textStyle = T.Row.copy(color = G.Text, textAlign = TextAlign.End),
            cursorBrush = SolidColor(G.Accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(64.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) Text("0", style = T.Row, color = G.TextTertiary)
                    inner()
                }
            },
        )
        if (suffix != null) Text(suffix, style = T.Row, color = G.TextTertiary)
    }
}

// ---------------------------------------------------------------- Sheets and success

/** Bottom sheet in the app's style. The content gets a [dismiss] that animates the sheet away first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GSheet(onDismiss: () -> Unit, content: @Composable (dismiss: () -> Unit) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val dismiss: () -> Unit = {
        scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onDismiss() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = G.Card,
        contentColor = G.Text,
        scrimColor = G.Scrim,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 14.dp).size(36.dp, 5.dp).background(G.Hairline, RoundedCornerShape(3.dp)))
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            content(dismiss)
        }
    }
}

/** A green circle that springs in, then a tick that draws itself. */
@Composable
fun SuccessCheck(size: Dp = 64.dp) {
    val circle = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        launch { circle.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
        kotlinx.coroutines.delay(180)
        tick.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    Box(
        Modifier.size(size).graphicsLayer { scaleX = circle.value; scaleY = circle.value }.background(G.PositiveWash, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val path = Path().apply {
                moveTo(w * 0.30f, h * 0.52f)
                lineTo(w * 0.45f, h * 0.66f)
                lineTo(w * 0.71f, h * 0.38f)
            }
            val pm = PathMeasure()
            pm.setPath(path, false)
            val seg = Path()
            pm.getSegment(0f, pm.length * tick.value, seg, true)
            drawPath(seg, G.Positive, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun SheetTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Text(title, style = T.Title, color = G.Text)
        if (subtitle != null) Text(subtitle, style = T.Caption, color = G.TextSecondary)
    }
}

val ScreenPadding = PaddingValues(horizontal = 20.dp)
