package com.example.ui.editors

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.imageLoader
import coil.request.ImageRequest
import com.example.data.util.PptxBackground
import com.example.data.util.PptxDeckDocument
import com.example.data.util.PptxImageElement
import com.example.ui.theme.SlideOrange
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.hypot

private enum class PcSlideshowToolMode {
  NONE,
  LASER,
  PEN,
  HIGHLIGHTER,
  ERASER,
}

private enum class SlideshowScreenCover {
  NONE,
  BLACK,
  WHITE,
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

  // Lock fullscreen landscape + Keep Screen On + hide system bars; restore cleanly on exit
  DisposableEffect(activity, view) {
    val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    val window = activity?.window
    window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    val prevKeepScreenOn = view.keepScreenOn
    view.keepScreenOn = true
    val controller = window?.let { WindowCompat.getInsetsController(it, view) }
    controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller?.hide(WindowInsetsCompat.Type.systemBars())

    onDispose {
      view.keepScreenOn = prevKeepScreenOn
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
  var screenCover by remember { mutableStateOf(SlideshowScreenCover.NONE) }

  // Presentation Timer (mm:ss)
  var elapsedSeconds by remember { mutableIntStateOf(0) }
  LaunchedEffect(isEndScreen) {
    while (!isEndScreen) {
      delay(1000)
      elapsedSeconds += 1
    }
  }

  // User-configurable Auto-Play Slideshow (3s / 5s / 10s + Loop toggle)
  var customAutoPlayEnabled by remember { mutableStateOf(false) }
  var customAutoPlayIntervalSec by remember { mutableIntStateOf(5) }
  var loopSlideshow by remember(deck.loopSlideshow) { mutableStateOf(deck.loopSlideshow) }

  // Active embedded hardware-accelerated video player inside slideshow
  var activeSlideshowVideo by remember { mutableStateOf<ActiveEmbeddedVideo?>(null) }

  // Temporary ink strokes per slide (cleared when slideshow closes)
  val strokesBySlide = remember { mutableStateMapOf<Int, MutableList<SlideshowInkStroke>>() }
  val activeStrokePoints = remember { mutableStateListOf<Offset>() }

  // Laser pointer position + soft glowing tail
  var laserPoint by remember { mutableStateOf<Offset?>(null) }
  val laserTrail = remember { mutableStateListOf<Offset>() }

  val currentIndex = playbackState.slideIndex.coerceIn(0, totalSlides - 1)

  // Automatically close embedded video when changing slide
  LaunchedEffect(currentIndex) {
    activeSlideshowVideo = null
    // 60fps Preload Next Slide (i + 1) background & image assets into Coil cache
    val cacheDir = deck.cacheDirPath ?: return@LaunchedEffect
    val nextSlide = deck.slides.getOrNull(currentIndex + 1) ?: return@LaunchedEffect
    val loader = context.imageLoader
    val bg = nextSlide.background
    if (bg is PptxBackground.Image) {
      val f = File(cacheDir, bg.mediaFileName)
      if (f.exists()) loader.enqueue(ImageRequest.Builder(context).data(f).build())
    }
    nextSlide.elements.filterIsInstance<PptxImageElement>().take(8).forEach { img ->
      if (img.mediaFileName.isNotBlank()) {
        val f = File(cacheDir, img.mediaFileName)
        if (f.exists()) loader.enqueue(ImageRequest.Builder(context).data(f).build())
      }
    }
  }

  // Custom Auto-Play Slideshow timer (pauses while video is playing or screen is covered)
  LaunchedEffect(
    customAutoPlayEnabled,
    customAutoPlayIntervalSec,
    loopSlideshow,
    currentIndex,
    playbackState.animStep,
    activeSlideshowVideo,
    screenCover,
    isEndScreen,
  ) {
    if (customAutoPlayEnabled && activeSlideshowVideo == null && screenCover == SlideshowScreenCover.NONE && !isEndScreen) {
      delay(customAutoPlayIntervalSec * 1000L)
      if (currentIndex >= totalSlides - 1 && playbackState.animStep >= playbackState.animTotal) {
        if (loopSlideshow) {
          jumpSlideSignal = (jumpSlideSignal.first + 1) to 0
        } else {
          customAutoPlayEnabled = false
          isEndScreen = true
          showHud = true
        }
      } else {
        nextSignal += 1
      }
    }
  }

  // Auto-hide HUD after 4s of inactivity when not drawing or picking a slide
  LaunchedEffect(showHud, currentIndex, playbackState.animStep, toolMode, showSlideGrid, showNotesOverlay) {
    if (showHud && toolMode == PcSlideshowToolMode.NONE && !showNotesOverlay && !showSlideGrid && !isEndScreen) {
      delay(4000)
      showHud = false
    }
  }

  fun eraseStrokesNear(point: Offset) {
    val list = strokesBySlide[currentIndex] ?: return
    val threshold = 36f
    list.removeAll { stroke ->
      stroke.points.any { p -> hypot(p.x - point.x, p.y - point.y) <= threshold }
    }
  }

  BackHandler {
    when {
      activeSlideshowVideo != null -> activeSlideshowVideo = null
      screenCover != SlideshowScreenCover.NONE -> screenCover = SlideshowScreenCover.NONE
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
        if (loopSlideshow) {
          jumpSlideSignal = (jumpSlideSignal.first + 1) to 0
        } else {
          isEndScreen = true
          showHud = true
        }
      },
      onExitRequested = onExit,
      onPlayEmbeddedVideo = { fileName, loop, mute ->
        val cacheDir = deck.cacheDirPath
        if (!cacheDir.isNullOrBlank()) {
          val target = File(cacheDir, fileName)
          if (target.exists() && target.isFile) {
            activeSlideshowVideo = ActiveEmbeddedVideo(file = target, loop = loop, initialMute = mute)
          } else {
            Toast.makeText(context, "Không tìm thấy tệp video nhúng trong slide", Toast.LENGTH_SHORT).show()
          }
        }
      },
    )

    // 2. Temporary Pen, Highlighter, Eraser + Glowing Red Laser Pointer Canvas Overlay
    // When toolMode == NONE, NO pointerInput modifier is attached so Trigger/Hyperlink/Media taps reach WebView!
    if (!isEndScreen && screenCover == SlideshowScreenCover.NONE) {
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
                      when (toolMode) {
                        PcSlideshowToolMode.LASER -> {
                          laserPoint = offset
                          laserTrail.clear()
                          laserTrail.add(offset)
                        }
                        PcSlideshowToolMode.PEN, PcSlideshowToolMode.HIGHLIGHTER -> {
                          activeStrokePoints.clear()
                          activeStrokePoints.add(offset)
                        }
                        PcSlideshowToolMode.ERASER -> {
                          eraseStrokesNear(offset)
                        }
                        PcSlideshowToolMode.NONE -> Unit
                      }
                    },
                    onDrag = { change, _ ->
                      change.consume()
                      val pt = change.position
                      when (toolMode) {
                        PcSlideshowToolMode.LASER -> {
                          laserPoint = pt
                          laserTrail.add(pt)
                          if (laserTrail.size > 18) laserTrail.removeAt(0)
                        }
                        PcSlideshowToolMode.PEN, PcSlideshowToolMode.HIGHLIGHTER -> {
                          activeStrokePoints.add(pt)
                        }
                        PcSlideshowToolMode.ERASER -> {
                          eraseStrokesNear(pt)
                        }
                        PcSlideshowToolMode.NONE -> Unit
                      }
                    },
                    onDragEnd = {
                      when (toolMode) {
                        PcSlideshowToolMode.LASER -> {
                          laserPoint = null
                          laserTrail.clear()
                        }
                        PcSlideshowToolMode.PEN -> {
                          if (activeStrokePoints.size >= 2) {
                            val list = strokesBySlide.getOrPut(currentIndex) { mutableStateListOf() }
                            list.add(SlideshowInkStroke(points = activeStrokePoints.toList(), color = penColor, strokeWidth = 7f))
                          }
                          activeStrokePoints.clear()
                        }
                        PcSlideshowToolMode.HIGHLIGHTER -> {
                          if (activeStrokePoints.size >= 2) {
                            val list = strokesBySlide.getOrPut(currentIndex) { mutableStateListOf() }
                            list.add(
                              SlideshowInkStroke(
                                points = activeStrokePoints.toList(),
                                color = penColor.copy(alpha = 0.42f),
                                strokeWidth = 24f,
                              )
                            )
                          }
                          activeStrokePoints.clear()
                        }
                        else -> activeStrokePoints.clear()
                      }
                    },
                    onDragCancel = {
                      laserPoint = null
                      laserTrail.clear()
                      activeStrokePoints.clear()
                    },
                  )
                }
                .pointerInput(toolMode, currentIndex) {
                  detectTapGestures { offset ->
                    when (toolMode) {
                      PcSlideshowToolMode.LASER -> laserPoint = offset
                      PcSlideshowToolMode.ERASER -> eraseStrokesNear(offset)
                      else -> showHud = !showHud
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
          val isHighlight = toolMode == PcSlideshowToolMode.HIGHLIGHTER
          drawPath(
            path = path,
            color = if (isHighlight) penColor.copy(alpha = 0.42f) else penColor,
            style = Stroke(
              width = if (isHighlight) 24f else 7f,
              cap = StrokeCap.Round,
              join = StrokeJoin.Round,
            ),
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

    // 2b. Live Presentation Timer Pill (Top-Left, tap to reset)
    AnimatedVisibility(
      visible = showHud && !isEndScreen && !showSlideGrid && screenCover == SlideshowScreenCover.NONE,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopStart)
        .padding(start = 16.dp, top = 14.dp),
    ) {
      val mins = elapsedSeconds / 60
      val secs = elapsedSeconds % 60
      val timerStr = String.format(Locale.US, "%02d:%02d", mins, secs)
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xCC0F172A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
        modifier = Modifier
          .clip(RoundedCornerShape(20.dp))
          .clickable { elapsedSeconds = 0 }
          .testTag("slideshow_timer_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Timer,
            contentDescription = "Đồng hồ thuyết trình",
            tint = Color(0xFF38BDF8),
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = timerStr,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
          )
        }
      }
    }

    // 2c. Instant Black / White Screen Cover (B / W PowerPoint shortcut)
    if (screenCover != SlideshowScreenCover.NONE) {
      val isBlack = screenCover == SlideshowScreenCover.BLACK
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(if (isBlack) Color.Black else Color.White)
          .clickable { screenCover = SlideshowScreenCover.NONE }
          .testTag("slideshow_screen_cover"),
        contentAlignment = Alignment.BottomCenter,
      ) {
        Text(
          text = if (isBlack) "Màn hình đen (B) — chạm bất kỳ để quay lại slide" else "Màn hình trắng (W) — chạm bất kỳ để quay lại slide",
          style = MaterialTheme.typography.labelSmall,
          color = if (isBlack) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.35f),
          modifier = Modifier.padding(bottom = 16.dp),
        )
      }
    }

    // 2d. Hardware-Accelerated Embedded Video Player Overlay inside Slideshow
    activeSlideshowVideo?.let { video ->
      PptxEmbeddedVideoPlayerOverlay(
        video = video,
        onClose = { activeSlideshowVideo = null },
      )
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

    // 6. Auto-Hiding Translucent Floating HUD Bar (toggled via tap)
    AnimatedVisibility(
      visible = showHud && !isEndScreen && !showSlideGrid && screenCover == SlideshowScreenCover.NONE && activeSlideshowVideo == null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Color palette & eraser/undo row when Pen, Highlighter, or Eraser tool is active
        if (toolMode == PcSlideshowToolMode.PEN || toolMode == PcSlideshowToolMode.HIGHLIGHTER || toolMode == PcSlideshowToolMode.ERASER) {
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
                Color(0xFFEF4444), // Đỏ
                Color(0xFFFACC15), // Vàng
                Color(0xFF38BDF8), // Xanh dương
                Color.White,       // Trắng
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
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa sạch nét vẽ", tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
              }
            }
          }
        }

        // Auto-Play interval & loop strip when Auto-Play is enabled
        if (customAutoPlayEnabled) {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xDD0F172A),
            border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.6f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text("Tự động chuyển:", color = Color(0xFFBBF7D0), fontSize = 11.sp, fontWeight = FontWeight.Bold)
              listOf(3, 5, 10).forEach { sec ->
                val sel = customAutoPlayIntervalSec == sec
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (sel) Color(0xFF16A34A) else Color.White.copy(alpha = 0.14f),
                  modifier = Modifier.clickable { customAutoPlayIntervalSec = sec },
                ) {
                  Text(
                    text = "${sec}s",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (loopSlideshow) Color(0xFF0284C7) else Color.White.copy(alpha = 0.14f),
                modifier = Modifier.clickable { loopSlideshow = !loopSlideshow },
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Icon(Icons.Rounded.Repeat, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                  Text("Lặp", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }

        // Main Floating HUD Bar (Horizontally scrollable on narrow landscape screens)
        Surface(
          shape = RoundedCornerShape(28.dp),
          color = Color(0xDD0F172A),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        ) {
          Row(
            modifier = Modifier
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 10.dp, vertical = 4.dp),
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
                "Slide ${currentIndex + 1}/$totalSlides • ${playbackState.animStep}/${playbackState.animTotal}"
              } else {
                "Slide ${currentIndex + 1}/$totalSlides"
              }
              Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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

            // Auto-Play Slideshow Toggle (works on any deck with 3s/5s/10s + Loop, or slide advTm)
            Surface(
              shape = CircleShape,
              color = if (customAutoPlayEnabled || (playbackState.hasAdvTm && playbackState.isAutoPlaying)) Color(0xFF16A34A) else Color.White.copy(alpha = 0.12f),
            ) {
              IconButton(
                onClick = {
                  if (playbackState.hasAdvTm) {
                    toggleAutoPlaySignal += 1
                  } else {
                    customAutoPlayEnabled = !customAutoPlayEnabled
                  }
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_autoplay_btn"),
              ) {
                val active = customAutoPlayEnabled || (playbackState.hasAdvTm && playbackState.isAutoPlaying)
                Icon(
                  imageVector = if (active) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = if (active) "Tạm dừng tự động chuyển trang" else "Tự động chuyển trang",
                  tint = Color.White,
                )
              }
            }

            // Instant Black Screen (B) & White Screen (W)
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = Color.Black,
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
              modifier = Modifier
                .clickable { screenCover = SlideshowScreenCover.BLACK }
                .testTag("slideshow_black_screen_btn"),
            ) {
              Text(
                text = "B",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
              )
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = Color.White,
              border = BorderStroke(1.dp, Color(0xFF94A3B8)),
              modifier = Modifier
                .clickable { screenCover = SlideshowScreenCover.WHITE }
                .testTag("slideshow_white_screen_btn"),
            ) {
              Text(
                text = "W",
                color = Color.Black,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              )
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

            // Semi-transparent Highlighter Toggle (Bút dạ quang)
            Surface(
              shape = CircleShape,
              color = if (toolMode == PcSlideshowToolMode.HIGHLIGHTER) Color(0xFFEAB308) else Color.Transparent,
            ) {
              IconButton(
                onClick = {
                  if (toolMode == PcSlideshowToolMode.HIGHLIGHTER) {
                    toolMode = PcSlideshowToolMode.NONE
                  } else {
                    toolMode = PcSlideshowToolMode.HIGHLIGHTER
                    penColor = Color(0xFFFACC15)
                  }
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_highlighter_btn"),
              ) {
                Icon(
                  Icons.Rounded.BorderColor,
                  contentDescription = "Bút dạ quang",
                  tint = if (toolMode == PcSlideshowToolMode.HIGHLIGHTER) Color.Black else Color(0xFFFDE047),
                )
              }
            }

            // Stroke Eraser Toggle (Tẩy nét vẽ)
            Surface(
              shape = CircleShape,
              color = if (toolMode == PcSlideshowToolMode.ERASER) Color(0xFFEC4899) else Color.Transparent,
            ) {
              IconButton(
                onClick = {
                  toolMode = if (toolMode == PcSlideshowToolMode.ERASER) PcSlideshowToolMode.NONE else PcSlideshowToolMode.ERASER
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("slideshow_eraser_btn"),
              ) {
                Icon(
                  Icons.Rounded.AutoFixHigh,
                  contentDescription = "Tẩy nét vẽ",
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
