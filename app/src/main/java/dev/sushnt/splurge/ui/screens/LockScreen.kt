package dev.sushnt.splurge.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.R
import dev.sushnt.splurge.ui.components.Glow
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.components.glowCard
import dev.sushnt.splurge.ui.components.pageGlow
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.delay

/**
 * Covers the whole app while it's locked. Opens the fingerprint sheet by itself;
 * the button is there if you cancel it. Nothing behind it can be tapped.
 */
@Composable
fun LockScreen(message: String?, onUnlock: () -> Unit) {
    val context = LocalContext.current
    // Back leaves the app instead of slipping past the lock.
    BackHandler { (context as? android.app.Activity)?.moveTaskToBack(true) }
    LaunchedEffect(Unit) {
        delay(350) // let the window settle, or some phones drop the prompt
        onUnlock()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(G.Ground)
            .pageGlow(Glow.Spend, x = 0.5f)
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 230.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(
                Modifier.size(96.dp).glowCard(Glow.Spend, RoundedCornerShape(30.dp), fromRight = true, alpha = 0.22f),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = "Splurge", modifier = Modifier.size(96.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Splurge is locked", style = T.Heading, color = G.Text)
                Text(
                    message ?: "Unlock with your fingerprint or screen lock",
                    style = T.Body,
                    color = if (message != null) G.Negative else G.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val pulse = rememberInfiniteTransition(label = "pulse")
            val t by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Restart), label = "t")
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(76.dp).scale(1f + 0.55f * t).alpha(0.55f * (1f - t))
                        .border(2.dp, G.Accent.copy(alpha = 0.5f), CircleShape),
                )
                Box(
                    Modifier.size(76.dp).bounceClick(onClick = onUnlock).background(G.Accent.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Fingerprint, contentDescription = "Unlock", tint = G.Accent, modifier = Modifier.size(34.dp))
                }
            }
            Text("Tap to unlock", style = T.CaptionStrong, color = G.TextTertiary)
        }
    }
}
