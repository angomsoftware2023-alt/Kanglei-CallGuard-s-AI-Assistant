package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShieldMoon
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AssistantSettings
import com.example.data.CallLogEntity
import com.example.data.CallOutcome
import com.example.ui.components.OutcomeBadge
import com.example.ui.components.StatusDot
import com.example.ui.components.formatCallDuration
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.BlockCrimson
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.InactiveHeroDeep
import com.example.ui.theme.InactiveHeroSlate
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.PhoneNumberTextStyle
import com.example.ui.theme.SafeEmeraldBright
import com.example.ui.theme.TealBright
import com.example.ui.theme.TealGlow
import com.example.viewmodel.CallerScenarioPreset
import com.example.viewmodel.PermissionsSnapshot

@Composable
fun AssistantHomeScreen(
    settings: AssistantSettings,
    recentCalls: List<CallLogEntity>,
    blockedCount: Int,
    permissions: PermissionsSnapshot,
    presets: List<CallerScenarioPreset>,
    onToggleActive: (Boolean) -> Unit,
    onStartScreening: (String) -> Unit,
    onOpenCallLog: (CallLogEntity) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var customNumber by remember { mutableStateOf("+1 (555) 239-8841") }

    val connectedCount = remember(recentCalls) {
        recentCalls.count { it.outcome == CallOutcome.CONNECTED.name }
    }
    val screenedCount = recentCalls.size
    val needsSetup = !permissions.hasDialerRole ||
        !permissions.hasAnswerCallsPermission ||
        !permissions.hasReadPhoneStatePermission ||
        !permissions.hasNotificationPermission ||
        !permissions.hasMicPermission ||
        !permissions.hasFullScreenIntentPermission

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header Row with Kanglei CallGuard Logo
        item {
            val logoPreview = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_kanglei_logo)
            } else {
                null
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenAbout)
                        .testTag("home_logo_button")
                ) {
                    Surface(
                        color = CrispWhite,
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = 1.dp
                    ) {
                        AsyncImage(
                            model = R.drawable.img_kanglei_logo,
                            contentDescription = "Kanglei CallGuard logo",
                            placeholder = logoPreview,
                            error = logoPreview,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(46.dp)
                                .aspectRatio(3f / 2f)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "by Tiny Tots Harmony",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (settings.isActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onToggleActive(!settings.isActive) }
                        .testTag("status_pill_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        StatusDot(
                            color = if (settings.isActive) TealBright else MaterialTheme.colorScheme.onSurfaceVariant,
                            isPulsing = settings.isActive
                        )
                        Text(
                            text = if (settings.isActive) "ACTIVE" else "INACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (settings.isActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        // Hero Active / Inactive Screening Control Card
        item {
            ActiveHeroCard(
                isActive = settings.isActive,
                ownerName = settings.ownerName,
                onToggleActive = onToggleActive
            )
        }

        // Compact 3-Column Metrics Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "Screened",
                    value = screenedCount.toString(),
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = {},
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Connected",
                    value = connectedCount.toString(),
                    accentColor = SafeEmeraldBright,
                    onClick = {},
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Blocked",
                    value = blockedCount.toString(),
                    accentColor = BlockCrimson,
                    onClick = onOpenBlocked,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Setup Readiness Nudge (compact, dismisses automatically once granted)
        if (needsSetup) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSettings)
                        .testTag("setup_permissions_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (!permissions.hasDialerRole) "Set CallGuard as Default Phone app" else "Complete auto-pickup setup",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Grant Default Phone role & permissions so unlisted calls auto-answer on Android 10–16.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open Settings",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Screen Unlisted Call Action Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.action_screen_unlisted),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Starts in ${settings.openingGreetingLanguage.displayName} · Auto-detects replies",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customNumber,
                        onValueChange = { customNumber = it },
                        label = { Text("Unlisted Caller Number") },
                        singleLine = true,
                        textStyle = PhoneNumberTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.CallReceived,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("screening_phone_input")
                    )

                    Button(
                        onClick = { onStartScreening(customNumber) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("start_screening_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Pick Up & Screen Call",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Text(
                        text = "Quick test numbers",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(presets) { preset ->
                            FilledTonalButton(
                                onClick = {
                                    customNumber = preset.phoneNumber
                                    onStartScreening(preset.phoneNumber)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("preset_${preset.label.lowercase().replace(" ", "_")}")
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Screened Calls Section Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Screening Log",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (blockedCount > 0) {
                    TextButton(
                        onClick = onOpenBlocked,
                        modifier = Modifier.testTag("view_blocked_link")
                    ) {
                        Text("View Blocked ($blockedCount)")
                    }
                }
            }
        }

        if (recentCalls.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_logs_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.empty_logs_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(recentCalls, key = { it.id }) { log ->
                CallLogCard(
                    log = log,
                    onClick = { onOpenCallLog(log) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ActiveHeroCard(
    isActive: Boolean,
    ownerName: String,
    onToggleActive: (Boolean) -> Unit
) {
    val overlayColor by animateColorAsState(
        targetValue = if (isActive) MidnightNavy.copy(alpha = 0.62f) else InactiveHeroDeep.copy(alpha = 0.9f),
        animationSpec = tween(durationMillis = 280),
        label = "hero_overlay"
    )
    val baseColor by animateColorAsState(
        targetValue = if (isActive) MidnightNavy else InactiveHeroSlate,
        animationSpec = tween(durationMillis = 280),
        label = "hero_base"
    )
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_loktak_sangai_landscape)
    } else {
        null
    }

    Card(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 6.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(baseColor)
        ) {
            AsyncImage(
                model = R.drawable.img_loktak_sangai_landscape,
                contentDescription = "Loktak Lake sunrise and Sangai deer mascot banner",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(if (isActive) 0.95f else 0.18f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                overlayColor,
                                MidnightNavy.copy(alpha = if (isActive) 0.48f else 0.85f),
                                overlayColor
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isActive) TealBright.copy(alpha = 0.28f)
                                    else Color.White.copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isActive) Icons.Rounded.Shield else Icons.Rounded.ShieldMoon,
                                contentDescription = if (isActive) "Shield Active" else "Shield Inactive",
                                tint = if (isActive) TealGlow else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isActive) {
                                    stringResource(R.string.status_active_title)
                                } else {
                                    stringResource(R.string.status_inactive_title)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = CrispWhite
                            )
                            Text(
                                text = if (isActive) {
                                    "Answering unlisted calls for $ownerName"
                                } else {
                                    stringResource(R.string.status_inactive_subtitle)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = CrispWhite.copy(alpha = 0.9f)
                            )
                        }
                    }

                    Switch(
                        checked = isActive,
                        onCheckedChange = onToggleActive,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MidnightNavy,
                            checkedTrackColor = TealBright,
                            uncheckedThumbColor = Color.White.copy(alpha = 0.9f),
                            uncheckedTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.testTag("active_toggle_switch")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MidnightNavy.copy(alpha = if (isActive) 0.56f else 0.35f)
                ) {
                    Text(
                        text = if (isActive) {
                            "Unlisted callers are greeted politely, asked why they're calling, and summarized aloud before you decide."
                        } else {
                            "Protection is paused. Toggle Active anytime to resume automatic screening and voice summaries."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = CrispWhite.copy(alpha = 0.92f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MidnightNavy.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "Loktak Lake · Sangai · Manipur",
                            style = MaterialTheme.typography.labelSmall,
                            color = TealGlow,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CallLogCard(
    log: CallLogEntity,
    onClick: () -> Unit
) {
    val outcome = CallOutcome.fromString(log.outcome)
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("call_log_item_${log.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = log.callerName.ifBlank { "Unknown Caller" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    OutcomeBadge(outcome = outcome)
                }
                Text(
                    text = log.phoneNumber,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = log.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formatRelativeTime(log.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (log.durationSeconds > 0) {
                    Text(
                        text = formatCallDuration(log.durationSeconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
