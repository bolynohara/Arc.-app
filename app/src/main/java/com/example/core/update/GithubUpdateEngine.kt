package com.example.core.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class GithubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String? = null,
    val apkFileName: String? = null,
    val apkSizeBytes: Long = 0L,
    val publishedAt: String? = null
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val release: GithubReleaseInfo,
        val currentVersion: String
    ) : UpdateCheckResult()

    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String,
        val release: GithubReleaseInfo
    ) : UpdateCheckResult()

    data class Error(val message: String) : UpdateCheckResult()
}

object GithubUpdateEngine {
    const val PRIVACY_POLICY_URL =
        "https://www.termsfeed.com/live/0f01dba4-9944-40b8-ad84-239bb8145616"
    const val REPO_HINT = "bolynohara/arc"

    private const val GITHUB_API_BASE = "https://api.github.com"
    private const val GITHUB_WEB_BASE = "https://github.com"
    private const val TIMEOUT_MS = 12_000
    private val SLUG_REGEX = Regex("""^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$""")
    private val GITHUB_URL_REGEX =
        Regex("""^https?://(?:www\.)?github\.com/([A-Za-z0-9._-]+)/([A-Za-z0-9._-]+?)(?:\.git)?(?:/.*)?$""", RegexOption.IGNORE_CASE)

    /**
     * Accepts either "owner/repo" or a full GitHub URL and returns a safe "owner/repo" slug.
     */
    fun normalizeRepoSlug(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val urlMatch = GITHUB_URL_REGEX.matchEntire(trimmed)
        if (urlMatch != null) {
            val owner = urlMatch.groupValues[1]
            val repo = urlMatch.groupValues[2]
            val slug = "$owner/$repo"
            return slug.takeIf { SLUG_REGEX.matches(it) }
        }
        val cleaned = trimmed.removeSuffix(".git")
        return cleaned.takeIf { SLUG_REGEX.matches(it) }
    }

    fun sourceUrl(repoSlug: String): String? =
        normalizeRepoSlug(repoSlug)?.let { "$GITHUB_WEB_BASE/$it" }

    fun releasesUrl(repoSlug: String): String? =
        normalizeRepoSlug(repoSlug)?.let { "$GITHUB_WEB_BASE/$it/releases" }

    fun issuesUrl(repoSlug: String): String? =
        normalizeRepoSlug(repoSlug)?.let { "$GITHUB_WEB_BASE/$it/issues" }

    fun isAllowedExternalUrl(rawUrl: String): Boolean {
        val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return false
        if (!parsed.protocol.equals("https", ignoreCase = true)) return false
        val host = parsed.host.lowercase()
        return host == "github.com" ||
            host == "www.github.com" ||
            host == "objects.githubusercontent.com" ||
            host == "termsfeed.com" ||
            host == "www.termsfeed.com"
    }

    fun openExternalUrl(context: Context, rawUrl: String): Result<Unit> {
        if (!isAllowedExternalUrl(rawUrl)) {
            return Result.failure(IllegalArgumentException("Tautan tidak valid atau tidak diizinkan."))
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun cleanVersionString(raw: String): String {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V")
        return trimmed.substringBefore('-').substringBefore('+').trim()
    }

    /**
     * Compares two dot-separated version strings (e.g. "1.2.10" vs "1.2.3").
     * Returns > 0 if v1 > v2, < 0 if v1 < v2, 0 if equal.
     */
    fun compareVersions(v1: String, v2: String): Int {
        val p1 = cleanVersionString(v1).split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val p2 = cleanVersionString(v2).split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(p1.size, p2.size)
        for (i in 0 until maxLen) {
            val a = p1.getOrElse(i) { 0 }
            val b = p2.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    internal fun parseReleaseJson(json: JSONObject): GithubReleaseInfo {
        val tagName = json.optString("tag_name").trim()
        val versionName = cleanVersionString(tagName).ifBlank { tagName }
        val title = json.optString("name").trim().ifBlank { "Rilis $tagName" }
        val notes = json.optString("body").trim()
        val htmlUrl = json.optString("html_url").trim()
        val publishedAt = json.optString("published_at").takeIf { it.isNotBlank() }

        var apkUrl: String? = null
        var apkName: String? = null
        var apkSize = 0L
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").trim()
                val downloadUrl = asset.optString("browser_download_url").trim()
                if (name.endsWith(".apk", ignoreCase = true) && isAllowedExternalUrl(downloadUrl)) {
                    apkUrl = downloadUrl
                    apkName = name
                    apkSize = asset.optLong("size", 0L)
                    if (name.contains("universal", ignoreCase = true) ||
                        name.contains("release", ignoreCase = true)
                    ) {
                        break
                    }
                }
            }
        }

        return GithubReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            title = title,
            notes = notes,
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            publishedAt = publishedAt
        )
    }

    suspend fun checkLatestRelease(
        repoSlug: String,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(repoSlug)
            ?: return@withContext UpdateCheckResult.Error(
                "Repositori GitHub belum diatur. Masukkan format owner/repo (contoh: $REPO_HINT)."
            )
        val url = "$GITHUB_API_BASE/repos/$slug/releases/latest"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "Arc-Android/${currentVersion}")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            if (code !in 200..299) {
                val msg = when (code) {
                    404 -> "Repositori atau rilis terbaru tidak ditemukan di github.com/$slug."
                    403, 429 -> "Batas permintaan GitHub API tercapai. Coba lagi beberapa saat."
                    else -> "Gagal memeriksa pembaruan GitHub (kode $code)."
                }
                return@withContext UpdateCheckResult.Error(msg)
            }
            val release = parseReleaseJson(JSONObject(body))
            if (release.tagName.isBlank()) {
                return@withContext UpdateCheckResult.Error("Data rilis GitHub tidak memiliki tag versi.")
            }
            if (compareVersions(release.versionName, currentVersion) > 0) {
                UpdateCheckResult.UpdateAvailable(release = release, currentVersion = currentVersion)
            } else {
                UpdateCheckResult.UpToDate(
                    currentVersion = currentVersion,
                    latestVersion = release.versionName.ifBlank { release.tagName },
                    release = release
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(
                e.message?.takeIf { it.isNotBlank() }?.let { "Gagal terhubung ke GitHub: $it" }
                    ?: "Gagal terhubung ke GitHub."
            )
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Enqueues APK download via Android's built-in DownloadManager (zero extra permissions,
     * shows system notification so the user can review and install the APK safely).
     */
    fun startApkDownload(context: Context, release: GithubReleaseInfo): Result<Long> {
        val url = release.apkDownloadUrl
            ?: return Result.failure(IllegalStateException("File APK tidak tersedia di rilis ini."))
        if (!isAllowedExternalUrl(url)) {
            return Result.failure(IllegalArgumentException("URL unduhan APK tidak diizinkan."))
        }
        return runCatching {
            val safeFileName = (release.apkFileName ?: "arc-${release.tagName}.apk")
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle("Arc. ${release.tagName}")
                setDescription("Mengunduh pembaruan aplikasi dari GitHub...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeFileName)
                setMimeType("application/vnd.android.package-archive")
            }
            dm.enqueue(request)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(java.util.Locale.US, "%.1f MB", mb)
        } else {
            String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
        }
    }
}
