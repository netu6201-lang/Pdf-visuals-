package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkArchivalColorScheme = darkColorScheme(
    primary = AntiqueBrass,
    onPrimary = OnAntiqueBrass,
    primaryContainer = AntiqueBrassContainer,
    onPrimaryContainer = AntiqueBrassBright,
    secondary = ArchivalCrimson,
    onSecondary = OnArchivalCrimson,
    secondaryContainer = ArchivalCrimsonContainer,
    onSecondaryContainer = Color(0xFFF6B5B5),
    tertiary = EpistemicFactGreen,
    onTertiary = Color(0xFF0A1D12),
    background = CharcoalBackground,
    onBackground = ParchmentInk,
    surface = CharcoalSurface,
    onSurface = ParchmentInk,
    surfaceVariant = CharcoalSurfaceElevated,
    onSurfaceVariant = PewterSecondary,
    surfaceContainerLowest = CharcoalBackground,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurfaceElevated,
    surfaceContainerHigh = CharcoalSurfaceHigh,
    outline = CharcoalOutline,
    outlineVariant = CharcoalOutlineSubtle,
    error = ArchivalCrimsonSoft,
    onError = OnArchivalCrimson
)

private val LightParchmentColorScheme = lightColorScheme(
    primary = BurnishedBronze,
    onPrimary = Color.White,
    primaryContainer = BurnishedBronzeContainer,
    onPrimaryContainer = Color(0xFF332106),
    secondary = WaxSealCrimson,
    onSecondary = Color.White,
    secondaryContainer = WaxSealCrimsonContainer,
    onSecondaryContainer = Color(0xFF470D0D),
    tertiary = Color(0xFF2D6E49),
    onTertiary = Color.White,
    background = ParchmentBackground,
    onBackground = ObsidianInk,
    surface = ParchmentSurface,
    onSurface = ObsidianInk,
    surfaceVariant = ParchmentSurfaceElevated,
    onSurfaceVariant = WarmSlateInk,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = ParchmentSurface,
    surfaceContainer = ParchmentSurfaceElevated,
    surfaceContainerHigh = ParchmentSurfaceHigh,
    outline = ParchmentOutline,
    outlineVariant = Color(0xFFE3DACB),
    error = WaxSealCrimson,
    onError = Color.White
)

@Immutable
data class VisualArchiveExtendedColors(
    val corkboardSurface: Color,
    val corkboardGrid: Color,
    val explicitFact: Color,
    val aiInterpretation: Color,
    val uncertainWarning: Color,
    val connectedBadge: Color,
    val manualNoteSurface: Color,
    val isDark: Boolean
)

val LocalArchiveColors = staticCompositionLocalOf {
    VisualArchiveExtendedColors(
        corkboardSurface = CorkboardWalnut,
        corkboardGrid = CorkboardGridLine,
        explicitFact = EpistemicFactGreen,
        aiInterpretation = EpistemicInterpretationBrass,
        uncertainWarning = EpistemicUncertainAmber,
        connectedBadge = ConnectedTeal,
        manualNoteSurface = NodeManualNoteBg,
        isDark = true
    )
}

val VisualArchiveShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun VisualArchiveTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkArchivalColorScheme else LightParchmentColorScheme
    val extendedColors = if (darkTheme) {
        VisualArchiveExtendedColors(
            corkboardSurface = CorkboardWalnut,
            corkboardGrid = CorkboardGridLine,
            explicitFact = EpistemicFactGreen,
            aiInterpretation = EpistemicInterpretationBrass,
            uncertainWarning = EpistemicUncertainAmber,
            connectedBadge = ConnectedTeal,
            manualNoteSurface = NodeManualNoteBg,
            isDark = true
        )
    } else {
        VisualArchiveExtendedColors(
            corkboardSurface = Color(0xFF28211C),
            corkboardGrid = Color(0xFF3E342D),
            explicitFact = Color(0xFF2B6F4A),
            aiInterpretation = BurnishedBronze,
            uncertainWarning = Color(0xFFB3572F),
            connectedBadge = Color(0xFF277B5F),
            manualNoteSurface = NodeManualNoteBgLight,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalArchiveColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VisualArchiveTypography,
            shapes = VisualArchiveShapes,
            content = content
        )
    }
}
