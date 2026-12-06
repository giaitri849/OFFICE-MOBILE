package com.example.ui.editors

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.annotation.Keep
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.util.PdfDocumentReflowAnalysis
import com.example.data.util.PdfHighDpiSession
import com.example.data.util.PdfReadingTheme
import com.example.data.util.PdfReflowAnalyzer
import com.example.data.util.rememberMultiLanguageTtsManager
import com.example.ui.components.MultiLanguageTtsBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@Keep
enum class PdfReaderMode(val labelVi: String) {
  NORMAL("Đọc bình thường"),
  FIT_SCREEN("Khớp màn hình"),
}

@Keep
object PdfZoomMath {
  val ZOOM_PRESET_PERCENTS = listOf(100, 125, 150, 175, 200, 250, 300, 350, 400)

  fun clampZoomScale(scale: Float): Float = scale.coerceIn(1.0f, 4.0f)

  fun computeRenderedWidth(viewportWidth: Float, zoomPercent: Int): Float {
    val clampedPct = zoomPercent.coerceIn(100, 400)
    return viewportWidth * (clampedPct / 100f)
  }

  fun computeRenderedWidthFromScale(viewportWidth: Float, zoomScale: Float): Float {
    return viewportWidth * clampZoomScale(zoomScale)
  }

  /**
   * For a page of width [renderedWidth] centered inside a viewport of width [viewportWidth],
   * returns the maximum horizontal offset in either direction so the user can pan from the exact
   * left edge (+maxPan) to the exact right edge (-maxPan) without drifting into empty space.
   */
  fun computeMaxHorizontalPan(viewportWidth: Float, renderedWidth: Float): Float {
    return ((renderedWidth - viewportWidth) / 2f).coerceAtLeast(0f)
  }

  fun clampHorizontalPan(panOffsetX: Float, viewportWidth: Float, renderedWidth: Float): Float {
    val maxPan = computeMaxHorizontalPan(viewportWidth, renderedWidth)
    return panOffsetX.coerceIn(-maxPan, maxPan)
  }

  fun stepZoomPercent(currentPercent: Int, zoomIn: Boolean): Int {
    return if (zoomIn) {
      ZOOM_PRESET_PERCENTS.firstOrNull { it > currentPercent + 2 } ?: 400
    } else {
      ZOOM_PRESET_PERCENTS.lastOrNull { it < currentPercent - 2 } ?: 100
    }
  }
}

private const val PDF_PREFS_NAME = "edu_office_pdf_reader_prefs"

@Keep
private class PdfReflowJsBridge(
  private val onZoomChangedCb: (percent: Int) -> Unit,
  private val onZoomGestureStateCb: (active: Boolean) -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onZoomChanged(percent: Int) {
    mainHandler.post { onZoomChangedCb(percent) }
  }

  @JavascriptInterface
  fun onZoomGestureState(active: Boolean) {
    mainHandler.post { onZoomGestureStateCb(active) }
  }
}

/**
 * Custom WebView that strictly respects the 30dp-32dp left/right Android System Back Gesture zones.
 * Never calls setSystemGestureExclusionRects and never intercepts touches starting within 30dp of edges.
 */
@Keep
private class EdgeGuardedPdfWebView(context: Context) : WebView(context) {
  private val edgeGuardPx: Float = 30f * context.resources.displayMetrics.density
  private var downInEdgeZone: Boolean = false

  override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
    if (ev != null) {
      if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
        downInEdgeZone = ev.x <= edgeGuardPx || ev.x >= (width - edgeGuardPx)
        if (downInEdgeZone) {
          parent?.requestDisallowInterceptTouchEvent(false)
          return false
        }
      } else if (downInEdgeZone) {
        return false
      }
    }
    return super.onInterceptTouchEvent(ev)
  }

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent?): Boolean {
    if (event != null) {
      if (event.actionMasked == MotionEvent.ACTION_DOWN) {
        downInEdgeZone = event.x <= edgeGuardPx || event.x >= (width - edgeGuardPx)
        if (downInEdgeZone) {
          parent?.requestDisallowInterceptTouchEvent(false)
          return false
        }
      } else if (downInEdgeZone) {
        return false
      }
    }
    return super.onTouchEvent(event)
  }
}

@Composable
fun PdfPcViewerStage(
  docId: String,
  file: File,
  pageSizes: List<Pair<Int, Int>>,
  readerMode: PdfReaderMode = PdfReaderMode.NORMAL,
  onReaderModeChange: (PdfReaderMode) -> Unit = {},
  showTtsBar: Boolean = false,
  onShowTtsBarChange: (Boolean) -> Unit = {},
  ttsToggleSignal: Int = 0,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()
  val prefs = remember(context) {
    context.getSharedPreferences(PDF_PREFS_NAME, Context.MODE_PRIVATE)
  }

  val totalPages = pageSizes.size.coerceAtLeast(1)
  val savedLastPage = remember(docId) {
    prefs.getInt("last_page_$docId", 0).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
  }

  val readingTheme = PdfReadingTheme.LIGHT
  var zoomScale by remember(docId) { mutableFloatStateOf(1.0f) }
  var panOffsetX by remember(docId) { mutableFloatStateOf(0f) }
  var settledZoomScale by remember(docId) { mutableFloatStateOf(1.0f) }
  var reflowFontScale by remember(docId) { mutableIntStateOf(110) }
  var isZooming by remember(docId) { mutableStateOf(false) }

  var currentPageIndex by remember(docId) { mutableIntStateOf(savedLastPage) }
  var ocrFallbackBanner by remember { mutableStateOf<String?>(null) }

  var reflowAnalysis by remember(file.absolutePath) {
    mutableStateOf<PdfDocumentReflowAnalysis?>(null)
  }
  var isAnalyzingReflow by remember(file.absolutePath) { mutableStateOf(false) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  // Multi-Language TTS (Auto / Vietnamese / English / Khmer) shared across Normal & Fit-to-Screen modes
  val ttsManager = rememberMultiLanguageTtsManager()
  val extractedPageTextCache = remember(file.absolutePath) {
    mutableStateMapOf<Int, String>()
  }
  var ttsReadingPageIndex by remember(docId) { mutableIntStateOf(savedLastPage) }

  val listState = rememberLazyListState(initialFirstVisibleItemIndex = savedLastPage)

  suspend fun getOrExtractPageText(pageIdx: Int): String {
    extractedPageTextCache[pageIdx]?.let { return it }
    val fromReflow = reflowAnalysis?.pages?.getOrNull(pageIdx)?.plainText?.trim()
    if (!fromReflow.isNullOrEmpty()) {
      extractedPageTextCache[pageIdx] = fromReflow
      return fromReflow
    }
    val extracted = PdfReflowAnalyzer.extractPageTextForTts(file, pageIdx).trim()
    extractedPageTextCache[pageIdx] = extracted
    return extracted
  }

  fun syncScrollToPage(targetPageIdx: Int) {
    val safePage = targetPageIdx.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    currentPageIndex = safePage
    prefs.edit().putInt("last_page_$docId", safePage).apply()
    if (readerMode == PdfReaderMode.NORMAL) {
      scope.launch {
        runCatching { listState.scrollToItem(safePage) }
      }
    } else {
      webViewRef?.evaluateJavascript("jumpToPage(${safePage + 1});", null)
    }
  }

  fun startReadingFromPage(startPageIdx: Int) {
    scope.launch {
      var candidatePage = startPageIdx.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
      var foundText = ""
      while (candidatePage < totalPages) {
        val text = getOrExtractPageText(candidatePage)
        if (text.isNotBlank()) {
          foundText = text
          break
        } else {
          Toast.makeText(
            context,
            "Trang ${candidatePage + 1} là ảnh quét không có lớp văn bản để đọc",
            Toast.LENGTH_SHORT,
          ).show()
          candidatePage += 1
        }
      }

      if (foundText.isBlank()) {
        ttsManager.stop()
        return@launch
      }

      ttsReadingPageIndex = candidatePage
      if (candidatePage != currentPageIndex) {
        syncScrollToPage(candidatePage)
      }

      ttsManager.playText(
        rawText = foundText,
        startImmediately = true,
        onFinishedAllChunks = {
          if (candidatePage + 1 < totalPages) {
            startReadingFromPage(candidatePage + 1)
          }
        },
      )
    }
  }

  // Respond to Speaker button click on the PDF TopAppBar
  var handledTtsSignal by remember { mutableIntStateOf(0) }
  LaunchedEffect(ttsToggleSignal) {
    if (ttsToggleSignal > handledTtsSignal) {
      handledTtsSignal = ttsToggleSignal
      onShowTtsBarChange(true)
      if (ttsManager.isSpeaking) {
        ttsManager.pause()
      } else if (ttsManager.isPaused) {
        ttsManager.resume()
      } else {
        startReadingFromPage(currentPageIndex)
      }
    }
  }

  val latestOnZoomChanged by rememberUpdatedState<(Int) -> Unit> { pct ->
    reflowFontScale = pct.coerceIn(80, 220)
  }
  val latestOnZoomGestureState by rememberUpdatedState<(Boolean) -> Unit> { active ->
    isZooming = active
  }

  // Track visible page in Normal Mode and persist last read page
  val visiblePageFromList by remember {
    derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0)) }
  }

  LaunchedEffect(visiblePageFromList, readerMode) {
    if (readerMode == PdfReaderMode.NORMAL) {
      currentPageIndex = visiblePageFromList
      prefs.edit().putInt("last_page_$docId", currentPageIndex).apply()
    }
  }

  // Clear active zoom HUD if mode switches
  LaunchedEffect(readerMode) {
    isZooming = false
    if (readerMode == PdfReaderMode.NORMAL) {
      ocrFallbackBanner = null
    }
  }

  // Debounce ~150ms after pinch-to-zoom settles to re-render visible pages at crisp high DPI
  LaunchedEffect(zoomScale) {
    if (zoomScale <= 1.01f) {
      panOffsetX = 0f
    }
    delay(150)
    settledZoomScale = ((zoomScale * 4f).roundToInt() / 4f).coerceIn(1.0f, 4.0f)
  }

  // Analyze PDF in background for Fit-to-Screen mode & cache extracted page texts
  LaunchedEffect(file.absolutePath) {
    isAnalyzingReflow = true
    val analysis = PdfReflowAnalyzer.analyzeDocument(file, maxPages = totalPages)
    reflowAnalysis = analysis
    analysis.pages.forEach { pageRes ->
      if (pageRes.plainText.isNotBlank()) {
        extractedPageTextCache[pageRes.pageIndex] = pageRes.plainText.trim()
      }
    }
    isAnalyzingReflow = false
  }

  // If user selected Fit-to-Screen on a scanned/OCR PDF, gracefully fall back to Normal Mode
  LaunchedEffect(readerMode, reflowAnalysis) {
    val analysis = reflowAnalysis
    if (readerMode == PdfReaderMode.FIT_SCREEN && analysis != null && analysis.isScannedOrOcrDocument) {
      val msg = "Tệp PDF dạng ảnh quét/OCR — đang hiển thị ở chế độ Bình thường để giữ nguyên nội dung"
      ocrFallbackBanner = msg
      Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
      onReaderModeChange(PdfReaderMode.NORMAL)
    }
  }

  val highDpiSession = remember(file.absolutePath) { PdfHighDpiSession(file) }
  DisposableEffect(file.absolutePath) {
    onDispose {
      ttsManager.shutdown()
      highDpiSession.close()
    }
  }

  val stageBgColor = Color(0xFFE2E8F0)

  Column(modifier = modifier.fillMaxSize()) {
    // Shared Multi-Language TTS Control Bar (works in both Normal Mode & Fit-to-Screen Mode)
    AnimatedVisibility(visible = showTtsBar || ttsManager.isSpeaking || ttsManager.isPaused) {
      MultiLanguageTtsBar(
        ttsManager = ttsManager,
        statusLabel = "Trang ${(if (ttsManager.isSpeaking || ttsManager.isPaused) ttsReadingPageIndex else currentPageIndex) + 1}/$totalPages",
        onPlayPauseClick = {
          if (ttsManager.isSpeaking) {
            ttsManager.pause()
          } else if (ttsManager.isPaused) {
            ttsManager.resume()
          } else {
            startReadingFromPage(currentPageIndex)
          }
        },
        onPreviousClick = {
          ttsManager.previousChunk(
            onBoundaryReached = {
              val prevPage = (ttsReadingPageIndex - 1).coerceAtLeast(0)
              if (prevPage < ttsReadingPageIndex) {
                startReadingFromPage(prevPage)
                true
              } else {
                false
              }
            }
          )
        },
        onNextClick = {
          ttsManager.nextChunk(
            onBoundaryReached = {
              val nextPage = ttsReadingPageIndex + 1
              if (nextPage < totalPages) {
                startReadingFromPage(nextPage)
                true
              } else {
                false
              }
            }
          )
        },
        onStopAndClose = {
          ttsManager.stop()
          onShowTtsBarChange(false)
        },
      )
    }

    // Auto-detected Scanned/OCR Banner (only appears if scanned PDF cannot reflow)
    AnimatedVisibility(visible = ocrFallbackBanner != null) {
      ocrFallbackBanner?.let { bannerText ->
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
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
              text = bannerText,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = { ocrFallbackBanner = null },
              modifier = Modifier.size(28.dp),
            ) {
              Icon(
                Icons.Rounded.Close,
                contentDescription = "Đóng thông báo",
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      }
    }

    // Main PDF Content Stage with translucent pinch-zoom HUD
    BoxWithConstraints(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .background(stageBgColor),
      contentAlignment = Alignment.TopCenter,
    ) {
      val viewportWidthDp = maxWidth
      val viewportWidthPx = with(density) { viewportWidthDp.toPx().coerceAtLeast(360f) }
      // 30dp edge guard for Android system Back swipe gesture
      val edgeGuardPx = with(density) { 30.dp.toPx() }

      if (readerMode == PdfReaderMode.NORMAL) {
        // MODE 1: NORMAL MODE (Full-bleed 100%..400% Zoom, 2D Left/Right + Vertical Panning, 150ms High-DPI Re-render)
        val renderedWidthPx = PdfZoomMath.computeRenderedWidthFromScale(viewportWidthPx, zoomScale)
        val renderedWidthDp = viewportWidthDp * PdfZoomMath.clampZoomScale(zoomScale)
        val maxPanX = PdfZoomMath.computeMaxHorizontalPan(viewportWidthPx, renderedWidthPx)
        val clampedPanX = PdfZoomMath.clampHorizontalPan(panOffsetX, viewportWidthPx, renderedWidthPx)

        val targetBitmapWidthPx = (viewportWidthPx * settledZoomScale * 1.2f)
          .roundToInt()
          .coerceIn(900, 4096)

        val pageBitmaps = remember(file.absolutePath) {
          mutableStateMapOf<Int, Pair<Int, Bitmap>>()
        }

        // Prefetch currentPage, currentPage - 1, and currentPage + 1 on Dispatchers.IO for 60fps scrolling
        LaunchedEffect(currentPageIndex, targetBitmapWidthPx, readingTheme) {
          val prefetchIndices = listOf(currentPageIndex, currentPageIndex - 1, currentPageIndex + 1)
            .filter { it in 0 until totalPages }
          for (idx in prefetchIndices) {
            val rendered = highDpiSession.getOrRenderPage(idx, targetBitmapWidthPx, readingTheme)
            if (rendered != null) {
              pageBitmaps[idx] = targetBitmapWidthPx to rendered
            }
          }
        }

        Box(
          modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            // Double-tap toggles 100% <-> 175% quickly while respecting the 30dp system Back edge guard
            .pointerInput(viewportWidthPx, edgeGuardPx) {
              detectTapGestures(
                onDoubleTap = { offset ->
                  if (offset.x > edgeGuardPx && offset.x < viewportWidthPx - edgeGuardPx) {
                    if (zoomScale > 1.08f) {
                      zoomScale = 1.0f
                      panOffsetX = 0f
                    } else {
                      zoomScale = 1.75f
                    }
                  }
                },
              )
            }
            .pointerInput(viewportWidthPx, edgeGuardPx) {
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                // MANDATORY 30dp EDGE GUARD: Never intercept touches starting within 30dp of left/right screen edges
                if (startX <= edgeGuardPx || startX >= viewportWidthPx - edgeGuardPx) {
                  return@awaitEachGesture
                }
                var pinchActive = false
                try {
                  do {
                    val event = awaitPointerEvent()
                    val pointerCount = event.changes.count { it.pressed }
                    if (pointerCount >= 2) {
                      val zoomChange = event.calculateZoom()
                      val panChange = event.calculatePan()
                      val centroidSize = event.calculateCentroidSize(useCurrent = false)
                      if (abs(zoomChange - 1f) > 0.005f || centroidSize > 12f || abs(panChange.x) > 1f) {
                        if (!pinchActive) {
                          pinchActive = true
                          isZooming = true
                        }
                        zoomScale = PdfZoomMath.clampZoomScale(zoomScale * zoomChange)
                        val newRenderedW = PdfZoomMath.computeRenderedWidthFromScale(viewportWidthPx, zoomScale)
                        panOffsetX = PdfZoomMath.clampHorizontalPan(
                          panOffsetX = panOffsetX + panChange.x,
                          viewportWidth = viewportWidthPx,
                          renderedWidth = newRenderedW,
                        )
                        event.changes.forEach { change ->
                          if (change.positionChanged()) change.consume()
                        }
                      }
                    } else {
                      if (pinchActive) {
                        pinchActive = false
                        isZooming = false
                      }
                      if (pointerCount == 1 && zoomScale > 1.01f) {
                        val panChange = event.calculatePan()
                        if (abs(panChange.x) > 0.5f) {
                          val currentRenderedW = PdfZoomMath.computeRenderedWidthFromScale(viewportWidthPx, zoomScale)
                          val prevPan = panOffsetX
                          val updatedPan = PdfZoomMath.clampHorizontalPan(
                            panOffsetX = prevPan + panChange.x,
                            viewportWidth = viewportWidthPx,
                            renderedWidth = currentRenderedW,
                          )
                          panOffsetX = updatedPan
                          // Consume pointer event only when movement is predominantly horizontal so vertical
                          // and diagonal drags let LazyColumn scroll vertically at the exact same time!
                          if (abs(panChange.x) > abs(panChange.y) * 1.15f && abs(updatedPan - prevPan) > 0.25f) {
                            event.changes.forEach { change ->
                              if (change.positionChanged()) change.consume()
                            }
                          }
                        }
                      }
                    }
                  } while (event.changes.any { it.pressed })
                } finally {
                  if (pinchActive) {
                    isZooming = false
                  }
                }
              }
            },
          contentAlignment = Alignment.TopCenter,
        ) {
          val horizontalPad = if (zoomScale > 1.02f) 0.dp else 6.dp
          LazyColumn(
            state = listState,
            modifier = Modifier
              .fillMaxSize()
              .clipToBounds(),
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            itemsIndexed(pageSizes, key = { idx, _ -> idx }) { index, (origW, origH) ->
              val aspect = origW.toFloat() / origH.toFloat().coerceAtLeast(1f)
              val cached = pageBitmaps[index]

              LaunchedEffect(index, targetBitmapWidthPx, readingTheme) {
                val rendered = highDpiSession.getOrRenderPage(index, targetBitmapWidthPx, readingTheme)
                if (rendered != null) {
                  pageBitmaps[index] = targetBitmapWidthPx to rendered
                }
              }

              // requiredWidth forces the page card to truly expand to viewportWidth * (zoomPercent / 100f)
              // overflowing LazyColumn's maxWidth when zoom > 100%, while offset shifts it by clampedPanX.
              Surface(
                shape = RoundedCornerShape(if (zoomScale > 1.05f) 4.dp else 10.dp),
                shadowElevation = 2.dp,
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                  .requiredWidth(renderedWidthDp)
                  .offset { IntOffset(clampedPanX.roundToInt(), 0) },
              ) {
                if (cached != null && !cached.second.isRecycled) {
                  Image(
                    bitmap = cached.second.asImageBitmap(),
                    contentDescription = "Trang PDF ${index + 1}",
                    contentScale = ContentScale.FillWidth,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                      .fillMaxWidth()
                      .aspectRatio(aspect),
                  )
                } else {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .aspectRatio(aspect),
                    contentAlignment = Alignment.Center,
                  ) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                  }
                }
              }
            }
          }
        }
      } else {
        // MODE 2: FIT-TO-SCREEN / SMART REFLOW MODE (pdfbox-android + EdgeGuardedPdfWebView)
        val analysis = reflowAnalysis
        if (isAnalyzingReflow || analysis == null) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              CircularProgressIndicator()
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = "Đang phân tích bố cục Khớp màn hình...",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        } else if (!analysis.isScannedOrOcrDocument) {
          val initialReflowScale = remember(file.absolutePath) { reflowFontScale }
          val reflowHtml = remember(analysis, initialReflowScale, readingTheme) {
            PdfReflowAnalyzer.renderReflowHtml(
              analysis = analysis,
              fontScalePercent = initialReflowScale,
              theme = readingTheme,
              highlightQuery = "",
            )
          }

          AndroidView(
            factory = { ctx ->
              EdgeGuardedPdfWebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.builtInZoomControls = false
                settings.displayZoomControls = false
                addJavascriptInterface(
                  PdfReflowJsBridge(
                    onZoomChangedCb = { pct -> latestOnZoomChanged(pct) },
                    onZoomGestureStateCb = { active -> latestOnZoomGestureState(active) },
                  ),
                  "PdfBridge",
                )
                webViewClient = object : WebViewClient() {
                  override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (currentPageIndex > 0) {
                      view?.evaluateJavascript("jumpToPage(${currentPageIndex + 1});", null)
                    }
                  }
                }
                webViewRef = this
              }
            },
            update = { webView ->
              webViewRef = webView
              val currentTag = "${analysis.pageCount}_${readingTheme.name}"
              if (webView.tag != currentTag) {
                webView.tag = currentTag
                webView.loadDataWithBaseURL(
                  "https://eduoffice.local/",
                  reflowHtml,
                  "text/html",
                  "UTF-8",
                  null,
                )
              }
            },
            modifier = Modifier
              .fillMaxSize()
              .testTag("pdf_reflow_webview"),
          )
        }
      }

      // Translucent Pinch-to-Zoom Percentage HUD (appears while zooming, vanishes on release)
      val displayZoomPercent = if (readerMode == PdfReaderMode.NORMAL) {
        (zoomScale * 100).roundToInt().coerceIn(100, 400)
      } else {
        reflowFontScale
      }
      androidx.compose.animation.AnimatedVisibility(
        visible = isZooming,
        enter = fadeIn(animationSpec = tween(100)),
        exit = fadeOut(animationSpec = tween(160)),
        modifier = Modifier.align(Alignment.Center),
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.Black.copy(alpha = 0.42f),
          modifier = Modifier.testTag("pdf_zoom_hud"),
        ) {
          Text(
            text = "${displayZoomPercent}%",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
          )
        }
      }
    }

    // Bottom PDF Control Bar: Page Indicator + Page Slider + Interactive Zoom % Controls (- / 100%..400% / +)
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 2.dp,
      border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding(),
    ) {
      val currentZoomPct = (zoomScale * 100).roundToInt().coerceIn(100, 400)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Trang ${currentPageIndex + 1}/$totalPages",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.primary,
        )

        if (totalPages > 1) {
          Slider(
            value = currentPageIndex.toFloat(),
            onValueChange = { raw ->
              val target = raw.roundToInt().coerceIn(0, totalPages - 1)
              if (target != currentPageIndex) {
                syncScrollToPage(target)
              }
            },
            valueRange = 0f..(totalPages - 1).coerceAtLeast(1).toFloat(),
            modifier = Modifier
              .weight(1f)
              .height(28.dp)
              .testTag("pdf_page_slider"),
          )
        } else {
          Spacer(modifier = Modifier.weight(1f))
        }

        // Interactive Zoom % Controls for Normal Mode (- / % tap-to-reset / +)
        if (readerMode == PdfReaderMode.NORMAL) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            IconButton(
              onClick = {
                val prevPct = PdfZoomMath.stepZoomPercent(currentZoomPct, zoomIn = false)
                zoomScale = prevPct / 100f
                if (prevPct <= 100) panOffsetX = 0f
              },
              enabled = currentZoomPct > 100,
              modifier = Modifier
                .size(30.dp)
                .testTag("pdf_zoom_out_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = "Thu nhỏ PDF",
                modifier = Modifier.size(16.dp),
              )
            }

            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (currentZoomPct > 100) {
                MaterialTheme.colorScheme.primaryContainer
              } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
              },
              modifier = Modifier
                .clickable {
                  zoomScale = 1.0f
                  panOffsetX = 0f
                }
                .testTag("pdf_zoom_reset_badge"),
            ) {
              Text(
                text = "${currentZoomPct}%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (currentZoomPct > 100) {
                  MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }

            IconButton(
              onClick = {
                val nextPct = PdfZoomMath.stepZoomPercent(currentZoomPct, zoomIn = true)
                zoomScale = nextPct / 100f
              },
              enabled = currentZoomPct < 400,
              modifier = Modifier
                .size(30.dp)
                .testTag("pdf_zoom_in_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Phóng to PDF",
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      }
    }
  }
}
