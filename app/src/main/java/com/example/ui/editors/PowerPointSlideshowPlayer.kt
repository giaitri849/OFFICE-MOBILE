package com.example.ui.editors

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.util.PresentationModel
import com.example.data.util.SlideAnimationTrigger
import com.example.data.util.SlideData
import com.example.data.util.SlideEntranceAnimation
import com.example.data.util.SlideTransitionDirection
import com.example.data.util.SlideTransitionType
import com.example.ui.theme.LocalUseDarkTheme
import com.example.ui.theme.PdfRed
import com.example.ui.theme.SlideOrange
import kotlinx.coroutines.delay

enum class SlideshowToolMode {
  NAVIGATE,
  LASER_POINTER,
  PEN,
  HIGHLIGHTER,
}

enum class SlideshowScreenCurtain {
  NONE,
  BLACKOUT,
  WHITEOUT,
}

@Composable
fun PowerPointSlideshowPlayer(
  deck: PresentationModel,
  startSlideIndex: Int = 0,
  startInPresenterView: Boolean = false,
  onExit: () -> Unit,
) {
  BackHandler { onExit() }

  val context = LocalContext.current
  val activity = remember(context) { context.findActivity() }
  var isLandscapeForced by remember { mutableStateOf(true) }

  // Immersive fullscreen + orientation management (restores cleanly on exit)
  DisposableEffect(activity, isLandscapeForced) {
    val window = activity?.window
    val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    if (activity != null && isLandscapeForced) {
      activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
    if (window != null) {
      val controller = WindowCompat.getInsetsController(window, window.decorView)
      controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    }
    onDispose {
      if (window != null) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
      if (activity != null) {
        activity.requestedOrientation = prevOrientation
      }
    }
  }

  // Filter out hidden slides (unless all slides are hidden)
  val playableSlides = remember(deck.slides) {
    val visible = deck.slides.filterNot { it.isHidden }
    visible.ifEmpty { deck.slides }
  }

  val initialIdx = remember(startSlideIndex, deck.slides, playableSlides) {
    val requestedId = deck.slides.getOrNull(startSlideIndex)?.id
    val mapped = playableSlides.indexOfFirst { it.id == requestedId }
    if (mapped >= 0) mapped else 0
  }

  var currentIndex by remember { mutableIntStateOf(initialIdx) }
  var previousIndex by remember { mutableIntStateOf(initialIdx) }
  var isEndOfShow by remember { mutableStateOf(false) }

  var presenterViewMode by remember { mutableStateOf(startInPresenterView) }
  var showOverviewGrid by remember { mutableStateOf(false) }
  var showHudControls by remember { mutableStateOf(true) }
  var toolMode by remember { mutableStateOf(SlideshowToolMode.NAVIGATE) }
  var curtainMode by remember { mutableStateOf(SlideshowScreenCurtain.NONE) }
  var isAutoPlaying by remember { mutableStateOf(deck.autoAdvanceSeconds > 0) }
  var zoomLevel by remember { mutableFloatStateOf(1.0f) }

  // Live ink per slide + laser pointer trail
  var inkColor by remember { mutableStateOf(Color(0xFFEF4444)) }
  val slideInkMap = remember { mutableStateMapOf<Int, List<InkStroke>>() }
  val laserTrail = remember { mutableStateListOf<Offset>() }
  var laserActivePoint by remember { mutableStateOf<Offset?>(null) }

  // Elapsed presentation timer (for Presenter View)
  var elapsedSeconds by remember { mutableIntStateOf(0) }
  var timerRunning by remember { mutableStateOf(true) }
  LaunchedEffect(timerRunning) {
    while (timerRunning) {
      delay(1000L)
      elapsedSeconds++
    }
  }

  val currentSlide = playableSlides.getOrElse(currentIndex) { playableSlides.first() }
  val totalSteps = remember(currentSlide) { computeSlideRevealSteps(currentSlide) }

  // Step-by-step animation reveal counter
  var revealedStepCount by remember(currentIndex) {
    mutableIntStateOf(
      when {
        currentSlide.entranceAnimation == SlideEntranceAnimation.NONE -> Int.MAX_VALUE
        currentSlide.animationTrigger == SlideAnimationTrigger.WITH_PREVIOUS -> Int.MAX_VALUE
        currentSlide.animationTrigger == SlideAnimationTrigger.ON_CLICK -> 1 // Title appears first; clicks reveal bullets/shapes
        else -> 0
      }
    )
  }
  var replayCounter by remember { mutableIntStateOf(0) }

  // Slide transition progress (0f -> 1f)
  val transitionAnim = remember { Animatable(1f) }
  var transitionForward by remember { mutableStateOf(true) }

  fun navigateToSlide(targetIdx: Int, forward: Boolean) {
    if (targetIdx < 0) return
    if (targetIdx >= playableSlides.size) {
      if (deck.loopContinuously && playableSlides.isNotEmpty()) {
        previousIndex = currentIndex
        currentIndex = 0
        transitionForward = true
        isEndOfShow = false
      } else {
        isEndOfShow = true
      }
      return
    }
    previousIndex = currentIndex
    currentIndex = targetIdx
    transitionForward = forward
    isEndOfShow = false
    zoomLevel = 1f
  }

  fun handleAdvance() {
    if (curtainMode != SlideshowScreenCurtain.NONE) {
      curtainMode = SlideshowScreenCurtain.NONE
      return
    }
    if (isEndOfShow) {
      onExit()
      return
    }
    if (revealedStepCount < totalSteps && currentSlide.entranceAnimation != SlideEntranceAnimation.NONE) {
      revealedStepCount++
    } else {
      navigateToSlide(currentIndex + 1, forward = true)
    }
  }

  fun handleGoBack() {
    if (curtainMode != SlideshowScreenCurtain.NONE) {
      curtainMode = SlideshowScreenCurtain.NONE
      return
    }
    if (isEndOfShow) {
      isEndOfShow = false
      return
    }
    if (currentIndex > 0) {
      navigateToSlide(currentIndex - 1, forward = false)
    }
  }

  // Trigger transition animation whenever currentIndex or replayCounter changes
  LaunchedEffect(currentIndex, replayCounter) {
    val activeTransition = currentSlide.transition ?: deck.transition
    val duration = currentSlide.transitionDurationMs.coerceIn(150, 1600)
    if (activeTransition == SlideTransitionType.NONE) {
      transitionAnim.snapTo(1f)
    } else {
      transitionAnim.snapTo(0f)
      transitionAnim.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
      )
    }

    // Handle automatic AFTER_PREVIOUS step reveal
    if (currentSlide.entranceAnimation != SlideEntranceAnimation.NONE &&
      currentSlide.animationTrigger == SlideAnimationTrigger.AFTER_PREVIOUS
    ) {
      revealedStepCount = 0
      for (step in 1..totalSteps) {
        delay(340L)
        revealedStepCount = step
      }
    } else if (currentSlide.animationTrigger == SlideAnimationTrigger.WITH_PREVIOUS) {
      revealedStepCount = Int.MAX_VALUE
    }
  }

  // Auto-advance timer when Auto-Play is active
  LaunchedEffect(currentIndex, isAutoPlaying, isEndOfShow) {
    if (!isAutoPlaying || isEndOfShow) return@LaunchedEffect
    val waitSec = when {
      currentSlide.autoAdvanceSeconds > 0 -> currentSlide.autoAdvanceSeconds
      deck.autoAdvanceSeconds > 0 -> deck.autoAdvanceSeconds
      else -> 4
    }
    // Reveal remaining steps first, then advance slide
    while (revealedStepCount < totalSteps && currentSlide.entranceAnimation != SlideEntranceAnimation.NONE) {
      delay(900L)
      revealedStepCount++
    }
    delay(waitSec * 1000L)
    navigateToSlide(currentIndex + 1, forward = true)
  }

  val isDarkTheme = LocalUseDarkTheme.current
  val stageBackdropColor = if (isDarkTheme) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surfaceVariant
  val hudSurfaceColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
  val hudContentColor = MaterialTheme.colorScheme.onSurface
  val hudMutedColor = MaterialTheme.colorScheme.onSurfaceVariant

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(stageBackdropColor)
      .testTag("ppt_slideshow_root"),
  ) {
    if (isEndOfShow) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clickable { onExit() }
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = "Kết thúc trình chiếu.",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = hudContentColor,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Chạm vào bất kỳ đâu để thoát về trình soạn thảo Powerpoint.",
            style = MaterialTheme.typography.bodyMedium,
            color = hudMutedColor,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(20.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
              onClick = {
                isEndOfShow = false
                navigateToSlide(0, forward = true)
              },
              colors = ButtonDefaults.buttonColors(containerColor = SlideOrange, contentColor = Color.White),
            ) {
              Icon(Icons.Rounded.Replay, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Chiếu lại từ đầu")
            }
            Button(
              onClick = onExit,
              colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              ),
            ) {
              Text("Thoát trình chiếu")
            }
          }
        }
      }
      return@Box
    }

    // Main Content Area: Presenter View OR Fullscreen Stage
    if (presenterViewMode) {
      PresenterViewLayout(
        deck = deck,
        playableSlides = playableSlides,
        currentIndex = currentIndex,
        previousIndex = previousIndex,
        transitionProgress = transitionAnim.value,
        transitionForward = transitionForward,
        revealedStepCount = revealedStepCount,
        replayCounter = replayCounter,
        elapsedSeconds = elapsedSeconds,
        timerRunning = timerRunning,
        onToggleTimer = { timerRunning = !timerRunning },
        onResetTimer = { elapsedSeconds = 0 },
        onPrev = { handleGoBack() },
        onNext = { handleAdvance() },
        onExitPresenterView = { presenterViewMode = false },
        onExitSlideshow = onExit,
      )
    } else {
      // Fullscreen Interactive Stage with Transitions + Laser + Ink + Swipe
      val activeStrokes = slideInkMap[currentIndex].orEmpty()
      var dragTotalX by remember { mutableFloatStateOf(0f) }

      Box(
        modifier = Modifier
          .fillMaxSize()
          .twoFingerPinchZoom(
            currentZoom = zoomLevel,
            minZoom = 1f,
            maxZoom = 2.4f,
            onZoomChange = { zoomLevel = it },
          )
          .then(
            if (toolMode == SlideshowToolMode.NAVIGATE) {
              Modifier
                .clickable { handleAdvance() }
                .pointerInput(currentIndex) {
                  detectHorizontalDragGestures(
                    onDragStart = { dragTotalX = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragTotalX += dragAmount },
                    onDragEnd = {
                      if (dragTotalX < -70f) handleAdvance()
                      else if (dragTotalX > 70f) handleGoBack()
                      dragTotalX = 0f
                    },
                  )
                }
            } else Modifier
          ),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (showHudControls) 16.dp else 4.dp, vertical = if (showHudControls) 52.dp else 8.dp)
            .graphicsLayer {
              scaleX = zoomLevel
              scaleY = zoomLevel
            },
          contentAlignment = Alignment.Center,
        ) {
          TransitionedSlideStage(
            deck = deck,
            previousSlide = playableSlides.getOrNull(previousIndex),
            currentSlide = currentSlide,
            currentSlideNumber = currentIndex + 1,
            totalSlides = playableSlides.size,
            progress = transitionAnim.value,
            forward = transitionForward,
            revealedStepCount = revealedStepCount,
            replayCounter = replayCounter,
          )

          // Live Pen / Highlighter Overlay
          if (toolMode == SlideshowToolMode.PEN || toolMode == SlideshowToolMode.HIGHLIGHTER || activeStrokes.isNotEmpty()) {
            InkOverlayCanvas(
              strokes = activeStrokes,
              isDrawEnabled = toolMode == SlideshowToolMode.PEN || toolMode == SlideshowToolMode.HIGHLIGHTER,
              penColor = if (toolMode == SlideshowToolMode.HIGHLIGHTER) inkColor.copy(alpha = 0.35f) else inkColor,
              strokeWidthPx = if (toolMode == SlideshowToolMode.HIGHLIGHTER) 24f else 8f,
              onAddStroke = { stroke ->
                slideInkMap[currentIndex] = slideInkMap[currentIndex].orEmpty() + stroke
              },
            )
          }

          // Laser Pointer Overlay
          if (toolMode == SlideshowToolMode.LASER_POINTER) {
            Canvas(
              modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                  detectDragGestures(
                    onDragStart = { pos ->
                      laserActivePoint = pos
                      laserTrail.clear()
                      laserTrail.add(pos)
                    },
                    onDrag = { change, _ ->
                      change.consume()
                      laserActivePoint = change.position
                      laserTrail.add(change.position)
                      if (laserTrail.size > 24) laserTrail.removeAt(0)
                    },
                    onDragEnd = {
                      laserActivePoint = null
                      laserTrail.clear()
                    },
                    onDragCancel = {
                      laserActivePoint = null
                      laserTrail.clear()
                    },
                  )
                },
            ) {
              if (laserTrail.size >= 2) {
                val path = Path().apply {
                  moveTo(laserTrail.first().x, laserTrail.first().y)
                  for (i in 1 until laserTrail.size) lineTo(laserTrail[i].x, laserTrail[i].y)
                }
                drawPath(
                  path = path,
                  color = Color(0x66FF1744),
                  style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
              }
              laserActivePoint?.let { pt ->
                drawCircle(color = Color(0x44FF1744), radius = 34f, center = pt)
                drawCircle(color = Color(0xCCFF1744), radius = 16f, center = pt)
                drawCircle(color = Color.White, radius = 6f, center = pt)
              }
            }
          }
        }
      }

      // Top HUD Bar
      if (showHudControls) {
        Row(
          modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .background(hudSurfaceColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = SlideOrange,
            ) {
              Text(
                text = "Slide ${currentIndex + 1}/${playableSlides.size}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
            val activeTr = (currentSlide.transition ?: deck.transition).labelVi
            val animStepText = if (currentSlide.entranceAnimation != SlideEntranceAnimation.NONE && revealedStepCount < totalSteps) {
              " • Ý ${revealedStepCount.coerceAtLeast(0)}/$totalSteps"
            } else ""
            Text(
              text = "$activeTr • ${currentSlide.entranceAnimation.labelVi}$animStepText",
              style = MaterialTheme.typography.labelSmall,
              color = hudMutedColor,
            )
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = { isLandscapeForced = !isLandscapeForced },
              modifier = Modifier.size(38.dp),
            ) {
              Icon(Icons.Rounded.ScreenRotation, contentDescription = "Xoay màn hình", tint = hudContentColor, modifier = Modifier.size(19.dp))
            }
            IconButton(
              onClick = { presenterViewMode = true },
              modifier = Modifier.size(38.dp).testTag("slideshow_presenter_view_btn"),
            ) {
              Icon(Icons.Rounded.Splitscreen, contentDescription = "Chế độ Diễn giả", tint = hudContentColor, modifier = Modifier.size(19.dp))
            }
            IconButton(
              onClick = { showOverviewGrid = true },
              modifier = Modifier.size(38.dp).testTag("slideshow_grid_btn"),
            ) {
              Icon(Icons.Rounded.GridView, contentDescription = "Lưới chọn slide", tint = hudContentColor, modifier = Modifier.size(19.dp))
            }
            IconButton(
              onClick = { showHudControls = false },
              modifier = Modifier.size(38.dp),
            ) {
              Icon(Icons.Rounded.Visibility, contentDescription = "Ẩn thanh điều khiển", tint = hudMutedColor, modifier = Modifier.size(19.dp))
            }
            IconButton(
              onClick = onExit,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("ppt_exit_slideshow_button"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Thoát trình chiếu", tint = hudContentColor)
            }
          }
        }

        // Bottom PC Presenter Control Dock
        Surface(
          color = hudSurfaceColor,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            if (toolMode == SlideshowToolMode.PEN || toolMode == SlideshowToolMode.HIGHLIGHTER) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                listOf(Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF38BDF8), Color(0xFF22C55E), Color(0xFF1E293B)).forEach { c ->
                  Box(
                    modifier = Modifier
                      .padding(horizontal = 5.dp)
                      .size(22.dp)
                      .clip(CircleShape)
                      .background(c)
                      .border(if (inkColor == c) 2.5.dp else 1.dp, if (inkColor == c) SlideOrange else MaterialTheme.colorScheme.outline, CircleShape)
                      .clickable { inkColor = c },
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                IconButton(
                  onClick = {
                    val list = slideInkMap[currentIndex].orEmpty()
                    if (list.isNotEmpty()) slideInkMap[currentIndex] = list.dropLast(1)
                  },
                  modifier = Modifier.size(30.dp),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Hoàn tác nét", tint = hudContentColor, modifier = Modifier.size(18.dp))
                }
                IconButton(
                  onClick = { slideInkMap[currentIndex] = emptyList() },
                  modifier = Modifier.size(30.dp),
                ) {
                  Icon(Icons.Rounded.DeleteSweep, contentDescription = "Xóa mực", tint = PdfRed, modifier = Modifier.size(18.dp))
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              // Prev / Next
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = { handleGoBack() },
                  enabled = currentIndex > 0,
                  modifier = Modifier.size(38.dp).testTag("slideshow_prev_btn"),
                ) {
                  Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Slide trước",
                    tint = if (currentIndex > 0) hudContentColor else hudMutedColor.copy(alpha = 0.35f),
                  )
                }
                IconButton(
                  onClick = { handleAdvance() },
                  modifier = Modifier.size(38.dp).testTag("slideshow_next_btn"),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Tiếp theo", tint = hudContentColor)
                }
              }

              // Center PC Presentation Tools: Laser, Pen, Highlighter, Blackout (B), Whiteout (W), Zoom, Replay, Auto-Play
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                SlideshowMiniTool(
                  selected = toolMode == SlideshowToolMode.LASER_POINTER,
                  onClick = {
                    toolMode = if (toolMode == SlideshowToolMode.LASER_POINTER) SlideshowToolMode.NAVIGATE else SlideshowToolMode.LASER_POINTER
                  },
                  testTag = "slideshow_laser_btn",
                ) {
                  Icon(Icons.Rounded.RadioButtonChecked, contentDescription = "Tia Laser", tint = if (toolMode == SlideshowToolMode.LASER_POINTER) Color(0xFFFF1744) else hudContentColor, modifier = Modifier.size(18.dp))
                }
                SlideshowMiniTool(
                  selected = toolMode == SlideshowToolMode.PEN,
                  onClick = {
                    toolMode = if (toolMode == SlideshowToolMode.PEN) SlideshowToolMode.NAVIGATE else SlideshowToolMode.PEN
                  },
                  testTag = "slideshow_pen_btn",
                ) {
                  Icon(Icons.Rounded.Brush, contentDescription = "Bút ghi chú", tint = hudContentColor, modifier = Modifier.size(18.dp))
                }
                SlideshowMiniTool(
                  selected = toolMode == SlideshowToolMode.HIGHLIGHTER,
                  onClick = {
                    toolMode = if (toolMode == SlideshowToolMode.HIGHLIGHTER) SlideshowToolMode.NAVIGATE else SlideshowToolMode.HIGHLIGHTER
                  },
                ) {
                  Icon(Icons.Rounded.Highlight, contentDescription = "Bút nhớ", tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                }
                SlideshowMiniTool(
                  selected = curtainMode == SlideshowScreenCurtain.BLACKOUT,
                  onClick = { curtainMode = SlideshowScreenCurtain.BLACKOUT },
                  testTag = "slideshow_blackout_btn",
                ) {
                  Text("B", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = hudContentColor)
                }
                SlideshowMiniTool(
                  selected = curtainMode == SlideshowScreenCurtain.WHITEOUT,
                  onClick = { curtainMode = SlideshowScreenCurtain.WHITEOUT },
                  testTag = "slideshow_whiteout_btn",
                ) {
                  Text("W", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = hudContentColor)
                }
                SlideshowMiniTool(
                  selected = zoomLevel > 1.05f,
                  onClick = { zoomLevel = if (zoomLevel < 1.5f) 1.6f else 1.0f },
                ) {
                  Icon(Icons.Rounded.ZoomIn, contentDescription = "Phóng to", tint = hudContentColor, modifier = Modifier.size(18.dp))
                }
                SlideshowMiniTool(
                  selected = false,
                  onClick = {
                    revealedStepCount = if (currentSlide.animationTrigger == SlideAnimationTrigger.ON_CLICK) 1 else 0
                    replayCounter++
                  },
                ) {
                  Icon(Icons.Rounded.Replay, contentDescription = "Chạy lại hiệu ứng", tint = hudContentColor, modifier = Modifier.size(18.dp))
                }
                SlideshowMiniTool(
                  selected = isAutoPlaying,
                  onClick = { isAutoPlaying = !isAutoPlaying },
                  testTag = "slideshow_autoplay_btn",
                ) {
                  Icon(
                    imageVector = if (isAutoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isAutoPlaying) "Tạm dừng tự chạy" else "Tự động trình chiếu",
                    tint = if (isAutoPlaying) SlideOrange else hudContentColor,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      } else {
        // Minimal floating button to restore HUD when hidden
        Surface(
          shape = CircleShape,
          color = hudSurfaceColor,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .padding(10.dp)
            .size(36.dp)
            .clickable { showHudControls = true },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Visibility, contentDescription = "Hiện thanh điều khiển", tint = hudContentColor, modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    // Blackout / Whiteout Screen Curtain (press B or W on PC PowerPoint)
    if (curtainMode != SlideshowScreenCurtain.NONE) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(if (curtainMode == SlideshowScreenCurtain.BLACKOUT) Color.Black else Color.White)
          .clickable { curtainMode = SlideshowScreenCurtain.NONE },
        contentAlignment = Alignment.BottomCenter,
      ) {
        Text(
          text = "Chạm vào màn hình để tiếp tục trình chiếu",
          style = MaterialTheme.typography.labelSmall,
          color = if (curtainMode == SlideshowScreenCurtain.BLACKOUT) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.35f),
          modifier = Modifier.padding(bottom = 24.dp),
        )
      }
    }

    // Slide Overview Grid Jumper Overlay (press G on PC PowerPoint)
    if (showOverviewGrid) {
      Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f),
        modifier = Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding(),
      ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Tất cả Slide (${playableSlides.size})",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onBackground,
            )
            IconButton(onClick = { showOverviewGrid = false }) {
              Icon(Icons.Rounded.Close, contentDescription = "Đóng lưới slide", tint = MaterialTheme.colorScheme.onBackground)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            itemsIndexed(playableSlides) { idx, slide ->
              val isCurrent = idx == currentIndex
              Column(
                modifier = Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .border(
                    width = if (isCurrent) 2.5.dp else 1.dp,
                    color = if (isCurrent) SlideOrange else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(10.dp),
                  )
                  .clickable {
                    showOverviewGrid = false
                    navigateToSlide(idx, forward = idx >= currentIndex)
                  }
                  .padding(6.dp),
              ) {
                PowerPointSlideCanvas(
                  slide = slide,
                  theme = deck.theme,
                  slideNumber = idx + 1,
                  totalSlides = playableSlides.size,
                  showSlideNumbers = false,
                  showFooter = false,
                  footerText = "",
                  aspectRatioWide = deck.aspectRatioWide,
                  editable = false,
                  compactThumbnail = true,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "${idx + 1}. ${slide.title.ifBlank { "Slide ${idx + 1}" }}",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (isCurrent) SlideOrange else MaterialTheme.colorScheme.onBackground,
                  maxLines = 1,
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
private fun TransitionedSlideStage(
  deck: PresentationModel,
  previousSlide: SlideData?,
  currentSlide: SlideData,
  currentSlideNumber: Int,
  totalSlides: Int,
  progress: Float,
  forward: Boolean,
  revealedStepCount: Int,
  replayCounter: Int,
) {
  val trType = currentSlide.transition ?: deck.transition
  val dir = currentSlide.transitionDirection
  val p = progress.coerceIn(0f, 1f)
  val showPrevious = previousSlide != null && previousSlide.id != currentSlide.id && p < 1f

  // Direction sign vector
  val dirX = when (dir) {
    SlideTransitionDirection.FROM_RIGHT -> if (forward) 1f else -1f
    SlideTransitionDirection.FROM_LEFT -> if (forward) -1f else 1f
    else -> 0f
  }
  val dirY = when (dir) {
    SlideTransitionDirection.FROM_BOTTOM -> if (forward) 1f else -1f
    SlideTransitionDirection.FROM_TOP -> if (forward) -1f else 1f
    else -> 0f
  }

  Box(
    modifier = Modifier.fillMaxWidth(),
    contentAlignment = Alignment.Center,
  ) {
    // 1. Outgoing Slide Layer
    if (showPrevious && previousSlide != null) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .graphicsLayer {
            when (trType) {
              SlideTransitionType.NONE -> alpha = 0f
              SlideTransitionType.FADE -> alpha = 1f - p
              SlideTransitionType.SLIDE -> {
                translationX = -dirX * size.width * p
                translationY = -dirY * size.height * p
              }
              SlideTransitionType.REVEAL -> {
                translationX = -dirX * size.width * p
                translationY = -dirY * size.height * p
                alpha = (1f - p * 0.4f).coerceIn(0f, 1f)
              }
              SlideTransitionType.COVER, SlideTransitionType.WIPE, SlideTransitionType.SPLIT -> {
                alpha = 1f
              }
              SlideTransitionType.ZOOM -> {
                val s = 1f + 0.14f * p
                scaleX = s
                scaleY = s
                alpha = 1f - p
              }
              SlideTransitionType.FLIP_3D -> {
                cameraDistance = 16f * density
                rotationY = if (forward) -180f * p else 180f * p
                alpha = if (p < 0.5f) 1f else 0f
              }
              SlideTransitionType.CUBE_3D -> {
                cameraDistance = 18f * density
                translationX = -dirX * size.width * 0.5f * p
                rotationY = -dirX * 90f * p
                alpha = (1f - p * 0.9f).coerceIn(0f, 1f)
              }
              SlideTransitionType.MORPH -> {
                scaleX = 1f - 0.08f * p
                scaleY = 1f - 0.08f * p
                alpha = 1f - p
              }
            }
          },
      ) {
        PowerPointSlideCanvas(
          slide = previousSlide,
          theme = deck.theme,
          slideNumber = currentSlideNumber,
          totalSlides = totalSlides,
          showSlideNumbers = deck.showSlideNumbers,
          showFooter = deck.showFooter,
          footerText = deck.footerText,
          aspectRatioWide = deck.aspectRatioWide,
          editable = false,
          revealedStepCount = Int.MAX_VALUE,
        )
      }
    }

    // 2. Incoming Current Slide Layer
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .then(
          when {
            trType == SlideTransitionType.WIPE && p < 1f -> Modifier.drawWithContent {
              when (dir) {
                SlideTransitionDirection.FROM_LEFT -> clipRect(right = size.width * p) { this@drawWithContent.drawContent() }
                SlideTransitionDirection.FROM_RIGHT -> clipRect(left = size.width * (1f - p)) { this@drawWithContent.drawContent() }
                SlideTransitionDirection.FROM_TOP -> clipRect(bottom = size.height * p) { this@drawWithContent.drawContent() }
                SlideTransitionDirection.FROM_BOTTOM -> clipRect(top = size.height * (1f - p)) { this@drawWithContent.drawContent() }
              }
            }
            trType == SlideTransitionType.SPLIT && p < 1f -> Modifier.drawWithContent {
              val half = size.width * 0.5f * p
              val center = size.width * 0.5f
              clipRect(left = center - half, right = center + half) {
                this@drawWithContent.drawContent()
              }
            }
            else -> Modifier
          }
        )
        .graphicsLayer {
          when (trType) {
            SlideTransitionType.NONE, SlideTransitionType.WIPE, SlideTransitionType.SPLIT -> {
              alpha = 1f
            }
            SlideTransitionType.FADE -> {
              alpha = p
            }
            SlideTransitionType.SLIDE, SlideTransitionType.COVER -> {
              translationX = dirX * size.width * (1f - p)
              translationY = dirY * size.height * (1f - p)
            }
            SlideTransitionType.REVEAL -> {
              val s = 0.94f + 0.06f * p
              scaleX = s
              scaleY = s
              alpha = (0.5f + 0.5f * p).coerceIn(0f, 1f)
            }
            SlideTransitionType.ZOOM -> {
              val s = 0.78f + 0.22f * p
              scaleX = s
              scaleY = s
              alpha = p
            }
            SlideTransitionType.FLIP_3D -> {
              cameraDistance = 16f * density
              rotationY = if (forward) 180f * (1f - p) else -180f * (1f - p)
              alpha = if (p >= 0.5f) 1f else 0f
            }
            SlideTransitionType.CUBE_3D -> {
              cameraDistance = 18f * density
              translationX = dirX * size.width * 0.5f * (1f - p)
              rotationY = dirX * 90f * (1f - p)
              alpha = (0.15f + 0.85f * p).coerceIn(0f, 1f)
            }
            SlideTransitionType.MORPH -> {
              val s = 0.92f + 0.08f * p
              scaleX = s
              scaleY = s
              translationY = (1f - p) * 24f
              alpha = p
            }
          }
        },
    ) {
      PowerPointSlideCanvas(
        slide = currentSlide,
        theme = deck.theme,
        slideNumber = currentSlideNumber,
        totalSlides = totalSlides,
        showSlideNumbers = deck.showSlideNumbers,
        showFooter = deck.showFooter,
        footerText = deck.footerText,
        aspectRatioWide = deck.aspectRatioWide,
        editable = false,
        revealedStepCount = revealedStepCount,
        animationReplayKey = replayCounter,
      )
    }
  }
}

@Composable
private fun PresenterViewLayout(
  deck: PresentationModel,
  playableSlides: List<SlideData>,
  currentIndex: Int,
  previousIndex: Int,
  transitionProgress: Float,
  transitionForward: Boolean,
  revealedStepCount: Int,
  replayCounter: Int,
  elapsedSeconds: Int,
  timerRunning: Boolean,
  onToggleTimer: () -> Unit,
  onResetTimer: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onExitPresenterView: () -> Unit,
  onExitSlideshow: () -> Unit,
) {
  val currentSlide = playableSlides[currentIndex]
  val nextSlide = playableSlides.getOrNull(currentIndex + 1)
  val formattedTime = remember(elapsedSeconds) {
    val m = elapsedSeconds / 60
    val s = elapsedSeconds % 60
    "%02d:%02d".format(m, s)
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(10.dp),
  ) {
    // Top Presenter Timer Bar
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Chế độ Diễn giả (Presenter View)",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, SlideOrange.copy(alpha = 0.6f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = formattedTime,
              style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
              color = SlideOrange,
            )
            Text(
              text = if (timerRunning) "Tạm dừng" else "Chạy",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.clickable(onClick = onToggleTimer),
            )
            Text(
              text = "Đặt lại",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.clickable(onClick = onResetTimer),
            )
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
          onClick = onExitPresenterView,
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text("Toàn màn hình", fontSize = 12.sp)
        }
        Button(
          onClick = onExitSlideshow,
          colors = ButtonDefaults.buttonColors(containerColor = PdfRed, contentColor = Color.White),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text("Kết thúc", fontSize = 12.sp)
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Split Workspace: Current Slide (Left 60%) + Next Slide & Speaker Notes (Right 40%)
    Row(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(
        modifier = Modifier.weight(1.4f).fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .clickable(onClick = onNext),
          contentAlignment = Alignment.Center,
        ) {
          TransitionedSlideStage(
            deck = deck,
            previousSlide = playableSlides.getOrNull(previousIndex),
            currentSlide = currentSlide,
            currentSlideNumber = currentIndex + 1,
            totalSlides = playableSlides.size,
            progress = transitionProgress,
            forward = transitionForward,
            revealedStepCount = revealedStepCount,
            replayCounter = replayCounter,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Button(
            onClick = onPrev,
            enabled = currentIndex > 0,
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Trước")
          }
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text = "Slide ${currentIndex + 1} / ${playableSlides.size}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Button(
            onClick = onNext,
            colors = ButtonDefaults.buttonColors(containerColor = SlideOrange, contentColor = Color.White),
          ) {
            Text("Tiếp theo")
            Spacer(modifier = Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Next Slide Preview
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text(
              text = "Slide tiếp theo",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (nextSlide != null) {
              PowerPointSlideCanvas(
                slide = nextSlide,
                theme = deck.theme,
                slideNumber = currentIndex + 2,
                totalSlides = playableSlides.size,
                showSlideNumbers = false,
                showFooter = false,
                footerText = "",
                aspectRatioWide = deck.aspectRatioWide,
                editable = false,
                compactThumbnail = true,
              )
            } else {
              Text(
                text = "Kết thúc bài trình chiếu",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 18.dp),
              )
            }
          }
        }

        // Speaker Notes Panel
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(10.dp)
              .verticalScroll(rememberScrollState()),
          ) {
            Text(
              text = "Ghi chú diễn giả (Speaker Notes)",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = SlideOrange,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = currentSlide.noteText.ifBlank { "Chưa có ghi chú cho slide này." },
              style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SlideshowMiniTool(
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String = "",
  content: @Composable () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = if (selected) SlideOrange.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    border = BorderStroke(1.dp, if (selected) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .size(34.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
  ) {
    Box(contentAlignment = Alignment.Center) {
      content()
    }
  }
}

private fun Context.findActivity(): Activity? {
  var ctx = this
  while (ctx is ContextWrapper) {
    if (ctx is Activity) return ctx
    ctx = ctx.baseContext
  }
  return null
}
