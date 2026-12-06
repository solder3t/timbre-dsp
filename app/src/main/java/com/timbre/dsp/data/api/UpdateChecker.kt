package com.timbre.dsp.data.api

import android.util.Log
import com.google.gson.JsonParser
import com.timbre.dsp.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val isAvailable: Boolean,
    val latestVersion: String,
    val changelog: String,
    val apkUrl: String?,
    val releaseUrl: String,
    val hadError: Boolean = false
)

object UpdateChecker {

    private const val TAG = "UpdateChecker"
    private const val GITHUB_RELEASES_URL = "https://api.github.com/repos/solder3t/timbre-dsp/releases/latest"
    private const val FALLBACK_RELEASES_URL = "https://github.com/solder3t/timbre-dsp/releases"

    val CURRENT_VERSION: String
        get() = BuildConfig.VERSION_NAME

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdates(currentVersion: String = CURRENT_VERSION): UpdateInfo = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(GITHUB_RELEASES_URL)
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "Timbre-DSP-App")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Update check HTTP error: ${response.code}")
                    return@withContext UpdateInfo(
                        isAvailable = false,
                        latestVersion = currentVersion,
                        changelog = "",
                        apkUrl = null,
                        releaseUrl = FALLBACK_RELEASES_URL,
                        hadError = true
                    )
                }

                val body = response.body.string()
                if (body.isBlank()) {
                    return@withContext UpdateInfo(
                        isAvailable = false,
                        latestVersion = currentVersion,
                        changelog = "",
                        apkUrl = null,
                        releaseUrl = FALLBACK_RELEASES_URL,
                        hadError = true
                    )
                }

                val json = JsonParser.parseString(body).asJsonObject
                val rawTag = json.get("tag_name")?.asString ?: ""
                val releaseName = json.get("name")?.asString ?: rawTag
                val changelog = json.get("body")?.asString ?: "Bug fixes and DSP engine improvements."
                val htmlUrl = json.get("html_url")?.asString ?: FALLBACK_RELEASES_URL

                val latestCleanVersion = rawTag
                    .removePrefix("v")
                    .substringBefore("-")
                    .trim()

                var fallbackApkUrl: String? = null
                var universalApkUrl: String? = null
                val assetsArray = json.getAsJsonArray("assets")
                if (assetsArray != null) {
                    for (assetElem in assetsArray) {
                        val assetObj = assetElem.asJsonObject
                        val name = assetObj.get("name")?.asString ?: ""
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            val url = assetObj.get("browser_download_url")?.asString
                            if (!url.isNullOrBlank()) {
                                if (fallbackApkUrl == null) fallbackApkUrl = url
                                if (name.contains("universal", ignoreCase = true) ||
                                    !name.contains("armeabi") && !name.contains("x86") && !name.contains("arm64")
                                ) {
                                    universalApkUrl = url
                                }
                            }
                        }
                    }
                }

                val apkDownloadUrl = universalApkUrl ?: fallbackApkUrl
                val isNewer = isVersionNewer(latestCleanVersion, currentVersion)

                return@withContext UpdateInfo(
                    isAvailable = isNewer,
                    latestVersion = latestCleanVersion.ifBlank { releaseName },
                    changelog = changelog,
                    apkUrl = apkDownloadUrl,
                    releaseUrl = htmlUrl,
                    hadError = false
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking for updates", e)
            return@withContext UpdateInfo(
                isAvailable = false,
                latestVersion = currentVersion,
                changelog = "",
                apkUrl = null,
                releaseUrl = FALLBACK_RELEASES_URL,
                hadError = true
            )
        }
    }

    fun isVersionNewer(latest: String, current: String): Boolean {
        if (latest.isBlank() || current.isBlank()) return false
        val latestParts = latest.split(".").mapNotNull { it.toIntOrNull() }
        val currentParts = current.split(".").mapNotNull { it.toIntOrNull() }

        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }
}
