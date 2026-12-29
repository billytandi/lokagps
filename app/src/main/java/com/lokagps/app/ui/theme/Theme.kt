package com.lokagps.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

/** Brand + semantic colors that are not part of the Material color scheme. */
object Brand {
    val Blue = Color(0xFF0B63D6)
    val BlueBright = Color(0xFF1B7BF0)
    val Sky = Color(0xFF0EA5E9)
    val SkyLight = Color(0xFF7DD3FC)
    val Teal = Color(0xFF0E9384)
    val TealLight = Color(0xFF5FD6C8)
    val Coral = Color(0xFFE5484D)
    val Amber = Color(0xFFF59E0B)
    val AmberDark = Color(0xFFB45309)
    val Green = Color(0xFF16A34A)
    val GreenLight = Color(0xFF4ADE80)
    val Purple = Color(0xFF7C5CFA)

    // Map line colors (passed as hex strings to MapLibre).
    const val MapSelectedLine = "#1B7BF0"
    const val MapSelectedCasing = "#FFFFFF"
    const val MapAlternativeLine = "#0E9384"
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B5FD3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD7E6FF),
    onPrimaryContainer = Color(0xFF001C3F),
    secondary = Color(0xFF0B857A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC5F1EA),
    onSecondaryContainer = Color(0xFF00201D),
    tertiary = Color(0xFF0A7FC4),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDEBFF),
    onTertiaryContainer = Color(0xFF001E31),
    background = Color(0xFFF3F7FB),
    onBackground = Color(0xFF0B1B2B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0B1B2B),
    surfaceVariant = Color(0xFFE2EAF2),
    onSurfaceVariant = Color(0xFF44576B),
    outline = Color(0xFF6F8399),
    outlineVariant = Color(0xFFC4D1DE),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF1B2B3B),
    inverseOnSurface = Color(0xFFECF2F8),
    inversePrimary = Color(0xFFA9C8FF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA9C8FF),
    onPrimary = Color(0xFF003064),
    primaryContainer = Color(0xFF0C4A94),
    onPrimaryContainer = Color(0xFFD7E6FF),
    secondary = Color(0xFF6FD9CD),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF005049),
    onSecondaryContainer = Color(0xFFC5F1EA),
    tertiary = Color(0xFF7DD3FC),
    onTertiary = Color(0xFF00344F),
    tertiaryContainer = Color(0xFF0B4C6B),
    onTertiaryContainer = Color(0xFFCDEBFF),
    background = Color(0xFF081420),
    onBackground = Color(0xFFE1E9F1),
    surface = Color(0xFF0D1B29),
    onSurface = Color(0xFFE1E9F1),
    surfaceVariant = Color(0xFF1A2B3D),
    onSurfaceVariant = Color(0xFFB4C4D4),
    outline = Color(0xFF8195A9),
    outlineVariant = Color(0xFF33475B),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE1E9F1),
    inverseOnSurface = Color(0xFF1B2B3B),
    inversePrimary = Color(0xFF0B5FD3),
)

private val LokaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val LokaTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp),
        bodyMedium = base.bodyMedium.copy(lineHeight = 20.sp),
    )
}

@Composable
fun LokaGpsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = LokaTypography,
        shapes = LokaShapes,
        content = content,
    )
}
