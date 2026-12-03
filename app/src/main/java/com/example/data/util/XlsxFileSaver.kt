package com.example.data.util

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream

data class XlsxSaveOutcome(
  val savedFileName: String,
  val savedUriStr: String?,
  val savedLocalFile: File?,
  val savedToDocumentsFolder: Boolean,
)

/**
 * Pure Android SAF + MediaStore `.xlsx` file saver enforcing:
 * - Exact original filename preservation on Save (NEVER appends `_edited`, `_copy`, or `(1)`).
 * - Google Drive / read-only URIs never modify Drive; instead save cleanly to `Documents/EduOffice/<exactName>`
 *   and rebind future saves directly to that local copy (overwriting in-place without `(1)`).
 * - Separate Save As via SAF `CreateDocument` returning the newly chosen URI & exact filename.
 */
object XlsxFileSaver {
  const val XLSX_MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

  fun normalizeExactXlsxFileName(rawName: String): String {
    val cleaned = rawName
      .trim()
      .replace(Regex("[\\\\/:*?\"<>|]"), "_")
      .trim()
    if (cleaned.isEmpty()) return "Bang_tinh.xlsx"
    return when {
      cleaned.endsWith(".xlsx", ignoreCase = true) -> {
        cleaned.dropLast(5) + ".xlsx"
      }
      cleaned.endsWith(".xls", ignoreCase = true) -> {
        cleaned.dropLast(4) + ".xlsx"
      }
      else -> "$cleaned.xlsx"
    }
  }

  fun isAppPrivateCacheOrReadOnlyCopy(context: Context, file: File): Boolean {
    val path = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
    val cacheRoot = runCatching { context.cacheDir.canonicalPath }.getOrElse { context.cacheDir.absolutePath }
    return path.startsWith(cacheRoot) ||
      path.contains("/readonly_excel_cache/") ||
      path.contains("\\readonly_excel_cache\\") ||
      !file.canWrite()
  }

  fun saveKeepingOriginalName(
    context: Context,
    originalXlsxFile: File?,
    activeUriStr: String?,
    exactFileName: String,
    isDriveSource: Boolean,
    workbook: XlsxWorkbookDocument,
    modifiedSheetIndices: Set<Int>,
  ): Result<XlsxSaveOutcome> = runCatching {
    val normalizedName = normalizeExactXlsxFileName(exactFileName)
    val tmpOut = File(context.cacheDir, "xlsx_save_${System.currentTimeMillis()}.xlsx")
    try {
      XlsxSurgicalWriter.writeRoundTripToFile(
        originalXlsxFile = originalXlsxFile,
        workbook = workbook,
        modifiedSheetIndices = modifiedSheetIndices,
        targetFile = tmpOut,
      ).getOrThrow()

      // 1. Try overwriting writable local content:// URI (e.g. SAF document URI or previously saved MediaStore URI)
      if (!isDriveSource && activeUriStr != null && activeUriStr.startsWith("content://")) {
        val uri = Uri.parse(activeUriStr)
        val wroteUri = tryWriteFileToUri(context, uri, tmpOut)
        if (wroteUri) {
          val syncedLocal = if (originalXlsxFile != null && originalXlsxFile.parentFile?.exists() == true) {
            runCatching {
              tmpOut.copyTo(originalXlsxFile, overwrite = true)
              originalXlsxFile
            }.getOrNull() ?: originalXlsxFile
          } else {
            originalXlsxFile
          }
          return@runCatching XlsxSaveOutcome(
            savedFileName = normalizedName,
            savedUriStr = activeUriStr,
            savedLocalFile = syncedLocal,
            savedToDocumentsFolder = false,
          )
        }
      }

      // 2. Try overwriting directly writable local file (not app cache / read-only Drive cache)
      if (!isDriveSource && originalXlsxFile != null && !isAppPrivateCacheOrReadOnlyCopy(context, originalXlsxFile)) {
        tmpOut.copyTo(originalXlsxFile, overwrite = true)
        return@runCatching XlsxSaveOutcome(
          savedFileName = normalizedName,
          savedUriStr = activeUriStr,
          savedLocalFile = originalXlsxFile,
          savedToDocumentsFolder = false,
        )
      }

      // 3. Google Drive / Shared Link / Read-Only URI (e.g. Zalo) -> Save into Documents/EduOffice/<exactName>
      // Never touch Drive; overwrite existing exact filename in Documents/EduOffice so Android never adds "(1)".
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val mediaStoreUri = saveToMediaStoreDocumentsEduOffice(context, normalizedName, tmpOut)
        if (mediaStoreUri != null) {
          val syncedCache = syncWorkingCacheCopy(context, normalizedName, originalXlsxFile, tmpOut)
          return@runCatching XlsxSaveOutcome(
            savedFileName = normalizedName,
            savedUriStr = mediaStoreUri.toString(),
            savedLocalFile = syncedCache,
            savedToDocumentsFolder = true,
          )
        }
      }

      // 4. Fallback for API 24-28 (or if MediaStore query/insert was restricted): app-external Documents/EduOffice
      val docsDir = File(
        context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
        "EduOffice",
      ).apply { mkdirs() }
      val destFile = File(docsDir, normalizedName)
      tmpOut.copyTo(destFile, overwrite = true)
      XlsxSaveOutcome(
        savedFileName = normalizedName,
        savedUriStr = null,
        savedLocalFile = destFile,
        savedToDocumentsFolder = true,
      )
    } finally {
      if (tmpOut.exists()) tmpOut.delete()
    }
  }

  fun saveAsToUri(
    context: Context,
    originalXlsxFile: File?,
    targetUri: Uri,
    fallbackName: String,
    workbook: XlsxWorkbookDocument,
    modifiedSheetIndices: Set<Int>,
  ): Result<XlsxSaveOutcome> = runCatching {
    val tmpOut = File(context.cacheDir, "xlsx_save_as_${System.currentTimeMillis()}.xlsx")
    try {
      XlsxSurgicalWriter.writeRoundTripToFile(
        originalXlsxFile = originalXlsxFile,
        workbook = workbook,
        modifiedSheetIndices = modifiedSheetIndices,
        targetFile = tmpOut,
      ).getOrThrow()

      val wrote = tryWriteFileToUri(context, targetUri, tmpOut)
      if (!wrote) {
        error("Không thể mở luồng ghi tới tệp vừa chọn.")
      }

      val resolvedName = normalizeExactXlsxFileName(
        queryDisplayName(context, targetUri) ?: fallbackName,
      )
      val syncedCache = syncWorkingCacheCopy(context, resolvedName, null, tmpOut)
      XlsxSaveOutcome(
        savedFileName = resolvedName,
        savedUriStr = targetUri.toString(),
        savedLocalFile = syncedCache,
        savedToDocumentsFolder = false,
      )
    } finally {
      if (tmpOut.exists()) tmpOut.delete()
    }
  }

  private fun saveToMediaStoreDocumentsEduOffice(
    context: Context,
    exactFileName: String,
    sourceTmpFile: File,
  ): Uri? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val resolver = context.contentResolver
    val collection = MediaStore.Files.getContentUri("external")
    val relPath = "${Environment.DIRECTORY_DOCUMENTS}/EduOffice"

    // Query for an existing file with the exact DISPLAY_NAME inside Documents/EduOffice so we reuse it cleanly
    val existingUri: Uri? = runCatching {
      val projection = arrayOf(MediaStore.MediaColumns._ID)
      val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
      val selectionArgs = arrayOf(exactFileName, "$relPath%")
      resolver.query(collection, projection, selection, selectionArgs, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { cursor ->
        if (cursor.moveToFirst()) {
          val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
          ContentUris.withAppendedId(collection, id)
        } else null
      }
    }.getOrNull()

    if (existingUri != null) {
      if (tryWriteFileToUri(context, existingUri, sourceTmpFile)) {
        runCatching {
          val touch = ContentValues().apply {
            put(MediaStore.MediaColumns.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
          }
          resolver.update(existingUri, touch, null, null)
        }
        return existingUri
      }
    }

    return runCatching {
      val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, exactFileName)
        put(MediaStore.MediaColumns.MIME_TYPE, XLSX_MIME_TYPE)
        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
      }
      val newUri = resolver.insert(collection, values) ?: return@runCatching null
      val wrote = tryWriteFileToUri(context, newUri, sourceTmpFile)
      if (!wrote) {
        runCatching { resolver.delete(newUri, null, null) }
        return@runCatching null
      }
      val doneValues = ContentValues().apply {
        put(MediaStore.MediaColumns.IS_PENDING, 0)
      }
      resolver.update(newUri, doneValues, null, null)
      newUri
    }.getOrNull()
  }

  private fun tryWriteFileToUri(context: Context, uri: Uri, sourceFile: File): Boolean {
    return runCatching {
      val out: OutputStream = context.contentResolver.openOutputStream(uri, "wt")
        ?: context.contentResolver.openOutputStream(uri, "w")
        ?: return false
      out.use { os ->
        FileInputStream(sourceFile).use { inp -> inp.copyTo(os) }
        os.flush()
      }
      true
    }.getOrDefault(false)
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
        } else null
      }
    }.getOrNull()
  }

  private fun syncWorkingCacheCopy(
    context: Context,
    exactName: String,
    existingFile: File?,
    tmpOut: File,
  ): File? {
    return runCatching {
      val target = if (existingFile != null && existingFile.parentFile?.exists() == true) {
        existingFile
      } else {
        val dir = File(context.filesDir, "eduoffice_saved_cache").apply { mkdirs() }
        File(dir, exactName)
      }
      tmpOut.copyTo(target, overwrite = true)
      target
    }.getOrNull()
  }
}
