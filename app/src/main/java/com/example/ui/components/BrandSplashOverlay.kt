package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.TealGlow
import kotlinx.coroutines.delay

@Composable
fun BrandSplashOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(visible) {
        if (visible) {
            delay(2_000L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 420)),
        modifier = modifier
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .testTag("brand_splash_overlay")
        ) {
            val isLandscape = maxWidth > maxHeight
            val bgModel = if (isLandscape) {
                R.drawable.img_loktak_sangai_landscape
            } else {
                R.drawable.img_loktak_sangai_portrait
            }
            val bgPreview = if (LocalInspectionMode.current) painterResource(bgModel) else null
            val logoPreview = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_kanglei_logo)
            } else {
                null
            }

            // Full-bleed orientation-aware Loktak Lake & Sangai Deer backdrop
            AsyncImage(
                model = bgModel,
                contentDescription = "Loktak Lake and Sangai deer mascot backdrop",
                placeholder = bgPreview,
                error = bgPreview,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Subtle sky/bottom legibility gradient preserving the Sangai & sunset glow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MidnightNavy.copy(alpha = 0.56f),
                                Color.Transparent,
                                MidnightNavy.copy(alpha = 0.12f),
                                MidnightNavy.copy(alpha = 0.68f)
                            )
                        )
                    )
            )

            if (isLandscape) {
                // Balanced wide/tablet composition
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 36.dp, vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.weight(0.45f))
                    Column(
                        modifier = Modifier
                            .weight(0.55f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        SplashBrandCard(logoPreview = logoPreview, isCompact = true)
                        Spacer(modifier = Modifier.height(14.dp))
                        OriginBadge(text = "Manipur, India · Tap to continue")
                    }
                }
            } else {
                // Portrait phone composition — Sangai deer & pink lotuses shine clearly in the lower-mid frame
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    SplashBrandCard(logoPreview = logoPreview, isCompact = false)
                    OriginBadge(text = "Manipur, India · Tap to continue")
                }
            }
        }
    }
}

@Composable
private fun SplashBrandCard(
    logoPreview: androidx.compose.ui.graphics.painter.Painter?,
    isCompact: Boolean
) {
    Surface(
        color = CrispWhite.copy(alpha = 0.94f),
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 10.dp,
        modifier = Modifier.widthIn(max = if (isCompact) 340.dp else 300.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_kanglei_logo,
                contentDescription = "Kanglei CallGuard by Tiny Tots Harmony",
                placeholder = logoPreview,
                error = logoPreview,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 2f)
            )
            Text(
                text = "Tiny Tots Harmony · Learn • Play • Grow Together",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MidnightNavy,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun OriginBadge(text: String) {
    Surface(
        color = Color(0xFFD6249F).copy(alpha = 0.92f),
        shape = RoundedCornerShape(999.dp),
        shadowElevation = 6.dp
    ) {
        Surface(
            color = MidnightNavy.copy(alpha = 0.84f),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.padding(2.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = TealGlow,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }
    }
}
