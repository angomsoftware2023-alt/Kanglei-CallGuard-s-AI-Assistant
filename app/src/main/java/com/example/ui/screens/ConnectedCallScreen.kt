package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.AcousticPulseOrb
import com.example.ui.components.formatCallDuration
import com.example.ui.theme.BlockCrimson
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.PhoneNumberTextStyle
import com.example.ui.theme.SafeEmeraldBright
import com.example.viewmodel.ActiveScreeningSession

@Composable
fun ConnectedCallScreen(
    session: ActiveScreeningSession,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit,
    onBlockAndHangUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onEndCall() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MidnightNavy, DeepSlate, MidnightNavy)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Status
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SafeEmeraldBright.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = "CALL CONNECTED",
                        style = MaterialTheme.typography.labelSmall,
                        color = SafeEmeraldBright,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = session.callerName.ifBlank { "Unknown Caller" },
                    style = MaterialTheme.typography.displaySmall,
                    color = CrispWhite
                )
                if (session.organization.isNotBlank()) {
                    Text(
                        text = session.organization,
                        style = MaterialTheme.typography.titleMedium,
                        color = CrispWhite.copy(alpha = 0.78f)
                    )
                }
                Text(
                    text = session.phoneNumber,
                    style = PhoneNumberTextStyle,
                    color = CrispWhite.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = formatCallDuration(session.connectedSeconds),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFamily
                    ),
                    color = SafeEmeraldBright
                )
            }

            // Center Orb & Reason Pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                AcousticPulseOrb(
                    isAnimated = !session.isMuted,
                    ringColor = SafeEmeraldBright,
                    orbSize = 106.dp
                )
                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "SCREENING REASON",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrispWhite.copy(alpha = 0.6f)
                        )
                        Text(
                            text = session.reason,
                            style = MaterialTheme.typography.bodyLarge,
                            color = CrispWhite
                        )
                    }
                }
            }

            // Call Controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleControl(
                        icon = if (session.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (session.isMuted) "Muted" else "Mute",
                        active = session.isMuted,
                        onClick = onToggleMute,
                        tag = "connected_mute_button"
                    )
                    CallCircleControl(
                        icon = if (session.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        label = "Speaker",
                        active = session.isSpeakerOn,
                        onClick = onToggleSpeaker,
                        tag = "connected_speaker_button"
                    )
                }

                Button(
                    onClick = onEndCall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlockCrimson,
                        contentColor = CrispWhite
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(58.dp)
                        .testTag("connected_end_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "End Call",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                TextButton(
                    onClick = onBlockAndHangUp,
                    modifier = Modifier.testTag("connected_block_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = CrispWhite.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "End & Block This Number",
                        color = CrispWhite.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CallCircleControl(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(if (active) CrispWhite else Color.White.copy(alpha = 0.14f))
                .testTag(tag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MidnightNavy else CrispWhite,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = CrispWhite.copy(alpha = 0.85f)
        )
    }
}
