package com.watchdrift.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Hodinarska paleta: hluboka modr (cifernik) + mosaz (strojek) + patina.

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F4A68),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD4E3F8),
    onPrimaryContainer = Color(0xFF0A1D33),
    secondary = Color(0xFF8A6D3B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2E1BF),
    onSecondaryContainer = Color(0xFF2C2005),
    tertiary = Color(0xFF4F6357),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD2E8D9),
    onTertiaryContainer = Color(0xFF0D1F16),
    background = Color(0xFFFBF9F4),
    onBackground = Color(0xFF1B1B18),
    surface = Color(0xFFFBF9F4),
    onSurface = Color(0xFF1B1B18),
    surfaceVariant = Color(0xFFE4E1D7),
    onSurfaceVariant = Color(0xFF47463F),
    outline = Color(0xFF78766C)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA6C8ED),
    onPrimary = Color(0xFF10314F),
    primaryContainer = Color(0xFF274766),
    onPrimaryContainer = Color(0xFFD4E3F8),
    secondary = Color(0xFFE0C48C),
    onSecondary = Color(0xFF3F2E04),
    secondaryContainer = Color(0xFF6E5620),
    onSecondaryContainer = Color(0xFFF8E3BB),
    tertiary = Color(0xFFB6CCBB),
    onTertiary = Color(0xFF22352A),
    tertiaryContainer = Color(0xFF384B3F),
    onTertiaryContainer = Color(0xFFD2E8D9),
    background = Color(0xFF12141A),
    onBackground = Color(0xFFE3E2DE),
    surface = Color(0xFF12141A),
    onSurface = Color(0xFFE3E2DE),
    surfaceVariant = Color(0xFF33363E),
    onSurfaceVariant = Color(0xFFC8C6BC),
    outline = Color(0xFF92908A)
)

/**
 * Semanticke barvy pro drift trend (mimo standardni Material schema).
 * positive = zlepsujici se / hodinky pozadu (teal)
 * negative = zhorsujici se / hodinky napred (cervena)
 * neutral  = stabilni / presne (seda)
 */
@Immutable
data class ExtendedColors(
    val positive: Color,
    val negative: Color,
    val neutral: Color
)

private val LightExtendedColors = ExtendedColors(
    positive = Color(0xFF2A9D8F),
    negative = Color(0xFFD1495B),
    neutral = Color(0xFF6C757D)
)

private val DarkExtendedColors = ExtendedColors(
    positive = Color(0xFF6FD0C2),
    negative = Color(0xFFF0919E),
    neutral = Color(0xFFA2ABB3)
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

/** Pristup k rozsirenym barvam: MaterialTheme.extended.positive */
val MaterialTheme.extended: ExtendedColors
    @Composable
    get() = LocalExtendedColors.current

@Composable
fun WatchDriftTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color (Android 12+) je zamerne vypnuty, aby zustala brandova paleta.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
