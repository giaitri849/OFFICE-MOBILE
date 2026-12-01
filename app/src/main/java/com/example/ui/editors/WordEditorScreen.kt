package com.example.ui.editors

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BorderAll
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatClear
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Subscript
import androidx.compose.material.icons.rounded.Superscript
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Toc
import androidx.compose.material.icons.rounded.ViewHeadline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.OfficeDocument
import com.example.data.util.DocxParseResult
import com.example.data.util.DocxPcDocument
import com.example.data.util.DocxPcParser
import com.example.data.util.OfficeXmlCodec
import com.example.data.util.SharedLinkParser
import com.example.data.util.WordAlignment
import com.example.data.util.WordParagraph
import com.example.data.util.WordTableCell
import com.example.data.util.WordTableData
import com.example.data.util.WordTableRow
import com.example.ui.theme.DocBlue
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.OfficeFontRegistry
import com.example.ui.theme.PdfRed
import com.example.ui.theme.SheetGreen
import com.example.ui.theme.SlideOrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val wordTabs = listOf(
  "File", "Home", "Insert", "Draw", "Design", "Layout", "References", "Review", "View"
)

private val wordSymbols = listOf(
  "©", "®", "™", "°", "±", "×", "÷", "≠",
  "≈", "≤", "≥", "√", "∞", "→", "←", "↑",
  "↓", "•", "★", "✓", "§", "¶", "€", "₫",
)

private val wordEquations = listOf(
  "ax² + bx + c = 0" to "Phương trình bậc hai",
  "E = mc²" to "Năng lượng tương đối",
  "A = πr²" to "Diện tích hình tròn",
  "∑(xᵢ - x̄)² / n" to "Phương sai mẫu",
  "sin²α + cos²α = 1" to "Đồng nhất thức lượng giác",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordEditorScreen(
  docId: String,
  loadDocument: suspend (String) -> OfficeDocument?,
  onBack: () -> Unit,
  onSaveDocument: (OfficeDocument, List<WordParagraph>) -> Unit,
  onExportPdf: (OfficeDocument, List<WordParagraph>) -> Unit,
  onRename: (OfficeDocument) -> Unit,
  onShare: (OfficeDocument) -> Unit,
  onOpenGoogleDocLink: () -> Unit = {},
  onOpenSourceWebUrl: (url: String, title: String, driveFileId: String?) -> Unit = { _, _, _ -> },
  onRefreshFromDrive: (suspend (OfficeDocument) -> Result<OfficeDocument>)? = null,
  onRequestGoogleSignIn: () -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  val focusRequesters = remember { mutableMapOf<String, FocusRequester>() }

  var document by remember(docId) { mutableStateOf<OfficeDocument?>(null) }
  var paragraphs by remember(docId) { mutableStateOf<List<WordParagraph>>(emptyList()) }
  var isLoading by remember(docId) { mutableStateOf(true) }
  var isRefreshingFromDrive by remember(docId) { mutableStateOf(false) }
  var reloadTrigger by remember(docId) { mutableIntStateOf(0) }

  // PC-Layout .docx viewer states
  var pcDocument by remember(docId) { mutableStateOf<DocxPcDocument?>(null) }
  var isPcEditMode by rememberSaveable(docId) { mutableStateOf(false) }
  var legacyDocMessage by remember(docId) { mutableStateOf<String?>(null) }
  var invalidOrHtmlError by remember(docId) { mutableStateOf<Pair<String, Boolean>?>(null) }

  var selectedTab by remember { mutableStateOf("Home") }
  var isRibbonExpanded by remember { mutableStateOf(true) }
  var activeParagraphIndex by remember { mutableIntStateOf(0) }
  var pendingFocusParagraphId by remember { mutableStateOf<String?>(null) }
  var isDirty by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  // Clipboard, Format Painter, Undo/Redo
  var clipboardParagraph by remember { mutableStateOf<WordParagraph?>(null) }
  var formatPainterStyle by remember { mutableStateOf<WordParagraph?>(null) }
  val undoStack = remember { mutableStateListOf<List<WordParagraph>>() }
  val redoStack = remember { mutableStateListOf<List<WordParagraph>>() }

  // Draw state
  var isDrawMode by remember { mutableStateOf(false) }
  var isHighlighter by remember { mutableStateOf(false) }
  var penColor by remember { mutableStateOf(NavyPrimary) }
  var strokeWidth by remember { mutableFloatStateOf(8f) }
  val inkStrokes = remember { mutableStateListOf<InkStroke>() }

  // Word Design, Layout, Header/Footer, View state
  var horizontalMarginDp by remember { mutableIntStateOf(20) }
  var lineHeightMultiplier by remember { mutableFloatStateOf(1.35f) }
  var paragraphSpacingDp by remember { mutableIntStateOf(6) }
  var paperColor by remember { mutableStateOf(Color.White) }
  var pageBorderStyle by remember { mutableIntStateOf(1) } // 0 = None, 1 = Thin, 2 = Bold Accent
  var watermarkText by remember { mutableStateOf("") }
  var isLandscape by remember { mutableStateOf(false) }
  var paperSizeLabel by remember { mutableStateOf("A4") }
  var headerText by remember { mutableStateOf("") }
  var footerText by remember { mutableStateOf("") }
  var showPageNumbers by remember { mutableStateOf(true) }

  var isReadOnlyMode by remember { mutableStateOf(false) }
  var isPrintPreview by remember { mutableStateOf(false) }
  var isOutlineView by remember { mutableStateOf(false) }
  var showFormattingMarks by remember { mutableStateOf(false) }
  var showWordCountBar by remember { mutableStateOf(true) }
  var zoomScale by remember { mutableFloatStateOf(1.0f) }

  // Interactive Dialogs & Find/Replace
  var showFindReplaceBar by remember { mutableStateOf(false) }
  var findQuery by remember { mutableStateOf("") }
  var replaceQuery by remember { mutableStateOf("") }
  var findMatchCase by remember { mutableStateOf(false) }
  var showDocInfoDialog by remember { mutableStateOf(false) }
  var showTablePickerDialog by remember { mutableStateOf(false) }
  var showSymbolPickerDialog by remember { mutableStateOf(false) }
  var showEquationDialog by remember { mutableStateOf(false) }
  var showHyperlinkDialog by remember { mutableStateOf(false) }
  var showHeaderFooterDialog by remember { mutableStateOf(false) }
  var showWatermarkDialog by remember { mutableStateOf(false) }
  var showCommentDialog by remember { mutableStateOf(false) }
  var showNewBlankConfirm by remember { mutableStateOf(false) }
  var showFontPickerDialog by remember { mutableStateOf(false) }

  // Automatically clean up extracted Word media cache folder when leaving the document
  DisposableEffect(pcDocument?.mediaCacheDirPath) {
    val activeCachePath = pcDocument?.mediaCacheDirPath
    onDispose {
      DocxPcParser.cleanupMediaCacheDir(activeCachePath, context.cacheDir)
    }
  }

  LaunchedEffect(docId, reloadTrigger) {
    isLoading = true
    invalidOrHtmlError = null
    val doc = loadDocument(docId)
    document = doc

    val (parseOutcome, loadedParagraphs) = withContext(Dispatchers.IO) {
      val file = doc?.localOfflinePath?.let { File(it) }
      if (file != null && file.exists()) {
        val nameLower = (doc.title + " " + file.name).lowercase(Locale.US)
        val isPlainText = nameLower.endsWith(".txt") || nameLower.endsWith(".text") ||
          nameLower.endsWith(".md") || nameLower.endsWith(".markdown") ||
          nameLower.endsWith(".log") || nameLower.endsWith(".rtf")
        if (isPlainText) {
          null to OfficeXmlCodec.readWordFile(file)
        } else {
          val parsed = DocxPcParser.parseDocxFile(
            file = file,
            appCacheDir = context.cacheDir,
            titleHint = doc.title,
          )
          val editable = when (parsed) {
            is DocxParseResult.Success, is DocxParseResult.LegacyDoc -> OfficeXmlCodec.readWordFile(file)
            else -> listOf(WordParagraph(id = "p_0", text = ""))
          }
          parsed to editable
        }
      } else {
        null to listOf(WordParagraph(id = "p_0", text = ""))
      }
    }

    when (parseOutcome) {
      is DocxParseResult.Success -> {
        pcDocument = parseOutcome.document
        invalidOrHtmlError = null
        if (reloadTrigger == 0) {
          // Open newly created blank docs in Editor mode; existing/Drive/shared .docx in PC Word Viewer
          isPcEditMode = doc?.id?.startsWith("local_new_") == true
        }
      }
      is DocxParseResult.LegacyDoc -> {
        pcDocument = null
        legacyDocMessage = parseOutcome.message
        isPcEditMode = true
      }
      is DocxParseResult.InvalidOrHtml -> {
        pcDocument = null
        invalidOrHtmlError = parseOutcome.message to parseOutcome.looksLikeHtml
      }
      is DocxParseResult.Error -> {
        pcDocument = null
        invalidOrHtmlError = parseOutcome.message to false
      }
      null -> {
        pcDocument = null
        isPcEditMode = true
      }
    }

    paragraphs = loadedParagraphs.ifEmpty { listOf(WordParagraph(id = "p_0", text = "")) }
    isLoading = false
  }

  LaunchedEffect(pendingFocusParagraphId, paragraphs) {
    val targetId = pendingFocusParagraphId ?: return@LaunchedEffect
    focusRequesters[targetId]?.let { req ->
      runCatching { req.requestFocus() }
      pendingFocusParagraphId = null
    }
  }

  LaunchedEffect(statusToast) {
    if (statusToast != null) {
      kotlinx.coroutines.delay(2400)
      statusToast = null
    }
  }

  fun updateParagraphs(newList: List<WordParagraph>, recordHistory: Boolean = true) {
    if (recordHistory) {
      undoStack.add(paragraphs)
      if (undoStack.size > 35) undoStack.removeAt(0)
      redoStack.clear()
    }
    paragraphs = newList.ifEmpty { listOf(WordParagraph(id = "p_${System.currentTimeMillis()}", text = "")) }
    isDirty = true
  }

  fun updateActiveParagraph(transform: (WordParagraph) -> WordParagraph) {
    val idx = activeParagraphIndex.coerceIn(0, paragraphs.lastIndex.coerceAtLeast(0))
    if (idx !in paragraphs.indices) return
    updateParagraphs(
      paragraphs.mapIndexed { i, item -> if (i == idx) transform(item) else item }
    )
  }

  fun insertParagraphAfterActive(newPara: WordParagraph, focusNew: Boolean = true) {
    val insertAt = if (paragraphs.size == 1 && paragraphs[0].text.isEmpty() && paragraphs[0].tableData == null) {
      paragraphs = listOf(newPara)
      isDirty = true
      activeParagraphIndex = 0
      if (focusNew) pendingFocusParagraphId = newPara.id
      return
    } else {
      (activeParagraphIndex + 1).coerceIn(0, paragraphs.size)
    }
    val next = paragraphs.toMutableList().apply { add(insertAt, newPara) }
    updateParagraphs(next)
    activeParagraphIndex = insertAt
    if (focusNew) pendingFocusParagraphId = newPara.id
  }

  fun appendTextToActive(snippet: String) {
    val idx = activeParagraphIndex.coerceIn(0, paragraphs.lastIndex.coerceAtLeast(0))
    val current = paragraphs.getOrNull(idx)
    if (current == null || current.tableData != null) {
      insertParagraphAfterActive(WordParagraph(id = "p_${System.currentTimeMillis()}", text = snippet))
    } else {
      updateActiveParagraph { p ->
        val sep = if (p.text.isEmpty() || p.text.endsWith(" ")) "" else " "
        p.copy(text = p.text + sep + snippet)
      }
      pendingFocusParagraphId = current.id
    }
  }

  val activePara = paragraphs.getOrNull(activeParagraphIndex)
  val isDocumentBlank = paragraphs.size <= 1 &&
    paragraphs.firstOrNull()?.let { it.text.isEmpty() && it.tableData == null } != false
  val totalWords = remember(paragraphs) {
    paragraphs.sumOf { p ->
      val content = if (p.tableData != null) OfficeXmlCodec.tablePlainText(p.tableData) else p.text
      content.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    }
  }
  val totalChars = remember(paragraphs) {
    paragraphs.sumOf { p ->
      if (p.tableData != null) OfficeXmlCodec.tablePlainText(p.tableData).length else p.text.length
    }
  }
  val totalCharsNoSpaces = remember(paragraphs) {
    paragraphs.sumOf { p ->
      val content = if (p.tableData != null) OfficeXmlCodec.tablePlainText(p.tableData) else p.text
      content.count { ch -> !ch.isWhitespace() }
    }
  }
  val matchCount = remember(paragraphs, findQuery, findMatchCase) {
    if (findQuery.isBlank()) 0
    else {
      val opts = if (findMatchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
      val rx = Regex(Regex.escape(findQuery), opts)
      paragraphs.sumOf { p ->
        val content = if (p.tableData != null) OfficeXmlCodec.tablePlainText(p.tableData) else p.text
        rx.findAll(content).count()
      }
    }
  }
  val headingsList = remember(paragraphs) {
    paragraphs.mapIndexedNotNull { idx, p ->
      if (p.tableData == null && p.isHeading && p.text.isNotBlank()) idx to p else null
    }
  }

  // Loading indicator while decoding .docx on Dispatchers.IO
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
        CircularProgressIndicator(color = DocBlue)
        Text(
          text = "Đang giải mã văn bản Word chuẩn PC...",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        LinearProgressIndicator(
          color = DocBlue,
          modifier = Modifier.fillMaxWidth(0.65f),
        )
      }
    }
    return
  }

  // Friendly Vietnamese error screen when ZIP magic check fails or Google Drive returned HTML
  invalidOrHtmlError?.let { (errMsg, looksLikeHtml) ->
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(document?.title ?: "Word", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            text = if (looksLikeHtml) "Không thể tải tệp Word từ Google Drive" else "Không thể đọc tệp Word",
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
            if (curDoc != null && onRefreshFromDrive != null &&
              (!curDoc.driveFileId.isNullOrBlank() || SharedLinkParser.isTrustedWebViewUrl(curDoc.uriOrUrl))
            ) {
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

  // Default PC-Layout / Mobile-Reflow Viewer for .docx files
  val activePcDoc = pcDocument
  if (activePcDoc != null && !isPcEditMode) {
    DocxPcViewerScreen(
      document = document,
      pcDocument = activePcDoc,
      isRefreshingFromDrive = isRefreshingFromDrive,
      onRefreshFromDrive = document?.let { curDoc ->
        onRefreshFromDrive?.let { refresher ->
          {
            scope.launch {
              isRefreshingFromDrive = true
              val res = refresher(curDoc)
              isRefreshingFromDrive = false
              if (res.isSuccess) {
                reloadTrigger += 1
              }
            }
          }
        }
      },
      onOpenGoogleDocLink = onOpenGoogleDocLink,
      onSwitchToEditor = { isPcEditMode = true },
      onBack = onBack,
      onShare = onShare,
    )
    return
  }

  // Polite Vietnamese dialog for legacy Word 97-2003 (.doc OLE2) format
  legacyDocMessage?.let { msg ->
    AlertDialog(
      onDismissRequest = { legacyDocMessage = null },
      icon = {
        Icon(
          imageVector = Icons.Rounded.Info,
          contentDescription = null,
          tint = DocBlue,
        )
      },
      title = {
        Text(
          text = "Định dạng Word cũ (.doc 97–2003)",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          text = msg,
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(onClick = { legacyDocMessage = null }) {
          Text("Đã hiểu, xem nội dung văn bản")
        }
      },
    )
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = DocBlue,
          titleContentColor = Color.White,
          navigationIconContentColor = Color.White,
          actionIconContentColor = Color.White,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("word_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
          }
        },
        title = {
          Column {
            Text(
              text = document?.title ?: "Văn bản Word",
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = buildString {
                append("Word (.docx) • ")
                append(if (isDirty) "Chưa lưu" else "Đã lưu")
                if (isReadOnlyMode) append(" • Chỉ đọc")
                if (isPrintPreview) append(" • Xem in")
              },
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.85f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          if (pcDocument != null) {
            IconButton(
              onClick = {
                if (isDirty) {
                  document?.let {
                    onSaveDocument(it, paragraphs)
                    isDirty = false
                  }
                  reloadTrigger += 1
                }
                isPcEditMode = false
              },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("word_switch_to_pc_viewer"),
            ) {
              Icon(Icons.Rounded.Visibility, contentDescription = "Xem chuẩn Trang in PC")
            }
          }
          IconButton(
            onClick = {
              if (undoStack.isNotEmpty()) {
                redoStack.add(paragraphs)
                paragraphs = undoStack.removeAt(undoStack.lastIndex)
                isDirty = true
              }
            },
            enabled = undoStack.isNotEmpty(),
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Hoàn tác")
          }
          IconButton(
            onClick = { showFindReplaceBar = !showFindReplaceBar },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Rounded.FindReplace, contentDescription = "Tìm và thay thế")
          }
          IconButton(
            onClick = {
              document?.let {
                onSaveDocument(it, paragraphs)
                isDirty = false
                statusToast = "Đã lưu văn bản Word"
              }
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("word_save_button"),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = "Lưu tài liệu Word")
          }
          IconButton(
            onClick = { document?.let(onShare) },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = "Chia sẻ")
          }
        },
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .imePadding(),
    ) {
      OfficeRibbonTabBar(
        tabs = wordTabs,
        selectedTab = selectedTab,
        accentColor = DocBlue,
        isRibbonExpanded = isRibbonExpanded,
        onToggleRibbonExpanded = { isRibbonExpanded = !isRibbonExpanded },
        onSelectTab = { tab ->
          if (selectedTab == tab) {
            isRibbonExpanded = !isRibbonExpanded
          } else {
            selectedTab = tab
            isRibbonExpanded = true
          }
          if (tab != "Draw") isDrawMode = false
          if (tab == "Review") showFindReplaceBar = true
        },
      )

      if (isRibbonExpanded) when (selectedTab) {
        "File" -> RibbonGroupsRow {
          RibbonGroupCard(title = "Tài liệu", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Trang trắng mới",
                icon = Icons.Rounded.NoteAdd,
                accentColor = DocBlue,
                onClick = {
                  if (isDocumentBlank) {
                    statusToast = "Đang ở trang trắng trống"
                  } else {
                    showNewBlankConfirm = true
                  }
                },
              )
              CompactRibbonToolButton(
                label = "Lưu (.docx)",
                icon = Icons.Rounded.Save,
                accentColor = DocBlue,
                onClick = {
                  document?.let {
                    onSaveDocument(it, paragraphs)
                    isDirty = false
                    statusToast = "Đã lưu (.docx)"
                  }
                },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Lưu bản sao",
                icon = Icons.Rounded.FileCopy,
                accentColor = DocBlue,
                onClick = {
                  val titleBase = document?.title?.substringBeforeLast('.') ?: "van_ban"
                  scope.launch(Dispatchers.IO) {
                    val dir = File(context.filesDir, "offline_docs").apply { mkdirs() }
                    val copyFile = File(dir, "${titleBase}_copy_${System.currentTimeMillis()}.docx")
                    OfficeXmlCodec.writeDocx(copyFile, paragraphs)
                    withContext(Dispatchers.Main) {
                      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copyFile)
                      val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                      }
                      context.startActivity(Intent.createChooser(shareIntent, "Lưu hoặc chia sẻ bản sao Word"))
                    }
                  }
                },
              )
              CompactRibbonToolButton(
                label = "Đổi tên",
                icon = Icons.Rounded.DriveFileRenameOutline,
                accentColor = DocBlue,
                onClick = { document?.let(onRename) },
              )
            }
          }

          RibbonGroupCard(title = "Xuất & In", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Xuất PDF / In",
                icon = Icons.Rounded.PictureAsPdf,
                accentColor = PdfRed,
                onClick = { document?.let { onExportPdf(it, paragraphs) } },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Xem trước in",
                icon = Icons.Rounded.Print,
                selected = isPrintPreview,
                accentColor = DocBlue,
                onClick = { isPrintPreview = !isPrintPreview },
              )
            }
          }

          RibbonGroupCard(title = "Chia sẻ & Thông tin", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Chia sẻ",
                icon = Icons.Rounded.Share,
                accentColor = DocBlue,
                onClick = { document?.let(onShare) },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Thuộc tính",
                icon = Icons.Rounded.Info,
                accentColor = DocBlue,
                onClick = { showDocInfoDialog = true },
              )
            }
          }
        }

        "Home" -> RibbonGroupsRow {
          RibbonGroupCard(title = "Bộ nhớ tạm", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              CompactRibbonToolButton(
                label = "Hoàn tác",
                icon = Icons.AutoMirrored.Rounded.Undo,
                enabled = undoStack.isNotEmpty(),
                accentColor = DocBlue,
                onClick = {
                  if (undoStack.isNotEmpty()) {
                    redoStack.add(paragraphs)
                    paragraphs = undoStack.removeAt(undoStack.lastIndex)
                    isDirty = true
                  }
                },
              )
              CompactRibbonToolButton(
                label = "Làm lại",
                icon = Icons.AutoMirrored.Rounded.Redo,
                enabled = redoStack.isNotEmpty(),
                accentColor = DocBlue,
                onClick = {
                  if (redoStack.isNotEmpty()) {
                    undoStack.add(paragraphs)
                    paragraphs = redoStack.removeAt(redoStack.lastIndex)
                    isDirty = true
                  }
                },
              )
              CompactRibbonToolButton(
                label = "Chổi",
                icon = Icons.Rounded.FormatPaint,
                selected = formatPainterStyle != null,
                accentColor = SlideOrange,
                onClick = {
                  formatPainterStyle = if (formatPainterStyle != null) {
                    null
                  } else {
                    activePara?.also {
                      statusToast = "Chạm vào đoạn khác để áp định dạng"
                    }
                  }
                },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              CompactRibbonToolButton(
                label = "Chép",
                icon = Icons.Rounded.ContentCopy,
                enabled = activePara != null,
                accentColor = DocBlue,
                onClick = {
                  clipboardParagraph = activePara
                  statusToast = "Đã sao chép đoạn hiện tại"
                },
              )
              CompactRibbonToolButton(
                label = "Cắt",
                icon = Icons.Rounded.ContentCut,
                enabled = activePara != null && !isReadOnlyMode,
                accentColor = DocBlue,
                onClick = {
                  val p = activePara ?: return@CompactRibbonToolButton
                  clipboardParagraph = p
                  if (paragraphs.size <= 1) {
                    updateParagraphs(listOf(p.copy(text = "")))
                  } else {
                    val idx = activeParagraphIndex.coerceIn(0, paragraphs.lastIndex)
                    val next = paragraphs.toMutableList().apply { removeAt(idx) }
                    updateParagraphs(next)
                    activeParagraphIndex = (idx - 1).coerceAtLeast(0)
                  }
                },
              )
              CompactRibbonToolButton(
                label = "Dán",
                icon = Icons.Rounded.ContentPaste,
                enabled = clipboardParagraph != null && !isReadOnlyMode,
                accentColor = DocBlue,
                onClick = {
                  val clip = clipboardParagraph ?: return@CompactRibbonToolButton
                  insertParagraphAfterActive(clip.copy(id = "p_${System.currentTimeMillis()}"))
                },
              )
            }
          }

          RibbonGroupCard(title = "Phông chữ", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              CompactRibbonToolButton(
                label = "${OfficeFontRegistry.displayLabel(activePara?.fontFamilyName)} ▾",
                icon = Icons.Rounded.FontDownload,
                selected = true,
                accentColor = DocBlue,
                onClick = { showFontPickerDialog = true },
              )
              CompactRibbonToolButton(
                label = "A−",
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(fontSizeSp = (it.fontSizeSp - 2).coerceAtLeast(10)) }
                },
              )
              CompactRibbonToolButton(
                label = "${activePara?.fontSizeSp ?: 15}pt",
                selected = true,
                accentColor = DocBlue,
                onClick = {},
              )
              CompactRibbonToolButton(
                label = "A+",
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(fontSizeSp = (it.fontSizeSp + 2).coerceAtMost(36)) }
                },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              listOf(
                "Times New Roman" to "Times New Roman",
                "Roboto" to "Roboto",
                "Mono" to "Courier Prime",
              ).forEach { (quickLabel, targetName) ->
                CompactRibbonToolButton(
                  label = quickLabel,
                  selected = activePara?.fontFamilyName.equals(quickLabel, ignoreCase = true) ||
                    activePara?.fontFamilyName.equals(targetName, ignoreCase = true) ||
                    (quickLabel == "Roboto" && activePara?.fontFamilyName.equals("Sans", ignoreCase = true)),
                  accentColor = DocBlue,
                  onClick = { updateActiveParagraph { it.copy(fontFamilyName = targetName) } },
                )
              }
              CompactRibbonToolButton(
                label = "Aa",
                icon = Icons.Rounded.TextFields,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { p ->
                    val t = p.text
                    val transformed = when {
                      t.isBlank() -> t
                      t == t.uppercase(Locale.getDefault()) -> t.lowercase(Locale.getDefault())
                      t == t.lowercase(Locale.getDefault()) -> t.split(" ").joinToString(" ") { w ->
                        w.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
                      }
                      else -> t.uppercase(Locale.getDefault())
                    }
                    p.copy(text = transformed)
                  }
                },
              )
            }
          }

          RibbonGroupCard(title = "Định dạng & Màu", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              CompactRibbonToolButton(
                label = "B",
                icon = Icons.Rounded.FormatBold,
                selected = activePara?.isBold == true,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(isBold = !it.isBold) } },
              )
              CompactRibbonToolButton(
                label = "I",
                icon = Icons.Rounded.FormatItalic,
                selected = activePara?.isItalic == true,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(isItalic = !it.isItalic) } },
              )
              CompactRibbonToolButton(
                label = "U",
                icon = Icons.Rounded.FormatUnderlined,
                selected = activePara?.isUnderline == true,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(isUnderline = !it.isUnderline) } },
              )
              CompactRibbonToolButton(
                label = "S",
                icon = Icons.Rounded.FormatStrikethrough,
                selected = activePara?.isStrikethrough == true,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(isStrikethrough = !it.isStrikethrough) } },
              )
              CompactRibbonToolButton(
                label = "x²",
                selected = activePara?.isSuperscript == true,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(isSuperscript = !it.isSuperscript, isSubscript = false) }
                },
              )
              CompactRibbonToolButton(
                label = "x₂",
                selected = activePara?.isSubscript == true,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(isSubscript = !it.isSubscript, isSuperscript = false) }
                },
              )
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              listOf(
                "#0F172A" to Color(0xFF0F172A),
                "#1D63DC" to DocBlue,
                "#D13239" to PdfRed,
                "#168A53" to SheetGreen,
                "#7C3AED" to Color(0xFF7C3AED),
                "#B45309" to Color(0xFFB45309),
              ).forEach { (hex, col) ->
                Box(
                  modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(col)
                    .border(
                      width = if (activePara?.colorHex == hex) 2.5.dp else 1.dp,
                      color = if (activePara?.colorHex == hex) MaterialTheme.colorScheme.onSurface else Color.White,
                      shape = CircleShape,
                    )
                    .clickable { updateActiveParagraph { it.copy(colorHex = hex) } },
                )
              }
              CompactRibbonToolButton(
                label = "Tô sáng",
                icon = Icons.Rounded.FormatColorFill,
                selected = activePara?.highlightHex != null,
                accentColor = SlideOrange,
                onClick = {
                  val nextHl = when (activePara?.highlightHex) {
                    null -> "#FEF08A"
                    "#FEF08A" -> "#BBF7D0"
                    "#BBF7D0" -> "#BAE6FD"
                    "#BAE6FD" -> "#FBCFE8"
                    else -> null
                  }
                  updateActiveParagraph { it.copy(highlightHex = nextHl) }
                },
              )
              CompactRibbonToolButton(
                label = "Xóa kiểu",
                icon = Icons.Rounded.FormatClear,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph {
                    it.copy(
                      isHeading = false,
                      isBold = false,
                      isItalic = false,
                      isUnderline = false,
                      isStrikethrough = false,
                      isSuperscript = false,
                      isSubscript = false,
                      fontSizeSp = 15,
                      fontFamilyName = "Sans",
                      colorHex = "#0F172A",
                      highlightHex = null,
                      indentLevel = 0,
                      firstLineIndent = false,
                      hasBorderBox = false,
                      alignment = WordAlignment.LEFT,
                    )
                  }
                },
              )
            }
          }

          RibbonGroupCard(title = "Đoạn văn", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              CompactRibbonToolButton(
                label = "Trái",
                icon = Icons.AutoMirrored.Rounded.FormatAlignLeft,
                selected = activePara?.alignment == WordAlignment.LEFT,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(alignment = WordAlignment.LEFT) } },
              )
              CompactRibbonToolButton(
                label = "Giữa",
                icon = Icons.Rounded.FormatAlignCenter,
                selected = activePara?.alignment == WordAlignment.CENTER,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(alignment = WordAlignment.CENTER) } },
              )
              CompactRibbonToolButton(
                label = "Phải",
                icon = Icons.AutoMirrored.Rounded.FormatAlignRight,
                selected = activePara?.alignment == WordAlignment.RIGHT,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(alignment = WordAlignment.RIGHT) } },
              )
              CompactRibbonToolButton(
                label = "Đều",
                icon = Icons.Rounded.FormatAlignJustify,
                selected = activePara?.alignment == WordAlignment.JUSTIFY,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(alignment = WordAlignment.JUSTIFY) } },
              )
              CompactRibbonToolButton(
                label = "•",
                icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                selected = activePara?.text?.startsWith("• ") == true,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { p ->
                    val clean = p.text.removePrefix("• ").replace(Regex("^\\d+\\.\\s+"), "")
                    val next = if (p.text.startsWith("• ")) clean else "• $clean"
                    p.copy(text = next)
                  }
                },
              )
              CompactRibbonToolButton(
                label = "1.",
                icon = Icons.Rounded.FormatListNumbered,
                selected = activePara?.text?.matches(Regex("^\\d+\\.\\s.*")) == true,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { p ->
                    val isNumbered = p.text.matches(Regex("^\\d+\\.\\s.*"))
                    val clean = p.text.removePrefix("• ").replace(Regex("^\\d+\\.\\s+"), "")
                    val next = if (isNumbered) clean else "${activeParagraphIndex + 1}. $clean"
                    p.copy(text = next)
                  }
                },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              CompactRibbonToolButton(
                label = "Thụt +",
                icon = Icons.AutoMirrored.Rounded.FormatIndentIncrease,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(indentLevel = (it.indentLevel + 1).coerceAtMost(3)) }
                },
              )
              CompactRibbonToolButton(
                label = "Thụt −",
                icon = Icons.AutoMirrored.Rounded.FormatIndentDecrease,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(indentLevel = (it.indentLevel - 1).coerceAtLeast(0)) }
                },
              )
              CompactRibbonToolButton(
                label = "Thụt đầu dòng",
                selected = activePara?.firstLineIndent == true,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(firstLineIndent = !it.firstLineIndent) } },
              )
              CompactRibbonToolButton(
                label = "Khung",
                icon = Icons.Rounded.BorderAll,
                selected = activePara?.hasBorderBox == true,
                accentColor = DocBlue,
                onClick = { updateActiveParagraph { it.copy(hasBorderBox = !it.hasBorderBox) } },
              )
              CompactRibbonToolButton(
                label = "A→Z",
                icon = Icons.Rounded.SortByAlpha,
                accentColor = DocBlue,
                onClick = {
                  val nonEmpty = paragraphs.filter { it.text.isNotBlank() || it.tableData != null }
                  if (nonEmpty.size > 1) {
                    updateParagraphs(
                      nonEmpty.sortedBy { p ->
                        val keyText = if (p.tableData != null) OfficeXmlCodec.tablePlainText(p.tableData) else p.text
                        keyText.lowercase(Locale.getDefault())
                      }
                    )
                    statusToast = "Đã sắp xếp các đoạn theo A → Z"
                  }
                },
              )
              CompactRibbonToolButton(
                label = "¶",
                selected = showFormattingMarks,
                accentColor = DocBlue,
                onClick = { showFormattingMarks = !showFormattingMarks },
              )
            }
          }

          RibbonGroupCard(title = "Kiểu chữ (Styles)", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              CompactRibbonToolButton(
                label = "Normal",
                selected = activePara?.isHeading == false && activePara.fontSizeSp == 15,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(isHeading = false, isBold = false, isItalic = false, fontSizeSp = 15, colorHex = "#0F172A") }
                },
              )
              CompactRibbonToolButton(
                label = "Title",
                icon = Icons.Rounded.Title,
                selected = activePara?.isHeading == true && activePara.fontSizeSp >= 22,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(isHeading = true, isBold = true, fontSizeSp = 24, alignment = WordAlignment.CENTER, colorHex = "#0F2D6B") }
                },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              CompactRibbonToolButton(
                label = "Heading 1",
                selected = activePara?.isHeading == true && activePara.fontSizeSp in 19..21,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(isHeading = true, isBold = true, fontSizeSp = 20, colorHex = "#0F2D6B") }
                },
              )
              CompactRibbonToolButton(
                label = "Heading 2",
                selected = activePara?.isHeading == true && activePara.fontSizeSp in 16..18,
                accentColor = DocBlue,
                onClick = {
                  updateActiveParagraph { it.copy(isHeading = true, isBold = true, fontSizeSp = 17, colorHex = "#1D63DC") }
                },
              )
            }
          }
        }

        "Insert" -> RibbonGroupsRow {
          RibbonGroupCard(title = "Trang & Bảng", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Trang bìa",
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                accentColor = DocBlue,
                onClick = {
                  val cover = listOf(
                    WordParagraph(
                      id = "p_${System.currentTimeMillis()}_t",
                      text = "TIÊU ĐỀ TÀI LIỆU",
                      isHeading = true,
                      isBold = true,
                      fontSizeSp = 24,
                      alignment = WordAlignment.CENTER,
                      colorHex = "#0F2D6B",
                    ),
                    WordParagraph(
                      id = "p_${System.currentTimeMillis()}_s",
                      text = "Tác giả • Đơn vị • Ngày ${SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN")).format(Date())}",
                      isItalic = true,
                      fontSizeSp = 14,
                      alignment = WordAlignment.CENTER,
                      colorHex = "#475569",
                    ),
                    WordParagraph(
                      id = "p_${System.currentTimeMillis()}_b",
                      text = "─── Ngắt trang ───",
                      alignment = WordAlignment.CENTER,
                      colorHex = "#64748B",
                    ),
                  )
                  val next = if (isDocumentBlank) cover + WordParagraph(id = "p_${System.currentTimeMillis()}_end", text = "")
                  else cover + paragraphs
                  updateParagraphs(next)
                },
              )
              CompactRibbonToolButton(
                label = "Ngắt trang",
                icon = Icons.Rounded.HorizontalRule,
                accentColor = DocBlue,
                onClick = {
                  insertParagraphAfterActive(
                    WordParagraph(
                      id = "p_${System.currentTimeMillis()}",
                      text = "─── Ngắt trang ───",
                      alignment = WordAlignment.CENTER,
                      colorHex = "#64748B",
                    )
                  )
                },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Bảng biểu...",
                icon = Icons.Rounded.TableChart,
                accentColor = DocBlue,
                onClick = { showTablePickerDialog = true },
              )
              CompactRibbonToolButton(
                label = "Hộp văn bản",
                icon = Icons.Rounded.BorderAll,
                accentColor = DocBlue,
                onClick = {
                  insertParagraphAfterActive(
                    WordParagraph(
                      id = "p_${System.currentTimeMillis()}",
                      text = "Nội dung ghi chú nổi bật trong khung",
                      hasBorderBox = true,
                      highlightHex = "#EBF2FF",
                    )
                  )
                },
              )
            }
          }

          RibbonGroupCard(title = "Nội dung & Đầu trang", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Trích dẫn",
                icon = Icons.Rounded.FormatQuote,
                accentColor = DocBlue,
                onClick = {
                  insertParagraphAfterActive(
                    WordParagraph(
                      id = "p_${System.currentTimeMillis()}",
                      text = "“Trích dẫn quan trọng”",
                      isItalic = true,
                      indentLevel = 1,
                      highlightHex = "#EBF2FF",
                    )
                  )
                },
              )
              CompactRibbonToolButton(
                label = "Liên kết...",
                icon = Icons.Rounded.Link,
                accentColor = DocBlue,
                onClick = { showHyperlinkDialog = true },
              )
              CompactRibbonToolButton(
                label = "Bình luận",
                icon = Icons.Rounded.Comment,
                accentColor = DocBlue,
                onClick = { showCommentDialog = true },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Đầu/Chân trang",
                icon = Icons.Rounded.ViewHeadline,
                selected = headerText.isNotBlank() || footerText.isNotBlank(),
                accentColor = DocBlue,
                onClick = { showHeaderFooterDialog = true },
              )
              CompactRibbonToolButton(
                label = "Số trang",
                icon = Icons.Rounded.Numbers,
                selected = showPageNumbers,
                accentColor = DocBlue,
                onClick = { showPageNumbers = !showPageNumbers },
              )
              CompactRibbonToolButton(
                label = "Ngày giờ",
                icon = Icons.Rounded.CalendarToday,
                accentColor = DocBlue,
                onClick = {
                  val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN")).format(Date())
                  appendTextToActive(stamp)
                },
              )
            }
          }

          RibbonGroupCard(title = "Ký hiệu & Công thức", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Ký hiệu (Ω)...",
                accentColor = DocBlue,
                onClick = { showSymbolPickerDialog = true },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Phương trình (π)...",
                icon = Icons.Rounded.Functions,
                accentColor = DocBlue,
                onClick = { showEquationDialog = true },
              )
            }
          }
        }

        "Draw" -> DrawRibbonControls(
          isDrawMode = isDrawMode,
          isHighlighter = isHighlighter,
          selectedColor = penColor,
          strokeWidthPx = strokeWidth,
          canUndo = inkStrokes.isNotEmpty(),
          onToggleDrawMode = {
            if (isDrawMode && !isHighlighter) isDrawMode = false
            else {
              isHighlighter = false
              isDrawMode = true
            }
          },
          onToggleHighlighter = {
            if (isDrawMode && isHighlighter) isDrawMode = false
            else {
              isHighlighter = true
              isDrawMode = true
            }
          },
          onSelectColor = { penColor = it },
          onSelectWidth = { strokeWidth = it },
          onUndoStroke = { if (inkStrokes.isNotEmpty()) inkStrokes.removeAt(inkStrokes.lastIndex) },
          onClearStrokes = { inkStrokes.clear() },
        )

        "Design" -> RibbonGroupsRow {
          RibbonGroupCard(title = "Màu nền trang", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Giấy trắng",
                selected = paperColor == Color.White,
                accentColor = DocBlue,
                onClick = { paperColor = Color.White },
              )
              CompactRibbonToolButton(
                label = "Giấy kem",
                selected = paperColor == Color(0xFFFFFBF0),
                accentColor = DocBlue,
                onClick = { paperColor = Color(0xFFFFFBF0) },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Xám dịu",
                selected = paperColor == Color(0xFFF3F6FB),
                accentColor = DocBlue,
                onClick = { paperColor = Color(0xFFF3F6FB) },
              )
              CompactRibbonToolButton(
                label = "Xanh mát",
                selected = paperColor == Color(0xFFF0FDF4),
                accentColor = DocBlue,
                onClick = { paperColor = Color(0xFFF0FDF4) },
              )
            }
          }

          RibbonGroupCard(title = "Bộ định dạng & Khung", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Mẫu Học thuật (Times)",
                icon = Icons.Rounded.AutoFixHigh,
                accentColor = DocBlue,
                onClick = {
                  updateParagraphs(
                    paragraphs.mapIndexed { idx, p ->
                      if (idx == 0 || p.isHeading) {
                        p.copy(fontFamilyName = "Times New Roman", colorHex = "#0F2D6B", isBold = true)
                      } else {
                        p.copy(fontFamilyName = "Times New Roman", colorHex = "#1E293B", alignment = WordAlignment.JUSTIFY)
                      }
                    }
                  )
                },
              )
              CompactRibbonToolButton(
                label = if (watermarkText.isBlank()) "Chữ mờ..." else "Mờ: $watermarkText",
                icon = Icons.Rounded.BrandingWatermark,
                selected = watermarkText.isNotBlank(),
                accentColor = DocBlue,
                onClick = { showWatermarkDialog = true },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              listOf("Không viền" to 0, "Viền mảnh" to 1, "Viền đậm" to 2).forEach { (lbl, style) ->
                CompactRibbonToolButton(
                  label = lbl,
                  selected = pageBorderStyle == style,
                  accentColor = DocBlue,
                  onClick = { pageBorderStyle = style },
                )
              }
            }
          }
        }

        "Layout" -> RibbonGroupsRow {
          RibbonGroupCard(title = "Thiết lập trang", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = if (isLandscape) "Hướng: Ngang" else "Hướng: Dọc",
                selected = isLandscape,
                accentColor = DocBlue,
                onClick = { isLandscape = !isLandscape },
              )
              listOf("A4", "Letter").forEach { size ->
                CompactRibbonToolButton(
                  label = "Cỡ $size",
                  selected = paperSizeLabel == size,
                  accentColor = DocBlue,
                  onClick = { paperSizeLabel = size },
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              listOf("Lề hẹp" to 12, "Lề chuẩn" to 20, "Lề vừa" to 24, "Lề rộng" to 32).forEach { (label, dpVal) ->
                CompactRibbonToolButton(
                  label = label,
                  selected = horizontalMarginDp == dpVal,
                  accentColor = DocBlue,
                  onClick = { horizontalMarginDp = dpVal },
                )
              }
            }
          }

          RibbonGroupCard(title = "Giãn dòng & Đoạn", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              listOf("Giãn 1.0" to 1.05f, "1.15" to 1.2f, "1.35" to 1.35f, "1.5" to 1.5f, "2.0" to 1.9f).forEach { (label, mult) ->
                CompactRibbonToolButton(
                  label = label,
                  selected = lineHeightMultiplier == mult,
                  accentColor = DocBlue,
                  onClick = { lineHeightMultiplier = mult },
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              listOf("Đoạn 0" to 0, "Gọn 4" to 4, "Chuẩn 6" to 6, "Thoáng 12" to 12).forEach { (label, spDp) ->
                CompactRibbonToolButton(
                  label = label,
                  selected = paragraphSpacingDp == spDp,
                  accentColor = DocBlue,
                  onClick = { paragraphSpacingDp = spDp },
                )
              }
            }
          }
        }

        "References" -> RibbonGroupsRow {
          RibbonGroupCard(title = "Mục lục & Tham khảo", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Mục lục tự động",
                icon = Icons.Rounded.Toc,
                accentColor = DocBlue,
                onClick = {
                  val tocLines = if (headingsList.isEmpty()) {
                    listOf("MỤC LỤC (Chưa có đề mục — đặt Heading 1/2 để tạo mục lục tự động)")
                  } else {
                    listOf("MỤC LỤC") + headingsList.mapIndexed { idx, (_, h) -> "${idx + 1}. ${h.text}" }
                  }
                  val tocPara = WordParagraph(
                    id = "p_${System.currentTimeMillis()}_toc",
                    text = tocLines.joinToString("\n"),
                    hasBorderBox = true,
                    highlightHex = "#F8FAFC",
                    colorHex = "#0F2D6B",
                  )
                  val next = if (isDocumentBlank) listOf(tocPara, WordParagraph(id = "p_${System.currentTimeMillis()}_end", text = ""))
                  else listOf(tocPara) + paragraphs
                  updateParagraphs(next)
                  statusToast = "Đã chèn Mục lục tự động"
                },
              )
              CompactRibbonToolButton(
                label = "Chú thích cuối trang",
                icon = Icons.Rounded.NoteAdd,
                accentColor = DocBlue,
                onClick = {
                  val noteCount = paragraphs.count { it.text.trimStart().startsWith("[") } + 1
                  insertParagraphAfterActive(
                    WordParagraph(
                      id = "p_${System.currentTimeMillis()}",
                      text = "[$noteCount] Chú thích tham khảo nguồn tài liệu...",
                      fontSizeSp = 12,
                      isItalic = true,
                      colorHex = "#475569",
                    )
                  )
                },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Trích dẫn APA",
                icon = Icons.Rounded.FormatQuote,
                accentColor = DocBlue,
                onClick = {
                  insertParagraphAfterActive(
                    WordParagraph(
                      id = "p_${System.currentTimeMillis()}",
                      text = "Tài liệu tham khảo: Tác giả (2026). Tên công trình nghiên cứu. Nhà xuất bản Giáo dục.",
                      fontSizeSp = 13,
                      indentLevel = 1,
                    )
                  )
                },
              )
            }
          }
        }

        "Review" -> RibbonGroupsRow {
          RibbonGroupCard(title = "Soát lỗi & Bình luận", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Tìm & Thay thế",
                icon = Icons.Rounded.FindReplace,
                selected = showFindReplaceBar,
                accentColor = DocBlue,
                onClick = { showFindReplaceBar = !showFindReplaceBar },
              )
              CompactRibbonToolButton(
                label = "Chuẩn hóa dấu cách",
                icon = Icons.Rounded.Spellcheck,
                accentColor = DocBlue,
                onClick = {
                  var fixedCount = 0
                  val cleaned = paragraphs.map { p ->
                    val tbl = p.tableData
                    if (tbl != null) {
                      val cleanedRows = tbl.rows.map { row ->
                        row.copy(
                          cells = row.cells.map { cell ->
                            val normCell = cell.text
                              .replace(Regex(" {2,}"), " ")
                              .replace(Regex(" +([.,;:!?])"), "$1")
                            if (normCell != cell.text) fixedCount++
                            cell.copy(text = normCell)
                          }
                        )
                      }
                      p.copy(tableData = tbl.copy(rows = cleanedRows))
                    } else {
                      val normalized = p.text
                        .replace(Regex(" {2,}"), " ")
                        .replace(Regex(" +([.,;:!?])"), "$1")
                      if (normalized != p.text) fixedCount++
                      p.copy(text = normalized)
                    }
                  }
                  if (fixedCount > 0) {
                    updateParagraphs(cleaned)
                    statusToast = "Đã chuẩn hóa $fixedCount mục văn bản"
                  } else {
                    statusToast = "Văn bản không có lỗi khoảng trắng thừa"
                  }
                },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = if (activePara?.comment != null) "Sửa bình luận" else "Thêm bình luận",
                icon = Icons.Rounded.Comment,
                selected = activePara?.comment != null,
                accentColor = SlideOrange,
                onClick = { showCommentDialog = true },
              )
              CompactRibbonToolButton(
                label = if (isReadOnlyMode) "Mở khóa sửa" else "Khóa chỉ đọc",
                icon = Icons.Rounded.Lock,
                selected = isReadOnlyMode,
                accentColor = DocBlue,
                onClick = { isReadOnlyMode = !isReadOnlyMode },
              )
              CompactRibbonToolButton(
                label = "Thống kê ($totalWords từ)",
                icon = Icons.Rounded.Info,
                accentColor = DocBlue,
                onClick = { showDocInfoDialog = true },
              )
            }
          }
        }

        "View" -> RibbonGroupsRow {
          RibbonGroupCard(title = "Chế độ hiển thị", accentColor = DocBlue) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Bố cục In",
                icon = Icons.Rounded.Print,
                selected = isPrintPreview,
                accentColor = DocBlue,
                onClick = {
                  isPrintPreview = !isPrintPreview
                  if (isPrintPreview) isReadOnlyMode = false
                },
              )
              CompactRibbonToolButton(
                label = if (isReadOnlyMode) "Chế độ Đọc" else "Chế độ Sửa",
                icon = Icons.Rounded.Visibility,
                selected = isReadOnlyMode,
                accentColor = DocBlue,
                onClick = { isReadOnlyMode = !isReadOnlyMode },
              )
              CompactRibbonToolButton(
                label = "Dàn ý",
                icon = Icons.Rounded.Toc,
                selected = isOutlineView,
                accentColor = DocBlue,
                onClick = { isOutlineView = !isOutlineView },
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              CompactRibbonToolButton(
                label = "Đếm từ",
                selected = showWordCountBar,
                accentColor = DocBlue,
                onClick = { showWordCountBar = !showWordCountBar },
              )
            }
          }

          RibbonGroupCard(title = "Thu phóng", accentColor = DocBlue) {
            ZoomAutoFitBar(
              zoomScale = zoomScale,
              accentColor = DocBlue,
              onZoomOut = { zoomScale = (zoomScale - 0.15f).coerceAtLeast(0.5f) },
              onAutoFit = { zoomScale = 1.0f },
              onZoomIn = { zoomScale = (zoomScale + 0.15f).coerceAtMost(2.5f) },
            )
          }
        }
      }

      statusToast?.let { msg ->
        Surface(
          color = DocBlue.copy(alpha = 0.10f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.labelMedium,
            color = DocBlue,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }
      }

      if (showFindReplaceBar) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 1.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = findQuery,
                onValueChange = { findQuery = it },
                placeholder = { Text("Tìm cụm từ...", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
                value = replaceQuery,
                onValueChange = { replaceQuery = it },
                placeholder = { Text("Thay thế bằng...", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = { showFindReplaceBar = false }) {
                Icon(Icons.Rounded.Close, contentDescription = "Đóng thanh tìm kiếm")
              }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                  checked = findMatchCase,
                  onCheckedChange = { findMatchCase = it },
                )
                Text(
                  text = if (findQuery.isBlank()) "Phân biệt HOA/thường" else "$matchCount kết quả",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Button(
                onClick = {
                  if (findQuery.isNotBlank()) {
                    val opts = if (findMatchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
                    val regex = Regex(Regex.escape(findQuery), opts)
                    updateParagraphs(
                      paragraphs.map { p ->
                        val tbl = p.tableData
                        if (tbl != null) {
                          p.copy(
                            tableData = tbl.copy(
                              rows = tbl.rows.map { row ->
                                row.copy(
                                  cells = row.cells.map { cell ->
                                    cell.copy(text = regex.replace(cell.text, replaceQuery))
                                  }
                                )
                              }
                            )
                          )
                        } else {
                          p.copy(text = regex.replace(p.text, replaceQuery))
                        }
                      }
                    )
                  }
                },
                enabled = findQuery.isNotBlank() && matchCount > 0 && !isReadOnlyMode,
              ) {
                Text("Thay tất cả")
              }
            }
          }
        }
      }

      if (isOutlineView) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(
              text = "Dàn ý tài liệu (${headingsList.size} đề mục)",
              style = MaterialTheme.typography.labelMedium,
              color = DocBlue,
            )
            if (headingsList.isNotEmpty()) {
              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 4.dp),
              ) {
                itemsIndexed(headingsList) { _, (paraIdx, heading) ->
                  FilterChip(
                    selected = activeParagraphIndex == paraIdx,
                    onClick = {
                      activeParagraphIndex = paraIdx
                      scope.launch { listState.animateScrollToItem(paraIdx) }
                    },
                    label = {
                      Text(
                        text = heading.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                  )
                }
              }
            }
          }
        }
      }

      HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("word_ribbon_divider"),
      )

      if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else {
        // Word Canvas with Strict Auto-Fit Zoom Reflow (50%..250%):
        // Text and tables always reflow cleanly inside BoxWithConstraints maxWidth at any zoom level.
        BoxWithConstraints(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .twoFingerPinchZoom(
              currentZoom = zoomScale,
              minZoom = 0.5f,
              maxZoom = 2.5f,
            ) { zoomScale = it },
          contentAlignment = Alignment.TopCenter,
        ) {
          val maxPaperCap = if (isLandscape) 920.dp else 760.dp
          val maxPaperWidth = minOf(maxWidth, maxPaperCap)
          val adaptiveOuterPadding = (10f / zoomScale.coerceAtLeast(0.75f)).coerceIn(3f, 14f).dp
          val adaptiveHorizontalMargin = (horizontalMarginDp / zoomScale.coerceAtLeast(0.75f)).coerceIn(6f, 28f).dp
          val borderStroke = when (pageBorderStyle) {
            0 -> null
            2 -> BorderStroke(2.dp, DocBlue.copy(alpha = 0.55f))
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
          }

          Box(
            modifier = Modifier
              .width(maxPaperWidth)
              .fillMaxSize()
              .padding(horizontal = adaptiveOuterPadding, vertical = 10.dp),
          ) {
            Surface(
              modifier = Modifier.fillMaxSize(),
              shape = RoundedCornerShape(if (isPrintPreview) 6.dp else 12.dp),
              color = paperColor,
              shadowElevation = if (isPrintPreview) 4.dp else 2.dp,
              border = borderStroke,
            ) {
              Box(modifier = Modifier.fillMaxSize()) {
                // Background Watermark layer
                if (watermarkText.isNotBlank()) {
                  Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = watermarkText.uppercase(Locale.getDefault()),
                      style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.sp,
                      ),
                      color = Color(0xFF94A3B8).copy(alpha = 0.16f),
                      textAlign = TextAlign.Center,
                      modifier = Modifier
                        .rotate(-30f)
                        .padding(16.dp),
                    )
                  }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                  // Optional Document Header strip
                  if (headerText.isNotBlank()) {
                    Text(
                      text = headerText,
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF64748B),
                      textAlign = TextAlign.End,
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = adaptiveHorizontalMargin, vertical = 8.dp),
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                  }

                  // Seamless blank paper LazyColumn + open bottom click space
                  LazyColumn(
                    state = listState,
                    modifier = Modifier
                      .weight(1f)
                      .fillMaxWidth(),
                    contentPadding = PaddingValues(
                      horizontal = adaptiveHorizontalMargin,
                      vertical = 20.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(paragraphSpacingDp.dp),
                  ) {
                    itemsIndexed(paragraphs, key = { _, p -> p.id }) { index, para ->
                      val isSelected = index == activeParagraphIndex && !isReadOnlyMode && !isPrintPreview
                      val hasSearchHit = findQuery.isNotBlank() &&
                        para.text.contains(findQuery, ignoreCase = !findMatchCase)

                      val textAlign = when (para.alignment) {
                        WordAlignment.LEFT -> TextAlign.Start
                        WordAlignment.CENTER -> TextAlign.Center
                        WordAlignment.RIGHT -> TextAlign.End
                        WordAlignment.JUSTIFY -> TextAlign.Justify
                      }
                      val fontFamily = remember(para.fontFamilyName) {
                        OfficeFontRegistry.resolveFontFamily(para.fontFamilyName)
                      }
                      val decorations = buildList {
                        if (para.isUnderline) add(TextDecoration.Underline)
                        if (para.isStrikethrough) add(TextDecoration.LineThrough)
                      }
                      val textDecoration = when (decorations.size) {
                        0 -> TextDecoration.None
                        1 -> decorations.first()
                        else -> TextDecoration.combine(decorations)
                      }

                      val baseSize = (para.fontSizeSp * zoomScale).coerceIn(7f, 44f)
                      val effectiveSizeSp = if (para.isSuperscript || para.isSubscript) baseSize * 0.78f else baseSize
                      val baselineShift = when {
                        para.isSuperscript -> BaselineShift.Superscript
                        para.isSubscript -> BaselineShift.Subscript
                        else -> BaselineShift.None
                      }
                      val resolvedColor = parseHexColorSafe(para.colorHex)
                      val textStyle = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = effectiveSizeSp.sp,
                        lineHeight = (baseSize * lineHeightMultiplier).sp,
                        fontWeight = if (para.isBold || para.isHeading) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (para.isItalic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = textDecoration,
                        baselineShift = baselineShift,
                        textAlign = textAlign,
                        color = resolvedColor,
                      )

                      val highlightBg = when {
                        hasSearchHit -> Color(0xFFFEF08A)
                        para.highlightHex != null -> parseHexColorSafe(para.highlightHex)
                        else -> Color.Transparent
                      }

                      val startIndent = (para.indentLevel * 14).coerceAtMost(42).dp
                      val firstLineExtra = if (para.firstLineIndent) 16.dp else 0.dp
                      val paraFocus = remember(para.id) {
                        focusRequesters.getOrPut(para.id) { FocusRequester() }
                      }

                      val displayedParagraphText = if (showFormattingMarks) {
                        para.text.replace(" ", "·") + "¶"
                      } else {
                        para.text
                      }

                      val tableData = para.tableData
                      if (tableData != null) {
                        WordTableBlock(
                          table = tableData,
                          fontFamily = fontFamily,
                          baseFontSizeSp = para.fontSizeSp,
                          zoomScale = zoomScale,
                          readOnly = isReadOnlyMode || isDrawMode || isPrintPreview,
                          isSelected = isSelected,
                          findQuery = findQuery,
                          findMatchCase = findMatchCase,
                          onSelectTable = { activeParagraphIndex = index },
                          onUpdateTable = { updatedTable ->
                            updateParagraphs(
                              paragraphs.mapIndexed { i, item ->
                                if (i == index) item.copy(tableData = updatedTable) else item
                              },
                              recordHistory = false,
                            )
                          },
                          onDeleteTable = {
                            if (paragraphs.size <= 1) {
                              updateParagraphs(OfficeXmlCodec.defaultWordParagraphs())
                              activeParagraphIndex = 0
                            } else {
                              val next = paragraphs.toMutableList().apply { removeAt(index) }
                              updateParagraphs(next)
                              activeParagraphIndex = (index - 1).coerceAtLeast(0)
                            }
                          },
                        )
                      } else {
                        Column(
                          modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = startIndent)
                            .background(highlightBg, RoundedCornerShape(4.dp))
                            .then(
                              if (para.hasBorderBox) {
                                Modifier
                                  .border(1.dp, DocBlue.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                  .padding(horizontal = 10.dp, vertical = 8.dp)
                              } else {
                                Modifier
                              }
                            ),
                        ) {
                          Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                          ) {
                            if (isSelected && paragraphs.size > 1) {
                              Box(
                                modifier = Modifier
                                  .padding(top = 4.dp, end = 6.dp)
                                  .width(2.5.dp)
                                  .height(18.dp)
                                  .background(DocBlue.copy(alpha = 0.5f), RoundedCornerShape(2.dp)),
                              )
                            }

                            Box(
                              modifier = Modifier
                                .weight(1f)
                                .padding(start = firstLineExtra),
                            ) {
                              if (isReadOnlyMode || isDrawMode || isPrintPreview || showFormattingMarks) {
                              Text(
                                text = displayedParagraphText.ifEmpty { " " },
                                style = textStyle,
                                softWrap = true,
                                modifier = Modifier
                                  .fillMaxWidth()
                                  .clickable {
                                    activeParagraphIndex = index
                                    formatPainterStyle?.let { painter ->
                                      updateActiveParagraph { target ->
                                        target.copy(
                                          isHeading = painter.isHeading,
                                          isBold = painter.isBold,
                                          isItalic = painter.isItalic,
                                          isUnderline = painter.isUnderline,
                                          isStrikethrough = painter.isStrikethrough,
                                          fontSizeSp = painter.fontSizeSp,
                                          fontFamilyName = painter.fontFamilyName,
                                          colorHex = painter.colorHex,
                                          highlightHex = painter.highlightHex,
                                          alignment = painter.alignment,
                                        )
                                      }
                                      formatPainterStyle = null
                                      statusToast = "Đã sao chép định dạng sang đoạn ${index + 1}"
                                    }
                                  },
                              )
                            } else {
                              BasicTextField(
                                value = para.text,
                                onValueChange = { updatedText ->
                                  activeParagraphIndex = index
                                  if (updatedText.contains('\n')) {
                                    val splitLines = updatedText.split('\n')
                                    val base = paragraphs[index]
                                    val wasBullet = base.text.startsWith("• ")
                                    val numMatch = Regex("^(\\d+)\\.\\s.*").find(base.text)

                                    val replacement = splitLines.mapIndexed { lineIdx, seg ->
                                      if (lineIdx == 0) {
                                        base.copy(text = seg)
                                      } else {
                                        val autoPrefix = when {
                                          wasBullet && seg.isEmpty() -> "• "
                                          numMatch != null && seg.isEmpty() ->
                                            "${(numMatch.groupValues[1].toIntOrNull() ?: 1) + lineIdx}. "
                                          else -> ""
                                        }
                                        base.copy(
                                          id = "p_${System.currentTimeMillis()}_$lineIdx",
                                          text = autoPrefix + seg,
                                          isHeading = false,
                                          fontSizeSp = if (base.isHeading) 15 else base.fontSizeSp,
                                          isBold = if (base.isHeading) false else base.isBold,
                                        )
                                      }
                                    }
                                    val rebuilt = paragraphs.toMutableList().apply {
                                      removeAt(index)
                                      addAll(index, replacement)
                                    }
                                    updateParagraphs(rebuilt)
                                    val lastNewIdx = (index + replacement.lastIndex).coerceIn(0, rebuilt.lastIndex)
                                    activeParagraphIndex = lastNewIdx
                                    pendingFocusParagraphId = rebuilt[lastNewIdx].id
                                  } else {
                                    updateParagraphs(
                                      paragraphs.mapIndexed { i, item ->
                                        if (i == index) item.copy(text = updatedText) else item
                                      },
                                      recordHistory = false,
                                    )
                                  }
                                },
                                textStyle = textStyle,
                                cursorBrush = SolidColor(DocBlue),
                                modifier = Modifier
                                  .fillMaxWidth()
                                  .focusRequester(paraFocus)
                                  .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                      activeParagraphIndex = index
                                      formatPainterStyle?.let { painter ->
                                        updateParagraphs(
                                          paragraphs.mapIndexed { i, target ->
                                            if (i == index) {
                                              target.copy(
                                                isHeading = painter.isHeading,
                                                isBold = painter.isBold,
                                                isItalic = painter.isItalic,
                                                isUnderline = painter.isUnderline,
                                                isStrikethrough = painter.isStrikethrough,
                                                fontSizeSp = painter.fontSizeSp,
                                                fontFamilyName = painter.fontFamilyName,
                                                colorHex = painter.colorHex,
                                                highlightHex = painter.highlightHex,
                                                alignment = painter.alignment,
                                              )
                                            } else target
                                          }
                                        )
                                        formatPainterStyle = null
                                        statusToast = "Đã áp định dạng từ Chổi định dạng"
                                      }
                                    }
                                  },
                                decorationBox = { innerTextField ->
                                  Box(modifier = Modifier.fillMaxWidth()) {
                                    if (isDocumentBlank && index == 0) {
                                      Text(
                                        text = "Nhập văn bản...",
                                        style = textStyle.copy(color = Color(0xFFCBD5E1)),
                                      )
                                    }
                                    innerTextField()
                                  }
                                },
                              )
                            }
                          }
                        }

                          if (!para.comment.isNullOrBlank()) {
                            Surface(
                              shape = RoundedCornerShape(6.dp),
                              color = Color(0xFFFEF3C7),
                              modifier = Modifier.padding(top = 4.dp),
                            ) {
                              Text(
                                text = "Bình luận: ${para.comment}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF92400E),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                              )
                            }
                          }
                        }
                      }
                    }

                    // Open blank canvas floor below text: tapping anywhere on empty sheet focuses last line immediately
                    item(key = "open_blank_sheet_floor") {
                      val interaction = remember { MutableInteractionSource() }
                      Box(
                        modifier = Modifier
                          .fillMaxWidth()
                          .heightIn(min = 340.dp)
                          .clickable(
                            interactionSource = interaction,
                            indication = null,
                            enabled = !isReadOnlyMode && !isDrawMode && !isPrintPreview,
                          ) {
                            val lastIdx = paragraphs.lastIndex.coerceAtLeast(0)
                            activeParagraphIndex = lastIdx
                            paragraphs.getOrNull(lastIdx)?.id?.let { id ->
                              runCatching { focusRequesters[id]?.requestFocus() }
                            }
                          },
                      )
                    }
                  }

                  // Optional Document Footer strip
                  if (footerText.isNotBlank() || showPageNumbers) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = adaptiveHorizontalMargin, vertical = 6.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = footerText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      if (showPageNumbers) {
                        val estPages = (totalWords / 350 + 1).coerceAtLeast(1)
                        Text(
                          text = "$paperSizeLabel • Trang 1/$estPages",
                          style = MaterialTheme.typography.labelSmall,
                          color = Color(0xFF64748B),
                        )
                      }
                    }
                  }
                }

                InkOverlayCanvas(
                  strokes = inkStrokes,
                  isDrawEnabled = isDrawMode,
                  penColor = if (isHighlighter) penColor.copy(alpha = 0.32f) else penColor,
                  strokeWidthPx = if (isHighlighter) strokeWidth * 2.2f else strokeWidth,
                  onAddStroke = { inkStrokes.add(it) },
                )
              }
            }
          }
        }

        if (showWordCountBar) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${paragraphs.size} đoạn • $totalWords từ • $totalChars ký tự",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              ZoomAutoFitBar(
                zoomScale = zoomScale,
                accentColor = DocBlue,
                onZoomOut = { zoomScale = (zoomScale - 0.15f).coerceAtLeast(0.5f) },
                onAutoFit = { zoomScale = 1.0f },
                onZoomIn = { zoomScale = (zoomScale + 0.15f).coerceAtMost(2.5f) },
              )
            }
          }
        }
      }
    }
  }

  // --- Dialogs for Word Tools ---

  if (showNewBlankConfirm) {
    AlertDialog(
      onDismissRequest = { showNewBlankConfirm = false },
      title = { Text("Tạo trang trắng mới?") },
      text = { Text("Thao tác này sẽ xóa nội dung hiện tại trong khung soạn thảo để bắt đầu một trang Word trắng mới.") },
      confirmButton = {
        Button(
          onClick = {
            updateParagraphs(OfficeXmlCodec.defaultWordParagraphs())
            activeParagraphIndex = 0
            headerText = ""
            footerText = ""
            watermarkText = ""
            inkStrokes.clear()
            showNewBlankConfirm = false
            pendingFocusParagraphId = "p_0"
          },
        ) { Text("Tạo trang trắng") }
      },
      dismissButton = {
        TextButton(onClick = { showNewBlankConfirm = false }) { Text("Hủy") }
      },
    )
  }

  if (showTablePickerDialog) {
    var cols by remember { mutableIntStateOf(3) }
    var rows by remember { mutableIntStateOf(3) }
    AlertDialog(
      onDismissRequest = { showTablePickerDialog = false },
      title = { Text("Chèn bảng biểu ($rows dòng × $cols cột)") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Chọn nhanh kích thước bảng:", style = MaterialTheme.typography.bodyMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2 to 2, 3 to 3, 4 to 3, 4 to 4, 5 to 4).forEach { (r, c) ->
              FilterChip(
                selected = rows == r && cols == c,
                onClick = { rows = r; cols = c },
                label = { Text("$r × $c") },
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val headerRow = WordTableRow(
              cells = (1..cols).map { c ->
                WordTableCell(text = "Cột $c", isHeader = true, isBold = true)
              },
              isHeaderRow = true,
            )
            val bodyRows = (2..rows).map { r ->
              WordTableRow(
                cells = (1..cols).map { c ->
                  WordTableCell(text = "Ô ${r}_$c")
                },
                isHeaderRow = false,
              )
            }
            val tablePara = WordParagraph(
              id = "p_${System.currentTimeMillis()}",
              text = "",
              tableData = WordTableData(rows = listOf(headerRow) + bodyRows),
            )
            insertParagraphAfterActive(tablePara, focusNew = false)
            showTablePickerDialog = false
          },
        ) { Text("Chèn bảng") }
      },
      dismissButton = {
        TextButton(onClick = { showTablePickerDialog = false }) { Text("Hủy") }
      },
    )
  }

  if (showSymbolPickerDialog) {
    AlertDialog(
      onDismissRequest = { showSymbolPickerDialog = false },
      title = { Text("Chèn ký hiệu đặc biệt (Ω)") },
      text = {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          wordSymbols.forEach { sym ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                  appendTextToActive(sym)
                  showSymbolPickerDialog = false
                },
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(text = sym, style = MaterialTheme.typography.titleMedium)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showSymbolPickerDialog = false }) { Text("Đóng") }
      },
    )
  }

  if (showEquationDialog) {
    AlertDialog(
      onDismissRequest = { showEquationDialog = false },
      title = { Text("Chèn công thức toán học (π)") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          wordEquations.forEach { (formula, desc) ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  appendTextToActive(formula)
                  showEquationDialog = false
                },
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(formula, style = MaterialTheme.typography.titleSmall, color = DocBlue)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showEquationDialog = false }) { Text("Đóng") }
      },
    )
  }

  if (showHyperlinkDialog) {
    var linkLabel by remember { mutableStateOf("") }
    var linkUrl by remember { mutableStateOf("https://") }
    AlertDialog(
      onDismissRequest = { showHyperlinkDialog = false },
      title = { Text("Chèn liên kết (Hyperlink)") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = linkLabel,
            onValueChange = { linkLabel = it },
            label = { Text("Văn bản hiển thị") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = linkUrl,
            onValueChange = { linkUrl = it },
            label = { Text("Địa chỉ web (URL)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val formatted = if (linkLabel.isBlank()) linkUrl else "${linkLabel.trim()} (${linkUrl.trim()})"
            appendTextToActive(formatted)
            showHyperlinkDialog = false
          },
          enabled = linkUrl.isNotBlank(),
        ) { Text("Chèn") }
      },
      dismissButton = {
        TextButton(onClick = { showHyperlinkDialog = false }) { Text("Hủy") }
      },
    )
  }

  if (showHeaderFooterDialog) {
    var hDraft by remember { mutableStateOf(headerText) }
    var fDraft by remember { mutableStateOf(footerText) }
    AlertDialog(
      onDismissRequest = { showHeaderFooterDialog = false },
      title = { Text("Đầu trang & Chân trang") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = hDraft,
            onValueChange = { hDraft = it },
            label = { Text("Đầu trang (Header)") },
            placeholder = { Text("Ví dụ: Giáo trình học tập") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = fDraft,
            onValueChange = { fDraft = it },
            label = { Text("Chân trang (Footer)") },
            placeholder = { Text("Ví dụ: Edu Office • Tài liệu lưu hành nội bộ") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            headerText = hDraft.trim()
            footerText = fDraft.trim()
            showHeaderFooterDialog = false
          },
        ) { Text("Áp dụng") }
      },
      dismissButton = {
        TextButton(onClick = { showHeaderFooterDialog = false }) { Text("Hủy") }
      },
    )
  }

  if (showWatermarkDialog) {
    var customWm by remember { mutableStateOf(watermarkText) }
    AlertDialog(
      onDismissRequest = { showWatermarkDialog = false },
      title = { Text("Chữ mờ nền trang (Watermark)") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to "Không", "BẢN NHÁP" to "BẢN NHÁP", "MẬT" to "MẬT", "EDU OFFICE" to "EDU OFFICE").forEach { (valTxt, lbl) ->
              FilterChip(
                selected = customWm == valTxt,
                onClick = { customWm = valTxt },
                label = { Text(lbl) },
              )
            }
          }
          OutlinedTextField(
            value = customWm,
            onValueChange = { customWm = it },
            label = { Text("Chữ mờ tùy chỉnh") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            watermarkText = customWm.trim()
            showWatermarkDialog = false
          },
        ) { Text("Áp dụng") }
      },
      dismissButton = {
        TextButton(onClick = { showWatermarkDialog = false }) { Text("Hủy") }
      },
    )
  }

  if (showCommentDialog) {
    var commentDraft by remember(activeParagraphIndex) {
      mutableStateOf(activePara?.comment.orEmpty())
    }
    AlertDialog(
      onDismissRequest = { showCommentDialog = false },
      title = { Text("Bình luận đoạn ${activeParagraphIndex + 1}") },
      text = {
        OutlinedTextField(
          value = commentDraft,
          onValueChange = { commentDraft = it },
          placeholder = { Text("Nhập nhận xét cho đoạn văn bản này...") },
          maxLines = 4,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            updateActiveParagraph { it.copy(comment = commentDraft.trim().ifBlank { null }) }
            showCommentDialog = false
          },
        ) { Text("Lưu bình luận") }
      },
      dismissButton = {
        TextButton(onClick = { showCommentDialog = false }) { Text("Hủy") }
      },
    )
  }

  if (showDocInfoDialog) {
    val readingMins = (totalWords / 180.0).coerceAtLeast(0.5)
    val estPages = (totalWords / 350 + 1).coerceAtLeast(1)
    AlertDialog(
      onDismissRequest = { showDocInfoDialog = false },
      title = { Text("Thuộc tính & Thống kê Word") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Tên tệp: ${document?.title.orEmpty()}")
          Text("Khổ giấy: $paperSizeLabel (${if (isLandscape) "Ngang" else "Dọc"})")
          Text("Số trang ước tính: $estPages trang")
          Text("Số đoạn văn: ${paragraphs.size}")
          Text("Số từ: $totalWords từ")
          Text("Ký tự (kể cả dấu cách): $totalChars")
          Text("Ký tự (không dấu cách): $totalCharsNoSpaces")
          Text(String.format(Locale.US, "Thời gian đọc ước tính: %.1f phút", readingMins))
        }
      },
      confirmButton = {
        TextButton(onClick = { showDocInfoDialog = false }) { Text("Đóng") }
      },
    )
  }

  if (showFontPickerDialog) {
    FontPickerDialog(
      currentFontName = activePara?.fontFamilyName,
      accentColor = DocBlue,
      onSelectFont = { spec ->
        updateActiveParagraph { it.copy(fontFamilyName = spec.displayName) }
        statusToast = "Đã đổi font chữ sang ${spec.displayName}"
      },
      onDismiss = { showFontPickerDialog = false },
    )
  }
}

private fun parseHexColorSafe(hex: String): Color =
  runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF0F172A))
