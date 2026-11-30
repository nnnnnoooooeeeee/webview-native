package com.webview.packer

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageTypeSpecifier
import javax.imageio.ImageWriteParam

//========== LAUNCHER ICONS ==========
// Draws the same pixels as GenerateAppIcons in app/build.gradle.kts.

object Icons {

    fun render(source: BufferedImage, icon: TemplateIcon, background: Int): ByteArray = png(
        when (icon.kind) {
            "background" -> solid(Color(background), icon.size)
            "legacy", "foreground" -> resize(source, icon.size)
            else -> throw IllegalArgumentException("Unknown icon kind ${icon.kind}")
        }
    )

    /** Halves the image step by step before the final resize, for a sharp, smooth result. */
    private fun resize(source: BufferedImage, size: Int): BufferedImage {
        var image = source
        while (image.width / 2 >= size && image.height / 2 >= size) {
            image = draw(image, image.width / 2, image.height / 2)
        }
        return draw(image, size, size)
    }

    private fun draw(source: BufferedImage, width: Int, height: Int): BufferedImage {
        val target = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = target.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.drawImage(source, 0, 0, width, height, null)
        g.dispose()
        return target
    }

    private fun solid(color: Color, size: Int): BufferedImage {
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.color = color
        g.fillRect(0, 0, size, size)
        g.dispose()
        return image
    }

    /** PNG at the highest compression, without the alpha channel when every pixel is opaque. */
    private fun png(image: BufferedImage): ByteArray {
        val packed = withoutUnusedAlpha(image)
        val writer = ImageIO.getImageWriters(ImageTypeSpecifier.createFromRenderedImage(packed), "png").next()
        val bytes = ByteArrayOutputStream()
        try {
            ImageIO.createImageOutputStream(bytes).use { out ->
                writer.output = out
                val param = writer.defaultWriteParam
                if (param.canWriteCompressed()) {
                    param.compressionMode = ImageWriteParam.MODE_EXPLICIT
                    param.compressionQuality = 0f // smallest file; PNG is lossless
                }
                writer.write(null, IIOImage(packed, null, null), param)
            }
        } finally {
            writer.dispose()
        }
        return bytes.toByteArray()
    }

    private fun withoutUnusedAlpha(image: BufferedImage): BufferedImage {
        if (!image.colorModel.hasAlpha()) return image
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        if (pixels.any { it ushr 24 != 0xFF }) return image
        return BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, width, height, pixels, 0, width)
        }
    }
}
