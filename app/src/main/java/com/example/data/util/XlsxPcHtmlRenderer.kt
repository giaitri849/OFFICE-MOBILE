package com.example.data.util

import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% offline HTML5 + CSS3 + JS PC-Layout Excel worksheet renderer supporting both Read-Only & Edit Modes.
 * - Zero CDN, zero external scripts/fonts/CSS.
 * - Wide PC grid canvas (minimum 26 cols A->Z x 100 rows 1->100), plus neat +50 rows / +10 cols edge buttons.
 * - Touch drag-resize handles on column (A|B) and row (1|2) header dividers; double-tap column divider for AutoFit.
 * - AutoFilter dropdown arrows on header row cells when AutoFilter is active.
 * - Toggleable Gridlines, Headings (A,B,C / 1,2,3), and Show Formulas mode.
 * - Formula cell/range picking mode when editing a formula in the fx bar.
 * - STRICT Freeze Panes: ZERO position: sticky when frozenRows == 0 && frozenCols == 0.
 */
object XlsxPcHtmlRenderer {
  const val LOCAL_BASE_URL = "https://xlsx.local/"
  const val LARGE_SHEET_ROW_THRESHOLD = 2000
  const val ROW_CHUNK_SIZE = 500
  private const val ROW_HEADER_WIDTH_PX = 46
  private const val COL_HEADER_HEIGHT_PX = 28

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
    isEditMode: Boolean = false,
    showGridlines: Boolean = true,
    showHeadings: Boolean = true,
    showFormulas: Boolean = false,
    formulaPickMode: Boolean = false,
    initialRange: XlsxRange? = null,
    initialScrollX: Int = 0,
    initialScrollY: Int = 0,
  ): String {
    val rowsToRender = visibleRowLimit.coerceIn(1, sheet.rowCount.coerceAtLeast(1))
    val colsToRender = sheet.colCount.coerceAtLeast(1)
    val remainingRows = (sheet.rowCount - rowsToRender).coerceAtLeast(0)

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

    val colWidths = IntArray(colsToRender) { c ->
      if (c in sheet.hiddenCols) 0 else (sheet.colWidthsPx[c] ?: sheet.defaultColWidthPx)
    }
    val rowHeaderW = if (showHeadings) ROW_HEADER_WIDTH_PX else 0
    val colHeaderH = if (showHeadings) COL_HEADER_HEIGHT_PX else 0

    val frozenCols = sheet.frozenCols.coerceIn(0, (colsToRender - 1).coerceAtLeast(0))
    val frozenColLeftPx = IntArray(frozenCols)
    var accLeft = rowHeaderW
    for (c in 0 until frozenCols) {
      frozenColLeftPx[c] = accLeft
      accLeft += colWidths[c]
    }

    val frozenRows = sheet.frozenRows.coerceIn(0, (rowsToRender - 1).coerceAtLeast(0))
    val frozenRowTopPx = IntArray(frozenRows)
    var accTop = colHeaderH
    for (r in 0 until frozenRows) {
      frozenRowTopPx[r] = accTop
      val rowH = if (r in sheet.hiddenRows) 0 else (sheet.rowHeightsPx[r] ?: sheet.defaultRowHeightPx)
      accTop += rowH
    }

    val hasFrozenRows = frozenRows > 0
    val hasFrozenCols = frozenCols > 0
    val hasAnyFreeze = hasFrozenRows || hasFrozenCols

    val styleClassesCss = buildStyleClassesCss(workbook.styles)

    val chromeBg = if (isDarkTheme) "#1E293B" else "#F3F4F6"
    val chromeHeaderBg = if (isDarkTheme) "#273549" else "#F1F5F9"
    val chromeHeaderText = if (isDarkTheme) "#E2E8F0" else "#334155"
    val chromeHeaderBorder = if (isDarkTheme) "#475569" else "#CBD5E1"
    val sheetCanvasBg = if (isDarkTheme) "#0F172A" else "#FFFFFF"
    val gridlineColor = if (!showGridlines) "transparent" else if (isDarkTheme) "#334155" else "#E2E8F0"
    val defaultCellBg = if (isDarkTheme) "#111827" else "#FFFFFF"
    val defaultCellText = if (isDarkTheme) "#F1F5F9" else "#111827"

    val stickyCss = if (hasAnyFreeze) {
      buildString {
        if (hasFrozenRows && hasFrozenCols) {
          append("th.corner-th { position: sticky; top: 0; left: 0; z-index: 50; }\n")
        } else if (hasFrozenRows) {
          append("th.corner-th { position: sticky; top: 0; z-index: 40; }\n")
        } else if (hasFrozenCols) {
          append("th.corner-th { position: sticky; left: 0; z-index: 40; }\n")
        }
        if (hasFrozenRows) {
          append("th.col-th { position: sticky; top: 0; z-index: 30; }\n")
          append("th.row-th.fr-tr { position: sticky; z-index: 42; }\n")
          append("td.c.fr { position: sticky; z-index: 22; }\n")
        }
        if (hasFrozenCols) {
          append("th.row-th { position: sticky; left: 0; z-index: 30; }\n")
          append("th.col-th.fc-th { position: sticky; z-index: 42; }\n")
          append("td.c.fc { position: sticky; z-index: 22; }\n")
        }
        if (hasFrozenRows && hasFrozenCols) {
          append("th.col-th.fc-th { top: 0; z-index: 46; }\n")
          append("th.row-th.fr-tr { left: 0; z-index: 46; }\n")
          append("td.c.frc { position: sticky; z-index: 35; }\n")
        }
        append("td.c.fr.selected, td.c.fc.selected { position: sticky; z-index: 32; }\n")
        append("td.c.frc.selected { position: sticky; z-index: 38; }\n")
      }
    } else ""

    val tableBorderCollapseCss = if (hasAnyFreeze) {
      "border-collapse: separate; border-spacing: 0;"
    } else {
      "border-collapse: collapse;"
    }

    val colGroupHtml = buildString(colsToRender * 32) {
      append("<colgroup>")
      if (showHeadings) {
        append("""<col style="width:${ROW_HEADER_WIDTH_PX}px"/>""")
      }
      for (c in 0 until colsToRender) {
        if (c in sheet.hiddenCols) continue
        append("""<col id="col-el-$c" style="width:${colWidths[c]}px"/>""")
      }
      append("""<col style="width:74px"/>""")
      append("</colgroup>")
    }

    val headerRowHtml = if (!showHeadings) "" else buildString(colsToRender * 96) {
      append("""<thead><tr><th class="corner-th" id="corner-th"></th>""")
      for (c in 0 until colsToRender) {
        if (c in sheet.hiddenCols) continue
        val colLetter = XlsxPcParser.colIndexToLetters(c)
        val isFrozenCol = hasFrozenCols && c < frozenCols
        val freezeClass = buildString {
          if (isFrozenCol) append(" fc-th")
          if (isFrozenCol && c == frozenCols - 1) append(" freeze-right")
        }
        val freezeStyle = if (isFrozenCol) """ style="left:${frozenColLeftPx[c]}px;"""" else ""
        append(
          """<th class="col-th$freezeClass" data-col="$c"$freezeStyle>""" +
            """<span class="col-lbl">$colLetter</span>""" +
            """<span class="col-resizer" data-col="$c" title="Kéo đổi rộng / Chạm đúp AutoFit"></span>""" +
            """</th>"""
        )
      }
      append("""<th class="expand-col-th" id="expand-col-btn" onclick="window.requestExpandCols()">+10 cột</th>""")
      append("</tr></thead>")
    }

    val filterRow = sheet.autoFilterRow
    val activeFilterCols = sheet.activeColumnFilters.keys

    val bodyRowsHtml = buildString(rowsToRender * colsToRender * 28) {
      append("<tbody>")
      for (r in 0 until rowsToRender) {
        if (r in sheet.hiddenRows) continue
        val rowH = sheet.rowHeightsPx[r] ?: sheet.defaultRowHeightPx
        val isFrozenRow = hasFrozenRows && r < frozenRows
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

        append("""<tr id="row-tr-$r" style="height:${rowH}px;">""")
        if (showHeadings) {
          append(
            """<th class="row-th$rowFreezeClass" data-row="$r"$rowNumStyle>""" +
              """<span>${r + 1}</span>""" +
              """<span class="row-resizer" data-row="$r"></span>""" +
              """</th>"""
          )
        }

        for (c in 0 until colsToRender) {
          if (c in sheet.hiddenCols) continue
          val key = cellKey(r, c)
          if (key in mergeSlaves) continue

          val merge = mergeMasters[key]
          val cell = rowMap?.get(c)
          val styleIdx = cell?.styleIndex?.takeIf { it in workbook.styles.indices } ?: 0
          val style = workbook.styles.getOrNull(styleIdx)
          val isFrozenCol = hasFrozenCols && c < frozenCols
          val display = if (showFormulas && !cell?.formula.isNullOrBlank()) {
            cell?.formula.orEmpty()
          } else {
            cell?.displayText.orEmpty()
          }

          val classes = StringBuilder("c")
          if (styleIdx > 0) classes.append(" s").append(styleIdx)
          if (!showFormulas && cell?.isNumeric == true && style?.horizontalAlign == null) classes.append(" num")
          if (style?.wrapText != true && display.contains('\n')) classes.append(" nl")
          if (isFrozenRow && isFrozenCol) classes.append(" frc")
          else if (isFrozenRow) classes.append(" fr")
          else if (isFrozenCol) classes.append(" fc")
          if (isFrozenRow && r == frozenRows - 1) classes.append(" freeze-bottom")
          if (isFrozenCol && c == frozenCols - 1) classes.append(" freeze-right")

          val inlineStyle = StringBuilder()
          if (isFrozenRow) inlineStyle.append("top:").append(rowFreezeTop).append("px;")
          if (isFrozenCol) inlineStyle.append("left:").append(frozenColLeftPx[c]).append("px;")
          if (merge != null) {
            appendMergedOuterBorders(inlineStyle, merge, style, sheet, workbook.styles)
          }

          val spanAttrs = StringBuilder()
          if (merge != null) {
            if (merge.colSpan > 1) spanAttrs.append(""" colspan="${merge.colSpan}"""")
            if (merge.rowSpan > 1) spanAttrs.append(""" rowspan="${merge.rowSpan}"""")
          }

          val addr = cell?.address ?: "${XlsxPcParser.colIndexToLetters(c)}${r + 1}"
          val formulaAttr = cell?.formula?.let { """ data-f="${escapeAttr(it)}"""" }.orEmpty()
          val rawAttr = if (cell != null && cell.rawValue.isNotEmpty() && cell.rawValue != display) {
            """ data-raw="${escapeAttr(cell.rawValue)}""""
          } else ""
          val styleAttr = if (inlineStyle.isNotEmpty()) """ style="$inlineStyle"""" else ""

          val filterBtnHtml = if (filterRow != null && r == filterRow) {
            val activeCls = if (c in activeFilterCols) " filter-active" else ""
            """<span class="filter-btn$activeCls" data-fcol="$c" onclick="event.stopPropagation();window.requestAutoFilter($c)">▾</span>"""
          } else ""

          val noteText = sheet.cellNotes[addr.uppercase(Locale.US)]
          val noteIndicatorHtml = if (!noteText.isNullOrBlank()) {
            """<span class="cell-note-tri" title="${escapeAttr(noteText)}"></span>"""
          } else ""

          append("""<td class="$classes" contenteditable="false" data-r="$r" data-c="$c" data-a="$addr"$formulaAttr$rawAttr$spanAttrs$styleAttr>${escapeHtml(display)}$filterBtnHtml$noteIndicatorHtml</td>""")
        }
        append("""<td class="edge-pad"></td>""")
        append("</tr>")
      }
      append("</tbody>")
    }

    val footerControlsHtml = buildString {
      append("""<div id="grid-footer-bar">""")
      if (remainingRows > 0) {
        val nextBatch = minOf(ROW_CHUNK_SIZE, remainingRows)
        append("""<span>Đang hiển thị <b>$rowsToRender</b> / <b>${sheet.rowCount}</b> dòng</span>""")
        append("""<button id="load-more-btn" class="footer-btn" type="button" onclick="window.requestLoadMore()">Tải thêm $nextBatch dòng</button>""")
      } else {
        append("""<span>Lưới PC: <b>${sheet.rowCount}</b> dòng × <b>${sheet.colCount}</b> cột</span>""")
        append("""<div class="footer-actions">""")
        append("""<button class="footer-btn" type="button" onclick="window.requestExpandRows()">+50 dòng</button>""")
        append("""<button class="footer-btn secondary" type="button" onclick="window.requestExpandCols()">+10 cột</button>""")
        append("""</div>""")
      }
      append("</div>")
    }

    val initStartR = initialRange?.startRow ?: 0
    val initStartC = initialRange?.startCol ?: 0
    val initEndR = initialRange?.endRow ?: initStartR
    val initEndC = initialRange?.endCol ?: initStartC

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
    position: relative;
    width: 100%;
    height: 100%;
    overflow: auto;
    -webkit-overflow-scrolling: touch;
    background: $sheetCanvasBg;
  }
  #zoom-wrap {
    position: relative;
    display: inline-block;
    min-width: 100%;
    transform-origin: 0 0;
  }
  table.xl-grid {
    $tableBorderCollapseCss
    table-layout: fixed;
    width: max-content;
    background: $defaultCellBg;
  }
  th.corner-th {
    width: ${ROW_HEADER_WIDTH_PX}px;
    height: ${COL_HEADER_HEIGHT_PX}px;
    background: $chromeHeaderBg;
    border-right: 1px solid $chromeHeaderBorder;
    border-bottom: 1px solid $chromeHeaderBorder;
  }
  th.col-th {
    position: relative;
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
    padding: 0 10px 0 4px;
  }
  th.expand-col-th {
    height: ${COL_HEADER_HEIGHT_PX}px;
    background: #ECFDF5;
    color: #185C37;
    font-weight: 700;
    font-size: 11px;
    text-align: center;
    vertical-align: middle;
    border-right: 1px solid $chromeHeaderBorder;
    border-bottom: 1px solid $chromeHeaderBorder;
    cursor: pointer;
    user-select: none;
  }
  .col-resizer {
    position: absolute;
    top: 0;
    right: -4px;
    width: 12px;
    height: 100%;
    cursor: col-resize;
    z-index: 36;
    touch-action: none;
  }
  th.row-th {
    position: relative;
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
  .row-resizer {
    position: absolute;
    left: 0;
    bottom: -4px;
    width: 100%;
    height: 10px;
    cursor: row-resize;
    z-index: 36;
    touch-action: none;
  }
  th.hdr-active {
    background: #D1FAE5 !important;
    color: #065F46 !important;
    border-color: #10B981 !important;
  }
  td.c {
    position: relative;
    padding: 2px 5px;
    border-right: 1px solid $gridlineColor;
    border-bottom: 1px solid $gridlineColor;
    background-color: $defaultCellBg;
    color: $defaultCellText;
    vertical-align: bottom;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: clip;
    line-height: 1.25;
  }
  td.edge-pad {
    background: transparent;
    border: none;
  }
  td.c.num { text-align: right; }
  td.c.nl { white-space: pre; }
  .filter-btn {
    position: absolute;
    right: 2px;
    top: 50%;
    transform: translateY(-50%);
    width: 16px;
    height: 16px;
    line-height: 15px;
    text-align: center;
    font-size: 10px;
    border-radius: 3px;
    background: rgba(148, 163, 184, 0.25);
    color: #334155;
    cursor: pointer;
    z-index: 12;
  }
  .filter-btn.filter-active {
    background: #185C37;
    color: #FFFFFF;
  }
  .cell-note-tri {
    position: absolute;
    top: 0;
    right: 0;
    width: 0;
    height: 0;
    border-top: 7px solid #DC2626;
    border-left: 7px solid transparent;
    pointer-events: none;
    z-index: 15;
  }
  $stickyCss
  .freeze-bottom { box-shadow: 0 2px 0 0 #185C37 !important; }
  .freeze-right { box-shadow: 2px 0 0 0 #185C37 !important; }
  td.c.in-range {
    box-shadow: inset 0 0 0 9999px rgba(24, 92, 55, 0.14);
  }
  td.c.selected {
    outline: 2.2px solid #185C37;
    outline-offset: -2px;
    z-index: 28;
  }
  td.c.search-hit {
    background-color: #FEF08A !important;
    color: #111827 !important;
  }
  td.c.search-current {
    background-color: #F59E0B !important;
    color: #111827 !important;
    outline: 2.5px solid #B45309 !important;
    outline-offset: -2px;
  }
  #inline-editor {
    display: none;
    position: absolute;
    z-index: 90;
    margin: 0;
    padding: 2px 6px;
    border: 2px solid #185C37;
    border-radius: 2px;
    background: $defaultCellBg;
    color: $defaultCellText;
    font-family: inherit;
    font-size: 13px;
    outline: none;
    box-shadow: 0 4px 12px rgba(0, 0, 0, 0.22);
  }
  #grid-footer-bar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 10px 14px;
    background: $chromeHeaderBg;
    color: $chromeHeaderText;
    border-top: 1px solid $chromeHeaderBorder;
    font-size: 12px;
  }
  .footer-actions { display: flex; gap: 8px; }
  .footer-btn {
    background: #185C37;
    color: #FFFFFF;
    border: none;
    border-radius: 8px;
    padding: 7px 12px;
    font-size: 12px;
    font-weight: 600;
  }
  .footer-btn.secondary {
    background: #334155;
  }
  $styleClassesCss
</style>
</head>
<body contenteditable="false">
<div id="scroller">
  <div id="zoom-wrap">
    <table class="xl-grid" id="xl-table" contenteditable="false">
      $colGroupHtml
      $headerRowHtml
      $bodyRowsHtml
    </table>
    <input id="inline-editor" type="text" autocomplete="off" autocorrect="off" autocapitalize="off" spellcheck="false"/>
    $footerControlsHtml
  </div>
</div>
<script>
(function() {
  var scroller = document.getElementById('scroller');
  var zoomWrap = document.getElementById('zoom-wrap');
  var table = document.getElementById('xl-table');
  var inlineInput = document.getElementById('inline-editor');

  var editMode = ${if (isEditMode) "true" else "false"};
  var rangeSelectMode = false;
  var formulaPickMode = ${if (formulaPickMode) "true" else "false"};
  var formulaPickAnchor = null;
  var selectedCell = null;
  var activeColTh = null;
  var activeRowTh = null;
  var rangeStart = { r: $initStartR, c: $initStartC };
  var rangeEnd = { r: $initEndR, c: $initEndC };
  var rangeCells = [];
  var currentZoom = 1.0;

  var inlineTarget = null;
  var lastTapCell = null;
  var lastTapTime = 0;

  var searchMatches = [];
  var searchIdx = -1;

  function applyZoom(scale, notify) {
    var clamped = Math.min(2.5, Math.max(0.5, scale));
    var prevZoom = currentZoom || 1.0;
    var ratio = clamped / prevZoom;
    var oldLeft = scroller.scrollLeft;
    var oldTop = scroller.scrollTop;

    currentZoom = clamped;
    zoomWrap.style.zoom = currentZoom.toFixed(3);

    scroller.scrollLeft = Math.max(0, Math.round(oldLeft * ratio));
    scroller.scrollTop = Math.max(0, Math.round(oldTop * ratio));

    if (notify && window.AndroidBridge && window.AndroidBridge.onZoomChanged) {
      window.AndroidBridge.onZoomChanged(currentZoom);
    }
  }

  function clearRangeHighlight() {
    for (var i = 0; i < rangeCells.length; i++) {
      rangeCells[i].classList.remove('in-range');
    }
    rangeCells = [];
  }

  function paintRangeHighlight(r1, c1, r2, c2) {
    clearRangeHighlight();
    var minR = Math.min(r1, r2), maxR = Math.max(r1, r2);
    var minC = Math.min(c1, c2), maxC = Math.max(c1, c2);
    if (minR === maxR && minC === maxC) return;
    var all = table.querySelectorAll('td.c');
    for (var i = 0; i < all.length; i++) {
      var td = all[i];
      var r = parseInt(td.getAttribute('data-r'), 10);
      var c = parseInt(td.getAttribute('data-c'), 10);
      if (r >= minR && r <= maxR && c >= minC && c <= maxC) {
        td.classList.add('in-range');
        rangeCells.push(td);
      }
    }
  }

  function closeInlineEditor(commit) {
    if (!inlineTarget) return;
    var td = inlineTarget;
    var newVal = inlineInput.value;
    inlineTarget = null;
    inlineInput.style.display = 'none';
    inlineInput.blur();
    if (commit && editMode) {
      var r = parseInt(td.getAttribute('data-r'), 10);
      var c = parseInt(td.getAttribute('data-c'), 10);
      if (window.AndroidBridge && window.AndroidBridge.onCellEdited) {
        window.AndroidBridge.onCellEdited(r, c, newVal);
      }
    }
  }

  function openInlineEditorFor(td) {
    if (!editMode || !td) return;
    inlineTarget = td;
    var f = td.getAttribute('data-f');
    var raw = td.getAttribute('data-raw');
    var val = (f && f.length > 0) ? f : (raw && raw.length > 0 ? raw : (td.textContent || ''));
    inlineInput.value = val;
    inlineInput.style.left = td.offsetLeft + 'px';
    inlineInput.style.top = td.offsetTop + 'px';
    inlineInput.style.width = Math.max(td.offsetWidth, 120) + 'px';
    inlineInput.style.height = Math.max(td.offsetHeight, 30) + 'px';
    inlineInput.style.display = 'block';
    setTimeout(function() {
      inlineInput.focus();
      try { inlineInput.setSelectionRange(inlineInput.value.length, inlineInput.value.length); } catch (e) {}
    }, 10);
  }

  inlineInput.addEventListener('keydown', function(e) {
    if (e.key === 'Enter') {
      e.preventDefault();
      closeInlineEditor(true);
    } else if (e.key === 'Escape') {
      e.preventDefault();
      closeInlineEditor(false);
    }
  });

  inlineInput.addEventListener('blur', function() {
    if (inlineTarget) closeInlineEditor(true);
  });

  function selectCellEl(td, notify, extendRange) {
    if (!td) return;
    if (inlineTarget && inlineTarget !== td) {
      closeInlineEditor(true);
    }
    var r = parseInt(td.getAttribute('data-r'), 10) || 0;
    var c = parseInt(td.getAttribute('data-c'), 10) || 0;
    var addr = td.getAttribute('data-a') || 'A1';

    if (formulaPickMode && editMode && notify) {
      if (rangeSelectMode && formulaPickAnchor) {
        paintRangeHighlight(formulaPickAnchor.r, formulaPickAnchor.c, r, c);
        if (window.AndroidBridge && window.AndroidBridge.onFormulaRefPicked) {
          window.AndroidBridge.onFormulaRefPicked(formulaPickAnchor.addr + ':' + addr);
        }
      } else {
        formulaPickAnchor = { r: r, c: c, addr: addr };
        if (window.AndroidBridge && window.AndroidBridge.onFormulaRefPicked) {
          window.AndroidBridge.onFormulaRefPicked(addr);
        }
      }
      return;
    }

    if (extendRange && editMode) {
      rangeEnd = { r: r, c: c };
      paintRangeHighlight(rangeStart.r, rangeStart.c, rangeEnd.r, rangeEnd.c);
      if (notify && window.AndroidBridge && window.AndroidBridge.onRangeSelected) {
        window.AndroidBridge.onRangeSelected(rangeStart.r, rangeStart.c, rangeEnd.r, rangeEnd.c);
      }
      return;
    }

    if (selectedCell) selectedCell.classList.remove('selected');
    if (activeColTh) activeColTh.classList.remove('hdr-active');
    if (activeRowTh) activeRowTh.classList.remove('hdr-active');

    selectedCell = td;
    selectedCell.classList.add('selected');
    rangeStart = { r: r, c: c };
    rangeEnd = { r: r, c: c };
    clearRangeHighlight();

    activeColTh = table.querySelector('th.col-th[data-col="' + c + '"]');
    activeRowTh = table.querySelector('th.row-th[data-row="' + r + '"]');
    if (activeColTh) activeColTh.classList.add('hdr-active');
    if (activeRowTh) activeRowTh.classList.add('hdr-active');

    if (notify && window.AndroidBridge) {
      var formula = td.getAttribute('data-f') || '';
      var display = td.textContent || '';
      if (window.AndroidBridge.onCellSelected) {
        window.AndroidBridge.onCellSelected(addr, formula, display);
      }
      if (window.AndroidBridge.onRangeSelected) {
        window.AndroidBridge.onRangeSelected(r, c, r, c);
      }
    }
  }

  table.addEventListener('click', function(e) {
    if (e.target && (e.target.classList.contains('col-resizer') || e.target.classList.contains('row-resizer') || e.target.classList.contains('filter-btn'))) {
      return;
    }
    var td = e.target.closest ? e.target.closest('td.c') : null;
    if (!td) return;
    var now = Date.now();
    var isDoubleTap = (lastTapCell === td && (now - lastTapTime) < 380);
    lastTapCell = td;
    lastTapTime = now;

    if (editMode && !formulaPickMode && isDoubleTap && !rangeSelectMode) {
      selectCellEl(td, true, false);
      openInlineEditorFor(td);
      return;
    }
    selectCellEl(td, true, rangeSelectMode && editMode);
  });

  // Column & Row touch drag-resize + double-tap AutoFit on column header border
  var resizingCol = null;
  var resizingRow = null;
  var resizeStartX = 0;
  var resizeStartY = 0;
  var resizeStartSize = 0;
  var lastColBorderTap = { col: -1, time: 0 };

  function startColResize(colIdx, clientX) {
    var colEl = document.getElementById('col-el-' + colIdx);
    if (!colEl) return;
    resizingCol = { col: colIdx, el: colEl };
    resizeStartX = clientX;
    resizeStartSize = parseInt(colEl.style.width, 10) || 76;
  }

  function startRowResize(rowIdx, clientY) {
    var trEl = document.getElementById('row-tr-' + rowIdx);
    if (!trEl) return;
    resizingRow = { row: rowIdx, el: trEl };
    resizeStartY = clientY;
    resizeStartSize = parseInt(trEl.style.height, 10) || 24;
  }

  table.addEventListener('touchstart', function(e) {
    if (e.touches.length !== 1) return;
    var t = e.target;
    if (t && t.classList && t.classList.contains('col-resizer')) {
      var colIdx = parseInt(t.getAttribute('data-col'), 10);
      var now = Date.now();
      if (lastColBorderTap.col === colIdx && (now - lastColBorderTap.time) < 360) {
        lastColBorderTap = { col: -1, time: 0 };
        if (window.AndroidBridge && window.AndroidBridge.onColumnAutoFit) {
          window.AndroidBridge.onColumnAutoFit(colIdx);
        }
        e.preventDefault();
        return;
      }
      lastColBorderTap = { col: colIdx, time: now };
      startColResize(colIdx, e.touches[0].clientX);
      e.preventDefault();
    } else if (t && t.classList && t.classList.contains('row-resizer')) {
      var rowIdx = parseInt(t.getAttribute('data-row'), 10);
      startRowResize(rowIdx, e.touches[0].clientY);
      e.preventDefault();
    }
  }, { passive: false });

  table.addEventListener('dblclick', function(e) {
    var t = e.target;
    if (t && t.classList && t.classList.contains('col-resizer')) {
      var colIdx = parseInt(t.getAttribute('data-col'), 10);
      if (window.AndroidBridge && window.AndroidBridge.onColumnAutoFit) {
        window.AndroidBridge.onColumnAutoFit(colIdx);
      }
    }
  });

  window.addEventListener('touchmove', function(e) {
    if (resizingCol && e.touches.length === 1) {
      e.preventDefault();
      var dx = (e.touches[0].clientX - resizeStartX) / (currentZoom || 1.0);
      var nextW = Math.min(520, Math.max(36, Math.round(resizeStartSize + dx)));
      resizingCol.el.style.width = nextW + 'px';
      resizingCol.latest = nextW;
    } else if (resizingRow && e.touches.length === 1) {
      e.preventDefault();
      var dy = (e.touches[0].clientY - resizeStartY) / (currentZoom || 1.0);
      var nextH = Math.min(320, Math.max(18, Math.round(resizeStartSize + dy)));
      resizingRow.el.style.height = nextH + 'px';
      resizingRow.latest = nextH;
    }
  }, { passive: false });

  window.addEventListener('touchend', function() {
    if (resizingCol) {
      var doneCol = resizingCol;
      resizingCol = null;
      if (doneCol.latest && window.AndroidBridge && window.AndroidBridge.onColumnResized) {
        window.AndroidBridge.onColumnResized(doneCol.col, doneCol.latest);
      }
    }
    if (resizingRow) {
      var doneRow = resizingRow;
      resizingRow = null;
      if (doneRow.latest && window.AndroidBridge && window.AndroidBridge.onRowResized) {
        window.AndroidBridge.onRowResized(doneRow.row, doneRow.latest);
      }
    }
  });

  // Restore initial selection & range without resetting scroll
  var initTd = table.querySelector('td.c[data-r="' + $initStartR + '"][data-c="' + $initStartC + '"]') || table.querySelector('td.c');
  if (initTd) {
    selectCellEl(initTd, false, false);
    if ($initStartR !== $initEndR || $initStartC !== $initEndC) {
      rangeStart = { r: $initStartR, c: $initStartC };
      rangeEnd = { r: $initEndR, c: $initEndC };
      paintRangeHighlight($initStartR, $initStartC, $initEndR, $initEndC);
    }
  }

  if ($initialScrollX > 0 || $initialScrollY > 0) {
    scroller.scrollLeft = $initialScrollX;
    scroller.scrollTop = $initialScrollY;
  }

  var scrollTimer = null;
  scroller.addEventListener('scroll', function() {
    if (scrollTimer) return;
    scrollTimer = setTimeout(function() {
      scrollTimer = null;
      if (window.AndroidBridge && window.AndroidBridge.onScrollChanged) {
        window.AndroidBridge.onScrollChanged(Math.round(scroller.scrollLeft), Math.round(scroller.scrollTop));
      }
    }, 180);
  }, { passive: true });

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
      applyZoom(pinchStartZoom * (d / pinchStartDist), true);
    }
  }, { passive: false });

  window.setEditMode = function(enabled) {
    editMode = !!enabled;
    if (!editMode) {
      rangeSelectMode = false;
      formulaPickMode = false;
      formulaPickAnchor = null;
      closeInlineEditor(false);
      clearRangeHighlight();
    }
  };

  window.setRangeSelectMode = function(enabled) {
    rangeSelectMode = !!enabled;
  };

  window.setFormulaPickMode = function(enabled) {
    formulaPickMode = !!enabled;
    if (!formulaPickMode) formulaPickAnchor = null;
  };

  window.setSelectionRange = function(r1, c1, r2, c2) {
    rangeStart = { r: r1, c: c1 };
    rangeEnd = { r: r2, c: c2 };
    var td = table.querySelector('td.c[data-r="' + r1 + '"][data-c="' + c1 + '"]');
    if (td) {
      if (selectedCell) selectedCell.classList.remove('selected');
      selectedCell = td;
      selectedCell.classList.add('selected');
    }
    paintRangeHighlight(r1, c1, r2, c2);
  };

  window.openInlineEditor = function() {
    if (editMode && selectedCell) openInlineEditorFor(selectedCell);
  };

  window.restoreScrollPos = function(x, y) {
    scroller.scrollLeft = Math.max(0, x || 0);
    scroller.scrollTop = Math.max(0, y || 0);
  };

  window.setExcelZoom = function(scale) {
    var num = parseFloat(scale);
    if (!isNaN(num)) applyZoom(num, true);
  };

  window.resetExcelZoom = function() { applyZoom(1.0, true); };

  window.requestLoadMore = function() {
    if (window.AndroidBridge && window.AndroidBridge.onLoadMoreRows) {
      window.AndroidBridge.onLoadMoreRows();
    }
  };

  window.requestExpandRows = function() {
    if (window.AndroidBridge && window.AndroidBridge.onExpandRows) {
      window.AndroidBridge.onExpandRows();
    }
  };

  window.requestExpandCols = function() {
    if (window.AndroidBridge && window.AndroidBridge.onExpandCols) {
      window.AndroidBridge.onExpandCols();
    }
  };

  window.requestAutoFilter = function(colIdx) {
    if (window.AndroidBridge && window.AndroidBridge.onAutoFilterClick) {
      window.AndroidBridge.onAutoFilterClick(colIdx);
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
    selectCellEl(el, true, false);
    try { el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' }); } catch (err) { el.scrollIntoView(); }
    if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) {
      window.AndroidBridge.onSearchStatus(searchIdx + 1, searchMatches.length);
    }
  }

  window.searchSheet = function(rawQuery) {
    clearSearchHighlights();
    var q = (rawQuery || '').trim().toLowerCase();
    if (!q) {
      if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) window.AndroidBridge.onSearchStatus(0, 0);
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
    if (searchMatches.length > 0) focusSearchMatch(0);
    else if (window.AndroidBridge && window.AndroidBridge.onSearchStatus) window.AndroidBridge.onSearchStatus(0, 0);
  };

  window.nextSearchMatch = function() { if (searchMatches.length > 0) focusSearchMatch(searchIdx + 1); };
  window.prevSearchMatch = function() { if (searchMatches.length > 0) focusSearchMatch(searchIdx - 1); };
})();
</script>
</body>
</html>"""
  }

  private fun appendMergedOuterBorders(
    sb: StringBuilder,
    merge: XlsxMergeRegion,
    masterStyle: XlsxCellStyle?,
    sheet: XlsxWorksheet,
    styles: List<XlsxCellStyle>,
  ) {
    fun styleAt(r: Int, c: Int): XlsxCellStyle? {
      val cell = sheet.cellsByRow[r]?.get(c) ?: return null
      return styles.getOrNull(cell.styleIndex)
    }

    if (masterStyle?.borderRight == null && merge.colSpan > 1) {
      val edge = styleAt(merge.startRow, merge.endCol)?.borderRight
        ?: styleAt(merge.endRow, merge.endCol)?.borderRight
      edge?.let { sb.append("border-right:").append(borderCss(it)).append(';') }
    }
    if (masterStyle?.borderBottom == null && merge.rowSpan > 1) {
      val edge = styleAt(merge.endRow, merge.startCol)?.borderBottom
        ?: styleAt(merge.endRow, merge.endCol)?.borderBottom
      edge?.let { sb.append("border-bottom:").append(borderCss(it)).append(';') }
    }
    if (masterStyle?.borderTop == null && merge.colSpan > 1) {
      val edge = styleAt(merge.startRow, merge.endCol)?.borderTop
      edge?.let { sb.append("border-top:").append(borderCss(it)).append(';') }
    }
    if (masterStyle?.borderLeft == null && merge.rowSpan > 1) {
      val edge = styleAt(merge.endRow, merge.startCol)?.borderLeft
      edge?.let { sb.append("border-left:").append(borderCss(it)).append(';') }
    }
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
      if (s.indentLevel > 0) {
        rules.append("padding-left:${5 + s.indentLevel * 10}px;")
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
