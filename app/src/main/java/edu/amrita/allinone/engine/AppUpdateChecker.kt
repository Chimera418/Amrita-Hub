package edu.amrita.allinone.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import edu.amrita.feedbackautomater.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val isDirectApk: Boolean,
    val assetName: String = "",
    val assetSizeBytes: Long = 0L
)

sealed class UpdateCheckOutcome {
    data class Available(val info: AppUpdateInfo) : UpdateCheckOutcome()
    data class UpToDate(val currentVersion: String) : UpdateCheckOutcome()
    data class Error(val message: String) : UpdateCheckOutcome()
}

object AppUpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/Chimera418/Amrita-Hub/releases/latest"
    private const val RELEASES_PAGE_FALLBACK = "https://github.com/Chimera418/Amrita-Hub/releases/latest"
    private const val APK_MIME = "application/vnd.android.package-archive"

    private val apiClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val downloadClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Amrita-Hub/$currentVersion")
                .get()
                .build()

            apiClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@withContext UpdateCheckOutcome.UpToDate(currentVersion)
                }
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckOutcome.Error("GitHub returned HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext UpdateCheckOutcome.Error("Empty response from GitHub")
                }

                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                val normalizedLatest = normalizeVersion(tagName)
                val normalizedCurrent = normalizeVersion(currentVersion)

                if (normalizedLatest.isBlank() || !isNewerVersion(normalizedLatest, normalizedCurrent)) {
                    return@withContext UpdateCheckOutcome.UpToDate(currentVersion)
                }

                val htmlUrl = json.optString("html_url").trim().ifBlank { RELEASES_PAGE_FALLBACK }
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                var apkName = ""
                var apkSize = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val rawName = asset.optString("name").trim()
                        val lowerName = rawName.lowercase()
                        val url = asset.optString("browser_download_url").trim()
                        if (lowerName.endsWith(".apk") && url.isNotBlank()) {
                            apkUrl = url
                            apkName = rawName
                            apkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                            if ("release" in lowerName || "amrita-hub" in lowerName) break
                        }
                    }
                }

                val info = AppUpdateInfo(
                    latestVersion = normalizedLatest,
                    releaseTitle = json.optString("name").trim().ifBlank { "Amrita Hub v$normalizedLatest" },
                    releaseNotes = json.optString("body").trim(),
                    downloadUrl = apkUrl ?: htmlUrl,
                    releasePageUrl = htmlUrl,
                    isDirectApk = apkUrl != null,
                    assetName = apkName.ifBlank { "Amrita-Hub-v$normalizedLatest.apk" },
                    assetSizeBytes = apkSize
                )
                UpdateCheckOutcome.Available(info)
            }
        } catch (e: Exception) {
            UpdateCheckOutcome.Error(e.message?.take(80) ?: "Unable to reach GitHub")
        }
    }

    suspend fun downloadApk(
        context: Context,
        update: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Remove older cached APKs to save storage
        updatesDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name != update.assetName) {
                old.delete()
            }
        }

        val safeName = update.assetName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "Amrita-Hub-v${update.latestVersion}.apk" }
        val targetFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.part")
        if (tempFile.exists()) tempFile.delete()

        val req = Request.Builder()
            .url(update.downloadUrl)
            .header("User-Agent", "Amrita-Hub/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        downloadClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw RuntimeException("Download failed (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw RuntimeException("Empty APK download body")
            val totalBytes = body.contentLength().takeIf { it > 0L } ?: update.assetSizeBytes

            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastEmitMs = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 100L || (totalBytes > 0L && downloaded >= totalBytes)) {
                            lastEmitMs = now
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                    onProgress(downloaded, totalBytes)
                }
            }
        }

        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        targetFile
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun openUnknownSourcesSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    internal fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
            .trim()
    }

    internal fun isNewerVersion(candidate: String, current: String): Boolean {
        val candParts = candidate.split('.').map { it.toIntOrNull() ?: 0 }
        val currParts = current.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(candParts.size, currParts.size)
        for (i in 0 until maxLen) {
            val c = candParts.getOrElse(i) { 0 }
            val cur = currParts.getOrElse(i) { 0 }
            if (c != cur) return c > cur
        }
        return false
    }
}
