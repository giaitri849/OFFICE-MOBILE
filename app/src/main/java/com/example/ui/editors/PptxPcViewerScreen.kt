package com.example.ui.editors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.data.util.PptxShapeElement
import com.example.data.util.PptxSlidePage
import com.example.ui.theme.SlideOrange
import kotlin.math.roundToInt

/**
 * Clean, distraction-free PC-Layout PowerPoint Preview Mode (Read Mode):
 * - Single clean TopAppBar ONLY:
 *   Back arrow + File name & "Trang X / N" | Slide Outline (bullet list) | Edit (pencil) | Share | Trình chiếu
 * - Zero ribbon bars, zero effect pills, zero animation order badges on slides in Preview Mode.
 * - Adaptive Thumbnail Strip (bottom in portrait, left in landscape) + pinch-to-zoom & swipe stage.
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
  @Suppress("UNUSED_PARAMETER") onDeckUpdated: (PptxDeckDocument) -> Unit = {},
) {
  val totalSlides = deck.slides.size.coerceAtLeast(1)
  val safeIndex = selectedIndex.coerceIn(0, totalSlides - 1)

  var showOutlineSheet by remember { mutableStateOf(false) }
  var currentZoom by remember { mutableFloatStateOf(1f) }
  var resetZoomSignal by remember { mutableIntStateOf(0) }
  var transitionDir by remember { mutableIntStateOf(0) }

  val thumbListState = rememberLazyListState()
  LaunchedEffect(safeIndex) {
    currentZoom = 1f
    runCatching { thumbListState.animateScrollToItem(safeIndex) }
  }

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
              text = document?.title ?: "PowerPoint",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Trang ${safeIndex + 1} / $totalSlides",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          // 1. Bullet-list icon: Slide Outline / Quick Jump list
          IconButton(
            onClick = { showOutlineSheet = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("pptx_outline_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
              contentDescription = "Danh sách trang chiếu",
              tint = if (showOutlineSheet) SlideOrange else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          // 2. Edit (pencil) button -> opens full PC 8-Tab Ribbon PowerPoint Editor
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
          // 3. Share button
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
          // 4. Primary "Trình chiếu" button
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

      // Preserve WebView instance smoothly across orientation changes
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
        Row(modifier = Modifier.fillMaxSize()) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
              .width(148.dp)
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
          sharedStage(Modifier.weight(1f).fillMaxHeight())
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          sharedStage(Modifier.weight(1f).fillMaxWidth())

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

  // Slide Outline / Quick Jump Bottom Sheet opened from the bullet-list TopAppBar button
  if (showOutlineSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showOutlineSheet = false },
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp)
          .padding(bottom = 16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Mục lục trang chiếu ($totalSlides trang)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { showOutlineSheet = false },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Đóng mục lục")
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(380.dp)
            .testTag("pptx_outline_list"),
        ) {
          itemsIndexed(deck.slides, key = { idx, s -> "outline_${idx}_${s.slideNumber}" }) { idx, slide ->
            val isCurrent = idx == safeIndex
            val titleSnippet = remember(slide) { extractSlideOutlineTitle(slide, idx) }
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (isCurrent) SlideOrange.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(
                width = if (isCurrent) 1.5.dp else 1.dp,
                color = if (isCurrent) SlideOrange else MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  transitionDir = if (idx >= safeIndex) 1 else -1
                  onSelectSlide(idx)
                  showOutlineSheet = false
                },
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                PptxSlideThumbnailCard(
                  deck = deck,
                  slide = slide,
                  index = idx,
                  isSelected = isCurrent,
                  onClick = {
                    transitionDir = if (idx >= safeIndex) 1 else -1
                    onSelectSlide(idx)
                    showOutlineSheet = false
                  },
                  modifier = Modifier.height(54.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Trang ${idx + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrent) SlideOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = titleSnippet,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (slide.speakerNotes.isNotBlank()) {
                    Text(
                      text = "Ghi chú: ${slide.speakerNotes.trim()}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun extractSlideOutlineTitle(slide: PptxSlidePage, index: Int): String {
  for (el in slide.elements) {
    if (el is PptxShapeElement) {
      val text = el.paragraphs
        .asSequence()
        .map { p -> p.runs.joinToString("") { it.text }.trim() }
        .firstOrNull { it.isNotBlank() }
      if (!text.isNullOrBlank()) return text
    }
  }
  return "Trang chiếu ${index + 1}"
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
    // Preview mode explicitly keeps selectedSpid = null and showAnimBadges = false
    PptxWebViewStage(
      deck = deck,
      slideIndex = safeIndex,
      isSlideshow = false,
      stageBackgroundHex = stageBgHex,
      transitionDirection = transitionDir,
      resetZoomSignal = resetZoomSignal,
      selectedSpid = null,
      showAnimBadges = false,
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
