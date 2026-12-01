package com.example.data.model

enum class DocumentType(val labelVi: String) {
  DOC("Word"),
  SHEET("Excel"),
  SLIDE("Powerpoint"),
  PDF("PDF"),
  OTHER("Tài liệu");

  companion object {
    fun fromNameSafe(raw: String?): DocumentType =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
  }
}

enum class DocumentSource(val labelVi: String) {
  LOCAL("Thiết bị"),
  SAMPLE("Tệp mẫu"),
  GOOGLE_DRIVE("Google Drive"),
  SHARED_LINK("Liên kết chia sẻ");

  companion object {
    fun fromNameSafe(raw: String?): DocumentSource =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LOCAL
  }
}

enum class ViewMode {
  LIST,
  GRID,
}

enum class ThemePreference(val labelVi: String) {
  SYSTEM("Theo hệ thống"),
  LIGHT("Sáng"),
  DARK("Tối"),
}

data class OfficeDocument(
  val id: String,
  val title: String,
  val type: DocumentType,
  val source: DocumentSource,
  val uriOrUrl: String,
  val mimeType: String,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val localOfflinePath: String? = null,
  val driveFileId: String? = null,
  val isSample: Boolean = false,
) {
  val isOfflineAvailable: Boolean
    get() = !localOfflinePath.isNullOrBlank() ||
      source == DocumentSource.SAMPLE ||
      source == DocumentSource.LOCAL
}

data class GoogleAccountInfo(
  val email: String,
  val displayName: String,
  val photoUrl: String? = null,
  val hasDriveAccess: Boolean = false,
)

data class ParsedSharedLink(
  val url: String,
  val title: String,
  val type: DocumentType,
  val driveFileId: String?,
  val isTrustedGoogleHost: Boolean,
)
