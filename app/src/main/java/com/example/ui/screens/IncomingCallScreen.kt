package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.service.TelecomCallSnapshot
import com.example.ui.components.AcousticPulseOrb
import com.example.ui.theme.BlockCrimson
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.PhoneNumberTextStyle
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TealGlow

@Composable
fun IncomingCallScreen(
    call: TelecomCallSnapshot,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onScreenWithAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(MidnightNavy, DeepSlate, MidnightNavy))
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = TealGlow.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (call.isSavedContact) "SAVED CONTACT CALLING" else "INCOMING CALL",
                        style = MaterialTheme.typography.labelSmall,
                        color = TealGlow,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = call.displayName.ifBlank { "Unknown Caller" },
                    style = MaterialTheme.typography.displaySmall,
                    color = CrispWhite
                )
                Text(
                    text = call.phoneNumber,
                    style = PhoneNumberTextStyle,
                    color = CrispWhite.copy(alpha = 0.78f)
                )
            }

            AcousticPulseOrb(
                isAnimated = true,
                ringColor = TealGlow,
                orbSize = 112.dp
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onScreenWithAi,
                    modifier = Modifier.testTag("incoming_screen_with_ai_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RecordVoiceOver,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Answer & Screen with AI")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onDecline,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(BlockCrimson)
                                .testTag("incoming_decline_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "Decline call",
                                tint = CrispWhite,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text("Decline", style = MaterialTheme.typography.labelLarge, color = CrispWhite)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onAnswer,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(SafeEmerald)
                                .testTag("incoming_answer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Answer call",
                                tint = CrispWhite,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text("Answer", style = MaterialTheme.typography.labelLarge, color = CrispWhite)
                    }
                }
            }
        }
    }
}
