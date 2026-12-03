package com.example.ui.editors

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BorderAll
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WrapText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.XlsxBorderPreset
import com.example.data.util.XlsxCellStyle
import com.example.data.util.XlsxClearMode
import com.example.data.util.XlsxNumberFormatPreset
import com.example.data.util.XlsxRange

private val RibbonExcelGreen = Color(0xFF185C37)

enum class XlsxRibbonTab(val labelVi: String, val tag: String) {
  HOME("Trang đầu", "home"),
  INSERT("Chèn", "insert"),
  FORMULAS("Công thức", "formulas"),
  DATA("Dữ liệu", "data"),
  VIEW_FILE("Hiển thị & Tệp", "view_file"),
}

private val RibbonFontFamilies = listOf(
  "Calibri",
  "Arial",
  "Times New Roman",
  "Roboto",
  "Verdana",
  "Courier New",
)

private val RibbonFontSizes = listOf(8f, 9f, 10f, 11f, 12f, 14f, 16f, 18f, 20f, 24f, 28f, 36f, 48f, 72f)

private val RibbonTextColors = listOf(
  null to "Mặc định",
  "#0F172A" to "Đen đậm",
  "#DC2626" to "Đỏ",
  "#185C37" to "Xanh lá",
  "#1D4ED8" to "Xanh dương",
  "#7C3AED" to "Tím",
  "#D97706" to "Cam",
  "#64748B" to "Xám",
)

private val RibbonFillColors = listOf(
  null to "Không nền",
  "#FEF9C3" to "Vàng nhạt",
  "#DCFCE7" to "Xanh lá nhạt",
  "#DBEAFE" to "Xanh dương nhạt",
  "#FEE2E2" to "Đỏ nhạt",
  "#F3E8FF" to "Tím nhạt",
  "#FFEDD5" to "Cam nhạt",
  "#E2E8F0" to "Xám tiêu đề",
  "#185C37" to "Xanh Excel",
)

private val RibbonBorderColors = listOf(
  "#334155" to Color(0xFF334155),
  "#000000" to Color(0xFF000000),
  "#185C37" to Color(0xFF185C37),
  "#1D4ED8" to Color(0xFF1D4ED8),
  "#DC2626" to Color(0xFFDC2626),
  "#D97706" to Color(0xFFD97706),
)

/**
 * Full 5-Tab PC Microsoft Excel Ribbon Toolbar (100% offline Compose M3):
 * - Collapsible / expandable ribbon header with 5 tabs: Trang đầu, Chèn, Công thức, Dữ liệu, Hiển thị & Tệp.
 */
@Composable
fun XlsxRibbonToolbar(
  activeStyle: XlsxCellStyle,
  selectionRange: XlsxRange,
  rangeSelectMode: Boolean,
  isMergedInSelection: Boolean,
  hasClipboard: Boolean,
  isFormatPainterActive: Boolean,
  hasFrozenPanes: Boolean,
  hasAutoFilter: Boolean,
  hasActiveColumnFilters: Boolean,
  showGridlines: Boolean,
  showHeadings: Boolean,
  showFormulas: Boolean,
  canUndo: Boolean,
  canRedo: Boolean,
  zoomPercent: Int,
  // Home tab callbacks
  onCut: () -> Unit,
  onCopy: () -> Unit,
  onPaste: () -> Unit,
  onPasteValues: () -> Unit,
  onToggleFormatPainter: () -> Unit,
  onToggleRangeSelectMode: () -> Unit,
  onSetFontFamily: (String) -> Unit,
  onSetFontSize: (Float) -> Unit,
  onToggleBold: () -> Unit,
  onToggleItalic: () -> Unit,
  onToggleUnderline: () -> Unit,
  onToggleStrikethrough: () -> Unit,
  onSetTextColor: (String?) -> Unit,
  onSetFillColor: (String?) -> Unit,
  onApplyBorderPreset: (XlsxBorderPreset, String) -> Unit,
  onSetHorizontalAlign: (String) -> Unit,
  onSetVerticalAlign: (String) -> Unit,
  onToggleWrapText: () -> Unit,
  onToggleMerge: () -> Unit,
  onAdjustIndent: (Int) -> Unit,
  onApplyNumberFormat: (XlsxNumberFormatPreset) -> Unit,
  onAdjustDecimals: (Int) -> Unit,
  onClearRange: (XlsxClearMode) -> Unit,
  // Insert tab callbacks
  onInsertRowAbove: () -> Unit,
  onInsertRowBelow: () -> Unit,
  onDeleteRow: () -> Unit,
  onInsertColLeft: () -> Unit,
  onInsertColRight: () -> Unit,
  onDeleteCol: () -> Unit,
  onHideRows: () -> Unit,
  onUnhideAllRows: () -> Unit,
  onHideCols: () -> Unit,
  onUnhideAllCols: () -> Unit,
  onOpenResizeDialog: () -> Unit,
  onAddSheet: () -> Unit,
  onOpenSheetMenu: () -> Unit,
  // Formulas tab callbacks
  onAutoSum: (String) -> Unit,
  onOpenFunctionPicker: () -> Unit,
  onFillDown: () -> Unit,
  onFillRight: () -> Unit,
  onToggleShowFormulas: () -> Unit,
  // Data tab callbacks
  onSortAscending: () -> Unit,
  onSortDescending: () -> Unit,
  onToggleAutoFilter: () -> Unit,
  onClearAllFilters: () -> Unit,
  onRemoveDuplicates: () -> Unit,
  onOpenFindReplace: () -> Unit,
  // View & File tab callbacks
  onFreezeTopRow: () -> Unit,
  onFreezeFirstCol: () -> Unit,
  onFreezeAtSelection: () -> Unit,
  onUnfreezePanes: () -> Unit,
  onToggleGridlines: () -> Unit,
  onToggleHeadings: () -> Unit,
  onAutoFitAllCols: () -> Unit,
  onAutoFitAllRows: () -> Unit,
  onZoomOut: () -> Unit,
  onZoomReset: () -> Unit,
  onZoomIn: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onSaveDirect: () -> Unit,
  onSaveAs: () -> Unit,
  onOpenExportPdf: () -> Unit,
  hasActiveCellNote: Boolean = false,
  onOpenConditionalFormatting: () -> Unit = {},
  onOpenCellNote: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableStateOf(XlsxRibbonTab.HOME) }
  var isExpanded by remember { mutableStateOf(true) }

  // Dropdown menus
  var showFontMenu by remember { mutableStateOf(false) }
  var showFontSizeMenu by remember { mutableStateOf(false) }
  var showTextColorMenu by remember { mutableStateOf(false) }
  var showFillColorMenu by remember { mutableStateOf(false) }
  var showBorderMenu by remember { mutableStateOf(false) }
  var selectedBorderColor by remember { mutableStateOf("#334155") }
  var showNumberFmtMenu by remember { mutableStateOf(false) }
  var showClearMenu by remember { mutableStateOf(false) }
  var showAutoSumMenu by remember { mutableStateOf(false) }
  var showFreezeMenu by remember { mutableStateOf(false) }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = modifier.fillMaxWidth().testTag("xlsx_pc_ribbon"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // 1. 5-Tab Ribbon Header + Collapse Chevron
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surface)
          .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          XlsxRibbonTab.entries.forEach { tab ->
            val active = selectedTab == tab && isExpanded
            Surface(
              shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
              color = if (active) RibbonExcelGreen.copy(alpha = 0.13f) else Color.Transparent,
              modifier = Modifier
                .clickable {
                  if (selectedTab == tab && isExpanded) {
                    isExpanded = false
                  } else {
                    selectedTab = tab
                    isExpanded = true
                  }
                }
                .testTag("xlsx_ribbon_tab_${tab.tag}"),
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  text = tab.labelVi,
                  fontSize = 12.sp,
                  fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                  color = if (active) RibbonExcelGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                )
                Box(
                  modifier = Modifier
                    .width(if (active) 36.dp else 0.dp)
                    .height(2.5.dp)
                    .background(RibbonExcelGreen, RoundedCornerShape(2.dp)),
                )
              }
            }
          }
        }

        // Collapse / Expand ribbon button
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color.Transparent,
          modifier = Modifier
            .size(34.dp)
            .clickable { isExpanded = !isExpanded }
            .testTag("xlsx_ribbon_collapse_btn"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
              contentDescription = if (isExpanded) "Thu gọn thanh công cụ" else "Mở rộng thanh công cụ",
              tint = RibbonExcelGreen,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

      // 2. Active Ribbon Tool Strip
      AnimatedVisibility(visible = isExpanded) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          when (selectedTab) {
            XlsxRibbonTab.HOME -> {
              // Range select toggle
              RibbonChip(
                icon = Icons.Rounded.SelectAll,
                label = if (rangeSelectMode) "Đang chọn" else "Chọn vùng",
                selected = rangeSelectMode,
                onClick = onToggleRangeSelectMode,
                testTag = "xlsx_ribbon_range_select",
              )
              RibbonSep()

              // Clipboard group
              RibbonIconBtn(
                icon = Icons.Rounded.ContentCut,
                contentDescription = "Cắt",
                onClick = onCut,
                testTag = "xlsx_ribbon_cut",
              )
              RibbonIconBtn(
                icon = Icons.Rounded.ContentCopy,
                contentDescription = "Sao chép",
                onClick = onCopy,
                testTag = "xlsx_ribbon_copy",
              )
              RibbonChip(
                icon = Icons.Rounded.ContentPaste,
                label = "Dán",
                enabled = hasClipboard,
                onClick = onPaste,
                testTag = "xlsx_ribbon_paste",
              )
              RibbonChip(
                label = "Dán GT",
                enabled = hasClipboard,
                onClick = onPasteValues,
                testTag = "xlsx_ribbon_paste_values",
              )
              RibbonChip(
                icon = Icons.Rounded.FormatPaint,
                label = "Chổi ĐD",
                selected = isFormatPainterActive,
                onClick = onToggleFormatPainter,
                testTag = "xlsx_ribbon_format_painter",
              )
              RibbonSep()

              // Font family dropdown
              Box {
                RibbonChip(
                  label = (activeStyle.fontFamily ?: "Calibri").take(10),
                  trailingChevron = true,
                  onClick = { showFontMenu = true },
                  testTag = "xlsx_ribbon_font_family",
                )
                DropdownMenu(expanded = showFontMenu, onDismissRequest = { showFontMenu = false }) {
                  RibbonFontFamilies.forEach { family ->
                    DropdownMenuItem(
                      text = {
                        val curFamily = activeStyle.fontFamily ?: "Calibri"
                        Text(
                          family,
                          fontWeight = if (curFamily.equals(family, true)) FontWeight.Bold else FontWeight.Normal,
                          color = if (curFamily.equals(family, true)) RibbonExcelGreen else MaterialTheme.colorScheme.onSurface,
                        )
                      },
                      onClick = {
                        showFontMenu = false
                        onSetFontFamily(family)
                      },
                    )
                  }
                }
              }

              // Font size dropdown
              Box {
                RibbonChip(
                  label = "${activeStyle.fontSizePt.toInt()}pt",
                  trailingChevron = true,
                  onClick = { showFontSizeMenu = true },
                  testTag = "xlsx_ribbon_font_size",
                )
                DropdownMenu(expanded = showFontSizeMenu, onDismissRequest = { showFontSizeMenu = false }) {
                  RibbonFontSizes.forEach { sz ->
                    DropdownMenuItem(
                      text = {
                        Text(
                          "${sz.toInt()} pt",
                          fontWeight = if (activeStyle.fontSizePt.toInt() == sz.toInt()) FontWeight.Bold else FontWeight.Normal,
                        )
                      },
                      onClick = {
                        showFontSizeMenu = false
                        onSetFontSize(sz)
                      },
                    )
                  }
                }
              }

              // B / I / U / S
              RibbonIconBtn(
                icon = Icons.Rounded.FormatBold,
                contentDescription = "In đậm",
                selected = activeStyle.isBold,
                onClick = onToggleBold,
                testTag = "xlsx_ribbon_bold",
              )
              RibbonIconBtn(
                icon = Icons.Rounded.FormatItalic,
                contentDescription = "In nghiêng",
                selected = activeStyle.isItalic,
                onClick = onToggleItalic,
                testTag = "xlsx_ribbon_italic",
              )
              RibbonIconBtn(
                icon = Icons.Rounded.FormatUnderlined,
                contentDescription = "Gạch chân",
                selected = activeStyle.isUnderline,
                onClick = onToggleUnderline,
                testTag = "xlsx_ribbon_underline",
              )
              RibbonIconBtn(
                icon = Icons.Rounded.FormatStrikethrough,
                contentDescription = "Gạch ngang",
                selected = activeStyle.isStrike,
                onClick = onToggleStrikethrough,
                testTag = "xlsx_ribbon_strikethrough",
              )

              // Text color
              Box {
                RibbonIconBtn(
                  icon = Icons.Rounded.FormatColorText,
                  contentDescription = "Màu chữ",
                  badgeHex = activeStyle.textColorHex,
                  onClick = { showTextColorMenu = true },
                  testTag = "xlsx_ribbon_text_color",
                )
                DropdownMenu(expanded = showTextColorMenu, onDismissRequest = { showTextColorMenu = false }) {
                  RibbonTextColors.forEach { (hex, label) ->
                    DropdownMenuItem(
                      text = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          ColorDot(hex ?: "#0F172A")
                          Text(label)
                        }
                      },
                      onClick = {
                        showTextColorMenu = false
                        onSetTextColor(hex)
                      },
                    )
                  }
                }
              }

              // Fill color
              Box {
                RibbonIconBtn(
                  icon = Icons.Rounded.FormatColorFill,
                  contentDescription = "Màu nền ô",
                  badgeHex = activeStyle.fillColorHex,
                  onClick = { showFillColorMenu = true },
                  testTag = "xlsx_ribbon_fill_color",
                )
                DropdownMenu(expanded = showFillColorMenu, onDismissRequest = { showFillColorMenu = false }) {
                  RibbonFillColors.forEach { (hex, label) ->
                    DropdownMenuItem(
                      text = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          ColorDot(hex ?: "#FFFFFF")
                          Text(label)
                        }
                      },
                      onClick = {
                        showFillColorMenu = false
                        onSetFillColor(hex)
                      },
                    )
                  }
                }
              }

              // Borders (7 presets + border color selector)
              Box {
                RibbonChip(
                  icon = Icons.Rounded.BorderAll,
                  label = "Viền",
                  trailingChevron = true,
                  onClick = { showBorderMenu = true },
                  testTag = "xlsx_ribbon_borders",
                )
                DropdownMenu(expanded = showBorderMenu, onDismissRequest = { showBorderMenu = false }) {
                  // Border color row
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text("Màu viền:", style = MaterialTheme.typography.labelSmall)
                    RibbonBorderColors.forEach { (hex, color) ->
                      Box(
                        modifier = Modifier
                          .size(20.dp)
                          .clip(CircleShape)
                          .background(color)
                          .border(
                            width = if (selectedBorderColor == hex) 2.dp else 1.dp,
                            color = if (selectedBorderColor == hex) RibbonExcelGreen else Color.Gray,
                            shape = CircleShape,
                          )
                          .clickable { selectedBorderColor = hex },
                      )
                    }
                  }
                  HorizontalDivider()
                  XlsxBorderPreset.entries.forEach { preset ->
                    DropdownMenuItem(
                      text = { Text(preset.labelVi) },
                      onClick = {
                        showBorderMenu = false
                        onApplyBorderPreset(preset, selectedBorderColor)
                      },
                    )
                  }
                }
              }
              RibbonSep()

              // Horizontal Alignment
              RibbonIconBtn(
                icon = Icons.AutoMirrored.Rounded.FormatAlignLeft,
                contentDescription = "Căn trái",
                selected = activeStyle.horizontalAlign == "left",
                onClick = { onSetHorizontalAlign("left") },
                testTag = "xlsx_ribbon_align_left",
              )
              RibbonIconBtn(
                icon = Icons.Rounded.FormatAlignCenter,
                contentDescription = "Căn giữa",
                selected = activeStyle.horizontalAlign == "center",
                onClick = { onSetHorizontalAlign("center") },
                testTag = "xlsx_ribbon_align_center",
              )
              RibbonIconBtn(
                icon = Icons.AutoMirrored.Rounded.FormatAlignRight,
                contentDescription = "Căn phải",
                selected = activeStyle.horizontalAlign == "right",
                onClick = { onSetHorizontalAlign("right") },
                testTag = "xlsx_ribbon_align_right",
              )

              // Vertical Alignment
              RibbonIconBtn(
                icon = Icons.Rounded.VerticalAlignTop,
                contentDescription = "Căn trên",
                selected = activeStyle.verticalAlign == "top",
                onClick = { onSetVerticalAlign("top") },
                testTag = "xlsx_ribbon_valign_top",
              )
              RibbonIconBtn(
                icon = Icons.Rounded.VerticalAlignCenter,
                contentDescription = "Căn giữa dọc",
                selected = activeStyle.verticalAlign == "center",
                onClick = { onSetVerticalAlign("center") },
                testTag = "xlsx_ribbon_valign_center",
              )
              RibbonIconBtn(
                icon = Icons.Rounded.VerticalAlignBottom,
                contentDescription = "Căn dưới",
                selected = activeStyle.verticalAlign == "bottom",
                onClick = { onSetVerticalAlign("bottom") },
                testTag = "xlsx_ribbon_valign_bottom",
              )

              // Wrap Text, Merge & Center, Indent +/-
              RibbonChip(
                icon = Icons.Rounded.WrapText,
                label = "Xuống dòng",
                selected = activeStyle.wrapText,
                onClick = onToggleWrapText,
                testTag = "xlsx_ribbon_wrap",
              )
              RibbonChip(
                icon = Icons.Rounded.MergeType,
                label = if (isMergedInSelection) "Bỏ gộp" else "Gộp ô",
                selected = isMergedInSelection,
                onClick = onToggleMerge,
                testTag = "xlsx_ribbon_merge",
              )
              RibbonIconBtn(
                icon = Icons.AutoMirrored.Rounded.FormatIndentDecrease,
                contentDescription = "Giảm thụt lề",
                onClick = { onAdjustIndent(-1) },
                testTag = "xlsx_ribbon_indent_dec",
              )
              RibbonIconBtn(
                icon = Icons.AutoMirrored.Rounded.FormatIndentIncrease,
                contentDescription = "Tăng thụt lề",
                onClick = { onAdjustIndent(1) },
                testTag = "xlsx_ribbon_indent_inc",
              )
              RibbonSep()

              // Number Format dropdown + Decimals +/-
              Box {
                val curNumLabel = XlsxNumberFormatPreset.entries.firstOrNull {
                  it.numFmtId == activeStyle.numFmtId ||
                    (!activeStyle.formatCode.isNullOrBlank() && activeStyle.formatCode == it.formatCode)
                }?.shortLabel ?: "Định dạng số"
                RibbonChip(
                  label = curNumLabel,
                  trailingChevron = true,
                  onClick = { showNumberFmtMenu = true },
                  testTag = "xlsx_ribbon_numfmt",
                )
                DropdownMenu(expanded = showNumberFmtMenu, onDismissRequest = { showNumberFmtMenu = false }) {
                  XlsxNumberFormatPreset.entries.forEach { preset ->
                    DropdownMenuItem(
                      text = { Text(preset.labelVi) },
                      onClick = {
                        showNumberFmtMenu = false
                        onApplyNumberFormat(preset)
                      },
                    )
                  }
                }
              }
              RibbonChip(
                label = "+.0",
                onClick = { onAdjustDecimals(1) },
                testTag = "xlsx_ribbon_dec_inc",
              )
              RibbonChip(
                label = "-.0",
                onClick = { onAdjustDecimals(-1) },
                testTag = "xlsx_ribbon_dec_dec",
              )
              RibbonSep()

              // Clear dropdown
              Box {
                RibbonChip(
                  icon = Icons.Rounded.CleaningServices,
                  label = "Xóa",
                  trailingChevron = true,
                  onClick = { showClearMenu = true },
                  testTag = "xlsx_ribbon_clear",
                )
                DropdownMenu(expanded = showClearMenu, onDismissRequest = { showClearMenu = false }) {
                  XlsxClearMode.entries.forEach { mode ->
                    DropdownMenuItem(
                      text = { Text(mode.labelVi) },
                      onClick = {
                        showClearMenu = false
                        onClearRange(mode)
                      },
                    )
                  }
                }
              }
              RibbonSep()
              RibbonChip(
                icon = Icons.Rounded.AutoFixHigh,
                label = "Định dạng ĐK",
                onClick = onOpenConditionalFormatting,
                testTag = "xlsx_ribbon_cond_format",
              )
              RibbonChip(
                label = if (hasActiveCellNote) "Sửa ghi chú" else "Ghi chú ô",
                selected = hasActiveCellNote,
                onClick = onOpenCellNote,
                testTag = "xlsx_ribbon_cell_note_home",
              )
            }

            XlsxRibbonTab.INSERT -> {
              // Row operations
              RibbonChip(icon = Icons.Rounded.Add, label = "Chèn dòng trên", onClick = onInsertRowAbove, testTag = "xlsx_ribbon_ins_row_above")
              RibbonChip(icon = Icons.Rounded.Add, label = "Chèn dòng dưới", onClick = onInsertRowBelow, testTag = "xlsx_ribbon_ins_row_below")
              RibbonChip(icon = Icons.Rounded.DeleteOutline, label = "Xóa dòng", onClick = onDeleteRow, testTag = "xlsx_ribbon_del_row")
              RibbonSep()
              // Column operations
              RibbonChip(icon = Icons.Rounded.Add, label = "Chèn cột trái", onClick = onInsertColLeft, testTag = "xlsx_ribbon_ins_col_left")
              RibbonChip(icon = Icons.Rounded.Add, label = "Chèn cột phải", onClick = onInsertColRight, testTag = "xlsx_ribbon_ins_col_right")
              RibbonChip(icon = Icons.Rounded.DeleteOutline, label = "Xóa cột", onClick = onDeleteCol, testTag = "xlsx_ribbon_del_col")
              RibbonSep()
              // Hide / Unhide & Resize
              RibbonChip(icon = Icons.Rounded.VisibilityOff, label = "Ẩn dòng", onClick = onHideRows, testTag = "xlsx_ribbon_hide_row")
              RibbonChip(icon = Icons.Rounded.Visibility, label = "Hiện dòng", onClick = onUnhideAllRows, testTag = "xlsx_ribbon_unhide_row")
              RibbonChip(icon = Icons.Rounded.VisibilityOff, label = "Ẩn cột", onClick = onHideCols, testTag = "xlsx_ribbon_hide_col")
              RibbonChip(icon = Icons.Rounded.Visibility, label = "Hiện cột", onClick = onUnhideAllCols, testTag = "xlsx_ribbon_unhide_col")
              RibbonChip(icon = Icons.Rounded.Straighten, label = "Cỡ R/C", onClick = onOpenResizeDialog, testTag = "xlsx_ribbon_resize")
              RibbonSep()
              // Formula, Notes & Sheets
              RibbonChip(
                label = if (hasActiveCellNote) "Sửa ghi chú ô" else "Ghi chú ô",
                selected = hasActiveCellNote,
                onClick = onOpenCellNote,
                testTag = "xlsx_ribbon_ins_note",
              )
              RibbonChip(icon = Icons.Rounded.Functions, label = "Chèn hàm (fx)", onClick = onOpenFunctionPicker, testTag = "xlsx_ribbon_ins_fx")
              RibbonChip(icon = Icons.Rounded.Add, label = "Thêm Sheet", onClick = onAddSheet, testTag = "xlsx_ribbon_add_sheet")
              RibbonChip(icon = Icons.Rounded.TableChart, label = "Quản lý Sheet", onClick = onOpenSheetMenu, testTag = "xlsx_ribbon_manage_sheet")
            }

            XlsxRibbonTab.FORMULAS -> {
              // AutoSum dropdown
              Box {
                RibbonChip(
                  icon = Icons.Rounded.Functions,
                  label = "AutoSum (Σ)",
                  selected = true,
                  trailingChevron = true,
                  onClick = { showAutoSumMenu = true },
                  testTag = "xlsx_ribbon_autosum",
                )
                DropdownMenu(expanded = showAutoSumMenu, onDismissRequest = { showAutoSumMenu = false }) {
                  listOf(
                    "SUM" to "SUM — Tính tổng nhanh",
                    "AVERAGE" to "AVERAGE — Trung bình cộng",
                    "COUNT" to "COUNT — Đếm ô số",
                    "MAX" to "MAX — Giá trị lớn nhất",
                    "MIN" to "MIN — Giá trị nhỏ nhất",
                  ).forEach { (fn, title) ->
                    DropdownMenuItem(
                      text = { Text(title) },
                      onClick = {
                        showAutoSumMenu = false
                        onAutoSum(fn)
                      },
                    )
                  }
                }
              }
              RibbonChip(
                icon = Icons.Rounded.Functions,
                label = "Thư viện hàm (fx)",
                onClick = onOpenFunctionPicker,
                testTag = "xlsx_ribbon_fx_library",
              )
              RibbonSep()
              RibbonChip(
                icon = Icons.Rounded.SelectAll,
                label = if (rangeSelectMode) "Đang chọn vùng" else "Chọn vùng (${selectionRange.toRefLabel()})",
                selected = rangeSelectMode,
                onClick = onToggleRangeSelectMode,
                testTag = "xlsx_ribbon_fx_range",
              )
              RibbonChip(
                icon = Icons.Rounded.FileCopy,
                label = "Điền xuống",
                onClick = onFillDown,
                testTag = "xlsx_ribbon_fill_down",
              )
              RibbonChip(
                icon = Icons.Rounded.FileCopy,
                label = "Điền sang phải",
                onClick = onFillRight,
                testTag = "xlsx_ribbon_fill_right",
              )
              RibbonSep()
              RibbonChip(
                icon = Icons.Rounded.Visibility,
                label = "Hiện công thức",
                selected = showFormulas,
                onClick = onToggleShowFormulas,
                testTag = "xlsx_ribbon_show_formulas",
              )
            }

            XlsxRibbonTab.DATA -> {
              RibbonChip(
                icon = Icons.Rounded.SortByAlpha,
                label = "Sắp xếp A→Z",
                onClick = onSortAscending,
                testTag = "xlsx_ribbon_sort_asc",
              )
              RibbonChip(
                icon = Icons.Rounded.SortByAlpha,
                label = "Sắp xếp Z→A",
                onClick = onSortDescending,
                testTag = "xlsx_ribbon_sort_desc",
              )
              RibbonSep()
              RibbonChip(
                icon = Icons.Rounded.FilterList,
                label = if (hasAutoFilter) "Tắt lọc" else "Lọc dữ liệu",
                selected = hasAutoFilter,
                onClick = onToggleAutoFilter,
                testTag = "xlsx_ribbon_autofilter",
              )
              if (hasActiveColumnFilters) {
                RibbonChip(
                  icon = Icons.Rounded.CleaningServices,
                  label = "Xóa bộ lọc",
                  onClick = onClearAllFilters,
                  testTag = "xlsx_ribbon_clear_filters",
                )
              }
              RibbonSep()
              RibbonChip(
                icon = Icons.Rounded.DeleteOutline,
                label = "Xóa trùng lặp",
                onClick = onRemoveDuplicates,
                testTag = "xlsx_ribbon_remove_dups",
              )
              RibbonChip(
                icon = Icons.Rounded.FindReplace,
                label = "Tìm & Thay thế",
                onClick = onOpenFindReplace,
                testTag = "xlsx_ribbon_find_replace",
              )
            }

            XlsxRibbonTab.VIEW_FILE -> {
              // Freeze Panes dropdown
              Box {
                RibbonChip(
                  icon = if (hasFrozenPanes) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                  label = if (hasFrozenPanes) "Đang cố định" else "Cố định ô",
                  selected = hasFrozenPanes,
                  trailingChevron = true,
                  onClick = { showFreezeMenu = true },
                  testTag = "xlsx_ribbon_freeze_menu",
                )
                DropdownMenu(expanded = showFreezeMenu, onDismissRequest = { showFreezeMenu = false }) {
                  DropdownMenuItem(
                    text = { Text("Cố định hàng đầu tiên (Hàng 1)") },
                    onClick = { showFreezeMenu = false; onFreezeTopRow() },
                  )
                  DropdownMenuItem(
                    text = { Text("Cố định cột đầu tiên (Cột A)") },
                    onClick = { showFreezeMenu = false; onFreezeFirstCol() },
                  )
                  DropdownMenuItem(
                    text = { Text("Cố định tại ô đang chọn (${selectionRange.toRefLabel()})") },
                    onClick = { showFreezeMenu = false; onFreezeAtSelection() },
                  )
                  DropdownMenuItem(
                    text = { Text("Bỏ cố định (Unfreeze)") },
                    onClick = { showFreezeMenu = false; onUnfreezePanes() },
                  )
                }
              }

              RibbonChip(
                icon = Icons.Rounded.GridOn,
                label = "Đường lưới",
                selected = showGridlines,
                onClick = onToggleGridlines,
                testTag = "xlsx_ribbon_gridlines",
              )
              RibbonChip(
                icon = Icons.Rounded.TableChart,
                label = "Tiêu đề A,1",
                selected = showHeadings,
                onClick = onToggleHeadings,
                testTag = "xlsx_ribbon_headings",
              )
              RibbonSep()

              RibbonChip(
                icon = Icons.Rounded.AutoFixHigh,
                label = "AutoFit cột",
                onClick = onAutoFitAllCols,
                testTag = "xlsx_ribbon_autofit_cols",
              )
              RibbonChip(
                icon = Icons.Rounded.AutoFixHigh,
                label = "AutoFit dòng",
                onClick = onAutoFitAllRows,
                testTag = "xlsx_ribbon_autofit_rows",
              )
              RibbonSep()

              // Zoom controls
              RibbonIconBtn(icon = Icons.Rounded.Remove, contentDescription = "Thu nhỏ", onClick = onZoomOut, testTag = "xlsx_ribbon_zoom_out")
              RibbonChip(label = "$zoomPercent%", onClick = onZoomReset, testTag = "xlsx_ribbon_zoom_reset")
              RibbonIconBtn(icon = Icons.Rounded.Add, contentDescription = "Phóng to", onClick = onZoomIn, testTag = "xlsx_ribbon_zoom_in")
              RibbonSep()

              // Undo / Redo
              RibbonIconBtn(icon = Icons.AutoMirrored.Rounded.Undo, contentDescription = "Hoàn tác", enabled = canUndo, onClick = onUndo, testTag = "xlsx_ribbon_undo")
              RibbonIconBtn(icon = Icons.AutoMirrored.Rounded.Redo, contentDescription = "Làm lại", enabled = canRedo, onClick = onRedo, testTag = "xlsx_ribbon_redo")
              RibbonSep()

              // File actions: Save, Save As, Export/Print PDF
              RibbonChip(
                icon = Icons.Rounded.Save,
                label = "Lưu",
                selected = true,
                onClick = onSaveDirect,
                testTag = "xlsx_ribbon_save",
              )
              RibbonChip(
                icon = Icons.Rounded.SaveAs,
                label = "Lưu thành...",
                onClick = onSaveAs,
                testTag = "xlsx_ribbon_save_as",
              )
              RibbonChip(
                icon = Icons.Rounded.PictureAsPdf,
                label = "Xuất / In PDF",
                onClick = onOpenExportPdf,
                testTag = "xlsx_ribbon_export_pdf",
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RibbonSep() {
  VerticalDivider(
    modifier = Modifier.height(22.dp).padding(horizontal = 2.dp),
    color = MaterialTheme.colorScheme.outlineVariant,
  )
}

@Composable
private fun RibbonIconBtn(
  icon: ImageVector,
  contentDescription: String,
  selected: Boolean = false,
  enabled: Boolean = true,
  badgeHex: String? = null,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    shape = RoundedCornerShape(7.dp),
    color = when {
      !enabled -> MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
      selected -> RibbonExcelGreen.copy(alpha = 0.16f)
      else -> MaterialTheme.colorScheme.surface
    },
    border = BorderStroke(
      width = 1.dp,
      color = if (selected && enabled) RibbonExcelGreen else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier
      .size(34.dp)
      .clickable(enabled = enabled, onClick = onClick)
      .testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = when {
          !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
          selected -> RibbonExcelGreen
          else -> MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.size(18.dp),
      )
      if (!badgeHex.isNullOrBlank()) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 3.dp)
            .width(16.dp)
            .height(3.dp)
            .background(parseRibbonColorSafe(badgeHex), RoundedCornerShape(1.dp)),
        )
      }
    }
  }
}

@Composable
private fun RibbonChip(
  label: String,
  icon: ImageVector? = null,
  selected: Boolean = false,
  enabled: Boolean = true,
  trailingChevron: Boolean = false,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    shape = RoundedCornerShape(7.dp),
    color = when {
      !enabled -> MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
      selected -> RibbonExcelGreen.copy(alpha = 0.16f)
      else -> MaterialTheme.colorScheme.surface
    },
    border = BorderStroke(
      width = 1.dp,
      color = if (selected && enabled) RibbonExcelGreen else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier
      .height(34.dp)
      .clickable(enabled = enabled, onClick = onClick)
      .testTag(testTag),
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
          tint = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            selected -> RibbonExcelGreen
            else -> MaterialTheme.colorScheme.onSurface
          },
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        text = label,
        fontSize = 11.5.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = when {
          !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
          selected -> RibbonExcelGreen
          else -> MaterialTheme.colorScheme.onSurface
        },
        maxLines = 1,
      )
      if (trailingChevron) {
        Icon(
          imageVector = Icons.Rounded.KeyboardArrowDown,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(14.dp),
        )
      }
    }
  }
}

@Composable
private fun ColorDot(hex: String) {
  Box(
    modifier = Modifier
      .size(16.dp)
      .clip(CircleShape)
      .background(parseRibbonColorSafe(hex))
      .border(1.dp, Color.Gray.copy(alpha = 0.5f), CircleShape),
  )
}

internal fun parseRibbonColorSafe(hex: String): Color = try {
  Color(android.graphics.Color.parseColor(hex))
} catch (_: Throwable) {
  Color.Gray
}
