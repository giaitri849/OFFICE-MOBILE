package com.example.ui

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.auth.DriveAuthOutcome
import com.example.data.auth.GoogleAuthManager
import com.example.data.auth.SignInOutcome
import com.example.data.local.AppPreferences
import com.example.data.model.DocumentSource
import com.example.data.model.DocumentType
import com.example.data.model.GoogleAccountInfo
import com.example.data.model.OfficeDocument
import com.example.data.model.ParsedSharedLink
import com.example.data.model.ThemePreference
import com.example.data.model.ViewMode
import com.example.data.repository.AppUpdateInfo
import com.example.data.repository.AppUpdateRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.UpdateCheckResult
import com.example.data.util.PresentationModel
import com.example.data.util.SharedLinkParser
import com.example.data.util.SpreadsheetModel
import com.example.data.util.WordParagraph
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DriveSyncState {
  data object SignedOut : DriveSyncState
  data object NeedsDrivePermission : DriveSyncState
  data object Loading : DriveSyncState
  data class Loaded(val files: List<OfficeDocument>) : DriveSyncState
  data class Error(val message: String) : DriveSyncState
}

sealed interface NavigationEvent {
  data class OpenWebViewer(
    val url: String,
    val title: String,
    val docType: DocumentType,
    val driveFileId: String?,
  ) : NavigationEvent

  data class OpenLocalViewer(val docId: String) : NavigationEvent

  data class OpenWordEditor(val docId: String) : NavigationEvent

  data class OpenExcelEditor(val docId: String) : NavigationEvent

  data class OpenPowerPointEditor(val docId: String) : NavigationEvent

  data class OpenExternalUrlPrompt(val url: String) : NavigationEvent

  data class ResolveDeviceAppChoice(val document: OfficeDocument) : NavigationEvent

  data class InstallApk(val intent: Intent) : NavigationEvent
}

data class AppUpdateUiState(
  val currentVersionName: String = BuildConfig.VERSION_NAME,
  val currentVersionCode: Int = BuildConfig.VERSION_CODE,
  val isChecking: Boolean = false,
  val isDownloading: Boolean = false,
  val downloadProgress: Float = 0f,
  val availableUpdate: AppUpdateInfo? = null,
  val downloadedApkFile: File? = null,
  val statusMessage: String? = null,
  val showUpdateDialog: Boolean = false,
  val needsInstallPermission: Boolean = false,
)

data class EduOfficeUiState(
  val recentDocuments: List<OfficeDocument> = emptyList(),
  val sampleDocuments: List<OfficeDocument> = emptyList(),
  val deviceDocuments: List<OfficeDocument> = emptyList(),
  val preferences: AppPreferences = AppPreferences(),
  val driveState: DriveSyncState = DriveSyncState.SignedOut,
  val isAuthBusy: Boolean = false,
  val authErrorMessage: String? = null,
  val suggestAddGoogleAccount: Boolean = false,
  val downloadingDocId: String? = null,
  val updateState: AppUpdateUiState = AppUpdateUiState(),
)

class EduOfficeViewModel(
  private val repository: DocumentRepository,
  private val authManager: GoogleAuthManager,
  private val appUpdateRepository: AppUpdateRepository,
) : ViewModel() {

  private val driveState = MutableStateFlow<DriveSyncState>(DriveSyncState.SignedOut)
  private val isAuthBusy = MutableStateFlow(false)
  private val authErrorMessage = MutableStateFlow<String?>(null)
  private val suggestAddGoogleAccount = MutableStateFlow(false)
  private val downloadingDocId = MutableStateFlow<String?>(null)

  private val _pendingConsentIntent = MutableStateFlow<PendingIntent?>(null)
  val pendingConsentIntent: StateFlow<PendingIntent?> = _pendingConsentIntent

  private val _pendingLegacySignInIntent = MutableStateFlow<Intent?>(null)
  val pendingLegacySignInIntent: StateFlow<Intent?> = _pendingLegacySignInIntent

  private val _navigationEvents = MutableSharedFlow<NavigationEvent>(extraBufferCapacity = 4)
  val navigationEvents: SharedFlow<NavigationEvent> = _navigationEvents.asSharedFlow()

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

  private var pendingSignInAccount: GoogleAccountInfo? = null
  private var autoSignInAttempted = false
  private var userExplicitlySignedOut = false

  private val updateState = MutableStateFlow(AppUpdateUiState())
  private var autoUpdateChecked = false

  private val authUiStateFlow = combine(
    driveState,
    isAuthBusy,
    authErrorMessage,
    suggestAddGoogleAccount,
  ) { drive, busy, err, suggestAdd ->
    AuthUiTuple(drive, busy, err, suggestAdd)
  }

  private val systemUiStateFlow = combine(
    downloadingDocId,
    updateState,
  ) { downloadingId, update ->
    downloadingId to update
  }

  val uiState: StateFlow<EduOfficeUiState> = combine(
    repository.recentDocuments,
    repository.sampleDocuments,
    repository.deviceAndOfflineDocuments,
    repository.appPreferences,
    authUiStateFlow,
    systemUiStateFlow,
  ) { values ->
    @Suppress("UNCHECKED_CAST")
    val recents = values[0] as List<OfficeDocument>
    @Suppress("UNCHECKED_CAST")
    val samples = values[1] as List<OfficeDocument>
    @Suppress("UNCHECKED_CAST")
    val devices = values[2] as List<OfficeDocument>
    val prefs = values[3] as AppPreferences
    val authTuple = values[4] as AuthUiTuple
    @Suppress("UNCHECKED_CAST")
    val sysPair = values[5] as Pair<String?, AppUpdateUiState>
    val downloadingId = sysPair.first
    val update = sysPair.second

    val resolvedDriveState = if (prefs.accountInfo == null) {
      DriveSyncState.SignedOut
    } else if (authTuple.drive is DriveSyncState.SignedOut) {
      DriveSyncState.NeedsDrivePermission
    } else {
      authTuple.drive
    }

    EduOfficeUiState(
      recentDocuments = recents,
      sampleDocuments = samples,
      deviceDocuments = devices,
      preferences = prefs,
      driveState = resolvedDriveState,
      isAuthBusy = authTuple.busy,
      authErrorMessage = authTuple.error,
      suggestAddGoogleAccount = authTuple.suggestAddAccount,
      downloadingDocId = downloadingId,
      updateState = update,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = EduOfficeUiState(),
  )

  private data class AuthUiTuple(
    val drive: DriveSyncState,
    val busy: Boolean,
    val error: String?,
    val suggestAddAccount: Boolean,
  )

  init {
    viewModelScope.launch {
      repository.initializeSamples()
    }
  }

  fun toggleViewMode() {
    val next = if (uiState.value.preferences.viewMode == ViewMode.LIST) {
      ViewMode.GRID
    } else {
      ViewMode.LIST
    }
    viewModelScope.launch {
      repository.setViewMode(next)
    }
  }

  fun setViewMode(mode: ViewMode) {
    viewModelScope.launch { repository.setViewMode(mode) }
  }

  fun setThemePreference(pref: ThemePreference) {
    viewModelScope.launch { repository.setThemePreference(pref) }
  }

  fun setAutoSaveSharedLinks(enabled: Boolean) {
    viewModelScope.launch { repository.setAutoSaveSharedLinks(enabled) }
  }

  fun openDocument(doc: OfficeDocument, preferOffline: Boolean = false, activity: Activity? = null) {
    viewModelScope.launch {
      repository.recordDocumentOpened(doc)
      val savedId = if (doc.isSample) "recent_${doc.id}" else doc.id
      val resolvedDoc = doc.copy(id = savedId)

      val hasLocalFile = !doc.localOfflinePath.isNullOrBlank() && File(doc.localOfflinePath).exists()

      // Word, Excel & Powerpoint always open directly inside the built-in PC-grade viewer/editor when local file exists
      if (hasLocalFile && (
          resolvedDoc.type == DocumentType.DOC ||
            resolvedDoc.type == DocumentType.SHEET ||
            resolvedDoc.type == DocumentType.SLIDE
          )
      ) {
        emitEditorOrViewerEvent(resolvedDoc)
        return@launch
      }

      if (doc.source == DocumentSource.GOOGLE_DRIVE) {
        if (hasLocalFile) {
          emitEditorOrViewerEvent(resolvedDoc)
          return@launch
        }
        val token = authManager.getCachedAccessToken()
          ?: activity?.let { authManager.trySilentDriveToken(it) }
        if (!token.isNullOrBlank() && !doc.driveFileId.isNullOrBlank()) {
          downloadingDocId.value = doc.id
          _snackbarMessages.emit("Đang mở \"${doc.title}\" từ Google Drive...")
          val downloadResult = repository.downloadDriveFileForOffline(token, doc)
          val finalResult = if (downloadResult.isFailure && doc.type == DocumentType.SHEET) {
            val parsed = SharedLinkParser.parseSharedText(doc.uriOrUrl, doc.title)
              ?: ParsedSharedLink(
                url = doc.uriOrUrl,
                title = doc.title,
                type = DocumentType.SHEET,
                driveFileId = doc.driveFileId,
                isTrustedGoogleHost = true,
              )
            repository.fetchSharedGoogleSheetToLocalXlsx(
              parsed = parsed,
              accessToken = token,
              saveToRecent = true,
            )
          } else if (downloadResult.isFailure && doc.type == DocumentType.DOC) {
            val parsed = SharedLinkParser.parseSharedText(doc.uriOrUrl, doc.title)
              ?: ParsedSharedLink(
                url = doc.uriOrUrl,
                title = doc.title,
                type = DocumentType.DOC,
                driveFileId = doc.driveFileId,
                isTrustedGoogleHost = true,
              )
            repository.fetchSharedGoogleDocToLocalDocx(
              parsed = parsed,
              accessToken = token,
              saveToRecent = true,
            )
          } else {
            downloadResult
          }
          downloadingDocId.value = null
          finalResult.onSuccess { downloaded ->
            emitEditorOrViewerEvent(downloaded)
            return@launch
          }.onFailure { err ->
            val msg = err.localizedMessage.orEmpty()
            if (msg.contains("401")) {
              authManager.clearCachedAccessToken()
              if (activity != null) {
                authorizeDriveAndRefresh(activity)
                return@launch
              }
            }
            _snackbarMessages.emit("Đang mở qua trình xem web do tệp hạn chế tải xuống trực tiếp.")
          }
        } else if (activity != null) {
          _snackbarMessages.emit("Vui lòng cấp quyền Google Drive để đọc tệp trực tiếp.")
          authorizeDriveAndRefresh(activity)
          return@launch
        }
        if (SharedLinkParser.isTrustedWebViewUrl(doc.uriOrUrl)) {
          _navigationEvents.emit(
            NavigationEvent.OpenWebViewer(
              url = doc.uriOrUrl,
              title = doc.title,
              docType = doc.type,
              driveFileId = doc.driveFileId,
            )
          )
        } else {
          _navigationEvents.emit(NavigationEvent.OpenExternalUrlPrompt(doc.uriOrUrl))
        }
        return@launch
      }

      if ((preferOffline || doc.source == DocumentSource.LOCAL || doc.source == DocumentSource.SAMPLE) &&
        !doc.localOfflinePath.isNullOrBlank()
      ) {
        if (resolvedDoc.type == DocumentType.PDF) {
          _navigationEvents.emit(NavigationEvent.ResolveDeviceAppChoice(resolvedDoc))
        } else {
          emitEditorOrViewerEvent(resolvedDoc)
        }
      } else if (doc.source == DocumentSource.SHARED_LINK) {
        // For Google Sheets links without a local file yet, try downloading real .xlsx for PC Excel
        if (doc.type == DocumentType.SHEET && (SharedLinkParser.isGoogleSheetUrl(doc.uriOrUrl) || SharedLinkParser.isGoogleDriveFileUrl(doc.uriOrUrl))) {
          val parsed = SharedLinkParser.parseSharedText(doc.uriOrUrl, doc.title)
          if (parsed != null) {
            openSharedGoogleLink(parsed.copy(type = DocumentType.SHEET))
            return@launch
          }
        }
        // For Google Docs / Word Drive links without a local file yet, download real .docx for Word PC viewer
        if (doc.type == DocumentType.DOC && (SharedLinkParser.isGoogleDocUrl(doc.uriOrUrl) || SharedLinkParser.isGoogleDriveFileUrl(doc.uriOrUrl))) {
          val parsed = SharedLinkParser.parseSharedText(doc.uriOrUrl, doc.title)
          if (parsed != null) {
            openSharedGoogleLink(parsed.copy(type = DocumentType.DOC))
            return@launch
          }
        }
        if (SharedLinkParser.isTrustedWebViewUrl(doc.uriOrUrl)) {
          _navigationEvents.emit(
            NavigationEvent.OpenWebViewer(
              url = doc.uriOrUrl,
              title = doc.title,
              docType = doc.type,
              driveFileId = doc.driveFileId,
            )
          )
        } else {
          _navigationEvents.emit(NavigationEvent.OpenExternalUrlPrompt(doc.uriOrUrl))
        }
      } else if (resolvedDoc.type == DocumentType.PDF) {
        _navigationEvents.emit(NavigationEvent.ResolveDeviceAppChoice(resolvedDoc))
      } else {
        emitEditorOrViewerEvent(resolvedDoc)
      }
    }
  }

  fun openInBuiltInHandler(doc: OfficeDocument) {
    viewModelScope.launch {
      emitEditorOrViewerEvent(doc)
    }
  }

  private suspend fun emitEditorOrViewerEvent(doc: OfficeDocument) {
    val lower = (doc.title + " " + doc.localOfflinePath.orEmpty()).lowercase()
    val event = when {
      lower.endsWith(".pdf") || doc.type == DocumentType.PDF -> NavigationEvent.OpenLocalViewer(doc.id)
      doc.type == DocumentType.SHEET ||
        lower.endsWith(".xls") || lower.endsWith(".xlsx") || lower.endsWith(".xlsm") ||
        lower.endsWith(".csv") || lower.endsWith(".tsv") || lower.endsWith(".ods") ->
        NavigationEvent.OpenExcelEditor(doc.id)
      doc.type == DocumentType.SLIDE ||
        lower.endsWith(".ppt") || lower.endsWith(".pptx") || lower.endsWith(".pps") ||
        lower.endsWith(".ppsx") || lower.endsWith(".eduppt") || lower.endsWith(".odp") ->
        NavigationEvent.OpenPowerPointEditor(doc.id)
      doc.type == DocumentType.DOC ||
        lower.endsWith(".doc") || lower.endsWith(".docx") ||
        lower.endsWith(".txt") || lower.endsWith(".text") ||
        lower.endsWith(".md") || lower.endsWith(".markdown") ||
        lower.endsWith(".rtf") || lower.endsWith(".log") || lower.endsWith(".odt") ->
        NavigationEvent.OpenWordEditor(doc.id)
      else -> NavigationEvent.OpenLocalViewer(doc.id)
    }
    _navigationEvents.emit(event)
  }

  fun importLocalDocument(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        repository.importLocalUri(uri)
      }.onSuccess { doc ->
        _snackbarMessages.emit("Đã mở tệp \"${doc.title}\"")
        if (doc.type == DocumentType.DOC || doc.type == DocumentType.SHEET || doc.type == DocumentType.SLIDE) {
          emitEditorOrViewerEvent(doc)
        } else if (doc.type == DocumentType.PDF) {
          _navigationEvents.emit(NavigationEvent.ResolveDeviceAppChoice(doc))
        } else {
          emitEditorOrViewerEvent(doc)
        }
      }.onFailure { e ->
        _snackbarMessages.emit("Không thể đọc tệp từ bộ nhớ máy: ${e.localizedMessage ?: "Lỗi"}")
      }
    }
  }

  fun createDocument(title: String, type: DocumentType, onGoogleDrive: Boolean, activity: Activity?) {
    viewModelScope.launch {
      if (onGoogleDrive) {
        val token = authManager.getCachedAccessToken()
        if (token.isNullOrBlank()) {
          if (activity != null) {
            authorizeDriveAndRefresh(activity)
          } else {
            _snackbarMessages.emit("Vui lòng đăng nhập Google và cấp quyền Drive trước.")
          }
          return@launch
        }
        driveState.value = DriveSyncState.Loading
        repository.createDriveDocument(token, title, type)
          .onSuccess { created ->
            _snackbarMessages.emit("Đã tạo \"${created.title}\" trên Google Drive")
            refreshDriveFiles(token)
            if (created.type == DocumentType.SHEET && SharedLinkParser.isGoogleSheetUrl(created.uriOrUrl)) {
              val parsed = SharedLinkParser.parseSharedText(created.uriOrUrl, created.title)
              if (parsed != null) {
                openSharedGoogleLink(parsed)
                return@onSuccess
              }
            }
            _navigationEvents.emit(
              NavigationEvent.OpenWebViewer(
                url = created.uriOrUrl,
                title = created.title,
                docType = created.type,
                driveFileId = created.driveFileId,
              )
            )
          }
          .onFailure { e ->
            driveState.value = DriveSyncState.Error(e.localizedMessage ?: "Không thể tạo tệp trên Drive")
            _snackbarMessages.emit("Tạo tệp Drive thất bại: ${e.localizedMessage ?: "Lỗi mạng"}")
          }
      } else {
        runCatching {
          repository.createLocalDocument(title, type)
        }.onSuccess { doc ->
          _snackbarMessages.emit("Đã tạo \"${doc.title}\"")
          emitEditorOrViewerEvent(doc)
        }.onFailure { e ->
          _snackbarMessages.emit("Không thể tạo tệp mới: ${e.localizedMessage ?: "Lỗi"}")
        }
      }
    }
  }

  fun saveWordDocument(doc: OfficeDocument, paragraphs: List<WordParagraph>) {
    viewModelScope.launch {
      runCatching { repository.saveWordDocument(doc, paragraphs) }
        .onSuccess { _snackbarMessages.emit("Đã lưu tệp Word \"${it.title}\"") }
        .onFailure { _snackbarMessages.emit("Lỗi khi lưu tệp: ${it.localizedMessage ?: "Lỗi"}") }
    }
  }

  fun saveSpreadsheetDocument(doc: OfficeDocument, model: SpreadsheetModel) {
    viewModelScope.launch {
      runCatching { repository.saveSpreadsheetDocument(doc, model) }
        .onSuccess { saved ->
          val token = authManager.getCachedAccessToken()
          val hasLinkedSheet = !saved.driveFileId.isNullOrBlank() || SharedLinkParser.isGoogleSheetUrl(saved.uriOrUrl)
          if (hasLinkedSheet && !token.isNullOrBlank()) {
            repository.syncSpreadsheetToGoogleSheet(token, saved, model)
              .onSuccess { updatedCells ->
                _snackbarMessages.emit("Đã lưu & đồng bộ $updatedCells ô lên Google Sheet \"${saved.title}\"")
              }
              .onFailure {
                _snackbarMessages.emit("Đã lưu trang tính Excel cục bộ \"${saved.title}\"")
              }
          } else {
            _snackbarMessages.emit("Đã lưu trang tính Excel \"${saved.title}\"")
          }
        }
        .onFailure { _snackbarMessages.emit("Lỗi khi lưu tệp: ${it.localizedMessage ?: "Lỗi"}") }
    }
  }

  fun syncSpreadsheetToGoogleSheet(
    doc: OfficeDocument,
    model: SpreadsheetModel,
    activity: Activity,
  ) {
    viewModelScope.launch {
      val saved = runCatching { repository.saveSpreadsheetDocument(doc, model) }.getOrElse {
        _snackbarMessages.emit("Lỗi khi lưu tệp cục bộ: ${it.localizedMessage ?: "Lỗi"}")
        return@launch
      }
      val token = authManager.getCachedAccessToken()
        ?: authManager.trySilentDriveToken(activity)
      if (token.isNullOrBlank()) {
        _snackbarMessages.emit("Vui lòng kết nối quyền Google Drive & Sheets để đồng bộ lên Google Sheet.")
        authorizeDriveAndRefresh(activity)
        return@launch
      }
      _snackbarMessages.emit("Đang đồng bộ lên Google Sheet...")
      repository.syncSpreadsheetToGoogleSheet(token, saved, model)
        .onSuccess { updatedCells ->
          _snackbarMessages.emit("Đã đồng bộ thành công $updatedCells ô lên Google Sheet!")
        }
        .onFailure { err ->
          val msg = err.localizedMessage ?: "Lỗi không xác định"
          if (msg.contains("401")) {
            authManager.clearCachedAccessToken()
            authorizeDriveAndRefresh(activity)
          } else {
            _snackbarMessages.emit("Đồng bộ Google Sheet thất bại: $msg")
          }
        }
    }
  }

  fun savePresentationDocument(doc: OfficeDocument, model: PresentationModel) {
    viewModelScope.launch {
      runCatching { repository.savePresentationDocument(doc, model) }
        .onSuccess { _snackbarMessages.emit("Đã lưu bài Powerpoint \"${it.title}\"") }
        .onFailure { _snackbarMessages.emit("Lỗi khi lưu tệp: ${it.localizedMessage ?: "Lỗi"}") }
    }
  }

  fun exportWordToPdf(doc: OfficeDocument, paragraphs: List<WordParagraph>) {
    viewModelScope.launch {
      runCatching { repository.exportWordToPdf(doc, paragraphs) }
        .onSuccess { pdfDoc ->
          _snackbarMessages.emit("Đã xuất PDF: ${pdfDoc.title}")
          _navigationEvents.emit(NavigationEvent.OpenLocalViewer(pdfDoc.id))
        }
        .onFailure { _snackbarMessages.emit("Xuất PDF thất bại: ${it.localizedMessage ?: "Lỗi"}") }
    }
  }

  fun exportSlidesToPdf(doc: OfficeDocument, model: PresentationModel) {
    viewModelScope.launch {
      runCatching { repository.exportSlidesToPdf(doc, model) }
        .onSuccess { pdfDoc ->
          _snackbarMessages.emit("Đã xuất PDF: ${pdfDoc.title}")
          _navigationEvents.emit(NavigationEvent.OpenLocalViewer(pdfDoc.id))
        }
        .onFailure { _snackbarMessages.emit("Xuất PDF thất bại: ${it.localizedMessage ?: "Lỗi"}") }
    }
  }

  fun renameDocument(doc: OfficeDocument, newTitle: String) {
    viewModelScope.launch {
      repository.renameDocument(doc, newTitle, authManager.getCachedAccessToken())
      _snackbarMessages.emit("Đã đổi tên thành \"$newTitle\"")
      val token = authManager.getCachedAccessToken()
      if (doc.source == DocumentSource.GOOGLE_DRIVE && !token.isNullOrBlank()) {
        refreshDriveFiles(token)
      }
    }
  }

  fun deleteDocument(doc: OfficeDocument) {
    viewModelScope.launch {
      repository.deleteDocument(doc)
      _snackbarMessages.emit("Đã xóa \"${doc.title}\" khỏi danh sách")
    }
  }

  fun downloadForOffline(doc: OfficeDocument, activity: Activity) {
    viewModelScope.launch {
      val token = authManager.getCachedAccessToken()
      if (token.isNullOrBlank()) {
        _snackbarMessages.emit("Vui lòng kết nối Google Drive để tải tệp về máy.")
        authorizeDriveAndRefresh(activity)
        return@launch
      }
      downloadingDocId.value = doc.id
      repository.downloadDriveFileForOffline(token, doc)
        .onSuccess { updated ->
          _snackbarMessages.emit("Đã lưu \"${updated.title}\" để xem offline")
        }
        .onFailure { e ->
          _snackbarMessages.emit("Tải xuống thất bại: ${e.localizedMessage ?: "Vui lòng thử lại"}")
        }
      downloadingDocId.value = null
    }
  }

  fun clearOfflineCache() {
    viewModelScope.launch {
      repository.clearOfflineCache()
      _snackbarMessages.emit("Đã dọn bộ nhớ tệp offline")
    }
  }

  fun buildShareIntent(doc: OfficeDocument): Intent = repository.buildShareIntent(doc)

  fun openSharedGoogleSheetUrl(rawUrl: String) {
    val parsed = SharedLinkParser.parseSharedText(rawUrl, null)
    viewModelScope.launch {
      if (parsed == null || parsed.driveFileId.isNullOrBlank()) {
        _snackbarMessages.emit("Đường dẫn không hợp lệ. Hãy dán link docs.google.com/spreadsheets/d/... hoặc drive.google.com/file/d/...")
        return@launch
      }
      // Treat pasted Google Drive file links in the Excel dialog as Excel/Sheet targets
      val sheetParsed = if (SharedLinkParser.isGoogleDriveFileUrl(parsed.url) || SharedLinkParser.isGoogleSheetUrl(parsed.url)) {
        parsed.copy(type = DocumentType.SHEET)
      } else {
        parsed
      }
      openSharedGoogleLink(sheetParsed)
    }
  }

  suspend fun refreshDriveExcelDocument(doc: OfficeDocument): Result<OfficeDocument> {
    val token = authManager.getCachedAccessToken()
    val result = repository.refreshDriveExcelDocument(doc, token)
    result.onSuccess { updated ->
      _snackbarMessages.emit("Đã cập nhật bản mới nhất của \"${updated.title}\" từ Google Drive")
    }.onFailure { err ->
      val msg = err.localizedMessage ?: "Không thể làm mới từ Google Drive."
      if (msg.contains("hết hạn", ignoreCase = true) || msg.contains("401")) {
        authManager.clearCachedAccessToken()
      }
      _snackbarMessages.emit(msg)
    }
    return result
  }

  fun openSharedGoogleDocUrl(rawUrl: String) {
    val parsed = SharedLinkParser.parseSharedText(rawUrl, null)
    viewModelScope.launch {
      if (parsed == null || parsed.driveFileId.isNullOrBlank()) {
        _snackbarMessages.emit("Đường dẫn không hợp lệ. Hãy dán link docs.google.com/document/d/... hoặc drive.google.com/file/d/...")
        return@launch
      }
      val wordParsed = if (SharedLinkParser.isGoogleDriveFileUrl(parsed.url) || SharedLinkParser.isGoogleDocUrl(parsed.url)) {
        parsed.copy(type = DocumentType.DOC)
      } else {
        parsed
      }
      openSharedGoogleLink(wordParsed)
    }
  }

  suspend fun refreshDriveWordDocument(doc: OfficeDocument): Result<OfficeDocument> {
    val token = authManager.getCachedAccessToken()
    val result = repository.refreshDriveWordDocument(doc, token)
    result.onSuccess { updated ->
      _snackbarMessages.emit("Đã cập nhật bản mới nhất của \"${updated.title}\" từ Google Drive")
    }.onFailure { err ->
      val msg = err.localizedMessage ?: "Không thể làm mới từ Google Drive."
      if (msg.contains("hết hạn", ignoreCase = true) || msg.contains("401")) {
        authManager.clearCachedAccessToken()
      }
      _snackbarMessages.emit(msg)
    }
    return result
  }

  fun handleIncomingIntent(intent: Intent?) {
    if (intent == null) return

    if (intent.action == Intent.ACTION_VIEW) {
      val dataUri = intent.data ?: return
      val scheme = dataUri.scheme?.lowercase()
      if (scheme == "https" || scheme == "http") {
        val rawUrl = dataUri.toString()
        val parsed = SharedLinkParser.parseSharedText(rawUrl, null)
        viewModelScope.launch {
          if (parsed != null) {
            openSharedGoogleLink(parsed)
          } else {
            _navigationEvents.emit(NavigationEvent.OpenExternalUrlPrompt(rawUrl))
          }
        }
        return
      }
      viewModelScope.launch {
        runCatching {
          repository.importLocalUri(dataUri)
        }.onSuccess { doc ->
          _snackbarMessages.emit("Đang mở \"${doc.title}\" trong Edu Office")
          emitEditorOrViewerEvent(doc)
        }.onFailure { e ->
          _snackbarMessages.emit("Không thể mở tệp từ thiết bị: ${e.localizedMessage ?: "Lỗi"}")
        }
      }
      return
    }

    if (intent.action != Intent.ACTION_SEND) return
    if (intent.type != "text/plain") return

    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
    val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
    val parsed = SharedLinkParser.parseSharedText(sharedText, sharedSubject)

    viewModelScope.launch {
      if (parsed == null) {
        _snackbarMessages.emit("Không tìm thấy đường dẫn tài liệu hợp lệ trong nội dung chia sẻ.")
        return@launch
      }
      openSharedGoogleLink(parsed)
    }
  }

  private suspend fun openSharedGoogleLink(parsed: ParsedSharedLink) {
    val autoSave = uiState.value.preferences.autoSaveSharedLinks
    val isExcelOrSheetLink = parsed.type == DocumentType.SHEET && (
      SharedLinkParser.isGoogleSheetUrl(parsed.url) ||
        SharedLinkParser.isGoogleDriveFileUrl(parsed.url)
      )
    if (isExcelOrSheetLink) {
      _snackbarMessages.emit("Đang tải bảng tính từ Google Drive về trình Excel PC...")
      val token = authManager.getCachedAccessToken()
      val downloaded = repository.fetchSharedGoogleSheetToLocalXlsx(
        parsed = parsed,
        accessToken = token,
        saveToRecent = autoSave,
      )
      downloaded.onSuccess { localSheetDoc ->
        _snackbarMessages.emit("Đã mở \"${localSheetDoc.title}\" trong Excel PC")
        _navigationEvents.emit(NavigationEvent.OpenExcelEditor(localSheetDoc.id))
        return
      }.onFailure { err ->
        val friendlyMsg = err.localizedMessage?.takeIf { it.isNotBlank() }
          ?: "Tệp yêu cầu đăng nhập Google hoặc bật chia sẻ công khai — đang mở qua trình xem web."
        _snackbarMessages.emit(friendlyMsg)
        val fallbackDoc = repository.recordSharedLinkOpened(parsed, saveToRecent = autoSave)
        _navigationEvents.emit(
          NavigationEvent.OpenWebViewer(
            url = fallbackDoc.uriOrUrl,
            title = fallbackDoc.title,
            docType = fallbackDoc.type,
            driveFileId = fallbackDoc.driveFileId,
          )
        )
        return
      }
    }

    val isWordOrDocLink = parsed.type == DocumentType.DOC && (
      SharedLinkParser.isGoogleDocUrl(parsed.url) ||
        SharedLinkParser.isGoogleDriveFileUrl(parsed.url)
      )
    if (isWordOrDocLink) {
      _snackbarMessages.emit("Đang tải văn bản Word từ Google Drive về trình Word PC...")
      val token = authManager.getCachedAccessToken()
      val downloaded = repository.fetchSharedGoogleDocToLocalDocx(
        parsed = parsed,
        accessToken = token,
        saveToRecent = autoSave,
      )
      downloaded.onSuccess { localWordDoc ->
        _snackbarMessages.emit("Đã mở \"${localWordDoc.title}\" trong Word PC")
        _navigationEvents.emit(NavigationEvent.OpenWordEditor(localWordDoc.id))
        return
      }.onFailure { err ->
        val friendlyMsg = err.localizedMessage?.takeIf { it.isNotBlank() }
          ?: "Tệp yêu cầu đăng nhập Google hoặc bật chia sẻ công khai — đang mở qua trình xem web."
        _snackbarMessages.emit(friendlyMsg)
        val fallbackDoc = repository.recordSharedLinkOpened(parsed, saveToRecent = autoSave)
        _navigationEvents.emit(
          NavigationEvent.OpenWebViewer(
            url = fallbackDoc.uriOrUrl,
            title = fallbackDoc.title,
            docType = fallbackDoc.type,
            driveFileId = fallbackDoc.driveFileId,
          )
        )
        return
      }
    }

    val doc = repository.recordSharedLinkOpened(parsed, saveToRecent = autoSave)
    if (parsed.isTrustedGoogleHost) {
      _snackbarMessages.emit("Đã nhận diện ${parsed.type.labelVi} từ liên kết chia sẻ")
      _navigationEvents.emit(
        NavigationEvent.OpenWebViewer(
          url = doc.uriOrUrl,
          title = doc.title,
          docType = doc.type,
          driveFileId = doc.driveFileId,
        )
      )
    } else {
      _navigationEvents.emit(NavigationEvent.OpenExternalUrlPrompt(doc.uriOrUrl))
    }
  }

  fun clearAuthError() {
    authErrorMessage.value = null
    suggestAddGoogleAccount.value = false
  }

  fun attemptAutoSignIn(activity: Activity) {
    if (autoSignInAttempted || userExplicitlySignedOut) return
    autoSignInAttempted = true
    viewModelScope.launch {
      if (repository.appPreferences.first().accountInfo != null) {
        return@launch
      }
      when (val outcome = authManager.trySilentAutoSignIn(activity)) {
        is SignInOutcome.Success -> {
          pendingSignInAccount = outcome.account
          repository.saveAccountInfo(outcome.account)
          when (val driveOutcome = authManager.authorizeDriveScopes(activity)) {
            is DriveAuthOutcome.Authorized -> {
              val enriched = repository.fetchAndMergeGoogleUserInfo(driveOutcome.accessToken, outcome.account)
              pendingSignInAccount = enriched
              refreshDriveFiles(driveOutcome.accessToken)
            }
            is DriveAuthOutcome.NeedsResolution, is DriveAuthOutcome.Error -> {
              driveState.value = DriveSyncState.NeedsDrivePermission
            }
          }
          _snackbarMessages.emit("Đã tự động đăng nhập ${outcome.account.displayName}")
        }
        else -> Unit
      }
    }
  }

  fun signInWithGoogle(activity: Activity) {
    runSignInFlow(activity, useDirectFallback = false)
  }

  fun signInWithGoogleFallback(activity: Activity) {
    runSignInFlow(activity, useDirectFallback = true)
  }

  private fun runSignInFlow(activity: Activity, useDirectFallback: Boolean) {
    viewModelScope.launch {
      userExplicitlySignedOut = false
      isAuthBusy.value = true
      authErrorMessage.value = null
      suggestAddGoogleAccount.value = false
      val outcome = if (useDirectFallback) {
        authManager.signInWithGoogleFallback(activity)
      } else {
        authManager.signInWithGoogle(activity)
      }
      when (outcome) {
        is SignInOutcome.Success -> {
          authErrorMessage.value = null
          suggestAddGoogleAccount.value = false
          pendingSignInAccount = outcome.account
          repository.saveAccountInfo(outcome.account)
          val silentDriveToken = authManager.trySilentDriveToken(activity)
          if (!silentDriveToken.isNullOrBlank()) {
            val enriched = repository.fetchAndMergeGoogleUserInfo(silentDriveToken, outcome.account)
            pendingSignInAccount = enriched
            refreshDriveFiles(silentDriveToken)
            _snackbarMessages.emit("Đã đăng nhập ${enriched.displayName} và kết nối Google Drive")
          } else {
            driveState.value = DriveSyncState.NeedsDrivePermission
            _snackbarMessages.emit("Đã đăng nhập Gmail: ${outcome.account.email.ifBlank { outcome.account.displayName }}")
          }
        }
        is SignInOutcome.AuthorizedWithToken -> {
          val fallback = GoogleAccountInfo(
            email = "",
            displayName = "Tài khoản Google",
            photoUrl = null,
            hasDriveAccess = true,
          )
          val enriched = repository.fetchAndMergeGoogleUserInfo(outcome.accessToken, fallback)
          pendingSignInAccount = enriched
          refreshDriveFiles(outcome.accessToken)
          _snackbarMessages.emit("Đã đăng nhập ${enriched.displayName}")
        }
        is SignInOutcome.NeedsAuthorizationConsent -> {
          _pendingConsentIntent.value = outcome.pendingIntent
        }
        is SignInOutcome.LaunchLegacySignIn -> {
          _pendingLegacySignInIntent.value = outcome.intent
        }
        SignInOutcome.Cancelled -> {
          authErrorMessage.value =
            "Chưa hoàn tất đăng nhập Google. Bạn có thể chọn tài khoản Google khi hộp thoại hiện lên, thử phương thức đăng nhập dự phòng bên dưới hoặc kiểm tra tài khoản Google trên máy."
          suggestAddGoogleAccount.value = true
          _snackbarMessages.emit("Chưa hoàn tất đăng nhập Google.")
        }
        is SignInOutcome.Error -> {
          authErrorMessage.value = outcome.message
          suggestAddGoogleAccount.value = outcome.suggestAddGoogleAccount
          _snackbarMessages.emit(outcome.message)
        }
      }
      isAuthBusy.value = false
    }
  }

  fun onLegacySignInResult(activity: Activity, resultCode: Int, data: Intent?) {
    _pendingLegacySignInIntent.value = null
    viewModelScope.launch {
      isAuthBusy.value = true
      when (val outcome = authManager.parseLegacySignInResult(resultCode, data)) {
        is SignInOutcome.Success -> {
          authErrorMessage.value = null
          suggestAddGoogleAccount.value = false
          pendingSignInAccount = outcome.account
          repository.saveAccountInfo(outcome.account)
          val silentDriveToken = authManager.trySilentDriveToken(activity)
          if (!silentDriveToken.isNullOrBlank()) {
            val enriched = repository.fetchAndMergeGoogleUserInfo(silentDriveToken, outcome.account)
            pendingSignInAccount = enriched
            refreshDriveFiles(silentDriveToken)
            _snackbarMessages.emit("Đã đăng nhập ${enriched.displayName} và kết nối Google Drive")
          } else {
            driveState.value = DriveSyncState.NeedsDrivePermission
            _snackbarMessages.emit("Đã đăng nhập Gmail: ${outcome.account.email.ifBlank { outcome.account.displayName }}")
          }
        }
        SignInOutcome.Cancelled -> {
          authErrorMessage.value =
            "Chưa hoàn tất đăng nhập Google. Nếu thiết bị chưa có tài khoản Google, hãy thêm tài khoản trong Cài đặt máy trước."
          suggestAddGoogleAccount.value = true
          _snackbarMessages.emit("Đã hủy đăng nhập Google.")
        }
        is SignInOutcome.Error -> {
          authErrorMessage.value = outcome.message
          suggestAddGoogleAccount.value = outcome.suggestAddGoogleAccount
          _snackbarMessages.emit(outcome.message)
        }
        else -> Unit
      }
      isAuthBusy.value = false
    }
  }

  fun consumePendingLegacySignInIntent() {
    _pendingLegacySignInIntent.value = null
  }

  fun buildAddGoogleAccountIntent(): Intent = authManager.buildAddGoogleAccountIntent()

  fun authorizeDriveAndRefresh(activity: Activity) {
    viewModelScope.launch {
      isAuthBusy.value = true
      authErrorMessage.value = null
      val currentAccount = uiState.value.preferences.accountInfo
      if (currentAccount == null) {
        isAuthBusy.value = false
        signInWithGoogle(activity)
        return@launch
      }
      authorizeDriveInternal(activity, currentAccount)
      isAuthBusy.value = false
    }
  }

  private suspend fun authorizeDriveInternal(activity: Activity, account: GoogleAccountInfo) {
    when (val auth = authManager.authorizeDriveScopes(activity)) {
      is DriveAuthOutcome.Authorized -> {
        authErrorMessage.value = null
        val enriched = repository.fetchAndMergeGoogleUserInfo(auth.accessToken, account)
        pendingSignInAccount = enriched
        refreshDriveFiles(auth.accessToken)
      }
      is DriveAuthOutcome.NeedsResolution -> {
        pendingSignInAccount = account
        _pendingConsentIntent.value = auth.pendingIntent
      }
      is DriveAuthOutcome.Error -> {
        driveState.value = DriveSyncState.NeedsDrivePermission
        authErrorMessage.value = auth.message
        _snackbarMessages.emit(auth.message)
      }
    }
  }

  fun onDriveConsentResult(activity: Activity, resultCode: Int, data: Intent?) {
    _pendingConsentIntent.value = null
    viewModelScope.launch {
      isAuthBusy.value = true
      when (val outcome = authManager.handleAuthorizationIntentResult(activity, resultCode, data)) {
        is DriveAuthOutcome.Authorized -> {
          authErrorMessage.value = null
          suggestAddGoogleAccount.value = false
          val baseAccount = pendingSignInAccount ?: uiState.value.preferences.accountInfo
            ?: GoogleAccountInfo(
              email = "",
              displayName = "Tài khoản Google",
              photoUrl = null,
              hasDriveAccess = true,
            )
          val enriched = repository.fetchAndMergeGoogleUserInfo(outcome.accessToken, baseAccount)
          pendingSignInAccount = enriched
          refreshDriveFiles(outcome.accessToken)
          _snackbarMessages.emit("Đã kết nối tài khoản ${enriched.displayName}")
        }
        is DriveAuthOutcome.Error -> {
          driveState.value = DriveSyncState.NeedsDrivePermission
          authErrorMessage.value = outcome.message
          _snackbarMessages.emit(outcome.message)
        }
        is DriveAuthOutcome.NeedsResolution -> Unit
      }
      isAuthBusy.value = false
    }
  }

  fun consumePendingConsentIntent() {
    _pendingConsentIntent.value = null
  }

  fun syncDriveFiles(activity: Activity) {
    val cachedToken = authManager.getCachedAccessToken()
    if (cachedToken.isNullOrBlank()) {
      authorizeDriveAndRefresh(activity)
    } else {
      viewModelScope.launch {
        refreshDriveFiles(cachedToken)
      }
    }
  }

  fun trySilentSyncDrive(activity: Activity) {
    viewModelScope.launch {
      if (driveState.value is DriveSyncState.Loading || driveState.value is DriveSyncState.Loaded) {
        return@launch
      }
      val token = authManager.getCachedAccessToken()
        ?: authManager.trySilentDriveToken(activity)
      if (!token.isNullOrBlank()) {
        refreshDriveFiles(token)
      }
    }
  }

  private suspend fun refreshDriveFiles(accessToken: String) {
    driveState.value = DriveSyncState.Loading
    repository.fetchGoogleDriveFiles(accessToken)
      .onSuccess { files ->
        driveState.value = DriveSyncState.Loaded(files)
      }
      .onFailure { e ->
        val msg = e.localizedMessage ?: "Không thể đồng bộ Google Drive"
        if (msg.contains("401")) {
          authManager.clearCachedAccessToken()
          driveState.value = DriveSyncState.NeedsDrivePermission
        } else {
          driveState.value = DriveSyncState.Error(msg)
        }
      }
  }

  fun signOut() {
    viewModelScope.launch {
      userExplicitlySignedOut = true
      authManager.signOut()
      repository.saveAccountInfo(null)
      pendingSignInAccount = null
      driveState.value = DriveSyncState.SignedOut
      _snackbarMessages.emit("Đã đăng xuất khỏi tài khoản Google")
    }
  }

  fun checkForUpdatesOnLaunch() {
    if (autoUpdateChecked) return
    autoUpdateChecked = true
    checkForAppUpdates(isUserInitiated = false)
  }

  fun checkForAppUpdates(isUserInitiated: Boolean) {
    if (updateState.value.isChecking || updateState.value.isDownloading) return
    viewModelScope.launch {
      updateState.value = updateState.value.copy(
        isChecking = true,
        statusMessage = if (isUserInitiated) "Đang kiểm tra phiên bản mới trên GitHub..." else updateState.value.statusMessage,
      )
      when (val result = appUpdateRepository.checkLatestRelease()) {
        is UpdateCheckResult.UpdateAvailable -> {
          updateState.value = updateState.value.copy(
            isChecking = false,
            availableUpdate = result.info,
            showUpdateDialog = true,
            statusMessage = "Có phiên bản mới v${result.info.versionName}",
          )
        }
        is UpdateCheckResult.UpToDate -> {
          val msg = "Bạn đang dùng phiên bản mới nhất (v${result.currentVersionName})"
          updateState.value = updateState.value.copy(
            isChecking = false,
            availableUpdate = null,
            statusMessage = msg,
          )
          if (isUserInitiated) _snackbarMessages.emit(msg)
        }
        UpdateCheckResult.NoReleasesYet -> {
          val msg = if (isUserInitiated) {
            "Chưa có bản phát hành nào trên GitHub Releases (${AppUpdateRepository.GITHUB_OWNER}/${AppUpdateRepository.GITHUB_REPO})."
          } else {
            updateState.value.statusMessage
          }
          updateState.value = updateState.value.copy(
            isChecking = false,
            statusMessage = msg,
          )
          if (isUserInitiated && msg != null) _snackbarMessages.emit(msg)
        }
        is UpdateCheckResult.Error -> {
          updateState.value = updateState.value.copy(
            isChecking = false,
            statusMessage = if (isUserInitiated) result.message else updateState.value.statusMessage,
          )
          if (isUserInitiated) _snackbarMessages.emit(result.message)
        }
      }
    }
  }

  fun openUpdateDialog() {
    if (updateState.value.availableUpdate != null) {
      updateState.value = updateState.value.copy(showUpdateDialog = true)
    } else {
      checkForAppUpdates(isUserInitiated = true)
    }
  }

  fun dismissUpdateDialog() {
    updateState.value = updateState.value.copy(showUpdateDialog = false)
  }

  fun startUpdateDownloadAndInstall() {
    val current = updateState.value
    val info = current.availableUpdate ?: return
    if (current.isDownloading) return

    val cachedApk = current.downloadedApkFile
    if (cachedApk != null && cachedApk.exists()) {
      proceedToInstallApk(cachedApk)
      return
    }

    val url = info.apkDownloadUrl ?: return
    viewModelScope.launch {
      updateState.value = updateState.value.copy(
        isDownloading = true,
        downloadProgress = 0f,
        needsInstallPermission = false,
        statusMessage = "Đang tải Edu Office v${info.versionName}...",
      )
      appUpdateRepository.downloadApk(
        downloadUrl = url,
        fileName = info.apkFileName,
        onProgress = { progress ->
          updateState.value = updateState.value.copy(downloadProgress = progress)
        },
      ).onSuccess { apkFile ->
        updateState.value = updateState.value.copy(
          isDownloading = false,
          downloadProgress = 1f,
          downloadedApkFile = apkFile,
          statusMessage = "Đã tải xong bản cập nhật v${info.versionName}.",
        )
        proceedToInstallApk(apkFile)
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "Không thể tải tệp APK cập nhật."
        updateState.value = updateState.value.copy(
          isDownloading = false,
          downloadProgress = 0f,
          statusMessage = msg,
        )
        _snackbarMessages.emit(msg)
      }
    }
  }

  private fun proceedToInstallApk(apkFile: File) {
    if (appUpdateRepository.canInstallUnknownApps()) {
      updateState.value = updateState.value.copy(needsInstallPermission = false)
      viewModelScope.launch {
        _navigationEvents.emit(
          NavigationEvent.InstallApk(appUpdateRepository.buildInstallApkIntent(apkFile))
        )
      }
    } else {
      updateState.value = updateState.value.copy(
        needsInstallPermission = true,
        statusMessage = "Vui lòng cấp quyền cài đặt ứng dụng từ Edu Office để tiếp tục.",
      )
    }
  }

  fun buildUnknownAppSourcesSettingsIntent(): Intent =
    appUpdateRepository.buildUnknownAppSourcesSettingsIntent()

  fun onInstallPermissionReturned() {
    val apkFile = updateState.value.downloadedApkFile ?: return
    if (appUpdateRepository.canInstallUnknownApps()) {
      proceedToInstallApk(apkFile)
    }
  }

  suspend fun getDocumentById(docId: String): OfficeDocument? = repository.getDocumentById(docId)

  class Factory(
    private val repository: DocumentRepository,
    private val authManager: GoogleAuthManager,
    private val appUpdateRepository: AppUpdateRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return EduOfficeViewModel(repository, authManager, appUpdateRepository) as T
    }
  }
}
