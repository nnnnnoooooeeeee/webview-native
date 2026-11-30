package com.webview.packer

import com.webview.builder.sign.SelfSignedCertificate
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Properties

//========== SIGNING KEY ==========

/**
 * The same key a Gradle build uses, so APKs of both kinds update each other:
 * the release key from key.properties, else this computer's Android debug key.
 */
class SigningKey(val privateKey: PrivateKey, val chain: List<X509Certificate>) {

    companion object {
        private const val DEBUG_PASSWORD = "android"
        private const val DEBUG_ALIAS = "androiddebugkey"

        fun load(root: File): SigningKey {
            val file = File(root, "key.properties")
            if (!file.isFile) return debugKey(debugKeystore())
            val props = Properties().apply { file.inputStream().use { load(it) } }
            fun prop(name: String): String? = props.getProperty(name)?.takeIf { it.isNotEmpty() }
            fun required(name: String) = requireNotNull(prop(name)) { "\"$name\" is missing in key.properties" }
            val path = File(required("storeFile"))
            val storePassword = required("storePassword")
            return read(
                // Relative paths are relative to the project folder, as in Gradle.
                if (path.isAbsolute) path else File(root, path.path),
                storePassword,
                required("keyAlias"),
                prop("keyPassword") ?: storePassword,
            )
        }

        fun read(file: File, storePassword: String, alias: String, keyPassword: String): SigningKey {
            require(file.isFile) { "Keystore not found: $file" }
            val store = try {
                KeyStore.getInstance(file, storePassword.toCharArray()) // JKS or PKCS#12
            } catch (e: Exception) {
                throw IllegalArgumentException("Wrong keystore password, or not a keystore file: $file")
            }
            require(store.isKeyEntry(alias)) { "No key named '$alias' in $file" }
            val key = try {
                store.getKey(alias, keyPassword.toCharArray()) as PrivateKey
            } catch (e: Exception) {
                throw IllegalArgumentException("Wrong password for the key '$alias' in $file")
            }
            return SigningKey(key, store.getCertificateChain(alias).map { it as X509Certificate })
        }

        //========== DEBUG KEY ==========

        /** Where the Android Gradle plugin keeps the debug key. */
        private fun debugKeystore(): File {
            fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }?.let(::File)
            val dir = env("ANDROID_USER_HOME")
                ?: (env("ANDROID_PREFS_ROOT") ?: env("ANDROID_SDK_HOME") ?: File(System.getProperty("user.home"))).resolve(".android")
            return File(dir, "debug.keystore")
        }

        /** Reads the debug key, or creates it like Android's tools do. Never replaces an existing file. */
        fun debugKey(file: File): SigningKey {
            if (!file.exists()) createDebugKey(file)
            return read(file, DEBUG_PASSWORD, DEBUG_ALIAS, DEBUG_PASSWORD)
        }

        private fun createDebugKey(file: File) {
            val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val certificate = SelfSignedCertificate.create(keys, "Android Debug", "Android", "US", years = 30)
            val password = DEBUG_PASSWORD.toCharArray()
            val store = KeyStore.getInstance("PKCS12").apply { load(null, null) }
            store.setKeyEntry(DEBUG_ALIAS, keys.private, password, arrayOf(certificate))
            file.parentFile.mkdirs()
            val temp = File.createTempFile("debug", ".keystore", file.parentFile)
            try {
                temp.outputStream().use { store.store(it, password) }
                Files.move(temp.toPath(), file.toPath()) // fails when another build just made one
            } catch (e: FileAlreadyExistsException) {
                // Use that one.
            } finally {
                temp.delete()
            }
        }
    }
}
