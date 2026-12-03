@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class)

package dev.pambudi.streaktok.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.ThemeColor

// Violet from the Global Dashboard Design System (GDDS): used when wallpaper colours are off or unavailable.
private val VioletLight = lightColorScheme(
    primary = Color(0xFF6B3FD4), onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DDFF), onPrimaryContainer = Color(0xFF23005C),
    secondary = Color(0xFF625B71), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8DEF8), onSecondaryContainer = Color(0xFF1E192B),
    tertiary = Color(0xFF7E5260), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD9E3), onTertiaryContainer = Color(0xFF31101D),
    background = Color(0xFFFDF7FF), onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFDF7FF), onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFE7E0EB), onSurfaceVariant = Color(0xFF49454F),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF7F2FA),
    surfaceContainer = Color(0xFFF3EDF7), surfaceContainerHigh = Color(0xFFECE6F0),
    surfaceContainerHighest = Color(0xFFE6E0E9),
    outline = Color(0xFF7A757F), outlineVariant = Color(0xFFCAC4D0),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(0xFF322F35), inverseOnSurface = Color(0xFFF5EFF7), inversePrimary = Color(0xFFD0BCFF),
)

private val VioletDark = darkColorScheme(
    primary = Color(0xFFD0BCFF), onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF5227B8), onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFCCC2DC), onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458), onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFEFB8C8), onTertiary = Color(0xFF492532),
    tertiaryContainer = Color(0xFF633B48), onTertiaryContainer = Color(0xFFFFD8E4),
    background = Color(0xFF141218), onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218), onSurface = Color(0xFFE6E0E9),
    surfaceVariant = Color(0xFF49454F), onSurfaceVariant = Color(0xFFCAC4D0),
    surfaceContainerLowest = Color(0xFF0F0D13), surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainer = Color(0xFF211F26), surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B),
    outline = Color(0xFF938F99), outlineVariant = Color(0xFF49454F),
    error = Color(0xFFF2B8B5), onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFF9DEDC),
    inverseSurface = Color(0xFFE6E0E9), inverseOnSurface = Color(0xFF322F35), inversePrimary = Color(0xFF6B3FD4),
)

/** Status colours for streak health; error red comes from the colour scheme. */
@Immutable
data class StatusColors(
    val good: Color, val onGood: Color, val goodContainer: Color, val onGoodContainer: Color,
    val warn: Color, val onWarn: Color, val warnContainer: Color, val onWarnContainer: Color,
)

private val LightStatus = StatusColors(
    good = Color(0xFF146C2E), onGood = Color.White, goodContainer = Color(0xFFC4EFCB), onGoodContainer = Color(0xFF002109),
    warn = Color(0xFF7A5900), onWarn = Color.White, warnContainer = Color(0xFFFFDF9C), onWarnContainer = Color(0xFF261A00),
)
private val DarkStatus = StatusColors(
    good = Color(0xFF8DD99A), onGood = Color(0xFF003914), goodContainer = Color(0xFF0B5222), onGoodContainer = Color(0xFFC4EFCB),
    warn = Color(0xFFF2C14B), onWarn = Color(0xFF402D00), warnContainer = Color(0xFF5C4300), onWarnContainer = Color(0xFFFFDF9C),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

private fun figtree(weight: Int) = Font(
    R.font.figtree,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Figtree = FontFamily(figtree(400), figtree(500), figtree(600), figtree(700), figtree(800))

private fun TextStyle.figtree() = copy(fontFamily = Figtree)

private val AppTypography = Typography().run {
    Typography(
        displayLarge = displayLarge.figtree(), displayMedium = displayMedium.figtree(), displaySmall = displaySmall.figtree(),
        headlineLarge = headlineLarge.figtree(), headlineMedium = headlineMedium.figtree(), headlineSmall = headlineSmall.figtree(),
        titleLarge = titleLarge.figtree(), titleMedium = titleMedium.figtree(), titleSmall = titleSmall.figtree(),
        bodyLarge = bodyLarge.figtree(), bodyMedium = bodyMedium.figtree(), bodySmall = bodySmall.figtree(),
        labelLarge = labelLarge.figtree(), labelMedium = labelMedium.figtree(), labelSmall = labelSmall.figtree(),
    )
}

@Composable
fun StreakTokTheme(themeColor: ThemeColor, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme: ColorScheme = when {
        themeColor == ThemeColor.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> VioletDark
        else -> VioletLight
    }
    CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = AppTypography,
            content = content,
        )
    }
}
