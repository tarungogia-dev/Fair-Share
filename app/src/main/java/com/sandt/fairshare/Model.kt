package com.sandt.fairshare

import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.SecureRandom
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Category(
    val id: String,
    val name: String,
    val emoji: String,
    val owner: String,
) {
    companion object {
        fun from(d: DocumentSnapshot) = Category(
            id = d.id,
            name = d.getString("name") ?: "",
            emoji = d.getString("emoji") ?: "🏷️",
            owner = d.getString("owner") ?: "",
        )
    }
}

/**
 * One row in the ledger.
 * type "claim": [paidBy] paid for something in [owner]'s category, so [owner] owes [paidBy].
 * type "settle": [paidBy] paid [owner] back.
 * Either way, once approved by [owner], the effect is "[owner] owes [paidBy] amount".
 */
data class Entry(
    val id: String,
    val type: String,
    val category: String,
    val emoji: String,
    val owner: String,
    val paidBy: String,
    val amount: Long, // in paise
    val note: String,
    val status: String, // pending | approved | rejected
    val createdAt: Long,
    val decidedAt: Long?,
    val messageCount: Long,
    val lastMessage: String,
    val lastMessageFrom: String,
) {
    val isPending get() = status == STATUS_PENDING
    val isApproved get() = status == STATUS_APPROVED

    companion object {
        fun from(d: DocumentSnapshot) = Entry(
            id = d.id,
            type = d.getString("type") ?: TYPE_CLAIM,
            category = d.getString("category") ?: "",
            emoji = d.getString("emoji") ?: "🏷️",
            owner = d.getString("owner") ?: "",
            paidBy = d.getString("paidBy") ?: "",
            amount = d.getLong("amount") ?: 0L,
            note = d.getString("note") ?: "",
            status = d.getString("status") ?: STATUS_PENDING,
            createdAt = d.getLong("createdAt") ?: 0L,
            decidedAt = d.getLong("decidedAt"),
            messageCount = d.getLong("messageCount") ?: 0L,
            lastMessage = d.getString("lastMessage") ?: "",
            lastMessageFrom = d.getString("lastMessageFrom") ?: "",
        )
    }
}

const val TYPE_CLAIM = "claim"
const val TYPE_SETTLE = "settle"
const val STATUS_PENDING = "pending"
const val STATUS_APPROVED = "approved"
const val STATUS_REJECTED = "rejected"

data class Session(val householdId: String, val me: String)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("fairshare", Context.MODE_PRIVATE)

    fun load(): Session? {
        val h = sp.getString("household", null) ?: return null
        val me = sp.getString("me", null) ?: return null
        return Session(h, me)
    }

    fun save(s: Session) {
        sp.edit().putString("household", s.householdId).putString("me", s.me).apply()
    }

    fun clear() {
        sp.edit().clear().apply()
    }
}

object Fmt {
    private val inr = Locale("en", "IN")

    fun money(paise: Long): String {
        val nf = NumberFormat.getCurrencyInstance(inr)
        if (paise % 100 == 0L) {
            nf.maximumFractionDigits = 0
            nf.minimumFractionDigits = 0
        }
        return nf.format(paise / 100.0)
    }

    fun parseAmount(text: String): Long? {
        val bd = text.trim().replace(",", "").toBigDecimalOrNull() ?: return null
        if (bd <= BigDecimal.ZERO) return null
        return bd.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    fun date(millis: Long): String =
        SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(millis))
}

private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

fun newHouseholdCode(): String {
    val r = SecureRandom()
    return (1..8).map { CODE_CHARS[r.nextInt(CODE_CHARS.length)] }.joinToString("")
}

object Calc {
    /** Positive: partner owes me. Negative: I owe partner. */
    fun net(entries: List<Entry>, me: String): Long {
        var n = 0L
        for (e in entries) {
            if (!e.isApproved) continue
            if (e.paidBy == me) n += e.amount
            if (e.owner == me) n -= e.amount
        }
        return n
    }
}

/** One chat message on a transaction. */
data class Message(
    val id: String,
    val from: String,
    val text: String,
    val at: Long,
) {
    companion object {
        fun from(d: DocumentSnapshot) = Message(
            id = d.id,
            from = d.getString("from") ?: "",
            text = d.getString("text") ?: "",
            at = d.getLong("at") ?: 0L,
        )
    }
}
