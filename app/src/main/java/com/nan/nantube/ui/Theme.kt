package com.nan.nantube.ui

import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.nan.nantube.data.general.ThemeMode

@Immutable
internal class NanPalette(
    val isDark: Boolean,
    val Background: Color,
    val Surface: Color,
    val Popup: Color,
    val Divider: Color,
    val Text: Color,
    val TextSoft: Color,
    val TextSecondary: Color,
    val Blue: Color,
    val Solid: Color,
    val OnSolid: Color,
    val OnSolidSoft: Color
) {
    val ThreadLine: Color
        get() = adaptive(Color(0xFF4A4A4A), Color(0xFFCACACA))

    fun adaptive(dark: Color, light: Color) = if (isDark) dark else light
}

internal val MediaColors = NanPalette(
    isDark = true,
    Background = Color(0xFF0F0F0F),
    Surface = Color(0xFF272727),
    Popup = Color(0xFF212121),
    Divider = Color(0xFF3F3F3F),
    Text = Color.White,
    TextSoft = Color(0xFFCCCCCC),
    TextSecondary = Color(0xFFAAAAAA),
    Blue = Color(0xFF3EA6FF),
    Solid = Color(0xFFF1F1F1),
    OnSolid = Color.Black,
    OnSolidSoft = Color(0xFF0F0F0F)
)

private val LightColors = NanPalette(
    isDark = false,
    Background = Color.White,
    Surface = Color(0xFFF2F2F2),
    Popup = Color.White,
    Divider = Color(0xFFDDDDDD),
    Text = Color(0xFF0F0F0F),
    TextSoft = Color(0xFF404040),
    TextSecondary = Color(0xFF606060),
    Blue = Color(0xFF065FD4),
    Solid = Color(0xFF0F0F0F),
    OnSolid = Color.White,
    OnSolidSoft = Color.White
)

private val LocalNanColors = staticCompositionLocalOf { MediaColors }

internal val NanColors: NanPalette
    @Composable @ReadOnlyComposable get() = LocalNanColors.current

private val DarkScheme = darkColorScheme(
    primary = MediaColors.Text,
    background = MediaColors.Background,
    surface = MediaColors.Background,
    onBackground = MediaColors.Text,
    onSurface = MediaColors.Text
)

private val LightScheme = with(LightColors) {
    lightColorScheme(
        primary = Text,
        onPrimary = OnSolid,
        primaryContainer = Surface,
        onPrimaryContainer = Text,
        secondary = TextSecondary,
        onSecondary = Color.White,
        secondaryContainer = Surface,
        onSecondaryContainer = Text,
        tertiary = Blue,
        onTertiary = Color.White,
        background = Background,
        onBackground = Text,
        surface = Background,
        onSurface = Text,
        surfaceVariant = Surface,
        onSurfaceVariant = TextSecondary,
        surfaceContainerLowest = Background,
        surfaceContainerLow = Color(0xFFFAFAFA),
        surfaceContainer = Surface,
        surfaceContainerHigh = Color(0xFFECECEC),
        surfaceContainerHighest = Color(0xFFE5E5E5),
        outline = TextSecondary,
        outlineVariant = Divider,
        inverseSurface = Text,
        inverseOnSurface = Color.White,
        inversePrimary = MediaColors.Text
    )
}

@Composable
fun NaNTubeTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) MediaColors else LightColors
    CompositionLocalProvider(LocalNanColors provides colors, LocalContentColor provides colors.Text) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
    }
}

@Composable
internal fun MediaTheme(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalNanColors provides MediaColors, LocalContentColor provides MediaColors.Text, content = content)

@Composable
internal fun NanSystemBars(window: Window?, darkStatus: Boolean, darkNavigation: Boolean) {
    val view = LocalView.current
    val dark = NanColors.isDark
    if (window == null || view.isInEditMode) return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark && !darkStatus
            isAppearanceLightNavigationBars = !dark && !darkNavigation
        }
    }
}
