package com.example.ui.editors

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.media.MediaPlayer
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import android.widget.VideoView
import androidx.annotation.Keep
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.util.PptxBackground
import com.example.data.util.PptxDeckDocument
import com.example.data.util.PptxFill
import com.example.data.util.PptxHtmlRenderer
import com.example.data.util.PptxImageElement
import com.example.data.util.PptxShapeElement
import com.example.data.util.PptxSlidePage
import com.example.data.util.PptxTableElement
import com.example.ui.components.WebViewSafety
import com.example.ui.theme.SlideOrange
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

private const val PPTX_LOCAL_PAGE_URL = "${PptxHtmlRenderer.LOCAL_BASE_URL}slide.html"

@Keep
data class ActiveEmbeddedVideo(
  val file: File,
  val loop: Boolean = false,
  val initialMute: Boolean = false,
)

@Keep
private class PptxJsBridge(
  private val onSwipeNextCb: () -> Unit,
  private val onSwipePrevCb: () -> Unit,
  private val onTapLeftCb: () -> Unit,
  private val onTapRightCb: () -> Unit,
  private val onTapCenterCb: () -> Unit,
  private val onZoomChangedCb: (Float) -> Unit,
  private val onPlayEmbeddedVideoCb: (fileName: String, loop: Boolean, mute: Boolean) -> Unit = { _, _, _ -> },
  private val onObjectSelectedCb: (spid: String) -> Unit = {},
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onSwipeNext() {
    mainHandler.post { onSwipeNextCb() }
  }

  @JavascriptInterface
  fun onSwipePrev() {
    mainHandler.post { onSwipePrevCb() }
  }

  @JavascriptInterface
  fun onTapLeft() {
    mainHandler.post { onTapLeftCb() }
  }

  @JavascriptInterface
  fun onTapRight() {
    mainHandler.post { onTapRightCb() }
  }

  @JavascriptInterface
  fun onTapCenter() {
    mainHandler.post { onTapCenterCb() }
  }

  @JavascriptInterface
  fun onZoomChanged(scale: Float) {
    mainHandler.post { onZoomChangedCb(scale) }
  }

  @JavascriptInterface
  fun onPlayEmbeddedVideo(fileName: String, loop: Boolean, mute: Boolean) {
    mainHandler.post { onPlayEmbeddedVideoCb(fileName, loop, mute) }
  }

  @JavascriptInterface
  fun onObjectSelected(spid: String) {
    mainHandler.post { onObjectSelectedCb(spid) }
  }
}

/**
 * 100% offline Android WebView slide stage.
 * Serves HTML and extracted ppt/media/ files exclusively via shouldInterceptRequest on https://pptx.local/
 * and blocks all external network requests.
 * Automatically recovers from Chromium renderer process crashes via WebViewSafety -> native Compose fallback.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PptxWebViewStage(
  deck: PptxDeckDocument,
  slideIndex: Int,
  isSlideshow: Boolean,
  stageBackgroundHex: String,
  transitionDirection: Int,
  resetZoomSignal: Int = 0,
  selectedSpid: String? = null,
  showAnimBadges: Boolean = false,
  previewTransitionSignal: Int = 0,
  previewAnimationsSignal: Int = 0,
  modifier: Modifier = Modifier,
  onSwipeNext: () -> Unit = {},
  onSwipePrev: () -> Unit = {},
  onTapLeft: () -> Unit = {},
  onTapRight: () -> Unit = {},
  onTapCenter: () -> Unit = {},
  onZoomChanged: (Float) -> Unit = {},
  onObjectSelected: (String) -> Unit = {},
) {
  val context = LocalContext.current
  val latestSwipeNext by rememberUpdatedState(onSwipeNext)
  val latestSwipePrev by rememberUpdatedState(onSwipePrev)
  val latestTapLeft by rememberUpdatedState(onTapLeft)
  val latestTapRight by rememberUpdatedState(onTapRight)
  val latestTapCenter by rememberUpdatedState(onTapCenter)
  val latestZoomChanged by rememberUpdatedState(onZoomChanged)
  val latestObjectSelected by rememberUpdatedState(onObjectSelected)

  val slide = deck.slides.getOrNull(slideIndex) ?: return
  val prevSlide = if (slideIndex > 0) deck.slides.getOrNull(slideIndex - 1) else null

  var activeVideo by remember(deck.cacheDirPath, slideIndex) {
    mutableStateOf<ActiveEmbeddedVideo?>(null)
  }

  fun launchVideoFile(fileName: String, loop: Boolean, mute: Boolean) {
    val cacheDir = deck.cacheDirPath ?: return
    val target = File(cacheDir, fileName)
    if (target.exists() && target.isFile) {
      activeVideo = ActiveEmbeddedVideo(file = target, loop = loop, initialMute = mute)
    } else {
      Toast.makeText(context, "Không tìm thấy tệp video nhúng trong slide", Toast.LENGTH_SHORT).show()
    }
  }

  var useNativeFallback by remember(deck.cacheDirPath) {
    mutableStateOf(WebViewSafety.shouldPreferNativeFallback())
  }

  // On virtualized/cloud emulators or after any Chromium renderer crash, render directly with our
  // exact-ratio native Jetpack Compose PC-layout stage so zero Chromium crashes occur.
  if (useNativeFallback) {
    Box(modifier = modifier) {
      PptxNativeComposeFallbackStage(
        deck = deck,
        slide = slide,
        isSlideshow = isSlideshow,
        stageBackgroundHex = stageBackgroundHex,
        resetZoomSignal = resetZoomSignal,
        modifier = Modifier.fillMaxSize(),
        onSwipeNext = latestSwipeNext,
        onSwipePrev = latestSwipePrev,
        onTapLeft = latestTapLeft,
        onTapRight = latestTapRight,
        onTapCenter = latestTapCenter,
        onZoomChanged = latestZoomChanged,
        onPlayEmbeddedVideo = { name, loop, mute -> launchVideoFile(name, loop, mute) },
      )
      activeVideo?.let { video ->
        PptxEmbeddedVideoPlayerOverlay(
          video = video,
          onClose = { activeVideo = null },
        )
      }
    }
    return
  }

  val htmlContent = remember(
    deck,
    slideIndex,
    isSlideshow,
    stageBackgroundHex,
    transitionDirection,
    selectedSpid,
    showAnimBadges,
  ) {
    PptxHtmlRenderer.renderSlideDocument(
      deck = deck,
      slide = slide,
      isSlideshow = isSlideshow,
      stageBackgroundHex = stageBackgroundHex,
      transitionDirection = transitionDirection,
      selectedSpid = selectedSpid,
      showAnimBadges = showAnimBadges,
      prevSlideForPreview = prevSlide,
    )
  }
  val htmlRef = remember { AtomicReference(htmlContent) }
  htmlRef.set(htmlContent)
  val pendingPreviewJsRef = remember { AtomicReference<String?>(null) }

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var webViewInstanceKey by remember(deck.cacheDirPath) { mutableIntStateOf(0) }
  var useSoftwareLayer by remember(deck.cacheDirPath) {
    mutableStateOf(WebViewSafety.shouldUseSoftwareLayer(context))
  }

  LaunchedEffect(resetZoomSignal) {
    if (resetZoomSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.resetSlideZoom && window.resetSlideZoom();", null)
      }
    }
  }

  LaunchedEffect(previewTransitionSignal) {
    if (previewTransitionSignal > 0) {
      val js = "window.previewCurrentTransition && window.previewCurrentTransition();"
      pendingPreviewJsRef.set(js)
      delay(120)
      val pending = pendingPreviewJsRef.getAndSet(null)
      if (pending != null) {
        runCatching { webViewRef?.evaluateJavascript(pending, null) }
      }
    }
  }

  LaunchedEffect(previewAnimationsSignal) {
    if (previewAnimationsSignal > 0) {
      val js = "window.previewCurrentAnimations && window.previewCurrentAnimations();"
      pendingPreviewJsRef.set(js)
      delay(120)
      val pending = pendingPreviewJsRef.getAndSet(null)
      if (pending != null) {
        runCatching { webViewRef?.evaluateJavascript(pending, null) }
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
          setBackgroundColor(runCatching { AndroidColor.parseColor(stageBackgroundHex) }.getOrDefault(AndroidColor.BLACK))
          isHorizontalScrollBarEnabled = false
          isVerticalScrollBarEnabled = false
          overScrollMode = WebView.OVER_SCROLL_NEVER

          settings.apply {
            javaScriptEnabled = true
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
            loadsImagesAutomatically = true
          }

          addJavascriptInterface(
            PptxJsBridge(
              onSwipeNextCb = { latestSwipeNext() },
              onSwipePrevCb = { latestSwipePrev() },
              onTapLeftCb = { latestTapLeft() },
              onTapRightCb = { latestTapRight() },
              onTapCenterCb = { latestTapCenter() },
              onZoomChangedCb = { latestZoomChanged(it) },
              onPlayEmbeddedVideoCb = { name, loop, mute -> launchVideoFile(name, loop, mute) },
              onObjectSelectedCb = { spid -> latestObjectSelected(spid) },
            ),
            "AndroidBridge",
          )

          val cacheRoot = deck.cacheDirPath?.let { File(it).canonicalFile }
          webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun onPageFinished(view: WebView?, url: String?) {
              super.onPageFinished(view, url)
              val pending = pendingPreviewJsRef.getAndSet(null)
              if (pending != null) {
                runCatching { view?.evaluateJavascript(pending, null) }
              }
            }

            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest?,
            ): WebResourceResponse? {
              val url = request?.url?.toString().orEmpty()
              if (url.startsWith(PPTX_LOCAL_PAGE_URL)) {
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
              if (url.startsWith(PptxHtmlRenderer.LOCAL_MEDIA_PREFIX) && cacheRoot != null) {
                val fileName = url.removePrefix(PptxHtmlRenderer.LOCAL_MEDIA_PREFIX).substringBefore('?')
                if (fileName.isNotBlank() && !fileName.contains("..") && !fileName.contains('/')) {
                  val target = runCatching { File(cacheRoot, fileName).canonicalFile }.getOrNull()
                  if (target != null && target.exists() && target.path.startsWith(cacheRoot.path)) {
                    val mime = mimeTypeForMedia(target.name)
                    return runCatching {
                      WebResourceResponse(mime, null, FileInputStream(target))
                    }.getOrNull()
                  }
                }
                return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
              }
              if (url == PptxHtmlRenderer.LOCAL_BASE_URL || url.startsWith("data:") || url == "about:blank") {
                return null
              }
              if (url.startsWith(PptxHtmlRenderer.LOCAL_BASE_URL)) {
                return WebResourceResponse("text/plain", "UTF-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
              }
              return WebResourceResponse("text/plain", "UTF-8", 403, "Offline Only", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun onRenderProcessGone(
              view: WebView?,
              detail: RenderProcessGoneDetail?,
            ): Boolean {
              WebViewSafety.recordRendererCrash()
              view?.let { deadView ->
                if (webViewRef === deadView) webViewRef = null
                WebViewSafety.safeDestroyWebView(deadView, jsBridgeName = "AndroidBridge", rendererAlreadyGone = true)
              }
              useNativeFallback = true
              return true
            }
          }

          webViewRef = this
          tag = htmlContent
          loadUrl("$PPTX_LOCAL_PAGE_URL?v=${htmlContent.hashCode()}")
        }
      },
      update = { wv ->
        if (wv.tag != htmlContent) {
          wv.tag = htmlContent
          wv.setBackgroundColor(runCatching { AndroidColor.parseColor(stageBackgroundHex) }.getOrDefault(AndroidColor.BLACK))
          wv.loadUrl("$PPTX_LOCAL_PAGE_URL?v=${htmlContent.hashCode()}")
        }
      },
      onRelease = { wv ->
        if (webViewRef === wv) webViewRef = null
        WebViewSafety.safeDestroyWebView(wv, jsBridgeName = "AndroidBridge", rendererAlreadyGone = false)
      },
    )
  }

  activeVideo?.let { video ->
    PptxEmbeddedVideoPlayerOverlay(
      video = video,
      onClose = { activeVideo = null },
    )
  }
}

/**
 * Resilient pure-Compose exact-ratio PC-layout fallback stage used automatically if the device's
 * Chromium WebView renderer process crashes repeatedly.
 */
@Composable
internal fun PptxNativeComposeFallbackStage(
  deck: PptxDeckDocument,
  slide: PptxSlidePage,
  isSlideshow: Boolean,
  stageBackgroundHex: String,
  resetZoomSignal: Int,
  modifier: Modifier = Modifier,
  hiddenSpids: Set<String> = emptySet(),
  onSwipeNext: () -> Unit,
  onSwipePrev: () -> Unit,
  onTapLeft: () -> Unit,
  onTapRight: () -> Unit,
  onTapCenter: () -> Unit,
  onZoomChanged: (Float) -> Unit,
  onPlayEmbeddedVideo: (fileName: String, loop: Boolean, mute: Boolean) -> Unit = { _, _, _ -> },
) {
  var scale by remember(slide.slideNumber) { mutableFloatStateOf(1f) }
  var offsetX by remember(slide.slideNumber) { mutableFloatStateOf(0f) }
  var offsetY by remember(slide.slideNumber) { mutableFloatStateOf(0f) }
  var dragAccumulator by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(resetZoomSignal) {
    if (resetZoomSignal > 0) {
      scale = 1f
      offsetX = 0f
      offsetY = 0f
      onZoomChanged(1f)
    }
  }

  val slideW = deck.slideWidthEmu.coerceAtLeast(1L).toFloat()
  val slideH = deck.slideHeightEmu.coerceAtLeast(1L).toFloat()
  val stageBg = parsePptxThumbColor(stageBackgroundHex, Color.Black)

  Box(
    modifier = modifier
      .background(stageBg)
      .pointerInput(isSlideshow, slide.slideNumber) {
        detectTapGestures(
          onDoubleTap = {
            if (!isSlideshow) {
              scale = if (scale > 1.15f) 1f else 2f
              if (scale == 1f) {
                offsetX = 0f
                offsetY = 0f
              }
              onZoomChanged(scale)
            }
          },
          onTap = { pt ->
            if (isSlideshow) {
              val ratio = pt.x / size.width.coerceAtLeast(1).toFloat()
              when {
                ratio < 0.28f -> onTapLeft()
                ratio > 0.72f -> onTapRight()
                else -> onTapCenter()
              }
            }
          },
        )
      }
      .pointerInput(slide.slideNumber) {
        detectTransformGestures { _, pan, zoom, _ ->
          val newScale = (scale * zoom).coerceIn(1f, 4f)
          if (newScale != scale) {
            scale = newScale
            onZoomChanged(newScale)
          }
          if (scale > 1.03f) {
            offsetX += pan.x
            offsetY += pan.y
          } else {
            offsetX = 0f
            offsetY = 0f
          }
        }
      }
      .pointerInput(slide.slideNumber) {
        detectHorizontalDragGestures(
          onDragStart = { dragAccumulator = 0f },
          onHorizontalDrag = { _, dragAmount ->
            if (scale <= 1.05f) dragAccumulator += dragAmount
          },
          onDragEnd = {
            if (scale <= 1.05f) {
              if (dragAccumulator < -70f) onSwipeNext()
              else if (dragAccumulator > 70f) onSwipePrev()
            }
            dragAccumulator = 0f
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(if (isSlideshow) 0.dp else 8.dp),
      contentAlignment = Alignment.Center,
    ) {
      val containerW = maxWidth
      val containerH = maxHeight
      val aspect = deck.aspectRatio.coerceIn(0.5f, 3f)
      val slideBoxMod = if (containerW / containerH.coerceAtLeast(1.dp) > aspect) {
        Modifier.fillMaxHeight().aspectRatio(aspect)
      } else {
        Modifier.fillMaxWidth().aspectRatio(aspect)
      }

      BoxWithConstraints(
        modifier = slideBoxMod
          .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offsetX
            translationY = offsetY
          }
          .clip(RoundedCornerShape(if (isSlideshow) 0.dp else 3.dp)),
      ) {
        val boxW = maxWidth
        val boxH = maxHeight
        val fontScale = (boxW.value / deck.canvasWidthPx.toFloat()).coerceIn(0.25f, 2f)

        // Background
        when (val bg = slide.background) {
          is PptxBackground.Solid -> Box(Modifier.fillMaxSize().background(parsePptxThumbColor(bg.hexColor, Color.White)))
          is PptxBackground.Gradient -> {
            val colors = bg.stops.map { parsePptxThumbColor(it.hexColor, Color.White) }
            val brush = if (colors.size >= 2) Brush.linearGradient(colors) else Brush.linearGradient(listOf(Color.White, Color(0xFFF1F5F9)))
            Box(Modifier.fillMaxSize().background(brush))
          }
          is PptxBackground.Image -> {
            Box(Modifier.fillMaxSize().background(parsePptxThumbColor(bg.fallbackHex, Color.White)))
            val imgFile = deck.cacheDirPath?.let { File(it, bg.mediaFileName) }
            if (imgFile != null && imgFile.exists()) {
              AsyncImage(model = imgFile, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
          }
        }

        // Slide elements
        slide.elements.forEach { el ->
          if (el.spid.isNotEmpty() && el.spid in hiddenSpids) return@forEach
          val xFrac = (el.xEmu.toFloat() / slideW).coerceIn(-0.2f, 1.1f)
          val yFrac = (el.yEmu.toFloat() / slideH).coerceIn(-0.2f, 1.1f)
          val wFrac = (el.cxEmu.toFloat() / slideW).coerceIn(0.01f, 1.2f)
          val hFrac = (el.cyEmu.toFloat() / slideH).coerceIn(0.01f, 1.2f)
          val elMod = Modifier
            .offset(x = boxW * xFrac, y = boxH * yFrac)
            .size(width = boxW * wFrac, height = boxH * hFrac)
            .rotate(el.rotationDeg)

          when (el) {
            is PptxImageElement -> {
              val isVideo = el.mediaKind == "video" && !el.mediaSourceFileName.isNullOrBlank()
              val imgFile = deck.cacheDirPath?.let { File(it, el.mediaFileName) }
              if (isVideo) {
                Box(
                  modifier = elMod
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black)
                    .clickable {
                      onPlayEmbeddedVideo(el.mediaSourceFileName!!, el.loop, el.mute)
                    }
                    .testTag("pptx_embedded_video_box_${el.spid}"),
                  contentAlignment = Alignment.Center,
                ) {
                  if (imgFile != null && imgFile.exists()) {
                    AsyncImage(
                      model = imgFile,
                      contentDescription = "Poster video nhúng",
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize(),
                    )
                  }
                  Surface(
                    shape = CircleShape,
                    color = Color(0xCC0F172A),
                    border = BorderStroke(2.dp, Color.White.copy(alpha = 0.85f)),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Phát video nhúng",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                      )
                      Text(
                        text = "Phát Video",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                }
              } else if (imgFile != null && imgFile.exists()) {
                AsyncImage(
                  model = imgFile,
                  contentDescription = null,
                  contentScale = ContentScale.FillBounds,
                  modifier = elMod,
                )
              }
            }
            is PptxShapeElement -> {
              val shapeClip = when (el.presetGeom) {
                "ellipse", "oval" -> CircleShape
                "roundRect" -> RoundedCornerShape(8.dp)
                else -> RoundedCornerShape(0.dp)
              }
              val bgColor = when (val f = el.fill) {
                is PptxFill.Solid -> parsePptxThumbColor(f.hexColor, Color.Transparent).copy(alpha = f.alpha)
                is PptxFill.Gradient -> f.stops.firstOrNull()?.let { parsePptxThumbColor(it.hexColor, Color.Transparent) } ?: Color.Transparent
                else -> Color.Transparent
              }
              val strokeCol = el.strokeColorHex?.let { parsePptxThumbColor(it, Color.Transparent) }
              Box(
                modifier = elMod
                  .clip(shapeClip)
                  .background(bgColor)
                  .then(if (strokeCol != null && el.strokeWidthPt > 0f) Modifier.border(1.dp, strokeCol, shapeClip) else Modifier)
                  .padding(2.dp),
              ) {
                Column(
                  modifier = Modifier.fillMaxSize(),
                  verticalArrangement = when (el.verticalAlign) {
                    "middle" -> Arrangement.Center
                    "bottom" -> Arrangement.Bottom
                    else -> Arrangement.Top
                  },
                ) {
                  el.paragraphs.forEach { p ->
                    val hasText = p.runs.any { it.text.isNotEmpty() || it.isLineBreak }
                    if (hasText) {
                      val annotated = buildAnnotatedString {
                        if (!p.bulletChar.isNullOrBlank()) {
                          val first = p.runs.firstOrNull()
                          withStyle(
                            SpanStyle(
                              color = parsePptxThumbColor(first?.colorHex ?: "#1F2937", Color(0xFF1F2937)),
                              fontSize = ((first?.fontSizePt ?: 16f) * 1.33f * fontScale).coerceIn(6f, 44f).sp,
                            ),
                          ) {
                            append("${p.bulletChar} ")
                          }
                        }
                        p.runs.forEach { run ->
                          if (run.isLineBreak) {
                            append("\n")
                          } else if (run.text.isNotEmpty()) {
                            val decor = when {
                              run.isUnderline && run.isStrike -> TextDecoration.combine(
                                listOf(TextDecoration.Underline, TextDecoration.LineThrough),
                              )
                              run.isUnderline -> TextDecoration.Underline
                              run.isStrike -> TextDecoration.LineThrough
                              else -> TextDecoration.None
                            }
                            withStyle(
                              SpanStyle(
                                color = parsePptxThumbColor(run.colorHex, Color(0xFF1F2937)).copy(alpha = run.colorAlpha),
                                fontSize = (run.fontSizePt * 1.33f * fontScale).coerceIn(6f, 44f).sp,
                                fontWeight = if (run.isBold) FontWeight.Bold else FontWeight.Normal,
                                fontStyle = if (run.isItalic) FontStyle.Italic else FontStyle.Normal,
                                textDecoration = decor,
                              ),
                            ) {
                              append(run.text)
                            }
                          }
                        }
                      }
                      Text(
                        text = annotated,
                        textAlign = when (p.alignment) {
                          "center" -> TextAlign.Center
                          "right" -> TextAlign.End
                          "justify" -> TextAlign.Justify
                          else -> TextAlign.Start
                        },
                        modifier = Modifier.fillMaxWidth(),
                      )
                    }
                  }
                }
              }
            }
            is PptxTableElement -> {
              Column(
                modifier = elMod
                  .border(0.8.dp, Color(0xFF94A3B8))
                  .background(Color.White),
              ) {
                el.rows.forEach { row ->
                  Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    row.cells.filter { !it.hMerge && !it.vMerge }.forEach { cell ->
                      val cellBg = cell.fillHex?.let { parsePptxThumbColor(it, Color.White) } ?: Color.White
                      val cellText = cell.paragraphs.joinToString("\n") { p -> p.runs.joinToString("") { it.text } }
                      Box(
                        modifier = Modifier
                          .weight(cell.gridSpan.coerceAtLeast(1).toFloat())
                          .fillMaxHeight()
                          .background(cellBg)
                          .border(0.5.dp, Color(0xFFCBD5E1))
                          .padding(2.dp),
                        contentAlignment = Alignment.CenterStart,
                      ) {
                        Text(
                          text = cellText,
                          fontSize = (11f * fontScale).coerceIn(6f, 20f).sp,
                          color = Color(0xFF1E293B),
                          maxLines = 3,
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
  }
}

private fun mimeTypeForMedia(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
  "png" -> "image/png"
  "jpg", "jpeg" -> "image/jpeg"
  "webp" -> "image/webp"
  "gif" -> "image/gif"
  "svg" -> "image/svg+xml"
  "bmp" -> "image/bmp"
  "mp4", "m4v" -> "video/mp4"
  "webm" -> "video/webm"
  "mkv" -> "video/x-matroska"
  "3gp" -> "video/3gpp"
  "mov" -> "video/quicktime"
  "mp3" -> "audio/mpeg"
  "wav" -> "audio/wav"
  "m4a", "aac" -> "audio/mp4"
  "ogg" -> "audio/ogg"
  else -> "application/octet-stream"
}

/**
 * Hardware-accelerated native Android VideoView / MediaPlayer overlay for embedded PowerPoint videos.
 * Features Play/Pause, SeekBar, Mute/Unmute, Fullscreen toggle, error fallback, and guaranteed
 * MediaPlayer cleanup when closing or switching slides.
 */
@Composable
fun PptxEmbeddedVideoPlayerOverlay(
  video: ActiveEmbeddedVideo,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  var isPlaying by remember(video.file.absolutePath) { mutableStateOf(true) }
  var isMuted by remember(video.file.absolutePath) { mutableStateOf(video.initialMute) }
  var isFullscreen by remember(video.file.absolutePath) { mutableStateOf(false) }
  var durationMs by remember(video.file.absolutePath) { mutableIntStateOf(0) }
  var positionMs by remember(video.file.absolutePath) { mutableIntStateOf(0) }
  var mediaPlayerRef by remember(video.file.absolutePath) { mutableStateOf<MediaPlayer?>(null) }
  var videoViewRef by remember(video.file.absolutePath) { mutableStateOf<VideoView?>(null) }

  LaunchedEffect(video.file.absolutePath, isPlaying) {
    while (true) {
      delay(300)
      val vv = videoViewRef
      if (vv != null && durationMs > 0) {
        positionMs = runCatching { vv.currentPosition }.getOrDefault(positionMs)
      }
    }
  }

  DisposableEffect(video.file.absolutePath) {
    onDispose {
      runCatching { videoViewRef?.stopPlayback() }
      mediaPlayerRef = null
      videoViewRef = null
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = if (isFullscreen) 0.98f else 0.82f))
      .clickable(onClick = {})
      .padding(if (isFullscreen) 0.dp else 18.dp)
      .testTag("pptx_embedded_video_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(if (isFullscreen) 0.dp else 14.dp),
      color = Color.Black,
      border = if (isFullscreen) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
      modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 10f),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
          factory = { ctx ->
            VideoView(ctx).apply {
              layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
              setVideoURI(Uri.fromFile(video.file))
              setOnPreparedListener { mp ->
                mediaPlayerRef = mp
                mp.isLooping = video.loop
                val vol = if (isMuted) 0f else 1f
                mp.setVolume(vol, vol)
                durationMs = mp.duration.coerceAtLeast(1)
                start()
                isPlaying = true
              }
              setOnCompletionListener {
                if (!video.loop) {
                  isPlaying = false
                }
              }
              setOnErrorListener { _, _, _ ->
                Toast.makeText(
                  ctx,
                  "Định dạng video này không được phần cứng thiết bị hỗ trợ",
                  Toast.LENGTH_LONG,
                ).show()
                onClose()
                true
              }
              videoViewRef = this
            }
          },
          modifier = Modifier.fillMaxSize(),
        )

        // Top close + fullscreen controls
        Row(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(8.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(shape = CircleShape, color = Color(0xAA0F172A)) {
            IconButton(
              onClick = { isFullscreen = !isFullscreen },
              modifier = Modifier.size(38.dp).testTag("pptx_video_fullscreen_btn"),
            ) {
              Icon(
                imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = if (isFullscreen) "Thu nhỏ khung video" else "Phóng toàn màn hình",
                tint = Color.White,
              )
            }
          }
          Surface(shape = CircleShape, color = Color(0xCCDC2626)) {
            IconButton(
              onClick = {
                runCatching { videoViewRef?.stopPlayback() }
                onClose()
              },
              modifier = Modifier.size(38.dp).testTag("pptx_video_close_btn"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Đóng video", tint = Color.White)
            }
          }
        }

        // Bottom transport bar: Play/Pause, Seekbar, Time, Mute/Unmute
        Surface(
          color = Color(0xCC0F172A),
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            IconButton(
              onClick = {
                val vv = videoViewRef ?: return@IconButton
                if (isPlaying) {
                  runCatching { vv.pause() }
                  isPlaying = false
                } else {
                  runCatching { vv.start() }
                  isPlaying = true
                }
              },
              modifier = Modifier.size(38.dp).testTag("pptx_video_play_pause_btn"),
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Tạm dừng video" else "Phát video",
                tint = Color.White,
              )
            }

            Slider(
              value = positionMs.toFloat().coerceIn(0f, durationMs.coerceAtLeast(1).toFloat()),
              onValueChange = { newPos ->
                val targetMs = newPos.toInt()
                positionMs = targetMs
                runCatching { videoViewRef?.seekTo(targetMs) }
              },
              valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
              modifier = Modifier.weight(1f).height(26.dp),
            )

            Text(
              text = "${formatVideoMmSs(positionMs)} / ${formatVideoMmSs(durationMs)}",
              color = Color.White,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
            )

            IconButton(
              onClick = {
                isMuted = !isMuted
                val vol = if (isMuted) 0f else 1f
                runCatching { mediaPlayerRef?.setVolume(vol, vol) }
              },
              modifier = Modifier.size(38.dp).testTag("pptx_video_mute_btn"),
            ) {
              Icon(
                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (isMuted) "Bật tiếng" else "Tắt tiếng",
                tint = Color.White,
              )
            }
          }
        }
      }
    }
  }
}

private fun formatVideoMmSs(ms: Int): String {
  val totalSec = (ms / 1000).coerceAtLeast(0)
  val m = totalSec / 60
  val s = totalSec % 60
  return String.format(Locale.US, "%02d:%02d", m, s)
}

/**
 * Lightweight, high-speed Compose miniature thumbnail preview for the Normal View Thumbnail Strip.
 * Preserves slide aspect ratio, background, shapes, images, tables, and text without WebView overhead.
 */
@Composable
fun PptxSlideThumbnailCard(
  deck: PptxDeckDocument,
  slide: PptxSlidePage,
  index: Int,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val borderColor = if (isSelected) SlideOrange else MaterialTheme.colorScheme.outlineVariant
  val borderWidth = if (isSelected) 2.5.dp else 1.dp
  val slideW = deck.slideWidthEmu.coerceAtLeast(1L).toFloat()
  val slideH = deck.slideHeightEmu.coerceAtLeast(1L).toFloat()

  Surface(
    modifier = modifier
      .aspectRatio(deck.aspectRatio)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(borderWidth, borderColor),
    tonalElevation = if (isSelected) 4.dp else 1.dp,
    shadowElevation = if (isSelected) 3.dp else 0.dp,
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val boxW = maxWidth
      val boxH = maxHeight

      // 1. Slide background
      when (val bg = slide.background) {
        is PptxBackground.Solid -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(parsePptxThumbColor(bg.hexColor, Color.White))
          )
        }
        is PptxBackground.Gradient -> {
          val colors = bg.stops.map { parsePptxThumbColor(it.hexColor, Color.White) }
          val brush = if (colors.size >= 2) Brush.linearGradient(colors) else Brush.linearGradient(listOf(Color.White, Color(0xFFF1F5F9)))
          Box(modifier = Modifier.fillMaxSize().background(brush))
        }
        is PptxBackground.Image -> {
          Box(modifier = Modifier.fillMaxSize().background(parsePptxThumbColor(bg.fallbackHex, Color.White)))
          val imgFile = deck.cacheDirPath?.let { File(it, bg.mediaFileName) }
          if (imgFile != null && imgFile.exists()) {
            AsyncImage(
              model = imgFile,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }

      // 2. Miniature positioned elements (capped for ultra-fast scrolling)
      slide.elements.take(18).forEach { el ->
        val xFrac = (el.xEmu.toFloat() / slideW).coerceIn(-0.1f, 1f)
        val yFrac = (el.yEmu.toFloat() / slideH).coerceIn(-0.1f, 1f)
        val wFrac = (el.cxEmu.toFloat() / slideW).coerceIn(0.02f, 1.1f)
        val hFrac = (el.cyEmu.toFloat() / slideH).coerceIn(0.02f, 1.1f)
        val elMod = Modifier
          .offset(x = boxW * xFrac, y = boxH * yFrac)
          .size(width = boxW * wFrac, height = boxH * hFrac)

        when (el) {
          is PptxImageElement -> {
            val imgFile = deck.cacheDirPath?.let { File(it, el.mediaFileName) }
            if (imgFile != null && imgFile.exists()) {
              AsyncImage(
                model = imgFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = elMod,
              )
            }
          }
          is PptxShapeElement -> {
            val fillColor = when (val f = el.fill) {
              is PptxFill.Solid -> parsePptxThumbColor(f.hexColor, Color.Transparent).copy(alpha = f.alpha)
              is PptxFill.Gradient -> f.stops.firstOrNull()?.let { parsePptxThumbColor(it.hexColor, Color.Transparent) } ?: Color.Transparent
              else -> Color.Transparent
            }
            val textSnippet = el.paragraphs.firstOrNull { p -> p.runs.any { it.text.isNotBlank() } }
              ?.runs?.joinToString("") { it.text }?.trim().orEmpty()
            val textColor = el.paragraphs.firstOrNull()?.runs?.firstOrNull()?.let {
              parsePptxThumbColor(it.colorHex, Color(0xFF1F2937))
            } ?: Color(0xFF1F2937)
            Box(
              modifier = elMod
                .background(fillColor, RoundedCornerShape(2.dp))
                .padding(horizontal = 2.dp, vertical = 1.dp),
            ) {
              if (textSnippet.isNotEmpty()) {
                Text(
                  text = textSnippet,
                  color = textColor,
                  fontSize = 5.5.sp,
                  lineHeight = 6.5.sp,
                  fontWeight = if (el.paragraphs.firstOrNull()?.runs?.firstOrNull()?.isBold == true) FontWeight.Bold else FontWeight.Normal,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          is PptxTableElement -> {
            Box(
              modifier = elMod.background(Color(0xFF4472C4).copy(alpha = 0.22f), RoundedCornerShape(1.dp)),
            )
          }
        }
      }

      // 3. Slide number badge
      Surface(
        shape = RoundedCornerShape(topStart = 6.dp),
        color = if (isSelected) SlideOrange else Color(0xCC0F172A),
        modifier = Modifier.align(Alignment.BottomEnd),
      ) {
        Text(
          text = "${index + 1}",
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
        )
      }
    }
  }
}

private fun parsePptxThumbColor(hex: String, fallback: Color): Color {
  return runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(fallback)
}
