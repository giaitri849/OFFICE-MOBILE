package com.example.data.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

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

enum class XlsxBorderPreset {
  ALL,
  OUTER,
  NONE,
}

enum class XlsxNumberFormatPreset(
  val labelVi: String,
  val shortLabel: String,
  val numFmtId: Int,
  val formatCode: String,
) {
  GENERAL("Chung (General)", "Chung", 0, "General"),
  TEXT("Văn bản (@)", "Văn bản", 49, "@"),
  THOUSANDS("Số (#,##0)", "#,##0", 3, "#,##0"),
  DECIMAL("Thập phân (#,##0.00)", "0.00", 4, "#,##0.00"),
  PERCENT("Phần trăm (0.0%)", "0.0%", 10, "0.0%"),
  DATE("Ngày (dd/MM/yyyy)", "Ngày", 14, "dd/MM/yyyy"),
}

/**
 * Pure-Kotlin offline PC Excel Editing & Live Formula Engine.
 * - Preserves leading zeros on CCCD, phone numbers, codes, apostrophe-prefixed text, and '@' cells.
 * - Evaluates live formulas (SUM, AVERAGE, COUNT, COUNTA, MIN, MAX, IF, ROUND, ABS, CONCAT, etc.)
 *   with automatic dependent-cell propagation and error guards (#DIV/0!, #REF!, #ERR!).
 * - Never mutates original style indices (0..originalStyleCount-1); only appends new styles cleanly.
 * - Handles row/col insertion & deletion, merge/unmerge, resizing, freeze panes, and sheet management.
 */
object XlsxEditEngine {
  private val leadingZeroDigitsRegex = Regex("^0\\d+$")
  private val leadingZeroSignedRegex = Regex("^\\+\\d{6,}$")
  private val cellRefRegex = Regex("""\$?([A-Za-z]+)\$?(\d+)""")
  private val rangeRegex = Regex("""\$?([A-Za-z]+)\$?(\d+):\$?([A-Za-z]+)\$?(\d+)""")

  /**
   * Returns true if user input must be stored as Text to protect leading zeros (CCCD, phone numbers),
   * explicit apostrophe prefix, or cells already formatted as Text (@).
   */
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

  /**
   * Edits a single cell value/formula and automatically recalculates all dependent formula cells
   * on the same worksheet.
   */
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

  /**
   * Clears contents and formulas in the given range while preserving cell styles, then recalculates formulas.
   */
  fun clearRangeContents(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)

    for (r in range.minRow..range.maxRow) {
      val rowMap = nextCellsByRow[r] ?: continue
      for (c in range.minCol..range.maxCol) {
        val existing = rowMap[c] ?: continue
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
      if (rowMap.isEmpty()) nextCellsByRow.remove(r)
    }

    val updated = sheet.copy(cellsByRow = nextCellsByRow)
    return replaceSheet(workbook, sheetIndex, recalculateSheet(updated, workbook.styles, workbook.isDate1904))
  }

  /**
   * Recalculates every formula cell on [sheet] safely, updating cached rawValue & formatted displayText.
   * Never crashes on syntax errors or division by zero (#DIV/0!, #REF!, #ERR!).
   */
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
      val result = evaluateExpression(expr, visited + key, ::evalCellAt)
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

  /**
   * Applies a style transformation to every cell in [range].
   * Strictly appends new styles after [workbook.originalStyleCount] so existing style indices
   * referenced by unmodified cells are NEVER mutated.
   */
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
      // Unmerge any overlapping regions
      val remaining = sheet.merges.filterNot { it in overlapping }
      return replaceSheet(workbook, sheetIndex, sheet.copy(merges = remaining))
    }

    if (range.isSingleCell) return workbook

    val nextCellsByRow = copyCellsMap(sheet.cellsByRow)
    // Preserve top-left value (or first non-empty cell value in range)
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

    // Clear values in non-master slave cells (keep style for outer borders)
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
      colCount = (sheet.colCount + 1).coerceAtMost(512),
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

  fun resizeColumn(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    col: Int,
    widthPx: Int,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || col < 0) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val nextWidths = sheet.colWidthsPx.toMutableMap()
    nextWidths[col] = widthPx.coerceIn(36, 480)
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
    nextHeights[row] = heightPx.coerceIn(18, 280)
    return replaceSheet(workbook, sheetIndex, sheet.copy(rowHeightsPx = nextHeights))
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
      rowCount = 30,
      colCount = 12,
      frozenRows = 0,
      frozenCols = 0,
      xmlEntryPath = null, // Signals SurgicalWriter to create a brand-new sheet XML entry
    )
    return workbook.copy(sheets = workbook.sheets + newSheet) to newIdx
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

  // ---- Internal Helpers & Formula Engine ----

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
      val cIdx = colLettersToIndex(colStr)
      val rIdx = (rowNum - 1).coerceAtLeast(0)
      val nextC = if (cIdx >= fromCol) (cIdx + colDelta).coerceAtLeast(0) else cIdx
      val nextR = if (rIdx >= fromRow) (rIdx + rowDelta).coerceAtLeast(0) else rIdx
      val colPrefix = if (absCol) "$" else ""
      val rowPrefix = if (absRow) "$" else ""
      "$colPrefix${XlsxPcParser.colIndexToLetters(nextC)}$rowPrefix${nextR + 1}"
    }
  }

  private fun cellKey(row: Int, col: Int): Long = (row.toLong() shl 32) or (col.toLong() and 0xFFFFFFFFL)

  private fun colLettersToIndex(letters: String): Int {
    var col = 0
    for (ch in letters.uppercase(Locale.US)) {
      col = col * 26 + (ch - 'A' + 1)
    }
    return (col - 1).coerceAtLeast(0)
  }

  private fun evaluateExpression(
    expr: String,
    visited: Set<Long>,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): String {
    val trimmed = expr.trim()
    if (trimmed.isEmpty()) return ""
    val upper = trimmed.uppercase(Locale.US)

    return runCatching {
      when {
        upper == "TODAY()" -> SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())
        upper == "NOW()" -> SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date())

        upper.startsWith("SUM(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(4, trimmed.length - 1), visited, evalCell)
          formatDoubleClean(nums.sum())
        }
        upper.startsWith("AVERAGE(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(8, trimmed.length - 1), visited, evalCell)
          if (nums.isEmpty()) "#DIV/0!" else formatDoubleClean(nums.average())
        }
        upper.startsWith("AVG(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(4, trimmed.length - 1), visited, evalCell)
          if (nums.isEmpty()) "#DIV/0!" else formatDoubleClean(nums.average())
        }
        upper.startsWith("COUNT(") && upper.endsWith(")") -> {
          extractRangeNumbers(trimmed.substring(6, trimmed.length - 1), visited, evalCell).size.toString()
        }
        upper.startsWith("COUNTA(") && upper.endsWith(")") -> {
          extractRangeStrings(trimmed.substring(7, trimmed.length - 1), visited, evalCell).count { it.isNotBlank() }.toString()
        }
        upper.startsWith("MIN(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(4, trimmed.length - 1), visited, evalCell)
          if (nums.isEmpty()) "0" else formatDoubleClean(nums.min())
        }
        upper.startsWith("MAX(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(4, trimmed.length - 1), visited, evalCell)
          if (nums.isEmpty()) "0" else formatDoubleClean(nums.max())
        }
        upper.startsWith("ROUND(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(6, trimmed.length - 1))
          val v = resolveNumericArg(parts.getOrNull(0).orEmpty(), visited, evalCell)
          val digits = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 8) ?: 0
          if (v.isNaN() || v.isInfinite()) "#DIV/0!"
          else BigDecimal.valueOf(v).setScale(digits, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        }
        upper.startsWith("ABS(") && upper.endsWith(")") -> {
          val v = resolveNumericArg(trimmed.substring(4, trimmed.length - 1), visited, evalCell)
          if (v.isNaN() || v.isInfinite()) "#ERR!" else formatDoubleClean(abs(v))
        }
        upper.startsWith("SQRT(") && upper.endsWith(")") -> {
          val v = resolveNumericArg(trimmed.substring(5, trimmed.length - 1), visited, evalCell)
          if (v < 0.0) "#NUM!" else formatDoubleClean(sqrt(v))
        }
        upper.startsWith("INT(") && upper.endsWith(")") -> {
          val v = resolveNumericArg(trimmed.substring(4, trimmed.length - 1), visited, evalCell)
          formatDoubleClean(floor(v))
        }
        upper.startsWith("POWER(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(6, trimmed.length - 1))
          val b = resolveNumericArg(parts.getOrNull(0).orEmpty(), visited, evalCell)
          val e = resolveNumericArg(parts.getOrNull(1).orEmpty(), visited, evalCell)
          formatDoubleClean(b.pow(e))
        }
        upper.startsWith("MOD(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(4, trimmed.length - 1))
          val a = resolveNumericArg(parts.getOrNull(0).orEmpty(), visited, evalCell)
          val b = resolveNumericArg(parts.getOrNull(1).orEmpty(), visited, evalCell)
          if (b == 0.0) "#DIV/0!" else formatDoubleClean(a % b)
        }
        upper.startsWith("IF(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(3, trimmed.length - 1))
          if (parts.size < 2) "#ERR!"
          else {
            val ok = evaluateCondition(parts[0], visited, evalCell)
            val chosen = if (ok) parts[1] else parts.getOrElse(2) { "FALSE" }
            if (chosen.startsWith("\"") && chosen.endsWith("\"") && chosen.length >= 2) {
              chosen.substring(1, chosen.length - 1)
            } else {
              evaluateExpression(chosen, visited, evalCell)
            }
          }
        }
        upper.startsWith("CONCAT(") && upper.endsWith(")") -> {
          splitTopLevelArgs(trimmed.substring(7, trimmed.length - 1))
            .joinToString("") { resolveConcatArg(it, visited, evalCell) }
        }
        upper.startsWith("CONCATENATE(") && upper.endsWith(")") -> {
          splitTopLevelArgs(trimmed.substring(12, trimmed.length - 1))
            .joinToString("") { resolveConcatArg(it, visited, evalCell) }
        }
        upper.startsWith("UPPER(") && upper.endsWith(")") -> {
          resolveStringArg(trimmed.substring(6, trimmed.length - 1), visited, evalCell).uppercase(Locale.getDefault())
        }
        upper.startsWith("LOWER(") && upper.endsWith(")") -> {
          resolveStringArg(trimmed.substring(6, trimmed.length - 1), visited, evalCell).lowercase(Locale.getDefault())
        }
        upper.startsWith("TRIM(") && upper.endsWith(")") -> {
          resolveStringArg(trimmed.substring(5, trimmed.length - 1), visited, evalCell).trim()
        }
        upper.startsWith("LEN(") && upper.endsWith(")") -> {
          resolveStringArg(trimmed.substring(4, trimmed.length - 1), visited, evalCell).length.toString()
        }
        upper.startsWith("LEFT(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(5, trimmed.length - 1))
          val s = resolveStringArg(parts.getOrNull(0).orEmpty(), visited, evalCell)
          val n = resolveNumericArg(parts.getOrNull(1) ?: "1", visited, evalCell).toInt().coerceAtLeast(0)
          s.take(n)
        }
        upper.startsWith("RIGHT(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(6, trimmed.length - 1))
          val s = resolveStringArg(parts.getOrNull(0).orEmpty(), visited, evalCell)
          val n = resolveNumericArg(parts.getOrNull(1) ?: "1", visited, evalCell).toInt().coerceAtLeast(0)
          s.takeLast(n)
        }
        trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2 -> {
          trimmed.substring(1, trimmed.length - 1)
        }
        cellRefRegex.matchEntire(trimmed) != null -> {
          val m = cellRefRegex.matchEntire(trimmed)!!
          val c = colLettersToIndex(m.groupValues[1])
          val r = (m.groupValues[2].toIntOrNull() ?: 1) - 1
          evalCell(r, c, visited)
        }
        else -> {
          // Support nested function calls inside arithmetic (e.g. =SUM(A1:A5)*2 + ROUND(B1, 1))
          val fnRegex = Regex("""([A-Za-z_][A-Za-z0-9_]*)\(([^()]*)\)""")
          var expanded = trimmed
          var guard = 0
          var nestedError: String? = null
          while (nestedError == null && fnRegex.containsMatchIn(expanded) && guard++ < 16) {
            expanded = fnRegex.replace(expanded) { m ->
              val res = evaluateExpression(m.value, visited, evalCell)
              if (res.startsWith("#")) {
                nestedError = res
                "0"
              } else {
                res.toDoubleOrNull()?.toString() ?: "0"
              }
            }
          }
          if (nestedError != null) {
            nestedError!!
          } else {
            var propagatedError: String? = null
            val resolved = cellRefRegex.replace(expanded) { match ->
              val targetCol = colLettersToIndex(match.groupValues[1])
              val targetRow = (match.groupValues[2].toIntOrNull() ?: 1) - 1
              val v = evalCell(targetRow, targetCol, visited)
              if (v.startsWith("#")) {
                propagatedError = v
                "0"
              } else {
                v.replace(",", "").toDoubleOrNull()?.toString() ?: "0"
              }
            }
            if (propagatedError != null) {
              propagatedError!!
            } else {
              val parser = StrictArithmeticParser(resolved.replace(" ", ""))
              val value = parser.parseAll()
              if (value.isNaN() || value.isInfinite()) "#DIV/0!" else formatDoubleClean(value)
            }
          }
        }
      }
    }.getOrDefault("#ERR!")
  }

  private fun resolveConcatArg(
    arg: String,
    visited: Set<Long>,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): String {
    val t = arg.trim()
    val rangeM = rangeRegex.matchEntire(t)
    if (rangeM != null) {
      val c1 = colLettersToIndex(rangeM.groupValues[1])
      val r1 = (rangeM.groupValues[2].toIntOrNull() ?: 1) - 1
      val c2 = colLettersToIndex(rangeM.groupValues[3])
      val r2 = (rangeM.groupValues[4].toIntOrNull() ?: 1) - 1
      val sb = StringBuilder()
      for (r in minOf(r1, r2)..maxOf(r1, r2)) {
        for (c in minOf(c1, c2)..maxOf(c1, c2)) {
          sb.append(evalCell(r, c, visited))
        }
      }
      return sb.toString()
    }
    return resolveStringArg(t, visited, evalCell)
  }

  private fun resolveStringArg(
    arg: String,
    visited: Set<Long>,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): String {
    val t = arg.trim()
    if (t.startsWith("\"") && t.endsWith("\"") && t.length >= 2) {
      return t.substring(1, t.length - 1)
    }
    val singleM = cellRefRegex.matchEntire(t)
    if (singleM != null) {
      val c = colLettersToIndex(singleM.groupValues[1])
      val r = (singleM.groupValues[2].toIntOrNull() ?: 1) - 1
      return evalCell(r, c, visited)
    }
    if (t.contains("(")) {
      return evaluateExpression(t, visited, evalCell)
    }
    return t.trim('"')
  }

  private fun resolveNumericArg(
    arg: String,
    visited: Set<Long>,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): Double {
    val evaluated = evaluateExpression(arg.trim(), visited, evalCell)
    return evaluated.replace(",", "").toDoubleOrNull() ?: Double.NaN
  }

  private fun extractRangeNumbers(
    arg: String,
    visited: Set<Long>,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): List<Double> {
    val nums = mutableListOf<Double>()
    for (part in splitTopLevelArgs(arg)) {
      val rangeM = rangeRegex.matchEntire(part)
      if (rangeM != null) {
        val c1 = colLettersToIndex(rangeM.groupValues[1])
        val r1 = (rangeM.groupValues[2].toIntOrNull() ?: 1) - 1
        val c2 = colLettersToIndex(rangeM.groupValues[3])
        val r2 = (rangeM.groupValues[4].toIntOrNull() ?: 1) - 1
        for (r in minOf(r1, r2)..maxOf(r1, r2)) {
          for (c in minOf(c1, c2)..maxOf(c1, c2)) {
            evalCell(r, c, visited).replace(",", "").toDoubleOrNull()?.let { nums.add(it) }
          }
        }
      } else {
        val evaluated = evaluateExpression(part, visited, evalCell)
        evaluated.replace(",", "").toDoubleOrNull()?.let { nums.add(it) }
      }
    }
    return nums
  }

  private fun extractRangeStrings(
    arg: String,
    visited: Set<Long>,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): List<String> {
    val vals = mutableListOf<String>()
    for (part in splitTopLevelArgs(arg)) {
      val rangeM = rangeRegex.matchEntire(part)
      if (rangeM != null) {
        val c1 = colLettersToIndex(rangeM.groupValues[1])
        val r1 = (rangeM.groupValues[2].toIntOrNull() ?: 1) - 1
        val c2 = colLettersToIndex(rangeM.groupValues[3])
        val r2 = (rangeM.groupValues[4].toIntOrNull() ?: 1) - 1
        for (r in minOf(r1, r2)..maxOf(r1, r2)) {
          for (c in minOf(c1, c2)..maxOf(c1, c2)) {
            vals.add(evalCell(r, c, visited))
          }
        }
      } else {
        vals.add(resolveStringArg(part, visited, evalCell))
      }
    }
    return vals
  }

  private fun evaluateCondition(
    cond: String,
    visited: Set<Long>,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): Boolean {
    val ops = listOf(">=", "<=", "<>", "!=", "=", ">", "<")
    val op = ops.firstOrNull { cond.contains(it) } ?: return false
    val sides = cond.split(op, limit = 2)
    if (sides.size < 2) return false
    val leftRaw = sides[0].trim()
    val rightRaw = sides[1].trim()
    val leftStr = evaluateExpression(leftRaw, visited, evalCell)
    val rightStr = evaluateExpression(rightRaw, visited, evalCell)
    val leftNum = if (leftRaw.startsWith("\"")) null else leftStr.replace(",", "").toDoubleOrNull()
    val rightNum = if (rightRaw.startsWith("\"")) null else rightStr.replace(",", "").toDoubleOrNull()

    return if (leftNum != null && rightNum != null) {
      when (op) {
        ">=" -> leftNum >= rightNum
        "<=" -> leftNum <= rightNum
        "<>", "!=" -> leftNum != rightNum
        "=" -> leftNum == rightNum
        ">" -> leftNum > rightNum
        "<" -> leftNum < rightNum
        else -> false
      }
    } else {
      when (op) {
        "=" -> leftStr.equals(rightStr, ignoreCase = true)
        "<>", "!=" -> !leftStr.equals(rightStr, ignoreCase = true)
        else -> false
      }
    }
  }

  private fun splitTopLevelArgs(inner: String): List<String> {
    val result = mutableListOf<String>()
    val cur = StringBuilder()
    var depth = 0
    var inQuotes = false
    for (ch in inner) {
      when {
        ch == '"' -> {
          inQuotes = !inQuotes
          cur.append(ch)
        }
        ch == '(' && !inQuotes -> {
          depth++
          cur.append(ch)
        }
        ch == ')' && !inQuotes -> {
          depth = (depth - 1).coerceAtLeast(0)
          cur.append(ch)
        }
        (ch == ',' || ch == ';') && depth == 0 && !inQuotes -> {
          result.add(cur.toString().trim())
          cur.setLength(0)
        }
        else -> cur.append(ch)
      }
    }
    if (cur.isNotEmpty()) result.add(cur.toString().trim())
    return result
  }

  private fun formatDoubleClean(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return "#DIV/0!"
    val bd = BigDecimal.valueOf(value).stripTrailingZeros()
    val plain = bd.toPlainString()
    return if (plain == "-0") "0" else plain
  }

  private class StrictArithmeticParser(private val clean: String) {
    private var pos = 0

    fun parseAll(): Double {
      if (clean.isEmpty()) throw IllegalArgumentException("Empty expression")
      val result = parseExpression()
      if (pos != clean.length) throw IllegalArgumentException("Unexpected trailing token")
      return result
    }

    private fun parseExpression(): Double {
      var x = parseTerm()
      while (pos < clean.length) {
        when (clean[pos]) {
          '+' -> {
            pos++
            x += parseTerm()
          }
          '-' -> {
            pos++
            x -= parseTerm()
          }
          else -> return x
        }
      }
      return x
    }

    private fun parseTerm(): Double {
      var x = parsePower()
      while (pos < clean.length) {
        when (clean[pos]) {
          '*' -> {
            pos++
            x *= parsePower()
          }
          '/' -> {
            pos++
            val d = parsePower()
            x = if (d == 0.0) Double.NaN else x / d
          }
          else -> return x
        }
      }
      return x
    }

    private fun parsePower(): Double {
      var x = parseFactor()
      while (pos < clean.length && clean[pos] == '^') {
        pos++
        x = x.pow(parseFactor())
      }
      return x
    }

    private fun parseFactor(): Double {
      if (pos < clean.length && clean[pos] == '+') {
        pos++
        return parseFactor()
      }
      if (pos < clean.length && clean[pos] == '-') {
        pos++
        return -parseFactor()
      }
      if (pos < clean.length && clean[pos] == '(') {
        pos++
        val x = parseExpression()
        if (pos >= clean.length || clean[pos] != ')') throw IllegalArgumentException("Missing ')'")
        pos++
        return x
      }
      val start = pos
      while (pos < clean.length && (clean[pos].isDigit() || clean[pos] == '.')) {
        pos++
      }
      if (start == pos) throw IllegalArgumentException("Expected number")
      return clean.substring(start, pos).toDouble()
    }
  }
}
