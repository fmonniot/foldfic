package io.github.fmonniot.foldfic.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.fmonniot.foldfic.reader.Paper

private val Light = lightColorScheme(
    primary = Color(0xFF1C5A61),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE6E6),
    onPrimaryContainer = Color(0xFF0B2F34),
    secondary = Color(0xFF3A6266),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9E7E5),
    onSecondaryContainer = Color(0xFF143C41),
    tertiary = Color(0xFF7A5600),
    tertiaryContainer = Color(0xFFFFDEA0),
    onTertiaryContainer = Color(0xFF3A2800),
    background = Color(0xFFF5F8F7),
    onBackground = Color(0xFF17201F),
    surface = Color(0xFFF5F8F7),
    onSurface = Color(0xFF17201F),
    surfaceVariant = Color(0xFFDFE7E5),
    onSurfaceVariant = Color(0xFF475553),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEFF4F2),
    surfaceContainer = Color(0xFFE9EFED),
    surfaceContainerHigh = Color(0xFFE2EAE8),
    surfaceContainerHighest = Color(0xFFDCE5E3),
    outline = Color(0xFF74827F),
    outlineVariant = Color(0xFFC4D0CD),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF93CFD3),
    onPrimary = Color(0xFF06363B),
    primaryContainer = Color(0xFF1C5A61),
    onPrimaryContainer = Color(0xFFD5EFF0),
    secondary = Color(0xFFB1CCCE),
    onSecondary = Color(0xFF1C3437),
    secondaryContainer = Color(0xFF24474A),
    onSecondaryContainer = Color(0xFFD5EFF0),
    tertiary = Color(0xFFF0C267),
    tertiaryContainer = Color(0xFF5C4200),
    onTertiaryContainer = Color(0xFFFFDEA0),
    background = Color(0xFF101716),
    onBackground = Color(0xFFDFE6E4),
    surface = Color(0xFF101716),
    onSurface = Color(0xFFDFE6E4),
    surfaceVariant = Color(0xFF35413F),
    onSurfaceVariant = Color(0xFFB3C0BD),
    surfaceContainerLowest = Color(0xFF0B1110),
    surfaceContainerLow = Color(0xFF161E1D),
    surfaceContainer = Color(0xFF1A2322),
    surfaceContainerHigh = Color(0xFF232D2B),
    surfaceContainerHighest = Color(0xFF2D3836),
    outline = Color(0xFF7F8D8A),
    outlineVariant = Color(0xFF3B4745),
)

// Titles use the book face, everything operational uses the system one.
private val Type = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun FoldficTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)

data class PaperColors(val background: Color, val ink: Color, val faint: Color, val dark: Boolean)

fun Paper.colors(systemDark: Boolean): PaperColors = when (this) {
    Paper.AUTO -> (if (systemDark) Paper.DARK else Paper.LIGHT).colors(systemDark)
    Paper.LIGHT -> PaperColors(Color(0xFFFCFDFC), Color(0xFF1B2221), Color(0xFF62706D), dark = false)
    Paper.SEPIA -> PaperColors(Color(0xFFF3E7D0), Color(0xFF3B2E1E), Color(0xFF786545), dark = false)
    Paper.DARK -> PaperColors(Color(0xFF151B1A), Color(0xFFD0D8D5), Color(0xFF8A9895), dark = true)
    Paper.BLACK -> PaperColors(Color.Black, Color(0xFFBBC2C0), Color(0xFF7E8A87), dark = true)
}
