package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.local.AppPreferences
import com.example.data.local.RecentDocumentDao
import com.example.data.local.RecentDocumentEntity
import com.example.data.local.UserPreferencesDataStore
import com.example.data.model.DocumentSource
import com.example.data.model.DocumentType
import com.example.data.model.GoogleAccountInfo
import com.example.data.model.OfficeDocument
import com.example.data.model.ParsedSharedLink
import com.example.data.model.ThemePreference
import com.example.data.model.ViewMode
import com.example.data.remote.BatchUpdateValuesRequest
import com.example.data.remote.CreateDriveFileRequest
import com.example.data.remote.DriveExcelDownloadResult
import com.example.data.remote.DriveExcelDownloader
import com.example.data.remote.DriveFileDto
import com.example.data.remote.DriveWordDownloadResult
import com.example.data.remote.DriveWordDownloader
import com.example.data.remote.GoogleDriveApi
import com.example.data.remote.GoogleSheetsApi
import com.example.data.remote.UpdateDriveFileRequest
import com.example.data.remote.ValueRangeDto
import com.example.data.util.DocxPcParser
import com.example.data.util.ExternalAppResolver
import com.example.data.util.FormulaEvaluator
import com.example.data.util.OfficeXmlCodec
import com.example.data.util.PresentationModel
import com.example.data.util.SampleFilesInitializer
import com.example.data.util.SharedLinkParser
import com.example.data.util.SpreadsheetModel
import com.example.data.util.WordParagraph
import com.example.data.util.WorksheetData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

class DocumentRepository(
  private val context: Context,
  private val dao: RecentDocumentDao,
  private val prefsDataStore: UserPreferencesDataStore,
  private val driveApi: GoogleDriveApi,
  private val sheetsApi: GoogleSheetsApi = GoogleSheetsApi.create(),
) {
  private val sheetHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .followRedirects(true)
      .followSslRedirects(true)
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .build()
  }

  val recentDocuments: Flow<List<OfficeDocument>> =
    dao.observeRecentDocuments().map { list -> list.map { it.toModel() } }

  val sampleDocuments: Flow<List<OfficeDocument>> =
    dao.observeSampleDocuments().map { list -> list.map { it.toModel() } }

  val deviceAndOfflineDocuments: Flow<List<OfficeDocument>> =
    dao.observeDeviceAndOfflineDocuments().map { list -> list.map { it.toModel() } }

  val appPreferences: Flow<AppPreferences> = prefsDataStore.preferences

  suspend fun initializeSamples() {
    val samples = SampleFilesInitializer.ensureSampleFiles(context)
    dao.deleteOldSamplesNotIn(samples.map { it.id })
    dao.insertIfAbsent(samples)
  }

  suspend fun getDocumentById(id: String): OfficeDocument? =
    dao.getDocumentById(id)?.toModel()

  suspend fun recordDocumentOpened(doc: OfficeDocument) {
    val updated = doc.copy(
      lastModifiedMillis = System.currentTimeMillis(),
      isSample = false,
      id = if (doc.isSample) "recent_${doc.id}" else doc.id,
    )
    dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
  }

  suspend fun recordSharedLinkOpened(parsed: ParsedSharedLink, saveToRecent: Boolean): OfficeDocument {
    val id = parsed.driveFileId?.let { "drive_$it" } ?: "link_${parsed.url.hashCode()}"
    val existing = dao.getDocumentById(id)?.toModel()
    val doc = OfficeDocument(
      id = id,
      title = existing?.title ?: parsed.title,
      type = parsed.type,
      source = DocumentSource.SHARED_LINK,
      uriOrUrl = parsed.url,
      mimeType = mimeTypeFor(parsed.type),
      sizeBytes = existing?.sizeBytes ?: 0L,
      lastModifiedMillis = System.currentTimeMillis(),
      localOfflinePath = existing?.localOfflinePath,
      driveFileId = parsed.driveFileId,
      isSample = false,
    )
    if (saveToRecent) {
      dao.upsertDocument(RecentDocumentEntity.fromModel(doc))
    }
    return doc
  }

  suspend fun importLocalUri(uri: Uri): OfficeDocument = withContext(Dispatchers.IO) {
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }

    var displayName = "Tài liệu thiết bị"
    var sizeBytes = 0L
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
      if (cursor.moveToFirst()) {
        if (nameIndex >= 0) {
          displayName = cursor.getString(nameIndex) ?: displayName
        }
        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
          sizeBytes = cursor.getLong(sizeIndex)
        }
      }
    }

    val rawMimeType = context.contentResolver.getType(uri)
    val mimeType = ExternalAppResolver.resolveMimeType(displayName, rawMimeType)
    val docType = SharedLinkParser.detectDocumentTypeFromMimeOrName(mimeType, displayName)

    val offlineDir = File(context.filesDir, "offline_docs").apply { mkdirs() }
    val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    val localCopy = File(offlineDir, "${System.currentTimeMillis()}_$safeName")
    context.contentResolver.openInputStream(uri)?.use { input ->
      FileOutputStream(localCopy).use { output ->
        input.copyTo(output)
      }
    }
    if (sizeBytes <= 0L && localCopy.exists()) {
      sizeBytes = localCopy.length()
    }

    val doc = OfficeDocument(
      id = "local_${uri.toString().hashCode()}",
      title = displayName,
      type = docType,
      source = DocumentSource.LOCAL,
      uriOrUrl = uri.toString(),
      mimeType = mimeType,
      sizeBytes = sizeBytes,
      lastModifiedMillis = System.currentTimeMillis(),
      localOfflinePath = if (localCopy.exists()) localCopy.absolutePath else null,
      isSample = false,
    )
    dao.upsertDocument(RecentDocumentEntity.fromModel(doc))
    doc
  }

  suspend fun createLocalDocument(title: String, type: DocumentType): OfficeDocument =
    withContext(Dispatchers.IO) {
      val cleanTitle = title.trim().ifEmpty {
        when (type) {
          DocumentType.DOC -> "Tệp Word mới"
          DocumentType.SHEET -> "Trang tính Excel mới"
          DocumentType.SLIDE -> "Bài Powerpoint mới"
          else -> "Tài liệu mới"
        }
      }
      val offlineDir = File(context.filesDir, "offline_docs").apply { mkdirs() }
      val ext = when (type) {
        DocumentType.DOC -> "docx"
        DocumentType.SHEET -> "xlsx"
        DocumentType.SLIDE -> "pptx"
        else -> "txt"
      }
      val safeBase = cleanTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "document" }
      val targetFile = File(offlineDir, "${System.currentTimeMillis()}_$safeBase.$ext")
      when (type) {
        DocumentType.DOC -> OfficeXmlCodec.writeDocx(
          targetFile,
          OfficeXmlCodec.defaultWordParagraphs(cleanTitle),
        )
        DocumentType.SHEET -> OfficeXmlCodec.writeXlsx(
          targetFile,
          OfficeXmlCodec.defaultSpreadsheet(),
        )
        DocumentType.SLIDE -> OfficeXmlCodec.writePptx(
          targetFile,
          OfficeXmlCodec.defaultPresentation(cleanTitle),
        )
        else -> targetFile.writeText(cleanTitle, Charsets.UTF_8)
      }

      val mime = when (type) {
        DocumentType.DOC -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        DocumentType.SHEET -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        DocumentType.SLIDE -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        else -> "text/plain"
      }
      val displayTitle = if (cleanTitle.endsWith(".$ext", ignoreCase = true)) {
        cleanTitle
      } else {
        "$cleanTitle.$ext"
      }

      val doc = OfficeDocument(
        id = "local_new_${UUID.randomUUID()}",
        title = displayTitle,
        type = type,
        source = DocumentSource.LOCAL,
        uriOrUrl = targetFile.absolutePath,
        mimeType = mime,
        sizeBytes = targetFile.length(),
        lastModifiedMillis = System.currentTimeMillis(),
        localOfflinePath = targetFile.absolutePath,
        isSample = false,
      )
      dao.upsertDocument(RecentDocumentEntity.fromModel(doc))
      doc
    }

  suspend fun saveWordDocument(doc: OfficeDocument, paragraphs: List<WordParagraph>): OfficeDocument =
    withContext(Dispatchers.IO) {
      val target = resolveWritableFile(doc, "docx")
      val lowerTarget = target.name.lowercase()
      if (lowerTarget.endsWith(".txt") || lowerTarget.endsWith(".text") ||
        lowerTarget.endsWith(".md") || lowerTarget.endsWith(".log")
      ) {
        target.writeText(paragraphs.joinToString("\n") { p ->
          when {
            p.tableData != null -> OfficeXmlCodec.tableToMarkdown(p.tableData)
            p.isHeading -> "# ${p.text}"
            else -> p.text
          }
        }, Charsets.UTF_8)
      } else {
        OfficeXmlCodec.writeDocx(target, paragraphs)
      }
      val updated = doc.copy(
        localOfflinePath = target.absolutePath,
        sizeBytes = target.length(),
        lastModifiedMillis = System.currentTimeMillis(),
        isSample = false,
      )
      dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
      updated
    }

  suspend fun saveSpreadsheetDocument(doc: OfficeDocument, model: SpreadsheetModel): OfficeDocument =
    withContext(Dispatchers.IO) {
      val target = resolveWritableFile(doc, "xlsx")
      if (target.name.endsWith(".csv", true)) {
        val csvText = model.rows
          .dropLastWhile { row -> row.all { it.isBlank() } }
          .joinToString("\n") { row ->
            row.joinToString(",") { cell ->
              if (cell.contains(",") || cell.contains("\"")) "\"${cell.replace("\"", "\"\"")}\"" else cell
            }
          }
        target.writeText(csvText, Charsets.UTF_8)
      } else {
        OfficeXmlCodec.writeXlsx(target, model)
      }
      val updated = doc.copy(
        localOfflinePath = target.absolutePath,
        sizeBytes = target.length(),
        lastModifiedMillis = System.currentTimeMillis(),
        isSample = false,
      )
      dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
      updated
    }

  suspend fun savePresentationDocument(doc: OfficeDocument, model: PresentationModel): OfficeDocument =
    withContext(Dispatchers.IO) {
      val target = resolveWritableFile(doc, "pptx")
      OfficeXmlCodec.writePptx(target, model)
      val updated = doc.copy(
        localOfflinePath = target.absolutePath,
        sizeBytes = target.length(),
        lastModifiedMillis = System.currentTimeMillis(),
        isSample = false,
      )
      dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
      updated
    }

  suspend fun exportWordToPdf(doc: OfficeDocument, paragraphs: List<WordParagraph>): OfficeDocument =
    withContext(Dispatchers.IO) {
      val offlineDir = File(context.filesDir, "offline_docs").apply { mkdirs() }
      val base = doc.title.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
      val pdfFile = File(offlineDir, "${System.currentTimeMillis()}_${base}.pdf")
      OfficeXmlCodec.exportWordToPdf(paragraphs, pdfFile)
      val exported = OfficeDocument(
        id = "local_pdf_${UUID.randomUUID()}",
        title = "${doc.title.substringBeforeLast('.')}.pdf",
        type = DocumentType.PDF,
        source = DocumentSource.LOCAL,
        uriOrUrl = pdfFile.absolutePath,
        mimeType = "application/pdf",
        sizeBytes = pdfFile.length(),
        lastModifiedMillis = System.currentTimeMillis(),
        localOfflinePath = pdfFile.absolutePath,
      )
      dao.upsertDocument(RecentDocumentEntity.fromModel(exported))
      exported
    }

  suspend fun exportSlidesToPdf(doc: OfficeDocument, model: PresentationModel): OfficeDocument =
    withContext(Dispatchers.IO) {
      val offlineDir = File(context.filesDir, "offline_docs").apply { mkdirs() }
      val base = doc.title.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
      val pdfFile = File(offlineDir, "${System.currentTimeMillis()}_${base}.pdf")
      OfficeXmlCodec.exportSlidesToPdf(model, pdfFile)
      val exported = OfficeDocument(
        id = "local_pdf_${UUID.randomUUID()}",
        title = "${doc.title.substringBeforeLast('.')}.pdf",
        type = DocumentType.PDF,
        source = DocumentSource.LOCAL,
        uriOrUrl = pdfFile.absolutePath,
        mimeType = "application/pdf",
        sizeBytes = pdfFile.length(),
        lastModifiedMillis = System.currentTimeMillis(),
        localOfflinePath = pdfFile.absolutePath,
      )
      dao.upsertDocument(RecentDocumentEntity.fromModel(exported))
      exported
    }

  private fun resolveWritableFile(doc: OfficeDocument, defaultExt: String): File {
    val existing = doc.localOfflinePath?.let { File(it) }
    if (existing != null && existing.exists() && !doc.isSample) {
      val lower = existing.name.lowercase()
      if (lower.endsWith(".$defaultExt") ||
        lower.endsWith(".txt") || lower.endsWith(".text") ||
        lower.endsWith(".md") || lower.endsWith(".log") ||
        lower.endsWith(".csv")
      ) {
        return existing
      }
    }
    val offlineDir = File(context.filesDir, "offline_docs").apply { mkdirs() }
    val base = doc.title.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "doc" }
    return File(offlineDir, "${System.currentTimeMillis()}_$base.$defaultExt")
  }

  suspend fun fetchGoogleDriveFiles(accessToken: String): Result<List<OfficeDocument>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val allDocs = mutableListOf<OfficeDocument>()
        val seenIds = HashSet<String>()
        var nextPageToken: String? = null
        var pageCount = 0
        val maxPages = 5

        do {
          val response = driveApi.listFiles(
            bearerToken = "Bearer $accessToken",
            pageToken = nextPageToken,
          )
          response.files
            .asSequence()
            .filter {
              it.mimeType != "application/vnd.google-apps.folder" &&
                it.mimeType != "application/vnd.google-apps.shortcut"
            }
            .map { dto -> dto.toOfficeDocument() }
            .filter { doc -> doc.type != DocumentType.OTHER }
            .forEach { doc ->
              if (seenIds.add(doc.id)) {
                val cachedLocal = dao.getDocumentById(doc.id)?.localOfflinePath
                  ?.takeIf { path -> File(path).exists() }
                allDocs.add(doc.copy(localOfflinePath = cachedLocal))
              }
            }
          nextPageToken = response.nextPageToken?.takeIf { it.isNotBlank() }
          pageCount++
        } while (nextPageToken != null && pageCount < maxPages)

        prefsDataStore.updateLastSyncMillis(System.currentTimeMillis())
        allDocs
      }
    }

  suspend fun createDriveDocument(
    accessToken: String,
    title: String,
    type: DocumentType,
  ): Result<OfficeDocument> = withContext(Dispatchers.IO) {
    runCatching {
      val mimeType = when (type) {
        DocumentType.DOC -> "application/vnd.google-apps.document"
        DocumentType.SHEET -> "application/vnd.google-apps.spreadsheet"
        DocumentType.SLIDE -> "application/vnd.google-apps.presentation"
        else -> "application/vnd.google-apps.document"
      }
      val dto = driveApi.createFile(
        bearerToken = "Bearer $accessToken",
        request = CreateDriveFileRequest(name = title.trim().ifEmpty { "Tài liệu Edu Office" }, mimeType = mimeType),
      )
      val doc = dto.toOfficeDocument()
      dao.upsertDocument(RecentDocumentEntity.fromModel(doc))
      prefsDataStore.updateLastSyncMillis(System.currentTimeMillis())
      doc
    }
  }

  suspend fun fetchSharedGoogleSheetToLocalXlsx(
    parsed: ParsedSharedLink,
    accessToken: String? = null,
    saveToRecent: Boolean = true,
  ): Result<OfficeDocument> = withContext(Dispatchers.IO) {
    runCatching {
      val fileId = parsed.driveFileId?.takeIf { it.isNotBlank() }
        ?: DriveExcelDownloader.extractFileId(parsed.url)
        ?: error("Không tìm thấy mã tệp Google Drive / Google Sheets trong đường dẫn.")

      // Primary path: dedicated metadata-first & public-link downloader into cacheDir/drive_excel/
      val downloadOutcome = DriveExcelDownloader.downloadExcelFromDriveOrLink(
        appCacheDir = context.cacheDir,
        fileId = fileId,
        sourceUrl = parsed.url,
        knownMimeType = if (SharedLinkParser.isGoogleSheetUrl(parsed.url)) {
          DriveExcelDownloader.MIME_GOOGLE_SHEET
        } else null,
        titleHint = parsed.title,
        accessToken = accessToken,
      )

      when (downloadOutcome) {
        is DriveExcelDownloadResult.Success -> {
          val id = "drive_$fileId"
          val existing = dao.getDocumentById(id)?.toModel()
          val finalTitle = downloadOutcome.fileName.takeIf { it.isNotBlank() }
            ?: existing?.title?.takeIf { it.isNotBlank() }
            ?: parsed.title
          val doc = OfficeDocument(
            id = id,
            title = finalTitle,
            type = DocumentType.SHEET,
            source = DocumentSource.SHARED_LINK,
            uriOrUrl = parsed.url,
            mimeType = downloadOutcome.mimeType,
            sizeBytes = downloadOutcome.cachedFile.length(),
            lastModifiedMillis = System.currentTimeMillis(),
            localOfflinePath = downloadOutcome.cachedFile.absolutePath,
            driveFileId = fileId,
            isSample = false,
          )
          if (saveToRecent) {
            dao.upsertDocument(RecentDocumentEntity.fromModel(doc))
          }
          return@runCatching doc
        }
        is DriveExcelDownloadResult.AuthOrAccessError -> {
          // If authenticated on a Google Sheet, try Sheets API v4 fallback before giving up
          if (!accessToken.isNullOrBlank() && SharedLinkParser.isGoogleSheetUrl(parsed.url)) {
            val cacheDir = DriveExcelDownloader.cacheDirFor(context.cacheDir)
            val safeId = fileId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48)
            val outFile = File(cacheDir, "drive_${safeId}.xlsx")
            val sheetsTitle = runCatching {
              val bearer = "Bearer $accessToken"
              val meta = sheetsApi.getSpreadsheetMetadata(bearerToken = bearer, spreadsheetId = fileId)
              val sheetTitles = meta.sheets.mapNotNull { it.properties?.title?.takeIf { t -> t.isNotBlank() } }
              if (sheetTitles.isNotEmpty()) {
                val ranges = sheetTitles.map { "'${it.replace("'", "''")}'" }
                val batch = sheetsApi.batchGetValues(
                  bearerToken = bearer,
                  spreadsheetId = fileId,
                  ranges = ranges,
                  valueRenderOption = "FORMULA",
                )
                val worksheets = sheetTitles.mapIndexed { idx, tabTitle ->
                  val rawRows = batch.valueRanges.getOrNull(idx)?.values.orEmpty()
                  val targetCols = (rawRows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
                  val targetRows = rawRows.size.coerceAtLeast(1)
                  val normalizedRows = List(targetRows) { r ->
                    val src = rawRows.getOrNull(r).orEmpty()
                    List(targetCols) { c -> src.getOrElse(c) { "" } }
                  }
                  WorksheetData(name = tabTitle, rows = normalizedRows)
                }
                val model = SpreadsheetModel(
                  sheets = worksheets,
                  activeSheetIndex = 0,
                  rows = worksheets.first().rows,
                )
                OfficeXmlCodec.writeXlsx(outFile, model)
                meta.properties?.title?.takeIf { it.isNotBlank() }?.let { t ->
                  if (t.endsWith(".xlsx", ignoreCase = true)) t else "$t.xlsx"
                }
              } else null
            }.getOrNull()

            if (outFile.exists() && outFile.length() > 0L) {
              val id = "drive_$fileId"
              val doc = OfficeDocument(
                id = id,
                title = sheetsTitle ?: parsed.title,
                type = DocumentType.SHEET,
                source = DocumentSource.SHARED_LINK,
                uriOrUrl = parsed.url,
                mimeType = DriveExcelDownloader.MIME_XLSX,
                sizeBytes = outFile.length(),
                lastModifiedMillis = System.currentTimeMillis(),
                localOfflinePath = outFile.absolutePath,
                driveFileId = fileId,
                isSample = false,
              )
              if (saveToRecent) {
                dao.upsertDocument(RecentDocumentEntity.fromModel(doc))
              }
              return@runCatching doc
            }
          }
          error(downloadOutcome.message)
        }
        is DriveExcelDownloadResult.Failure -> {
          error(downloadOutcome.message)
        }
      }
    }
  }

  /**
   * Re-downloads the latest version of a Google Drive / Google Sheets Excel document into cacheDir/drive_excel/.
   */
  suspend fun refreshDriveExcelDocument(
    doc: OfficeDocument,
    accessToken: String?,
  ): Result<OfficeDocument> = withContext(Dispatchers.IO) {
    runCatching {
      val fileId = doc.driveFileId?.takeIf { it.isNotBlank() }
        ?: DriveExcelDownloader.extractFileId(doc.uriOrUrl)
        ?: error("Tệp này không liên kết với Google Drive hoặc Google Sheets.")

      when (
        val outcome = DriveExcelDownloader.downloadExcelFromDriveOrLink(
          appCacheDir = context.cacheDir,
          fileId = fileId,
          sourceUrl = doc.uriOrUrl,
          knownMimeType = doc.mimeType,
          titleHint = doc.title,
          accessToken = accessToken,
        )
      ) {
        is DriveExcelDownloadResult.Success -> {
          val updated = doc.copy(
            title = outcome.fileName.ifBlank { doc.title },
            mimeType = outcome.mimeType,
            localOfflinePath = outcome.cachedFile.absolutePath,
            sizeBytes = outcome.cachedFile.length(),
            lastModifiedMillis = System.currentTimeMillis(),
            driveFileId = fileId,
          )
          dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
          updated
        }
        is DriveExcelDownloadResult.AuthOrAccessError -> error(outcome.message)
        is DriveExcelDownloadResult.Failure -> error(outcome.message)
      }
    }
  }

  /**
   * Downloads a Google Docs or Word (.docx) document from Google Drive or a shared link into cacheDir/drive_word/.
   * Uses metadata-first authenticated download or public export/download with PK/OLE2 magic verification.
   */
  suspend fun fetchSharedGoogleDocToLocalDocx(
    parsed: ParsedSharedLink,
    accessToken: String? = null,
    saveToRecent: Boolean = true,
  ): Result<OfficeDocument> = withContext(Dispatchers.IO) {
    runCatching {
      val fileId = parsed.driveFileId?.takeIf { it.isNotBlank() }
        ?: DriveWordDownloader.extractFileId(parsed.url)
        ?: error("Không tìm thấy mã tệp Google Docs / Google Drive trong đường dẫn.")

      when (
        val outcome = DriveWordDownloader.downloadWordFromDriveOrLink(
          appCacheDir = context.cacheDir,
          fileId = fileId,
          sourceUrl = parsed.url,
          knownMimeType = if (SharedLinkParser.isGoogleDocUrl(parsed.url)) {
            DriveWordDownloader.MIME_GOOGLE_DOC
          } else null,
          titleHint = parsed.title,
          accessToken = accessToken,
        )
      ) {
        is DriveWordDownloadResult.Success -> {
          val id = "drive_$fileId"
          val existing = dao.getDocumentById(id)?.toModel()
          val finalTitle = outcome.fileName.takeIf { it.isNotBlank() }
            ?: existing?.title?.takeIf { it.isNotBlank() }
            ?: parsed.title
          val doc = OfficeDocument(
            id = id,
            title = finalTitle,
            type = DocumentType.DOC,
            source = DocumentSource.SHARED_LINK,
            uriOrUrl = parsed.url,
            mimeType = outcome.mimeType,
            sizeBytes = outcome.cachedFile.length(),
            lastModifiedMillis = System.currentTimeMillis(),
            localOfflinePath = outcome.cachedFile.absolutePath,
            driveFileId = fileId,
            isSample = false,
          )
          if (saveToRecent) {
            dao.upsertDocument(RecentDocumentEntity.fromModel(doc))
          }
          doc
        }
        is DriveWordDownloadResult.AuthOrAccessError -> error(outcome.message)
        is DriveWordDownloadResult.Failure -> error(outcome.message)
      }
    }
  }

  /**
   * Re-downloads the latest version of a Google Docs / Word Drive document into cacheDir/drive_word/.
   */
  suspend fun refreshDriveWordDocument(
    doc: OfficeDocument,
    accessToken: String?,
  ): Result<OfficeDocument> = withContext(Dispatchers.IO) {
    runCatching {
      val fileId = doc.driveFileId?.takeIf { it.isNotBlank() }
        ?: DriveWordDownloader.extractFileId(doc.uriOrUrl)
        ?: error("Tệp này không liên kết với Google Docs hoặc Google Drive.")

      when (
        val outcome = DriveWordDownloader.downloadWordFromDriveOrLink(
          appCacheDir = context.cacheDir,
          fileId = fileId,
          sourceUrl = doc.uriOrUrl,
          knownMimeType = doc.mimeType,
          titleHint = doc.title,
          accessToken = accessToken,
        )
      ) {
        is DriveWordDownloadResult.Success -> {
          val updated = doc.copy(
            title = outcome.fileName.ifBlank { doc.title },
            mimeType = outcome.mimeType,
            localOfflinePath = outcome.cachedFile.absolutePath,
            sizeBytes = outcome.cachedFile.length(),
            lastModifiedMillis = System.currentTimeMillis(),
            driveFileId = fileId,
          )
          dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
          updated
        }
        is DriveWordDownloadResult.AuthOrAccessError -> error(outcome.message)
        is DriveWordDownloadResult.Failure -> error(outcome.message)
      }
    }
  }

  suspend fun syncSpreadsheetToGoogleSheet(
    accessToken: String,
    doc: OfficeDocument,
    model: SpreadsheetModel,
  ): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      val spreadsheetId = doc.driveFileId?.takeIf { it.isNotBlank() }
        ?: SharedLinkParser.parseSharedText(doc.uriOrUrl, doc.title)?.driveFileId
        ?: error("Trang tính này chưa được liên kết với Google Sheet.")
      val bearer = "Bearer $accessToken"
      val meta = sheetsApi.getSpreadsheetMetadata(
        bearerToken = bearer,
        spreadsheetId = spreadsheetId,
      )
      val remoteSheetNames = meta.sheets.mapNotNull { it.properties?.title?.takeIf { t -> t.isNotBlank() } }
      val valueRanges = model.sheets.mapIndexedNotNull { idx, sheet ->
        val targetName = when {
          sheet.name in remoteSheetNames -> sheet.name
          idx < remoteSheetNames.size -> remoteSheetNames[idx]
          else -> return@mapIndexedNotNull null
        }
        val maxCol = sheet.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        val maxRow = sheet.rows.size.coerceAtLeast(1)
        val endColLetter = FormulaEvaluator.colIndexToLetter(maxCol - 1)
        val escaped = targetName.replace("'", "''")
        ValueRangeDto(
          range = "'$escaped'!A1:${endColLetter}$maxRow",
          majorDimension = "ROWS",
          values = sheet.rows,
        )
      }
      if (valueRanges.isEmpty()) {
        error("Không tìm thấy trang tính phù hợp để đồng bộ.")
      }
      val resp = sheetsApi.batchUpdateValues(
        bearerToken = bearer,
        spreadsheetId = spreadsheetId,
        request = BatchUpdateValuesRequest(
          valueInputOption = "USER_ENTERED",
          data = valueRanges,
        ),
      )
      prefsDataStore.updateLastSyncMillis(System.currentTimeMillis())
      resp.totalUpdatedCells ?: 0
    }
  }

  private fun isZipMagic(bytes: ByteArray): Boolean =
    bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

  private fun extractFilenameFromDisposition(header: String?): String? {
    if (header.isNullOrBlank()) return null
    val utf8Match = Regex("filename\\*=(?:UTF-8|utf-8)''([^;\\s]+)").find(header)
    if (utf8Match != null) {
      return runCatching { URLDecoder.decode(utf8Match.groupValues[1], "UTF-8") }.getOrNull()
    }
    val plainMatch = Regex("filename=\"?([^\";]+)\"?").find(header)
    return plainMatch?.groupValues?.getOrNull(1)?.trim()
  }

  suspend fun downloadDriveFileForOffline(
    accessToken: String,
    doc: OfficeDocument,
  ): Result<OfficeDocument> = withContext(Dispatchers.IO) {
    runCatching {
      val fileId = doc.driveFileId ?: error("Tệp không có mã Google Drive hợp lệ.")
      // For Excel & Google Sheets files, use DriveExcelDownloader (metadata-first export/alt=media,
      // PK ZIP verification, and cacheDir/drive_excel/ storage) to avoid 403 fileNotDownloadable & HTML errors
      if (doc.type == DocumentType.SHEET) {
        when (
          val dl = DriveExcelDownloader.downloadExcelFromDriveOrLink(
            appCacheDir = context.cacheDir,
            fileId = fileId,
            sourceUrl = doc.uriOrUrl,
            knownMimeType = doc.mimeType,
            titleHint = doc.title,
            accessToken = accessToken,
          )
        ) {
          is DriveExcelDownloadResult.Success -> {
            val updated = doc.copy(
              title = dl.fileName.ifBlank { doc.title },
              mimeType = dl.mimeType,
              localOfflinePath = dl.cachedFile.absolutePath,
              sizeBytes = dl.cachedFile.length(),
              lastModifiedMillis = System.currentTimeMillis(),
            )
            dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
            return@runCatching updated
          }
          is DriveExcelDownloadResult.AuthOrAccessError -> error(dl.message)
          is DriveExcelDownloadResult.Failure -> error(dl.message)
        }
      }

      // For Google Docs & Word (.docx/.doc) files, use DriveWordDownloader (metadata-first export/alt=media,
      // PK/OLE2 magic verification, and cacheDir/drive_word/ storage) to avoid 403 fileNotDownloadable & HTML errors
      val lowerTitle = doc.title.lowercase(Locale.US)
      val isPlainTextDoc = lowerTitle.endsWith(".txt") || lowerTitle.endsWith(".md") ||
        lowerTitle.endsWith(".log") || lowerTitle.endsWith(".rtf")
      if (doc.type == DocumentType.DOC && !isPlainTextDoc) {
        when (
          val dl = DriveWordDownloader.downloadWordFromDriveOrLink(
            appCacheDir = context.cacheDir,
            fileId = fileId,
            sourceUrl = doc.uriOrUrl,
            knownMimeType = doc.mimeType,
            titleHint = doc.title,
            accessToken = accessToken,
          )
        ) {
          is DriveWordDownloadResult.Success -> {
            val updated = doc.copy(
              title = dl.fileName.ifBlank { doc.title },
              mimeType = dl.mimeType,
              localOfflinePath = dl.cachedFile.absolutePath,
              sizeBytes = dl.cachedFile.length(),
              lastModifiedMillis = System.currentTimeMillis(),
            )
            dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
            return@runCatching updated
          }
          is DriveWordDownloadResult.AuthOrAccessError -> error(dl.message)
          is DriveWordDownloadResult.Failure -> error(dl.message)
        }
      }

      val isGoogleWorkspaceDoc = doc.mimeType.startsWith("application/vnd.google-apps.")
      var (exportMime, exportExt) = when (doc.mimeType) {
        "application/vnd.google-apps.spreadsheet" ->
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx"
        "application/vnd.google-apps.presentation" ->
          "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx"
        "application/vnd.google-apps.document" ->
          "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx"
        else -> "application/pdf" to "pdf"
      }
      var response = if (isGoogleWorkspaceDoc) {
        driveApi.exportFile(
          bearerToken = "Bearer $accessToken",
          fileId = fileId,
          mimeType = exportMime,
        )
      } else {
        driveApi.downloadMedia(
          bearerToken = "Bearer $accessToken",
          fileId = fileId,
        )
      }
      // If Google Workspace native Office export fails (e.g., unsupported workspace type), fall back to PDF export
      var exportedAsPdfFallback = false
      if (!response.isSuccessful && isGoogleWorkspaceDoc && exportMime != "application/pdf") {
        exportMime = "application/pdf"
        exportExt = "pdf"
        exportedAsPdfFallback = true
        response = driveApi.exportFile(
          bearerToken = "Bearer $accessToken",
          fileId = fileId,
          mimeType = "application/pdf",
        )
      }
      if (!response.isSuccessful) {
        error("Không thể tải tệp về máy (mã ${response.code()}).")
      }
      val body = response.body() ?: error("Nội dung tải về trống.")
      val offlineDir = File(context.filesDir, "offline_docs").apply { mkdirs() }
      val safeBase = doc.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "document" }
      val targetExt = if (isGoogleWorkspaceDoc) {
        exportExt
      } else {
        inferExtensionFromMimeOrType(doc.mimeType, doc.title, doc.type)
      }
      val outFileName = if (targetExt != null && !safeBase.endsWith(".$targetExt", ignoreCase = true)) {
        "${fileId}_$safeBase.$targetExt"
      } else {
        "${fileId}_$safeBase"
      }
      val outFile = File(offlineDir, outFileName)
      body.byteStream().use { input ->
        FileOutputStream(outFile).use { output ->
          input.copyTo(output)
        }
      }
      val updated = doc.copy(
        type = if (exportedAsPdfFallback) DocumentType.PDF else doc.type,
        mimeType = if (isGoogleWorkspaceDoc) exportMime else doc.mimeType,
        localOfflinePath = outFile.absolutePath,
        sizeBytes = outFile.length(),
        lastModifiedMillis = System.currentTimeMillis(),
      )
      dao.upsertDocument(RecentDocumentEntity.fromModel(updated))
      updated
    }
  }

  private fun inferExtensionFromMimeOrType(
    mimeType: String,
    title: String,
    type: DocumentType,
  ): String? {
    val lowerTitle = title.lowercase()
    val knownExts = listOf(
      ".docx", ".doc", ".txt", ".text", ".md", ".markdown", ".rtf", ".log", ".odt",
      ".xlsx", ".xls", ".xlsm", ".csv", ".tsv", ".ods",
      ".pptx", ".ppt", ".pps", ".ppsx", ".odp", ".pdf",
    )
    if (knownExts.any { lowerTitle.endsWith(it) }) return null
    val mime = mimeType.lowercase()
    return when {
      mime.contains("wordprocessingml") -> "docx"
      mime == "application/msword" -> "doc"
      mime.contains("spreadsheetml") -> "xlsx"
      mime == "application/vnd.ms-excel" -> "xls"
      mime.contains("csv") -> "csv"
      mime.contains("presentationml") -> "pptx"
      mime == "application/vnd.ms-powerpoint" -> "ppt"
      mime == "application/pdf" -> "pdf"
      mime.startsWith("text/") -> "txt"
      type == DocumentType.DOC -> "docx"
      type == DocumentType.SHEET -> "xlsx"
      type == DocumentType.SLIDE -> "pptx"
      type == DocumentType.PDF -> "pdf"
      else -> null
    }
  }

  suspend fun fetchAndMergeGoogleUserInfo(
    accessToken: String,
    fallbackAccount: GoogleAccountInfo,
  ): GoogleAccountInfo = withContext(Dispatchers.IO) {
    val enriched = runCatching {
      val info = driveApi.getUserInfo(bearerToken = "Bearer $accessToken")
      val resolvedEmail = info.email?.takeIf { it.isNotBlank() }
        ?: fallbackAccount.email.takeIf { it.isNotBlank() }
        ?: "google-account@eduoffice.app"
      GoogleAccountInfo(
        email = resolvedEmail,
        displayName = info.name?.takeIf { it.isNotBlank() }
          ?: fallbackAccount.displayName.takeIf { it.isNotBlank() }
          ?: resolvedEmail,
        photoUrl = info.picture ?: fallbackAccount.photoUrl,
        hasDriveAccess = true,
      )
    }.getOrElse {
      val resolvedEmail = fallbackAccount.email.takeIf { it.isNotBlank() } ?: "google-account@eduoffice.app"
      fallbackAccount.copy(
        email = resolvedEmail,
        displayName = fallbackAccount.displayName.ifBlank { "Tài khoản Google" },
        hasDriveAccess = true,
      )
    }
    prefsDataStore.saveAccountInfo(enriched)
    enriched
  }

  suspend fun saveAccountInfo(info: GoogleAccountInfo?) {
    prefsDataStore.saveAccountInfo(info)
  }

  suspend fun renameDocument(
    doc: OfficeDocument,
    newTitle: String,
    accessToken: String?,
  ) {
    val cleanTitle = newTitle.trim()
    if (cleanTitle.isEmpty()) return
    if (doc.driveFileId != null && !accessToken.isNullOrBlank()) {
      runCatching {
        driveApi.renameFile(
          bearerToken = "Bearer $accessToken",
          fileId = doc.driveFileId,
          request = UpdateDriveFileRequest(name = cleanTitle),
        )
      }
    }
    dao.renameDocument(doc.id, cleanTitle)
  }

  suspend fun deleteDocument(doc: OfficeDocument) = withContext(Dispatchers.IO) {
    if (!doc.isSample && !doc.localOfflinePath.isNullOrBlank()) {
      runCatching { File(doc.localOfflinePath).delete() }
    }
    dao.deleteById(doc.id)
  }

  suspend fun clearOfflineCache() = withContext(Dispatchers.IO) {
    val offlineDir = File(context.filesDir, "offline_docs")
    if (offlineDir.exists()) {
      offlineDir.listFiles()?.forEach { it.delete() }
    }
    DriveExcelDownloader.cleanupStaleCache(context.cacheDir, maxAgeMillis = 0L)
    DriveWordDownloader.cleanupStaleCache(context.cacheDir, maxAgeMillis = 0L)
    DocxPcParser.cleanupStaleMediaCaches(context.cacheDir, maxAgeMillis = 0L)
    dao.clearAllOfflinePaths()
  }

  suspend fun setViewMode(mode: ViewMode) = prefsDataStore.setViewMode(mode)
  suspend fun setThemePreference(pref: ThemePreference) = prefsDataStore.setThemePreference(pref)
  suspend fun setAutoSaveSharedLinks(enabled: Boolean) = prefsDataStore.setAutoSaveSharedLinks(enabled)

  fun buildShareIntent(doc: OfficeDocument): Intent {
    val localPath = doc.localOfflinePath
    if (!localPath.isNullOrBlank()) {
      val file = File(localPath)
      if (file.exists()) {
        val contentUri = FileProvider.getUriForFile(
          context,
          "${context.packageName}.fileprovider",
          file,
        )
        return Intent(Intent.ACTION_SEND).apply {
          type = ExternalAppResolver.resolveMimeType(file.name, doc.mimeType)
          putExtra(Intent.EXTRA_STREAM, contentUri)
          putExtra(Intent.EXTRA_SUBJECT, doc.title)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      }
    }
    return Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, doc.title)
      putExtra(Intent.EXTRA_TEXT, "${doc.title}\n${doc.uriOrUrl}")
    }
  }

  private fun DriveFileDto.toOfficeDocument(): OfficeDocument {
    val docType = SharedLinkParser.detectDocumentTypeFromMimeOrName(mimeType, name)
    val webUrl = webViewLink ?: when (docType) {
      DocumentType.DOC -> "https://docs.google.com/document/d/$id/edit"
      DocumentType.SHEET -> "https://docs.google.com/spreadsheets/d/$id/edit"
      DocumentType.SLIDE -> "https://docs.google.com/presentation/d/$id/edit"
      else -> "https://drive.google.com/file/d/$id/view"
    }
    val parsedMillis = parseIsoTimestamp(modifiedTime) ?: System.currentTimeMillis()
    return OfficeDocument(
      id = "drive_$id",
      title = name,
      type = docType,
      source = DocumentSource.GOOGLE_DRIVE,
      uriOrUrl = webUrl,
      mimeType = mimeType,
      sizeBytes = size?.toLongOrNull() ?: 0L,
      lastModifiedMillis = parsedMillis,
      driveFileId = id,
      isSample = false,
    )
  }

  private fun parseIsoTimestamp(iso: String?): Long? {
    if (iso.isNullOrBlank()) return null
    val patterns = listOf(
      "yyyy-MM-dd'T'HH:mm:ss.SSSX",
      "yyyy-MM-dd'T'HH:mm:ssX",
    )
    for (pattern in patterns) {
      val parsed = runCatching {
        SimpleDateFormat(pattern, Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }.parse(iso)?.time
      }.getOrNull()
      if (parsed != null) return parsed
    }
    return null
  }

  private fun mimeTypeFor(type: DocumentType): String = when (type) {
    DocumentType.DOC -> "application/vnd.google-apps.document"
    DocumentType.SHEET -> "application/vnd.google-apps.spreadsheet"
    DocumentType.SLIDE -> "application/vnd.google-apps.presentation"
    DocumentType.PDF -> "application/pdf"
    DocumentType.OTHER -> "text/plain"
  }
}
