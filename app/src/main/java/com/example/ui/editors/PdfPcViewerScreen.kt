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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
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
 * Custom WebView that strictly respects the 32dp left/right Android System Back Gesture zones.
 * Never calls setSystemGestureExclusionRects and never intercepts touches starting within 32dp of edges.
 */
@Keep
private class EdgeGuardedPdfWebView(context: Context) : WebView(context) {
  private val edgeGuardPx: Float = 32f * context.resources.displayMetrics.density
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

  val latestOnZoomChanged by rememberUpdatedState<(Int) -> Unit> { pct ->
    reflowFontScale = pct.coerceIn(80, 220)
  }
  val latestOnZoomGestureState by rememberUpdatedState<(Boolean) -> Unit> { active ->
    isZooming = active
  }

  val listState = rememberLazyListState(initialFirstVisibleItemIndex = savedLastPage)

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
    settledZoomScale = ((zoomScale * 4f).roundToInt() / 4f).coerceIn(1.0f, 5.0f)
  }

  // Analyze PDF in background for Fit-to-Screen mode
  LaunchedEffect(file.absolutePath) {
    isAnalyzingReflow = true
    val analysis = PdfReflowAnalyzer.analyzeDocument(file, maxPages = totalPages)
    reflowAnalysis = analysis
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
      highDpiSession.close()
    }
  }

  val stageBgColor = Color(0xFFE2E8F0)

  Column(modifier = modifier.fillMaxSize()) {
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
      val viewportWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(360f) }
      val edgeGuardPx = with(density) { 32.dp.toPx() }
      val fittedWidth = minOf(maxWidth, 780.dp)

      if (readerMode == PdfReaderMode.NORMAL) {
        // MODE 1: NORMAL MODE (PdfRenderer with 32dp Edge Guard, 1.0x..5.0x Zoom, 150ms High-DPI Re-render & N-1/N+1 Prefetch)
        val baseRenderWidthPx = with(density) { (fittedWidth - 16.dp).toPx().coerceAtLeast(720f) }
        val targetBitmapWidthPx = (baseRenderWidthPx * settledZoomScale * 1.25f)
          .roundToInt()
          .coerceIn(900, 3200)

        val pageBitmaps = remember(file.absolutePath) {
          mutableStateMapOf<Int, Pair<Int, Bitmap>>()
        }

        // Prefetch currentPage - 1 and currentPage + 1 in background for 60fps scrolling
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

        val maxPanX = ((viewportWidthPx * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
        val clampedPanX = panOffsetX.coerceIn(-maxPanX, maxPanX)
        val pageCardWidth = (fittedWidth - 16.dp) * zoomScale

        Box(
          modifier = Modifier
            .fillMaxSize()
            // Strict 32dp left/right edge guard so Android's system Back swipe never conflicts
            .pointerInput(viewportWidthPx, edgeGuardPx) {
              detectTapGestures(
                onDoubleTap = { offset ->
                  if (offset.x > edgeGuardPx && offset.x < viewportWidthPx - edgeGuardPx) {
                    if (zoomScale > 1.15f) {
                      zoomScale = 1.0f
                      panOffsetX = 0f
                    } else {
                      zoomScale = 2.25f
                    }
                  }
                },
              )
            }
            .pointerInput(viewportWidthPx, edgeGuardPx) {
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                // MANDATORY 32dp EDGE GUARD: Never consume touches starting within 32dp of left/right edges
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
                      if (abs(zoomChange - 1f) > 0.008f || centroidSize > 16f) {
                        if (!pinchActive) {
                          pinchActive = true
                          isZooming = true
                        }
                        zoomScale = (zoomScale * zoomChange).coerceIn(1.0f, 5.0f)
                        val limit = ((viewportWidthPx * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
                        panOffsetX = (panOffsetX + panChange.x).coerceIn(-limit, limit)
                        event.changes.forEach { change ->
                          if (change.positionChanged()) change.consume()
                        }
                      }
                    } else {
                      if (pinchActive) {
                        pinchActive = false
                        isZooming = false
                      }
                      if (pointerCount == 1 && zoomScale > 1.03f) {
                        val panChange = event.calculatePan()
                        // Only consume horizontal pan when zoomed in so vertical LazyColumn scroll stays 60fps
                        if (abs(panChange.x) > abs(panChange.y) * 1.15f && abs(panChange.x) > 1.5f) {
                          val limit = ((viewportWidthPx * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
                          panOffsetX = (panOffsetX + panChange.x).coerceIn(-limit, limit)
                          event.changes.forEach { change ->
                            if (change.positionChanged()) change.consume()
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
          LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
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

              Surface(
                shape = RoundedCornerShape(10.dp),
                shadowElevation = 2.dp,
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                  .width(pageCardWidth)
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

      // Translucent Pinch-to-Zoom Percentage HUD (appears only while zooming, vanishes on release)
      val displayZoomPercent = if (readerMode == PdfReaderMode.NORMAL) {
        (zoomScale * 100).roundToInt()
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

    // Minimal Page Slider (only for multi-page PDFs; no mode description or static zoom bar)
    if (totalPages > 1) {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Trang ${currentPageIndex + 1} / $totalPages",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
          )
          Slider(
            value = currentPageIndex.toFloat(),
            onValueChange = { raw ->
              val target = raw.roundToInt().coerceIn(0, totalPages - 1)
              if (target != currentPageIndex) {
                currentPageIndex = target
                prefs.edit().putInt("last_page_$docId", target).apply()
                if (readerMode == PdfReaderMode.NORMAL) {
                  scope.launch { listState.scrollToItem(target) }
                } else {
                  webViewRef?.evaluateJavascript("jumpToPage(${target + 1});", null)
                }
              }
            },
            valueRange = 0f..(totalPages - 1).coerceAtLeast(1).toFloat(),
            modifier = Modifier
              .weight(1f)
              .height(28.dp)
              .testTag("pdf_page_slider"),
          )
        }
      }
    }
  }
}
