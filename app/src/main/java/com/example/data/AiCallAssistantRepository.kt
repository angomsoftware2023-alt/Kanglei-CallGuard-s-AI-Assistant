package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class ScreeningTurnResult(
    val assistantReply: String,
    val callerName: String,
    val organization: String,
    val reason: String,
    val urgency: CallUrgency,
    val readyToNotifyUser: Boolean,
    val spokenBrief: String,
    val summaryForLog: String,
    val recommendation: String,
    val detectedLanguageName: String,
    val detectedLanguageCode: String
)

class AiCallAssistantRepository {

    companion object {
        private const val TAG = "AiCallAssistant"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val RETRYABLE_CODES = Regex("\\b(?:429|503|504)\\b")
        private val CLIENT_ERROR_CODES = Regex("\\b(?:400|401|403)\\b")
        private val RETRYABLE_HINTS = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val responseSchemaDefinition = Schema.obj(
        properties = mapOf(
            "assistantReply" to Schema.string(
                description = "Brief courteous reply from the assistant in 1 to 2 spoken sentences matching the caller's language or chosen assistant language."
            ),
            "callerName" to Schema.string(
                description = "Name of the caller if given, else Unknown Caller."
            ),
            "organization" to Schema.string(
                description = "Business, office, or group name if given, else empty."
            ),
            "reason" to Schema.string(
                description = "Concise purpose of the call written in the owner's popup brief language."
            ),
            "urgency" to Schema.enumeration(
                values = listOf("URGENT", "HIGH", "NORMAL", "LOW", "SPAM"),
                description = "Assessed urgency level of the incoming call."
            ),
            "readyToNotifyUser" to Schema.boolean(
                description = "True when caller identity and reason are clear, or if obviously spam or emergency."
            ),
            "spokenBrief" to Schema.string(
                description = "One clear sentence spoken aloud to notify the owner who is calling and why, ALWAYS written in the owner's popup brief language."
            ),
            "summaryForLog" to Schema.string(
                description = "Compact summary stored in call history or blocked number details, written in the owner's popup brief language."
            ),
            "recommendation" to Schema.enumeration(
                values = listOf("CONNECT", "BLOCK", "ASK_USER"),
                description = "Recommended user decision."
            ),
            "detectedLanguageName" to Schema.string(
                description = "Name of the caller's language (e.g., English, Hindi, Manipuri, Bengali, Spanish)."
            ),
            "detectedLanguageCode" to Schema.string(
                description = "BCP-47 locale tag for the caller's language (e.g., en-US, hi-IN, mni-IN, bn-IN, as-IN, ta-IN, te-IN, es-ES, fr-FR, ar-SA, ja-JP)."
            )
        )
    )

    private fun buildInstruction(
        ownerName: String,
        callbackReply: String,
        callerLanguageMode: AppLanguage,
        popupBriefLanguage: AppLanguage
    ) = content {
        val callerRule = if (callerLanguageMode == AppLanguage.AUTO) {
            "Automatically detect the exact language the caller is speaking or typing — including English, Hindi, Manipuri/Meiteilon (whether written in Meitei Mayek, Bengali script, or Romanized Manipuri), Bengali, Assamese, Tamil, Telugu, Spanish, French, Arabic, Japanese, or others. ALWAYS write assistantReply warmly in the SAME language and script the caller used."
        } else {
            "Prefer replying politely in ${callerLanguageMode.displayName} (${callerLanguageMode.bcp47Tag}) unless the caller clearly asks to switch languages. Detect and report the caller's actual language in detectedLanguageName and detectedLanguageCode."
        }
        text(
            "You are Kanglei CallGuard, screening unlisted phone calls politely for $ownerName. " +
                "$callerRule " +
                "Respond warmly in one or two short spoken sentences. " +
                "Tell callers $ownerName is currently busy, ask who is calling and why, " +
                "and mention that urgent calls can be connected. " +
                "Once you learn both identity and purpose, or detect obvious spam or an emergency, " +
                "set readyToNotifyUser to true and tell the caller you are checking with $ownerName. " +
                "CRITICAL: Regardless of what language the caller speaks, ALWAYS write spokenBrief, reason, and summaryForLog in ${popupBriefLanguage.displayName} (${popupBriefLanguage.bcp47Tag}) so $ownerName can read and hear the decision popup in their chosen language. " +
                "If declined later, this callback tone applies: \"$callbackReply\". " +
                "Recommend BLOCK for spam or unwanted sales, CONNECT for urgent matters, else ASK_USER."
        )
    }

    private fun buildModel(
        name: String,
        level: ThinkingLevel,
        ownerName: String,
        callbackReply: String,
        callerLanguageMode: AppLanguage,
        popupBriefLanguage: AppLanguage
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = responseSchemaDefinition
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = buildInstruction(
                ownerName = ownerName,
                callbackReply = callbackReply,
                callerLanguageMode = callerLanguageMode,
                popupBriefLanguage = popupBriefLanguage
            )
        )
    }

    private fun shouldFailover(error: Exception): Boolean {
        if (error is RequestTimeoutException || error is QuotaExceededException) {
            return true
        }
        if (error is ServerException) {
            val lowered = error.message.orEmpty().lowercase()
            if ("app check" in lowered || CLIENT_ERROR_CODES.containsMatchIn(lowered)) {
                return false
            }
            return RETRYABLE_CODES.containsMatchIn(lowered) ||
                RETRYABLE_HINTS.any { it in lowered }
        }
        return false
    }

    private suspend fun executeWithFailover(
        ownerName: String,
        callbackReply: String,
        callerLanguageMode: AppLanguage,
        popupBriefLanguage: AppLanguage,
        prompt: String
    ): String {
        val primary = buildModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            ownerName,
            callbackReply,
            callerLanguageMode,
            popupBriefLanguage
        )
        val fallback = buildModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            ownerName,
            callbackReply,
            callerLanguageMode,
            popupBriefLanguage
        )

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                streamText(primary, prompt)
            }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary call timed out; switching to fallback model", timeout)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (!shouldFailover(error)) {
                throw error
            }
            Log.w(TAG, "Primary model transient error; switching to fallback model", error)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) {
            streamText(fallback, prompt)
        }
    }

    private suspend fun streamText(model: GenerativeModel, prompt: String): String {
        val output = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            chunk.text?.let { if (it.isNotEmpty()) output.append(it) }
        }
        return output.toString()
    }

    suspend fun processCallerTurn(
        ownerName: String,
        callbackReply: String,
        callerLanguageMode: AppLanguage,
        popupBriefLanguage: AppLanguage,
        phoneNumber: String,
        history: List<TranscriptMessage>,
        callerMessage: String
    ): ScreeningTurnResult {
        val conversation = buildString {
            appendLine("Unlisted caller phone number: $phoneNumber")
            appendLine("Caller language mode: ${callerLanguageMode.displayName}")
            appendLine("Owner popup brief language: ${popupBriefLanguage.displayName} (${popupBriefLanguage.bcp47Tag})")
            appendLine("Transcript:")
            for (entry in history) {
                val label = if (entry.role == "assistant") "Assistant" else "Caller"
                appendLine("$label: ${msgTextSafe(entry.text)}")
            }
            appendLine("Caller says: $callerMessage")
        }

        val jsonText = executeWithFailover(
            ownerName = ownerName,
            callbackReply = callbackReply,
            callerLanguageMode = callerLanguageMode,
            popupBriefLanguage = popupBriefLanguage,
            prompt = conversation
        )
        if (jsonText.isBlank()) {
            throw IllegalStateException("Empty response from AI screening assistant.")
        }

        val parsed = JSONObject(jsonText)
        val name = parsed.optString("callerName", "Unknown Caller").ifBlank { "Unknown Caller" }
        val org = parsed.optString("organization", "").trim()
        val reason = parsed.optString("reason", "Unlisted call").ifBlank { "Unlisted call" }
        val urgency = CallUrgency.fromString(parsed.optString("urgency", "NORMAL"))
        val ready = parsed.optBoolean("readyToNotifyUser", false)
        val brief = parsed.optString("spokenBrief", "").ifBlank {
            val who = if (org.isNotBlank()) "$name from $org" else name
            "$who is calling about $reason. Connect or decline and block?"
        }
        val reply = parsed.optString(
            "assistantReply",
            "Thank you, please hold while I check if they can take your call."
        )
        val summary = parsed.optString("summaryForLog", "$name called about $reason.")
        val rec = parsed.optString("recommendation", "ASK_USER")
        val langName = parsed.optString("detectedLanguageName", "English").ifBlank { "English" }
        val langCode = parsed.optString("detectedLanguageCode", "en-US").ifBlank { "en-US" }

        return ScreeningTurnResult(
            assistantReply = reply,
            callerName = name,
            organization = org,
            reason = reason,
            urgency = urgency,
            readyToNotifyUser = ready,
            spokenBrief = brief,
            summaryForLog = summary,
            recommendation = rec,
            detectedLanguageName = langName,
            detectedLanguageCode = langCode
        )
    }

    private fun msgTextSafe(text: String): String = text.replace("\n", " ").trim()
}
