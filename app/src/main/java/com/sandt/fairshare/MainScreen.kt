package com.sandt.fairshare

import android.content.Intent
import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.gms.tasks.Task

private enum class Tab(val icon: String, val label: String) {
    Home("🏠", "Home"),
    History("📜", "History"),
    Settings("⚙️", "Settings"),
}

/** Shows a short toast if a Firestore write fails (e.g. rules not published). */
private fun Task<*>.toastOnFail(ctx: android.content.Context) {
    addOnFailureListener {
        Toast.makeText(ctx, "Didn't save: ${it.message}", Toast.LENGTH_LONG).show()
    }
}

@Composable
fun MainScreen(session: Session, onLeave: () -> Unit) {
    val store = remember(session.householdId) { Store(session.householdId) }
    DisposableEffect(store) {
        store.start()
        onDispose { store.stop() }
    }

    val me = session.me
    val partner = store.names.firstOrNull { it != me } ?: "Partner"
    var tab by remember { mutableStateOf(Tab.Home) }
    var showClaim by remember { mutableStateOf(false) }
    var chatEntryId by remember { mutableStateOf<String?>(null) }

    val chatEntry = chatEntryId?.let { id -> store.entries.firstOrNull { it.id == id } }
    if (chatEntry != null) {
        BackHandler { chatEntryId = null }
        ChatScreen(store, chatEntry, me, onBack = { chatEntryId = null })
        return
    }
    val openChat: (Entry) -> Unit = { chatEntryId = it.id }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Text(t.icon) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == Tab.Home) {
                ExtendedFloatingActionButton(
                    onClick = { showClaim = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("I paid for $partner") },
                )
            }
        },
    ) { pad ->
        val mod = Modifier.fillMaxSize().padding(pad)
        when (tab) {
            Tab.Home -> HomeTab(store, me, partner, openChat, mod)
            Tab.History -> HistoryTab(store, me, openChat, mod)
            Tab.Settings -> SettingsTab(store, session, partner, onLeave, mod)
        }
    }

    if (showClaim) {
        ClaimDialog(store, me, partner, onDismiss = { showClaim = false })
    }
}

// ---------------------------------------------------------------- Home

@Composable
private fun HomeTab(store: Store, me: String, partner: String, onOpen: (Entry) -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val entries = store.entries
    val net = Calc.net(entries, me)
    val forMe = entries.filter { it.isPending && it.owner == me }
    val waiting = entries.filter { it.isPending && it.paidBy == me }
    var confirmSettle by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        net > 0 -> {
                            Text("$partner owes you", style = MaterialTheme.typography.titleMedium)
                            Text(Fmt.money(net), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                        }
                        net < 0 -> {
                            Text("You owe $partner", style = MaterialTheme.typography.titleMedium)
                            Text(Fmt.money(-net), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                        }
                        else -> {
                            Text("All square 🎉", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("Nobody owes anybody.")
                        }
                    }
                    if (net != 0L) {
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { confirmSettle = true }) {
                            Text(if (net < 0) "I paid $partner back" else "$partner paid me back")
                        }
                    }
                }
            }
        }

        store.error?.let { err ->
            item { Text("Sync problem: $err", color = MaterialTheme.colorScheme.error) }
        }

        if (forMe.isNotEmpty()) {
            item { SectionTitle("Needs your OK (${forMe.size})") }
            items(forMe, key = { it.id }) { e ->
                EntryCard(e, me, onOpen) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { store.decide(e, true, me).toastOnFail(ctx) }) { Text("Approve") }
                        OutlinedButton(onClick = { store.decide(e, false, me).toastOnFail(ctx) }) { Text("Reject") }
                    }
                }
            }
        }

        if (waiting.isNotEmpty()) {
            item { SectionTitle("Waiting for $partner") }
            items(waiting, key = { it.id }) { e ->
                EntryCard(e, me, onOpen) {
                    TextButton(onClick = { store.cancel(e).toastOnFail(ctx) }) { Text("Cancel") }
                }
            }
        }

        if (forMe.isEmpty() && waiting.isEmpty()) {
            item {
                Text(
                    "Nothing waiting. When you pay for something that's $partner's job, tap the button below.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            }
        }
    }

    if (confirmSettle) {
        val amount = if (net < 0) -net else net
        val iPay = net < 0
        AlertDialog(
            onDismissRequest = { confirmSettle = false },
            title = { Text("Settle up ${Fmt.money(amount)}?") },
            text = {
                Text(
                    if (iPay) "$partner will be asked to confirm they got the money."
                    else "This marks that $partner paid you ${Fmt.money(amount)}. The balance goes to zero."
                )
            },
            confirmButton = {
                Button(onClick = {
                    val payer = if (iPay) me else partner
                    val receiver = if (iPay) partner else me
                    store.settle(payer, receiver, amount, me).toastOnFail(ctx)
                    confirmSettle = false
                }) { Text("Settle up") }
            },
            dismissButton = { TextButton(onClick = { confirmSettle = false }) { Text("Not now") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun EntryCard(e: Entry, me: String, onOpen: (Entry) -> Unit, actions: (@Composable () -> Unit)? = null) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onOpen(e) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.emoji, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(8.dp))
                Text(e.category, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(Fmt.money(e.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            val who = if (e.paidBy == me) "You" else e.paidBy
            val whom = if (e.owner == me) "you" else e.owner
            Text(
                if (e.type == TYPE_SETTLE) "$who paid $whom back"
                else "$who paid. ${if (e.owner == me) "Your" else e.owner + "'s"} category, so $whom owe${if (e.owner == me) "" else "s"} it.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (e.note.isNotBlank()) Text("“${e.note}”", style = MaterialTheme.typography.bodyMedium)
            Text(
                Fmt.date(e.createdAt) + when (e.status) {
                    STATUS_APPROVED -> " · ✅ approved"
                    STATUS_REJECTED -> " · ❌ rejected"
                    else -> " · ⏳ pending"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (e.messageCount > 0) {
                    val who = if (e.lastMessageFrom == me) "You" else e.lastMessageFrom
                    "💬 ${e.messageCount} · $who: ${e.lastMessage}"
                } else {
                    "💬 Tap to chat about this"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            actions?.let {
                Spacer(Modifier.height(4.dp))
                it()
            }
        }
    }
}

// ---------------------------------------------------------------- Log a claim

@Composable
private fun ClaimDialog(store: Store, me: String, partner: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val theirs = store.categories.filter { it.owner == partner }
    var selected by remember { mutableStateOf(theirs.firstOrNull()) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val amount = Fmt.parseAmount(amountText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("I paid for $partner") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (theirs.isEmpty()) {
                    Text("$partner has no categories yet. Add one in Settings.")
                } else {
                    Text("What was it?", style = MaterialTheme.typography.labelLarge)
                    theirs.forEach { c ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { selected = c },
                        ) {
                            RadioButton(selected = selected?.id == c.id, onClick = { selected = c })
                            Text("${c.emoji}  ${c.name}")
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selected != null && amount != null,
                onClick = {
                    val c = selected
                    val a = amount
                    if (c != null && a != null) {
                        store.logClaim(c, me, a, note.trim()).toastOnFail(ctx)
                        Toast.makeText(ctx, "Sent to $partner for approval", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                },
            ) { Text("Send claim") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- History

@Composable
private fun HistoryTab(store: Store, me: String, onOpen: (Entry) -> Unit, modifier: Modifier) {
    if (store.entries.isEmpty()) {
        Column(modifier.padding(24.dp)) { Text("Nothing logged yet.") }
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(store.entries, key = { it.id }) { e -> EntryCard(e, me, onOpen) }
    }
}

// ---------------------------------------------------------------- Settings

@Composable
private fun SettingsTab(store: Store, session: Session, partner: String, onLeave: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val me = session.me
    var newName by remember { mutableStateOf("") }
    var newEmoji by remember { mutableStateOf("") }
    var newOwner by remember { mutableStateOf(me) }
    var confirmLeave by remember { mutableStateOf(false) }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Household code", style = MaterialTheme.typography.titleMedium)
                Text(session.householdId, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Your partner enters this code on their phone to join. You are $me.")
                OutlinedButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Join me on FairShare. Household code: ${session.householdId}")
                    }
                    ctx.startActivity(Intent.createChooser(send, "Share code"))
                }) { Text("Share code") }
            }
        }

        Text("Who pays for what", style = MaterialTheme.typography.titleLarge)
        Text(
            "Each category belongs to one of you. If the other person pays for it, they log a claim.",
            style = MaterialTheme.typography.bodyMedium,
        )
        store.categories.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("${c.emoji}  ${c.name}", modifier = Modifier.weight(1f))
                Text(if (c.owner == me) "You" else c.owner, color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = { store.deleteCategory(c.id).toastOnFail(ctx) }) { Text("Remove") }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add a category", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newEmoji, onValueChange = { newEmoji = it.take(4) },
                        label = { Text("Emoji") }, singleLine = true,
                        modifier = Modifier.width(96.dp),
                    )
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it },
                        label = { Text("Name, e.g. Petrol") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text("Whose job is it to pay?", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = newOwner == me, onClick = { newOwner = me }, label = { Text("Me ($me)") })
                    FilterChip(selected = newOwner == partner, onClick = { newOwner = partner }, label = { Text(partner) })
                }
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        store.addCategory(newName.trim(), newEmoji.trim().ifEmpty { "🏷️" }, newOwner).toastOnFail(ctx)
                        newName = ""
                        newEmoji = ""
                    },
                ) { Text("Add") }
            }
        }

        Spacer(Modifier.height(16.dp))
        TextButton(onClick = { confirmLeave = true }) {
            Text("Switch household on this phone", color = MaterialTheme.colorScheme.error)
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Switch household?") },
            text = { Text("Nothing is deleted. Write down the code ${session.householdId} first so you can rejoin.") },
            confirmButton = { Button(onClick = { confirmLeave = false; onLeave() }) { Text("Switch") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
        )
    }
}
