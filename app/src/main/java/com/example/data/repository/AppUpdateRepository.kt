package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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

data class AppUpdateInfo(
  val versionName: String,
  val versionCode: Int?,
  val releaseTitle: String,
  val changelog: String,
  val apkDownloadUrl: String?,
  val apkFileName: String?,
  val apkSizeBytes: Long,
  val releasePageUrl: String,
)

sealed interface UpdateCheckResult {
  data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
  data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateCheckResult
  data object NoReleasesYet : UpdateCheckResult
  data class Error(val message: String) : UpdateCheckResult
}

object VersionComparator {
  private val versionCodeRegex = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)

  fun normalizeVersionName(raw: String): String {
    return raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").trim()
  }

  fun parseVersionCodeFromBody(body: String?): Int? {
    if (body.isNullOrBlank()) return null
    return versionCodeRegex.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
  }

  fun parseSemverParts(raw: String): List<Int> {
    val normalized = normalizeVersionName(raw)
    if (normalized.isBlank()) return listOf(0)
    return normalized.split(".").map { part ->
      part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    }
  }

  fun compareSemver(remoteVersion: String, currentVersion: String): Int {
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
  ): Boolean {
    if (remoteVersionCode != null && remoteVersionCode > currentVersionCode) {
      return true
    }
    return compareSemver(remoteTag, currentVersionName) > 0
  }
}

class AppUpdateRepository(
  private val context: Context,
  private val api: GitHubUpdateApi,
  private val httpClient: OkHttpClient = GitHubUpdateApi.createOkHttpClient(),
) {
  companion object {
    const val GITHUB_OWNER = "giaitri849"
    const val GITHUB_REPO = "EDU-OFFICE"
    const val WORKFLOW_FILE = "main.yml"
    const val REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    const val WORKFLOW_URL = "$REPO_URL/actions/workflows/$WORKFLOW_FILE"
  }

  suspend fun checkLatestRelease(): UpdateCheckResult = withContext(Dispatchers.IO) {
    try {
      // 1. Fetch Releases from giaitri849/EDU-OFFICE (published automatically by main.yml with APK asset)
      val releases = mutableListOf<GitHubReleaseDto>()
      val latestResp = runCatching {
        api.getLatestRelease(owner = GITHUB_OWNER, repo = GITHUB_REPO)
      }.getOrNull()
      if (latestResp != null && latestResp.isSuccessful) {
        latestResp.body()?.takeIf { !it.draft }?.let { releases.add(it) }
      }
      val listResp = runCatching {
        api.listReleases(owner = GITHUB_OWNER, repo = GITHUB_REPO, perPage = 10)
      }.getOrNull()
      if (listResp != null && listResp.isSuccessful) {
        listResp.body().orEmpty()
          .filterNot { it.draft }
          .forEach { rel ->
            if (releases.none { it.tagName == rel.tagName }) {
              releases.add(rel)
            }
          }
      }

      // 2. Also inspect latest successful main.yml workflow run from giaitri849/EDU-OFFICE
      val latestRun = runCatching {
        val wfResp = api.listWorkflowRuns(
          owner = GITHUB_OWNER,
          repo = GITHUB_REPO,
          workflowId = WORKFLOW_FILE,
          status = "success",
          perPage = 5,
        )
        if (wfResp.isSuccessful) {
          wfResp.body()?.workflowRuns
            ?.firstOrNull { it.conclusion.equals("success", ignoreCase = true) || it.status == "completed" }
        } else null
      }.getOrNull()

      val currentName = BuildConfig.VERSION_NAME
      val currentCode = BuildConfig.VERSION_CODE

      // Pick the best release (prefer newest non-draft release that carries an .apk asset)
      val bestRelease = releases.firstOrNull { rel ->
        rel.assets.any { it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank() }
      } ?: releases.firstOrNull()

      if (bestRelease != null) {
        val releaseResult = mapReleaseToResult(bestRelease)
        if (releaseResult is UpdateCheckResult.UpdateAvailable) {
          return@withContext releaseResult
        }
      }

      // 3. Check if main.yml has a newer successful build than current app version
      if (latestRun != null && latestRun.runNumber > 0) {
        val runVersionCode = 1 + latestRun.runNumber
        val runVersionName = "1.0.${latestRun.runNumber}"
        val isRunNewer = VersionComparator.isNewerVersion(
          currentVersionName = currentName,
          currentVersionCode = currentCode,
          remoteTag = "v$runVersionName",
          remoteVersionCode = runVersionCode,
        )
        if (isRunNewer) {
          val matchingRelease = releases.firstOrNull { rel ->
            val relCode = VersionComparator.parseVersionCodeFromBody(rel.body)
            relCode == runVersionCode ||
              VersionComparator.normalizeVersionName(rel.tagName) == runVersionName
          } ?: bestRelease
          val apkAsset = matchingRelease?.assets?.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
          }
          val commitMsg = latestRun.headCommit?.message?.trim()
            ?: latestRun.displayTitle?.trim()
            ?: "Bản nâng cấp mới từ workflow main.yml (#${latestRun.runNumber})."
          return@withContext UpdateCheckResult.UpdateAvailable(
            AppUpdateInfo(
              versionName = runVersionName,
              versionCode = runVersionCode,
              releaseTitle = "Edu Office v$runVersionName (Build #${latestRun.runNumber})",
              changelog = "$commitMsg\n\nNguồn cập nhật: $WORKFLOW_URL",
              apkDownloadUrl = apkAsset?.browserDownloadUrl,
              apkFileName = apkAsset?.name ?: "Edu-Office-v$runVersionName.apk",
              apkSizeBytes = apkAsset?.size ?: 0L,
              releasePageUrl = matchingRelease?.htmlUrl?.takeIf { it.isNotBlank() }
                ?: latestRun.htmlUrl.ifBlank { WORKFLOW_URL },
            )
          )
        }
        return@withContext UpdateCheckResult.UpToDate(
          currentVersionName = currentName,
          currentVersionCode = currentCode,
        )
      }

      if (bestRelease != null) {
        return@withContext UpdateCheckResult.UpToDate(
          currentVersionName = currentName,
          currentVersionCode = currentCode,
        )
      }

      val errCode = latestResp?.code() ?: listResp?.code()
      if (errCode != null && errCode != 404 && errCode !in 200..299) {
        return@withContext UpdateCheckResult.Error(
          "Không thể kiểm tra cập nhật từ $GITHUB_OWNER/$GITHUB_REPO (HTTP $errCode)."
        )
      }
      UpdateCheckResult.NoReleasesYet
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      UpdateCheckResult.Error(
        "Không thể kết nối GitHub ($GITHUB_OWNER/$GITHUB_REPO) để kiểm tra cập nhật: ${e.localizedMessage ?: "Lỗi mạng"}"
      )
    }
  }

  private fun mapReleaseToResult(release: GitHubReleaseDto): UpdateCheckResult {
    val remoteVersionName = VersionComparator.normalizeVersionName(release.tagName)
      .ifBlank { VersionComparator.normalizeVersionName(release.name.orEmpty()) }
    val remoteVersionCode = VersionComparator.parseVersionCodeFromBody(release.body)
    val currentName = BuildConfig.VERSION_NAME
    val currentCode = BuildConfig.VERSION_CODE

    val hasUpdate = VersionComparator.isNewerVersion(
      currentVersionName = currentName,
      currentVersionCode = currentCode,
      remoteTag = remoteVersionName,
      remoteVersionCode = remoteVersionCode,
    )

    if (!hasUpdate) {
      return UpdateCheckResult.UpToDate(
        currentVersionName = currentName,
        currentVersionCode = currentCode,
      )
    }

    val apkAsset = release.assets.firstOrNull {
      it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
    }
    val changelog = release.body
      ?.trim()
      ?.takeIf { it.isNotBlank() }
      ?: "Cập nhật tính năng mới và cải thiện hiệu năng từ $GITHUB_OWNER/$GITHUB_REPO."

    return UpdateCheckResult.UpdateAvailable(
      AppUpdateInfo(
        versionName = remoteVersionName.ifBlank { release.tagName },
        versionCode = remoteVersionCode,
        releaseTitle = release.name?.takeIf { it.isNotBlank() } ?: "Edu Office v$remoteVersionName",
        changelog = changelog,
        apkDownloadUrl = apkAsset?.browserDownloadUrl,
        apkFileName = apkAsset?.name,
        apkSizeBytes = apkAsset?.size ?: 0L,
        releasePageUrl = release.htmlUrl.ifBlank { WORKFLOW_URL },
      )
    )
  }

  suspend fun downloadApk(
    downloadUrl: String,
    fileName: String?,
    onProgress: (Float) -> Unit,
  ): Result<File> = withContext(Dispatchers.IO) {
    try {
      val updatesDir = File(context.cacheDir, "apk_updates").apply { mkdirs() }
      updatesDir.listFiles()?.forEach { it.delete() }

      val safeFileName = (fileName ?: "EduOffice-update.apk")
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
      val targetFile = File(updatesDir, safeFileName)

      val request = Request.Builder()
        .url(downloadUrl)
        .header("User-Agent", "EduOffice-Android")
        .build()

      httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          error("Tải file APK thất bại (HTTP ${response.code}).")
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
