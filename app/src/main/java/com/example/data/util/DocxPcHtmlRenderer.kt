package com.example.data.util

import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% offline HTML5 + CSS3 + JS renderer for Microsoft Word (.docx) documents.
 * - Zero CDN, zero external scripts/fonts/stylesheets.
 * - Dual instant viewing modes:
 *   1. "Trang in PC" (Print Layout - default): exact A4/Letter/Landscape paper width & margins,
 *      auto fitScale = (viewportWidth - 16) / pageWidthPx on load & rotation, smooth pinch-to-zoom &
 *      toolbar zoom (50%..300%), and explicit .zoom-stage bounding box + conditional margin centering
 *      so zooming NEVER clips the left margin or breaks table columns.
 *   2. "Khớp màn hình" (Mobile Reflow): 100% viewport text reflow with direct font-size zoom (80%..220%),
 *      horizontal-scroll table wrappers, and max-width: 100% images.
 * - Built-in keyword search (yellow highlight + prev/next jump) and Heading 1..3 anchor jump.
 */
object DocxPcHtmlRenderer {
  const val LOCAL_BASE_URL = "https://docx.local/"
  const val LOCAL_PAGE_URL = "${LOCAL_BASE_URL}document.html"
  const val LOCAL_MEDIA_PREFIX = "${LOCAL_BASE_URL}media/"

  fun renderDocumentHtml(
    doc: DocxPcDocument,
    isDarkTheme: Boolean = false,
  ): String {
    val ps = doc.pageSetup
    val headerHtml = if (doc.headers.isNotEmpty()) {
      """<header class="doc-header">${renderBlocks(doc.headers, isHeaderOrFooter = true)}</header>"""
    } else ""
    val bodyHtml = renderBlocks(doc.blocks, isHeaderOrFooter = false)
    val footerHtml = if (doc.footers.isNotEmpty()) {
      """<footer class="doc-footer">${renderBlocks(doc.footers, isHeaderOrFooter = true)}</footer>"""
    } else ""

    val printCanvasBg = if (isDarkTheme) "#1E293B" else "#E2E8F0"
    val reflowBg = if (isDarkTheme) "#0F172A" else "#FFFFFF"
    val reflowText = if (isDarkTheme) "#F1F5F9" else "#111827"

    return """<!DOCTYPE html>
<html lang="vi">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
<style>
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    height: 100%;
    overflow: hidden;
    font-family: 'Times New Roman', 'Noto Serif', Georgia, serif;
    color: #111827;
    background: $printCanvasBg;
  }
  #doc-scroller {
    width: 100%;
    height: 100%;
    overflow: auto;
    -webkit-overflow-scrolling: touch;
    padding: 8px 0 28px 0;
    background: $printCanvasBg;
  }

  /* ===== MODE 1: PRINT LAYOUT (TRANG IN PC) ===== */
  body.mode-print #zoom-stage {
    position: relative;
    overflow: visible;
  }
  body.mode-print #page-paper {
    position: absolute;
    top: 0;
    left: 0;
    width: ${ps.pageWidthPx}px;
    min-height: ${ps.pageHeightPx}px;
    padding: ${ps.marginTopPx}px ${ps.marginRightPx}px ${ps.marginBottomPx}px ${ps.marginLeftPx}px;
    background: #FFFFFF;
    color: #111827;
    box-shadow: 0 4px 18px rgba(15, 23, 42, 0.22);
    border-radius: 2px;
    transform-origin: 0 0;
  }

  /* ===== MODE 2: MOBILE REFLOW (KHỚP MÀN HÌNH) ===== */
  body.mode-reflow {
    background: $reflowBg;
  }
  body.mode-reflow #doc-scroller {
    background: $reflowBg;
    padding: 0;
    overflow-x: hidden;
    overflow-y: auto;
  }
  body.mode-reflow #zoom-stage {
    width: 100% !important;
    height: auto !important;
    margin: 0 !important;
    position: static !important;
  }
  body.mode-reflow #page-paper {
    position: static !important;
    transform: none !important;
    width: 100% !important;
    min-height: 100% !important;
    padding: 16px 16px 40px 16px !important;
    background: $reflowBg !important;
    color: $reflowText !important;
    box-shadow: none !important;
    border-radius: 0 !important;
    overflow-wrap: anywhere;
    word-break: break-word;
  }
  body.mode-reflow #page-paper p,
  body.mode-reflow #page-paper li,
  body.mode-reflow #page-paper span {
    overflow-wrap: anywhere;
    word-break: break-word;
  }
  body.mode-reflow .doc-p {
    margin-left: 0 !important;
    margin-right: 0 !important;
  }
  body.mode-reflow .table-wrap {
    width: 100%;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
    margin: 10px 0;
  }
  body.mode-reflow img.doc-img {
    max-width: 100% !important;
    height: auto !important;
  }

  /* ===== DOCUMENT TYPOGRAPHY & BLOCKS ===== */
  .doc-header {
    padding-bottom: 10px;
    margin-bottom: 14px;
    border-bottom: 1px solid #E2E8F0;
    opacity: 0.82;
    font-size: 0.88em;
  }
  .doc-footer {
    padding-top: 10px;
    margin-top: 24px;
    border-top: 1px solid #E2E8F0;
    opacity: 0.82;
    font-size: 0.88em;
  }
  .doc-p {
    margin: 0;
    padding: 0;
    min-height: 1em;
    overflow-wrap: break-word;
    word-wrap: break-word;
  }
  .doc-p.is-list {
    display: flex;
    align-items: baseline;
    gap: 6px;
  }
  .list-marker {
    flex: 0 0 auto;
    min-width: 18px;
    font-weight: 500;
  }
  .list-body {
    flex: 1 1 auto;
    min-width: 0;
  }
  .doc-tab {
    display: inline-block;
    width: 32px;
  }
  .page-break-rule {
    border: none;
    border-top: 1px dashed #94A3B8;
    margin: 18px 0;
  }
  .table-wrap {
    width: 100%;
    margin: 8px 0;
  }
  table.doc-tbl {
    border-collapse: collapse;
    table-layout: fixed;
    max-width: 100%;
  }
  table.doc-tbl td {
    overflow-wrap: break-word;
    word-wrap: break-word;
  }
  table.doc-tbl td .doc-p:last-child {
    margin-bottom: 0 !important;
  }
  img.doc-img {
    display: inline-block;
    max-width: 100%;
    height: auto;
    vertical-align: middle;
  }

  /* ===== SEARCH HIGHLIGHTS ===== */
  mark.doc-hit {
    background: #FEF08A;
    color: #111827;
    padding: 0 1px;
    border-radius: 2px;
  }
  mark.doc-hit-current {
    background: #F59E0B;
    color: #111827;
    outline: 2px solid #B45309;
  }
</style>
</head>
<body class="mode-print">
<div id="doc-scroller">
  <div id="zoom-stage">
    <article id="page-paper">
      $headerHtml
      <main id="doc-body">$bodyHtml</main>
      $footerHtml
    </article>
  </div>
</div>
<script>
(function() {
  var PAGE_W = ${ps.pageWidthPx};
  var PAGE_MIN_H = ${ps.pageHeightPx};
  var scroller = document.getElementById('doc-scroller');
  var stage = document.getElementById('zoom-stage');
  var paper = document.getElementById('page-paper');
  var docBody = document.getElementById('doc-body');

  var currentMode = 'print'; // 'print' | 'reflow'
  var fitScale = 1.0;
  var printZoomFactor = 1.0; // 0.5 .. 3.0 (50% .. 300% relative to fitScale)
  var reflowFontPct = 100;   // 80 .. 220 (%)

  function notifyZoom() {
    if (window.AndroidBridge && window.AndroidBridge.onZoomChanged) {
      var pct = currentMode === 'print' ? Math.round(printZoomFactor * 100) : Math.round(reflowFontPct);
      window.AndroidBridge.onZoomChanged(pct, currentMode);
    }
  }

  function applyPrintLayout() {
    var vw = scroller.clientWidth || window.innerWidth || 360;
    fitScale = Math.max(0.25, (vw - 16) / PAGE_W);
    var scale = fitScale * printZoomFactor;
    var naturalH = Math.max(PAGE_MIN_H, paper.scrollHeight || PAGE_MIN_H);
    var scaledW = Math.round(PAGE_W * scale);
    var scaledH = Math.round(naturalH * scale);

    stage.style.width = scaledW + 'px';
    stage.style.height = scaledH + 'px';
    // Anti-clipping rule: center when <= viewportWidth, anchor at left edge (margin: 0) when zoomed wider
    stage.style.margin = scaledW <= vw ? '0 auto' : '0';
    paper.style.fontSize = '';
    paper.style.transform = 'scale(' + scale.toFixed(5) + ')';
    notifyZoom();
  }

  function applyReflowLayout() {
    stage.style.width = '100%';
    stage.style.height = 'auto';
    stage.style.margin = '0';
    paper.style.transform = 'none';
    paper.style.fontSize = reflowFontPct + '%';
    notifyZoom();
  }

  function applyCurrentLayout() {
    if (currentMode === 'print') {
      document.body.className = 'mode-print';
      applyPrintLayout();
    } else {
      document.body.className = 'mode-reflow';
      applyReflowLayout();
    }
  }

  window.setViewMode = function(mode) {
    currentMode = mode === 'reflow' ? 'reflow' : 'print';
    applyCurrentLayout();
    scroller.scrollLeft = 0;
  };

  window.zoomIn = function() {
    if (currentMode === 'print') {
      printZoomFactor = Math.min(3.0, Math.round((printZoomFactor + 0.2) * 100) / 100);
    } else {
      reflowFontPct = Math.min(220, reflowFontPct + 15);
    }
    applyCurrentLayout();
  };

  window.zoomOut = function() {
    if (currentMode === 'print') {
      printZoomFactor = Math.max(0.5, Math.round((printZoomFactor - 0.2) * 100) / 100);
    } else {
      reflowFontPct = Math.max(80, reflowFontPct - 15);
    }
    applyCurrentLayout();
  };

  window.resetZoom = function() {
    if (currentMode === 'print') {
      printZoomFactor = 1.0;
    } else {
      reflowFontPct = 100;
    }
    applyCurrentLayout();
    scroller.scrollLeft = 0;
  };

  window.scrollToHeading = function(anchorId) {
    var el = document.getElementById(anchorId);
    if (!el) return;
    try {
      el.scrollIntoView({ behavior: 'smooth', block: 'start' });
    } catch (err) {
      el.scrollIntoView();
    }
  };

  // Smooth two-finger pinch-to-zoom for BOTH Print Layout and Reflow Mode
  var pinchStartDist = 0;
  var pinchStartPrintFactor = 1.0;
  var pinchStartReflowPct = 100;

  function touchDist(t1, t2) {
    var dx = t1.clientX - t2.clientX;
    var dy = t1.clientY - t2.clientY;
    return Math.sqrt(dx * dx + dy * dy);
  }

  scroller.addEventListener('touchstart', function(e) {
    if (e.touches.length === 2) {
      pinchStartDist = touchDist(e.touches[0], e.touches[1]);
      pinchStartPrintFactor = printZoomFactor;
      pinchStartReflowPct = reflowFontPct;
    }
  }, { passive: true });

  scroller.addEventListener('touchmove', function(e) {
    if (e.touches.length === 2 && pinchStartDist > 12) {
      e.preventDefault();
      var ratio = touchDist(e.touches[0], e.touches[1]) / pinchStartDist;
      if (currentMode === 'print') {
        printZoomFactor = Math.min(3.0, Math.max(0.5, pinchStartPrintFactor * ratio));
      } else {
        reflowFontPct = Math.min(220, Math.max(80, Math.round(pinchStartReflowPct * ratio)));
      }
      applyCurrentLayout();
    }
  }, { passive: false });

  // Keyword search with yellow highlight & smooth jump
  var searchMarks = [];
  var searchIdx = -1;

  function clearSearchMarks() {
    for (var i = 0; i < searchMarks.length; i++) {
      var m = searchMarks[i];
      if (m && m.parentNode) {
        m.parentNode.replaceChild(document.createTextNode(m.textContent || ''), m);
      }
    }
    if (docBody.normalize) docBody.normalize();
    searchMarks = [];
    searchIdx = -1;
  }

  function focusSearchHit(idx) {
    if (searchMarks.length === 0) return;
    for (var i = 0; i < searchMarks.length; i++) {
      searchMarks[i].classList.remove('doc-hit-current');
    }
    searchIdx = ((idx % searchMarks.length) + searchMarks.length) % searchMarks.length;
    var active = searchMarks[searchIdx];
    active.classList.add('doc-hit-current');
    try {
      active.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' });
    } catch (err) {
      active.scrollIntoView();
    }
    if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) {
      window.AndroidBridge.onSearchStatus(searchIdx + 1, searchMarks.length);
    }
  }

  window.searchDocument = function(rawQuery) {
    clearSearchMarks();
    var q = (rawQuery || '').trim();
    if (!q) {
      if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) {
        window.AndroidBridge.onSearchStatus(0, 0);
      }
      return;
    }
    var qLower = q.toLowerCase();
    var walker = document.createTreeWalker(docBody, NodeFilter.SHOW_TEXT, null, false);
    var textNodes = [];
    var node;
    while ((node = walker.nextNode())) {
      if (node.nodeValue && node.nodeValue.toLowerCase().indexOf(qLower) !== -1) {
        textNodes.push(node);
      }
    }
    for (var i = 0; i < textNodes.length; i++) {
      var tn = textNodes[i];
      var val = tn.nodeValue || '';
      var lower = val.toLowerCase();
      var frag = document.createDocumentFragment();
      var pos = 0;
      var found;
      while ((found = lower.indexOf(qLower, pos)) !== -1) {
        if (found > pos) {
          frag.appendChild(document.createTextNode(val.substring(pos, found)));
        }
        var mark = document.createElement('mark');
        mark.className = 'doc-hit';
        mark.textContent = val.substring(found, found + q.length);
        frag.appendChild(mark);
        searchMarks.push(mark);
        pos = found + q.length;
      }
      if (pos < val.length) {
        frag.appendChild(document.createTextNode(val.substring(pos)));
      }
      if (tn.parentNode) tn.parentNode.replaceChild(frag, tn);
    }
    if (searchMarks.length > 0) {
      focusSearchHit(0);
    } else if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) {
      window.AndroidBridge.onSearchStatus(0, 0);
    }
  };

  window.nextSearchMatch = function() {
    if (searchMarks.length > 0) focusSearchHit(searchIdx + 1);
  };

  window.prevSearchMatch = function() {
    if (searchMarks.length > 0) focusSearchHit(searchIdx - 1);
  };

  if (typeof ResizeObserver !== 'undefined') {
    new ResizeObserver(function() {
      if (currentMode === 'print') applyPrintLayout();
    }).observe(scroller);
  }
  window.addEventListener('resize', applyCurrentLayout);
  window.addEventListener('orientationchange', function() { setTimeout(applyCurrentLayout, 80); });
  window.addEventListener('load', applyCurrentLayout);
  applyCurrentLayout();
})();
</script>
</body>
</html>"""
  }

  private fun renderBlocks(blocks: List<DocxBlock>, isHeaderOrFooter: Boolean): String {
    val sb = StringBuilder(blocks.size * 128)
    for (block in blocks) {
      runCatching {
        when (block) {
          is DocxParagraphBlock -> sb.append(renderParagraph(block, isHeaderOrFooter))
          is DocxTableBlock -> sb.append(renderTable(block))
        }
      }
    }
    return sb.toString()
  }

  private fun renderParagraph(p: DocxParagraphBlock, isHeaderOrFooter: Boolean): String {
    val style = StringBuilder()
    style.append("text-align:").append(p.alignment).append(';')
    style.append("margin-top:").append(p.spaceBeforePx).append("px;")
    style.append("margin-bottom:").append(p.spaceAfterPx).append("px;")
    style.append("line-height:").append(String.format(Locale.US, "%.2f", p.lineHeightMultiple)).append(';')
    if (p.indentLeftPx > 0) style.append("margin-left:").append(p.indentLeftPx).append("px;")
    if (p.indentRightPx > 0) style.append("margin-right:").append(p.indentRightPx).append("px;")
    if (p.listMarker == null && p.firstLineIndentPx != 0) {
      style.append("text-indent:").append(p.firstLineIndentPx).append("px;")
    }
    p.shadingHex?.let { hex ->
      style.append("background-color:").append(safeColor(hex, "#FFFFFF")).append(";padding:2px 4px;")
    }
    p.borderBottom?.takeIf { !it.isNone }?.let { edge ->
      style.append("border-bottom:").append(borderCss(edge)).append(";padding-bottom:3px;")
    }

    val innerHtml = buildString {
      if (p.runs.isEmpty()) {
        append("&nbsp;")
      } else {
        for (run in p.runs) {
          append(renderRun(run, isHeaderOrFooter))
        }
      }
    }

    val tag = when (p.headingLevel) {
      1 -> "h1"
      2 -> "h2"
      3 -> "h3"
      else -> "p"
    }
    val headingCss = when (p.headingLevel) {
      1 -> "font-weight:700;"
      2 -> "font-weight:700;"
      3 -> "font-weight:600;"
      else -> ""
    }

    return if (!p.listMarker.isNullOrBlank()) {
      """<div id="${escapeAttr(p.id)}" class="doc-p is-list" style="$style$headingCss"><span class="list-marker">${escapeHtml(p.listMarker)}</span><span class="list-body">$innerHtml</span></div>"""
    } else {
      """<$tag id="${escapeAttr(p.id)}" class="doc-p" style="$style$headingCss">$innerHtml</$tag>"""
    }
  }

  private fun renderRun(run: DocxTextRun, isHeaderOrFooter: Boolean): String {
    if (run.isPageBreak) return """<hr class="page-break-rule"/>"""
    if (run.isLineBreak) return "<br/>"
    if (run.isTab) return """<span class="doc-tab"></span>"""
    run.image?.let { img ->
      val src = "$LOCAL_MEDIA_PREFIX${escapeAttr(img.mediaFileName)}"
      return """<img class="doc-img" src="$src" width="${img.widthPx}" height="${img.heightPx}" alt="${escapeAttr(img.altText)}" style="width:${img.widthPx}px;height:auto;"/>"""
    }

    val css = StringBuilder()
    val fontStack = resolveVietnameseFontStack(run.fontFamily)
    css.append("font-family:").append(fontStack).append(';')
    // Use em scaling relative to 12pt base so Mobile Reflow font-size zoom scales everything proportionally!
    val emScale = (run.fontSizePt / 12f).coerceIn(0.6f, 4.5f)
    val basePx = (run.fontSizePt * 1.333f).roundToInt()
    if (isHeaderOrFooter) {
      css.append("font-size:").append(String.format(Locale.US, "%.3fem", emScale * 0.9f)).append(';')
    } else {
      css.append("font-size:").append(String.format(Locale.US, "%.3fem", emScale)).append(';')
    }
    if (run.isBold) css.append("font-weight:700;")
    if (run.isItalic) css.append("font-style:italic;")
    when {
      run.isUnderline && run.isStrike -> css.append("text-decoration:underline line-through;")
      run.isUnderline -> css.append("text-decoration:underline;")
      run.isStrike -> css.append("text-decoration:line-through;")
    }
    run.colorHex?.let { hex ->
      css.append("color:").append(safeColor(hex, "#111827")).append(';')
    }
    val bgHex = run.highlightHex ?: run.shadingHex
    if (bgHex != null) {
      css.append("background-color:").append(safeColor(bgHex, "#FEF08A")).append(";padding:0 1px;")
    }

    val escaped = escapeHtml(run.text)
    val wrapped = when {
      run.isSuperscript -> "<sup>$escaped</sup>"
      run.isSubscript -> "<sub>$escaped</sub>"
      else -> escaped
    }
    return """<span style="$css" data-pt="${basePx}">$wrapped</span>"""
  }

  private fun renderTable(tbl: DocxTableBlock): String {
    val marginCss = when (tbl.alignment) {
      "center" -> "margin-left:auto;margin-right:auto;"
      "right" -> "margin-left:auto;margin-right:0;"
      else -> "margin-left:0;margin-right:auto;"
    }
    val widthStr = String.format(Locale.US, "%.2f%%", tbl.widthPercent.coerceIn(20f, 100f))

    val colGroup = if (tbl.colWidthsPercent.isNotEmpty()) {
      buildString {
        append("<colgroup>")
        for (pct in tbl.colWidthsPercent) {
          append("""<col style="width:${String.format(Locale.US, "%.2f%%", pct)};"/>""")
        }
        append("</colgroup>")
      }
    } else ""

    val rowsHtml = buildString {
      val rowCount = tbl.rows.size
      tbl.rows.forEachIndexed { rIdx, row ->
        val trStyle = row.minHeightPx?.let { """ style="min-height:${it}px;"""" }.orEmpty()
        append("<tr$trStyle>")
        val colCount = row.cells.size
        row.cells.forEachIndexed { cIdx, cell ->
          val tdStyle = StringBuilder()
          tdStyle.append("vertical-align:").append(cell.vAlign).append(';')
          tdStyle.append("padding:")
            .append(tbl.cellPaddingTopPx).append("px ")
            .append(tbl.cellPaddingRightPx).append("px ")
            .append(tbl.cellPaddingBottomPx).append("px ")
            .append(tbl.cellPaddingLeftPx).append("px;")
          if (tbl.colWidthsPercent.isEmpty() && cell.widthPercent != null) {
            tdStyle.append("width:").append(String.format(Locale.US, "%.2f%%", cell.widthPercent)).append(';')
          }
          cell.shadingHex?.let { hex ->
            tdStyle.append("background-color:").append(safeColor(hex, "#FFFFFF")).append(';')
          }

          // Resolve effective borders per edge: explicit cell border (including none/nil!) overrides table border
          val effTop = resolveCellBorder(
            cellEdge = cell.borders.top,
            tableEdge = if (rIdx == 0) tbl.tableBorders.top else tbl.tableBorders.insideH,
          )
          val effBottom = resolveCellBorder(
            cellEdge = cell.borders.bottom,
            tableEdge = if (rIdx + cell.rowSpan >= rowCount) tbl.tableBorders.bottom else tbl.tableBorders.insideH,
          )
          val effLeft = resolveCellBorder(
            cellEdge = cell.borders.left,
            tableEdge = if (cIdx == 0) tbl.tableBorders.left else tbl.tableBorders.insideV,
          )
          val effRight = resolveCellBorder(
            cellEdge = cell.borders.right,
            tableEdge = if (cIdx == colCount - 1) tbl.tableBorders.right else tbl.tableBorders.insideV,
          )

          tdStyle.append("border-top:").append(borderCss(effTop)).append(';')
          tdStyle.append("border-bottom:").append(borderCss(effBottom)).append(';')
          tdStyle.append("border-left:").append(borderCss(effLeft)).append(';')
          tdStyle.append("border-right:").append(borderCss(effRight)).append(';')

          val spanAttrs = StringBuilder()
          if (cell.colSpan > 1) spanAttrs.append(""" colspan="${cell.colSpan}"""")
          if (cell.rowSpan > 1) spanAttrs.append(""" rowspan="${cell.rowSpan}"""")

          val inner = if (cell.blocks.isEmpty()) "&nbsp;" else renderBlocks(cell.blocks, isHeaderOrFooter = false)
          append("""<td$spanAttrs style="$tdStyle">$inner</td>""")
        }
        append("</tr>")
      }
    }

    return """<div class="table-wrap"><table id="${escapeAttr(tbl.id)}" class="doc-tbl" style="width:$widthStr;$marginCss">$colGroup<tbody>$rowsHtml</tbody></table></div>"""
  }

  private fun resolveCellBorder(cellEdge: DocxBorderEdge?, tableEdge: DocxBorderEdge?): DocxBorderEdge? {
    if (cellEdge != null) {
      // Explicit cell val="none" or "nil" clears the table border!
      return if (cellEdge.isNone) null else cellEdge
    }
    return tableEdge?.takeIf { !it.isNone }
  }

  private fun borderCss(edge: DocxBorderEdge?): String {
    if (edge == null || edge.isNone) return "none"
    val color = safeColor(edge.colorHex, "#334155")
    val px = String.format(Locale.US, "%.1fpx", edge.widthPx.coerceIn(0.8f, 4f))
    return when (edge.style.lowercase(Locale.US)) {
      "double" -> "3px double $color"
      "dashed", "dashsmallgap", "dotdash" -> "$px dashed $color"
      "dotted" -> "$px dotted $color"
      "thick" -> "2.5px solid $color"
      else -> "$px solid $color"
    }
  }

  fun resolveVietnameseFontStack(rawFont: String?): String {
    val clean = rawFont?.trim().orEmpty()
    val lower = clean.lowercase(Locale.US)
    return when {
      lower.isEmpty() || lower.contains("times") || lower.contains("cambria") || lower.contains("georgia") || lower.contains("serif") ->
        "'Times New Roman', 'Noto Serif', Georgia, serif"
      lower.contains("courier") || lower.contains("consolas") || lower.contains("mono") ->
        "'Courier New', 'Noto Sans Mono', monospace"
      else ->
        "'${escapeAttr(clean)}', 'Calibri', 'Noto Sans', 'Segoe UI', Roboto, Arial, sans-serif"
    }
  }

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
