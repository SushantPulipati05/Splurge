package dev.sushnt.splurge.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToLong

/** Shared motion values so the whole app moves the same way. */
object Motion {
    val press = spring<Float>(dampingRatio = 0.5f, stiffness = 700f)
    val slide = spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.72f, stiffness = 420f)
    const val countMs = 700
}

/**
 * The main tap behaviour: the element shrinks a little while pressed and springs back,
 * with a light tick of haptic feedback. Used for every button and row.
 */
@Composable
fun Modifier.bounceClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    haptic: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) pressedScale else 1f, Motion.press, label = "press")
    val feedback = LocalHapticFeedback.current
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
            if (haptic) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/** Fades and slides content up the first time it appears, staggered by [index]. */
@Composable
fun Modifier.appear(index: Int, key: Any = index, seen: MutableSet<Any>? = null): Modifier {
    val first = remember(key) { seen == null || key !in seen }
    val anim = remember(key) { Animatable(if (first) 0f else 1f) }
    LaunchedEffect(key) {
        if (first) {
            seen?.add(key)
            delay(index.coerceIn(0, 10) * 40L)
            anim.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        }
    }
    return this.graphicsLayer {
        alpha = anim.value
        translationY = (1f - anim.value) * 20.dp.toPx()
    }
}

/**
 * Animates a money value: counts up from zero the first time, then ticks
 * from the old value to the new one whenever it changes.
 */
@Composable
fun animatedPaise(target: Long, durationMs: Int = Motion.countMs): Long {
    val progress = remember { Animatable(0f) }
    var from by remember { mutableLongStateOf(0L) }
    var to by remember { mutableLongStateOf(target) }
    LaunchedEffect(target) {
        val current = from + ((to - from) * progress.value.toDouble()).roundToLong()
        from = current
        to = target
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
    }
    if (progress.value >= 1f) return to
    return from + ((to - from) * progress.value.toDouble()).roundToLong()
}
