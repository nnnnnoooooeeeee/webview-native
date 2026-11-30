package com.webview.packer

import com.android.apksig.ApkVerifier
import com.android.apksig.internal.apk.AndroidBinXmlParser
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.util.zip.ZipFile
import javax.imageio.ImageIO

class PackerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val template by lazy { Template.load(File(System.getProperty("template.dir"))) }
    private val templateIcon = File(System.getProperty("template.icon"))

    private fun app(config: String): File = temp.newFolder().also { dir ->
        File(dir, "config.json").writeText(config)
        templateIcon.copyTo(File(dir, "icon.png"))
    }

    private val shop = """{"appName": " Toko Ébène 🛒 ", "appUrl": "https://example.com/a?b=c&d=é", "applicationId": "com.example.shop",
        "versionName": "2.3.4", "iconBackground": "#E0E0FF", "pullToRefresh": false}"""

    //========== BUILD ==========

    @Test
    fun buildsASignedApp() {
        val key = SigningKey.debugKey(File(temp.root, "debug.keystore"))
        val output = File(temp.root, "out/shop.apk")
        val steps = mutableListOf<String>()
        Packer.build(template, AppSettings.load(app(shop)), key, 42, output) { steps += it }

        assertEquals(listOf("Setting name, package and version", "Drawing the icons", "Packing the APK", "Signing"), steps)
        assertEquals("only the APK is left", listOf("shop.apk"), output.parentFile.list()!!.toList())
        val result = ApkVerifier.Builder(output).build().verify()
        assertTrue("Not verified: ${result.errors}", result.isVerified)
        assertTrue(result.isVerifiedUsingV2Scheme && result.isVerifiedUsingV3Scheme)
        assertEquals(key.chain.single(), result.signerCertificates.single())

        ZipFile(output).use { zip ->
            fun bytes(name: String) = zip.getInputStream(zip.getEntry(name)).readBytes()
            val values = manifestValues(bytes("AndroidManifest.xml"))
            assertEquals("com.example.shop", values["manifest/package"])
            assertEquals(42, values["manifest/versionCode"])
            assertEquals("2.3.4", values["manifest/versionName"])
            assertEquals("Toko Ébène 🛒", values["application/label"])
            val config = JSONObject(String(bytes("assets/webview.json")))
            assertEquals("https://example.com/a?b=c&d=é", config.getString("url"))
            assertFalse(config.getBoolean("pullToRefresh"))

            assertEquals(15, template.icons.size)
            for (icon in template.icons) {
                val image = ImageIO.read(bytes(icon.entry).inputStream())
                assertEquals(icon.size, image.width)
                assertEquals(icon.size, image.height)
                if (icon.kind == "background") assertEquals(0xFFE0E0FF.toInt(), image.getRGB(0, 0))
            }
        }
    }

    @Test
    fun replacesAnOlderApk() {
        val output = temp.newFile("shop.apk").apply { writeText("old") }
        Packer.build(template, AppSettings.load(app(shop)), SigningKey.debugKey(File(temp.root, "debug.keystore")), 1, output) {}
        assertTrue(ApkVerifier.Builder(output).build().verify().isVerified)
    }

    /** The template's own icons come from Gradle, so drawing them again must give the same pixels. */
    @Test
    fun drawsTheSameIconsAsGradle() {
        val source = ImageIO.read(templateIcon)
        ZipFile(template.apk).use { zip ->
            for (icon in template.icons) {
                val gradle = ImageIO.read(zip.getInputStream(zip.getEntry(icon.entry)))
                val ours = ImageIO.read(Icons.render(source, icon, 0xFFFFFF).inputStream())
                assertArrayEquals("${icon.kind} ${icon.size}", pixels(gradle), pixels(ours))
            }
        }
    }

    @Test
    fun keepsThePixelsOfAnOpaqueIcon() {
        val photo = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
        for (x in 0 until 64) for (y in 0 until 64) photo.setRGB(x, y, 0xFF000000.toInt() or (x * 4 shl 16) or (y * 4))
        val png = ImageIO.read(Icons.render(photo, TemplateIcon("", "legacy", 64), 0).inputStream())
        assertFalse(png.colorModel.hasAlpha())
        assertArrayEquals(pixels(photo), pixels(png))
    }

    private fun pixels(image: BufferedImage) = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)

    //========== SETTINGS ==========

    @Test
    fun rejectsWrongSettings() {
        fun error(config: String) = assertThrows(IllegalArgumentException::class.java) { AppSettings.load(app(config)) }.message!!
        assertTrue(error(shop.replace("com.example.shop", "shop")).contains("applicationId"))
        assertTrue(error(shop.replace("https://", "ftp://")).contains("appUrl"))
        assertTrue(error(shop.replace("#E0E0FF", "red")).contains("iconBackground"))
        assertTrue(error(shop.replace("false", "\"no\"")).contains("pullToRefresh"))
        assertTrue(error(shop.replace("2.3.4", " ")).contains("versionName"))
        assertTrue(error("{").contains("Invalid JSON"))
    }

    @Test
    fun optionalSettingsHaveDefaults() {
        val app = AppSettings.load(app("""{"appName": "A", "appUrl": "http://a", "applicationId": "a.b", "versionName": "1"}"""))
        assertEquals(0xFFFFFF, app.iconBackground)
        assertTrue(app.pullToRefresh)
    }

    //========== SIGNING KEY ==========

    @Test
    fun createsTheDebugKeyOnlyOnce() {
        val file = File(temp.root, "new/debug.keystore")
        val first = SigningKey.debugKey(file)
        assertEquals(first.chain, SigningKey.debugKey(file).chain)
        assertEquals(listOf("debug.keystore"), file.parentFile.list()!!.toList())
    }

    @Test
    fun readsKeyPropertiesWithJksAndPkcs12() {
        val debug = SigningKey.debugKey(File(temp.root, "debug.keystore"))
        for (type in listOf("JKS", "PKCS12")) {
            val root = temp.newFolder()
            // Only JKS allows a key password of its own.
            val keyPassword = if (type == "JKS") "key-secret" else "store-secret"
            val store = KeyStore.getInstance(type).apply { load(null, null) }
            store.setKeyEntry("upload", debug.privateKey, keyPassword.toCharArray(), debug.chain.toTypedArray())
            File(root, "my.jks").outputStream().use { store.store(it, "store-secret".toCharArray()) }
            fun props(password: String, alias: String = "upload") = File(root, "key.properties")
                .writeText("storeFile=my.jks\nstorePassword=$password\nkeyAlias=$alias\nkeyPassword=$keyPassword\n")

            fun error() = assertThrows(IllegalArgumentException::class.java) { SigningKey.load(root) }.message!!
            props("store-secret")
            assertEquals(debug.chain, SigningKey.load(root).chain)
            props("wrong")
            assertTrue(error().contains("Wrong keystore password"))
            props("store-secret", alias = "other")
            assertTrue(error().contains("other"))
        }
    }

    private fun manifestValues(xml: ByteArray): Map<String, Any> {
        val parser = AndroidBinXmlParser(ByteBuffer.wrap(xml))
        val values = mutableMapOf<String, Any>()
        while (parser.next() != AndroidBinXmlParser.EVENT_END_DOCUMENT) {
            if (parser.eventType != AndroidBinXmlParser.EVENT_START_ELEMENT) continue
            for (i in 0 until parser.attributeCount) {
                values["${parser.name}/${parser.getAttributeName(i)}"] =
                    if (parser.getAttributeValueType(i) == AndroidBinXmlParser.VALUE_TYPE_INT) parser.getAttributeIntValue(i)
                    else parser.getAttributeStringValue(i)
            }
        }
        return values
    }
}
