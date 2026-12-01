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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
 * - Black outer letterbox background around exact-ratio WebView slide
 * - Tap left/right or swipe to advance with smooth CSS transitions
 * - Center tap toggles translucent floating HUD (page counter, Laser pointer, temporary Pen ink, Speaker Notes, Exit)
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
  var currentIndex by remember { mutableIntStateOf(startIndex.coerceIn(0, totalSlides - 1)) }
  var transitionDir by remember { mutableIntStateOf(0) }
  var isEndScreen by remember { mutableStateOf(false) }
  var showHud by remember { mutableStateOf(true) }
  var toolMode by remember { mutableStateOf(PcSlideshowToolMode.NONE) }
  var penColor by remember { mutableStateOf(Color(0xFFEF4444)) }
  var showNotesOverlay by remember { mutableStateOf(false) }

  // Temporary ink strokes per slide (cleared when slideshow closes)
  val strokesBySlide = remember { mutableStateMapOf<Int, MutableList<SlideshowInkStroke>>() }
  val activeStrokePoints = remember { mutableStateListOf<Offset>() }

  // Laser pointer position + trail
  var laserPoint by remember { mutableStateOf<Offset?>(null) }
  val laserTrail = remember { mutableStateListOf<Offset>() }

  // Auto-hide HUD after 4s of inactivity when not drawing
  LaunchedEffect(showHud, currentIndex, toolMode) {
    if (showHud && toolMode == PcSlideshowToolMode.NONE && !showNotesOverlay && !isEndScreen) {
      delay(4000)
      showHud = false
    }
  }

  BackHandler {
    when {
      showNotesOverlay -> showNotesOverlay = false
      toolMode != PcSlideshowToolMode.NONE -> {
        toolMode = PcSlideshowToolMode.NONE
        laserPoint = null
        laserTrail.clear()
      }
      else -> onExit()
    }
  }

  fun goNext() {
    if (isEndScreen) {
      onExit()
      return
    }
    if (currentIndex < deck.slides.lastIndex) {
      transitionDir = 1
      currentIndex += 1
      onSlideChanged(currentIndex)
    } else {
      isEndScreen = true
      showHud = true
    }
  }

  fun goPrev() {
    if (isEndScreen) {
      isEndScreen = false
      transitionDir = -1
      return
    }
    if (currentIndex > 0) {
      transitionDir = -1
      currentIndex -= 1
      onSlideChanged(currentIndex)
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
    if (isEndScreen) {
      Box(
        modifier = Modifier
          .fillMaxSize()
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
            text = "Đã trình chiếu hoàn tất ${deck.slides.size} trang. Chạm để thoát.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFCBD5E1),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
              onClick = {
                isEndScreen = false
                transitionDir = -1
                currentIndex = 0
                onSlideChanged(0)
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
    } else {
      // 1. Offline PC-layout WebView slide stage
      PptxWebViewStage(
        deck = deck,
        slideIndex = currentIndex,
        isSlideshow = true,
        stageBackgroundHex = "#000000",
        transitionDirection = transitionDir,
        modifier = Modifier.fillMaxSize(),
        onSwipeNext = { goNext() },
        onSwipePrev = { goPrev() },
        onTapLeft = { goPrev() },
        onTapRight = { goNext() },
        onTapCenter = { showHud = !showHud },
      )

      // 2. Temporary Pen Ink + Laser Pointer Canvas overlay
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
                        if (laserTrail.size > 16) laserTrail.removeAt(0)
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
        // Draw committed temporary ink strokes for this slide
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
        // Draw active ink stroke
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
        // Draw glowing red laser pointer & fading trail
        if (laserTrail.size >= 2) {
          for (i in 1 until laserTrail.size) {
            val alpha = (i.toFloat() / laserTrail.size.toFloat()) * 0.65f
            drawLine(
              color = Color(0xFFFF2D2D).copy(alpha = alpha),
              start = laserTrail[i - 1],
              end = laserTrail[i],
              strokeWidth = 6f * (i.toFloat() / laserTrail.size.toFloat()),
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

    // 3. Optional Speaker Notes floating card inside slideshow
    AnimatedVisibility(
      visible = showNotesOverlay && !currentSlide?.speakerNotes.isNullOrBlank(),
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(top = 64.dp, end = 20.dp),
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

    // 4. Translucent Floating HUD Bar (shown/hidden on center tap)
    AnimatedVisibility(
      visible = showHud && !isEndScreen,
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

        // Main HUD bar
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
              onClick = { goPrev() },
              enabled = currentIndex > 0,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_prev_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Trang trước",
                tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.35f),
              )
            }

            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color.White.copy(alpha = 0.12f),
            ) {
              Text(
                text = "${currentIndex + 1} / $totalSlides",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }

            IconButton(
              onClick = { goNext() },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_next_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Trang sau",
                tint = Color.White,
              )
            }

            Spacer(modifier = Modifier.width(4.dp))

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

            // Speaker Notes toggle (only highlighted if slide has notes)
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
