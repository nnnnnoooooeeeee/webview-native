package com.webview.builder.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.webview.builder.BuilderApp
import com.webview.builder.sign.SigningKey
import com.webview.builder.sign.SigningKeys
import com.webview.builder.sign.WrongPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat

//========== SIGNING KEY ==========

@Composable
fun KeyScreen(app: BuilderApp, onBack: () -> Unit, tabs: @Composable () -> Unit, onMessage: (String) -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    val key: SigningKey? = remember(revision) { runCatching { app.keys.load() }.getOrNull() }
    var replacing by remember { mutableStateOf(false) }

    val changed = { message: String ->
        replacing = false
        revision++
        onMessage(message)
    }
    if (key != null && !replacing) CurrentKey(app, key, onBack, tabs, onReplace = { replacing = true }, onMessage = onMessage, onRemoved = { changed("Key removed") })
    else KeyForms(app, key, onBack, tabs, onCancel = { replacing = false }, onChanged = changed)
}

//========== KEY IN USE ==========

@Composable
private fun CurrentKey(
    app: BuilderApp,
    key: SigningKey,
    onBack: () -> Unit,
    tabs: @Composable () -> Unit,
    onReplace: () -> Unit,
    onMessage: (String) -> Unit,
    onRemoved: () -> Unit,
) {
    val context = LocalContext.current
    var showPassword by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
        if (uri != null) {
            val saved = runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(app.keys.exportBytes()) } }
            onMessage(if (saved.isSuccess) "Backup saved. Keep the password with it." else "The backup could not be saved")
        }
    }
    ScreenFrame(
        head = { BackHead("Signing key", onBack) { Btn("Replace key", onReplace) } },
        dock = {
            DockActions { Btn("Export backup", { exporter.launch("signing-key.p12") }, Modifier.weight(1f), Kind.PRIMARY) }
            tabs()
        },
    ) {
        Sheet(gap = 20.dp, inset = 22.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (key.automatic) Hero(AppIcons.Key, palette.warnBg, palette.warnInk) else Hero(AppIcons.Key, palette.okBg, palette.okInk)
                Column(Modifier.weight(1f)) {
                    Text(if (key.automatic) "Automatic key" else "Release key: ${key.alias}", style = Type.title)
                    Text(
                        if (key.automatic) "Made on the first build, only on this phone. Export a backup, or replace it with your own key before you share APKs."
                        else "One key for every app, so phones accept each new APK as an update.",
                        color = palette.soft,
                    )
                }
            }
            Facts(
                listOf(
                    "Valid until" to DateFormat.getDateInstance().format(key.certificate.notAfter),
                    "Certificate" to key.certificate.subjectX500Principal.name,
                    "SHA-256" to key.fingerprint,
                ),
                gap = 14.dp, mono = setOf("SHA-256"),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Password", Modifier.width(108.dp), color = palette.soft)
                Text(if (showPassword) app.keys.exportPassword() else "••••••••", Modifier.weight(1f), style = Type.mono)
                Btn(if (showPassword) "Hide" else "Show", { showPassword = !showPassword }, small = true)
            }
            Spacer(Modifier.weight(1f))
            Btn("Remove key…", { confirmRemove = true }, kind = Kind.BAD_TEXT, padding = 6.dp)
        }
    }
    if (confirmRemove) Panel({ confirmRemove = false }) {
        PanelHead(
            AppIcons.Key, "Remove the signing key?",
            "Apps signed with it can only be updated by this key. Without a backup they must be uninstalled before the next update.",
        )
        PanelButtons({ confirmRemove = false }) {
            Btn("Remove", { app.keys.delete(); confirmRemove = false; onRemoved() }, Modifier.weight(1f), Kind.BAD)
        }
    }
}

//========== NEW KEY ==========

private enum class KeyForm { EXISTING, CREATE }

/** The forms to import or create a key; [current] is the key they replace, if any. */
@Composable
private fun KeyForms(
    app: BuilderApp,
    current: SigningKey?,
    onBack: () -> Unit,
    tabs: @Composable () -> Unit,
    onCancel: () -> Unit,
    onChanged: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var form by remember { mutableStateOf(KeyForm.EXISTING) }
    var busy by remember { mutableStateOf(false) }

    // Import
    var file by remember { mutableStateOf<ByteArray?>(null) }
    var fileName by remember { mutableStateOf("") }
    var storePassword by remember { mutableStateOf("") }
    var keyPassword by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            file = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            fileName = if (file == null) "" else nameOf(context, uri)
            importError = if (file == null) "The file could not be read" else null
        }
    }

    // Create
    var name by remember { mutableStateOf("") }
    var org by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("upload") }
    var years by remember { mutableIntStateOf(25) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    fun import() {
        val bytes = file ?: return
        busy = true
        scope.launch {
            val result = runCatching { withContext(Dispatchers.Default) { app.keys.import(bytes, storePassword, keyPassword) } }
            busy = false
            when (val e = result.exceptionOrNull()) {
                null -> onChanged("Key imported")
                is WrongPasswordException -> importError = "Wrong password"
                else -> importError = e.message ?: "Not a keystore file"
            }
        }
    }

    fun create() {
        busy = true
        scope.launch {
            withContext(Dispatchers.Default) { app.keys.create(alias, password, name.trim(), org.trim(), country, years) }
            busy = false
            onChanged("Key created. Export a backup now.")
        }
    }

    ScreenFrame(
        head = { BackHead("Signing key", if (current == null) onBack else onCancel, if (current == null) "Back to apps" else "Back to the key") },
        dock = {
            DockActions {
                if (form == KeyForm.EXISTING) Btn(
                    "Use this key", ::import, Modifier.weight(1f), Kind.PRIMARY,
                    enabled = !busy && file != null && storePassword.isNotEmpty(),
                )
                else Btn(
                    if (busy) "Creating…" else "Create key", ::create, Modifier.weight(1f), Kind.PRIMARY,
                    enabled = !busy && alias.isNotBlank() && name.isNotBlank() && password.length >= 6 && password == confirm,
                )
            }
            tabs()
        },
    ) {
        Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
            Segments(listOf(KeyForm.EXISTING to "Use existing", KeyForm.CREATE to "Create new"), form) { form = it }
        }
        if (form == KeyForm.EXISTING) Sheet {
            KeyWarning(current)
            Field(
                "Keystore file (.jks, .keystore, .p12)", fileName, {}, placeholder = "Choose a file", enabled = false,
                trailing = { Btn("Browse…", { importer.launch(arrayOf("*/*")) }, padding = 16.dp) },
            )
            Field("Keystore password", storePassword, { storePassword = it; importError = null }, error = importError, password = true, keyboard = PasswordKeyboard)
            Field("Key password (if different)", keyPassword, { keyPassword = it; importError = null }, password = true, keyboard = PasswordKeyboard)
            Text("The first key in the file is used.", style = Type.small, color = palette.soft)
        }
        else Sheet(gap = 10.dp) {
            if (current != null) KeyWarning(current)
            Field("Your name or company", name, { name = it })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Organization (optional)", org, { org = it }, Modifier.weight(1f))
                Field("Country", country, { country = it.trim().take(2).uppercase() }, Modifier.width(84.dp), placeholder = "ID")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Key alias", alias, { alias = it.trim() }, Modifier.weight(1f))
                Choice("Valid for", listOf(25, 27, 30, 40, 50), years, { "$it years" }, Modifier.weight(1f)) { years = it }
            }
            Field(
                "Password (6 or more)", password, { password = it }, password = !showPassword, keyboard = PasswordKeyboard,
                trailing = {
                    Btn("Generate", { SigningKeys.randomPassword().let { password = it; confirm = it }; showPassword = true }, padding = 14.dp)
                },
            )
            Field(
                "Confirm password", confirm, { confirm = it }, password = !showPassword, keyboard = PasswordKeyboard,
                error = "Not the same".takeIf { confirm.isNotEmpty() && confirm != password },
            )
            WarnNote("Export a backup after this and keep the password with it. If either is lost, phones must uninstall the apps before the next update.")
        }
    }
}

private val PasswordKeyboard = KeyboardOptions(keyboardType = KeyboardType.Password)

@Composable
private fun ColumnScope.KeyWarning(current: SigningKey?) = when {
    current == null -> WarnNote("No key yet. The first build makes an automatic key. Create or import your own key first if you will share these apps.")
    else -> WarnNote("This replaces the current key. Apps signed with the old key can't be updated with the new one.")
}

/** The name of a picked file. */
private fun nameOf(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment.orEmpty()
