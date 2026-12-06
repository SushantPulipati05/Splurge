package dev.sushnt.splurge.ui.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.ui.theme.G

/** Real blur needs Android 12 (API 31). Older phones get a darker see-through bar instead. */
private val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val GlassShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)

/**
 * A screen whose header stays pinned at the top while the list scrolls behind it.
 *
 * At the top of the list the header is clear, as before. Once content slides under it, it fades
 * into frosted glass: the content behind is blurred (keeping its colours), with a light sheen,
 * a thin edge, rounded bottom corners and a soft shadow.
 *
 * How the blur works: the content is recorded into a graphics layer as it draws, and the header
 * draws that same layer again, blurred and clipped to its own shape. No extra library needed.
 *
 * [modifier] is for the screen itself (background, glow, keyboard padding): it's applied inside the
 * recording so the glass blurs it too.
 *
 * [content] gets the header's height as top padding: add it to the list's contentPadding so the
 * first item starts below the header but can still scroll up behind it.
 */
@Composable
fun GlassHeaderLayout(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.(topPadding: Dp) -> Unit,
) {
    val density = LocalDensity.current
    val behind = rememberGraphicsLayer()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(density) { headerHeightPx.toDp() }

    // 0 at the top of the list, 1 once ~32dp has slid under the header.
    val fadePx = with(density) { 32.dp.toPx() }
    val target by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / fadePx).coerceIn(0f, 1f)
        }
    }
    val glass by animateFloatAsState(target, tween(180), label = "glass")

    Box(Modifier.fillMaxSize()) {
        // The screen (background and glow included) is recorded as it draws, so the header can
        // draw it again, blurred. The background has to be in the recording: without it the blurred
        // copy is just blurred text on nothing, and the sharp text underneath shows straight through.
        Column(
            Modifier.fillMaxSize()
                .drawWithContent {
                    behind.record { this@drawWithContent.drawContent() }
                    drawLayer(behind)
                }
                .then(modifier),
        ) { content(headerHeight) }

        Box(Modifier.fillMaxWidth().onSizeChanged { headerHeightPx = it.height }) {
            if (glass > 0f) {
                // Soft shadow under the glass
                Box(
                    Modifier.matchParentSize().graphicsLayer {
                        alpha = glass
                        shadowElevation = 14.dp.toPx()
                        shape = GlassShape
                        clip = false
                        ambientShadowColor = Color.Black
                        spotShadowColor = Color.Black
                    },
                )
                // The blurred copy of whatever is behind the header
                if (canBlur) {
                    Box(
                        Modifier.matchParentSize()
                            .graphicsLayer {
                                alpha = glass
                                shape = GlassShape
                                clip = true
                                renderEffect = BlurEffect(28.dp.toPx(), 28.dp.toPx(), TileMode.Clamp)
                            }
                            .drawBehind {
                                // Reading the scroll position here redraws the glass as the list moves.
                                listState.firstVisibleItemScrollOffset
                                listState.firstVisibleItemIndex
                                // A solid base first. Some screens (the Home tabs) get their dark
                                // background from the screen around them, so the recording alone is
                                // see-through, and the sharp content underneath would show through it.
                                drawRect(G.Ground)
                                drawLayer(behind)
                            },
                    )
                }
                // Tint, sheen and the thin glass edge
                Box(
                    Modifier.matchParentSize()
                        .graphicsLayer { alpha = glass; shape = GlassShape; clip = true }
                        .background(if (canBlur) Color(0x6B1E212B) else Color(0xE61A1C24))
                        .background(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.08f),
                                0.6f to Color.White.copy(alpha = 0.02f),
                                1f to Color.Transparent,
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.10f), GlassShape),
                )
            }
            Column(Modifier.fillMaxWidth().statusBarsPadding()) { header() }
        }
    }
}
