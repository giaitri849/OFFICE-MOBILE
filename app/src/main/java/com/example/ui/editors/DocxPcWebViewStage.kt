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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.util.DocxBlock
import com.example.data.util.DocxParagraphBlock
import com.example.data.util.DocxPcDocument
import com.example.data.util.DocxPcHtmlRenderer
import com.example.data.util.DocxTableBlock
import com.example.ui.components.WebViewSafety
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

private class DocxJsBridge(
  private val onZoomChangedCb: (percent: Int, mode: String) -> Unit,
  private val onSearchStatusCb: (current: Int, total: Int) -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onZoomChanged(percent: Int, mode: String) {
    mainHandler.post { onZoomChangedCb(percent, mode) }
  }

  @JavascriptInterface
  fun onSearchStatus(current: Int, total: Int) {
    mainHandler.post { onSearchStatusCb(current, total) }
  }
}

/**
 * 100% offline Android WebView stage for PC-Layout & Mobile-Reflow Word (.docx) rendering.
 * - Serves HTML & extracted local media files through shouldInterceptRequest (zero Binder IPC blowup,
 *   zero Base64 bloat, strict 403 block on external URLs/CDNs).
 * - Uses WebViewSafety software compositing & crash recovery to prevent Chromium renderer crashes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DocxPcWebViewStage(
  doc: DocxPcDocument,
  isDarkTheme: Boolean,
  viewMode: String, // "print" | "reflow"
  zoomInSignal: Int,
  zoomOutSignal: Int,
  resetZoomSignal: Int,
  searchQuery: String,
  searchNextSignal: Int,
  searchPrevSignal: Int,
  jumpHeadingSignal: Pair<Int, String>,
  modifier: Modifier = Modifier,
  onZoomChanged: (percent: Int, mode: String) -> Unit,
  onSearchStatus: (current: Int, total: Int) -> Unit,
) {
  val context = LocalContext.current
  val latestZoomChanged by rememberUpdatedState(onZoomChanged)
  val latestSearchStatus by rememberUpdatedState(onSearchStatus)
  val latestViewMode by rememberUpdatedState(viewMode)
  val latestSearchQuery by rememberUpdatedState(searchQuery)

  val htmlContent = remember(doc, isDarkTheme) {
    DocxPcHtmlRenderer.renderDocumentHtml(
      doc = doc,
      isDarkTheme = isDarkTheme,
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
  var useNativeFallback by remember(doc.title) {
    mutableStateOf(WebViewSafety.shouldPreferNativeFallback())
  }
  var hadNonEmptySearch by remember(doc.title) { mutableStateOf(false) }

  if (useNativeFallback) {
    DocxNativeComposeFallbackView(
      doc = doc,
      searchQuery = searchQuery,
      jumpHeadingSignal = jumpHeadingSignal,
      modifier = modifier,
    )
    return
  }

  LaunchedEffect(viewMode) {
    val quoted = JSONObject.quote(viewMode)
    runCatching {
      webViewRef?.evaluateJavascript("window.setViewMode && window.setViewMode($quoted);", null)
    }
  }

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

  val stageBgColor = remember(isDarkTheme, viewMode) {
    if (viewMode == "reflow") {
      if (isDarkTheme) AndroidColor.parseColor("#0F172A") else AndroidColor.WHITE
    } else {
      if (isDarkTheme) AndroidColor.parseColor("#1E293B") else AndroidColor.parseColor("#E2E8F0")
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
              onZoomChangedCb = { pct, mode -> latestZoomChanged(pct, mode) },
              onSearchStatusCb = { cur, tot -> latestSearchStatus(cur, tot) },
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
              val modeQuoted = JSONObject.quote(latestViewMode)
              runCatching {
                view?.evaluateJavascript("window.setViewMode && window.setViewMode($modeQuoted);", null)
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

/**
 * Pure-Compose fallback renderer used only if the Chromium WebView renderer repeatedly crashes.
 */
@Composable
private fun DocxNativeComposeFallbackView(
  doc: DocxPcDocument,
  searchQuery: String,
  jumpHeadingSignal: Pair<Int, String>,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  val qLower = searchQuery.trim().lowercase(Locale.getDefault())

  LaunchedEffect(jumpHeadingSignal) {
    val (sig, anchorId) = jumpHeadingSignal
    if (sig > 0 && anchorId.isNotBlank()) {
      val idx = doc.blocks.indexOfFirst { it.id == anchorId }
      if (idx >= 0) {
        listState.animateScrollToItem(idx)
      }
    }
  }

  LazyColumn(
    state = listState,
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (doc.headers.isNotEmpty()) {
      item(key = "fallback_header") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          doc.headers.forEach { block ->
            if (block is DocxParagraphBlock) {
              Text(
                text = block.plainText(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        }
      }
    }

    items(doc.blocks, key = { it.id }) { block ->
      DocxFallbackBlockItem(block = block, queryLower = qLower)
    }

    if (doc.footers.isNotEmpty()) {
      item(key = "fallback_footer") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
          doc.footers.forEach { block ->
            if (block is DocxParagraphBlock) {
              Text(
                text = block.plainText(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
  queryLower: String,
) {
  when (block) {
    is DocxParagraphBlock -> {
      val text = block.plainText()
      if (text.isBlank()) return
      val isHit = queryLower.isNotEmpty() && text.lowercase(Locale.getDefault()).contains(queryLower)
      val firstRun = block.runs.firstOrNull { it.text.isNotBlank() }
      val fontSize = when (block.headingLevel) {
        1 -> 20.sp
        2 -> 17.sp
        3 -> 15.sp
        else -> (firstRun?.fontSizePt ?: 13f).coerceIn(11f, 24f).sp
      }
      val align = when (block.alignment) {
        "center" -> TextAlign.Center
        "right" -> TextAlign.End
        "justify" -> TextAlign.Justify
        else -> TextAlign.Start
      }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(if (isHit) Color(0xFFFEF08A) else Color.Transparent, RoundedCornerShape(4.dp))
          .padding(horizontal = if (isHit) 4.dp else 0.dp, vertical = 2.dp),
      ) {
        Text(
          text = text,
          fontSize = fontSize,
          fontFamily = FontFamily.Serif,
          fontWeight = if (block.headingLevel > 0 || firstRun?.isBold == true) FontWeight.Bold else FontWeight.Normal,
          fontStyle = if (firstRun?.isItalic == true) FontStyle.Italic else FontStyle.Normal,
          color = if (isHit) Color(0xFF111827) else MaterialTheme.colorScheme.onSurface,
          textAlign = align,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
    is DocxTableBlock -> {
      val hScroll = rememberScrollState()
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(hScroll),
      ) {
        block.rows.forEach { row ->
          Row {
            row.cells.forEach { cell ->
              val cellText = cell.blocks.joinToString("\n") { b ->
                if (b is DocxParagraphBlock) b.plainText() else ""
              }.trim()
              Surface(
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.width((120 * cell.colSpan).dp),
              ) {
                Text(
                  text = cellText.ifBlank { " " },
                  fontSize = 12.sp,
                  fontFamily = FontFamily.Serif,
                  modifier = Modifier.padding(6.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
