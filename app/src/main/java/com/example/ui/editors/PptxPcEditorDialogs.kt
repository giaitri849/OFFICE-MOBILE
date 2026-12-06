package com.example.ui.editors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.PptxBackground
import com.example.data.util.PptxCellBorder
import com.example.data.util.PptxChartData
import com.example.data.util.PptxDesignCatalog
import com.example.data.util.PptxGradientStop
import com.example.data.util.PptxHyperlinkAction
import com.example.data.util.PptxParagraph
import com.example.data.util.PptxShapeCategory
import com.example.data.util.PptxShapePreset
import com.example.data.util.PptxSlideLayoutPreset
import com.example.data.util.PptxSlidePage
import com.example.data.util.PptxTableCell
import com.example.data.util.PptxTableElement
import com.example.data.util.PptxTableRow
import com.example.data.util.PptxTextRun
import com.example.ui.theme.OfficeFontRegistry
import com.example.ui.theme.SlideOrange

@Composable
fun PptxLayoutPickerDialog(
  title: String,
  onSelectLayout: (PptxSlideLayoutPreset) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = {
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.heightIn(max = 380.dp),
      ) {
        items(PptxSlideLayoutPreset.entries) { preset ->
          Surface(
            onClick = {
              onSelectLayout(preset)
              onDismiss()
            },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("pptx_layout_${preset.id}"),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              // Mini schematic icon of layout
              Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color.White,
                border = BorderStroke(1.dp, SlideOrange.copy(alpha = 0.5f)),
                modifier = Modifier.size(56.dp, 34.dp),
              ) {
                Column(
                  modifier = Modifier.padding(4.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  when (preset) {
                    PptxSlideLayoutPreset.TITLE_SLIDE -> {
                      Spacer(Modifier.weight(1f))
                      Box(Modifier.fillMaxWidth().height(6.dp).background(SlideOrange.copy(alpha = 0.7f)))
                      Box(Modifier.fillMaxWidth(0.7f).height(4.dp).align(Alignment.CenterHorizontally).background(Color(0xFF94A3B8)))
                      Spacer(Modifier.weight(1f))
                    }
                    PptxSlideLayoutPreset.TWO_CONTENT, PptxSlideLayoutPreset.COMPARISON -> {
                      Box(Modifier.fillMaxWidth().height(5.dp).background(SlideOrange.copy(alpha = 0.7f)))
                      Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.weight(1f).height(18.dp).background(Color(0xFFCBD5E1)))
                        Box(Modifier.weight(1f).height(18.dp).background(Color(0xFFCBD5E1)))
                      }
                    }
                    PptxSlideLayoutPreset.BLANK -> Unit
                    PptxSlideLayoutPreset.TITLE_ONLY -> {
                      Box(Modifier.fillMaxWidth().height(6.dp).background(SlideOrange.copy(alpha = 0.7f)))
                    }
                    else -> {
                      Box(Modifier.fillMaxWidth().height(5.dp).background(SlideOrange.copy(alpha = 0.7f)))
                      Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFFE2E8F0)))
                    }
                  }
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(preset.labelVi, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(preset.descriptionVi, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
  )
}

@Composable
fun PptxTextEditDialog(
  initialText: String,
  title: String = "Chỉnh sửa nội dung chữ",
  onSave: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var text by remember(initialText) { mutableStateOf(initialText) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Mỗi dòng sẽ tạo thành một đoạn văn bản mới (hỗ trợ đầy đủ Tiếng Việt, Tiếng Anh và Tiếng Khmer).",
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 260.dp).testTag("pptx_text_edit_field"),
          placeholder = { Text("Nhập nội dung...") },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(text)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
        modifier = Modifier.testTag("pptx_text_edit_confirm"),
      ) { Text("Áp dụng") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
  )
}

@Composable
fun PptxTableInsertDialog(
  onInsert: (rows: Int, cols: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var rows by remember { mutableIntStateOf(3) }
  var cols by remember { mutableIntStateOf(3) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chèn bảng biểu", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Chọn kích thước bảng: $rows hàng × $cols cột", fontWeight = FontWeight.SemiBold, color = SlideOrange)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          for (r in 1..6) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              for (c in 1..6) {
                val active = r <= rows && c <= cols
                Box(
                  modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (active) SlideOrange.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, if (active) SlideOrange else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                    .clickable {
                      rows = r
                      cols = c
                    },
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onInsert(rows, cols)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
        modifier = Modifier.testTag("pptx_table_insert_confirm"),
      ) { Text("Chèn bảng") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PptxTableEditDialog(
  table: PptxTableElement,
  onSaveTable: (PptxTableElement) -> Unit,
  onDismiss: () -> Unit,
) {
  var working by remember(table) { mutableStateOf(table) }
  var selRow by remember { mutableIntStateOf(0) }
  var selCol by remember { mutableIntStateOf(0) }

  val safeRow = selRow.coerceIn(0, (working.rows.size - 1).coerceAtLeast(0))
  val safeCol = selCol.coerceIn(0, ((working.rows.getOrNull(safeRow)?.cells?.size ?: 1) - 1).coerceAtLeast(0))
  val currentCell = working.rows.getOrNull(safeRow)?.cells?.getOrNull(safeCol)
  val currentText = currentCell?.paragraphs?.joinToString("\n") { p -> p.runs.joinToString("") { it.text } }.orEmpty()

  fun updateCell(transform: (PptxTableCell) -> PptxTableCell) {
    val newRows = working.rows.mapIndexed { r, row ->
      if (r != safeRow) row
      else row.copy(cells = row.cells.mapIndexed { c, cell -> if (c != safeCol) cell else transform(cell) })
    }
    working = working.copy(rows = newRows)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chỉnh sửa bảng (${working.rows.size}×${working.rows.firstOrNull()?.cells?.size ?: 0})", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Table cell grid selector
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          working.rows.forEachIndexed { r, row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              row.cells.forEachIndexed { c, cell ->
                val isSel = r == safeRow && c == safeCol
                val txt = cell.paragraphs.firstOrNull()?.runs?.joinToString("") { it.text }.orEmpty().ifBlank { "Ô ${r + 1}.${c + 1}" }
                Surface(
                  onClick = { selRow = r; selCol = c },
                  shape = RoundedCornerShape(6.dp),
                  color = cell.fillHex?.let { parseComposeColor(it, Color.White) } ?: MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.weight(1f).height(34.dp),
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(txt, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
        }

        // Selected cell text input
        OutlinedTextField(
          value = currentText,
          onValueChange = { newVal ->
            updateCell { cell ->
              val baseRun = cell.paragraphs.firstOrNull()?.runs?.firstOrNull() ?: PptxTextRun("", fontSizePt = 14f)
              val paras = newVal.split('\n').map { line ->
                PptxParagraph(runs = listOf(baseRun.copy(text = line)), alignment = "left")
              }
              cell.copy(paragraphs = paras)
            }
          },
          label = { Text("Nội dung ô Hàng ${safeRow + 1} - Cột ${safeCol + 1}") },
          modifier = Modifier.fillMaxWidth(),
        )

        // Add / Remove row & column
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(onClick = {
            val cols = working.rows.firstOrNull()?.cells?.size ?: 3
            val newRow = PptxTableRow(cells = List(cols) { PptxTableCell(paragraphs = listOf(PptxParagraph(runs = listOf(PptxTextRun("", fontSizePt = 14f))))) })
            working = working.copy(rows = working.rows + newRow)
          }) { Text("+ Hàng", fontSize = 11.sp) }

          OutlinedButton(
            enabled = working.rows.size > 1,
            onClick = {
              working = working.copy(rows = working.rows.filterIndexed { i, _ -> i != safeRow })
              selRow = (safeRow - 1).coerceAtLeast(0)
            },
          ) { Text("- Hàng", fontSize = 11.sp) }

          OutlinedButton(onClick = {
            val newRows = working.rows.map { row ->
              row.copy(cells = row.cells + PptxTableCell(paragraphs = listOf(PptxParagraph(runs = listOf(PptxTextRun("", fontSizePt = 14f))))))
            }
            val newColCount = newRows.firstOrNull()?.cells?.size ?: 1
            working = working.copy(
              rows = newRows,
              colWidthsEmu = List(newColCount) { working.cxEmu / newColCount.coerceAtLeast(1) },
            )
          }) { Text("+ Cột", fontSize = 11.sp) }

          OutlinedButton(
            enabled = (working.rows.firstOrNull()?.cells?.size ?: 0) > 1,
            onClick = {
              val newRows = working.rows.map { row -> row.copy(cells = row.cells.filterIndexed { i, _ -> i != safeCol }) }
              val newColCount = newRows.firstOrNull()?.cells?.size ?: 1
              working = working.copy(
                rows = newRows,
                colWidthsEmu = List(newColCount) { working.cxEmu / newColCount.coerceAtLeast(1) },
              )
              selCol = (safeCol - 1).coerceAtLeast(0)
            },
          ) { Text("- Cột", fontSize = 11.sp) }
        }

        // Cell Background Color & Border Color
        Text("Màu nền ô đang chọn:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(null, "#FFFFFF", "#EFF6FF", "#FEF3C7", "#DCFCE7", "#FEE2E2", "#F3E8FF", "#1E3A8A").forEach { hex ->
            Box(
              modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (hex == null) Color.Transparent else parseComposeColor(hex, Color.White))
                .border(1.5.dp, if (currentCell?.fillHex == hex) SlideOrange else Color(0xFF94A3B8), CircleShape)
                .clickable { updateCell { it.copy(fillHex = hex) } },
            )
          }
        }
        Text("Màu viền bảng:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("#CBD5E1", "#64748B", "#0F172A", "#2563EB", "#D24726", "#16A34A").forEach { hex ->
            Box(
              modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(parseComposeColor(hex, Color.Gray))
                .border(1.5.dp, Color.White, CircleShape)
                .clickable {
                  val b = PptxCellBorder(hex, 1f)
                  working = working.copy(
                    rows = working.rows.map { row ->
                      row.copy(cells = row.cells.map { it.copy(borderTop = b, borderRight = b, borderBottom = b, borderLeft = b) })
                    },
                  )
                },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSaveTable(working)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
      ) { Text("Lưu bảng") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PptxShapeGalleryDialog(
  onSelectShape: (PptxShapePreset) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedCat by remember { mutableStateOf(PptxShapeCategory.BASIC) }
  val shapes = remember(selectedCat) { PptxDesignCatalog.SHAPE_GALLERY.filter { it.category == selectedCat } }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chèn hình dạng (Shapes)", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PptxShapeCategory.entries.forEach { cat ->
            FilterChip(
              selected = selectedCat == cat,
              onClick = { selectedCat = cat },
              label = { Text(cat.labelVi, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SlideOrange, selectedLabelColor = Color.White),
            )
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
        ) {
          shapes.forEach { preset ->
            Surface(
              onClick = {
                onSelectShape(preset)
                onDismiss()
              },
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Text(
                text = preset.labelVi,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
              )
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
  )
}

@Composable
fun PptxChartEditorDialog(
  initialChart: PptxChartData,
  onSave: (PptxChartData) -> Unit,
  onDismiss: () -> Unit,
) {
  var chartType by remember(initialChart) { mutableStateOf(initialChart.chartType) }
  var title by remember(initialChart) { mutableStateOf(initialChart.title) }
  var colorHex by remember(initialChart) { mutableStateOf(initialChart.seriesColorHex) }
  val rows = remember(initialChart) {
    mutableStateListOf<Pair<String, String>>().apply {
      val count = minOf(initialChart.categories.size, initialChart.values.size).coerceAtLeast(1)
      for (i in 0 until count) {
        add(initialChart.categories.getOrElse(i) { "Mục ${i + 1}" } to initialChart.values.getOrElse(i) { 50f }.toString())
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Biểu đồ & Dữ liệu", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("column" to "Cột", "bar" to "Thanh ngang", "line" to "Đường", "pie" to "Tròn").forEach { (id, lbl) ->
            FilterChip(
              selected = chartType == id,
              onClick = { chartType = id },
              label = { Text(lbl, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SlideOrange, selectedLabelColor = Color.White),
            )
          }
        }
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Tiêu đề biểu đồ") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("Bảng dữ liệu thu nhỏ:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        rows.forEachIndexed { idx, (cat, valStr) ->
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = cat,
              onValueChange = { rows[idx] = it to valStr },
              label = { Text("Nhãn") },
              singleLine = true,
              modifier = Modifier.weight(1.2f),
            )
            OutlinedTextField(
              value = valStr,
              onValueChange = { rows[idx] = cat to it },
              label = { Text("Giá trị") },
              singleLine = true,
              modifier = Modifier.weight(0.9f),
            )
            if (rows.size > 2) {
              IconButton(onClick = { rows.removeAt(idx) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa dòng", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
              }
            }
          }
        }
        OutlinedButton(
          onClick = { rows.add("Mục ${rows.size + 1}" to "60") },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Thêm dòng dữ liệu")
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            PptxChartData(
              chartType = chartType,
              title = title.ifBlank { "Biểu đồ" },
              categories = rows.map { it.first.ifBlank { "Mục" } },
              values = rows.map { it.second.replace(',', '.').toFloatOrNull() ?: 0f },
              seriesColorHex = colorHex,
            ),
          )
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
      ) { Text("Áp dụng biểu đồ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
  )
}

@Composable
fun PptxHeaderFooterDialog(
  slide: PptxSlidePage,
  onApply: (header: String, footer: String, showNumber: Boolean, applyAll: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var header by remember(slide) { mutableStateOf(slide.headerText) }
  var footer by remember(slide) { mutableStateOf(slide.footerText) }
  var showNum by remember(slide) { mutableStateOf(slide.showSlideNumber) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Đầu trang, Chân trang & Số trang", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = header, onValueChange = { header = it }, label = { Text("Đầu trang (Header)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("Chân trang (Footer)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Hiển thị số trang (Slide Number)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
          Switch(checked = showNum, onCheckedChange = { showNum = it })
        }
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { onApply(header, footer, showNum, false); onDismiss() }) { Text("Trang này") }
        Button(
          onClick = { onApply(header, footer, showNum, true); onDismiss() },
          colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
        ) { Text("Tất cả") }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
  )
}

@Composable
fun PptxHyperlinkDialog(
  current: PptxHyperlinkAction?,
  slideCount: Int,
  onSave: (PptxHyperlinkAction?) -> Unit,
  onDismiss: () -> Unit,
) {
  var isSlideMode by remember { mutableStateOf(current is PptxHyperlinkAction.SlideJump) }
  var url by remember { mutableStateOf((current as? PptxHyperlinkAction.ExternalUrl)?.url ?: "https://") }
  var targetSlide by remember { mutableIntStateOf(((current as? PptxHyperlinkAction.SlideJump)?.targetSlideIndex ?: 0) + 1) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chèn siêu liên kết (Hyperlink)", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = !isSlideMode, onClick = { isSlideMode = false }, label = { Text("Liên kết Web") })
          FilterChip(selected = isSlideMode, onClick = { isSlideMode = true }, label = { Text("Nhảy tới Slide") })
        }
        if (!isSlideMode) {
          OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Địa chỉ URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        } else {
          Text("Chọn trang đích (1 - $slideCount):", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in 1..slideCount.coerceAtLeast(1)) {
              FilterChip(selected = targetSlide == s, onClick = { targetSlide = s }, label = { Text("Trang $s") })
            }
          }
        }
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (current != null) {
          TextButton(onClick = { onSave(null); onDismiss() }) { Text("Gỡ liên kết", color = Color(0xFFDC2626)) }
        }
        Button(
          onClick = {
            val action = if (isSlideMode) {
              PptxHyperlinkAction.SlideJump((targetSlide - 1).coerceIn(0, (slideCount - 1).coerceAtLeast(0)))
            } else {
              val trimmed = url.trim()
              if (trimmed.isNotBlank() && trimmed != "https://") PptxHyperlinkAction.ExternalUrl(trimmed) else null
            }
            onSave(action)
            onDismiss()
          },
          colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
        ) { Text("Lưu") }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
  )
}

@Composable
fun PptxFindReplaceDialog(
  onReplace: (find: String, replaceWith: String, replaceAllSlides: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var findText by remember { mutableStateOf("") }
  var replaceText by remember { mutableStateOf("") }
  var allSlides by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Tìm & Thay thế", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = findText, onValueChange = { findText = it }, label = { Text("Tìm nội dung") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = replaceText, onValueChange = { replaceText = it }, label = { Text("Thay thế bằng") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Áp dụng toàn bộ bài thuyết trình", fontSize = 13.sp)
          Switch(checked = allSlides, onCheckedChange = { allSlides = it })
        }
      }
    },
    confirmButton = {
      Button(
        enabled = findText.isNotBlank(),
        onClick = {
          onReplace(findText, replaceText, allSlides)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
      ) { Text("Thay thế") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PptxFormatBackgroundDialog(
  current: PptxBackground,
  onApplyBackground: (PptxBackground, applyAll: Boolean) -> Unit,
  onPickImageBackground: () -> Unit,
  onDismiss: () -> Unit,
) {
  var mode by remember {
    mutableStateOf(
      when (current) {
        is PptxBackground.Gradient -> "gradient"
        is PptxBackground.Image -> "image"
        else -> "solid"
      },
    )
  }
  var color1 by remember {
    mutableStateOf(
      when (current) {
        is PptxBackground.Solid -> current.hexColor
        is PptxBackground.Gradient -> current.stops.firstOrNull()?.hexColor ?: "#FFFFFF"
        is PptxBackground.Image -> current.fallbackHex
      },
    )
  }
  var color2 by remember {
    mutableStateOf(
      (current as? PptxBackground.Gradient)?.stops?.lastOrNull()?.hexColor ?: "#DBEAFE",
    )
  }
  var angle by remember { mutableFloatStateOf((current as? PptxBackground.Gradient)?.angleDeg ?: 135f) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Định dạng nền (Format Background)", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(selected = mode == "solid", onClick = { mode = "solid" }, label = { Text("Màu đơn") })
          FilterChip(selected = mode == "gradient", onClick = { mode = "gradient" }, label = { Text("Gradient") })
          FilterChip(selected = mode == "image", onClick = { mode = "image" }, label = { Text("Ảnh nền") })
        }

        if (mode == "image") {
          OutlinedButton(
            onClick = {
              onDismiss()
              onPickImageBackground()
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.Image, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Chọn ảnh nền từ thư viện (Photo Picker)")
          }
        } else {
          Text("Màu chính:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PptxDesignCatalog.QUICK_PALETTE_COLORS.forEach { hex ->
              Box(
                modifier = Modifier
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(parseComposeColor(hex, Color.White))
                  .border(if (color1.equals(hex, true)) 2.5.dp else 1.dp, if (color1.equals(hex, true)) SlideOrange else Color(0xFF94A3B8), CircleShape)
                  .clickable { color1 = hex },
              )
            }
          }
          if (mode == "gradient") {
            Text("Màu chuyển tiếp thứ 2:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              PptxDesignCatalog.QUICK_PALETTE_COLORS.forEach { hex ->
                Box(
                  modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(parseComposeColor(hex, Color.White))
                    .border(if (color2.equals(hex, true)) 2.5.dp else 1.dp, if (color2.equals(hex, true)) SlideOrange else Color(0xFF94A3B8), CircleShape)
                    .clickable { color2 = hex },
                )
              }
            }
            Text("Góc Gradient:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(0f, 45f, 90f, 135f, 180f).forEach { deg ->
                FilterChip(selected = angle == deg, onClick = { angle = deg }, label = { Text("${deg.toInt()}°", fontSize = 11.sp) })
              }
            }
          }
        }
      }
    },
    confirmButton = {
      if (mode != "image") {
        val bg = if (mode == "gradient") {
          PptxBackground.Gradient(listOf(PptxGradientStop(0f, color1), PptxGradientStop(100f, color2)), angle)
        } else {
          PptxBackground.Solid(color1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(onClick = { onApplyBackground(bg, false); onDismiss() }) { Text("Trang này") }
          Button(
            onClick = { onApplyBackground(bg, true); onDismiss() },
            colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
          ) { Text("Áp dụng tất cả") }
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PptxColorPickerDialog(
  title: String,
  allowNone: Boolean,
  onSelectColor: (String?) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (allowNone) {
          OutlinedButton(
            onClick = { onSelectColor(null); onDismiss() },
            modifier = Modifier.fillMaxWidth(),
          ) { Text("Không màu (Trong suốt)") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          PptxDesignCatalog.QUICK_PALETTE_COLORS.forEach { hex ->
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(parseComposeColor(hex, Color.Black))
                .border(1.dp, Color(0xFF94A3B8), CircleShape)
                .clickable {
                  onSelectColor(hex)
                  onDismiss()
                },
            )
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
  )
}

@Composable
fun PptxFontFamilyDialog(
  currentFont: String,
  onSelectFont: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val allFonts = remember {
    val registryNames = OfficeFontRegistry.allFonts.map { it.displayName }
    (PptxDesignCatalog.KHMER_AND_VIETNAMESE_FONTS + registryNames).distinct()
  }
  val filtered = remember(query, allFonts) {
    if (query.isBlank()) allFonts else allFonts.filter { it.contains(query, ignoreCase = true) }
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chọn phông chữ (Việt / Anh / Khmer)", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Tìm font (vd: Noto Sans Khmer, Roboto...)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
          items(filtered) { fontName ->
            val isSel = fontName.equals(currentFont, ignoreCase = true)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onSelectFont(fontName)
                  onDismiss()
                }
                .background(if (isSel) SlideOrange.copy(alpha = 0.12f) else Color.Transparent)
                .padding(horizontal = 10.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(fontName, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, color = if (isSel) SlideOrange else MaterialTheme.colorScheme.onSurface)
              if (fontName.contains("Khmer", ignoreCase = true)) {
                Text("ខ្មែរ", fontSize = 11.sp, color = SlideOrange, fontWeight = FontWeight.Bold)
              }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
  )
}

@Composable
fun PptxFileInfoDialog(
  fileName: String,
  slideCount: Int,
  aspectRatioLabel: String,
  fileSizeBytes: Long,
  themeName: String,
  onDismiss: () -> Unit,
) {
  val sizeText = when {
    fileSizeBytes >= 1_048_576L -> String.format("%.2f MB", fileSizeBytes / 1_048_576f)
    fileSizeBytes >= 1024L -> "${fileSizeBytes / 1024L} KB"
    else -> "$fileSizeBytes B"
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Thông tin tệp PowerPoint", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InfoLine("Tên tệp", fileName)
        InfoLine("Số trang (Slide)", "$slideCount trang")
        InfoLine("Tỷ lệ khung hình", aspectRatioLabel)
        InfoLine("Chủ đề (Theme)", themeName)
        InfoLine("Dung lượng tệp", sizeText)
        InfoLine("Định dạng chuẩn", "OOXML PowerPoint (.pptx)")
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
  )
}

@Composable
private fun InfoLine(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
fun PptxSlideshowSetupDialog(
  loopSlideshow: Boolean,
  useTimings: Boolean,
  onSave: (loop: Boolean, useTimings: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var loop by remember(loopSlideshow) { mutableStateOf(loopSlideshow) }
  var timings by remember(useTimings) { mutableStateOf(useTimings) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Thiết lập trình chiếu (Slide Show)", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Lặp lại liên tục", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("Quay lại Slide 1 tự động sau trang cuối", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = loop, onCheckedChange = { loop = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Dùng thời gian chuyển tự động", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("Áp dụng bộ đếm tự chuyển trang nếu có", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = timings, onCheckedChange = { timings = it })
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(loop, timings); onDismiss() },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
      ) { Text("Lưu thiết lập") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
  )
}

@Composable
fun PptxSaveNewFileNameDialog(
  initialName: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName.removeSuffix(".pptx")) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Lưu bài thuyết trình mới", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tệp sẽ được lưu vào thư mục Documents/EduOffice/ và mở lại bất cứ lúc nào.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Tên tệp (.pptx)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("pptx_save_new_name_input"),
        )
      }
    },
    confirmButton = {
      Button(
        enabled = name.isNotBlank(),
        onClick = { onConfirm(name.trim()); onDismiss() },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
        modifier = Modifier.testTag("pptx_save_new_name_confirm"),
      ) { Text("Lưu tệp") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
  )
}
