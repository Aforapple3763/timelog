package com.timelog.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.timelog.R
import com.timelog.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F3A5F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E3FF),
    onPrimaryContainer = Color(0xFF001B3D),
    secondary = Color(0xFF8A5A00),
    secondaryContainer = Color(0xFFFFDEA8),
    onSecondaryContainer = Color(0xFF2B1700),
    tertiary = Color(0xFF00696E),
    tertiaryContainer = Color(0xFF9CF0F5),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA7C8FF),
    onPrimary = Color(0xFF003062),
    primaryContainer = Color(0xFF1F3A5F),
    onPrimaryContainer = Color(0xFFD5E3FF),
    secondary = Color(0xFFFFC857),
    secondaryContainer = Color(0xFF6A4400),
    onSecondaryContainer = Color(0xFFFFDEA8),
    tertiary = Color(0xFF80D4D9),
    tertiaryContainer = Color(0xFF004F53),
)

/** Palette offered when creating tags. */
val TagPalette: List<Color> = listOf(
    Color(0xFFE57373), Color(0xFFFFB74D), Color(0xFFFFD54F), Color(0xFF81C784),
    Color(0xFF4DB6AC), Color(0xFF64B5F6), Color(0xFF9575CD), Color(0xFFF06292),
    Color(0xFF90A4AE),
)

/** Google Sans Code (Google's official monospace typeface), bundled offline as a variable font. */
@OptIn(ExperimentalTextApi::class)
val GoogleSansCode = FontFamily(
    Font(
        R.font.google_sans_code,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        R.font.google_sans_code,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        R.font.google_sans_code,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        R.font.google_sans_code,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
    Font(
        R.font.google_sans_code_italic,
        weight = FontWeight.Normal,
        style = FontStyle.Italic,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
)

private val BaseTypography = Typography()
val TimeLogTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = GoogleSansCode),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = GoogleSansCode),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = GoogleSansCode),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = GoogleSansCode),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = GoogleSansCode),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = GoogleSansCode),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = GoogleSansCode),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = GoogleSansCode),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = GoogleSansCode),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = GoogleSansCode),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = GoogleSansCode),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = GoogleSansCode),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = GoogleSansCode),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = GoogleSansCode),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = GoogleSansCode),
)

@Composable
fun TimeLogTheme(themeMode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, typography = TimeLogTypography, content = content)
}
