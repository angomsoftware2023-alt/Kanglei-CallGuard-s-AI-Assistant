package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CallOutcome
import com.example.data.CallUrgency
import com.example.data.TranscriptMessage
import com.example.ui.theme.BlockCrimson
import com.example.ui.theme.BlockCrimsonContainer
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.OnBlockCrimsonContainer
import com.example.ui.theme.OnSafeEmeraldContainer
import com.example.ui.theme.OnUrgentAmberContainer
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SafeEmeraldContainer
import com.example.ui.theme.TealBright
import com.example.ui.theme.UrgentAmber
import com.example.ui.theme.UrgentAmberContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UrgencyBadge(
    urgency: CallUrgency,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (urgency) {
        CallUrgency.URGENT -> Triple(BlockCrimsonContainer, OnBlockCrimsonContainer, Icons.Rounded.Warning)
        CallUrgency.HIGH -> Triple(UrgentAmberContainer, OnUrgentAmberContainer, Icons.Rounded.ErrorOutline)
        CallUrgency.SPAM -> Triple(BlockCrimsonContainer, OnBlockCrimsonContainer, Icons.Rounded.Block)
        CallUrgency.NORMAL -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Icons.Rounded.Shield)
        CallUrgency.LOW -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Rounded.Shield)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = urgency.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun OutcomeBadge(
    outcome: CallOutcome,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (outcome) {
        CallOutcome.CONNECTED -> Triple(SafeEmeraldContainer, OnSafeEmeraldContainer, Icons.Rounded.CheckCircle)
        CallOutcome.BLOCKED -> Triple(BlockCrimsonContainer, OnBlockCrimsonContainer, Icons.Rounded.Block)
        CallOutcome.SCREENED -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Icons.Rounded.Shield)
        CallOutcome.MISSED -> Triple(UrgentAmberContainer, OnUrgentAmberContainer, Icons.Rounded.Call)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = outcome.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun AcousticPulseOrb(
    isAnimated: Boolean,
    ringColor: Color = TealBright,
    orbSize: Dp = 88.dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "acoustic_pulse")
    val pulseA by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_a"
    )
    val pulseB by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, delayMillis = 300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_b"
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_assistant_avatar)
    } else {
        null
    }

    Box(
        modifier = modifier.size(orbSize * 1.45f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = (size.minDimension / 2f)
            if (isAnimated) {
                drawCircle(
                    color = ringColor.copy(alpha = (1f - pulseA) * 0.48f),
                    radius = baseRadius * pulseA
                )
                drawCircle(
                    color = ringColor.copy(alpha = (1f - pulseB) * 0.34f),
                    radius = baseRadius * pulseB
                )
            } else {
                drawCircle(
                    color = ringColor.copy(alpha = 0.14f),
                    radius = baseRadius * 0.85f
                )
            }
        }
        Box(
            modifier = Modifier
                .size(orbSize)
                .clip(CircleShape)
                .background(MidnightNavy)
                .border(2.dp, ringColor.copy(alpha = if (isAnimated) 0.9f else 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = R.drawable.img_assistant_avatar,
                contentDescription = "CallGuard AI assistant emblem",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun TranscriptBubble(
    message: TranscriptMessage,
    modifier: Modifier = Modifier
) {
    val isAssistant = message.role == "assistant"
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isAssistant) Arrangement.Start else Arrangement.End
    ) {
        Column(
            horizontalAlignment = if (isAssistant) Alignment.Start else Alignment.End,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Text(
                text = if (isAssistant) "CallGuard Assistant" else "Unlisted Caller",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
            Surface(
                color = if (isAssistant) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                shape = RoundedCornerShape(
                    topStart = if (isAssistant) 6.dp else 18.dp,
                    topEnd = if (isAssistant) 18.dp else 6.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp
                ),
                tonalElevation = if (isAssistant) 1.dp else 0.dp
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isAssistant) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
fun StatusDot(
    color: Color,
    isPulsing: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "dot_pulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    Box(
        modifier = modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = if (isPulsing) alpha else 1f))
    )
}

fun formatRelativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown"
    val diffMs = System.currentTimeMillis() - timestamp
    val mins = diffMs / 60_000L
    return when {
        mins < 1 -> "Just now"
        mins < 60 -> "${mins}m ago"
        mins < 24 * 60 -> "${mins / 60}h ago"
        else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(timestamp))
    }
}

fun formatFullTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown"
    return SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault()).format(Date(timestamp))
}

fun formatCallDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
}
