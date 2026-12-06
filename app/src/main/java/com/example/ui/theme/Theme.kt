package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NexoraDarkColorScheme = darkColorScheme(
    primary = RoyalSapphireBright,
    onPrimary = Color.White,
    primaryContainer = RoyalSapphireDeep,
    onPrimaryContainer = TextPearl,
    secondary = BurnishedGold,
    onSecondary = ObsidianVoid,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = ChampagneGold,
    tertiary = EmeraldLive,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TextPearl,
    surface = ObsidianSurface,
    onSurface = TextPearl,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSilver,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = Color(0xFF232C44),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1F2740),
    error = CrimsonAlert,
    onError = Color.White
)

private val NexoraLightColorScheme = lightColorScheme(
    primary = DeepRoyalLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = DeepGoldLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    background = IvoryBackground,
    onBackground = InkDark,
    surface = IvorySurface,
    onSurface = InkDark,
    surfaceVariant = IvoryCard,
    onSurfaceVariant = InkSecondary,
    outline = IvoryBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = CrimsonAlert,
    onError = Color.White
)

val NexoraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun NexoraTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NexoraDarkColorScheme else NexoraLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = NexoraTypography,
        shapes = NexoraShapes,
        content = content
    )
}
