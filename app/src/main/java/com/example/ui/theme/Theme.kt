package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ToonReelDarkColorScheme = darkColorScheme(
    primary = DirectorCoral,
    onPrimary = Color.White,
    primaryContainer = DirectorCoralSoft,
    onPrimaryContainer = Color(0xFFFFB4A1),
    secondary = ComicMarigold,
    onSecondary = ComicInk,
    secondaryContainer = ComicMarigoldSoft,
    onSecondaryContainer = Color(0xFFFFE599),
    tertiary = VoiceTeal,
    onTertiary = ComicInk,
    tertiaryContainer = VoiceTealSoft,
    onTertiaryContainer = Color(0xFF9DF6DF),
    background = StudioBackground,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioInkBlack,
    surfaceContainerLow = StudioBackground,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceElevated,
    surfaceContainerHighest = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = StudioError,
    onError = Color.White,
    errorContainer = StudioErrorSoft,
    onErrorContainer = Color(0xFFFFB4BE)
)

private val ToonReelShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ToonReelTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ToonReelDarkColorScheme,
        typography = Typography,
        shapes = ToonReelShapes,
        content = content
    )
}
