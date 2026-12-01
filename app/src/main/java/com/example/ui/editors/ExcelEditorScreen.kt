package com.example.ui.editors

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BorderAll
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.ViewHeadline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WrapText
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentSource
import com.example.data.model.OfficeDocument
import com.example.data.util.CellNumberFormat
import com.example.data.util.CellStyleData
import com.example.data.util.FormulaEvaluator
import com.example.data.util.LegacyOfficeReader
import com.example.data.util.OfficeXmlCodec
import com.example.data.util.SharedLinkParser
import com.example.data.util.SpreadsheetModel
import com.example.data.util.WorksheetData
import com.example.data.util.XlsxParseResult
import com.example.data.util.XlsxPcParser
import com.example.data.util.XlsxWorkSession
import com.example.data.util.XlsxWorkSessionManager
import com.example.data.util.XlsxWorkbookDocument
import com.example.ui.theme.DocBlue
import com.example.ui.theme.PdfRed
import com.example.ui.theme.SheetGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val EXCEL_HEADER_GREEN = 0xFF185C37

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExcelEditorScreen(
  docId: String,
  autoResumeSession: Boolean = false,
  loadDocument: suspend (String) -> OfficeDocument?,
  onBack: () -> Unit,
  onSaveDocument: (OfficeDocument, SpreadsheetModel) -> Unit,
  onSaveDocumentAndWait: (suspend (OfficeDocument, SpreadsheetModel) -> Result<OfficeDocument>)? = null,
  onRename: (OfficeDocument) -> Unit,
  onShare: (OfficeDocument) -> Unit,
  onOpenGoogleSheetLink: () -> Unit = {},
  onOpenSourceWebUrl: (url: String, title: String, driveFileId: String?) -> Unit = { _, _, _ -> },
  onSyncToGoogleSheet: ((OfficeDocument, SpreadsheetModel) -> Unit)? = null,
  onRefreshFromDrive: (suspend (OfficeDocument) -> Result<OfficeDocument>)? = null,
  onRequestGoogleSignIn: () -> Unit = {},
  onSessionsChanged: () -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var document by remember(docId) { mutableStateOf<OfficeDocument?>(null) }
  var isLoading by remember(docId) { mutableStateOf(true) }
  var isRefreshingFromDrive by remember(docId) { mutableStateOf(false) }
  var reloadTrigger by remember(docId) { mutableIntStateOf(0) }
  var isDirty by remember(docId) { mutableStateOf(false) }
  var hasSavedEditsPendingReload by remember(docId) { mutableStateOf(false) }

  // PC-Layout .xlsx viewer & session states
  var pcWorkbook by remember(docId) { mutableStateOf<XlsxWorkbookDocument?>(null) }
  var originalXlsxFile by remember(docId) { mutableStateOf<File?>(null) }
  var activeSessionId by remember(docId) { mutableStateOf("") }
  var pendingDraftSession by remember(docId) { mutableStateOf<XlsxWorkSession?>(null) }
  var restoredModifiedSheets by remember(docId) { mutableStateOf<Set<Int>>(emptySet()) }
  var restoredActiveSheetIdx by remember(docId) { mutableIntStateOf(0) }
  var restoredScrollX by remember(docId) { mutableIntStateOf(0) }
  var restoredScrollY by remember(docId) { mutableIntStateOf(0) }
  var startPcInEditMode by remember(docId) { mutableStateOf(false) }
  var isPcEditMode by rememberSaveable(docId) { mutableStateOf(false) }
  var showLegacyXlsDialog by remember(docId) { mutableStateOf(false) }
  var invalidOrHtmlError by remember(docId) { mutableStateOf<Pair<String, Boolean>?>(null) }

  // Multi-sheet workbook state (starts empty until loaded; never injects fake rows)
  var sheets by remember(docId) {
    mutableStateOf(listOf(WorksheetData(name = "Sheet1", rows = listOf(listOf("")))))
  }
  var activeSheetIndex by remember(docId) { mutableIntStateOf(0) }

  // Undo / Redo snapshots of the full workbook
  val undoStack = remember(docId) { mutableStateListOf<List<WorksheetData>>() }
  val redoStack = remember(docId) { mutableStateListOf<List<WorksheetData>>() }

  val currentSheet = sheets.getOrElse(activeSheetIndex) { sheets.first() }
  val rows = currentSheet.rows
  val styles = currentSheet.styles
  val colWidthsDp = currentSheet.colWidthsDp
  val rowHeightsDp = currentSheet.rowHeightsDp
  val colCount = (rows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)

  var selectedRow by remember { mutableIntStateOf(0) }
  var selectedCol by remember { mutableIntStateOf(0) }
  var selectionRange by remember { mutableStateOf(ExcelCellRange(0, 0, 0, 0)) }
  var rangeSelectionMode by remember { mutableStateOf(false) }
  var formulaDraft by remember { mutableStateOf("") }
  var clipboardValue by remember { mutableStateOf("") }

  var selectedTab by remember { mutableStateOf("Home") }
  var isRibbonExpanded by remember { mutableStateOf(true) }
  var showGridlines by remember { mutableStateOf(true) }
  var showHeadings by remember { mutableStateOf(true) }
  var freezeTopRow by remember { mutableStateOf(false) }
  var freezeFirstColumn by remember { mutableStateOf(false) }
  var showFormulas by remember { mutableStateOf(false) }
  var showChartPanel by remember { mutableStateOf(false) }
  var showFilterBar by remember { mutableStateOf(false) }
  var filterQuery by remember { mutableStateOf("") }
  var conditionalHighlight by remember { mutableStateOf(false) }
  var isSheetProtected by remember { mutableStateOf(false) }
  var zoomScale by remember { mutableFloatStateOf(1.0f) }

  // Dialogs
  var showCommentDialog by remember { mutableStateOf(false) }
  var showFontPicker by remember { mutableStateOf(false) }
  var showFunctionPicker by remember { mutableStateOf(false) }
  var showFindReplace by remember { mutableStateOf(false) }
  var renameSheetIndex by remember { mutableStateOf<Int?>(null) }
  var inlineEditCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  // Draw ink state
  var isDrawMode by remember { mutableStateOf(false) }
  var isHighlighter by remember { mutableStateOf(false) }
  var penColor by remember { mutableStateOf(SheetGreen) }
  var strokeWidthPx by remember { mutableFloatStateOf(10f) }
  val inkStrokes = remember { mutableStateListOf<InkStroke>() }

  LaunchedEffect(docId, reloadTrigger) {
    isLoading = true
    invalidOrHtmlError = null
    val doc = loadDocument(docId)
    document = doc

    val loadedFile = doc?.localOfflinePath?.let { File(it) }?.takeIf { it.exists() }
    originalXlsxFile = loadedFile
    val computedSessionId = XlsxWorkSessionManager.computeSessionId(
      sourceUri = doc?.uriOrUrl ?: loadedFile?.absolutePath ?: docId,
      fileName = doc?.title ?: loadedFile?.name ?: "Excel.xlsx",
    )
    activeSessionId = computedSessionId

    val (pcParseResult, loadedModel, foundDraft) = withContext(Dispatchers.IO) {
      val draft = XlsxWorkSessionManager.loadSession(context.filesDir, computedSessionId)
      if (loadedFile != null && loadedFile.exists()) {
        val nameLower = ((doc?.title ?: "") + " " + loadedFile.name).lowercase()
        when {
          nameLower.endsWith(".csv") || nameLower.endsWith(".tsv") -> {
            Triple(null, OfficeXmlCodec.readCsv(loadedFile), null)
          }
          else -> {
            val parsed = XlsxPcParser.parseXlsxFile(loadedFile, doc?.title ?: loadedFile.name)
            val editModel = when (parsed) {
              is XlsxParseResult.LegacyXls -> LegacyOfficeReader.readLegacyXlsFile(loadedFile)
              is XlsxParseResult.Success -> SpreadsheetModel(sheetName = "Sheet1", rows = listOf(listOf("")))
              else -> SpreadsheetModel(sheetName = "Sheet1", rows = listOf(listOf("")))
            }
            Triple(parsed, editModel, if (parsed is XlsxParseResult.Success) draft else null)
          }
        }
      } else {
        Triple(null, SpreadsheetModel(sheetName = "Sheet1", rows = listOf(listOf(""))), null)
      }
    }

    when (pcParseResult) {
      is XlsxParseResult.Success -> {
        invalidOrHtmlError = null
        if (foundDraft != null && autoResumeSession && reloadTrigger == 0) {
          val (restoredWb, modSet) = XlsxWorkSessionManager.restoreWorkbook(foundDraft, pcParseResult.workbook)
          pcWorkbook = restoredWb
          restoredModifiedSheets = modSet
          restoredActiveSheetIdx = foundDraft.activeSheetIndex
          restoredScrollX = foundDraft.scrollX
          restoredScrollY = foundDraft.scrollY
          startPcInEditMode = true
          pendingDraftSession = null
        } else {
          pcWorkbook = pcParseResult.workbook
          restoredModifiedSheets = emptySet()
          restoredActiveSheetIdx = 0
          restoredScrollX = 0
          restoredScrollY = 0
          startPcInEditMode = false
          pendingDraftSession = if (reloadTrigger == 0) foundDraft else null
        }
        isPcEditMode = false
      }
      is XlsxParseResult.LegacyXls -> {
        pcWorkbook = null
        pendingDraftSession = null
        showLegacyXlsDialog = true
        isPcEditMode = true
      }
      is XlsxParseResult.InvalidOrHtml -> {
        pcWorkbook = null
        pendingDraftSession = null
        invalidOrHtmlError = pcParseResult.message to pcParseResult.looksLikeHtml
      }
      is XlsxParseResult.Error -> {
        pcWorkbook = null
        pendingDraftSession = null
        invalidOrHtmlError = pcParseResult.message to false
      }
      null -> {
        pcWorkbook = null
        pendingDraftSession = null
        isPcEditMode = true
      }
    }

    // Preserve exact original sheet dimensions without adding or omitting rows/columns
    val allSheets = loadedModel.allWorksheets().map { ws ->
      val actualRows = ws.rows.ifEmpty { listOf(listOf("")) }
      val actualCols = (actualRows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
      val normalized = actualRows.map { r ->
        if (r.size == actualCols) r else List(actualCols) { c -> r.getOrElse(c) { "" } }
      }
      ws.copy(rows = normalized)
    }
    sheets = allSheets
    activeSheetIndex = loadedModel.activeSheetIndex.coerceIn(0, allSheets.lastIndex)
    selectedRow = 0
    selectedCol = 0
    selectionRange = ExcelCellRange(0, 0, 0, 0)
    formulaDraft = allSheets[activeSheetIndex].rows.getOrNull(0)?.getOrNull(0).orEmpty()
    undoStack.clear()
    redoStack.clear()
    isDirty = false
    hasSavedEditsPendingReload = false
    isLoading = false
  }

  fun pushUndoSnapshot() {
    if (undoStack.size >= 30) undoStack.removeAt(0)
    undoStack.add(sheets)
    redoStack.clear()
  }

  fun updateCurrentSheet(recordUndo: Boolean = true, transform: (WorksheetData) -> WorksheetData) {
    if (isSheetProtected) {
      statusToast = "Trang tính đang khóa bảo vệ — tắt Khóa ở tab Review để sửa."
      return
    }
    if (recordUndo) pushUndoSnapshot()
    isDirty = true
    sheets = sheets.mapIndexed { idx, ws ->
      if (idx == activeSheetIndex) transform(ws) else ws
    }
  }

  fun buildWorkbookModel(): SpreadsheetModel {
    val active = sheets.getOrElse(activeSheetIndex) { sheets.first() }
    return SpreadsheetModel(
      sheetName = active.name,
      rows = active.rows,
      styles = active.styles,
      sheets = sheets,
      activeSheetIndex = activeSheetIndex,
    )
  }

  fun selectCell(r: Int, c: Int) {
    val safeR = r.coerceIn(0, rows.lastIndex)
    val safeC = c.coerceIn(0, colCount - 1)
    if (rangeSelectionMode) {
      selectionRange = ExcelCellRange(selectionRange.startRow, selectionRange.startCol, safeR, safeC)
    } else {
      selectedRow = safeR
      selectedCol = safeC
      selectionRange = ExcelCellRange(safeR, safeC, safeR, safeC)
      formulaDraft = rows.getOrNull(safeR)?.getOrNull(safeC).orEmpty()
    }
  }

  fun extendRangeTo(r: Int, c: Int) {
    val safeR = r.coerceIn(0, rows.lastIndex)
    val safeC = c.coerceIn(0, colCount - 1)
    selectionRange = ExcelCellRange(selectedRow, selectedCol, safeR, safeC)
    statusToast = "Đã chọn vùng ${selectionRange.toRefLabel()}"
  }

  fun commitCellValue(r: Int, c: Int, value: String) {
    updateCurrentSheet { ws ->
      val nextRows = ws.rows.map { it.toMutableList() }.toMutableList()
      while (nextRows.size <= r) nextRows.add(MutableList(colCount) { "" })
      while (nextRows[r].size <= c) nextRows[r].add("")
      nextRows[r][c] = value
      ws.copy(rows = nextRows)
    }
    if (r == selectedRow && c == selectedCol) {
      formulaDraft = value
    }
  }

  fun updateStyleOnSelection(transform: (CellStyleData) -> CellStyleData) {
    updateCurrentSheet { ws ->
      val nextStyles = ws.styles.toMutableMap()
      for (r in selectionRange.minRow..selectionRange.maxRow) {
        for (c in selectionRange.minCol..selectionRange.maxCol) {
          val cur = nextStyles[r to c] ?: CellStyleData()
          nextStyles[r to c] = transform(cur)
        }
      }
      ws.copy(styles = nextStyles)
    }
  }

  fun performUndo() {
    if (undoStack.isEmpty()) return
    redoStack.add(sheets)
    val prev = undoStack.removeAt(undoStack.lastIndex)
    sheets = prev
    isDirty = true
    activeSheetIndex = activeSheetIndex.coerceIn(0, prev.lastIndex)
    formulaDraft = prev[activeSheetIndex].rows.getOrNull(selectedRow)?.getOrNull(selectedCol).orEmpty()
    statusToast = "Đã hoàn tác"
  }

  fun performRedo() {
    if (redoStack.isEmpty()) return
    undoStack.add(sheets)
    val next = redoStack.removeAt(redoStack.lastIndex)
    sheets = next
    isDirty = true
    activeSheetIndex = activeSheetIndex.coerceIn(0, next.lastIndex)
    formulaDraft = next[activeSheetIndex].rows.getOrNull(selectedRow)?.getOrNull(selectedCol).orEmpty()
    statusToast = "Đã làm lại"
  }

  fun insertQuickAggregate(funcName: String) {
    val formula = if (!selectionRange.isSingleCell()) {
      "=$funcName(${selectionRange.toRefLabel()})"
    } else {
      val colLetter = FormulaEvaluator.colIndexToLetter(selectedCol)
      val endRow = (selectedRow).coerceAtLeast(1)
      "=$funcName(${colLetter}2:${colLetter}${endRow})"
    }
    commitCellValue(selectedRow, selectedCol, formula)
    statusToast = "Đã chèn $formula vào ${FormulaEvaluator.colIndexToLetter(selectedCol)}${selectedRow + 1}"
  }

  fun sortBySelectedColumn(ascending: Boolean) {
    if (rows.size <= 2) return
    updateCurrentSheet { ws ->
      val header = ws.rows.first()
      val nonEmptyBody = ws.rows.drop(1).filter { row -> row.any { it.isNotBlank() } }
      val emptyTail = ws.rows.drop(1).filter { row -> row.all { it.isBlank() } }
      val sorted = nonEmptyBody.sortedWith { a, b ->
        val va = a.getOrNull(selectedCol).orEmpty()
        val vb = b.getOrNull(selectedCol).orEmpty()
        val na = va.toDoubleOrNull()
        val nb = vb.toDoubleOrNull()
        val cmp = if (na != null && nb != null) na.compareTo(nb) else va.compareTo(vb, ignoreCase = true)
        if (ascending) cmp else -cmp
      }
      ws.copy(rows = listOf(header) + sorted + emptyTail)
    }
    statusToast = if (ascending) "Đã sắp xếp cột ${FormulaEvaluator.colIndexToLetter(selectedCol)} A → Z" else "Đã sắp xếp cột ${FormulaEvaluator.colIndexToLetter(selectedCol)} Z → A"
  }

  val visibleRowIndices = remember(rows, filterQuery) {
    if (filterQuery.isBlank()) {
      rows.indices.toList()
    } else {
      buildList {
        if (rows.isNotEmpty()) add(0)
        for (r in 1 until rows.size) {
          if (rows[r].any { it.contains(filterQuery, ignoreCase = true) }) add(r)
        }
      }
    }
  }

  val activeStyle = styles[selectedRow to selectedCol] ?: CellStyleData()
  val rangeStats = remember(rows, selectionRange) { computeRangeStats(rows, selectionRange) }
  val isFromGoogleSheet = remember(document) {
    val d = document
    d != null && (d.source == DocumentSource.SHARED_LINK || SharedLinkParser.isGoogleSheetUrl(d.uriOrUrl))
  }

  val excelTabs = remember {
    listOf("File", "Home", "Insert", "Page Layout", "Formulas", "Data", "Review", "View", "Draw")
  }

  // Loading indicator while decoding .xlsx on Dispatchers.IO
  if (isLoading) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(horizontal = 32.dp),
      ) {
        CircularProgressIndicator(color = Color(EXCEL_HEADER_GREEN))
        Text(
          text = "Đang giải mã bảng tính Excel chuẩn PC...",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        LinearProgressIndicator(
          color = Color(EXCEL_HEADER_GREEN),
          modifier = Modifier.fillMaxWidth(0.65f),
        )
      }
    }
    return
  }

  // Friendly Vietnamese error screen when ZIP magic check failed or Google Drive returned HTML
  invalidOrHtmlError?.let { (errMsg, looksLikeHtml) ->
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(document?.title ?: "Excel", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
            }
          },
        )
      },
    ) { pad ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(pad)
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(48.dp),
          )
          Text(
            text = if (looksLikeHtml) "Không thể tải tệp Excel từ Google Drive" else "Không thể đọc tệp Excel",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
          Text(
            text = errMsg,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (looksLikeHtml) {
              Button(onClick = onRequestGoogleSignIn) {
                Text("Đăng nhập Google")
              }
            }
            val curDoc = document
            if (curDoc != null && onRefreshFromDrive != null && (!curDoc.driveFileId.isNullOrBlank() || SharedLinkParser.isTrustedWebViewUrl(curDoc.uriOrUrl))) {
              OutlinedButton(
                onClick = {
                  scope.launch {
                    isRefreshingFromDrive = true
                    val res = onRefreshFromDrive(curDoc)
                    isRefreshingFromDrive = false
                    if (res.isSuccess) {
                      reloadTrigger += 1
                    }
                  }
                },
              ) {
                Text("Thử tải lại")
              }
            }
          }
          val curDoc = document
          if (curDoc != null && SharedLinkParser.isTrustedWebViewUrl(curDoc.uriOrUrl)) {
            TextButton(
              onClick = { onOpenSourceWebUrl(curDoc.uriOrUrl, curDoc.title, curDoc.driveFileId) },
            ) {
              Text("Mở bằng trình xem Web")
            }
          }
        }
      }
    }
    return
  }

  // Polite Vietnamese notice for legacy binary .xls (Excel 97–2003) files
  if (showLegacyXlsDialog) {
    AlertDialog(
      onDismissRequest = { showLegacyXlsDialog = false },
      title = { Text("Định dạng Excel cũ (.xls)") },
      text = {
        Text(
          "Tệp \"${document?.title.orEmpty()}\" thuộc định dạng nhị phân cũ (Excel 97–2003). " +
            "Để hiển thị đầy đủ bố cục, màu nền, viền ô, đóng băng hàng/cột và công thức như bản PC, bạn hãy mở tệp trên máy tính hoặc Google Sheets rồi lưu lại thành định dạng .xlsx.\n\n" +
            "Bạn vẫn có thể xem nhanh dữ liệu văn bản đã trích xuất ngay trong Edu Office."
        )
      },
      confirmButton = {
        Button(
          onClick = { showLegacyXlsDialog = false },
          modifier = Modifier.testTag("legacy_xls_continue_btn"),
        ) {
          Text("Xem nội dung trích xuất")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showLegacyXlsDialog = false
            onBack()
          },
          modifier = Modifier.testTag("legacy_xls_back_btn"),
        ) {
          Text("Quay lại")
        }
      },
    )
  }

  // Unified PC-Layout .xlsx Read-Only Viewer + Smooth Pencil PC Edit Mode
  val activePcWorkbook = pcWorkbook
  if (activePcWorkbook != null && activePcWorkbook.sheets.isNotEmpty() && !isPcEditMode) {
    val curDoc = document
    XlsxPcViewerScreen(
      document = curDoc,
      workbook = activePcWorkbook,
      originalXlsxFile = originalXlsxFile,
      sessionId = activeSessionId,
      initialModifiedSheets = restoredModifiedSheets,
      initialActiveSheetIndex = restoredActiveSheetIdx,
      initialScrollX = restoredScrollX,
      initialScrollY = restoredScrollY,
      initialEditMode = startPcInEditMode,
      isRefreshingFromDrive = isRefreshingFromDrive,
      onRefreshFromDrive = if (curDoc != null && onRefreshFromDrive != null) {
        {
          scope.launch {
            isRefreshingFromDrive = true
            val res = onRefreshFromDrive(curDoc)
            isRefreshingFromDrive = false
            if (res.isSuccess) {
              reloadTrigger += 1
            }
          }
        }
      } else null,
      onOpenDriveOrSheetLink = onOpenGoogleSheetLink,
      onSessionsChanged = onSessionsChanged,
      onBack = onBack,
      onShare = onShare,
    )

    pendingDraftSession?.let { draft ->
      XlsxRestoreSessionDialog(
        fileName = draft.fileName,
        lastEditedMillis = draft.lastEditedMillis,
        onResumeSession = {
          val (restoredWb, modSet) = XlsxWorkSessionManager.restoreWorkbook(draft, activePcWorkbook)
          pendingDraftSession = null
          restoredModifiedSheets = modSet
          restoredActiveSheetIdx = draft.activeSheetIndex
          restoredScrollX = draft.scrollX
          restoredScrollY = draft.scrollY
          startPcInEditMode = true
          pcWorkbook = restoredWb
        },
        onOpenOriginalDiscardDraft = {
          pendingDraftSession = null
          scope.launch {
            withContext(Dispatchers.IO) {
              XlsxWorkSessionManager.deleteSession(context.filesDir, draft.sessionId)
            }
            onSessionsChanged()
          }
        },
      )
    }
    return
  }

  fun saveLocalCopy() {
    val curDoc = document ?: return
    val model = buildWorkbookModel()
    if (onSaveDocumentAndWait != null) {
      scope.launch {
        onSaveDocumentAndWait(curDoc, model).onSuccess { saved ->
          document = saved
          isDirty = false
          hasSavedEditsPendingReload = true
          statusToast = "Đã lưu bản sao bảng tính Excel"
        }
      }
    } else {
      onSaveDocument(curDoc, model)
      isDirty = false
      hasSavedEditsPendingReload = true
      statusToast = "Đã lưu bản sao bảng tính Excel"
    }
  }

  fun switchBackToPcViewer() {
    val curDoc = document
    if (isDirty && curDoc != null) {
      val model = buildWorkbookModel()
      scope.launch {
        if (onSaveDocumentAndWait != null) {
          onSaveDocumentAndWait(curDoc, model).onSuccess { saved ->
            document = saved
          }
        } else {
          onSaveDocument(curDoc, model)
        }
        isDirty = false
        hasSavedEditsPendingReload = false
        reloadTrigger += 1
        isPcEditMode = false
      }
    } else if (hasSavedEditsPendingReload) {
      hasSavedEditsPendingReload = false
      reloadTrigger += 1
      isPcEditMode = false
    } else {
      isPcEditMode = false
    }
  }

  BackHandler(enabled = activePcWorkbook != null && isPcEditMode) {
    switchBackToPcViewer()
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = Color(EXCEL_HEADER_GREEN),
          titleContentColor = Color.White,
          navigationIconContentColor = Color.White,
          actionIconContentColor = Color.White,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("excel_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
          }
        },
        title = {
          Column {
            Text(
              text = document?.title ?: "Excel",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = buildString {
                append(if (isFromGoogleSheet) "Google Sheet • " else "Excel (.xlsx) • ")
                append(if (isDirty) "Chưa lưu" else "Đã lưu")
                append(" • ${currentSheet.name}")
                if (isSheetProtected) append(" • Khóa")
              },
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.86f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          if (pcWorkbook != null) {
            IconButton(
              onClick = { switchBackToPcViewer() },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("excel_switch_to_pc_viewer"),
            ) {
              Icon(Icons.Rounded.Visibility, contentDescription = "Xem chuẩn Excel PC")
            }
          }
          IconButton(
            onClick = { performUndo() },
            enabled = undoStack.isNotEmpty(),
            modifier = Modifier.size(40.dp).testTag("excel_undo_button"),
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
            modifier = Modifier.size(40.dp).testTag("excel_redo_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.Redo,
              contentDescription = "Làm lại",
              tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f),
            )
          }
          IconButton(
            onClick = { showFindReplace = true },
            modifier = Modifier.size(40.dp).testTag("excel_find_button"),
          ) {
            Icon(Icons.Rounded.FindReplace, contentDescription = "Tìm và thay thế")
          }
          IconButton(
            onClick = { saveLocalCopy() },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("excel_save_button"),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = "Lưu Excel")
          }
        },
      )
    },
    containerColor = Color(0xFFF1F5F9),
  ) { innerPadding ->
    if (isLoading) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator(color = SheetGreen)
          Spacer(modifier = Modifier.height(10.dp))
          Text("Đang mở trang tính Excel PC...", style = MaterialTheme.typography.bodyMedium)
        }
      }
      return@Scaffold
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      // 1. PC Office Ribbon Tab Bar
      OfficeRibbonTabBar(
        tabs = excelTabs,
        selectedTab = selectedTab,
        accentColor = SheetGreen,
        isRibbonExpanded = isRibbonExpanded,
        onToggleRibbonExpanded = { isRibbonExpanded = !isRibbonExpanded },
        onSelectTab = { tab ->
          if (selectedTab == tab && isRibbonExpanded) {
            isRibbonExpanded = false
          } else {
            selectedTab = tab
            isRibbonExpanded = true
            if (tab != "Draw") isDrawMode = false
          }
        },
      )

      // 2. PC Ribbon Content
      if (isRibbonExpanded) {
        when (selectedTab) {
          "File" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Tệp & Lưu trữ", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Lưu (.xlsx)",
                  icon = Icons.Rounded.Save,
                  selected = true,
                  accentColor = SheetGreen,
                  onClick = { saveLocalCopy() },
                )
                CompactRibbonToolButton(
                  label = "Đổi tên",
                  icon = Icons.Rounded.Edit,
                  accentColor = SheetGreen,
                  onClick = { document?.let(onRename) },
                )
                CompactRibbonToolButton(
                  label = "Chia sẻ",
                  icon = Icons.Rounded.Share,
                  accentColor = SheetGreen,
                  onClick = { document?.let(onShare) },
                )
              }
            }
            RibbonGroupCard(title = "Google Sheet", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Mở link Sheet",
                  icon = Icons.Rounded.Link,
                  accentColor = SheetGreen,
                  onClick = onOpenGoogleSheetLink,
                  modifier = Modifier.testTag("excel_open_gsheet_link_btn"),
                )
                if (isFromGoogleSheet && document != null) {
                  CompactRibbonToolButton(
                    label = "Xem bản Web",
                    icon = Icons.Rounded.OpenInBrowser,
                    accentColor = DocBlue,
                    onClick = {
                      document?.let { d -> onOpenSourceWebUrl(d.uriOrUrl, d.title, d.driveFileId) }
                    },
                  )
                }
              }
            }
          }

          "Home" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Bảng tạm", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Sao chép",
                  icon = Icons.Rounded.ContentCopy,
                  accentColor = SheetGreen,
                  onClick = {
                    clipboardValue = rows.getOrNull(selectedRow)?.getOrNull(selectedCol).orEmpty()
                    statusToast = "Đã sao chép ô ${FormulaEvaluator.colIndexToLetter(selectedCol)}${selectedRow + 1}"
                  },
                )
                CompactRibbonToolButton(
                  label = "Dán",
                  icon = Icons.Rounded.ContentPaste,
                  accentColor = SheetGreen,
                  enabled = clipboardValue.isNotEmpty(),
                  onClick = { commitCellValue(selectedRow, selectedCol, clipboardValue) },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Chọn vùng",
                  icon = Icons.Rounded.SelectAll,
                  selected = rangeSelectionMode,
                  accentColor = SheetGreen,
                  onClick = {
                    rangeSelectionMode = !rangeSelectionMode
                    statusToast = if (rangeSelectionMode) "Chạm ô thứ 2 để quét vùng chọn" else "Đã tắt chế độ quét vùng"
                  },
                )
                CompactRibbonToolButton(
                  label = "Xóa ô",
                  icon = Icons.Rounded.DeleteOutline,
                  accentColor = PdfRed,
                  onClick = {
                    updateCurrentSheet { ws ->
                      val nextRows = ws.rows.map { it.toMutableList() }.toMutableList()
                      for (r in selectionRange.minRow..selectionRange.maxRow) {
                        for (c in selectionRange.minCol..selectionRange.maxCol) {
                          if (r < nextRows.size && c < nextRows[r].size) nextRows[r][c] = ""
                        }
                      }
                      ws.copy(rows = nextRows)
                    }
                    formulaDraft = ""
                  },
                )
              }
            }

            RibbonGroupCard(title = "Phông chữ", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = activeStyle.fontFamilyName.take(11),
                  icon = Icons.Rounded.FontDownload,
                  accentColor = SheetGreen,
                  onClick = { showFontPicker = true },
                  modifier = Modifier.testTag("excel_font_picker_button"),
                )
                CompactRibbonToolButton(
                  label = "A−",
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(fontSizeSp = (it.fontSizeSp - 1).coerceAtLeast(9)) } },
                )
                CompactRibbonToolButton(
                  label = "${activeStyle.fontSizeSp}",
                  selected = true,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(fontSizeSp = 13) } },
                )
                CompactRibbonToolButton(
                  label = "A+",
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(fontSizeSp = (it.fontSizeSp + 1).coerceAtMost(24)) } },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = "B",
                  icon = Icons.Rounded.FormatBold,
                  selected = activeStyle.isBold,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(isBold = !it.isBold) } },
                )
                CompactRibbonToolButton(
                  label = "I",
                  icon = Icons.Rounded.FormatItalic,
                  selected = activeStyle.isItalic,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(isItalic = !it.isItalic) } },
                )
                CompactRibbonToolButton(
                  label = "U",
                  icon = Icons.Rounded.FormatUnderlined,
                  selected = activeStyle.isUnderline,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(isUnderline = !it.isUnderline) } },
                )
                CompactRibbonToolButton(
                  label = "S",
                  icon = Icons.Rounded.FormatStrikethrough,
                  selected = activeStyle.isStrikethrough,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(isStrikethrough = !it.isStrikethrough) } },
                )
                CompactRibbonToolButton(
                  label = "Viền",
                  icon = Icons.Rounded.BorderAll,
                  selected = activeStyle.hasThickBorder,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(hasThickBorder = !it.hasThickBorder) } },
                )
              }
            }

            RibbonGroupCard(title = "Màu nền & chữ", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Nền", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                listOf(null to Color.White, "#FEF9C3" to Color(0xFFFEF9C3), "#DCFCE7" to Color(0xFFDCFCE7), "#DBEAFE" to Color(0xFFDBEAFE), "#FEE2E2" to Color(0xFFFEE2E2)).forEach { (hex, c) ->
                  Box(
                    modifier = Modifier
                      .size(21.dp)
                      .clip(CircleShape)
                      .background(c)
                      .border(if (activeStyle.bgHex == hex) 2.dp else 1.dp, if (activeStyle.bgHex == hex) SheetGreen else Color(0xFF94A3B8), CircleShape)
                      .clickable { updateStyleOnSelection { it.copy(bgHex = hex) } },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Chữ", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                listOf("#0F172A" to Color(0xFF0F172A), "#1D6F42" to SheetGreen, "#1D4ED8" to DocBlue, "#DC2626" to PdfRed, "#D97706" to Color(0xFFD97706)).forEach { (hex, c) ->
                  Box(
                    modifier = Modifier
                      .size(21.dp)
                      .clip(CircleShape)
                      .background(c)
                      .border(if (activeStyle.textHex == hex) 2.dp else 1.dp, if (activeStyle.textHex == hex) SheetGreen else Color.White, CircleShape)
                      .clickable { updateStyleOnSelection { it.copy(textHex = hex) } },
                  )
                }
              }
            }

            RibbonGroupCard(title = "Căn lề", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = "Trái",
                  icon = Icons.AutoMirrored.Rounded.FormatAlignLeft,
                  selected = !activeStyle.alignRight && !activeStyle.alignCenter,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(alignRight = false, alignCenter = false) } },
                )
                CompactRibbonToolButton(
                  label = "Giữa",
                  icon = Icons.Rounded.FormatAlignCenter,
                  selected = activeStyle.alignCenter,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(alignCenter = true, alignRight = false) } },
                )
                CompactRibbonToolButton(
                  label = "Phải",
                  icon = Icons.AutoMirrored.Rounded.FormatAlignRight,
                  selected = activeStyle.alignRight,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(alignRight = true, alignCenter = false) } },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = "Xuống dòng",
                  icon = Icons.Rounded.WrapText,
                  selected = activeStyle.wrapText,
                  accentColor = SheetGreen,
                  onClick = { updateStyleOnSelection { it.copy(wrapText = !it.wrapText) } },
                )
                CompactRibbonToolButton(
                  label = "Tô màu ĐK",
                  selected = conditionalHighlight,
                  accentColor = SheetGreen,
                  onClick = { conditionalHighlight = !conditionalHighlight },
                )
              }
            }

            RibbonGroupCard(title = "Định dạng số", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(CellNumberFormat.GENERAL, CellNumberFormat.INTEGER, CellNumberFormat.DECIMAL).forEach { fmt ->
                  CompactRibbonToolButton(
                    label = fmt.labelVi,
                    selected = activeStyle.numberFormat == fmt,
                    accentColor = SheetGreen,
                    onClick = { updateStyleOnSelection { it.copy(numberFormat = fmt) } },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(CellNumberFormat.CURRENCY, CellNumberFormat.ACCOUNTING, CellNumberFormat.PERCENT).forEach { fmt ->
                  CompactRibbonToolButton(
                    label = fmt.labelVi,
                    selected = activeStyle.numberFormat == fmt,
                    accentColor = SheetGreen,
                    onClick = { updateStyleOnSelection { it.copy(numberFormat = fmt) } },
                  )
                }
              }
            }
          }

          "Insert" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Hàng & Cột", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "+ Hàng dưới",
                  icon = Icons.Rounded.Add,
                  accentColor = SheetGreen,
                  onClick = {
                    updateCurrentSheet { ws ->
                      val next = ws.rows.toMutableList()
                      val insertAt = (selectedRow + 1).coerceAtMost(next.size)
                      next.add(insertAt, List(colCount) { "" })
                      ws.copy(rows = next)
                    }
                  },
                )
                CompactRibbonToolButton(
                  label = "+ Cột phải",
                  icon = Icons.Rounded.Add,
                  accentColor = SheetGreen,
                  onClick = {
                    updateCurrentSheet { ws ->
                      val insertAt = (selectedCol + 1).coerceAtMost(colCount)
                      val next = ws.rows.map { r ->
                        val m = r.toMutableList()
                        while (m.size < colCount) m.add("")
                        m.add(insertAt, "")
                        m
                      }
                      ws.copy(rows = next)
                    }
                  },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Xóa hàng",
                  icon = Icons.Rounded.DeleteOutline,
                  accentColor = PdfRed,
                  enabled = rows.size > 2,
                  onClick = {
                    updateCurrentSheet { ws ->
                      if (ws.rows.size <= 2) ws
                      else ws.copy(rows = ws.rows.filterIndexed { i, _ -> i != selectedRow })
                    }
                    selectedRow = selectedRow.coerceAtMost((rows.size - 2).coerceAtLeast(0))
                  },
                )
                CompactRibbonToolButton(
                  label = "Xóa cột",
                  icon = Icons.Rounded.DeleteOutline,
                  accentColor = PdfRed,
                  enabled = colCount > 2,
                  onClick = {
                    updateCurrentSheet { ws ->
                      if (colCount <= 2) ws
                      else ws.copy(rows = ws.rows.map { r -> r.filterIndexed { i, _ -> i != selectedCol } })
                    }
                    selectedCol = selectedCol.coerceAtMost((colCount - 2).coerceAtLeast(0))
                  },
                )
              }
            }

            RibbonGroupCard(title = "Biểu đồ & Trang tính", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = if (showChartPanel) "Ẩn biểu đồ" else "Chèn biểu đồ",
                  icon = Icons.Rounded.BarChart,
                  selected = showChartPanel,
                  accentColor = SheetGreen,
                  onClick = { showChartPanel = !showChartPanel },
                )
                CompactRibbonToolButton(
                  label = "+ Sheet mới",
                  icon = Icons.Rounded.Add,
                  accentColor = SheetGreen,
                  onClick = {
                    pushUndoSnapshot()
                    val newName = "Sheet${sheets.size + 1}"
                    sheets = sheets + WorksheetData(name = newName, rows = ensureMinimumGrid(emptyList(), 22, 10))
                    activeSheetIndex = sheets.lastIndex
                    selectedRow = 0
                    selectedCol = 0
                    selectionRange = ExcelCellRange(0, 0, 0, 0)
                    formulaDraft = ""
                  },
                )
              }
            }
          }

          "Page Layout" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Kích thước cột & hàng", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Rộng cột +",
                  accentColor = SheetGreen,
                  onClick = {
                    val base = estimateColumnWidthsDp(rows, colCount, colWidthsDp)[selectedCol]
                    updateCurrentSheet(recordUndo = false) { ws ->
                      ws.copy(colWidthsDp = ws.colWidthsDp + (selectedCol to (base + 22).coerceAtMost(280)))
                    }
                  },
                )
                CompactRibbonToolButton(
                  label = "Rộng cột −",
                  accentColor = SheetGreen,
                  onClick = {
                    val base = estimateColumnWidthsDp(rows, colCount, colWidthsDp)[selectedCol]
                    updateCurrentSheet(recordUndo = false) { ws ->
                      ws.copy(colWidthsDp = ws.colWidthsDp + (selectedCol to (base - 22).coerceAtLeast(60)))
                    }
                  },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Cao hàng +",
                  accentColor = SheetGreen,
                  onClick = {
                    val curH = rowHeightsDp[selectedRow] ?: 36
                    updateCurrentSheet(recordUndo = false) { ws ->
                      ws.copy(rowHeightsDp = ws.rowHeightsDp + (selectedRow to (curH + 8).coerceAtMost(84)))
                    }
                  },
                )
                CompactRibbonToolButton(
                  label = "Cao hàng −",
                  accentColor = SheetGreen,
                  onClick = {
                    val curH = rowHeightsDp[selectedRow] ?: 36
                    updateCurrentSheet(recordUndo = false) { ws ->
                      ws.copy(rowHeightsDp = ws.rowHeightsDp + (selectedRow to (curH - 8).coerceAtLeast(28)))
                    }
                  },
                )
              }
            }

            RibbonGroupCard(title = "Lưới & Tiêu đề", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Đường lưới",
                  icon = Icons.Rounded.GridOn,
                  selected = showGridlines,
                  accentColor = SheetGreen,
                  onClick = { showGridlines = !showGridlines },
                )
                CompactRibbonToolButton(
                  label = "Tiêu đề A-Z/1-9",
                  selected = showHeadings,
                  accentColor = SheetGreen,
                  onClick = { showHeadings = !showHeadings },
                )
              }
            }
          }

          "Formulas" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Thư viện hàm (fx)", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Chèn hàm fx",
                  icon = Icons.Rounded.Functions,
                  selected = true,
                  accentColor = SheetGreen,
                  onClick = { showFunctionPicker = true },
                  modifier = Modifier.testTag("excel_fx_picker_button"),
                )
                CompactRibbonToolButton(
                  label = "AutoSum (Σ)",
                  accentColor = SheetGreen,
                  onClick = { insertQuickAggregate("SUM") },
                )
                CompactRibbonToolButton(
                  label = "AVERAGE",
                  accentColor = SheetGreen,
                  onClick = { insertQuickAggregate("AVERAGE") },
                )
                CompactRibbonToolButton(
                  label = "MAX",
                  accentColor = SheetGreen,
                  onClick = { insertQuickAggregate("MAX") },
                )
                CompactRibbonToolButton(
                  label = "MIN",
                  accentColor = SheetGreen,
                  onClick = { insertQuickAggregate("MIN") },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "COUNT",
                  accentColor = SheetGreen,
                  onClick = { insertQuickAggregate("COUNT") },
                )
                CompactRibbonToolButton(
                  label = "IF(...)",
                  accentColor = SheetGreen,
                  onClick = {
                    val colL = FormulaEvaluator.colIndexToLetter((selectedCol - 1).coerceAtLeast(0))
                    val rowN = selectedRow + 1
                    commitCellValue(selectedRow, selectedCol, "=IF(${colL}${rowN}>=5,\"Đạt\",\"Chưa đạt\")")
                  },
                )
                CompactRibbonToolButton(
                  label = "Hiện công thức",
                  selected = showFormulas,
                  accentColor = SheetGreen,
                  onClick = { showFormulas = !showFormulas },
                )
              }
            }
          }

          "Data" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Sắp xếp & Lọc", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Sắp xếp A→Z",
                  icon = Icons.Rounded.SortByAlpha,
                  accentColor = SheetGreen,
                  onClick = { sortBySelectedColumn(ascending = true) },
                )
                CompactRibbonToolButton(
                  label = "Sắp xếp Z→A",
                  icon = Icons.Rounded.SortByAlpha,
                  accentColor = SheetGreen,
                  onClick = { sortBySelectedColumn(ascending = false) },
                )
                CompactRibbonToolButton(
                  label = if (showFilterBar) "Tắt bộ lọc" else "Bộ lọc nhanh",
                  icon = Icons.Rounded.FilterList,
                  selected = showFilterBar,
                  accentColor = SheetGreen,
                  onClick = {
                    showFilterBar = !showFilterBar
                    if (!showFilterBar) filterQuery = ""
                  },
                )
              }
            }
          }

          "Review" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Chú thích & Bảo vệ", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Chú thích ô",
                  icon = Icons.AutoMirrored.Rounded.Comment,
                  selected = !activeStyle.comment.isNullOrBlank(),
                  accentColor = SheetGreen,
                  onClick = { showCommentDialog = true },
                )
                CompactRibbonToolButton(
                  label = if (isSheetProtected) "Mở khóa trang" else "Khóa trang tính",
                  icon = Icons.Rounded.Lock,
                  selected = isSheetProtected,
                  accentColor = PdfRed,
                  onClick = {
                    isSheetProtected = !isSheetProtected
                    statusToast = if (isSheetProtected) "Đã khóa chỉnh sửa trang tính" else "Đã mở khóa chỉnh sửa"
                  },
                )
              }
            }
          }

          "View" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Cố định khung (Freeze Panes)", accentColor = SheetGreen) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Cố định hàng 1",
                  icon = Icons.Rounded.ViewHeadline,
                  selected = freezeTopRow,
                  accentColor = SheetGreen,
                  onClick = { freezeTopRow = !freezeTopRow },
                  modifier = Modifier.testTag("excel_freeze_row_button"),
                )
                CompactRibbonToolButton(
                  label = "Cố định cột A",
                  icon = Icons.Rounded.ViewColumn,
                  selected = freezeFirstColumn,
                  accentColor = SheetGreen,
                  onClick = { freezeFirstColumn = !freezeFirstColumn },
                  modifier = Modifier.testTag("excel_freeze_col_button"),
                )
              }
            }
            RibbonGroupCard(title = "Thu phóng", accentColor = SheetGreen) {
              ZoomAutoFitBar(
                zoomScale = zoomScale,
                accentColor = SheetGreen,
                onZoomOut = { zoomScale = (zoomScale - 0.1f).coerceAtLeast(0.65f) },
                onAutoFit = { zoomScale = 1.0f },
                onZoomIn = { zoomScale = (zoomScale + 0.1f).coerceAtMost(1.8f) },
              )
            }
          }

          "Draw" -> DrawRibbonControls(
            isDrawMode = isDrawMode,
            isHighlighter = isHighlighter,
            selectedColor = penColor,
            strokeWidthPx = strokeWidthPx,
            canUndo = inkStrokes.isNotEmpty(),
            onToggleDrawMode = {
              isHighlighter = false
              isDrawMode = !isDrawMode
            },
            onToggleHighlighter = {
              if (isDrawMode && isHighlighter) {
                isDrawMode = false
                isHighlighter = false
              } else {
                isDrawMode = true
                isHighlighter = true
              }
            },
            onSelectColor = { penColor = it },
            onSelectWidth = { strokeWidthPx = it },
            onUndoStroke = { if (inkStrokes.isNotEmpty()) inkStrokes.removeAt(inkStrokes.lastIndex) },
            onClearStrokes = { inkStrokes.clear() },
          )
        }
      }

      // 3. PC Excel Formula Bar (Name Box | Cancel | Commit | fx | Input)
      Surface(
        color = Color.White,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 1.dp)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            // Name Box (e.g., A1 or B2:D5)
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = Color(0xFFF1F5F9),
              border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
              modifier = Modifier
                .width(72.dp)
                .height(34.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = selectionRange.toRefLabel(),
                  style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                  ),
                  color = SheetGreen,
                  maxLines = 1,
                )
              }
            }

            // Cancel X
            IconButton(
              onClick = {
                formulaDraft = rows.getOrNull(selectedRow)?.getOrNull(selectedCol).orEmpty()
              },
              modifier = Modifier.size(30.dp),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Hủy nhập", tint = PdfRed, modifier = Modifier.size(17.dp))
            }

            // Confirm ✓
            IconButton(
              onClick = { commitCellValue(selectedRow, selectedCol, formulaDraft) },
              modifier = Modifier.size(30.dp).testTag("excel_formula_apply_button"),
            ) {
              Icon(Icons.Rounded.Check, contentDescription = "Áp dụng công thức", tint = SheetGreen, modifier = Modifier.size(18.dp))
            }

            // fx Picker
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = SheetGreen.copy(alpha = 0.12f),
              modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable { showFunctionPicker = true }
                .testTag("excel_formula_fx_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = "fx",
                  style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                  ),
                  color = SheetGreen,
                )
              }
            }

            // Formula / Value editor box
            Surface(
              shape = RoundedCornerShape(7.dp),
              color = Color(0xFFF8FAFC),
              border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
              modifier = Modifier
                .weight(1f)
                .height(34.dp),
            ) {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                if (formulaDraft.isEmpty()) {
                  Text(
                    text = if (isSheetProtected) "Trang tính đang khóa" else "Nhập dữ liệu hoặc công thức (=SUM, =IF, =VLOOKUP...)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                BasicTextField(
                  value = formulaDraft,
                  onValueChange = {
                    if (!isSheetProtected) {
                      formulaDraft = it
                      commitCellValue(selectedRow, selectedCol, it)
                    }
                  },
                  singleLine = true,
                  enabled = !isSheetProtected,
                  textStyle = TextStyle(
                    fontSize = 13.sp,
                    color = if (formulaDraft.startsWith("=")) SheetGreen else Color(0xFF0F172A),
                    fontFamily = if (formulaDraft.startsWith("=")) FontFamily.Monospace else FontFamily.SansSerif,
                    fontWeight = if (formulaDraft.startsWith("=")) FontWeight.SemiBold else FontWeight.Normal,
                  ),
                  cursorBrush = SolidColor(SheetGreen),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("excel_formula_input"),
                )
              }
            }
          }

          // Inline Formula Autocomplete Helper Chips when typing "="
          if (formulaDraft.startsWith("=")) {
            LazyRow(
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              val quickFormulas = listOf("SUM(", "AVERAGE(", "IF(", "COUNTIF(", "SUMIF(", "ROUND(", "VLOOKUP(", "MAX(", "MIN(")
              items(quickFormulas) { fn ->
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = SheetGreen.copy(alpha = 0.1f),
                  border = BorderStroke(0.8.dp, SheetGreen.copy(alpha = 0.4f)),
                  modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                      val next = "=$fn"
                      formulaDraft = next
                      commitCellValue(selectedRow, selectedCol, next)
                    },
                ) {
                  Text(
                    text = "=$fn)",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = SheetGreen,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }
          }

          // Quick Filter Bar (when toggled from Data tab)
          if (showFilterBar) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFF8FAFC))
                .padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Lọc các hàng chứa từ khóa...", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              Spacer(modifier = Modifier.width(6.dp))
              TextButton(onClick = { filterQuery = "" }) { Text("Xóa lọc") }
            }
          }

          // Status banner / Active cell comment
          if (statusToast != null || !activeStyle.comment.isNullOrBlank()) {
            Surface(
              color = SheetGreen.copy(alpha = 0.08f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = statusToast ?: "Chú thích ${FormulaEvaluator.colIndexToLetter(selectedCol)}${selectedRow + 1}: ${activeStyle.comment}",
                  style = MaterialTheme.typography.labelSmall,
                  color = SheetGreen,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                if (statusToast != null) {
                  Text(
                    text = "Ẩn",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = SheetGreen,
                    modifier = Modifier
                      .clickable { statusToast = null }
                      .padding(horizontal = 6.dp),
                  )
                }
              }
            }
          }
          HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 1.dp)
        }
      }

      // 4. Optional Chart Panel
      if (showChartPanel) {
        PcExcelChartPanel(rows = rows, onClose = { showChartPanel = false })
      }

      // 5. Real PC 2D Excel Grid with Freeze Panes & Ink Overlay
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .twoFingerPinchZoom(
            currentZoom = zoomScale,
            minZoom = 0.65f,
            maxZoom = 1.8f,
            onZoomChange = { zoomScale = it },
          ),
      ) {
        PcExcelGrid(
          rows = rows,
          visibleRowIndices = visibleRowIndices,
          colCount = colCount,
          styles = styles,
          colWidthsDp = colWidthsDp,
          rowHeightsDp = rowHeightsDp,
          selectedRow = selectedRow,
          selectedCol = selectedCol,
          selectionRange = selectionRange,
          zoomScale = zoomScale,
          showGridlines = showGridlines,
          showHeadings = showHeadings,
          freezeTopRow = freezeTopRow,
          freezeFirstColumn = freezeFirstColumn,
          showFormulas = showFormulas,
          conditionalHighlight = conditionalHighlight,
          isDrawMode = isDrawMode,
          onSelectCell = { r, c -> selectCell(r, c) },
          onExtendRangeTo = { r, c -> extendRangeTo(r, c) },
          onSelectEntireColumn = { c ->
            selectedRow = 0
            selectedCol = c
            selectionRange = ExcelCellRange(0, c, rows.lastIndex, c)
            formulaDraft = rows.getOrNull(0)?.getOrNull(c).orEmpty()
          },
          onSelectEntireRow = { r ->
            selectedRow = r
            selectedCol = 0
            selectionRange = ExcelCellRange(r, 0, r, colCount - 1)
            formulaDraft = rows.getOrNull(r)?.getOrNull(0).orEmpty()
          },
          onSelectAllCells = {
            selectionRange = ExcelCellRange(0, 0, rows.lastIndex, colCount - 1)
            statusToast = "Đã chọn toàn bộ trang tính (${selectionRange.toRefLabel()})"
          },
          onDoubleTapCell = { r, c ->
            selectCell(r, c)
            if (!isSheetProtected) inlineEditCell = r to c
          },
        )

        InkOverlayCanvas(
          strokes = inkStrokes,
          isDrawEnabled = isDrawMode,
          penColor = if (isHighlighter) penColor.copy(alpha = 0.34f) else penColor,
          strokeWidthPx = if (isHighlighter) strokeWidthPx * 2.2f else strokeWidthPx,
          onAddStroke = { inkStrokes.add(it) },
        )
      }

      // 6. PC Excel Bottom Sheet Tabs
      PcExcelSheetTabBar(
        sheets = sheets,
        activeIndex = activeSheetIndex,
        onSelectSheet = { idx ->
          activeSheetIndex = idx
          selectedRow = 0
          selectedCol = 0
          selectionRange = ExcelCellRange(0, 0, 0, 0)
          formulaDraft = sheets[idx].rows.getOrNull(0)?.getOrNull(0).orEmpty()
        },
        onAddSheet = {
          pushUndoSnapshot()
          val newName = "Sheet${sheets.size + 1}"
          sheets = sheets + WorksheetData(name = newName, rows = ensureMinimumGrid(emptyList(), 22, 10))
          activeSheetIndex = sheets.lastIndex
          selectedRow = 0
          selectedCol = 0
          selectionRange = ExcelCellRange(0, 0, 0, 0)
          formulaDraft = ""
          statusToast = "Đã thêm trang tính \"$newName\""
        },
        onRenameSheet = { idx -> renameSheetIndex = idx },
        onDuplicateSheet = { idx ->
          pushUndoSnapshot()
          val src = sheets[idx]
          val copyName = "${src.name} (2)"
          sheets = sheets + src.copy(name = copyName)
          activeSheetIndex = sheets.lastIndex
          statusToast = "Đã nhân bản thành \"$copyName\""
        },
        onDeleteSheet = { idx ->
          if (sheets.size > 1) {
            pushUndoSnapshot()
            sheets = sheets.filterIndexed { i, _ -> i != idx }
            activeSheetIndex = activeSheetIndex.coerceIn(0, sheets.lastIndex)
            selectedRow = 0
            selectedCol = 0
            selectionRange = ExcelCellRange(0, 0, 0, 0)
            formulaDraft = sheets[activeSheetIndex].rows.getOrNull(0)?.getOrNull(0).orEmpty()
          }
        },
      )

      // 7. PC Excel Status Bar (Live Sum / Avg / Count + Zoom)
      PcExcelStatusBar(
        isProtected = isSheetProtected,
        rangeLabel = selectionRange.toRefLabel(),
        stats = rangeStats,
        zoomScale = zoomScale,
        onZoomOut = { zoomScale = (zoomScale - 0.1f).coerceAtLeast(0.65f) },
        onZoomReset = { zoomScale = 1.0f },
        onZoomIn = { zoomScale = (zoomScale + 0.1f).coerceAtMost(1.8f) },
      )
    }
  }

  // Inline Quick Cell Editor Dialog (triggered on double-tap cell)
  inlineEditCell?.let { (r, c) ->
    var cellDraft by remember(r, c) { mutableStateOf(rows.getOrNull(r)?.getOrNull(c).orEmpty()) }
    AlertDialog(
      onDismissRequest = { inlineEditCell = null },
      title = { Text("Chỉnh sửa ô ${FormulaEvaluator.colIndexToLetter(c)}${r + 1}") },
      text = {
        OutlinedTextField(
          value = cellDraft,
          onValueChange = { cellDraft = it },
          label = { Text("Giá trị hoặc công thức") },
          placeholder = { Text("Ví dụ: =SUM(B2:B10)") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          commitCellValue(r, c, cellDraft)
          inlineEditCell = null
        }) { Text("Lưu ô") }
      },
      dismissButton = {
        TextButton(onClick = { inlineEditCell = null }) { Text("Hủy") }
      },
    )
  }

  // Rename Sheet Dialog
  renameSheetIndex?.let { idx ->
    var nameDraft by remember(idx) { mutableStateOf(sheets.getOrNull(idx)?.name.orEmpty()) }
    AlertDialog(
      onDismissRequest = { renameSheetIndex = null },
      title = { Text("Đổi tên trang tính") },
      text = {
        OutlinedTextField(
          value = nameDraft,
          onValueChange = { nameDraft = it },
          label = { Text("Tên trang tính") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val clean = nameDraft.trim()
            if (clean.isNotEmpty()) {
              pushUndoSnapshot()
              sheets = sheets.mapIndexed { i, ws -> if (i == idx) ws.copy(name = clean) else ws }
            }
            renameSheetIndex = null
          },
          enabled = nameDraft.trim().isNotEmpty(),
        ) { Text("Lưu") }
      },
      dismissButton = {
        TextButton(onClick = { renameSheetIndex = null }) { Text("Hủy") }
      },
    )
  }

  // Cell Comment Dialog
  if (showCommentDialog) {
    var commentDraft by remember(selectedRow, selectedCol) { mutableStateOf(activeStyle.comment.orEmpty()) }
    AlertDialog(
      onDismissRequest = { showCommentDialog = false },
      title = { Text("Chú thích ô ${FormulaEvaluator.colIndexToLetter(selectedCol)}${selectedRow + 1}") },
      text = {
        OutlinedTextField(
          value = commentDraft,
          onValueChange = { commentDraft = it },
          label = { Text("Nội dung chú thích") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          updateStyleOnSelection { it.copy(comment = commentDraft.trim().ifBlank { null }) }
          showCommentDialog = false
        }) { Text("Lưu") }
      },
      dismissButton = {
        TextButton(onClick = { showCommentDialog = false }) { Text("Hủy") }
      },
    )
  }

  // Font Picker Dialog
  if (showFontPicker) {
    FontPickerDialog(
      currentFontName = activeStyle.fontFamilyName,
      accentColor = SheetGreen,
      onSelectFont = { spec ->
        updateStyleOnSelection { it.copy(fontFamilyName = spec.displayName) }
        showFontPicker = false
      },
      onDismiss = { showFontPicker = false },
    )
  }

  // Function Picker Dialog (fx)
  if (showFunctionPicker) {
    val defaultRange = if (!selectionRange.isSingleCell()) {
      selectionRange.toRefLabel()
    } else {
      val colL = FormulaEvaluator.colIndexToLetter(selectedCol)
      "${colL}2:${colL}${(selectedRow).coerceAtLeast(2)}"
    }
    ExcelFunctionPickerDialog(
      defaultRange = defaultRange,
      onDismiss = { showFunctionPicker = false },
      onInsertFormula = { template ->
        commitCellValue(selectedRow, selectedCol, template)
        showFunctionPicker = false
      },
    )
  }

  // Find & Replace Dialog
  if (showFindReplace) {
    ExcelFindReplaceDialog(
      onDismiss = { showFindReplace = false },
      onFindNext = { query ->
        var found: Pair<Int, Int>? = null
        outer@ for (r in rows.indices) {
          for (c in rows[r].indices) {
            val afterCurrent = (r > selectedRow) || (r == selectedRow && c > selectedCol)
            if (afterCurrent && rows[r][c].contains(query, ignoreCase = true)) {
              found = r to c
              break@outer
            }
          }
        }
        if (found == null) {
          outer2@ for (r in rows.indices) {
            for (c in rows[r].indices) {
              if (rows[r][c].contains(query, ignoreCase = true)) {
                found = r to c
                break@outer2
              }
            }
          }
        }
        if (found != null) {
          selectCell(found.first, found.second)
          statusToast = "Tìm thấy \"$query\" tại ${FormulaEvaluator.colIndexToLetter(found.second)}${found.first + 1}"
          showFindReplace = false
        } else {
          statusToast = "Không tìm thấy \"$query\""
        }
      },
      onReplaceAll = { find, replace ->
        var replacedCount = 0
        updateCurrentSheet { ws ->
          val nextRows = ws.rows.map { row ->
            row.map { cell ->
              if (cell.contains(find, ignoreCase = true)) {
                replacedCount++
                cell.replace(find, replace, ignoreCase = true)
              } else cell
            }
          }
          ws.copy(rows = nextRows)
        }
        formulaDraft = rows.getOrNull(selectedRow)?.getOrNull(selectedCol).orEmpty()
        statusToast = "Đã thay thế $replacedCount ô"
        showFindReplace = false
      },
    )
  }
}

private fun ensureMinimumGrid(
  rows: List<List<String>>,
  minRows: Int,
  minCols: Int,
): List<List<String>> {
  val cols = (rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(minCols)
  val totalRows = rows.size.coerceAtLeast(minRows)
  return List(totalRows) { r ->
    val existing = rows.getOrNull(r) ?: emptyList()
    List(cols) { c -> existing.getOrNull(c).orEmpty() }
  }
}
