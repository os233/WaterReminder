package com.example.waterreminder.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.waterreminder.data.DisplayOptions

internal val LocalOptions = compositionLocalOf { DisplayOptions() }

private val DarkColorScheme = darkColorScheme(
    primary = NightBlue, onPrimary = Ink,
    primaryContainer = Color(0xFF184671), onPrimaryContainer = Shallows,
    secondary = Lagoon, onSecondary = Ink, secondaryContainer = Color(0xFF1D4254),
    onSecondaryContainer = Shallows, tertiary = Sun, onTertiary = Ink,
    background = Color(0xFF071524), onBackground = Foam, surface = Color(0xFF10253B), onSurface = Foam,
    surfaceVariant = Color(0xFF19354D), onSurfaceVariant = Color(0xFFADC6D9),
    surfaceContainerLow = Color(0xFF0E2338), surfaceContainer = Color(0xFF142C43), surfaceContainerHigh = Color(0xFF1C364E),
    surfaceContainerHighest = Color(0xFF22415B), outline = Color(0xFF8CAFB7),
    outlineVariant = Color(0xFF264159)
)

private val LightColorScheme = lightColorScheme(
    primary = Ocean, onPrimary = Color.White,
    primaryContainer = Shallows, onPrimaryContainer = Ink, secondary = Color(0xFF006C66),
    onSecondary = Color.White, secondaryContainer = Color(0xFFCBF5ED), onSecondaryContainer = Color(0xFF06483C),
    tertiary = Color(0xFF804F00), onTertiary = Color.White,
    background = Foam, onBackground = Ink, surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFE7EFF7), onSurfaceVariant = Color(0xFF51687D),
    surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFECF3FA), surfaceContainerHigh = Color(0xFFE1EEF9),
    surfaceContainerHighest = Color(0xFFD8E9F8), outline = Color(0xFF597186),
    outlineVariant = Color(0xFFD8E4ED)
)

/**
 * Material 3 没有内置 success 语义色，而历史页多处需要「达标绿」。
 * 收敛到这里统一下发，避免界面里散落硬编码绿色；深色下用浅一档保证可读。
 */
data class ExtendedColors(val success: Color)

private val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(success = Color(0xFF4CAF50))
}

val MaterialTheme.successColor: Color
    @Composable get() = LocalExtendedColors.current.success

@Composable
fun WaterReminderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // 默认使用海湾配色，Android 12 起允许用户切换系统动态色。
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    CompositionLocalProvider(
        LocalExtendedColors provides ExtendedColors(
            success = if (darkTheme) Lagoon else Color(0xFF007367)
        )
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = WaterShapes,
            content = content
        )
    }
}
