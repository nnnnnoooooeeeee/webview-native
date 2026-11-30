package com.webview.builder

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webview.builder.sign.KeyStatus
import com.webview.builder.ui.BuilderTheme
import com.webview.builder.ui.DockTab
import com.webview.builder.ui.DockTabs
import com.webview.builder.ui.EditAppScreen
import com.webview.builder.ui.HomeScreen
import com.webview.builder.ui.HomeState
import com.webview.builder.ui.KeyScreen
import com.webview.builder.ui.OutputsScreen
import com.webview.builder.ui.SettingsScreen
import com.webview.builder.ui.Type
import com.webview.builder.ui.isDarkTheme
import com.webview.builder.ui.palette
import kotlinx.coroutines.delay

//========== MAIN ACTIVITY ==========

/** The screens; all others are opened from HOME, and back returns there. */
private enum class Screen { HOME, EDIT, OUTPUT, SIGNING, SETTINGS }

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as BuilderApp
        setContent {
            val dark = isDarkTheme(app.settings)
            LaunchedEffect(dark) {
                // Transparent bars with icons that match the theme.
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            BuilderTheme(app.settings) { BuilderNavigation(app) }
        }
    }
}

@Composable
fun BuilderNavigation(app: BuilderApp) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    // The app being edited; null for a new one.
    var editFolder by rememberSaveable { mutableStateOf<String?>(null) }
    val home = rememberSaveable(saver = HomeState.Saver) { HomeState(showBuild = app.builds.running) }
    // Bumped after an edit so the apps reload from storage.
    var revision by remember { mutableIntStateOf(0) }
    // A new object for each message, so the same text can be shown again.
    var message by remember { mutableStateOf<Message?>(null) }

    val goHome = { screen = Screen.HOME }
    val open = { tab: DockTab ->
        home.editing = false
        message = null
        screen = when (tab) {
            DockTab.OUTPUT -> Screen.OUTPUT
            DockTab.SIGNING -> Screen.SIGNING
            DockTab.SETTINGS -> Screen.SETTINGS
        }
    }
    val edit = { folder: String? ->
        home.editing = false
        message = null
        editFolder = folder
        screen = Screen.EDIT
    }
    BackHandler(enabled = screen != Screen.HOME || home.editing || (home.showBuild && !app.builds.running)) {
        when {
            screen != Screen.HOME -> screen = Screen.HOME
            home.editing -> home.editing = false
            else -> home.showBuild = false
        }
    }

    Box(Modifier.fillMaxSize().background(palette.ground)) {
        AnimatedContent(targetState = screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { current ->
            val tabs: @Composable (DockTab) -> Unit = { active ->
                DockTabs(active, warnKey = app.keys.status != KeyStatus.RELEASE, onOpen = open)
            }
            when (current) {
                Screen.HOME -> HomeScreen(app, home, revision, onAdd = { edit(null) }, onEdit = { edit(it) }, onOpen = open)
                Screen.EDIT -> EditAppScreen(
                    app = app,
                    folder = editFolder,
                    onClose = goHome,
                    onSaved = { name, folder ->
                        // A renamed app stays selected.
                        val old = editFolder
                        if (old != null && old in home.selected) home.selected = home.selected - old + folder
                        message = Message("$name saved")
                        revision++
                        goHome()
                    },
                    onDeleted = { name ->
                        editFolder?.let { home.selected -= it }
                        message = Message("$name deleted")
                        revision++
                        goHome()
                    },
                )
                Screen.OUTPUT -> OutputsScreen(app, goHome, { tabs(DockTab.OUTPUT) }) { message = Message(it) }
                Screen.SIGNING -> KeyScreen(app, goHome, { tabs(DockTab.SIGNING) }) { message = Message(it) }
                Screen.SETTINGS -> SettingsScreen(app, goHome) { tabs(DockTab.SETTINGS) }
            }
        }
        MessageBubble(message, Modifier.align(Alignment.BottomCenter)) { message = null }
    }
}

private class Message(val text: String)

/** A short message above the dock; it goes away by itself. */
@Composable
private fun MessageBubble(message: Message?, modifier: Modifier, onDone: () -> Unit) {
    if (message == null) return
    LaunchedEffect(message) {
        delay(4000)
        onDone()
    }
    Box(modifier.safeDrawingPadding().padding(start = 24.dp, end = 24.dp, bottom = 144.dp)) {
        Text(
            message.text,
            Modifier.clip(RoundedCornerShape(22.dp)).background(palette.ink).padding(horizontal = 22.dp, vertical = 13.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            color = palette.ground, style = Type.button, textAlign = TextAlign.Center,
        )
    }
}
