package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.service.CallControlHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

enum class ForwardingCodeMode(val label: String, val shortCode: String) {
    UNANSWERED("When Unanswered", "**61*"),
    BUSY("When Busy", "**67*"),
    UNREACHABLE("When Unreachable", "**62*"),
    ALL_CALLS("Forward All Calls", "**21*"),
    DISABLE_ALL("Cancel All Forwarding", "##002#")
}

data class CloudCallRecord(
    val callSid: String,
    val phoneNumber: String,
    val callerName: String,
    val organization: String,
    val reason: String,
    val urgency: CallUrgency,
    val outcome: CallOutcome,
    val aiSummary: String,
    val durationSeconds: Int,
    val timestampMs: Long,
    val awaitingDecision: Boolean,
    val transcript: List<TranscriptMessage>
)

data class CloudHealthResult(
    val ok: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String
)

/**
 * Real HTTPS client for syncing two-way HD voice transcripts and sending Connect/Block
 * decisions to a user-deployed Twilio/SIP/WebRTC cloud call-forwarding relay server.
 */
class CloudRelayClient(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    suspend fun testHealth(baseUrl: String, authToken: String): CloudHealthResult =
        withContext(Dispatchers.IO) {
            val validated = normalizeAndValidateBaseUrl(baseUrl).getOrElse { err ->
                return@withContext CloudHealthResult(
                    ok = false,
                    statusCode = 0,
                    latencyMs = 0L,
                    message = err.message ?: "Invalid relay URL"
                )
            }
            val start = System.currentTimeMillis()
            val request = Request.Builder()
                .url("$validated/health")
                .applyAuth(authToken)
                .get()
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    val latency = (System.currentTimeMillis() - start).coerceAtLeast(0L)
                    val bodyPreview = response.body?.string()?.take(180).orEmpty()
                    if (response.isSuccessful) {
                        CloudHealthResult(
                            ok = true,
                            statusCode = response.code,
                            latencyMs = latency,
                            message = "Connected (HTTP ${response.code}, ${latency} ms)"
                        )
                    } else {
                        CloudHealthResult(
                            ok = false,
                            statusCode = response.code,
                            latencyMs = latency,
                            message = "Relay returned HTTP ${response.code}: ${bodyPreview.ifBlank { response.message }}"
                        )
                    }
                }
            } catch (e: Exception) {
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(0L)
                CloudHealthResult(
                    ok = false,
                    statusCode = 0,
                    latencyMs = latency,
                    message = "Connection failed: ${e.javaClass.simpleName}: ${e.message ?: "network error"}"
                )
            }
        }

    suspend fun fetchCalls(baseUrl: String, authToken: String): Result<List<CloudCallRecord>> =
        withContext(Dispatchers.IO) {
            val validated = normalizeAndValidateBaseUrl(baseUrl).getOrElse { return@withContext Result.failure(it) }
            val request = Request.Builder()
                .url("$validated/api/calls")
                .applyAuth(authToken)
                .get()
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("HTTP ${response.code} from /api/calls: ${raw.take(140)}")
                        )
                    }
                    Result.success(parseCallsJson(raw))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun sendDecision(
        baseUrl: String,
        authToken: String,
        callSid: String,
        decision: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val validated = normalizeAndValidateBaseUrl(baseUrl).getOrElse { return@withContext Result.failure(it) }
        val normalizedDecision = decision.uppercase().let {
            if (it == "BLOCK") "BLOCK" else "CONNECT"
        }
        val payload = JSONObject().put("decision", normalizedDecision).toString()
        val request = Request.Builder()
            .url("$validated/api/calls/${Uri.encode(callSid)}/decision")
            .applyAuth(authToken)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("HTTP ${response.code}: ${body.take(140)}")
                    )
                }
                Result.success("Decision '$normalizedDecision' sent (HTTP ${response.code})")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun Request.Builder.applyAuth(authToken: String): Request.Builder {
        val trimmed = authToken.trim()
        if (trimmed.isNotEmpty()) {
            header("Authorization", "Bearer $trimmed")
        }
        return this
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        fun normalizeAndValidateBaseUrl(raw: String): Result<String> {
            val cleaned = raw.trim().trimEnd('/')
            if (cleaned.isEmpty()) {
                return Result.failure(IllegalArgumentException("Enter your Cloud Relay base URL (https://...)."))
            }
            val parsed = try {
                URI(cleaned)
            } catch (_: Exception) {
                return Result.failure(IllegalArgumentException("Relay URL is malformed."))
            }
            val scheme = parsed.scheme?.lowercase().orEmpty()
            val host = parsed.host?.lowercase().orEmpty()
            if (host.isEmpty()) {
                return Result.failure(IllegalArgumentException("Relay URL must include a hostname."))
            }
            val isLocalDev = host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
            if (scheme != "https" && !(scheme == "http" && isLocalDev)) {
                return Result.failure(
                    IllegalArgumentException("Use HTTPS (https://...) for your cloud relay server.")
                )
            }
            return Result.success(cleaned)
        }

        fun parseCallsJson(raw: String): List<CloudCallRecord> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val array: JSONArray = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> JSONObject(trimmed).optJSONArray("calls") ?: JSONArray()
            }
            val results = mutableListOf<CloudCallRecord>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val sid = obj.optString("callSid", "").ifBlank {
                    obj.optString("id", "")
                }.ifBlank { continue }

                val transcriptArray = obj.optJSONArray("transcript") ?: JSONArray()
                val transcript = mutableListOf<TranscriptMessage>()
                for (j in 0 until transcriptArray.length()) {
                    val msgObj = transcriptArray.optJSONObject(j) ?: continue
                    val text = msgObj.optString("text", "").trim()
                    if (text.isEmpty()) continue
                    val role = msgObj.optString("role", "caller").lowercase()
                    transcript += TranscriptMessage(
                        role = if (role == "assistant" || role == "ai") "assistant" else "caller",
                        text = text,
                        timestamp = msgObj.optLong("timestamp", msgObj.optLong("timestampMs", System.currentTimeMillis()))
                    )
                }

                val outcomeRaw = obj.optString("outcome", "SCREENED").uppercase()
                val outcome = when (outcomeRaw) {
                    "CONNECTED" -> CallOutcome.CONNECTED
                    "BLOCKED" -> CallOutcome.BLOCKED
                    else -> CallOutcome.SCREENED
                }

                results += CloudCallRecord(
                    callSid = sid,
                    phoneNumber = obj.optString("phoneNumber", "Unknown Caller").ifBlank { "Unknown Caller" },
                    callerName = obj.optString("callerName", "Unknown Caller").ifBlank { "Unknown Caller" },
                    organization = obj.optString("organization", ""),
                    reason = obj.optString("reason", "Cloud-screened call").ifBlank { "Cloud-screened call" },
                    urgency = CallUrgency.fromString(obj.optString("urgency", "NORMAL")),
                    outcome = outcome,
                    aiSummary = obj.optString("aiSummary", ""),
                    durationSeconds = obj.optInt("durationSeconds", 0).coerceAtLeast(0),
                    timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                    awaitingDecision = obj.optBoolean("awaitingDecision", false),
                    transcript = transcript
                )
            }
            return results
        }

        fun buildGsmForwardingCode(forwardingNumber: String, mode: ForwardingCodeMode): String {
            if (mode == ForwardingCodeMode.DISABLE_ALL) return "##002#"
            val cleanNumber = forwardingNumber.filter { it.isDigit() || it == '+' }
            if (cleanNumber.isBlank()) return ""
            return "${mode.shortCode}$cleanNumber#"
        }

        fun openCarrierForwardingDialer(context: Context, forwardingNumber: String, mode: ForwardingCodeMode): Boolean {
            val code = buildGsmForwardingCode(forwardingNumber, mode)
            if (code.isBlank()) return false
            val uri = Uri.parse("tel:${Uri.encode(code)}")
            val builtInPkg = CallControlHelper.findBuiltInDialerPackage(context)
            val intent = Intent(Intent.ACTION_DIAL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (!builtInPkg.isNullOrBlank()) {
                    setPackage(builtInPkg)
                }
            }
            return try {
                context.startActivity(intent)
                CallDebugLogger.info(context, "CloudRelayClient", "Opened built-in dialer with GSM code mode=${mode.name}")
                true
            } catch (_: Exception) {
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                } catch (e: Exception) {
                    CallDebugLogger.error(context, "CloudRelayClient", "Failed to launch GSM forwarding code", e)
                    false
                }
            }
        }

        val BACKEND_SETUP_PROMPT = """
            Build a Node.js (TypeScript) backend server ready to deploy on Google Cloud Run or Render for Kanglei CallGuard's HD two-way AI call screening using Twilio Voice Media Streams and the Gemini Live API.

            Requirements:
            1. POST /twilio/incoming: Answer incoming forwarded calls with TwiML <Connect><Stream url="wss://<host>/media-stream" /></Connect>. Pass caller From/CallSid parameters.
            2. WSS /media-stream: Bridge Twilio 8kHz mu-law bidirectional audio directly to Gemini Live API so the caller hears crystal-clear AI voice with zero echo cancellation or Android uplink limits. Start greeting in Manipuri (or English/Hindi via env var) and detect the caller's language automatically. Record every caller and AI utterance into a structured transcript.
            3. Use Gemini to extract callerName, organization, reason, urgency (URGENT/HIGH/NORMAL/LOW/SPAM), aiSummary, and set awaitingDecision=true once purpose is clear.
            4. Expose Bearer-token-protected REST endpoints matching the Kanglei CallGuard Android app:
               - GET /health -> { "ok": true }
               - GET /api/calls -> { "calls": [{ "callSid", "phoneNumber", "callerName", "organization", "reason", "urgency", "outcome", "aiSummary", "durationSeconds", "timestampMs", "awaitingDecision", "transcript": [{ "role": "caller"|"assistant", "text", "timestampMs" }] }] }
               - POST /api/calls/:callSid/decision with body { "decision": "CONNECT" | "BLOCK" }:
                 - CONNECT: redirect the active Twilio call via <Dial> to OWNER_PHONE_NUMBER.
                 - BLOCK: speak polite callback reply, hang up, and mark outcome="BLOCKED".
            5. Store API keys (TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, GEMINI_API_KEY, RELAY_AUTH_TOKEN, OWNER_PHONE_NUMBER) exclusively in server environment variables.
        """.trimIndent()
    }
}
