package com.webview.builder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webview.builder.BuilderApp
import com.webview.builder.build.BuildManager
import com.webview.builder.build.BuiltApk
import com.webview.builder.data.AppProject

//========== OUTPUT ==========

/** The APKs built on this phone. */
@Composable
fun OutputsScreen(app: BuilderApp, onBack: () -> Unit, tabs: @Composable () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val builds = app.builds
    val projects = remember { app.projects.list() }
    var saving by remember { mutableStateOf<BuiltApk?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BuildManager.APK_TYPE)) { uri ->
        val apk = saving
        if (uri != null && apk != null) {
            val saved = runCatching { builds.saveCopy(apk.file, uri) }
            onMessage(if (saved.isSuccess) "Copy saved" else "The copy could not be saved")
        }
        saving = null
    }
    LaunchedEffect(Unit) { builds.refreshOutputs() }

    ScreenFrame(head = { BackHead("Output", onBack) }, dock = { tabs() }) {
        if (builds.outputs.isEmpty()) Sheet {
            EmptyMessage("Nothing built yet", "Choose apps on the home screen and tap Build.") {
                Hero(AppIcons.Folder, palette.well, palette.ink, 88.dp)
            }
        }
        else Sheet(gap = 16.dp) {
            for (apk in builds.outputs) {
                val project = projects.firstOrNull { apk.isOf(it) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        // APKs of deleted apps have no icon any more.
                        if (project != null) ProjectTile(app, project, 44.dp) else EmptyTile(AppIcons.Folder, 44.dp)
                        Column(Modifier.weight(1f)) {
                            if (project != null) Text(labelOf(project, projects), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(apk.name, style = Type.small, color = palette.soft, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                        }
                        Text(apk.sizeText, style = Type.small, color = palette.soft, maxLines = 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconBtn(AppIcons.Trash, "Delete ${apk.name}", { builds.delete(apk) }, small = true)
                        IconBtn(AppIcons.Share, "Share ${apk.name}", { context.startActivity(builds.shareIntent(listOf(apk.file))) }, small = true)
                        Btn("Save copy", { saving = apk; saver.launch(apk.name) }, Modifier.weight(1f), small = true, padding = 8.dp)
                        Btn("Install", { install(context, app, apk.file) }, Modifier.weight(1f), Kind.PRIMARY, small = true, padding = 8.dp)
                    }
                }
            }
        }
    }
}

/** Whether the file name (<folder>-v<version>-build<n>.apk) belongs to the app. */
private fun BuiltApk.isOf(project: AppProject) =
    Regex("^" + Regex.escape(project.folder) + "-v[0-9.]+-build\\d+\\.apk$").matches(name)
