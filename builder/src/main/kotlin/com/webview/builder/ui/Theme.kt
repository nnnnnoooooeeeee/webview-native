package com.webview.builder.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.webview.builder.R
import com.webview.builder.data.Settings
import com.webview.builder.data.ThemeMode

//========== COLORS ==========
// The palette of the desktop app (tool/web/style.css): app icons on a
// periwinkle ground, white sheets and a dock.

@Immutable
data class Palette(
    val ground: Color, val ink: Color, val soft: Color, val well: Color, val sheet: Color,
    val pri: Color, val onPri: Color, val line: Color, val rest: Color, val dash: Color,
    val ok: Color, val onOk: Color, val okBg: Color, val okInk: Color,
    val bad: Color, val onBad: Color, val badBg: Color, val badInk: Color,
    val warnBg: Color, val warnInk: Color, val warnDot: Color,
    val scrim: Color,
)

private val LightPalette = Palette(
    ground = Color(0xFFD5D9F5), ink = Color(0xFF1C1F4A), soft = Color(0xFF474B7D), well = Color(0xFFECEEFC), sheet = Color.White,
    pri = Color(0xFF3B41A5), onPri = Color.White, line = Color(0xFF9DA3D6), rest = Color(0xFFB3B8E8), dash = Color(0xFF5A60B5),
    ok = Color(0xFF1F6B43), onOk = Color.White, okBg = Color(0xFFD3F0DE), okInk = Color(0xFF0A3A20),
    bad = Color(0xFFA8231B), onBad = Color.White, badBg = Color(0xFFFBE0DD), badInk = Color(0xFF5E0F0A),
    warnBg = Color(0xFFFFDDB4), warnInk = Color(0xFF2A1700), warnDot = Color(0xFFD96B00),
    scrim = Color(0x731C1F4A),
)

private val DarkPalette = Palette(
    ground = Color(0xFF181A30), ink = Color(0xFFE8E9FB), soft = Color(0xFFB4B7DD), well = Color(0xFF353960), sheet = Color(0xFF252845),
    pri = Color(0xFFBFC2FF), onPri = Color(0xFF1A1F66), line = Color(0xFF3B3F6B), rest = Color(0xFF4A4E82), dash = Color(0xFF9297E0),
    ok = Color(0xFF8FD6A6), onOk = Color(0xFF07301A), okBg = Color(0xFF1D4A34), okInk = Color(0xFFC6F0D3),
    bad = Color(0xFFFFB4AB), onBad = Color(0xFF5E0F0A), badBg = Color(0xFF5A2320), badInk = Color(0xFFFFDAD6),
    warnBg = Color(0xFF6A4509), warnInk = Color(0xFFFFE6C7), warnDot = Color(0xFFFFB454),
    scrim = Color(0x9E050610),
)

/** Pure black ground; sheets stay a little lighter so they remain visible. */
private fun Palette.amoled(dynamic: Boolean) =
    if (dynamic) copy(ground = Color.Black)
    else copy(ground = Color.Black, sheet = Color(0xFF15172B), well = Color(0xFF2A2D50))

/**
 * The same roles with colors from the wallpaper. The tints are mixed from the
 * surface and the primary color, so text in onSurface is readable on all of
 * them. Success and warning keep their meaning, so they stay.
 */
private fun Palette.from(s: ColorScheme, dark: Boolean) = copy(
    ground = if (dark) s.surface else lerp(s.surface, s.primary, 0.16f),
    ink = s.onSurface,
    soft = s.onSurfaceVariant,
    well = if (dark) s.surfaceContainerHighest else lerp(s.surfaceContainerLowest, s.primary, 0.07f),
    sheet = if (dark) s.surfaceContainer else s.surfaceContainerLowest,
    pri = s.primary, onPri = s.onPrimary,
    line = s.outlineVariant, rest = if (dark) s.outlineVariant else lerp(s.surface, s.primary, 0.36f), dash = s.outline,
    bad = s.error, onBad = s.onError, badBg = s.errorContainer, badInk = s.onErrorContainer,
)

/** Material's colors from the palette, for its switches, sliders, menus and sheets. */
private fun Palette.scheme(dark: Boolean): ColorScheme =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = pri, onPrimary = onPri, primaryContainer = well, onPrimaryContainer = ink,
        secondary = pri, onSecondary = onPri, secondaryContainer = well, onSecondaryContainer = ink,
        background = ground, onBackground = ink, surface = sheet, onSurface = ink,
        surfaceVariant = well, onSurfaceVariant = soft,
        surfaceContainerLowest = sheet, surfaceContainerLow = sheet, surfaceContainer = sheet,
        surfaceContainerHigh = sheet, surfaceContainerHighest = well,
        error = bad, onError = onBad, errorContainer = badBg, onErrorContainer = badInk,
        outline = dash, outlineVariant = line,
    )

private val LocalPalette = staticCompositionLocalOf { LightPalette }

val palette: Palette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

//========== TYPOGRAPHY ==========

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: Int) =
    Font(R.font.nunito_sans, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Nunito = FontFamily(nunito(500), nunito(600), nunito(700), nunito(800))

/** The text styles of the screens. */
object Type {
    val title = TextStyle(fontFamily = Nunito, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp)
    val body = TextStyle(fontFamily = Nunito, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val strong = body.copy(fontWeight = FontWeight.ExtraBold)
    val button = body.copy(fontWeight = FontWeight.Bold)
    val input = body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontFamily = Nunito, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val label = small.copy(fontWeight = FontWeight.Bold)
    val tab = label.copy(fontSize = 12.sp, lineHeight = 15.sp)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp)
}

private fun Typography.nunito() = copy(
    bodyLarge = bodyLarge.copy(fontFamily = Nunito), bodyMedium = bodyMedium.copy(fontFamily = Nunito),
    labelLarge = labelLarge.copy(fontFamily = Nunito), titleMedium = titleMedium.copy(fontFamily = Nunito),
)

//========== THEME ==========

@Composable
fun BuilderTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = isDarkTheme(settings)
    val dynamic = settings.dynamicColor && Build.VERSION.SDK_INT >= 31
    var colors = if (dark) DarkPalette else LightPalette
    if (dynamic) {
        val context = LocalContext.current
        colors = colors.from(if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context), dark)
    }
    if (dark && settings.amoled) colors = colors.amoled(dynamic)
    MaterialTheme(colorScheme = colors.scheme(dark), typography = Typography().nunito()) {
        CompositionLocalProvider(
            LocalPalette provides colors,
            LocalContentColor provides colors.ink,
            LocalTextStyle provides Type.body,
            content = content,
        )
    }
}

/** Whether the current theme is dark, for the system bar icons. */
@Composable
fun isDarkTheme(settings: Settings) = when (settings.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
