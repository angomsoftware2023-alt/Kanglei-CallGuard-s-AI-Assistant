package com.example.ui.screens

import android.Manifest
import android.app.role.RoleManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppLanguage
import com.example.data.AssistantSettings
import com.example.service.CallControlHelper
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.SafeEmerald
import com.example.viewmodel.PermissionsSnapshot
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AssistantSettings,
    permissions: PermissionsSnapshot,
    availableVoicePacks: Map<String, Boolean>,
    onToggleActive: (Boolean) -> Unit,
    onUpdateOwnerName: (String) -> Unit,
    onUpdateGreeting: (String) -> Unit,
    onUpdateCallbackReply: (String) -> Unit,
    onUpdateAutoSpeak: (Boolean) -> Unit,
    onUpdateVoiceSpeed: (Float) -> Unit,
    onUpdateScreenUnknownOnly: (Boolean) -> Unit,
    onUpdateAutoAnswerCalls: (Boolean) -> Unit,
    onUpdateAutoListenAfterGreeting: (Boolean) -> Unit,
    onUpdateOpeningGreetingLanguage: (AppLanguage) -> Unit,
    onUpdateAssistantLanguage: (AppLanguage) -> Unit,
    onUpdatePopupBriefLanguage: (AppLanguage) -> Unit,
    onTestVoice: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onOpenAbout: () -> Unit,
    debugLogCount: Int = 0,
    onOpenDebugLogs: () -> Unit = {},
    cloudRelayEnabled: Boolean = false,
    onOpenCloudRelay: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var ownerNameDraft by remember(settings.ownerName) { mutableStateOf(settings.ownerName) }
    var greetingDraft by remember(settings.greetingTemplate) { mutableStateOf(settings.greetingTemplate) }
    var callbackDraft by remember(settings.callbackReplyTemplate) { mutableStateOf(settings.callbackReplyTemplate) }
    var showOpeningLangSheet by remember { mutableStateOf(false) }
    var showCallerLangSheet by remember { mutableStateOf(false) }
    var showBriefLangSheet by remember { mutableStateOf(false) }

    if (showOpeningLangSheet) {
        LanguagePickerSheet(
            title = "Opening Greeting Language",
            subtitle = "The language the voice assistant starts speaking immediately after picking up an unlisted call.",
            languages = AppLanguage.briefLanguages,
            selectedLanguage = settings.openingGreetingLanguage,
            availableVoicePacks = availableVoicePacks,
            onSelect = onUpdateOpeningGreetingLanguage,
            onDismiss = { showOpeningLangSheet = false }
        )
    }

    if (showCallerLangSheet) {
        LanguagePickerSheet(
            title = "Caller Language Mode",
            subtitle = "Auto-Detect replies in whatever language the caller speaks (including Hindi & Manipuri).",
            languages = AppLanguage.entries,
            selectedLanguage = settings.assistantLanguage,
            availableVoicePacks = availableVoicePacks,
            onSelect = onUpdateAssistantLanguage,
            onDismiss = { showCallerLangSheet = false }
        )
    }

    if (showBriefLangSheet) {
        LanguagePickerSheet(
            title = "Popup Brief Language",
            subtitle = "Your spoken popup summary and saved call notes always use this language.",
            languages = AppLanguage.briefLanguages,
            selectedLanguage = settings.popupBriefLanguage,
            availableVoicePacks = availableVoicePacks,
            onSelect = onUpdatePopupBriefLanguage,
            onDismiss = { showBriefLangSheet = false }
        )
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { onRefreshPermissions() }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val contactsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val answerCallsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val fullScreenIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { onRefreshPermissions() }

    val dialerRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { onRefreshPermissions() }

    val readPhoneStateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val readCallLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val specialSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { onRefreshPermissions() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Assistant Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Configure protection mode, voice alerts, and Android call access",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Active / Inactive master toggle
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "CallGuard Protection",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (settings.isActive) "Active — screening unlisted calls" else "Inactive — calls pass straight through",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.isActive,
                            onCheckedChange = onToggleActive,
                            modifier = Modifier.testTag("settings_active_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Screen Unlisted Numbers Only",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Skip screening for saved contacts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.screenUnknownOnly,
                            onCheckedChange = onUpdateScreenUnknownOnly,
                            modifier = Modifier.testTag("settings_unknown_only_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Answer Unlisted Calls",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Automatically pick up unknown calls and start AI screening",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoAnswerCalls,
                            onCheckedChange = onUpdateAutoAnswerCalls,
                            modifier = Modifier.testTag("settings_auto_answer_switch")
                        )
                    }
                }
            }
        }

        // Language & Voice Locale Card
        item {
            val selectedOpening = settings.openingGreetingLanguage
            val selectedCaller = settings.assistantLanguage
            val selectedBrief = settings.popupBriefLanguage
            val openingVoiceReady = availableVoicePacks[selectedOpening.name] ?: false
            val callerVoiceReady = if (selectedCaller == AppLanguage.AUTO) true else (availableVoicePacks[selectedCaller.name] ?: false)
            val briefVoiceReady = availableVoicePacks[selectedBrief.name] ?: false

            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Language & Voice Locale",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showOpeningLangSheet = true }
                            .padding(vertical = 6.dp)
                            .testTag("settings_opening_language_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Opening Greeting Language",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Starts in ${selectedOpening.displayName} · ${selectedOpening.nativeLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Select opening greeting language",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showCallerLangSheet = true }
                            .padding(vertical = 6.dp)
                            .testTag("settings_caller_language_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Caller Conversation Language",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (selectedCaller == AppLanguage.AUTO) {
                                    "Auto-Detect (Hindi, Manipuri, English & more)"
                                } else {
                                    "${selectedCaller.displayName} · ${selectedCaller.nativeLabel}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Select caller language",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showBriefLangSheet = true }
                            .padding(vertical = 6.dp)
                            .testTag("settings_brief_language_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Popup Voice Brief Language",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${selectedBrief.displayName} · ${selectedBrief.nativeLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Select popup brief language",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!openingVoiceReady || !callerVoiceReady || !briefVoiceReady) {
                        androidx.compose.material3.Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "This device lacks a built-in voice pack for the selected language (common for Manipuri). AI & text replies still work seamlessly; voice playback falls back when unavailable.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Android OS Readiness Checks
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Android Call & Auto-Answer Readiness",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Live OS status checked directly from Android Telecom & permissions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onRefreshPermissions) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh status",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Check")
                        }
                    }

                    PermissionRow(
                        icon = Icons.Rounded.Phone,
                        title = "Default Phone App (ROLE_DIALER)",
                        subtitle = "Required on Android 10–16 so InCallService answers unlisted calls reliably",
                        granted = permissions.hasDialerRole,
                        actionLabel = "Fix / Grant",
                        onAction = {
                            val intent = CallControlHelper.createRequestDialerRoleIntent(context)
                                ?: CallControlHelper.createDefaultAppsSettingsIntent()
                            dialerRoleLauncher.launch(intent)
                        },
                        tag = "perm_dialer_role_button"
                    )

                    PermissionRow(
                        icon = Icons.Rounded.Shield,
                        title = "Caller ID & Spam App (ROLE_CALL_SCREENING)",
                        subtitle = "Optional early screening & repeat-block rejection before ringing",
                        granted = permissions.hasScreeningRole,
                        actionLabel = "Fix / Grant",
                        onAction = {
                            val intent = CallControlHelper.createRequestScreeningRoleIntent(context)
                                ?: CallControlHelper.createDefaultAppsSettingsIntent()
                            roleLauncher.launch(intent)
                        },
                        tag = "perm_role_button"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    PermissionRow(
                        icon = Icons.Rounded.PhoneInTalk,
                        title = "Phone State (READ_PHONE_STATE)",
                        subtitle = "Detects live call state changes accurately",
                        granted = permissions.hasReadPhoneStatePermission,
                        actionLabel = "Fix / Grant",
                        onAction = { readPhoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
                        tag = "perm_phone_state_button"
                    )

                    PermissionRow(
                        icon = Icons.Rounded.Call,
                        title = "Auto-Answer (ANSWER_PHONE_CALLS)",
                        subtitle = "Allows call answer/hang-up controls on Android 8+",
                        granted = permissions.hasAnswerCallsPermission,
                        actionLabel = "Fix / Grant",
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                answerCallsLauncher.launch(Manifest.permission.ANSWER_PHONE_CALLS)
                            }
                        },
                        tag = "perm_answer_calls_button"
                    )

                    PermissionRow(
                        icon = Icons.Rounded.History,
                        title = "Call Log (READ_CALL_LOG)",
                        subtitle = "Provides caller number metadata to Telecom services",
                        granted = permissions.hasReadCallLogPermission,
                        actionLabel = "Fix / Grant",
                        onAction = { readCallLogLauncher.launch(Manifest.permission.READ_CALL_LOG) },
                        tag = "perm_call_log_button"
                    )

                    PermissionRow(
                        icon = Icons.Rounded.Mic,
                        title = "Microphone (RECORD_AUDIO)",
                        subtitle = "Enables live caller speech recognition & Auto-Listen",
                        granted = permissions.hasMicPermission,
                        actionLabel = "Fix / Grant",
                        onAction = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        tag = "perm_mic_button"
                    )

                    PermissionRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Notifications (POST_NOTIFICATIONS)",
                        subtitle = "Displays incoming/ongoing call controls and alerts",
                        granted = permissions.hasNotificationPermission,
                        actionLabel = "Fix / Grant",
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        tag = "perm_notifications_button"
                    )

                    PermissionRow(
                        icon = Icons.Rounded.Contacts,
                        title = "Contacts (Optional)",
                        subtitle = "Recognizes saved contacts so they skip screening",
                        granted = permissions.hasContactsPermission,
                        actionLabel = "Fix / Grant",
                        onAction = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
                        tag = "perm_contacts_button"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        PermissionRow(
                            icon = Icons.Rounded.PhoneInTalk,
                            title = "Full-Screen Call Popup",
                            subtitle = "Android 14+ special access for locked-screen call UI",
                            granted = permissions.hasFullScreenIntentPermission,
                            actionLabel = "Fix / Grant",
                            onAction = {
                                fullScreenIntentLauncher.launch(
                                    CallControlHelper.createFullScreenIntentSettingsIntent(context)
                                )
                            },
                            tag = "perm_fullscreen_button"
                        )
                    }

                    PermissionRow(
                        icon = Icons.Rounded.Layers,
                        title = "Display Over Other Apps",
                        subtitle = "Helps show call controls reliably above other apps",
                        granted = permissions.hasOverlayPermission,
                        actionLabel = "Fix / Grant",
                        onAction = {
                            specialSettingsLauncher.launch(
                                CallControlHelper.createOverlaySettingsIntent(context)
                            )
                        },
                        tag = "perm_overlay_button"
                    )

                    PermissionRow(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = "Ignore Battery Optimizations",
                        subtitle = "Prevents Android from killing CallGuard while idle",
                        granted = permissions.hasBatteryOptimizationExemption,
                        actionLabel = "Fix / Grant",
                        onAction = {
                            specialSettingsLauncher.launch(
                                CallControlHelper.createBatteryOptimizationIntent(context)
                            )
                        },
                        tag = "perm_battery_button"
                    )

                    FilledTonalButton(
                        onClick = {
                            specialSettingsLauncher.launch(CallControlHelper.createAppInfoIntent(context))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_app_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsApplications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open App Info (Restricted Settings)")
                    }

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenCloudRelay)
                            .testTag("settings_cloud_relay_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cloud Voice Relay (HD Two-Way AI)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (cloudRelayEnabled) {
                                        "Enabled · Sync transcripts & forwarding codes"
                                    } else {
                                        "Not configured — Twilio / SIP / WebRTC forwarding"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Open Cloud Voice Relay",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenDebugLogs)
                            .testTag("settings_debug_log_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BugReport,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Call Debug Log ($debugLogCount events)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Inspect & copy live Telecom, Contact, auto-answer, TTS & mic logs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Open Call Debug Log",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    androidx.compose.material3.Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Note: CallGuard uses Android's official Telecom API to answer and hang up real incoming calls and switches to speakerphone for screening. Stock Android does not permit third-party apps to inject synthetic TTS audio directly into the cellular uplink stream.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // Voice Summary & Persona Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Voice Popup & Speed",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Speak Popup Summary",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Read out who is calling and why when the popup opens",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoSpeakPopup,
                            onCheckedChange = onUpdateAutoSpeak,
                            modifier = Modifier.testTag("settings_autospeak_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Listen After Greeting",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Automatically open the mic after each AI reply so the call proceeds hands-free",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoListenAfterGreeting,
                            onCheckedChange = onUpdateAutoListenAfterGreeting,
                            modifier = Modifier.testTag("settings_auto_listen_switch")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Assistant voice speed",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = String.format(Locale.US, "%.2fx", settings.voiceSpeed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.voiceSpeed,
                            onValueChange = onUpdateVoiceSpeed,
                            valueRange = 0.7f..1.5f
                        )
                    }

                    FilledTonalButton(
                        onClick = onTestVoice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_test_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test Assistant Voice")
                    }
                }
            }
        }

        // Greeting & Callback Scripts
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Assistant Scripts",
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(
                            onClick = {
                                greetingDraft = AssistantSettings.DEFAULT_GREETING_TEMPLATE
                                callbackDraft = AssistantSettings.DEFAULT_CALLBACK_TEMPLATE
                                onUpdateGreeting(AssistantSettings.DEFAULT_GREETING_TEMPLATE)
                                onUpdateCallbackReply(AssistantSettings.DEFAULT_CALLBACK_TEMPLATE)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }

                    OutlinedTextField(
                        value = ownerNameDraft,
                        onValueChange = {
                            ownerNameDraft = it
                            onUpdateOwnerName(it)
                        },
                        label = { Text("Your name (used for {name})") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_owner_name_input")
                    )

                    OutlinedTextField(
                        value = greetingDraft,
                        onValueChange = { greetingDraft = it },
                        label = { Text("Opening greeting") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_greeting_input")
                    )

                    OutlinedTextField(
                        value = callbackDraft,
                        onValueChange = { callbackDraft = it },
                        label = { Text("Decline & callback reply") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_callback_input")
                    )

                    Button(
                        onClick = {
                            onUpdateOwnerName(ownerNameDraft)
                            onUpdateGreeting(greetingDraft)
                            onUpdateCallbackReply(callbackDraft)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_save_scripts_button")
                    ) {
                        Text("Save Scripts")
                    }
                }
            }
        }

        // About Kanglei CallGuard Link Card
        item {
            val logoPreview = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_kanglei_logo)
            } else {
                null
            }
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onOpenAbout)
                    .testTag("settings_about_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    androidx.compose.material3.Surface(
                        color = CrispWhite,
                        shape = RoundedCornerShape(10.dp),
                        shadowElevation = 0.5.dp
                    ) {
                        AsyncImage(
                            model = R.drawable.img_kanglei_logo,
                            contentDescription = "Kanglei CallGuard logo",
                            placeholder = logoPreview,
                            error = logoPreview,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(42.dp)
                                .aspectRatio(3f / 2f)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "About Kanglei CallGuard",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Powered by Tiny Tots Harmony",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open About",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) SafeEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (granted) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Enabled",
                    tint = SafeEmerald,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Ready",
                    style = MaterialTheme.typography.labelSmall,
                    color = SafeEmerald,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            FilledTonalButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag(tag)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
