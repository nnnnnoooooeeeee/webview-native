package com.webview.builder.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.webview.builder.data.Validation
import java.io.File
import java.util.Locale

//========== SCREEN LAYOUT ==========
// Every screen: a head row, a body (icons or a white sheet) and the dock.

private val Gutter = 14.dp

@Composable
fun ScreenFrame(
    head: @Composable RowScope.() -> Unit,
    dock: @Composable ColumnScope.() -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().background(palette.ground), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = head,
            )
            body()
            Column(
                Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 10.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(28.dp)).background(palette.sheet).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = dock,
            )
        }
    }
}

/** The head of the screens reached from the dock: back button, title and an optional button. */
@Composable
fun RowScope.BackHead(title: String, onBack: () -> Unit, backLabel: String = "Back to apps", action: @Composable () -> Unit = {}) {
    IconBtn(AppIcons.Back, backLabel, onBack)
    Title(title, Modifier.weight(1f))
    action()
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 4.dp), style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** The white card that fills the space between head and dock, and scrolls when needed. */
@Composable
fun ColumnScope.Sheet(gap: Dp = 12.dp, inset: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(
        Modifier.weight(1f).fillMaxWidth().padding(horizontal = Gutter).clip(RoundedCornerShape(28.dp)).background(palette.sheet),
    ) {
        val height = maxHeight
        // At least as high as the card, so a weighted spacer can push content to the bottom.
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height).padding(inset),
            verticalArrangement = Arrangement.spacedBy(gap),
            content = content,
        )
    }
}

/** The screens in the dock, in the same order as on the desktop. */
enum class DockTab(val label: String, val icon: ImageVector) {
    OUTPUT("Output", AppIcons.Folder),
    SIGNING("Signing", AppIcons.Key),
    SETTINGS("Settings", AppIcons.Sliders),
}

/** The dock's section row. The dot on Signing means there is no release key yet. */
@Composable
fun DockTabs(active: DockTab?, warnKey: Boolean, enabled: Boolean = true, onOpen: (DockTab) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (tab in DockTab.entries) {
            val on = tab == active
            Column(
                Modifier.weight(1f).alpha(if (enabled) 1f else 0.45f).clip(RoundedCornerShape(20.dp))
                    .background(if (on) palette.well else Color.Transparent)
                    .selectable(selected = on, enabled = enabled, role = Role.Tab) { if (!on) onOpen(tab) }
                    .heightIn(min = 52.dp).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Box {
                    Icon(tab.icon, contentDescription = null, modifier = Modifier.size(21.dp))
                    if (tab == DockTab.SIGNING && warnKey) {
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-2).dp).size(10.dp)
                                .clip(CircleShape).background(palette.warnDot).border(2.dp, palette.sheet, CircleShape)
                                .semantics { contentDescription = "No release key" },
                        )
                    }
                }
                Text(tab.label, style = Type.tab, maxLines = 1)
            }
        }
    }
}

/** The dock's row of buttons. */
@Composable
fun DockActions(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

//========== BUTTONS ==========

enum class Kind { TONAL, PRIMARY, OK, BAD, BARE, BAD_TEXT }

@Composable
private fun Kind.colors(): Pair<Color, Color> = when (this) {
    Kind.TONAL -> palette.well to palette.ink
    Kind.PRIMARY -> palette.pri to palette.onPri
    Kind.OK -> palette.ok to palette.onOk
    Kind.BAD -> palette.bad to palette.onBad
    Kind.BARE -> Color.Transparent to palette.ink
    Kind.BAD_TEXT -> Color.Transparent to palette.bad
}

@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: Kind = Kind.TONAL,
    small: Boolean = false,
    enabled: Boolean = true,
    padding: Dp = if (small) 14.dp else 20.dp,
    style: TextStyle = Type.button,
) {
    val (container, content) = kind.colors()
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).clip(RoundedCornerShape(if (small) 16.dp else 20.dp)).background(container)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = if (small) 44.dp else 48.dp).padding(horizontal = padding),
        contentAlignment = Alignment.Center,
    ) {
        val weight = if (kind == Kind.TONAL || kind == Kind.BARE || kind == Kind.BAD_TEXT) FontWeight.Bold else FontWeight.ExtraBold
        Text(text, color = content, style = style.merge(TextStyle(fontWeight = weight)), maxLines = 1, softWrap = false)
    }
}

@Composable
fun IconBtn(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    enabled: Boolean = true,
) {
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).size(if (small) 44.dp else 48.dp)
            .clip(RoundedCornerShape(if (small) 16.dp else 20.dp)).background(palette.well)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp)) }
}

/** A row of choices; the chosen one is filled. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, value: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(palette.well).padding(4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for ((option, label) in options) {
            val on = option == value
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) palette.pri else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onPick(option) }.heightIn(min = 44.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) palette.onPri else palette.ink, style = Type.button, maxLines = 1) }
        }
    }
}

@Composable
fun SwitchRow(title: String, text: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.55f).clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = if (text == null) Type.body else Type.strong)
            if (text != null) Text(text, style = Type.small, color = palette.soft)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

//========== FIELDS ==========

private val FieldShape = RoundedCornerShape(16.dp)

/** A caption with the field's error next to it. */
@Composable
private fun Caption(label: String, error: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = Type.label, color = palette.soft, maxLines = 1)
        if (error != null) Text(error, style = Type.label, color = palette.bad, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    placeholder: String = "",
    enabled: Boolean = true,
    password: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    lines: Int = 1,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Caption(label, error)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Input(
                label, value, onValue, Modifier.weight(1f), error != null, placeholder, enabled, password, keyboard, lines,
                height = if (lines > 1) 62.dp else 48.dp,
            )
            trailing?.invoke()
        }
    }
}

/** The bare input box, without a visible caption. */
@Composable
fun Input(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    placeholder: String = "",
    enabled: Boolean = true,
    password: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    lines: Int = 1,
    height: Dp = 48.dp,
    style: TextStyle = Type.input,
    inset: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val border = when {
        error -> palette.bad
        focused -> palette.pri
        else -> Color.Transparent
    }
    BasicTextField(
        value = value,
        onValueChange = onValue,
        modifier = modifier.alpha(if (enabled) 1f else 0.75f).semantics { contentDescription = label },
        enabled = enabled,
        textStyle = style.copy(color = palette.ink),
        keyboardOptions = keyboard,
        singleLine = lines == 1,
        maxLines = lines,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        interactionSource = source,
        cursorBrush = SolidColor(palette.pri),
        decorationBox = { input ->
            Box(
                Modifier.clip(FieldShape).background(palette.well).border(2.dp, border, FieldShape).heightIn(min = height).padding(inset),
                contentAlignment = if (lines > 1) Alignment.TopStart else Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, style = style.copy(textAlign = TextAlign.Start), color = palette.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { input() }
            }
        },
    )
}

/** A field that opens a menu of [options]. */
@Composable
fun <T> Choice(
    label: String,
    options: List<T>,
    value: T,
    text: (T) -> String,
    modifier: Modifier = Modifier,
    font: (T) -> FontFamily = { Nunito },
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Caption(label)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().clip(FieldShape).background(palette.well)
                        .clickable(onClickLabel = label, role = Role.DropdownList) { open = true }
                        .heightIn(min = 48.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text(value), Modifier.weight(1f), style = Type.input.copy(fontFamily = font(value)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(AppIcons.Down, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = palette.sheet) {
                    for (option in options) DropdownMenuItem(
                        text = { Text(text(option), style = Type.input.copy(fontFamily = font(option))) },
                        onClick = { open = false; onPick(option) },
                    )
                }
            }
            trailing?.invoke(this)
        }
    }
}

//========== COLORS ==========

fun parseColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.White)

@Composable
fun Swatches(colors: List<String>, value: String, label: String, modifier: Modifier = Modifier, arrangement: Arrangement.Horizontal = Arrangement.spacedBy(7.dp), onPick: (String) -> Unit) {
    Row(modifier.selectableGroup(), horizontalArrangement = arrangement) {
        for (hex in colors) {
            val on = hex.equals(value, ignoreCase = true)
            Box(
                Modifier.size(30.dp).clip(CircleShape).border(if (on) 2.dp else 1.dp, if (on) palette.pri else palette.line, CircleShape)
                    .padding(if (on) 4.dp else 3.dp).clip(CircleShape).background(parseColor(hex))
                    .selectable(selected = on, role = Role.RadioButton) { onPick(hex) }
                    .semantics { contentDescription = "$label $hex" },
            )
        }
    }
}

/** Ready-made colors, a picker for any color and the color's code. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorRow(label: String, colors: List<String>, value: String, onPick: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Caption(label)
        // On a narrow phone the code moves to its own line.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Swatches(colors, value, label, onPick = onPick)
            val dash = palette.dash
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(parseColor(value))
                    .drawBehind { dashedBorder(dash, 12.dp.toPx()) }
                    .toggleable(picking, role = Role.Button) { picking = it }
                    .semantics { contentDescription = "$label, any color" },
            )
            HexInput("$label code", value, Modifier.weight(1f).widthIn(min = 80.dp), onPick)
        }
        if (picking) AnyColor(label, value, onPick)
    }
}

/** A color's #RRGGBB code; only complete codes are passed on. */
@Composable
fun HexInput(label: String, value: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value.uppercase()) }
    Input(
        label, text,
        onValue = { typed ->
            text = typed.trim().uppercase().take(7)
            if (Validation.isColor(text)) onPick(text)
        },
        modifier = modifier, error = !Validation.isColor(text), height = 40.dp,
        style = Type.mono.copy(textAlign = TextAlign.Center), inset = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
    )
}

/** Sliders for any color, by hue, saturation and brightness. */
@Composable
private fun AnyColor(label: String, value: String, onPick: (String) -> Unit) {
    // Kept apart from the color: gray and black have no hue to read back.
    val hsv = remember { mutableStateOf(hsvOf(value)) }
    if (hexOf(hsv.value) != value.uppercase()) hsv.value = hsvOf(value)
    fun change(part: Int, to: Float) {
        hsv.value = hsv.value.copyOf().also { it[part] = to }
        onPick(hexOf(hsv.value))
    }
    LabelledSlider("$label hue", hsv.value[0], 0f..360f) { change(0, it) }
    LabelledSlider("$label saturation", hsv.value[1], 0f..1f) { change(1, it) }
    LabelledSlider("$label brightness", hsv.value[2], 0f..1f) { change(2, it) }
}

private fun hsvOf(hex: String) = FloatArray(3).also {
    android.graphics.Color.colorToHSV(runCatching { android.graphics.Color.parseColor(hex) }.getOrDefault(-1), it)
}

private fun hexOf(hsv: FloatArray) = "#%06X".format(Locale.ROOT, android.graphics.Color.HSVToColor(hsv) and 0xFFFFFF)

@Composable
fun LabelledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, text: String? = null, onValue: (Float) -> Unit) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = Type.label, color = palette.soft)
            if (text != null) Text(text, style = Type.label, color = palette.soft)
        }
        Slider(value = value, onValueChange = onValue, valueRange = range, modifier = Modifier.semantics { contentDescription = label })
    }
}

//========== APP ICONS ==========

fun androidx.compose.ui.graphics.drawscope.DrawScope.dashedBorder(color: Color, radius: Float) {
    val width = 2.dp.toPx()
    val dash = 6.dp.toPx()
    drawRoundRect(
        color, topLeft = Offset(width / 2, width / 2), size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(radius), style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.7f))),
    )
}

/**
 * The app's icon on its icon background color; its initials when the image
 * can't be read. [share] is how much of the tile the image fills. [stamp]
 * forces a reload after an edit.
 */
@Composable
fun AppTile(
    iconFile: File?,
    background: String,
    initials: String,
    size: Dp = 62.dp,
    share: Float = 0.7f,
    stamp: Long = iconFile?.lastModified() ?: 0,
) {
    val bitmap = remember(iconFile?.path, stamp) {
        runCatching { BitmapFactory.decodeFile(iconFile?.path)?.asImageBitmap() }.getOrNull()
    }
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        Modifier.size(size).shadow(2.dp, shape).clip(shape).background(parseColor(background)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, modifier = Modifier.size(size * share), contentScale = ContentScale.Fit)
        } else {
            Text(
                initials, style = Type.strong.copy(fontSize = Type.strong.fontSize * (size / 62.dp) * 1.2f),
                color = parseColor(TextIcon.inkOn(background)), maxLines = 1,
            )
        }
    }
}

/** A dashed tile with an icon, for something that is not there yet. */
@Composable
fun EmptyTile(icon: ImageVector, size: Dp = 62.dp, modifier: Modifier = Modifier) {
    val color = palette.dash
    Box(
        modifier.size(size).drawBehind { dashedBorder(color, size.toPx() * 0.32f) },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = palette.pri, modifier = Modifier.size(size * 0.42f)) }
}

/** What the ring around an app's icon shows. */
sealed interface Ring {
    data object None : Ring
    data class Solid(val color: Color) : Ring
    data class Progress(val share: Float) : Ring
}

/** An app's tile with a ring around it and an optional round badge on its corner. */
@Composable
fun RingTile(ring: Ring, size: Dp = 72.dp, width: Dp = 5.dp, badge: (@Composable () -> Unit)? = null, tile: @Composable () -> Unit) {
    val done = palette.pri
    val rest = palette.rest
    val share by animateFloatAsState((ring as? Ring.Progress)?.share ?: 0f, label = "progress")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                val radius = CornerRadius(this.size.width * 0.345f)
                when (ring) {
                    Ring.None -> Unit
                    is Ring.Solid -> drawRoundRect(ring.color, cornerRadius = radius)
                    is Ring.Progress -> {
                        drawRoundRect(rest, cornerRadius = radius)
                        val outline = Path().apply { addRoundRect(RoundRect(0f, 0f, this@drawBehind.size.width, this@drawBehind.size.height, radius)) }
                        // A pie larger than the tile, cut to its shape.
                        clipPath(outline) {
                            drawArc(
                                done, startAngle = -90f, sweepAngle = 360f * share, useCenter = true,
                                topLeft = Offset(-this.size.width / 2, -this.size.height / 2), size = this.size * 2f,
                            )
                        }
                    }
                }
            }.padding(width),
            contentAlignment = Alignment.Center,
        ) { tile() }
        if (badge != null) Box(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp)) { badge() }
    }
}

@Composable
fun Badge(icon: ImageVector, container: Color, content: Color, border: Color = palette.ground, size: Dp = 24.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(border).padding(2.dp).clip(CircleShape).background(container),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(size / 2)) }
}

//========== NOTES, PROGRESS ==========

@Composable
fun Note(text: String, container: Color, content: Color, icon: ImageVector = AppIcons.Alert) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(container).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        Text(text, style = Type.small, color = content)
    }
}

@Composable
fun WarnNote(text: String) = Note(text, palette.warnBg, palette.warnInk)

@Composable
fun BadNote(text: String) = Note(text, palette.badBg, palette.badInk)

/** A big tinted icon for the top of a sheet or panel. */
@Composable
fun Hero(icon: ImageVector, container: Color, content: Color, size: Dp = 72.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(container), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(size / 2))
    }
}

@Composable
fun Track(share: Float, color: Color, modifier: Modifier = Modifier) {
    val width by animateFloatAsState(share, label = "track")
    Box(modifier.heightIn(min = 8.dp, max = 8.dp).clip(CircleShape).background(palette.well)) {
        Box(Modifier.fillMaxWidth(width).heightIn(min = 8.dp).clip(CircleShape).background(color))
    }
}

/** Name and value pairs. */
@Composable
fun Facts(facts: List<Pair<String, String>>, gap: Dp = 9.dp, mono: Set<String> = emptySet()) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for ((name, value) in facts) Row {
            Text(name, Modifier.width(108.dp), color = palette.soft)
            Text(value, Modifier.weight(1f), style = if (name in mono) Type.mono else Type.button)
        }
    }
}

//========== PANELS ==========

/** A dialog that slides up from the bottom, like on the desktop. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Panel(onDismiss: () -> Unit, gap: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = palette.sheet,
        contentColor = palette.ink,
        scrimColor = palette.scrim,
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
            content = content,
        )
    }
}

/** Cancel and the panel's own button, side by side. */
@Composable
fun PanelButtons(onCancel: () -> Unit, confirm: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn("Cancel", onCancel, Modifier.weight(1f))
        confirm()
    }
}

/** The head of a panel: a tinted icon, a title and a text below it. */
@Composable
fun PanelHead(icon: ImageVector, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Hero(icon, palette.badBg, palette.badInk, 56.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.title)
            Text(text, color = palette.soft)
        }
    }
}

@Composable
fun VSpace(height: Dp) = Spacer(Modifier.size(height))
