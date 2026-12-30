package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppLanguage
import com.example.data.AssistantSettings
import com.example.data.BlockedNumberEntity
import com.example.data.CallDebugLogger
import com.example.data.CallGuardDatabase
import com.example.data.CallOutcome
import com.example.data.CallRepository
import com.example.data.CallUrgency
import com.example.data.CloudRelayClient
import com.example.data.ForwardingCodeMode
import com.example.data.TranscriptMessage
import com.example.data.decodeTranscript
import com.example.data.encodeTranscript
import com.example.data.normalizePhoneNumber
import com.example.service.ActiveCallManager
import com.example.service.CallControlHelper
import com.example.service.CallGuardInCallService
import com.example.service.CallGuardScreeningService
import com.example.service.LiveCallState
import com.example.service.TelecomCallSnapshot
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AssistantHomeScreen
import com.example.ui.screens.BlockedNumbersScreen
import com.example.ui.screens.CallDebugLogScreen
import com.example.ui.screens.CloudRelayScreen
import com.example.ui.screens.DecisionPopupDialog
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.IncomingCallScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CallGuardTheme
import android.speech.SpeechRecognizer
import com.example.viewmodel.ActiveScreeningSession
import com.example.viewmodel.PermissionsSnapshot
import com.example.voice.VoiceAssistantManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallGuardVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: CallGuardDatabase
    private lateinit var repository: CallRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CallGuardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CallRepository(db.blockedNumberDao(), db.callLogDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app identity and CallScreeningService manifest registration are valid`() {
        assertEquals("Kanglei CallGuard", context.getString(R.string.app_name))
        val recaptchaRes = context.resources.getIdentifier("recaptcha_site_key", "string", context.packageName)
        assertTrue("Expected recaptcha_site_key resource", recaptchaRes != 0)
        assertTrue(context.getString(recaptchaRes).isNotBlank())

        val screeningIntent = Intent("android.telecom.CallScreeningService")
            .setPackage(context.packageName)
        val services = context.packageManager.queryIntentServices(screeningIntent, 0)
        assertTrue(
            "Expected CallGuardScreeningService to be registered",
            services.any { it.serviceInfo.name == CallGuardScreeningService::class.java.name }
        )

        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue("Expected ANSWER_PHONE_CALLS", perms.contains(android.Manifest.permission.ANSWER_PHONE_CALLS))
        assertTrue("Expected USE_FULL_SCREEN_INTENT", perms.contains(android.Manifest.permission.USE_FULL_SCREEN_INTENT))
        assertTrue("Expected MODIFY_AUDIO_SETTINGS", perms.contains(android.Manifest.permission.MODIFY_AUDIO_SETTINGS))
        assertTrue("Expected FOREGROUND_SERVICE", perms.contains(android.Manifest.permission.FOREGROUND_SERVICE))
        assertTrue("Expected FOREGROUND_SERVICE_PHONE_CALL", perms.contains(android.Manifest.permission.FOREGROUND_SERVICE_PHONE_CALL))
        assertTrue("Expected FOREGROUND_SERVICE_MICROPHONE", perms.contains(android.Manifest.permission.FOREGROUND_SERVICE_MICROPHONE))
        assertTrue("Expected MANAGE_OWN_CALLS", perms.contains(android.Manifest.permission.MANAGE_OWN_CALLS))
        assertTrue("Expected READ_PHONE_STATE", perms.contains(android.Manifest.permission.READ_PHONE_STATE))
        assertTrue("Expected READ_CALL_LOG", perms.contains(android.Manifest.permission.READ_CALL_LOG))
        assertTrue("Expected CALL_PHONE", perms.contains(android.Manifest.permission.CALL_PHONE))
        assertTrue("Expected INTERNET", perms.contains(android.Manifest.permission.INTERNET))
        assertTrue("Expected ACCESS_NETWORK_STATE", perms.contains(android.Manifest.permission.ACCESS_NETWORK_STATE))
        assertTrue("Expected REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", perms.contains(android.Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS))

        // Verify InCallService registration + metadata required for ROLE_DIALER
        val inCallIntent = Intent("android.telecom.InCallService").setPackage(context.packageName)
        val inCallServices = context.packageManager.queryIntentServices(
            inCallIntent,
            android.content.pm.PackageManager.GET_META_DATA
        )
        val matchedInCall = inCallServices.firstOrNull {
            it.serviceInfo.name == CallGuardInCallService::class.java.name
        }
        assertNotNull("Expected CallGuardInCallService to be registered", matchedInCall)
        assertEquals(true, matchedInCall?.serviceInfo?.exported)
        assertEquals(
            "android.permission.BIND_INCALL_SERVICE",
            matchedInCall?.serviceInfo?.permission
        )
        assertEquals(true, matchedInCall?.serviceInfo?.metaData?.getBoolean("android.telecom.IN_CALL_SERVICE_UI"))
        assertEquals(true, matchedInCall?.serviceInfo?.metaData?.getBoolean("android.telecom.IN_CALL_SERVICE_RINGING"))

        // Verify DialerActivity handles ACTION_DIAL with tel: scheme
        val dialTelIntent = Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:123456"))
            .addCategory(Intent.CATEGORY_DEFAULT)
            .setPackage(context.packageName)
        val dialActivities = context.packageManager.queryIntentActivities(dialTelIntent, 0)
        assertTrue(
            "Expected DialerActivity to handle ACTION_DIAL tel:",
            dialActivities.any { it.activityInfo.name == DialerActivity::class.java.name }
        )
    }

    @Test
    fun `auto-answer and auto-listen default to enabled and handle missing permission safely`() {
        val defaults = AssistantSettings()
        assertTrue(defaults.autoAnswerCalls)
        assertTrue(defaults.autoListenAfterGreeting)
        assertEquals(false, CallControlHelper.hasAnswerCallsPermission(context))
        assertEquals(false, ActiveCallManager.answerCurrentCall(context, "unit_test"))
        assertEquals(false, CallControlHelper.endActiveCall(context))
        assertEquals(false, CallControlHelper.lookupContact(context, "").isSavedContact)
        assertEquals(false, CallControlHelper.lookupContact(context, "+919862044120").isSavedContact)
    }

    @Test
    fun `VoiceAssistantManager defines TTS-to-Mic delay, retry backoff, and diagnostic error codes`() {
        assertEquals(500L, VoiceAssistantManager.TTS_TO_MIC_SETTLE_DELAY_MS)
        assertEquals(600L, VoiceAssistantManager.TTS_CALL_CONNECT_SETTLE_DELAY_MS)
        assertEquals(2_500L, VoiceAssistantManager.TTS_MAX_WAIT_FOR_ACTIVE_CALL_MS)
        assertEquals(700L, VoiceAssistantManager.NO_MATCH_RELISTEN_DELAY_MS)
        assertEquals(2, VoiceAssistantManager.LIVE_CALL_NO_MATCH_RETRIES)
        assertEquals(3, VoiceAssistantManager.MAX_RETRIES)
        assertEquals(listOf(500L, 1_000L, 2_000L), VoiceAssistantManager.RETRY_BACKOFF_MS.toList())
        assertEquals("ERROR_NETWORK_TIMEOUT", VoiceAssistantManager.speechErrorName(SpeechRecognizer.ERROR_NETWORK_TIMEOUT))
        assertEquals("ERROR_NETWORK", VoiceAssistantManager.speechErrorName(SpeechRecognizer.ERROR_NETWORK))
        assertEquals("ERROR_CLIENT", VoiceAssistantManager.speechErrorName(SpeechRecognizer.ERROR_CLIENT))
        assertEquals("ERROR_RECOGNIZER_BUSY", VoiceAssistantManager.speechErrorName(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertEquals("ERROR_NO_MATCH", VoiceAssistantManager.speechErrorName(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals("ERROR_INSUFFICIENT_PERMISSIONS", VoiceAssistantManager.speechErrorName(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))

        val instanceA = VoiceAssistantManager.getInstance(context)
        val instanceB = VoiceAssistantManager.getInstance(context)
        assertTrue("Expected shared VoiceAssistantManager singleton", instanceA === instanceB)
        try {
            // Safe to query under Robolectric without throwing SecurityException
            instanceA.hasValidatedInternet()
            instanceA.isOnDeviceRecognitionAvailable()
        } finally {
            instanceA.release()
        }

        // Verify ActiveCallManager greeting handoff state prevents duplicate speaking
        ActiveCallManager.clearGreetingState()
        assertEquals(false, ActiveCallManager.hasServiceStartedGreetingFor("+91 70055 82626"))
        ActiveCallManager.markGreetingStartedByService("+917005582626", "Hello", "en-IN")
        assertTrue(ActiveCallManager.hasServiceStartedGreetingFor("+91 70055 82626"))
        assertEquals("en-IN", ActiveCallManager.activeGreetingLangTag)
        ActiveCallManager.clearGreetingState()
        assertEquals(false, ActiveCallManager.hasServiceStartedGreetingFor("+917005582626"))
    }

    @Test
    fun `CallDebugLogger masks numbers, caps at 100 events, and exports or clears cleanly`() {
        CallDebugLogger.clear(context)
        assertEquals("***4120 (len=12)", CallDebugLogger.maskNumberLast4("+91 98620 44120"))
        assertEquals("private/empty", CallDebugLogger.maskNumberLast4(""))

        repeat(105) { idx ->
            CallDebugLogger.info(context, "TestTag", "Event $idx")
        }
        assertEquals(100, CallDebugLogger.events.value.size)
        assertTrue(CallDebugLogger.exportText().contains("Event 104"))
        assertEquals(false, CallDebugLogger.exportText().contains("Event 0\n"))

        CallDebugLogger.clear(context)
        assertTrue(CallDebugLogger.events.value.isEmpty())
    }

    @Test
    fun `DialerScreen enters digits and places call`() {
        var dialed = ""
        var openedDefaults = false
        composeTestRule.setContent {
            CallGuardTheme {
                DialerScreen(
                    isDefaultDialer = true,
                    onPlaceCall = { dialed = it },
                    onRequestDefaultDialer = {},
                    onOpenDefaultAppsSettings = { openedDefaults = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dial_key_9").performClick()
        composeTestRule.onNodeWithTag("dial_key_8").performClick()
        composeTestRule.onNodeWithTag("dial_key_7").performClick()
        composeTestRule.onNodeWithTag("dialer_call_button").performScrollTo().performClick()
        assertEquals("987", dialed)
        composeTestRule.onNodeWithTag("dialer_restore_builtin_button").performScrollTo().performClick()
        assertTrue(openedDefaults)
        assertTrue(CallControlHelper.findBuiltInDialerPackage(context) != context.packageName)
    }

    @Test
    fun `IncomingCallScreen triggers Answer, Decline, and Screen with AI`() {
        var answered = false
        var declined = false
        var screened = false
        composeTestRule.setContent {
            CallGuardTheme {
                IncomingCallScreen(
                    call = TelecomCallSnapshot(
                        phoneNumber = "+91 98620 44120",
                        displayName = "Mom",
                        state = LiveCallState.RINGING,
                        isIncoming = true,
                        isSavedContact = true,
                        isAutoAnswered = false
                    ),
                    onAnswer = { answered = true },
                    onDecline = { declined = true },
                    onScreenWithAi = { screened = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("SAVED CONTACT CALLING").assertIsDisplayed()
        composeTestRule.onNodeWithTag("incoming_answer_button").performClick()
        composeTestRule.onNodeWithTag("incoming_decline_button").performClick()
        composeTestRule.onNodeWithTag("incoming_screen_with_ai_button").performClick()
        assertTrue(answered && declined && screened)
    }

    @Test
    fun `CallDebugLogScreen renders events and clear button`() {
        CallDebugLogger.clear(context)
        CallDebugLogger.info(context, "InCallService", "onCallAdded fired | num=***4120")
        var cleared = false
        composeTestRule.setContent {
            CallGuardTheme {
                CallDebugLogScreen(
                    events = CallDebugLogger.events.value,
                    onBack = {},
                    onClearLogs = { cleared = true },
                    onShowMessage = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("onCallAdded fired | num=***4120").assertIsDisplayed()
        composeTestRule.onNodeWithTag("debug_log_clear_button").performClick()
        assertTrue(cleared)
    }

    @Test
    fun `SettingsScreen renders Auto-Answer and Auto-Listen toggles`() {
        var autoAnswerChanged: Boolean? = null
        composeTestRule.setContent {
            CallGuardTheme {
                SettingsScreen(
                    settings = AssistantSettings(),
                    permissions = PermissionsSnapshot(),
                    availableVoicePacks = emptyMap(),
                    onToggleActive = {},
                    onUpdateOwnerName = {},
                    onUpdateGreeting = {},
                    onUpdateCallbackReply = {},
                    onUpdateAutoSpeak = {},
                    onUpdateVoiceSpeed = {},
                    onUpdateScreenUnknownOnly = {},
                    onUpdateAutoAnswerCalls = { autoAnswerChanged = it },
                    onUpdateAutoListenAfterGreeting = {},
                    onUpdateOpeningGreetingLanguage = {},
                    onUpdateAssistantLanguage = {},
                    onUpdatePopupBriefLanguage = {},
                    onTestVoice = {},
                    onRefreshPermissions = {},
                    onOpenAbout = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(
            hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        ).performScrollToNode(hasText("Auto-Answer Unlisted Calls"))
        composeTestRule.onNodeWithText("Auto-Answer Unlisted Calls").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_auto_answer_switch").performClick()
        assertEquals(false, autoAnswerChanged)
    }

    @Test
    fun `phone normalization and transcript roundtrip work accurately`() {
        assertEquals("9862044120", normalizePhoneNumber("+91 98620 44120"))
        assertEquals("5552398841", normalizePhoneNumber("+1 (555) 239-8841"))
        assertEquals("private number", normalizePhoneNumber("Private Number"))

        val sample = listOf(
            TranscriptMessage("assistant", "Khurumjari, ei Alex gi personal assistant ni.", 100L),
            TranscriptMessage("caller", "Dr. Tomba calling about urgent lab report.", 200L)
        )
        val decoded = decodeTranscript(encodeTranscript(sample))
        assertEquals(2, decoded.size)
        assertEquals("assistant", decoded[0].role)
        assertEquals(sample[1].text, decoded[1].text)
    }

    @Test
    fun `multilingual defaults start in Manipuri and switch greeting correctly`() {
        val defaultSettings = AssistantSettings(ownerName = "Romi")
        assertEquals(AppLanguage.MANIPURI, defaultSettings.openingGreetingLanguage)
        assertEquals(AppLanguage.AUTO, defaultSettings.assistantLanguage)
        assertEquals(AppLanguage.ENGLISH, defaultSettings.popupBriefLanguage)
        assertTrue(defaultSettings.formattedGreeting().contains("Khurumjari"))
        assertTrue(defaultSettings.formattedGreeting().contains("Romi"))

        val hindiSettings = defaultSettings.copy(openingGreetingLanguageKey = AppLanguage.HINDI.name)
        assertTrue(hindiSettings.formattedGreeting().contains("नमस्ते"))

        val engSettings = defaultSettings.copy(openingGreetingLanguageKey = AppLanguage.ENGLISH.name)
        assertTrue(engSettings.formattedGreeting().startsWith("Hello"))

        assertTrue(defaultSettings.effectiveCallbackReply(AppLanguage.MANIPURI).contains("Kourakpagi"))
        assertTrue(defaultSettings.effectiveCallbackReply(AppLanguage.HINDI).contains("धन्यवाद"))
    }

    @Test
    fun `Room repository blocks, deduplicates attempts, logs calls, and unblocks`() = runTest {
        val id = repository.blockNumber(
            phoneNumber = "+91 98620 44120",
            callerName = "Unknown Sales",
            reason = "Solar panel spam",
            urgency = CallUrgency.SPAM,
            transcript = listOf(TranscriptMessage("caller", "Free solar offer"))
        )
        assertTrue(id > 0)

        val matched = repository.findBlocked("9862044120")
        assertNotNull(matched)
        assertEquals(1, matched?.attemptCount)

        val incremented = repository.recordBlockedAttempt("+91 (986) 204-4120")
        assertEquals(2, incremented?.attemptCount)

        val logId = repository.logCall(
            phoneNumber = "+91 98110 55231",
            callerName = "Dr. Sharma",
            reason = "Urgent lab report",
            urgency = CallUrgency.URGENT,
            outcome = CallOutcome.CONNECTED
        )
        repository.updateCallOutcome(logId, CallOutcome.CONNECTED, 95)
        val logs = repository.recentCalls.first()
        assertEquals(1, logs.size)
        assertEquals(95, logs.first().durationSeconds)

        repository.unblockNumber(matched!!.id)
        assertNull(repository.findBlocked("9862044120"))
    }

    @Test
    fun `AboutScreen excludes removed identity card and shows YouTube button`() {
        composeTestRule.setContent {
            CallGuardTheme {
                AboutScreen()
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("About Kanglei CallGuard – AI Assistant").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tiny Tots Harmony Identity").assertDoesNotExist()
        composeTestRule.onNodeWithTag("about_tth_mascot_card").assertDoesNotExist()
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText("Please Like And Subscribe my youtube channel", substring = true))
        composeTestRule.onNodeWithText("Please Like And Subscribe my youtube channel", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun `HomeScreen Active toggle and Manipuri opening label work`() {
        var toggledTo: Boolean? = null
        composeTestRule.setContent {
            CallGuardTheme {
                AssistantHomeScreen(
                    settings = AssistantSettings(isActive = true, ownerName = "Alex"),
                    recentCalls = emptyList(),
                    blockedCount = 0,
                    permissions = PermissionsSnapshot(),
                    presets = emptyList(),
                    onToggleActive = { toggledTo = it },
                    onStartScreening = {},
                    onOpenCallLog = {},
                    onOpenSettings = {},
                    onOpenBlocked = {},
                    onOpenAbout = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("active_toggle_switch").performClick()
        assertEquals(false, toggledTo)
        composeTestRule.onNode(
            hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        ).performScrollToNode(hasText("Starts in Manipuri · Auto-detects replies"))
        composeTestRule.onNodeWithText("Starts in Manipuri · Auto-detects replies").assertIsDisplayed()
    }

    @Test
    fun `DecisionPopupDialog shows caller and brief languages and handles Connect or Block`() {
        var connected = false
        var blocked = false
        val session = ActiveScreeningSession(
            phoneNumber = "+91 98620 44120",
            callerName = "Dr. Tomba",
            organization = "RIMS Hospital",
            reason = "Urgent lab report",
            urgency = CallUrgency.URGENT,
            spokenBrief = "Dr. Tomba from RIMS Hospital is calling urgently about a lab report.",
            detectedLanguageName = "Manipuri",
            briefLanguage = AppLanguage.ENGLISH,
            showDecisionPopup = true
        )

        composeTestRule.setContent {
            CallGuardTheme {
                DecisionPopupDialog(
                    session = session,
                    isSpeaking = false,
                    onReplayVoice = {},
                    onStopVoice = {},
                    onConnect = { connected = true },
                    onDeclineAndBlock = { blocked = true },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Caller: Manipuri").assertIsDisplayed()
        composeTestRule.onNodeWithText("Brief: English").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_connect_button").performScrollTo().performClick()
        assertTrue(connected)
        composeTestRule.onNodeWithTag("popup_cancel_block_button").performScrollTo().performClick()
        assertTrue(blocked)
    }

    @Test
    fun `BlockedNumbersScreen displays saved blocked details`() {
        var selectedId: Long? = null
        val sampleBlocked = listOf(
            BlockedNumberEntity(
                id = 7L,
                phoneNumber = "+1 (800) 555-0194",
                normalizedNumber = "8005550194",
                callerName = "Solar Spam",
                reason = "Unsolicited solar sales pitch",
                urgency = CallUrgency.SPAM.name,
                attemptCount = 3
            )
        )
        composeTestRule.setContent {
            CallGuardTheme {
                BlockedNumbersScreen(
                    blockedList = sampleBlocked,
                    onSelectBlocked = { selectedId = it },
                    onAddManualBlock = { _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Solar Spam").assertIsDisplayed()
        composeTestRule.onNodeWithTag("blocked_item_7").performClick()
        assertEquals(7L, selectedId)
    }

    @Test
    fun `CloudRelayClient validates URLs, builds GSM forwarding codes, and parses call JSON`() {
        assertTrue(CloudRelayClient.normalizeAndValidateBaseUrl("https://relay.example.com/").isSuccess)
        assertEquals(
            "https://relay.example.com",
            CloudRelayClient.normalizeAndValidateBaseUrl("https://relay.example.com/").getOrNull()
        )
        assertTrue(CloudRelayClient.normalizeAndValidateBaseUrl("http://relay.example.com").isFailure)
        assertTrue(CloudRelayClient.normalizeAndValidateBaseUrl("http://localhost:8080").isSuccess)
        assertTrue(CloudRelayClient.normalizeAndValidateBaseUrl("   ").isFailure)

        assertEquals(
            "**61*+919862044120#",
            CloudRelayClient.buildGsmForwardingCode("+91 98620 44120", ForwardingCodeMode.UNANSWERED)
        )
        assertEquals(
            "**67*+15551234567#",
            CloudRelayClient.buildGsmForwardingCode("+1 (555) 123-4567", ForwardingCodeMode.BUSY)
        )
        assertEquals(
            "**62*+15551234567#",
            CloudRelayClient.buildGsmForwardingCode("+15551234567", ForwardingCodeMode.UNREACHABLE)
        )
        assertEquals(
            "**21*+15551234567#",
            CloudRelayClient.buildGsmForwardingCode("+15551234567", ForwardingCodeMode.ALL_CALLS)
        )
        assertEquals(
            "##002#",
            CloudRelayClient.buildGsmForwardingCode("", ForwardingCodeMode.DISABLE_ALL)
        )

        val json = """
            {
              "calls": [
                {
                  "callSid": "CA12345",
                  "phoneNumber": "+919862044120",
                  "callerName": "Dr. Tomba",
                  "organization": "RIMS Hospital",
                  "reason": "Lab report follow-up",
                  "urgency": "URGENT",
                  "outcome": "SCREENED",
                  "aiSummary": "Urgent report update from RIMS Hospital",
                  "durationSeconds": 42,
                  "timestampMs": 1700000000000,
                  "awaitingDecision": true,
                  "transcript": [
                    { "role": "assistant", "text": "Khurumjari, how may I help?", "timestampMs": 1000 },
                    { "role": "caller", "text": "Calling about lab results.", "timestampMs": 2000 }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = CloudRelayClient.parseCallsJson(json)
        assertEquals(1, parsed.size)
        assertEquals("CA12345", parsed[0].callSid)
        assertEquals("Dr. Tomba", parsed[0].callerName)
        assertEquals(CallUrgency.URGENT, parsed[0].urgency)
        assertTrue(parsed[0].awaitingDecision)
        assertEquals(2, parsed[0].transcript.size)
        assertEquals("assistant", parsed[0].transcript[0].role)
        assertEquals("caller", parsed[0].transcript[1].role)
    }

    @Test
    fun `CloudRelayScreen renders connection fields, GSM codes, and prompt copy button`() {
        var syncClicked = false
        composeTestRule.setContent {
            CallGuardTheme {
                CloudRelayScreen(
                    settings = AssistantSettings(
                        cloudRelayEnabled = false,
                        cloudRelayBaseUrl = "https://relay.example.com",
                        cloudRelayForwardingNumber = "+919862044120"
                    ),
                    statusMessage = "Ready",
                    isTestingConnection = false,
                    isSyncingCalls = false,
                    pendingCalls = emptyList(),
                    onBack = {},
                    onSaveConfig = { _, _, _, _ -> },
                    onTestConnection = { _, _ -> },
                    onSyncCalls = { syncClicked = true },
                    onSendDecision = { _, _ -> },
                    onDialForwardingCode = { _, _ -> },
                    onShowMessage = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Cloud Voice Relay (HD)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cloud_relay_url_input").assertIsDisplayed()
        composeTestRule.onNode(
            hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        ).performScrollToNode(hasText("Sync Calls"))
        composeTestRule.onNodeWithTag("cloud_relay_sync_button").performClick()
        assertTrue(syncClicked)
        composeTestRule.onNode(
            hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        ).performScrollToNode(hasText("Copy Backend Setup Prompt"))
        composeTestRule.onNodeWithTag("cloud_relay_copy_prompt_button").assertIsDisplayed()
    }
}
