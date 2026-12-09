package com.story.studio.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = SaffronGold,
    onPrimary = OnSaffronGold,
    primaryContainer = SaffronGoldContainer,
    onPrimaryContainer = SaffronGold,
    secondary = JadeTeal,
    onSecondary = StudioObsidian,
    secondaryContainer = JadeTealContainer,
    onSecondaryContainer = JadeTeal,
    tertiary = WarmRose,
    onTertiary = StudioObsidian,
    tertiaryContainer = WarmRoseContainer,
    onTertiaryContainer = WarmRose,
    background = StudioObsidian,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = StudioBorder,
    outlineVariant = StudioSurfaceHighlight,
    error = ErrorRed,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorRed,
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun BengaliStoryStudioTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content,
    )
}
