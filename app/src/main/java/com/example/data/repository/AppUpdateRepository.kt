package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.Keep
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.remote.GitHubReleaseDto
import com.example.data.remote.GitHubUpdateApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

@Keep
data class AppUpdateInfo(
  val versionName: String,
  val versionCode: Int?,
  val releaseTitle: String,
  val changelog: String,
  val apkDownloadUrl: String?,
  val apkFileName: String?,
  val apkSizeBytes: Long,
  val releasePageUrl: String,
  val releaseId: Long = 0L,
  val rawTagName: String = "",
)

@Keep
sealed interface UpdateCheckResult {
  @Keep
  data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
  @Keep
  data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateCheckResult
  @Keep
  data object NoReleasesYet : UpdateCheckResult
  @Keep
  data class Error(val message: String) : UpdateCheckResult
}

@Keep
object VersionComparator {
  private val versionCodeRegex = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
  private val leadingVersionPrefixRegex = Regex("""^[vV][._\-\s]*""")
  private val dmyDateRegex = Regex("""(?:^|[vV][._\-\s]*)(\d{1,2})[./\-](\d{1,2})[./\-](\d{4})(?:$|[^\d])""")
  private val ymdDateRegex = Regex("""(?:^|[vV][._\-\s]*)(\d{4})[./\-](\d{1,2})[./\-](\d{1,2})(?:$|[^\d])""")

  /**
   * Normalizes version or tag names such as "V.04.12.2026", "v.1.0.2", or "v1.0.5-beta"
   * into clean version strings ("04.12.2026", "1.0.2", "1.0.5") without leading dots.
   */
  fun normalizeVersionName(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return trimmed
      .replaceFirst(leadingVersionPrefixRegex, "")
      .substringBefore("-")
      .trim()
  }

  /**
   * Converts date-formatted tags like "V.04.12.2026" or "01.01.2027" into chronological
   * integer keys `yyyyMMdd` (e.g., 20261204, 20270101). Returns null for non-date tags.
   */
  fun parseDateTagToYyyyMmDd(raw: String): Int? {
    val cleaned = raw.trim()
    if (cleaned.isEmpty()) return null
    dmyDateRegex.find(cleaned)?.let { match ->
      val day = match.groupValues[1].toIntOrNull() ?: return null
      val month = match.groupValues[2].toIntOrNull() ?: return null
      val year = match.groupValues[3].toIntOrNull() ?: return null
      if (year in 2020..2100 && month in 1..12 && day in 1..31) {
        return year * 10000 + month * 100 + day
      }
    }
    ymdDateRegex.find(cleaned)?.let { match ->
      val year = match.groupValues[1].toIntOrNull() ?: return null
      val month = match.groupValues[2].toIntOrNull() ?: return null
      val day = match.groupValues[3].toIntOrNull() ?: return null
      if (year in 2020..2100 && month in 1..12 && day in 1..31) {
        return year * 10000 + month * 100 + day
      }
    }
    return null
  }

  fun parseVersionCodeFromBody(body: String?): Int? {
    if (body.isNullOrBlank()) return null
    return versionCodeRegex.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
  }

  fun parseSemverParts(raw: String): List<Int> {
    val normalized = normalizeVersionName(raw)
    if (normalized.isBlank()) return listOf(0)
    return normalized
      .split(".")
      .filter { it.isNotBlank() }
      .map { part ->
        part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
      }
      .ifEmpty { listOf(0) }
  }

  fun compareSemver(remoteVersion: String, currentVersion: String): Int {
    val remoteDate = parseDateTagToYyyyMmDd(remoteVersion)
    val currentDate = parseDateTagToYyyyMmDd(currentVersion)
    if (remoteDate != null && currentDate != null) {
      return remoteDate.compareTo(currentDate)
    }

    val remoteParts = parseSemverParts(remoteVersion)
    val currentParts = parseSemverParts(currentVersion)
    val maxLen = maxOf(remoteParts.size, currentParts.size)
    for (i in 0 until maxLen) {
      val r = remoteParts.getOrElse(i) { 0 }
      val c = currentParts.getOrElse(i) { 0 }
      if (r != c) return r.compareTo(c)
    }
    return 0
  }

  fun isNewerVersion(
    currentVersionName: String,
    currentVersionCode: Int,
    remoteTag: String,
    remoteVersionCode: Int?,
    remoteReleaseId: Long? = null,
    lastInstalledReleaseId: Long? = null,
    lastInstalledTag: String? = null,
  ): Boolean {
    val normRemote = normalizeVersionName(remoteTag)
    val normCurrent = normalizeVersionName(currentVersionName)
    val normInstalledTag = lastInstalledTag?.let { normalizeVersionName(it) }.orEmpty()

    if (normRemote.isBlank()) return false

    // 1. Priority release ID check: if the exact GitHub release ID was already installed, it's up to date
    if (remoteReleaseId != null && remoteReleaseId > 0L &&
      lastInstalledReleaseId != null && lastInstalledReleaseId > 0L &&
      remoteReleaseId == lastInstalledReleaseId
    ) {
      return false
    }

    // 2. If normalized remote tag matches currently installed versionName (and remoteVersionCode is not higher)
    if (normRemote.equals(normCurrent, ignoreCase = true)) {
      if (remoteVersionCode != null && remoteVersionCode > currentVersionCode) {
        return true
      }
      return false
    }

    // 3. If normalized remote tag matches last installed tag in SharedPreferences
    if (normInstalledTag.isNotBlank() && normRemote.equals(normInstalledTag, ignoreCase = true)) {
      if (remoteReleaseId != null && lastInstalledReleaseId != null &&
        remoteReleaseId > 0L && lastInstalledReleaseId > 0L &&
        remoteReleaseId != lastInstalledReleaseId
      ) {
        return true
      }
      return false
    }

    // 4. Smart date-tag comparison (V.dd.MM.yyyy -> yyyyMMdd, e.g. V.04.12.2026 -> 20261204)
    val remoteDateKey = parseDateTagToYyyyMmDd(remoteTag)
    val baselineDateKey = parseDateTagToYyyyMmDd(normInstalledTag.ifBlank { currentVersionName })
      ?: parseDateTagToYyyyMmDd(currentVersionName)
    if (remoteDateKey != null) {
      return if (baselineDateKey != null) {
        remoteDateKey > baselineDateKey
      } else {
        // Remote uses date tag V.dd.MM.yyyy and differs from currently installed non-date versionName
        true
      }
    }

    // 5. Explicit versionCode from release body
    if (remoteVersionCode != null && remoteVersionCode > currentVersionCode) {
      return true
    }

    // 6. Release ID comparison when both IDs are present and tag_name differs
    if (remoteReleaseId != null && remoteReleaseId > 0L &&
      lastInstalledReleaseId != null && lastInstalledReleaseId > 0L &&
      remoteReleaseId != lastInstalledReleaseId
    ) {
      return true
    }

    // 7. Standard semantic version comparison (v1.0.x)
    return compareSemver(remoteTag, normInstalledTag.ifBlank { currentVersionName }) > 0
  }
}

class AppUpdateRepository(
  private val context: Context,
  private val api: GitHubUpdateApi,
  private val httpClient: OkHttpClient = GitHubUpdateApi.createOkHttpClient(),
) {
  companion object {
    const val GITHUB_OWNER = "giaitri849"
    const val GITHUB_REPO = "OFFICE-MOBILE"
    const val WORKFLOW_FILE = "main.yml"
    const val REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val WORKFLOW_URL = "$REPO_URL/actions/workflows/$WORKFLOW_FILE"

    private const val UPDATE_PREFS_NAME = "edu_office_update_prefs"
    const val KEY_LAST_INSTALLED_RELEASE_ID = "last_installed_release_id"
    const val KEY_LAST_INSTALLED_TAG = "last_installed_tag"
  }

  private val prefs by lazy {
    context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
  }

  fun getLastInstalledReleaseId(): Long =
    prefs.getLong(KEY_LAST_INSTALLED_RELEASE_ID, 0L)

  fun getLastInstalledTag(): String? =
    prefs.getString(KEY_LAST_INSTALLED_TAG, null)?.takeIf { it.isNotBlank() }

  fun saveLastInstalledRelease(releaseId: Long, tagName: String) {
    prefs.edit().apply {
      if (releaseId > 0L) {
        putLong(KEY_LAST_INSTALLED_RELEASE_ID, releaseId)
      }
      if (tagName.isNotBlank()) {
        putString(KEY_LAST_INSTALLED_TAG, tagName.trim())
      }
      apply()
    }
  }

  suspend fun checkLatestRelease(): UpdateCheckResult = withContext(Dispatchers.IO) {
    try {
      // 1. Primary call: https://api.github.com/repos/giaitri849/OFFICE-MOBILE/releases/latest
      val latestResp = api.getLatestRelease(owner = GITHUB_OWNER, repo = GITHUB_REPO)

      if (!latestResp.isSuccessful) {
        val httpCode = latestResp.code()
        return@withContext UpdateCheckResult.Error(
          "Không thể kiểm tra cập nhật từ kho $GITHUB_OWNER/$GITHUB_REPO (HTTP $httpCode)."
        )
      }

      val latestRelease = latestResp.body()
      if (latestRelease == null || latestRelease.draft) {
        return@withContext UpdateCheckResult.NoReleasesYet
      }

      mapReleaseToResult(latestRelease)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      UpdateCheckResult.Error(
        "Không thể kết nối GitHub ($GITHUB_OWNER/$GITHUB_REPO) để kiểm tra cập nhật: ${e.localizedMessage ?: "Lỗi mạng"}"
      )
    }
  }

  internal fun mapReleaseToResult(release: GitHubReleaseDto): UpdateCheckResult {
    val rawTag = release.tagName.trim().ifBlank { release.name?.trim().orEmpty() }
    val remoteVersionName = VersionComparator.normalizeVersionName(rawTag)
      .ifBlank { rawTag }
    val remoteVersionCode = VersionComparator.parseVersionCodeFromBody(release.body)
    val currentName = BuildConfig.VERSION_NAME
    val currentCode = BuildConfig.VERSION_CODE

    val lastInstalledId = getLastInstalledReleaseId().takeIf { it > 0L }
    val lastInstalledTag = getLastInstalledTag()

    // If current app's VERSION_NAME already matches the remote tag, sync release ID into prefs
    if (VersionComparator.normalizeVersionName(currentName).equals(remoteVersionName, ignoreCase = true) &&
      release.id > 0L
    ) {
      saveLastInstalledRelease(release.id, rawTag)
    }

    val hasUpdate = VersionComparator.isNewerVersion(
      currentVersionName = currentName,
      currentVersionCode = currentCode,
      remoteTag = rawTag,
      remoteVersionCode = remoteVersionCode,
      remoteReleaseId = release.id.takeIf { it > 0L },
      lastInstalledReleaseId = lastInstalledId,
      lastInstalledTag = lastInstalledTag,
    )

    if (!hasUpdate) {
      return UpdateCheckResult.UpToDate(
        currentVersionName = lastInstalledTag?.let { VersionComparator.normalizeVersionName(it) }
          ?.takeIf { it.isNotBlank() }
          ?: VersionComparator.normalizeVersionName(currentName).ifBlank { currentName },
        currentVersionCode = currentCode,
      )
    }

    // Find asset ending with .apk (case-insensitive, e.g. Edu.Office.V.04.12.2026.apk)
    val apkAsset = release.assets.firstOrNull { asset ->
      asset.name.trim().endsWith(".apk", ignoreCase = true) && asset.browserDownloadUrl.isNotBlank()
    }
    val changelog = release.body
      ?.trim()
      ?.takeIf { it.isNotBlank() }
      ?: "Bản phát hành mới (${rawTag.ifBlank { remoteVersionName }}) từ kho $GITHUB_OWNER/$GITHUB_REPO."

    return UpdateCheckResult.UpdateAvailable(
      AppUpdateInfo(
        versionName = remoteVersionName.ifBlank { rawTag },
        versionCode = remoteVersionCode,
        releaseTitle = release.name?.takeIf { it.isNotBlank() } ?: "Edu Office $rawTag",
        changelog = changelog,
        apkDownloadUrl = apkAsset?.browserDownloadUrl,
        apkFileName = apkAsset?.name ?: "Edu.Office.$rawTag.apk",
        apkSizeBytes = apkAsset?.size ?: 0L,
        releasePageUrl = release.htmlUrl.ifBlank { REPO_URL },
        releaseId = release.id,
        rawTagName = rawTag,
      )
    )
  }

  suspend fun downloadApk(
    downloadUrl: String,
    fileName: String?,
    onProgress: (Float) -> Unit,
  ): Result<File> = withContext(Dispatchers.IO) {
    try {
      val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
      updatesDir.listFiles()?.forEach { it.delete() }

      val safeFileName = (fileName ?: "EduOffice-update.apk")
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
      val targetFile = File(updatesDir, safeFileName)

      val request = Request.Builder()
        .url(downloadUrl)
        .header("User-Agent", "EduOffice-Android")
        .header("Accept", "application/octet-stream, */*")
        .build()

      httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          error("Tải file APK từ $GITHUB_OWNER/$GITHUB_REPO thất bại (HTTP ${response.code}).")
        }
        val body = response.body ?: error("Nội dung APK tải về trống.")
        val totalBytes = body.contentLength()

        body.byteStream().use { input ->
          FileOutputStream(targetFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            var totalRead = 0L
            while (true) {
              val read = input.read(buffer)
              if (read == -1) break
              output.write(buffer, 0, read)
              totalRead += read
              if (totalBytes > 0L) {
                onProgress((totalRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
              } else {
                onProgress(-1f)
              }
            }
            output.flush()
          }
        }
      }

      if (!targetFile.exists() || targetFile.length() < 1024L) {
        error("File APK tải về không hợp lệ hoặc bị hỏng.")
      }

      // Verify ZIP/APK magic bytes ("PK")
      val header = ByteArray(2)
      targetFile.inputStream().use { it.read(header) }
      if (header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) {
        targetFile.delete()
        error("Tệp tải về không phải gói cài đặt APK hợp lệ.")
      }

      onProgress(1f)
      Result.success(targetFile)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun canInstallUnknownApps(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      context.packageManager.canRequestPackageInstalls()
    } else {
      true
    }
  }

  fun buildUnknownAppSourcesSettingsIntent(): Intent {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
      ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    } else {
      Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }
  }

  fun buildInstallApkIntent(apkFile: File): Intent {
    val uri = FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      apkFile,
    )
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }
}
