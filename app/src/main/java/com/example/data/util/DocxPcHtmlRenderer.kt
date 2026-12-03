package com.example.data.util

import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% offline HTML5 + CSS3 + JS renderer for Microsoft Word (.docx) documents.
 * - Zero CDN, zero external scripts/fonts/stylesheets.
 * - Mobile Reflow ("Khớp màn hình"): 100% viewport text reflow with direct font-size zoom (80%..220%),
 *   two-finger pinch-to-zoom, and smooth horizontal left/right swipeable tables (.table-wrap)
 *   so multi-column tables stay fully readable and never squish columns.
 * - Built-in keyword search (yellow highlight + prev/next jump) and Heading 1..3 anchor jump.
 */
object DocxPcHtmlRenderer {
  const val LOCAL_BASE_URL = "https://docx.local/"
  const val LOCAL_PAGE_URL = "${LOCAL_BASE_URL}document.html"
  const val LOCAL_MEDIA_PREFIX = "${LOCAL_BASE_URL}media/"

  fun renderDocumentHtml(
    doc: DocxPcDocument,
    isDarkTheme: Boolean = false,
    readingTheme: DocxReadingTheme = if (isDarkTheme) DocxReadingTheme.DARK else DocxReadingTheme.LIGHT,
    lineSpacingScale: Float = 1.0f,
  ): String {
    val headerHtml = if (doc.headers.isNotEmpty()) {
      """<header class="doc-header">${renderBlocks(doc.headers, isHeaderOrFooter = true)}</header>"""
    } else ""
    val bodyHtml = renderBlocks(doc.blocks, isHeaderOrFooter = false)
    val footerHtml = if (doc.footers.isNotEmpty()) {
      """<footer class="doc-footer">${renderBlocks(doc.footers, isHeaderOrFooter = true)}</footer>"""
    } else ""

    val reflowBg = readingTheme.bgHex
    val reflowText = readingTheme.textHex
    val subtleBorder = readingTheme.borderHex
    val scrollTrackBg = when (readingTheme) {
      DocxReadingTheme.DARK -> "#1E293B"
      DocxReadingTheme.SEPIA -> "#EFE0B9"
      DocxReadingTheme.LIGHT -> "#F1F5F9"
    }
    val scrollThumbBg = when (readingTheme) {
      DocxReadingTheme.DARK -> "#64748B"
      DocxReadingTheme.SEPIA -> "#B59B6D"
      DocxReadingTheme.LIGHT -> "#94A3B8"
    }
    val lineMultCss = String.format(Locale.US, "%.2f", (1.35f * lineSpacingScale).coerceIn(1.15f, 2.2f))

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
    color: $reflowText;
    background: $reflowBg;
  }
  #doc-scroller {
    width: 100%;
    height: 100%;
    overflow-x: hidden;
    overflow-y: auto;
    -webkit-overflow-scrolling: touch;
    background: $reflowBg;
  }
  #page-paper {
    width: 100%;
    min-height: 100%;
    padding: 16px 14px 44px 14px;
    background: $reflowBg;
    color: $reflowText;
    line-height: $lineMultCss;
    overflow-wrap: break-word;
    word-break: break-word;
  }

  /* ===== DOCUMENT TYPOGRAPHY & BLOCKS ===== */
  .doc-header {
    padding-bottom: 10px;
    margin-bottom: 14px;
    border-bottom: 1px solid $subtleBorder;
    opacity: 0.85;
    font-size: 0.88em;
  }
  .doc-footer {
    padding-top: 10px;
    margin-top: 24px;
    border-top: 1px solid $subtleBorder;
    opacity: 0.85;
    font-size: 0.88em;
  }
  .doc-p {
    margin: 0;
    padding: 0;
    min-height: 1em;
    overflow-wrap: anywhere;
    word-break: break-word;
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
    width: 28px;
  }
  .page-break-rule {
    border: none;
    border-top: 1px dashed #94A3B8;
    margin: 18px 0;
  }

  /* ===== HORIZONTALLY SWIPEABLE TABLES ===== */
  .table-wrap {
    width: 100%;
    max-width: 100%;
    overflow-x: auto;
    overflow-y: hidden;
    -webkit-overflow-scrolling: touch;
    touch-action: pan-x pan-y;
    margin: 12px 0;
    padding-bottom: 4px;
  }
  .table-wrap::-webkit-scrollbar {
    height: 6px;
  }
  .table-wrap::-webkit-scrollbar-track {
    background: $scrollTrackBg;
    border-radius: 3px;
  }
  .table-wrap::-webkit-scrollbar-thumb {
    background: $scrollThumbBg;
    border-radius: 3px;
  }
  table.doc-tbl {
    border-collapse: collapse;
    table-layout: auto;
    width: max-content;
    min-width: 100%;
    max-width: none;
  }
  table.doc-tbl td {
    overflow-wrap: break-word;
    word-break: normal;
    vertical-align: top;
  }
  table.doc-tbl td .doc-p {
    overflow-wrap: break-word;
    word-break: normal;
  }
  table.doc-tbl td .doc-p:last-child {
    margin-bottom: 0 !important;
  }
  table.doc-tbl.tbl-wide td {
    min-width: 96px;
  }
  table.doc-tbl.tbl-many-cols td {
    min-width: 112px;
  }

  img.doc-img {
    display: inline-block;
    max-width: 100% !important;
    height: auto !important;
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
<body class="mode-reflow">
<div id="doc-scroller">
  <article id="page-paper">
    $headerHtml
    <main id="doc-body">$bodyHtml</main>
    $footerHtml
  </article>
</div>
<script>
(function() {
  var scroller = document.getElementById('doc-scroller');
  var paper = document.getElementById('page-paper');
  var docBody = document.getElementById('doc-body');

  var reflowFontPct = 100; // 80 .. 220 (%)

  function notifyZoom() {
    if (window.AndroidBridge && window.AndroidBridge.onZoomChanged) {
      window.AndroidBridge.onZoomChanged(Math.round(reflowFontPct));
    }
  }

  function applyReflowLayout() {
    paper.style.fontSize = reflowFontPct + '%';
    notifyZoom();
  }

  window.zoomIn = function() {
    reflowFontPct = Math.min(220, reflowFontPct + 15);
    applyReflowLayout();
  };

  window.zoomOut = function() {
    reflowFontPct = Math.max(80, reflowFontPct - 15);
    applyReflowLayout();
  };

  window.resetZoom = function() {
    reflowFontPct = 100;
    applyReflowLayout();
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

  window.scrollToSavedY = function(yPos) {
    if (!scroller || yPos <= 0) return;
    scroller.scrollTop = yPos;
  };

  window.setLineSpacing = function(mult) {
    if (!paper) return;
    paper.style.lineHeight = mult;
    var paras = paper.querySelectorAll('.doc-p');
    for (var i = 0; i < paras.length; i++) {
      paras[i].style.lineHeight = mult;
    }
  };

  var scrollTimer = null;
  scroller.addEventListener('scroll', function() {
    if (scrollTimer) clearTimeout(scrollTimer);
    scrollTimer = setTimeout(function() {
      if (window.AndroidBridge && window.AndroidBridge.onScrollYChanged) {
        window.AndroidBridge.onScrollYChanged(Math.round(scroller.scrollTop || 0));
      }
    }, 180);
  }, { passive: true });

  // Smooth two-finger pinch-to-zoom on text size while preserving 1-finger horizontal table swipe
  var pinchStartDist = 0;
  var pinchStartReflowPct = 100;
  var isPinching = false;

  function notifyZoomGesture(active) {
    if (window.AndroidBridge && window.AndroidBridge.onZoomGestureState) {
      window.AndroidBridge.onZoomGestureState(!!active);
    }
  }

  function touchDist(t1, t2) {
    var dx = t1.clientX - t2.clientX;
    var dy = t1.clientY - t2.clientY;
    return Math.sqrt(dx * dx + dy * dy);
  }

  scroller.addEventListener('touchstart', function(e) {
    if (e.touches.length === 2) {
      pinchStartDist = touchDist(e.touches[0], e.touches[1]);
      pinchStartReflowPct = reflowFontPct;
      isPinching = true;
      notifyZoomGesture(true);
    }
  }, { passive: true });

  scroller.addEventListener('touchmove', function(e) {
    if (e.touches.length === 2 && pinchStartDist > 12) {
      e.preventDefault();
      if (!isPinching) {
        isPinching = true;
        notifyZoomGesture(true);
      }
      var ratio = touchDist(e.touches[0], e.touches[1]) / pinchStartDist;
      reflowFontPct = Math.min(220, Math.max(80, Math.round(pinchStartReflowPct * ratio)));
      applyReflowLayout();
    }
  }, { passive: false });

  function endPinchIfNeeded(e) {
    if (isPinching && (!e.touches || e.touches.length < 2)) {
      isPinching = false;
      pinchStartDist = 0;
      notifyZoomGesture(false);
    }
  }

  scroller.addEventListener('touchend', endPinchIfNeeded, { passive: true });
  scroller.addEventListener('touchcancel', endPinchIfNeeded, { passive: true });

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

  window.addEventListener('load', applyReflowLayout);
  applyReflowLayout();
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
    if (p.listMarker == null && p.firstLineIndentPx != 0) {
      val clampedIndent = p.firstLineIndentPx.coerceIn(-24, 36)
      style.append("text-indent:").append(clampedIndent).append("px;")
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
    // Scale relative to 12pt base so Reflow font-size zoom scales all runs proportionally
    val emScale = (run.fontSizePt / 12f).coerceIn(0.65f, 4.5f)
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
    val maxCols = maxOf(
      tbl.colWidthsPercent.size,
      tbl.rows.maxOfOrNull { r -> r.cells.sumOf { it.colSpan } } ?: 1,
    )
    // Preserve readable column widths so wide data tables expand naturally and swipe smoothly left/right
    val tableExtraClass = when {
      maxCols >= 5 -> " tbl-many-cols"
      maxCols >= 3 -> " tbl-wide"
      else -> ""
    }
    val marginCss = when (tbl.alignment) {
      "center" -> "margin-left:auto;margin-right:auto;"
      "right" -> "margin-left:auto;margin-right:0;"
      else -> "margin-left:0;margin-right:auto;"
    }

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
            .append(tbl.cellPaddingTopPx.coerceAtLeast(5)).append("px ")
            .append(tbl.cellPaddingRightPx.coerceAtLeast(7)).append("px ")
            .append(tbl.cellPaddingBottomPx.coerceAtLeast(5)).append("px ")
            .append(tbl.cellPaddingLeftPx.coerceAtLeast(7)).append("px;")
          cell.shadingHex?.let { hex ->
            tdStyle.append("background-color:").append(safeColor(hex, "#FFFFFF")).append(';')
          }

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

    return """<div class="table-wrap"><table id="${escapeAttr(tbl.id)}" class="doc-tbl$tableExtraClass" style="$marginCss"><tbody>$rowsHtml</tbody></table></div>"""
  }

  private fun resolveCellBorder(cellEdge: DocxBorderEdge?, tableEdge: DocxBorderEdge?): DocxBorderEdge? {
    if (cellEdge != null) {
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
