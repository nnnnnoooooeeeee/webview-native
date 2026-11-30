package com.webview.packer

import com.webview.builder.build.ApkWriter
import com.webview.builder.build.ManifestPatcher
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile
import javax.imageio.ImageIO

//========== TEMPLATE ==========

class TemplateIcon(val entry: String, val kind: String, val size: Int)

/** The ready-made APK and the placeholders inside it (template.json, see builder/build.gradle.kts). */
class Template(
    val apk: File,
    val appName: String,
    val applicationId: String,
    val versionName: String,
    val configAsset: String,
    val icons: List<TemplateIcon>,
) {
    fun manifest(): ByteArray = ZipFile(apk).use { zip ->
        val entry = requireNotNull(zip.getEntry(MANIFEST)) { "The template APK has no $MANIFEST" }
        zip.getInputStream(entry).use { it.readBytes() }
    }

    companion object {
        fun load(dir: File): Template {
            val apk = File(dir, "template.apk")
            val info = File(dir, "template.json")
            require(apk.isFile && info.isFile) { "The template is missing in $dir" }
            val json = JSONObject(info.readText())
            val icons = json.getJSONArray("icons").let { array ->
                List(array.length()) { i ->
                    val icon = array.getJSONObject(i)
                    TemplateIcon(icon.getString("entry"), icon.getString("kind"), icon.getInt("size"))
                }
            }
            return Template(
                apk = apk,
                appName = json.getString("appName"),
                applicationId = json.getString("applicationId"),
                versionName = json.getString("versionName"),
                configAsset = json.getString("configAsset"),
                icons = icons,
            )
        }
    }
}

const val MANIFEST = "AndroidManifest.xml"

//========== PACKER ==========

object Packer {

    /** Builds [app] from [template] and signs it. [output] only appears once it is complete. */
    fun build(template: Template, app: AppSettings, key: SigningKey, number: Int, output: File, step: (String) -> Unit) {
        val replacements = mutableMapOf<String, ByteArray>()

        step("Setting name, package and version")
        replacements[MANIFEST] = ManifestPatcher.patch(
            template.manifest(),
            packageName = template.applicationId to app.applicationId,
            strings = mapOf(template.appName to app.appName, template.versionName to app.versionName),
            versionCode = number,
        )
        val config = JSONObject().put("url", app.appUrl).put("pullToRefresh", app.pullToRefresh)
        replacements[template.configAsset] = (config.toString(2) + "\n").toByteArray()

        step("Drawing the icons")
        val source = requireNotNull(ImageIO.read(app.icon)) { "${app.icon} is not a valid PNG image" }
        for (icon in template.icons) replacements[icon.entry] = Icons.render(source, icon, app.iconBackground)

        step("Packing the APK")
        output.parentFile.mkdirs()
        val unsigned = File.createTempFile("packer", "-unsigned.tmp", output.parentFile)
        val signed = File.createTempFile("packer", "-signed.tmp", output.parentFile)
        try {
            ApkWriter.repack(template.apk, unsigned, replacements)

            step("Signing")
            ApkWriter.sign(unsigned, signed, key.privateKey, key.chain)
            Files.move(signed.toPath(), output.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            unsigned.delete()
            signed.delete()
        }
    }
}
