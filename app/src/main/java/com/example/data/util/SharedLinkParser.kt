package com.example.data.util

import com.example.data.model.DocumentType
import com.example.data.model.ParsedSharedLink
import java.net.URI

object SharedLinkParser {
  private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

  private val trustedGoogleHosts = setOf(
    "docs.google.com",
    "drive.google.com",
    "sheets.google.com",
    "slides.google.com",
    "accounts.google.com",
  )

  private val docIdRegex = Regex("""/(?:document|spreadsheets|presentation|file)/d/(?:e/)?([a-zA-Z0-9_-]+)""")
  private val queryIdRegex = Regex("""[?&]id=([a-zA-Z0-9_-]+)""")
  private val gidRegex = Regex("""[?&#]gid=(\d+)""")

  fun parseSharedText(sharedText: String?, sharedSubject: String? = null): ParsedSharedLink? {
    if (sharedText.isNullOrBlank()) return null
    val match = urlRegex.find(sharedText.trim()) ?: return null
    var rawUrl = match.value.trimEnd('.', ',', ')', ']', ';')
    val initialUri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
    val host = initialUri.host?.lowercase() ?: return null

    val isTrusted = host in trustedGoogleHosts || host.endsWith(".googleusercontent.com")
    // Upgrade http:// links on trusted Google hosts to https:// safely
    if ("http".equals(initialUri.scheme, ignoreCase = true)) {
      if (isTrusted) {
        rawUrl = "https://" + rawUrl.removePrefix("http://").removePrefix("HTTP://")
      } else {
        return null
      }
    } else if (!"https".equals(initialUri.scheme, ignoreCase = true)) {
      return null
    }

    val detectedType = detectDocumentTypeFromUrl(rawUrl, host)
    val fileId = extractDriveFileId(rawUrl)
    val cleanTitle = sharedSubject
      ?.trim()
      ?.takeIf { it.isNotEmpty() }
      ?: defaultTitleForType(detectedType, fileId)

    return ParsedSharedLink(
      url = rawUrl,
      title = cleanTitle,
      type = detectedType,
      driveFileId = fileId,
      isTrustedGoogleHost = isTrusted,
    )
  }

  fun isTrustedWebViewUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    if (!"https".equals(uri.scheme, ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    return host in trustedGoogleHosts || host.endsWith(".googleusercontent.com")
  }

  fun isGoogleSheetUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase()
    val host = runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
    return (host == "docs.google.com" && lower.contains("/spreadsheets")) ||
      host == "sheets.google.com"
  }

  fun isGoogleDocUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase()
    val host = runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
    return host == "docs.google.com" && lower.contains("/document")
  }

  fun buildGoogleDocExportDocxUrl(fileId: String?): String? {
    if (fileId.isNullOrBlank()) return null
    return "https://docs.google.com/document/d/$fileId/export?format=docx"
  }

  fun isGoogleDriveFileUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val host = runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
    return host == "drive.google.com" && extractDriveFileId(url) != null
  }

  fun buildDrivePublicDownloadUrl(fileId: String?): String? {
    if (fileId.isNullOrBlank()) return null
    return "https://drive.google.com/uc?export=download&id=$fileId"
  }

  fun isPublishedSheetUrl(url: String): Boolean =
    url.contains("/spreadsheets/d/e/", ignoreCase = true)

  fun extractSheetGid(url: String): String? =
    gidRegex.find(url)?.groupValues?.getOrNull(1)

  fun buildGoogleSheetExportXlsxUrl(url: String, fileId: String?): String? {
    if (fileId.isNullOrBlank()) return null
    return if (isPublishedSheetUrl(url)) {
      "https://docs.google.com/spreadsheets/d/e/$fileId/pub?output=xlsx"
    } else {
      "https://docs.google.com/spreadsheets/d/$fileId/export?format=xlsx"
    }
  }

  fun buildGoogleSheetExportCsvUrl(url: String, fileId: String?): String? {
    if (fileId.isNullOrBlank()) return null
    val gid = extractSheetGid(url)
    return if (isPublishedSheetUrl(url)) {
      val gidPart = gid?.let { "&gid=$it&single=true" }.orEmpty()
      "https://docs.google.com/spreadsheets/d/e/$fileId/pub?output=csv$gidPart"
    } else {
      val gidPart = gid?.let { "&gid=$it" }.orEmpty()
      "https://docs.google.com/spreadsheets/d/$fileId/export?format=csv$gidPart"
    }
  }

  fun detectDocumentTypeFromUrl(url: String, hostOverride: String? = null): DocumentType {
    val lower = url.lowercase()
    val host = hostOverride?.lowercase() ?: runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
    return when {
      lower.contains("docs.google.com/document") || (host == "docs.google.com" && lower.contains("/document/")) ->
        DocumentType.DOC
      lower.contains("docs.google.com/spreadsheets") || host == "sheets.google.com" ->
        DocumentType.SHEET
      lower.contains("docs.google.com/presentation") || host == "slides.google.com" ->
        DocumentType.SLIDE
      lower.endsWith(".pdf") || lower.contains(".pdf?") ->
        DocumentType.PDF
      lower.contains("drive.google.com") ->
        DocumentType.PDF
      else -> DocumentType.OTHER
    }
  }

  fun extractDriveFileId(url: String): String? {
    docIdRegex.find(url)?.groupValues?.getOrNull(1)?.let { return it }
    queryIdRegex.find(url)?.groupValues?.getOrNull(1)?.let { return it }
    return null
  }

  fun detectDocumentTypeFromMimeOrName(mimeType: String?, fileName: String?): DocumentType {
    val mime = mimeType.orEmpty().lowercase()
    val name = fileName.orEmpty().lowercase()
    return when {
      mime == "application/vnd.google-apps.spreadsheet" ||
        mime.contains("spreadsheetml") ||
        mime == "application/vnd.ms-excel" ||
        mime == "application/msexcel" ||
        mime == "application/x-msexcel" ||
        mime == "application/x-excel" ||
        mime == "text/csv" ||
        mime == "text/comma-separated-values" ||
        mime == "text/tab-separated-values" ||
        mime == "application/csv" ||
        name.endsWith(".xls") ||
        name.endsWith(".xlsx") ||
        name.endsWith(".xlsm") ||
        name.endsWith(".csv") ||
        name.endsWith(".tsv") ||
        name.endsWith(".ods") -> DocumentType.SHEET

      mime == "application/vnd.google-apps.presentation" ||
        mime.contains("presentationml") ||
        mime == "application/vnd.ms-powerpoint" ||
        mime == "application/mspowerpoint" ||
        mime == "application/powerpoint" ||
        name.endsWith(".ppt") ||
        name.endsWith(".pptx") ||
        name.endsWith(".pps") ||
        name.endsWith(".ppsx") ||
        name.endsWith(".eduppt") ||
        name.endsWith(".odp") -> DocumentType.SLIDE

      mime == "application/pdf" || name.endsWith(".pdf") -> DocumentType.PDF

      mime == "application/vnd.google-apps.document" ||
        mime.contains("wordprocessingml") ||
        mime == "application/msword" ||
        mime == "application/rtf" ||
        mime == "text/rtf" ||
        mime.startsWith("text/") ||
        name.endsWith(".doc") ||
        name.endsWith(".docx") ||
        name.endsWith(".txt") ||
        name.endsWith(".text") ||
        name.endsWith(".md") ||
        name.endsWith(".markdown") ||
        name.endsWith(".rtf") ||
        name.endsWith(".log") ||
        name.endsWith(".odt") -> DocumentType.DOC

      else -> DocumentType.OTHER
    }
  }

  private fun defaultTitleForType(type: DocumentType, fileId: String?): String {
    val suffix = fileId?.take(6)?.let { " ($it)" }.orEmpty()
    return when (type) {
      DocumentType.DOC -> "Google Word chia sẻ$suffix"
      DocumentType.SHEET -> "Google Sheet$suffix.xlsx"
      DocumentType.SLIDE -> "Google Powerpoint chia sẻ$suffix"
      DocumentType.PDF -> "Tài liệu Google Drive$suffix"
      DocumentType.OTHER -> "Liên kết tài liệu$suffix"
    }
  }
}
