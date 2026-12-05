package dev.sushnt.splurge.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.R
import dev.sushnt.splurge.sync.BackupInfo
import dev.sushnt.splurge.sync.CloudBackup
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.components.GSheet
import dev.sushnt.splurge.ui.components.Glow
import dev.sushnt.splurge.ui.components.PrimaryButton
import dev.sushnt.splurge.ui.components.ProgressBar
import dev.sushnt.splurge.ui.components.SecondaryButton
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.components.glowCard
import dev.sushnt.splurge.ui.components.pageGlow
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface Step {
    data object Checking : Step
    data class Restoring(val info: BackupInfo, val progress: Float) : Step
    data class Restored(val info: BackupInfo) : Step
    data class Choose(val info: BackupInfo, val localTransactions: Int, val localPeople: Int) : Step
    data class Problem(val message: String) : Step
}

/**
 * Shown once after signing in on a phone: finds the account's backup and either brings it back,
 * asks which data to keep (only if both have some), or starts backing up this phone's data.
 */
@Composable
fun BackupCheckScreen(vm: MainViewModel, onDone: () -> Unit) {
    val backup = vm.container.backup
    val appScope = vm.container.appScope
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<Step>(Step.Checking) }
    var attempt by remember { mutableIntStateOf(0) }
    val firstName = vm.container.auth.user?.displayName?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }

    fun restore(info: BackupInfo) {
        step = Step.Restoring(info, 0f)
        scope.launch {
            try {
                backup.restore(info) { p -> step = Step.Restoring(info, p) }
                step = Step.Restored(info)
            } catch (e: Exception) {
                step = Step.Problem("Couldn't bring back your backup. ${CloudBackup.friendly(e)}")
            }
        }
    }

    fun keepThisPhone(existing: BackupInfo?) {
        backup.adoptLocal(existing)
        appScope.launch { backup.upload() }
        onDone()
    }

    LaunchedEffect(attempt) {
        step = Step.Checking
        try {
            val info = backup.fetchInfo()
            when {
                info == null -> keepThisPhone(null) // first time on any phone: start backing up
                !backup.localHasData() -> restore(info)
                else -> {
                    val (t, p) = backup.localCounts()
                    step = Step.Choose(info, t, p)
                }
            }
        } catch (e: Exception) {
            step = Step.Problem(CloudBackup.friendly(e))
        }
    }

    Box(Modifier.fillMaxSize().background(G.Ground).pageGlow(Glow.Owed, x = 0.5f, alpha = 0.16f)) {
        // Fades between steps; progress updates inside a step don't re-animate.
        AnimatedContent(step, contentKey = { it::class }, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "backupStep") { s ->
            when (s) {
                Step.Checking -> Checking()
                is Step.Restoring -> RestoreProgress(firstName, s.info, s.progress)
                is Step.Restored -> RestoreDone(s.info, onDone)
                is Step.Choose -> ChooseData(s, onUseBackup = { restore(s.info) }, onKeepPhone = { keepThisPhone(s.info) })
                is Step.Problem -> Problem(s.message, onRetry = { attempt++ }, onSkip = onDone)
            }
        }
    }
}

@Composable
private fun LogoTile(tint: Color = Glow.Owed) {
    Box(Modifier.size(88.dp).glowCard(tint, RoundedCornerShape(28.dp), fromRight = true, alpha = 0.22f), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(88.dp))
    }
}

@Composable
private fun Header(title: String, sub: String, top: @Composable () -> Unit = { LogoTile() }) {
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 100.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        top()
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = T.Heading, color = G.Text, textAlign = TextAlign.Center)
            Text(sub, style = T.Body, color = G.TextSecondary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Checking() {
    Column(Modifier.fillMaxSize()) {
        Header("Looking for your backup", "This only takes a moment")
        Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = G.Positive, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
        }
    }
}

/** The four counts, ticked off as the restore moves along (all ticked when [progress] is 1). */
@Composable
private fun CountList(info: BackupInfo, progress: Float) {
    val rows = listOf(
        "Transactions" to info.transactions,
        "Friends" to info.people,
        "Splits and paybacks" to info.splits,
        "Budgets" to info.budgets,
    )
    Column(
        Modifier.fillMaxWidth().background(G.Card, RoundedCornerShape(20.dp)).border(1.dp, Color(0xFF23252D), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp),
    ) {
        rows.forEachIndexed { i, (label, n) ->
            val done = progress >= (i + 1f) / rows.size || progress >= 1f
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (done) {
                    Box(Modifier.size(24.dp).background(G.PositiveWash, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Check, null, tint = G.Positive, modifier = Modifier.size(14.dp))
                    }
                } else {
                    CircularProgressIndicator(color = G.Accent, trackColor = G.Hairline, strokeWidth = 2.dp, modifier = Modifier.size(20.dp).padding(2.dp))
                }
                Text(label, style = T.BodyMedium, color = G.Text, modifier = Modifier.weight(1f))
                Text("$n", style = T.Body, color = if (done) G.TextSecondary else G.TextTertiary)
            }
            if (i < rows.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF26282F)))
        }
    }
}

@Composable
private fun RestoreProgress(firstName: String?, info: BackupInfo, progress: Float) {
    Box(Modifier.fillMaxSize()) {
        Column {
            Header(if (firstName != null) "Welcome back, $firstName" else "Welcome back", "Bringing back everything from your backup")
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
                ProgressBar(progress, G.Positive)
                CountList(info, progress)
            }
        }
        Text(
            "Last backed up ${when (info.updatedAt) { 0L -> "earlier"; else -> dateTime(info.updatedAt) }}" +
                (if (info.device.isNotBlank()) " from ${info.device}" else ""),
            style = T.Caption, color = G.TextTertiary, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 40.dp),
        )
    }
}

@Composable
private fun RestoreDone(info: BackupInfo, onContinue: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column {
            Header("You're all set", "Everything is back, right where you left it", top = {
                Box(Modifier.size(88.dp).background(G.PositiveWash, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Check, null, tint = G.Positive, modifier = Modifier.size(40.dp))
                }
            })
            Box(Modifier.padding(horizontal = 24.dp).padding(top = 32.dp)) { CountList(info, 1f) }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Turn SMS reading and notification access back on next, so new payments keep coming in.",
                style = T.Caption, color = G.TextTertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            PrimaryButton("Continue", onContinue)
        }
    }
}

@Composable
private fun ChooseData(s: Step.Choose, onUseBackup: () -> Unit, onKeepPhone: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Header("You have a backup", "This phone has its own data too")
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(G.Card, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Which one do you want to keep?", style = T.Title, color = G.Text)
            Spacer(Modifier.height(4.dp))
            ChoiceCard(
                "Use my backup",
                "${plural(s.info.transactions, "transaction")}, ${plural(s.info.people, "friend")} · backed up ${date(s.info.updatedAt)}. Replaces what's on this phone.",
                primary = true, onClick = onUseBackup,
            )
            ChoiceCard(
                "Keep this phone's data",
                "${plural(s.localTransactions, "transaction")}, ${plural(s.localPeople, "friend")}. Replaces the backup.",
                primary = false, onClick = onKeepPhone,
            )
        }
    }
}

@Composable
private fun ChoiceCard(title: String, sub: String, primary: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f, onClick = onClick)
            .background(if (primary) G.Accent.copy(alpha = 0.08f) else Color(0xFF1B1D24), shape)
            .border(if (primary) 1.5.dp else 1.dp, if (primary) G.Accent else Color(0xFF2C2F38), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = T.Row.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = G.Text)
        Text(sub, style = T.Caption.copy(lineHeight = T.Body.lineHeight), color = G.TextSecondary)
    }
}

@Composable
private fun Problem(message: String, onRetry: () -> Unit, onSkip: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Header("Couldn't check your backup", message, top = {
            Box(Modifier.size(88.dp).background(G.NegativeWash, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.CloudOff, null, tint = G.Negative, modifier = Modifier.size(36.dp))
            }
        })
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "If you skip, this phone won't back up until Splurge can check. It tries again next time you open the app.",
                style = T.Caption, color = G.TextTertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            PrimaryButton("Try again", onRetry)
            SecondaryButton("Skip for now", onSkip, background = Color.Transparent)
        }
    }
}

// =================================================================== Profile › Cloud backup

/** One line for the Profile row and the sheet, e.g. "Backed up 2 min ago". */
fun backupStatusLine(status: CloudBackup.Status, now: Long = System.currentTimeMillis()): String = when (status) {
    CloudBackup.Status.Off -> "Not backing up on this phone yet"
    CloudBackup.Status.Uploading -> "Backing up…"
    CloudBackup.Status.Waiting -> "Waiting for internet"
    is CloudBackup.Status.Failed -> status.message
    is CloudBackup.Status.Saved -> "Backed up ${ago(status.at, now)}"
}

@Composable
fun CloudBackupSheet(
    status: CloudBackup.Status,
    email: String?,
    transactions: Int,
    friends: Int,
    splits: Int,
    onBackUpNow: () -> Unit,
    onDismiss: () -> Unit,
) {
    val off = status == CloudBackup.Status.Off
    val failed = status is CloudBackup.Status.Failed
    GSheet(onDismiss) { _ ->
        Column(Modifier.navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconTile(if (off || failed) Icons.Outlined.CloudOff else Icons.Outlined.CloudDone, if (off || failed) G.Negative else G.Positive)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Cloud backup", style = T.Heading, color = G.Text)
                    Text(backupStatusLine(status), style = T.Caption, color = if (off || failed) G.Negative else G.Positive)
                }
            }
            Text(
                if (off) "Sign out and back in, or reopen Splurge, to check this phone against your backup and turn it on."
                else "Splurge saves your data to your account a few seconds after every change. Sign in on any phone and it all comes back.",
                style = T.Body.copy(lineHeight = T.Row.lineHeight), color = G.TextSecondary,
            )
            Column {
                SheetLine("Account", email ?: "—")
                SheetLine("Transactions", "$transactions")
                SheetLine("Friends", "$friends")
                SheetLine("Splits and paybacks", "$splits")
                SheetLine("Budgets and settings", "Included")
            }
            PrimaryButton(
                if (status == CloudBackup.Status.Uploading) "Backing up…" else "Back up now",
                onBackUpNow,
                enabled = !off && status != CloudBackup.Status.Uploading,
            )
            Text(
                "Your SMS messages themselves are never uploaded, only the transactions Splurge made from them.",
                style = T.Caption, color = G.TextTertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun IconTile(icon: ImageVector, tint: Color) {
    Box(Modifier.size(44.dp).background(tint.copy(alpha = 0.14f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun SheetLine(label: String, value: String) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF26282F)))
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = T.Body, color = G.TextSecondary, modifier = Modifier.weight(1f))
            Text(value, style = T.Body, color = G.Text, maxLines = 1)
        }
    }
}

// =================================================================== Helpers

private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

private fun date(ms: Long): String = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))

private fun dateTime(ms: Long): String = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(ms))

private fun ago(at: Long, now: Long): String {
    val mins = (now - at).coerceAtLeast(0) / 60_000
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "$mins min ago"
        mins < 24 * 60 -> "${mins / 60} h ago"
        else -> "on ${date(at)}"
    }
}
