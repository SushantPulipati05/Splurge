package dev.sushnt.splurge.ui.screens

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.text.style.TextAlign
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import dev.sushnt.splurge.container
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.ContactsReader
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.PayMethod
import dev.sushnt.splurge.data.PhoneContact
import dev.sushnt.splurge.data.SettleDirection
import dev.sushnt.splurge.data.Snapshot
import dev.sushnt.splurge.data.TransactionEntity
import dev.sushnt.splurge.data.initialsOf
import dev.sushnt.splurge.ui.Dates
import dev.sushnt.splurge.ui.MainViewModel
import dev.sushnt.splurge.ui.components.AmountInput
import dev.sushnt.splurge.ui.components.AnimatedMoney
import dev.sushnt.splurge.ui.components.Avatar
import dev.sushnt.splurge.ui.components.CategoryIcon
import dev.sushnt.splurge.ui.components.CheckCircle
import dev.sushnt.splurge.ui.components.Chip
import dev.sushnt.splurge.ui.components.GSheet
import dev.sushnt.splurge.ui.components.GSwitch
import dev.sushnt.splurge.ui.components.HeroAmount
import dev.sushnt.splurge.ui.components.InlineField
import dev.sushnt.splurge.ui.components.ListRow
import dev.sushnt.splurge.ui.components.PrimaryButton
import dev.sushnt.splurge.ui.components.SecondaryButton
import dev.sushnt.splurge.ui.components.SegmentedControl
import dev.sushnt.splurge.ui.components.SectionLabel
import dev.sushnt.splurge.ui.components.SuccessCheck
import dev.sushnt.splurge.ui.components.TextAction
import dev.sushnt.splurge.ui.components.bottomHairline
import dev.sushnt.splurge.ui.components.bounceClick
import dev.sushnt.splurge.ui.components.topHairline
import dev.sushnt.splurge.ui.theme.G
import dev.sushnt.splurge.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

// ---------------------------------------------------------------- Settle up

@Composable
fun SettleUpSheet(vm: MainViewModel, s: Snapshot, personId: Long, presetPaise: Long? = null, onDismiss: () -> Unit) {
    val person = s.peopleById[personId] ?: return
    val first = person.name.substringBefore(' ')
    val balance = s.balanceOf(personId)
    val owed = abs(balance)
    val theyOweMe = balance > 0
    var amountText by remember { mutableStateOf(Money.toInput(presetPaise?.coerceAtMost(owed) ?: owed)) }
    var method by remember { mutableStateOf(PayMethod.APP) }
    var note by remember { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText) ?: 0L
    val part = if (amount == owed) 0 else 1

    // Paying them back straight from your UPI app.
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var upiText by remember { mutableStateOf(person.upiId.orEmpty()) }
    var upiSaved by remember { mutableStateOf(person.upiId) }
    val upiNow = (upiSaved ?: upiText).trim()
    val upiValid = Regex("""^[\w.\-]{2,}@[A-Za-z]{2,}$""").matches(upiNow)
    var payError by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf(0L) }
    var balanceAtPay by remember { mutableStateOf(balance) }
    val payLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        // UPI apps send back "...&Status=SUCCESS&..." (or FAILURE). Some send nothing at all.
        val response = res.data?.getStringExtra("response") ?: res.data?.getStringExtra("Status").orEmpty()
        val status = Regex("(?i)status=([a-z]+)").find(response)?.groupValues?.get(1)?.uppercase() ?: response.trim().uppercase()
        val success = when (status) { "SUCCESS" -> true; "FAILURE", "FAILED" -> false; else -> null }
        vm.run { finishUpiPayment(success) }
        when (success) {
            true -> done = true
            false -> payError = "That payment didn't go through. Try another UPI app, or copy the UPI ID and pay from any app."
            null -> waiting = true
        }
    }
    // Waiting, and the bank's message arrived while the sheet is open: show the tick.
    LaunchedEffect(waiting, balance) { if (waiting && balance >= balanceAtPay + paying) done = true }

    fun payWithUpi() {
        payError = null
        if (upiSaved == null) { vm.run { setPersonUpi(personId, upiNow) }; upiSaved = upiNow }
        paying = amount
        balanceAtPay = balance
        vm.repo.startUpiPayment(personId, amount)
        val uri = android.net.Uri.parse(
            "upi://pay?pa=${android.net.Uri.encode(upiNow)}&pn=${android.net.Uri.encode(person.name)}" +
                "&am=${String.format(java.util.Locale.US, "%.2f", amount / 100.0)}&cu=INR&tn=${android.net.Uri.encode("Splurge settle up")}"
        )
        val chooser = android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_VIEW, uri), "Pay $first with")
        runCatching { payLauncher.launch(chooser) }.onFailure { payError = "No UPI app found on this phone." }
    }

    GSheet(onDismiss) { dismiss ->
        AnimatedContent(
            targetState = when { done -> 2; waiting -> 1; else -> 0 },
            transitionSpec = { (fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.95f)) togetherWith fadeOut(tween(150)) },
            label = "settle",
        ) { stage ->
            if (stage == 1) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(36.dp), color = G.Accent, strokeWidth = 3.dp)
                    Text("Waiting for your bank", style = T.Heading, color = G.Text)
                    Text(
                        "As soon as the SMS or UPI notification for ${Money.format(paying)} arrives, Splurge marks it settled with $first. You can close this.",
                        style = T.Body, color = G.TextSecondary, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.size(8.dp))
                    PrimaryButton("Done", dismiss)
                }
            } else if (stage == 0) {
                Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(initialsOf(person.name), size = 40.dp)
                        Column {
                            Text(if (theyOweMe) "Settle up with $first" else "Pay $first back", style = T.Title, color = G.Text)
                            Text(
                                if (owed == 0L) "You're all square" else if (theyOweMe) "Owes you ${Money.format(owed)}" else "You owe ${Money.format(owed)}",
                                style = T.Caption, color = G.TextSecondary,
                            )
                        }
                    }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (theyOweMe) "$first paid you" else "You paid $first", style = T.BodyMedium, color = G.TextSecondary)
                        AmountInput(amountText, { amountText = it })
                        SegmentedControl(
                            listOf("Full amount", "Part of it"), part,
                            onSelect = { if (it == 0) amountText = Money.toInput(owed) else amountText = "" },
                            track = G.Ground,
                        )
                        ExpandIn(amount > owed) {
                            Text("That's more than ${Money.format(owed)}", style = T.Caption, color = G.Negative)
                        }
                    }
                    if (!theyOweMe && owed > 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (upiSaved == null) {
                                InlineField("$first's UPI ID", upiText, { upiText = it.trim(); payError = null }, placeholder = "name@bank")
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("To $upiSaved", style = T.Caption, color = G.TextSecondary, modifier = Modifier.weight(1f))
                                    TextAction("Change", { upiText = upiSaved.orEmpty(); upiSaved = null })
                                }
                            }
                            PrimaryButton(
                                text = "Pay ${Money.format(amount)} with UPI",
                                enabled = amount in 1..owed && upiValid,
                                onClick = ::payWithUpi,
                            )
                            ExpandIn(payError != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(payError.orEmpty(), style = T.Caption, color = G.Negative)
                                    if (upiValid) TextAction("Copy UPI ID and pay myself", {
                                        clipboard.setText(AnnotatedString(upiNow))
                                        paying = amount
                                        balanceAtPay = balance
                                        vm.repo.startUpiPayment(personId, amount)
                                        waiting = true
                                    })
                                }
                            }
                            Text(
                                "Splurge marks it settled when your bank confirms the payment.",
                                style = T.Caption, color = G.TextTertiary,
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            )
                        }
                        Text("Or record a payment you've already made", style = T.CaptionStrong, color = G.TextSecondary, modifier = Modifier.topHairline().padding(top = 16.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionLabel("Paid with")
                        Row {
                            PayMethod.entries.forEach { m ->
                                Chip(m.label, method == m, { method = m }, idle = G.Raised)
                                Spacer(Modifier.size(8.dp))
                            }
                        }
                    }
                    Column(Modifier.topHairline()) {
                        InlineField("Note", note, { note = it }, placeholder = "Optional")
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val record: () -> Unit = {
                                vm.run {
                                    recordSettlement(
                                        personId, amount,
                                        if (theyOweMe) SettleDirection.THEY_PAID_ME else SettleDirection.I_PAID_THEM,
                                        method, note,
                                    )
                                }
                                done = true
                        }
                        if (theyOweMe || owed == 0L) {
                            PrimaryButton(text = "Record ${Money.format(amount)} payment", enabled = amount in 1..owed, onClick = record)
                        } else {
                            SecondaryButton("Record ${Money.format(amount)} as paid", onClick = { if (amount in 1..owed) record() })
                        }
                        Text(
                            "This only updates your records. No money is moved.",
                            style = T.Caption, color = G.TextTertiary,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
            } else {
                LaunchedEffect(Unit) { delay(1400); dismiss() }
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SuccessCheck()
                    Text(if (!theyOweMe && paying > 0) "Paid $first" else "Payment recorded", style = T.Heading, color = G.Text)
                    val left = s.balanceOf(personId)
                    if (left == 0L) Text("You and $first are all square", style = T.Body, color = G.TextSecondary)
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (left > 0) "$first still owes you " else "You still owe ", style = T.Body, color = G.TextSecondary)
                        AnimatedMoney(abs(left), T.BodyStrong, G.Text)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Remind

private enum class SendVia(val label: String, val icon: ImageVector) {
    SMS("Text message", Icons.Outlined.Sms),
    SHARE("Share", Icons.Outlined.Share),
    COPY("Copy text", Icons.Outlined.ContentCopy),
}

fun reminderMessage(s: Snapshot, personId: Long, breakdown: Boolean, upiId: String = ""): String {
    val base = reminderText(s, personId, breakdown)
    val owed = s.balanceOf(personId)
    if (upiId.isBlank() || owed <= 0 || base.isEmpty()) return base
    val amount = Money.toInput(owed)
    return "$base\n\nPay here: upi://pay?pa=${android.net.Uri.encode(upiId)}&am=$amount&cu=INR"
}

private fun reminderText(s: Snapshot, personId: Long, breakdown: Boolean): String {
    val p = s.peopleById[personId] ?: return ""
    val first = p.name.substringBefore(' ')
    val owed = s.balanceOf(personId)
    val sb = StringBuilder("Hey $first! Quick reminder that you owe me ${Money.format(owed)}")
    if (breakdown) {
        val items = s.historyFor(personId).filter { it.delta > 0 }.take(5)
        if (items.isNotEmpty()) {
            sb.append(":\n")
            items.forEach { sb.append("· ${it.title}, ${Money.format(it.delta)}\n") }
            sb.append("No rush, thanks!")
            return sb.toString()
        }
    }
    sb.append(". No rush, thanks!")
    return sb.toString()
}

@Composable
fun RemindSheet(s: Snapshot, personId: Long, onDismiss: () -> Unit) {
    val person = s.peopleById[personId] ?: return
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var breakdown by remember { mutableStateOf(true) }
    val upiId = remember { context.container.prefs.upiId }
    var message by remember { mutableStateOf(reminderMessage(s, personId, true, upiId)) }
    var via by remember { mutableStateOf(if (person.phone != null) SendVia.SMS else SendVia.SHARE) }

    GSheet(onDismiss) { dismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                Text("Remind ${person.name.substringBefore(' ')}", style = T.Title, color = G.Text)
                Text("They owe you ${Money.format(s.balanceOf(personId))}", style = T.Caption, color = G.TextSecondary)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Message")
                BasicTextField(
                    value = message,
                    onValueChange = { message = it },
                    textStyle = T.Body.copy(color = G.Text),
                    cursorBrush = SolidColor(G.Accent),
                    modifier = Modifier.fillMaxWidth()
                        .background(G.BubbleBlue, RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().topHairline().bottomHairline().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Include breakdown", style = T.Row, color = G.Text)
                    Text("List each shared expense", style = T.Caption, color = G.TextSecondary)
                }
                GSwitch(breakdown) { breakdown = it; message = reminderMessage(s, personId, it, upiId) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Send with")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SendVia.entries.forEach { v ->
                        val enabled = v != SendVia.SMS || person.phone != null
                        val active = via == v
                        val bg by animateColorAsState(if (active) G.AccentWash else G.Raised, label = "viaBg")
                        val ring by animateColorAsState(if (active) G.Accent else Color.Transparent, label = "viaRing")
                        val fg by animateColorAsState(if (active) G.Accent else if (enabled) G.TextSecondary else G.Outline, label = "viaFg")
                        Column(
                            Modifier.weight(1f).height(64.dp).bounceClick(enabled = enabled) { via = v }
                                .background(bg, RoundedCornerShape(16.dp)).border(1.5.dp, ring, RoundedCornerShape(16.dp)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(v.icon, null, tint = fg, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(v.label, style = T.Caption, color = fg)
                        }
                    }
                }
            }
            PrimaryButton("Send reminder", onClick = {
                when (via) {
                    SendVia.SMS -> context.startActivity(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${person.phone}")).putExtra("sms_body", message)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    SendVia.SHARE -> context.startActivity(
                        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), "Send reminder")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    SendVia.COPY -> {
                        clipboard.setText(AnnotatedString(message))
                        Toast.makeText(context, "Reminder copied", Toast.LENGTH_SHORT).show()
                    }
                }
                dismiss()
            })
        }
    }
}

// ---------------------------------------------------------------- New from SMS

@Composable
fun NewDetectedSheet(vm: MainViewModel, txn: TransactionEntity, onSplit: () -> Unit, onDismiss: () -> Unit) {
    var category by remember { mutableStateOf(txn.category) }
    GSheet(onDismiss) { dismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Sms, null, tint = G.TextTertiary, modifier = Modifier.size(13.dp))
                Text("New from SMS · ${Dates.dayTime(txn.timestamp)}", style = T.Caption, color = G.TextTertiary)
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedContent(category, transitionSpec = { scaleIn(tween(250), initialScale = 0.6f) + fadeIn() togetherWith fadeOut(tween(120)) }, label = "catIcon") {
                    CategoryIcon(it, size = 48.dp, iconSize = 22.dp)
                }
                Text(txn.merchant, style = T.Heading, color = G.Text)
                HeroAmount(txn.amountPaise)
                Text(listOfNotNull(txn.account, Dates.time(txn.timestamp)).joinToString(" · "), style = T.Caption, color = G.TextSecondary)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel("Category")
                CategoryChips(category, { category = it }, idle = G.Raised)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton("Split it", {
                    vm.run { markReviewed(txn.id, category) }
                    onDismiss()
                    onSplit()
                }, Modifier.weight(1f), background = G.Raised)
                PrimaryButton("Looks right", {
                    vm.run { markReviewed(txn.id, category) }
                    dismiss()
                }, Modifier.weight(1f))
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextAction("Not a purchase? Ignore it", {
                    vm.run { ignoreTransaction(txn.id) }
                    dismiss()
                }, color = G.TextSecondary)
            }
        }
    }
}

@Composable
fun CategoryChips(selected: Category, onSelect: (Category) -> Unit, idle: Color = G.Card, includeIncome: Boolean = false) {
    val list = if (includeIncome) Category.entries else Category.spending
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.name }) { c -> Chip(c.label, c == selected, { onSelect(c) }, idle = idle) }
    }
}

// ---------------------------------------------------------------- People picker

/** Pick who to split with: your people, your phone contacts, or someone new by name. */
@Composable
fun PeoplePickerSheet(vm: MainViewModel, s: Snapshot, initial: Set<Long>, onDone: (Set<Long>) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected = remember { mutableStateListOf<Long>().apply { addAll(initial) } }
    var query by remember { mutableStateOf("") }
    var permissionAsked by remember { mutableIntStateOf(0) }
    var hasContacts by remember { mutableStateOf(ContactsReader.hasPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasContacts = granted
        permissionAsked++
    }
    val contacts by produceState(emptyList<PhoneContact>(), hasContacts) { value = ContactsReader.load(context) }
    val knownPhones = s.people.mapNotNull { it.phone }.toSet()
    val q = query.trim()
    val people = s.people.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
    val matchingContacts = contacts.filter { it.phone !in knownPhones && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }.take(60)
    val exactExists = s.people.any { it.name.equals(q, ignoreCase = true) }

    fun addAndSelect(name: String, phone: String?) {
        scope.launch {
            val id = vm.repo.addPerson(name, phone)
            if (id !in selected) selected.add(id)
            query = ""
        }
    }

    GSheet(onDismiss) { dismiss ->
        Column(Modifier.fillMaxHeight(0.88f)) {
            Text("Split with", style = T.Title, color = G.Text, modifier = Modifier.padding(bottom = 16.dp))
            Row(
                Modifier.fillMaxWidth().height(48.dp).background(G.Ground, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Search, null, tint = G.TextTertiary, modifier = Modifier.size(16.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = T.Body.copy(color = G.Text),
                    cursorBrush = SolidColor(G.Accent),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box { if (query.isEmpty()) Text("Search or type a new name", style = T.Body, color = G.TextTertiary); inner() }
                    },
                )
            }
            ExpandIn(selected.isNotEmpty()) {
                LazyRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(selected.toList(), key = { it }) { id ->
                        val p = s.peopleById[id]
                        Box(Modifier.height(48.dp).animateItem(), contentAlignment = Alignment.Center) {
                            Row(
                                Modifier.height(32.dp).bounceClick { selected.remove(id) }
                                    .background(G.AccentWash, RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(p?.name ?: "…", style = T.CaptionStrong, color = G.Accent)
                                Icon(Icons.Outlined.Close, "Remove", tint = G.Accent, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                if (q.isNotEmpty() && !exactExists) {
                    item(key = "new") {
                        ListRow(
                            title = "Add \"$q\"",
                            subtitle = "Someone not in your contacts",
                            onClick = { addAndSelect(q, null) },
                            modifier = Modifier.animateItem(),
                            leading = {
                                Box(Modifier.size(36.dp).border(1.dp, G.Outline, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.PersonAdd, null, tint = G.Accent, modifier = Modifier.size(16.dp))
                                }
                            },
                        )
                    }
                }
                if (people.isNotEmpty()) {
                    item(key = "h-people") { PickerHeader("Your people") }
                    items(people, key = { "p-${it.id}" }) { p ->
                        val bal = s.balanceOf(p.id)
                        val isOn = p.id in selected
                        ListRow(
                            title = p.name,
                            subtitle = when {
                                bal > 0 -> "Owes you ${Money.format(bal)}"
                                bal < 0 -> "You owe ${Money.format(-bal)}"
                                else -> "All square"
                            },
                            divider = p != people.first(),
                            modifier = Modifier.animateItem(),
                            onClick = { if (isOn) selected.remove(p.id) else selected.add(p.id) },
                            leading = { Avatar(initialsOf(p.name)) },
                        ) { CheckCircle(isOn, ringBackground = G.Card) }
                    }
                }
                item(key = "h-contacts") { PickerHeader("Contacts") }
                if (!hasContacts) {
                    item(key = "allow") {
                        ListRow(
                            title = "Show my contacts",
                            subtitle = if (permissionAsked > 0) "Contacts access is off. You can turn it on in Settings." else "Pick friends straight from your phone",
                            onClick = { launcher.launch(Manifest.permission.READ_CONTACTS) },
                            leading = {
                                Box(Modifier.size(36.dp).background(G.AccentWash, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.PersonAdd, null, tint = G.Accent, modifier = Modifier.size(16.dp))
                                }
                            },
                        )
                    }
                } else {
                    items(matchingContacts, key = { "c-${it.phone}" }) { c ->
                        ListRow(
                            title = c.name,
                            subtitle = c.phone,
                            divider = c != matchingContacts.first(),
                            modifier = Modifier.animateItem(),
                            onClick = { addAndSelect(c.name, c.phone) },
                            leading = { Avatar(initialsOf(c.name)) },
                        ) { CheckCircle(false, ringBackground = G.Card) }
                    }
                }
            }
            PrimaryButton(
                text = if (selected.isEmpty()) "Just me" else "Split with ${selected.size} ${if (selected.size == 1) "person" else "people"}",
                modifier = Modifier.padding(top = 12.dp),
                onClick = { onDone(selected.toSet()); dismiss() },
            )
        }
    }
}

@Composable
private fun PickerHeader(text: String) {
    Text(
        text, style = T.Caption, color = G.TextTertiary,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).bottomHairline().padding(start = 16.dp, bottom = 9.dp),
    )
}

// ---------------------------------------------------------------- Who paid

@Composable
fun PaidBySheet(s: Snapshot, current: Long?, preview: (Long?) -> String?, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    var choice by remember { mutableStateOf(current) }
    GSheet(onDismiss) { dismiss ->
        Column(Modifier.heightIn(max = 620.dp)) {
            Text("Who paid?", style = T.Title, color = G.Text, modifier = Modifier.padding(bottom = 16.dp))
            LazyColumn(Modifier.weight(1f, fill = false).topHairline()) {
                item(key = "you") {
                    ListRow(
                        title = "You", modifier = Modifier.bottomHairline(),
                        onClick = { choice = null },
                        leading = { Avatar("You", highlighted = true) },
                    ) { CheckCircle(choice == null, ringBackground = G.Card) }
                }
                items(s.people, key = { it.id }) { p ->
                    ListRow(
                        title = p.name, modifier = Modifier.bottomHairline(),
                        onClick = { choice = p.id },
                        leading = { Avatar(initialsOf(p.name)) },
                    ) { CheckCircle(choice == p.id, ringBackground = G.Card) }
                }
            }
            val note = preview(choice)
            ExpandIn(note != null) {
                Row(
                    Modifier.padding(top = 16.dp).fillMaxWidth().background(G.NegativeWash, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                ) { Text(note.orEmpty(), style = T.BodyMedium, color = G.Text) }
            }
            PrimaryButton("Done", modifier = Modifier.padding(top = 16.dp), onClick = { onPick(choice); dismiss() })
        }
    }
}
