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
import com.example.data.util.XlsxWorkSessionSummary
import java.io.File
import java.io.IOException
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
import retrofit2.HttpException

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

  data class OpenExcelEditor(
    val docId: String,
    val autoResumeSession: Boolean = false,
  ) : NavigationEvent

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
  val excelWorkSessions: List<XlsxWorkSessionSummary> = emptyList(),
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

  private val _pendingRecoverableAuthIntent = MutableStateFlow<Intent?>(null)
  val pendingRecoverableAuthIntent: StateFlow<Intent?> = _pendingRecoverableAuthIntent

  private val _navigationEvents = MutableSharedFlow<NavigationEvent>(extraBufferCapacity = 4)
  val navigationEvents: SharedFlow<NavigationEvent> = _navigationEvents.asSharedFlow()

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

  private val persistedAccountFlow = MutableStateFlow<GoogleAccountInfo?>(authManager.getPersistedAccount())
  private var pendingSignInAccount: GoogleAccountInfo? = persistedAccountFlow.value
  private var autoSignInAttempted = false
  private var userExplicitlySignedOut = false

  private val updateState = MutableStateFlow(AppUpdateUiState())
  private val excelWorkSessions = MutableStateFlow<List<XlsxWorkSessionSummary>>(emptyList())
  private var autoUpdateChecked = false

  private val authUiStateFlow = combine(
    driveState,
    isAuthBusy,
    authErrorMessage,
    suggestAddGoogleAccount,
    persistedAccountFlow,
  ) { drive, busy, err, suggestAdd, persisted ->
    AuthUiTuple(drive, busy, err, suggestAdd, persisted)
  }

  private val systemUiStateFlow = combine(
    downloadingDocId,
    updateState,
    excelWorkSessions,
  ) { downloadingId, update, sessions ->
    Triple(downloadingId, update, sessions)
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
    val sysTuple = values[5] as Triple<String?, AppUpdateUiState, List<XlsxWorkSessionSummary>>
    val downloadingId = sysTuple.first
    val update = sysTuple.second
    val sessions = sysTuple.third

    val resolvedAccount = if (userExplicitlySignedOut) {
      null
    } else {
      prefs.accountInfo ?: authTuple.persistedAccount
    }
    val effectivePrefs = if (resolvedAccount != prefs.accountInfo) {
      prefs.copy(accountInfo = resolvedAccount)
    } else {
      prefs
    }

    val resolvedDriveState = if (resolvedAccount == null) {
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
      excelWorkSessions = sessions,
      preferences = effectivePrefs,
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
    initialValue = EduOfficeUiState(
      preferences = AppPreferences(accountInfo = authManager.getPersistedAccount()),
    ),
  )

  private data class AuthUiTuple(
    val drive: DriveSyncState,
    val busy: Boolean,
    val error: String?,
    val suggestAddAccount: Boolean,
    val persistedAccount: GoogleAccountInfo?,
  )

  init {
    viewModelScope.launch {
      repository.initializeSamples()
      excelWorkSessions.value = repository.listExcelWorkSessions()
      val persisted = authManager.getPersistedAccount()
      if (persisted != null) {
        persistedAccountFlow.value = persisted
        val stored = repository.appPreferences.first().accountInfo
        if (stored == null) {
          repository.saveAccountInfo(persisted)
        }
      }
    }
  }

  fun refreshExcelWorkSessions() {
    viewModelScope.launch {
      excelWorkSessions.value = repository.listExcelWorkSessions()
    }
  }

  fun resumeExcelWorkSession(summary: XlsxWorkSessionSummary) {
    viewModelScope.launch {
      val doc = if (summary.docId.isNotBlank()) repository.getDocumentById(summary.docId) else null
      if (doc != null) {
        _navigationEvents.emit(NavigationEvent.OpenExcelEditor(doc.id, autoResumeSession = true))
      } else {
        _snackbarMessages.emit("Không tìm thấy tệp gốc của phiên \"${summary.fileName}\". Hãy mở lại tệp từ bộ nhớ máy.")
      }
    }
  }

  fun deleteExcelWorkSession(sessionId: String) {
    viewModelScope.launch {
      repository.deleteExcelWorkSession(sessionId)
      excelWorkSessions.value = repository.listExcelWorkSessions()
      _snackbarMessages.emit("Đã xóa phiên làm việc nháp")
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
        val token = acquireDriveToken(activity = activity, forceRefresh = false, surfaceRecoveryUi = true)
        if (!token.isNullOrBlank() && !doc.driveFileId.isNullOrBlank()) {
          downloadingDocId.value = doc.id
          _snackbarMessages.emit("Đang mở \"${doc.title}\" từ Google Drive...")
          val on401Refresh: suspend (String) -> String? = {
            acquireDriveToken(activity = activity, forceRefresh = true, surfaceRecoveryUi = true)
          }
          val downloadResult = repository.downloadDriveFileForOffline(
            accessToken = token,
            doc = doc,
            onTokenUnauthorized = on401Refresh,
          )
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
              accessToken = authManager.getCachedAccessToken() ?: token,
              saveToRecent = true,
              onTokenUnauthorized = on401Refresh,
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
              accessToken = authManager.getCachedAccessToken() ?: token,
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
              val retried = acquireDriveToken(activity = activity, forceRefresh = true, surfaceRecoveryUi = true)
              if (retried == null && _pendingRecoverableAuthIntent.value == null && activity != null) {
                authorizeDriveAndRefresh(activity)
                return@launch
              }
            }
            _snackbarMessages.emit("Đang mở qua trình xem web do tệp hạn chế tải xuống trực tiếp.")
          }
        } else if (_pendingRecoverableAuthIntent.value != null) {
          return@launch
        } else if (activity != null) {
          _snackbarMessages.emit("Vui lòng cấp quyền chỉ đọc Google Drive để mở tệp trực tiếp.")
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

  fun createDocument(title: String, type: DocumentType, onGoogleDrive: Boolean, @Suppress("UNUSED_PARAMETER") activity: Activity?) {
    viewModelScope.launch {
      runCatching {
        repository.createLocalDocument(title, type)
      }.onSuccess { doc ->
        val note = if (onGoogleDrive) {
          "Đã tạo \"${doc.title}\" cục bộ (Google Drive ở chế độ chỉ đọc an toàn)"
        } else {
          "Đã tạo \"${doc.title}\""
        }
        _snackbarMessages.emit(note)
        emitEditorOrViewerEvent(doc)
      }.onFailure { e ->
        _snackbarMessages.emit("Không thể tạo tệp mới: ${e.localizedMessage ?: "Lỗi"}")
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
      saveSpreadsheetDocumentAndWait(doc, model)
    }
  }

  suspend fun saveSpreadsheetDocumentAndWait(doc: OfficeDocument, model: SpreadsheetModel): Result<OfficeDocument> {
    val result = runCatching { repository.saveSpreadsheetDocument(doc, model) }
    result
      .onSuccess { saved ->
        _snackbarMessages.emit("Đã lưu bản sao cục bộ \"${saved.title}\"")
      }
      .onFailure { _snackbarMessages.emit("Lỗi khi lưu tệp: ${it.localizedMessage ?: "Lỗi"}") }
    return result
  }

  fun syncSpreadsheetToGoogleSheet(
    @Suppress("UNUSED_PARAMETER") doc: OfficeDocument,
    @Suppress("UNUSED_PARAMETER") model: SpreadsheetModel,
    @Suppress("UNUSED_PARAMETER") activity: Activity,
  ) {
    viewModelScope.launch {
      _snackbarMessages.emit("Trình đọc Excel hoạt động ở chế độ chỉ đọc an toàn — không ghi đè Google Sheets gốc.")
    }
  }

  fun savePresentationDocument(doc: OfficeDocument, model: PresentationModel) {
    viewModelScope.launch {
      runCatching { repository.savePresentationDocument(doc, model) }
        .onSuccess { _snackbarMessages.emit("Đã lưu bài Powerpoint \"${it.title}\"") }
        .onFailure { _snackbarMessages.emit("Lỗi khi lưu tệp: ${it.localizedMessage ?: "Lỗi"}") }
    }
  }

  fun savePptxDeckDocument(
    doc: OfficeDocument,
    deck: com.example.data.util.PptxDeckDocument,
    renameToTitle: String? = null,
    onSaved: ((OfficeDocument) -> Unit)? = null,
  ) {
    viewModelScope.launch {
      runCatching { repository.savePptxDeckDocument(doc, deck, renameToTitle) }
        .onSuccess { updated ->
          onSaved?.invoke(updated)
          val extra = if (!renameToTitle.isNullOrBlank()) " vào Documents/EduOffice" else ""
          _snackbarMessages.emit("Đã lưu \"${updated.title}\"$extra")
        }
        .onFailure { _snackbarMessages.emit("Lỗi khi lưu PowerPoint: ${it.localizedMessage ?: "Lỗi"}") }
    }
  }

  fun savePptxDeckToUri(uri: android.net.Uri, deck: com.example.data.util.PptxDeckDocument) {
    viewModelScope.launch {
      runCatching { repository.savePptxDeckToUri(uri, deck) }
        .onSuccess { _snackbarMessages.emit("Đã lưu thành tệp PowerPoint mới (.pptx)") }
        .onFailure { _snackbarMessages.emit("Lưu thành thất bại: ${it.localizedMessage ?: "Lỗi"}") }
    }
  }

  fun exportPptxDeckToPdf(doc: OfficeDocument, deck: com.example.data.util.PptxDeckDocument) {
    viewModelScope.launch {
      runCatching { repository.exportPptxDeckToPdf(doc, deck) }
        .onSuccess { pdfDoc ->
          _snackbarMessages.emit("Đã xuất PDF ngang: ${pdfDoc.title}")
          _navigationEvents.emit(NavigationEvent.OpenLocalViewer(pdfDoc.id))
        }
        .onFailure { _snackbarMessages.emit("Xuất PDF thất bại: ${it.localizedMessage ?: "Lỗi"}") }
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
      repository.renameDocument(doc, newTitle, null)
      _snackbarMessages.emit("Đã đổi tên hiển thị thành \"$newTitle\"")
    }
  }

  fun deleteDocument(doc: OfficeDocument) {
    viewModelScope.launch {
      repository.deleteDocument(doc)
      _snackbarMessages.emit("Đã xóa \"${doc.title}\" khỏi danh sách")
    }
  }

  fun deleteAllSampleDocuments() {
    viewModelScope.launch {
      repository.deleteAllSampleDocuments()
      _snackbarMessages.emit("Đã xóa vĩnh viễn tất cả tệp mẫu")
    }
  }

  fun downloadForOffline(doc: OfficeDocument, activity: Activity) {
    viewModelScope.launch {
      val token = acquireDriveToken(activity = activity, forceRefresh = false, surfaceRecoveryUi = true)
      if (token.isNullOrBlank()) {
        if (_pendingRecoverableAuthIntent.value == null) {
          _snackbarMessages.emit("Vui lòng kết nối quyền chỉ đọc Google Drive để tải tệp về máy.")
          authorizeDriveAndRefresh(activity)
        }
        return@launch
      }
      downloadingDocId.value = doc.id
      repository.downloadDriveFileForOffline(
        accessToken = token,
        doc = doc,
        onTokenUnauthorized = {
          acquireDriveToken(activity = activity, forceRefresh = true, surfaceRecoveryUi = true)
        },
      )
        .onSuccess { updated ->
          _snackbarMessages.emit("Đã lưu bản đọc offline \"${updated.title}\"")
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
    val token = acquireDriveToken(activity = null, forceRefresh = false, surfaceRecoveryUi = true)
    val result = repository.refreshDriveExcelDocument(
      doc = doc,
      accessToken = token,
      onTokenUnauthorized = {
        acquireDriveToken(activity = null, forceRefresh = true, surfaceRecoveryUi = true)
      },
    )
    result.onSuccess { updated ->
      _snackbarMessages.emit("Đã cập nhật bản đọc mới nhất của \"${updated.title}\" từ Google Drive")
    }.onFailure { err ->
      val msg = err.localizedMessage ?: "Không thể làm mới từ Google Drive."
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
    val token = acquireDriveToken(activity = null, forceRefresh = false, surfaceRecoveryUi = true)
    val result = repository.refreshDriveWordDocument(doc, token)
    result.onSuccess { updated ->
      _snackbarMessages.emit("Đã cập nhật bản mới nhất của \"${updated.title}\" từ Google Drive")
    }.onFailure { err ->
      val msg = err.localizedMessage ?: "Không thể làm mới từ Google Drive."
      if (msg.contains("hết hạn", ignoreCase = true) || msg.contains("401")) {
        acquireDriveToken(activity = null, forceRefresh = true, surfaceRecoveryUi = true)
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
      _snackbarMessages.emit("Đang tải bản đọc bảng tính từ Google Drive về Excel PC...")
      val token = acquireDriveToken(activity = null, forceRefresh = false, surfaceRecoveryUi = false)
      val downloaded = repository.fetchSharedGoogleSheetToLocalXlsx(
        parsed = parsed,
        accessToken = token,
        saveToRecent = autoSave,
        onTokenUnauthorized = {
          acquireDriveToken(activity = null, forceRefresh = true, surfaceRecoveryUi = true)
        },
      )
      downloaded.onSuccess { localSheetDoc ->
        _snackbarMessages.emit("Đã mở \"${localSheetDoc.title}\" trong Excel PC (Chỉ đọc)")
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
      val token = acquireDriveToken(activity = null, forceRefresh = false, surfaceRecoveryUi = false)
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

  private suspend fun acquireDriveToken(
    activity: Activity? = null,
    forceRefresh: Boolean = false,
    surfaceRecoveryUi: Boolean = false,
  ): String? {
    val email = persistedAccountFlow.value?.email
      ?: uiState.value.preferences.accountInfo?.email
    val fromAuthUtil = authManager.getValidDriveAccessToken(
      forceRefresh = forceRefresh,
      emailOverride = email,
    )
    if (!fromAuthUtil.isNullOrBlank()) return fromAuthUtil

    val recoverable = authManager.consumeLastRecoverableAuthIntent()
    if (recoverable != null) {
      if (surfaceRecoveryUi) {
        _pendingRecoverableAuthIntent.value = recoverable
      }
      return null
    }
    if (activity != null && !forceRefresh) {
      return authManager.trySilentDriveToken(activity = activity, forceRefresh = false)
    }
    return null
  }

  fun attemptAutoSignIn(activity: Activity) {
    if (autoSignInAttempted || userExplicitlySignedOut) return
    autoSignInAttempted = true
    viewModelScope.launch {
      // 1. Instantly restore permanently saved Google account from google_auth_prefs / DataStore
      val persisted = authManager.getPersistedAccount() ?: repository.appPreferences.first().accountInfo
      if (persisted != null) {
        authManager.savePersistedAccount(persisted)
        persistedAccountFlow.value = persisted
        pendingSignInAccount = persisted
        repository.saveAccountInfo(persisted)

        // Silently obtain/refresh read-only Drive token in the background (never prompts or logs out if offline)
        val silentToken = acquireDriveToken(activity = activity, forceRefresh = false, surfaceRecoveryUi = false)
        if (!silentToken.isNullOrBlank()) {
          val enriched = repository.fetchAndMergeGoogleUserInfo(silentToken, persisted)
          authManager.savePersistedAccount(enriched)
          persistedAccountFlow.value = enriched
          pendingSignInAccount = enriched
          refreshDriveFiles(silentToken)
        } else if (persisted.hasDriveAccess) {
          // Offline or token not yet ready: keep signed-in session completely intact
          driveState.value = DriveSyncState.Error("Đang ngoại tuyến hoặc chưa đồng bộ được Drive. Tài khoản Google vẫn được duy trì đăng nhập.")
        } else {
          driveState.value = DriveSyncState.NeedsDrivePermission
        }
        return@launch
      }

      // 2. First-time silent check against device GoogleSignIn / authorized Credential Manager
      when (val outcome = authManager.trySilentAutoSignIn(activity)) {
        is SignInOutcome.Success -> {
          authManager.savePersistedAccount(outcome.account)
          persistedAccountFlow.value = outcome.account
          pendingSignInAccount = outcome.account
          repository.saveAccountInfo(outcome.account)
          val silentToken = acquireDriveToken(activity = activity, forceRefresh = false, surfaceRecoveryUi = false)
          if (!silentToken.isNullOrBlank()) {
            val enriched = repository.fetchAndMergeGoogleUserInfo(silentToken, outcome.account)
            authManager.savePersistedAccount(enriched)
            persistedAccountFlow.value = enriched
            pendingSignInAccount = enriched
            refreshDriveFiles(silentToken)
          } else {
            driveState.value = DriveSyncState.NeedsDrivePermission
          }
          _snackbarMessages.emit("Đã tự động khôi phục đăng nhập ${outcome.account.displayName}")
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
          authManager.savePersistedAccount(outcome.account)
          persistedAccountFlow.value = outcome.account
          pendingSignInAccount = outcome.account
          repository.saveAccountInfo(outcome.account)
          val silentDriveToken = acquireDriveToken(activity = activity, forceRefresh = false, surfaceRecoveryUi = false)
          if (!silentDriveToken.isNullOrBlank()) {
            val enriched = repository.fetchAndMergeGoogleUserInfo(silentDriveToken, outcome.account)
            authManager.savePersistedAccount(enriched)
            persistedAccountFlow.value = enriched
            pendingSignInAccount = enriched
            refreshDriveFiles(silentDriveToken)
            _snackbarMessages.emit("Đã đăng nhập ${enriched.displayName} và kết nối chỉ đọc Google Drive")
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
          authManager.savePersistedAccount(enriched)
          persistedAccountFlow.value = enriched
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
          authManager.savePersistedAccount(outcome.account)
          persistedAccountFlow.value = outcome.account
          pendingSignInAccount = outcome.account
          repository.saveAccountInfo(outcome.account)
          val silentDriveToken = acquireDriveToken(activity = activity, forceRefresh = false, surfaceRecoveryUi = false)
          if (!silentDriveToken.isNullOrBlank()) {
            val enriched = repository.fetchAndMergeGoogleUserInfo(silentDriveToken, outcome.account)
            authManager.savePersistedAccount(enriched)
            persistedAccountFlow.value = enriched
            pendingSignInAccount = enriched
            refreshDriveFiles(silentDriveToken)
            _snackbarMessages.emit("Đã đăng nhập ${enriched.displayName} và kết nối chỉ đọc Google Drive")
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

  fun consumePendingRecoverableAuthIntent() {
    _pendingRecoverableAuthIntent.value = null
  }

  fun onRecoverableAuthResult(activity: Activity, resultCode: Int) {
    _pendingRecoverableAuthIntent.value = null
    if (resultCode != Activity.RESULT_OK) {
      viewModelScope.launch {
        driveState.value = DriveSyncState.NeedsDrivePermission
        _snackbarMessages.emit("Chưa hoàn tất cấp quyền chỉ đọc Google Drive.")
      }
      return
    }
    viewModelScope.launch {
      isAuthBusy.value = true
      val freshToken = authManager.getValidDriveAccessToken(forceRefresh = true)
      if (!freshToken.isNullOrBlank()) {
        val baseAccount = pendingSignInAccount ?: uiState.value.preferences.accountInfo
        if (baseAccount != null) {
          val enriched = repository.fetchAndMergeGoogleUserInfo(freshToken, baseAccount)
          authManager.savePersistedAccount(enriched)
          persistedAccountFlow.value = enriched
          pendingSignInAccount = enriched
        }
        refreshDriveFiles(freshToken)
        _snackbarMessages.emit("Đã cấp quyền chỉ đọc Google Drive thành công")
      } else {
        authorizeDriveAndRefresh(activity)
      }
      isAuthBusy.value = false
    }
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
        authManager.savePersistedAccount(enriched)
        persistedAccountFlow.value = enriched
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
          authManager.savePersistedAccount(enriched)
          persistedAccountFlow.value = enriched
          pendingSignInAccount = enriched
          refreshDriveFiles(outcome.accessToken)
          _snackbarMessages.emit("Đã kết nối chỉ đọc Google Drive cho ${enriched.displayName}")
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
    viewModelScope.launch {
      val token = acquireDriveToken(activity = activity, forceRefresh = false, surfaceRecoveryUi = true)
      if (!token.isNullOrBlank()) {
        refreshDriveFiles(token)
      } else if (_pendingRecoverableAuthIntent.value == null) {
        authorizeDriveAndRefresh(activity)
      }
    }
  }

  fun trySilentSyncDrive(activity: Activity) {
    viewModelScope.launch {
      if (driveState.value is DriveSyncState.Loading || driveState.value is DriveSyncState.Loaded) {
        return@launch
      }
      val token = acquireDriveToken(activity = activity, forceRefresh = false, surfaceRecoveryUi = false)
      if (!token.isNullOrBlank()) {
        refreshDriveFiles(token)
      }
    }
  }

  private suspend fun refreshDriveFiles(accessToken: String, allow401Retry: Boolean = true) {
    driveState.value = DriveSyncState.Loading
    repository.fetchGoogleDriveFiles(accessToken)
      .onSuccess { files ->
        driveState.value = DriveSyncState.Loaded(files)
      }
      .onFailure { e ->
        val msg = e.localizedMessage ?: "Không thể đồng bộ Google Drive"
        val is401 = msg.contains("401") || (e as? HttpException)?.code() == 401
        val isNetworkError = e is IOException || e.cause is IOException
        if (is401 && allow401Retry) {
          val refreshed = acquireDriveToken(activity = null, forceRefresh = true, surfaceRecoveryUi = true)
          if (!refreshed.isNullOrBlank()) {
            refreshDriveFiles(refreshed, allow401Retry = false)
            return
          }
          // Preserve Google sign-in session; only show Drive permission prompt if consent was revoked
          driveState.value = DriveSyncState.NeedsDrivePermission
        } else if (is401) {
          driveState.value = DriveSyncState.NeedsDrivePermission
        } else if (isNetworkError) {
          // Offline: NEVER clear persisted Google session
          driveState.value = DriveSyncState.Error("Không có kết nối mạng. Tài khoản Google vẫn được duy trì đăng nhập.")
        } else {
          driveState.value = DriveSyncState.Error(msg)
        }
      }
  }

  fun signOut() {
    viewModelScope.launch {
      userExplicitlySignedOut = true
      authManager.signOut()
      persistedAccountFlow.value = null
      repository.saveAccountInfo(null)
      pendingSignInAccount = null
      driveState.value = DriveSyncState.SignedOut
      _snackbarMessages.emit("Đã đăng xuất khỏi tài khoản Google")
    }
  }

  fun switchGoogleAccount(activity: Activity) {
    viewModelScope.launch {
      isAuthBusy.value = true
      userExplicitlySignedOut = false
      authManager.signOut()
      persistedAccountFlow.value = null
      repository.saveAccountInfo(null)
      pendingSignInAccount = null
      driveState.value = DriveSyncState.SignedOut
      isAuthBusy.value = false
      signInWithGoogle(activity)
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
      updateState.value.availableUpdate?.let { info ->
        appUpdateRepository.saveLastInstalledRelease(
          releaseId = info.releaseId,
          tagName = info.rawTagName.ifBlank { info.versionName },
        )
      }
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
