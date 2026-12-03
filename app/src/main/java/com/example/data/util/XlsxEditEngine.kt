package com.example.data.util

import java.math.BigDecimal
import java.util.Locale
import kotlin.math.roundToInt

data class XlsxRange(
  val startRow: Int,
  val startCol: Int,
  val endRow: Int,
  val endCol: Int,
) {
  val minRow: Int get() = minOf(startRow, endRow).coerceAtLeast(0)
  val maxRow: Int get() = maxOf(startRow, endRow).coerceAtLeast(0)
  val minCol: Int get() = minOf(startCol, endCol).coerceAtLeast(0)
  val maxCol: Int get() = maxOf(startCol, endCol).coerceAtLeast(0)
  val isSingleCell: Boolean get() = minRow == maxRow && minCol == maxCol
  val cellCount: Int get() = (maxRow - minRow + 1) * (maxCol - minCol + 1)

  fun contains(row: Int, col: Int): Boolean =
    row in minRow..maxRow && col in minCol..maxCol

  fun toRefLabel(): String {
    val startRef = "${XlsxPcParser.colIndexToLetters(minCol)}${minRow + 1}"
    return if (isSingleCell) {
      startRef
    } else {
      val endRef = "${XlsxPcParser.colIndexToLetters(maxCol)}${maxRow + 1}"
      "$startRef:$endRef"
    }
  }
}

enum class XlsxBorderPreset(val labelVi: String) {
  ALL("Tất cả viền"),
  OUTER("Viền ngoài"),
  OUTER_THICK("Viền ngoài đậm"),
  BOTTOM_DOUBLE("Viền đôi dưới"),
  TOP_ONLY("Chỉ viền trên"),
  BOTTOM_ONLY("Chỉ viền dưới"),
  NONE("Xóa viền"),
}

enum class XlsxClearMode(val labelVi: String) {
  CONTENTS("Xóa nội dung"),
  FORMATS("Xóa định dạng"),
  ALL("Xóa tất cả"),
}

enum class XlsxNumberFormatPreset(
  val labelVi: String,
  val shortLabel: String,
  val numFmtId: Int,
  val formatCode: String,
) {
  GENERAL("Chung (General)", "Chung", 0, "General"),
  TEXT("Văn bản (@)", "Văn bản", 49, "@"),
  THOUSANDS("Số nguyên (#,##0)", "#,##0", 3, "#,##0"),
  DECIMAL("Thập phân (#,##0.00)", "0.00", 4, "#,##0.00"),
  CURRENCY_VND("Tiền tệ (#,##0 ₫)", "VND ₫", 164, "#,##0 \"₫\""),
  PERCENT("Phần trăm (0.0%)", "0.0%", 10, "0.0%"),
  DATE("Ngày (dd/MM/yyyy)", "Ngày", 14, "dd/MM/yyyy"),
}

data class XlsxClipboardCell(
  val rowOffset: Int,
  val colOffset: Int,
  val displayText: String,
  val formula: String?,
  val rawValue: String,
  val isNumeric: Boolean,
  val isForceText: Boolean,
  val style: XlsxCellStyle?,
)

data class XlsxClipboardData(
  val rowCount: Int,
  val colCount: Int,
  val cells: List<XlsxClipboardCell>,
  val isCut: Boolean = false,
  val sourceSheetIndex: Int = 0,
  val sourceRange: XlsxRange? = null,
)

/**
 * Pure-Kotlin offline PC Excel Editing Engine.
 * - Preserves leading zeros on CCCD, phone numbers, codes, apostrophe-prefixed text, and '@' cells.
 * - Delegates live formula evaluation (35+ Math/Stats/Logic/Lookup/Text/Date functions) to [XlsxFormulaEngine].
 * - Never mutates original style indices (0..originalStyleCount-1); only appends new styles cleanly.
 * - Supports full PC Excel operations: Copy/Cut/Paste/Paste Values, Format Painter, Borders, Decimals,
 *   Indent, Clear, Hide/Unhide, Expand Grid, AutoFit, AutoSum, Fill Down/Right, Sheet Duplicate/Delete/TabColor.
 */
object XlsxEditEngine {
  private val leadingZeroDigitsRegex = Regex("^0\\d+$")
  private val leadingZeroSignedRegex = Regex("^\\+\\d{6,}$")
  private val cellRefRegex = Regex("""\$?([A-Za-z]+)\$?(\d+)""")

  fun shouldForceText(rawInput: String, currentStyle: XlsxCellStyle?): Boolean {
    if (rawInput.startsWith("'")) return true
    if (currentStyle != null && (currentStyle.numFmtId == 49 || currentStyle.formatCode == "@")) {
      return !rawInput.startsWith("=")
    }
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty() || trimmed.startsWith("=")) return false
    if (leadingZeroDigitsRegex.matches(trimmed)) return true
    if (leadingZeroSignedRegex.matches(trimmed)) return true
    return false
  }

  fun editCell(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    row: Int,
    col: Int,
    userInput: String,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || row < 0 || col < 0) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val existingCell = sheet.cellsByRow[row]?.get(col)
    val styleIdx = existingCell?.styleIndex?.takeIf { it in workbook.styles.indices } ?: 0
    val style = workbook.styles.getOrNull(styleIdx)
    val addr = "${XlsxPcParser.colIndexToLetters(col)}${row + 1}"

    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)
    val rowMap = nextCellsByRow.getOrPut(row) { HashMap() }

    if (userInput.isEmpty()) {
      if (styleIdx > 0) {
        rowMap[col] = XlsxCell(
          row = row,
          col = col,
          address = addr,
          displayText = "",
          formula = null,
          rawValue = "",
          isNumeric = false,
          styleIndex = styleIdx,
          isForceText = false,
        )
      } else {
        rowMap.remove(col)
        if (rowMap.isEmpty()) nextCellsByRow.remove(row)
      }
    } else if (userInput.startsWith("'")) {
      val literal = userInput.substring(1)
      rowMap[col] = XlsxCell(
        row = row,
        col = col,
        address = addr,
        displayText = literal,
        formula = null,
        rawValue = literal,
        isNumeric = false,
        styleIndex = styleIdx,
        isForceText = true,
      )
    } else if (userInput.startsWith("=") && userInput.length > 1) {
      rowMap[col] = XlsxCell(
        row = row,
        col = col,
        address = addr,
        displayText = "",
        formula = userInput,
        rawValue = "",
        isNumeric = false,
        styleIndex = styleIdx,
        isForceText = false,
      )
    } else if (shouldForceText(userInput, style)) {
      rowMap[col] = XlsxCell(
        row = row,
        col = col,
        address = addr,
        displayText = userInput,
        formula = null,
        rawValue = userInput,
        isNumeric = false,
        styleIndex = styleIdx,
        isForceText = true,
      )
    } else {
      val trimmed = userInput.trim()
      val bd = XlsxNumberFormatter.parseExactBigDecimalOrNull(trimmed)
      if (bd != null && !leadingZeroDigitsRegex.matches(trimmed)) {
        val plainRaw = bd.stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }
        val display = XlsxNumberFormatter.formatNumericCell(
          raw = plainRaw,
          numFmtId = style?.numFmtId ?: 0,
          customFormatCode = style?.formatCode,
          isDate1904 = workbook.isDate1904,
        )
        rowMap[col] = XlsxCell(
          row = row,
          col = col,
          address = addr,
          displayText = display,
          formula = null,
          rawValue = plainRaw,
          isNumeric = true,
          styleIndex = styleIdx,
          isForceText = false,
        )
      } else {
        rowMap[col] = XlsxCell(
          row = row,
          col = col,
          address = addr,
          displayText = userInput,
          formula = null,
          rawValue = userInput,
          isNumeric = false,
          styleIndex = styleIdx,
          isForceText = true,
        )
      }
    }

    val updatedSheet = sheet.copy(
      rowCount = maxOf(sheet.rowCount, row + 1),
      colCount = maxOf(sheet.colCount, col + 1),
      cellsByRow = nextCellsByRow,
    )
    val recalculated = recalculateSheet(updatedSheet, workbook.styles, workbook.isDate1904)
    return replaceSheet(workbook, sheetIndex, recalculated)
  }

  fun clearRangeContents(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
  ): XlsxWorkbookDocument = clearRange(workbook, sheetIndex, range, XlsxClearMode.CONTENTS)

  fun clearRange(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
    mode: XlsxClearMode,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)

    for (r in range.minRow..range.maxRow) {
      val rowMap = nextCellsByRow[r] ?: continue
      for (c in range.minCol..range.maxCol) {
        val existing = rowMap[c] ?: continue
        when (mode) {
          XlsxClearMode.CONTENTS -> {
            if (existing.styleIndex > 0) {
              rowMap[c] = existing.copy(
                displayText = "",
                formula = null,
                rawValue = "",
                isNumeric = false,
                isForceText = false,
              )
            } else {
              rowMap.remove(c)
            }
          }
          XlsxClearMode.FORMATS -> {
            val formatted = if (existing.isNumeric && existing.rawValue.isNotBlank()) {
              XlsxNumberFormatter.formatNumericCell(existing.rawValue, 0, "General", workbook.isDate1904)
            } else existing.displayText
            rowMap[c] = existing.copy(styleIndex = 0, displayText = formatted)
          }
          XlsxClearMode.ALL -> {
            rowMap.remove(c)
          }
        }
      }
      if (rowMap.isEmpty()) nextCellsByRow.remove(r)
    }

    val updated = sheet.copy(cellsByRow = nextCellsByRow)
    return replaceSheet(workbook, sheetIndex, recalculateSheet(updated, workbook.styles, workbook.isDate1904))
  }

  fun copyRange(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
    isCut: Boolean = false,
  ): XlsxClipboardData? {
    if (sheetIndex !in workbook.sheets.indices) return null
    val sheet = workbook.sheets[sheetIndex]
    val items = mutableListOf<XlsxClipboardCell>()
    for (r in range.minRow..range.maxRow) {
      for (c in range.minCol..range.maxCol) {
        val cell = sheet.cellsByRow[r]?.get(c)
        val style = cell?.styleIndex?.let { workbook.styles.getOrNull(it) }
        if (cell != null) {
          items.add(
            XlsxClipboardCell(
              rowOffset = r - range.minRow,
              colOffset = c - range.minCol,
              displayText = cell.displayText,
              formula = cell.formula,
              rawValue = cell.rawValue,
              isNumeric = cell.isNumeric,
              isForceText = cell.isForceText,
              style = style,
            )
          )
        }
      }
    }
    return XlsxClipboardData(
      rowCount = range.maxRow - range.minRow + 1,
      colCount = range.maxCol - range.minCol + 1,
      cells = items,
      isCut = isCut,
      sourceSheetIndex = sheetIndex,
      sourceRange = range,
    )
  }

  fun pasteRange(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    targetRow: Int,
    targetCol: Int,
    clipboard: XlsxClipboardData,
    valuesOnly: Boolean = false,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    var working = workbook
    val rowDelta = clipboard.sourceRange?.let { targetRow - it.minRow } ?: 0
    val colDelta = clipboard.sourceRange?.let { targetCol - it.minCol } ?: 0

    if (clipboard.isCut && clipboard.sourceRange != null) {
      working = clearRange(working, clipboard.sourceSheetIndex, clipboard.sourceRange, XlsxClearMode.ALL)
    }

    val sheet = working.sheets[sheetIndex]
    val nextStyles = working.styles.toMutableList()
    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)

    // Clear destination footprint first
    for (dr in 0 until clipboard.rowCount) {
      for (dc in 0 until clipboard.colCount) {
        val r = targetRow + dr
        val c = targetCol + dc
        if (!valuesOnly) {
          nextCellsByRow[r]?.remove(c)
        }
      }
    }

    for (item in clipboard.cells) {
      val r = targetRow + item.rowOffset
      val c = targetCol + item.colOffset
      val addr = "${XlsxPcParser.colIndexToLetters(c)}${r + 1}"
      val rowMap = nextCellsByRow.getOrPut(r) { HashMap() }
      val existingStyleIdx = rowMap[c]?.styleIndex?.takeIf { it in nextStyles.indices } ?: 0
      val destStyleIdx = if (valuesOnly || item.style == null) {
        existingStyleIdx
      } else {
        resolveOrAppendStyle(nextStyles, item.style)
      }
      val shiftedFormula = if (valuesOnly) null else item.formula?.let {
        shiftRelativeFormula(it, rowDelta, colDelta)
      }
      val destStyle = nextStyles.getOrNull(destStyleIdx)
      val display = if (shiftedFormula == null && item.isNumeric && item.rawValue.isNotBlank()) {
        XlsxNumberFormatter.formatNumericCell(item.rawValue, destStyle?.numFmtId ?: 0, destStyle?.formatCode, working.isDate1904)
      } else {
        item.displayText
      }
      rowMap[c] = XlsxCell(
        row = r,
        col = c,
        address = addr,
        displayText = display,
        formula = shiftedFormula,
        rawValue = item.rawValue,
        isNumeric = item.isNumeric,
        styleIndex = destStyleIdx,
        isForceText = item.isForceText,
      )
    }

    val updatedSheet = sheet.copy(
      rowCount = maxOf(sheet.rowCount, targetRow + clipboard.rowCount),
      colCount = maxOf(sheet.colCount, targetCol + clipboard.colCount),
      cellsByRow = nextCellsByRow,
    )
    val recalculated = recalculateSheet(updatedSheet, nextStyles, working.isDate1904)
    return working.copy(
      styles = nextStyles,
      sheets = working.sheets.mapIndexed { idx, ws -> if (idx == sheetIndex) recalculated else ws },
    )
  }

  fun applyFormatPainter(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    targetRange: XlsxRange,
    sourceStyle: XlsxCellStyle,
  ): XlsxWorkbookDocument = applyStyleToRange(workbook, sheetIndex, targetRange) { sourceStyle }

  fun recalculateSheet(
    sheet: XlsxWorksheet,
    styles: List<XlsxCellStyle>,
    isDate1904: Boolean,
  ): XlsxWorksheet {
    val hasAnyFormula = sheet.cellsByRow.values.any { rowMap ->
      rowMap.values.any { !it.formula.isNullOrBlank() }
    }
    if (!hasAnyFormula) return sheet

    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)
    val evalCache = HashMap<Long, String>()

    fun evalCellAt(r: Int, c: Int, visited: Set<Long>): String {
      val key = cellKey(r, c)
      evalCache[key]?.let { return it }
      val cell = nextCellsByRow[r]?.get(c) ?: return ""
      val formula = cell.formula
      if (formula.isNullOrBlank()) {
        return if (cell.isNumeric && cell.rawValue.isNotBlank()) cell.rawValue else cell.displayText
      }
      if (key in visited) return "#REF!"
      val expr = formula.removePrefix("=").trim()
      val result = XlsxFormulaEngine.evaluate(expr, visited + key, isDate1904, ::evalCellAt)
      evalCache[key] = result
      return result
    }

    for ((r, rowMap) in nextCellsByRow) {
      for ((c, cell) in rowMap.toList()) {
        if (!cell.formula.isNullOrBlank()) {
          val evaluated = runCatching { evalCellAt(r, c, emptySet()) }.getOrDefault("#ERR!")
          val style = styles.getOrNull(cell.styleIndex)
          val bd = if (!evaluated.startsWith("#")) XlsxNumberFormatter.parseExactBigDecimalOrNull(evaluated) else null
          if (bd != null) {
            val plainRaw = bd.stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }
            val disp = XlsxNumberFormatter.formatNumericCell(
              raw = plainRaw,
              numFmtId = style?.numFmtId ?: 0,
              customFormatCode = style?.formatCode,
              isDate1904 = isDate1904,
            )
            rowMap[c] = cell.copy(
              rawValue = plainRaw,
              displayText = disp,
              isNumeric = true,
            )
          } else {
            rowMap[c] = cell.copy(
              rawValue = evaluated,
              displayText = evaluated,
              isNumeric = false,
            )
          }
        }
      }
    }

    return sheet.copy(cellsByRow = nextCellsByRow)
  }

  fun applyStyleToRange(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
    transform: (XlsxCellStyle) -> XlsxCellStyle,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextStyles = workbook.styles.toMutableList()
    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)

    for (r in range.minRow..range.maxRow) {
      val rowMap = nextCellsByRow.getOrPut(r) { HashMap() }
      for (c in range.minCol..range.maxCol) {
        val existing = rowMap[c]
        val curStyleIdx = existing?.styleIndex?.takeIf { it in nextStyles.indices } ?: 0
        val curStyle = nextStyles[curStyleIdx]
        val newStyle = transform(curStyle)
        val newStyleIdx = resolveOrAppendStyle(nextStyles, newStyle)
        val addr = existing?.address ?: "${XlsxPcParser.colIndexToLetters(c)}${r + 1}"

        val baseCell = existing ?: XlsxCell(
          row = r,
          col = c,
          address = addr,
          displayText = "",
          formula = null,
          rawValue = "",
          isNumeric = false,
          styleIndex = newStyleIdx,
        )

        val reformatted = if (newStyle.numFmtId == 49 || newStyle.formatCode == "@") {
          baseCell.copy(
            styleIndex = newStyleIdx,
            isForceText = baseCell.formula == null,
            isNumeric = if (baseCell.formula == null) false else baseCell.isNumeric,
            displayText = if (baseCell.formula == null && baseCell.rawValue.isNotBlank() && baseCell.isNumeric) {
              baseCell.rawValue
            } else {
              baseCell.displayText
            },
          )
        } else if (baseCell.isNumeric && baseCell.rawValue.isNotBlank()) {
          val disp = XlsxNumberFormatter.formatNumericCell(
            raw = baseCell.rawValue,
            numFmtId = newStyle.numFmtId,
            customFormatCode = newStyle.formatCode,
            isDate1904 = workbook.isDate1904,
          )
          baseCell.copy(styleIndex = newStyleIdx, displayText = disp)
        } else {
          baseCell.copy(styleIndex = newStyleIdx)
        }

        rowMap[c] = reformatted
      }
    }

    val updatedSheet = sheet.copy(
      rowCount = maxOf(sheet.rowCount, range.maxRow + 1),
      colCount = maxOf(sheet.colCount, range.maxCol + 1),
      cellsByRow = nextCellsByRow,
    )
    return workbook.copy(
      styles = nextStyles,
      sheets = workbook.sheets.mapIndexed { idx, ws -> if (idx == sheetIndex) updatedSheet else ws },
    )
  }

  fun adjustDecimalPlaces(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
    delta: Int,
  ): XlsxWorkbookDocument {
    return applyStyleToRange(workbook, sheetIndex, range) { cur ->
      val code = cur.formatCode ?: when (cur.numFmtId) {
        3 -> "#,##0"
        4 -> "#,##0.00"
        9 -> "0%"
        10 -> "0.00%"
        else -> "#,##0"
      }
      val isPercent = code.contains('%')
      val isVnd = code.contains('₫')
      val dotIdx = code.indexOf('.')
      val currentDecimals = if (dotIdx >= 0) {
        code.substring(dotIdx + 1).takeWhile { it == '0' || it == '#' }.length
      } else 0
      val nextDecimals = (currentDecimals + delta).coerceIn(0, 6)
      val decPart = if (nextDecimals > 0) ".${"0".repeat(nextDecimals)}" else ""
      val nextCode = when {
        isPercent -> "0$decPart%"
        isVnd -> "#,##0$decPart \"₫\""
        else -> "#,##0$decPart"
      }
      val nextFmtId = when (nextCode) {
        "#,##0" -> 3
        "#,##0.00" -> 4
        "0%" -> 9
        "0.00%" -> 10
        else -> 165 + nextDecimals + (if (isPercent) 10 else 0) + (if (isVnd) 20 else 0)
      }
      cur.copy(numFmtId = nextFmtId, formatCode = nextCode)
    }
  }

  fun adjustIndent(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
    delta: Int,
  ): XlsxWorkbookDocument {
    return applyStyleToRange(workbook, sheetIndex, range) { cur ->
      cur.copy(indentLevel = (cur.indentLevel + delta).coerceIn(0, 8))
    }
  }

  fun applyBordersToRange(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
    preset: XlsxBorderPreset,
    colorHex: String = "#334155",
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextStyles = workbook.styles.toMutableList()
    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)

    val thinEdge = XlsxBorderEdge(style = "thin", colorHex = colorHex)
    val mediumEdge = XlsxBorderEdge(style = "medium", colorHex = colorHex)
    val thickEdge = XlsxBorderEdge(style = "thick", colorHex = colorHex)
    val doubleEdge = XlsxBorderEdge(style = "double", colorHex = colorHex)

    for (r in range.minRow..range.maxRow) {
      val rowMap = nextCellsByRow.getOrPut(r) { HashMap() }
      for (c in range.minCol..range.maxCol) {
        val existing = rowMap[c]
        val curStyleIdx = existing?.styleIndex?.takeIf { it in nextStyles.indices } ?: 0
        val curStyle = nextStyles[curStyleIdx]
        val newStyle = when (preset) {
          XlsxBorderPreset.ALL -> curStyle.copy(
            borderTop = thinEdge,
            borderRight = thinEdge,
            borderBottom = thinEdge,
            borderLeft = thinEdge,
          )
          XlsxBorderPreset.OUTER -> curStyle.copy(
            borderTop = if (r == range.minRow) mediumEdge else curStyle.borderTop,
            borderBottom = if (r == range.maxRow) mediumEdge else curStyle.borderBottom,
            borderLeft = if (c == range.minCol) mediumEdge else curStyle.borderLeft,
            borderRight = if (c == range.maxCol) mediumEdge else curStyle.borderRight,
          )
          XlsxBorderPreset.OUTER_THICK -> curStyle.copy(
            borderTop = if (r == range.minRow) thickEdge else curStyle.borderTop,
            borderBottom = if (r == range.maxRow) thickEdge else curStyle.borderBottom,
            borderLeft = if (c == range.minCol) thickEdge else curStyle.borderLeft,
            borderRight = if (c == range.maxCol) thickEdge else curStyle.borderRight,
          )
          XlsxBorderPreset.BOTTOM_DOUBLE -> curStyle.copy(
            borderBottom = if (r == range.maxRow) doubleEdge else curStyle.borderBottom,
          )
          XlsxBorderPreset.TOP_ONLY -> curStyle.copy(
            borderTop = if (r == range.minRow) thinEdge else curStyle.borderTop,
          )
          XlsxBorderPreset.BOTTOM_ONLY -> curStyle.copy(
            borderBottom = if (r == range.maxRow) thinEdge else curStyle.borderBottom,
          )
          XlsxBorderPreset.NONE -> curStyle.copy(
            borderTop = null,
            borderRight = null,
            borderBottom = null,
            borderLeft = null,
          )
        }
        val newStyleIdx = resolveOrAppendStyle(nextStyles, newStyle)
        val addr = existing?.address ?: "${XlsxPcParser.colIndexToLetters(c)}${r + 1}"
        rowMap[c] = (existing ?: XlsxCell(row = r, col = c, address = addr, displayText = ""))
          .copy(styleIndex = newStyleIdx)
      }
    }

    val updatedSheet = sheet.copy(
      rowCount = maxOf(sheet.rowCount, range.maxRow + 1),
      colCount = maxOf(sheet.colCount, range.maxCol + 1),
      cellsByRow = nextCellsByRow,
    )
    return workbook.copy(
      styles = nextStyles,
      sheets = workbook.sheets.mapIndexed { idx, ws -> if (idx == sheetIndex) updatedSheet else ws },
    )
  }

  fun toggleMergeRange(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val overlapping = sheet.merges.filter { m ->
      m.startRow <= range.maxRow && m.endRow >= range.minRow &&
        m.startCol <= range.maxCol && m.endCol >= range.minCol
    }

    if (overlapping.isNotEmpty()) {
      val remaining = sheet.merges.filterNot { it in overlapping }
      return replaceSheet(workbook, sheetIndex, sheet.copy(merges = remaining))
    }

    if (range.isSingleCell) return workbook

    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)
    var masterCell = nextCellsByRow[range.minRow]?.get(range.minCol)
    if (masterCell == null || masterCell.displayText.isBlank()) {
      outer@ for (r in range.minRow..range.maxRow) {
        for (c in range.minCol..range.maxCol) {
          val candidate = nextCellsByRow[r]?.get(c)
          if (candidate != null && (candidate.displayText.isNotBlank() || !candidate.formula.isNullOrBlank())) {
            masterCell = candidate.copy(
              row = range.minRow,
              col = range.minCol,
              address = "${XlsxPcParser.colIndexToLetters(range.minCol)}${range.minRow + 1}",
            )
            break@outer
          }
        }
      }
    }

    for (r in range.minRow..range.maxRow) {
      val rowMap = nextCellsByRow[r] ?: continue
      for (c in range.minCol..range.maxCol) {
        if (r == range.minRow && c == range.minCol) continue
        val slave = rowMap[c] ?: continue
        rowMap[c] = slave.copy(displayText = "", formula = null, rawValue = "", isNumeric = false)
      }
    }
    if (masterCell != null) {
      nextCellsByRow.getOrPut(range.minRow) { HashMap() }[range.minCol] = masterCell
    }

    val newMerge = XlsxMergeRegion(range.minRow, range.minCol, range.maxRow, range.maxCol)
    val updated = sheet.copy(
      rowCount = maxOf(sheet.rowCount, range.maxRow + 1),
      colCount = maxOf(sheet.colCount, range.maxCol + 1),
      merges = sheet.merges + newMerge,
      cellsByRow = nextCellsByRow,
    )
    return replaceSheet(workbook, sheetIndex, updated)
  }

  fun insertRow(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    atRow: Int,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val insertIdx = atRow.coerceIn(0, sheet.rowCount)

    val nextCells = LinkedHashMap<Int, MutableMap<Int, XlsxCell>>()
    for ((r, rowMap) in sheet.cellsByRow) {
      val targetR = if (r >= insertIdx) r + 1 else r
      val shiftedRow = HashMap<Int, XlsxCell>()
      for ((c, cell) in rowMap) {
        val shiftedFormula = cell.formula?.let { shiftFormulaRefs(it, rowDelta = 1, fromRow = insertIdx, colDelta = 0, fromCol = Int.MAX_VALUE) }
        shiftedRow[c] = cell.copy(
          row = targetR,
          address = "${XlsxPcParser.colIndexToLetters(c)}${targetR + 1}",
          formula = shiftedFormula,
        )
      }
      nextCells[targetR] = shiftedRow
    }

    val nextHeights = HashMap<Int, Int>()
    for ((r, h) in sheet.rowHeightsPx) {
      nextHeights[if (r >= insertIdx) r + 1 else r] = h
    }
    val nextHidden = sheet.hiddenRows.map { if (it >= insertIdx) it + 1 else it }.toSet()
    val nextMerges = sheet.merges.map { m ->
      when {
        m.startRow >= insertIdx -> m.copy(startRow = m.startRow + 1, endRow = m.endRow + 1)
        m.endRow >= insertIdx -> m.copy(endRow = m.endRow + 1)
        else -> m
      }
    }
    val nextFrozenRows = if (sheet.frozenRows > insertIdx) sheet.frozenRows + 1 else sheet.frozenRows

    val updated = sheet.copy(
      rowCount = sheet.rowCount + 1,
      frozenRows = nextFrozenRows,
      rowHeightsPx = nextHeights,
      hiddenRows = nextHidden,
      merges = nextMerges,
      cellsByRow = nextCells,
    )
    return replaceSheet(workbook, sheetIndex, recalculateSheet(updated, workbook.styles, workbook.isDate1904))
  }

  fun deleteRow(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    atRow: Int,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    if (sheet.rowCount <= 1 || atRow !in 0 until sheet.rowCount) return workbook

    val nextCells = LinkedHashMap<Int, MutableMap<Int, XlsxCell>>()
    for ((r, rowMap) in sheet.cellsByRow) {
      if (r == atRow) continue
      val targetR = if (r > atRow) r - 1 else r
      val shiftedRow = HashMap<Int, XlsxCell>()
      for ((c, cell) in rowMap) {
        val shiftedFormula = cell.formula?.let { shiftFormulaRefs(it, rowDelta = -1, fromRow = atRow + 1, colDelta = 0, fromCol = Int.MAX_VALUE) }
        shiftedRow[c] = cell.copy(
          row = targetR,
          address = "${XlsxPcParser.colIndexToLetters(c)}${targetR + 1}",
          formula = shiftedFormula,
        )
      }
      nextCells[targetR] = shiftedRow
    }

    val nextHeights = HashMap<Int, Int>()
    for ((r, h) in sheet.rowHeightsPx) {
      if (r == atRow) continue
      nextHeights[if (r > atRow) r - 1 else r] = h
    }
    val nextHidden = sheet.hiddenRows.mapNotNull { r ->
      when {
        r == atRow -> null
        r > atRow -> r - 1
        else -> r
      }
    }.toSet()
    val nextMerges = sheet.merges.mapNotNull { m ->
      val newStart = if (m.startRow > atRow) m.startRow - 1 else m.startRow
      val newEnd = if (m.endRow >= atRow) m.endRow - 1 else m.endRow
      if (newEnd < newStart || (newStart == newEnd && m.startCol == m.endCol)) null
      else m.copy(startRow = newStart, endRow = newEnd)
    }
    val nextFrozenRows = (if (sheet.frozenRows > atRow) sheet.frozenRows - 1 else sheet.frozenRows)
      .coerceIn(0, (sheet.rowCount - 2).coerceAtLeast(0))

    val updated = sheet.copy(
      rowCount = (sheet.rowCount - 1).coerceAtLeast(1),
      frozenRows = nextFrozenRows,
      rowHeightsPx = nextHeights,
      hiddenRows = nextHidden,
      merges = nextMerges,
      cellsByRow = nextCells,
    )
    return replaceSheet(workbook, sheetIndex, recalculateSheet(updated, workbook.styles, workbook.isDate1904))
  }

  fun insertCol(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    atCol: Int,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val insertIdx = atCol.coerceIn(0, sheet.colCount)

    val nextCells = LinkedHashMap<Int, MutableMap<Int, XlsxCell>>()
    for ((r, rowMap) in sheet.cellsByRow) {
      val shiftedRow = HashMap<Int, XlsxCell>()
      for ((c, cell) in rowMap) {
        val targetC = if (c >= insertIdx) c + 1 else c
        val shiftedFormula = cell.formula?.let { shiftFormulaRefs(it, rowDelta = 0, fromRow = Int.MAX_VALUE, colDelta = 1, fromCol = insertIdx) }
        shiftedRow[targetC] = cell.copy(
          col = targetC,
          address = "${XlsxPcParser.colIndexToLetters(targetC)}${r + 1}",
          formula = shiftedFormula,
        )
      }
      nextCells[r] = shiftedRow
    }

    val nextWidths = HashMap<Int, Int>()
    for ((c, w) in sheet.colWidthsPx) {
      nextWidths[if (c >= insertIdx) c + 1 else c] = w
    }
    val nextHidden = sheet.hiddenCols.map { if (it >= insertIdx) it + 1 else it }.toSet()
    val nextMerges = sheet.merges.map { m ->
      when {
        m.startCol >= insertIdx -> m.copy(startCol = m.startCol + 1, endCol = m.endCol + 1)
        m.endCol >= insertIdx -> m.copy(endCol = m.endCol + 1)
        else -> m
      }
    }
    val nextFrozenCols = if (sheet.frozenCols > insertIdx) sheet.frozenCols + 1 else sheet.frozenCols

    val updated = sheet.copy(
      colCount = (sheet.colCount + 1).coerceAtMost(XlsxPcParser.MAX_SHEET_COLS),
      frozenCols = nextFrozenCols,
      colWidthsPx = nextWidths,
      hiddenCols = nextHidden,
      merges = nextMerges,
      cellsByRow = nextCells,
    )
    return replaceSheet(workbook, sheetIndex, recalculateSheet(updated, workbook.styles, workbook.isDate1904))
  }

  fun deleteCol(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    atCol: Int,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    if (sheet.colCount <= 1 || atCol !in 0 until sheet.colCount) return workbook

    val nextCells = LinkedHashMap<Int, MutableMap<Int, XlsxCell>>()
    for ((r, rowMap) in sheet.cellsByRow) {
      val shiftedRow = HashMap<Int, XlsxCell>()
      for ((c, cell) in rowMap) {
        if (c == atCol) continue
        val targetC = if (c > atCol) c - 1 else c
        val shiftedFormula = cell.formula?.let { shiftFormulaRefs(it, rowDelta = 0, fromRow = Int.MAX_VALUE, colDelta = -1, fromCol = atCol + 1) }
        shiftedRow[targetC] = cell.copy(
          col = targetC,
          address = "${XlsxPcParser.colIndexToLetters(targetC)}${r + 1}",
          formula = shiftedFormula,
        )
      }
      if (shiftedRow.isNotEmpty()) nextCells[r] = shiftedRow
    }

    val nextWidths = HashMap<Int, Int>()
    for ((c, w) in sheet.colWidthsPx) {
      if (c == atCol) continue
      nextWidths[if (c > atCol) c - 1 else c] = w
    }
    val nextHidden = sheet.hiddenCols.mapNotNull { c ->
      when {
        c == atCol -> null
        c > atCol -> c - 1
        else -> c
      }
    }.toSet()
    val nextMerges = sheet.merges.mapNotNull { m ->
      val newStart = if (m.startCol > atCol) m.startCol - 1 else m.startCol
      val newEnd = if (m.endCol >= atCol) m.endCol - 1 else m.endCol
      if (newEnd < newStart || (m.startRow == m.endRow && newStart == newEnd)) null
      else m.copy(startCol = newStart, endCol = newEnd)
    }
    val nextFrozenCols = (if (sheet.frozenCols > atCol) sheet.frozenCols - 1 else sheet.frozenCols)
      .coerceIn(0, (sheet.colCount - 2).coerceAtLeast(0))

    val updated = sheet.copy(
      colCount = (sheet.colCount - 1).coerceAtLeast(1),
      frozenCols = nextFrozenCols,
      colWidthsPx = nextWidths,
      hiddenCols = nextHidden,
      merges = nextMerges,
      cellsByRow = nextCells,
    )
    return replaceSheet(workbook, sheetIndex, recalculateSheet(updated, workbook.styles, workbook.isDate1904))
  }

  fun hideRows(workbook: XlsxWorkbookDocument, sheetIndex: Int, range: XlsxRange): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val toHide = (range.minRow..range.maxRow).toSet()
    return replaceSheet(workbook, sheetIndex, sheet.copy(hiddenRows = sheet.hiddenRows + toHide))
  }

  fun unhideAllRows(workbook: XlsxWorkbookDocument, sheetIndex: Int): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    return replaceSheet(workbook, sheetIndex, sheet.copy(hiddenRows = emptySet(), activeColumnFilters = emptyMap()))
  }

  fun hideCols(workbook: XlsxWorkbookDocument, sheetIndex: Int, range: XlsxRange): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val toHide = (range.minCol..range.maxCol).toSet()
    return replaceSheet(workbook, sheetIndex, sheet.copy(hiddenCols = sheet.hiddenCols + toHide))
  }

  fun unhideAllCols(workbook: XlsxWorkbookDocument, sheetIndex: Int): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    return replaceSheet(workbook, sheetIndex, sheet.copy(hiddenCols = emptySet()))
  }

  fun expandRows(workbook: XlsxWorkbookDocument, sheetIndex: Int, addCount: Int = 50): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextRows = (sheet.rowCount + addCount).coerceAtMost(5000)
    return replaceSheet(workbook, sheetIndex, sheet.copy(rowCount = nextRows))
  }

  fun expandCols(workbook: XlsxWorkbookDocument, sheetIndex: Int, addCount: Int = 10): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextCols = (sheet.colCount + addCount).coerceAtMost(XlsxPcParser.MAX_SHEET_COLS)
    return replaceSheet(workbook, sheetIndex, sheet.copy(colCount = nextCols))
  }

  fun resizeColumn(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    col: Int,
    widthPx: Int,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || col < 0) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextWidths = sheet.colWidthsPx.toMutableMap()
    nextWidths[col] = widthPx.coerceIn(36, 520)
    return replaceSheet(workbook, sheetIndex, sheet.copy(colWidthsPx = nextWidths))
  }

  fun resizeRow(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    row: Int,
    heightPx: Int,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || row < 0) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextHeights = sheet.rowHeightsPx.toMutableMap()
    nextHeights[row] = heightPx.coerceIn(18, 320)
    return replaceSheet(workbook, sheetIndex, sheet.copy(rowHeightsPx = nextHeights))
  }

  /**
   * AutoFits a single column width to its longest visible text line (excluding multi-column merged spans).
   */
  fun autoFitColumn(workbook: XlsxWorkbookDocument, sheetIndex: Int, col: Int): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || col < 0) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val ideal = computeAutoFitColWidthPx(sheet, workbook.styles, col)
    return resizeColumn(workbook, sheetIndex, col, ideal)
  }

  fun autoFitAllColumns(workbook: XlsxWorkbookDocument, sheetIndex: Int): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val populatedCols = sheet.cellsByRow.values.flatMap { it.keys }.toSet()
    if (populatedCols.isEmpty()) return workbook
    val nextWidths = sheet.colWidthsPx.toMutableMap()
    for (c in populatedCols) {
      nextWidths[c] = computeAutoFitColWidthPx(sheet, workbook.styles, c)
    }
    return replaceSheet(workbook, sheetIndex, sheet.copy(colWidthsPx = nextWidths))
  }

  fun autoFitAllRows(workbook: XlsxWorkbookDocument, sheetIndex: Int): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextHeights = sheet.rowHeightsPx.toMutableMap()
    for ((r, rowMap) in sheet.cellsByRow) {
      var bestHeight = sheet.defaultRowHeightPx
      for ((c, cell) in rowMap) {
        if (cell.displayText.isBlank()) continue
        val style = workbook.styles.getOrNull(cell.styleIndex)
        val fontSize = style?.fontSizePt ?: 11f
        val linePx = (fontSize * 1.45f).roundToInt().coerceAtLeast(18)
        val colWidth = sheet.colWidthsPx[c] ?: sheet.defaultColWidthPx
        val explicitLines = cell.displayText.split('\n')
        var totalLines = 0
        for (line in explicitLines) {
          if (style?.wrapText == true && colWidth > 24) {
            val charsPerLine = ((colWidth - 14) / (fontSize * 0.62f)).toInt().coerceAtLeast(4)
            totalLines += ((line.length - 1).coerceAtLeast(0) / charsPerLine) + 1
          } else {
            totalLines += 1
          }
        }
        val needed = (totalLines * linePx + 8).coerceIn(22, 260)
        if (needed > bestHeight) bestHeight = needed
      }
      nextHeights[r] = bestHeight
    }
    return replaceSheet(workbook, sheetIndex, sheet.copy(rowHeightsPx = nextHeights))
  }

  private fun computeAutoFitColWidthPx(
    sheet: XlsxWorksheet,
    styles: List<XlsxCellStyle>,
    col: Int,
  ): Int {
    val multiColMergeStarts = sheet.merges
      .filter { it.colSpan > 1 && it.startCol == col }
      .map { it.startRow }
      .toSet()

    var maxWidthPx = 68f
    for ((r, rowMap) in sheet.cellsByRow) {
      if (r in multiColMergeStarts) continue
      val cell = rowMap[col] ?: continue
      val text = cell.displayText
      if (text.isBlank()) continue
      val style = styles.getOrNull(cell.styleIndex)
      val fontSize = style?.fontSizePt ?: 11f
      val boldBoost = if (style?.isBold == true) 1.08f else 1.0f
      val indentPx = (style?.indentLevel ?: 0) * 12f
      val longestLine = text.split('\n').maxOfOrNull { it.length } ?: text.length
      val est = longestLine * (fontSize * 0.72f) * boldBoost + 26f + indentPx
      if (est > maxWidthPx) maxWidthPx = est
    }
    return maxWidthPx.roundToInt().coerceIn(56, 460)
  }

  /**
   * AutoSum helper: inspects contiguous numeric cells immediately above (or to the left if above is empty)
   * and returns an Excel formula like "=SUM(D2:D6)" or "=AVERAGE(B2:E2)".
   */
  fun buildAutoSumFormula(
    sheet: XlsxWorksheet,
    row: Int,
    col: Int,
    funcName: String = "SUM",
  ): String {
    val fn = funcName.uppercase(Locale.US)
    val colLetter = XlsxPcParser.colIndexToLetters(col)

    // 1. Scan upward for contiguous numeric block
    var topRow = row - 1
    while (topRow >= 0) {
      val cell = sheet.cellsByRow[topRow]?.get(col)
      val isNum = cell != null && (cell.isNumeric || cell.displayText.replace(",", "").toDoubleOrNull() != null)
      if (isNum) topRow-- else break
    }
    if (topRow < row - 1) {
      val startR = topRow + 2 // 1-based
      val endR = row // 1-based of row-1
      return "=$fn($colLetter$startR:$colLetter$endR)"
    }

    // 2. Scan leftward for contiguous numeric block
    var leftCol = col - 1
    while (leftCol >= 0) {
      val cell = sheet.cellsByRow[row]?.get(leftCol)
      val isNum = cell != null && (cell.isNumeric || cell.displayText.replace(",", "").toDoubleOrNull() != null)
      if (isNum) leftCol-- else break
    }
    if (leftCol < col - 1) {
      val startC = XlsxPcParser.colIndexToLetters(leftCol + 1)
      val endC = XlsxPcParser.colIndexToLetters(col - 1)
      return "=$fn($startC${row + 1}:$endC${row + 1})"
    }

    // Fallback: open template
    return "=$fn()"
  }

  /**
   * Fill Down: copies top row of [range] downward into remaining rows of [range].
   * - Shifts relative cell references in formulas automatically (e.g. =B2+C2 -> =B3+C3).
   * - If top 2 rows in a column are numeric, extrapolates arithmetic series (e.g. 1, 2 -> 3, 4, 5).
   */
  fun fillDown(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || range.maxRow <= range.minRow) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)

    for (c in range.minCol..range.maxCol) {
      val srcCell = sheet.cellsByRow[range.minRow]?.get(c) ?: continue
      val secondCell = if (range.maxRow >= range.minRow + 1) sheet.cellsByRow[range.minRow + 1]?.get(c) else null
      val step: BigDecimal? = if (
        srcCell.formula == null && secondCell?.formula == null &&
        srcCell.isNumeric && secondCell?.isNumeric == true &&
        range.maxRow >= range.minRow + 2
      ) {
        val n1 = XlsxNumberFormatter.parseExactBigDecimalOrNull(srcCell.rawValue)
        val n2 = XlsxNumberFormatter.parseExactBigDecimalOrNull(secondCell.rawValue)
        if (n1 != null && n2 != null) n2.subtract(n1) else null
      } else null

      val startR = if (step != null) range.minRow + 2 else range.minRow + 1
      val baseNum = if (step != null) XlsxNumberFormatter.parseExactBigDecimalOrNull(srcCell.rawValue) else null
      val style = workbook.styles.getOrNull(srcCell.styleIndex)

      for (r in startR..range.maxRow) {
        val dr = r - range.minRow
        val addr = "${XlsxPcParser.colIndexToLetters(c)}${r + 1}"
        val rowMap = nextCellsByRow.getOrPut(r) { HashMap() }
        if (srcCell.formula != null) {
          rowMap[c] = srcCell.copy(
            row = r,
            col = c,
            address = addr,
            formula = shiftRelativeFormula(srcCell.formula, rowDelta = dr, colDelta = 0),
          )
        } else if (step != null && baseNum != null) {
          val nextVal = baseNum.add(step.multiply(BigDecimal(dr))).stripTrailingZeros().toPlainString()
          val disp = XlsxNumberFormatter.formatNumericCell(nextVal, style?.numFmtId ?: 0, style?.formatCode, workbook.isDate1904)
          rowMap[c] = srcCell.copy(row = r, col = c, address = addr, rawValue = nextVal, displayText = disp, isNumeric = true)
        } else {
          rowMap[c] = srcCell.copy(row = r, col = c, address = addr)
        }
      }
    }

    val updated = sheet.copy(cellsByRow = nextCellsByRow)
    return replaceSheet(workbook, sheetIndex, recalculateSheet(updated, workbook.styles, workbook.isDate1904))
  }

  /**
   * Fill Right: copies left column of [range] rightward into remaining columns of [range],
   * shifting relative formulas and extrapolating numeric series.
   */
  fun fillRight(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || range.maxCol <= range.minCol) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)

    for (r in range.minRow..range.maxRow) {
      val srcCell = sheet.cellsByRow[r]?.get(range.minCol) ?: continue
      val secondCell = if (range.maxCol >= range.minCol + 1) sheet.cellsByRow[r]?.get(range.minCol + 1) else null
      val step: BigDecimal? = if (
        srcCell.formula == null && secondCell?.formula == null &&
        srcCell.isNumeric && secondCell?.isNumeric == true &&
        range.maxCol >= range.minCol + 2
      ) {
        val n1 = XlsxNumberFormatter.parseExactBigDecimalOrNull(srcCell.rawValue)
        val n2 = XlsxNumberFormatter.parseExactBigDecimalOrNull(secondCell.rawValue)
        if (n1 != null && n2 != null) n2.subtract(n1) else null
      } else null

      val startC = if (step != null) range.minCol + 2 else range.minCol + 1
      val baseNum = if (step != null) XlsxNumberFormatter.parseExactBigDecimalOrNull(srcCell.rawValue) else null
      val style = workbook.styles.getOrNull(srcCell.styleIndex)
      val rowMap = nextCellsByRow.getOrPut(r) { HashMap() }

      for (c in startC..range.maxCol) {
        val dc = c - range.minCol
        val addr = "${XlsxPcParser.colIndexToLetters(c)}${r + 1}"
        if (srcCell.formula != null) {
          rowMap[c] = srcCell.copy(
            row = r,
            col = c,
            address = addr,
            formula = shiftRelativeFormula(srcCell.formula, rowDelta = 0, colDelta = dc),
          )
        } else if (step != null && baseNum != null) {
          val nextVal = baseNum.add(step.multiply(BigDecimal(dc))).stripTrailingZeros().toPlainString()
          val disp = XlsxNumberFormatter.formatNumericCell(nextVal, style?.numFmtId ?: 0, style?.formatCode, workbook.isDate1904)
          rowMap[c] = srcCell.copy(row = r, col = c, address = addr, rawValue = nextVal, displayText = disp, isNumeric = true)
        } else {
          rowMap[c] = srcCell.copy(row = r, col = c, address = addr)
        }
      }
    }

    val updated = sheet.copy(cellsByRow = nextCellsByRow)
    return replaceSheet(workbook, sheetIndex, recalculateSheet(updated, workbook.styles, workbook.isDate1904))
  }

  fun setFreezePanes(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    frozenRows: Int,
    frozenCols: Int,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    return replaceSheet(
      workbook,
      sheetIndex,
      sheet.copy(
        frozenRows = frozenRows.coerceIn(0, (sheet.rowCount - 1).coerceAtLeast(0)),
        frozenCols = frozenCols.coerceIn(0, (sheet.colCount - 1).coerceAtLeast(0)),
      ),
    )
  }

  fun addSheet(workbook: XlsxWorkbookDocument, requestedName: String? = null): Pair<XlsxWorkbookDocument, Int> {
    val existingNames = workbook.sheets.map { it.name.lowercase(Locale.getDefault()) }.toSet()
    var base = requestedName?.trim()?.take(31)?.replace(Regex("[\\\\/*?:\\[\\]]"), "").orEmpty()
    if (base.isBlank()) {
      var n = workbook.sheets.size + 1
      while ("sheet$n" in existingNames) n++
      base = "Sheet$n"
    } else if (base.lowercase(Locale.getDefault()) in existingNames) {
      var n = 2
      while ("${base}_$n".lowercase(Locale.getDefault()) in existingNames) n++
      base = "${base}_$n".take(31)
    }
    val newIdx = workbook.sheets.size
    val newSheet = XlsxWorksheet(
      name = base,
      sheetIndex = newIdx,
      rowCount = XlsxPcParser.MIN_PC_GRID_ROWS,
      colCount = XlsxPcParser.MIN_PC_GRID_COLS,
      frozenRows = 0,
      frozenCols = 0,
      defaultColWidthPx = 76,
      xmlEntryPath = null,
    )
    return workbook.copy(sheets = workbook.sheets + newSheet) to newIdx
  }

  fun duplicateSheet(workbook: XlsxWorkbookDocument, sheetIndex: Int): Pair<XlsxWorkbookDocument, Int> {
    if (sheetIndex !in workbook.sheets.indices) return workbook to sheetIndex
    val source = workbook.sheets[sheetIndex]
    val existingNames = workbook.sheets.map { it.name.lowercase(Locale.getDefault()) }.toSet()
    var suffix = 2
    var candidate = "${source.name} ($suffix)".take(31)
    while (candidate.lowercase(Locale.getDefault()) in existingNames) {
      suffix++
      candidate = "${source.name} ($suffix)".take(31)
    }
    val copiedCells = copyCellsMap(source.cellsByRow)
    val dup = source.copy(
      name = candidate,
      sheetIndex = workbook.sheets.size,
      cellsByRow = copiedCells,
      xmlEntryPath = null, // New sheet XML generated by SurgicalWriter
    )
    val nextSheets = workbook.sheets.toMutableList().apply { add(sheetIndex + 1, dup) }
      .mapIndexed { idx, ws -> ws.copy(sheetIndex = idx) }
    return workbook.copy(sheets = nextSheets) to (sheetIndex + 1)
  }

  fun deleteSheet(workbook: XlsxWorkbookDocument, sheetIndex: Int): Pair<XlsxWorkbookDocument, Int> {
    if (workbook.sheets.size <= 1 || sheetIndex !in workbook.sheets.indices) return workbook to sheetIndex
    val nextSheets = workbook.sheets.filterIndexed { idx, _ -> idx != sheetIndex }
      .mapIndexed { idx, ws -> ws.copy(sheetIndex = idx) }
    val nextIdx = sheetIndex.coerceAtMost(nextSheets.lastIndex)
    return workbook.copy(sheets = nextSheets) to nextIdx
  }

  fun setSheetTabColor(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    colorHex: String?,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    return replaceSheet(workbook, sheetIndex, workbook.sheets[sheetIndex].copy(tabColorHex = colorHex))
  }

  fun renameSheet(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    newName: String,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val clean = newName.trim().take(31).replace(Regex("[\\\\/*?:\\[\\]]"), "")
    if (clean.isBlank()) return workbook
    val updated = workbook.sheets[sheetIndex].copy(name = clean)
    return replaceSheet(workbook, sheetIndex, updated)
  }

  /**
   * Sets or removes a Cell Note / Comment (Ghi chú ô) at [row], [col].
   */
  fun setCellNote(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    row: Int,
    col: Int,
    noteText: String?,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || row < 0 || col < 0) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val addr = "${XlsxPcParser.colIndexToLetters(col)}${row + 1}".uppercase(Locale.US)
    val nextNotes = sheet.cellNotes.toMutableMap()
    val clean = noteText?.trim().orEmpty()
    if (clean.isEmpty()) {
      nextNotes.remove(addr)
    } else {
      nextNotes[addr] = clean
    }
    return replaceSheet(workbook, sheetIndex, sheet.copy(cellNotes = nextNotes))
  }

  /**
   * Applies a Conditional Formatting rule (Định dạng có điều kiện) across [range],
   * highlighting matching cells with [fillColorHex] and [textColorHex].
   */
  fun applyConditionalFormattingRule(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
    operator: XlsxConditionalOperator,
    valueText: String,
    fillColorHex: String = "#FEF08A",
    textColorHex: String = "#991B1B",
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)
    val nextStyles = workbook.styles.toMutableList()

    // For DUPLICATE_VALUES, count occurrences of non-blank normalized values in range
    val duplicateCounts = HashMap<String, Int>()
    if (operator == XlsxConditionalOperator.DUPLICATE_VALUES) {
      for (r in range.minRow..range.maxRow) {
        for (c in range.minCol..range.maxCol) {
          val cell = sheet.cellsByRow[r]?.get(c) ?: continue
          val key = cell.displayText.trim().lowercase(Locale.getDefault())
          if (key.isNotEmpty()) {
            duplicateCounts[key] = (duplicateCounts[key] ?: 0) + 1
          }
        }
      }
    }

    val thresholdTrim = valueText.trim()
    val thresholdNum = thresholdTrim.replace(",", "").toDoubleOrNull()

    for (r in range.minRow..range.maxRow) {
      val rowMap = nextCellsByRow.getOrPut(r) { HashMap() }
      for (c in range.minCol..range.maxCol) {
        val cell = rowMap[c] ?: continue
        val disp = cell.displayText.trim()
        if (disp.isEmpty() && cell.rawValue.isEmpty()) continue
        val cellNum = cell.rawValue.toDoubleOrNull() ?: disp.replace(",", "").toDoubleOrNull()

        val matches = when (operator) {
          XlsxConditionalOperator.GREATER_THAN -> {
            if (cellNum != null && thresholdNum != null) cellNum > thresholdNum + 1e-12
            else disp.compareTo(thresholdTrim, ignoreCase = true) > 0
          }
          XlsxConditionalOperator.LESS_THAN -> {
            if (cellNum != null && thresholdNum != null) cellNum < thresholdNum - 1e-12
            else disp.compareTo(thresholdTrim, ignoreCase = true) < 0
          }
          XlsxConditionalOperator.EQUAL -> {
            if (cellNum != null && thresholdNum != null) kotlin.math.abs(cellNum - thresholdNum) <= 1e-9
            else disp.equals(thresholdTrim, ignoreCase = true)
          }
          XlsxConditionalOperator.CONTAINS_TEXT -> {
            thresholdTrim.isNotEmpty() && disp.contains(thresholdTrim, ignoreCase = true)
          }
          XlsxConditionalOperator.DUPLICATE_VALUES -> {
            val key = disp.lowercase(Locale.getDefault())
            key.isNotEmpty() && (duplicateCounts[key] ?: 0) >= 2
          }
        }

        if (matches) {
          val curStyle = nextStyles.getOrElse(cell.styleIndex) { XlsxCellStyle() }
          val updatedStyle = curStyle.copy(
            fillColorHex = fillColorHex,
            textColorHex = textColorHex,
          )
          val newStyleIdx = resolveOrAppendStyle(nextStyles, updatedStyle)
          rowMap[c] = cell.copy(styleIndex = newStyleIdx)
        }
      }
    }

    val rule = XlsxConditionalFormatRule(
      minRow = range.minRow,
      minCol = range.minCol,
      maxRow = range.maxRow,
      maxCol = range.maxCol,
      operator = operator,
      thresholdText = thresholdTrim,
      fillColorHex = fillColorHex,
      textColorHex = textColorHex,
    )
    val updatedSheet = sheet.copy(
      cellsByRow = nextCellsByRow,
      conditionalRules = sheet.conditionalRules + rule,
    )
    return replaceSheet(workbook.copy(styles = nextStyles), sheetIndex, updatedSheet)
  }

  /**
   * Computes live Quick Status Bar statistics (Sum, Average, Count, Min, Max) for a selected multi-cell range.
   * Returns null if fewer than 2 cells are selected or all selected cells are empty.
   */
  fun computeRangeQuickStats(sheet: XlsxWorksheet, range: XlsxRange): XlsxQuickRangeStats? {
    val totalSelected = (range.maxRow - range.minRow + 1) * (range.maxCol - range.minCol + 1)
    if (totalSelected < 2) return null

    var nonEmptyCount = 0
    var numericCount = 0
    var sumBd = BigDecimal.ZERO
    var minBd: BigDecimal? = null
    var maxBd: BigDecimal? = null

    val maxScanRows = minOf(range.maxRow, range.minRow + 1000)
    val maxScanCols = minOf(range.maxCol, range.minCol + 128)

    for (r in range.minRow..maxScanRows) {
      if (r in sheet.hiddenRows) continue
      val rowMap = sheet.cellsByRow[r] ?: continue
      for (c in range.minCol..maxScanCols) {
        if (c in sheet.hiddenCols) continue
        val cell = rowMap[c] ?: continue
        if (cell.displayText.isNotBlank() || cell.rawValue.isNotBlank()) {
          nonEmptyCount++
          val numCandidate = XlsxNumberFormatter.parseExactBigDecimalOrNull(cell.rawValue)
            ?: XlsxNumberFormatter.parseExactBigDecimalOrNull(
              cell.displayText.replace(",", "").replace("₫", "").replace("$", "").replace("%", "").trim(),
            )
          if (numCandidate != null && (cell.isNumeric || !cell.isForceText)) {
            numericCount++
            sumBd = sumBd.add(numCandidate)
            if (minBd == null || numCandidate < minBd) minBd = numCandidate
            if (maxBd == null || numCandidate > maxBd) maxBd = numCandidate
          }
        }
      }
    }

    if (nonEmptyCount == 0) return null

    val df = java.text.DecimalFormat("#,##0.##", java.text.DecimalFormatSymbols(java.util.Locale.US))
    val sumStr = if (numericCount > 0) df.format(sumBd) else null
    val avgStr = if (numericCount > 0) {
      val avgBd = sumBd.divide(BigDecimal(numericCount), 4, java.math.RoundingMode.HALF_UP)
      df.format(avgBd.stripTrailingZeros())
    } else null
    val minStr = minBd?.let { df.format(it) }
    val maxStr = maxBd?.let { df.format(it) }

    return XlsxQuickRangeStats(
      nonEmptyCount = nonEmptyCount,
      numericCount = numericCount,
      sumFormatted = sumStr,
      avgFormatted = avgStr,
      minFormatted = minStr,
      maxFormatted = maxStr,
    )
  }

  // ---- Internal Helpers ----

  private fun resolveOrAppendStyle(styles: MutableList<XlsxCellStyle>, candidate: XlsxCellStyle): Int {
    val existingIdx = styles.indexOf(candidate)
    if (existingIdx >= 0) return existingIdx
    styles.add(candidate)
    return styles.lastIndex
  }

  private fun replaceSheet(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    sheet: XlsxWorksheet,
  ): XlsxWorkbookDocument = workbook.copy(
    sheets = workbook.sheets.mapIndexed { idx, ws -> if (idx == sheetIndex) sheet else ws },
  )

  private fun copyCellsMap(source: Map<Int, Map<Int, XlsxCell>>): LinkedHashMap<Int, MutableMap<Int, XlsxCell>> {
    val out = LinkedHashMap<Int, MutableMap<Int, XlsxCell>>(source.size)
    for ((r, rowMap) in source) {
      out[r] = HashMap(rowMap)
    }
    return out
  }

  fun shiftRelativeFormula(formula: String, rowDelta: Int, colDelta: Int): String {
    if (rowDelta == 0 && colDelta == 0) return formula
    return cellRefRegex.replace(formula) { match ->
      val colStr = match.groupValues[1]
      val rowNum = match.groupValues[2].toIntOrNull() ?: return@replace match.value
      val full = match.value
      val absCol = full.startsWith("$")
      val absRow = full.contains(Regex("""\$\d+$"""))
      val cIdx = XlsxFormulaEngine.colLettersToIndex(colStr)
      val rIdx = (rowNum - 1).coerceAtLeast(0)
      val nextC = if (absCol) cIdx else (cIdx + colDelta).coerceAtLeast(0)
      val nextR = if (absRow) rIdx else (rIdx + rowDelta).coerceAtLeast(0)
      val colPrefix = if (absCol) "$" else ""
      val rowPrefix = if (absRow) "$" else ""
      "$colPrefix${XlsxPcParser.colIndexToLetters(nextC)}$rowPrefix${nextR + 1}"
    }
  }

  private fun shiftFormulaRefs(
    formula: String,
    rowDelta: Int,
    fromRow: Int,
    colDelta: Int,
    fromCol: Int,
  ): String {
    return cellRefRegex.replace(formula) { match ->
      val colStr = match.groupValues[1]
      val rowNum = match.groupValues[2].toIntOrNull() ?: return@replace match.value
      val full = match.value
      val absCol = full.startsWith("$")
      val absRow = full.contains(Regex("""\$\d+$"""))
      val cIdx = XlsxFormulaEngine.colLettersToIndex(colStr)
      val rIdx = (rowNum - 1).coerceAtLeast(0)
      val nextC = if (cIdx >= fromCol) (cIdx + colDelta).coerceAtLeast(0) else cIdx
      val nextR = if (rIdx >= fromRow) (rIdx + rowDelta).coerceAtLeast(0) else rIdx
      val colPrefix = if (absCol) "$" else ""
      val rowPrefix = if (absRow) "$" else ""
      "$colPrefix${XlsxPcParser.colIndexToLetters(nextC)}$rowPrefix${nextR + 1}"
    }
  }

  private fun cellKey(row: Int, col: Int): Long = (row.toLong() shl 32) or (col.toLong() and 0xFFFFFFFFL)
}
