package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AppLanguage
import com.example.ui.components.AcousticPulseOrb
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.components.StatusDot
import com.example.ui.components.TranscriptBubble
import com.example.ui.components.UrgencyBadge
import com.example.ui.theme.BlockCrimson
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.PhoneNumberTextStyle
import com.example.ui.theme.TealBright
import com.example.ui.theme.TealGlow
import com.example.viewmodel.ActiveScreeningSession
import com.example.viewmodel.CallerScenarioPreset

@Composable
fun ScreeningConsoleScreen(
    session: ActiveScreeningSession,
    isSpeaking: Boolean,
    isListening: Boolean,
    partialTranscript: String,
    voiceError: String?,
    voiceFallbackNotice: String?,
    availableVoicePacks: Map<String, Boolean>,
    presets: List<CallerScenarioPreset>,
    onSendMessage: (String) -> Unit,
    onStartVoiceInput: () -> Unit,
    onStopVoiceInput: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSelectMicLanguage: (AppLanguage) -> Unit,
    onShowDecisionPopup: () -> Unit,
    onConnect: () -> Unit,
    onDeclineAndBlock: () -> Unit,
    onDismissPopup: () -> Unit,
    onReplayPopupVoice: () -> Unit,
    onClose: () -> Unit,
    onClearVoiceError: () -> Unit,
    onClearVoiceFallbackNotice: () -> Unit,
    onPermissionRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    var draftMessage by remember { mutableStateOf("") }
    var showMicLangSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    if (showMicLangSheet) {
        LanguagePickerSheet(
            title = "Caller Mic Language",
            subtitle = "Choose the speech recognition language for live caller voice input.",
            languages = AppLanguage.entries,
            selectedLanguage = session.micLanguage,
            availableVoicePacks = availableVoicePacks,
            onSelect = onSelectMicLanguage,
            onDismiss = { showMicLangSheet = false }
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onPermissionRefresh()
        if (granted) {
            onStartVoiceInput()
        }
    }

    LaunchedEffect(session.transcript.size, session.isThinking) {
        if (session.transcript.isNotEmpty()) {
            listState.animateScrollToItem(session.transcript.lastIndex)
        }
    }

    if (session.showDecisionPopup) {
        DecisionPopupDialog(
            session = session,
            isSpeaking = isSpeaking,
            onReplayVoice = onReplayPopupVoice,
            onStopVoice = onStopSpeaking,
            onConnect = onConnect,
            onDeclineAndBlock = onDeclineAndBlock,
            onDismiss = onDismissPopup
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Executive Dark Header Bar
            Surface(
                color = MidnightNavy,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AcousticPulseOrb(
                                isAnimated = isSpeaking || isListening || session.isThinking,
                                ringColor = if (isListening) BlockCrimson else TealBright,
                                orbSize = 44.dp
                            )
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StatusDot(
                                        color = if (isListening) BlockCrimson else TealGlow,
                                        isPulsing = true
                                    )
                                    Text(
                                        text = when {
                                            session.isClosingWithCallback -> "SENDING CALLBACK REPLY"
                                            session.isThinking -> "ANALYZING CALL..."
                                            isListening -> "LISTENING TO CALLER"
                                            isSpeaking -> "ASSISTANT SPEAKING"
                                            session.autoAnsweredLiveCall -> "AUTO-ANSWERED LIVE CALL"
                                            else -> "LIVE SCREENING"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TealGlow,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = session.phoneNumber,
                                    style = PhoneNumberTextStyle,
                                    color = CrispWhite
                                )
                            }
                        }

                        Row {
                            if (isSpeaking) {
                                IconButton(
                                    onClick = onStopSpeaking,
                                    modifier = Modifier.testTag("screening_mute_tts_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = "Stop assistant voice",
                                        tint = TealGlow
                                    )
                                }
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("screening_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close screening",
                                    tint = CrispWhite
                                )
                            }
                        }
                    }

                    // Live extracted summary strip
                    Surface(
                        color = CrispWhite.copy(alpha = 0.09f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildString {
                                        append(session.callerName)
                                        if (session.organization.isNotBlank()) {
                                            append(" · ${session.organization}")
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CrispWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = session.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrispWhite.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Caller: ${session.detectedLanguageName}  •  Brief: ${session.briefLanguage.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealGlow.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            UrgencyBadge(urgency = session.urgency)
                        }
                    }
                }
            }

            // Transparent AI Error Banner
            AnimatedVisibility(visible = session.errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = session.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Voice Input Error Banner
            AnimatedVisibility(visible = voiceError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = voiceError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearVoiceError) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Voice Pack Fallback Notice Banner
            AnimatedVisibility(visible = voiceFallbackNotice != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = voiceFallbackNotice.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearVoiceFallbackNotice) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss notice",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Live Transcript Stream
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(session.transcript) { message ->
                    TranscriptBubble(message = message)
                }

                if (session.isThinking) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(start = 6.dp, top = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "CallGuard is replying...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (isListening && partialTranscript.isNotBlank()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "Hearing: \"$partialTranscript\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Composer + Quick Caller Replies + Manual Decision Popup Button
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Quick caller lines & live mic language switcher
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            AssistChip(
                                onClick = { showMicLangSheet = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Language,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (session.micLanguage == AppLanguage.AUTO) {
                                            "Mic: Auto"
                                        } else {
                                            "Mic: ${session.micLanguage.displayName}"
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("screening_mic_lang_chip")
                            )
                        }
                        items(presets) { preset ->
                            AssistChip(
                                onClick = { onSendMessage(preset.sampleUtterance) },
                                enabled = !session.isThinking && !session.isClosingWithCallback,
                                label = { Text("Caller: ${preset.label}") },
                                modifier = Modifier.testTag("caller_chip_${preset.label.lowercase().replace(" ", "_")}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledIconButton(
                            onClick = {
                                if (isListening) {
                                    onStopVoiceInput()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        onStartVoiceInput()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (isListening) BlockCrimson else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (isListening) CrispWhite else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("screening_mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isListening) "Stop listening" else "Speak as caller"
                            )
                        }

                        OutlinedTextField(
                            value = draftMessage,
                            onValueChange = { draftMessage = it },
                            placeholder = { Text("Type what the caller says...") },
                            singleLine = true,
                            enabled = !session.isClosingWithCallback,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("screening_message_input")
                        )

                        FilledIconButton(
                            onClick = {
                                if (draftMessage.isNotBlank()) {
                                    onSendMessage(draftMessage)
                                    draftMessage = ""
                                }
                            },
                            enabled = draftMessage.isNotBlank() && !session.isThinking && !session.isClosingWithCallback,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("screening_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send caller message"
                            )
                        }
                    }

                    Button(
                        onClick = onShowDecisionPopup,
                        enabled = !session.isClosingWithCallback,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("show_decision_popup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Voice Brief Popup (Connect / Block)")
                    }
                }
            }
        }

        // Closing Overlay when Declining & Auto-Blocking
        if (session.isClosingWithCallback) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MidnightNavy.copy(alpha = 0.86f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.padding(28.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(BlockCrimson.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                tint = BlockCrimson,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = "Replying & Blocking",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Telling caller to call back later...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${session.phoneNumber} added to Blocked list",
                            style = MaterialTheme.typography.labelSmall,
                            color = BlockCrimson
                        )
                    }
                }
            }
        }
    }
}
