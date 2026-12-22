package com.example.game.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
  val latestVersion: String,
  val currentVersion: String,
  val releaseUrl: String,
  val releaseNotes: String,
)

sealed class UpdateCheckResult {
  data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
  data class UpToDate(val currentVersion: String) : UpdateCheckResult()
  data object Failed : UpdateCheckResult()
}

/**
 * Checks GitHub Releases API for newer versions of muitenvn/do-min without requiring
 * REQUEST_INSTALL_PACKAGES. Updates open via the system browser for safe user-confirmed install.
 */
object AppUpdateChecker {
  private const val RELEASES_API_URL = "https://api.github.com/repos/muitenvn/do-min/releases/latest"
  private const val CONNECT_TIMEOUT_MS = 6000
  private const val READ_TIMEOUT_MS = 6000

  suspend fun checkLatest(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
    runCatching {
      val conn = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "DoMin-Android/$currentVersion")
      }
      try {
        if (conn.responseCode != HttpURLConnection.HTTP_OK) {
          return@withContext UpdateCheckResult.Failed
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val tagName = json.optString("tag_name").trim()
        val htmlUrl = json.optString("html_url").trim()
        val notes = json.optString("body").trim().take(600)
        if (tagName.isEmpty() || htmlUrl.isEmpty()) {
          return@withContext UpdateCheckResult.Failed
        }

        // Prefer direct APK asset URL when available on the release, else release page
        var downloadUrl = htmlUrl
        val assets = json.optJSONArray("assets")
        if (assets != null) {
          for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").lowercase()
            val url = asset.optString("browser_download_url").trim()
            if (name.endsWith(".apk") && url.isNotEmpty()) {
              downloadUrl = url
              break
            }
          }
        }

        if (isRemoteNewer(currentVersion = currentVersion, remoteTag = tagName)) {
          UpdateCheckResult.UpdateAvailable(
            AppUpdateInfo(
              latestVersion = tagName,
              currentVersion = currentVersion,
              releaseUrl = downloadUrl,
              releaseNotes = notes,
            ),
          )
        } else {
          UpdateCheckResult.UpToDate(currentVersion)
        }
      } finally {
        conn.disconnect()
      }
    }.getOrElse { UpdateCheckResult.Failed }
  }

  /**
   * Compares semantic version strings like "1.0" vs "v1.0.1" (ignores leading 'v' and pre-release tags).
   */
  fun isRemoteNewer(currentVersion: String, remoteTag: String): Boolean {
    val cur = parseParts(currentVersion)
    val rem = parseParts(remoteTag)
    val maxLen = maxOf(cur.size, rem.size)
    for (i in 0 until maxLen) {
      val c = cur.getOrElse(i) { 0 }
      val r = rem.getOrElse(i) { 0 }
      if (r > c) return true
      if (r < c) return false
    }
    return false
  }

  private fun parseParts(raw: String): List<Int> {
    val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
    return cleaned.split(".").map { it.toIntOrNull() ?: 0 }
  }
}
