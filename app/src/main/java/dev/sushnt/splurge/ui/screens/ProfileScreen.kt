package dev.sushnt.splurge.ui.screens

import android.content.Context
import dev.sushnt.splurge.ui.components.GlassHeaderLayout
import androidx.compose.foundation.lazy.rememberLazyListState
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import dev.sushnt.splurge.security.AppLock
import dev.sushnt.splurge.sync.CloudBackup
import dev.sushnt.splurge.security.findFragmentActivity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.Snapshot
import dev.sushnt.splurge.data.TxnSource
import dev.sushnt.splurge.data.TxnType
import dev.sushnt.splurge.data.initialsOf
import dev.sushnt.splurge.sms.BackgroundAccess
import dev.sushnt.splurge.sms.UpiNotificationListener
import dev.sushnt.splurge.sms.UpiNotificationParser
import dev.sushnt.splurge.ui.Dates
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.components.Avatar
import dev.sushnt.splurge.ui.components.Glow
import dev.sushnt.splurge.ui.components.glowCard
import dev.sushnt.splurge.ui.components.pageGlow
import dev.sushnt.splurge.ui.components.BackButton
import dev.sushnt.splurge.ui.components.Banner
import dev.sushnt.splurge.ui.components.CheckCircle
import dev.sushnt.splurge.ui.components.ContextHeader
import dev.sushnt.splurge.ui.components.DangerButton
import dev.sushnt.splurge.ui.components.GSheet
import dev.sushnt.splurge.ui.components.GSwitch
import dev.sushnt.splurge.ui.components.ListRow
import dev.sushnt.splurge.ui.components.PrimaryButton
import dev.sushnt.splurge.ui.components.SecondaryButton
import dev.sushnt.splurge.ui.components.SheetTitle
import dev.sushnt.splurge.ui.components.appear
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.components.topHairline
import dev.sushnt.splurge.ui.goBack
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CardBorder = Color(0xFF23252D)
private val RowLine = Color(0xFF26282F)
private val GroupShape = RoundedCornerShape(20.dp)

private enum class ProfileSheet { UpiId, Split, SignOut, Backup }

// =================================================================== Profile tab

@Composable
fun ProfileTab(vm: MainViewModel, s: Snapshot, onBudget: () -> Unit, onAccounts: () -> Unit, onSignedOut: () -> Unit, onTour: () -> Unit) {
    val context = LocalContext.current
    val prefs = vm.container.prefs
    val scope = rememberCoroutineScope()
    val seen = remember { mutableSetOf<Any>() }

    var smsOn by remember { mutableStateOf(prefs.smsEnabled) }
    var notifAccess by remember { mutableStateOf(UpiNotificationListener.isEnabled(context)) }
    var bgAllowed by remember { mutableStateOf(BackgroundAccess.isAllowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifAccess = UpiNotificationListener.isEnabled(context)
        bgAllowed = BackgroundAccess.isAllowed(context)
    }
    var newTxn by remember { mutableStateOf(prefs.notifyNewTransactions) }
    var budgetNotif by remember { mutableStateOf(prefs.notifyBudget) }
    var hide by remember { mutableStateOf(prefs.hideAmounts) }
    var lockOn by remember { mutableStateOf(prefs.appLock) }
    var suggestOn by remember { mutableStateOf(prefs.suggestionsOn) }
    val backup = vm.container.backup
    val backupStatus by backup.status.collectAsStateWithLifecycle()
    // Turning the lock on or off needs your fingerprint, so nobody else can switch it off.
    fun setLock(on: Boolean) {
        val activity = context.findFragmentActivity() ?: return
        val why = AppLock.unavailableReason(context)
        if (on && why != null) {
            Toast.makeText(context, why, Toast.LENGTH_LONG).show()
            return
        }
        if (why != null) { lockOn = false; prefs.appLock = false; return }
        AppLock.prompt(
            activity,
            title = if (on) "Turn on app lock" else "Turn off app lock",
            subtitle = "Confirm it's you",
            onSuccess = { lockOn = on; prefs.appLock = on },
            onError = { msg -> msg?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } },
        )
    }
    var upiId by remember { mutableStateOf(prefs.upiId) }
    var split by remember { mutableStateOf(prefs.defaultSplit) }
    var sheet by remember { mutableStateOf<ProfileSheet?>(null) }
    var exporting by remember { mutableStateOf(false) }

    val budget = s.budget
    val accounts = s.transactions.mapNotNull { it.account }.distinct().size
    val splitLabel = SplitMode.entries.firstOrNull { it.name == split }?.label ?: "Equally"

    LazyColumn(
        Modifier.fillMaxSize().pageGlow(Glow.Spend, x = 1f),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        item(key = "title") {
            Text("Profile", style = T.Heading, color = G.Text, modifier = Modifier.padding(start = 4.dp, top = 8.dp).appear(0, "title", seen))
        }
        item(key = "me") { Box(Modifier.appear(1, "me", seen)) { ProfileCard(vm) } }

        item(key = "tracking") {
            Group("Tracking", "Splurge only reads bank and payment messages. Everything stays on this phone.", Modifier.appear(2, "tracking", seen)) {
                SettingRow(Icons.Outlined.Sms, "Bank SMS", sub = "Reads alerts from your bank", first = true) {
                    GSwitch(smsOn) { smsOn = it; prefs.smsEnabled = it }
                }
                SettingRow(
                    Icons.Outlined.NotificationsActive, "UPI app notifications",
                    sub = if (notifAccess) "Catches payments that get no SMS" else "Off. Tap to allow notification access",
                    value = if (notifAccess) "On" else "Off",
                    onClick = { UpiNotificationListener.openSettings(context) },
                )
                SettingRow(
                    Icons.Outlined.BatteryChargingFull, "Run in background",
                    sub = if (bgAllowed) "Bank SMS are read the moment they arrive" else "Off. Some SMS are only picked up when you open Splurge",
                    value = if (bgAllowed) "Allowed" else "Off",
                    onClick = { BackgroundAccess.request(context) },
                )
                SettingRow(Icons.Outlined.AccountBalance, "Accounts and payment sources", value = if (accounts > 0) "$accounts" else null, onClick = onAccounts)
            }
        }

        item(key = "budget") {
            Group("Budget", modifier = Modifier.appear(3, "budget", seen)) {
                SettingRow(Icons.Outlined.TrackChanges, "Monthly budget", value = budget?.let { Money.format(it.monthlyPaise, decimals = false) } ?: "Not set", first = true, onClick = onBudget)
                SettingRow(Icons.Outlined.PieChart, "Category limits", value = if (s.limits.isEmpty()) "None" else "${s.limits.size} set", onClick = onBudget)
                SettingRow(Icons.Outlined.CalendarMonth, "Month starts on", value = ordinal(budget?.resetDay ?: 1), onClick = onBudget)
                if (budget != null) {
                    SettingRow(Icons.Outlined.WarningAmber, "Warn me at 80%") {
                        GSwitch(budget.alertAt80) { on -> vm.run { setBudgetAlert(on) } }
                    }
                }
            }
        }

        item(key = "friends") {
            Group("Friends and splitting", modifier = Modifier.appear(4, "friends", seen)) {
                SettingRow(
                    Icons.Outlined.AlternateEmail, "Your UPI ID",
                    sub = "Added to reminders so friends pay in one tap",
                    value = upiId.ifBlank { "Add" }, first = true,
                    onClick = { sheet = ProfileSheet.UpiId },
                )
                SettingRow(Icons.AutoMirrored.Outlined.CallSplit, "Default split", value = splitLabel, onClick = { sheet = ProfileSheet.Split })
            }
        }

        item(key = "notifications") {
            Group("Notifications", modifier = Modifier.appear(5, "notifications", seen)) {
                SettingRow(Icons.Outlined.Notifications, "New transactions", first = true) {
                    GSwitch(newTxn) { newTxn = it; prefs.notifyNewTransactions = it }
                }
                SettingRow(Icons.Outlined.WarningAmber, "Budget alerts") {
                    GSwitch(budgetNotif) { budgetNotif = it; prefs.notifyBudget = it }
                }
                SettingRow(Icons.Outlined.AutoAwesome, "Suggestions", sub = "Tips for features you haven't turned on") {
                    GSwitch(suggestOn) { suggestOn = it; prefs.suggestionsOn = it }
                }
            }
        }

        item(key = "privacy") {
            Group("Privacy and security", modifier = Modifier.appear(6, "privacy", seen)) {
                SettingRow(Icons.Outlined.Lock, "App lock", sub = "Fingerprint or screen lock to open Splurge", first = true) {
                    GSwitch(lockOn) { setLock(it) }
                }
                SettingRow(Icons.Outlined.VisibilityOff, "Hide amounts on Home", sub = "Tap the total to show it") {
                    GSwitch(hide) { hide = it; prefs.hideAmounts = it }
                }
            }
        }

        item(key = "data") {
            Group("Your data", modifier = Modifier.appear(7, "data", seen)) {
                val backingUp = backupStatus != CloudBackup.Status.Off
                SettingRow(
                    if (backingUp) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff, "Cloud backup",
                    sub = backupStatusLine(backupStatus),
                    value = if (backingUp) "On" else "Off", first = true,
                    onClick = { sheet = ProfileSheet.Backup },
                )
                SettingRow(
                    Icons.Outlined.FileDownload, "Export transactions",
                    sub = "A spreadsheet file you can save or send",
                    value = if (exporting) "Preparing…" else "CSV",
                    onClick = {
                        if (!exporting) scope.launch {
                            exporting = true
                            runCatching { exportCsv(context, vm) }
                            exporting = false
                        }
                    },
                )
                SettingRow(Icons.Outlined.Explore, "Replay app tour", sub = "A 30-second look around Splurge", onClick = onTour)
                SettingRow(Icons.Outlined.Info, "Version", value = appVersion(context))
            }
        }

        item(key = "signout") {
            Group(modifier = Modifier.appear(8, "signout", seen)) {
                SettingRow(Icons.AutoMirrored.Outlined.Logout, "Sign out", first = true, danger = true, chevron = false, onClick = { sheet = ProfileSheet.SignOut })
            }
        }
    }

    when (sheet) {
        ProfileSheet.Backup -> CloudBackupSheet(
            status = backupStatus,
            email = vm.container.auth.user?.email,
            transactions = s.transactions.size,
            friends = s.people.size,
            splits = s.shares.map { it.transactionId }.distinct().size + s.settlements.size,
            onBackUpNow = { vm.container.appScope.launch { backup.upload() } },
            onDismiss = { sheet = null },
        )
        ProfileSheet.UpiId -> UpiIdSheet(upiId, onSave = { upiId = it; prefs.upiId = it }, onDismiss = { sheet = null })
        ProfileSheet.Split -> SplitSheet(split, onPick = { split = it; prefs.defaultSplit = it }, onDismiss = { sheet = null })
        ProfileSheet.SignOut -> SignOutSheet(
            onSignOut = {
                scope.launch {
                    vm.container.auth.signOut(context)
                    onSignedOut()
                }
            },
            onDismiss = { sheet = null },
        )
        null -> Unit
    }
}

@Composable
private fun ProfileCard(vm: MainViewModel) {
    val user = vm.container.auth.user
    val name = user?.displayName?.takeIf { it.isNotBlank() } ?: "Your account"
    val viaGoogle = user?.providerData?.any { it.providerId == "google.com" } == true
    val phone = user?.phoneNumber?.takeIf { it.isNotBlank() }
    Column(
        Modifier.fillMaxWidth().glowCard(Glow.Spend, GroupShape, fromRight = true, alpha = 0.22f).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(initialsOf(name), size = 56.dp, highlighted = true, style = T.Title)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = T.Title, color = G.Text)
                user?.email?.takeIf { it.isNotBlank() }?.let { Text(it, style = T.Body, color = G.TextSecondary) }
                phone?.let { Text(formatPhone(it), style = T.Body, color = G.TextSecondary) }
            }
        }
        Row(
            Modifier.fillMaxWidth().topHairline(RowLine).padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val how = if (viaGoogle) "Signed in with Google" else "Signed in with email"
            Text(how, style = T.Caption, color = G.TextTertiary)
        }
    }
}

// =================================================================== Accounts and sources

@Composable
fun AccountsScreen(vm: MainViewModel, nav: NavHostController) {
    val context = LocalContext.current
    val prefs = vm.container.prefs
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: Snapshot.Empty
    var excluded by remember { mutableStateOf(prefs.excludedAccounts) }
    var notifAccess by remember { mutableStateOf(UpiNotificationListener.isEnabled(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { notifAccess = UpiNotificationListener.isEnabled(context) }

    val accounts = s.transactions.filter { it.account != null }.groupBy { it.account!! }
        .toList().sortedByDescending { it.second.size }

    // The header stays pinned; the list scrolls behind it through frosted glass.
    val listState = rememberLazyListState()
    GlassHeaderLayout(
        listState,
        Modifier.fillMaxSize().background(G.Ground),
        header = {
            ContextHeader("Accounts and sources", leading = { BackButton { nav.goBack() } })
        },
    ) { top ->
        LazyColumn(
            Modifier.weight(1f), state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            if (!notifAccess) {
                item(key = "access") {
                    Banner(
                        text = "UPI app notifications are off",
                        sub = "Turn them on to catch payments that get no SMS",
                        action = "Allow",
                        onClick = { UpiNotificationListener.openSettings(context) },
                    )
                }
            }
            item(key = "banks") {
                Group(
                    "Bank accounts",
                    if (accounts.isEmpty()) "Accounts show up here once Splurge reads your bank SMS."
                    else "Turn an account off to keep its spending out of your budget, like a savings account.",
                ) {
                    if (accounts.isEmpty()) {
                        Text("None found yet", style = T.Body, color = G.TextTertiary, modifier = Modifier.padding(vertical = 18.dp))
                    }
                    accounts.forEachIndexed { i, (account, txns) ->
                        val counted = account !in excluded
                        SettingRow(
                            Icons.Outlined.AccountBalance, account,
                            sub = "${txns.size} transactions" + if (counted) "" else " · not in your budget",
                            first = i == 0,
                        ) {
                            GSwitch(counted) { on ->
                                excluded = if (on) excluded - account else excluded + account
                                prefs.excludedAccounts = excluded
                                vm.run { setAccountCounted(account, on) }
                            }
                        }
                    }
                }
            }
            item(key = "apps") {
                Group("UPI apps Splurge reads", "Paying with another app? Tell us and it can be added.") {
                    UpiNotificationParser.apps.entries.forEachIndexed { i, (pkg, name) ->
                        val last = s.transactions.filter { it.notificationApp == pkg }.maxOfOrNull { it.timestamp }
                        SettingRow(Icons.Outlined.PhoneAndroid, name, value = last?.let { "Seen ${Dates.shortDay(it)}" } ?: "Not used yet", first = i == 0, chevron = false)
                    }
                }
            }
        }
    }
}

// =================================================================== Pieces

@Composable
private fun Group(title: String? = null, note: String? = null, modifier: Modifier = Modifier, rows: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) Text(title.uppercase(), style = T.CaptionStrong, color = G.TextTertiary, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().background(G.Card, GroupShape).border(1.dp, CardBorder, GroupShape).padding(horizontal = 16.dp), content = rows)
        if (note != null) Text(note, style = T.Caption, color = G.TextTertiary, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
    }
}

/** One settings line: icon, title (and note), then a value with an arrow, or a switch. */
@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    sub: String? = null,
    value: String? = null,
    first: Boolean = false,
    danger: Boolean = false,
    chevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val base = Modifier.fillMaxWidth().heightIn(min = 56.dp).let { if (first) it else it.topHairline(RowLine) }
    Row(
        (if (onClick != null) base.bounceClick(pressedScale = 0.98f, onClick = onClick) else base).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(32.dp).background(if (danger) G.NegativeWash else Color(0xFF23252D), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (danger) G.Negative else G.TextSecondary, modifier = Modifier.size(16.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = T.BodyMedium.copy(fontSize = T.Row.fontSize.times(0.94f)), color = if (danger) G.Negative else G.Text)
            if (sub != null) Text(sub, style = T.Caption, color = G.TextTertiary)
        }
        if (value != null) Text(value, style = T.Body, color = G.TextSecondary, maxLines = 1)
        when {
            trailing != null -> trailing()
            onClick != null && chevron -> Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = G.Outline, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun UpiIdSheet(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    val valid = text.isBlank() || Regex("""^[\w.\-]{2,}@[A-Za-z]{2,}$""").matches(text.trim())
    GSheet(onDismiss) { dismiss ->
        Column(Modifier.navigationBarsPadding()) {
            SheetTitle("Your UPI ID", "Added to reminders as a pay link, so friends can pay you in one tap.")
            BasicTextField(
                value = text,
                onValueChange = { text = it.trim() },
                singleLine = true,
                textStyle = T.Row.copy(color = G.Text),
                cursorBrush = SolidColor(G.Accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box(
                        Modifier.fillMaxWidth().height(52.dp).background(G.Ground, RoundedCornerShape(14.dp))
                            .border(1.5.dp, if (valid) G.Accent else G.Negative, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (text.isEmpty()) Text("yourname@okhdfc", style = T.Row, color = G.TextTertiary)
                        inner()
                    }
                },
            )
            Text(
                if (valid) "Find it in your UPI app's profile." else "That doesn't look like a UPI ID. It looks like name@bank.",
                style = T.Caption, color = if (valid) G.TextTertiary else G.Negative,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton("Save", enabled = valid, onClick = { onSave(text.trim()); dismiss() })
        }
    }
}

@Composable
private fun SplitSheet(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val notes = mapOf(
        SplitMode.EQUAL to "Everyone pays the same",
        SplitMode.EXACT to "Type each person's amount",
        SplitMode.PERCENT to "Give each person a percentage",
    )
    GSheet(onDismiss) { dismiss ->
        Column(Modifier.navigationBarsPadding()) {
            SheetTitle("Default split", "How a new split starts. You can still change it on each expense.")
            SplitMode.entries.forEachIndexed { i, mode ->
                ListRow(
                    title = mode.label,
                    subtitle = notes[mode],
                    divider = i > 0,
                    onClick = { onPick(mode.name); dismiss() },
                ) { CheckCircle(current == mode.name, ringBackground = G.Card) }
            }
        }
    }
}

@Composable
private fun SignOutSheet(onSignOut: () -> Unit, onDismiss: () -> Unit) {
    GSheet(onDismiss) { dismiss ->
        Column(Modifier.navigationBarsPadding()) {
            Box(Modifier.size(48.dp).background(G.NegativeWash, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = G.Negative, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("Sign out of Splurge?", style = T.Heading, color = G.Text)
            Spacer(Modifier.height(8.dp))
            Text(
                "Your transactions, friends and budget stay on this phone. Sign back in any time to pick up where you left off.",
                style = T.Body.copy(lineHeight = T.Row.lineHeight), color = G.TextSecondary,
            )
            Spacer(Modifier.height(28.dp))
            DangerButton("Sign out", onClick = { dismiss(); onSignOut() })
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Cancel", dismiss, background = Color.Transparent)
        }
    }
}

// =================================================================== Helpers

private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}

/** "+919876543210" → "+91 98765 43210" */
private fun formatPhone(p: String): String =
    if (p.startsWith("+91") && p.length == 13) "+91 ${p.substring(3, 8)} ${p.substring(8)}" else p

private fun appVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.0"

/** Writes every transaction to a CSV file and opens the share sheet for it. */
private suspend fun exportCsv(context: Context, vm: MainViewModel) {
    val file = withContext(Dispatchers.IO) {
        val rows = vm.repo.allTransactions()
        val when_ = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        fun q(v: String?) = "\"" + (v ?: "").replace("\"", "\"\"") + "\""
        val csv = buildString {
            append("Date,Description,Category,Type,Amount (INR),Account,Source,Counted in budget,Note\n")
            for (t in rows) {
                append(
                    listOf(
                        q(when_.format(Date(t.timestamp))),
                        q(t.merchant),
                        q(t.category.label),
                        q(if (t.type == TxnType.DEBIT) "Spent" else "Received"),
                        Money.toInput(t.amountPaise),
                        q(t.account),
                        q(when (t.source) { TxnSource.SMS -> "Bank SMS"; TxnSource.NOTIFICATION -> "UPI app"; TxnSource.MANUAL -> "Added by you" }),
                        if (t.countInBudget) "Yes" else "No",
                        q(t.note),
                    ).joinToString(","),
                )
                append('\n')
            }
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        File(dir, "splurge-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.csv").apply { writeText(csv) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, "Splurge transactions")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Export transactions"))
}
