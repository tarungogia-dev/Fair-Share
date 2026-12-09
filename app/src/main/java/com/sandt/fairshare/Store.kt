package com.sandt.fairshare

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

/** Live, synced view of one household. Firestore keeps both phones in step. */
class Store(householdId: String) {
    private val db = FirebaseFirestore.getInstance()
    private val home = db.collection("households").document(householdId)

    var names by mutableStateOf<List<String>>(emptyList())
        private set
    var categories by mutableStateOf<List<Category>>(emptyList())
        private set
    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)

    private val listeners = mutableListOf<ListenerRegistration>()

    fun start() {
        listeners += home.addSnapshotListener { snap, e ->
            if (e != null) {
                error = e.message
            } else if (snap != null) {
                names = (snap.get("names") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            }
        }
        listeners += home.collection("categories").addSnapshotListener { snap, e ->
            if (e != null) {
                error = e.message
            } else if (snap != null) {
                categories = snap.documents.map { Category.from(it) }.sortedBy { it.name.lowercase() }
            }
        }
        listeners += home.collection("entries")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(2000)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    error = e.message
                } else if (snap != null) {
                    entries = snap.documents.map { Entry.from(it) }
                }
            }
    }

    fun stop() {
        listeners.forEach { it.remove() }
        listeners.clear()
    }

    fun addCategory(name: String, emoji: String, owner: String): Task<*> =
        home.collection("categories").add(
            mapOf("name" to name, "emoji" to emoji, "owner" to owner)
        )

    fun deleteCategory(id: String): Task<*> =
        home.collection("categories").document(id).delete()

    fun logClaim(c: Category, me: String, amount: Long, note: String): Task<*> =
        home.collection("entries").add(
            mapOf(
                "type" to TYPE_CLAIM,
                "category" to c.name,
                "emoji" to c.emoji,
                "owner" to c.owner,
                "paidBy" to me,
                "amount" to amount,
                "note" to note,
                "status" to STATUS_PENDING,
                "createdAt" to System.currentTimeMillis(),
            )
        )

    /**
     * Settle up. If I'm the one paying, my partner must confirm they got it.
     * If my partner paid me, I'm confirming it myself, so it's approved straight away.
     */
    fun settle(payer: String, receiver: String, amount: Long, me: String): Task<*> {
        val now = System.currentTimeMillis()
        val autoApproved = receiver == me
        val data = mutableMapOf<String, Any>(
            "type" to TYPE_SETTLE,
            "category" to "Settle up",
            "emoji" to "💸",
            "owner" to receiver,
            "paidBy" to payer,
            "amount" to amount,
            "note" to "",
            "status" to if (autoApproved) STATUS_APPROVED else STATUS_PENDING,
            "createdAt" to now,
        )
        if (autoApproved) {
            data["decidedAt"] = now
            data["decidedBy"] = me
        }
        return home.collection("entries").add(data)
    }

    fun decide(entry: Entry, approve: Boolean, me: String): Task<*> =
        home.collection("entries").document(entry.id).update(
            mapOf(
                "status" to if (approve) STATUS_APPROVED else STATUS_REJECTED,
                "decidedAt" to System.currentTimeMillis(),
                "decidedBy" to me,
            )
        )

    fun cancel(entry: Entry): Task<*> =
        home.collection("entries").document(entry.id).delete()

    /** Live chat for one transaction. Call the returned registration's remove() when done. */
    fun listenMessages(entryId: String, onChange: (List<Message>) -> Unit): ListenerRegistration =
        home.collection("entries").document(entryId).collection("messages")
            .orderBy("at", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, e ->
                if (e != null) error = e.message
                else if (snap != null) onChange(snap.documents.map { Message.from(it) })
            }

    fun sendMessage(entryId: String, me: String, text: String): Task<*> {
        val entryRef = home.collection("entries").document(entryId)
        val batch = db.batch()
        batch.set(
            entryRef.collection("messages").document(),
            mapOf("from" to me, "text" to text, "at" to System.currentTimeMillis())
        )
        batch.update(
            entryRef,
            mapOf(
                "messageCount" to FieldValue.increment(1),
                "lastMessage" to text,
                "lastMessageFrom" to me,
            )
        )
        return batch.commit()
    }
}
