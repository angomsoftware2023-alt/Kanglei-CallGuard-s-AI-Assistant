package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.BlockCrimson
import com.example.ui.theme.BlockCrimsonContainer
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.OnBlockCrimsonContainer
import com.example.ui.theme.OnSafeEmeraldContainer
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SafeEmeraldContainer
import com.example.ui.theme.TealBright
import com.example.ui.theme.TealGlow

@Composable
fun AboutScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_kanglei_logo)
    } else {
        null
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("about_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Hero Logo Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = CrispWhite),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(
                        model = R.drawable.img_kanglei_logo,
                        contentDescription = "Kanglei CallGuard AI Assistant by Tiny Tots Harmony logo",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .aspectRatio(3f / 2f)
                            .testTag("about_logo_image")
                    )

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MidnightNavy
                    ) {
                        Text(
                            text = "Powered by Tiny Tots Harmony",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TealGlow,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    Text(
                        text = "About Kanglei CallGuard – AI Assistant",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MidnightNavy,
                        textAlign = TextAlign.Center
                    )

                    val introText = buildAnnotatedString {
                        append("Kanglei CallGuard is an intelligent AI-powered call screening assistant developed by ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append("Tiny Tots Harmony")
                        }
                        append(", powered by the AI service associated with ")
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Color(0xFF0D9488))) {
                            append("trueman007s@gmail.com")
                        }
                        append(". Designed to help you manage unwanted, unknown, and unlisted incoming calls, CallGuard brings smarter communication, privacy, and convenience to your smartphone.")
                    }
                    Text(
                        text = introText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF334155),
                        textAlign = TextAlign.Center
                    )

                    // Direct contact pill
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF1F5F9),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:trueman007s@gmail.com")
                                    putExtra(Intent.EXTRA_SUBJECT, "Kanglei CallGuard – Support")
                                }
                                try {
                                    context.startActivity(mailIntent)
                                } catch (_: Exception) {
                                }
                            }
                            .testTag("about_contact_email_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Email,
                                contentDescription = "Contact email",
                                tint = Color(0xFF0D9488),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "trueman007s@gmail.com",
                                style = MaterialTheme.typography.labelLarge,
                                color = MidnightNavy
                            )
                        }
                    }
                }
            }
        }

        // Smart AI Call Screening
        item {
            AboutSectionCard(
                icon = Icons.Rounded.Shield,
                title = "Smart AI Call Screening"
            ) {
                val body = buildAnnotatedString {
                    append("Take control of your incoming calls with a simple ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append("Active / Inactive")
                    }
                    append(" toggle directly from the Home screen. When activated, CallGuard helps screen unknown or unlisted callers through polite, AI-powered voice conversations, allowing you to understand the purpose of a call before deciding whether to accept or reject it.")
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Intelligent Call Decisions
        item {
            AboutSectionCard(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Intelligent Call Decisions"
            ) {
                Text(
                    text = "After screening, CallGuard presents a spoken decision notification with two options:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                DecisionInfoRow(
                    icon = Icons.Rounded.Call,
                    badgeBg = SafeEmeraldContainer,
                    badgeTint = SafeEmerald,
                    textColor = OnSafeEmeraldContainer,
                    label = "Connect",
                    description = "Allow the call to proceed."
                )
                Spacer(modifier = Modifier.height(6.dp))
                DecisionInfoRow(
                    icon = Icons.Rounded.Block,
                    badgeBg = BlockCrimsonContainer,
                    badgeTint = BlockCrimson,
                    textColor = OnBlockCrimsonContainer,
                    label = "Decline & Block",
                    description = "Reject the call and block the unwanted number."
                )
            }
        }

        // Detailed Blocked Call History
        item {
            AboutSectionCard(
                icon = Icons.Rounded.History,
                title = "Detailed Blocked Call History"
            ) {
                val lead = buildAnnotatedString {
                    append("The dedicated ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append("Blocked")
                    }
                    append(" tab provides detailed information about screened and blocked calls, including:")
                }
                Text(
                    text = lead,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                AboutBullet("Blocked phone number and call details.")
                AboutBullet("Reason for blocking.")
                AboutBullet("Urgency assessment.")
                AboutBullet("AI-generated voice summary.")
                AboutBullet("Full conversation transcript for reviewing what the caller said.")
            }
        }

        // Personalised Settings
        item {
            AboutSectionCard(
                icon = Icons.Rounded.Settings,
                title = "Personalised Settings"
            ) {
                Text(
                    text = "Customise your CallGuard experience through the Settings section:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                AboutBullet("Grant Android Call Screening role and required permissions.")
                AboutBullet("Configure your personalised AI greeting message.")
                AboutBullet("Customise automatic callback replies.")
                AboutBullet("Adjust AI voice speed.")
                AboutBullet("Manage call-screening preferences.")
            }
        }

        // Important Android Call-Screening Information
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Important Android Call-Screening Information",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = "For genuine incoming-call screening and blocking, CallGuard requires the appropriate Android Call Screening role and permissions. Android may handle repeat callers directly at the system level. However, third-party applications cannot directly inject audio into an active carrier call stream. Therefore, live two-way AI voice screening takes place inside the CallGuard screening console rather than being injected into an ordinary live telephone conversation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.92f)
                    )
                }
            }
        }

        // Our Mission & Closing Tagline
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(MidnightNavy, DeepSlate)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(TealBright.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = TealGlow,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "Our Mission",
                                style = MaterialTheme.typography.titleLarge,
                                color = CrispWhite
                            )
                        }
                        Text(
                            text = "At Tiny Tots Harmony, our goal is to make everyday technology smarter, safer, and easier to use. Kanglei CallGuard combines artificial intelligence with practical call management to help users stay informed, protect their privacy, and maintain control over their incoming communications.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrispWhite.copy(alpha = 0.88f)
                        )
                        Surface(
                            color = TealBright.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Kanglei CallGuard – Let AI Screen Your Calls, While You Stay in Control!",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TealGlow,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        // YouTube Channel Support Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("about_youtube_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Please Like And Subscribe my youtube channel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "@angomromisingh",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            val ytIntent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://youtube.com/@angomromisingh")
                            )
                            try {
                                context.startActivity(ytIntent)
                            } catch (_: Exception) {
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF0000),
                            contentColor = CrispWhite
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("about_youtube_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Open YouTube channel",
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Visit YouTube Channel",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun AboutSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun AboutBullet(text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DecisionInfoRow(
    icon: ImageVector,
    badgeBg: Color,
    badgeTint: Color,
    textColor: Color,
    label: String,
    description: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = badgeBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeTint,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.88f)
                )
            }
        }
    }
}
