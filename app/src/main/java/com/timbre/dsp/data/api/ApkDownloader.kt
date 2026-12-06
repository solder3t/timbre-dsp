package com.timbre.dsp.data.api

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class DownloadProgress(
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val progress: Float = 0f,
    val isComplete: Boolean = false,
    val error: String? = null
)

sealed interface InstallResult {
    data object Launched : InstallResult
    data object NeedsInstallPermission : InstallResult
    data object Failed : InstallResult
}

object ApkDownloader {
    private const val TAG = "ApkDownloader"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun downloadApk(
        context: Context,
        url: String,
        version: String,
        onProgress: (DownloadProgress) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Remove stale downloaded APKs before fetching a new release
        updatesDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile) oldFile.delete()
        }

        val cleanVersion = version.removePrefix("v").removePrefix("V")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "latest" }
        val apkFile = File(updatesDir, "Timbre-DSP-v$cleanVersion.apk")
        val partFile = File(updatesDir, "Timbre-DSP-v$cleanVersion.apk.part")

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Timbre-DSP-App")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e(TAG, "Download failed with status: ${response.code}")
                    onProgress(DownloadProgress(error = "HTTP ${response.code}"))
                    return@withContext null
                }

                val body = response.body
                val totalBytes = body.contentLength()
                var bytesRead = 0L
                var lastEmitTime = 0L

                body.byteStream().use { inputStream ->
                    FileOutputStream(partFile).use { outputStream ->
                        val buffer = ByteArray(8192)
                        var read: Int
                        while (inputStream.read(buffer).also { read = it } != -1) {
                            currentCoroutineContext().ensureActive()
                            outputStream.write(buffer, 0, read)
                            bytesRead += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 80L || bytesRead == totalBytes) {
                                lastEmitTime = now
                                val progress = if (totalBytes > 0) bytesRead.toFloat() / totalBytes else 0f
                                onProgress(
                                    DownloadProgress(
                                        bytesDownloaded = bytesRead,
                                        totalBytes = totalBytes,
                                        progress = progress.coerceIn(0f, 1f)
                                    )
                                )
                            }
                        }
                        outputStream.flush()
                    }
                }

                if (!partFile.renameTo(apkFile)) {
                    partFile.copyTo(apkFile, overwrite = true)
                    partFile.delete()
                }

                Log.i(TAG, "APK downloaded to: ${apkFile.absolutePath}")
                onProgress(
                    DownloadProgress(
                        bytesDownloaded = apkFile.length(),
                        totalBytes = if (totalBytes > 0) totalBytes else apkFile.length(),
                        progress = 1.0f,
                        isComplete = true
                    )
                )
                apkFile
            }
        } catch (ce: CancellationException) {
            partFile.delete()
            apkFile.delete()
            throw ce
        } catch (e: Exception) {
            partFile.delete()
            apkFile.delete()
            Log.e(TAG, "Exception during APK download", e)
            onProgress(DownloadProgress(error = e.localizedMessage ?: "Download failed"))
            null
        }
    }

    fun installApk(context: Context, apkFile: File): InstallResult {
        return try {
            if (!apkFile.exists()) {
                Log.e(TAG, "APK file does not exist: ${apkFile.absolutePath}")
                return InstallResult.Failed
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = "package:${context.packageName}".toUri()
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(settingsIntent)
                return InstallResult.NeedsInstallPermission
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }

            context.startActivity(installIntent)
            InstallResult.Launched
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch package installer", e)
            InstallResult.Failed
        }
    }
}
