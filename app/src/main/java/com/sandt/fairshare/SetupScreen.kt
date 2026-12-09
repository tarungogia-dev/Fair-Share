package com.sandt.fairshare

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestore

private enum class SetupMode { Choose, Create, Join }

@Composable
fun SetupScreen(onDone: (Session) -> Unit) {
    var mode by remember { mutableStateOf(SetupMode.Choose) }
    var myName by remember { mutableStateOf("") }
    var partnerName by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var joinNames by remember { mutableStateOf<List<String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("FairShare 💚", style = MaterialTheme.typography.headlineLarge)
            Text("Who pays for what, kept fair between the two of you.")

            when (mode) {
                SetupMode.Choose -> {
                    Button(onClick = { mode = SetupMode.Create }, modifier = Modifier.fillMaxWidth()) {
                        Text("Start a new household")
                    }
                    OutlinedButton(onClick = { mode = SetupMode.Join }, modifier = Modifier.fillMaxWidth()) {
                        Text("Join with a code from my partner")
                    }
                }

                SetupMode.Create -> {
                    OutlinedTextField(
                        value = myName, onValueChange = { myName = it },
                        label = { Text("Your name") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = partnerName, onValueChange = { partnerName = it },
                        label = { Text("Your partner's name") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = !busy && myName.isNotBlank() && partnerName.isNotBlank() &&
                            myName.trim() != partnerName.trim(),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true
                            error = null
                            val me = myName.trim()
                            val partner = partnerName.trim()
                            val hid = newHouseholdCode()
                            val db = FirebaseFirestore.getInstance()
                            val home = db.collection("households").document(hid)
                            val batch = db.batch()
                            batch.set(
                                home,
                                mapOf("names" to listOf(me, partner), "createdAt" to System.currentTimeMillis())
                            )
                            batch.set(
                                home.collection("categories").document(),
                                mapOf("name" to "Dinner out", "emoji" to "🍽️", "owner" to me)
                            )
                            batch.set(
                                home.collection("categories").document(),
                                mapOf("name" to "Groceries", "emoji" to "🛒", "owner" to partner)
                            )
                            batch.commit()
                                .addOnSuccessListener { onDone(Session(hid, me)) }
                                .addOnFailureListener {
                                    busy = false
                                    error = "Couldn't create it: ${it.message}"
                                }
                        },
                    ) { Text(if (busy) "Creating…" else "Create") }
                    TextButton(onClick = { mode = SetupMode.Choose }) { Text("Back") }
                }

                SetupMode.Join -> {
                    val names = joinNames
                    if (names == null) {
                        OutlinedTextField(
                            value = code, onValueChange = { code = it.uppercase() },
                            label = { Text("Household code") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            enabled = !busy && code.trim().length >= 6,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                busy = true
                                error = null
                                FirebaseFirestore.getInstance()
                                    .collection("households").document(code.trim())
                                    .get()
                                    .addOnSuccessListener { snap ->
                                        busy = false
                                        val found = (snap.get("names") as? List<*>)?.filterIsInstance<String>()
                                        if (snap.exists() && !found.isNullOrEmpty()) {
                                            joinNames = found
                                        } else {
                                            error = "No household with that code. Check it and try again."
                                        }
                                    }
                                    .addOnFailureListener {
                                        busy = false
                                        error = "Couldn't look it up: ${it.message}"
                                    }
                            },
                        ) { Text(if (busy) "Looking…" else "Find household") }
                    } else {
                        Text("Which one is you?", style = MaterialTheme.typography.titleMedium)
                        names.forEach { n ->
                            Button(
                                onClick = { onDone(Session(code.trim(), n)) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("I'm $n") }
                        }
                    }
                    TextButton(onClick = {
                        joinNames = null
                        mode = SetupMode.Choose
                    }) { Text("Back") }
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
