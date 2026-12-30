package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.AppLanguage
import com.example.data.CallDebugLogger
import com.example.service.ActiveCallManager
import com.example.service.CallControlHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Manages native Android [TextToSpeech] and [SpeechRecognizer] (no WebView / Web Speech API).
 * Handles strict main-thread lifecycle, TTS-to-Mic handoff settle delay, network validation,
 * automatic retries with backoff, and on-device/offline fallback on Android 12+.
 */
class VoiceAssistantManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitFailed = false
    private var audioFocusRequest: AudioFocusRequest? = null
    private val audioManager: AudioManager? = appContext.getSystemService(AudioManager::class.java)
    private var pendingSpeech: Triple<String, String?, (() -> Unit)?>? = null
    private var currentSpeechRate = 1.0f
    private var currentTtsTag: String = "en-US"

    private var speechRecognizer: SpeechRecognizer? = null
    private var currentRecognizerIsOnDevice = false
    private var pendingListenRunnable: Runnable? = null
    private var pendingRetryRunnable: Runnable? = null
    private var activeListenSessionId: Long = 0L

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _ttsAvailable = MutableStateFlow(false)
    val ttsAvailable: StateFlow<Boolean> = _ttsAvailable.asStateFlow()

    private val _availableTtsLanguages = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val availableTtsLanguages: StateFlow<Map<String, Boolean>> = _availableTtsLanguages.asStateFlow()

    private val _voiceFallbackNotice = MutableStateFlow<String?>(null)
    val voiceFallbackNotice: StateFlow<String?> = _voiceFallbackNotice.asStateFlow()

    private val utteranceCallbacks = mutableMapOf<String, () -> Unit>()

    init {
        initTts()
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun initTts() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = textToSpeech
                    if (engine == null) {
                        ttsReady = false
                        return@TextToSpeech
                    }
                    ttsReady = true
                    ttsInitFailed = false
                    val defaultLocaleTag = pickBestAvailableLocale(engine, Locale.getDefault().toLanguageTag())
                    currentTtsTag = defaultLocaleTag
                    engine.setSpeechRate(currentSpeechRate)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                            CallDebugLogger.info(
                                appContext,
                                TAG,
                                "TTS onStart (lang=$currentTtsTag, id=${utteranceId?.take(6)})"
                            )
                        }

                        override fun onDone(utteranceId: String?) {
                            val doneTs = System.currentTimeMillis()
                            mainHandler.post {
                                _isSpeaking.value = false
                                abandonTtsAudioFocus()
                                CallDebugLogger.info(appContext, TAG, "TTS onDone ts=$doneTs (lang=$currentTtsTag)")
                                utteranceId?.let { id ->
                                    utteranceCallbacks.remove(id)?.invoke()
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            val errTs = System.currentTimeMillis()
                            mainHandler.post {
                                _isSpeaking.value = false
                                abandonTtsAudioFocus()
                                CallDebugLogger.warn(appContext, TAG, "TTS error (legacy callback) ts=$errTs")
                                utteranceId?.let { id ->
                                    utteranceCallbacks.remove(id)?.invoke()
                                }
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            val errTs = System.currentTimeMillis()
                            mainHandler.post {
                                _isSpeaking.value = false
                                abandonTtsAudioFocus()
                                CallDebugLogger.error(appContext, TAG, "TTS error code=$errorCode ts=$errTs")
                                utteranceId?.let { id ->
                                    utteranceCallbacks.remove(id)?.invoke()
                                }
                            }
                        }
                    })
                    _ttsAvailable.value = true
                    CallDebugLogger.info(
                        appContext,
                        TAG,
                        "TTS ready | engine=${engine.defaultEngine} | defaultLocale=$defaultLocaleTag"
                    )
                    refreshVoicePackAvailability()
                    mainHandler.post {
                        pendingSpeech?.let { (text, tag, onDone) ->
                            pendingSpeech = null
                            speak(text = text, languageTag = tag, onDone = onDone)
                        }
                    }
                } else {
                    ttsReady = false
                    ttsInitFailed = true
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                    CallDebugLogger.error(appContext, TAG, "TTS init failed status=$status")
                    _ttsAvailable.value = false
                    _voiceFallbackNotice.value =
                        "Text-to-Speech engine failed to start (status=$status). Check Settings → Text-to-speech output."
                    mainHandler.post {
                        pendingSpeech?.let { (_, _, onDone) ->
                            pendingSpeech = null
                            onDone?.invoke()
                        }
                    }
                }
            }
        } catch (e: Exception) {
            ttsReady = false
            ttsInitFailed = true
            Log.e(TAG, "TextToSpeech creation failed", e)
            CallDebugLogger.error(appContext, TAG, "TTS creation failed", e)
            _ttsAvailable.value = false
            _voiceFallbackNotice.value = "Text-to-Speech unavailable on this device."
        }
    }

    private fun isLocaleUsable(result: Int): Boolean {
        return result == TextToSpeech.LANG_AVAILABLE ||
            result == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
            result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
    }

    private fun pickBestAvailableLocale(engine: TextToSpeech, preferredTag: String?): String {
        val candidates = buildList {
            if (!preferredTag.isNullOrBlank()) {
                add(Locale.forLanguageTag(preferredTag))
                val base = preferredTag.substringBefore("-")
                if (base.isNotBlank() && base != preferredTag) {
                    add(Locale.forLanguageTag(base))
                }
            }
            add(Locale.forLanguageTag("en-IN"))
            add(Locale.getDefault())
            add(Locale.US)
            add(Locale.UK)
            add(Locale.ENGLISH)
            engine.defaultVoice?.locale?.let { add(it) }
        }
        for (locale in candidates) {
            val result = try {
                engine.setLanguage(locale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (isLocaleUsable(result)) {
                return locale.toLanguageTag().ifBlank { "en-US" }
            }
        }
        return "en-US"
    }

    fun refreshVoicePackAvailability() {
        val engine = textToSpeech ?: return
        if (!ttsReady) return
        val statusMap = AppLanguage.briefLanguages.associate { lang ->
            val locale = Locale.forLanguageTag(lang.bcp47Tag)
            val availability = try {
                engine.isLanguageAvailable(locale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            val supported = availability == TextToSpeech.LANG_AVAILABLE ||
                availability == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                availability == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
            lang.name to supported
        }
        _availableTtsLanguages.value = statusMap
    }

    fun isVoicePackAvailable(language: AppLanguage): Boolean {
        if (language == AppLanguage.AUTO) return true
        return _availableTtsLanguages.value[language.name] ?: false
    }

    fun isBusySpeaking(): Boolean {
        return _isSpeaking.value || pendingSpeech != null || utteranceCallbacks.isNotEmpty()
    }

    fun setSpeechRate(rate: Float) {
        currentSpeechRate = rate.coerceIn(0.7f, 1.5f)
        if (ttsReady) {
            textToSpeech?.setSpeechRate(currentSpeechRate)
        }
    }

    fun applyLanguageLocale(languageTag: String?): Boolean {
        val engine = textToSpeech ?: return false
        if (!ttsReady) return false
        val targetTag = if (languageTag.isNullOrBlank()) "en-US" else languageTag
        val requestedLocale = Locale.forLanguageTag(targetTag)
        val requestedBase = requestedLocale.language.lowercase()

        // If the requested locale (e.g. en-US) only has a network voice or takes seconds to fetch,
        // prefer an already-installed offline voice for the same language (e.g. en-IN) so the
        // live-call greeting starts immediately instead of stalling 5–7 seconds.
        val fastLocalVoice = try {
            val allVoices = engine.voices.orEmpty()
            val exactLocal = allVoices.firstOrNull { v ->
                v.locale.toLanguageTag().equals(targetTag, ignoreCase = true) &&
                    !v.isNetworkConnectionRequired
            }
            if (exactLocal != null) {
                exactLocal
            } else {
                val deviceTag = Locale.getDefault().toLanguageTag()
                allVoices.firstOrNull { v ->
                    v.locale.language.equals(requestedBase, ignoreCase = true) &&
                        !v.isNetworkConnectionRequired &&
                        (v.locale.toLanguageTag().equals(deviceTag, ignoreCase = true) ||
                            v.locale.toLanguageTag().equals("en-IN", ignoreCase = true))
                } ?: allVoices.firstOrNull { v ->
                    v.locale.language.equals(requestedBase, ignoreCase = true) &&
                        !v.isNetworkConnectionRequired
                }
            }
        } catch (_: Exception) {
            null
        }

        if (fastLocalVoice != null) {
            val vRes = try {
                engine.voice = fastLocalVoice
                engine.setLanguage(fastLocalVoice.locale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (isLocaleUsable(vRes)) {
                currentTtsTag = fastLocalVoice.locale.toLanguageTag().ifBlank { targetTag }
                _voiceFallbackNotice.value = null
                return true
            }
        }

        val result = try {
            engine.setLanguage(requestedLocale)
        } catch (_: Exception) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        return if (isLocaleUsable(result)) {
            currentTtsTag = targetTag
            _voiceFallbackNotice.value = null
            true
        } else {
            val baseTag = targetTag.substringBefore("-")
            val baseLocale = Locale.forLanguageTag(baseTag)
            val baseResult = try {
                engine.setLanguage(baseLocale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (isLocaleUsable(baseResult)) {
                currentTtsTag = baseTag
                _voiceFallbackNotice.value = null
                true
            } else {
                val fallbackTag = pickBestAvailableLocale(engine, "en-IN")
                currentTtsTag = fallbackTag
                val friendlyName = AppLanguage.fromBcp47(targetTag).let {
                    if (it == AppLanguage.AUTO) targetTag else it.displayName
                }
                _voiceFallbackNotice.value =
                    "No built-in $friendlyName voice pack on this device yet — speaking with $fallbackTag fallback while text replies stay in $friendlyName."
                false
            }
        }
    }

    fun clearVoiceFallbackNotice() {
        _voiceFallbackNotice.value = null
    }

    private fun isLiveCallAudioActive(): Boolean {
        if (ActiveCallManager.getCurrentCall() != null) return true
        val mode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun requestTtsAudioFocus(attributes: AudioAttributes): Boolean {
        val am = audioManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioFocusRequest = request
                am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun abandonTtsAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    fun speak(
        text: String,
        languageTag: String? = null,
        onDone: (() -> Unit)? = null
    ) {
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        runOnMain {
            // Always cancel/stop any active SpeechRecognizer before TTS starts speaking
            cancelPendingListeningAndDestroy()

            if (!ttsReady) {
                if (ttsInitFailed) {
                    CallDebugLogger.warn(appContext, TAG, "speak() skipped: TTS init previously failed")
                    onDone?.invoke()
                } else {
                    CallDebugLogger.info(appContext, TAG, "TTS still initializing; queued speech (len=${text.length}, lang=$languageTag)")
                    pendingSpeech = Triple(text, languageTag, onDone)
                }
                return@runOnMain
            }

            val engine = textToSpeech
            if (engine == null) {
                onDone?.invoke()
                return@runOnMain
            }

            if (!languageTag.isNullOrBlank()) {
                applyLanguageLocale(languageTag)
            } else {
                applyLanguageLocale(currentTtsTag)
            }

            // Route TTS over VOICE_COMMUNICATION / STREAM_VOICE_CALL during live calls so OEM ROMs
            // (e.g., HyperOS/MIUI/OneUI) and Silent mode do not mute or block USAGE_MEDIA in MODE_IN_CALL.
            val inCall = isLiveCallAudioActive()
            val targetStream = if (inCall) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
            val attributes = AudioAttributes.Builder()
                .setUsage(
                    if (inCall) AudioAttributes.USAGE_VOICE_COMMUNICATION
                    else AudioAttributes.USAGE_MEDIA
                )
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            try {
                engine.setAudioAttributes(attributes)
            } catch (e: Exception) {
                CallDebugLogger.warn(appContext, TAG, "setAudioAttributes failed: ${e.message}")
            }
            val focusGranted = requestTtsAudioFocus(attributes)

            val am = audioManager
            val callVol = am?.getStreamVolume(AudioManager.STREAM_VOICE_CALL) ?: -1
            val callMax = am?.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL) ?: -1
            val mediaVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
            val mediaMax = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: -1
            @Suppress("DEPRECATION")
            val speakerOn = am?.isSpeakerphoneOn ?: false
            val audioMode = am?.mode ?: -1

            if (inCall && callVol == 0) {
                _voiceFallbackNotice.value = "Call volume is at 0 — raise Call Volume so you and the caller hear the AI greeting."
            } else if (!inCall && mediaVol == 0) {
                _voiceFallbackNotice.value = "Media volume is at 0 — raise volume to hear the assistant voice."
            }

            val params = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, targetStream)
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }

            val utteranceId = UUID.randomUUID().toString()
            if (onDone != null) {
                utteranceCallbacks[utteranceId] = onDone
            }
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            CallDebugLogger.info(
                appContext,
                TAG,
                "TTS speak()=$result | inCall=$inCall | mode=$audioMode | stream=$targetStream | callVol=$callVol/$callMax | mediaVol=$mediaVol/$mediaMax | speaker=$speakerOn | focus=$focusGranted | lang=$currentTtsTag | len=${text.length}"
            )
            if (result == TextToSpeech.ERROR) {
                _isSpeaking.value = false
                abandonTtsAudioFocus()
                utteranceCallbacks.remove(utteranceId)?.invoke()
            }
        }
    }

    fun stopSpeaking() {
        utteranceCallbacks.clear()
        pendingSpeech = null
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        }
        abandonTtsAudioFocus()
        _isSpeaking.value = false
    }

    fun isSpeechRecognitionAvailable(): Boolean {
        return try {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        } catch (_: Exception) {
            false
        }
    }

    fun isOnDeviceRecognitionAvailable(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    }

    fun hasValidatedInternet(): Boolean {
        return try {
            val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Schedules listening after a settle delay (used after TTS onDone so speakerphone and
     * audio focus settle cleanly before the mic opens).
     */
    fun scheduleStartListening(
        delayMs: Long = TTS_TO_MIC_SETTLE_DELAY_MS,
        languageTag: String? = null,
        keepSpeakerphoneOn: Boolean = false,
        maxNoMatchRetries: Int = 0,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onClearError: () -> Unit = {}
    ) {
        runOnMain {
            cancelPendingTimers()
            val runnable = Runnable {
                startListening(
                    languageTag = languageTag,
                    keepSpeakerphoneOn = keepSpeakerphoneOn,
                    maxNoMatchRetries = maxNoMatchRetries,
                    onResult = onResult,
                    onError = onError,
                    onClearError = onClearError
                )
            }
            pendingListenRunnable = runnable
            CallDebugLogger.info(
                appContext,
                TAG,
                "Scheduled mic listen in ${delayMs}ms (lang=${languageTag ?: "default"}, speaker=$keepSpeakerphoneOn, noMatchRetries=$maxNoMatchRetries)"
            )
            mainHandler.postDelayed(runnable, delayMs)
        }
    }

    fun startListening(
        languageTag: String? = null,
        keepSpeakerphoneOn: Boolean = false,
        maxNoMatchRetries: Int = 0,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onClearError: () -> Unit = {}
    ) {
        runOnMain {
            val sessionId = ++activeListenSessionId
            cancelPendingTimers()

            if (_isSpeaking.value) {
                CallDebugLogger.info(appContext, TAG, "TTS still active; stopping TTS and waiting ${TTS_TO_MIC_SETTLE_DELAY_MS}ms before mic")
                stopSpeaking()
                val delayed = Runnable {
                    if (sessionId == activeListenSessionId) {
                        attemptStartListening(
                            sessionId = sessionId,
                            languageTag = languageTag,
                            keepSpeakerphoneOn = keepSpeakerphoneOn,
                            attempt = 0,
                            noMatchRetry = 0,
                            maxNoMatchRetries = maxNoMatchRetries,
                            preferOffline = false,
                            onResult = onResult,
                            onError = onError,
                            onClearError = onClearError
                        )
                    }
                }
                pendingListenRunnable = delayed
                mainHandler.postDelayed(delayed, TTS_TO_MIC_SETTLE_DELAY_MS)
                return@runOnMain
            }

            attemptStartListening(
                sessionId = sessionId,
                languageTag = languageTag,
                keepSpeakerphoneOn = keepSpeakerphoneOn,
                attempt = 0,
                noMatchRetry = 0,
                maxNoMatchRetries = maxNoMatchRetries,
                preferOffline = false,
                onResult = onResult,
                onError = onError,
                onClearError = onClearError
            )
        }
    }

    private fun attemptStartListening(
        sessionId: Long,
        languageTag: String?,
        keepSpeakerphoneOn: Boolean,
        attempt: Int,
        noMatchRetry: Int,
        maxNoMatchRetries: Int,
        preferOffline: Boolean,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onClearError: () -> Unit
    ) {
        if (sessionId != activeListenSessionId) return

        // Re-verify RECORD_AUDIO permission right before starting
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _isListening.value = false
            val msg = "Microphone permission is required (RECORD_AUDIO denied)."
            CallDebugLogger.error(appContext, TAG, msg)
            onError(msg)
            return
        }

        val resolvedTag = if (languageTag.isNullOrBlank()) {
            Locale.getDefault().toLanguageTag()
        } else {
            languageTag
        }

        // Ensure speakerphone remains active while screening live calls so mic picks up loudspeaker audio
        if (keepSpeakerphoneOn) {
            if (ActiveCallManager.getCurrentCall() != null) {
                ActiveCallManager.setSpeaker(appContext, true)
            } else {
                CallControlHelper.setSpeakerphoneEnabled(appContext, true)
            }
        }

        val netValidated = hasValidatedInternet()
        val onDeviceAvailable = isOnDeviceRecognitionAvailable()
        val cloudAvailable = isSpeechRecognitionAvailable()
        val isManipuri = resolvedTag.lowercase().startsWith("mni")

        // Prefer online first for Manipuri (usually lacks an offline pack), otherwise fall back to offline when needed
        val useOfflineNow = preferOffline || (!netValidated && onDeviceAvailable)
        val useOnDeviceFactory = useOfflineNow && onDeviceAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        val modeLabel = if (useOfflineNow) "offline" else "online"
        val startTs = System.currentTimeMillis()
        CallDebugLogger.info(
            appContext,
            TAG,
            "startListening ts=$startTs | engine=SpeechRecognizer($modeLabel, onDeviceFactory=$useOnDeviceFactory) | lang=$resolvedTag | netValidated=$netValidated | onDeviceAvail=$onDeviceAvailable | retry=$attempt/$MAX_RETRIES"
        )

        if (!cloudAvailable && !onDeviceAvailable) {
            _isListening.value = false
            val msg = "Voice recognition unavailable on this device (SpeechRecognizer missing)."
            CallDebugLogger.error(appContext, TAG, msg)
            onError(msg)
            return
        }

        if (!netValidated && !onDeviceAvailable) {
            val msg = "No validated internet for cloud speech (SpeechRecognizer, $resolvedTag, offline pack unavailable). You can tap Mic to retry or type below."
            CallDebugLogger.warn(appContext, TAG, msg)
            onError(msg)
            return
        }

        try {
            destroyRecognizerQuietly()
            val recognizer = if (useOnDeviceFactory && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                currentRecognizerIsOnDevice = true
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else {
                currentRecognizerIsOnDevice = false
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
            speechRecognizer = recognizer
            _partialTranscript.value = ""

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (sessionId != activeListenSessionId) return
                    _isListening.value = true
                    onClearError()
                    CallDebugLogger.info(
                        appContext,
                        TAG,
                        "onReadyForSpeech | mode=$modeLabel | lang=$resolvedTag | retry=$attempt"
                    )
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    if (sessionId == activeListenSessionId) {
                        _isListening.value = false
                    }
                }

                override fun onError(error: Int) {
                    if (sessionId != activeListenSessionId) return
                    _isListening.value = false
                    val errorName = speechErrorName(error)
                    val engineLabel = if (currentRecognizerIsOnDevice) "on-device" else modeLabel
                    CallDebugLogger.warn(
                        appContext,
                        TAG,
                        "onError code=$error ($errorName) | engine=SpeechRecognizer($engineLabel) | lang=$resolvedTag | netValidated=$netValidated | retry=$attempt/$MAX_RETRIES"
                    )

                    val isRetryable = error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CLIENT

                    if (isRetryable && attempt < MAX_RETRIES) {
                        val backoffMs = RETRY_BACKOFF_MS.getOrElse(attempt) { 2_000L }
                        val nextPreferOffline = preferOffline || (
                            (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) &&
                                onDeviceAvailable &&
                                (!isManipuri || attempt >= 1)
                            )
                        CallDebugLogger.info(
                            appContext,
                            TAG,
                            "Retrying SpeechRecognizer in ${backoffMs}ms (attempt=${attempt + 1}/$MAX_RETRIES, offlineFallback=$nextPreferOffline)"
                        )
                        destroyRecognizerQuietly()
                        val retryRunnable = Runnable {
                            attemptStartListening(
                                sessionId = sessionId,
                                languageTag = resolvedTag,
                                keepSpeakerphoneOn = keepSpeakerphoneOn,
                                attempt = attempt + 1,
                                noMatchRetry = noMatchRetry,
                                maxNoMatchRetries = maxNoMatchRetries,
                                preferOffline = nextPreferOffline,
                                onResult = onResult,
                                onError = onError,
                                onClearError = onClearError
                            )
                        }
                        pendingRetryRunnable = retryRunnable
                        mainHandler.postDelayed(retryRunnable, backoffMs)
                        return
                    }

                    val isNoMatchOrTimeout = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    if (isNoMatchOrTimeout && noMatchRetry < maxNoMatchRetries) {
                        val nextNoMatch = noMatchRetry + 1
                        val nextPreferOffline = preferOffline || (onDeviceAvailable && !isManipuri)
                        CallDebugLogger.info(
                            appContext,
                            TAG,
                            "Re-arming live-call mic after $errorName ($nextNoMatch/$maxNoMatchRetries, preferOffline=$nextPreferOffline)"
                        )
                        destroyRecognizerQuietly()
                        val relistenRunnable = Runnable {
                            attemptStartListening(
                                sessionId = sessionId,
                                languageTag = resolvedTag,
                                keepSpeakerphoneOn = keepSpeakerphoneOn,
                                attempt = 0,
                                noMatchRetry = nextNoMatch,
                                maxNoMatchRetries = maxNoMatchRetries,
                                preferOffline = nextPreferOffline,
                                onResult = onResult,
                                onError = onError,
                                onClearError = onClearError
                            )
                        }
                        pendingRetryRunnable = relistenRunnable
                        mainHandler.postDelayed(relistenRunnable, NO_MATCH_RELISTEN_DELAY_MS)
                        return
                    }

                    // Non-blocking fallback message with exact error code & source
                    val baseMessage = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic to try again"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required"
                        SpeechRecognizer.ERROR_NETWORK -> "Network error during voice input"
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout during voice input"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer busy"
                        SpeechRecognizer.ERROR_CLIENT -> "Voice client error"
                        else -> "Voice input stopped"
                    }
                    val detail = "$baseMessage (SpeechRecognizer $errorName #$error, $engineLabel). Tap Mic to retry or type below."
                    onError(detail)
                }

                override fun onResults(results: Bundle?) {
                    if (sessionId != activeListenSessionId) return
                    _isListening.value = false
                    _partialTranscript.value = ""
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()?.trim().orEmpty()
                    if (spoken.isNotEmpty()) {
                        CallDebugLogger.info(
                            appContext,
                            TAG,
                            "Mic captured speech (len=${spoken.length}, mode=$modeLabel, lang=$resolvedTag)"
                        )
                        onResult(spoken)
                    } else {
                        CallDebugLogger.warn(appContext, TAG, "Mic returned empty results (mode=$modeLabel)")
                        onError("No clear speech detected (SpeechRecognizer empty result, $modeLabel).")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (sessionId != activeListenSessionId) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    _partialTranscript.value = partial
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, resolvedTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, resolvedTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 8_000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2_000L)
                if (useOfflineNow) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            CallDebugLogger.error(appContext, TAG, "startListening exception (mode=$modeLabel, retry=$attempt)", e)
            onError("Unable to start microphone (SpeechRecognizer: ${e.javaClass.simpleName}: ${e.message ?: "error"}). Tap Mic or type below.")
        }
    }

    fun stopListening() {
        runOnMain {
            activeListenSessionId++
            cancelPendingTimers()
            _isListening.value = false
            _partialTranscript.value = ""
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
        }
    }

    private fun cancelPendingListeningAndDestroy() {
        runOnMain {
            activeListenSessionId++
            cancelPendingTimers()
            _isListening.value = false
            _partialTranscript.value = ""
            destroyRecognizerQuietly()
        }
    }

    private fun cancelPendingTimers() {
        pendingListenRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingListenRunnable = null
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
    }

    private fun destroyRecognizerQuietly() {
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun stopActiveSession() {
        stopSpeaking()
        cancelPendingListeningAndDestroy()
    }

    fun release() {
        stopActiveSession()
        runOnMain {
            try {
                textToSpeech?.shutdown()
                textToSpeech = null
            } catch (_: Exception) {
            }
            synchronized(Companion) {
                if (sharedInstance === this) {
                    sharedInstance = null
                }
            }
        }
    }

    companion object {
        private const val TAG = "VoiceAssistantManager"
        const val TTS_TO_MIC_SETTLE_DELAY_MS = 500L
        const val TTS_CALL_CONNECT_SETTLE_DELAY_MS = 600L
        const val TTS_MAX_WAIT_FOR_ACTIVE_CALL_MS = 2_500L
        const val NO_MATCH_RELISTEN_DELAY_MS = 700L
        const val LIVE_CALL_NO_MATCH_RETRIES = 2
        const val MAX_RETRIES = 3
        val RETRY_BACKOFF_MS = longArrayOf(500L, 1_000L, 2_000L)

        @Volatile
        private var sharedInstance: VoiceAssistantManager? = null

        fun getInstance(context: Context): VoiceAssistantManager {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: VoiceAssistantManager(context.applicationContext).also {
                    sharedInstance = it
                }
            }
        }

        fun speechErrorName(errorCode: Int): String {
            return when (errorCode) {
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT"
                SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK"
                SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO"
                SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER"
                SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT"
                SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS"
                SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "ERROR_TOO_MANY_REQUESTS"
                SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "ERROR_SERVER_DISCONNECTED"
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "ERROR_LANGUAGE_NOT_SUPPORTED"
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "ERROR_LANGUAGE_UNAVAILABLE"
                SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> "ERROR_CANNOT_CHECK_SUPPORT"
                SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS -> "ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS"
                else -> "ERROR_UNKNOWN"
            }
        }
    }
}
