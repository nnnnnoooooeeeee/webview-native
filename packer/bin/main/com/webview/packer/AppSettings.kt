package com.webview.packer

import org.json.JSONException
import org.json.JSONObject
import java.io.File

//========== APP SETTINGS ==========

/** apps/<folder>/config.json, with the same rules as app/build.gradle.kts. */
class AppSettings(
    val appName: String,
    val appUrl: String,
    val applicationId: String,
    val versionName: String,
    /** RGB color of the adaptive icon's background. */
    val iconBackground: Int,
    val pullToRefresh: Boolean,
    val icon: File,
) {
    companion object {
        private val APP_ID = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
        private val URL = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
        private val COLOR = Regex("^#[0-9a-fA-F]{6}$")

        fun load(dir: File): AppSettings {
            val file = File(dir, "config.json")
            val icon = File(dir, "icon.png")
            require(file.isFile) { "Missing $file" }
            require(icon.isFile) { "Missing $icon" }
            val json = try {
                JSONObject(file.readText())
            } catch (e: JSONException) {
                throw IllegalArgumentException("Invalid JSON in $file: ${e.message}")
            }

            fun text(key: String): String {
                val value = json.opt(key)
                require(value is String && value.isNotBlank()) { "\"$key\" is required in $file" }
                return value.trim()
            }

            val appUrl = text("appUrl")
            require(URL.matches(appUrl)) { "\"appUrl\" must be an http:// or https:// URL in $file" }
            val applicationId = text("applicationId")
            require(APP_ID.matches(applicationId)) {
                "\"applicationId\" must look like com.company.app (got \"$applicationId\") in $file"
            }
            val background = (json.opt("iconBackground") as? String)?.trim() ?: "#FFFFFF"
            require(COLOR.matches(background)) { "\"iconBackground\" must be a hex color like #FFFFFF in $file" }
            val pullToRefresh = when (val value = json.opt("pullToRefresh")) {
                null, JSONObject.NULL -> true
                is Boolean -> value
                else -> throw IllegalArgumentException("\"pullToRefresh\" must be true or false in $file")
            }
            return AppSettings(
                appName = text("appName"),
                appUrl = appUrl,
                applicationId = applicationId,
                versionName = text("versionName"),
                iconBackground = background.drop(1).toInt(16),
                pullToRefresh = pullToRefresh,
                icon = icon,
            )
        }
    }
}
