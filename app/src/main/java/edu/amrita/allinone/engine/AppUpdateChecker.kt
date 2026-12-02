package edu.amrita.allinone.engine

import edu.amrita.feedbackautomater.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val isDirectApk: Boolean
)

sealed class UpdateCheckOutcome {
    data class Available(val info: AppUpdateInfo) : UpdateCheckOutcome()
    data class UpToDate(val currentVersion: String) : UpdateCheckOutcome()
    data class Error(val message: String) : UpdateCheckOutcome()
}

object AppUpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/Chimera418/Amrita-Hub/releases/latest"
    private const val RELEASES_PAGE_FALLBACK = "https://github.com/Chimera418/Amrita-Hub/releases/latest"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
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

            client.newCall(req).execute().use { resp ->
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
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name").lowercase()
                        val url = asset.optString("browser_download_url").trim()
                        if (name.endsWith(".apk") && url.isNotBlank()) {
                            apkUrl = url
                            if ("release" in name) break
                        }
                    }
                }

                val info = AppUpdateInfo(
                    latestVersion = normalizedLatest,
                    releaseTitle = json.optString("name").trim().ifBlank { "Amrita Hub v$normalizedLatest" },
                    releaseNotes = json.optString("body").trim(),
                    downloadUrl = apkUrl ?: htmlUrl,
                    releasePageUrl = htmlUrl,
                    isDirectApk = apkUrl != null
                )
                UpdateCheckOutcome.Available(info)
            }
        } catch (e: Exception) {
            UpdateCheckOutcome.Error(e.message?.take(80) ?: "Unable to reach GitHub")
        }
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
