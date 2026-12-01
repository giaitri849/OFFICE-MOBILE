package com.example.data.remote

import com.example.data.util.SharedLinkParser
import com.example.data.util.XlsxPcParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface DriveExcelDownloadResult {
  data class Success(
    val cachedFile: File,
    val fileName: String,
    val mimeType: String,
    val fileId: String,
    val isLegacyXls: Boolean = false,
  ) : DriveExcelDownloadResult

  data class AuthOrAccessError(
    val message: String,
    val needsSignIn: Boolean = false,
    val tokenExpired: Boolean = false,
  ) : DriveExcelDownloadResult

  data class Failure(val message: String) : DriveExcelDownloadResult
}

/**
 * Strictly Read-Only OkHttp-based Google Drive & Google Sheets Excel (.xlsx) downloader.
 * - Uses ONLY HTTP GET requests (NEVER POST/PUT/PATCH/DELETE).
 * - Uses ONLY OkHttp (zero google-api-services-drive / google-api-client desktop libraries).
 * - Resolves metadata first when authenticated (avoids 403 fileNotDownloadable):
 *   + Google Sheet -> GET /drive/v3/files/{id}/export?mimeType=application/vnd.openxmlformats-officedocument.spreadsheetml.sheet
 *   + Uploaded Excel -> GET /drive/v3/files/{id}?alt=media
 * - Automatic 1-time silent retry on HTTP 401 Unauthorized via [onTokenUnauthorized].
 * - Supports public shared links without login:
 *   + docs.google.com/spreadsheets/d/{ID} -> GET /export?format=xlsx
 *   + drive.google.com/file/d/{ID} -> GET /uc?export=download&id={ID} (follows HTTP 302 redirects)
 * - Strictly verifies ZIP magic bytes (0x50, 0x4B = "PK") before passing to the offline .xlsx parser.
 * - Stores read-only copies strictly inside cacheDir/readonly_excel_cache/.
 */
object DriveExcelDownloader {
  const val CACHE_SUBDIR = "readonly_excel_cache"
  const val MIME_GOOGLE_SHEET = "application/vnd.google-apps.spreadsheet"
  const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
  private const val MAX_DOWNLOAD_BYTES = 35L * 1024L * 1024L // 35 MB safety guard

  private val validFileIdPattern = Regex("^[a-zA-Z0-9_-]{10,}$")

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .followRedirects(true)
      .followSslRedirects(true)
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .build()
  }

  private val driveFileIdRegex = Regex(
    """(?:docs\.google\.com/spreadsheets/d/(?:e/)?|drive\.google\.com/file/d/|/d/|[?&]id=)([a-zA-Z0-9_-]{10,})"""
  )

  fun extractFileId(rawUrlOrId: String): String? {
    val trimmed = rawUrlOrId.trim()
    if (trimmed.isEmpty()) return null
    SharedLinkParser.extractDriveFileId(trimmed)?.let { return it }
    driveFileIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    if (Regex("^[a-zA-Z0-9_-]{15,}$").matches(trimmed)) return trimmed
    return null
  }

  fun cacheDirFor(appCacheDir: File): File =
    File(appCacheDir, CACHE_SUBDIR).apply { mkdirs() }

  /**
   * Automatically removes cached read-only Drive Excel files older than [maxAgeMillis] (default 24 hours).
   */
  fun cleanupStaleCache(appCacheDir: File, maxAgeMillis: Long = 24L * 60L * 60L * 1000L) {
    runCatching {
      val cutoff = System.currentTimeMillis() - maxAgeMillis
      listOf(CACHE_SUBDIR, "drive_excel").forEach { sub ->
        val dir = File(appCacheDir, sub)
        if (dir.exists() && dir.isDirectory) {
          dir.listFiles()?.forEach { f ->
            if (f.isFile && (maxAgeMillis <= 0L || f.lastModified() < cutoff)) {
              f.delete()
            }
          }
        }
      }
    }
  }

  suspend fun downloadExcelFromDriveOrLink(
    appCacheDir: File,
    fileId: String,
    sourceUrl: String? = null,
    knownMimeType: String? = null,
    titleHint: String? = null,
    accessToken: String? = null,
    onTokenUnauthorized: (suspend (expiredToken: String) -> String?)? = null,
  ): DriveExcelDownloadResult = withContext(Dispatchers.IO) {
    val cleanId = fileId.trim()
    if (!validFileIdPattern.matches(cleanId)) {
      return@withContext DriveExcelDownloadResult.Failure("Không tìm thấy mã tệp Google Drive hợp lệ trong đường dẫn.")
    }

    val cacheDir = cacheDirFor(appCacheDir)
    val safeId = cleanId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48)

    var resolvedName = titleHint?.takeIf { it.isNotBlank() } ?: "BangTinh_$safeId.xlsx"
    var resolvedMime = knownMimeType.orEmpty()
    var activeToken = accessToken?.takeIf { it.isNotBlank() }
    var hasRetried401 = false
    var tokenExpired = false
    var sawHtmlResponse = false

    // 1. Authenticated Drive REST API v3 GET-only flow with automatic 1-time silent 401 refresh retry
    while (!activeToken.isNullOrBlank()) {
      var got401ThisPass = false
      val metaResult = fetchDriveMetadata(cleanId, activeToken)
      when (metaResult) {
        is MetadataFetch.Ok -> {
          if (metaResult.name.isNotBlank()) resolvedName = metaResult.name
          if (metaResult.mimeType.isNotBlank()) resolvedMime = metaResult.mimeType
        }
        is MetadataFetch.Unauthorized -> {
          got401ThisPass = true
        }
        is MetadataFetch.Error -> {
          // Continue to download attempt or public fallback
        }
      }

      if (!got401ThisPass) {
        val isGoogleSheet = resolvedMime.equals(MIME_GOOGLE_SHEET, ignoreCase = true) ||
          (resolvedMime.isBlank() && SharedLinkParser.isGoogleSheetUrl(sourceUrl))
        val downloadUrl = if (isGoogleSheet) {
          "https://www.googleapis.com/drive/v3/files/$cleanId/export?mimeType=$MIME_XLSX"
        } else {
          "https://www.googleapis.com/drive/v3/files/$cleanId?alt=media&supportsAllDrives=true"
        }

        val outcome = executeReadOnlyGetDownload(
          url = downloadUrl,
          bearerToken = activeToken,
          cacheDir = cacheDir,
          safeId = safeId,
          fallbackName = resolvedName,
        )
        when (outcome) {
          is BinaryDownloadOutcome.Saved -> {
            return@withContext DriveExcelDownloadResult.Success(
              cachedFile = outcome.file,
              fileName = outcome.fileName,
              mimeType = if (outcome.isLegacyXls) "application/vnd.ms-excel" else MIME_XLSX,
              fileId = cleanId,
              isLegacyXls = outcome.isLegacyXls,
            )
          }
          is BinaryDownloadOutcome.Unauthorized -> {
            got401ThisPass = true
          }
          is BinaryDownloadOutcome.HtmlReturned -> {
            sawHtmlResponse = true
            break
          }
          is BinaryDownloadOutcome.HttpError -> {
            // If ?alt=media returned 403 fileNotDownloadable on a Sheet whose mime wasn't known, retry GET /export
            if (!isGoogleSheet && outcome.code == 403) {
              val exportRetry = executeReadOnlyGetDownload(
                url = "https://www.googleapis.com/drive/v3/files/$cleanId/export?mimeType=$MIME_XLSX",
                bearerToken = activeToken,
                cacheDir = cacheDir,
                safeId = safeId,
                fallbackName = resolvedName,
              )
              if (exportRetry is BinaryDownloadOutcome.Saved) {
                return@withContext DriveExcelDownloadResult.Success(
                  cachedFile = exportRetry.file,
                  fileName = exportRetry.fileName,
                  mimeType = MIME_XLSX,
                  fileId = cleanId,
                  isLegacyXls = exportRetry.isLegacyXls,
                )
              } else if (exportRetry is BinaryDownloadOutcome.Unauthorized) {
                got401ThisPass = true
              } else {
                break
              }
            } else {
              break
            }
          }
          is BinaryDownloadOutcome.NetworkError -> {
            return@withContext DriveExcelDownloadResult.Failure(
              "Lỗi kết nối mạng khi tải bản đọc từ Google Drive: ${outcome.message}"
            )
          }
        }
      }

      if (got401ThisPass) {
        if (!hasRetried401 && onTokenUnauthorized != null) {
          hasRetried401 = true
          val refreshed = runCatching { onTokenUnauthorized(activeToken) }.getOrNull()
          if (!refreshed.isNullOrBlank()) {
            activeToken = refreshed
            continue
          }
        }
        tokenExpired = true
        break
      }
      break
    }

    // 2. Public shared link GET-only flow (works without login for public / anyone-with-link files)
    val isSheetUrl = SharedLinkParser.isGoogleSheetUrl(sourceUrl) ||
      resolvedMime.equals(MIME_GOOGLE_SHEET, ignoreCase = true)
    val publicCandidates = buildList {
      if (isSheetUrl) {
        SharedLinkParser.buildGoogleSheetExportXlsxUrl(sourceUrl.orEmpty(), cleanId)?.let { add(it) }
        add("https://docs.google.com/spreadsheets/d/$cleanId/export?format=xlsx")
      } else {
        add("https://drive.google.com/uc?export=download&id=$cleanId")
        add("https://docs.google.com/spreadsheets/d/$cleanId/export?format=xlsx")
      }
    }.distinct()

    for (candidateUrl in publicCandidates) {
      val outcome = executeReadOnlyGetDownload(
        url = candidateUrl,
        bearerToken = null,
        cacheDir = cacheDir,
        safeId = safeId,
        fallbackName = resolvedName,
      )
      when (outcome) {
        is BinaryDownloadOutcome.Saved -> {
          return@withContext DriveExcelDownloadResult.Success(
            cachedFile = outcome.file,
            fileName = outcome.fileName,
            mimeType = if (outcome.isLegacyXls) "application/vnd.ms-excel" else MIME_XLSX,
            fileId = cleanId,
            isLegacyXls = outcome.isLegacyXls,
          )
        }
        is BinaryDownloadOutcome.HtmlReturned -> {
          sawHtmlResponse = true
        }
        is BinaryDownloadOutcome.NetworkError -> {
          return@withContext DriveExcelDownloadResult.Failure(
            "Không thể kết nối máy chủ Google Drive. Vui lòng kiểm tra Wi-Fi hoặc 4G rồi thử lại."
          )
        }
        else -> Unit
      }
    }

    // 3. Friendly Vietnamese guidance when Drive returned HTML / private / expired token / virus scan warning
    return@withContext when {
      tokenExpired -> DriveExcelDownloadResult.AuthOrAccessError(
        message = "Quyền truy cập chỉ đọc Google Drive cần được xác nhận lại. Vui lòng kiểm tra kết nối hoặc cấp lại quyền xem tệp.",
        needsSignIn = true,
        tokenExpired = true,
      )
      sawHtmlResponse && accessToken.isNullOrBlank() -> DriveExcelDownloadResult.AuthOrAccessError(
        message = "Tệp Google Drive/Sheets đang ở chế độ riêng tư hoặc cần xác nhận tải xuống (Drive trả về trang HTML). Hãy đăng nhập tài khoản Google trong Edu Office hoặc bật quyền \"Bất kỳ ai có đường liên kết đều có thể xem\".",
        needsSignIn = true,
      )
      sawHtmlResponse -> DriveExcelDownloadResult.AuthOrAccessError(
        message = "Google Drive trả về trang xác nhận/từ chối truy cập thay vì tệp .xlsx. Hãy kiểm tra quyền xem tệp của tài khoản Google hiện tại hoặc chia sẻ công khai đường link.",
        needsSignIn = false,
      )
      else -> DriveExcelDownloadResult.AuthOrAccessError(
        message = "Không thể tải tệp Excel từ Google Drive. Vui lòng đăng nhập Google hoặc kiểm tra lại quyền chia sẻ của đường dẫn.",
        needsSignIn = accessToken.isNullOrBlank(),
      )
    }
  }

  private sealed interface MetadataFetch {
    data class Ok(val name: String, val mimeType: String) : MetadataFetch
    data object Unauthorized : MetadataFetch
    data class Error(val code: Int) : MetadataFetch
  }

  private fun fetchDriveMetadata(fileId: String, accessToken: String): MetadataFetch {
    val req = Request.Builder()
      .url("https://www.googleapis.com/drive/v3/files/$fileId?fields=id,name,mimeType&supportsAllDrives=true")
      .header("Authorization", "Bearer $accessToken")
      .get()
      .build()
    return runCatching {
      httpClient.newCall(req).execute().use { resp ->
        if (resp.code == 401) return@use MetadataFetch.Unauthorized
        if (!resp.isSuccessful) return@use MetadataFetch.Error(resp.code)
        val raw = resp.body?.string().orEmpty()
        val json = JSONObject(raw)
        MetadataFetch.Ok(
          name = json.optString("name", ""),
          mimeType = json.optString("mimeType", ""),
        )
      }
    }.getOrElse { MetadataFetch.Error(-1) }
  }

  private sealed interface BinaryDownloadOutcome {
    data class Saved(val file: File, val fileName: String, val isLegacyXls: Boolean) : BinaryDownloadOutcome
    data object Unauthorized : BinaryDownloadOutcome
    data object HtmlReturned : BinaryDownloadOutcome
    data class HttpError(val code: Int) : BinaryDownloadOutcome
    data class NetworkError(val message: String) : BinaryDownloadOutcome
  }

  private fun executeReadOnlyGetDownload(
    url: String,
    bearerToken: String?,
    cacheDir: File,
    safeId: String,
    fallbackName: String,
  ): BinaryDownloadOutcome {
    val reqBuilder = Request.Builder()
      .url(url)
      .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36")
      .get()
    if (!bearerToken.isNullOrBlank()) {
      reqBuilder.header("Authorization", "Bearer $bearerToken")
    }

    return try {
      httpClient.newCall(reqBuilder.build()).execute().use { resp ->
        if (resp.code == 401) return BinaryDownloadOutcome.Unauthorized
        if (!resp.isSuccessful) return BinaryDownloadOutcome.HttpError(resp.code)

        val contentLength = resp.body?.contentLength() ?: -1L
        if (contentLength > MAX_DOWNLOAD_BYTES) {
          return BinaryDownloadOutcome.NetworkError("Tệp Excel vượt quá giới hạn dung lượng 35 MB.")
        }

        val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
        val bytes = resp.body?.bytes() ?: return BinaryDownloadOutcome.HttpError(resp.code)
        if (bytes.isEmpty()) return BinaryDownloadOutcome.HttpError(resp.code)

        // Strictly check ZIP magic bytes (0x50, 0x4B = "PK") or legacy OLE2 (0xD0, 0xCF, 0x11, 0xE0)
        val isZip = XlsxPcParser.isZipFileSignature(bytes)
        val isOle2 = XlsxPcParser.isOle2BinarySignature(bytes)
        if (!isZip && !isOle2) {
          if (contentType.contains("text/html") || XlsxPcParser.looksLikeHtmlResponse(bytes)) {
            return BinaryDownloadOutcome.HtmlReturned
          }
          return BinaryDownloadOutcome.HtmlReturned
        }

        val headerName = extractFilenameFromDisposition(resp.header("Content-Disposition"))
        val rawName = headerName?.takeIf { it.isNotBlank() } ?: fallbackName
        val ext = if (isOle2 && !isZip) "xls" else "xlsx"
        val finalDisplayName = if (rawName.lowercase(Locale.US).endsWith(".$ext")) {
          rawName
        } else {
          "${rawName.substringBeforeLast('.')}.$ext"
        }

        // Confine cached copy strictly inside cacheDir/readonly_excel_cache/
        val outFile = File(cacheDir, "readonly_${safeId}.$ext")
        val canonicalBase = cacheDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
        if (!outFile.canonicalPath.startsWith(canonicalBase)) {
          return BinaryDownloadOutcome.NetworkError("Đường dẫn lưu tệp tạm không hợp lệ.")
        }
        outFile.writeBytes(bytes)
        BinaryDownloadOutcome.Saved(
          file = outFile,
          fileName = finalDisplayName,
          isLegacyXls = isOle2 && !isZip,
        )
      }
    } catch (e: Exception) {
      BinaryDownloadOutcome.NetworkError(e.localizedMessage ?: "Không thể kết nối mạng")
    }
  }

  private fun extractFilenameFromDisposition(header: String?): String? {
    if (header.isNullOrBlank()) return null
    val utf8Match = Regex("filename\\*=(?:UTF-8|utf-8)''([^;\\s]+)").find(header)
    if (utf8Match != null) {
      return runCatching { URLDecoder.decode(utf8Match.groupValues[1], "UTF-8") }.getOrNull()
    }
    val plainMatch = Regex("filename=\"?([^\";]+)\"?").find(header)
    return plainMatch?.groupValues?.getOrNull(1)?.trim()
  }
}
