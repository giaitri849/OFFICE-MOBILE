package com.example.data.remote

import com.example.data.util.SharedLinkParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface DriveWordDownloadResult {
  data class Success(
    val cachedFile: File,
    val fileName: String,
    val mimeType: String,
    val fileId: String,
    val isLegacyDoc: Boolean = false,
  ) : DriveWordDownloadResult

  data class AuthOrAccessError(
    val message: String,
    val needsSignIn: Boolean = false,
    val tokenExpired: Boolean = false,
  ) : DriveWordDownloadResult

  data class Failure(val message: String) : DriveWordDownloadResult
}

/**
 * Dedicated OkHttp-based Google Docs & Word (.docx) downloader from Google Drive or shared links.
 * - Uses ONLY OkHttp (zero google-api-services-drive / google-api-client desktop libraries).
 * - Checks metadata first when authenticated to prevent HTTP 403 fileNotDownloadable:
 *   + Google Docs -> /drive/v3/files/{id}/export?mimeType=application/vnd.openxmlformats-officedocument.wordprocessingml.document
 *   + Uploaded .docx -> /drive/v3/files/{id}?alt=media
 * - Supports public shared links without login:
 *   + docs.google.com/document/d/{ID} -> /export?format=docx
 *   + drive.google.com/file/d/{ID} -> /uc?export=download&id={ID} (auto-follows HTTP 302 redirects)
 * - Strictly verifies ZIP magic signature (0x50, 0x4B = "PK") or OLE2 (.doc) before returning.
 * - Stores cached files in cacheDir/drive_word/ with automatic stale-cache cleanup.
 */
object DriveWordDownloader {
  const val CACHE_SUBDIR = "drive_word"
  const val MIME_GOOGLE_DOC = "application/vnd.google-apps.document"
  const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
  const val MIME_LEGACY_DOC = "application/msword"
  private const val MAX_DOWNLOAD_BYTES = 40L * 1024L * 1024L // 40 MB safety cap

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .followRedirects(true)
      .followSslRedirects(true)
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .build()
  }

  private val driveWordFileIdRegex = Regex(
    """(?:docs\.google\.com/document/d/(?:e/)?|drive\.google\.com/file/d/|/d/|[?&]id=)([a-zA-Z0-9_-]{10,})"""
  )

  fun extractFileId(rawUrlOrId: String): String? {
    val trimmed = rawUrlOrId.trim()
    if (trimmed.isEmpty()) return null
    SharedLinkParser.extractDriveFileId(trimmed)?.let { return it }
    driveWordFileIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    if (Regex("^[a-zA-Z0-9_-]{15,}$").matches(trimmed)) return trimmed
    return null
  }

  fun cacheDirFor(appCacheDir: File): File =
    File(appCacheDir, CACHE_SUBDIR).apply { mkdirs() }

  fun cleanupStaleCache(appCacheDir: File, maxAgeMillis: Long = 24L * 60L * 60L * 1000L) {
    runCatching {
      val dir = File(appCacheDir, CACHE_SUBDIR)
      if (!dir.exists() || !dir.isDirectory) return
      val cutoff = System.currentTimeMillis() - maxAgeMillis
      dir.listFiles()?.forEach { f ->
        if (f.isFile && (maxAgeMillis == 0L || f.lastModified() < cutoff)) {
          f.delete()
        }
      }
    }
  }

  fun isZipMagic(bytes: ByteArray): Boolean =
    bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

  fun isOle2Magic(bytes: ByteArray): Boolean =
    bytes.size >= 4 &&
      bytes[0] == 0xD0.toByte() &&
      bytes[1] == 0xCF.toByte() &&
      bytes[2] == 0x11.toByte() &&
      bytes[3] == 0xE0.toByte()

  fun looksLikeHtml(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val sample = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8).trimStart().lowercase(Locale.US)
    return sample.startsWith("<!doctype") ||
      sample.startsWith("<html") ||
      sample.startsWith("<head") ||
      sample.startsWith("<script") ||
      sample.contains("<html") ||
      sample.contains("accounts.google.com") ||
      sample.contains("servicelogin") ||
      sample.contains("virus scan")
  }

  suspend fun downloadWordFromDriveOrLink(
    appCacheDir: File,
    fileId: String,
    sourceUrl: String? = null,
    knownMimeType: String? = null,
    titleHint: String? = null,
    accessToken: String? = null,
  ): DriveWordDownloadResult = withContext(Dispatchers.IO) {
    val cleanId = fileId.trim()
    if (cleanId.isBlank()) {
      return@withContext DriveWordDownloadResult.Failure("Không tìm thấy mã tệp Google Docs/Drive hợp lệ trong đường dẫn.")
    }

    val cacheDir = cacheDirFor(appCacheDir)
    val safeId = cleanId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48)

    var resolvedName = titleHint?.takeIf { it.isNotBlank() } ?: "VanBan_$safeId.docx"
    var resolvedMime = knownMimeType.orEmpty()
    var tokenExpired = false
    var sawHtmlResponse = false

    // 1. Authenticated Drive REST API v3 flow (metadata first to avoid 403 fileNotDownloadable)
    if (!accessToken.isNullOrBlank()) {
      when (val meta = fetchDriveMetadata(cleanId, accessToken)) {
        is MetadataFetch.Ok -> {
          if (meta.name.isNotBlank()) resolvedName = meta.name
          if (meta.mimeType.isNotBlank()) resolvedMime = meta.mimeType
        }
        is MetadataFetch.Unauthorized -> tokenExpired = true
        is MetadataFetch.Error -> Unit
      }

      if (!tokenExpired) {
        val isGoogleDoc = resolvedMime.equals(MIME_GOOGLE_DOC, ignoreCase = true) ||
          (resolvedMime.isBlank() && isGoogleDocUrl(sourceUrl))
        val downloadUrl = if (isGoogleDoc) {
          "https://www.googleapis.com/drive/v3/files/$cleanId/export?mimeType=$MIME_DOCX"
        } else {
          "https://www.googleapis.com/drive/v3/files/$cleanId?alt=media&supportsAllDrives=true"
        }

        when (
          val outcome = executeBinaryDownload(
            url = downloadUrl,
            bearerToken = accessToken,
            cacheDir = cacheDir,
            safeId = safeId,
            fallbackName = resolvedName,
          )
        ) {
          is BinaryDownloadOutcome.Saved -> {
            return@withContext DriveWordDownloadResult.Success(
              cachedFile = outcome.file,
              fileName = outcome.fileName,
              mimeType = if (outcome.isLegacyDoc) MIME_LEGACY_DOC else MIME_DOCX,
              fileId = cleanId,
              isLegacyDoc = outcome.isLegacyDoc,
            )
          }
          is BinaryDownloadOutcome.Unauthorized -> tokenExpired = true
          is BinaryDownloadOutcome.HtmlReturned -> sawHtmlResponse = true
          is BinaryDownloadOutcome.HttpError -> {
            // If ?alt=media returned 403 fileNotDownloadable on a Google Doc, retry /export
            if (!isGoogleDoc && outcome.code == 403) {
              val exportRetry = executeBinaryDownload(
                url = "https://www.googleapis.com/drive/v3/files/$cleanId/export?mimeType=$MIME_DOCX",
                bearerToken = accessToken,
                cacheDir = cacheDir,
                safeId = safeId,
                fallbackName = resolvedName,
              )
              if (exportRetry is BinaryDownloadOutcome.Saved) {
                return@withContext DriveWordDownloadResult.Success(
                  cachedFile = exportRetry.file,
                  fileName = exportRetry.fileName,
                  mimeType = MIME_DOCX,
                  fileId = cleanId,
                  isLegacyDoc = exportRetry.isLegacyDoc,
                )
              }
            }
          }
          is BinaryDownloadOutcome.NetworkError -> {
            return@withContext DriveWordDownloadResult.Failure(
              "Lỗi kết nối mạng khi tải tài liệu từ Google Drive: ${outcome.message}"
            )
          }
        }
      }
    }

    // 2. Public shared link flow (works without sign-in for public / anyone-with-link documents)
    val isDocLink = isGoogleDocUrl(sourceUrl) || resolvedMime.equals(MIME_GOOGLE_DOC, ignoreCase = true)
    val publicCandidates = buildList {
      if (isDocLink) {
        add("https://docs.google.com/document/d/$cleanId/export?format=docx")
        add("https://drive.google.com/uc?export=download&id=$cleanId")
      } else {
        add("https://drive.google.com/uc?export=download&id=$cleanId")
        add("https://docs.google.com/document/d/$cleanId/export?format=docx")
      }
    }.distinct()

    for (candidateUrl in publicCandidates) {
      when (
        val outcome = executeBinaryDownload(
          url = candidateUrl,
          bearerToken = null,
          cacheDir = cacheDir,
          safeId = safeId,
          fallbackName = resolvedName,
        )
      ) {
        is BinaryDownloadOutcome.Saved -> {
          return@withContext DriveWordDownloadResult.Success(
            cachedFile = outcome.file,
            fileName = outcome.fileName,
            mimeType = if (outcome.isLegacyDoc) MIME_LEGACY_DOC else MIME_DOCX,
            fileId = cleanId,
            isLegacyDoc = outcome.isLegacyDoc,
          )
        }
        is BinaryDownloadOutcome.HtmlReturned -> sawHtmlResponse = true
        is BinaryDownloadOutcome.NetworkError -> {
          return@withContext DriveWordDownloadResult.Failure(
            "Không thể kết nối máy chủ Google Drive. Vui lòng kiểm tra Wi-Fi hoặc 4G rồi thử lại."
          )
        }
        else -> Unit
      }
    }

    // 3. Friendly Vietnamese error guidance (never crashes)
    return@withContext when {
      tokenExpired -> DriveWordDownloadResult.AuthOrAccessError(
        message = "Phiên đăng nhập Google Drive đã hết hạn. Vui lòng đăng nhập lại Google để tải tài liệu Word này.",
        needsSignIn = true,
        tokenExpired = true,
      )
      sawHtmlResponse && accessToken.isNullOrBlank() -> DriveWordDownloadResult.AuthOrAccessError(
        message = "Tài liệu Google Docs/Drive đang ở chế độ riêng tư hoặc yêu cầu xác nhận quyền truy cập (Drive trả về trang HTML). Hãy đăng nhập tài khoản Google trong Edu Office hoặc bật quyền \"Bất kỳ ai có đường liên kết đều có thể xem\".",
        needsSignIn = true,
      )
      sawHtmlResponse -> DriveWordDownloadResult.AuthOrAccessError(
        message = "Google Drive trả về trang xác nhận/từ chối quyền truy cập thay vì tệp Word (.docx). Vui lòng kiểm tra quyền xem của tài khoản Google hiện tại hoặc chia sẻ công khai liên kết.",
        needsSignIn = false,
      )
      else -> DriveWordDownloadResult.AuthOrAccessError(
        message = "Không thể tải tệp Word từ Google Drive. Vui lòng đăng nhập Google hoặc kiểm tra lại quyền chia sẻ của đường dẫn.",
        needsSignIn = accessToken.isNullOrBlank(),
      )
    }
  }

  private fun isGoogleDocUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase(Locale.US)
    return lower.contains("docs.google.com/document")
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
    data class Saved(val file: File, val fileName: String, val isLegacyDoc: Boolean) : BinaryDownloadOutcome
    data object Unauthorized : BinaryDownloadOutcome
    data object HtmlReturned : BinaryDownloadOutcome
    data class HttpError(val code: Int) : BinaryDownloadOutcome
    data class NetworkError(val message: String) : BinaryDownloadOutcome
  }

  private fun executeBinaryDownload(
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
          return BinaryDownloadOutcome.NetworkError("Tệp Word vượt quá giới hạn dung lượng 40 MB.")
        }

        val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
        val bytes = resp.body?.bytes() ?: return BinaryDownloadOutcome.HttpError(resp.code)
        if (bytes.isEmpty()) return BinaryDownloadOutcome.HttpError(resp.code)

        // Strict magic-byte validation (0x50, 0x4B = "PK" for .docx, or OLE2 for legacy .doc)
        val isZip = isZipMagic(bytes)
        val isOle2 = isOle2Magic(bytes)
        if (!isZip && !isOle2) {
          if (contentType.contains("text/html") || looksLikeHtml(bytes)) {
            return BinaryDownloadOutcome.HtmlReturned
          }
          return BinaryDownloadOutcome.HtmlReturned
        }

        val headerName = extractFilenameFromDisposition(resp.header("Content-Disposition"))
        val rawName = headerName?.takeIf { it.isNotBlank() } ?: fallbackName
        val ext = if (isOle2 && !isZip) "doc" else "docx"
        val finalDisplayName = if (rawName.lowercase(Locale.US).endsWith(".$ext")) {
          rawName
        } else {
          "${rawName.substringBeforeLast('.')}.$ext"
        }

        val outFile = File(cacheDir, "drive_${safeId}.$ext")
        outFile.writeBytes(bytes)
        BinaryDownloadOutcome.Saved(
          file = outFile,
          fileName = finalDisplayName,
          isLegacyDoc = isOle2 && !isZip,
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
