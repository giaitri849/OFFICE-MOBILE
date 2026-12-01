package com.example.ui.editors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.OfficeDocument
import com.example.data.util.PptxDeckDocument
import com.example.ui.theme.SlideOrange
import kotlin.math.roundToInt

/**
 * PC-Layout PowerPoint Normal View:
 * - Main WebView stage preserving exact OOXML PC layout (16:9 / 4:3) with pinch-to-zoom & swipe
 * - Adaptive Thumbnail Strip: bottom horizontal strip in portrait, left vertical column in landscape
 * - Toggleable Speaker Notes pane below the slide
 * - One-tap "Trình chiếu" button to launch Fullscreen Landscape Slideshow Mode
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxPcNormalView(
  document: OfficeDocument?,
  deck: PptxDeckDocument,
  selectedIndex: Int,
  onSelectSlide: (Int) -> Unit,
  onStartSlideshow: () -> Unit,
  onSwitchToEditor: () -> Unit,
  onBack: () -> Unit,
  onShare: (OfficeDocument) -> Unit,
) {
  val totalSlides = deck.slides.size.coerceAtLeast(1)
  val safeIndex = selectedIndex.coerceIn(0, totalSlides - 1)
  val currentSlide = deck.slides.getOrNull(safeIndex)

  var showNotes by remember { mutableStateOf(false) }
  var currentZoom by remember { mutableFloatStateOf(1f) }
  var resetZoomSignal by remember { mutableIntStateOf(0) }
  var transitionDir by remember { mutableIntStateOf(0) }

  val thumbListState = rememberLazyListState()
  LaunchedEffect(safeIndex) {
    currentZoom = 1f
    runCatching { thumbListState.animateScrollToItem(safeIndex) }
  }

  val ratioLabel = if (deck.aspectRatio > 1.55f) "16:9" else "4:3"
  val stageBgColor = MaterialTheme.colorScheme.surfaceContainerLow
  val stageBgHex = remember(stageBgColor) {
    val rgb = stageBgColor.toArgb() and 0xFFFFFF
    "#%06X".format(rgb)
  }

  fun goPrev() {
    if (safeIndex > 0) {
      transitionDir = -1
      onSelectSlide(safeIndex - 1)
    }
  }

  fun goNext() {
    if (safeIndex < deck.slides.lastIndex) {
      transitionDir = 1
      onSelectSlide(safeIndex + 1)
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
          titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("pptx_viewer_back"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
          }
        },
        title = {
          Column {
            Text(
              text = document?.title ?: "Powerpoint",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Trang ${safeIndex + 1} / $totalSlides • $ratioLabel • Chế độ PC",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          // Speaker Notes toggle
          IconButton(
            onClick = { showNotes = !showNotes },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("pptx_toggle_notes_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Notes,
              contentDescription = "Bật/tắt ghi chú diễn giả",
              tint = if (showNotes) SlideOrange else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          // Optional Editor toggle
          IconButton(
            onClick = onSwitchToEditor,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("pptx_edit_mode_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Chỉnh sửa bài trình chiếu",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          // Share
          document?.let { doc ->
            IconButton(
              onClick = { onShare(doc) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("pptx_share_btn"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = "Chia sẻ",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          // Primary "Trình chiếu" button
          Button(
            onClick = onStartSlideshow,
            colors = ButtonDefaults.buttonColors(
              containerColor = SlideOrange,
              contentColor = Color.White,
            ),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
              .padding(end = 8.dp)
              .testTag("pptx_start_slideshow_btn"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Trình chiếu", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
          }
        },
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      val isLandscape = maxWidth >= maxHeight && maxWidth >= 560.dp
      val latestDeck by rememberUpdatedState(deck)
      val latestSafeIndex by rememberUpdatedState(safeIndex)
      val latestTotalSlides by rememberUpdatedState(totalSlides)
      val latestStageBgHex by rememberUpdatedState(stageBgHex)
      val latestGoPrev by rememberUpdatedState(::goPrev)
      val latestGoNext by rememberUpdatedState(::goNext)

      // Preserve the exact same WebView instance when rotating between portrait & landscape
      val sharedStage = remember {
        movableContentOf<Modifier> { stageMod ->
          SlideMainStageArea(
            deck = latestDeck,
            safeIndex = latestSafeIndex,
            totalSlides = latestTotalSlides,
            stageBgHex = latestStageBgHex,
            transitionDir = transitionDir,
            currentZoom = currentZoom,
            resetZoomSignal = resetZoomSignal,
            onZoomChanged = { currentZoom = it },
            onResetZoom = { resetZoomSignal += 1 },
            onPrev = { latestGoPrev() },
            onNext = { latestGoNext() },
            modifier = stageMod,
          )
        }
      }

      if (isLandscape) {
        // Landscape layout: Left vertical Thumbnail Strip | Right Main Stage + Notes
        Row(modifier = Modifier.fillMaxSize()) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
              .width(156.dp)
              .fillMaxHeight(),
          ) {
            LazyColumn(
              state = thumbListState,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("pptx_thumbnail_column"),
            ) {
              itemsIndexed(deck.slides, key = { idx, s -> "${idx}_${s.slideNumber}" }) { idx, slide ->
                PptxSlideThumbnailCard(
                  deck = deck,
                  slide = slide,
                  index = idx,
                  isSelected = idx == safeIndex,
                  onClick = {
                    transitionDir = if (idx >= safeIndex) 1 else -1
                    onSelectSlide(idx)
                  },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }

          VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            sharedStage(Modifier.weight(1f).fillMaxWidth())
            SpeakerNotesPanel(
              visible = showNotes,
              notes = currentSlide?.speakerNotes.orEmpty(),
              slideNumber = safeIndex + 1,
            )
          }
        }
      } else {
        // Portrait layout: Top Main Stage -> Speaker Notes -> Bottom horizontal Thumbnail Strip
        Column(modifier = Modifier.fillMaxSize()) {
          sharedStage(Modifier.weight(1f).fillMaxWidth())

          SpeakerNotesPanel(
            visible = showNotes,
            notes = currentSlide?.speakerNotes.orEmpty(),
            slideNumber = safeIndex + 1,
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding(),
          ) {
            LazyRow(
              state = thumbListState,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("pptx_thumbnail_strip"),
            ) {
              itemsIndexed(deck.slides, key = { idx, s -> "${idx}_${s.slideNumber}" }) { idx, slide ->
                PptxSlideThumbnailCard(
                  deck = deck,
                  slide = slide,
                  index = idx,
                  isSelected = idx == safeIndex,
                  onClick = {
                    transitionDir = if (idx >= safeIndex) 1 else -1
                    onSelectSlide(idx)
                  },
                  modifier = Modifier.height(74.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SlideMainStageArea(
  deck: PptxDeckDocument,
  safeIndex: Int,
  totalSlides: Int,
  stageBgHex: String,
  transitionDir: Int,
  currentZoom: Float,
  resetZoomSignal: Int,
  onZoomChanged: (Float) -> Unit,
  onResetZoom: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    PptxWebViewStage(
      deck = deck,
      slideIndex = safeIndex,
      isSlideshow = false,
      stageBackgroundHex = stageBgHex,
      transitionDirection = transitionDir,
      resetZoomSignal = resetZoomSignal,
      onSwipeNext = onNext,
      onSwipePrev = onPrev,
      onZoomChanged = onZoomChanged,
      modifier = Modifier.fillMaxSize(),
    )

    // Bottom compact page navigator + zoom reset pill
    Row(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 10.dp, start = 12.dp, end = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 4.dp),
        ) {
          IconButton(
            onClick = onPrev,
            enabled = safeIndex > 0,
            modifier = Modifier.size(40.dp).testTag("pptx_normal_prev_btn"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
              contentDescription = "Trang trước",
            )
          }
          Text(
            text = "${safeIndex + 1} / $totalSlides",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp),
          )
          IconButton(
            onClick = onNext,
            enabled = safeIndex < totalSlides - 1,
            modifier = Modifier.size(40.dp).testTag("pptx_normal_next_btn"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.KeyboardArrowRight,
              contentDescription = "Trang sau",
            )
          }
        }
      }

      if (currentZoom > 1.05f) {
        Surface(
          onClick = onResetZoom,
          shape = RoundedCornerShape(20.dp),
          color = SlideOrange,
          shadowElevation = 2.dp,
          modifier = Modifier.testTag("pptx_reset_zoom_btn"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(Icons.Rounded.FitScreen, contentDescription = "Vừa màn hình", tint = Color.White, modifier = Modifier.size(16.dp))
            Text(
              text = "${(currentZoom * 100).roundToInt()}%",
              color = Color.White,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SpeakerNotesPanel(
  visible: Boolean,
  notes: String,
  slideNumber: Int,
) {
  AnimatedVisibility(visible = visible) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainer,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Text(
          text = "Ghi chú diễn giả — Trang $slideNumber",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = SlideOrange,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = notes.ifBlank { "Trang chiếu này không có ghi chú diễn giả." },
          style = MaterialTheme.typography.bodySmall,
          color = if (notes.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .verticalScroll(rememberScrollState()),
        )
      }
    }
  }
}
