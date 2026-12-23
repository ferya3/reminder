package ir.daroyar.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import ir.daroyar.app.R

private val Vazir = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

private val Light = lightColorScheme(
    primary = Color(0xFF0F766E), onPrimary = Color.White,
    primaryContainer = Color(0xFFCBEDE7), onPrimaryContainer = Color(0xFF05403B),
    secondary = Color(0xFF4A635F), secondaryContainer = Color(0xFFD9ECE8), onSecondaryContainer = Color(0xFF17322E),
    tertiary = Color(0xFFB45309), tertiaryContainer = Color(0xFFFDE8C8), onTertiaryContainer = Color(0xFF5C2A04),
    background = Color(0xFFF5F8F7), onBackground = Color(0xFF16211F),
    surface = Color(0xFFF5F8F7), onSurface = Color(0xFF16211F), onSurfaceVariant = Color(0xFF52625F),
    surfaceVariant = Color(0xFFE2EAE8), surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDF3F1), surfaceContainerHigh = Color(0xFFE8EFED), surfaceContainerHighest = Color(0xFFE2EAE8),
    outline = Color(0xFF7A8A87), outlineVariant = Color(0xFFCBD6D3),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFBE1DF), onErrorContainer = Color(0xFF5F1410),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF6FD3C7), onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF11504A), onPrimaryContainer = Color(0xFFC4F1EA),
    secondary = Color(0xFFB1CCC7), secondaryContainer = Color(0xFF28403C), onSecondaryContainer = Color(0xFFD2E9E4),
    tertiary = Color(0xFFF6B565), tertiaryContainer = Color(0xFF5A3708), onTertiaryContainer = Color(0xFFFFE3BE),
    background = Color(0xFF0F1514), onBackground = Color(0xFFE0E7E5),
    surface = Color(0xFF0F1514), onSurface = Color(0xFFE0E7E5), onSurfaceVariant = Color(0xFFAABAB6),
    surfaceVariant = Color(0xFF2B3634), surfaceContainerLowest = Color(0xFF0B100F), surfaceContainerLow = Color(0xFF18201F),
    surfaceContainer = Color(0xFF1B2422), surfaceContainerHigh = Color(0xFF232D2B), surfaceContainerHighest = Color(0xFF2B3634),
    outline = Color(0xFF82928E), outlineVariant = Color(0xFF3A4744),
    error = Color(0xFFF2B8B5), errorContainer = Color(0xFF6B1F1A), onErrorContainer = Color(0xFFFBE1DF),
)

private fun TextStyle.fa() = copy(fontFamily = Vazir)

private val Type = Typography().run {
    copy(
        displayLarge.fa(), displayMedium.fa(), displaySmall.fa(),
        headlineLarge.fa(), headlineMedium.fa().copy(fontWeight = FontWeight.Bold), headlineSmall.fa().copy(fontWeight = FontWeight.Bold),
        titleLarge.fa().copy(fontWeight = FontWeight.Bold), titleMedium.fa().copy(fontWeight = FontWeight.Bold), titleSmall.fa(),
        bodyLarge.fa(), bodyMedium.fa(), bodySmall.fa(),
        labelLarge.fa(), labelMedium.fa(), labelSmall.fa(),
    )
}

@Composable
fun isDark(theme: Int) = if (theme == 0) isSystemInDarkTheme() else theme == 2

/** The app is Persian whatever the phone's language, so it is always laid out right to left. */
@Composable
fun DaroyarTheme(theme: Int = 0, content: @Composable () -> Unit) {
    MaterialTheme(if (isDark(theme)) Dark else Light, typography = Type) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
}
