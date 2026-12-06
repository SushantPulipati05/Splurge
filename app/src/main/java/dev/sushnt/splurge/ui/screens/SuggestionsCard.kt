package dev.sushnt.splurge.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.sushnt.splurge.container
import dev.sushnt.splurge.security.AppLock
import dev.sushnt.splurge.security.findFragmentActivity
import dev.sushnt.splurge.sms.BackgroundAccess
import dev.sushnt.splurge.sms.UpiNotificationListener
import dev.sushnt.splurge.suggest.Suggestion
import dev.sushnt.splurge.suggest.Suggestions
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.components.Glow
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.components.glowCard
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.launch

private data class SuggestionCopy(val icon: ImageVector, val title: String, val sub: String)

private fun copyOf(s: Suggestion) = when (s) {
    Suggestion.Sms -> SuggestionCopy(Icons.Outlined.Sms, "Read bank SMS", "Logs payments for you")
    Suggestion.UpiNotifications -> SuggestionCopy(Icons.Outlined.NotificationsActive, "UPI app notifications", "Catches payments with no SMS")
    Suggestion.Background -> SuggestionCopy(Icons.Outlined.BatteryChargingFull, "Run in background", "Picks up SMS straight away")
    Suggestion.AppLock -> SuggestionCopy(Icons.Outlined.Fingerprint, "Fingerprint lock", "Keeps spending private")
}

/**
 * "Make Splurge easier": optional features that are off, each with Turn on and No thanks.
 * Shows nothing when there's nothing to suggest. Later hides it for 3 days; No thanks for 30.
 */
@Composable
fun SuggestionsCard(vm: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = context.container
    val prefs = container.prefs
    // Bumped whenever something might have changed (back from settings, a choice made).
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val due = remember(tick) { Suggestions.due(context, prefs) }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.READ_SMS] == true) {
            prefs.smsEnabled = true
            container.appScope.launch { container.smsImporter.importRecent(days = 30) }
        } else {
            // Asked before and refused: Android won't ask again, so open Splurge's settings instead.
            Toast.makeText(context, "Allow SMS under Permissions", Toast.LENGTH_LONG).show()
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        }
        tick++
    }

    fun turnOn(item: Suggestion) {
        when (item) {
            Suggestion.Sms ->
                if (container.smsImporter.hasPermission()) { prefs.smsEnabled = true; tick++ }
                else smsLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
            Suggestion.UpiNotifications -> UpiNotificationListener.openSettings(context)
            Suggestion.Background -> BackgroundAccess.request(context)
            Suggestion.AppLock -> {
                val activity = context.findFragmentActivity() ?: return
                AppLock.prompt(
                    activity, title = "Turn on app lock", subtitle = "Confirm it's you",
                    onSuccess = { prefs.appLock = true; tick++ },
                )
            }
        }
    }

    // Tapped "Turn on" in a suggestion notification: do it now, once the lock screen is out of the way.
    val pending = vm.pendingSuggestion
    LaunchedEffect(pending, vm.unlocked) {
        if (pending == null || !vm.unlocked) return@LaunchedEffect
        vm.pendingSuggestion = null
        tick++
        Suggestion.from(pending)?.let { turnOn(it) }
    }

    if (due.isEmpty()) return

    Column(
        modifier.fillMaxWidth().glowCard(Glow.Spend, RoundedCornerShape(20.dp), alpha = 0.16f)
            .padding(start = 16.dp, end = 10.dp, top = 16.dp, bottom = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(36.dp).background(G.AccentWash, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = G.Accent, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("Make Splurge easier", style = T.BodyStrong, color = G.Text)
                Text("Optional. Turn on whatever helps you.", style = T.Caption, color = G.TextSecondary)
            }
            Text(
                "Later", style = T.CaptionStrong, color = G.TextTertiary,
                modifier = Modifier.bounceClick { Suggestions.later(prefs, due); tick++ }.padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
        due.forEachIndexed { i, item ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(end = 6.dp).height(1.dp).background(Color(0xFF26282F)))
            SuggestionRow(item, onTurnOn = { turnOn(item) }, onNoThanks = { Suggestions.noThanks(prefs, item); tick++ })
        }
    }
}

@Composable
private fun SuggestionRow(item: Suggestion, onTurnOn: () -> Unit, onNoThanks: () -> Unit) {
    val c = copyOf(item)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).background(Color(0xFF23252D), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, tint = G.TextSecondary, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(c.title, style = T.BodyMedium, color = G.Text, maxLines = 1)
            Text(c.sub, style = T.Caption, color = G.TextTertiary, maxLines = 1)
        }
        Box(
            Modifier.height(32.dp).bounceClick(onClick = onTurnOn).background(G.Accent, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Turn on", style = T.CaptionStrong, color = G.AccentInk) }
        Box(
            Modifier.size(32.dp).bounceClick(onClick = onNoThanks),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Close, "No thanks", tint = G.TextTertiary, modifier = Modifier.size(16.dp)) }
    }
}
