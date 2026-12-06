package com.example.ui.editors

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.AnimationPresetInfo
import com.example.data.util.EmuMetrics
import com.example.data.util.PptxAnimEffect
import com.example.data.util.PptxBackground
import com.example.data.util.PptxCellBorder
import com.example.data.util.PptxChartData
import com.example.data.util.PptxDeckDocument
import com.example.data.util.PptxDesignCatalog
import com.example.data.util.PptxEffectsCatalog
import com.example.data.util.PptxElement
import com.example.data.util.PptxFill
import com.example.data.util.PptxImageElement
import com.example.data.util.PptxOoxmlWriter
import com.example.data.util.PptxParagraph
import com.example.data.util.PptxShapeElement
import com.example.data.util.PptxShapePreset
import com.example.data.util.PptxSlideLayoutPreset
import com.example.data.util.PptxSlidePage
import com.example.data.util.PptxSlideTimeline
import com.example.data.util.PptxTableCell
import com.example.data.util.PptxTableElement
import com.example.data.util.PptxTableRow
import com.example.data.util.PptxTextRun
import com.example.ui.theme.SlideOrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val MAX_UNDO_STEPS = 35

private sealed interface AnimEffectEditTarget {
  data class Main(val index: Int) : AnimEffectEditTarget
  data class Trigger(val triggerSpid: String, val stepIdx: Int, val effIdx: Int) : AnimEffectEditTarget
}

private data class CopiedStyleBrush(
  val fill: PptxFill,
  val strokeColorHex: String?,
  val strokeWidthPt: Float,
  val strokeDash: String?,
  val hasShadow: Boolean,
  val fontFamily: String?,
  val fontSizePt: Float?,
  val colorHex: String?,
  val isBold: Boolean?,
  val isItalic: Boolean?,
)

/**
 * Full PC-grade 8-Tab Ribbon PowerPoint Creator & Editor Screen.
 * Supports direct manipulation on a 16:9 / 4:3 stage, >=30 Undo/Redo steps,
 * all 8 Ribbon tabs (File, Home, Insert, Design, Transitions, Animations, Slide Show, View),
 * Photo Picker / SAF media insertion, Slide Sorter, Speaker Notes, and pure-Kotlin OOXML saving.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxPcEditorScreen(
  documentTitle: String,
  isUntitledNewDoc: Boolean,
  fileSizeBytes: Long,
  deck: PptxDeckDocument,
  currentSlideIndex: Int,
  onSlideIndexChange: (Int) -> Unit,
  onDeckChange: (PptxDeckDocument) -> Unit,
  onSaveDeck: (PptxDeckDocument, renameToTitle: String?) -> Unit,
  onSaveAsUri: (Uri, PptxDeckDocument) -> Unit,
  onExportPdf: (PptxDeckDocument) -> Unit,
  onOpenPptxUri: (Uri) -> Unit,
  onStartSlideshow: (startIndex: Int) -> Unit,
  onExitToPreview: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val safeIndex = currentSlideIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
  val currentSlide = deck.slides.getOrElse(safeIndex) { PptxDesignCatalog.createBlankDeck().slides.first() }

  // Workspace UI state
  var activeTab by remember { mutableStateOf(PptxPcRibbonTab.HOME) }
  var isRibbonExpanded by remember { mutableStateOf(true) }
  var selectedSpid by remember(safeIndex) { mutableStateOf<String?>(null) }
  var selectedEffectIndex by remember(safeIndex) { mutableIntStateOf(-1) }
  var isSlideSorterMode by remember { mutableStateOf(false) }
  var showNotes by remember { mutableStateOf(false) }
  var showGridlines by remember { mutableStateOf(false) }
  var showGuides by remember { mutableStateOf(false) }
  var showAnimPane by remember { mutableStateOf(false) }
  var zoomFactor by remember { mutableFloatStateOf(1.0f) }
  var hasNamedNewFile by remember { mutableStateOf(!isUntitledNewDoc) }

  // Undo / Redo stacks (up to 35 steps)
  val undoStack = remember { mutableStateListOf<PptxDeckDocument>() }
  val redoStack = remember { mutableStateListOf<PptxDeckDocument>() }
  var dragBaselineDeck by remember { mutableStateOf<PptxDeckDocument?>(null) }

  // Clipboard, Format Painter & Animation Painter
  var clipboardElement by remember { mutableStateOf<PptxElement?>(null) }
  var formatBrush by remember { mutableStateOf<CopiedStyleBrush?>(null) }
  var copiedAnimationChain by remember { mutableStateOf<List<PptxAnimEffect>?>(null) }

  // Transitions & Animations live preview, Custom Path drawing, and PC dialogs
  var activePreviewRequest by remember(safeIndex) { mutableStateOf<PptxEditorPreviewRequest?>(null) }
  var isDrawingCustomPath by remember(safeIndex) { mutableStateOf(false) }
  var customPathAppendMode by remember { mutableStateOf(false) }
  var showAddAnimDialog by remember { mutableStateOf(false) }
  var effectDialogTarget by remember { mutableStateOf<AnimEffectEditTarget?>(null) }
  var showTriggerDialog by remember { mutableStateOf(false) }
  var showTransitionSoundDialog by remember { mutableStateOf(false) }
  var showAdvanceTimerDialog by remember { mutableStateOf(false) }
  var pendingAudioTarget by remember { mutableStateOf("insert") } // "insert" | "transition" | "effect"

  BackHandler {
    when {
      activePreviewRequest != null -> activePreviewRequest = null
      isDrawingCustomPath -> isDrawingCustomPath = false
      isSlideSorterMode -> isSlideSorterMode = false
      showAnimPane -> showAnimPane = false
      else -> onExitToPreview()
    }
  }

  // Dialog triggers
  var showNewSlideLayoutDialog by remember { mutableStateOf(false) }
  var showChangeLayoutDialog by remember { mutableStateOf(false) }
  var editingTextShape by remember { mutableStateOf<PptxShapeElement?>(null) }
  var showTableInsertDialog by remember { mutableStateOf(false) }
  var editingTable by remember { mutableStateOf<PptxTableElement?>(null) }
  var showShapeGalleryDialog by remember { mutableStateOf(false) }
  var editingChartTarget by remember { mutableStateOf<Pair<String?, PptxChartData>?>(null) }
  var showHeaderFooterDialog by remember { mutableStateOf(false) }
  var showHyperlinkDialog by remember { mutableStateOf(false) }
  var showFindReplaceDialog by remember { mutableStateOf(false) }
  var showFormatBgDialog by remember { mutableStateOf(false) }
  var showFileInfoDialog by remember { mutableStateOf(false) }
  var showSlideshowSetupDialog by remember { mutableStateOf(false) }
  var showSaveNewNameDialog by remember { mutableStateOf(false) }
  var showFontPickerDialog by remember { mutableStateOf(false) }
  var colorPickerMode by remember { mutableStateOf<String?>(null) } // font, highlight, fill, outline
  var pendingImageIsBackground by remember { mutableStateOf(false) }

  val selectedElement = remember(currentSlide.elements, selectedSpid) {
    currentSlide.elements.firstOrNull { it.spid == selectedSpid }
  }

  fun ensureCacheDir(targetDeck: PptxDeckDocument): Pair<PptxDeckDocument, File> {
    val existing = targetDeck.cacheDirPath?.let { File(it) }
    if (existing != null && (existing.exists() || existing.mkdirs())) {
      return targetDeck to existing
    }
    val fresh = File(context.cacheDir, "pptx_render_${UUID.randomUUID()}").apply { mkdirs() }
    return targetDeck.copy(cacheDirPath = fresh.absolutePath) to fresh
  }

  fun commitDeck(newDeck: PptxDeckDocument, recordUndo: Boolean = true) {
    if (recordUndo) {
      undoStack.add(deck)
      while (undoStack.size > MAX_UNDO_STEPS) undoStack.removeAt(0)
      redoStack.clear()
    }
    onDeckChange(newDeck)
  }

  fun updateCurrentSlide(recordUndo: Boolean = true, transform: (PptxSlidePage) -> PptxSlidePage) {
    val newSlides = deck.slides.mapIndexed { idx, s -> if (idx == safeIndex) transform(s) else s }
    commitDeck(deck.copy(slides = newSlides), recordUndo = recordUndo)
  }

  fun updateSelectedElement(recordUndo: Boolean = true, transform: (PptxElement) -> PptxElement) {
    val spid = selectedSpid ?: return
    updateCurrentSlide(recordUndo = recordUndo) { slide ->
      slide.copy(elements = slide.elements.map { el -> if (el.spid == spid) transform(el) else el })
    }
  }

  fun updateSelectedShape(transform: (PptxShapeElement) -> PptxShapeElement) {
    val spid = selectedSpid ?: return
    updateCurrentSlide { slide ->
      slide.copy(
        elements = slide.elements.map { el ->
          if (el.spid == spid && el is PptxShapeElement) transform(el) else el
        },
      )
    }
  }

  fun nextSpid(): String {
    val maxId = currentSlide.elements.mapNotNull { it.spid.toIntOrNull() }.maxOrNull() ?: 10
    return (maxId + 1).toString()
  }

  fun mutateSelectedRuns(transform: (PptxTextRun) -> PptxTextRun) {
    updateSelectedShape { shape ->
      val paras = if (shape.paragraphs.isEmpty()) {
        listOf(PptxParagraph(runs = listOf(PptxTextRun("Văn bản"))))
      } else shape.paragraphs
      shape.copy(paragraphs = paras.map { p -> p.copy(runs = p.runs.map(transform)) })
    }
  }

  fun mutateSelectedParagraphs(transform: (PptxParagraph) -> PptxParagraph) {
    updateSelectedShape { shape ->
      val paras = shape.paragraphs.ifEmpty { listOf(PptxParagraph(runs = listOf(PptxTextRun("Văn bản")))) }
      shape.copy(paragraphs = paras.map(transform))
    }
  }

  // Zero-permission Photo Picker for Images & Video, and SAF for Audio / Open / Save As
  val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val (deckWithCache, cacheDir) = ensureCacheDir(deck)
      val savedName = withContext(Dispatchers.IO) {
        PptxOoxmlWriter.copyOptimizedImageToCache(context, uri, cacheDir)
      }
      if (savedName == null) {
        Toast.makeText(context, "Không thể đọc ảnh đã chọn", Toast.LENGTH_SHORT).show()
        return@launch
      }
      if (pendingImageIsBackground) {
        val newSlides = deckWithCache.slides.mapIndexed { idx, s ->
          if (idx == safeIndex) s.copy(background = PptxBackground.Image(savedName)) else s
        }
        commitDeck(deckWithCache.copy(slides = newSlides))
      } else {
        val id = nextSpid()
        val imgEl = PptxImageElement(
          spid = id,
          name = "Hình ảnh $id",
          xEmu = (deckWithCache.slideWidthEmu * 0.24).toLong(),
          yEmu = (deckWithCache.slideHeightEmu * 0.20).toLong(),
          cxEmu = (deckWithCache.slideWidthEmu * 0.52).toLong(),
          cyEmu = (deckWithCache.slideHeightEmu * 0.56).toLong(),
          mediaFileName = savedName,
        )
        val newSlides = deckWithCache.slides.mapIndexed { idx, s ->
          if (idx == safeIndex) s.copy(elements = s.elements + imgEl) else s
        }
        commitDeck(deckWithCache.copy(slides = newSlides))
        selectedSpid = id
      }
    }
  }

  val videoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val (deckWithCache, cacheDir) = ensureCacheDir(deck)
      val savedName = withContext(Dispatchers.IO) {
        PptxOoxmlWriter.copyStreamedMediaToCache(context, uri, cacheDir, "mp4")
      }
      if (savedName == null) {
        Toast.makeText(context, "Không thể nhúng video đã chọn", Toast.LENGTH_SHORT).show()
        return@launch
      }
      val id = nextSpid()
      val vidEl = PptxImageElement(
        spid = id,
        name = "Video $id",
        xEmu = (deckWithCache.slideWidthEmu * 0.20).toLong(),
        yEmu = (deckWithCache.slideHeightEmu * 0.18).toLong(),
        cxEmu = (deckWithCache.slideWidthEmu * 0.60).toLong(),
        cyEmu = (deckWithCache.slideHeightEmu * 0.60).toLong(),
        mediaFileName = "",
        mediaKind = "video",
        mediaSourceFileName = savedName,
      )
      val newSlides = deckWithCache.slides.mapIndexed { idx, s ->
        if (idx == safeIndex) s.copy(elements = s.elements + vidEl) else s
      }
      commitDeck(deckWithCache.copy(slides = newSlides))
      selectedSpid = id
      Toast.makeText(context, "Đã chèn video vào trang", Toast.LENGTH_SHORT).show()
    }
  }

  val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val (deckWithCache, cacheDir) = ensureCacheDir(deck)
      val savedName = withContext(Dispatchers.IO) {
        PptxOoxmlWriter.copyStreamedMediaToCache(context, uri, cacheDir, "mp3")
      }
      if (savedName == null) {
        Toast.makeText(context, "Không thể nhúng âm thanh đã chọn", Toast.LENGTH_SHORT).show()
        return@launch
      }
      when (pendingAudioTarget) {
        "transition" -> {
          val newSlides = deckWithCache.slides.mapIndexed { idx, s ->
            if (idx == safeIndex) {
              val tr = s.transition.copy(soundMediaFileName = savedName, soundPreset = null)
              s.copy(transition = tr)
            } else s
          }
          commitDeck(deckWithCache.copy(slides = newSlides))
          Toast.makeText(context, "Đã gắn âm thanh chuyển trang", Toast.LENGTH_SHORT).show()
        }
        "effect" -> {
          val target = effectDialogTarget
          val newSlides = deckWithCache.slides.mapIndexed { idx, s ->
            if (idx != safeIndex) return@mapIndexed s
            when (target) {
              is AnimEffectEditTarget.Main -> {
                val flat = s.timeline.flattenedMainEffects()
                if (target.index in flat.indices) {
                  val updatedFlat = flat.mapIndexed { i, fx ->
                    if (i == target.index) fx.copy(soundMediaFileName = savedName, soundPreset = null) else fx
                  }
                  s.copy(timeline = PptxSlideTimeline.fromFlattenedMainEffects(updatedFlat, s.timeline.triggers))
                } else s
              }
              is AnimEffectEditTarget.Trigger -> {
                val updatedTrigs = s.timeline.triggers.map { seq ->
                  if (seq.triggerSpid != target.triggerSpid) seq
                  else seq.copy(
                    steps = seq.steps.mapIndexed { si, st ->
                      if (si != target.stepIdx) st
                      else st.copy(
                        effects = st.effects.mapIndexed { ei, fx ->
                          if (ei == target.effIdx) fx.copy(soundMediaFileName = savedName, soundPreset = null) else fx
                        },
                      )
                    },
                  )
                }
                s.copy(timeline = s.timeline.copy(triggers = updatedTrigs))
              }
              null -> s
            }
          }
          commitDeck(deckWithCache.copy(slides = newSlides))
          Toast.makeText(context, "Đã gắn âm thanh cho hoạt họa", Toast.LENGTH_SHORT).show()
        }
        else -> {
          val id = nextSpid()
          val audioEl = PptxImageElement(
            spid = id,
            name = "Âm thanh $id",
            xEmu = (deckWithCache.slideWidthEmu * 0.42).toLong(),
            yEmu = (deckWithCache.slideHeightEmu * 0.40).toLong(),
            cxEmu = (deckWithCache.slideWidthEmu * 0.16).toLong(),
            cyEmu = (deckWithCache.slideHeightEmu * 0.18).toLong(),
            mediaFileName = "",
            mediaKind = "audio",
            mediaSourceFileName = savedName,
          )
          val newSlides = deckWithCache.slides.mapIndexed { idx, s ->
            if (idx == safeIndex) s.copy(elements = s.elements + audioEl) else s
          }
          commitDeck(deckWithCache.copy(slides = newSlides))
          selectedSpid = id
          Toast.makeText(context, "Đã chèn tệp âm thanh", Toast.LENGTH_SHORT).show()
        }
      }
      pendingAudioTarget = "insert"
    }
  }

  val openPptxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) onOpenPptxUri(uri)
  }

  val saveAsLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.presentationml.presentation"),
  ) { uri ->
    if (uri != null) onSaveAsUri(uri, deck)
  }

  fun triggerSmartSave() {
    if (!hasNamedNewFile) {
      showSaveNewNameDialog = true
    } else {
      onSaveDeck(deck, null)
    }
  }

  fun addShapePreset(preset: PptxShapePreset) {
    val variant = PptxDesignCatalog.activeVariant(deck)
    val id = nextSpid()
    val wEmu = EmuMetrics.pxToEmu(preset.defaultWidthPx)
    val hEmu = EmuMetrics.pxToEmu(preset.defaultHeightPx)
    val xEmu = ((deck.slideWidthEmu - wEmu) / 2L).coerceAtLeast(0L)
    val yEmu = ((deck.slideHeightEmu - hEmu) / 2L).coerceAtLeast(0L)
    val el = PptxShapeElement(
      spid = id,
      name = preset.labelVi,
      xEmu = xEmu,
      yEmu = yEmu,
      cxEmu = wEmu,
      cyEmu = hEmu,
      presetGeom = preset.geom,
      fill = if (preset.isConnector) PptxFill.None else PptxFill.Solid(variant.accentHex),
      strokeColorHex = if (preset.isConnector) variant.titleHex else variant.titleHex,
      strokeWidthPt = if (preset.isConnector) 2.5f else 1f,
      headArrow = preset.headArrow,
      tailArrow = preset.tailArrow,
      isConnector = preset.isConnector,
      paragraphs = if (preset.isConnector) emptyList() else listOf(
        PptxParagraph(
          runs = listOf(PptxTextRun(preset.labelVi, fontSizePt = 16f, colorHex = "#FFFFFF", isBold = true)),
          alignment = "center",
        ),
      ),
      verticalAlign = "middle",
    )
    updateCurrentSlide { it.copy(elements = it.elements + el) }
    selectedSpid = id
  }

  val ribbonCallbacks = PptxRibbonCallbacks(
    onNewBlankDeck = {
      commitDeck(PptxDesignCatalog.createBlankDeck("Bài thuyết trình mới"))
      onSlideIndexChange(0)
      selectedSpid = null
      selectedEffectIndex = -1
      activePreviewRequest = null
      hasNamedNewFile = false
    },
    onNewFromTemplate = {
      commitDeck(PptxDesignCatalog.createTemplateDeck("academic_blue", 0))
      onSlideIndexChange(0)
      selectedSpid = null
      selectedEffectIndex = -1
      activePreviewRequest = null
      hasNamedNewFile = false
    },
    onOpenPptx = {
      openPptxLauncher.launch(
        arrayOf(
          "application/vnd.openxmlformats-officedocument.presentationml.presentation",
          "application/octet-stream",
        ),
      )
    },
    onSave = { triggerSmartSave() },
    onSaveAs = {
      val base = documentTitle.removeSuffix(".pptx").ifBlank { "BaiThuyetTrinh" }
      saveAsLauncher.launch("$base.pptx")
    },
    onExportPdf = { onExportPdf(deck) },
    onShowFileInfo = { showFileInfoDialog = true },

    // Clipboard & Editing
    onCut = {
      selectedElement?.let { el ->
        clipboardElement = el
        updateCurrentSlide { s ->
          s.copy(
            elements = s.elements.filterNot { it.spid == el.spid },
            timeline = PptxSlideTimeline.removeEffectsForObject(s.timeline, el.spid),
          )
        }
        selectedSpid = null
        selectedEffectIndex = -1
      }
    },
    onCopy = {
      selectedElement?.let {
        clipboardElement = it
        Toast.makeText(context, "Đã sao chép đối tượng", Toast.LENGTH_SHORT).show()
      }
    },
    onPaste = {
      clipboardElement?.let { src ->
        val id = nextSpid()
        val offset = EmuMetrics.pxToEmu(26.0)
        val cloned: PptxElement = when (src) {
          is PptxShapeElement -> src.copy(spid = id, xEmu = src.xEmu + offset, yEmu = src.yEmu + offset)
          is PptxImageElement -> src.copy(spid = id, xEmu = src.xEmu + offset, yEmu = src.yEmu + offset)
          is PptxTableElement -> src.copy(spid = id, xEmu = src.xEmu + offset, yEmu = src.yEmu + offset)
        }
        updateCurrentSlide { it.copy(elements = it.elements + cloned) }
        selectedSpid = id
      }
    },
    onDuplicateElement = {
      selectedElement?.let { src ->
        val id = nextSpid()
        val offset = EmuMetrics.pxToEmu(26.0)
        val cloned: PptxElement = when (src) {
          is PptxShapeElement -> src.copy(spid = id, xEmu = src.xEmu + offset, yEmu = src.yEmu + offset)
          is PptxImageElement -> src.copy(spid = id, xEmu = src.xEmu + offset, yEmu = src.yEmu + offset)
          is PptxTableElement -> src.copy(spid = id, xEmu = src.xEmu + offset, yEmu = src.yEmu + offset)
        }
        updateCurrentSlide { it.copy(elements = it.elements + cloned) }
        selectedSpid = id
      }
    },
    onToggleFormatPainter = {
      if (formatBrush != null) {
        formatBrush = null
      } else {
        val sh = selectedElement as? PptxShapeElement
        if (sh != null) {
          val run = sh.paragraphs.firstOrNull()?.runs?.firstOrNull()
          formatBrush = CopiedStyleBrush(
            fill = sh.fill,
            strokeColorHex = sh.strokeColorHex,
            strokeWidthPt = sh.strokeWidthPt,
            strokeDash = sh.strokeDash,
            hasShadow = sh.hasShadow,
            fontFamily = run?.fontFamily,
            fontSizePt = run?.fontSizePt,
            colorHex = run?.colorHex,
            isBold = run?.isBold,
            isItalic = run?.isItalic,
          )
          Toast.makeText(context, "Chạm vào khối khác để dán định dạng", Toast.LENGTH_SHORT).show()
        }
      }
    },
    onUndo = {
      if (undoStack.isNotEmpty()) {
        val prev = undoStack.removeAt(undoStack.lastIndex)
        redoStack.add(deck)
        onDeckChange(prev)
        onSlideIndexChange(safeIndex.coerceIn(0, (prev.slides.size - 1).coerceAtLeast(0)))
      }
    },
    onRedo = {
      if (redoStack.isNotEmpty()) {
        val next = redoStack.removeAt(redoStack.lastIndex)
        undoStack.add(deck)
        onDeckChange(next)
        onSlideIndexChange(safeIndex.coerceIn(0, (next.slides.size - 1).coerceAtLeast(0)))
      }
    },
    onFindReplace = { showFindReplaceDialog = true },

    // Slides
    onNewSlideWithLayout = { showNewSlideLayoutDialog = true },
    onChangeSlideLayout = { showChangeLayoutDialog = true },
    onDuplicateSlide = {
      val copy = currentSlide.copy(slideNumber = safeIndex + 2)
      val list = deck.slides.toMutableList()
      list.add(safeIndex + 1, copy)
      commitDeck(deck.copy(slides = list.mapIndexed { i, s -> s.copy(slideNumber = i + 1) }))
      onSlideIndexChange(safeIndex + 1)
    },
    onDeleteSlide = {
      if (deck.slides.size > 1) {
        val remaining = deck.slides.filterIndexed { i, _ -> i != safeIndex }
          .mapIndexed { i, s -> s.copy(slideNumber = i + 1) }
        commitDeck(deck.copy(slides = remaining))
        onSlideIndexChange(safeIndex.coerceAtMost(remaining.lastIndex))
      }
    },
    onResetSlideLayout = {
      val theme = PptxDesignCatalog.findTheme(deck.themeId)
      val variant = PptxDesignCatalog.activeVariant(deck)
      val preset = PptxSlideLayoutPreset.entries.firstOrNull { it.id == currentSlide.layoutId }
        ?: PptxSlideLayoutPreset.TITLE_AND_CONTENT
      val reset = PptxDesignCatalog.createSlideForLayout(
        slideNumber = currentSlide.slideNumber,
        layout = preset,
        slideWidthEmu = deck.slideWidthEmu,
        slideHeightEmu = deck.slideHeightEmu,
        variant = variant,
        majorFont = theme.majorFont,
        minorFont = theme.minorFont,
      ).copy(speakerNotes = currentSlide.speakerNotes)
      updateCurrentSlide { reset }
      selectedSpid = null
    },

    // Font
    onPickFontFamily = { showFontPickerDialog = true },
    onChangeFontSizeDelta = { delta ->
      mutateSelectedRuns { r -> r.copy(fontSizePt = (r.fontSizePt + delta).coerceIn(8f, 96f)) }
    },
    onToggleBold = {
      val current = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.isBold ?: false
      mutateSelectedRuns { it.copy(isBold = !current) }
    },
    onToggleItalic = {
      val current = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.isItalic ?: false
      mutateSelectedRuns { it.copy(isItalic = !current) }
    },
    onToggleUnderline = {
      val current = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.isUnderline ?: false
      mutateSelectedRuns { it.copy(isUnderline = !current) }
    },
    onToggleStrike = {
      val current = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.isStrike ?: false
      mutateSelectedRuns { it.copy(isStrike = !current) }
    },
    onToggleTextShadow = {
      val current = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.hasShadow ?: false
      mutateSelectedRuns { it.copy(hasShadow = !current) }
    },
    onPickFontColor = { colorPickerMode = "font" },
    onPickHighlightColor = { colorPickerMode = "highlight" },
    onCycleTextCase = {
      mutateSelectedRuns { r ->
        val txt = r.text
        val transformed = when {
          txt == txt.uppercase() -> txt.lowercase()
          txt == txt.lowercase() -> txt.split(" ").joinToString(" ") { w ->
            w.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
          }
          else -> txt.uppercase()
        }
        r.copy(text = transformed)
      }
    },
    onClearFormatting = {
      val bodyColor = PptxDesignCatalog.activeVariant(deck).bodyHex
      mutateSelectedRuns { r ->
        r.copy(
          fontSizePt = 18f,
          isBold = false,
          isItalic = false,
          isUnderline = false,
          isStrike = false,
          hasShadow = false,
          highlightColorHex = null,
          colorHex = bodyColor,
        )
      }
    },

    // Paragraph
    onToggleBullet = {
      val has = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.bulletChar != null
      mutateSelectedParagraphs { p -> p.copy(bulletChar = if (has) null else "•", autoNumType = null) }
    },
    onToggleNumbering = {
      val has = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.autoNumType != null
      mutateSelectedParagraphs { p -> p.copy(autoNumType = if (has) null else "arabicPeriod", bulletChar = null) }
    },
    onSetAlign = { align -> mutateSelectedParagraphs { it.copy(alignment = align) } },
    onCycleLineSpacing = {
      val steps = listOf(100f, 115f, 150f, 200f)
      val cur = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.lineSpacingPercent ?: 115f
      val next = steps.firstOrNull { it > cur + 1f } ?: steps.first()
      mutateSelectedParagraphs { it.copy(lineSpacingPercent = next) }
      Toast.makeText(context, "Giãn dòng: ${next / 100f}x", Toast.LENGTH_SHORT).show()
    },
    onSetVerticalAlign = { vAlign -> updateSelectedShape { it.copy(verticalAlign = vAlign) } },
    onIndentDelta = { delta ->
      mutateSelectedParagraphs { p -> p.copy(level = (p.level + delta).coerceIn(0, 5)) }
    },

    // Drawing & Arrange
    onQuickShape = { geom ->
      val preset = PptxDesignCatalog.SHAPE_GALLERY.firstOrNull { it.geom == geom }
        ?: PptxDesignCatalog.SHAPE_GALLERY.first()
      addShapePreset(preset)
    },
    onArrangeOrder = { mode ->
      val spid = selectedSpid ?: return@PptxRibbonCallbacks
      updateCurrentSlide { s ->
        val list = s.elements.toMutableList()
        val idx = list.indexOfFirst { it.spid == spid }
        if (idx < 0) return@updateCurrentSlide s
        val item = list.removeAt(idx)
        when (mode) {
          "front" -> list.add(item)
          "forward" -> list.add((idx + 1).coerceAtMost(list.size), item)
          "backward" -> list.add((idx - 1).coerceAtLeast(0), item)
          "back" -> list.add(0, item)
        }
        s.copy(elements = list)
      }
    },
    onAlignObject = { mode ->
      updateSelectedElement { el ->
        val nx = when (mode) {
          "left" -> EmuMetrics.pxToEmu(36.0)
          "centerH" -> (deck.slideWidthEmu - el.cxEmu) / 2L
          "right" -> (deck.slideWidthEmu - el.cxEmu - EmuMetrics.pxToEmu(36.0)).coerceAtLeast(0L)
          else -> el.xEmu
        }
        val ny = when (mode) {
          "top" -> EmuMetrics.pxToEmu(36.0)
          "centerV" -> (deck.slideHeightEmu - el.cyEmu) / 2L
          "bottom" -> (deck.slideHeightEmu - el.cyEmu - EmuMetrics.pxToEmu(36.0)).coerceAtLeast(0L)
          else -> el.yEmu
        }
        when (el) {
          is PptxShapeElement -> el.copy(xEmu = nx, yEmu = ny)
          is PptxImageElement -> el.copy(xEmu = nx, yEmu = ny)
          is PptxTableElement -> el.copy(xEmu = nx, yEmu = ny)
        }
      }
    },
    onPickShapeFill = { colorPickerMode = "fill" },
    onPickShapeOutlineColor = { colorPickerMode = "outline" },
    onCycleOutlineWidth = {
      val widths = listOf(0f, 1f, 2f, 3.5f, 5f)
      updateSelectedShape { sh ->
        val next = widths.firstOrNull { it > sh.strokeWidthPt + 0.1f } ?: 0f
        sh.copy(
          strokeWidthPt = next,
          strokeColorHex = if (next > 0f) (sh.strokeColorHex ?: "#1E293B") else null,
        )
      }
    },
    onCycleOutlineDash = {
      val dashes = listOf(null, "dash", "dot")
      updateSelectedShape { sh ->
        val idx = dashes.indexOf(sh.strokeDash)
        val next = dashes[(idx + 1) % dashes.size]
        sh.copy(strokeDash = next, strokeColorHex = sh.strokeColorHex ?: "#1E293B", strokeWidthPt = sh.strokeWidthPt.coerceAtLeast(1.5f))
      }
    },
    onToggleShapeShadow = { updateSelectedShape { it.copy(hasShadow = !it.hasShadow) } },
    onDeleteElement = {
      val spid = selectedSpid ?: return@PptxRibbonCallbacks
      updateCurrentSlide { s ->
        s.copy(
          elements = s.elements.filterNot { it.spid == spid },
          timeline = PptxSlideTimeline.removeEffectsForObject(s.timeline, spid),
        )
      }
      selectedSpid = null
      selectedEffectIndex = -1
    },

    // Insert
    onInsertTextBox = {
      val id = nextSpid()
      val variant = PptxDesignCatalog.activeVariant(deck)
      val tb = PptxShapeElement(
        spid = id,
        name = "Hộp văn bản $id",
        xEmu = (deck.slideWidthEmu * 0.22).toLong(),
        yEmu = (deck.slideHeightEmu * 0.35).toLong(),
        cxEmu = (deck.slideWidthEmu * 0.56).toLong(),
        cyEmu = (deck.slideHeightEmu * 0.20).toLong(),
        fill = PptxFill.None,
        strokeColorHex = "#CBD5E1",
        strokeWidthPt = 0.75f,
        strokeDash = "dash",
        paragraphs = listOf(
          PptxParagraph(
            runs = listOf(PptxTextRun("Chạm đúp để nhập văn bản...", fontSizePt = 22f, colorHex = variant.bodyHex)),
          ),
        ),
      )
      updateCurrentSlide { it.copy(elements = it.elements + tb) }
      selectedSpid = id
      editingTextShape = tb
    },
    onInsertTable = { showTableInsertDialog = true },
    onInsertPicture = {
      pendingImageIsBackground = false
      imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    },
    onOpenShapeGallery = { showShapeGalleryDialog = true },
    onInsertChart = {
      editingChartTarget = null to PptxChartData(seriesColorHex = PptxDesignCatalog.activeVariant(deck).accentHex)
    },
    onInsertVideo = {
      videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    },
    onInsertAudio = {
      pendingAudioTarget = "insert"
      audioPickerLauncher.launch(arrayOf("audio/*"))
    },
    onOpenHeaderFooter = { showHeaderFooterDialog = true },
    onOpenHyperlink = { showHyperlinkDialog = true },

    // Design
    onApplyTheme = { themeId, variantIdx ->
      commitDeck(PptxDesignCatalog.applyThemeToDeck(deck, themeId, variantIdx))
    },
    onToggleSlideSize = { is16x9 ->
      val newW = if (is16x9) EmuMetrics.DEFAULT_WIDTH_16_9_EMU else EmuMetrics.DEFAULT_WIDTH_4_3_EMU
      val newH = if (is16x9) EmuMetrics.DEFAULT_HEIGHT_16_9_EMU else EmuMetrics.DEFAULT_HEIGHT_4_3_EMU
      if (newW != deck.slideWidthEmu) {
        val ratioX = newW.toDouble() / deck.slideWidthEmu.toDouble().coerceAtLeast(1.0)
        val scaledSlides = deck.slides.map { s ->
          s.copy(
            elements = s.elements.map { el ->
              val nx = (el.xEmu * ratioX).toLong()
              val ncx = (el.cxEmu * ratioX).toLong().coerceAtLeast(152400L)
              when (el) {
                is PptxShapeElement -> el.copy(xEmu = nx, cxEmu = ncx)
                is PptxImageElement -> el.copy(xEmu = nx, cxEmu = ncx)
                is PptxTableElement -> el.copy(xEmu = nx, cxEmu = ncx, colWidthsEmu = el.colWidthsEmu.map { (it * ratioX).toLong() })
              }
            },
          )
        }
        commitDeck(deck.copy(slideWidthEmu = newW, slideHeightEmu = newH, slides = scaledSlides))
      }
    },
    onOpenFormatBackground = { showFormatBgDialog = true },

    // Transitions & Animations (100% PC PowerPoint Ribbon)
    onUpdateTransition = { tr, shouldPreview ->
      updateCurrentSlide { it.copy(transition = tr, transitionType = tr.type, transitionDurationMs = tr.durationMs) }
      if (shouldPreview && tr.type != "none") {
        activePreviewRequest = PptxEditorPreviewRequest(mode = "transition")
      }
    },
    onApplyTransitionAll = { tr ->
      commitDeck(deck.copy(slides = deck.slides.map { it.copy(transition = tr, transitionType = tr.type, transitionDurationMs = tr.durationMs) }))
      Toast.makeText(context, "Đã áp dụng chuyển trang cho tất cả slide", Toast.LENGTH_SHORT).show()
    },
    onPreviewTransitionInline = {
      activePreviewRequest = PptxEditorPreviewRequest(mode = "transition")
    },
    onOpenTransitionSoundDialog = { showTransitionSoundDialog = true },
    onOpenTransitionAdvanceTimerDialog = { showAdvanceTimerDialog = true },
    onSelectSpid = { spid ->
      selectedSpid = spid
      val flat = currentSlide.timeline.flattenedMainEffects()
      selectedEffectIndex = flat.indexOfLast { it.spid == spid }
    },
    onApplyAnimPreset = { preset ->
      val targetSpid = selectedSpid ?: currentSlide.elements.firstOrNull { it.spid.isNotBlank() }?.spid
      if (targetSpid == null) {
        Toast.makeText(context, "Hãy chọn một đối tượng trên slide trước", Toast.LENGTH_SHORT).show()
      } else if (preset.isNoneRemover) {
        updateCurrentSlide { slide ->
          slide.copy(timeline = PptxSlideTimeline.removeEffectsForObject(slide.timeline, targetSpid))
        }
        selectedEffectIndex = -1
        Toast.makeText(context, "Đã gỡ hoạt họa của đối tượng", Toast.LENGTH_SHORT).show()
      } else if (preset.isCustomPath) {
        selectedSpid = targetSpid
        customPathAppendMode = false
        isDrawingCustomPath = true
        Toast.makeText(context, "Vẽ đường chuyển động bằng ngón tay trên slide", Toast.LENGTH_SHORT).show()
      } else {
        val newFx = preset.toAnimEffect(spid = targetSpid, triggerType = "click")
        val flat = currentSlide.timeline.flattenedMainEffects()
        val existingIdx = when {
          selectedEffectIndex in flat.indices && flat[selectedEffectIndex].spid == targetSpid -> selectedEffectIndex
          else -> flat.indexOfLast { it.spid == targetSpid }
        }
        val updatedFlat = if (existingIdx >= 0) {
          flat.mapIndexed { i, old -> if (i == existingIdx) newFx.copy(triggerType = old.triggerType, delayMs = old.delayMs) else old }
        } else {
          flat + newFx
        }
        val newIdx = if (existingIdx >= 0) existingIdx else updatedFlat.lastIndex
        updateCurrentSlide { slide ->
          slide.copy(timeline = PptxSlideTimeline.fromFlattenedMainEffects(updatedFlat, slide.timeline.triggers))
        }
        selectedSpid = targetSpid
        selectedEffectIndex = newIdx
        activePreviewRequest = PptxEditorPreviewRequest(mode = "animations", startIndex = newIdx)
      }
    },
    onOpenAddAnimationDialog = {
      if (selectedSpid != null) {
        showAddAnimDialog = true
      } else {
        Toast.makeText(context, "Hãy chọn một đối tượng để thêm hoạt họa", Toast.LENGTH_SHORT).show()
      }
    },
    onUpdateActiveAnimEffect = { updatedFx ->
      val flat = currentSlide.timeline.flattenedMainEffects()
      val idx = when {
        selectedEffectIndex in flat.indices && (selectedSpid == null || flat[selectedEffectIndex].spid == selectedSpid) -> selectedEffectIndex
        selectedSpid != null -> flat.indexOfLast { it.spid == selectedSpid }
        else -> -1
      }
      if (idx in flat.indices) {
        val nextFlat = flat.mapIndexed { i, old -> if (i == idx) updatedFx else old }
        updateCurrentSlide { slide ->
          slide.copy(timeline = PptxSlideTimeline.fromFlattenedMainEffects(nextFlat, slide.timeline.triggers))
        }
        selectedEffectIndex = idx
      }
    },
    onApplyTextSequenceByParagraph = {
      val shape = selectedElement as? PptxShapeElement
      val flat = currentSlide.timeline.flattenedMainEffects()
      val idx = when {
        selectedEffectIndex in flat.indices && flat[selectedEffectIndex].spid == selectedSpid -> selectedEffectIndex
        selectedSpid != null -> flat.indexOfLast { it.spid == selectedSpid }
        else -> -1
      }
      if (shape != null && idx in flat.indices) {
        val nonBlankParaIndices = shape.paragraphs.mapIndexedNotNull { pi, p ->
          if (p.runs.any { it.text.isNotBlank() }) pi else null
        }
        if (nonBlankParaIndices.size > 1) {
          val baseFx = flat[idx].copy(iterateType = null, iterateDelayPct = 0f)
          val expanded = nonBlankParaIndices.mapIndexed { order, pIdx ->
            baseFx.copy(paraStart = pIdx, paraEnd = pIdx, triggerType = if (order == 0) baseFx.triggerType else "click")
          }
          val before = flat.take(idx).filterNot { it.spid == shape.spid && it.paraStart != null }
          val after = flat.drop(idx + 1).filterNot { it.spid == shape.spid && it.paraStart != null }
          val combined = before + expanded + after
          updateCurrentSlide { slide ->
            slide.copy(timeline = PptxSlideTimeline.fromFlattenedMainEffects(combined, slide.timeline.triggers))
          }
          selectedEffectIndex = before.size
          Toast.makeText(context, "Đã tách hoạt họa theo ${nonBlankParaIndices.size} đoạn gạch đầu dòng", Toast.LENGTH_SHORT).show()
        }
      }
    },
    onToggleAnimPane = { showAnimPane = !showAnimPane },
    onOpenTriggerDialog = {
      val flat = currentSlide.timeline.flattenedMainEffects()
      val idx = when {
        selectedEffectIndex in flat.indices -> selectedEffectIndex
        selectedSpid != null -> flat.indexOfLast { it.spid == selectedSpid }
        else -> -1
      }
      if (idx in flat.indices) {
        selectedEffectIndex = idx
        showTriggerDialog = true
      }
    },
    onToggleAnimPainter = {
      if (copiedAnimationChain != null) {
        copiedAnimationChain = null
      } else {
        val spid = selectedSpid
        val chain = if (spid != null) PptxSlideTimeline.effectsForObject(currentSlide.timeline, spid) else emptyList()
        if (chain.isEmpty()) {
          Toast.makeText(context, "Đối tượng đang chọn chưa có hoạt họa để sao chép", Toast.LENGTH_SHORT).show()
        } else {
          copiedAnimationChain = chain
          Toast.makeText(context, "Chạm vào đối tượng khác trên slide để dán hoạt họa", Toast.LENGTH_SHORT).show()
        }
      }
    },
    onMoveActiveAnimEffect = { delta ->
      val flat = currentSlide.timeline.flattenedMainEffects()
      val idx = when {
        selectedEffectIndex in flat.indices -> selectedEffectIndex
        selectedSpid != null -> flat.indexOfLast { it.spid == selectedSpid }
        else -> -1
      }
      val dest = idx + delta
      if (idx in flat.indices && dest in flat.indices) {
        val copy = flat.toMutableList()
        val item = copy.removeAt(idx)
        copy.add(dest, item)
        updateCurrentSlide { slide ->
          slide.copy(timeline = PptxSlideTimeline.fromFlattenedMainEffects(copy, slide.timeline.triggers))
        }
        selectedEffectIndex = dest
      }
    },
    onOpenEffectOptionsDialog = {
      val flat = currentSlide.timeline.flattenedMainEffects()
      val idx = when {
        selectedEffectIndex in flat.indices -> selectedEffectIndex
        selectedSpid != null -> flat.indexOfLast { it.spid == selectedSpid }
        else -> -1
      }
      if (idx in flat.indices) {
        selectedEffectIndex = idx
        effectDialogTarget = AnimEffectEditTarget.Main(idx)
      }
    },
    onPreviewAnimationsInline = {
      if (currentSlide.timeline.flattenedMainEffects().isEmpty()) {
        Toast.makeText(context, "Trang này chưa có hoạt họa trong trình tự chính", Toast.LENGTH_SHORT).show()
      } else {
        activePreviewRequest = PptxEditorPreviewRequest(mode = "animations", startIndex = 0)
      }
    },

    // Slide Show
    onStartFromBeginning = { onStartSlideshow(0) },
    onStartFromCurrent = { onStartSlideshow(safeIndex) },
    onToggleHideSlide = {
      updateCurrentSlide { it.copy(isHidden = !it.isHidden) }
    },
    onOpenSlideshowSetup = { showSlideshowSetupDialog = true },

    // View
    onSetSlideSorterMode = { isSlideSorterMode = it },
    onToggleNotes = { showNotes = !showNotes },
    onToggleGridlines = { showGridlines = !showGridlines },
    onToggleGuides = { showGuides = !showGuides },
    onZoomDelta = { d -> zoomFactor = (zoomFactor + d).coerceIn(0.5f, 2.0f) },
    onZoomFit = { zoomFactor = 1.0f },
  )

  Scaffold(
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(
            onClick = onExitToPreview,
            modifier = Modifier.testTag("pptx_editor_exit_to_preview"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Thoát về Xem trước")
          }
        },
        title = {
          Column {
            Text(
              text = documentTitle,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Soạn thảo · Trang ${safeIndex + 1}/${deck.slides.size}",
              style = MaterialTheme.typography.labelSmall,
              color = SlideOrange,
            )
          }
        },
        actions = {
          IconButton(
            onClick = ribbonCallbacks.onUndo,
            enabled = undoStack.isNotEmpty(),
            modifier = Modifier.testTag("pptx_editor_undo_btn"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Hoàn tác")
          }
          IconButton(
            onClick = ribbonCallbacks.onRedo,
            enabled = redoStack.isNotEmpty(),
            modifier = Modifier.testTag("pptx_editor_redo_btn"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Làm lại")
          }
          IconButton(
            onClick = { triggerSmartSave() },
            modifier = Modifier.testTag("pptx_editor_quick_save_btn"),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = "Lưu nhanh", tint = SlideOrange)
          }
          IconButton(
            onClick = { onStartSlideshow(safeIndex) },
            modifier = Modifier.testTag("pptx_editor_play_btn"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Trình chiếu", tint = Color(0xFF16A34A))
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
    bottomBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          // Optional Speaker Notes Panel
          if (showNotes) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(
              value = currentSlide.speakerNotes,
              onValueChange = { notes -> updateCurrentSlide(recordUndo = false) { it.copy(speakerNotes = notes) } },
              label = { Text("Ghi chú diễn giả (Speaker Notes) — Trang ${safeIndex + 1}", fontSize = 11.sp) },
              maxLines = 3,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("pptx_editor_speaker_notes_input"),
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          // Slide Thumbnail Filmstrip + "+" New Slide button
          LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().testTag("pptx_editor_filmstrip"),
          ) {
            itemsIndexed(deck.slides) { idx, s ->
              val isCurrent = idx == safeIndex
              Surface(
                onClick = {
                  onSlideIndexChange(idx)
                  selectedSpid = null
                },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(if (isCurrent) 2.5.dp else 1.dp, if (isCurrent) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                  .width(96.dp)
                  .aspectRatio(deck.aspectRatio)
                  .alpha(if (s.isHidden) 0.45f else 1f),
              ) {
                Box(modifier = Modifier.fillMaxSize()) {
                  PptxMiniSlideThumbnail(deck = deck, slide = s, modifier = Modifier.fillMaxSize())
                  Surface(
                    shape = RoundedCornerShape(topStart = 4.dp, bottomEnd = 6.dp),
                    color = if (isCurrent) SlideOrange else Color(0xCC0F172A),
                    modifier = Modifier.align(Alignment.TopStart),
                  ) {
                    Text(
                      text = "${idx + 1}",
                      color = Color.White,
                      fontSize = 9.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                  }
                  if (s.isHidden) {
                    Icon(
                      Icons.Rounded.VisibilityOff,
                      contentDescription = "Trang đang ẩn",
                      tint = Color(0xFFDC2626),
                      modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp).size(14.dp),
                    )
                  }
                }
              }
            }
            item {
              Surface(
                onClick = { showNewSlideLayoutDialog = true },
                shape = RoundedCornerShape(8.dp),
                color = SlideOrange.copy(alpha = 0.12f),
                border = BorderStroke(1.5.dp, SlideOrange),
                modifier = Modifier.size(54.dp, 54.dp).testTag("pptx_editor_add_slide_fab"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.Rounded.Add, contentDescription = "Thêm Slide mới", tint = SlideOrange)
                }
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      // 8-Tab Collapsible PC Ribbon
      PptxPcEditorRibbon(
        activeTab = activeTab,
        isExpanded = isRibbonExpanded,
        deck = deck,
        slide = currentSlide,
        selectedElement = selectedElement,
        selectedEffectIndex = selectedEffectIndex,
        hasClipboard = clipboardElement != null,
        isFormatPainterActive = formatBrush != null,
        isAnimPainterActive = copiedAnimationChain != null,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
        isSlideSorterMode = isSlideSorterMode,
        showNotes = showNotes,
        showGridlines = showGridlines,
        showGuides = showGuides,
        showAnimPane = showAnimPane,
        zoomFactor = zoomFactor,
        onSelectTab = { tab ->
          if (activeTab == tab && isRibbonExpanded) {
            isRibbonExpanded = false
          } else {
            activeTab = tab
            isRibbonExpanded = true
          }
        },
        onToggleExpand = { isRibbonExpanded = !isRibbonExpanded },
        cb = ribbonCallbacks,
      )

      // Optional Animation Pane inside Editor
      if (showAnimPane) {
        PptxAnimationPane(
          slide = currentSlide,
          isSidePanel = false,
          selectedEffectIndex = selectedEffectIndex,
          onSelectEffectIndex = { selectedEffectIndex = it },
          onUpdateTimeline = { newTl -> updateCurrentSlide { it.copy(timeline = newTl) } },
          onSelectSpid = { selectedSpid = it },
          onOpenEffectOptionsForMain = { idx ->
            selectedEffectIndex = idx
            effectDialogTarget = AnimEffectEditTarget.Main(idx)
          },
          onOpenEffectOptionsForTrigger = { trigSpid, sIdx, eIdx ->
            effectDialogTarget = AnimEffectEditTarget.Trigger(trigSpid, sIdx, eIdx)
          },
          onPreviewFromIndex = { fromIdx ->
            activePreviewRequest = PptxEditorPreviewRequest(mode = "animations", startIndex = fromIdx)
          },
          onPreviewAll = {
            if (currentSlide.timeline.flattenedMainEffects().isNotEmpty()) {
              activePreviewRequest = PptxEditorPreviewRequest(mode = "animations", startIndex = 0)
            }
          },
          onClose = { showAnimPane = false },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }

      // Main Workspace: Either Slide Sorter Grid OR Interactive 16:9 / 4:3 Stage + Live Preview Overlay
      if (isSlideSorterMode) {
        PptxSlideSorterGrid(
          deck = deck,
          currentIndex = safeIndex,
          onSelectSlide = { idx ->
            onSlideIndexChange(idx)
            isSlideSorterMode = false
          },
          onMoveSlide = { fromIdx, toIdx ->
            if (toIdx in deck.slides.indices && fromIdx != toIdx) {
              val list = deck.slides.toMutableList()
              val item = list.removeAt(fromIdx)
              list.add(toIdx, item)
              commitDeck(deck.copy(slides = list.mapIndexed { i, s -> s.copy(slideNumber = i + 1) }))
              onSlideIndexChange(toIdx)
            }
          },
          onDuplicateSlide = { idx ->
            val list = deck.slides.toMutableList()
            list.add(idx + 1, list[idx].copy())
            commitDeck(deck.copy(slides = list.mapIndexed { i, s -> s.copy(slideNumber = i + 1) }))
          },
          onToggleHide = { idx ->
            val updated = deck.slides.mapIndexed { i, s -> if (i == idx) s.copy(isHidden = !s.isHidden) else s }
            commitDeck(deck.copy(slides = updated))
          },
          onDeleteSlide = { idx ->
            if (deck.slides.size > 1) {
              val remaining = deck.slides.filterIndexed { i, _ -> i != idx }
                .mapIndexed { i, s -> s.copy(slideNumber = i + 1) }
              commitDeck(deck.copy(slides = remaining))
              onSlideIndexChange(safeIndex.coerceAtMost(remaining.lastIndex))
            }
          },
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      } else {
        val showBadgesInEditor = activeTab == PptxPcRibbonTab.ANIMATIONS ||
          showAnimPane ||
          currentSlide.timeline.flattenedMainEffects().isNotEmpty() ||
          currentSlide.timeline.triggers.isNotEmpty()
        val showPathsInEditor = activeTab == PptxPcRibbonTab.ANIMATIONS || showAnimPane

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          PptxInteractiveSlideStage(
            deck = deck,
            slide = currentSlide,
            selectedSpid = selectedSpid,
            zoomFactor = zoomFactor,
            showGridlines = showGridlines,
            showGuides = showGuides,
            showAnimBadges = showBadgesInEditor,
            showMotionPaths = showPathsInEditor,
            isDrawingCustomPath = isDrawingCustomPath,
            onFinishCustomPath = { ooxmlPath ->
              isDrawingCustomPath = false
              val targetSpid = selectedSpid ?: currentSlide.elements.firstOrNull { it.spid.isNotBlank() }?.spid
              if (targetSpid != null) {
                val customFx = PptxAnimEffect(
                  spid = targetSpid,
                  presetClass = "path",
                  presetId = 99,
                  triggerType = "click",
                  durMs = 2000,
                  motionPath = ooxmlPath,
                  motionOrigin = "layout",
                )
                val flat = currentSlide.timeline.flattenedMainEffects()
                val updatedFlat = if (!customPathAppendMode && selectedEffectIndex in flat.indices && flat[selectedEffectIndex].spid == targetSpid) {
                  flat.mapIndexed { i, old -> if (i == selectedEffectIndex) customFx.copy(triggerType = old.triggerType) else old }
                } else {
                  flat + customFx
                }
                val newIdx = if (!customPathAppendMode && selectedEffectIndex in flat.indices && flat[selectedEffectIndex].spid == targetSpid) {
                  selectedEffectIndex
                } else {
                  updatedFlat.lastIndex
                }
                updateCurrentSlide { slide ->
                  slide.copy(timeline = PptxSlideTimeline.fromFlattenedMainEffects(updatedFlat, slide.timeline.triggers))
                }
                selectedEffectIndex = newIdx
                activePreviewRequest = PptxEditorPreviewRequest(mode = "animations", startIndex = newIdx)
                Toast.makeText(context, "Đã lưu đường chuyển động tự vẽ", Toast.LENGTH_SHORT).show()
              }
            },
            onCancelCustomPath = { isDrawingCustomPath = false },
            onClickAnimBadge = { spid ->
              selectedSpid = spid
              val flat = currentSlide.timeline.flattenedMainEffects()
              selectedEffectIndex = flat.indexOfFirst { it.spid == spid }
              showAnimPane = true
            },
            onSelectElement = { spid ->
              // 1. Animation Painter mode: clone entire animation chain onto tapped target object
              val animChain = copiedAnimationChain
              if (animChain != null && spid != null && spid != selectedSpid) {
                val cleaned = PptxSlideTimeline.removeEffectsForObject(currentSlide.timeline, spid)
                val clonedChain = animChain.map { fx -> fx.copy(spid = spid, paraStart = null, paraEnd = null) }
                val newFlat = cleaned.flattenedMainEffects() + clonedChain
                updateCurrentSlide { slide ->
                  slide.copy(timeline = PptxSlideTimeline.fromFlattenedMainEffects(newFlat, cleaned.triggers))
                }
                copiedAnimationChain = null
                selectedSpid = spid
                selectedEffectIndex = newFlat.lastIndex
                Toast.makeText(context, "Đã sao chép ${clonedChain.size} hoạt họa sang đối tượng đích", Toast.LENGTH_SHORT).show()
                return@PptxInteractiveSlideStage
              }

              // 2. Format Painter mode
              val brush = formatBrush
              if (brush != null && spid != null && spid != selectedSpid) {
                val targetEl = currentSlide.elements.firstOrNull { it.spid == spid } as? PptxShapeElement
                if (targetEl != null) {
                  updateCurrentSlide { s ->
                    s.copy(
                      elements = s.elements.map { el ->
                        if (el.spid == spid && el is PptxShapeElement) {
                          el.copy(
                            fill = brush.fill,
                            strokeColorHex = brush.strokeColorHex,
                            strokeWidthPt = brush.strokeWidthPt,
                            strokeDash = brush.strokeDash,
                            hasShadow = brush.hasShadow,
                            paragraphs = el.paragraphs.map { p ->
                              p.copy(
                                runs = p.runs.map { r ->
                                  r.copy(
                                    fontFamily = brush.fontFamily ?: r.fontFamily,
                                    fontSizePt = brush.fontSizePt ?: r.fontSizePt,
                                    colorHex = brush.colorHex ?: r.colorHex,
                                    isBold = brush.isBold ?: r.isBold,
                                    isItalic = brush.isItalic ?: r.isItalic,
                                  )
                                },
                              )
                            },
                          )
                        } else el
                      },
                    )
                  }
                  formatBrush = null
                  Toast.makeText(context, "Đã sao chép định dạng", Toast.LENGTH_SHORT).show()
                }
              }
              selectedSpid = spid
              if (spid != null) {
                val flat = currentSlide.timeline.flattenedMainEffects()
                selectedEffectIndex = flat.indexOfLast { it.spid == spid }
              } else {
                selectedEffectIndex = -1
              }
            },
            onDoubleTapElement = { el ->
              when (el) {
                is PptxShapeElement -> {
                  if (el.chartData != null) {
                    editingChartTarget = el.spid to el.chartData
                  } else if (!el.isConnector) {
                    editingTextShape = el
                  }
                }
                is PptxTableElement -> editingTable = el
                is PptxImageElement -> {
                  Toast.makeText(context, "Kéo các chấm tròn quanh viền để thay đổi kích thước hoặc xoay", Toast.LENGTH_SHORT).show()
                }
              }
            },
            onTransformElement = { spid, nx, ny, ncx, ncy, nrot ->
              if (dragBaselineDeck == null) dragBaselineDeck = deck
              val newSlides = deck.slides.mapIndexed { idx, s ->
                if (idx != safeIndex) s
                else s.copy(
                  elements = s.elements.map { el ->
                    if (el.spid != spid) el
                    else when (el) {
                      is PptxShapeElement -> el.copy(xEmu = nx, yEmu = ny, cxEmu = ncx, cyEmu = ncy, rotationDeg = nrot)
                      is PptxImageElement -> el.copy(xEmu = nx, yEmu = ny, cxEmu = ncx, cyEmu = ncy, rotationDeg = nrot)
                      is PptxTableElement -> el.copy(xEmu = nx, yEmu = ny, cxEmu = ncx, cyEmu = ncy, rotationDeg = nrot)
                    }
                  },
                )
              }
              onDeckChange(deck.copy(slides = newSlides))
            },
            onCommitTransform = {
              dragBaselineDeck?.let { base ->
                undoStack.add(base)
                while (undoStack.size > MAX_UNDO_STEPS) undoStack.removeAt(0)
                redoStack.clear()
              }
              dragBaselineDeck = null
            },
            modifier = Modifier.fillMaxSize(),
          )

          // 60fps Inline Live Preview Overlay right on the Editor Stage
          activePreviewRequest?.let { req ->
            PptxEditorLivePreviewOverlay(
              deck = deck,
              slideIndex = safeIndex,
              request = req,
              onFinished = { activePreviewRequest = null },
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }
    }
  }

  // ===== DIALOGS =====
  if (showNewSlideLayoutDialog) {
    PptxLayoutPickerDialog(
      title = "Thêm Slide mới — Chọn bố cục (Layout)",
      onSelectLayout = { layout ->
        val theme = PptxDesignCatalog.findTheme(deck.themeId)
        val variant = PptxDesignCatalog.activeVariant(deck)
        val newSlide = PptxDesignCatalog.createSlideForLayout(
          slideNumber = safeIndex + 2,
          layout = layout,
          slideWidthEmu = deck.slideWidthEmu,
          slideHeightEmu = deck.slideHeightEmu,
          variant = variant,
          majorFont = theme.majorFont,
          minorFont = theme.minorFont,
        )
        val list = deck.slides.toMutableList()
        list.add(safeIndex + 1, newSlide)
        commitDeck(deck.copy(slides = list.mapIndexed { i, s -> s.copy(slideNumber = i + 1) }))
        onSlideIndexChange(safeIndex + 1)
        selectedSpid = null
      },
      onDismiss = { showNewSlideLayoutDialog = false },
    )
  }

  if (showChangeLayoutDialog) {
    PptxLayoutPickerDialog(
      title = "Đổi bố cục cho Trang ${safeIndex + 1}",
      onSelectLayout = { layout ->
        val theme = PptxDesignCatalog.findTheme(deck.themeId)
        val variant = PptxDesignCatalog.activeVariant(deck)
        val existingTexts = currentSlide.elements.filterIsInstance<PptxShapeElement>()
          .map { sh -> sh.paragraphs.joinToString("\n") { p -> p.runs.joinToString("") { it.text } } }
          .filter { it.isNotBlank() }
        val rebuilt = PptxDesignCatalog.createSlideForLayout(
          slideNumber = currentSlide.slideNumber,
          layout = layout,
          slideWidthEmu = deck.slideWidthEmu,
          slideHeightEmu = deck.slideHeightEmu,
          variant = variant,
          majorFont = theme.majorFont,
          minorFont = theme.minorFont,
          customTitle = existingTexts.firstOrNull(),
          customSubtitle = existingTexts.getOrNull(1),
        ).copy(speakerNotes = currentSlide.speakerNotes, transition = currentSlide.transition)
        updateCurrentSlide { rebuilt }
        selectedSpid = null
      },
      onDismiss = { showChangeLayoutDialog = false },
    )
  }

  editingTextShape?.let { targetShape ->
    val initial = targetShape.paragraphs.joinToString("\n") { p -> p.runs.joinToString("") { it.text } }
    PptxTextEditDialog(
      initialText = initial,
      onSave = { newText ->
        val templatePara = targetShape.paragraphs.firstOrNull() ?: PptxParagraph()
        val templateRun = templatePara.runs.firstOrNull()
          ?: PptxTextRun("", fontSizePt = 20f, colorHex = PptxDesignCatalog.activeVariant(deck).bodyHex)
        val newParas = newText.split('\n').map { line ->
          templatePara.copy(runs = listOf(templateRun.copy(text = line)))
        }
        updateCurrentSlide { s ->
          s.copy(
            elements = s.elements.map { el ->
              if (el.spid == targetShape.spid && el is PptxShapeElement) el.copy(paragraphs = newParas) else el
            },
          )
        }
      },
      onDismiss = { editingTextShape = null },
    )
  }

  if (showTableInsertDialog) {
    PptxTableInsertDialog(
      onInsert = { rows, cols ->
        val id = nextSpid()
        val tblW = (deck.slideWidthEmu * 0.78).toLong()
        val tblH = (deck.slideHeightEmu * 0.48).toLong()
        val colW = tblW / cols.coerceAtLeast(1)
        val rowH = tblH / rows.coerceAtLeast(1)
        val border = PptxCellBorder("#CBD5E1", 0.75f)
        val tableRows = List(rows) { r ->
          PptxTableRow(
            heightEmu = rowH,
            cells = List(cols) { c ->
              val label = if (r == 0) "Cột ${c + 1}" else "Dữ liệu"
              PptxTableCell(
                borderTop = border, borderRight = border, borderBottom = border, borderLeft = border,
                paragraphs = listOf(PptxParagraph(runs = listOf(PptxTextRun(label, fontSizePt = 15f, isBold = r == 0)))),
              )
            },
          )
        }
        val tbl = PptxTableElement(
          spid = id,
          name = "Bảng $id",
          xEmu = (deck.slideWidthEmu - tblW) / 2L,
          yEmu = (deck.slideHeightEmu - tblH) / 2L,
          cxEmu = tblW,
          cyEmu = tblH,
          colWidthsEmu = List(cols) { colW },
          rows = tableRows,
        )
        updateCurrentSlide { it.copy(elements = it.elements + tbl) }
        selectedSpid = id
        editingTable = tbl
      },
      onDismiss = { showTableInsertDialog = false },
    )
  }

  editingTable?.let { tbl ->
    PptxTableEditDialog(
      table = tbl,
      onSaveTable = { updated ->
        updateCurrentSlide { s ->
          s.copy(elements = s.elements.map { el -> if (el.spid == updated.spid) updated else el })
        }
      },
      onDismiss = { editingTable = null },
    )
  }

  if (showShapeGalleryDialog) {
    PptxShapeGalleryDialog(
      onSelectShape = { preset -> addShapePreset(preset) },
      onDismiss = { showShapeGalleryDialog = false },
    )
  }

  editingChartTarget?.let { (existingSpid, chartData) ->
    PptxChartEditorDialog(
      initialChart = chartData,
      onSave = { updatedChart ->
        if (existingSpid != null) {
          updateCurrentSlide { s ->
            s.copy(
              elements = s.elements.map { el ->
                if (el.spid == existingSpid && el is PptxShapeElement) el.copy(chartData = updatedChart, name = updatedChart.title) else el
              },
            )
          }
        } else {
          val id = nextSpid()
          val wEmu = (deck.slideWidthEmu * 0.62).toLong()
          val hEmu = (deck.slideHeightEmu * 0.56).toLong()
          val chartEl = PptxShapeElement(
            spid = id,
            name = updatedChart.title,
            xEmu = (deck.slideWidthEmu - wEmu) / 2L,
            yEmu = (deck.slideHeightEmu - hEmu) / 2L,
            cxEmu = wEmu,
            cyEmu = hEmu,
            chartData = updatedChart,
          )
          updateCurrentSlide { it.copy(elements = it.elements + chartEl) }
          selectedSpid = id
        }
      },
      onDismiss = { editingChartTarget = null },
    )
  }

  if (showHeaderFooterDialog) {
    PptxHeaderFooterDialog(
      slide = currentSlide,
      onApply = { header, footer, showNum, applyAll ->
        if (applyAll) {
          commitDeck(deck.copy(slides = deck.slides.map { it.copy(headerText = header, footerText = footer, showSlideNumber = showNum) }))
        } else {
          updateCurrentSlide { it.copy(headerText = header, footerText = footer, showSlideNumber = showNum) }
        }
      },
      onDismiss = { showHeaderFooterDialog = false },
    )
  }

  if (showHyperlinkDialog && selectedElement != null) {
    PptxHyperlinkDialog(
      current = selectedElement.hyperlink,
      slideCount = deck.slides.size,
      onSave = { action ->
        updateSelectedElement { el ->
          when (el) {
            is PptxShapeElement -> el.copy(hyperlink = action)
            is PptxImageElement -> el.copy(hyperlink = action)
            is PptxTableElement -> el.copy(hyperlink = action)
          }
        }
      },
      onDismiss = { showHyperlinkDialog = false },
    )
  }

  if (showFindReplaceDialog) {
    PptxFindReplaceDialog(
      onReplace = { find, rep, allSlides ->
        var count = 0
        fun replaceInSlide(s: PptxSlidePage): PptxSlidePage = s.copy(
          elements = s.elements.map { el ->
            when (el) {
              is PptxShapeElement -> el.copy(
                paragraphs = el.paragraphs.map { p ->
                  p.copy(
                    runs = p.runs.map { r ->
                      if (r.text.contains(find, ignoreCase = true)) {
                        count++
                        r.copy(text = r.text.replace(find, rep, ignoreCase = true))
                      } else r
                    },
                  )
                },
              )
              else -> el
            }
          },
        )
        val newSlides = deck.slides.mapIndexed { idx, s ->
          if (allSlides || idx == safeIndex) replaceInSlide(s) else s
        }
        commitDeck(deck.copy(slides = newSlides))
        Toast.makeText(context, "Đã thay thế $count vị trí", Toast.LENGTH_SHORT).show()
      },
      onDismiss = { showFindReplaceDialog = false },
    )
  }

  if (showFormatBgDialog) {
    PptxFormatBackgroundDialog(
      current = currentSlide.background,
      onApplyBackground = { bg, applyAll ->
        if (applyAll) {
          commitDeck(deck.copy(slides = deck.slides.map { it.copy(background = bg) }))
        } else {
          updateCurrentSlide { it.copy(background = bg) }
        }
      },
      onPickImageBackground = {
        pendingImageIsBackground = true
        imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      },
      onDismiss = { showFormatBgDialog = false },
    )
  }

  if (showFontPickerDialog) {
    val curFont = (selectedElement as? PptxShapeElement)?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.fontFamily ?: deck.theme.minorFont
    PptxFontFamilyDialog(
      currentFont = curFont,
      onSelectFont = { font -> mutateSelectedRuns { it.copy(fontFamily = font) } },
      onDismiss = { showFontPickerDialog = false },
    )
  }

  colorPickerMode?.let { mode ->
    val title = when (mode) {
      "font" -> "Chọn màu chữ"
      "highlight" -> "Chọn màu tô sáng (Highlight)"
      "fill" -> "Chọn màu nền khối (Shape Fill)"
      else -> "Chọn màu viền khối (Outline)"
    }
    PptxColorPickerDialog(
      title = title,
      allowNone = mode != "font",
      onSelectColor = { hex ->
        when (mode) {
          "font" -> if (hex != null) mutateSelectedRuns { it.copy(colorHex = hex) }
          "highlight" -> mutateSelectedRuns { it.copy(highlightColorHex = hex) }
          "fill" -> updateSelectedShape { it.copy(fill = if (hex == null) PptxFill.None else PptxFill.Solid(hex)) }
          "outline" -> updateSelectedShape {
            it.copy(
              strokeColorHex = hex,
              strokeWidthPt = if (hex == null) 0f else it.strokeWidthPt.coerceAtLeast(1.5f),
            )
          }
        }
      },
      onDismiss = { colorPickerMode = null },
    )
  }

  if (showFileInfoDialog) {
    val ratioLabel = if (deck.slideWidthEmu >= EmuMetrics.DEFAULT_WIDTH_16_9_EMU - 100000L) "Widescreen 16:9 (1280×720)" else "Standard 4:3 (960×720)"
    PptxFileInfoDialog(
      fileName = documentTitle,
      slideCount = deck.slides.size,
      aspectRatioLabel = ratioLabel,
      fileSizeBytes = fileSizeBytes,
      themeName = PptxDesignCatalog.findTheme(deck.themeId).nameVi,
      onDismiss = { showFileInfoDialog = false },
    )
  }

  if (showSlideshowSetupDialog) {
    PptxSlideshowSetupDialog(
      loopSlideshow = deck.loopSlideshow,
      useTimings = deck.useTimings,
      onSave = { loop, timings -> commitDeck(deck.copy(loopSlideshow = loop, useTimings = timings)) },
      onDismiss = { showSlideshowSetupDialog = false },
    )
  }

  if (showSaveNewNameDialog) {
    PptxSaveNewFileNameDialog(
      initialName = documentTitle,
      onConfirm = { newName ->
        hasNamedNewFile = true
        onSaveDeck(deck, newName)
      },
      onDismiss = { showSaveNewNameDialog = false },
    )
  }

  // ===== TRANSITIONS & ANIMATIONS PC DIALOGS =====
  if (showTransitionSoundDialog) {
    PptxTransitionSoundDialog(
      currentSoundPreset = currentSlide.transition.soundPreset,
      currentSoundMedia = currentSlide.transition.soundMediaFileName,
      onSelectPreset = { presetId ->
        updateCurrentSlide { s ->
          s.copy(transition = s.transition.copy(soundPreset = presetId, soundMediaFileName = null))
        }
        if (!presetId.isNullOrBlank()) {
          activePreviewRequest = PptxEditorPreviewRequest(mode = "sound", soundPreset = presetId)
        }
      },
      onTestPreset = { presetId ->
        activePreviewRequest = PptxEditorPreviewRequest(mode = "sound", soundPreset = presetId)
      },
      onPickFromDevice = {
        pendingAudioTarget = "transition"
        audioPickerLauncher.launch(arrayOf("audio/*"))
      },
      onDismiss = { showTransitionSoundDialog = false },
    )
  }

  if (showAdvanceTimerDialog) {
    PptxTransitionAdvanceTimerDialog(
      initialMs = currentSlide.transition.advTmMs,
      onConfirm = { newMs ->
        updateCurrentSlide { s ->
          s.copy(transition = s.transition.copy(advTmMs = newMs))
        }
      },
      onDismiss = { showAdvanceTimerDialog = false },
    )
  }

  if (showAddAnimDialog && selectedElement != null) {
    PptxAddAnimationDialog(
      targetObjectName = PptxEffectsCatalog.objectDisplayName(selectedElement),
      onSelectPreset = { preset ->
        if (preset.isCustomPath) {
          customPathAppendMode = true
          isDrawingCustomPath = true
          Toast.makeText(context, "Vẽ đường chuyển động nối tiếp bằng ngón tay", Toast.LENGTH_SHORT).show()
        } else {
          val newFx = preset.toAnimEffect(spid = selectedElement.spid, triggerType = "click")
          val flat = currentSlide.timeline.flattenedMainEffects() + newFx
          updateCurrentSlide { slide ->
            slide.copy(timeline = PptxSlideTimeline.fromFlattenedMainEffects(flat, slide.timeline.triggers))
          }
          selectedEffectIndex = flat.lastIndex
          activePreviewRequest = PptxEditorPreviewRequest(mode = "animations", startIndex = flat.lastIndex)
        }
      },
      onDismiss = { showAddAnimDialog = false },
    )
  }

  if (showTriggerDialog) {
    val flat = currentSlide.timeline.flattenedMainEffects()
    val fx = flat.getOrNull(selectedEffectIndex)
    if (fx != null) {
      PptxTriggerPickerDialog(
        effectLabel = PptxEffectsCatalog.labelForEffect(fx),
        slideElements = currentSlide.elements.filter { it.spid.isNotBlank() },
        currentTriggerSpid = null,
        onSelectTrigger = { trigSpid ->
          if (trigSpid != null) {
            updateCurrentSlide { slide ->
              slide.copy(timeline = PptxSlideTimeline.moveMainEffectToTrigger(slide.timeline, selectedEffectIndex, trigSpid))
            }
            selectedEffectIndex = -1
            showAnimPane = true
            Toast.makeText(context, "Đã gắn Kích hoạt (Trigger) cho hoạt họa", Toast.LENGTH_SHORT).show()
          }
        },
        onDismiss = { showTriggerDialog = false },
      )
    }
  }

  effectDialogTarget?.let { target ->
    val resolved: Pair<PptxAnimEffect, String?>? = when (target) {
      is AnimEffectEditTarget.Main -> {
        currentSlide.timeline.flattenedMainEffects().getOrNull(target.index)?.let { it to null }
      }
      is AnimEffectEditTarget.Trigger -> {
        currentSlide.timeline.triggers
          .firstOrNull { it.triggerSpid == target.triggerSpid }
          ?.steps?.getOrNull(target.stepIdx)
          ?.effects?.getOrNull(target.effIdx)
          ?.let { it to target.triggerSpid }
      }
    }
    if (resolved != null) {
      val (fx, curTrigSpid) = resolved
      val objName = currentSlide.elements.firstOrNull { it.spid == fx.spid }?.let { PptxEffectsCatalog.objectDisplayName(it) } ?: "Khối #${fx.spid}"
      PptxEffectOptionsTimingDialog(
        effect = fx,
        objectName = objName,
        currentTriggerSpid = curTrigSpid,
        slideElements = currentSlide.elements.filter { it.spid.isNotBlank() },
        onSave = { updatedFx, newTrigSpid ->
          updateCurrentSlide { slide ->
            var tl = slide.timeline
            when (target) {
              is AnimEffectEditTarget.Main -> {
                val flat = tl.flattenedMainEffects().mapIndexed { i, old -> if (i == target.index) updatedFx else old }
                tl = PptxSlideTimeline.fromFlattenedMainEffects(flat, tl.triggers)
                if (newTrigSpid != null) {
                  tl = PptxSlideTimeline.moveMainEffectToTrigger(tl, target.index, newTrigSpid)
                  selectedEffectIndex = -1
                }
              }
              is AnimEffectEditTarget.Trigger -> {
                val updatedTrigs = tl.triggers.map { seq ->
                  if (seq.triggerSpid != target.triggerSpid) seq
                  else seq.copy(
                    steps = seq.steps.mapIndexed { si, st ->
                      if (si != target.stepIdx) st
                      else st.copy(effects = st.effects.mapIndexed { ei, old -> if (ei == target.effIdx) updatedFx else old })
                    },
                  )
                }
                tl = tl.copy(triggers = updatedTrigs)
                if (newTrigSpid == null) {
                  tl = PptxSlideTimeline.moveTriggerEffectToMain(tl, target.triggerSpid, target.stepIdx, target.effIdx)
                } else if (newTrigSpid != target.triggerSpid) {
                  val movedMain = PptxSlideTimeline.moveTriggerEffectToMain(tl, target.triggerSpid, target.stepIdx, target.effIdx)
                  tl = PptxSlideTimeline.moveMainEffectToTrigger(movedMain, movedMain.flattenedMainEffects().lastIndex, newTrigSpid)
                }
              }
            }
            slide.copy(timeline = tl)
          }
        },
        onPickDeviceSound = {
          pendingAudioTarget = "effect"
          audioPickerLauncher.launch(arrayOf("audio/*"))
        },
        onTestSoundPreset = { presetId ->
          activePreviewRequest = PptxEditorPreviewRequest(mode = "sound", soundPreset = presetId)
        },
        onDismiss = { effectDialogTarget = null },
      )
    } else {
      effectDialogTarget = null
    }
  }
}

@Composable
private fun PptxSlideSorterGrid(
  deck: PptxDeckDocument,
  currentIndex: Int,
  onSelectSlide: (Int) -> Unit,
  onMoveSlide: (Int, Int) -> Unit,
  onDuplicateSlide: (Int) -> Unit,
  onToggleHide: (Int) -> Unit,
  onDeleteSlide: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = 156.dp),
    contentPadding = PaddingValues(12.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = modifier
      .background(MaterialTheme.colorScheme.surfaceContainerHighest)
      .testTag("pptx_slide_sorter_grid"),
  ) {
    itemsIndexed(deck.slides) { idx, slide ->
      val isCur = idx == currentIndex
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isCur) 2.5.dp else 1.dp, if (isCur) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
      ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(deck.aspectRatio)
              .alpha(if (slide.isHidden) 0.45f else 1f)
              .clickable { onSelectSlide(idx) },
          ) {
            PptxMiniSlideThumbnail(deck = deck, slide = slide, modifier = Modifier.fillMaxSize())
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = if (isCur) SlideOrange else Color(0xCC0F172A),
              modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
            ) {
              Text(
                text = "Trang ${idx + 1}",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(onClick = { onMoveSlide(idx, idx - 1) }, enabled = idx > 0, modifier = Modifier.size(28.dp)) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Đưa lên trước", modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = { onMoveSlide(idx, idx + 1) }, enabled = idx < deck.slides.lastIndex, modifier = Modifier.size(28.dp)) {
              Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Đưa ra sau", modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = { onDuplicateSlide(idx) }, modifier = Modifier.size(28.dp)) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = "Nhân bản", modifier = Modifier.size(15.dp))
            }
            IconButton(onClick = { onToggleHide(idx) }, modifier = Modifier.size(28.dp)) {
              Icon(
                if (slide.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                contentDescription = if (slide.isHidden) "Hiện trang" else "Ẩn trang",
                tint = if (slide.isHidden) SlideOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
              )
            }
            IconButton(onClick = { onDeleteSlide(idx) }, enabled = deck.slides.size > 1, modifier = Modifier.size(28.dp)) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa trang", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
            }
          }
        }
      }
    }
  }
}
