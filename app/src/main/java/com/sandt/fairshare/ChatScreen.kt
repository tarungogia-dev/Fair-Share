package com.sandt.fairshare

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One transaction, with its private chat between the two of you underneath. */
@Composable
fun ChatScreen(store: Store, entry: Entry, me: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    DisposableEffect(entry.id) {
        val reg = store.listenMessages(entry.id) { messages = it }
        onDispose { reg.remove() }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size) // +1 for header
    }

    Scaffold { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                TextButton(onClick = onBack) { Text("← Back") }
                Text("${entry.emoji} ${entry.category}", style = MaterialTheme.typography.titleMedium)
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { EntrySummary(store, entry, me) }
                if (messages.isEmpty()) {
                    item {
                        Text(
                            "No messages yet. Ask a question, add the bill details, or just say thanks.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                items(messages, key = { it.id }) { m -> Bubble(m, mine = m.from == me) }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Message") },
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = draft.isNotBlank(),
                    onClick = {
                        val text = draft.trim()
                        draft = ""
                        store.sendMessage(entry.id, me, text).addOnFailureListener {
                            Toast.makeText(ctx, "Didn't send: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                    },
                ) { Text("Send") }
            }
        }
    }
}

@Composable
private fun EntrySummary(store: Store, e: Entry, me: String) {
    val ctx = LocalContext.current
    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(Fmt.money(e.amount), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            val who = if (e.paidBy == me) "You" else e.paidBy
            val whom = if (e.owner == me) "you" else e.owner
            Text(if (e.type == TYPE_SETTLE) "$who paid $whom back" else "$who paid · ${e.owner}'s category")
            if (e.note.isNotBlank()) Text("“${e.note}”")
            Text(
                Fmt.date(e.createdAt) + when (e.status) {
                    STATUS_APPROVED -> " · ✅ approved"
                    STATUS_REJECTED -> " · ❌ rejected"
                    else -> " · ⏳ pending"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (e.isPending && e.owner == me) {
                Spacer(Modifier.padding(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { store.decide(e, true, me) }) { Text("Approve") }
                    OutlinedButton(onClick = { store.decide(e, false, me) }) { Text("Reject") }
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: Message, mine: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 280.dp),
        ) {
            Text(
                m.text,
                color = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .background(
                        if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
            Text(
                (if (mine) "You" else m.from) + " · " + Fmt.date(m.at),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}
