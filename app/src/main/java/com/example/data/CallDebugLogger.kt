package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CallDebugEvent(
    val timestampMs: Long,
    val level: String, // "INFO", "WARN", "ERROR"
    val tag: String,
    val message: String
) {
    fun formattedLine(): String {
        val formatter = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        val ts = formatter.format(Date(timestampMs))
        return "[$ts] [$level] [$tag] $message"
    }
}

/**
 * Persists the last 100 timestamped call-handling diagnostic events locally so users
 * can inspect and copy real call/auto-answer logs directly on device without adb.
 */
object CallDebugLogger {
    private const val PREFS_NAME = "callguard_debug_logs"
    private const val KEY_EVENTS_JSON = "events_json"
    private const val MAX_EVENTS = 100

    private val lock = Any()
    @Volatile
    private var initialized = false
    private val eventsList = ArrayList<CallDebugEvent>(MAX_EVENTS)

    private val _events = MutableStateFlow<List<CallDebugEvent>>(emptyList())
    val events: StateFlow<List<CallDebugEvent>> = _events.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            try {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val raw = prefs.getString(KEY_EVENTS_JSON, "[]").orEmpty()
                val loaded = decode(raw)
                eventsList.clear()
                eventsList.addAll(loaded.takeLast(MAX_EVENTS))
                _events.value = eventsList.asReversed().toList()
            } catch (_: Exception) {
                eventsList.clear()
                _events.value = emptyList()
            }
            initialized = true
        }
    }

    fun info(context: Context, tag: String, message: String) {
        record(context, "INFO", tag, message)
    }

    fun warn(context: Context, tag: String, message: String) {
        record(context, "WARN", tag, message)
    }

    fun error(context: Context, tag: String, message: String, throwable: Throwable? = null) {
        val detail = if (throwable != null) {
            "$message | ${throwable.javaClass.simpleName}: ${throwable.message ?: "no message"}"
        } else {
            message
        }
        record(context, "ERROR", tag, detail)
    }

    private fun record(context: Context, level: String, tag: String, message: String) {
        init(context)
        val event = CallDebugEvent(
            timestampMs = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message.take(500)
        )
        synchronized(lock) {
            eventsList.add(event)
            if (eventsList.size > MAX_EVENTS) {
                eventsList.removeAt(0)
            }
            _events.value = eventsList.asReversed().toList()
            persist(context.applicationContext)
        }
    }

    fun clear(context: Context) {
        init(context)
        synchronized(lock) {
            eventsList.clear()
            _events.value = emptyList()
            try {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_EVENTS_JSON, "[]")
                    .apply()
            } catch (_: Exception) {
            }
        }
    }

    fun exportText(): String {
        val snapshot = _events.value
        if (snapshot.isEmpty()) return "No call debug events recorded yet."
        return snapshot.asReversed().joinToString(separator = "\n") { it.formattedLine() }
    }

    fun maskNumberLast4(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return "private/empty"
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return "hidden"
        val last4 = digits.takeLast(4)
        return "***$last4 (len=${digits.length})"
    }

    private fun persist(appContext: Context) {
        try {
            val array = JSONArray()
            eventsList.forEach { ev ->
                val obj = JSONObject()
                obj.put("t", ev.timestampMs)
                obj.put("l", ev.level)
                obj.put("g", ev.tag)
                obj.put("m", ev.message)
                array.put(obj)
            }
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_EVENTS_JSON, array.toString())
                .apply()
        } catch (_: Exception) {
        }
    }

    private fun decode(raw: String): List<CallDebugEvent> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        CallDebugEvent(
                            timestampMs = obj.optLong("t", 0L),
                            level = obj.optString("l", "INFO"),
                            tag = obj.optString("g", "CallGuard"),
                            message = obj.optString("m", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
