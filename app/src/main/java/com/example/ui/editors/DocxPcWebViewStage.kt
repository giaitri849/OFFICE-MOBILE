package com.example.ui.editors

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.annotation.Keep
import com.example.data.util.DocxBlock
import com.example.data.util.DocxParagraphBlock
import com.example.data.util.DocxPcDocument
import com.example.data.util.DocxPcHtmlRenderer
import com.example.data.util.DocxReadingTheme
import com.example.data.util.DocxTableBlock
import com.example.ui.components.WebViewSafety
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

@Keep
private class DocxJsBridge(
  private val onZoomChangedCb: (percent: Int) -> Unit,
  private val onZoomGestureActiveCb: (active: Boolean) -> Unit = {},
  private val onSearchStatusCb: (current: Int, total: Int) -> Unit,
  private val onScrollYChangedCb: (scrollY: Int) -> Unit = {},
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onZoomChanged(percent: Int) {
    mainHandler.post { onZoomChangedCb(percent) }
  }

  @JavascriptInterface
  fun onZoomGestureState(active: Boolean) {
    mainHandler.post { onZoomGestureActiveCb(active) }
  }

  @JavascriptInterface
  fun onSearchStatus(current: Int, total: Int) {
    mainHandler.post { onSearchStatusCb(current, total) }
  }

  @JavascriptInterface
  fun onScrollYChanged(scrollY: Int) {
    mainHandler.post { onScrollYChangedCb(scrollY) }
  }
}

/**
 * 100% offline Android WebView stage for Mobile-Reflow Word (.docx) rendering with
 * smooth horizontal left/right table swiping.
 * - Serves HTML & extracted local media files through shouldInterceptRequest (zero Binder IPC blowup,
 *   zero Base64 bloat, strict 403 block on external URLs/CDNs).
 * - Seamlessly uses a full-featured native Compose reflow renderer on virtualized emulators or after
 *   any Chromium renderer crash.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DocxPcWebViewStage(
  doc: DocxPcDocument,
  isDarkTheme: Boolean,
  readingTheme: DocxReadingTheme = if (isDarkTheme) DocxReadingTheme.DARK else DocxReadingTheme.LIGHT,
  lineSpacingScale: Float = 1.0f,
  initialScrollY: Int = 0,
  jumpScrollYSignal: Pair<Int, Int> = 0 to 0,
  printDocumentSignal: Int = 0,
  zoomInSignal: Int,
  zoomOutSignal: Int,
  resetZoomSignal: Int,
  searchQuery: String,
  searchNextSignal: Int,
  searchPrevSignal: Int,
  jumpHeadingSignal: Pair<Int, String>,
  modifier: Modifier = Modifier,
  onZoomChanged: (percent: Int) -> Unit,
  onZoomGestureActive: (active: Boolean) -> Unit = {},
  onSearchStatus: (current: Int, total: Int) -> Unit,
  onScrollYChanged: (scrollY: Int) -> Unit = {},
) {
  val context = LocalContext.current
  val latestZoomChanged by rememberUpdatedState(onZoomChanged)
  val latestZoomGestureActive by rememberUpdatedState(onZoomGestureActive)
  val latestSearchStatus by rememberUpdatedState(onSearchStatus)
  val latestScrollYChanged by rememberUpdatedState(onScrollYChanged)
  val latestSearchQuery by rememberUpdatedState(searchQuery)
  val latestInitialScrollY by rememberUpdatedState(initialScrollY)

  var useNativeFallback by remember(doc.title) {
    mutableStateOf(WebViewSafety.shouldPreferNativeFallback())
  }

  if (useNativeFallback) {
    DocxNativeComposeFallbackView(
      doc = doc,
      isDarkTheme = readingTheme == DocxReadingTheme.DARK,
      readingTheme = readingTheme,
      lineSpacingScale = lineSpacingScale,
      zoomInSignal = zoomInSignal,
      zoomOutSignal = zoomOutSignal,
      resetZoomSignal = resetZoomSignal,
      searchQuery = searchQuery,
      searchNextSignal = searchNextSignal,
      searchPrevSignal = searchPrevSignal,
      jumpHeadingSignal = jumpHeadingSignal,
      modifier = modifier,
      onZoomChanged = latestZoomChanged,
      onZoomGestureActive = latestZoomGestureActive,
      onSearchStatus = latestSearchStatus,
    )
    return
  }

  val htmlContent = remember(doc, readingTheme, lineSpacingScale) {
    DocxPcHtmlRenderer.renderDocumentHtml(
      doc = doc,
      isDarkTheme = readingTheme == DocxReadingTheme.DARK,
      readingTheme = readingTheme,
      lineSpacingScale = lineSpacingScale,
    )
  }
  val htmlRef = remember { AtomicReference(htmlContent) }
  htmlRef.set(htmlContent)

  val mediaDirRef = remember { AtomicReference(doc.mediaCacheDirPath) }
  mediaDirRef.set(doc.mediaCacheDirPath)

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var webViewInstanceKey by remember(doc.title, doc.mediaCacheDirPath) { mutableIntStateOf(0) }
  var useSoftwareLayer by remember(doc.title) {
    mutableStateOf(WebViewSafety.shouldUseSoftwareLayer(context))
  }
  var hadNonEmptySearch by remember(doc.title) { mutableStateOf(false) }

  LaunchedEffect(zoomInSignal) {
    if (zoomInSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.zoomIn && window.zoomIn();", null)
      }
    }
  }

  LaunchedEffect(zoomOutSignal) {
    if (zoomOutSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.zoomOut && window.zoomOut();", null)
      }
    }
  }

  LaunchedEffect(resetZoomSignal) {
    if (resetZoomSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.resetZoom && window.resetZoom();", null)
      }
    }
  }

  LaunchedEffect(searchQuery, htmlContent) {
    if (searchQuery.isNotBlank() || hadNonEmptySearch) {
      hadNonEmptySearch = searchQuery.isNotBlank()
      val quoted = JSONObject.quote(searchQuery)
      runCatching {
        webViewRef?.evaluateJavascript("window.searchDocument && window.searchDocument($quoted);", null)
      }
    }
  }

  LaunchedEffect(searchNextSignal) {
    if (searchNextSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.nextSearchMatch && window.nextSearchMatch();", null)
      }
    }
  }

  LaunchedEffect(searchPrevSignal) {
    if (searchPrevSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.prevSearchMatch && window.prevSearchMatch();", null)
      }
    }
  }

  LaunchedEffect(jumpHeadingSignal) {
    val (sig, anchorId) = jumpHeadingSignal
    if (sig > 0 && anchorId.isNotBlank()) {
      val quoted = JSONObject.quote(anchorId)
      runCatching {
        webViewRef?.evaluateJavascript("window.scrollToHeading && window.scrollToHeading($quoted);", null)
      }
    }
  }

  LaunchedEffect(jumpScrollYSignal) {
    val (sig, targetY) = jumpScrollYSignal
    if (sig > 0 && targetY >= 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.scrollToSavedY && window.scrollToSavedY($targetY);", null)
      }
    }
  }

  LaunchedEffect(printDocumentSignal) {
    if (printDocumentSignal > 0) {
      val wv = webViewRef ?: return@LaunchedEffect
      runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        val jobName = "EduOffice_${doc.title}"
        val printAdapter = wv.createPrintDocumentAdapter(jobName)
        printManager?.print(
          jobName,
          printAdapter,
          PrintAttributes.Builder()
            .setMediaSize(
              if (doc.pageSetup.isLandscape) PrintAttributes.MediaSize.ISO_A4.asLandscape()
              else PrintAttributes.MediaSize.ISO_A4
            )
            .build(),
        )
      }
    }
  }

  val stageBgColor = remember(readingTheme) {
    runCatching { AndroidColor.parseColor(readingTheme.bgHex) }.getOrDefault(AndroidColor.WHITE)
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
          setBackgroundColor(stageBgColor)
          isHorizontalScrollBarEnabled = true
          isVerticalScrollBarEnabled = true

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
          }

          addJavascriptInterface(
            DocxJsBridge(
              onZoomChangedCb = { pct -> latestZoomChanged(pct) },
              onZoomGestureActiveCb = { active -> latestZoomGestureActive(active) },
              onSearchStatusCb = { cur, tot -> latestSearchStatus(cur, tot) },
              onScrollYChangedCb = { y -> latestScrollYChanged(y) },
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
              if (url.startsWith(DocxPcHtmlRenderer.LOCAL_PAGE_URL)) {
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
              if (url.startsWith(DocxPcHtmlRenderer.LOCAL_MEDIA_PREFIX)) {
                return serveLocalMediaResponse(url, mediaDirRef.get())
              }
              if (url == DocxPcHtmlRenderer.LOCAL_BASE_URL || url.startsWith("data:") || url == "about:blank") {
                return null
              }
              if (url.startsWith(DocxPcHtmlRenderer.LOCAL_BASE_URL)) {
                return WebResourceResponse("text/plain", "UTF-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
              }
              // Strict 100% offline guard: block any external network / CDN request
              return WebResourceResponse("text/plain", "UTF-8", 403, "Offline Only", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              if (latestInitialScrollY > 0) {
                runCatching {
                  view?.evaluateJavascript("window.scrollToSavedY && window.scrollToSavedY($latestInitialScrollY);", null)
                }
              }
              if (latestSearchQuery.isNotBlank()) {
                val qQuoted = JSONObject.quote(latestSearchQuery)
                runCatching {
                  view?.evaluateJavascript("window.searchDocument && window.searchDocument($qQuoted);", null)
                }
              }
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
              // Switch immediately to native Compose Word renderer so no second crash occurs
              useNativeFallback = true
              return true
            }
          }

          webViewRef = this
          tag = htmlContent
          loadUrl("${DocxPcHtmlRenderer.LOCAL_PAGE_URL}?v=${htmlContent.hashCode()}")
        }
      },
      update = { wv ->
        wv.setBackgroundColor(stageBgColor)
        if (wv.tag != htmlContent) {
          wv.tag = htmlContent
          wv.loadUrl("${DocxPcHtmlRenderer.LOCAL_PAGE_URL}?v=${htmlContent.hashCode()}")
        }
      },
      onRelease = { wv ->
        if (webViewRef === wv) webViewRef = null
        WebViewSafety.safeDestroyWebView(wv, jsBridgeName = "AndroidBridge", rendererAlreadyGone = false)
      },
    )
  }
}

private fun serveLocalMediaResponse(url: String, mediaDirPath: String?): WebResourceResponse {
  if (mediaDirPath.isNullOrBlank()) {
    return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
  }
  val requestedName = url.removePrefix(DocxPcHtmlRenderer.LOCAL_MEDIA_PREFIX)
    .substringBefore('?')
    .substringBefore('#')
    .trim()
  if (requestedName.isBlank() || requestedName.contains('/') || requestedName.contains("..")) {
    return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
  }
  return runCatching {
    val rootDir = File(mediaDirPath).canonicalFile
    val targetFile = File(rootDir, requestedName).canonicalFile
    if (targetFile.exists() && targetFile.isFile && targetFile.path.startsWith(rootDir.path)) {
      WebResourceResponse(
        guessImageMimeType(targetFile.name),
        null,
        200,
        "OK",
        mapOf("Cache-Control" to "private, max-age=600"),
        FileInputStream(targetFile),
      )
    } else {
      WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }
  }.getOrElse {
    WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
  }
}

private fun guessImageMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
  "png" -> "image/png"
  "jpg", "jpeg" -> "image/jpeg"
  "gif" -> "image/gif"
  "webp" -> "image/webp"
  "bmp" -> "image/bmp"
  "svg" -> "image/svg+xml"
  else -> "application/octet-stream"
}

private fun extractBlockSearchableText(block: DocxBlock): String = when (block) {
  is DocxParagraphBlock -> block.plainText()
  is DocxTableBlock -> block.rows.joinToString("\n") { row ->
    row.cells.joinToString(" ") { cell ->
      cell.blocks.joinToString(" ") { b -> extractBlockSearchableText(b) }
    }
  }
}

/**
 * Full-featured pure-Compose autofit reflow Word (.docx) renderer.
 * Preserves rich run formatting, embedded images, tables with borders/shading/colspan,
 * headers/footers, zoom autofit scaling, heading jump, and search highlighting without WebView.
 */
@Composable
private fun DocxNativeComposeFallbackView(
  doc: DocxPcDocument,
  isDarkTheme: Boolean,
  readingTheme: DocxReadingTheme = if (isDarkTheme) DocxReadingTheme.DARK else DocxReadingTheme.LIGHT,
  lineSpacingScale: Float = 1.0f,
  zoomInSignal: Int,
  zoomOutSignal: Int,
  resetZoomSignal: Int,
  searchQuery: String,
  searchNextSignal: Int,
  searchPrevSignal: Int,
  jumpHeadingSignal: Pair<Int, String>,
  modifier: Modifier = Modifier,
  onZoomChanged: (percent: Int) -> Unit,
  onZoomGestureActive: (active: Boolean) -> Unit = {},
  onSearchStatus: (current: Int, total: Int) -> Unit,
) {
  val listState = rememberLazyListState()
  var zoomPercent by remember(doc.title) { mutableIntStateOf(100) }
  var activeHitIndex by remember(doc.title, searchQuery) { mutableIntStateOf(0) }
  val headerOffset = if (doc.headers.isNotEmpty()) 1 else 0

  LaunchedEffect(zoomInSignal) {
    if (zoomInSignal > 0) {
      zoomPercent = (zoomPercent + 15).coerceIn(60, 220)
      onZoomChanged(zoomPercent)
    }
  }

  LaunchedEffect(zoomOutSignal) {
    if (zoomOutSignal > 0) {
      zoomPercent = (zoomPercent - 15).coerceIn(60, 220)
      onZoomChanged(zoomPercent)
    }
  }

  LaunchedEffect(resetZoomSignal) {
    if (resetZoomSignal > 0) {
      zoomPercent = 100
      onZoomChanged(100)
    }
  }

  val qLower = searchQuery.trim().lowercase(Locale.getDefault())
  val matchingBlockIndices = remember(doc.blocks, qLower) {
    if (qLower.isEmpty()) {
      emptyList()
    } else {
      doc.blocks.mapIndexedNotNull { idx, blk ->
        if (extractBlockSearchableText(blk).lowercase(Locale.getDefault()).contains(qLower)) idx else null
      }
    }
  }

  LaunchedEffect(matchingBlockIndices) {
    if (matchingBlockIndices.isEmpty()) {
      activeHitIndex = 0
      onSearchStatus(0, 0)
    } else {
      activeHitIndex = 0
      onSearchStatus(1, matchingBlockIndices.size)
      listState.animateScrollToItem(matchingBlockIndices[0] + headerOffset)
    }
  }

  LaunchedEffect(searchNextSignal) {
    if (searchNextSignal > 0 && matchingBlockIndices.isNotEmpty()) {
      activeHitIndex = (activeHitIndex + 1) % matchingBlockIndices.size
      onSearchStatus(activeHitIndex + 1, matchingBlockIndices.size)
      listState.animateScrollToItem(matchingBlockIndices[activeHitIndex] + headerOffset)
    }
  }

  LaunchedEffect(searchPrevSignal) {
    if (searchPrevSignal > 0 && matchingBlockIndices.isNotEmpty()) {
      activeHitIndex = (activeHitIndex - 1 + matchingBlockIndices.size) % matchingBlockIndices.size
      onSearchStatus(activeHitIndex + 1, matchingBlockIndices.size)
      listState.animateScrollToItem(matchingBlockIndices[activeHitIndex] + headerOffset)
    }
  }

  LaunchedEffect(jumpHeadingSignal) {
    val (sig, anchorId) = jumpHeadingSignal
    if (sig > 0 && anchorId.isNotBlank()) {
      val idx = doc.blocks.indexOfFirst { it.id == anchorId }
      if (idx >= 0) {
        listState.animateScrollToItem(idx + headerOffset)
      }
    }
  }

  val activeBlockIdx = matchingBlockIndices.getOrNull(activeHitIndex)
  val zoomFactor = zoomPercent / 100f
  val paperBg = when (readingTheme) {
    DocxReadingTheme.DARK -> Color(0xFF0F172A)
    DocxReadingTheme.SEPIA -> Color(0xFFFBF0D9)
    DocxReadingTheme.LIGHT -> Color.White
  }
  val defaultTextColor = when (readingTheme) {
    DocxReadingTheme.DARK -> Color(0xFFF1F5F9)
    DocxReadingTheme.SEPIA -> Color(0xFF2C221E)
    DocxReadingTheme.LIGHT -> Color(0xFF111827)
  }
  val subtleTextColor = if (readingTheme == DocxReadingTheme.DARK) Color(0xFF94A3B8) else Color(0xFF64748B)
  val dividerColor = when (readingTheme) {
    DocxReadingTheme.DARK -> Color(0xFF334155)
    DocxReadingTheme.SEPIA -> Color(0xFFD9C39E)
    DocxReadingTheme.LIGHT -> Color(0xFFE2E8F0)
  }

  LazyColumn(
    state = listState,
    modifier = modifier
      .fillMaxSize()
      .background(paperBg)
      .pointerInput(doc.title) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          var pinchActive = false
          try {
            do {
              val event = awaitPointerEvent()
              val pressedCount = event.changes.count { it.pressed }
              if (pressedCount >= 2) {
                val zoomChange = event.calculateZoom()
                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                if (kotlin.math.abs(zoomChange - 1f) > 0.008f || centroidSize > 16f) {
                  if (!pinchActive) {
                    pinchActive = true
                    onZoomGestureActive(true)
                  }
                  zoomPercent = (zoomPercent * zoomChange).toInt().coerceIn(80, 220)
                  onZoomChanged(zoomPercent)
                  event.changes.forEach { change ->
                    if (change.positionChanged()) change.consume()
                  }
                }
              } else if (pinchActive) {
                pinchActive = false
                onZoomGestureActive(false)
              }
            } while (event.changes.any { it.pressed })
          } finally {
            if (pinchActive) {
              onZoomGestureActive(false)
            }
          }
        }
      },
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy((6f * lineSpacingScale).dp),
  ) {
    if (doc.headers.isNotEmpty()) {
      item(key = "fallback_header") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          doc.headers.forEach { block ->
            if (block is DocxParagraphBlock && block.plainText().isNotBlank()) {
              Text(
                text = block.plainText(),
                fontSize = (11f * zoomFactor).coerceIn(9f, 20f).sp,
                fontFamily = FontFamily.Serif,
                color = subtleTextColor,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
          HorizontalDivider(color = dividerColor, modifier = Modifier.padding(vertical = 4.dp))
        }
      }
    }

    itemsIndexed(doc.blocks, key = { _, b -> b.id }) { idx, block ->
      DocxFallbackBlockItem(
        block = block,
        mediaCacheDirPath = doc.mediaCacheDirPath,
        zoomFactor = zoomFactor,
        isDarkTheme = isDarkTheme,
        defaultTextColor = defaultTextColor,
        dividerColor = dividerColor,
        queryLower = qLower,
        isActiveSearchBlock = activeBlockIdx == idx,
      )
    }

    if (doc.footers.isNotEmpty()) {
      item(key = "fallback_footer") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          HorizontalDivider(color = dividerColor, modifier = Modifier.padding(vertical = 4.dp))
          doc.footers.forEach { block ->
            if (block is DocxParagraphBlock && block.plainText().isNotBlank()) {
              Text(
                text = block.plainText(),
                fontSize = (11f * zoomFactor).coerceIn(9f, 20f).sp,
                fontFamily = FontFamily.Serif,
                color = subtleTextColor,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DocxFallbackBlockItem(
  block: DocxBlock,
  mediaCacheDirPath: String?,
  zoomFactor: Float,
  isDarkTheme: Boolean,
  defaultTextColor: Color,
  dividerColor: Color,
  queryLower: String,
  isActiveSearchBlock: Boolean,
) {
  when (block) {
    is DocxParagraphBlock -> {
      val hasPageBreak = block.runs.any { it.isPageBreak }
      val images = block.runs.mapNotNull { it.image }
      val textContent = block.plainText()

      if (hasPageBreak) {
        HorizontalDivider(
          color = dividerColor,
          thickness = 1.dp,
          modifier = Modifier.padding(vertical = 8.dp),
        )
      }

      if (textContent.isNotBlank()) {
        val align = when (block.alignment) {
          "center" -> TextAlign.Center
          "right" -> TextAlign.End
          "justify" -> TextAlign.Justify
          else -> TextAlign.Start
        }
        val indentStartDp = ((block.indentLeftPx * 0.45f) + (block.listLevel * 12f)).coerceIn(0f, 72f).dp
        val indentEndDp = (block.indentRightPx * 0.45f).coerceIn(0f, 48f).dp
        val spaceTopDp = (block.spaceBeforePx * 0.4f).coerceIn(0f, 18f).dp
        val spaceBottomDp = (block.spaceAfterPx * 0.4f).coerceIn(0f, 18f).dp
        val shadingBg = block.shadingHex?.let { parseDocxHexColor(it, Color.Transparent) } ?: Color.Transparent

        val annotated = remember(block, zoomFactor, isDarkTheme, defaultTextColor, queryLower, isActiveSearchBlock) {
          buildAnnotatedString {
            if (!block.listMarker.isNullOrBlank()) {
              val markerSize = (13f * zoomFactor).coerceIn(9f, 32f).sp
              withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = markerSize, color = defaultTextColor)) {
                append(block.listMarker)
                append(" ")
              }
            }
            for (run in block.runs) {
              if (run.isLineBreak) {
                append("\n")
                continue
              }
              if (run.isTab) {
                append("    ")
                continue
              }
              if (run.text.isEmpty()) continue

              val basePt = when (block.headingLevel) {
                1 -> maxOf(run.fontSizePt, 19f)
                2 -> maxOf(run.fontSizePt, 16.5f)
                3 -> maxOf(run.fontSizePt, 14.5f)
                else -> run.fontSizePt
              }
              val scaledSp = (basePt * 1.1f * zoomFactor).coerceIn(9f, 42f).sp
              val runColor = run.colorHex?.let { hex ->
                val parsed = parseDocxHexColor(hex, defaultTextColor)
                // Avoid near-black text disappearing on dark theme
                if (isDarkTheme && isVeryDarkColor(parsed)) defaultTextColor else parsed
              } ?: defaultTextColor
              val runBg = when {
                !run.highlightHex.isNullOrBlank() -> parseDocxHexColor(run.highlightHex, Color.Transparent)
                !run.shadingHex.isNullOrBlank() -> parseDocxHexColor(run.shadingHex, Color.Transparent)
                else -> Color.Unspecified
              }
              val decor = when {
                run.isUnderline && run.isStrike -> TextDecoration.combine(
                  listOf(TextDecoration.Underline, TextDecoration.LineThrough),
                )
                run.isUnderline -> TextDecoration.Underline
                run.isStrike -> TextDecoration.LineThrough
                else -> TextDecoration.None
              }
              val baseline = when {
                run.isSuperscript -> BaselineShift.Superscript
                run.isSubscript -> BaselineShift.Subscript
                else -> BaselineShift.None
              }
              val style = SpanStyle(
                color = if (runBg != Color.Unspecified && runBg != Color.Transparent) Color(0xFF111827) else runColor,
                background = runBg,
                fontSize = if (run.isSuperscript || run.isSubscript) (basePt * 0.8f * zoomFactor).coerceIn(8f, 28f).sp else scaledSp,
                fontWeight = if (block.headingLevel > 0 || run.isBold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (run.isItalic) FontStyle.Italic else FontStyle.Normal,
                textDecoration = decor,
                baselineShift = baseline,
              )

              if (queryLower.isEmpty()) {
                withStyle(style) { append(run.text) }
              } else {
                val lowerText = run.text.lowercase(Locale.getDefault())
                var cursor = 0
                while (cursor < run.text.length) {
                  val matchPos = lowerText.indexOf(queryLower, startIndex = cursor)
                  if (matchPos < 0) {
                    withStyle(style) { append(run.text.substring(cursor)) }
                    break
                  }
                  if (matchPos > cursor) {
                    withStyle(style) { append(run.text.substring(cursor, matchPos)) }
                  }
                  val matchEnd = (matchPos + queryLower.length).coerceAtMost(run.text.length)
                  withStyle(
                    style.copy(
                      background = if (isActiveSearchBlock) Color(0xFFFB923C) else Color(0xFFFEF08A),
                      color = Color(0xFF111827),
                    ),
                  ) {
                    append(run.text.substring(matchPos, matchEnd))
                  }
                  cursor = matchEnd
                }
              }
            }
          }
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentStartDp, end = indentEndDp, top = spaceTopDp, bottom = spaceBottomDp)
            .then(
              if (shadingBg != Color.Transparent) {
                Modifier
                  .background(shadingBg, RoundedCornerShape(4.dp))
                  .padding(horizontal = 8.dp, vertical = 4.dp)
              } else {
                Modifier
              },
            ),
        ) {
          Text(
            text = annotated,
            fontFamily = FontFamily.Serif,
            textAlign = align,
            lineHeight = (19f * block.lineHeightMultiple.coerceIn(1.0f, 2.0f) * zoomFactor).coerceIn(14f, 52f).sp,
            modifier = Modifier.fillMaxWidth(),
          )
          if (block.borderBottom != null && !block.borderBottom.isNone) {
            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(
              thickness = block.borderBottom.widthPx.coerceIn(0.8f, 3f).dp,
              color = parseDocxHexColor(block.borderBottom.colorHex, dividerColor),
            )
          }
        }
      }

      // Render embedded images cleanly with autofit width
      if (images.isNotEmpty() && !mediaCacheDirPath.isNullOrBlank()) {
        val align = when (block.alignment) {
          "center" -> Alignment.CenterHorizontally
          "right" -> Alignment.End
          else -> Alignment.Start
        }
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
          horizontalAlignment = align,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          images.forEach { img ->
            val file = remember(mediaCacheDirPath, img.mediaFileName) {
              File(mediaCacheDirPath, img.mediaFileName)
            }
            if (file.exists()) {
              val targetH = (img.heightPx * 0.65f * zoomFactor).coerceIn(80f, 520f).dp
              AsyncImage(
                model = file,
                contentDescription = img.altText.ifBlank { null },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(max = targetH)
                  .clip(RoundedCornerShape(4.dp)),
              )
            }
          }
        }
      }
    }

    is DocxTableBlock -> {
      val hScroll = rememberScrollState()
      val tableHasBorders = block.tableBorders.top?.isNone != true ||
        block.tableBorders.bottom?.isNone != true ||
        block.tableBorders.insideH?.isNone != true ||
        block.tableBorders.insideV?.isNone != true
      val tableBorderCol = block.tableBorders.insideH?.takeIf { !it.isNone }?.colorHex
        ?: block.tableBorders.top?.takeIf { !it.isNone }?.colorHex

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 6.dp)
          .horizontalScroll(hScroll),
      ) {
        block.rows.forEach { row ->
          Row {
            row.cells.filter { !it.isVerticalMergeContinue }.forEach { cell ->
              val cellBg = cell.shadingHex?.let { parseDocxHexColor(it, Color.Transparent) }
                ?: if (row.isHeaderRow) {
                  if (isDarkTheme) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                } else {
                  if (isDarkTheme) Color(0xFF0F172A) else Color.White
                }
              val cellHasExplicitNone = cell.borders.top?.isNone == true &&
                cell.borders.bottom?.isNone == true &&
                cell.borders.left?.isNone == true &&
                cell.borders.right?.isNone == true
              val showBorder = !cellHasExplicitNone && tableHasBorders
              val borderColor = cell.borders.bottom?.takeIf { !it.isNone }?.colorHex
                ?.let { parseDocxHexColor(it, dividerColor) }
                ?: tableBorderCol?.let { parseDocxHexColor(it, dividerColor) }
                ?: dividerColor
              val cellWidthDp = ((cell.widthPercent?.times(3.4f) ?: (120f * cell.colSpan)) * zoomFactor)
                .coerceIn(72f, 440f).dp
              val cellTextColor = if (cell.shadingHex != null && !isVeryDarkColor(cellBg)) {
                Color(0xFF111827)
              } else {
                defaultTextColor
              }

              Surface(
                border = if (showBorder) BorderStroke(0.6.dp, borderColor) else null,
                color = cellBg,
                modifier = Modifier.width(cellWidthDp),
              ) {
                Column(
                  modifier = Modifier
                    .widthIn(min = cellWidthDp)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  val nonBlankBlocks = cell.blocks.filter { blk ->
                    blk !is DocxParagraphBlock || blk.plainText().isNotBlank() || blk.runs.any { it.image != null }
                  }
                  if (nonBlankBlocks.isEmpty()) {
                    Text(text = " ", fontSize = (11f * zoomFactor).coerceIn(9f, 22f).sp)
                  } else {
                    nonBlankBlocks.forEach { innerBlock ->
                      DocxFallbackBlockItem(
                        block = innerBlock,
                        mediaCacheDirPath = mediaCacheDirPath,
                        zoomFactor = (zoomFactor * 0.92f).coerceIn(0.6f, 2.0f),
                        isDarkTheme = isDarkTheme,
                        defaultTextColor = cellTextColor,
                        dividerColor = dividerColor,
                        queryLower = queryLower,
                        isActiveSearchBlock = isActiveSearchBlock,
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

private fun parseDocxHexColor(hex: String, fallback: Color): Color =
  runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(fallback)

private fun isVeryDarkColor(c: Color): Boolean {
  val luma = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
  return luma < 0.22f
}
