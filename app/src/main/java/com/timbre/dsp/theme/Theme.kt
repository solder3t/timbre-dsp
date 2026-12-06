package com.timbre.dsp.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val TimbreExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

fun getCustomColorScheme(seedColor: Long, isDark: Boolean, isAmoled: Boolean): ColorScheme {
    val primary = Color(seedColor)
    return if (isDark) {
        val primaryContainer = lerp(primary, Color(0xFF1A1A24), 0.65f)
        val onPrimaryContainer = lerp(primary, Color.White, 0.78f)
        val secondary = lerp(primary, Color(0xFF9EC5FF), 0.35f)
        val secondaryContainer = lerp(secondary, Color(0xFF1D222B), 0.68f)
        val tertiary = lerp(primary, Color(0xFFFFB5D8), 0.5f)
        val tertiaryContainer = lerp(tertiary, Color(0xFF281C24), 0.65f)

        darkColorScheme(
            primary = lerp(primary, Color.White, 0.22f),
            onPrimary = Color(0xFF11111A),
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = Color(0xFF12161E),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = lerp(secondary, Color.White, 0.78f),
            tertiary = tertiary,
            onTertiary = Color(0xFF21131B),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = lerp(tertiary, Color.White, 0.8f),
            background = if (isAmoled) Color.Black else Color(0xFF0F1014),
            onBackground = Color(0xFFE8E6EE),
            surface = if (isAmoled) Color.Black else Color(0xFF121318),
            onSurface = Color(0xFFE8E6EE),
            surfaceVariant = if (isAmoled) Color(0xFF141418) else Color(0xFF202128),
            onSurfaceVariant = Color(0xFFC5C4D0),
            surfaceContainerLowest = if (isAmoled) Color.Black else Color(0xFF0B0C0F),
            surfaceContainerLow = if (isAmoled) Color(0xFF08080A) else Color(0xFF17181E),
            surfaceContainer = if (isAmoled) Color(0xFF0E0E12) else Color(0xFF1C1D24),
            surfaceContainerHigh = if (isAmoled) Color(0xFF15151B) else Color(0xFF252630),
            surfaceContainerHighest = if (isAmoled) Color(0xFF1E1E26) else Color(0xFF2F303C),
            outlineVariant = Color(0xFF3E404E)
        )
    } else {
        val base = expressiveLightColorScheme()
        val primaryContainer = lerp(primary, Color.White, 0.80f)
        val onPrimaryContainer = lerp(primary, Color.Black, 0.65f)
        val secondary = lerp(primary, Color(0xFF4B628A), 0.4f)
        val secondaryContainer = lerp(secondary, Color.White, 0.82f)
        val tertiary = lerp(primary, Color(0xFF9C4670), 0.45f)
        val tertiaryContainer = lerp(tertiary, Color.White, 0.82f)

        base.copy(
            primary = lerp(primary, Color.Black, 0.12f),
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = lerp(secondary, Color.Black, 0.65f),
            tertiary = tertiary,
            onTertiary = Color.White,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = lerp(tertiary, Color.Black, 0.65f),
            background = Color(0xFFFBF8FD),
            surface = Color(0xFFFBF8FD),
            surfaceContainerLow = Color(0xFFF4F1F8),
            surfaceContainer = Color(0xFFEEEAF4),
            surfaceContainerHigh = Color(0xFFE8E4EF),
            surfaceContainerHighest = Color(0xFFE2DDEA)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TimbreTheme(
    themeSettings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemInDark = isSystemInDarkTheme()

    val isDark = when (themeSettings.themeMode) {
        ThemeMode.SYSTEM -> systemInDark
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
    }

    val isAmoled = themeSettings.themeMode == ThemeMode.AMOLED

    val colorScheme = when {
        themeSettings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val base = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (isAmoled) {
                base.copy(
                    background = Color.Black,
                    surface = Color.Black,
                    surfaceVariant = Color(0xFF141418),
                    surfaceContainerLowest = Color.Black,
                    surfaceContainerLow = Color(0xFF08080A),
                    surfaceContainer = Color(0xFF0E0E12),
                    surfaceContainerHigh = Color(0xFF15151B),
                    surfaceContainerHighest = Color(0xFF1E1E26)
                )
            } else {
                base
            }
        }
        else -> getCustomColorScheme(themeSettings.seedColor, isDark, isAmoled)
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = TimbreExpressiveShapes,
        typography = Typography,
        content = content
    )
}
