package com.example.ui.editors

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.example.data.util.XlsxEditEngine
import com.example.data.util.XlsxPcHtmlRenderer
import com.example.data.util.XlsxPcParser
import com.example.data.util.XlsxRange
import com.example.data.util.XlsxSurgicalWriter
import com.example.data.util.XlsxWorkSessionManager
import com.example.data.util.XlsxWorkbookDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val ExcelPcGreen = Color(0xFF185C37)
private const val MAX_UNDO_STEPS = 40

private data class WorkbookUndoEntry(
  val workbook: XlsxWorkbookDocument,
  val modifiedSheets: Set<Int>,
  val activeSheetIdx: Int,
)

/**
 * Unified PC-Layout Excel (.xlsx) Read-Only Viewer + Full Offline PC Edit Mode Screen:
 * - Always opens in Read-Only mode by default (zero accidental data changes, strict original Freeze Panes).
 * - Tapping the Pencil button (FAB or TopAppBar) smoothly activates PC Edit Mode WITHOUT reloading or losing scroll.
 * - Full PC editing suite: inline cell edit, live formulas (`fx`), Bold/Italic/Underline, font size, colors,
 *   alignments, wrap text, borders, merge/unmerge, number formats, insert/delete row/col, resize, freeze panes,
 *   sheet add/rename, and >= 30-step Undo/Redo.
 * - Automatic Work Session Auto-Save (`filesDir/excel_sessions/{sessionId}.json`) on 1.5s debounce, sheet switch,
 *   and `onPause()`/`onStop()`, plus 3-option Exit dialog.
 * - Surgical OOXML Round-Trip `.xlsx` Writer (Save As .xlsx via SAF or Overwrite Local with confirmation;
 *   Google Drive files are strictly read-only on Drive and only save local `.xlsx` copies or work sessions).
 */
@OptIn(ExperimentalMaterial3Api::class)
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

  // Working workbook & edit state
  var workingWorkbook by remember(workbook, sessionId) { mutableStateOf(workbook) }
  var modifiedSheetIndices by remember(workbook, sessionId) { mutableStateOf(initialModifiedSheets) }
  var isEditMode by remember(workbook, sessionId) { mutableStateOf(initialEditMode) }
  var hasUnsavedChanges by remember(workbook, sessionId) { mutableStateOf(initialModifiedSheets.isNotEmpty()) }
  var editRevision by remember(workbook, sessionId) { mutableIntStateOf(0) }
  var lastAutoSavedTimeText by remember(workbook, sessionId) { mutableStateOf<String?>(null) }
  var isSavingXlsx by remember { mutableStateOf(false) }

  // Undo / Redo stacks (>= 30 steps)
  val undoStack = remember(workbook, sessionId) { mutableStateListOf<WorkbookUndoEntry>() }
  val redoStack = remember(workbook, sessionId) { mutableStateListOf<WorkbookUndoEntry>() }

  // Active sheet & progressive row loading
  var activeSheetIdx by remember(workbook, sessionId) {
    mutableIntStateOf(initialActiveSheetIndex.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0)))
  }
  val safeSheetIdx = activeSheetIdx.coerceIn(0, (workingWorkbook.sheets.size - 1).coerceAtLeast(0))
  val activeSheet = workingWorkbook.sheets[safeSheetIdx]

  val loadedRowsBySheet = remember(workbook, sessionId) { mutableStateMapOf<Int, Int>() }
  val visibleRowLimit = loadedRowsBySheet[safeSheetIdx] ?: XlsxPcHtmlRenderer.initialVisibleRowsFor(activeSheet)

  // Selection & Formula bar state
  var selectionRange by remember(workbook, safeSheetIdx) { mutableStateOf(XlsxRange(0, 0, 0, 0)) }
  var rangeSelectMode by remember(workbook, safeSheetIdx) { mutableStateOf(false) }
  var selectedAddress by remember(workbook, safeSheetIdx) { mutableStateOf("A1") }
  var selectedFormula by remember(workbook, safeSheetIdx) { mutableStateOf("") }
  var selectedDisplay by remember(workbook, safeSheetIdx) { mutableStateOf("") }
  var formulaBarDraft by remember(workbook, safeSheetIdx) { mutableStateOf("") }

  // Tracked scroll coordinates per sheet (never reset when toggling Edit Mode)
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
  var showSaveOptionsDialog by remember { mutableStateOf(false) }
  var showOverwriteConfirmDialog by remember { mutableStateOf(false) }
  var showUnsavedExitDialog by remember { mutableStateOf(false) }
  var exitAfterSave by remember { mutableStateOf(false) }

  // Sync formula bar with selected cell whenever workbook or selection updates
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
  }

  LaunchedEffect(safeSheetIdx) {
    currentZoom = 1f
    targetZoomScale = 1f
    searchCurrentMatch = 0
    searchTotalMatches = 0
    rangeSelectMode = false
  }

  val isDriveLinked = document != null && (
    document.source == DocumentSource.GOOGLE_DRIVE ||
      document.source == DocumentSource.SHARED_LINK ||
      !document.driveFileId.isNullOrBlank()
    )

  val canOverwriteLocal = !isDriveLinked && (
    (document?.uriOrUrl?.startsWith("content://") == true) ||
      (originalXlsxFile != null && originalXlsxFile.exists())
    )

  val docTitle = document?.title ?: workingWorkbook.title

  // Helper: persist auto-save draft session snapshot on Dispatchers.IO
  suspend fun persistWorkSessionNow(showToast: Boolean = false) {
    if (!hasUnsavedChanges) return
    val snapshot = XlsxWorkSessionManager.createSessionSnapshot(
      sessionId = sessionId,
      docId = document?.id.orEmpty(),
      fileName = docTitle,
      sourceUri = document?.uriOrUrl ?: originalXlsxFile?.absolutePath ?: docTitle,
      localOfflinePath = document?.localOfflinePath ?: originalXlsxFile?.absolutePath,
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

  // Lifecycle Auto-Save on ON_PAUSE / ON_STOP so work is never lost if user switches apps
  DisposableEffect(lifecycleOwner, hasUnsavedChanges, editRevision, safeSheetIdx) {
    val observer = LifecycleEventObserver { _, event ->
      if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) && hasUnsavedChanges) {
        val snapshot = XlsxWorkSessionManager.createSessionSnapshot(
          sessionId = sessionId,
          docId = document?.id.orEmpty(),
          fileName = docTitle,
          sourceUri = document?.uriOrUrl ?: originalXlsxFile?.absolutePath ?: docTitle,
          localOfflinePath = document?.localOfflinePath ?: originalXlsxFile?.absolutePath,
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

  // Apply mutation with 40-step Undo stack
  fun applyWorkbookMutation(
    markSheetIdx: Int = safeSheetIdx,
    mutator: (XlsxWorkbookDocument) -> XlsxWorkbookDocument,
  ) {
    val next = runCatching { mutator(workingWorkbook) }.getOrElse { err ->
      Toast.makeText(context, "Không thể thực hiện thao tác: ${err.localizedMessage ?: "Lỗi"}", Toast.LENGTH_SHORT).show()
      return
    }
    if (undoStack.size >= MAX_UNDO_STEPS) undoStack.removeAt(0)
    undoStack.add(WorkbookUndoEntry(workingWorkbook, modifiedSheetIndices, safeSheetIdx))
    redoStack.clear()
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
    applyWorkbookMutation(safeSheetIdx) { wb ->
      XlsxEditEngine.editCell(wb, safeSheetIdx, r, c, newValue)
    }
  }

  // SAF CreateDocument launcher for "Lưu bản sao mới (Save As .xlsx)"
  val saveAsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    ),
  ) { targetUri: Uri? ->
    if (targetUri == null) {
      exitAfterSave = false
      return@rememberLauncherForActivityResult
    }
    scope.launch {
      isSavingXlsx = true
      val saveResult = withContext(Dispatchers.IO) {
        runCatching {
          val tmpOut = File(context.cacheDir, "xlsx_export_${System.currentTimeMillis()}.xlsx")
          try {
            XlsxSurgicalWriter.writeRoundTripToFile(
              originalXlsxFile = originalXlsxFile,
              workbook = workingWorkbook,
              modifiedSheetIndices = modifiedSheetIndices,
              targetFile = tmpOut,
            ).getOrThrow()
            context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
              FileInputStream(tmpOut).use { inp -> inp.copyTo(out) }
              out.flush()
            } ?: error("Không thể mở luồng ghi tệp được chọn.")
            XlsxWorkSessionManager.deleteSession(context.filesDir, sessionId)
          } finally {
            if (tmpOut.exists()) tmpOut.delete()
          }
        }
      }
      isSavingXlsx = false
      saveResult.onSuccess {
        hasUnsavedChanges = false
        modifiedSheetIndices = emptySet()
        onSessionsChanged()
        Toast.makeText(context, "Đã lưu file .xlsx chuẩn PC thành công!", Toast.LENGTH_LONG).show()
        if (exitAfterSave) {
          exitAfterSave = false
          onBack()
        }
      }.onFailure { err ->
        exitAfterSave = false
        Toast.makeText(
          context,
          "Lỗi khi lưu .xlsx: ${err.localizedMessage ?: "Vui lòng thử lại"}",
          Toast.LENGTH_LONG,
        ).show()
      }
    }
  }

  fun launchSaveAsPicker() {
    val cleanBase = docTitle
      .removeSuffix(".xlsx")
      .removeSuffix(".XLSX")
      .removeSuffix(".xls")
      .trim()
      .ifBlank { "Bang_tinh" }
    saveAsLauncher.launch("${cleanBase}_edited.xlsx")
  }

  fun performOverwriteOriginalLocal() {
    scope.launch {
      isSavingXlsx = true
      val res = withContext(Dispatchers.IO) {
        runCatching {
          val tmpOut = File(context.cacheDir, "xlsx_overwrite_${System.currentTimeMillis()}.xlsx")
          try {
            XlsxSurgicalWriter.writeRoundTripToFile(
              originalXlsxFile = originalXlsxFile,
              workbook = workingWorkbook,
              modifiedSheetIndices = modifiedSheetIndices,
              targetFile = tmpOut,
            ).getOrThrow()

            val uriStr = document?.uriOrUrl.orEmpty()
            var wroteExternal = false
            if (uriStr.startsWith("content://")) {
              val opened = runCatching {
                context.contentResolver.openOutputStream(Uri.parse(uriStr), "wt")?.use { out ->
                  FileInputStream(tmpOut).use { inp -> inp.copyTo(out) }
                  out.flush()
                  true
                } ?: false
              }.getOrDefault(false)
              wroteExternal = opened
              if (!opened) {
                error("NO_WRITE_PERMISSION")
              }
            }

            // Always sync local cache/offline copy as well so reopening immediately reflects saved data
            if (originalXlsxFile != null && originalXlsxFile.parentFile?.exists() == true) {
              tmpOut.copyTo(originalXlsxFile, overwrite = true)
            } else if (!wroteExternal) {
              error("Không tìm thấy tệp gốc để ghi đè.")
            }

            XlsxWorkSessionManager.deleteSession(context.filesDir, sessionId)
          } finally {
            if (tmpOut.exists()) tmpOut.delete()
          }
        }
      }
      isSavingXlsx = false
      res.onSuccess {
        hasUnsavedChanges = false
        modifiedSheetIndices = emptySet()
        onSessionsChanged()
        Toast.makeText(context, "Đã lưu đè tệp gốc .xlsx thành công!", Toast.LENGTH_LONG).show()
        if (exitAfterSave) {
          exitAfterSave = false
          onBack()
        }
      }.onFailure { err ->
        if (err.message == "NO_WRITE_PERMISSION") {
          Toast.makeText(
            context,
            "Hệ thống không cấp quyền ghi đè tệp gốc — hãy chọn vị trí Lưu bản sao mới (.xlsx).",
            Toast.LENGTH_LONG,
          ).show()
          launchSaveAsPicker()
        } else {
          exitAfterSave = false
          Toast.makeText(
            context,
            "Không thể ghi đè tệp gốc: ${err.localizedMessage ?: "Lỗi"}",
            Toast.LENGTH_LONG,
          ).show()
        }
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

  // Active cell style for Edit Toolbar state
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
            // Undo / Redo (>= 30 steps)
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
            // Save menu (.xlsx / Session)
            IconButton(
              onClick = { showSaveOptionsDialog = true },
              enabled = !isSavingXlsx,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_edit_save_btn"),
            ) {
              Icon(Icons.Rounded.Save, contentDescription = "Lưu bảng tính .xlsx")
            }
            // Switch smoothly back to Read-Only preview (preserves scroll & unsaved edits)
            IconButton(
              onClick = {
                isEditMode = false
                rangeSelectMode = false
              },
              modifier = Modifier.size(40.dp).testTag("xlsx_pc_view_only_btn"),
            ) {
              Icon(Icons.Rounded.Visibility, contentDescription = "Chế độ chỉ đọc")
            }
          } else {
            // Search in active sheet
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

            if (isDriveLinked && onRefreshFromDrive != null) {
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

            // Pencil Edit button in TopAppBar (smoothly toggles Edit Mode without reload!)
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

      // 2. PC Excel Formatting & Structure Toolbar (visible only in Edit Mode)
      AnimatedVisibility(visible = isEditMode) {
        Column {
          XlsxPcEditToolbar(
            activeStyle = activeStyle,
            selectionRange = selectionRange,
            rangeSelectMode = rangeSelectMode,
            isMergedInSelection = isMergedInSelection,
            hasFrozenPanes = activeSheet.frozenRows > 0 || activeSheet.frozenCols > 0,
            onToggleRangeSelectMode = {
              rangeSelectMode = !rangeSelectMode
              Toast.makeText(
                context,
                if (rangeSelectMode) "Chạm ô thứ 2 để chọn vùng (ví dụ B2:D6)" else "Đã tắt chế độ chọn vùng",
                Toast.LENGTH_SHORT,
              ).show()
            },
            onToggleBold = {
              val nextBold = !activeStyle.isBold
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(isBold = nextBold) } }
            },
            onToggleItalic = {
              val nextItalic = !activeStyle.isItalic
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(isItalic = nextItalic) } }
            },
            onToggleUnderline = {
              val nextUnderline = !activeStyle.isUnderline
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(isUnderline = nextUnderline) } }
            },
            onSetFontSize = { pt ->
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(fontSizePt = pt) } }
            },
            onSetTextColor = { hex ->
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(textColorHex = hex) } }
            },
            onSetFillColor = { hex ->
              applyWorkbookMutation { XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s -> s.copy(fillColorHex = hex) } }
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
            onApplyBorderPreset = { preset ->
              applyWorkbookMutation { XlsxEditEngine.applyBordersToRange(it, safeSheetIdx, selectionRange, preset) }
            },
            onToggleMerge = {
              if (selectionRange.isSingleCell && !isMergedInSelection) {
                Toast.makeText(context, "Hãy chọn ít nhất 2 ô để gộp ô (dùng nút Chọn vùng hoặc nhấn giữ ô)", Toast.LENGTH_SHORT).show()
              } else {
                applyWorkbookMutation { XlsxEditEngine.toggleMergeRange(it, safeSheetIdx, selectionRange) }
              }
            },
            onApplyNumberFormat = { preset ->
              applyWorkbookMutation {
                XlsxEditEngine.applyStyleToRange(it, safeSheetIdx, selectionRange) { s ->
                  s.copy(numFmtId = preset.numFmtId, formatCode = preset.formatCode)
                }
              }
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
            onOpenResizeDialog = { showResizeDialog = true },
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
            onClearRange = {
              applyWorkbookMutation { XlsxEditEngine.clearRangeContents(it, safeSheetIdx, selectionRange) }
            },
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
      }

      // 3. PC Excel Formula Bar (fx) — Read-Only or Editable depending on isEditMode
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
          // Active cell / range coordinate box (e.g. C12 or B2:D6)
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

          // fx button (opens function picker in Edit Mode)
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
            // Editable Formula / Cell Input Bar
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, ExcelPcGreen.copy(alpha = 0.65f)),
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
                  onValueChange = { formulaBarDraft = it },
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

            // Commit checkmark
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
            // Read-Only Formula Display + Copy Button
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

      // 4. Main 100% Offline PC-Layout Spreadsheet Stage + Floating Pencil FAB in Read-Only mode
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
          selectionRange = selectionRange,
          rangeSelectMode = rangeSelectMode,
          initialScrollX = lastScrollX,
          initialScrollY = lastScrollY,
          modifier = Modifier.fillMaxSize(),
          onCellSelected = { addr, formula, display ->
            selectedAddress = addr
            selectedFormula = formula
            selectedDisplay = display
          },
          onRangeSelected = { rng ->
            selectionRange = rng
          },
          onCellEdited = { r, c, value ->
            commitCellEdit(r, c, value)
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

        // Floating Pencil FAB in Read-Only mode for 1-tap transition to PC Edit Mode (matching Word)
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

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // 5. Bottom PC Excel Sheet Tabs Bar (+ Add Sheet & Rename in Edit Mode) + Zoom Controls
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
          // Add Sheet (+) in Edit Mode
          if (isEditMode) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = ExcelPcGreen.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, ExcelPcGreen),
              modifier = Modifier
                .size(34.dp)
                .clickable {
                  val (updatedWb, newIdx) = XlsxEditEngine.addSheet(workingWorkbook)
                  if (undoStack.size >= MAX_UNDO_STEPS) undoStack.removeAt(0)
                  undoStack.add(WorkbookUndoEntry(workingWorkbook, modifiedSheetIndices, safeSheetIdx))
                  redoStack.clear()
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
              Surface(
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                border = if (selected) BorderStroke(1.dp, ExcelPcGreen) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                  .clickable {
                    if (selected && isEditMode) {
                      showRenameSheetDialog = true
                    } else if (!selected) {
                      if (hasUnsavedChanges) {
                        scope.launch { persistWorkSessionNow(showToast = false) }
                      }
                      activeSheetIdx = idx
                    }
                  }
                  .testTag("xlsx_pc_sheet_tab_$idx"),
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(if (selected) 3.dp else 0.dp)
                      .background(ExcelPcGreen),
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

          // Compact - / 100% / + zoom controls (50% .. 250%)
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
    XlsxFormulaFunctionPickerDialog(
      selectionRange = selectionRange,
      onDismiss = { showFunctionPicker = false },
      onInsertFormula = { formula ->
        showFunctionPicker = false
        formulaBarDraft = formula
        commitCellEdit(selectionRange.startRow, selectionRange.startCol, formula)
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

  if (showSaveOptionsDialog) {
    XlsxSaveOptionsDialog(
      fileName = docTitle,
      isDriveSource = isDriveLinked,
      canOverwriteLocal = canOverwriteLocal,
      onDismiss = {
        showSaveOptionsDialog = false
        exitAfterSave = false
      },
      onSaveAsNewXlsx = {
        showSaveOptionsDialog = false
        launchSaveAsPicker()
      },
      onOverwriteOriginalLocal = {
        showSaveOptionsDialog = false
        showOverwriteConfirmDialog = true
      },
      onSaveWorkSessionOnly = {
        showSaveOptionsDialog = false
        scope.launch {
          persistWorkSessionNow(showToast = true)
          if (exitAfterSave) {
            exitAfterSave = false
            onBack()
          }
        }
      },
    )
  }

  if (showOverwriteConfirmDialog) {
    XlsxOverwriteConfirmDialog(
      fileName = docTitle,
      onDismiss = {
        showOverwriteConfirmDialog = false
        exitAfterSave = false
      },
      onConfirmOverwrite = {
        showOverwriteConfirmDialog = false
        performOverwriteOriginalLocal()
      },
    )
  }

  if (showUnsavedExitDialog) {
    XlsxUnsavedExitDialog(
      fileName = docTitle,
      onDismiss = { showUnsavedExitDialog = false },
      onSaveToXlsx = {
        showUnsavedExitDialog = false
        exitAfterSave = true
        showSaveOptionsDialog = true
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
}
