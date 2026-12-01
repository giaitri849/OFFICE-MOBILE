package com.example.ui.editors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.WordAlignment
import com.example.data.util.WordTableCell
import com.example.data.util.WordTableData
import com.example.data.util.WordTableRow
import com.example.ui.theme.DocBlue
import com.example.ui.theme.NavyPrimary

@Composable
fun WordTableBlock(
  table: WordTableData,
  fontFamily: FontFamily,
  baseFontSizeSp: Int,
  zoomScale: Float,
  readOnly: Boolean,
  isSelected: Boolean,
  findQuery: String = "",
  findMatchCase: Boolean = false,
  onSelectTable: () -> Unit = {},
  onUpdateTable: (WordTableData) -> Unit = {},
  onDeleteTable: (() -> Unit)? = null,
) {
  if (table.rows.isEmpty()) return

  val colCount = table.columnCount
  val dividerWidthDp = 1.dp
  val borderColor = if (isSelected && !readOnly) {
    DocBlue.copy(alpha = 0.65f)
  } else {
    Color(0xFFCBD5E1)
  }
  val innerGridColor = Color(0xFFD5DFEE)
  val headerBgDefault = Color(0xFFEBF2FF)
  val zebraRowBg = Color(0xFFF8FAFC)
  val cellFontSp = ((baseFontSizeSp - 1).coerceIn(11, 18) * zoomScale).coerceIn(10f, 24f)
  val cellLineHeightSp = (cellFontSp * 1.35f)

  // Compute content-aware column weights when OOXML grid widths are absent
  val resolvedWeights = remember(table) {
    if (table.columnWeights.size == colCount && table.columnWeights.sum() > 0f) {
      val sum = table.columnWeights.sum()
      table.columnWeights.map { (it / sum).coerceAtLeast(0.08f) }
    } else {
      val maxLens = IntArray(colCount) { 4 }
      table.rows.forEach { row ->
        var cursor = 0
        row.cells.forEach { cell ->
          val span = cell.colSpan.coerceAtLeast(1)
          if (span == 1 && cursor in 0 until colCount) {
            val longestLine = cell.text.split("\n").maxOfOrNull { it.length } ?: 0
            if (longestLine > maxLens[cursor]) {
              maxLens[cursor] = longestLine
            }
          }
          cursor += span
        }
      }
      val clamped = maxLens.map { it.coerceIn(5, 34).toFloat() }
      val total = clamped.sum().coerceAtLeast(1f)
      clamped.map { it / total }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
      .testTag("word_table_block"),
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val availableWidth = maxWidth
      val totalDividerSpace = dividerWidthDp * (colCount + 1)
      val usableAvailable = (availableWidth - totalDividerSpace).coerceAtLeast(120.dp)

      val totalW = resolvedWeights.sum().coerceAtLeast(0.01f)
      val columnWidths: List<Dp> = resolvedWeights.map { w ->
        (usableAvailable * (w / totalW)).coerceAtLeast(24.dp)
      }
      val rawSum = columnWidths.fold(0.dp) { acc, w -> acc + w }
      val fitScale = if (rawSum > usableAvailable && rawSum > 0.dp) {
        (usableAvailable.value / rawSum.value).coerceAtMost(1f)
      } else {
        1f
      }
      val fittedColumnWidths = columnWidths.map { (it.value * fitScale).dp }
      val tableContentWidth = fittedColumnWidths.fold(0.dp) { acc, w -> acc + w } + dividerWidthDp * (colCount - 1)
      val cellPadH = (6f / zoomScale.coerceAtLeast(1f)).coerceIn(3f, 8f).dp
      val cellPadV = (5f * zoomScale.coerceIn(0.65f, 1.35f)).dp

      Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.White,
            border = BorderStroke(if (isSelected && !readOnly) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = !readOnly) { onSelectTable() },
          ) {
            Column(modifier = Modifier.width(tableContentWidth)) {
              table.rows.forEachIndexed { rowIdx, row ->
                val isHeaderRow = row.isHeaderRow
                Row(
                  modifier = Modifier
                    .width(tableContentWidth)
                    .height(IntrinsicSize.Min),
                ) {
                  var colCursor = 0
                  row.cells.forEachIndexed { cellIdx, cell ->
                    val span = cell.colSpan.coerceAtLeast(1)
                    val endCol = (colCursor + span).coerceAtMost(fittedColumnWidths.size)
                    var cellWidth = 0.dp
                    for (c in colCursor until endCol) {
                      cellWidth += fittedColumnWidths[c]
                    }
                    if (endCol - colCursor > 1) {
                      cellWidth += dividerWidthDp * (endCol - colCursor - 1)
                    }
                    if (cellWidth <= 0.dp) cellWidth = (usableAvailable / colCount.coerceAtLeast(1))
                    colCursor = endCol

                    val hasSearchHit = findQuery.isNotBlank() &&
                      cell.text.contains(findQuery, ignoreCase = !findMatchCase)

                    val cellBg = when {
                      hasSearchHit -> Color(0xFFFEF08A)
                      !cell.shadingHex.isNullOrBlank() -> parseTableColorSafe(cell.shadingHex, headerBgDefault)
                      isHeaderRow || cell.isHeader -> headerBgDefault
                      rowIdx % 2 == 1 -> zebraRowBg
                      else -> Color.White
                    }

                    val cellAlign = when (cell.alignment) {
                      WordAlignment.LEFT -> TextAlign.Start
                      WordAlignment.CENTER -> TextAlign.Center
                      WordAlignment.RIGHT -> TextAlign.End
                      WordAlignment.JUSTIFY -> TextAlign.Justify
                    }

                    val cellTextStyle = TextStyle(
                      fontFamily = fontFamily,
                      fontSize = cellFontSp.sp,
                      lineHeight = cellLineHeightSp.sp,
                      fontWeight = if (cell.isBold || cell.isHeader || isHeaderRow) {
                        FontWeight.SemiBold
                      } else {
                        FontWeight.Normal
                      },
                      textAlign = cellAlign,
                      color = if (isHeaderRow || cell.isHeader) NavyPrimary else Color(0xFF0F172A),
                    )

                    Box(
                      modifier = Modifier
                        .width(cellWidth)
                        .fillMaxHeight()
                        .background(cellBg)
                        .padding(horizontal = cellPadH, vertical = cellPadV),
                      contentAlignment = when (cell.alignment) {
                        WordAlignment.CENTER -> Alignment.Center
                        WordAlignment.RIGHT -> Alignment.CenterEnd
                        else -> Alignment.CenterStart
                      },
                    ) {
                      if (readOnly) {
                        Text(
                          text = cell.text.ifEmpty { " " },
                          style = cellTextStyle,
                          softWrap = true,
                          modifier = Modifier.fillMaxWidth(),
                        )
                      } else {
                        BasicTextField(
                          value = cell.text,
                          onValueChange = { updatedText ->
                            onSelectTable()
                            val nextRows = table.rows.mapIndexed { rI, existingRow ->
                              if (rI != rowIdx) {
                                existingRow
                              } else {
                                existingRow.copy(
                                  cells = existingRow.cells.mapIndexed { cI, existingCell ->
                                    if (cI == cellIdx) existingCell.copy(text = updatedText) else existingCell
                                  }
                                )
                              }
                            }
                            onUpdateTable(table.copy(rows = nextRows))
                          },
                          textStyle = cellTextStyle,
                          cursorBrush = SolidColor(DocBlue),
                          modifier = Modifier.fillMaxWidth(),
                        )
                      }
                    }

                    if (cellIdx < row.cells.lastIndex) {
                      Box(
                        modifier = Modifier
                          .width(dividerWidthDp)
                          .fillMaxHeight()
                          .background(innerGridColor),
                      )
                    }
                  }
                }

                if (rowIdx < table.rows.lastIndex) {
                  HorizontalDivider(
                    thickness = 1.dp,
                    color = if (isHeaderRow) DocBlue.copy(alpha = 0.30f) else innerGridColor,
                  )
                }
              }
            }
          }
        }

        if (isSelected && !readOnly) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TableMiniActionPill(label = "+ Dòng") {
              val newRow = WordTableRow(
                cells = List(colCount) { WordTableCell(text = "") },
                isHeaderRow = false,
              )
              onUpdateTable(table.copy(rows = table.rows + newRow))
            }
            TableMiniActionPill(label = "+ Cột") {
              val nextRows = table.rows.mapIndexed { rIdx, existingRow ->
                val newCell = WordTableCell(
                  text = if (rIdx == 0 && existingRow.isHeaderRow) "Cột ${colCount + 1}" else "",
                  isHeader = existingRow.isHeaderRow,
                  isBold = existingRow.isHeaderRow,
                )
                existingRow.copy(cells = existingRow.cells + newCell)
              }
              onUpdateTable(table.copy(rows = nextRows, columnWeights = emptyList()))
            }
            if (table.rows.size > 1) {
              TableMiniActionPill(label = "− Dòng") {
                onUpdateTable(table.copy(rows = table.rows.dropLast(1)))
              }
            }
            if (onDeleteTable != null) {
              TableMiniActionPill(
                label = "Xóa bảng",
                tint = Color(0xFFD13239),
                onClick = onDeleteTable,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TableMiniActionPill(
  label: String,
  tint: Color = DocBlue,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = tint.copy(alpha = 0.10f),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.30f)),
    modifier = Modifier.clickable(onClick = onClick),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = tint,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}

private fun parseTableColorSafe(hex: String, fallback: Color): Color =
  runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
