package com.example.ui.editors

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.util.PptxDeckDocument
import com.example.data.util.PptxHtmlRenderer
import com.example.data.util.PptxSlideshowHtmlRenderer
import com.example.ui.components.WebViewSafety
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

data class SlideshowPlaybackState(
  val slideIndex: Int = 0,
  val animStep: Int = 0,
  val animTotal: Int = 0,
  val hasAdvTm: Boolean = false,
  val isAutoPlaying: Boolean = true,
)

private class PptxSlideshowJsBridge(
  private val onStateChangedCb: (SlideshowPlaybackState) -> Unit,
  private val onToggleHudCb: () -> Unit,
  private val onEndOfShowCb: () -> Unit,
  private val onExitRequestedCb: () -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onStateChanged(
    slideIndex: Int,
    animStep: Int,
    animTotal: Int,
    hasAdvTm: Boolean,
    isAutoPlaying: Boolean,
  ) {
    val st = SlideshowPlaybackState(
      slideIndex = slideIndex,
      animStep = animStep,
      animTotal = animTotal,
      hasAdvTm = hasAdvTm,
      isAutoPlaying = isAutoPlaying,
    )
    mainHandler.post { onStateChangedCb(st) }
  }

  @JavascriptInterface
  fun onToggleHud() {
    mainHandler.post { onToggleHudCb() }
  }

  @JavascriptInterface
  fun onEndOfShow() {
    mainHandler.post { onEndOfShowCb() }
  }

  @JavascriptInterface
  fun onExitRequested() {
    mainHandler.post { onExitRequestedCb() }
  }
}

/**
 * Persistent double-buffered 100% offline WebView host for PC-grade PowerPoint Slide Show playback.
 * - Enables mediaPlaybackRequiresUserGesture = false for transition sounds & embedded audio/video.
 * - Serves HTML, images, audio, and video from deck.cacheDirPath via shouldInterceptRequest with
 *   HTTP 206 Partial Content Range support for smooth audio/video streaming.
 * - Strictly blocks all external internet/CDN URLs (HTTP 403).
 * - Cleans up all JS animations, RAF loops, timers, and audio/video elements on dispose.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PptxSlideshowWebViewStage(
  deck: PptxDeckDocument,
  initialSlideIndex: Int,
  nextSignal: Int,
  prevSignal: Int,
  jumpSlideSignal: Pair<Int, Int>, // (signalCounter, targetSlideIndex)
  toggleAutoPlaySignal: Int,
  modifier: Modifier = Modifier,
  onStateChanged: (SlideshowPlaybackState) -> Unit,
  onToggleHud: () -> Unit,
  onEndOfShow: () -> Unit,
  onExitRequested: () -> Unit,
) {
  val context = LocalContext.current
  val latestOnStateChanged by rememberUpdatedState(onStateChanged)
  val latestOnToggleHud by rememberUpdatedState(onToggleHud)
  val latestOnEndOfShow by rememberUpdatedState(onEndOfShow)
  val latestOnExitRequested by rememberUpdatedState(onExitRequested)

  val slideshowHtml = remember(deck, initialSlideIndex) {
    PptxSlideshowHtmlRenderer.renderSlideshowDocument(
      deck = deck,
      startSlideIndex = initialSlideIndex,
    )
  }
  val htmlRef = remember { AtomicReference(slideshowHtml) }
  htmlRef.set(slideshowHtml)
  val cacheDirRef = remember { AtomicReference(deck.cacheDirPath) }
  cacheDirRef.set(deck.cacheDirPath)

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var webViewInstanceKey by remember(deck.cacheDirPath) { mutableIntStateOf(0) }
  var useSoftwareLayer by remember(deck.cacheDirPath) {
    mutableStateOf(WebViewSafety.shouldUseSoftwareLayer(context))
  }
  var useNativeFallback by remember(deck.cacheDirPath) {
    mutableStateOf(WebViewSafety.shouldPreferNativeFallback())
  }
  var fallbackSlideIndex by remember(initialSlideIndex) { mutableIntStateOf(initialSlideIndex) }
  var fallbackTransitionDir by remember(initialSlideIndex) { mutableIntStateOf(0) }

  if (useNativeFallback) {
    val safeIdx = fallbackSlideIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
    PptxWebViewStage(
      deck = deck,
      slideIndex = safeIdx,
      isSlideshow = true,
      stageBackgroundHex = "#000000",
      transitionDirection = fallbackTransitionDir,
      modifier = modifier,
      onSwipeNext = {
        if (safeIdx < deck.slides.lastIndex) {
          fallbackTransitionDir = 1
          fallbackSlideIndex = safeIdx + 1
          latestOnStateChanged(SlideshowPlaybackState(slideIndex = fallbackSlideIndex))
        } else {
          latestOnEndOfShow()
        }
      },
      onSwipePrev = {
        if (safeIdx > 0) {
          fallbackTransitionDir = -1
          fallbackSlideIndex = safeIdx - 1
          latestOnStateChanged(SlideshowPlaybackState(slideIndex = fallbackSlideIndex))
        }
      },
      onTapLeft = {
        if (safeIdx > 0) {
          fallbackTransitionDir = -1
          fallbackSlideIndex = safeIdx - 1
          latestOnStateChanged(SlideshowPlaybackState(slideIndex = fallbackSlideIndex))
        }
      },
      onTapRight = {
        if (safeIdx < deck.slides.lastIndex) {
          fallbackTransitionDir = 1
          fallbackSlideIndex = safeIdx + 1
          latestOnStateChanged(SlideshowPlaybackState(slideIndex = fallbackSlideIndex))
        } else {
          latestOnEndOfShow()
        }
      },
      onTapCenter = { latestOnToggleHud() },
    )
    return
  }

  LaunchedEffect(nextSignal) {
    if (nextSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.slideshowNext && window.slideshowNext();", null)
      }
    }
  }

  LaunchedEffect(prevSignal) {
    if (prevSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.slideshowPrev && window.slideshowPrev();", null)
      }
    }
  }

  LaunchedEffect(jumpSlideSignal) {
    val (sig, destIdx) = jumpSlideSignal
    if (sig > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.jumpToSlide && window.jumpToSlide($destIdx, true);", null)
      }
    }
  }

  LaunchedEffect(toggleAutoPlaySignal) {
    if (toggleAutoPlaySignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.toggleAutoPlay && window.toggleAutoPlay();", null)
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      runCatching {
        webViewRef?.evaluateJavascript("window.cleanupSlideshow && window.cleanupSlideshow();", null)
      }
    }
  }

  key(webViewInstanceKey) {
    AndroidView(
      modifier = modifier,
      factory = { ctx ->
        WebView(ctx).apply {
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
          WebViewSafety.configureRendererSafety(this, useSoftwareLayer)
          setBackgroundColor(AndroidColor.BLACK)
          isHorizontalScrollBarEnabled = false
          isVerticalScrollBarEnabled = false

          settings.apply {
            javaScriptEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            domStorageEnabled = false
            databaseEnabled = false
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            useWideViewPort = false
            loadWithOverviewMode = false
          }

          webChromeClient = WebChromeClient()

          addJavascriptInterface(
            PptxSlideshowJsBridge(
              onStateChangedCb = { latestOnStateChanged(it) },
              onToggleHudCb = { latestOnToggleHud() },
              onEndOfShowCb = { latestOnEndOfShow() },
              onExitRequestedCb = { latestOnExitRequested() },
            ),
            "AndroidBridge",
          )

          webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest?,
            ): WebResourceResponse? {
              val url = request?.url?.toString().orEmpty()
              if (url.startsWith(PptxSlideshowHtmlRenderer.LOCAL_SLIDESHOW_URL)) {
                val bytes = htmlRef.get().toByteArray(Charsets.UTF_8)
                return WebResourceResponse(
                  "text/html",
                  "UTF-8",
                  200,
                  "OK",
                  mapOf("Cache-Control" to "no-store"),
                  ByteArrayInputStream(bytes),
                )
              }
              if (url.startsWith(PptxHtmlRenderer.LOCAL_MEDIA_PREFIX)) {
                val rangeHeader = request?.requestHeaders?.entries
                  ?.firstOrNull { it.key.equals("Range", ignoreCase = true) }
                  ?.value
                return serveSlideshowMedia(url, cacheDirRef.get(), rangeHeader)
              }
              if (url == PptxHtmlRenderer.LOCAL_BASE_URL || url.startsWith("data:") || url == "about:blank") {
                return null
              }
              if (url.startsWith(PptxHtmlRenderer.LOCAL_BASE_URL)) {
                return WebResourceResponse("text/plain", "UTF-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
              }
              // Strict 100% offline guard
              return WebResourceResponse("text/plain", "UTF-8", 403, "Offline Only", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun onRenderProcessGone(
              view: WebView?,
              detail: RenderProcessGoneDetail?,
            ): Boolean {
              val wasSoftware = useSoftwareLayer
              WebViewSafety.recordRendererCrash()
              view?.let { deadView ->
                if (webViewRef === deadView) webViewRef = null
                WebViewSafety.safeDestroyWebView(deadView, jsBridgeName = "AndroidBridge", rendererAlreadyGone = true)
              }
              if (wasSoftware || WebViewSafety.shouldPreferNativeFallback()) {
                useNativeFallback = true
              } else {
                useSoftwareLayer = true
                webViewInstanceKey += 1
              }
              return true
            }
          }

          webViewRef = this
          loadUrl("${PptxSlideshowHtmlRenderer.LOCAL_SLIDESHOW_URL}?v=${slideshowHtml.hashCode()}")
        }
      },
      update = { /* Persistent stage driven imperatively by JS signals */ },
      onRelease = { wv ->
        runCatching { wv.evaluateJavascript("window.cleanupSlideshow && window.cleanupSlideshow();", null) }
        if (webViewRef === wv) webViewRef = null
        WebViewSafety.safeDestroyWebView(wv, jsBridgeName = "AndroidBridge", rendererAlreadyGone = false)
      },
    )
  }
}

private fun serveSlideshowMedia(
  url: String,
  cacheDirPath: String?,
  rangeHeader: String?,
): WebResourceResponse {
  if (cacheDirPath.isNullOrBlank()) {
    return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
  }
  val requestedName = url.removePrefix(PptxHtmlRenderer.LOCAL_MEDIA_PREFIX)
    .substringBefore('?')
    .substringBefore('#')
    .trim()
  if (requestedName.isBlank() || requestedName.contains('/') || requestedName.contains("..")) {
    return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
  }
  return runCatching {
    val rootDir = File(cacheDirPath).canonicalFile
    val targetFile = File(rootDir, requestedName).canonicalFile
    if (!targetFile.exists() || !targetFile.isFile || !targetFile.path.startsWith(rootDir.path)) {
      return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }
    val mime = guessSlideshowMediaMime(targetFile.name)
    val totalLen = targetFile.length()

    // Support HTTP 206 Partial Content for smooth HTML5 <audio> and <video> playback/seeking
    if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=")) {
      val rangeSpec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
      val parts = rangeSpec.split('-')
      val start = parts.getOrNull(0)?.toLongOrNull()?.coerceIn(0L, (totalLen - 1L).coerceAtLeast(0L)) ?: 0L
      val end = parts.getOrNull(1)?.toLongOrNull()?.coerceIn(start, (totalLen - 1L).coerceAtLeast(0L))
        ?: (totalLen - 1L).coerceAtLeast(0L)
      val chunkLen = (end - start + 1L).coerceAtLeast(0L)
      val headers = mapOf(
        "Accept-Ranges" to "bytes",
        "Content-Range" to "bytes $start-$end/$totalLen",
        "Content-Length" to chunkLen.toString(),
        "Cache-Control" to "private, max-age=600",
      )
      return WebResourceResponse(
        mime,
        null,
        206,
        "Partial Content",
        headers,
        RangeFileInputStream(targetFile, start, chunkLen),
      )
    }

    WebResourceResponse(
      mime,
      null,
      200,
      "OK",
      mapOf(
        "Accept-Ranges" to "bytes",
        "Content-Length" to totalLen.toString(),
        "Cache-Control" to "private, max-age=600",
      ),
      FileInputStream(targetFile),
    )
  }.getOrElse {
    WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
  }
}

private class RangeFileInputStream(
  file: File,
  startOffset: Long,
  private var remaining: Long,
) : InputStream() {
  private val raf = RandomAccessFile(file, "r").apply { seek(startOffset) }

  override fun read(): Int {
    if (remaining <= 0L) return -1
    val b = raf.read()
    if (b >= 0) remaining -= 1L
    return b
  }

  override fun read(b: ByteArray, off: Int, len: Int): Int {
    if (remaining <= 0L) return -1
    val toRead = minOf(len.toLong(), remaining).toInt()
    val n = raf.read(b, off, toRead)
    if (n > 0) remaining -= n.toLong()
    return n
  }

  override fun close() {
    runCatching { raf.close() }
  }
}

private fun guessSlideshowMediaMime(fileName: String): String =
  when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "bmp" -> "image/bmp"
    "svg" -> "image/svg+xml"
    "mp3" -> "audio/mpeg"
    "wav" -> "audio/wav"
    "m4a", "aac" -> "audio/mp4"
    "ogg" -> "audio/ogg"
    "mp4" -> "video/mp4"
    "webm" -> "video/webm"
    else -> "application/octet-stream"
  }
