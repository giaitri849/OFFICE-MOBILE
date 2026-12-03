package com.example.ui.editors

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.DocumentSource
import com.example.data.model.OfficeDocument
import com.example.data.util.XlsxCellStyle
import com.example.data.util.XlsxClipboardData
import com.example.data.util.XlsxDataOps
import com.example.data.util.XlsxEditEngine
import com.example.data.util.XlsxFileSaver
import com.example.data.util.XlsxFindMatch
import com.example.data.util.XlsxPcHtmlRenderer
import com.example.data.util.XlsxPcParser
import com.example.data.util.XlsxPdfExporter
import com.example.data.util.XlsxRange
import com.example.data.util.XlsxWorkSessionManager
import com.example.data.util.XlsxWorkbookDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val ExcelPcGreen = Color(0xFF185C37)
private const val MAX_UNDO_STEPS = 60

private data class WorkbookUndoEntry(
  val workbook: XlsxWorkbookDocument,
  val modifiedSheets: Set<Int>,
  val activeSheetIdx: Int,
)

/**
 * Unified PC-Layout Excel (.xlsx) Read-Only Viewer + Full Offline 5-Tab PC Ribbon Editor:
 * - Opens Read-Only by default with full-size PC grid (>= 26 cols x 100 rows) and strict Freeze Panes.
 * - Tapping the Pencil button switches cleanly to Edit Mode with full 5-tab PC Ribbon
 *   (`Trang đầu`, `Chèn`, `Công thức`, `Dữ liệu`, `Hiển thị & Tệp`), 35+ live Excel formulas,
 *   clipboard & format painter, drag-resize & AutoFit, AutoFilter, Find & Replace, and 60-step Undo/Redo.
 * - Exact original filename Save (in-place overwrite for local files, or `Documents/EduOffice/<exactName>` for Drive/read-only URIs)
 *   plus dedicated Save As (`ActivityResultContracts.CreateDocument`), plus offline PDF export & Print.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun XlsxPcViewerScreen(
  document: OfficeDocument?,
  workbook: XlsxWorkbookDocument,
  originalXlsxFile: File? = null,
  sessionId: String = XlsxWorkSessionManager.computeSessionId(
    document?.uriOrUrl ?: originalXlsxFile?.absolutePath ?: workbook.title,
    document?.title ?: workbook.title,
  ),
  initialModifiedSheets: Set<Int> = emptySet(),
  initialActiveSheetIndex: Int = 0,
  initialScrollX: Int = 0,
  initialScrollY: Int = 0,
  initialEditMode: Boolean = false,
  isRefreshingFromDrive: Boolean,
  onRefreshFromDrive: (() -> Unit)?,
  onOpenDriveOrSheetLink: () -> Unit,
  onSessionsChanged: () -> Unit = {},
  onBack: () -> Unit,
  onShare: (OfficeDocument) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

  val isInitialDriveSource = document != null && (
    document.source == DocumentSource.GOOGLE_DRIVE ||
      document.source == DocumentSource.SHARED_LINK ||
      !document.driveFileId.isNullOrBlank()
    )

  // Bound file identity (updated transparently after Drive -> Documents/EduOffice save or Save As)
  var activeFileName by remember(workbook, sessionId) {
    mutableStateOf(XlsxFileSaver.normalizeExactXlsxFileName(document?.title ?: workbook.title))
  }
  var activeUriStr by remember(workbook, sessionId) { mutableStateOf(document?.uriOrUrl) }
  var activeLocalFile by remember(workbook, sessionId) { mutableStateOf(originalXlsxFile) }
  var boundIsDriveReadOnly by remember(workbook, sessionId) { mutableStateOf(isInitialDriveSource) }

  // Working workbook & edit state
  var workingWorkbook by remember(workbook, sessionId) { mutableStateOf(workbook) }
  var modifiedSheetIndices by remember(workbook, sessionId) { mutableStateOf(initialModifiedSheets) }
  var isEditMode by remember(workbook, sessionId) { mutableStateOf(initialEditMode) }
  var hasUnsavedChanges by remember(workbook, sessionId) { mutableStateOf(initialModifiedSheets.isNotEmpty()) }
  var editRevision by remember(workbook, sessionId) { mutableIntStateOf(0) }
  var lastAutoSavedTimeText by remember(workbook, sessionId) { mutableStateOf<String?>(null) }
  var isSavingXlsx by remember { mutableStateOf(false) }

  // Undo / Redo stacks (60 steps)
  val undoStack = remember(workbook, sessionId) { mutableStateListOf<WorkbookUndoEntry>() }
  val redoStack = remember(workbook, sessionId) { mutableStateListOf<WorkbookUndoEntry>() }

  // Clipboard & Format Painter & View options
  var clipboardData by remember(workbook, sessionId) { mutableStateOf<XlsxClipboardData?>(null) }
  var formatPainterStyle by remember(workbook, sessionId) { mutableStateOf<XlsxCellStyle?>(null) }
  var showGridlines by remember(workbook, sessionId) { mutableStateOf(true) }
  var showHeadings by remember(workbook, sessionId) { mutableStateOf(true) }
  var showFormulas by remember(workbook, sessionId) { mutableStateOf(false) }

  // Active sheet & progressive row loading (with automatic per-file last sheet/cell restoration)
  val positionPrefs = remember(context) {
    context.getSharedPreferences("edu_office_xlsx_pos_prefs", Context.MODE_PRIVATE)
  }
  val posSheetKey = remember(sessionId) { "last_sheet_$sessionId" }
  val posRowKey = remember(sessionId) { "last_row_$sessionId" }
  val posColKey = remember(sessionId) { "last_col_$sessionId" }

  var activeSheetIdx by remember(workbook, sessionId) {
    val savedSheet = if (initialActiveSheetIndex > 0) initialActiveSheetIndex else positionPrefs.getInt(posSheetKey, 0)
    mutableIntStateOf(savedSheet.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0)))
  }
  val safeSheetIdx = activeSheetIdx.coerceIn(0, (workingWorkbook.sheets.size - 1).coerceAtLeast(0))
  val activeSheet = workingWorkbook.sheets[safeSheetIdx]

  val loadedRowsBySheet = remember(workbook, sessionId) { mutableStateMapOf<Int, Int>() }
  val visibleRowLimit = loadedRowsBySheet[safeSheetIdx] ?: XlsxPcHtmlRenderer.initialVisibleRowsFor(activeSheet)

  // Selection & Formula bar state
  var selectionRange by remember(workbook, safeSheetIdx) {
    val savedR = positionPrefs.getInt(posRowKey, 0).coerceIn(0, (activeSheet.rowCount - 1).coerceAtLeast(0))
    val savedC = positionPrefs.getInt(posColKey, 0).coerceIn(0, (activeSheet.colCount - 1).coerceAtLeast(0))
    mutableStateOf(XlsxRange(savedR, savedC, savedR, savedC))
  }
  var rangeSelectMode by remember(workbook, safeSheetIdx) { mutableStateOf(false) }
  var selectedAddress by remember(workbook, safeSheetIdx) { mutableStateOf("A1") }
  var selectedFormula by remember(workbook, safeSheetIdx) { mutableStateOf("") }
  var selectedDisplay by remember(workbook, safeSheetIdx) { mutableStateOf("") }
  var formulaBarDraft by remember(workbook, safeSheetIdx) { mutableStateOf("") }
  var lastPickedFormulaRef by remember(workbook, safeSheetIdx) { mutableStateOf<String?>(null) }

  // Persist last active sheet & selected cell automatically
  LaunchedEffect(safeSheetIdx, selectionRange.startRow, selectionRange.startCol) {
    positionPrefs.edit()
      .putInt(posSheetKey, safeSheetIdx)
      .putInt(posRowKey, selectionRange.startRow)
      .putInt(posColKey, selectionRange.startCol)
      .apply()
  }

  // Tracked scroll coordinates per sheet
  var lastScrollX by remember(workbook, safeSheetIdx) {
    mutableIntStateOf(if (safeSheetIdx == initialActiveSheetIndex) initialScrollX else 0)
  }
  var lastScrollY by remember(workbook, safeSheetIdx) {
    mutableIntStateOf(if (safeSheetIdx == initialActiveSheetIndex) initialScrollY else 0)
  }

  // Search state
  var showSearchBar by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var searchCurrentMatch by remember { mutableIntStateOf(0) }
  var searchTotalMatches by remember { mutableIntStateOf(0) }
  var searchNextSignal by remember { mutableIntStateOf(0) }
  var searchPrevSignal by remember { mutableIntStateOf(0) }

  // Zoom state (50% .. 250%)
  var currentZoom by remember { mutableFloatStateOf(1f) }
  var targetZoomScale by remember { mutableFloatStateOf(1f) }
  var zoomCommandSignal by remember { mutableIntStateOf(0) }
  var resetZoomSignal by remember { mutableIntStateOf(0) }

  // Dialogs
  var showFunctionPicker by remember { mutableStateOf(false) }
  var showResizeDialog by remember { mutableStateOf(false) }
  var showRenameSheetDialog by remember { mutableStateOf(false) }
  var showSheetTabMenuDialog by remember { mutableStateOf(false) }
  var autoFilterColDialog by remember { mutableStateOf<Int?>(null) }
  var showFindReplaceDialog by remember { mutableStateOf(false) }
  var findReplaceMatches by remember { mutableStateOf<List<XlsxFindMatch>>(emptyList()) }
  var findReplaceMatchIdx by remember { mutableIntStateOf(0) }
  var showExportPdfDialog by remember { mutableStateOf(false) }
  var showConditionalFormatDialog by remember { mutableStateOf(false) }
  var showCellNoteDialog by remember { mutableStateOf(false) }
  var showUnsavedExitDialog by remember { mutableStateOf(false) }
  var exitAfterSave by remember { mutableStateOf(false) }

  val primaryCellAddr = remember(selectionRange.startRow, selectionRange.startCol) {
    "${XlsxPcParser.colIndexToLetters(selectionRange.startCol)}${selectionRange.startRow + 1}".uppercase(Locale.US)
  }
  val activeCellNote = activeSheet.cellNotes[primaryCellAddr]
  val quickRangeStats = remember(activeSheet, selectionRange) {
    XlsxEditEngine.computeRangeQuickStats(activeSheet, selectionRange)
  }

  // Sync formula bar with selected cell whenever workbook or selection changes
  LaunchedEffect(workingWorkbook, safeSheetIdx, selectionRange.startRow, selectionRange.startCol) {
    val cell = activeSheet.cellsByRow[selectionRange.startRow]?.get(selectionRange.startCol)
    val addr = cell?.address ?: "${XlsxPcParser.colIndexToLetters(selectionRange.startCol)}${selectionRange.startRow + 1}"
    selectedAddress = if (selectionRange.isSingleCell) addr else selectionRange.toRefLabel()
    selectedFormula = cell?.formula.orEmpty()
    selectedDisplay = cell?.displayText.orEmpty()
    formulaBarDraft = when {
      !cell?.formula.isNullOrBlank() -> cell?.formula.orEmpty()
      cell != null && cell.isNumeric && cell.rawValue.isNotBlank() -> cell.rawValue
      else -> cell?.displayText.orEmpty()
    }
    lastPickedFormulaRef = null
  }

  LaunchedEffect(safeSheetIdx) {
    currentZoom = 1f
    targetZoomScale = 1f
    searchCurrentMatch = 0
    searchTotalMatches = 0
    rangeSelectMode = false
    formatPainterStyle = null
    lastPickedFormulaRef = null
  }

  val docTitle = activeFileName

  // Helper: persist auto-save draft session snapshot on Dispatchers.IO
  suspend fun persistWorkSessionNow(showToast: Boolean = false) {
    if (!hasUnsavedChanges) return
    val snapshot = XlsxWorkSessionManager.createSessionSnapshot(
      sessionId = sessionId,
      docId = document?.id.orEmpty(),
      fileName = docTitle,
      sourceUri = activeUriStr ?: activeLocalFile?.absolutePath ?: docTitle,
      localOfflinePath = activeLocalFile?.absolutePath ?: document?.localOfflinePath,
      sourceType = document?.source?.name ?: "LOCAL",
      driveFileId = document?.driveFileId,
      workbook = workingWorkbook,
      modifiedSheetIndices = modifiedSheetIndices,
      activeSheetIndex = safeSheetIdx,
      scrollX = lastScrollX,
      scrollY = lastScrollY,
    )
    val res = withContext(Dispatchers.IO) {
      XlsxWorkSessionManager.saveSession(context.filesDir, snapshot)
    }
    if (res.isSuccess) {
      lastAutoSavedTimeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
      onSessionsChanged()
      if (showToast) {
        Toast.makeText(context, "Đã lưu phiên làm việc nháp trên máy", Toast.LENGTH_SHORT).show()
      }
    }
  }

  // Auto-save with 1.5s debounce after every edit
  LaunchedEffect(editRevision) {
    if (editRevision > 0 && hasUnsavedChanges) {
      delay(1500L)
      persistWorkSessionNow(showToast = false)
    }
  }

  // Lifecycle Auto-Save on ON_PAUSE / ON_STOP
  DisposableEffect(lifecycleOwner, hasUnsavedChanges, editRevision, safeSheetIdx) {
    val observer = LifecycleEventObserver { _, event ->
      if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) && hasUnsavedChanges) {
        val snapshot = XlsxWorkSessionManager.createSessionSnapshot(
          sessionId = sessionId,
          docId = document?.id.orEmpty(),
          fileName = docTitle,
          sourceUri = activeUriStr ?: activeLocalFile?.absolutePath ?: docTitle,
          localOfflinePath = activeLocalFile?.absolutePath ?: document?.localOfflinePath,
          sourceType = document?.source?.name ?: "LOCAL",
          driveFileId = document?.driveFileId,
          workbook = workingWorkbook,
          modifiedSheetIndices = modifiedSheetIndices,
          activeSheetIndex = safeSheetIdx,
          scrollX = lastScrollX,
          scrollY = lastScrollY,
        )
        scope.launch(Dispatchers.IO) {
          XlsxWorkSessionManager.saveSession(context.filesDir, snapshot)
          withContext(Dispatchers.Main) { onSessionsChanged() }
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  fun pushUndoSnapshot() {
    if (undoStack.size >= MAX_UNDO_STEPS) undoStack.removeAt(0)
    undoStack.add(WorkbookUndoEntry(workingWorkbook, modifiedSheetIndices, safeSheetIdx))
    redoStack.clear()
  }

  fun applyWorkbookMutation(
    markSheetIdx: Int = safeSheetIdx,
    mutator: (XlsxWorkbookDocument) -> XlsxWorkbookDocument,
  ) {
    val next = runCatching { mutator(workingWorkbook) }.getOrElse { err ->
      Toast.makeText(context, "Không thể thực hiện thao tác: ${err.localizedMessage ?: "Lỗi"}", Toast.LENGTH_SHORT).show()
      return
    }
    pushUndoSnapshot()
    workingWorkbook = next
    modifiedSheetIndices = modifiedSheetIndices + markSheetIdx
    hasUnsavedChanges = true
    editRevision += 1
  }

  fun performUndo() {
    if (undoStack.isEmpty()) return
    redoStack.add(WorkbookUndoEntry(workingWorkbook, modifiedSheetIndices, safeSheetIdx))
    val prev = undoStack.removeAt(undoStack.lastIndex)
    workingWorkbook = prev.workbook
    modifiedSheetIndices = prev.modifiedSheets
    activeSheetIdx = prev.activeSheetIdx.coerceIn(0, (prev.workbook.sheets.size - 1).coerceAtLeast(0))
    hasUnsavedChanges = true
    editRevision += 1
  }

  fun performRedo() {
    if (redoStack.isEmpty()) return
    undoStack.add(WorkbookUndoEntry(workingWorkbook, modifiedSheetIndices, safeSheetIdx))
    val next = redoStack.removeAt(redoStack.lastIndex)
    workingWorkbook = next.workbook
    modifiedSheetIndices = next.modifiedSheets
    activeSheetIdx = next.activeSheetIdx.coerceIn(0, (next.workbook.sheets.size - 1).coerceAtLeast(0))
    hasUnsavedChanges = true
    editRevision += 1
  }

  fun commitCellEdit(r: Int, c: Int, newValue: String) {
    lastPickedFormulaRef = null
    applyWorkbookMutation(safeSheetIdx) { wb ->
      XlsxEditEngine.editCell(wb, safeSheetIdx, r, c, newValue)
    }
  }

  fun insertPickedFormulaRef(ref: String) {
    val draft = formulaBarDraft
    val updated = when {
      draft.endsWith("()") -> draft.dropLast(1) + "$ref)"
      lastPickedFormulaRef != null && draft.endsWith(lastPickedFormulaRef!!) -> {
        draft.dropLast(lastPickedFormulaRef!!.length) + ref
      }
      draft.isNotEmpty() && draft.last() in charArrayOf('(', ',', ';', '=', '+', '-', '*', '/', '^', '&', ':', '>', '<') -> {
        draft + ref
      }
      else -> "$draft,$ref"
    }
    lastPickedFormulaRef = ref
    formulaBarDraft = updated
  }

  // Dedicated Save As (SAF CreateDocument pre-filled with exact current filename)
  val saveAsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(XlsxFileSaver.XLSX_MIME_TYPE),
  ) { targetUri: Uri? ->
    if (targetUri == null) {
      exitAfterSave = false
      return@rememberLauncherForActivityResult
    }
    scope.launch {
      isSavingXlsx = true
      val res = withContext(Dispatchers.IO) {
        XlsxFileSaver.saveAsToUri(
          context = context,
          originalXlsxFile = activeLocalFile,
          targetUri = targetUri,
          fallbackName = activeFileName,
          workbook = workingWorkbook,
          modifiedSheetIndices = modifiedSheetIndices,
        ).also { outcome ->
          if (outcome.isSuccess) {
            XlsxWorkSessionManager.deleteSession(context.filesDir, sessionId)
          }
        }
      }
      isSavingXlsx = false
      res.onSuccess { outcome ->
        activeFileName = outcome.savedFileName
        activeUriStr = outcome.savedUriStr ?: activeUriStr
        activeLocalFile = outcome.savedLocalFile ?: activeLocalFile
        boundIsDriveReadOnly = false
        hasUnsavedChanges = false
        modifiedSheetIndices = emptySet()
        onSessionsChanged()
        Toast.makeText(
          context,
          "Đã lưu bản sao mới: ${outcome.savedFileName}",
          Toast.LENGTH_LONG,
        ).show()
        if (exitAfterSave) {
          exitAfterSave = false
          onBack()
        }
      }.onFailure { err ->
        exitAfterSave = false
        Toast.makeText(
          context,
          "Lỗi khi Lưu thành (Save As): ${err.localizedMessage ?: "Vui lòng thử lại"}",
          Toast.LENGTH_LONG,
        ).show()
      }
    }
  }

  fun launchSaveAsPicker() {
    saveAsLauncher.launch(XlsxFileSaver.normalizeExactXlsxFileName(activeFileName))
  }

  fun performDirectSave(exitAfter: Boolean) {
    scope.launch {
      isSavingXlsx = true
      val res = withContext(Dispatchers.IO) {
        XlsxFileSaver.saveKeepingOriginalName(
          context = context,
          originalXlsxFile = activeLocalFile,
          activeUriStr = activeUriStr,
          exactFileName = activeFileName,
          isDriveSource = boundIsDriveReadOnly,
          workbook = workingWorkbook,
          modifiedSheetIndices = modifiedSheetIndices,
        ).also { outcome ->
          if (outcome.isSuccess) {
            XlsxWorkSessionManager.deleteSession(context.filesDir, sessionId)
          }
        }
      }
      isSavingXlsx = false
      res.onSuccess { outcome ->
        activeFileName = outcome.savedFileName
        activeUriStr = outcome.savedUriStr ?: activeUriStr
        activeLocalFile = outcome.savedLocalFile ?: activeLocalFile
        boundIsDriveReadOnly = false
        hasUnsavedChanges = false
        modifiedSheetIndices = emptySet()
        onSessionsChanged()
        val msg = if (outcome.savedToDocumentsFolder) {
          "Đã giữ nguyên tên và lưu tại Documents/EduOffice/${outcome.savedFileName}"
        } else {
          "Đã lưu tệp ${outcome.savedFileName} thành công!"
        }
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        if (exitAfter) {
          exitAfterSave = false
          onBack()
        }
      }.onFailure { err ->
        exitAfterSave = false
        Toast.makeText(
          context,
          "Không thể lưu tệp ${activeFileName}: ${err.localizedMessage ?: "Lỗi"}",
          Toast.LENGTH_LONG,
        ).show()
      }
    }
  }

  fun handleBackPress() {
    if (hasUnsavedChanges) {
      showUnsavedExitDialog = true
    } else {
      onBack()
    }
  }

  BackHandler(enabled = hasUnsavedChanges) {
    showUnsavedExitDialog = true
  }

  val activeCell = activeSheet.cellsByRow[selectionRange.startRow]?.get(selectionRange.startCol)
  val activeStyle = workingWorkbook.styles.getOrNull(activeCell?.styleIndex ?: 0) ?: XlsxCellStyle()
  val isMergedInSelection = remember(activeSheet.merges, selectionRange) {
    activeSheet.merges.any { m ->
      m.startRow <= selectionRange.maxRow && m.endRow >= selectionRange.minRow &&
        m.startCol <= selectionRange.maxCol && m.endCol >= selectionRange.minCol
    }
  }

  val freezeBadge = buildString {
    if (activeSheet.frozenRows > 0) append("${activeSheet.frozenRows}H")
    if (activeSheet.frozenCols > 0) {
      if (isNotEmpty()) append("/")
      append("${activeSheet.frozenCols}C")
    }
  }

  val formulaBarDisplay = if (selectedFormula.isNotBlank()) selectedFormula else selectedDisplay
  val zoomPercent = (currentZoom * 100f).roundToInt().coerceIn(50, 250)
  val isFormulaPickActive = isEditMode && formulaBarDraft.startsWith("=")

  fun applyStepZoom(delta: Float) {
    val next = ((currentZoom + delta) * 20f).roundToInt() / 20f
    targetZoomScale = next.coerceIn(0.5f, 2.5f)
    zoomCommandSignal += 1
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = if (isEditMode) ExcelPcGreen else MaterialTheme.colorScheme.surface,
          titleContentColor = if (isEditMode) Color.White else MaterialTheme.colorScheme.onSurface,
          navigationIconContentColor = if (isEditMode) Color.White else MaterialTheme.colorScheme.onSurface,
          actionIconContentColor = if (isEditMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        navigationIcon = {
          IconButton(
            onClick = { handleBackPress() },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_back_btn"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
          }
        },
        title = {
          Column {
            Text(
              text = docTitle,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              if (!isEditMode) {
                Icon(
                  imageVector = Icons.Rounded.Lock,
                  contentDescription = null,
                  tint = ExcelPcGreen,
                  modifier = Modifier.size(12.dp),
                )
              }
              Text(
                text = buildString {
                  if (isEditMode) {
                    append("Đang chỉnh sửa")
                    if (hasUnsavedChanges) {
                      append(if (lastAutoSavedTimeText != null) " • Nháp $lastAutoSavedTimeText" else " • Chưa lưu")
                    } else {
                      append(" • Đã lưu")
                    }
                  } else {
                    append("Chỉ đọc • ${activeSheet.rowCount}×${activeSheet.colCount}")
                    if (hasUnsavedChanges) append(" • Có bản nháp")
                  }
                  if (freezeBadge.isNotEmpty()) append(" • Cố định $freezeBadge")
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isEditMode) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        },
        actions = {
          if (isEditMode) {
            IconButton(
              onClick = { performUndo() },
              enabled = undoStack.isNotEmpty(),
              modifier = Modifier.size(40.dp).testTag("xlsx_edit_undo_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.Undo,
                contentDescription = "Hoàn tác",
                tint = if (undoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f),
              )
            }
            IconButton(
              onClick = { performRedo() },
              enabled = redoStack.isNotEmpty(),
              modifier = Modifier.size(40.dp).testTag("xlsx_edit_redo_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.Redo,
                contentDescription = "Làm lại",
                tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f),
              )
            }
            // Direct Save (exact original filename, no rename prompt, no _edited)
            IconButton(
              onClick = { performDirectSave(exitAfter = false) },
              enabled = !isSavingXlsx,
              modifier = Modifier.size(40.dp).testTag("xlsx_edit_save_btn"),
            ) {
              Icon(Icons.Rounded.Save, contentDescription = "Lưu đè giữ nguyên tên gốc")
            }
            // Dedicated Save As (choose folder & new filename)
            IconButton(
              onClick = { launchSaveAsPicker() },
              enabled = !isSavingXlsx,
              modifier = Modifier.size(40.dp).testTag("xlsx_edit_save_as_btn"),
            ) {
              Icon(Icons.Rounded.SaveAs, contentDescription = "Lưu thành tệp mới (Save As)")
            }
            // Switch smoothly back to Read-Only preview
            IconButton(
              onClick = {
                isEditMode = false
                rangeSelectMode = false
                formatPainterStyle = null
              },
              modifier = Modifier.size(40.dp).testTag("xlsx_pc_view_only_btn"),
            ) {
              Icon(Icons.Rounded.Visibility, contentDescription = "Chế độ chỉ đọc")
            }
          } else {
            IconButton(
              onClick = {
                showSearchBar = !showSearchBar
                if (!showSearchBar) {
                  searchQuery = ""
                  searchCurrentMatch = 0
                  searchTotalMatches = 0
                }
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_search_btn"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Tìm kiếm trong trang tính",
                tint = if (showSearchBar) ExcelPcGreen else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            if (isInitialDriveSource && onRefreshFromDrive != null) {
              IconButton(
                onClick = { if (!isRefreshingFromDrive) onRefreshFromDrive() },
                enabled = !isRefreshingFromDrive,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_drive_refresh_btn"),
              ) {
                if (isRefreshingFromDrive) {
                  CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = ExcelPcGreen,
                    modifier = Modifier.size(20.dp),
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Làm mới bản đọc từ Google Drive",
                    tint = ExcelPcGreen,
                  )
                }
              }
            }

            IconButton(
              onClick = onOpenDriveOrSheetLink,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_link_btn"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = "Mở link Excel / Google Sheets",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            IconButton(
              onClick = { isEditMode = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_edit_mode_btn"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Chỉnh sửa bảng tính",
                tint = ExcelPcGreen,
              )
            }

            document?.let { doc ->
              IconButton(
                onClick = { onShare(doc) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_share_btn"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Share,
                  contentDescription = "Chia sẻ",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        },
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      if (isSavingXlsx) {
        LinearProgressIndicator(
          color = ExcelPcGreen,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      // 1. Collapsible In-Sheet Search Bar
      AnimatedVisibility(visible = showSearchBar) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.weight(1f).height(40.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
              ) {
                Icon(
                  Icons.Rounded.Search,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                  if (searchQuery.isEmpty()) {
                    Text(
                      text = "Tìm chữ, số hoặc công thức...",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                      color = MaterialTheme.colorScheme.onSurface,
                      fontSize = 13.sp,
                    ),
                    cursorBrush = SolidColor(ExcelPcGreen),
                    modifier = Modifier.fillMaxWidth().testTag("xlsx_pc_search_input"),
                  )
                }
                if (searchQuery.isNotEmpty()) {
                  Text(
                    text = if (searchTotalMatches > 0) "$searchCurrentMatch/$searchTotalMatches" else "0",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (searchTotalMatches > 0) ExcelPcGreen else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 6.dp),
                  )
                }
              }
            }
            IconButton(
              onClick = { searchPrevSignal += 1 },
              enabled = searchTotalMatches > 0,
              modifier = Modifier.size(38.dp).testTag("xlsx_pc_search_prev"),
            ) {
              Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Kết quả trước")
            }
            IconButton(
              onClick = { searchNextSignal += 1 },
              enabled = searchTotalMatches > 0,
              modifier = Modifier.size(38.dp).testTag("xlsx_pc_search_next"),
            ) {
              Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Kết quả tiếp")
            }
            IconButton(
              onClick = {
                searchQuery = ""
                showSearchBar = false
              },
              modifier = Modifier.size(38.dp).testTag("xlsx_pc_search_close"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Đóng tìm kiếm")
            }
          }
        }
      }

      // 2. Full 5-Tab PC Excel Ribbon Toolbar (Edit Mode)
      AnimatedVisibility(visible = isEditMode) {
        Column {
          XlsxRibbonToolbar(
            activeStyle = activeStyle,
            selectionRange = selectionRange,
            rangeSelectMode = rangeSelectMode,
            isMergedInSelection = isMergedInSelection,
            hasClipboard = clipboardData != null,
            isFormatPainterActive = formatPainterStyle != null,
            hasFrozenPanes = activeSheet.frozenRows > 0 || activeSheet.frozenCols > 0,
            hasAutoFilter = activeSheet.autoFilterRow != null,
            hasActiveColumnFilters = activeSheet.activeColumnFilters.isNotEmpty(),
            showGridlines = showGridlines,
            showHeadings = showHeadings,
            showFormulas = showFormulas,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            zoomPercent = zoomPercent,
            onCut = {
              clipboardData = XlsxEditEngine.copyRange(workingWorkbook, safeSheetIdx, selectionRange, isCut = true)
              Toast.makeText(context, "Đã cắt vùng ${selectionRange.toRefLabel()}", Toast.LENGTH_SHORT).show()
            },
            onCopy = {
              clipboardData = XlsxEditEngine.copyRange(workingWorkbook, safeSheetIdx, selectionRange, isCut = false)
              Toast.makeText(context, "Đã sao chép vùng ${selectionRange.toRefLabel()}", Toast.LENGTH_SHORT).show()
            },
            onPaste = {
              val clip = clipboardData ?: return@XlsxRibbonToolbar
              applyWorkbookMutation {
                XlsxEditEngine.pasteRange(it, safeSheetIdx, selectionRange.minRow, selectionRange.minCol, clip, valuesOnly = false)
              }
              if (clip.isCut) clipboardData = null
            },
            onPasteValues = {
              val clip = clipboardData ?: return@XlsxRibbonToolbar
              applyWorkbookMutation {
                XlsxEditEngine.pasteRange(it, safeSheetIdx, selectionRange.minRow, selectionRange.minCol, clip, valuesOnly = true)
              }
              if (clip.isCut) clipboardData = null
            },
            onToggleFormatPainter = {
              if (formatPainterStyle != null) {
                formatPainterStyle = null
              } else {
                formatPainterStyle = activeStyle
                Toast.makeText(context, "Chạm ô hoặc vùng cần sao chép định dạng", Toast.LENGTH_SHORT).show()
              }
            },
            onToggleRangeSelectMode = {
              rangeSelectMode = !rangeSelectMode
              Toast.makeText(
                context,
                if (rangeSelectMode) "Chạm ô thứ 2 để chọn vùng (ví dụ B2:D6)" else "Đã tắt chế độ chọn vùng",
                Toast.LENGTH_SHORT,
              ).show()
            },
            onSetFontFamily = { family ->
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(fontFamily = family) } }
            },
            onSetFontSize = { pt ->
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(fontSizePt = pt) } }
            },
            onToggleBold = {
              val next = !activeStyle.isBold
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(isBold = next) } }
            },
            onToggleItalic = {
              val next = !activeStyle.isItalic
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(isItalic = next) } }
            },
            onToggleUnderline = {
              val next = !activeStyle.isUnderline
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(isUnderline = next) } }
            },
            onToggleStrikethrough = {
              val next = !activeStyle.isStrike
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(isStrike = next) } }
            },
            onSetTextColor = { hex ->
              val resolved = hex ?: "#0F172A"
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(textColorHex = resolved) } }
            },
            onSetFillColor = { hex ->
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(fillColorHex = hex) } }
            },
            onApplyBorderPreset = { preset, colorHex ->
              applyWorkbookMutation { XlsxEditEngine.applyBordersToRange(it, safeSheetIdx, selectionRange, preset, colorHex) }
            },
            onSetHorizontalAlign = { align ->
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(horizontalAlign = align) } }
            },
            onSetVerticalAlign = { vAlign ->
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(verticalAlign = vAlign) } }
            },
            onToggleWrapText = {
              val nextWrap = !activeStyle.wrapText
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(wrapText = nextWrap) } }
            },
            onToggleMerge = {
              if (selectionRange.isSingleCell && !isMergedInSelection) {
                Toast.makeText(context, "Hãy chọn ít nhất 2 ô để gộp ô (dùng nút Chọn vùng hoặc nhấn giữ ô)", Toast.LENGTH_SHORT).show()
              } else {
                applyWorkbookMutation { XlsxEditEngine.toggleMergeRange(it, safeSheetIdx, selectionRange) }
              }
            },
            onAdjustIndent = { delta ->
              applyWorkbookMutation { XlsxEditEngine.adjustIndent(it, safeSheetIdx, selectionRange, delta) }
            },
            onApplyNumberFormat = { preset ->
              applyWorkbookMutation {
                XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s ->
                  s.copy(numFmtId = preset.numFmtId, formatCode = preset.formatCode)
                }
              }
            },
            onAdjustDecimals = { delta ->
              applyWorkbookMutation { XlsxEditEngine.adjustDecimalPlaces(it, safeSheetIdx, selectionRange, delta) }
            },
            onClearRange = { mode ->
              applyWorkbookMutation { XlsxEditEngine.clearRange(it, safeSheetIdx, selectionRange, mode) }
            },
            onInsertRowAbove = {
              applyWorkbookMutation { XlsxEditEngine.insertRow(it, safeSheetIdx, selectionRange.minRow) }
            },
            onInsertRowBelow = {
              applyWorkbookMutation { XlsxEditEngine.insertRow(it, safeSheetIdx, selectionRange.maxRow + 1) }
            },
            onDeleteRow = {
              applyWorkbookMutation { XlsxEditEngine.deleteRow(it, safeSheetIdx, selectionRange.minRow) }
            },
            onInsertColLeft = {
              applyWorkbookMutation { XlsxEditEngine.insertCol(it, safeSheetIdx, selectionRange.minCol) }
            },
            onInsertColRight = {
              applyWorkbookMutation { XlsxEditEngine.insertCol(it, safeSheetIdx, selectionRange.maxCol + 1) }
            },
            onDeleteCol = {
              applyWorkbookMutation { XlsxEditEngine.deleteCol(it, safeSheetIdx, selectionRange.minCol) }
            },
            onHideRows = {
              applyWorkbookMutation { XlsxEditEngine.hideRows(it, safeSheetIdx, selectionRange) }
            },
            onUnhideAllRows = {
              applyWorkbookMutation { XlsxEditEngine.unhideAllRows(it, safeSheetIdx) }
            },
            onHideCols = {
              applyWorkbookMutation { XlsxEditEngine.hideCols(it, safeSheetIdx, selectionRange) }
            },
            onUnhideAllCols = {
              applyWorkbookMutation { XlsxEditEngine.unhideAllCols(it, safeSheetIdx) }
            },
            onOpenResizeDialog = { showResizeDialog = true },
            onAddSheet = {
              pushUndoSnapshot()
              val (updatedWb, newIdx) = XlsxEditEngine.addSheet(workingWorkbook)
              workingWorkbook = updatedWb
              modifiedSheetIndices = modifiedSheetIndices + newIdx
              hasUnsavedChanges = true
              editRevision += 1
              activeSheetIdx = newIdx
            },
            onOpenSheetMenu = { showSheetTabMenuDialog = true },
            onAutoSum = { funcName ->
              val formula = XlsxEditEngine.buildAutoSumFormula(
                sheet = activeSheet,
                row = selectionRange.startRow,
                col = selectionRange.startCol,
                funcName = funcName,
              )
              if (formula.endsWith("()")) {
                formulaBarDraft = formula
                Toast.makeText(context, "Chạm ô hoặc vùng cần tính $funcName rồi bấm ✓", Toast.LENGTH_SHORT).show()
              } else {
                formulaBarDraft = formula
                commitCellEdit(selectionRange.startRow, selectionRange.startCol, formula)
              }
            },
            onOpenFunctionPicker = { showFunctionPicker = true },
            onFillDown = {
              if (selectionRange.maxRow <= selectionRange.minRow) {
                Toast.makeText(context, "Chọn vùng nhiều dòng trước khi Điền xuống", Toast.LENGTH_SHORT).show()
              } else {
                applyWorkbookMutation { XlsxEditEngine.fillDown(it, safeSheetIdx, selectionRange) }
              }
            },
            onFillRight = {
              if (selectionRange.maxCol <= selectionRange.minCol) {
                Toast.makeText(context, "Chọn vùng nhiều cột trước khi Điền sang phải", Toast.LENGTH_SHORT).show()
              } else {
                applyWorkbookMutation { XlsxEditEngine.fillRight(it, safeSheetIdx, selectionRange) }
              }
            },
            onToggleShowFormulas = { showFormulas = !showFormulas },
            onSortAscending = {
              applyWorkbookMutation {
                XlsxDataOps.sortByColumn(it, safeSheetIdx, selectionRange.startCol, ascending = true)
              }
            },
            onSortDescending = {
              applyWorkbookMutation {
                XlsxDataOps.sortByColumn(it, safeSheetIdx, selectionRange.startCol, ascending = false)
              }
            },
            onToggleAutoFilter = {
              applyWorkbookMutation {
                XlsxDataOps.toggleAutoFilter(it, safeSheetIdx, headerRow = selectionRange.minRow)
              }
            },
            onClearAllFilters = {
              applyWorkbookMutation { XlsxDataOps.clearAllFilters(it, safeSheetIdx) }
            },
            onRemoveDuplicates = {
              val (updatedWb, removedCount) = XlsxDataOps.removeDuplicates(workingWorkbook, safeSheetIdx, selectionRange)
              if (removedCount <= 0) {
                Toast.makeText(context, "Không phát hiện dòng trùng lặp", Toast.LENGTH_SHORT).show()
              } else {
                pushUndoSnapshot()
                workingWorkbook = updatedWb
                modifiedSheetIndices = modifiedSheetIndices + safeSheetIdx
                hasUnsavedChanges = true
                editRevision += 1
                Toast.makeText(context, "Đã xóa $removedCount dòng trùng lặp", Toast.LENGTH_SHORT).show()
              }
            },
            onOpenFindReplace = {
              findReplaceMatches = if (searchQuery.isNotEmpty()) {
                XlsxDataOps.findMatches(activeSheet, searchQuery, matchCase = false)
              } else emptyList()
              findReplaceMatchIdx = 0
              showFindReplaceDialog = true
            },
            onFreezeTopRow = {
              applyWorkbookMutation { XlsxEditEngine.setFreezePanes(it, safeSheetIdx, 1, 0) }
              Toast.makeText(context, "Đã cố định dòng đầu tiên", Toast.LENGTH_SHORT).show()
            },
            onFreezeFirstCol = {
              applyWorkbookMutation { XlsxEditEngine.setFreezePanes(it, safeSheetIdx, 0, 1) }
              Toast.makeText(context, "Đã cố định cột đầu tiên", Toast.LENGTH_SHORT).show()
            },
            onFreezeAtSelection = {
              val freezeR = selectionRange.startRow.coerceAtLeast(1)
              val freezeC = selectionRange.startCol
              applyWorkbookMutation { XlsxEditEngine.setFreezePanes(it, safeSheetIdx, freezeR, freezeC) }
              Toast.makeText(context, "Đã cố định $freezeR hàng, $freezeC cột", Toast.LENGTH_SHORT).show()
            },
            onUnfreezePanes = {
              applyWorkbookMutation { XlsxEditEngine.setFreezePanes(it, safeSheetIdx, 0, 0) }
              Toast.makeText(context, "Đã bỏ cố định hàng/cột", Toast.LENGTH_SHORT).show()
            },
            onToggleGridlines = { showGridlines = !showGridlines },
            onToggleHeadings = { showHeadings = !showHeadings },
            onAutoFitAllCols = {
              applyWorkbookMutation { XlsxEditEngine.autoFitAllColumns(it, safeSheetIdx) }
            },
            onAutoFitAllRows = {
              applyWorkbookMutation { XlsxEditEngine.autoFitAllRows(it, safeSheetIdx) }
            },
            onZoomOut = { applyStepZoom(-0.20f) },
            onZoomReset = {
              targetZoomScale = 1f
              resetZoomSignal += 1
            },
            onZoomIn = { applyStepZoom(0.20f) },
            onUndo = { performUndo() },
            onRedo = { performRedo() },
            onSaveDirect = { performDirectSave(exitAfter = false) },
            onSaveAs = { launchSaveAsPicker() },
            onOpenExportPdf = { showExportPdfDialog = true },
            hasActiveCellNote = !activeCellNote.isNullOrBlank(),
            onOpenConditionalFormatting = { showConditionalFormatDialog = true },
            onOpenCellNote = { showCellNoteDialog = true },
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
      }

      // 3. PC Excel Formula Bar (fx)
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (isEditMode) ExcelPcGreen else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(min = 54.dp).height(34.dp),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 8.dp).testTag("xlsx_pc_cell_address"),
            ) {
              Text(
                text = selectedAddress,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = ExcelPcGreen,
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isEditMode) ExcelPcGreen.copy(alpha = 0.12f) else Color.Transparent,
            modifier = Modifier
              .height(34.dp)
              .clickable(enabled = isEditMode) { showFunctionPicker = true }
              .testTag("xlsx_pc_fx_btn"),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 6.dp),
            ) {
              Text(
                text = "fx",
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                color = if (isEditMode) ExcelPcGreen else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          VerticalDivider(modifier = Modifier.height(22.dp), color = MaterialTheme.colorScheme.outlineVariant)

          if (isEditMode) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(
                1.dp,
                if (isFormulaPickActive) Color(0xFFD97706) else ExcelPcGreen.copy(alpha = 0.65f),
              ),
              modifier = Modifier.weight(1f).height(34.dp),
            ) {
              Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                  .fillMaxSize()
                  .padding(horizontal = 8.dp),
              ) {
                if (formulaBarDraft.isEmpty()) {
                  Text(
                    text = "Nhập chữ, số, '09... hoặc =SUM(A1:A10)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                BasicTextField(
                  value = formulaBarDraft,
                  onValueChange = {
                    formulaBarDraft = it
                    lastPickedFormulaRef = null
                  },
                  singleLine = true,
                  textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontFamily = if (formulaBarDraft.startsWith("=")) FontFamily.Monospace else FontFamily.Default,
                  ),
                  cursorBrush = SolidColor(ExcelPcGreen),
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                  keyboardActions = KeyboardActions(
                    onDone = {
                      commitCellEdit(selectionRange.startRow, selectionRange.startCol, formulaBarDraft)
                    },
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("xlsx_pc_formula_input"),
                )
              }
            }

            IconButton(
              onClick = {
                commitCellEdit(selectionRange.startRow, selectionRange.startCol, formulaBarDraft)
              },
              modifier = Modifier.size(34.dp).testTag("xlsx_pc_formula_commit_btn"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Áp dụng giá trị ô",
                tint = ExcelPcGreen,
                modifier = Modifier.size(20.dp),
              )
            }
          } else {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.weight(1f).height(34.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxSize()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 8.dp)
                  .testTag("xlsx_pc_formula_bar"),
              ) {
                Text(
                  text = formulaBarDisplay.ifBlank { "(Trống)" },
                  style = MaterialTheme.typography.bodySmall,
                  fontFamily = if (selectedFormula.isNotBlank()) FontFamily.Monospace else FontFamily.Default,
                  color = if (formulaBarDisplay.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                  maxLines = 1,
                )
                if (selectedFormula.isNotBlank() && selectedDisplay.isNotBlank()) {
                  Spacer(modifier = Modifier.width(8.dp))
                  Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = ExcelPcGreen.copy(alpha = 0.12f),
                  ) {
                    Text(
                      text = "= $selectedDisplay",
                      style = MaterialTheme.typography.labelSmall,
                      color = ExcelPcGreen,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                  }
                }
              }
            }

            IconButton(
              onClick = {
                val toCopy = formulaBarDisplay.ifBlank { selectedDisplay }
                if (toCopy.isNotEmpty()) {
                  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                  cm?.setPrimaryClip(ClipData.newPlainText("Excel $selectedAddress", toCopy))
                  Toast.makeText(context, "Đã sao chép ô $selectedAddress", Toast.LENGTH_SHORT).show()
                }
              },
              enabled = formulaBarDisplay.isNotBlank(),
              modifier = Modifier.size(36.dp).testTag("xlsx_pc_copy_cell_btn"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Sao chép nội dung ô",
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // 4. Main 100% Offline PC-Layout Spreadsheet Stage + Floating Pencil FAB
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        XlsxPcWebViewStage(
          workbook = workingWorkbook,
          sheet = activeSheet,
          visibleRowLimit = visibleRowLimit,
          isDarkTheme = isDarkTheme,
          searchQuery = searchQuery,
          searchNextSignal = searchNextSignal,
          searchPrevSignal = searchPrevSignal,
          targetZoomScale = targetZoomScale,
          zoomCommandSignal = zoomCommandSignal,
          resetZoomSignal = resetZoomSignal,
          isEditMode = isEditMode,
          showGridlines = showGridlines,
          showHeadings = showHeadings,
          showFormulas = showFormulas,
          formulaPickMode = isFormulaPickActive,
          selectionRange = selectionRange,
          rangeSelectMode = rangeSelectMode,
          initialScrollX = lastScrollX,
          initialScrollY = lastScrollY,
          modifier = Modifier.fillMaxSize(),
          onCellSelected = { addr, formula, display ->
            if (!isFormulaPickActive) {
              selectedAddress = addr
              selectedFormula = formula
              selectedDisplay = display
            }
          },
          onRangeSelected = { rng ->
            if (isFormulaPickActive) {
              insertPickedFormulaRef(rng.toRefLabel())
            } else {
              val painter = formatPainterStyle
              if (painter != null) {
                formatPainterStyle = null
                selectionRange = rng
                applyWorkbookMutation { XlsxEditEngine.applyFormatPainter(it, safeSheetIdx, rng, painter) }
                Toast.makeText(context, "Đã chép định dạng tới ${rng.toRefLabel()}", Toast.LENGTH_SHORT).show()
              } else {
                selectionRange = rng
              }
            }
          },
          onCellEdited = { r, c, value ->
            commitCellEdit(r, c, value)
          },
          onFormulaRefPicked = { ref ->
            insertPickedFormulaRef(ref)
          },
          onColumnResized = { col, widthPx ->
            applyWorkbookMutation { XlsxEditEngine.resizeColumn(it, safeSheetIdx, col, widthPx) }
          },
          onRowResized = { row, heightPx ->
            applyWorkbookMutation { XlsxEditEngine.resizeRow(it, safeSheetIdx, row, heightPx) }
          },
          onColumnAutoFit = { col ->
            applyWorkbookMutation { XlsxEditEngine.autoFitColumn(it, safeSheetIdx, col) }
          },
          onAutoFilterClick = { col ->
            autoFilterColDialog = col
          },
          onExpandRows = {
            applyWorkbookMutation { XlsxEditEngine.expandRows(it, safeSheetIdx, 50) }
          },
          onExpandCols = {
            applyWorkbookMutation { XlsxEditEngine.expandCols(it, safeSheetIdx, 10) }
          },
          onScrollChanged = { sx, sy ->
            lastScrollX = sx
            lastScrollY = sy
          },
          onZoomChanged = { currentZoom = it },
          onLoadMoreRows = {
            val nextLimit = (visibleRowLimit + XlsxPcHtmlRenderer.ROW_CHUNK_SIZE)
              .coerceAtMost(activeSheet.rowCount)
            loadedRowsBySheet[safeSheetIdx] = nextLimit
          },
          onSearchStatus = { cur, tot ->
            searchCurrentMatch = cur
            searchTotalMatches = tot
          },
        )

        if (!isEditMode) {
          FloatingActionButton(
            onClick = { isEditMode = true },
            containerColor = ExcelPcGreen,
            contentColor = Color.White,
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(16.dp)
              .testTag("xlsx_pc_edit_fab"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Bật chế độ chỉnh sửa Excel",
            )
          }
        }
      }

      // 4b. Cell Note Preview Strip (when active cell has a note)
      AnimatedVisibility(visible = !activeCellNote.isNullOrBlank()) {
        Surface(
          color = Color(0xFFFEF9C3),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { showCellNoteDialog = true }
            .testTag("xlsx_pc_cell_note_banner"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Ghi chú ô $primaryCellAddr: ${activeCellNote.orEmpty()}",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF854D0E),
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = if (isEditMode) "Chạm để sửa" else "Xem",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = ExcelPcGreen,
              modifier = Modifier.padding(start = 8.dp),
            )
          }
        }
      }

      // 4c. Live PC Excel Quick Status Bar (Tổng | Trung bình | Đếm | Min | Max) when selecting >= 2 cells
      AnimatedVisibility(visible = quickRangeStats != null) {
        quickRangeStats?.let { stats ->
          Surface(
            color = ExcelPcGreen,
            contentColor = Color.White,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("xlsx_pc_quick_status_bar"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "Vùng ${selectionRange.toRefLabel()}",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFBBF7D0),
              )
              if (stats.sumFormatted != null) {
                Text(
                  text = "Tổng (Sum): ${stats.sumFormatted}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                )
              }
              if (stats.avgFormatted != null) {
                Text(
                  text = "Trung bình (Avg): ${stats.avgFormatted}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Medium,
                  color = Color.White,
                )
              }
              Text(
                text = "Số ô (Count): ${stats.nonEmptyCount}",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
              )
              if (stats.minFormatted != null) {
                Text(
                  text = "Min: ${stats.minFormatted}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Medium,
                  color = Color.White,
                )
              }
              if (stats.maxFormatted != null) {
                Text(
                  text = "Max: ${stats.maxFormatted}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Medium,
                  color = Color.White,
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // 5. Bottom PC Excel Sheet Tabs Bar + Zoom Controls
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (isEditMode) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = ExcelPcGreen.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, ExcelPcGreen),
              modifier = Modifier
                .size(34.dp)
                .clickable {
                  pushUndoSnapshot()
                  val (updatedWb, newIdx) = XlsxEditEngine.addSheet(workingWorkbook)
                  workingWorkbook = updatedWb
                  modifiedSheetIndices = modifiedSheetIndices + newIdx
                  hasUnsavedChanges = true
                  editRevision += 1
                  activeSheetIdx = newIdx
                }
                .testTag("xlsx_pc_add_sheet_btn"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Add,
                  contentDescription = "Thêm trang tính mới",
                  tint = ExcelPcGreen,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          LazyRow(
            contentPadding = PaddingValues(end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).testTag("xlsx_pc_sheet_tabs"),
          ) {
            itemsIndexed(workingWorkbook.sheets, key = { idx, s -> "${idx}_${s.name}" }) { idx, sheet ->
              val selected = idx == safeSheetIdx
              val isSheetMod = idx in modifiedSheetIndices
              val tabTint = remember(sheet.tabColorHex, selected) {
                val parsed = sheet.tabColorHex?.let {
                  runCatching { Color(AndroidColor.parseColor(it)) }.getOrNull()
                }
                parsed ?: if (selected) ExcelPcGreen else Color.Transparent
              }
              Surface(
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                border = if (selected) {
                  BorderStroke(1.dp, if (sheet.tabColorHex != null) tabTint else ExcelPcGreen)
                } else {
                  BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                },
                modifier = Modifier
                  .combinedClickable(
                    onClick = {
                      if (selected && isEditMode) {
                        showSheetTabMenuDialog = true
                      } else if (!selected) {
                        if (hasUnsavedChanges) {
                          scope.launch { persistWorkSessionNow(showToast = false) }
                        }
                        activeSheetIdx = idx
                      }
                    },
                    onLongClick = {
                      if (isEditMode) {
                        activeSheetIdx = idx
                        showSheetTabMenuDialog = true
                      }
                    },
                  )
                  .testTag("xlsx_pc_sheet_tab_$idx"),
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(if (selected || sheet.tabColorHex != null) 3.dp else 0.dp)
                      .background(tabTint),
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                  ) {
                    Text(
                      text = if (isSheetMod) "${sheet.name} •" else sheet.name,
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      color = if (selected) ExcelPcGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.height(36.dp),
            ) {
              IconButton(
                onClick = { applyStepZoom(-0.20f) },
                enabled = zoomPercent > 50,
                modifier = Modifier.size(34.dp).testTag("xlsx_pc_zoom_out_btn"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Remove,
                  contentDescription = "Thu nhỏ bảng tính",
                  modifier = Modifier.size(16.dp),
                )
              }
              Text(
                text = "$zoomPercent%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = ExcelPcGreen,
                modifier = Modifier
                  .clickable {
                    targetZoomScale = 1f
                    resetZoomSignal += 1
                  }
                  .padding(horizontal = 6.dp, vertical = 6.dp)
                  .testTag("xlsx_pc_reset_zoom_btn"),
              )
              IconButton(
                onClick = { applyStepZoom(0.20f) },
                enabled = zoomPercent < 250,
                modifier = Modifier.size(34.dp).testTag("xlsx_pc_zoom_in_btn"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Add,
                  contentDescription = "Phóng to bảng tính",
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }
    }
  }

  // ---- Dialogs ----
  if (showFunctionPicker) {
    XlsxCategorizedFormulaDialog(
      selectionRange = selectionRange,
      onDismiss = { showFunctionPicker = false },
      onInsertFormula = { formula, commitDirectly ->
        showFunctionPicker = false
        formulaBarDraft = formula
        if (commitDirectly) {
          commitCellEdit(selectionRange.startRow, selectionRange.startCol, formula)
        } else {
          Toast.makeText(context, "Chỉnh tham số hoặc chạm ô để điền tham chiếu rồi bấm ✓", Toast.LENGTH_SHORT).show()
        }
      },
    )
  }

  if (showResizeDialog) {
    val c = selectionRange.startCol
    val r = selectionRange.startRow
    XlsxResizeDimensionsDialog(
      colLabel = XlsxPcParser.colIndexToLetters(c),
      rowNumber = r + 1,
      initialColWidthPx = activeSheet.colWidthsPx[c] ?: activeSheet.defaultColWidthPx,
      initialRowHeightPx = activeSheet.rowHeightsPx[r] ?: activeSheet.defaultRowHeightPx,
      onDismiss = { showResizeDialog = false },
      onApply = { newW, newH ->
        showResizeDialog = false
        applyWorkbookMutation { wb ->
          val wUpdated = XlsxEditEngine.resizeColumn(wb, safeSheetIdx, c, newW)
          XlsxEditEngine.resizeRow(wUpdated, safeSheetIdx, r, newH)
        }
      },
    )
  }

  if (showSheetTabMenuDialog) {
    XlsxSheetTabMenuDialog(
      sheetName = activeSheet.name,
      currentTabColorHex = activeSheet.tabColorHex,
      canDelete = workingWorkbook.sheets.size > 1,
      onRename = {
        showSheetTabMenuDialog = false
        showRenameSheetDialog = true
      },
      onDuplicate = {
        showSheetTabMenuDialog = false
        pushUndoSnapshot()
        val (dupWb, dupIdx) = XlsxEditEngine.duplicateSheet(workingWorkbook, safeSheetIdx)
        val shiftedMods = modifiedSheetIndices.map { if (it >= dupIdx) it + 1 else it }.toSet() + dupIdx
        workingWorkbook = dupWb
        modifiedSheetIndices = shiftedMods
        hasUnsavedChanges = true
        editRevision += 1
        activeSheetIdx = dupIdx
      },
      onSelectTabColor = { hex ->
        showSheetTabMenuDialog = false
        applyWorkbookMutation { XlsxEditEngine.setSheetTabColor(it, safeSheetIdx, hex) }
      },
      onDelete = {
        showSheetTabMenuDialog = false
        if (workingWorkbook.sheets.size <= 1) return@XlsxSheetTabMenuDialog
        pushUndoSnapshot()
        val (delWb, nextIdx) = XlsxEditEngine.deleteSheet(workingWorkbook, safeSheetIdx)
        val shiftedMods = modifiedSheetIndices.mapNotNull {
          when {
            it == safeSheetIdx -> null
            it > safeSheetIdx -> it - 1
            else -> it
          }
        }.toSet()
        workingWorkbook = delWb
        modifiedSheetIndices = shiftedMods
        hasUnsavedChanges = true
        editRevision += 1
        activeSheetIdx = nextIdx
      },
      onDismiss = { showSheetTabMenuDialog = false },
    )
  }

  if (showRenameSheetDialog) {
    XlsxRenameSheetDialog(
      currentName = activeSheet.name,
      onDismiss = { showRenameSheetDialog = false },
      onConfirm = { newName ->
        showRenameSheetDialog = false
        applyWorkbookMutation { XlsxEditEngine.renameSheet(it, safeSheetIdx, newName) }
      },
    )
  }

  autoFilterColDialog?.let { filterCol ->
    val distinctValues = remember(activeSheet, filterCol) {
      XlsxDataOps.getDistinctColumnValues(activeSheet, filterCol)
    }
    XlsxAutoFilterDialog(
      colLabel = XlsxPcParser.colIndexToLetters(filterCol),
      distinctValues = distinctValues,
      currentAllowed = activeSheet.activeColumnFilters[filterCol],
      onDismiss = { autoFilterColDialog = null },
      onApply = { allowed, cond, condInput ->
        autoFilterColDialog = null
        applyWorkbookMutation {
          XlsxDataOps.applyColumnFilter(it, safeSheetIdx, filterCol, allowed, cond, condInput)
        }
      },
      onClearColumnFilter = {
        autoFilterColDialog = null
        applyWorkbookMutation {
          XlsxDataOps.applyColumnFilter(it, safeSheetIdx, filterCol, allowedValues = null)
        }
      },
    )
  }

  if (showFindReplaceDialog) {
    XlsxFindReplaceDialog(
      initialQuery = searchQuery,
      matches = findReplaceMatches,
      currentMatchIdx = findReplaceMatchIdx,
      onQueryChanged = { q, matchCase ->
        searchQuery = q
        findReplaceMatches = XlsxDataOps.findMatches(activeSheet, q, matchCase)
        findReplaceMatchIdx = 0
      },
      onJumpToMatch = { idx ->
        findReplaceMatchIdx = idx
        findReplaceMatches.getOrNull(idx)?.let { m ->
          selectionRange = XlsxRange(m.row, m.col, m.row, m.col)
        }
      },
      onReplaceOne = { findQ, repl, matchCase ->
        val m = findReplaceMatches.getOrNull(findReplaceMatchIdx) ?: return@XlsxFindReplaceDialog
        pushUndoSnapshot()
        val updated = XlsxDataOps.replaceOne(workingWorkbook, safeSheetIdx, m.row, m.col, findQ, repl, matchCase)
        workingWorkbook = updated
        modifiedSheetIndices = modifiedSheetIndices + safeSheetIdx
        hasUnsavedChanges = true
        editRevision += 1
        findReplaceMatches = XlsxDataOps.findMatches(updated.sheets[safeSheetIdx], findQ, matchCase)
        findReplaceMatchIdx = findReplaceMatchIdx.coerceAtMost((findReplaceMatches.size - 1).coerceAtLeast(0))
      },
      onReplaceAll = { findQ, repl, matchCase ->
        val (updated, count) = XlsxDataOps.replaceAll(workingWorkbook, safeSheetIdx, findQ, repl, matchCase)
        if (count > 0) {
          pushUndoSnapshot()
          workingWorkbook = updated
          modifiedSheetIndices = modifiedSheetIndices + safeSheetIdx
          hasUnsavedChanges = true
          editRevision += 1
          findReplaceMatches = emptyList()
          findReplaceMatchIdx = 0
          Toast.makeText(context, "Đã thay thế $count vị trí", Toast.LENGTH_SHORT).show()
        }
      },
      onDismiss = { showFindReplaceDialog = false },
    )
  }

  if (showExportPdfDialog) {
    XlsxExportPdfDialog(
      sheetName = activeSheet.name,
      onExportSharePdf = { landscape ->
        showExportPdfDialog = false
        scope.launch {
          val pdfRes = withContext(Dispatchers.IO) {
            XlsxPdfExporter.exportSheetToPdfFile(
              context = context,
              workbook = workingWorkbook,
              sheetIndex = safeSheetIdx,
              landscape = landscape,
              showGridlines = showGridlines,
              baseFileName = activeFileName,
            )
          }
          pdfRes.onSuccess { pdfFile ->
            XlsxPdfExporter.sharePdfFile(context, pdfFile)
          }.onFailure { err ->
            Toast.makeText(
              context,
              "Không thể xuất PDF: ${err.localizedMessage ?: "Lỗi"}",
              Toast.LENGTH_LONG,
            ).show()
          }
        }
      },
      onPrintPdf = { landscape ->
        showExportPdfDialog = false
        XlsxPdfExporter.printSheet(
          context = context,
          workbook = workingWorkbook,
          sheetIndex = safeSheetIdx,
          landscape = landscape,
          showGridlines = showGridlines,
          jobName = "${activeFileName.removeSuffix(".xlsx")} - ${activeSheet.name}",
        )
      },
      onDismiss = { showExportPdfDialog = false },
    )
  }

  if (showUnsavedExitDialog) {
    XlsxUnsavedExitDialog(
      fileName = docTitle,
      onDismiss = { showUnsavedExitDialog = false },
      onSaveToXlsx = {
        showUnsavedExitDialog = false
        exitAfterSave = true
        performDirectSave(exitAfter = true)
      },
      onSaveSessionAndExit = {
        showUnsavedExitDialog = false
        scope.launch {
          persistWorkSessionNow(showToast = true)
          onBack()
        }
      },
      onDiscardAndExit = {
        showUnsavedExitDialog = false
        scope.launch {
          withContext(Dispatchers.IO) {
            XlsxWorkSessionManager.deleteSession(context.filesDir, sessionId)
          }
          onSessionsChanged()
          onBack()
        }
      },
    )
  }

  if (showConditionalFormatDialog) {
    XlsxConditionalFormattingDialog(
      selectionRange = selectionRange,
      onDismiss = { showConditionalFormatDialog = false },
      onApplyRule = { operator, thresholdText, fillHex, textHex ->
        showConditionalFormatDialog = false
        applyWorkbookMutation { wb ->
          XlsxEditEngine.applyConditionalFormattingRule(
            workbook = wb,
            sheetIndex = safeSheetIdx,
            range = selectionRange,
            operator = operator,
            valueText = thresholdText,
            fillColorHex = fillHex,
            textColorHex = textHex,
          )
        }
        Toast.makeText(
          context,
          "Đã áp dụng định dạng có điều kiện cho vùng ${selectionRange.toRefLabel()}",
          Toast.LENGTH_SHORT,
        ).show()
      },
    )
  }

  if (showCellNoteDialog) {
    XlsxCellNoteDialog(
      cellAddress = primaryCellAddr,
      initialNote = activeCellNote.orEmpty(),
      isEditMode = isEditMode,
      onDismiss = { showCellNoteDialog = false },
      onSaveNote = { newNote ->
        showCellNoteDialog = false
        applyWorkbookMutation { wb ->
          XlsxEditEngine.setCellNote(
            workbook = wb,
            sheetIndex = safeSheetIdx,
            row = selectionRange.startRow,
            col = selectionRange.startCol,
            noteText = newNote,
          )
        }
        Toast.makeText(
          context,
          if (newNote.isNullOrBlank()) "Đã xóa ghi chú ô $primaryCellAddr" else "Đã lưu ghi chú ô $primaryCellAddr",
          Toast.LENGTH_SHORT,
        ).show()
      },
    )
  }
}
