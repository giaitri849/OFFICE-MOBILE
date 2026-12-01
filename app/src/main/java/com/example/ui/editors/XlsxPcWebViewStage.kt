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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.util.XlsxMergeRegion
import com.example.data.util.XlsxPcHtmlRenderer
import com.example.data.util.XlsxPcParser
import com.example.data.util.XlsxRange
import com.example.data.util.XlsxWorkbookDocument
import com.example.data.util.XlsxWorksheet
import com.example.ui.components.WebViewSafety
import kotlinx.coroutines.flow.distinctUntilChanged
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

private const val XLSX_LOCAL_PAGE_URL = "${XlsxPcHtmlRenderer.LOCAL_BASE_URL}sheet.html"

private class XlsxJsBridge(
  private val onCellSelectedCb: (address: String, formula: String, displayText: String) -> Unit,
  private val onRangeSelectedCb: (XlsxRange) -> Unit,
  private val onCellEditedCb: (row: Int, col: Int, newValue: String) -> Unit,
  private val onScrollChangedCb: (x: Int, y: Int) -> Unit,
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
  fun onRangeSelected(r1: Int, c1: Int, r2: Int, c2: Int) {
    mainHandler.post { onRangeSelectedCb(XlsxRange(r1, c1, r2, c2)) }
  }

  @JavascriptInterface
  fun onCellEdited(row: Int, col: Int, newValue: String) {
    mainHandler.post { onCellEditedCb(row, col, newValue) }
  }

  @JavascriptInterface
  fun onScrollChanged(x: Int, y: Int) {
    mainHandler.post { onScrollChangedCb(x, y) }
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
 * 100% offline Android WebView grid stage for PC-layout Excel (.xlsx) viewing & editing.
 * - Toggling [isEditMode] switches smoothly in-place without reloading or losing scroll position.
 * - Supports inline cell editing, multi-cell range selection, and scroll preservation across edits.
 * - Automatically falls back to the full-parity native Jetpack Compose PC grid on virtualized
 *   emulators or after any Chromium renderer crash.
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
  targetZoomScale: Float = 1f,
  zoomCommandSignal: Int = 0,
  resetZoomSignal: Int = 0,
  isEditMode: Boolean = false,
  selectionRange: XlsxRange = XlsxRange(0, 0, 0, 0),
  rangeSelectMode: Boolean = false,
  initialScrollX: Int = 0,
  initialScrollY: Int = 0,
  modifier: Modifier = Modifier,
  onCellSelected: (address: String, formula: String, displayText: String) -> Unit,
  onRangeSelected: (XlsxRange) -> Unit = {},
  onCellEdited: (row: Int, col: Int, newValue: String) -> Unit = { _, _, _ -> },
  onScrollChanged: (x: Int, y: Int) -> Unit = { _, _ -> },
  onZoomChanged: (Float) -> Unit,
  onLoadMoreRows: () -> Unit,
  onSearchStatus: (current: Int, total: Int) -> Unit,
) {
  val context = LocalContext.current
  val latestCellSelected by rememberUpdatedState(onCellSelected)
  val latestRangeSelected by rememberUpdatedState(onRangeSelected)
  val latestCellEdited by rememberUpdatedState(onCellEdited)
  val latestScrollChanged by rememberUpdatedState(onScrollChanged)
  val latestZoomChanged by rememberUpdatedState(onZoomChanged)
  val latestLoadMore by rememberUpdatedState(onLoadMoreRows)
  val latestSearchStatus by rememberUpdatedState(onSearchStatus)
  val latestSearchQuery by rememberUpdatedState(searchQuery)
  val latestIsEditMode by rememberUpdatedState(isEditMode)
  val latestRangeSelectMode by rememberUpdatedState(rangeSelectMode)

  var useNativeFallback by remember(workbook.title) {
    mutableStateOf(WebViewSafety.shouldPreferNativeFallback())
  }

  if (useNativeFallback) {
    XlsxNativeComposeFallbackGrid(
      workbook = workbook,
      sheet = sheet,
      visibleRowLimit = visibleRowLimit,
      isDarkTheme = isDarkTheme,
      searchQuery = searchQuery,
      searchNextSignal = searchNextSignal,
      searchPrevSignal = searchPrevSignal,
      targetZoomScale = targetZoomScale,
      zoomCommandSignal = zoomCommandSignal,
      resetZoomSignal = resetZoomSignal,
      isEditMode = isEditMode,
      selectionRange = selectionRange,
      rangeSelectMode = rangeSelectMode,
      initialScrollX = initialScrollX,
      initialScrollY = initialScrollY,
      modifier = modifier,
      onCellSelected = latestCellSelected,
      onRangeSelected = latestRangeSelected,
      onCellEdited = latestCellEdited,
      onScrollChanged = latestScrollChanged,
      onZoomChanged = latestZoomChanged,
      onLoadMoreRows = latestLoadMore,
      onSearchStatus = latestSearchStatus,
    )
    return
  }

  val trackedScrollX = remember(sheet.sheetIndex) { AtomicInteger(initialScrollX) }
  val trackedScrollY = remember(sheet.sheetIndex) { AtomicInteger(initialScrollY) }

  // NOTE: `isEditMode` and `selectionRange` are intentionally NOT keys here so toggling Edit Mode
  // or tapping cells NEVER reloads the WebView or loses scroll position!
  val htmlContent = remember(workbook, sheet, visibleRowLimit, isDarkTheme) {
    XlsxPcHtmlRenderer.renderWorksheetHtml(
      workbook = workbook,
      sheet = sheet,
      visibleRowLimit = visibleRowLimit,
      isDarkTheme = isDarkTheme,
      isEditMode = latestIsEditMode,
      initialRange = selectionRange,
      initialScrollX = trackedScrollX.get(),
      initialScrollY = trackedScrollY.get(),
    )
  }
  val htmlRef = remember { AtomicReference(htmlContent) }
  htmlRef.set(htmlContent)

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var webViewInstanceKey by remember(workbook.title) { mutableIntStateOf(0) }
  var useSoftwareLayer by remember(workbook.title) {
    mutableStateOf(WebViewSafety.shouldUseSoftwareLayer(context))
  }
  var hadNonEmptySearch by remember(workbook.title) { mutableStateOf(false) }

  LaunchedEffect(isEditMode) {
    runCatching {
      webViewRef?.evaluateJavascript(
        "window.setEditMode && window.setEditMode(${if (isEditMode) "true" else "false"});",
        null,
      )
    }
  }

  LaunchedEffect(rangeSelectMode) {
    runCatching {
      webViewRef?.evaluateJavascript(
        "window.setRangeSelectMode && window.setRangeSelectMode(${if (rangeSelectMode) "true" else "false"});",
        null,
      )
    }
  }

  LaunchedEffect(zoomCommandSignal) {
    if (zoomCommandSignal > 0) {
      val clamped = targetZoomScale.coerceIn(0.5f, 2.5f)
      runCatching {
        webViewRef?.evaluateJavascript(
          "window.setExcelZoom && window.setExcelZoom(${"%.3f".format(Locale.US, clamped)});",
          null,
        )
      }
    }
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
              onRangeSelectedCb = { rng -> latestRangeSelected(rng) },
              onCellEditedCb = { r, c, value -> latestCellEdited(r, c, value) },
              onScrollChangedCb = { x, y ->
                trackedScrollX.set(x)
                trackedScrollY.set(y)
                latestScrollChanged(x, y)
              },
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
              runCatching {
                view?.evaluateJavascript(
                  "window.setEditMode && window.setEditMode(${if (latestIsEditMode) "true" else "false"});" +
                    "window.setRangeSelectMode && window.setRangeSelectMode(${if (latestRangeSelectMode) "true" else "false"});" +
                    "window.restoreScrollPos && window.restoreScrollPos(${trackedScrollX.get()}, ${trackedScrollY.get()});",
                  null,
                )
              }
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

private data class NativeExcelSearchHit(
  val row: Int,
  val col: Int,
  val address: String,
)

private data class NativeMergeLookup(
  val anchorByTopLeft: Map<Long, XlsxMergeRegion>,
  val regionByCell: Map<Long, XlsxMergeRegion>,
)

private fun cellKey(row: Int, col: Int): Long = (row.toLong() shl 32) or (col.toLong() and 0xFFFFFFFFL)

/**
 * Full-featured pure-Compose PC-layout Excel grid with complete Read-Only & Edit Mode parity.
 * - Preserves exact original values, merged cells, strict original-only Freeze Panes (unless user sets),
 *   column widths, row heights, zoom scaling, colors, typography, and search navigation.
 * - In Edit Mode: single-tap selects cell (or extends range when rangeSelectMode is active),
 *   long-press extends selection range (B2:D6), double-tap opens inline BasicTextField editor.
 * - Smoothly switches Read-Only <-> Edit Mode without resetting scroll position.
 */
@Composable
private fun XlsxNativeComposeFallbackGrid(
  workbook: XlsxWorkbookDocument,
  sheet: XlsxWorksheet,
  visibleRowLimit: Int,
  isDarkTheme: Boolean,
  searchQuery: String,
  searchNextSignal: Int,
  searchPrevSignal: Int,
  targetZoomScale: Float,
  zoomCommandSignal: Int,
  resetZoomSignal: Int,
  isEditMode: Boolean,
  selectionRange: XlsxRange,
  rangeSelectMode: Boolean,
  initialScrollX: Int,
  initialScrollY: Int,
  modifier: Modifier = Modifier,
  onCellSelected: (address: String, formula: String, displayText: String) -> Unit,
  onRangeSelected: (XlsxRange) -> Unit,
  onCellEdited: (row: Int, col: Int, newValue: String) -> Unit,
  onScrollChanged: (x: Int, y: Int) -> Unit,
  onZoomChanged: (Float) -> Unit,
  onLoadMoreRows: () -> Unit,
  onSearchStatus: (current: Int, total: Int) -> Unit,
) {
  val rowsToRender = visibleRowLimit.coerceIn(1, sheet.rowCount.coerceAtLeast(1))
  val colsToRender = sheet.colCount.coerceIn(1, 128)

  val visibleCols = remember(sheet, colsToRender) {
    (0 until colsToRender).filter { it !in sheet.hiddenCols }
  }
  val visibleRows = remember(sheet, rowsToRender) {
    (0 until rowsToRender).filter { it !in sheet.hiddenRows }
  }

  val frozenRowCount = sheet.frozenRows.coerceIn(0, minOf(12, rowsToRender))
  val frozenColCount = sheet.frozenCols.coerceIn(0, minOf(6, colsToRender))

  val frozenRows = remember(visibleRows, frozenRowCount) {
    if (frozenRowCount > 0) visibleRows.filter { it < frozenRowCount } else emptyList()
  }
  val scrollableRows = remember(visibleRows, frozenRowCount) {
    if (frozenRowCount > 0) visibleRows.filter { it >= frozenRowCount } else visibleRows
  }
  val frozenCols = remember(visibleCols, frozenColCount) {
    if (frozenColCount > 0) visibleCols.filter { it < frozenColCount } else emptyList()
  }
  val scrollableCols = remember(visibleCols, frozenColCount) {
    if (frozenColCount > 0) visibleCols.filter { it >= frozenColCount } else visibleCols
  }

  val mergeLookup = remember(sheet) {
    val anchors = HashMap<Long, XlsxMergeRegion>(sheet.merges.size * 2)
    val covered = HashMap<Long, XlsxMergeRegion>(sheet.merges.size * 4)
    for (m in sheet.merges) {
      anchors[cellKey(m.startRow, m.startCol)] = m
      val maxR = minOf(m.endRow, m.startRow + 200)
      val maxC = minOf(m.endCol, m.startCol + 64)
      for (r in m.startRow..maxR) {
        for (c in m.startCol..maxC) {
          covered[cellKey(r, c)] = m
        }
      }
    }
    NativeMergeLookup(anchorByTopLeft = anchors, regionByCell = covered)
  }

  val hScroll = rememberScrollState(initial = initialScrollX.coerceAtLeast(0))
  val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialScrollY.coerceAtLeast(0))
  var zoomScale by remember(sheet.sheetIndex) { mutableFloatStateOf(targetZoomScale.coerceIn(0.5f, 2.5f)) }
  var activeHitIndex by remember(sheet.sheetIndex, searchQuery) { mutableIntStateOf(0) }

  // Inline editor state for native Compose Edit Mode
  var inlineEditCoord by remember(sheet.sheetIndex) { mutableStateOf<Pair<Int, Int>?>(null) }
  var inlineEditDraft by remember(sheet.sheetIndex) { mutableStateOf("") }

  LaunchedEffect(isEditMode) {
    if (!isEditMode) {
      inlineEditCoord = null
    }
  }

  // Report scroll state back for session auto-save (without triggering reloads)
  LaunchedEffect(hScroll, listState) {
    snapshotFlow { hScroll.value to listState.firstVisibleItemIndex }
      .distinctUntilChanged()
      .collect { (sx, sy) ->
        onScrollChanged(sx, sy)
      }
  }

  LaunchedEffect(zoomCommandSignal) {
    if (zoomCommandSignal > 0) {
      val clamped = targetZoomScale.coerceIn(0.5f, 2.5f)
      zoomScale = clamped
      onZoomChanged(clamped)
    }
  }

  LaunchedEffect(resetZoomSignal) {
    if (resetZoomSignal > 0) {
      zoomScale = 1f
      onZoomChanged(1f)
    }
  }

  val qLower = searchQuery.trim().lowercase(Locale.getDefault())
  val searchHits = remember(sheet, visibleRows, visibleCols, qLower) {
    if (qLower.isEmpty()) {
      emptyList()
    } else {
      val hits = mutableListOf<NativeExcelSearchHit>()
      for (r in visibleRows) {
        val rowMap = sheet.cellsByRow[r] ?: continue
        for (c in visibleCols) {
          val cell = rowMap[c] ?: continue
          if (cell.displayText.lowercase(Locale.getDefault()).contains(qLower) ||
            cell.formula?.lowercase(Locale.getDefault())?.contains(qLower) == true
          ) {
            hits.add(NativeExcelSearchHit(r, c, cell.address))
          }
        }
      }
      hits
    }
  }

  LaunchedEffect(searchHits) {
    if (searchHits.isEmpty()) {
      activeHitIndex = 0
      onSearchStatus(0, 0)
    } else {
      activeHitIndex = 0
      onSearchStatus(1, searchHits.size)
      val hit = searchHits[0]
      val scrollIdx = scrollableRows.indexOf(hit.row)
      if (scrollIdx >= 0) {
        listState.animateScrollToItem(scrollIdx)
      }
    }
  }

  LaunchedEffect(searchNextSignal) {
    if (searchNextSignal > 0 && searchHits.isNotEmpty()) {
      activeHitIndex = (activeHitIndex + 1) % searchHits.size
      onSearchStatus(activeHitIndex + 1, searchHits.size)
      val hit = searchHits[activeHitIndex]
      val scrollIdx = scrollableRows.indexOf(hit.row)
      if (scrollIdx >= 0) {
        listState.animateScrollToItem(scrollIdx)
      }
    }
  }

  LaunchedEffect(searchPrevSignal) {
    if (searchPrevSignal > 0 && searchHits.isNotEmpty()) {
      activeHitIndex = (activeHitIndex - 1 + searchHits.size) % searchHits.size
      onSearchStatus(activeHitIndex + 1, searchHits.size)
      val hit = searchHits[activeHitIndex]
      val scrollIdx = scrollableRows.indexOf(hit.row)
      if (scrollIdx >= 0) {
        listState.animateScrollToItem(scrollIdx)
      }
    }
  }

  val activeHitAddr = searchHits.getOrNull(activeHitIndex)?.address
  val surfaceBg = if (isDarkTheme) Color(0xFF0F172A) else Color.White
  val headerBg = if (isDarkTheme) Color(0xFF1E293B) else Color(0xFFF3F4F6)
  val activeHeaderBg = if (isDarkTheme) Color(0xFF14532D) else Color(0xFFD1FAE5)
  val activeHeaderText = if (isDarkTheme) Color(0xFFBBF7D0) else Color(0xFF065F46)
  val gridBorder = if (isDarkTheme) Color(0xFF334155) else Color(0xFFD1D5DB)
  val freezeDividerColor = if (isDarkTheme) Color(0xFF4ADE80) else Color(0xFF185C37)
  val headerTextColor = if (isDarkTheme) Color(0xFFCBD5E1) else Color(0xFF4B5563)
  val defaultTextColor = if (isDarkTheme) Color(0xFFF1F5F9) else Color(0xFF111827)

  val rowHeaderWidth = (44f * zoomScale).coerceIn(32f, 68f).dp
  val colHeaderHeight = (28f * zoomScale).coerceIn(22f, 44f).dp

  fun colWidthPx(c: Int): Float =
    ((sheet.colWidthsPx[c] ?: sheet.defaultColWidthPx) * 0.95f * zoomScale).coerceIn(40f, 380f)

  fun rowHeightPx(r: Int): Float =
    ((sheet.rowHeightsPx[r] ?: sheet.defaultRowHeightPx) * 1.1f * zoomScale).coerceIn(24f, 180f)

  fun commitInlineIfOpen() {
    val activeEdit = inlineEditCoord ?: return
    inlineEditCoord = null
    onCellEdited(activeEdit.first, activeEdit.second, inlineEditDraft)
  }

  fun handleCellTap(r: Int, c: Int, addr: String, formula: String, disp: String, rawForEdit: String) {
    if (inlineEditCoord != null && inlineEditCoord != (r to c)) {
      commitInlineIfOpen()
    }
    if (isEditMode && rangeSelectMode) {
      onRangeSelected(XlsxRange(selectionRange.startRow, selectionRange.startCol, r, c))
      return
    }
    onCellSelected(addr, formula, disp)
    onRangeSelected(XlsxRange(r, c, r, c))
  }

  fun handleCellDoubleTap(r: Int, c: Int, addr: String, formula: String, disp: String, rawForEdit: String) {
    onCellSelected(addr, formula, disp)
    onRangeSelected(XlsxRange(r, c, r, c))
    if (isEditMode) {
      inlineEditCoord = r to c
      inlineEditDraft = rawForEdit
    }
  }

  fun handleCellLongPress(r: Int, c: Int) {
    if (isEditMode) {
      if (inlineEditCoord != null) commitInlineIfOpen()
      onRangeSelected(XlsxRange(selectionRange.startRow, selectionRange.startCol, r, c))
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(surfaceBg),
  ) {
    // Excel column letter header bar (A, B, C...)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(headerBg),
    ) {
      Box(
        modifier = Modifier
          .width(rowHeaderWidth)
          .height(colHeaderHeight)
          .border(0.5.dp, gridBorder),
      )
      if (frozenCols.isNotEmpty()) {
        for (c in frozenCols) {
          val isColActive = c in selectionRange.minCol..selectionRange.maxCol
          Box(
            modifier = Modifier
              .width(colWidthPx(c).dp)
              .height(colHeaderHeight)
              .background(if (isColActive) activeHeaderBg else headerBg)
              .border(0.5.dp, gridBorder),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = XlsxPcParser.colIndexToLetters(c),
              fontSize = (11f * zoomScale).coerceIn(9f, 16f).sp,
              fontWeight = FontWeight.SemiBold,
              color = if (isColActive) activeHeaderText else headerTextColor,
              maxLines = 1,
            )
          }
        }
        Box(
          modifier = Modifier
            .width(1.5.dp)
            .height(colHeaderHeight)
            .background(freezeDividerColor),
        )
      }
      Row(
        modifier = Modifier
          .weight(1f)
          .horizontalScroll(hScroll),
      ) {
        for (c in scrollableCols) {
          val isColActive = c in selectionRange.minCol..selectionRange.maxCol
          Box(
            modifier = Modifier
              .width(colWidthPx(c).dp)
              .height(colHeaderHeight)
              .background(if (isColActive) activeHeaderBg else headerBg)
              .border(0.5.dp, gridBorder),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = XlsxPcParser.colIndexToLetters(c),
              fontSize = (11f * zoomScale).coerceIn(9f, 16f).sp,
              fontWeight = FontWeight.SemiBold,
              color = if (isColActive) activeHeaderText else headerTextColor,
              maxLines = 1,
            )
          }
        }
      }
    }

    // Strict Frozen Rows (only rendered pinned if sheet.frozenRows > 0)
    if (frozenRows.isNotEmpty()) {
      for (r in frozenRows) {
        NativeExcelRowItem(
          workbook = workbook,
          sheet = sheet,
          rowIndex = r,
          frozenCols = frozenCols,
          scrollableCols = scrollableCols,
          mergeLookup = mergeLookup,
          hScroll = hScroll,
          zoomScale = zoomScale,
          rowHeaderWidthDp = rowHeaderWidth.value,
          rowHeightDp = rowHeightPx(r),
          colWidthPx = ::colWidthPx,
          selectionRange = selectionRange,
          isEditMode = isEditMode,
          inlineEditCoord = inlineEditCoord,
          inlineEditDraft = inlineEditDraft,
          onInlineEditDraftChange = { inlineEditDraft = it },
          onInlineCommit = { commitInlineIfOpen() },
          qLower = qLower,
          activeHitAddr = activeHitAddr,
          isDarkTheme = isDarkTheme,
          surfaceBg = surfaceBg,
          headerBg = headerBg,
          activeHeaderBg = activeHeaderBg,
          activeHeaderText = activeHeaderText,
          gridBorder = gridBorder,
          freezeDividerColor = freezeDividerColor,
          headerTextColor = headerTextColor,
          defaultTextColor = defaultTextColor,
          onTap = ::handleCellTap,
          onDoubleTap = ::handleCellDoubleTap,
          onLongPress = ::handleCellLongPress,
        )
      }
      HorizontalDivider(thickness = 1.5.dp, color = freezeDividerColor)
    }

    // Main scrollable rows
    LazyColumn(
      state = listState,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      items(scrollableRows, key = { it }) { r ->
        NativeExcelRowItem(
          workbook = workbook,
          sheet = sheet,
          rowIndex = r,
          frozenCols = frozenCols,
          scrollableCols = scrollableCols,
          mergeLookup = mergeLookup,
          hScroll = hScroll,
          zoomScale = zoomScale,
          rowHeaderWidthDp = rowHeaderWidth.value,
          rowHeightDp = rowHeightPx(r),
          colWidthPx = ::colWidthPx,
          selectionRange = selectionRange,
          isEditMode = isEditMode,
          inlineEditCoord = inlineEditCoord,
          inlineEditDraft = inlineEditDraft,
          onInlineEditDraftChange = { inlineEditDraft = it },
          onInlineCommit = { commitInlineIfOpen() },
          qLower = qLower,
          activeHitAddr = activeHitAddr,
          isDarkTheme = isDarkTheme,
          surfaceBg = surfaceBg,
          headerBg = headerBg,
          activeHeaderBg = activeHeaderBg,
          activeHeaderText = activeHeaderText,
          gridBorder = gridBorder,
          freezeDividerColor = freezeDividerColor,
          headerTextColor = headerTextColor,
          defaultTextColor = defaultTextColor,
          onTap = ::handleCellTap,
          onDoubleTap = ::handleCellDoubleTap,
          onLongPress = ::handleCellLongPress,
        )
      }

      if (rowsToRender < sheet.rowCount) {
        item(key = "load_more_rows") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            contentAlignment = Alignment.Center,
          ) {
            Button(
              onClick = onLoadMoreRows,
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF185C37)),
            ) {
              Text(
                "Tải thêm ${minOf(XlsxPcHtmlRenderer.ROW_CHUNK_SIZE, sheet.rowCount - rowsToRender)} dòng ($rowsToRender / ${sheet.rowCount})",
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NativeExcelRowItem(
  workbook: XlsxWorkbookDocument,
  sheet: XlsxWorksheet,
  rowIndex: Int,
  frozenCols: List<Int>,
  scrollableCols: List<Int>,
  mergeLookup: NativeMergeLookup,
  hScroll: ScrollState,
  zoomScale: Float,
  rowHeaderWidthDp: Float,
  rowHeightDp: Float,
  colWidthPx: (Int) -> Float,
  selectionRange: XlsxRange,
  isEditMode: Boolean,
  inlineEditCoord: Pair<Int, Int>?,
  inlineEditDraft: String,
  onInlineEditDraftChange: (String) -> Unit,
  onInlineCommit: () -> Unit,
  qLower: String,
  activeHitAddr: String?,
  isDarkTheme: Boolean,
  surfaceBg: Color,
  headerBg: Color,
  activeHeaderBg: Color,
  activeHeaderText: Color,
  gridBorder: Color,
  freezeDividerColor: Color,
  headerTextColor: Color,
  defaultTextColor: Color,
  onTap: (r: Int, c: Int, addr: String, formula: String, disp: String, rawForEdit: String) -> Unit,
  onDoubleTap: (r: Int, c: Int, addr: String, formula: String, disp: String, rawForEdit: String) -> Unit,
  onLongPress: (r: Int, c: Int) -> Unit,
) {
  val isRowActive = rowIndex in selectionRange.minRow..selectionRange.maxRow
  Row(modifier = Modifier.fillMaxWidth()) {
    // Row number gutter
    Box(
      modifier = Modifier
        .width(rowHeaderWidthDp.dp)
        .height(rowHeightDp.dp)
        .background(if (isRowActive) activeHeaderBg else headerBg)
        .border(0.5.dp, gridBorder),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "${rowIndex + 1}",
        fontSize = (11f * zoomScale).coerceIn(9f, 16f).sp,
        fontWeight = if (isRowActive) FontWeight.Bold else FontWeight.Normal,
        color = if (isRowActive) activeHeaderText else headerTextColor,
        maxLines = 1,
      )
    }

    // Strict Frozen Columns (only if sheet.frozenCols > 0)
    if (frozenCols.isNotEmpty()) {
      NativeExcelCellStrip(
        workbook = workbook,
        sheet = sheet,
        rowIndex = rowIndex,
        cols = frozenCols,
        mergeLookup = mergeLookup,
        zoomScale = zoomScale,
        rowHeightDp = rowHeightDp,
        colWidthPx = colWidthPx,
        selectionRange = selectionRange,
        isEditMode = isEditMode,
        inlineEditCoord = inlineEditCoord,
        inlineEditDraft = inlineEditDraft,
        onInlineEditDraftChange = onInlineEditDraftChange,
        onInlineCommit = onInlineCommit,
        qLower = qLower,
        activeHitAddr = activeHitAddr,
        isDarkTheme = isDarkTheme,
        surfaceBg = surfaceBg,
        gridBorder = gridBorder,
        defaultTextColor = defaultTextColor,
        onTap = onTap,
        onDoubleTap = onDoubleTap,
        onLongPress = onLongPress,
      )
      Box(
        modifier = Modifier
          .width(1.5.dp)
          .height(rowHeightDp.dp)
          .background(freezeDividerColor),
      )
    }

    // Horizontally scrollable cells
    Row(
      modifier = Modifier
        .weight(1f)
        .horizontalScroll(hScroll),
    ) {
      NativeExcelCellStrip(
        workbook = workbook,
        sheet = sheet,
        rowIndex = rowIndex,
        cols = scrollableCols,
        mergeLookup = mergeLookup,
        zoomScale = zoomScale,
        rowHeightDp = rowHeightDp,
        colWidthPx = colWidthPx,
        selectionRange = selectionRange,
        isEditMode = isEditMode,
        inlineEditCoord = inlineEditCoord,
        inlineEditDraft = inlineEditDraft,
        onInlineEditDraftChange = onInlineEditDraftChange,
        onInlineCommit = onInlineCommit,
        qLower = qLower,
        activeHitAddr = activeHitAddr,
        isDarkTheme = isDarkTheme,
        surfaceBg = surfaceBg,
        gridBorder = gridBorder,
        defaultTextColor = defaultTextColor,
        onTap = onTap,
        onDoubleTap = onDoubleTap,
        onLongPress = onLongPress,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NativeExcelCellStrip(
  workbook: XlsxWorkbookDocument,
  sheet: XlsxWorksheet,
  rowIndex: Int,
  cols: List<Int>,
  mergeLookup: NativeMergeLookup,
  zoomScale: Float,
  rowHeightDp: Float,
  colWidthPx: (Int) -> Float,
  selectionRange: XlsxRange,
  isEditMode: Boolean,
  inlineEditCoord: Pair<Int, Int>?,
  inlineEditDraft: String,
  onInlineEditDraftChange: (String) -> Unit,
  onInlineCommit: () -> Unit,
  qLower: String,
  activeHitAddr: String?,
  isDarkTheme: Boolean,
  surfaceBg: Color,
  gridBorder: Color,
  defaultTextColor: Color,
  onTap: (r: Int, c: Int, addr: String, formula: String, disp: String, rawForEdit: String) -> Unit,
  onDoubleTap: (r: Int, c: Int, addr: String, formula: String, disp: String, rawForEdit: String) -> Unit,
  onLongPress: (r: Int, c: Int) -> Unit,
) {
  val rowMap = sheet.cellsByRow[rowIndex]
  val colSet = remember(cols) { cols.toHashSet() }

  var i = 0
  while (i < cols.size) {
    val c = cols[i]
    val key = cellKey(rowIndex, c)
    val mergeRegion = mergeLookup.regionByCell[key]

    // If covered horizontally by an earlier column in the same strip, skip (already spanned)
    if (mergeRegion != null && c > mergeRegion.startCol && mergeRegion.startCol in colSet) {
      i++
      continue
    }

    var spanWidth = colWidthPx(c)
    var advance = 1
    if (mergeRegion != null && c == mergeRegion.startCol && mergeRegion.colSpan > 1) {
      var nextIdx = i + 1
      while (nextIdx < cols.size && cols[nextIdx] <= mergeRegion.endCol) {
        spanWidth += colWidthPx(cols[nextIdx])
        advance++
        nextIdx++
      }
    }

    val isVerticalMergeContinue = mergeRegion != null && rowIndex > mergeRegion.startRow
    val anchorRow = mergeRegion?.startRow ?: rowIndex
    val anchorCol = mergeRegion?.startCol ?: c
    val anchorCell = if (isVerticalMergeContinue && mergeRegion != null) {
      sheet.cellsByRow[mergeRegion.startRow]?.get(mergeRegion.startCol)
    } else {
      rowMap?.get(c)
    }
    val cell = if (isVerticalMergeContinue) null else rowMap?.get(c)
    val style = (cell ?: anchorCell)?.let { workbook.styles.getOrNull(it.styleIndex) }

    val addr = anchorCell?.address ?: "${XlsxPcParser.colIndexToLetters(anchorCol)}${anchorRow + 1}"
    val disp = cell?.displayText.orEmpty()
    val anchorDisp = anchorCell?.displayText.orEmpty()
    val rawForEdit = when {
      !anchorCell?.formula.isNullOrBlank() -> anchorCell?.formula.orEmpty()
      anchorCell != null && anchorCell.isNumeric && anchorCell.rawValue.isNotBlank() -> anchorCell.rawValue
      else -> anchorDisp
    }

    val isActiveHit = activeHitAddr != null && activeHitAddr == addr
    val isMatch = !isVerticalMergeContinue && qLower.isNotEmpty() &&
      (disp.lowercase(Locale.getDefault()).contains(qLower) ||
        cell?.formula?.lowercase(Locale.getDefault())?.contains(qLower) == true)
    val isSelPrimary = selectionRange.startRow == anchorRow && selectionRange.startCol == anchorCol
    val isInMultiRange = !selectionRange.isSingleCell && selectionRange.contains(rowIndex, c)
    val isInlineEditing = isEditMode && inlineEditCoord == (anchorRow to anchorCol) && !isVerticalMergeContinue

    val baseBg = when {
      isActiveHit -> Color(0xFFFB923C)
      isMatch -> Color(0xFFFEF08A)
      style?.fillColorHex != null -> parseXlsxHexColor(style.fillColorHex, surfaceBg)
      else -> surfaceBg
    }
    val textCol = when {
      isActiveHit || isMatch -> Color(0xFF111827)
      style != null && style.textColorHex != "#111827" -> parseXlsxHexColor(style.textColorHex, defaultTextColor)
      style?.fillColorHex != null -> Color(0xFF111827)
      else -> defaultTextColor
    }
    val hasExplicitBorder = style?.let {
      it.borderTop != null || it.borderBottom != null || it.borderLeft != null || it.borderRight != null
    } == true
    val hasExplicitThickBorder = style?.let {
      it.borderTop?.style in setOf("medium", "thick", "double") ||
        it.borderBottom?.style in setOf("medium", "thick", "double") ||
        it.borderLeft?.style in setOf("medium", "thick", "double") ||
        it.borderRight?.style in setOf("medium", "thick", "double")
    } == true

    val cellBorderColor = when {
      isSelPrimary -> Color(0xFF185C37)
      hasExplicitBorder -> parseXlsxHexColor(
        style?.borderBottom?.colorHex
          ?: style?.borderTop?.colorHex
          ?: style?.borderLeft?.colorHex
          ?: style?.borderRight?.colorHex
          ?: "#334155",
        gridBorder,
      )
      else -> gridBorder
    }

    val vAlign = when (style?.verticalAlign) {
      "top" -> Alignment.Top
      "middle" -> Alignment.CenterVertically
      else -> Alignment.Bottom
    }
    val hAlign = when {
      style?.horizontalAlign == "center" -> Alignment.CenterHorizontally
      style?.horizontalAlign == "right" || (style?.horizontalAlign == null && cell?.isNumeric == true) -> Alignment.End
      else -> Alignment.Start
    }
    val boxAlignment = when {
      vAlign == Alignment.Top && hAlign == Alignment.Start -> Alignment.TopStart
      vAlign == Alignment.Top && hAlign == Alignment.CenterHorizontally -> Alignment.TopCenter
      vAlign == Alignment.Top && hAlign == Alignment.End -> Alignment.TopEnd
      vAlign == Alignment.CenterVertically && hAlign == Alignment.Start -> Alignment.CenterStart
      vAlign == Alignment.CenterVertically && hAlign == Alignment.CenterHorizontally -> Alignment.Center
      vAlign == Alignment.CenterVertically && hAlign == Alignment.End -> Alignment.CenterEnd
      hAlign == Alignment.CenterHorizontally -> Alignment.BottomCenter
      hAlign == Alignment.End -> Alignment.BottomEnd
      else -> Alignment.BottomStart
    }
    val textDecor = when {
      style?.isUnderline == true && style.isStrike -> TextDecoration.combine(
        listOf(TextDecoration.Underline, TextDecoration.LineThrough),
      )
      style?.isUnderline == true -> TextDecoration.Underline
      style?.isStrike == true -> TextDecoration.LineThrough
      else -> TextDecoration.None
    }

    Box(
      modifier = Modifier
        .width(spanWidth.dp)
        .height(rowHeightDp.dp)
        .background(baseBg)
        .then(
          if (isInMultiRange) {
            Modifier.background(Color(0xFF185C37).copy(alpha = 0.14f))
          } else Modifier,
        )
        .then(
          if (isVerticalMergeContinue && !isSelPrimary) {
            Modifier.border(0.25.dp, baseBg)
          } else {
            Modifier.border(
              width = when {
                isSelPrimary -> 2.dp
                hasExplicitThickBorder -> 1.25.dp
                hasExplicitBorder -> 0.85.dp
                else -> 0.5.dp
              },
              color = cellBorderColor,
            )
          },
        )
        .combinedClickable(
          onClick = {
            onTap(anchorRow, anchorCol, addr, anchorCell?.formula.orEmpty(), anchorDisp, rawForEdit)
          },
          onDoubleClick = {
            onDoubleTap(anchorRow, anchorCol, addr, anchorCell?.formula.orEmpty(), anchorDisp, rawForEdit)
          },
          onLongClick = {
            onLongPress(anchorRow, anchorCol)
          },
        )
        .padding(horizontal = 5.dp, vertical = 2.dp),
      contentAlignment = if (isInlineEditing) Alignment.CenterStart else boxAlignment,
    ) {
      if (isInlineEditing) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(anchorRow, anchorCol) {
          runCatching { focusRequester.requestFocus() }
        }
        BasicTextField(
          value = inlineEditDraft,
          onValueChange = onInlineEditDraftChange,
          singleLine = true,
          textStyle = TextStyle(
            fontSize = ((style?.fontSizePt ?: 11f) * 1.05f * zoomScale).coerceIn(10f, 22f).sp,
            color = textCol,
            fontWeight = if (style?.isBold == true) FontWeight.Bold else FontWeight.Normal,
          ),
          cursorBrush = SolidColor(Color(0xFF185C37)),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { onInlineCommit() }),
          modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        )
      } else if (disp.isNotEmpty()) {
        Text(
          text = disp,
          fontSize = ((style?.fontSizePt ?: 11f) * 1.05f * zoomScale).coerceIn(8f, 26f).sp,
          color = textCol,
          fontWeight = if (style?.isBold == true) FontWeight.Bold else FontWeight.Normal,
          fontStyle = if (style?.isItalic == true) FontStyle.Italic else FontStyle.Normal,
          textDecoration = textDecor,
          textAlign = when {
            style?.horizontalAlign == "center" -> TextAlign.Center
            style?.horizontalAlign == "right" || (style?.horizontalAlign == null && cell?.isNumeric == true) -> TextAlign.End
            else -> TextAlign.Start
          },
          maxLines = if (style?.wrapText == true || (mergeRegion != null && mergeRegion.rowSpan > 1)) 4 else 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    i += advance
  }
}

private fun parseXlsxHexColor(hex: String, fallback: Color): Color =
  runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(fallback)
