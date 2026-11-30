package com.webview.builder.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.webview.builder.R
import com.webview.builder.data.IconText
import java.io.ByteArrayOutputStream
import kotlin.math.hypot
import kotlin.math.min

//========== TEXT ICON ==========
// icon.png drawn from the user's own text, with the same rules as the desktop
// app (TEXT ICON in tool/web/app.js). Transparent, so the icon background color
// stays a separate setting.

object TextIcon {

    const val APP_FONT = "Nunito Sans"

    /** Font names offered on the phone, and Android's name for each of them. */
    private val families = linkedMapOf(
        APP_FONT to null,
        "Roboto" to "sans-serif",
        "Roboto Condensed" to "sans-serif-condensed",
        "Noto Serif" to "serif",
        "Roboto Mono" to "monospace",
        "Dancing Script" to "cursive",
        "Coming Soon" to "casual",
        "Cutive Mono" to "serif-monospace",
        "Carrois Gothic SC" to "sans-serif-smallcaps",
    )

    val fonts: List<String> get() = families.keys.toList()

    val textColors = listOf("#FFFFFF", "#1C1F4A", "#3B41A5", "#1F6B43", "#A8231B", "#8A4510")
    val backColors = listOf("#FFFFFF", "#E0E0FF", "#B3F1C6", "#FFDDB4", "#3B41A5", "#1B1B21")

    // Android shows 72 of the 108 dp of an adaptive icon, and the build insets icon.png
    // by 20% (64.8 dp): it fills 90% of the shown part. Launchers never cut into the
    // middle 66 dp circle, so text at 100% just fits into that circle.
    const val SHOWN = 0.9f
    private const val SAFE_CIRCLE = 66f / 64.8f
    private const val REFERENCE = 1000f // text size used for measuring

    /** Text color that can be read on a #RRGGBB background. */
    fun inkOn(color: String): String {
        val c = runCatching { Color.parseColor(color) }.getOrDefault(Color.WHITE)
        return if (Color.red(c) * 0.299 + Color.green(c) * 0.587 + Color.blue(c) * 0.114 > 140) "#1C1F4A" else "#FFFFFF"
    }

    /** The font for a menu entry; the app's own font for names this phone does not have. */
    fun family(font: String): FontFamily =
        families[font]?.let { FontFamily(Font(DeviceFontFamilyName(it), FontWeight.Normal)) } ?: Nunito

    fun paint(context: Context, t: IconText): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        val family = families[t.font]
        if (family != null) {
            val style = (if (t.bold) Typeface.BOLD else 0) or (if (t.italic) Typeface.ITALIC else 0)
            typeface = Typeface.create(family, style)
        } else {
            // One variable font file without an italic: weight from its axis, slant by skewing.
            typeface = context.resources.getFont(R.font.nunito_sans)
            fontVariationSettings = "'wght' ${if (t.bold) 700 else 400}"
            if (t.italic) textSkewX = -0.2f
        }
        color = runCatching { Color.parseColor(t.color) }.getOrDefault(Color.BLACK)
    }

    /** Draws the text into a square of [side] pixels, centered by its visible shape. */
    fun draw(canvas: Canvas, side: Float, t: IconText, paint: Paint) {
        val lines = t.text.trim().lines().map { it.trim() }
        paint.textSize = REFERENCE
        val bounds = lines.map { line -> Rect().also { paint.getTextBounds(line, 0, line.length, it) } }
        val gap = REFERENCE * 1.1f
        val width = bounds.maxOf { it.width() }.toFloat()
        val ascent = -bounds.first().top.toFloat()
        val height = ascent + bounds.last().bottom + gap * (lines.size - 1)
        if (width <= 0f || height <= 0f) return
        val scale = minOf(side / width, side / height, side * SAFE_CIRCLE / hypot(width, height)) * (min(t.size, 100) / 100f)
        paint.textSize = REFERENCE * scale
        lines.forEachIndexed { i, line ->
            val b = bounds[i]
            canvas.drawText(
                line,
                side / 2 - (b.left + b.width() / 2f) * scale,
                side / 2 + (ascent - height / 2 + gap * i) * scale,
                paint,
            )
        }
    }

    /** icon.png, 1024 × 1024. */
    fun png(context: Context, t: IconText): ByteArray {
        val bitmap = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap), 1024f, t, paint(context, t))
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }
}
