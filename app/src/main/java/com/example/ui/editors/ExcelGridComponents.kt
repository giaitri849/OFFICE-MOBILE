package com.example.ui.editors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.CellStyleData
import com.example.data.util.FormulaEvaluator
import com.example.data.util.WorksheetData
import com.example.ui.theme.DocBlue
import com.example.ui.theme.OfficeFontRegistry
import com.example.ui.theme.PdfRed
import com.example.ui.theme.SheetGreen
import com.example.ui.theme.SlideOrange
import kotlin.math.max
import kotlin.math.min

data class ExcelCellRange(
  val startRow: Int,
  val startCol: Int,
  val endRow: Int,
  val endCol: Int,
) {
  val minRow: Int get() = min(startRow, endRow)
  val maxRow: Int get() = max(startRow, endRow)
  val minCol: Int get() = min(startCol, endCol)
  val maxCol: Int get() = max(startCol, endCol)

  fun contains(r: Int, c: Int): Boolean = r in minRow..maxRow && c in minCol..maxCol

  fun isSingleCell(): Boolean = minRow == maxRow && minCol == maxCol

  fun toRefLabel(): String {
    val startRef = "${FormulaEvaluator.colIndexToLetter(minCol)}${minRow + 1}"
    if (isSingleCell()) return startRef
    val endRef = "${FormulaEvaluator.colIndexToLetter(maxCol)}${maxRow + 1}"
    return "$startRef:$endRef"
  }
}

enum class ExcelChartKind(val labelVi: String) {
  BAR("Cột"),
  LINE("Đường"),
  DONUT("Tròn"),
}

data class ExcelRangeStats(
  val count: Int,
  val numericCount: Int,
  val sum: Double,
  val avg: Double,
  val min: Double,
  val max: Double,
)

fun computeRangeStats(rows: List<List<String>>, range: ExcelCellRange): ExcelRangeStats {
  var count = 0
  val nums = mutableListOf<Double>()
  for (r in range.minRow..range.maxRow) {
    val row = rows.getOrNull(r) ?: continue
    for (c in range.minCol..range.maxCol) {
      val raw = row.getOrNull(c).orEmpty()
      if (raw.isNotBlank()) {
        count++
        val evaluated = FormulaEvaluator.evaluateCell(r, c, rows)
        evaluated.toDoubleOrNull()?.let { nums.add(it) }
      }
    }
  }
  val sum = nums.sum()
  return ExcelRangeStats(
    count = count,
    numericCount = nums.size,
    sum = sum,
    avg = if (nums.isNotEmpty()) sum / nums.size else 0.0,
    min = nums.minOrNull() ?: 0.0,
    max = nums.maxOrNull() ?: 0.0,
  )
}

fun estimateColumnWidthsDp(
  rows: List<List<String>>,
  colCount: Int,
  customWidths: Map<Int, Int>,
): List<Int> {
  return List(colCount) { c ->
    val custom = customWidths[c]
    if (custom != null) {
      custom.coerceIn(58, 280)
    } else {
      var maxChars = 6
      val sampleLimit = min(rows.size, 30)
      for (r in 0 until sampleLimit) {
        val raw = rows[r].getOrNull(c).orEmpty()
        val displayLen = if (raw.startsWith("=")) 10 else raw.length
        if (displayLen > maxChars) maxChars = displayLen
      }
      (maxChars * 8 + 26).coerceIn(88, 176)
    }
  }
}

@Composable
fun PcExcelGrid(
  rows: List<List<String>>,
  visibleRowIndices: List<Int>,
  colCount: Int,
  styles: Map<Pair<Int, Int>, CellStyleData>,
  colWidthsDp: Map<Int, Int>,
  rowHeightsDp: Map<Int, Int>,
  selectedRow: Int,
  selectedCol: Int,
  selectionRange: ExcelCellRange,
  zoomScale: Float,
  showGridlines: Boolean,
  showHeadings: Boolean,
  freezeTopRow: Boolean,
  freezeFirstColumn: Boolean,
  showFormulas: Boolean,
  conditionalHighlight: Boolean,
  isDrawMode: Boolean,
  onSelectCell: (Int, Int) -> Unit,
  onExtendRangeTo: (Int, Int) -> Unit,
  onSelectEntireColumn: (Int) -> Unit,
  onSelectEntireRow: (Int) -> Unit,
  onSelectAllCells: () -> Unit,
  onDoubleTapCell: (Int, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val hScroll = rememberScrollState()
  val vScroll = rememberScrollState()

  val baseColWidths = remember(rows, colCount, colWidthsDp) {
    estimateColumnWidthsDp(rows, colCount, colWidthsDp)
  }
  val scaledColWidths = remember(baseColWidths, zoomScale) {
    baseColWidths.map { (it * zoomScale).dp }
  }
  val rowNumWidth = (if (showHeadings) (44f * zoomScale).coerceIn(36f, 56f) else 0f).dp
  val headerHeight = (30f * zoomScale).coerceIn(26f, 38f).dp
  val defaultRowHeightDp = (36f * zoomScale).coerceIn(30f, 54f)

  val effectiveFreezeRow = freezeTopRow && visibleRowIndices.isNotEmpty()
  val effectiveFreezeCol = freezeFirstColumn && colCount > 1

  val frozenRowIndex = if (effectiveFreezeRow) visibleRowIndices.first() else -1
  val bodyRowIndices = remember(visibleRowIndices, effectiveFreezeRow) {
    if (effectiveFreezeRow) visibleRowIndices.drop(1) else visibleRowIndices
  }

  val gridLineColor = if (showGridlines) Color(0xFFD6DCE5) else Color.Transparent
  val headerBg = Color(0xFFF1F5F9)
  val headerActiveBg = SheetGreen.copy(alpha = 0.16f)
  val freezeDividerColor = SheetGreen.copy(alpha = 0.65f)

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(Color(0xFFE5EAF0)),
  ) {
    // 1. Pinned Column Headers (A, B, C...)
    if (showHeadings) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(headerHeight)
          .background(headerBg),
      ) {
        // Select-all corner triangle cell
        Box(
          modifier = Modifier
            .width(rowNumWidth)
            .fillMaxHeight()
            .background(Color(0xFFE2E8F0))
            .border(0.5.dp, Color(0xFFCBD5E1))
            .clickable(enabled = !isDrawMode) { onSelectAllCells() }
            .testTag("excel_select_all_corner"),
          contentAlignment = Alignment.BottomEnd,
        ) {
          Canvas(modifier = Modifier.size(12.dp).padding(2.dp)) {
            val path = Path().apply {
              moveTo(size.width, 0f)
              lineTo(size.width, size.height)
              lineTo(0f, size.height)
              close()
            }
            drawPath(path, color = Color(0xFF94A3B8))
          }
        }

        // Frozen Col A header
        if (effectiveFreezeCol) {
          val isColSelected = 0 in selectionRange.minCol..selectionRange.maxCol
          ExcelColHeaderCell(
            colIndex = 0,
            width = scaledColWidths[0],
            isSelected = isColSelected,
            activeBg = headerActiveBg,
            normalBg = headerBg,
            enabled = !isDrawMode,
            onClick = { onSelectEntireColumn(0) },
          )
          Box(
            modifier = Modifier
              .width(1.5.dp)
              .fillMaxHeight()
              .background(freezeDividerColor),
          )
        }

        // Scrollable Col Headers
        Row(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .horizontalScroll(hScroll),
        ) {
          val startCol = if (effectiveFreezeCol) 1 else 0
          for (c in startCol until colCount) {
            val isColSelected = c in selectionRange.minCol..selectionRange.maxCol
            ExcelColHeaderCell(
              colIndex = c,
              width = scaledColWidths[c],
              isSelected = isColSelected,
              activeBg = headerActiveBg,
              normalBg = headerBg,
              enabled = !isDrawMode,
              onClick = { onSelectEntireColumn(c) },
            )
          }
        }
      }
      HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 1.dp)
    }

    // 2. Pinned Frozen Top Row (Row 1)
    if (effectiveFreezeRow && frozenRowIndex >= 0) {
      val rowHeight = ((rowHeightsDp[frozenRowIndex]?.toFloat() ?: 36f) * zoomScale).coerceIn(30f, 84f).dp
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(rowHeight)
          .background(Color.White),
      ) {
        if (showHeadings) {
          val isRowSel = frozenRowIndex in selectionRange.minRow..selectionRange.maxRow
          ExcelRowHeaderCell(
            rowNumber = frozenRowIndex + 1,
            width = rowNumWidth,
            isSelected = isRowSel,
            activeBg = headerActiveBg,
            normalBg = headerBg,
            enabled = !isDrawMode,
            onClick = { onSelectEntireRow(frozenRowIndex) },
          )
        }
        if (effectiveFreezeCol) {
          ExcelDataCell(
            rows = rows,
            rowIndex = frozenRowIndex,
            colIndex = 0,
            width = scaledColWidths[0],
            height = rowHeight,
            style = styles[frozenRowIndex to 0],
            isSelected = selectedRow == frozenRowIndex && selectedCol == 0,
            isInRange = selectionRange.contains(frozenRowIndex, 0),
            isHeaderRow = frozenRowIndex == 0,
            zoomScale = zoomScale,
            gridLineColor = gridLineColor,
            showFormulas = showFormulas,
            conditionalHighlight = conditionalHighlight,
            enabled = !isDrawMode,
            onTap = { onSelectCell(frozenRowIndex, 0) },
            onLongPress = { onExtendRangeTo(frozenRowIndex, 0) },
            onDoubleTap = { onDoubleTapCell(frozenRowIndex, 0) },
          )
          Box(
            modifier = Modifier
              .width(1.5.dp)
              .fillMaxHeight()
              .background(freezeDividerColor),
          )
        }
        Row(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .horizontalScroll(hScroll),
        ) {
          val startCol = if (effectiveFreezeCol) 1 else 0
          for (c in startCol until colCount) {
            ExcelDataCell(
              rows = rows,
              rowIndex = frozenRowIndex,
              colIndex = c,
              width = scaledColWidths[c],
              height = rowHeight,
              style = styles[frozenRowIndex to c],
              isSelected = selectedRow == frozenRowIndex && selectedCol == c,
              isInRange = selectionRange.contains(frozenRowIndex, c),
              isHeaderRow = frozenRowIndex == 0,
              zoomScale = zoomScale,
              gridLineColor = gridLineColor,
              showFormulas = showFormulas,
              conditionalHighlight = conditionalHighlight,
              enabled = !isDrawMode,
              onTap = { onSelectCell(frozenRowIndex, c) },
              onLongPress = { onExtendRangeTo(frozenRowIndex, c) },
              onDoubleTap = { onDoubleTapCell(frozenRowIndex, c) },
            )
          }
        }
      }
      HorizontalDivider(color = freezeDividerColor, thickness = 1.5.dp)
    }

    // 3. Main Scrollable Sheet Body (Synchronized Row Numbers + Frozen Col A + 2D Data)
    Row(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .background(Color.White),
    ) {
      // Pinned Row Numbers scrolling vertically
      if (showHeadings) {
        Column(
          modifier = Modifier
            .width(rowNumWidth)
            .fillMaxHeight()
            .verticalScroll(vScroll)
            .background(headerBg),
        ) {
          bodyRowIndices.forEach { r ->
            val rHeight = ((rowHeightsDp[r]?.toFloat() ?: defaultRowHeightDp / zoomScale) * zoomScale)
              .coerceIn(30f, 84f).dp
            val isRowSel = r in selectionRange.minRow..selectionRange.maxRow
            Box(modifier = Modifier.height(rHeight).fillMaxWidth()) {
              ExcelRowHeaderCell(
                rowNumber = r + 1,
                width = rowNumWidth,
                isSelected = isRowSel,
                activeBg = headerActiveBg,
                normalBg = headerBg,
                enabled = !isDrawMode,
                onClick = { onSelectEntireRow(r) },
              )
            }
          }
          Spacer(modifier = Modifier.height(64.dp))
        }
      }

      // Frozen First Column (Col A) scrolling vertically
      if (effectiveFreezeCol) {
        Column(
          modifier = Modifier
            .width(scaledColWidths[0])
            .fillMaxHeight()
            .verticalScroll(vScroll),
        ) {
          bodyRowIndices.forEach { r ->
            val rHeight = ((rowHeightsDp[r]?.toFloat() ?: defaultRowHeightDp / zoomScale) * zoomScale)
              .coerceIn(30f, 84f).dp
            ExcelDataCell(
              rows = rows,
              rowIndex = r,
              colIndex = 0,
              width = scaledColWidths[0],
              height = rHeight,
              style = styles[r to 0],
              isSelected = selectedRow == r && selectedCol == 0,
              isInRange = selectionRange.contains(r, 0),
              isHeaderRow = r == 0,
              zoomScale = zoomScale,
              gridLineColor = gridLineColor,
              showFormulas = showFormulas,
              conditionalHighlight = conditionalHighlight,
              enabled = !isDrawMode,
              onTap = { onSelectCell(r, 0) },
              onLongPress = { onExtendRangeTo(r, 0) },
              onDoubleTap = { onDoubleTapCell(r, 0) },
            )
          }
          Spacer(modifier = Modifier.height(64.dp))
        }
        Box(
          modifier = Modifier
            .width(1.5.dp)
            .fillMaxHeight()
            .background(freezeDividerColor),
        )
      }

      // Main 2D Scrollable Data Pane
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxHeight()
          .horizontalScroll(hScroll)
          .verticalScroll(vScroll),
      ) {
        Column {
          val startCol = if (effectiveFreezeCol) 1 else 0
          bodyRowIndices.forEach { r ->
            val rHeight = ((rowHeightsDp[r]?.toFloat() ?: defaultRowHeightDp / zoomScale) * zoomScale)
              .coerceIn(30f, 84f).dp
            Row(modifier = Modifier.height(rHeight)) {
              for (c in startCol until colCount) {
                ExcelDataCell(
                  rows = rows,
                  rowIndex = r,
                  colIndex = c,
                  width = scaledColWidths[c],
                  height = rHeight,
                  style = styles[r to c],
                  isSelected = selectedRow == r && selectedCol == c,
                  isInRange = selectionRange.contains(r, c),
                  isHeaderRow = r == 0,
                  zoomScale = zoomScale,
                  gridLineColor = gridLineColor,
                  showFormulas = showFormulas,
                  conditionalHighlight = conditionalHighlight,
                  enabled = !isDrawMode,
                  onTap = { onSelectCell(r, c) },
                  onLongPress = { onExtendRangeTo(r, c) },
                  onDoubleTap = { onDoubleTapCell(r, c) },
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(64.dp))
        }
      }
    }
  }
}

@Composable
private fun ExcelColHeaderCell(
  colIndex: Int,
  width: Dp,
  isSelected: Boolean,
  activeBg: Color,
  normalBg: Color,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .width(width)
      .fillMaxHeight()
      .background(if (isSelected) activeBg else normalBg)
      .border(0.5.dp, Color(0xFFCBD5E1))
      .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = FormulaEvaluator.colIndexToLetter(colIndex),
      style = MaterialTheme.typography.labelMedium.copy(
        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
        fontSize = 12.sp,
      ),
      color = if (isSelected) SheetGreen else Color(0xFF334155),
    )
    if (isSelected) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(2.dp)
          .background(SheetGreen),
      )
    }
  }
}

@Composable
private fun ExcelRowHeaderCell(
  rowNumber: Int,
  width: Dp,
  isSelected: Boolean,
  activeBg: Color,
  normalBg: Color,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .width(width)
      .fillMaxHeight()
      .background(if (isSelected) activeBg else normalBg)
      .border(0.5.dp, Color(0xFFCBD5E1))
      .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = rowNumber.toString(),
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
        fontSize = 11.5.sp,
      ),
      color = if (isSelected) SheetGreen else Color(0xFF475569),
    )
    if (isSelected) {
      Box(
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .width(2.dp)
          .fillMaxHeight()
          .background(SheetGreen),
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExcelDataCell(
  rows: List<List<String>>,
  rowIndex: Int,
  colIndex: Int,
  width: Dp,
  height: Dp,
  style: CellStyleData?,
  isSelected: Boolean,
  isInRange: Boolean,
  isHeaderRow: Boolean,
  zoomScale: Float,
  gridLineColor: Color,
  showFormulas: Boolean,
  conditionalHighlight: Boolean,
  enabled: Boolean,
  onTap: () -> Unit,
  onLongPress: () -> Unit,
  onDoubleTap: () -> Unit,
) {
  val raw = rows.getOrNull(rowIndex)?.getOrNull(colIndex).orEmpty()
  val evaluated = remember(rows, rowIndex, colIndex, showFormulas) {
    if (showFormulas) raw else FormulaEvaluator.evaluateCell(rowIndex, colIndex, rows)
  }
  val displayText = remember(evaluated, style, showFormulas) {
    if (showFormulas) {
      evaluated
    } else if (style != null) {
      FormulaEvaluator.formatDisplayValue(evaluated, style.numberFormat, style.decimalPlaces)
    } else {
      evaluated
    }
  }
  val numericVal = evaluated.toDoubleOrNull()
  val autoAlignRight = numericVal != null && !showFormulas && style?.alignCenter != true

  val baseBg = when {
    style?.bgHex != null -> parseHexColorSafe(style.bgHex, Color.White)
    conditionalHighlight && numericVal != null && numericVal >= 8.5 -> Color(0xFFDCFCE7)
    conditionalHighlight && numericVal != null && numericVal < 5.0 -> Color(0xFFFEE2E2)
    isHeaderRow -> Color(0xFFF8FAFC)
    else -> Color.White
  }

  val resolvedBg = when {
    isSelected -> baseBg
    isInRange -> Color(
      red = (baseBg.red * 0.86f + SheetGreen.red * 0.14f),
      green = (baseBg.green * 0.86f + SheetGreen.green * 0.14f),
      blue = (baseBg.blue * 0.86f + SheetGreen.blue * 0.14f),
      alpha = 1f,
    )
    else -> baseBg
  }

  val resolvedTextColor = when {
    evaluated.startsWith("#") -> PdfRed
    style?.textHex != null -> parseHexColorSafe(style.textHex, Color(0xFF0F172A))
    else -> Color(0xFF0F172A)
  }

  val cellFontFamily = remember(style?.fontFamilyName) {
    OfficeFontRegistry.resolveFontFamily(style?.fontFamilyName ?: "Roboto")
  }

  val decoration = when {
    style?.isUnderline == true && style.isStrikethrough ->
      TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
    style?.isUnderline == true -> TextDecoration.Underline
    style?.isStrikethrough == true -> TextDecoration.LineThrough
    else -> TextDecoration.None
  }

  val borderColor = when {
    isSelected -> SheetGreen
    style?.hasThickBorder == true -> Color(0xFF334155)
    else -> gridLineColor
  }
  val borderWidth = when {
    isSelected -> 2.dp
    style?.hasThickBorder == true -> 1.4.dp
    else -> 0.5.dp
  }

  val textAlign = when {
    style?.alignCenter == true -> TextAlign.Center
    style?.alignRight == true || autoAlignRight -> TextAlign.End
    else -> TextAlign.Start
  }
  val boxAlign = when {
    style?.alignCenter == true -> Alignment.Center
    style?.alignRight == true || autoAlignRight -> Alignment.CenterEnd
    else -> Alignment.CenterStart
  }

  Box(
    modifier = Modifier
      .width(width)
      .height(height)
      .background(resolvedBg)
      .border(borderWidth, borderColor)
      .combinedClickable(
        enabled = enabled,
        onClick = onTap,
        onDoubleClick = onDoubleTap,
        onLongClick = onLongPress,
      )
      .padding(horizontal = 6.dp, vertical = 2.dp)
      .testTag("excel_cell_${rowIndex}_${colIndex}"),
    contentAlignment = boxAlign,
  ) {
    Text(
      text = displayText,
      style = MaterialTheme.typography.bodySmall.copy(
        fontSize = ((style?.fontSizeSp ?: 13) * zoomScale).coerceIn(10f, 22f).sp,
        fontFamily = cellFontFamily,
        fontWeight = if (style?.isBold == true || isHeaderRow) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (style?.isItalic == true) FontStyle.Italic else FontStyle.Normal,
        textDecoration = decoration,
      ),
      color = resolvedTextColor,
      textAlign = textAlign,
      maxLines = if (style?.wrapText == false) 1 else 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.fillMaxWidth(),
    )

    // Comment indicator red corner triangle (like desktop Excel)
    if (!style?.comment.isNullOrBlank()) {
      Canvas(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .size(7.dp),
      ) {
        val path = Path().apply {
          moveTo(0f, 0f)
          lineTo(size.width, 0f)
          lineTo(size.width, size.height)
          close()
        }
        drawPath(path, color = PdfRed)
      }
    }

    // Active cell fill-handle square at bottom-right corner
    if (isSelected) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .size(6.dp)
          .background(SheetGreen)
          .border(1.dp, Color.White),
      )
    }
  }
}

@Composable
fun PcExcelSheetTabBar(
  sheets: List<WorksheetData>,
  activeIndex: Int,
  onSelectSheet: (Int) -> Unit,
  onAddSheet: () -> Unit,
  onRenameSheet: (Int) -> Unit,
  onDuplicateSheet: (Int) -> Unit,
  onDeleteSheet: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var menuForIndex by remember { mutableStateOf<Int?>(null) }

  Surface(
    color = Color(0xFFEAEFF5),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column {
      HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 1.dp)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(38.dp)
          .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onAddSheet,
          modifier = Modifier
            .size(34.dp)
            .testTag("excel_add_sheet_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Thêm trang tính mới",
            tint = SheetGreen,
            modifier = Modifier.size(20.dp),
          )
        }

        LazyRow(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          contentPadding = PaddingValues(horizontal = 4.dp),
          verticalAlignment = Alignment.Bottom,
        ) {
          itemsIndexed(sheets) { index, sheet ->
            val selected = index == activeIndex
            Box {
              Surface(
                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                color = if (selected) Color.White else Color(0xFFDCE3EC),
                border = BorderStroke(
                  width = if (selected) 1.dp else 0.5.dp,
                  color = if (selected) SheetGreen.copy(alpha = 0.55f) else Color(0xFFCBD5E1),
                ),
                modifier = Modifier
                  .height(32.dp)
                  .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                  .clickable {
                    if (selected) {
                      menuForIndex = index
                    } else {
                      onSelectSheet(index)
                    }
                  }
                  .testTag("excel_sheet_tab_$index"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = sheet.name,
                    style = MaterialTheme.typography.labelMedium.copy(
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      fontSize = 12.sp,
                    ),
                    color = if (selected) SheetGreen else Color(0xFF334155),
                    modifier = Modifier.padding(horizontal = 12.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (selected) {
                    Box(
                      modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(SheetGreen),
                    )
                  }
                }
              }

              DropdownMenu(
                expanded = menuForIndex == index,
                onDismissRequest = { menuForIndex = null },
              ) {
                DropdownMenuItem(
                  text = { Text("Đổi tên trang tính") },
                  onClick = {
                    menuForIndex = null
                    onRenameSheet(index)
                  },
                )
                DropdownMenuItem(
                  text = { Text("Nhân bản trang tính") },
                  onClick = {
                    menuForIndex = null
                    onDuplicateSheet(index)
                  },
                )
                if (sheets.size > 1) {
                  DropdownMenuItem(
                    text = { Text("Xóa trang tính", color = PdfRed) },
                    onClick = {
                      menuForIndex = null
                      onDeleteSheet(index)
                    },
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun PcExcelStatusBar(
  isProtected: Boolean,
  rangeLabel: String,
  stats: ExcelRangeStats,
  zoomScale: Float,
  onZoomOut: () -> Unit,
  onZoomReset: () -> Unit,
  onZoomIn: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = SheetGreen,
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = if (isProtected) "Khóa" else "Sẵn sàng",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = Color.White,
        )
        Text(
          text = rangeLabel,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.85f),
        )
        if (stats.numericCount > 0) {
          Text(
            text = "TB: ${FormulaEvaluator.formatNumber(stats.avg)} • Đếm: ${stats.count} • Tổng: ${FormulaEvaluator.formatNumber(stats.sum)}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.94f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        } else if (stats.count > 0) {
          Text(
            text = "Đếm: ${stats.count}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.9f),
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "−",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          color = Color.White,
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onZoomOut)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        Text(
          text = "${(zoomScale * 100).toInt()}%",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = Color.White,
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onZoomReset)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        )
        Text(
          text = "+",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          color = Color.White,
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onZoomIn)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
  }
}

@Composable
fun PcExcelChartPanel(
  rows: List<List<String>>,
  onClose: () -> Unit,
) {
  var chartKind by remember { mutableStateOf(ExcelChartKind.BAR) }
  val dataPoints = remember(rows) {
    val pts = mutableListOf<Pair<String, Double>>()
    for (r in 1 until rows.size) {
      val label = rows[r].getOrNull(0)?.takeIf { it.isNotBlank() } ?: "H${r + 1}"
      var num: Double? = null
      for (c in 1 until rows[r].size) {
        val v = FormulaEvaluator.evaluateCell(r, c, rows).toDoubleOrNull()
        if (v != null) {
          num = v
          break
        }
      }
      if (num != null) pts.add(label to num)
    }
    pts.take(8)
  }

  val palette = listOf(SheetGreen, DocBlue, SlideOrange, Color(0xFF7C3AED), PdfRed, Color(0xFF0D9488), Color(0xFFD97706), Color(0xFF2563EB))

  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, SheetGreen.copy(alpha = 0.35f)),
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 10.dp, vertical = 6.dp),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ExcelChartKind.entries.forEach { kind ->
            FilterChip(
              selected = chartKind == kind,
              onClick = { chartKind = kind },
              label = { Text(kind.labelVi, fontSize = 11.sp) },
              leadingIcon = {
                Icon(
                  imageVector = when (kind) {
                    ExcelChartKind.BAR -> Icons.Rounded.BarChart
                    ExcelChartKind.LINE -> Icons.Rounded.ShowChart
                    ExcelChartKind.DONUT -> Icons.Rounded.PieChart
                  },
                  contentDescription = null,
                  modifier = Modifier.size(15.dp),
                )
              },
            )
          }
        }
        IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
          Icon(Icons.Rounded.Close, contentDescription = "Đóng biểu đồ", modifier = Modifier.size(18.dp))
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      if (dataPoints.isEmpty()) {
        Text(
          text = "Nhập ít nhất một cột số liệu từ hàng 2 trở đi để hiển thị biểu đồ.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        val maxVal = dataPoints.maxOf { kotlin.math.abs(it.second) }.coerceAtLeast(1.0)
        when (chartKind) {
          ExcelChartKind.BAR -> {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
              dataPoints.forEachIndexed { idx, (label, value) ->
                val ratio = (kotlin.math.abs(value) / maxVal).toFloat().coerceIn(0.05f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.width(68.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .height(16.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(Color(0xFFE2E8F0)),
                  ) {
                    Box(
                      modifier = Modifier
                        .fillMaxWidth(ratio)
                        .fillMaxHeight()
                        .background(palette[idx % palette.size]),
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = FormulaEvaluator.formatNumber(value),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.width(52.dp),
                    textAlign = TextAlign.End,
                  )
                }
              }
            }
          }

          ExcelChartKind.LINE -> {
            Canvas(
              modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              val stepX = if (dataPoints.size > 1) size.width / (dataPoints.size - 1) else size.width
              val path = Path()
              dataPoints.forEachIndexed { idx, (_, v) ->
                val x = idx * stepX
                val y = size.height - ((v / maxVal).toFloat().coerceIn(0f, 1f) * size.height)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
              }
              drawPath(path, color = SheetGreen, style = Stroke(width = 6f, cap = StrokeCap.Round))
              dataPoints.forEachIndexed { idx, (_, v) ->
                val x = idx * stepX
                val y = size.height - ((v / maxVal).toFloat().coerceIn(0f, 1f) * size.height)
                drawCircle(color = Color.White, radius = 9f, center = Offset(x, y))
                drawCircle(color = SheetGreen, radius = 6f, center = Offset(x, y))
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              dataPoints.forEach { (label, _) ->
                Text(label.take(6), style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
              }
            }
          }

          ExcelChartKind.DONUT -> {
            val total = dataPoints.sumOf { kotlin.math.abs(it.second) }.coerceAtLeast(1.0)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Canvas(modifier = Modifier.size(116.dp).padding(6.dp)) {
                var startAngle = -90f
                dataPoints.forEachIndexed { idx, (_, value) ->
                  val sweep = ((kotlin.math.abs(value) / total) * 360.0).toFloat()
                  drawArc(
                    color = palette[idx % palette.size],
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(12f, 12f),
                    size = Size(size.width - 24f, size.height - 24f),
                    style = Stroke(width = 24f),
                  )
                  startAngle += sweep
                }
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                dataPoints.take(6).forEachIndexed { idx, (label, value) ->
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                      modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(palette[idx % palette.size]),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = "$label (${((kotlin.math.abs(value) / total) * 100).toInt()}%)",
                      style = MaterialTheme.typography.labelSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun ExcelFunctionPickerDialog(
  defaultRange: String,
  onDismiss: () -> Unit,
  onInsertFormula: (String) -> Unit,
) {
  val functions = remember(defaultRange) {
    listOf(
      Triple("SUM", "Tính tổng vùng số liệu", "=SUM($defaultRange)"),
      Triple("AVERAGE", "Tính trung bình cộng", "=AVERAGE($defaultRange)"),
      Triple("MEDIAN", "Tìm số trung vị", "=MEDIAN($defaultRange)"),
      Triple("MAX", "Giá trị lớn nhất", "=MAX($defaultRange)"),
      Triple("MIN", "Giá trị nhỏ nhất", "=MIN($defaultRange)"),
      Triple("COUNT", "Đếm số ô chứa số", "=COUNT($defaultRange)"),
      Triple("COUNTA", "Đếm số ô có dữ liệu", "=COUNTA($defaultRange)"),
      Triple("COUNTIF", "Đếm theo điều kiện", "=COUNTIF($defaultRange,\">=8\")"),
      Triple("SUMIF", "Cộng theo điều kiện", "=SUMIF($defaultRange,\">0\")"),
      Triple("IF", "Điều kiện rẽ nhánh", "=IF(A2>=5,\"Đạt\",\"Chưa đạt\")"),
      Triple("ROUND", "Làm tròn số thập phân", "=ROUND(AVERAGE($defaultRange),1)"),
      Triple("VLOOKUP", "Tra cứu dữ liệu theo cột", "=VLOOKUP(A2,A2:D10,2,FALSE)"),
      Triple("CONCAT", "Nối chuỗi văn bản", "=CONCAT(A2,\" - \",B2)"),
      Triple("UPPER", "Chuyển chữ IN HOA", "=UPPER(A2)"),
      Triple("TODAY", "Ngày hiện tại", "=TODAY()"),
    )
  }
  var query by remember { mutableStateOf("") }
  val filtered = remember(query, functions) {
    if (query.isBlank()) functions
    else functions.filter {
      it.first.contains(query, true) || it.second.contains(query, true)
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Functions, contentDescription = null, tint = SheetGreen)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Chèn hàm Excel (fx)")
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Tìm hàm: SUM, IF, VLOOKUP...") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(
          modifier = Modifier.heightIn(max = 320.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(filtered, key = { it.first }) { (name, desc, template) ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onInsertFormula(template) },
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(
                  text = name,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = SheetGreen,
                )
                Text(
                  text = desc,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = template,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                  color = Color(0xFF475569),
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

@Composable
fun ExcelFindReplaceDialog(
  onDismiss: () -> Unit,
  onFindNext: (String) -> Unit,
  onReplaceAll: (String, String) -> Unit,
) {
  var findText by remember { mutableStateOf("") }
  var replaceText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Tìm & Thay thế (Ctrl+H)") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = findText,
          onValueChange = { findText = it },
          label = { Text("Nội dung cần tìm") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = replaceText,
          onValueChange = { replaceText = it },
          label = { Text("Thay thế bằng") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { if (findText.isNotBlank()) onFindNext(findText) },
          enabled = findText.isNotBlank(),
        ) {
          Text("Tìm tiếp")
        }
        Button(
          onClick = {
            if (findText.isNotBlank()) {
              onReplaceAll(findText, replaceText)
            }
          },
          enabled = findText.isNotBlank(),
        ) {
          Text("Thay tất cả")
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

fun parseHexColorSafe(hex: String, fallback: Color): Color {
  return runCatching {
    Color(android.graphics.Color.parseColor(hex))
  }.getOrDefault(fallback)
}
