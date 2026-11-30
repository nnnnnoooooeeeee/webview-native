package com.webview.builder.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.webview.builder.BuilderApp
import com.webview.builder.data.AppProject
import com.webview.builder.sign.KeyStatus

//========== HOME ==========
// The apps as icons. While a build runs (and until its results are closed) the
// same screen shows the build: see BuildViews.kt.

/** What the home screen remembers while other screens are open. */
class HomeState(selected: Set<String> = emptySet(), showBuild: Boolean = false) {
    var selected by mutableStateOf(selected)
    var query by mutableStateOf("")
    /** A tap on an icon edits that app. */
    var editing by mutableStateOf(false)
    /** The running build, or the results of the last one, are shown instead of the apps. */
    var showBuild by mutableStateOf(showBuild)
    /** The steps and the queue of the running build are shown instead of the icons. */
    var details by mutableStateOf(false)
    var planning by mutableStateOf(false)

    companion object {
        val Saver = listSaver<HomeState, String>(
            save = { listOf(it.showBuild.toString()) + it.selected },
            restore = { HomeState(it.drop(1).toSet(), it.first().toBoolean()) },
        )
    }
}

@Composable
fun HomeScreen(
    app: BuilderApp,
    state: HomeState,
    revision: Int,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onOpen: (DockTab) -> Unit,
) {
    val projects = remember(revision) { app.projects.list() }
    val picked = projects.filter { it.folder in state.selected }
    val keyStatus = app.keys.status
    val tabs: @Composable (Boolean) -> Unit = { enabled ->
        DockTabs(active = null, warnKey = keyStatus != KeyStatus.RELEASE, enabled = enabled, onOpen = onOpen)
    }

    when {
        app.builds.running -> BuildRunning(app, state, projects, tabs)
        state.showBuild && app.builds.jobs.isNotEmpty() -> BuildResults(
            app, projects, tabs,
            onMore = { state.showBuild = false },
            onRetry = { folder ->
                state.selected = setOf(folder)
                state.showBuild = false
                state.planning = true
            },
        )
        else -> AppsHome(app, state, projects, picked, tabs, onAdd, onEdit)
    }

    if (state.planning && picked.isNotEmpty()) PlanPanel(
        app, projects, picked, keyStatus,
        onDismiss = { state.planning = false },
        onStart = {
            state.planning = false
            state.query = ""
            state.details = false
            state.showBuild = true
            app.builds.start(picked)
        },
    )
}

@Composable
private fun AppsHome(
    app: BuilderApp,
    state: HomeState,
    projects: List<AppProject>,
    picked: List<AppProject>,
    tabs: @Composable (Boolean) -> Unit,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val query = state.query.trim()
    val shown = projects.filter { query.isEmpty() || it.appName.contains(query, true) || it.folder.contains(query, true) }
    val none = projects.isEmpty()
    ScreenFrame(
        head = {
            if (state.editing) {
                Title("Choose an app to edit", Modifier.weight(1f))
                Btn("Done", { state.editing = false }, kind = Kind.PRIMARY)
            } else {
                SearchBox(state.query, { state.query = it }, Modifier.weight(1f))
                IconBtn(AppIcons.Edit, "Edit an app", { state.editing = true; state.query = "" }, enabled = !none)
                val all = !none && picked.size == projects.size
                Btn(
                    if (all) "Clear" else "Select all",
                    { state.selected = if (all) emptySet() else projects.map { it.folder }.toSet() },
                    enabled = !none, padding = 15.dp,
                )
            }
        },
        dock = {
            BuildBar(app, picked.size, enabled = !state.editing) { state.planning = true }
            tabs(true)
        },
    ) {
        when {
            none -> EmptyMessage("Add your first app", "It needs a name, a website URL and a square icon.") {
                EmptyTile(AppIcons.Plus, 104.dp, Modifier.clickable(role = Role.Button, onClickLabel = "Add app", onClick = onAdd).semantics { contentDescription = "Add app" })
            }
            shown.isEmpty() -> EmptyMessage(null, "No app matches this search.")
            else -> IconGrid {
                items(shown, key = { it.folder }) { project ->
                    val on = project.folder in state.selected
                    AppIcon(
                        app, project, labelOf(project, projects),
                        ring = if (on && !state.editing) Ring.Solid(palette.pri) else Ring.None,
                        badge = when {
                            state.editing -> ({ Badge(AppIcons.EditBold, palette.ink, palette.ground) })
                            on -> ({ Badge(AppIcons.CheckBold, palette.pri, palette.onPri) })
                            else -> null
                        },
                        selected = on && !state.editing,
                        onLongClick = { onEdit(project.folder) },
                    ) {
                        if (state.editing) onEdit(project.folder)
                        else state.selected = if (on) state.selected - project.folder else state.selected + project.folder
                    }
                }
                if (!state.editing && query.isEmpty()) item(key = "+add") {
                    IconCell("Add app", Modifier.clickable(role = Role.Button, onClick = onAdd)) { RingTile(Ring.None) { EmptyTile(AppIcons.Plus) } }
                }
            }
        }
    }
}

@Composable
private fun SearchBox(value: String, onValue: (String) -> Unit, modifier: Modifier) {
    BasicTextField(
        value = value,
        onValueChange = onValue,
        modifier = modifier.semantics { contentDescription = "Search apps" },
        textStyle = Type.input.copy(color = palette.ink),
        singleLine = true,
        cursorBrush = SolidColor(palette.pri),
        decorationBox = { input ->
            Row(
                Modifier.clip(RoundedCornerShape(24.dp)).background(palette.well).heightIn(min = 48.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(AppIcons.Search, contentDescription = null, tint = palette.soft, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text("Search apps", style = Type.input, color = palette.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    input()
                }
            }
        },
    )
}

/** The dock's build number and Build button. */
@Composable
private fun BuildBar(app: BuilderApp, count: Int, enabled: Boolean, onBuild: () -> Unit) {
    val next = app.settings.nextBuildNumber
    var text by remember(next) { mutableStateOf(next.toString()) }
    val valid = (text.toIntOrNull() ?: 0) >= 1
    DockActions {
        Text("Build number", Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Input(
            "Build number", text,
            onValue = { typed ->
                text = typed.filter(Char::isDigit).take(9)
                text.toIntOrNull()?.takeIf { it >= 1 }?.let(app.settings::updateNextBuildNumber)
            },
            modifier = Modifier.width(62.dp), error = !valid,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
            style = Type.strong.copy(fontSize = 18.sp, textAlign = TextAlign.Center),
            inset = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        )
        Btn(if (count == 0) "Build" else "Build ${countOf(count)}", onBuild, kind = Kind.PRIMARY, enabled = enabled && valid && count > 0, style = Type.button.copy(fontSize = 16.sp))
    }
}

//========== ICON GRID ==========

@Composable
fun ColumnScope.IconGrid(content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) = LazyVerticalGrid(
    columns = GridCells.Adaptive(84.dp),
    modifier = Modifier.weight(1f).fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    content = content,
)

@Composable
private fun IconCell(label: String, modifier: Modifier = Modifier, tile: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).then(modifier).heightIn(min = 110.dp).padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        tile()
        Text(label, style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** One app in the grid; without [onClick] it only shows its state. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: BuilderApp,
    project: AppProject,
    label: String,
    ring: Ring,
    badge: (@Composable () -> Unit)? = null,
    faded: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val click = if (onClick == null) Modifier
    else Modifier.combinedClickable(role = Role.Button, onLongClickLabel = "Edit", onLongClick = onLongClick, onClick = onClick)
        .semantics { this.selected = selected }
    IconCell(label, click.alpha(if (faded) 0.4f else 1f)) {
        RingTile(ring, badge = badge) { ProjectTile(app, project) }
    }
}

@Composable
fun ProjectTile(app: BuilderApp, project: AppProject, size: androidx.compose.ui.unit.Dp = 62.dp) =
    AppTile(app.projects.iconFile(project.folder), project.iconBackground, project.initials, size)

/** A message in the middle of the space where the icons would be. */
@Composable
fun ColumnScope.EmptyMessage(title: String?, text: String, tile: @Composable () -> Unit = {}) {
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(horizontal = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            tile()
            if (title != null) Text(title, style = Type.title, textAlign = TextAlign.Center)
            Text(text, color = palette.soft, textAlign = TextAlign.Center)
        }
    }
}

/** The name below an icon: the folder when several apps share one name. */
fun labelOf(project: AppProject, all: List<AppProject>): String =
    if (all.count { it.appName == project.appName } > 1) project.folder else project.appName

fun countOf(n: Int) = if (n == 1) "1 app" else "$n apps"

//========== START A BUILD ==========

@Composable
private fun PlanPanel(
    app: BuilderApp,
    projects: List<AppProject>,
    picked: List<AppProject>,
    keyStatus: KeyStatus,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
) {
    val signing = remember(keyStatus) {
        when (keyStatus) {
            KeyStatus.NONE -> "Automatic key, made by this build"
            KeyStatus.AUTOMATIC -> "Automatic key"
            KeyStatus.RELEASE -> "Release key: " + (runCatching { app.keys.load()?.alias }.getOrNull() ?: "?")
        }
    }
    Panel(onDismiss) {
        Column {
            Text("Start the build?", style = Type.title)
            Text("${countOf(picked.size)}, a few seconds each.", color = palette.soft)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (project in picked.take(5)) ProjectTile(app, project, 44.dp)
            if (picked.size > 5) Text("+${picked.size - 5}", style = Type.strong)
        }
        Facts(
            listOf(
                "Apps" to picked.joinToString(", ") { labelOf(it, projects) },
                "Build number" to app.settings.nextBuildNumber.toString(),
                "Output" to "Output, on this phone",
                "Signing" to signing,
            ),
        )
        if (keyStatus != KeyStatus.RELEASE) WarnNote("The automatic key is only on this phone. Export a backup, or use your own key before you share APKs.")
        PanelButtons(onDismiss) { Btn("Start build", onStart, Modifier.weight(1f), Kind.PRIMARY) }
    }
}
