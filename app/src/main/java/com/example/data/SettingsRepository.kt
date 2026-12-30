package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.callGuardDataStore: DataStore<Preferences> by preferencesDataStore(name = "callguard_settings")

data class AssistantSettings(
    val isActive: Boolean = true,
    val ownerName: String = "Alex",
    val greetingTemplate: String = DEFAULT_GREETING_TEMPLATE,
    val callbackReplyTemplate: String = DEFAULT_CALLBACK_TEMPLATE,
    val autoSpeakPopup: Boolean = true,
    val voiceSpeed: Float = 1.0f,
    val screenUnknownOnly: Boolean = true,
    val autoAnswerCalls: Boolean = true,
    val autoListenAfterGreeting: Boolean = true,
    val openingGreetingLanguageKey: String = AppLanguage.MANIPURI.name,
    val assistantLanguageKey: String = AppLanguage.AUTO.name,
    val popupBriefLanguageKey: String = AppLanguage.ENGLISH.name,
    val cloudRelayEnabled: Boolean = false,
    val cloudRelayBaseUrl: String = "",
    val cloudRelayForwardingNumber: String = "",
    val cloudRelayAuthToken: String = "",
    val cloudRelayLastSyncMs: Long = 0L,
    val cloudRelaySyncedIdsCsv: String = ""
) {
    val openingGreetingLanguage: AppLanguage
        get() = AppLanguage.fromKey(openingGreetingLanguageKey).let {
            if (it == AppLanguage.AUTO) AppLanguage.MANIPURI else it
        }

    val assistantLanguage: AppLanguage
        get() = AppLanguage.fromKey(assistantLanguageKey)

    val popupBriefLanguage: AppLanguage
        get() = AppLanguage.fromKey(popupBriefLanguageKey).let {
            if (it == AppLanguage.AUTO) AppLanguage.ENGLISH else it
        }

    fun formattedGreeting(): String {
        val name = ownerName.trim().ifEmpty { "the owner" }
        val template = if (greetingTemplate == DEFAULT_GREETING_TEMPLATE) {
            openingGreetingLanguage.localizedGreeting
        } else {
            greetingTemplate
        }
        return template.replace("{name}", name)
    }

    fun effectiveCallbackReply(detectedCallerLanguage: AppLanguage? = null): String {
        val customChanged = callbackReplyTemplate != DEFAULT_CALLBACK_TEMPLATE
        if (customChanged) return callbackReplyTemplate
        val targetLang = when {
            assistantLanguage != AppLanguage.AUTO -> assistantLanguage
            detectedCallerLanguage != null && detectedCallerLanguage != AppLanguage.AUTO -> detectedCallerLanguage
            else -> AppLanguage.ENGLISH
        }
        return targetLang.localizedCallbackReply
    }

    companion object {
        const val DEFAULT_GREETING_TEMPLATE =
            "Hello, I am {name}'s personal assistant. They are busy right now—how may I help you? Please tell me who is calling and the reason for your call. If it is urgent, I will connect you right away."
        const val DEFAULT_CALLBACK_TEMPLATE =
            "Thank you for calling. They are unavailable right now, so please try calling back again later. Goodbye."
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val IS_ACTIVE = booleanPreferencesKey("is_active")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val GREETING = stringPreferencesKey("greeting_template")
        val CALLBACK_REPLY = stringPreferencesKey("callback_reply_template")
        val AUTO_SPEAK_POPUP = booleanPreferencesKey("auto_speak_popup")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val SCREEN_UNKNOWN_ONLY = booleanPreferencesKey("screen_unknown_only")
        val AUTO_ANSWER_CALLS = booleanPreferencesKey("auto_answer_calls")
        val AUTO_LISTEN_AFTER_GREETING = booleanPreferencesKey("auto_listen_after_greeting")
        val OPENING_GREETING_LANGUAGE = stringPreferencesKey("opening_greeting_language")
        val ASSISTANT_LANGUAGE = stringPreferencesKey("assistant_language")
        val POPUP_BRIEF_LANGUAGE = stringPreferencesKey("popup_brief_language")
        val CLOUD_RELAY_ENABLED = booleanPreferencesKey("cloud_relay_enabled")
        val CLOUD_RELAY_BASE_URL = stringPreferencesKey("cloud_relay_base_url")
        val CLOUD_RELAY_FORWARDING_NUMBER = stringPreferencesKey("cloud_relay_forwarding_number")
        val CLOUD_RELAY_AUTH_TOKEN = stringPreferencesKey("cloud_relay_auth_token")
        val CLOUD_RELAY_LAST_SYNC_MS = longPreferencesKey("cloud_relay_last_sync_ms")
        val CLOUD_RELAY_SYNCED_IDS_CSV = stringPreferencesKey("cloud_relay_synced_ids_csv")
    }

    val settings: Flow<AssistantSettings> = context.callGuardDataStore.data.map { prefs ->
        AssistantSettings(
            isActive = prefs[Keys.IS_ACTIVE] ?: true,
            ownerName = prefs[Keys.OWNER_NAME] ?: "Alex",
            greetingTemplate = prefs[Keys.GREETING] ?: AssistantSettings.DEFAULT_GREETING_TEMPLATE,
            callbackReplyTemplate = prefs[Keys.CALLBACK_REPLY] ?: AssistantSettings.DEFAULT_CALLBACK_TEMPLATE,
            autoSpeakPopup = prefs[Keys.AUTO_SPEAK_POPUP] ?: true,
            voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 1.0f,
            screenUnknownOnly = prefs[Keys.SCREEN_UNKNOWN_ONLY] ?: true,
            autoAnswerCalls = prefs[Keys.AUTO_ANSWER_CALLS] ?: true,
            autoListenAfterGreeting = prefs[Keys.AUTO_LISTEN_AFTER_GREETING] ?: true,
            openingGreetingLanguageKey = prefs[Keys.OPENING_GREETING_LANGUAGE] ?: AppLanguage.MANIPURI.name,
            assistantLanguageKey = prefs[Keys.ASSISTANT_LANGUAGE] ?: AppLanguage.AUTO.name,
            popupBriefLanguageKey = prefs[Keys.POPUP_BRIEF_LANGUAGE] ?: AppLanguage.ENGLISH.name,
            cloudRelayEnabled = prefs[Keys.CLOUD_RELAY_ENABLED] ?: false,
            cloudRelayBaseUrl = prefs[Keys.CLOUD_RELAY_BASE_URL] ?: "",
            cloudRelayForwardingNumber = prefs[Keys.CLOUD_RELAY_FORWARDING_NUMBER] ?: "",
            cloudRelayAuthToken = prefs[Keys.CLOUD_RELAY_AUTH_TOKEN] ?: "",
            cloudRelayLastSyncMs = prefs[Keys.CLOUD_RELAY_LAST_SYNC_MS] ?: 0L,
            cloudRelaySyncedIdsCsv = prefs[Keys.CLOUD_RELAY_SYNCED_IDS_CSV] ?: ""
        )
    }

    suspend fun getCurrent(): AssistantSettings = settings.first()

    suspend fun setActive(active: Boolean) {
        context.callGuardDataStore.edit { it[Keys.IS_ACTIVE] = active }
    }

    suspend fun setOwnerName(name: String) {
        context.callGuardDataStore.edit { it[Keys.OWNER_NAME] = name.trim().ifEmpty { "Alex" } }
    }

    suspend fun setGreetingTemplate(template: String) {
        context.callGuardDataStore.edit {
            it[Keys.GREETING] = template.trim().ifEmpty { AssistantSettings.DEFAULT_GREETING_TEMPLATE }
        }
    }

    suspend fun setCallbackReplyTemplate(template: String) {
        context.callGuardDataStore.edit {
            it[Keys.CALLBACK_REPLY] = template.trim().ifEmpty { AssistantSettings.DEFAULT_CALLBACK_TEMPLATE }
        }
    }

    suspend fun setAutoSpeakPopup(enabled: Boolean) {
        context.callGuardDataStore.edit { it[Keys.AUTO_SPEAK_POPUP] = enabled }
    }

    suspend fun setVoiceSpeed(speed: Float) {
        context.callGuardDataStore.edit { it[Keys.VOICE_SPEED] = speed.coerceIn(0.7f, 1.5f) }
    }

    suspend fun setScreenUnknownOnly(unknownOnly: Boolean) {
        context.callGuardDataStore.edit { it[Keys.SCREEN_UNKNOWN_ONLY] = unknownOnly }
    }

    suspend fun setAutoAnswerCalls(enabled: Boolean) {
        context.callGuardDataStore.edit { it[Keys.AUTO_ANSWER_CALLS] = enabled }
    }

    suspend fun setAutoListenAfterGreeting(enabled: Boolean) {
        context.callGuardDataStore.edit { it[Keys.AUTO_LISTEN_AFTER_GREETING] = enabled }
    }

    suspend fun setOpeningGreetingLanguage(language: AppLanguage) {
        val valid = if (language == AppLanguage.AUTO) AppLanguage.MANIPURI else language
        context.callGuardDataStore.edit { it[Keys.OPENING_GREETING_LANGUAGE] = valid.name }
    }

    suspend fun setAssistantLanguage(language: AppLanguage) {
        context.callGuardDataStore.edit { it[Keys.ASSISTANT_LANGUAGE] = language.name }
    }

    suspend fun setPopupBriefLanguage(language: AppLanguage) {
        val valid = if (language == AppLanguage.AUTO) AppLanguage.ENGLISH else language
        context.callGuardDataStore.edit { it[Keys.POPUP_BRIEF_LANGUAGE] = valid.name }
    }

    suspend fun setCloudRelayConfig(
        enabled: Boolean,
        baseUrl: String,
        forwardingNumber: String,
        authToken: String
    ) {
        context.callGuardDataStore.edit {
            it[Keys.CLOUD_RELAY_ENABLED] = enabled
            it[Keys.CLOUD_RELAY_BASE_URL] = baseUrl.trim().trimEnd('/')
            it[Keys.CLOUD_RELAY_FORWARDING_NUMBER] = forwardingNumber.trim()
            it[Keys.CLOUD_RELAY_AUTH_TOKEN] = authToken.trim()
        }
    }

    suspend fun recordCloudRelaySync(syncedAtMs: Long, newlySyncedIds: Set<String>) {
        context.callGuardDataStore.edit { prefs ->
            val existing = prefs[Keys.CLOUD_RELAY_SYNCED_IDS_CSV]
                .orEmpty()
                .split(',')
                .filter { it.isNotBlank() }
            val merged = (existing + newlySyncedIds).distinct().takeLast(200)
            prefs[Keys.CLOUD_RELAY_LAST_SYNC_MS] = syncedAtMs
            prefs[Keys.CLOUD_RELAY_SYNCED_IDS_CSV] = merged.joinToString(",")
        }
    }
}
