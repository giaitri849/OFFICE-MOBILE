package com.example.data.util

import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% offline HTML5 + CSS3 + JS PC-Layout Excel worksheet renderer.
 * - Zero CDN, zero external scripts/fonts/CSS.
 * - Sticky column headers (A, B, C...) & sticky row numbers (1, 2, 3...).
 * - Automatic CSS sticky freeze panes matching <pane xSplit ySplit> from original .xlsx.
 * - Merged cells (colspan/rowspan), exact cell styles, borders, alignments, wrapText.
 * - Two-finger pinch-to-zoom, cell selection bridge for Formula Bar (fx), in-sheet search highlight & scroll.
 * - Progressive row chunking for large sheets (> 2,000 rows: 500 rows per batch with "Tải thêm").
 */
object XlsxPcHtmlRenderer {
  const val LOCAL_BASE_URL = "https://xlsx.local/"
  const val LARGE_SHEET_ROW_THRESHOLD = 2000
  const val ROW_CHUNK_SIZE = 500
  private const val ROW_HEADER_WIDTH_PX = 46
  private const val COL_HEADER_HEIGHT_PX = 26

  fun initialVisibleRowsFor(sheet: XlsxWorksheet): Int {
    return if (sheet.rowCount > LARGE_SHEET_ROW_THRESHOLD) {
      ROW_CHUNK_SIZE.coerceAtMost(sheet.rowCount)
    } else {
      sheet.rowCount
    }
  }

  fun renderWorksheetHtml(
    workbook: XlsxWorkbookDocument,
    sheet: XlsxWorksheet,
    visibleRowLimit: Int,
    isDarkTheme: Boolean = false,
  ): String {
    val rowsToRender = visibleRowLimit.coerceIn(1, sheet.rowCount.coerceAtLeast(1))
    val colsToRender = sheet.colCount.coerceAtLeast(1)
    val remainingRows = (sheet.rowCount - rowsToRender).coerceAtLeast(0)

    // Precompute merge master lookup and slave skip set
    val mergeMasters = HashMap<Long, XlsxMergeRegion>(sheet.merges.size * 2)
    val mergeSlaves = HashSet<Long>(sheet.merges.size * 4)
    for (m in sheet.merges) {
      if (m.startRow >= rowsToRender || m.startCol >= colsToRender) continue
      val clampedEndRow = m.endRow.coerceAtMost(rowsToRender - 1)
      val clampedEndCol = m.endCol.coerceAtMost(colsToRender - 1)
      val clamped = XlsxMergeRegion(m.startRow, m.startCol, clampedEndRow, clampedEndCol)
      mergeMasters[cellKey(m.startRow, m.startCol)] = clamped
      for (r in clamped.startRow..clamped.endRow) {
        for (c in clamped.startCol..clamped.endCol) {
          if (r != clamped.startRow || c != clamped.startCol) {
            mergeSlaves.add(cellKey(r, c))
          }
        }
      }
    }

    // Precompute visible columns and cumulative left offsets for frozen columns
    val colWidths = IntArray(colsToRender) { c ->
      if (c in sheet.hiddenCols) 0 else (sheet.colWidthsPx[c] ?: sheet.defaultColWidthPx)
    }
    val frozenCols = sheet.frozenCols.coerceIn(0, (colsToRender - 1).coerceAtLeast(0))
    val frozenColLeftPx = IntArray(frozenCols)
    var accLeft = ROW_HEADER_WIDTH_PX
    for (c in 0 until frozenCols) {
      frozenColLeftPx[c] = accLeft
      accLeft += colWidths[c]
    }

    // Precompute cumulative top offsets for frozen rows
    val frozenRows = sheet.frozenRows.coerceIn(0, (rowsToRender - 1).coerceAtLeast(0))
    val frozenRowTopPx = IntArray(frozenRows)
    var accTop = COL_HEADER_HEIGHT_PX
    for (r in 0 until frozenRows) {
      frozenRowTopPx[r] = accTop
      val rowH = if (r in sheet.hiddenRows) 0 else (sheet.rowHeightsPx[r] ?: sheet.defaultRowHeightPx)
      accTop += rowH
    }

    // Build stylesheet rules for cell styles once to keep HTML compact and fast
    val styleClassesCss = buildStyleClassesCss(workbook.styles)

    // Chrome palette respects app's Light/Dark theme setting while keeping spreadsheet canvas authentic
    val chromeBg = if (isDarkTheme) "#1E293B" else "#F3F4F6"
    val chromeHeaderBg = if (isDarkTheme) "#273549" else "#F1F5F9"
    val chromeHeaderText = if (isDarkTheme) "#E2E8F0" else "#334155"
    val chromeHeaderBorder = if (isDarkTheme) "#475569" else "#CBD5E1"
    val sheetCanvasBg = if (isDarkTheme) "#0F172A" else "#FFFFFF"
    val gridlineColor = if (isDarkTheme) "#334155" else "#E2E8F0"
    val defaultCellBg = if (isDarkTheme) "#111827" else "#FFFFFF"
    val defaultCellText = if (isDarkTheme) "#F1F5F9" else "#111827"

    val colGroupHtml = buildString(colsToRender * 28) {
      append("""<colgroup><col style="width:${ROW_HEADER_WIDTH_PX}px"/>""")
      for (c in 0 until colsToRender) {
        if (c in sheet.hiddenCols) continue
        append("""<col style="width:${colWidths[c]}px"/>""")
      }
      append("</colgroup>")
    }

    val headerRowHtml = buildString(colsToRender * 48) {
      append("""<thead><tr><th class="corner-th" id="corner-th"></th>""")
      for (c in 0 until colsToRender) {
        if (c in sheet.hiddenCols) continue
        val colLetter = XlsxPcParser.colIndexToLetters(c)
        val isFrozenCol = c < frozenCols
        val freezeClass = buildString {
          if (isFrozenCol) append(" fc-th")
          if (isFrozenCol && c == frozenCols - 1) append(" freeze-right")
        }
        val freezeStyle = if (isFrozenCol) """ style="left:${frozenColLeftPx[c]}px;"""" else ""
        append("""<th class="col-th$freezeClass" data-col="$c"$freezeStyle>$colLetter</th>""")
      }
      append("</tr></thead>")
    }

    val bodyRowsHtml = buildString(rowsToRender * colsToRender * 24) {
      append("<tbody>")
      for (r in 0 until rowsToRender) {
        if (r in sheet.hiddenRows) continue
        val rowH = sheet.rowHeightsPx[r] ?: sheet.defaultRowHeightPx
        val isFrozenRow = r < frozenRows
        val rowFreezeTop = if (isFrozenRow) frozenRowTopPx[r] else 0
        val rowFreezeClass = buildString {
          if (isFrozenRow) append(" fr-tr")
          if (isFrozenRow && r == frozenRows - 1) append(" freeze-bottom")
        }
        val rowNumStyle = if (isFrozenRow) {
          """ style="top:${rowFreezeTop}px; height:${rowH}px;""""
        } else {
          """ style="height:${rowH}px;""""
        }
        val rowMap = sheet.cellsByRow[r]

        append("""<tr style="height:${rowH}px;">""")
        append("""<th class="row-th$rowFreezeClass" data-row="$r"$rowNumStyle>${r + 1}</th>""")

        for (c in 0 until colsToRender) {
          if (c in sheet.hiddenCols) continue
          val key = cellKey(r, c)
          if (key in mergeSlaves) continue

          val merge = mergeMasters[key]
          val cell = rowMap?.get(c)
          val styleIdx = cell?.styleIndex?.takeIf { it in workbook.styles.indices } ?: 0
          val style = workbook.styles.getOrNull(styleIdx)
          val isFrozenCol = c < frozenCols

          val classes = StringBuilder("c")
          if (styleIdx > 0) classes.append(" s").append(styleIdx)
          if (cell?.isNumeric == true && style?.horizontalAlign == null) classes.append(" num")
          if (isFrozenRow && isFrozenCol) classes.append(" frc")
          else if (isFrozenRow) classes.append(" fr")
          else if (isFrozenCol) classes.append(" fc")
          if (isFrozenRow && r == frozenRows - 1) classes.append(" freeze-bottom")
          if (isFrozenCol && c == frozenCols - 1) classes.append(" freeze-right")

          val inlineStyle = StringBuilder()
          if (isFrozenRow) inlineStyle.append("top:").append(rowFreezeTop).append("px;")
          if (isFrozenCol) inlineStyle.append("left:").append(frozenColLeftPx[c]).append("px;")

          val spanAttrs = StringBuilder()
          if (merge != null) {
            if (merge.colSpan > 1) spanAttrs.append(""" colspan="${merge.colSpan}"""")
            if (merge.rowSpan > 1) spanAttrs.append(""" rowspan="${merge.rowSpan}"""")
          }

          val addr = cell?.address ?: "${XlsxPcParser.colIndexToLetters(c)}${r + 1}"
          val display = cell?.displayText.orEmpty()
          val formulaAttr = cell?.formula?.let { """ data-f="${escapeAttr(it)}"""" }.orEmpty()
          val styleAttr = if (inlineStyle.isNotEmpty()) """ style="$inlineStyle"""" else ""

          append("""<td class="$classes" data-r="$r" data-c="$c" data-a="$addr"$formulaAttr$spanAttrs$styleAttr>${escapeHtml(display)}</td>""")
        }
        append("</tr>")
      }
      append("</tbody>")
    }

    val loadMoreBannerHtml = if (remainingRows > 0) {
      val nextBatch = minOf(ROW_CHUNK_SIZE, remainingRows)
      """<div id="load-more-bar">
        <span>Đang hiển thị <b>$rowsToRender</b> / <b>${sheet.rowCount}</b> dòng (tối ưu bộ nhớ)</span>
        <button id="load-more-btn" type="button" onclick="window.requestLoadMore()">Tải thêm $nextBatch dòng</button>
      </div>"""
    } else ""

    return """<!DOCTYPE html>
<html lang="vi">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
<style>
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; width: 100%; height: 100%;
    background: $chromeBg;
    color: $defaultCellText;
    font-family: 'Calibri', -apple-system, 'Roboto', 'Segoe UI', Arial, sans-serif;
    font-size: 13px;
    overflow: hidden;
  }
  #scroller {
    width: 100%;
    height: 100%;
    overflow: auto;
    -webkit-overflow-scrolling: touch;
    background: $sheetCanvasBg;
  }
  #zoom-wrap {
    display: inline-block;
    min-width: 100%;
    transform-origin: 0 0;
  }
  table.xl-grid {
    border-collapse: separate;
    border-spacing: 0;
    table-layout: fixed;
    background: $defaultCellBg;
  }
  th.corner-th {
    position: sticky;
    top: 0;
    left: 0;
    z-index: 50;
    width: ${ROW_HEADER_WIDTH_PX}px;
    height: ${COL_HEADER_HEIGHT_PX}px;
    background: $chromeHeaderBg;
    border-right: 1px solid $chromeHeaderBorder;
    border-bottom: 1px solid $chromeHeaderBorder;
  }
  th.col-th {
    position: sticky;
    top: 0;
    z-index: 30;
    height: ${COL_HEADER_HEIGHT_PX}px;
    background: $chromeHeaderBg;
    color: $chromeHeaderText;
    font-weight: 600;
    font-size: 12px;
    text-align: center;
    vertical-align: middle;
    border-right: 1px solid $chromeHeaderBorder;
    border-bottom: 1px solid $chromeHeaderBorder;
    user-select: none;
    -webkit-user-select: none;
  }
  th.col-th.fc-th {
    z-index: 45;
  }
  th.row-th {
    position: sticky;
    left: 0;
    z-index: 30;
    width: ${ROW_HEADER_WIDTH_PX}px;
    background: $chromeHeaderBg;
    color: $chromeHeaderText;
    font-weight: 600;
    font-size: 11px;
    text-align: center;
    vertical-align: middle;
    border-right: 1px solid $chromeHeaderBorder;
    border-bottom: 1px solid $chromeHeaderBorder;
    user-select: none;
    -webkit-user-select: none;
  }
  th.row-th.fr-tr {
    z-index: 45;
  }
  th.hdr-active {
    background: #D1FAE5 !important;
    color: #065F46 !important;
    border-color: #10B981 !important;
  }
  td.c {
    padding: 2px 5px;
    border-right: 1px solid $gridlineColor;
    border-bottom: 1px solid $gridlineColor;
    background: $defaultCellBg;
    color: $defaultCellText;
    vertical-align: bottom;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    line-height: 1.25;
  }
  td.c.num {
    text-align: right;
  }
  td.c.fr {
    position: sticky;
    z-index: 20;
  }
  td.c.fc {
    position: sticky;
    z-index: 20;
  }
  td.c.frc {
    position: sticky;
    z-index: 25;
  }
  .freeze-bottom {
    box-shadow: 0 2px 0 0 #185C37 !important;
  }
  .freeze-right {
    box-shadow: 2px 0 0 0 #185C37 !important;
  }
  td.c.selected {
    outline: 2.2px solid #185C37;
    outline-offset: -2px;
    z-index: 28;
  }
  td.c.search-hit {
    background: #FEF08A !important;
    color: #111827 !important;
  }
  td.c.search-current {
    background: #F59E0B !important;
    color: #111827 !important;
    outline: 2.5px solid #B45309 !important;
    outline-offset: -2px;
  }
  #load-more-bar {
    position: sticky;
    left: 0;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 12px 16px;
    background: $chromeHeaderBg;
    color: $chromeHeaderText;
    border-top: 1px solid $chromeHeaderBorder;
    font-size: 13px;
  }
  #load-more-btn {
    background: #185C37;
    color: #FFFFFF;
    border: none;
    border-radius: 8px;
    padding: 8px 14px;
    font-size: 13px;
    font-weight: 600;
  }
  $styleClassesCss
</style>
</head>
<body>
<div id="scroller">
  <div id="zoom-wrap">
    <table class="xl-grid" id="xl-table">
      $colGroupHtml
      $headerRowHtml
      $bodyRowsHtml
    </table>
    $loadMoreBannerHtml
  </div>
</div>
<script>
(function() {
  var scroller = document.getElementById('scroller');
  var zoomWrap = document.getElementById('zoom-wrap');
  var table = document.getElementById('xl-table');
  var selectedCell = null;
  var activeColTh = null;
  var activeRowTh = null;
  var currentZoom = 1.0;

  var searchMatches = [];
  var searchIdx = -1;

  function selectCellEl(td, notify) {
    if (!td) return;
    if (selectedCell) selectedCell.classList.remove('selected');
    if (activeColTh) activeColTh.classList.remove('hdr-active');
    if (activeRowTh) activeRowTh.classList.remove('hdr-active');

    selectedCell = td;
    selectedCell.classList.add('selected');

    var cIdx = td.getAttribute('data-c');
    var rIdx = td.getAttribute('data-r');
    activeColTh = table.querySelector('th.col-th[data-col="' + cIdx + '"]');
    activeRowTh = table.querySelector('th.row-th[data-row="' + rIdx + '"]');
    if (activeColTh) activeColTh.classList.add('hdr-active');
    if (activeRowTh) activeRowTh.classList.add('hdr-active');

    if (notify && window.AndroidBridge && window.AndroidBridge.onCellSelected) {
      var addr = td.getAttribute('data-a') || 'A1';
      var formula = td.getAttribute('data-f') || '';
      var display = td.textContent || '';
      window.AndroidBridge.onCellSelected(addr, formula, display);
    }
  }

  table.addEventListener('click', function(e) {
    var td = e.target.closest ? e.target.closest('td.c') : null;
    if (td) {
      selectCellEl(td, true);
    }
  });

  // Auto-select top-left cell initially
  var firstTd = table.querySelector('td.c');
  if (firstTd) {
    selectCellEl(firstTd, true);
  }

  // Smooth two-finger pinch-to-zoom using CSS zoom (no GPU texture explosion)
  var pinchStartDist = 0;
  var pinchStartZoom = 1.0;

  function touchDist(t1, t2) {
    var dx = t1.clientX - t2.clientX;
    var dy = t1.clientY - t2.clientY;
    return Math.sqrt(dx * dx + dy * dy);
  }

  scroller.addEventListener('touchstart', function(e) {
    if (e.touches.length === 2) {
      pinchStartDist = touchDist(e.touches[0], e.touches[1]);
      pinchStartZoom = currentZoom;
    }
  }, { passive: true });

  scroller.addEventListener('touchmove', function(e) {
    if (e.touches.length === 2 && pinchStartDist > 12) {
      e.preventDefault();
      var d = touchDist(e.touches[0], e.touches[1]);
      currentZoom = Math.min(2.4, Math.max(0.55, pinchStartZoom * (d / pinchStartDist)));
      zoomWrap.style.zoom = currentZoom.toFixed(3);
      if (window.AndroidBridge && window.AndroidBridge.onZoomChanged) {
        window.AndroidBridge.onZoomChanged(currentZoom);
      }
    }
  }, { passive: false });

  window.resetExcelZoom = function() {
    currentZoom = 1.0;
    zoomWrap.style.zoom = '1';
    if (window.AndroidBridge && window.AndroidBridge.onZoomChanged) {
      window.AndroidBridge.onZoomChanged(1.0);
    }
  };

  window.requestLoadMore = function() {
    if (window.AndroidBridge && window.AndroidBridge.onLoadMoreRows) {
      window.AndroidBridge.onLoadMoreRows();
    }
  };

  function clearSearchHighlights() {
    for (var i = 0; i < searchMatches.length; i++) {
      searchMatches[i].classList.remove('search-hit');
      searchMatches[i].classList.remove('search-current');
    }
    searchMatches = [];
    searchIdx = -1;
  }

  function focusSearchMatch(idx) {
    if (searchMatches.length === 0) return;
    for (var i = 0; i < searchMatches.length; i++) {
      searchMatches[i].classList.remove('search-current');
    }
    searchIdx = ((idx % searchMatches.length) + searchMatches.length) % searchMatches.length;
    var el = searchMatches[searchIdx];
    el.classList.add('search-current');
    selectCellEl(el, true);
    try {
      el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' });
    } catch (err) {
      el.scrollIntoView();
    }
    if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) {
      window.AndroidBridge.onSearchStatus(searchIdx + 1, searchMatches.length);
    }
  }

  window.searchSheet = function(rawQuery) {
    clearSearchHighlights();
    var q = (rawQuery || '').trim().toLowerCase();
    if (!q) {
      if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) {
        window.AndroidBridge.onSearchStatus(0, 0);
      }
      return;
    }
    var cells = table.querySelectorAll('td.c');
    for (var i = 0; i < cells.length; i++) {
      var td = cells[i];
      var txt = (td.textContent || '').toLowerCase();
      var f = (td.getAttribute('data-f') || '').toLowerCase();
      if (txt.indexOf(q) !== -1 || (f && f.indexOf(q) !== -1)) {
        td.classList.add('search-hit');
        searchMatches.push(td);
      }
    }
    if (searchMatches.length > 0) {
      focusSearchMatch(0);
    } else if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) {
      window.AndroidBridge.onSearchStatus(0, 0);
    }
  };

  window.nextSearchMatch = function() {
    if (searchMatches.length > 0) focusSearchMatch(searchIdx + 1);
  };

  window.prevSearchMatch = function() {
    if (searchMatches.length > 0) focusSearchMatch(searchIdx - 1);
  };
})();
</script>
</body>
</html>"""
  }

  private fun buildStyleClassesCss(styles: List<XlsxCellStyle>): String {
    val sb = StringBuilder(styles.size * 96)
    styles.forEachIndexed { idx, s ->
      if (idx == 0) return@forEachIndexed
      val rules = StringBuilder()
      val fontPx = (s.fontSizePt * 1.22f).roundToInt().coerceIn(9, 44)
      rules.append("font-size:${fontPx}px;")
      if (s.isBold) rules.append("font-weight:700;")
      if (s.isItalic) rules.append("font-style:italic;")
      if (s.isUnderline && s.isStrike) rules.append("text-decoration:underline line-through;")
      else if (s.isUnderline) rules.append("text-decoration:underline;")
      else if (s.isStrike) rules.append("text-decoration:line-through;")
      if (!s.fontFamily.isNullOrBlank()) {
        rules.append("font-family:'${escapeAttr(s.fontFamily)}','Calibri',Roboto,sans-serif;")
      }
      if (s.textColorHex != "#111827") {
        rules.append("color:${safeColor(s.textColorHex, "#111827")};")
      }
      if (s.fillColorHex != null) {
        val fill = safeColor(s.fillColorHex, "#FFFFFF")
        rules.append("background-color:$fill;")
        // If text color wasn't customized and fill is very light on dark theme, keep text dark for readability
        if (s.textColorHex == "#111827") {
          rules.append("color:#111827;")
        }
      }
      when (s.horizontalAlign) {
        "left" -> rules.append("text-align:left;")
        "center" -> rules.append("text-align:center;")
        "right" -> rules.append("text-align:right;")
        "justify" -> rules.append("text-align:justify;")
      }
      when (s.verticalAlign) {
        "top" -> rules.append("vertical-align:top;")
        "middle" -> rules.append("vertical-align:middle;")
        else -> rules.append("vertical-align:bottom;")
      }
      if (s.wrapText) {
        rules.append("white-space:pre-wrap;word-break:break-word;overflow-wrap:break-word;")
      }
      s.borderTop?.let { rules.append("border-top:${borderCss(it)};") }
      s.borderRight?.let { rules.append("border-right:${borderCss(it)};") }
      s.borderBottom?.let { rules.append("border-bottom:${borderCss(it)};") }
      s.borderLeft?.let { rules.append("border-left:${borderCss(it)};") }

      if (rules.isNotEmpty()) {
        sb.append("td.s").append(idx).append('{').append(rules).append("}\n")
      }
    }
    return sb.toString()
  }

  private fun borderCss(edge: XlsxBorderEdge): String {
    val color = safeColor(edge.colorHex, "#6B7280")
    return when (edge.style.lowercase(Locale.US)) {
      "medium" -> "2px solid $color"
      "thick" -> "3px solid $color"
      "dashed", "mediumdashed" -> "1.2px dashed $color"
      "dotted", "hair" -> "1px dotted $color"
      "double" -> "3px double $color"
      else -> "1px solid $color"
    }
  }

  private fun cellKey(row: Int, col: Int): Long = (row.toLong() shl 20) or (col.toLong() and 0xFFFFFL)

  private fun safeColor(hex: String, fallback: String): String {
    val clean = hex.trim()
    return if (Regex("^#[0-9A-Fa-f]{6}$").matches(clean)) clean else fallback
  }

  private fun escapeHtml(raw: String): String = buildString(raw.length + 12) {
    for (ch in raw) {
      when (ch) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&#39;")
        '\n' -> append("<br/>")
        else -> append(ch)
      }
    }
  }

  private fun escapeAttr(raw: String): String =
    raw.replace("&", "&amp;")
      .replace("\"", "&quot;")
      .replace("'", "&#39;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
}
