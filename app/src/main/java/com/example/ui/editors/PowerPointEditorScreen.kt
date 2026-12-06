package com.example.ui.editors

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.OfficeDocument
import com.example.data.util.LegacyOfficeReader
import com.example.data.util.OfficeXmlCodec
import com.example.data.util.PptxDeckDocument
import com.example.data.util.PptxEffectsSessionStore
import com.example.data.util.PptxLayoutParser
import com.example.data.util.PresentationModel
import com.example.data.util.SlideAnimationTrigger
import com.example.data.util.SlideData
import com.example.data.util.SlideEmphasisAnimation
import com.example.data.util.SlideEntranceAnimation
import com.example.data.util.SlideLayoutKind
import com.example.data.util.SlideShapeItem
import com.example.data.util.SlideShapeKind
import com.example.data.util.SlideThemeStyle
import com.example.data.util.SlideTransitionDirection
import com.example.data.util.SlideTransitionType
import com.example.data.util.WordAlignment
import com.example.ui.theme.DocBlue
import com.example.ui.theme.PdfRed
import com.example.ui.theme.SheetGreen
import com.example.ui.theme.SlideOrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val PPT_HEADER_ORANGE = 0xFFB7472A

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PowerPointEditorScreen(
  docId: String,
  loadDocument: suspend (String) -> OfficeDocument?,
  onBack: () -> Unit,
  onSaveDocument: (OfficeDocument, PresentationModel) -> Unit,
  onExportPdf: (OfficeDocument, PresentationModel) -> Unit,
  onRename: (OfficeDocument) -> Unit,
  onShare: (OfficeDocument) -> Unit,
  onSavePptxDeck: (OfficeDocument, PptxDeckDocument, String?, (OfficeDocument) -> Unit) -> Unit = { _, _, _, _ -> },
  onSavePptxAsUri: (android.net.Uri, PptxDeckDocument) -> Unit = { _, _ -> },
  onExportPptxDeckPdf: (OfficeDocument, PptxDeckDocument) -> Unit = { _, _ -> },
  onOpenLocalPptxUri: (android.net.Uri) -> Unit = {},
) {
  val context = LocalContext.current
  var document by remember(docId) { mutableStateOf<OfficeDocument?>(null) }
  var isLoading by remember(docId) { mutableStateOf(true) }
  var pptxDeck by remember(docId) { mutableStateOf<PptxDeckDocument?>(null) }
  var isPcEditMode by rememberSaveable(docId) { mutableStateOf(false) }
  var isPcSlideshowActive by rememberSaveable(docId) { mutableStateOf(false) }
  var showLegacyPptDialog by remember(docId) { mutableStateOf(false) }
  var deck by remember(docId) {
    mutableStateOf(
      PresentationModel(
        slides = listOf(SlideData(id = "s_0", title = "", bodyLines = emptyList(), layoutKind = SlideLayoutKind.BLANK)),
        theme = SlideThemeStyle.MINIMAL_WHITE,
        showSlideNumbers = false,
      )
    )
  }
  var selectedIndex by rememberSaveable(docId) { mutableIntStateOf(0) }

  // Automatically clean up extracted temporary ppt/media/* cache files when closing the document
  DisposableEffect(pptxDeck?.cacheDirPath) {
    val cachePath = pptxDeck?.cacheDirPath
    onDispose {
      PptxLayoutParser.cleanupCacheDir(cachePath, context.cacheDir)
    }
  }

  // Undo / Redo stacks
  val undoStack = remember(docId) { mutableStateListOf<PresentationModel>() }
  val redoStack = remember(docId) { mutableStateListOf<PresentationModel>() }

  // Slide Show Launch State (Editor fallback)
  var isSlideshowActive by remember { mutableStateOf(false) }
  var slideshowStartIndex by remember { mutableIntStateOf(0) }
  var slideshowPresenterMode by remember { mutableStateOf(false) }

  // Ribbon & Workspace state
  var selectedTab by remember { mutableStateOf("Home") }
  var isRibbonExpanded by remember { mutableStateOf(true) }
  var showNotesPane by remember { mutableStateOf(true) }
  var showSlideSorter by remember { mutableStateOf(false) }
  var showAnimationOrderBadges by remember { mutableStateOf(false) }
  var zoomScale by remember { mutableFloatStateOf(1.0f) }

  // Live Effect Preview inside editor stage
  var isPreviewingEffect by remember { mutableStateOf(false) }
  var previewReplayKey by remember { mutableIntStateOf(0) }
  var previewRevealedSteps by remember { mutableIntStateOf(Int.MAX_VALUE) }
  val previewStageAnim = remember { Animatable(1f) }
  val scope = rememberCoroutineScope()

  // Dialogs
  var showFontPicker by remember { mutableStateOf(false) }
  var showShapeDialog by remember { mutableStateOf(false) }
  var showTableDialog by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  // Draw ink state
  var isDrawMode by remember { mutableStateOf(false) }
  var isHighlighter by remember { mutableStateOf(false) }
  var penColor by remember { mutableStateOf(SlideOrange) }
  var strokeWidthPx by remember { mutableFloatStateOf(10f) }
  val inkStrokes = remember { mutableStateListOf<InkStroke>() }

  LaunchedEffect(docId) {
    isLoading = true
    val doc = loadDocument(docId)
    document = doc
    val (parsedPptx, parsedModel) = withContext(Dispatchers.IO) {
      val file = doc?.localOfflinePath?.let { File(it) }
      if (file != null && file.exists()) {
        val rawDeck = PptxLayoutParser.parsePptx(
          file = file,
          appCacheDir = context.cacheDir,
          titleHint = doc.title,
        )
        val pcDeck = if (!rawDeck.isLegacyPpt && rawDeck.slides.isNotEmpty()) {
          PptxEffectsSessionStore.applySavedEffects(context, docId, rawDeck)
        } else {
          rawDeck
        }
        val editModel = if (pcDeck.isLegacyPpt) {
          LegacyOfficeReader.readLegacyPptFile(file)
        } else {
          OfficeXmlCodec.readPptx(file)
        }
        pcDeck to editModel
      } else {
        null to PresentationModel(
          slides = listOf(SlideData(id = "s_0", title = "", bodyLines = emptyList(), layoutKind = SlideLayoutKind.BLANK)),
          theme = SlideThemeStyle.MINIMAL_WHITE,
          showSlideNumbers = false,
        )
      }
    }
    pptxDeck = parsedPptx
    deck = parsedModel
    val isBrandNewLocal = docId.startsWith("local_new_")
    if (parsedPptx?.isLegacyPpt == true) {
      showLegacyPptDialog = true
      isPcEditMode = true
    } else if (parsedPptx != null && parsedPptx.slides.isNotEmpty()) {
      // Newly created PowerPoint opens straight into PC 8-Tab Ribbon Editor; existing files open in clean Preview Mode
      isPcEditMode = isBrandNewLocal
    } else {
      pptxDeck = com.example.data.util.PptxDesignCatalog.createBlankDeck(doc?.title ?: "Bài thuyết trình mới")
      isPcEditMode = true
    }
    selectedIndex = 0
    undoStack.clear()
    redoStack.clear()
    isLoading = false
  }

  fun pushUndo() {
    if (undoStack.size >= 25) undoStack.removeAt(0)
    undoStack.add(deck)
    redoStack.clear()
  }

  fun updateDeck(recordUndo: Boolean = true, transform: (PresentationModel) -> PresentationModel) {
    if (recordUndo) pushUndo()
    deck = transform(deck)
  }

  fun updateActiveSlide(recordUndo: Boolean = true, transform: (SlideData) -> SlideData) {
    if (selectedIndex !in deck.slides.indices) return
    updateDeck(recordUndo = recordUndo) { d ->
      d.copy(
        slides = d.slides.mapIndexed { idx, s -> if (idx == selectedIndex) transform(s) else s }
      )
    }
  }

  fun performUndo() {
    if (undoStack.isEmpty()) return
    redoStack.add(deck)
    deck = undoStack.removeAt(undoStack.lastIndex)
    selectedIndex = selectedIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
  }

  fun performRedo() {
    if (redoStack.isEmpty()) return
    undoStack.add(deck)
    deck = redoStack.removeAt(redoStack.lastIndex)
    selectedIndex = selectedIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
  }

  fun triggerLiveEffectPreview() {
    val slide = deck.slides.getOrNull(selectedIndex) ?: return
    scope.launch {
      isPreviewingEffect = true
      previewRevealedSteps = 0
      previewReplayKey++
      previewStageAnim.snapTo(0f)
      previewStageAnim.animateTo(
        1f,
        animationSpec = tween(durationMillis = slide.transitionDurationMs.coerceIn(220, 1200), easing = FastOutSlowInEasing),
      )
      val steps = computeSlideRevealSteps(slide)
      for (s in 1..steps) {
        previewRevealedSteps = s
        delay(320L)
      }
      delay(900L)
      isPreviewingEffect = false
      previewRevealedSteps = Int.MAX_VALUE
    }
  }

  // Android Zero-Permission Photo Picker (Google Play compliant)
  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      updateActiveSlide { it.copy(imageUri = uri.toString()) }
      statusToast = "Đã chèn hình ảnh vào slide ${selectedIndex + 1}"
    }
  }

  // Loading spinner while decoding .pptx layout
  if (isLoading) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background),
      contentAlignment = Alignment.Center,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(color = SlideOrange)
        Text(
          text = "Đang tải bài trình chiếu PowerPoint...",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    return
  }

  // Polite Vietnamese notice for legacy binary .ppt (97–2003) files
  if (showLegacyPptDialog) {
    AlertDialog(
      onDismissRequest = { showLegacyPptDialog = false },
      title = { Text("Định dạng PowerPoint cũ (.ppt)") },
      text = {
        Text(
          "Tệp \"${document?.title.orEmpty()}\" thuộc định dạng nhị phân cũ (PowerPoint 97–2003). " +
            "Để hiển thị bố cục, hình khối, bảng biểu và hình ảnh chuẩn nhất như bản PC, bạn hãy mở tệp trên PowerPoint máy tính và chọn Lưu dưới dạng .pptx.\n\n" +
            "Bạn vẫn có thể xem nhanh nội dung văn bản đã trích xuất ngay trong Edu Office."
        )
      },
      confirmButton = {
        Button(
          onClick = { showLegacyPptDialog = false },
          modifier = Modifier.testTag("legacy_ppt_continue_btn"),
        ) {
          Text("Xem nội dung trích xuất")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showLegacyPptDialog = false
            onBack()
          },
          modifier = Modifier.testTag("legacy_ppt_back_btn"),
        ) {
          Text("Quay lại")
        }
      },
    )
  }

  // Fullscreen Landscape PC Slideshow Mode (for .pptx PC-Layout viewer & editor, skipping hidden slides)
  val activePptxDeck = pptxDeck
  if (isPcSlideshowActive && activePptxDeck != null && activePptxDeck.slides.isNotEmpty()) {
    val visibleSlides = remember(activePptxDeck.slides) {
      val shown = activePptxDeck.slides.filterNot { it.isHidden }
      if (shown.isNotEmpty()) shown else activePptxDeck.slides
    }
    val visibleDeck = remember(activePptxDeck, visibleSlides) {
      activePptxDeck.copy(slides = visibleSlides)
    }
    val targetSlideNum = activePptxDeck.slides.getOrNull(selectedIndex)?.slideNumber
    val mappedStartIndex = visibleSlides.indexOfFirst { it.slideNumber == targetSlideNum }
      .takeIf { it >= 0 } ?: 0

    PptxPcSlideshowOverlay(
      deck = visibleDeck,
      startIndex = mappedStartIndex,
      onSlideChanged = { visIdx ->
        val origNum = visibleSlides.getOrNull(visIdx)?.slideNumber
        val origIdx = activePptxDeck.slides.indexOfFirst { it.slideNumber == origNum }
        if (origIdx >= 0) selectedIndex = origIdx
      },
      onExit = { isPcSlideshowActive = false },
    )
    return
  }

  // Clean PC-Layout Preview Mode (default for existing .pptx files)
  if (!isPcEditMode && activePptxDeck != null && activePptxDeck.slides.isNotEmpty() && !activePptxDeck.isLegacyPpt) {
    PptxPcNormalView(
      document = document,
      deck = activePptxDeck,
      selectedIndex = selectedIndex,
      onSelectSlide = { selectedIndex = it },
      onStartSlideshow = { isPcSlideshowActive = true },
      onSwitchToEditor = { isPcEditMode = true },
      onBack = onBack,
      onShare = onShare,
      onDeckUpdated = { updated ->
        pptxDeck = updated
        PptxEffectsSessionStore.saveDeckEffects(context, docId, updated)
      },
    )
    return
  }

  // Full PC 8-Tab Ribbon PowerPoint Editor (for new .pptx files & Edit Mode from Preview)
  if (isPcEditMode && activePptxDeck != null && !activePptxDeck.isLegacyPpt) {
    val curDoc = document
    PptxPcEditorScreen(
      documentTitle = curDoc?.title ?: "Bài thuyết trình mới.pptx",
      isUntitledNewDoc = docId.startsWith("local_new_"),
      fileSizeBytes = curDoc?.sizeBytes ?: 0L,
      deck = activePptxDeck,
      currentSlideIndex = selectedIndex,
      onSlideIndexChange = { selectedIndex = it },
      onDeckChange = { updated ->
        pptxDeck = updated
        PptxEffectsSessionStore.saveDeckEffects(context, docId, updated)
      },
      onSaveDeck = { updatedDeck, renameTo ->
        pptxDeck = updatedDeck
        PptxEffectsSessionStore.saveDeckEffects(context, docId, updatedDeck)
        curDoc?.let { d ->
          onSavePptxDeck(d, updatedDeck, renameTo) { savedDoc ->
            document = savedDoc
          }
        }
      },
      onSaveAsUri = { uri, updatedDeck ->
        onSavePptxAsUri(uri, updatedDeck)
      },
      onExportPdf = { updatedDeck ->
        curDoc?.let { d -> onExportPptxDeckPdf(d, updatedDeck) }
      },
      onOpenPptxUri = onOpenLocalPptxUri,
      onStartSlideshow = { startIdx ->
        selectedIndex = startIdx
        isPcSlideshowActive = true
      },
      onExitToPreview = {
        isPcEditMode = false
      },
    )
    return
  }

  // Fullscreen PC Slide Show Player Mode (for editor/legacy mode)
  if (isSlideshowActive) {
    PowerPointSlideshowPlayer(
      deck = deck,
      startSlideIndex = slideshowStartIndex,
      startInPresenterView = slideshowPresenterMode,
      onExit = { isSlideshowActive = false },
    )
    return
  }

  val activeSlide = deck.slides.getOrNull(selectedIndex)
  val pptTabs = remember {
    listOf("File", "Home", "Insert", "Draw", "Design", "Transitions", "Animations", "Slide Show", "View")
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = Color(PPT_HEADER_ORANGE),
          titleContentColor = Color.White,
          navigationIconContentColor = Color.White,
          actionIconContentColor = Color.White,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("ppt_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
          }
        },
        title = {
          Column {
            Text(
              text = document?.title ?: "Powerpoint",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Powerpoint PC • ${deck.slides.size} slide • ${deck.theme.labelVi}",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.88f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { performUndo() },
            enabled = undoStack.isNotEmpty(),
            modifier = Modifier.size(38.dp).testTag("ppt_undo_button"),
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
            modifier = Modifier.size(38.dp).testTag("ppt_redo_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.Redo,
              contentDescription = "Làm lại",
              tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f),
            )
          }
          // Prominent F5 Slide Show trigger right in top bar
          IconButton(
            onClick = {
              slideshowStartIndex = 0
              slideshowPresenterMode = false
              isSlideshowActive = true
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("ppt_slideshow_button"),
          ) {
            Icon(Icons.Rounded.Slideshow, contentDescription = "Trình chiếu Slide Show từ đầu")
          }
          IconButton(
            onClick = { document?.let { onSaveDocument(it, deck) } },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("ppt_save_button"),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = "Lưu Powerpoint")
          }
        },
      )
    },
    containerColor = Color(0xFFEBEFF5),
  ) { innerPadding ->
    if (isLoading) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator(color = SlideOrange)
          Spacer(modifier = Modifier.height(10.dp))
          Text("Đang mở Powerpoint PC...", style = MaterialTheme.typography.bodyMedium)
        }
      }
      return@Scaffold
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      // 1. PC PowerPoint 9-Tab Ribbon Bar
      OfficeRibbonTabBar(
        tabs = pptTabs,
        selectedTab = selectedTab,
        accentColor = SlideOrange,
        isRibbonExpanded = isRibbonExpanded,
        onToggleRibbonExpanded = { isRibbonExpanded = !isRibbonExpanded },
        onSelectTab = { tab ->
          if (selectedTab == tab && isRibbonExpanded) {
            isRibbonExpanded = false
          } else {
            selectedTab = tab
            isRibbonExpanded = true
            if (tab != "Draw") isDrawMode = false
            showAnimationOrderBadges = (tab == "Animations")
          }
        },
      )

      // 2. PC Ribbon Content
      if (isRibbonExpanded) {
        when (selectedTab) {
          "File" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Tệp trình chiếu", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Lưu (.pptx)",
                  icon = Icons.Rounded.Save,
                  selected = true,
                  accentColor = SlideOrange,
                  onClick = { document?.let { onSaveDocument(it, deck) } },
                )
                CompactRibbonToolButton(
                  label = "Xuất PDF",
                  icon = Icons.Rounded.PictureAsPdf,
                  accentColor = PdfRed,
                  onClick = { document?.let { onExportPdf(it, deck) } },
                )
                CompactRibbonToolButton(
                  label = "Đổi tên",
                  icon = Icons.Rounded.Edit,
                  accentColor = SlideOrange,
                  onClick = { document?.let(onRename) },
                )
                CompactRibbonToolButton(
                  label = "Chia sẻ",
                  icon = Icons.Rounded.Share,
                  accentColor = SlideOrange,
                  onClick = { document?.let(onShare) },
                )
              }
            }
          }

          "Home" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Quản lý Slide", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = "+ Slide mới",
                  icon = Icons.Rounded.Add,
                  selected = true,
                  accentColor = SlideOrange,
                  onClick = {
                    val newSlide = SlideData(
                      id = "s_${System.currentTimeMillis()}",
                      title = "Slide ${deck.slides.size + 1}",
                      subtitle = "Tiêu đề phụ",
                      bodyLines = listOf("• Ý chính 1", "• Ý chính 2"),
                      entranceAnimation = SlideEntranceAnimation.FADE,
                    )
                    val insertPos = (selectedIndex + 1).coerceAtMost(deck.slides.size)
                    updateDeck { d ->
                      val list = d.slides.toMutableList()
                      list.add(insertPos, newSlide)
                      d.copy(slides = list)
                    }
                    selectedIndex = insertPos
                  },
                  modifier = Modifier.testTag("ppt_add_slide_button"),
                )
                CompactRibbonToolButton(
                  label = "Nhân bản",
                  icon = Icons.Rounded.ContentCopy,
                  accentColor = SlideOrange,
                  onClick = {
                    activeSlide?.let { s ->
                      val copy = s.copy(id = "s_${System.currentTimeMillis()}")
                      val insertPos = (selectedIndex + 1).coerceAtMost(deck.slides.size)
                      updateDeck { d ->
                        val list = d.slides.toMutableList()
                        list.add(insertPos, copy)
                        d.copy(slides = list)
                      }
                      selectedIndex = insertPos
                    }
                  },
                )
                CompactRibbonToolButton(
                  label = "Xóa",
                  icon = Icons.Rounded.DeleteOutline,
                  accentColor = PdfRed,
                  enabled = deck.slides.size > 1,
                  onClick = {
                    if (deck.slides.size > 1) {
                      updateDeck { d -> d.copy(slides = d.slides.filterIndexed { idx, _ -> idx != selectedIndex }) }
                      selectedIndex = selectedIndex.coerceAtMost((deck.slides.size - 1).coerceAtLeast(0))
                    }
                  },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = "Lên",
                  icon = Icons.Rounded.ArrowUpward,
                  enabled = selectedIndex > 0,
                  accentColor = SlideOrange,
                  onClick = {
                    if (selectedIndex > 0) {
                      updateDeck { d ->
                        val list = d.slides.toMutableList()
                        val item = list.removeAt(selectedIndex)
                        list.add(selectedIndex - 1, item)
                        d.copy(slides = list)
                      }
                      selectedIndex--
                    }
                  },
                )
                CompactRibbonToolButton(
                  label = "Xuống",
                  icon = Icons.Rounded.ArrowDownward,
                  enabled = selectedIndex < deck.slides.lastIndex,
                  accentColor = SlideOrange,
                  onClick = {
                    if (selectedIndex < deck.slides.lastIndex) {
                      updateDeck { d ->
                        val list = d.slides.toMutableList()
                        val item = list.removeAt(selectedIndex)
                        list.add(selectedIndex + 1, item)
                        d.copy(slides = list)
                      }
                      selectedIndex++
                    }
                  },
                )
              }
            }

            RibbonGroupCard(title = "Bố cục (Layout)", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideLayoutKind.entries.take(3).forEach { layout ->
                  CompactRibbonToolButton(
                    label = layout.labelVi,
                    selected = activeSlide?.layoutKind == layout,
                    accentColor = SlideOrange,
                    onClick = {
                      updateActiveSlide { s ->
                        val sec = if (layout == SlideLayoutKind.TWO_COLUMN && s.secondaryLines.isEmpty()) {
                          listOf("• Cột phải 1", "• Cột phải 2")
                        } else s.secondaryLines
                        s.copy(layoutKind = layout, secondaryLines = sec)
                      }
                    },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideLayoutKind.entries.drop(3).forEach { layout ->
                  CompactRibbonToolButton(
                    label = layout.labelVi,
                    selected = activeSlide?.layoutKind == layout,
                    accentColor = SlideOrange,
                    onClick = { updateActiveSlide { it.copy(layoutKind = layout) } },
                  )
                }
              }
            }

            RibbonGroupCard(title = "Phông & Định dạng", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = (activeSlide?.fontFamilyName ?: "Plus Jakarta Sans").take(11),
                  icon = Icons.Rounded.FontDownload,
                  accentColor = SlideOrange,
                  onClick = { showFontPicker = true },
                  modifier = Modifier.testTag("ppt_font_picker_button"),
                )
                CompactRibbonToolButton(
                  label = "A−",
                  accentColor = SlideOrange,
                  onClick = {
                    updateActiveSlide {
                      it.copy(
                        titleFontSizeSp = (it.titleFontSizeSp - 2).coerceAtLeast(14),
                        bodyFontSizeSp = (it.bodyFontSizeSp - 1).coerceAtLeast(10),
                      )
                    }
                  },
                )
                CompactRibbonToolButton(
                  label = "A+",
                  accentColor = SlideOrange,
                  onClick = {
                    updateActiveSlide {
                      it.copy(
                        titleFontSizeSp = (it.titleFontSizeSp + 2).coerceAtMost(32),
                        bodyFontSizeSp = (it.bodyFontSizeSp + 1).coerceAtMost(24),
                      )
                    }
                  },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = "B",
                  icon = Icons.Rounded.FormatBold,
                  selected = activeSlide?.isBodyBold == true,
                  accentColor = SlideOrange,
                  onClick = { updateActiveSlide { it.copy(isBodyBold = !it.isBodyBold) } },
                )
                CompactRibbonToolButton(
                  label = "I",
                  icon = Icons.Rounded.FormatItalic,
                  selected = activeSlide?.isBodyItalic == true,
                  accentColor = SlideOrange,
                  onClick = { updateActiveSlide { it.copy(isBodyItalic = !it.isBodyItalic) } },
                )
                CompactRibbonToolButton(
                  label = "U",
                  icon = Icons.Rounded.FormatUnderlined,
                  selected = activeSlide?.isBodyUnderline == true,
                  accentColor = SlideOrange,
                  onClick = { updateActiveSlide { it.copy(isBodyUnderline = !it.isBodyUnderline) } },
                )
                CompactRibbonToolButton(
                  label = "Trái",
                  icon = Icons.AutoMirrored.Rounded.FormatAlignLeft,
                  selected = activeSlide?.bodyAlignment == WordAlignment.LEFT,
                  accentColor = SlideOrange,
                  onClick = { updateActiveSlide { it.copy(bodyAlignment = WordAlignment.LEFT) } },
                )
                CompactRibbonToolButton(
                  label = "Giữa",
                  icon = Icons.Rounded.FormatAlignCenter,
                  selected = activeSlide?.bodyAlignment == WordAlignment.CENTER,
                  accentColor = SlideOrange,
                  onClick = { updateActiveSlide { it.copy(bodyAlignment = WordAlignment.CENTER) } },
                )
                CompactRibbonToolButton(
                  label = "Phải",
                  icon = Icons.AutoMirrored.Rounded.FormatAlignRight,
                  selected = activeSlide?.bodyAlignment == WordAlignment.RIGHT,
                  accentColor = SlideOrange,
                  onClick = { updateActiveSlide { it.copy(bodyAlignment = WordAlignment.RIGHT) } },
                )
              }
            }
          }

          "Insert" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Đối tượng trực quan", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Chèn ảnh",
                  icon = Icons.Rounded.Image,
                  accentColor = SlideOrange,
                  onClick = {
                    photoPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                  },
                  modifier = Modifier.testTag("ppt_insert_image_button"),
                )
                CompactRibbonToolButton(
                  label = "Hình khối",
                  icon = Icons.Rounded.Style,
                  accentColor = SlideOrange,
                  onClick = { showShapeDialog = true },
                  modifier = Modifier.testTag("ppt_insert_shape_button"),
                )
                CompactRibbonToolButton(
                  label = "Bảng dữ liệu",
                  icon = Icons.Rounded.TableChart,
                  selected = activeSlide?.tableRows?.isNotEmpty() == true,
                  accentColor = SlideOrange,
                  onClick = { showTableDialog = true },
                  modifier = Modifier.testTag("ppt_insert_table_button"),
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "+ Gạch đầu dòng",
                  icon = Icons.Rounded.Add,
                  accentColor = SlideOrange,
                  onClick = {
                    updateActiveSlide { it.copy(bodyLines = it.bodyLines + "• Ý mới") }
                  },
                )
                CompactRibbonToolButton(
                  label = "Số trang",
                  selected = deck.showSlideNumbers,
                  accentColor = SlideOrange,
                  onClick = { updateDeck(recordUndo = false) { it.copy(showSlideNumbers = !it.showSlideNumbers) } },
                )
                CompactRibbonToolButton(
                  label = "Chân trang",
                  selected = deck.showFooter,
                  accentColor = SlideOrange,
                  onClick = { updateDeck(recordUndo = false) { it.copy(showFooter = !it.showFooter) } },
                )
              }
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

          "Design" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Chủ đề (Themes)", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SlideThemeStyle.entries.take(4).forEach { theme ->
                  CompactRibbonToolButton(
                    label = theme.labelVi,
                    selected = deck.theme == theme,
                    accentColor = Color(theme.headerHex),
                    onClick = { updateDeck { it.copy(theme = theme) } },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SlideThemeStyle.entries.drop(4).forEach { theme ->
                  CompactRibbonToolButton(
                    label = theme.labelVi,
                    selected = deck.theme == theme,
                    accentColor = Color(theme.headerHex),
                    onClick = { updateDeck { it.copy(theme = theme) } },
                  )
                }
              }
            }

            RibbonGroupCard(title = "Tỷ lệ & Nền Slide", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Màn hình rộng 16:9",
                  selected = deck.aspectRatioWide,
                  accentColor = SlideOrange,
                  onClick = { updateDeck { it.copy(aspectRatioWide = true) } },
                )
                CompactRibbonToolButton(
                  label = "Chuẩn 4:3",
                  selected = !deck.aspectRatioWide,
                  accentColor = SlideOrange,
                  onClick = { updateDeck { it.copy(aspectRatioWide = false) } },
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Nền riêng:", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                listOf(null to Color.White, "#F8FAFC" to Color(0xFFF8FAFC), "#FEFCE8" to Color(0xFFFEFCE8), "#EFF6FF" to Color(0xFFEFF6FF), "#0F172A" to Color(0xFF0F172A)).forEach { (hex, c) ->
                  Box(
                    modifier = Modifier
                      .size(21.dp)
                      .clip(CircleShape)
                      .background(c)
                      .border(if (activeSlide?.customBgHex == hex) 2.dp else 1.dp, if (activeSlide?.customBgHex == hex) SlideOrange else Color(0xFF94A3B8), CircleShape)
                      .clickable { updateActiveSlide { it.copy(customBgHex = hex) } },
                  )
                }
              }
            }
          }

          "Transitions" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Hiệu ứng chuyển slide (11 kiểu PC)", accentColor = SlideOrange) {
              val activeTr = activeSlide?.transition ?: deck.transition
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideTransitionType.entries.take(6).forEach { tr ->
                  CompactRibbonToolButton(
                    label = tr.labelVi,
                    selected = activeTr == tr,
                    accentColor = SlideOrange,
                    onClick = {
                      updateActiveSlide { it.copy(transition = tr) }
                      triggerLiveEffectPreview()
                    },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideTransitionType.entries.drop(6).forEach { tr ->
                  CompactRibbonToolButton(
                    label = tr.labelVi,
                    selected = activeTr == tr,
                    accentColor = SlideOrange,
                    onClick = {
                      updateActiveSlide { it.copy(transition = tr) }
                      triggerLiveEffectPreview()
                    },
                  )
                }
              }
            }

            RibbonGroupCard(title = "Hướng, Tốc độ & Áp dụng", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideTransitionDirection.entries.forEach { dir ->
                  CompactRibbonToolButton(
                    label = dir.labelVi,
                    selected = activeSlide?.transitionDirection == dir,
                    accentColor = SlideOrange,
                    onClick = {
                      updateActiveSlide { it.copy(transitionDirection = dir) }
                      triggerLiveEffectPreview()
                    },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Nhanh" to 300, "Vừa" to 550, "Chậm" to 950).forEach { (label, ms) ->
                  CompactRibbonToolButton(
                    label = label,
                    selected = (activeSlide?.transitionDurationMs ?: 550) == ms,
                    accentColor = SlideOrange,
                    onClick = { updateActiveSlide { it.copy(transitionDurationMs = ms) } },
                  )
                }
                CompactRibbonToolButton(
                  label = "Áp dụng tất cả",
                  selected = true,
                  accentColor = DocBlue,
                  onClick = {
                    val tr = activeSlide?.transition ?: deck.transition
                    val dir = activeSlide?.transitionDirection ?: SlideTransitionDirection.FROM_RIGHT
                    val dur = activeSlide?.transitionDurationMs ?: 550
                    updateDeck { d ->
                      d.copy(
                        transition = tr,
                        transitionDurationMs = dur,
                        slides = d.slides.map { it.copy(transition = tr, transitionDirection = dir, transitionDurationMs = dur) },
                      )
                    }
                    statusToast = "Đã áp dụng hiệu ứng \"${tr.labelVi}\" cho cả ${deck.slides.size} slide"
                  },
                )
                CompactRibbonToolButton(
                  label = "Xem thử",
                  icon = Icons.Rounded.PlayCircleOutline,
                  accentColor = SheetGreen,
                  onClick = { triggerLiveEffectPreview() },
                )
              }
            }
          }

          "Animations" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Hoạt ảnh xuất hiện (9 kiểu PC)", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideEntranceAnimation.entries.take(5).forEach { anim ->
                  CompactRibbonToolButton(
                    label = anim.labelVi,
                    selected = activeSlide?.entranceAnimation == anim,
                    accentColor = SlideOrange,
                    onClick = {
                      updateActiveSlide { it.copy(entranceAnimation = anim) }
                      triggerLiveEffectPreview()
                    },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideEntranceAnimation.entries.drop(5).forEach { anim ->
                  CompactRibbonToolButton(
                    label = anim.labelVi,
                    selected = activeSlide?.entranceAnimation == anim,
                    accentColor = SlideOrange,
                    onClick = {
                      updateActiveSlide { it.copy(entranceAnimation = anim) }
                      triggerLiveEffectPreview()
                    },
                  )
                }
              }
            }

            RibbonGroupCard(title = "Nhấn mạnh & Cách kích hoạt", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideEmphasisAnimation.entries.forEach { emp ->
                  CompactRibbonToolButton(
                    label = emp.labelVi,
                    selected = activeSlide?.emphasisAnimation == emp,
                    accentColor = DocBlue,
                    onClick = { updateActiveSlide { it.copy(emphasisAnimation = emp) } },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideAnimationTrigger.entries.forEach { trig ->
                  CompactRibbonToolButton(
                    label = trig.labelVi,
                    selected = activeSlide?.animationTrigger == trig,
                    accentColor = SlideOrange,
                    onClick = { updateActiveSlide { it.copy(animationTrigger = trig) } },
                  )
                }
                CompactRibbonToolButton(
                  label = "Xem thử",
                  icon = Icons.Rounded.Animation,
                  selected = true,
                  accentColor = SheetGreen,
                  onClick = { triggerLiveEffectPreview() },
                )
              }
            }
          }

          "Slide Show" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Bắt đầu trình chiếu (PC)", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Từ đầu (F5)",
                  icon = Icons.Rounded.PlayArrow,
                  selected = true,
                  accentColor = SlideOrange,
                  onClick = {
                    slideshowStartIndex = 0
                    slideshowPresenterMode = false
                    isSlideshowActive = true
                  },
                  modifier = Modifier.testTag("ppt_ribbon_slideshow_start"),
                )
                CompactRibbonToolButton(
                  label = "Từ slide hiện tại",
                  icon = Icons.Rounded.Slideshow,
                  accentColor = SlideOrange,
                  onClick = {
                    slideshowStartIndex = selectedIndex
                    slideshowPresenterMode = false
                    isSlideshowActive = true
                  },
                  modifier = Modifier.testTag("ppt_ribbon_slideshow_current"),
                )
                CompactRibbonToolButton(
                  label = "Chế độ Diễn giả",
                  icon = Icons.Rounded.Splitscreen,
                  accentColor = DocBlue,
                  onClick = {
                    slideshowStartIndex = selectedIndex
                    slideshowPresenterMode = true
                    isSlideshowActive = true
                  },
                  modifier = Modifier.testTag("ppt_ribbon_presenter_view"),
                )
              }
            }

            RibbonGroupCard(title = "Tự động & Tùy chọn", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Tắt" to 0, "3s" to 3, "5s" to 5, "8s" to 8).forEach { (label, sec) ->
                  CompactRibbonToolButton(
                    label = "Tự chuyển: $label",
                    icon = Icons.Rounded.Timer,
                    selected = deck.autoAdvanceSeconds == sec,
                    accentColor = SlideOrange,
                    onClick = { updateDeck(recordUndo = false) { it.copy(autoAdvanceSeconds = sec) } },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactRibbonToolButton(
                  label = "Lặp liên tục",
                  icon = Icons.Rounded.Loop,
                  selected = deck.loopContinuously,
                  accentColor = SlideOrange,
                  onClick = { updateDeck(recordUndo = false) { it.copy(loopContinuously = !it.loopContinuously) } },
                )
                CompactRibbonToolButton(
                  label = if (activeSlide?.isHidden == true) "Hiện slide này" else "Ẩn slide này",
                  icon = Icons.Rounded.VisibilityOff,
                  selected = activeSlide?.isHidden == true,
                  accentColor = PdfRed,
                  onClick = { updateActiveSlide { it.copy(isHidden = !it.isHidden) } },
                )
              }
            }
          }

          "View" -> RibbonGroupsRow {
            RibbonGroupCard(title = "Chế độ hiển thị", accentColor = SlideOrange) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactRibbonToolButton(
                  label = "Soạn thảo (Normal)",
                  icon = Icons.Rounded.ViewCarousel,
                  selected = !showSlideSorter,
                  accentColor = SlideOrange,
                  onClick = { showSlideSorter = false },
                )
                CompactRibbonToolButton(
                  label = "Lưới Slide (Sorter)",
                  icon = Icons.Rounded.GridView,
                  selected = showSlideSorter,
                  accentColor = SlideOrange,
                  onClick = { showSlideSorter = true },
                )
                CompactRibbonToolButton(
                  label = "Ghi chú diễn giả",
                  icon = Icons.AutoMirrored.Rounded.Notes,
                  selected = showNotesPane,
                  accentColor = SlideOrange,
                  onClick = { showNotesPane = !showNotesPane },
                )
              }
            }
            RibbonGroupCard(title = "Thu phóng", accentColor = SlideOrange) {
              ZoomAutoFitBar(
                zoomScale = zoomScale,
                accentColor = SlideOrange,
                onZoomOut = { zoomScale = (zoomScale - 0.1f).coerceAtLeast(0.75f) },
                onAutoFit = { zoomScale = 1.0f },
                onZoomIn = { zoomScale = (zoomScale + 0.1f).coerceAtMost(1.5f) },
              )
            }
          }
        }
      }

      if (statusToast != null) {
        Surface(color = SlideOrange.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(statusToast!!, style = MaterialTheme.typography.labelSmall, color = SlideOrange)
            Text(
              "Ẩn",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = SlideOrange,
              modifier = Modifier.clickable { statusToast = null },
            )
          }
        }
      }

      HorizontalDivider(color = Color(0xFFCBD5E1))

      // 3. Adaptive PC PowerPoint Workspace (Normal View OR Slide Sorter Grid)
      BoxWithConstraints(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
      ) {
        val isWidePcLayout = maxWidth >= 640.dp

        if (showSlideSorter) {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 165.dp),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
          ) {
            itemsIndexed(deck.slides, key = { _, s -> s.id }) { idx, slide ->
              val isSel = idx == selectedIndex
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(if (isSel) 2.5.dp else 1.dp, if (isSel) SlideOrange else Color(0xFFCBD5E1)),
                modifier = Modifier
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    selectedIndex = idx
                    showSlideSorter = false
                  },
              ) {
                Column(modifier = Modifier.padding(8.dp)) {
                  PowerPointSlideCanvas(
                    slide = slide,
                    theme = deck.theme,
                    slideNumber = idx + 1,
                    totalSlides = deck.slides.size,
                    showSlideNumbers = false,
                    showFooter = false,
                    footerText = "",
                    aspectRatioWide = deck.aspectRatioWide,
                    editable = false,
                    compactThumbnail = true,
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "${idx + 1}. ${slide.title.ifBlank { "Slide ${idx + 1}" }}",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    val trLabel = (slide.transition ?: deck.transition).labelVi
                    Text(
                      text = trLabel,
                      style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                      color = SlideOrange,
                    )
                  }
                }
              }
            }
          }
        } else if (isWidePcLayout) {
          // Desktop PC Layout: Left Slide Thumbnails Sidebar + Right Stage & Speaker Notes
          Row(modifier = Modifier.fillMaxSize()) {
            Surface(
              color = Color(0xFFE2E8F0),
              modifier = Modifier
                .width(176.dp)
                .fillMaxHeight(),
            ) {
              LazyColumn(
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                itemsIndexed(deck.slides, key = { _, s -> s.id }) { idx, slide ->
                  SlideThumbnailCard(
                    slide = slide,
                    theme = deck.theme,
                    index = idx,
                    total = deck.slides.size,
                    aspectRatioWide = deck.aspectRatioWide,
                    selected = idx == selectedIndex,
                    onClick = { selectedIndex = idx },
                  )
                }
              }
            }
            Box(
              modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(Color(0xFFCBD5E1)),
            )
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
              SlideStageArea(
                activeSlide = activeSlide,
                deck = deck,
                selectedIndex = selectedIndex,
                zoomScale = zoomScale,
                isDrawMode = isDrawMode,
                isHighlighter = isHighlighter,
                penColor = penColor,
                strokeWidthPx = strokeWidthPx,
                inkStrokes = inkStrokes,
                isPreviewingEffect = isPreviewingEffect,
                previewProgress = previewStageAnim.value,
                previewRevealedSteps = previewRevealedSteps,
                previewReplayKey = previewReplayKey,
                showAnimationBadges = showAnimationOrderBadges,
                onZoomChange = { zoomScale = it },
                onSlideChange = { updated -> updateActiveSlide(recordUndo = false) { updated } },
                onRemoveShape = { shapeId ->
                  updateActiveSlide { s -> s.copy(shapes = s.shapes.filterNot { it.id == shapeId }) }
                },
                onRemoveImage = { updateActiveSlide { s -> s.copy(imageUri = null) } },
                modifier = Modifier.weight(1f),
              )
              if (showNotesPane && activeSlide != null) {
                SpeakerNotesBar(
                  noteText = activeSlide.noteText,
                  onNoteChange = { text -> updateActiveSlide(recordUndo = false) { it.copy(noteText = text) } },
                )
              }
            }
          }
        } else {
          // Compact Portrait Layout: Center Stage + Speaker Notes + Bottom Slide Filmstrip
          Column(modifier = Modifier.fillMaxSize()) {
            SlideStageArea(
              activeSlide = activeSlide,
              deck = deck,
              selectedIndex = selectedIndex,
              zoomScale = zoomScale,
              isDrawMode = isDrawMode,
              isHighlighter = isHighlighter,
              penColor = penColor,
              strokeWidthPx = strokeWidthPx,
              inkStrokes = inkStrokes,
              isPreviewingEffect = isPreviewingEffect,
              previewProgress = previewStageAnim.value,
              previewRevealedSteps = previewRevealedSteps,
              previewReplayKey = previewReplayKey,
              showAnimationBadges = showAnimationOrderBadges,
              onZoomChange = { zoomScale = it },
              onSlideChange = { updated -> updateActiveSlide(recordUndo = false) { updated } },
              onRemoveShape = { shapeId ->
                updateActiveSlide { s -> s.copy(shapes = s.shapes.filterNot { it.id == shapeId }) }
              },
              onRemoveImage = { updateActiveSlide { s -> s.copy(imageUri = null) } },
              modifier = Modifier.weight(1f),
            )
            if (showNotesPane && activeSlide != null) {
              SpeakerNotesBar(
                noteText = activeSlide.noteText,
                onNoteChange = { text -> updateActiveSlide(recordUndo = false) { it.copy(noteText = text) } },
              )
            }
            // Bottom Filmstrip
            Surface(color = Color(0xFFE2E8F0), modifier = Modifier.fillMaxWidth()) {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                itemsIndexed(deck.slides, key = { _, s -> s.id }) { idx, slide ->
                  Box(modifier = Modifier.width(122.dp)) {
                    SlideThumbnailCard(
                      slide = slide,
                      theme = deck.theme,
                      index = idx,
                      total = deck.slides.size,
                      aspectRatioWide = deck.aspectRatioWide,
                      selected = idx == selectedIndex,
                      onClick = { selectedIndex = idx },
                    )
                  }
                }
              }
            }
          }
        }
      }

      // 4. PC PowerPoint Status Bar (Slide X/Y | Notes | Normal | Sorter | Slide Show | Zoom)
      Surface(
        color = Color(PPT_HEADER_ORANGE),
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Slide ${selectedIndex + 1} / ${deck.slides.size} • ${(activeSlide?.transition ?: deck.transition).labelVi}",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Ghi chú",
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (showNotesPane) FontWeight.ExtraBold else FontWeight.Normal,
              ),
              color = if (showNotesPane) Color.White else Color.White.copy(alpha = 0.72f),
              modifier = Modifier.clickable { showNotesPane = !showNotesPane },
            )
            Icon(
              imageVector = Icons.Rounded.GridView,
              contentDescription = "Chế độ Sorter",
              tint = if (showSlideSorter) Color.White else Color.White.copy(alpha = 0.72f),
              modifier = Modifier
                .size(18.dp)
                .clickable { showSlideSorter = !showSlideSorter },
            )
            Icon(
              imageVector = Icons.Rounded.Slideshow,
              contentDescription = "Trình chiếu từ slide hiện tại",
              tint = Color.White,
              modifier = Modifier
                .size(20.dp)
                .clickable {
                  slideshowStartIndex = selectedIndex
                  slideshowPresenterMode = false
                  isSlideshowActive = true
                }
                .testTag("ppt_status_slideshow_btn"),
            )
            Text(
              text = "${(zoomScale * 100).toInt()}%",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
              modifier = Modifier.clickable { zoomScale = 1.0f },
            )
          }
        }
      }
    }
  }

  // Font Picker Dialog
  if (showFontPicker) {
    FontPickerDialog(
      currentFontName = activeSlide?.fontFamilyName ?: "Plus Jakarta Sans",
      accentColor = SlideOrange,
      onSelectFont = { spec ->
        updateActiveSlide { it.copy(fontFamilyName = spec.displayName) }
        showFontPicker = false
      },
      onDismiss = { showFontPicker = false },
    )
  }

  // Insert Shape / Callout Dialog
  if (showShapeDialog) {
    InsertShapeDialog(
      onDismiss = { showShapeDialog = false },
      onInsert = { shape ->
        updateActiveSlide { it.copy(shapes = it.shapes + shape) }
        showShapeDialog = false
        statusToast = "Đã chèn ${shape.kind.labelVi}"
      },
    )
  }

  // Insert / Edit Table Dialog
  if (showTableDialog && activeSlide != null) {
    InsertSlideTableDialog(
      existingRows = activeSlide.tableRows,
      onDismiss = { showTableDialog = false },
      onSaveTable = { newRows ->
        updateActiveSlide { it.copy(tableRows = newRows) }
        showTableDialog = false
      },
    )
  }
}

@Composable
private fun SlideStageArea(
  activeSlide: SlideData?,
  deck: PresentationModel,
  selectedIndex: Int,
  zoomScale: Float,
  isDrawMode: Boolean,
  isHighlighter: Boolean,
  penColor: Color,
  strokeWidthPx: Float,
  inkStrokes: MutableList<InkStroke>,
  isPreviewingEffect: Boolean,
  previewProgress: Float,
  previewRevealedSteps: Int,
  previewReplayKey: Int,
  showAnimationBadges: Boolean,
  onZoomChange: (Float) -> Unit,
  onSlideChange: (SlideData) -> Unit,
  onRemoveShape: (String) -> Unit,
  onRemoveImage: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .background(Color(0xFFDCE3EC))
      .twoFingerPinchZoom(
        currentZoom = zoomScale,
        minZoom = 0.75f,
        maxZoom = 1.5f,
        onZoomChange = onZoomChange,
      )
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 14.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (activeSlide != null) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .graphicsLayer {
            scaleX = zoomScale * (if (isPreviewingEffect) 0.94f + 0.06f * previewProgress else 1f)
            scaleY = zoomScale * (if (isPreviewingEffect) 0.94f + 0.06f * previewProgress else 1f)
            alpha = if (isPreviewingEffect) previewProgress.coerceIn(0.2f, 1f) else 1f
          },
      ) {
        PowerPointSlideCanvas(
          slide = activeSlide,
          theme = deck.theme,
          slideNumber = selectedIndex + 1,
          totalSlides = deck.slides.size,
          showSlideNumbers = deck.showSlideNumbers,
          showFooter = deck.showFooter,
          footerText = deck.footerText,
          aspectRatioWide = deck.aspectRatioWide,
          editable = !isDrawMode && !isPreviewingEffect,
          revealedStepCount = if (isPreviewingEffect) previewRevealedSteps else Int.MAX_VALUE,
          animationReplayKey = previewReplayKey,
          showAnimationBadges = showAnimationBadges,
          onSlideChange = onSlideChange,
          onRemoveShape = onRemoveShape,
          onRemoveImage = onRemoveImage,
        )

        InkOverlayCanvas(
          strokes = inkStrokes,
          isDrawEnabled = isDrawMode,
          penColor = if (isHighlighter) penColor.copy(alpha = 0.34f) else penColor,
          strokeWidthPx = if (isHighlighter) strokeWidthPx * 2.2f else strokeWidthPx,
          onAddStroke = { inkStrokes.add(it) },
          modifier = Modifier.matchParentSize(),
        )
      }
    }
  }
}

@Composable
private fun SlideThumbnailCard(
  slide: SlideData,
  theme: SlideThemeStyle,
  index: Int,
  total: Int,
  aspectRatioWide: Boolean,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (selected) SlideOrange.copy(alpha = 0.14f) else Color.White,
    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SlideOrange else Color(0xFFCBD5E1)),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .testTag("ppt_thumb_$index"),
  ) {
    Column(modifier = Modifier.padding(5.dp)) {
      PowerPointSlideCanvas(
        slide = slide,
        theme = theme,
        slideNumber = index + 1,
        totalSlides = total,
        showSlideNumbers = false,
        showFooter = false,
        footerText = "",
        aspectRatioWide = aspectRatioWide,
        editable = false,
        compactThumbnail = true,
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = "${index + 1}. ${slide.title.ifBlank { "Slide ${index + 1}" }}",
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 10.sp,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        ),
        color = if (selected) SlideOrange else Color(0xFF334155),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SpeakerNotesBar(
  noteText: String,
  onNoteChange: (String) -> Unit,
) {
  Surface(
    color = Color.White,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column {
      HorizontalDivider(color = Color(0xFFCBD5E1))
      OutlinedTextField(
        value = noteText,
        onValueChange = onNoteChange,
        label = { Text("Ghi chú diễn giả (hiển thị trong Chế độ Diễn giả)", fontSize = 11.sp) },
        placeholder = { Text("Nhập lời thuyết trình cho slide này...", fontSize = 12.sp) },
        maxLines = 2,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 6.dp)
          .testTag("ppt_speaker_notes_input"),
      )
    }
  }
}

@Composable
private fun InsertShapeDialog(
  onDismiss: () -> Unit,
  onInsert: (SlideShapeItem) -> Unit,
) {
  var kind by remember { mutableStateOf(SlideShapeKind.ROUNDED_CARD) }
  var label by remember { mutableStateOf("Điểm nhấn quan trọng") }
  var colorPair by remember { mutableStateOf("#FEF3C7" to "#92400E") }

  val colorOptions = listOf(
    "#FEF3C7" to "#92400E",
    "#DBEAFE" to "#1E40AF",
    "#DCFCE7" to "#166534",
    "#FEE2E2" to "#991B1B",
    "#F3E8FF" to "#6B21A8",
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chèn Hình khối / Callout") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          itemsIndexed(SlideShapeKind.entries) { _, item ->
            FilterChip(
              selected = kind == item,
              onClick = { kind = item },
              label = { Text(item.labelVi, fontSize = 11.sp) },
            )
          }
        }
        OutlinedTextField(
          value = label,
          onValueChange = { label = it },
          label = { Text("Nội dung trong hình") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Text("Màu sắc:", style = MaterialTheme.typography.labelSmall)
          colorOptions.forEach { pair ->
            Box(
              modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(parseHexColorSafe(pair.first, Color.Yellow))
                .border(
                  if (colorPair == pair) 2.5.dp else 1.dp,
                  if (colorPair == pair) SlideOrange else Color(0xFF94A3B8),
                  CircleShape,
                )
                .clickable { colorPair = pair },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = {
        onInsert(
          SlideShapeItem(
            id = "sh_${UUID.randomUUID().toString().take(8)}",
            kind = kind,
            text = label.trim().ifBlank { kind.labelVi },
            fillHex = colorPair.first,
            textHex = colorPair.second,
          )
        )
      }) { Text("Chèn vào Slide") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}

@Composable
private fun InsertSlideTableDialog(
  existingRows: List<List<String>>,
  onDismiss: () -> Unit,
  onSaveTable: (List<List<String>>) -> Unit,
) {
  val initial = remember(existingRows) {
    if (existingRows.isNotEmpty()) existingRows
    else listOf(
      listOf("Hạng mục", "Chỉ số", "Đánh giá"),
      listOf("Mục tiêu 1", "95%", "Đạt"),
      listOf("Mục tiêu 2", "100%", "Xuất sắc"),
    )
  }
  var tableText by remember(initial) {
    mutableStateOf(initial.joinToString("\n") { it.joinToString(" | ") })
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Bảng dữ liệu trên Slide") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Mỗi hàng trên 1 dòng, ngăn cách các cột bằng dấu \"|\".",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = tableText,
          onValueChange = { tableText = it },
          minLines = 4,
          maxLines = 6,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (existingRows.isNotEmpty()) {
          TextButton(onClick = { onSaveTable(emptyList()) }) {
            Text("Xóa bảng", color = PdfRed)
          }
        }
        Button(onClick = {
          val parsed = tableText
            .lines()
            .filter { it.isNotBlank() }
            .map { line -> line.split("|").map { it.trim() } }
          onSaveTable(parsed)
        }) { Text("Áp dụng") }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}
