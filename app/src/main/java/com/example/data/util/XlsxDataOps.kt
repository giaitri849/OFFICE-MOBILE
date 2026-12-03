package com.example.data.util

import java.math.BigDecimal
import java.util.Locale

enum class XlsxFilterCondition(val labelVi: String) {
  NONE("Không dùng điều kiện"),
  GREATER("Lớn hơn (>)"),
  LESS("Nhỏ hơn (<)"),
  EQUALS("Bằng (=)"),
  CONTAINS("Chứa chữ"),
}

data class XlsxFindMatch(
  val row: Int,
  val col: Int,
  val address: String,
  val preview: String,
)

/**
 * Modular PC Excel Data operations:
 * - Sort A->Z & Z->A (preserving header row and moving entire rows with cell styles & formulas)
 * - AutoFilter toggle, checkbox value filtering & condition filtering
 * - Remove Duplicates
 * - Find & Replace (Find All, Replace One, Replace All)
 */
object XlsxDataOps {

  fun sortByColumn(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    sortCol: Int,
    ascending: Boolean,
    hasHeaderRow: Boolean = true,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || sortCol < 0) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val populatedRows = sheet.cellsByRow.keys.sorted()
    if (populatedRows.size <= 1) return workbook

    val firstRow = populatedRows.first()
    val lastRow = populatedRows.last()
    val dataStartRow = if (hasHeaderRow) firstRow + 1 else firstRow
    if (dataStartRow >= lastRow) return workbook

    // Collect every row in [dataStartRow..lastRow] that has any non-blank cell
    val dataRowIndices = (dataStartRow..lastRow).filter { r ->
      sheet.cellsByRow[r]?.values?.any { it.displayText.isNotBlank() || !it.formula.isNullOrBlank() } == true
    }
    if (dataRowIndices.size <= 1) return workbook

    val comparator = Comparator<Int> { rA, rB ->
      val cellA = sheet.cellsByRow[rA]?.get(sortCol)
      val cellB = sheet.cellsByRow[rB]?.get(sortCol)
      val textA = cellA?.displayText?.trim().orEmpty()
      val textB = cellB?.displayText?.trim().orEmpty()

      // Keep empty values at the bottom in both ascending and descending sorts (like PC Excel)
      if (textA.isEmpty() && textB.isEmpty()) return@Comparator 0
      if (textA.isEmpty()) return@Comparator 1
      if (textB.isEmpty()) return@Comparator -1

      val numA = (if (cellA?.isNumeric == true) cellA.rawValue else textA).replace(",", "").toDoubleOrNull()
      val numB = (if (cellB?.isNumeric == true) cellB.rawValue else textB).replace(",", "").toDoubleOrNull()

      val cmp = if (numA != null && numB != null) {
        numA.compareTo(numB)
      } else {
        textA.lowercase(Locale.getDefault()).compareTo(textB.lowercase(Locale.getDefault()))
      }
      if (ascending) cmp else -cmp
    }

    val sortedRowIndices = dataRowIndices.sortedWith(comparator)
    val nextCellsByRow = LinkedHashMap<Int, MutableMap<Int, XlsxCell>>()
    val nextRowHeights = sheet.rowHeightsPx.toMutableMap()

    // Copy untouched rows (header & rows outside data block)
    for ((r, rowMap) in sheet.cellsByRow) {
      if (r !in dataRowIndices) {
        nextCellsByRow[r] = HashMap(rowMap)
      }
    }

    // Reassign sorted rows into the original slot positions
    dataRowIndices.forEachIndexed { slotIdx, targetRow ->
      val sourceRow = sortedRowIndices[slotIdx]
      val sourceCells = sheet.cellsByRow[sourceRow]
      if (sourceCells != null) {
        val remapped = HashMap<Int, XlsxCell>()
        for ((c, cell) in sourceCells) {
          remapped[c] = cell.copy(
            row = targetRow,
            address = "${XlsxPcParser.colIndexToLetters(c)}${targetRow + 1}",
          )
        }
        nextCellsByRow[targetRow] = remapped
      }
      val srcH = sheet.rowHeightsPx[sourceRow]
      if (srcH != null) nextRowHeights[targetRow] = srcH else nextRowHeights.remove(targetRow)
    }

    val updated = sheet.copy(
      cellsByRow = nextCellsByRow,
      rowHeightsPx = nextRowHeights,
    )
    val recalculated = XlsxEditEngine.recalculateSheet(updated, workbook.styles, workbook.isDate1904)
    return workbook.copy(
      sheets = workbook.sheets.mapIndexed { idx, ws -> if (idx == sheetIndex) recalculated else ws },
    )
  }

  fun toggleAutoFilter(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    headerRow: Int = 0,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val updated = if (sheet.autoFilterRow != null) {
      // Turn off filter & unhide rows hidden by column filters
      val filteredOutRows = computeFilteredOutRows(sheet)
      sheet.copy(
        autoFilterRow = null,
        activeColumnFilters = emptyMap(),
        hiddenRows = sheet.hiddenRows - filteredOutRows,
      )
    } else {
      sheet.copy(autoFilterRow = headerRow.coerceIn(0, (sheet.rowCount - 1).coerceAtLeast(0)))
    }
    return workbook.copy(
      sheets = workbook.sheets.mapIndexed { idx, ws -> if (idx == sheetIndex) updated else ws },
    )
  }

  fun getDistinctColumnValues(sheet: XlsxWorksheet, col: Int): List<String> {
    val headerRow = sheet.autoFilterRow ?: 0
    val maxDataRow = sheet.cellsByRow.keys.maxOrNull() ?: return emptyList()
    if (maxDataRow <= headerRow) return emptyList()
    val values = LinkedHashSet<String>()
    for (r in (headerRow + 1)..maxDataRow) {
      val rowMap = sheet.cellsByRow[r]
      val rowHasAnyData = rowMap?.values?.any { it.displayText.isNotBlank() || !it.formula.isNullOrBlank() } == true
      if (!rowHasAnyData) continue
      val v = rowMap?.get(col)?.displayText?.trim().orEmpty()
      values.add(v.ifEmpty { "(Trống)" })
    }
    return values.sortedWith(compareBy { it.lowercase(Locale.getDefault()) })
  }

  fun applyColumnFilter(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    col: Int,
    allowedValues: Set<String>?,
    condition: XlsxFilterCondition = XlsxFilterCondition.NONE,
    conditionInput: String = "",
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val headerRow = sheet.autoFilterRow ?: 0
    val allDistinct = getDistinctColumnValues(sheet, col)

    val effectiveAllowed: Set<String>? = when {
      condition != XlsxFilterCondition.NONE && conditionInput.isNotBlank() -> {
        val condLower = conditionInput.trim().lowercase(Locale.getDefault())
        val condNum = conditionInput.trim().replace(",", "").toDoubleOrNull()
        allDistinct.filter { rawLabel ->
          val actual = if (rawLabel == "(Trống)") "" else rawLabel
          val actualNum = actual.replace(",", "").toDoubleOrNull()
          when (condition) {
            XlsxFilterCondition.GREATER -> actualNum != null && condNum != null && actualNum > condNum
            XlsxFilterCondition.LESS -> actualNum != null && condNum != null && actualNum < condNum
            XlsxFilterCondition.EQUALS -> {
              if (actualNum != null && condNum != null) kotlin.math.abs(actualNum - condNum) < 1e-9
              else actual.equals(conditionInput.trim(), ignoreCase = true)
            }
            XlsxFilterCondition.CONTAINS -> actual.lowercase(Locale.getDefault()).contains(condLower)
            XlsxFilterCondition.NONE -> true
          }
        }.toSet()
      }
      allowedValues == null || allowedValues.size >= allDistinct.size -> null
      else -> allowedValues
    }

    val prevFilteredOut = computeFilteredOutRows(sheet)
    val baseHiddenRows = sheet.hiddenRows - prevFilteredOut

    val nextFilters = sheet.activeColumnFilters.toMutableMap()
    if (effectiveAllowed == null) {
      nextFilters.remove(col)
    } else {
      nextFilters[col] = effectiveAllowed
    }

    val tempSheet = sheet.copy(
      autoFilterRow = headerRow,
      activeColumnFilters = nextFilters,
    )
    val nextFilteredOut = computeFilteredOutRows(tempSheet)
    val updated = tempSheet.copy(hiddenRows = baseHiddenRows + nextFilteredOut)
    return workbook.copy(
      sheets = workbook.sheets.mapIndexed { idx, ws -> if (idx == sheetIndex) updated else ws },
    )
  }

  fun clearAllFilters(workbook: XlsxWorkbookDocument, sheetIndex: Int): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices) return workbook
    val sheet = workbook.sheets[sheetIndex]
    val filteredOut = computeFilteredOutRows(sheet)
    val updated = sheet.copy(
      activeColumnFilters = emptyMap(),
      hiddenRows = sheet.hiddenRows - filteredOut,
    )
    return workbook.copy(
      sheets = workbook.sheets.mapIndexed { idx, ws -> if (idx == sheetIndex) updated else ws },
    )
  }

  private fun computeFilteredOutRows(sheet: XlsxWorksheet): Set<Int> {
    val headerRow = sheet.autoFilterRow ?: return emptySet()
    if (sheet.activeColumnFilters.isEmpty()) return emptySet()
    val maxDataRow = sheet.cellsByRow.keys.maxOrNull() ?: return emptySet()
    val hidden = HashSet<Int>()
    for (r in (headerRow + 1)..maxDataRow) {
      val rowMap = sheet.cellsByRow[r]
      val rowHasAnyData = rowMap?.values?.any { it.displayText.isNotBlank() || !it.formula.isNullOrBlank() } == true
      if (!rowHasAnyData) continue
      val matchesAll = sheet.activeColumnFilters.all { (col, allowed) ->
        val cellVal = rowMap?.get(col)?.displayText?.trim().orEmpty().ifEmpty { "(Trống)" }
        cellVal in allowed
      }
      if (!matchesAll) hidden.add(r)
    }
    return hidden
  }

  /**
   * Removes duplicate rows inside [range] (or across populated data rows if range is a single cell),
   * keeping the first occurrence and returning Pair(updatedWorkbook, removedCount).
   */
  fun removeDuplicates(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    range: XlsxRange,
  ): Pair<XlsxWorkbookDocument, Int> {
    if (sheetIndex !in workbook.sheets.indices) return workbook to 0
    val sheet = workbook.sheets[sheetIndex]
    val populatedRows = sheet.cellsByRow.keys.sorted()
    if (populatedRows.size <= 1) return workbook to 0

    val minRow: Int
    val maxRow: Int
    val minCol: Int
    val maxCol: Int
    if (range.isSingleCell) {
      minRow = populatedRows.first()
      maxRow = populatedRows.last()
      val allCols = sheet.cellsByRow.values.flatMap { it.keys }
      minCol = allCols.minOrNull() ?: 0
      maxCol = allCols.maxOrNull() ?: 0
    } else {
      minRow = range.minRow
      maxRow = range.maxRow
      minCol = range.minCol
      maxCol = range.maxCol
    }

    val seenKeys = HashSet<String>()
    val duplicateRows = mutableListOf<Int>()
    for (r in minRow..maxRow) {
      val rowMap = sheet.cellsByRow[r]
      val hasAny = (minCol..maxCol).any { c ->
        val cell = rowMap?.get(c)
        cell != null && (cell.displayText.isNotBlank() || !cell.formula.isNullOrBlank())
      }
      if (!hasAny) continue
      val signature = (minCol..maxCol).joinToString("\u001F") { c ->
        rowMap?.get(c)?.displayText?.trim()?.lowercase(Locale.getDefault()).orEmpty()
      }
      if (!seenKeys.add(signature)) {
        duplicateRows.add(r)
      }
    }

    if (duplicateRows.isEmpty()) return workbook to 0

    var current = workbook
    for (r in duplicateRows.sortedDescending()) {
      current = XlsxEditEngine.deleteRow(current, sheetIndex, r)
    }
    return current to duplicateRows.size
  }

  fun findMatches(
    sheet: XlsxWorksheet,
    query: String,
    matchCase: Boolean = false,
  ): List<XlsxFindMatch> {
    if (query.isEmpty()) return emptyList()
    val results = mutableListOf<XlsxFindMatch>()
    val sortedRows = sheet.cellsByRow.keys.sorted()
    for (r in sortedRows) {
      val rowMap = sheet.cellsByRow[r] ?: continue
      for (c in rowMap.keys.sorted()) {
        val cell = rowMap[c] ?: continue
        val text = cell.formula ?: cell.displayText
        if (text.contains(query, ignoreCase = !matchCase)) {
          results.add(
            XlsxFindMatch(
              row = r,
              col = c,
              address = cell.address,
              preview = cell.displayText.ifBlank { text },
            )
          )
        }
      }
    }
    return results
  }

  fun replaceOne(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    row: Int,
    col: Int,
    findQuery: String,
    replacement: String,
    matchCase: Boolean = false,
  ): XlsxWorkbookDocument {
    if (sheetIndex !in workbook.sheets.indices || findQuery.isEmpty()) return workbook
    val cell = workbook.sheets[sheetIndex].cellsByRow[row]?.get(col) ?: return workbook
    val source = cell.formula ?: cell.displayText
    val updatedText = source.replace(findQuery, replacement, ignoreCase = !matchCase)
    if (updatedText == source) return workbook
    return XlsxEditEngine.editCell(workbook, sheetIndex, row, col, updatedText)
  }

  fun replaceAll(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    findQuery: String,
    replacement: String,
    matchCase: Boolean = false,
  ): Pair<XlsxWorkbookDocument, Int> {
    if (sheetIndex !in workbook.sheets.indices || findQuery.isEmpty()) return workbook to 0
    val matches = findMatches(workbook.sheets[sheetIndex], findQuery, matchCase)
    if (matches.isEmpty()) return workbook to 0
    var current = workbook
    var count = 0
    for (m in matches) {
      val next = replaceOne(current, sheetIndex, m.row, m.col, findQuery, replacement, matchCase)
      if (next !== current) {
        current = next
        count++
      }
    }
    return current to count
  }
}
