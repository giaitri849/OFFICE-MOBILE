package com.example.ui.editors

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import com.example.data.util.XlsxPcHtmlRenderer
import com.example.data.util.XlsxPcParser
import com.example.data.util.XlsxWorkbookDocument
import com.example.data.util.XlsxWorksheet
import com.example.ui.components.WebViewSafety
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicReference

private const val XLSX_LOCAL_PAGE_URL = "${XlsxPcHtmlRenderer.LOCAL_BASE_URL}sheet.html"

private class XlsxJsBridge(
  private val onCellSelectedCb: (address: String, formula: String, displayText: String) -> Unit,
  private val onZoomChangedCb: (Float) -> Unit,
  private val onLoadMoreRowsCb: () -> Unit,
  private val onSearchStatusCb: (current: Int, total: Int) -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onCellSelected(address: String, formula: String, displayText: String) {
    mainHandler.post { onCellSelectedCb(address, formula, displayText) }
  }

  @JavascriptInterface
  fun onZoomChanged(scale: Float) {
    mainHandler.post { onZoomChangedCb(scale) }
  }

  @JavascriptInterface
  fun onLoadMoreRows() {
    mainHandler.post { onLoadMoreRowsCb() }
  }

  @JavascriptInterface
  fun onSearchStatus(current: Int, total: Int) {
    mainHandler.post { onSearchStatusCb(current, total) }
  }
}

/**
 * 100% offline Android WebView grid stage for PC-layout Excel (.xlsx) viewing.
 * Serves HTML directly through shouldInterceptRequest (avoiding Binder/IPC URL-size limits),
 * blocks all external network/CDN requests, and auto-recovers cleanly from Chromium renderer crashes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun XlsxPcWebViewStage(
  workbook: XlsxWorkbookDocument,
  sheet: XlsxWorksheet,
  visibleRowLimit: Int,
  isDarkTheme: Boolean,
  searchQuery: String,
  searchNextSignal: Int,
  searchPrevSignal: Int,
  resetZoomSignal: Int,
  modifier: Modifier = Modifier,
  onCellSelected: (address: String, formula: String, displayText: String) -> Unit,
  onZoomChanged: (Float) -> Unit,
  onLoadMoreRows: () -> Unit,
  onSearchStatus: (current: Int, total: Int) -> Unit,
) {
  val context = LocalContext.current
  val latestCellSelected by rememberUpdatedState(onCellSelected)
  val latestZoomChanged by rememberUpdatedState(onZoomChanged)
  val latestLoadMore by rememberUpdatedState(onLoadMoreRows)
  val latestSearchStatus by rememberUpdatedState(onSearchStatus)
  val latestSearchQuery by rememberUpdatedState(searchQuery)

  val htmlContent = remember(workbook, sheet, visibleRowLimit, isDarkTheme) {
    XlsxPcHtmlRenderer.renderWorksheetHtml(
      workbook = workbook,
      sheet = sheet,
      visibleRowLimit = visibleRowLimit,
      isDarkTheme = isDarkTheme,
    )
  }
  val htmlRef = remember { AtomicReference(htmlContent) }
  htmlRef.set(htmlContent)

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var webViewInstanceKey by remember(workbook.title) { mutableIntStateOf(0) }
  var useSoftwareLayer by remember(workbook.title) {
    mutableStateOf(WebViewSafety.shouldUseSoftwareLayer(context))
  }
  var useNativeFallback by remember(workbook.title) {
    mutableStateOf(WebViewSafety.shouldPreferNativeFallback())
  }
  var hadNonEmptySearch by remember(workbook.title) { mutableStateOf(false) }

  if (useNativeFallback) {
    XlsxNativeComposeFallbackGrid(
      workbook = workbook,
      sheet = sheet,
      visibleRowLimit = visibleRowLimit,
      searchQuery = searchQuery,
      modifier = modifier,
      onCellSelected = latestCellSelected,
      onLoadMoreRows = latestLoadMore,
    )
    return
  }

  LaunchedEffect(resetZoomSignal) {
    if (resetZoomSignal > 0) {
      runCatching {
        webViewRef?.evaluateJavascript("window.resetExcelZoom && window.resetExcelZoom();", null)
      }
    }
  }

  LaunchedEffect(searchQuery, htmlContent) {
    if (searchQuery.isNotBlank() || hadNonEmptySearch) {
      hadNonEmptySearch = searchQuery.isNotBlank()
      val quoted = JSONObject.quote(searchQuery)
      runCatching {
        webViewRef?.evaluateJavascript("window.searchSheet && window.searchSheet($quoted);", null)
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
          setBackgroundColor(if (isDarkTheme) AndroidColor.parseColor("#0F172A") else AndroidColor.WHITE)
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
            XlsxJsBridge(
              onCellSelectedCb = { addr, f, disp -> latestCellSelected(addr, f, disp) },
              onZoomChangedCb = { latestZoomChanged(it) },
              onLoadMoreRowsCb = { latestLoadMore() },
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
              if (url.startsWith(XLSX_LOCAL_PAGE_URL)) {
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
              if (url == XlsxPcHtmlRenderer.LOCAL_BASE_URL || url.startsWith("data:") || url == "about:blank") {
                return null
              }
              if (url.startsWith(XlsxPcHtmlRenderer.LOCAL_BASE_URL)) {
                return WebResourceResponse("text/plain", "UTF-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
              }
              // Strict 100% offline guard: block all external URLs/CDNs
              return WebResourceResponse("text/plain", "UTF-8", 403, "Offline Only", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              if (latestSearchQuery.isNotBlank()) {
                val quoted = JSONObject.quote(latestSearchQuery)
                runCatching {
                  view?.evaluateJavascript("window.searchSheet && window.searchSheet($quoted);", null)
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
          loadUrl("$XLSX_LOCAL_PAGE_URL?v=${htmlContent.hashCode()}")
        }
      },
      update = { wv ->
        if (wv.tag != htmlContent) {
          wv.tag = htmlContent
          wv.setBackgroundColor(if (isDarkTheme) AndroidColor.parseColor("#0F172A") else AndroidColor.WHITE)
          wv.loadUrl("$XLSX_LOCAL_PAGE_URL?v=${htmlContent.hashCode()}")
        }
      },
      onRelease = { wv ->
        if (webViewRef === wv) webViewRef = null
        WebViewSafety.safeDestroyWebView(wv, jsBridgeName = "AndroidBridge", rendererAlreadyGone = false)
      },
    )
  }
}

/**
 * Pure-Compose PC-grid fallback used only if WebView renderer repeatedly crashes.
 */
@Composable
private fun XlsxNativeComposeFallbackGrid(
  workbook: XlsxWorkbookDocument,
  sheet: XlsxWorksheet,
  visibleRowLimit: Int,
  searchQuery: String,
  modifier: Modifier = Modifier,
  onCellSelected: (address: String, formula: String, displayText: String) -> Unit,
  onLoadMoreRows: () -> Unit,
) {
  val rowsToRender = visibleRowLimit.coerceIn(1, sheet.rowCount.coerceAtLeast(1))
  val colsToRender = sheet.colCount.coerceIn(1, 64)
  val hScroll = rememberScrollState()
  var selectedAddr by remember(sheet.sheetIndex) { mutableStateOf("A1") }
  val qLower = searchQuery.trim().lowercase()

  Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
    // Sticky column header row
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(hScroll)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
      Box(
        modifier = Modifier
          .width(44.dp)
          .height(28.dp)
          .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
      )
      for (c in 0 until colsToRender) {
        val wDp = ((sheet.colWidthsPx[c] ?: sheet.defaultColWidthPx) * 0.9f).coerceIn(52f, 240f).dp
        Box(
          modifier = Modifier
            .width(wDp)
            .height(28.dp)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = XlsxPcParser.colIndexToLetters(c),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
      items(rowsToRender) { r ->
        val rowMap = sheet.cellsByRow[r]
        val rowH = ((sheet.rowHeightsPx[r] ?: sheet.defaultRowHeightPx) * 1.1f).coerceIn(26f, 120f).dp
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(hScroll),
        ) {
          Box(
            modifier = Modifier
              .width(44.dp)
              .height(rowH)
              .background(MaterialTheme.colorScheme.surfaceContainerHigh)
              .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            contentAlignment = Alignment.Center,
          ) {
            Text(text = "${r + 1}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          for (c in 0 until colsToRender) {
            val cell = rowMap?.get(c)
            val style = cell?.let { workbook.styles.getOrNull(it.styleIndex) }
            val wDp = ((sheet.colWidthsPx[c] ?: sheet.defaultColWidthPx) * 0.9f).coerceIn(52f, 240f).dp
            val addr = cell?.address ?: "${XlsxPcParser.colIndexToLetters(c)}${r + 1}"
            val disp = cell?.displayText.orEmpty()
            val isMatch = qLower.isNotEmpty() && disp.lowercase().contains(qLower)
            val isSel = selectedAddr == addr
            val cellBg = when {
              isMatch -> Color(0xFFFEF08A)
              style?.fillColorHex != null -> parseXlsxHexColor(style.fillColorHex, Color.White)
              else -> MaterialTheme.colorScheme.surface
            }
            val textCol = when {
              isMatch -> Color(0xFF111827)
              style != null && style.textColorHex != "#111827" -> parseXlsxHexColor(style.textColorHex, MaterialTheme.colorScheme.onSurface)
              style?.fillColorHex != null -> Color(0xFF111827)
              else -> MaterialTheme.colorScheme.onSurface
            }

            Box(
              modifier = Modifier
                .width(wDp)
                .height(rowH)
                .background(cellBg)
                .border(
                  width = if (isSel) 2.dp else 0.5.dp,
                  color = if (isSel) Color(0xFF185C37) else MaterialTheme.colorScheme.outlineVariant,
                )
                .clickable {
                  selectedAddr = addr
                  onCellSelected(addr, cell?.formula.orEmpty(), disp)
                }
                .padding(horizontal = 4.dp, vertical = 2.dp),
              contentAlignment = if (cell?.isNumeric == true || style?.horizontalAlign == "right") {
                Alignment.CenterEnd
              } else if (style?.horizontalAlign == "center") {
                Alignment.Center
              } else {
                Alignment.CenterStart
              },
            ) {
              Text(
                text = disp,
                fontSize = 12.sp,
                color = textCol,
                fontWeight = if (style?.isBold == true) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (style?.isItalic == true) FontStyle.Italic else FontStyle.Normal,
                textAlign = if (cell?.isNumeric == true) TextAlign.End else TextAlign.Start,
                maxLines = if (style?.wrapText == true) 3 else 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      if (rowsToRender < sheet.rowCount) {
        item {
          Box(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            contentAlignment = Alignment.Center,
          ) {
            Button(
              onClick = onLoadMoreRows,
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF185C37)),
            ) {
              Text("Tải thêm ${minOf(XlsxPcHtmlRenderer.ROW_CHUNK_SIZE, sheet.rowCount - rowsToRender)} dòng ($rowsToRender / ${sheet.rowCount})")
            }
          }
        }
      }
    }
  }
}

private fun parseXlsxHexColor(hex: String, fallback: Color): Color =
  runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(fallback)
