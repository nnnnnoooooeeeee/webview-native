package com.webview.builder.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.webview.builder.BuildConfig
import com.webview.builder.BuilderApp
import com.webview.builder.data.ThemeMode

//========== SETTINGS SCREEN ==========

@Composable
fun SettingsScreen(app: BuilderApp, onBack: () -> Unit, tabs: @Composable () -> Unit) {
    val settings = app.settings
    val darkPossible = settings.themeMode != ThemeMode.LIGHT
    val dynamicPossible = Build.VERSION.SDK_INT >= 31
    ScreenFrame(head = { BackHead("Settings", onBack) }, dock = { tabs() }) {
        Sheet(gap = 20.dp, inset = 20.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Theme", style = Type.strong)
                Segments(
                    listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"),
                    settings.themeMode, onPick = settings::updateTheme,
                )
            }
            SwitchRow(
                "AMOLED black",
                if (darkPossible) "Pure black backgrounds in dark mode. Saves power on OLED screens." else "Available when the theme is System or Dark",
                settings.amoled && darkPossible, darkPossible, settings::updateAmoled,
            )
            SwitchRow(
                "Wallpaper colors",
                if (dynamicPossible) "Use colors from your wallpaper (Material You)" else "Needs Android 12 or newer",
                settings.dynamicColor && dynamicPossible, dynamicPossible, settings::updateDynamicColor,
            )
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("APK Builder ${BuildConfig.VERSION_NAME}", style = Type.strong)
                Text(
                    "Builds WebView apps right on this phone: no computer, no internet connection, no account needed.",
                    style = Type.small, color = palette.soft,
                )
            }
        }
    }
}
