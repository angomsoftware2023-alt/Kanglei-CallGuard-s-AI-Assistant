package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = TealBright,
    onPrimary = MidnightNavy,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = OnTealContainerDark,
    secondary = Color(0xFF94A3B8),
    onSecondary = MidnightNavy,
    secondaryContainer = DarkSurfaceHigh,
    onSecondaryContainer = InkLight,
    tertiary = UrgentAmberBright,
    onTertiary = MidnightNavy,
    tertiaryContainer = UrgentAmberDarkContainer,
    onTertiaryContainer = UrgentAmberContainer,
    error = BlockCrimsonBright,
    onError = MidnightNavy,
    errorContainer = BlockCrimsonDarkContainer,
    onErrorContainer = BlockCrimsonContainer,
    background = DarkBackground,
    onBackground = InkLight,
    surface = DarkSurface,
    onSurface = InkLight,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = InkLightMuted,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1F3347),
)

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = CrispWhite,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = OnTealContainerLight,
    secondary = MidnightNavy,
    onSecondary = CrispWhite,
    secondaryContainer = SoftSurfaceVariant,
    onSecondaryContainer = InkDark,
    tertiary = UrgentAmber,
    onTertiary = CrispWhite,
    tertiaryContainer = UrgentAmberContainer,
    onTertiaryContainer = OnUrgentAmberContainer,
    error = BlockCrimson,
    onError = CrispWhite,
    errorContainer = BlockCrimsonContainer,
    onErrorContainer = OnBlockCrimsonContainer,
    background = MistBackground,
    onBackground = InkDark,
    surface = CrispWhite,
    onSurface = InkDark,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = SubtleOutline,
    outlineVariant = DividerLight,
)

val CallGuardShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CallGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Use intentional executive teal & midnight palette consistently rather than overriding with random wallpaper hues
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CallGuardTypography,
        shapes = CallGuardShapes,
        content = content
    )
}
