package com.webview.builder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.webview.builder.BuilderApp
import com.webview.builder.data.AppProject
import com.webview.builder.data.IconText
import com.webview.builder.data.Validation
import java.io.File
import kotlin.math.roundToInt

//========== ADD / EDIT APP ==========

private val Swatches = listOf("#FFFFFF", "#E0E0FF", "#B3F1C6", "#FFDDB4", "#FFD8E8", "#1B1B21")

/** The form for a new app ([folder] = null) or an existing one. [onSaved] gets the app's name and folder. */
@Composable
fun EditAppScreen(
    app: BuilderApp,
    folder: String?,
    onClose: () -> Unit,
    onSaved: (name: String, folder: String) -> Unit,
    onDeleted: (name: String) -> Unit,
) {
    val context = LocalContext.current
    val original = remember(folder) { folder?.let { runCatching { app.projects.load(it) }.getOrNull() } }
    val others = remember { app.projects.list().filter { it.folder != folder } }

    var name by remember { mutableStateOf(original?.appName ?: "") }
    var url by remember { mutableStateOf(original?.appUrl ?: "https://") }
    var folderName by remember { mutableStateOf(original?.folder ?: "") }
    var folderTouched by remember { mutableStateOf(original != null) }
    var version by remember { mutableStateOf(original?.versionName ?: "1.0.0") }
    var appId by remember { mutableStateOf(original?.applicationId ?: "") }
    var appIdTouched by remember { mutableStateOf(original != null) }
    var appIdLocked by remember { mutableStateOf(original != null) }
    var background by remember { mutableStateOf(original?.iconBackground ?: "#FFFFFF") }
    var pull by remember { mutableStateOf(original?.pullToRefresh ?: true) }
    var iconText by remember { mutableStateOf(original?.iconText) }
    var newIcon by remember { mutableStateOf<ByteArray?>(null) }
    var iconError by remember { mutableStateOf<String?>(null) }
    var textPanel by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Folder and ID follow the name until the user edits them.
    val folderValue = if (folderTouched) folderName else Validation.slug(name)
    val appIdValue = if (appIdTouched) appId else Validation.suggestAppId(name)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (bytes == null) iconError = "The image could not be read. Pick another one."
            else {
                newIcon = bytes
                iconText = null
                iconError = null
            }
        }
    }
    val pickImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    //========== VALIDATION ==========
    val urlError = if (Validation.isUrl(url)) null else "Start with http:// or https://"
    val versionError = if (Validation.isVersion(version)) null else "Invalid"
    val folderError = when {
        !Validation.isFolder(folderValue) -> "Letters, digits, - _ ."
        others.any { it.folder == folderValue } -> "Already used"
        else -> null
    }
    val idOwner = others.firstOrNull { it.applicationId == appIdValue }
    val appIdError = when {
        !Validation.isAppId(appIdValue) -> "Use the form com.company.app"
        idOwner != null -> "Already used by ${idOwner.appName}"
        else -> null
    }
    val valid = name.isNotBlank() && Validation.isColor(background) && listOf(urlError, versionError, folderError, appIdError).all { it == null }
    val draft = AppProject(folderValue, name.trim(), url.trim(), appIdValue, version, background, pull, iconText)
    // The icon as it is now: the new one, or the saved one.
    val iconFile = remember(newIcon) {
        newIcon?.let { bytes -> File(context.cacheDir, "icon-preview.png").apply { writeBytes(bytes) } }
    } ?: folder?.let { app.projects.iconFile(it) }
    val hasIcon = newIcon != null || original != null

    ScreenFrame(
        head = { BackHead(if (original == null) "Add app" else "Edit ${original.appName}", onClose, "Close without saving") },
        dock = {
            DockActions {
                if (original != null) Btn("Delete…", { confirmDelete = true }, kind = Kind.BAD_TEXT, padding = 12.dp)
                Spacer(Modifier.weight(1f))
                Btn("Cancel", onClose, kind = Kind.BARE)
                Btn(
                    "Save",
                    {
                        app.projects.save(draft, oldFolder = folder, icon = newIcon)
                        onSaved(draft.appName, draft.folder)
                    },
                    Modifier.width(128.dp), Kind.PRIMARY, enabled = valid,
                )
            }
        },
    ) {
        Sheet(gap = 13.dp) {
            //========== ICON ==========
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(
                        Modifier.clip(RoundedCornerShape(28.dp))
                            .clickable(role = Role.Button, onClickLabel = "Change the icon") { if (iconText != null) textPanel = true else pickImage() }
                            .semantics { contentDescription = "Icon" },
                    ) {
                        if (hasIcon) AppTile(
                            iconFile, background, draft.initials, 88.dp, TextIcon.SHOWN,
                            stamp = newIcon?.let { System.identityHashCode(it).toLong() } ?: iconFile?.lastModified() ?: 0,
                        )
                        else EmptyTile(AppIcons.Image, 88.dp)
                    }
                    Text(name.ifBlank { "App name" }, style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("Image", pickImage, Modifier.weight(1f), if (hasIcon && iconText == null) Kind.PRIMARY else Kind.TONAL, small = true)
                        Btn("Text", { textPanel = true }, Modifier.weight(1f), if (hasIcon && iconText != null) Kind.PRIMARY else Kind.TONAL, small = true)
                    }
                    Swatches(Swatches, background, "Background", Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { background = it }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Background", style = Type.small, color = palette.soft)
                        HexInput("Icon background color", background, Modifier.weight(1f)) { background = it }
                    }
                }
            }
            iconError?.let { BadNote(it) }

            //========== FIELDS ==========
            // Fields of a new app that were not filled in yet are not shown as errors.
            Field("App name", name, { name = it }, placeholder = "Shown below the icon")
            Field(
                "Website URL", url, { url = it.trim() }, error = urlError.takeUnless { original == null && url == "https://" },
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(
                    "Folder", folderValue, { folderName = it.trim(); folderTouched = true }, Modifier.weight(1f),
                    error = folderError.takeUnless { folderValue.isEmpty() && !folderTouched },
                )
                Field("Version", version, { version = it.trim() }, Modifier.width(116.dp), error = versionError)
            }
            if (original != null) {
                // Quick version bumps: patch, minor, major.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 1, 0).forEach { part ->
                        val next = Validation.bump(original.versionName, part)
                        Btn(next, { version = next }, Modifier.weight(1f), small = true, padding = 4.dp)
                    }
                }
            }
            Field(
                "Application ID", appIdValue, { appId = it.trim(); appIdTouched = true }, error = appIdError, enabled = !appIdLocked,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
                trailing = if (appIdLocked) ({ Btn("Unlock", { appIdLocked = false }, padding = 16.dp) }) else null,
            )
            SwitchRow("Pull to refresh", null, pull) { pull = it }
        }
    }

    if (textPanel) TextIconPanel(
        start = iconText ?: IconText(draft.initials.replace("?", ""), color = TextIcon.inkOn(background)),
        background = background,
        appName = name,
        onDismiss = { textPanel = false },
        onUse = { text, back ->
            newIcon = TextIcon.png(context, text)
            iconText = text
            background = back
            iconError = null
            textPanel = false
        },
    )
    if (confirmDelete && original != null) DeletePanel(
        project = original,
        onDismiss = { confirmDelete = false },
        onDelete = { alsoApks ->
            app.projects.delete(original.folder)
            if (alsoApks) app.builds.deleteOutputsOf(original.folder)
            onDeleted(original.appName)
        },
    )
}

/** Asks to type the folder name before deleting, as the action can't be undone. */
@Composable
private fun DeletePanel(project: AppProject, onDismiss: () -> Unit, onDelete: (alsoApks: Boolean) -> Unit) {
    var typed by remember { mutableStateOf("") }
    var alsoApks by remember { mutableStateOf(false) }
    Panel(onDismiss) {
        PanelHead(AppIcons.Trash, "Delete ${project.appName}?", "Removes its settings and icon from this builder. Phones that already have the app keep it.")
        Row(
            Modifier.fillMaxWidth().toggleable(alsoApks, role = Role.Checkbox) { alsoApks = it },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = alsoApks, onCheckedChange = { alsoApks = it })
            Text("Also delete its built APKs")
        }
        Field("Type ${project.folder} to confirm", typed, { typed = it })
        PanelButtons(onDismiss) {
            Btn("Delete app", { onDelete(alsoApks) }, Modifier.weight(1f), Kind.BAD, enabled = typed.trim() == project.folder)
        }
    }
}

//========== TEXT ICON PANEL ==========

@Composable
private fun TextIconPanel(
    start: IconText,
    background: String,
    appName: String,
    onDismiss: () -> Unit,
    onUse: (IconText, background: String) -> Unit,
) {
    var t by remember { mutableStateOf(start) }
    var back by remember { mutableStateOf(if (Validation.isColor(background)) background.uppercase() else "#FFFFFF") }
    val fonts = remember { (TextIcon.fonts + start.font).distinct() }
    Panel(onDismiss, gap = 12.dp) {
        Text("Text icon", style = Type.title)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            IconMask(t, back, 116.dp, RoundedCornerShape(37.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconMask(t, back, 60.dp, CircleShape)
                    IconMask(t, back, 60.dp, RoundedCornerShape(12.dp))
                }
                Text("As on phones: each one uses its own shape.", style = Type.small, color = palette.soft)
            }
        }
        Field("Text", t.text, { t = t.copy(text = it.take(40)) }, placeholder = "Enter starts a new line", lines = 2)
        Choice(
            "Font", fonts, t.font, { it }, font = { TextIcon.family(it) },
            trailing = {
                StyleToggle("B", "Bold", t.bold, TextStyle(fontWeight = FontWeight.ExtraBold)) { t = t.copy(bold = it) }
                StyleToggle("I", "Italic", t.italic, TextStyle(fontStyle = FontStyle.Italic)) { t = t.copy(italic = it) }
            },
        ) { t = t.copy(font = it) }
        LabelledSlider("Size", t.size.toFloat(), 20f..100f, "${t.size}%") { t = t.copy(size = it.roundToInt()) }
        ColorRow("Text color", TextIcon.textColors, t.color) { t = t.copy(color = it) }
        ColorRow("Background", TextIcon.backColors, back) { back = it }
        PanelButtons(onDismiss) {
            Btn("Use this icon", { onUse(t.copy(text = t.text.trim()), back) }, Modifier.weight(1f), Kind.PRIMARY, enabled = t.text.isNotBlank())
        }
    }
}

@Composable
private fun StyleToggle(letter: String, label: String, on: Boolean, style: TextStyle, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(if (on) palette.pri else palette.well)
            .toggleable(on, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(letter, style = Type.button.merge(style), color = if (on) palette.onPri else palette.ink) }
}

/** The icon as a phone shows it: icon.png at 90% on its background, cut to a launcher's [shape]. */
@Composable
private fun IconMask(text: IconText, background: String, size: Dp, shape: Shape) {
    val context = LocalContext.current
    val paint = remember(text.font, text.bold, text.italic, text.color) { TextIcon.paint(context, text) }
    Box(Modifier.size(size).shadow(2.dp, shape).clip(shape).background(parseColor(background)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * TextIcon.SHOWN)) {
            drawIntoCanvas { TextIcon.draw(it.nativeCanvas, this.size.width, text, paint) }
        }
    }
}
