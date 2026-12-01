package com.example.ui.editors

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.util.PptxDeckDocument
import com.example.ui.theme.SlideOrange
import kotlinx.coroutines.delay

private enum class PcSlideshowToolMode {
  NONE,
  LASER,
  PEN,
}

private data class SlideshowInkStroke(
  val points: List<Offset>,
  val color: Color,
  val strokeWidth: Float = 7f,
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

/**
 * Fullscreen Landscape Slideshow Mode matching Microsoft PowerPoint PC presentation experience:
 * - Forces landscape orientation and hides Android status & navigation bars cleanly
 * - Double-buffered 60fps offline HTML5/Web-Animations-API stage executing OOXML transitions,
 *   entrance/emphasis/exit animations, triggers, motion paths, hyperlinks, and audio/video
 * - Auto-hiding translucent HUD (Slide X / N • Hiệu ứng Y / M, Slide Grid quick jump,
 *   Auto-Advance Play/Pause, Laser Pointer, Temporary Pen Ink, Speaker Notes, Exit)
 */
@Composable
fun PptxPcSlideshowOverlay(
  deck: PptxDeckDocument,
  startIndex: Int,
  onSlideChanged: (Int) -> Unit,
  onExit: () -> Unit,
) {
  val context = LocalContext.current
  val view = LocalView.current
  val activity = remember(context) { context.findActivity() }

  // Lock fullscreen landscape + hide system bars; restore cleanly on exit
  DisposableEffect(activity, view) {
    val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    val window = activity?.window
    val controller = window?.let { WindowCompat.getInsetsController(it, view) }
    controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller?.hide(WindowInsetsCompat.Type.systemBars())

    onDispose {
      controller?.show(WindowInsetsCompat.Type.systemBars())
      activity?.requestedOrientation = prevOrientation
    }
  }

  val totalSlides = deck.slides.size.coerceAtLeast(1)
  val initialSafeIndex = remember(deck) { startIndex.coerceIn(0, totalSlides - 1) }

  var playbackState by remember(deck) {
    val initSlide = deck.slides.getOrNull(initialSafeIndex)
    mutableStateOf(
      SlideshowPlaybackState(
        slideIndex = initialSafeIndex,
        animStep = 0,
        animTotal = initSlide?.timeline?.mainSteps?.size ?: 0,
        hasAdvTm = (initSlide?.transition?.advTmMs ?: 0) > 0,
        isAutoPlaying = true,
      )
    )
  }

  // Imperative signals into the persistent Slideshow WebView engine
  var nextSignal by remember { mutableIntStateOf(0) }
  var prevSignal by remember { mutableIntStateOf(0) }
  var jumpSlideSignal by remember { mutableStateOf(0 to initialSafeIndex) }
  var toggleAutoPlaySignal by remember { mutableIntStateOf(0) }

  var isEndScreen by remember { mutableStateOf(false) }
  var showHud by remember { mutableStateOf(true) }
  var showSlideGrid by remember { mutableStateOf(false) }
  var toolMode by remember { mutableStateOf(PcSlideshowToolMode.NONE) }
  var penColor by remember { mutableStateOf(Color(0xFFEF4444)) }
  var showNotesOverlay by remember { mutableStateOf(false) }

  // Temporary ink strokes per slide (cleared when slideshow closes)
  val strokesBySlide = remember { mutableStateMapOf<Int, MutableList<SlideshowInkStroke>>() }
  val activeStrokePoints = remember { mutableStateListOf<Offset>() }

  // Laser pointer position + soft glowing tail
  var laserPoint by remember { mutableStateOf<Offset?>(null) }
  val laserTrail = remember { mutableStateListOf<Offset>() }

  val currentIndex = playbackState.slideIndex.coerceIn(0, totalSlides - 1)

  // Auto-hide HUD after 4s of inactivity when not drawing or picking a slide
  LaunchedEffect(showHud, currentIndex, playbackState.animStep, toolMode, showSlideGrid, showNotesOverlay) {
    if (showHud && toolMode == PcSlideshowToolMode.NONE && !showNotesOverlay && !showSlideGrid && !isEndScreen) {
      delay(4000)
      showHud = false
    }
  }

  BackHandler {
    when {
      showSlideGrid -> showSlideGrid = false
      showNotesOverlay -> showNotesOverlay = false
      toolMode != PcSlideshowToolMode.NONE -> {
        toolMode = PcSlideshowToolMode.NONE
        laserPoint = null
        laserTrail.clear()
      }
      isEndScreen -> isEndScreen = false
      else -> onExit()
    }
  }

  val currentSlide = deck.slides.getOrNull(currentIndex)
  val currentStrokes = strokesBySlide[currentIndex].orEmpty()

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .testTag("pptx_slideshow_root"),
  ) {
    // 1. Persistent 60fps Offline Double-Buffered Slideshow WebView Stage
    PptxSlideshowWebViewStage(
      deck = deck,
      initialSlideIndex = initialSafeIndex,
      nextSignal = nextSignal,
      prevSignal = prevSignal,
      jumpSlideSignal = jumpSlideSignal,
      toggleAutoPlaySignal = toggleAutoPlaySignal,
      modifier = Modifier.fillMaxSize(),
      onStateChanged = { st ->
        playbackState = st
        onSlideChanged(st.slideIndex.coerceIn(0, totalSlides - 1))
      },
      onToggleHud = { showHud = !showHud },
      onEndOfShow = {
        isEndScreen = true
        showHud = true
      },
      onExitRequested = onExit,
    )

    // 2. Temporary Pen Ink + Glowing Red Laser Pointer Canvas Overlay
    // When toolMode == NONE, NO pointerInput modifier is attached so Trigger/Hyperlink/Media taps reach WebView!
    if (!isEndScreen) {
      val capturePointer = toolMode != PcSlideshowToolMode.NONE
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .then(
            if (capturePointer) {
              Modifier
                .pointerInput(toolMode, currentIndex, penColor) {
                  detectDragGestures(
                    onDragStart = { offset ->
                      if (toolMode == PcSlideshowToolMode.LASER) {
                        laserPoint = offset
                        laserTrail.clear()
                        laserTrail.add(offset)
                      } else if (toolMode == PcSlideshowToolMode.PEN) {
                        activeStrokePoints.clear()
                        activeStrokePoints.add(offset)
                      }
                    },
                    onDrag = { change, _ ->
                      change.consume()
                      val pt = change.position
                      if (toolMode == PcSlideshowToolMode.LASER) {
                        laserPoint = pt
                        laserTrail.add(pt)
                        if (laserTrail.size > 18) laserTrail.removeAt(0)
                      } else if (toolMode == PcSlideshowToolMode.PEN) {
                        activeStrokePoints.add(pt)
                      }
                    },
                    onDragEnd = {
                      if (toolMode == PcSlideshowToolMode.LASER) {
                        laserPoint = null
                        laserTrail.clear()
                      } else if (toolMode == PcSlideshowToolMode.PEN && activeStrokePoints.size >= 2) {
                        val list = strokesBySlide.getOrPut(currentIndex) { mutableStateListOf() }
                        list.add(SlideshowInkStroke(points = activeStrokePoints.toList(), color = penColor))
                        activeStrokePoints.clear()
                      }
                    },
                    onDragCancel = {
                      laserPoint = null
                      laserTrail.clear()
                      activeStrokePoints.clear()
                    },
                  )
                }
                .pointerInput(toolMode) {
                  detectTapGestures { offset ->
                    if (toolMode == PcSlideshowToolMode.LASER) {
                      laserPoint = offset
                    } else {
                      showHud = !showHud
                    }
                  }
                }
            } else {
              Modifier
            }
          )
      ) {
        for (stroke in currentStrokes) {
          if (stroke.points.size >= 2) {
            val path = Path().apply {
              moveTo(stroke.points.first().x, stroke.points.first().y)
              for (i in 1 until stroke.points.size) {
                lineTo(stroke.points[i].x, stroke.points[i].y)
              }
            }
            drawPath(
              path = path,
              color = stroke.color,
              style = Stroke(width = stroke.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
          }
        }
        if (activeStrokePoints.size >= 2) {
          val path = Path().apply {
            moveTo(activeStrokePoints.first().x, activeStrokePoints.first().y)
            for (i in 1 until activeStrokePoints.size) {
              lineTo(activeStrokePoints[i].x, activeStrokePoints[i].y)
            }
          }
          drawPath(
            path = path,
            color = penColor,
            style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }
        if (laserTrail.size >= 2) {
          for (i in 1 until laserTrail.size) {
            val ratio = i.toFloat() / laserTrail.size.toFloat()
            drawLine(
              color = Color(0xFFFF2D2D).copy(alpha = ratio * 0.65f),
              start = laserTrail[i - 1],
              end = laserTrail[i],
              strokeWidth = 7f * ratio,
              cap = StrokeCap.Round,
            )
          }
        }
        laserPoint?.let { pt ->
          drawCircle(color = Color(0xFFFF2D2D).copy(alpha = 0.28f), radius = 26f, center = pt)
          drawCircle(color = Color(0xFFFF2D2D).copy(alpha = 0.65f), radius = 13f, center = pt)
          drawCircle(color = Color.White, radius = 5.5f, center = pt)
        }
      }
    }

    // 3. End-of-show black overlay screen
    AnimatedVisibility(
      visible = isEndScreen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.94f))
          .clickable { onExit() },
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
            text = "Kết thúc trình chiếu",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
          )
          Text(
            text = "Đã trình chiếu hoàn tất $totalSlides trang. Chạm để thoát.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFCBD5E1),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
              onClick = {
                isEndScreen = false
                jumpSlideSignal = (jumpSlideSignal.first + 1) to 0
              },
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
            ) {
              Icon(Icons.Rounded.Replay, contentDescription = null, tint = Color.White)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Xem lại từ đầu", color = Color.White)
            }
            Button(
              onClick = onExit,
              colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Thoát trình chiếu")
            }
          }
        }
      }
    }

    // 4. Optional Speaker Notes floating card inside slideshow
    AnimatedVisibility(
      visible = showNotesOverlay && !currentSlide?.speakerNotes.isNullOrBlank() && !isEndScreen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(top = 60.dp, end = 20.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xE6111827),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = Modifier.widthIn(min = 240.dp, max = 360.dp),
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Ghi chú diễn giả",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = Color(0xFFFBBF24),
            )
            IconButton(
              onClick = { showNotesOverlay = false },
              modifier = Modifier.size(32.dp),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Đóng ghi chú", tint = Color.White, modifier = Modifier.size(18.dp))
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = currentSlide?.speakerNotes.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFF1F5F9),
            modifier = Modifier
              .height(120.dp)
              .verticalScroll(rememberScrollState()),
          )
        }
      }
    }

    // 5. Slide Grid Quick-Jump Modal Overlay
    AnimatedVisibility(
      visible = showSlideGrid && !isEndScreen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xEE090D16))
          .padding(horizontal = 24.dp, vertical = 16.dp),
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Chọn nhanh trang chiếu ($totalSlides trang)",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
            IconButton(
              onClick = { showSlideGrid = false },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_grid_close_btn"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Đóng lưới trang", tint = Color.White)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .testTag("slideshow_slide_grid"),
          ) {
            itemsIndexed(deck.slides, key = { idx, s -> "grid_${idx}_${s.slideNumber}" }) { idx, slide ->
              PptxSlideThumbnailCard(
                deck = deck,
                slide = slide,
                index = idx,
                isSelected = idx == currentIndex,
                onClick = {
                  showSlideGrid = false
                  jumpSlideSignal = (jumpSlideSignal.first + 1) to idx
                },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
      }
    }

    // 6. Auto-Hiding Translucent Floating HUD Bar (toggled via top-edge tap)
    AnimatedVisibility(
      visible = showHud && !isEndScreen && !showSlideGrid,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Color palette row when Pen tool is active
        if (toolMode == PcSlideshowToolMode.PEN) {
          Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xDD111827),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              listOf(
                Color(0xFFEF4444),
                Color(0xFFFACC15),
                Color(0xFF38BDF8),
                Color(0xFF4ADE80),
                Color.White,
              ).forEach { col ->
                val selected = penColor == col
                Box(
                  modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(col)
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) SlideOrange else Color.White.copy(alpha = 0.45f),
                      shape = CircleShape,
                    )
                    .clickable { penColor = col },
                )
              }
              IconButton(
                onClick = {
                  strokesBySlide[currentIndex]?.let { list ->
                    if (list.isNotEmpty()) list.removeAt(list.lastIndex)
                  }
                },
                modifier = Modifier.size(34.dp),
              ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Hoàn tác nét vẽ", tint = Color.White, modifier = Modifier.size(18.dp))
              }
              IconButton(
                onClick = { strokesBySlide[currentIndex]?.clear() },
                modifier = Modifier.size(34.dp),
              ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa nét vẽ", tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
              }
            }
          }
        }

        // Main Floating HUD Bar
        Surface(
          shape = RoundedCornerShape(28.dp),
          color = Color(0xDD0F172A),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            IconButton(
              onClick = { prevSignal += 1 },
              enabled = currentIndex > 0 || playbackState.animStep > 0,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_prev_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Bước trước / Trang trước",
                tint = if (currentIndex > 0 || playbackState.animStep > 0) Color.White else Color.White.copy(alpha = 0.35f),
              )
            }

            // Slide X / N • Hiệu ứng Y / M pill (tap opens Slide Grid)
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color.White.copy(alpha = 0.12f),
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { showSlideGrid = true }
                .testTag("slideshow_counter_pill"),
            ) {
              val statusLabel = if (playbackState.animTotal > 0) {
                "Slide ${currentIndex + 1} / $totalSlides • Hiệu ứng ${playbackState.animStep} / ${playbackState.animTotal}"
              } else {
                "Slide ${currentIndex + 1} / $totalSlides"
              }
              Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }

            IconButton(
              onClick = { nextSignal += 1 },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_next_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Hiệu ứng tiếp / Trang sau",
                tint = Color.White,
              )
            }

            // Slide Grid Quick Jump button
            IconButton(
              onClick = { showSlideGrid = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_grid_btn"),
            ) {
              Icon(
                Icons.Rounded.GridView,
                contentDescription = "Danh sách trang chiếu",
                tint = Color.White,
              )
            }

            // Auto-Advance Play/Pause toggle (when slide has advTm)
            if (playbackState.hasAdvTm) {
              Surface(
                shape = CircleShape,
                color = if (playbackState.isAutoPlaying) Color(0xFF16A34A) else Color.White.copy(alpha = 0.14f),
              ) {
                IconButton(
                  onClick = { toggleAutoPlaySignal += 1 },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_autoplay_btn"),
                ) {
                  Icon(
                    imageVector = if (playbackState.isAutoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playbackState.isAutoPlaying) "Tạm dừng tự động chuyển trang" else "Tiếp tục tự động chuyển trang",
                    tint = Color.White,
                  )
                }
              }
            }

            // Laser Pointer Toggle
            Surface(
              shape = CircleShape,
              color = if (toolMode == PcSlideshowToolMode.LASER) Color(0xFFDC2626) else Color.Transparent,
            ) {
              IconButton(
                onClick = {
                  toolMode = if (toolMode == PcSlideshowToolMode.LASER) PcSlideshowToolMode.NONE else PcSlideshowToolMode.LASER
                  laserPoint = null
                  laserTrail.clear()
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_laser_btn"),
              ) {
                Icon(
                  Icons.Rounded.RadioButtonChecked,
                  contentDescription = "Chỉ điểm laser",
                  tint = if (toolMode == PcSlideshowToolMode.LASER) Color.White else Color(0xFFFCA5A5),
                )
              }
            }

            // Pen Annotation Toggle
            Surface(
              shape = CircleShape,
              color = if (toolMode == PcSlideshowToolMode.PEN) SlideOrange else Color.Transparent,
            ) {
              IconButton(
                onClick = {
                  toolMode = if (toolMode == PcSlideshowToolMode.PEN) PcSlideshowToolMode.NONE else PcSlideshowToolMode.PEN
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_pen_btn"),
              ) {
                Icon(
                  Icons.Rounded.Brush,
                  contentDescription = "Bút vẽ trình chiếu",
                  tint = Color.White,
                )
              }
            }

            // Speaker Notes toggle (only shown if slide has notes)
            if (!currentSlide?.speakerNotes.isNullOrBlank()) {
              Surface(
                shape = CircleShape,
                color = if (showNotesOverlay) Color(0xFFD97706) else Color.Transparent,
              ) {
                IconButton(
                  onClick = { showNotesOverlay = !showNotesOverlay },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_notes_btn"),
                ) {
                  Icon(
                    Icons.AutoMirrored.Rounded.Notes,
                    contentDescription = "Ghi chú diễn giả",
                    tint = Color.White,
                  )
                }
              }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Exit Slideshow
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = Color(0xFFDC2626).copy(alpha = 0.85f),
            ) {
              Row(
                modifier = Modifier
                  .clickable { onExit() }
                  .padding(horizontal = 12.dp, vertical = 10.dp)
                  .testTag("slideshow_exit_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = "Thoát trình chiếu", tint = Color.White, modifier = Modifier.size(18.dp))
                Text(
                  text = "Thoát",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                )
              }
            }
          }
        }
      }
    }
  }
}
