package com.example.ui.editors

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.BorderAll
import androidx.compose.material.icons.rounded.BorderClear
import androidx.compose.material.icons.rounded.BorderOuter
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.WrapText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.XlsxBorderPreset
import com.example.data.util.XlsxCellStyle
import com.example.data.util.XlsxNumberFormatPreset
import com.example.data.util.XlsxRange
import com.example.data.util.XlsxWorkSessionManager
import kotlin.math.roundToInt

private val ToolbarExcelGreen = Color(0xFF185C37)

private val FONT_SIZE_CHOICES = listOf(8, 9, 10, 11, 12, 14, 16, 18, 20, 24, 28, 36)

private val TEXT_COLOR_SWATCHES = listOf(
  "#111827" to "Đen",
  "#475569" to "Xám đậm",
  "#DC2626" to "Đỏ",
  "#EA580C" to "Cam",
  "#CA8A04" to "Vàng đậm",
  "#15803D" to "Xanh lá",
  "#1D4ED8" to "Xanh dương",
  "#7C3AED" to "Tím",
  "#FFFFFF" to "Trắng",
)

private val FILL_COLOR_SWATCHES = listOf(
  null to "Không nền",
  "#FEF9C3" to "Vàng nhạt",
  "#DCFCE7" to "Xanh lá nhạt",
  "#DBEAFE" to "Xanh dương nhạt",
  "#FEE2E2" to "Đỏ nhạt",
  "#F3E8FF" to "Tím nhạt",
  "#FFEDD5" to "Cam nhạt",
  "#F1F5F9" to "Xám nhạt",
  "#185C37" to "Xanh Excel",
  "#1E3A8A" to "Xanh navy",
)

/**
 * Horizontally scrollable Microsoft Excel PC Formatting & Structure Toolbar for Edit Mode.
 */
@Composable
fun XlsxPcEditToolbar(
  activeStyle: XlsxCellStyle,
  selectionRange: XlsxRange,
  rangeSelectMode: Boolean,
  isMergedInSelection: Boolean,
  hasFrozenPanes: Boolean,
  onToggleRangeSelectMode: () -> Unit,
  onToggleBold: () -> Unit,
  onToggleItalic: () -> Unit,
  onToggleUnderline: () -> Unit,
  onSetFontSize: (Float) -> Unit,
  onSetTextColor: (String) -> Unit,
  onSetFillColor: (String?) -> Unit,
  onSetHorizontalAlign: (String) -> Unit,
  onSetVerticalAlign: (String) -> Unit,
  onToggleWrapText: () -> Unit,
  onApplyBorderPreset: (XlsxBorderPreset) -> Unit,
  onToggleMerge: () -> Unit,
  onApplyNumberFormat: (XlsxNumberFormatPreset) -> Unit,
  onInsertRowAbove: () -> Unit,
  onInsertRowBelow: () -> Unit,
  onDeleteRow: () -> Unit,
  onInsertColLeft: () -> Unit,
  onInsertColRight: () -> Unit,
  onDeleteCol: () -> Unit,
  onOpenResizeDialog: () -> Unit,
  onFreezeAtSelection: () -> Unit,
  onUnfreezePanes: () -> Unit,
  onClearRange: () -> Unit,
) {
  var showFontSizeMenu by remember { mutableStateOf(false) }
  var showTextColorMenu by remember { mutableStateOf(false) }
  var showFillColorMenu by remember { mutableStateOf(false) }
  var showBorderMenu by remember { mutableStateOf(false) }
  var showNumFmtMenu by remember { mutableStateOf(false) }
  var showStructureMenu by remember { mutableStateOf(false) }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 8.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      // Range selection toggle (e.g. B2:D6)
      EditToolbarChip(
        label = if (selectionRange.isSingleCell) "Chọn vùng" else selectionRange.toRefLabel(),
        icon = Icons.Rounded.SelectAll,
        selected = rangeSelectMode || !selectionRange.isSingleCell,
        onClick = onToggleRangeSelectMode,
        modifier = Modifier.testTag("xlsx_edit_range_btn"),
      )

      ToolbarDivider()

      // Font B / I / U
      EditToolbarIconButton(
        icon = Icons.Rounded.FormatBold,
        contentDescription = "In đậm",
        selected = activeStyle.isBold,
        onClick = onToggleBold,
        modifier = Modifier.testTag("xlsx_edit_bold_btn"),
      )
      EditToolbarIconButton(
        icon = Icons.Rounded.FormatItalic,
        contentDescription = "In nghiêng",
        selected = activeStyle.isItalic,
        onClick = onToggleItalic,
        modifier = Modifier.testTag("xlsx_edit_italic_btn"),
      )
      EditToolbarIconButton(
        icon = Icons.Rounded.FormatUnderlined,
        contentDescription = "Gạch chân",
        selected = activeStyle.isUnderline,
        onClick = onToggleUnderline,
        modifier = Modifier.testTag("xlsx_edit_underline_btn"),
      )

      // Font size dropdown (8..36)
      Box {
        EditToolbarChip(
          label = "${activeStyle.fontSizePt.roundToInt()}pt",
          selected = showFontSizeMenu,
          onClick = { showFontSizeMenu = true },
          modifier = Modifier.testTag("xlsx_edit_fontsize_btn"),
        )
        DropdownMenu(
          expanded = showFontSizeMenu,
          onDismissRequest = { showFontSizeMenu = false },
        ) {
          FONT_SIZE_CHOICES.forEach { sz ->
            DropdownMenuItem(
              text = {
                Text(
                  text = "$sz pt",
                  fontWeight = if (activeStyle.fontSizePt.roundToInt() == sz) FontWeight.Bold else FontWeight.Normal,
                  color = if (activeStyle.fontSizePt.roundToInt() == sz) ToolbarExcelGreen else MaterialTheme.colorScheme.onSurface,
                )
              },
              onClick = {
                showFontSizeMenu = false
                onSetFontSize(sz.toFloat())
              },
            )
          }
        }
      }

      // Text Color palette
      Box {
        EditToolbarColorButton(
          icon = Icons.Rounded.FormatColorText,
          indicatorHex = activeStyle.textColorHex,
          contentDescription = "Màu chữ",
          onClick = { showTextColorMenu = true },
          modifier = Modifier.testTag("xlsx_edit_text_color_btn"),
        )
        DropdownMenu(
          expanded = showTextColorMenu,
          onDismissRequest = { showTextColorMenu = false },
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Màu chữ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              TEXT_COLOR_SWATCHES.take(5).forEach { (hex, _) ->
                ColorSwatchCircle(hex = hex, selected = activeStyle.textColorHex.equals(hex, true)) {
                  showTextColorMenu = false
                  onSetTextColor(hex)
                }
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              TEXT_COLOR_SWATCHES.drop(5).forEach { (hex, _) ->
                ColorSwatchCircle(hex = hex, selected = activeStyle.textColorHex.equals(hex, true)) {
                  showTextColorMenu = false
                  onSetTextColor(hex)
                }
              }
            }
          }
        }
      }

      // Fill Color palette
      Box {
        EditToolbarColorButton(
          icon = Icons.Rounded.FormatColorFill,
          indicatorHex = activeStyle.fillColorHex ?: "#FFFFFF",
          contentDescription = "Màu nền ô",
          onClick = { showFillColorMenu = true },
          modifier = Modifier.testTag("xlsx_edit_fill_color_btn"),
        )
        DropdownMenu(
          expanded = showFillColorMenu,
          onDismissRequest = { showFillColorMenu = false },
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Màu nền ô", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FILL_COLOR_SWATCHES.take(5).forEach { (hex, _) ->
                ColorSwatchCircle(hex = hex, selected = activeStyle.fillColorHex.equals(hex, true)) {
                  showFillColorMenu = false
                  onSetFillColor(hex)
                }
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FILL_COLOR_SWATCHES.drop(5).forEach { (hex, _) ->
                ColorSwatchCircle(hex = hex, selected = activeStyle.fillColorHex.equals(hex, true)) {
                  showFillColorMenu = false
                  onSetFillColor(hex)
                }
              }
            }
          }
        }
      }

      ToolbarDivider()

      // Horizontal alignment (Left / Center / Right)
      EditToolbarIconButton(
        icon = Icons.AutoMirrored.Rounded.FormatAlignLeft,
        contentDescription = "Căn trái",
        selected = activeStyle.horizontalAlign == "left",
        onClick = { onSetHorizontalAlign("left") },
        modifier = Modifier.testTag("xlsx_edit_align_left_btn"),
      )
      EditToolbarIconButton(
        icon = Icons.Rounded.FormatAlignCenter,
        contentDescription = "Căn giữa",
        selected = activeStyle.horizontalAlign == "center",
        onClick = { onSetHorizontalAlign("center") },
        modifier = Modifier.testTag("xlsx_edit_align_center_btn"),
      )
      EditToolbarIconButton(
        icon = Icons.AutoMirrored.Rounded.FormatAlignRight,
        contentDescription = "Căn phải",
        selected = activeStyle.horizontalAlign == "right",
        onClick = { onSetHorizontalAlign("right") },
        modifier = Modifier.testTag("xlsx_edit_align_right_btn"),
      )

      // Vertical alignment (Top / Middle / Bottom)
      EditToolbarIconButton(
        icon = Icons.Rounded.VerticalAlignTop,
        contentDescription = "Căn trên",
        selected = activeStyle.verticalAlign == "top",
        onClick = { onSetVerticalAlign("top") },
      )
      EditToolbarIconButton(
        icon = Icons.Rounded.VerticalAlignCenter,
        contentDescription = "Căn giữa dọc",
        selected = activeStyle.verticalAlign == "middle",
        onClick = { onSetVerticalAlign("middle") },
      )
      EditToolbarIconButton(
        icon = Icons.Rounded.VerticalAlignBottom,
        contentDescription = "Căn dưới",
        selected = activeStyle.verticalAlign == "bottom",
        onClick = { onSetVerticalAlign("bottom") },
      )

      // Wrap Text
      EditToolbarIconButton(
        icon = Icons.Rounded.WrapText,
        contentDescription = "Xuống dòng tự động (Wrap Text)",
        selected = activeStyle.wrapText,
        onClick = onToggleWrapText,
        modifier = Modifier.testTag("xlsx_edit_wrap_btn"),
      )

      ToolbarDivider()

      // Borders menu (All / Outer / None)
      Box {
        EditToolbarIconButton(
          icon = Icons.Rounded.BorderAll,
          contentDescription = "Kẻ khung viền ô",
          selected = showBorderMenu,
          onClick = { showBorderMenu = true },
          modifier = Modifier.testTag("xlsx_edit_borders_btn"),
        )
        DropdownMenu(
          expanded = showBorderMenu,
          onDismissRequest = { showBorderMenu = false },
        ) {
          DropdownMenuItem(
            text = { Text("Tất cả viền (All Borders)") },
            leadingIcon = { Icon(Icons.Rounded.BorderAll, contentDescription = null) },
            onClick = {
              showBorderMenu = false
              onApplyBorderPreset(XlsxBorderPreset.ALL)
            },
          )
          DropdownMenuItem(
            text = { Text("Viền ngoài (Outer Box)") },
            leadingIcon = { Icon(Icons.Rounded.BorderOuter, contentDescription = null) },
            onClick = {
              showBorderMenu = false
              onApplyBorderPreset(XlsxBorderPreset.OUTER)
            },
          )
          DropdownMenuItem(
            text = { Text("Xóa viền (No Border)") },
            leadingIcon = { Icon(Icons.Rounded.BorderClear, contentDescription = null) },
            onClick = {
              showBorderMenu = false
              onApplyBorderPreset(XlsxBorderPreset.NONE)
            },
          )
        }
      }

      // Merge / Unmerge Cells
      EditToolbarChip(
        label = if (isMergedInSelection) "Bỏ gộp" else "Gộp ô",
        icon = Icons.Rounded.MergeType,
        selected = isMergedInSelection,
        onClick = onToggleMerge,
        modifier = Modifier.testTag("xlsx_edit_merge_btn"),
      )

      // Number Format menu
      Box {
        val currentFmtLabel = XlsxNumberFormatPreset.entries.firstOrNull {
          it.numFmtId == activeStyle.numFmtId || (activeStyle.formatCode != null && it.formatCode == activeStyle.formatCode)
        }?.shortLabel ?: "Định dạng"
        EditToolbarChip(
          label = currentFmtLabel,
          selected = showNumFmtMenu,
          onClick = { showNumFmtMenu = true },
          modifier = Modifier.testTag("xlsx_edit_numfmt_btn"),
        )
        DropdownMenu(
          expanded = showNumFmtMenu,
          onDismissRequest = { showNumFmtMenu = false },
        ) {
          XlsxNumberFormatPreset.entries.forEach { preset ->
            DropdownMenuItem(
              text = { Text(preset.labelVi) },
              onClick = {
                showNumFmtMenu = false
                onApplyNumberFormat(preset)
              },
            )
          }
        }
      }

      ToolbarDivider()

      // Structure: Insert/Delete Row & Column, Resize, Freeze Panes, Clear Range
      Box {
        EditToolbarChip(
          label = "Hàng / Cột",
          icon = Icons.Rounded.TableChart,
          selected = showStructureMenu,
          onClick = { showStructureMenu = true },
          modifier = Modifier.testTag("xlsx_edit_structure_btn"),
        )
        DropdownMenu(
          expanded = showStructureMenu,
          onDismissRequest = { showStructureMenu = false },
        ) {
          DropdownMenuItem(
            text = { Text("Chèn dòng phía trên") },
            onClick = { showStructureMenu = false; onInsertRowAbove() },
          )
          DropdownMenuItem(
            text = { Text("Chèn dòng phía dưới") },
            onClick = { showStructureMenu = false; onInsertRowBelow() },
          )
          DropdownMenuItem(
            text = { Text("Xóa dòng hiện tại", color = MaterialTheme.colorScheme.error) },
            onClick = { showStructureMenu = false; onDeleteRow() },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Chèn cột bên trái") },
            onClick = { showStructureMenu = false; onInsertColLeft() },
          )
          DropdownMenuItem(
            text = { Text("Chèn cột bên phải") },
            onClick = { showStructureMenu = false; onInsertColRight() },
          )
          DropdownMenuItem(
            text = { Text("Xóa cột hiện tại", color = MaterialTheme.colorScheme.error) },
            onClick = { showStructureMenu = false; onDeleteCol() },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Đổi độ rộng cột / chiều cao hàng...") },
            leadingIcon = { Icon(Icons.Rounded.GridOn, contentDescription = null) },
            onClick = { showStructureMenu = false; onOpenResizeDialog() },
          )
          DropdownMenuItem(
            text = { Text("Cố định hàng & cột tại ô đang chọn") },
            leadingIcon = { Icon(Icons.Rounded.Pin, contentDescription = null) },
            onClick = { showStructureMenu = false; onFreezeAtSelection() },
          )
          if (hasFrozenPanes) {
            DropdownMenuItem(
              text = { Text("Bỏ cố định hàng/cột (Unfreeze)") },
              onClick = { showStructureMenu = false; onUnfreezePanes() },
            )
          }
        }
      }

      // Clear contents of selected cell/range
      EditToolbarIconButton(
        icon = Icons.Rounded.DeleteOutline,
        contentDescription = "Xóa nội dung vùng chọn",
        selected = false,
        onClick = onClearRange,
        modifier = Modifier.testTag("xlsx_edit_clear_btn"),
      )
    }
  }
}

@Composable
private fun ToolbarDivider() {
  VerticalDivider(
    modifier = Modifier
      .height(22.dp)
      .padding(horizontal = 2.dp),
    color = MaterialTheme.colorScheme.outlineVariant,
  )
}

@Composable
private fun EditToolbarIconButton(
  icon: ImageVector,
  contentDescription: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = if (selected) ToolbarExcelGreen.copy(alpha = 0.16f) else Color.Transparent,
    border = if (selected) BorderStroke(1.dp, ToolbarExcelGreen) else null,
    modifier = modifier
      .size(34.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = if (selected) ToolbarExcelGreen else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun EditToolbarChip(
  label: String,
  icon: ImageVector? = null,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = if (selected) ToolbarExcelGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
    border = BorderStroke(
      1.dp,
      if (selected) ToolbarExcelGreen else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier
      .height(34.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.padding(horizontal = 8.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (selected) ToolbarExcelGreen else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(15.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) ToolbarExcelGreen else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun EditToolbarColorButton(
  icon: ImageVector,
  indicatorHex: String,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val swatchColor = remember(indicatorHex) {
    runCatching { Color(AndroidColor.parseColor(indicatorHex)) }.getOrDefault(Color.Black)
  }
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = Color.Transparent,
    modifier = modifier
      .size(34.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(17.dp),
      )
      Box(
        modifier = Modifier
          .width(18.dp)
          .height(3.5.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(swatchColor)
          .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)),
      )
    }
  }
}

@Composable
private fun ColorSwatchCircle(
  hex: String?,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val color = if (hex == null) Color.White else runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(Color.White)
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(28.dp)
      .clip(CircleShape)
      .background(color)
      .border(
        width = if (selected) 2.5.dp else 1.dp,
        color = if (selected) ToolbarExcelGreen else Color(0xFF94A3B8),
        shape = CircleShape,
      )
      .clickable(onClick = onClick),
  ) {
    if (hex == null) {
      Text("×", fontSize = 14.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
    }
  }
}

private data class FormulaFunctionSpec(
  val name: String,
  val template: String,
  val description: String,
)

private val EXCEL_FORMULA_SPECS = listOf(
  FormulaFunctionSpec("SUM", "=SUM(A1:A10)", "Tính tổng các ô số trong vùng"),
  FormulaFunctionSpec("AVERAGE", "=AVERAGE(A1:A10)", "Tính trung bình cộng"),
  FormulaFunctionSpec("COUNT", "=COUNT(A1:A10)", "Đếm số ô chứa giá trị số"),
  FormulaFunctionSpec("COUNTA", "=COUNTA(A1:A10)", "Đếm số ô không trống"),
  FormulaFunctionSpec("MIN", "=MIN(A1:A10)", "Tìm giá trị nhỏ nhất"),
  FormulaFunctionSpec("MAX", "=MAX(A1:A10)", "Tìm giá trị lớn nhất"),
  FormulaFunctionSpec("IF", "=IF(A1>=5,\"Đạt\",\"Chưa đạt\")", "Kiểm tra điều kiện đúng/sai"),
  FormulaFunctionSpec("ROUND", "=ROUND(A1, 2)", "Làm tròn số đến n chữ số thập phân"),
  FormulaFunctionSpec("ABS", "=ABS(A1)", "Lấy giá trị tuyệt đối"),
  FormulaFunctionSpec("CONCAT", "=CONCAT(A1,\" \",B1)", "Ghép chuỗi văn bản từ nhiều ô"),
)

@Composable
fun XlsxFormulaFunctionPickerDialog(
  selectionRange: XlsxRange,
  onDismiss: () -> Unit,
  onInsertFormula: (String) -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chèn hàm Excel (fx)") },
    text = {
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(EXCEL_FORMULA_SPECS, key = { it.name }) { spec ->
          val resolvedFormula = if (!selectionRange.isSingleCell && spec.name in setOf("SUM", "AVERAGE", "COUNT", "COUNTA", "MIN", "MAX")) {
            "=${spec.name}(${selectionRange.toRefLabel()})"
          } else {
            spec.template
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onInsertFormula(resolvedFormula) },
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = spec.name,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = ToolbarExcelGreen,
                )
                Text(
                  text = resolvedFormula,
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = FontFamily.Monospace,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = spec.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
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
fun XlsxResizeDimensionsDialog(
  colLabel: String,
  rowNumber: Int,
  initialColWidthPx: Int,
  initialRowHeightPx: Int,
  onDismiss: () -> Unit,
  onApply: (colWidthPx: Int, rowHeightPx: Int) -> Unit,
) {
  var colW by remember { mutableFloatStateOf(initialColWidthPx.toFloat().coerceIn(40f, 400f)) }
  var rowH by remember { mutableFloatStateOf(initialRowHeightPx.toFloat().coerceIn(20f, 200f)) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Kích thước cột $colLabel & dòng $rowNumber") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
          Text(
            text = "Độ rộng cột $colLabel: ${colW.roundToInt()} px",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Slider(
            value = colW,
            onValueChange = { colW = it },
            valueRange = 40f..400f,
            colors = SliderDefaults.colors(thumbColor = ToolbarExcelGreen, activeTrackColor = ToolbarExcelGreen),
          )
        }
        Column {
          Text(
            text = "Chiều cao dòng $rowNumber: ${rowH.roundToInt()} px",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Slider(
            value = rowH,
            onValueChange = { rowH = it },
            valueRange = 20f..200f,
            colors = SliderDefaults.colors(thumbColor = ToolbarExcelGreen, activeTrackColor = ToolbarExcelGreen),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onApply(colW.roundToInt(), rowH.roundToInt()) },
        colors = ButtonDefaults.buttonColors(containerColor = ToolbarExcelGreen),
      ) {
        Text("Áp dụng")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}

@Composable
fun XlsxRenameSheetDialog(
  currentName: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var draft by remember(currentName) { mutableStateOf(currentName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Đổi tên trang tính (Sheet)") },
    text = {
      OutlinedTextField(
        value = draft,
        onValueChange = { draft = it.take(31) },
        singleLine = true,
        label = { Text("Tên trang tính mới") },
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      Button(
        onClick = {
          val clean = draft.trim()
          if (clean.isNotEmpty()) onConfirm(clean)
        },
        enabled = draft.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = ToolbarExcelGreen),
      ) {
        Text("Lưu tên")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}

/**
 * Source-aware Save dialog:
 * - Local files: Save As new `.xlsx` (SAF) OR Overwrite original file (with extra confirmation).
 * - Google Drive / Sheets files: NEVER overwrite Drive; only Save local `.xlsx` copy OR Save work session on device.
 */
@Composable
fun XlsxSaveOptionsDialog(
  fileName: String,
  isDriveSource: Boolean,
  canOverwriteLocal: Boolean,
  onDismiss: () -> Unit,
  onSaveAsNewXlsx: () -> Unit,
  onOverwriteOriginalLocal: () -> Unit,
  onSaveWorkSessionOnly: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.Save, contentDescription = null, tint = ToolbarExcelGreen) },
    title = { Text("Lưu bảng tính Excel") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = if (isDriveSource) {
            "Tệp \"$fileName\" được mở từ Google Drive / Google Sheets. Edu Office bảo vệ tệp gốc trên Drive (không ghi đè) — bạn có thể lưu bản sao .xlsx về máy hoặc lưu phiên làm việc để chỉnh tiếp sau."
          } else {
            "Chọn cách lưu thay đổi cho tệp \"$fileName\" theo chuẩn Microsoft Excel (.xlsx) mở được trên máy tính:"
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
          onClick = onSaveAsNewXlsx,
          colors = ButtonDefaults.buttonColors(containerColor = ToolbarExcelGreen),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("xlsx_save_as_new_btn"),
        ) {
          Icon(Icons.Rounded.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (isDriveSource) "Lưu bản sao .xlsx về thiết bị" else "Lưu bản sao mới (Save As .xlsx)")
        }

        if (!isDriveSource && canOverwriteLocal) {
          OutlinedButton(
            onClick = onOverwriteOriginalLocal,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("xlsx_overwrite_original_btn"),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Lưu đè lên tệp gốc (.xlsx)")
          }
        }

        OutlinedButton(
          onClick = onSaveWorkSessionOnly,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("xlsx_save_session_only_btn"),
        ) {
          Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Lưu phiên làm việc để sửa sau")
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

@Composable
fun XlsxOverwriteConfirmDialog(
  fileName: String,
  onDismiss: () -> Unit,
  onConfirmOverwrite: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Xác nhận lưu đè tệp gốc") },
    text = {
      Text(
        "Bạn có chắc chắn muốn ghi đè trực tiếp các thay đổi lên tệp \"$fileName\" không? " +
          "Hệ thống sẽ giữ nguyên toàn bộ sheet chưa sửa, ảnh và định dạng gốc, nhưng nội dung cũ ở các ô đã sửa sẽ được thay thế."
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirmOverwrite,
        colors = ButtonDefaults.buttonColors(containerColor = ToolbarExcelGreen),
        modifier = Modifier.testTag("xlsx_confirm_overwrite_btn"),
      ) {
        Text("Xác nhận lưu đè")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}

/**
 * 3-option Exit / Back confirmation dialog when unsaved edits exist.
 */
@Composable
fun XlsxUnsavedExitDialog(
  fileName: String,
  onDismiss: () -> Unit,
  onSaveToXlsx: () -> Unit,
  onSaveSessionAndExit: () -> Unit,
  onDiscardAndExit: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Bạn có thay đổi chưa lưu") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Bạn muốn xử lý các chỉnh sửa trên \"$fileName\" như thế nào trước khi thoát?",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = onSaveToXlsx,
          colors = ButtonDefaults.buttonColors(containerColor = ToolbarExcelGreen),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("xlsx_exit_save_xlsx_btn"),
        ) {
          Text("Lưu ra file .xlsx")
        }
        OutlinedButton(
          onClick = onSaveSessionAndExit,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("xlsx_exit_save_session_btn"),
        ) {
          Text("Lưu phiên làm việc để sửa sau")
        }
        TextButton(
          onClick = onDiscardAndExit,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("xlsx_exit_discard_btn"),
        ) {
          Text("Hủy bỏ thay đổi", color = MaterialTheme.colorScheme.error)
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Ở lại chỉnh sửa") }
    },
  )
}

/**
 * Restore Work Session prompt displayed when re-opening a file with an unsaved draft session.
 */
@Composable
fun XlsxRestoreSessionDialog(
  fileName: String,
  lastEditedMillis: Long,
  onResumeSession: () -> Unit,
  onOpenOriginalDiscardDraft: () -> Unit,
) {
  val formattedTime = remember(lastEditedMillis) {
    XlsxWorkSessionManager.formatSessionTime(lastEditedMillis)
  }
  AlertDialog(
    onDismissRequest = onResumeSession,
    icon = { Icon(Icons.Rounded.History, contentDescription = null, tint = ToolbarExcelGreen) },
    title = { Text("Khôi phục phiên làm việc") },
    text = {
      Text(
        "Phát hiện phiên làm việc đang chỉnh sửa dở lúc $formattedTime cho tệp \"$fileName\". " +
          "Bạn muốn tiếp tục làm việc từ bản nháp này hay mở lại bản gốc?"
      )
    },
    confirmButton = {
      Button(
        onClick = onResumeSession,
        colors = ButtonDefaults.buttonColors(containerColor = ToolbarExcelGreen),
        modifier = Modifier.testTag("xlsx_restore_resume_btn"),
      ) {
        Text("Tiếp tục phiên làm việc")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onOpenOriginalDiscardDraft,
        modifier = Modifier.testTag("xlsx_restore_discard_btn"),
      ) {
        Text("Mở bản gốc (bỏ nháp)")
      }
    },
  )
}
