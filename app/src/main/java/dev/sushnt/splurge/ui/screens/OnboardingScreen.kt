package dev.sushnt.splurge.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.components.CategoryIcon
import dev.sushnt.splurge.ui.components.PrimaryButton
import dev.sushnt.splurge.ui.components.ProgressBar
import dev.sushnt.splurge.ui.components.TextAction
import dev.sushnt.splurge.ui.components.animatedPaise
import dev.sushnt.splurge.ui.components.appear
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Phase { Intro, Importing, Denied }

@Composable
fun OnboardingScreen(vm: MainViewModel, onDone: () -> Unit) {
    val container = vm.container
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(Phase.Intro) }
    var progress by remember { mutableFloatStateOf(0f) }
    var found by remember { mutableIntStateOf(0) }

    fun finish() {
        container.prefs.onboarded = true
        onDone()
    }

    val permissions = buildList {
        add(Manifest.permission.READ_SMS)
        add(Manifest.permission.RECEIVE_SMS)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.READ_SMS] == true) {
            phase = Phase.Importing
            scope.launch {
                found = container.smsImporter.importRecent { p -> progress = p }
                container.prefs.smsImported = true
                delay(900)
                finish()
            }
        } else {
            phase = Phase.Denied
        }
    }

    Box(Modifier.fillMaxSize().background(G.Ground).statusBarsPadding().navigationBarsPadding()) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = { (fadeIn(tween(350)) + scaleIn(tween(350), initialScale = 0.96f)) togetherWith fadeOut(tween(200)) },
            label = "onboarding",
        ) { ph ->
            when (ph) {
                Phase.Intro -> Intro(
                    onAllow = { launcher.launch(permissions) },
                    onManual = { finish() },
                    onSample = {
                        scope.launch {
                            if (!vm.repo.hasData()) vm.repo.seedSampleData()
                            finish()
                        }
                    },
                )
                Phase.Importing -> Importing(progress, found)
                Phase.Denied -> Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("SMS access is off", style = T.Large, color = G.Text)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "You can still add expenses yourself. Turn on SMS access any time from your phone's app settings.",
                        style = T.Body, color = G.TextSecondary, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(32.dp))
                    PrimaryButton("Continue", { finish() })
                    TextAction("Try again", { launcher.launch(permissions) }, color = G.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun Intro(onAllow: () -> Unit, onManual: () -> Unit, onSample: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 56.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.appear(0).size(48.dp).background(G.AccentWash, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Sms, null, tint = G.Accent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text("Log spending without typing", style = T.Large, color = G.Text, modifier = Modifier.appear(1))
                Text(
                    "Allow SMS access and every bank alert becomes a transaction automatically.",
                    style = T.Body, color = G.TextSecondary, modifier = Modifier.appear(2),
                )
            }
            Box(Modifier.appear(3)) { ExampleCard() }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Point(4, "Only bank and payment alerts", "Personal messages are skipped, never read")
                Point(5, "Stays on this phone", "Nothing is uploaded to a server")
                Point(6, "Imports the last 90 days", "Then catches new alerts as they arrive")
            }
        }
        Column(Modifier.padding(vertical = 16.dp).appear(7), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryButton("Allow SMS access", onAllow)
            Spacer(Modifier.height(4.dp))
            TextAction("I'll add expenses myself", onManual, color = G.Text, style = T.BodyStrong)
            TextAction("Explore with sample data", onSample, color = G.TextTertiary)
        }
    }
}

/** Loops a tiny demo: a bank SMS drops in, then turns into a tidy transaction. */
@Composable
private fun ExampleCard() {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            step = 0; delay(500)
            step = 1; delay(900)
            step = 2; delay(500)
            step = 3; delay(2800)
        }
    }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 196.dp).background(G.Card, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedVisibility(step >= 1, enter = slideInVertically(spring(dampingRatio = 0.7f)) { -it / 2 } + fadeIn(), exit = fadeOut(tween(250))) {
            Text(
                "Rs.486.00 debited from A/c XX4821 to VPA swiggyinstamart@icici. UPI Ref 433812907777",
                style = T.Mono, color = G.TextTertiary,
            )
        }
        AnimatedVisibility(step >= 2, enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(), exit = fadeOut(tween(250))) {
            Icon(Icons.Outlined.ArrowDownward, null, tint = G.TextTertiary, modifier = Modifier.size(16.dp))
        }
        AnimatedVisibility(step >= 3, enter = slideInVertically(spring(dampingRatio = 0.7f)) { it / 2 } + fadeIn(), exit = fadeOut(tween(250))) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CategoryIcon(Category.GROCERIES)
                Column(Modifier.weight(1f)) {
                    Text("Swiggy Instamart", style = T.Row, color = G.Text)
                    Text("Groceries · HDFC ••4821", style = T.Caption, color = G.TextSecondary)
                }
                Text("₹486.00", style = T.Row, color = G.Text)
            }
        }
    }
}

@Composable
private fun Point(index: Int, title: String, sub: String) {
    Row(Modifier.appear(index), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.Check, null, tint = G.Positive, modifier = Modifier.size(18.dp).padding(top = 1.dp))
        Column {
            Text(title, style = T.BodyMedium, color = G.Text)
            Text(sub, style = T.Caption, color = G.TextSecondary)
        }
    }
}

@Composable
private fun Importing(progress: Float, found: Int) {
    val shown = animatedPaise(found.toLong() * 100) / 100
    Column(
        Modifier.fillMaxSize().padding(horizontal = 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (progress < 1f) "Reading your bank messages…" else "All set", style = T.Title, color = G.Text)
        Spacer(Modifier.height(20.dp))
        Box(Modifier.width(220.dp)) { ProgressBar(progress, G.Accent) }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(progress >= 1f, label = "found") { done ->
            Text(
                if (done) "Found $shown transactions from the last 90 days" else "This takes a few seconds",
                style = T.Caption, color = G.TextSecondary, textAlign = TextAlign.Center,
            )
        }
    }
}
