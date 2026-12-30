package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

data class TranscriptMessage(
    val role: String, // "assistant" or "caller"
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class CallUrgency(val label: String) {
    URGENT("URGENT"),
    HIGH("HIGH"),
    NORMAL("NORMAL"),
    LOW("LOW"),
    SPAM("SPAM");

    companion object {
        fun fromString(value: String?): CallUrgency {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
                ?: NORMAL
        }
    }
}

enum class CallOutcome(val label: String) {
    CONNECTED("Connected"),
    BLOCKED("Blocked"),
    SCREENED("Screened"),
    MISSED("Missed");

    companion object {
        fun fromString(value: String?): CallOutcome {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
                ?: SCREENED
        }
    }
}

@Entity(
    tableName = "blocked_numbers",
    indices = [Index(value = ["normalizedNumber"], unique = true)]
)
data class BlockedNumberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phoneNumber: String,
    val normalizedNumber: String,
    val callerName: String,
    val organization: String = "",
    val reason: String,
    val urgency: String = CallUrgency.LOW.name,
    val aiSummary: String = "",
    val transcriptJson: String = "[]",
    val blockedAt: Long = System.currentTimeMillis(),
    val lastAttemptAt: Long = System.currentTimeMillis(),
    val attemptCount: Int = 1,
    val source: String = "AI_SCREENED" // "AI_SCREENED" or "MANUAL"
)

@Entity(tableName = "call_logs")
data class CallLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phoneNumber: String,
    val normalizedNumber: String,
    val callerName: String,
    val organization: String = "",
    val reason: String,
    val urgency: String = CallUrgency.NORMAL.name,
    val outcome: String = CallOutcome.SCREENED.name,
    val aiSummary: String = "",
    val transcriptJson: String = "[]",
    val timestamp: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val durationSeconds: Int = 0
)

fun normalizePhoneNumber(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return if (digits.length > 10) digits.takeLast(10) else digits.ifEmpty { raw.trim().lowercase() }
}

fun encodeTranscript(messages: List<TranscriptMessage>): String {
    val array = JSONArray()
    messages.forEach { msg ->
        val obj = JSONObject()
        obj.put("role", msg.role)
        obj.put("text", msg.text)
        obj.put("timestamp", msg.timestamp)
        array.put(obj)
    }
    return array.toString()
}

fun decodeTranscript(json: String): List<TranscriptMessage> {
    if (json.isBlank()) return emptyList()
    return try {
        val array = JSONArray(json)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    TranscriptMessage(
                        role = obj.optString("role", "caller"),
                        text = obj.optString("text", ""),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
