package com.example.ui.editors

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.XlsxConditionalOperator
import com.example.data.util.XlsxFilterCondition
import com.example.data.util.XlsxFindMatch
import com.example.data.util.XlsxRange

private val DialogExcelGreen = Color(0xFF185C37)

private data class FormulaCatalogItem(
  val name: String,
  val template: String,
  val descVi: String,
)

private data class FormulaCategoryGroup(
  val labelVi: String,
  val items: List<FormulaCatalogItem>,
)

/**
 * Categorized 47+ Offline Excel Formula Picker Dialog (Toán & Thống kê, Logic & Tra cứu, Văn bản, Ngày giờ).
 */
@Composable
fun XlsxCategorizedFormulaDialog(
  selectionRange: XlsxRange,
  onDismiss: () -> Unit,
  onInsertFormula: (String, Boolean) -> Unit,
) {
  val ref = if (!selectionRange.isSingleCell) selectionRange.toRefLabel() else "A1:A10"
  val categories = remember(ref) {
    listOf(
      FormulaCategoryGroup(
        labelVi = "Toán & Thống kê",
        items = listOf(
          FormulaCatalogItem("SUM", "=SUM($ref)", "Tính tổng vùng số"),
          FormulaCatalogItem("AVERAGE", "=AVERAGE($ref)", "Tính trung bình cộng"),
          FormulaCatalogItem("COUNT", "=COUNT($ref)", "Đếm số ô chứa giá trị số"),
          FormulaCatalogItem("COUNTA", "=COUNTA($ref)", "Đếm số ô không trống"),
          FormulaCatalogItem("COUNTBLANK", "=COUNTBLANK($ref)", "Đếm số ô trống"),
          FormulaCatalogItem("MIN", "=MIN($ref)", "Giá trị nhỏ nhất"),
          FormulaCatalogItem("MAX", "=MAX($ref)", "Giá trị lớn nhất"),
          FormulaCatalogItem("PRODUCT", "=PRODUCT($ref)", "Nhân các giá trị số"),
          FormulaCatalogItem("SUMPRODUCT", "=SUMPRODUCT(A2:A10, B2:B10)", "Tổng tích tương ứng giữa các mảng/cột"),
          FormulaCatalogItem("SUMIF", "=SUMIF(A2:A10, \">0\", B2:B10)", "Tính tổng theo 1 điều kiện"),
          FormulaCatalogItem("SUMIFS", "=SUMIFS(C2:C10, A2:A10, \"Toán\", B2:B10, \">=8\")", "Tính tổng nhiều điều kiện"),
          FormulaCatalogItem("COUNTIF", "=COUNTIF($ref, \">=5\")", "Đếm theo 1 điều kiện"),
          FormulaCatalogItem("COUNTIFS", "=COUNTIFS(A2:A10, \"Toán\", B2:B10, \">=8\")", "Đếm theo nhiều điều kiện"),
          FormulaCatalogItem("AVERAGEIF", "=AVERAGEIF(A2:A10, \">=5\")", "Trung bình theo 1 điều kiện"),
          FormulaCatalogItem("AVERAGEIFS", "=AVERAGEIFS(C2:C10, A2:A10, \"Toán\", B2:B10, \">=5\")", "Trung bình theo nhiều điều kiện"),
          FormulaCatalogItem("MAXIFS", "=MAXIFS(C2:C10, A2:A10, \"Toán\")", "Giá trị lớn nhất theo nhiều điều kiện"),
          FormulaCatalogItem("MINIFS", "=MINIFS(C2:C10, A2:A10, \"Toán\")", "Giá trị nhỏ nhất theo nhiều điều kiện"),
          FormulaCatalogItem("ROUND", "=ROUND(A1, 2)", "Làm tròn số đến n chữ số thập phân"),
          FormulaCatalogItem("ROUNDUP", "=ROUNDUP(A1, 0)", "Làm tròn lên"),
          FormulaCatalogItem("ROUNDDOWN", "=ROUNDDOWN(A1, 0)", "Làm tròn xuống"),
          FormulaCatalogItem("INT", "=INT(A1)", "Lấy phần nguyên"),
          FormulaCatalogItem("ABS", "=ABS(A1)", "Giá trị tuyệt đối"),
          FormulaCatalogItem("MOD", "=MOD(A1, 2)", "Số dư phép chia"),
          FormulaCatalogItem("POWER", "=POWER(A1, 2)", "Lũy thừa"),
          FormulaCatalogItem("SQRT", "=SQRT(A1)", "Căn bậc hai"),
          FormulaCatalogItem("RANK", "=RANK(A1, $ref, 0)", "Xếp hạng trong danh sách"),
        ),
      ),
      FormulaCategoryGroup(
        labelVi = "Logic & Tra cứu",
        items = listOf(
          FormulaCatalogItem("IF", "=IF(A1>=5, \"Đạt\", \"Chưa đạt\")", "Điều kiện rẽ nhánh Nếu... Thì..."),
          FormulaCatalogItem("IFERROR", "=IFERROR(A1/B1, 0)", "Bắt lỗi và trả về giá trị thay thế"),
          FormulaCatalogItem("AND", "=AND(A1>=5, B1>=5)", "Đúng khi tất cả điều kiện đúng"),
          FormulaCatalogItem("OR", "=OR(A1>=8, B1>=8)", "Đúng khi ít nhất 1 điều kiện đúng"),
          FormulaCatalogItem("NOT", "=NOT(A1=0)", "Đảo ngược logic Đúng/Sai"),
          FormulaCatalogItem("XLOOKUP", "=XLOOKUP(A2, D2:D10, E2:E10, \"Không thấy\")", "Tra cứu linh hoạt hai chiều XLOOKUP"),
          FormulaCatalogItem("VLOOKUP", "=VLOOKUP(A2, D2:F10, 2, FALSE)", "Tra cứu theo cột dọc"),
          FormulaCatalogItem("HLOOKUP", "=HLOOKUP(A2, D1:H4, 2, FALSE)", "Tra cứu theo hàng ngang"),
          FormulaCatalogItem("INDEX", "=INDEX(A1:C10, 2, 3)", "Lấy giá trị theo vị trí dòng/cột"),
          FormulaCatalogItem("MATCH", "=MATCH(A2, B1:B10, 0)", "Tìm vị trí khớp trong vùng"),
          FormulaCatalogItem("CHOOSE", "=CHOOSE(1, \"Giỏi\", \"Khá\", \"TB\")", "Chọn giá trị theo chỉ số"),
        ),
      ),
      FormulaCategoryGroup(
        labelVi = "Văn bản",
        items = listOf(
          FormulaCatalogItem("CONCAT", "=CONCAT(A1, \" \", B1)", "Nối nhiều chuỗi văn bản"),
          FormulaCatalogItem("SUBSTITUTE", "=SUBSTITUTE(A1, \"cũ\", \"mới\")", "Thay thế chuỗi văn bản con"),
          FormulaCatalogItem("FIND", "=FIND(\"A\", A1, 1)", "Tìm vị trí chuỗi (phân biệt HOA/thường)"),
          FormulaCatalogItem("SEARCH", "=SEARCH(\"a\", A1, 1)", "Tìm vị trí chuỗi (không phân biệt HOA/thường)"),
          FormulaCatalogItem("LEFT", "=LEFT(A1, 3)", "Lấy n ký tự bên trái"),
          FormulaCatalogItem("RIGHT", "=RIGHT(A1, 3)", "Lấy n ký tự bên phải"),
          FormulaCatalogItem("MID", "=MID(A1, 2, 4)", "Cắt chuỗi ở vị trí giữa"),
          FormulaCatalogItem("LEN", "=LEN(A1)", "Đếm độ dài ký tự"),
          FormulaCatalogItem("TRIM", "=TRIM(A1)", "Xóa khoảng trắng thừa"),
          FormulaCatalogItem("UPPER", "=UPPER(A1)", "Đổi thành CHỮ IN HOA"),
          FormulaCatalogItem("LOWER", "=LOWER(A1)", "Đổi thành chữ thường"),
          FormulaCatalogItem("PROPER", "=PROPER(A1)", "Viết Hoa Chữ Cái Đầu Từ"),
          FormulaCatalogItem("TEXT", "=TEXT(A1, \"#,##0\")", "Định dạng số thành chuỗi"),
          FormulaCatalogItem("VALUE", "=VALUE(A1)", "Chuyển chuỗi số thành giá trị số"),
        ),
      ),
      FormulaCategoryGroup(
        labelVi = "Ngày giờ",
        items = listOf(
          FormulaCatalogItem("TODAY", "=TODAY()", "Ngày hiện tại"),
          FormulaCatalogItem("NOW", "=NOW()", "Ngày và giờ hiện tại"),
          FormulaCatalogItem("DATE", "=DATE(2026, 9, 5)", "Tạo ngày từ Năm, Tháng, Ngày"),
          FormulaCatalogItem("DATEDIF", "=DATEDIF(A1, B1, \"D\")", "Khoảng cách giữa 2 ngày (Y, M, D)"),
          FormulaCatalogItem("WEEKDAY", "=WEEKDAY(A1, 2)", "Thứ trong tuần của một ngày"),
          FormulaCatalogItem("EOMONTH", "=EOMONTH(A1, 0)", "Ngày cuối cùng của tháng"),
          FormulaCatalogItem("DAY", "=DAY(A1)", "Lấy số ngày trong tháng"),
          FormulaCatalogItem("MONTH", "=MONTH(A1)", "Lấy số tháng trong năm"),
          FormulaCatalogItem("YEAR", "=YEAR(A1)", "Lấy số năm"),
        ),
      ),
    )
  }

  var selectedCatIdx by remember { mutableIntStateOf(0) }
  var filterText by remember { mutableStateOf("") }

  val visibleItems = remember(selectedCatIdx, filterText, categories) {
    if (filterText.isBlank()) {
      categories[selectedCatIdx].items
    } else {
      val q = filterText.trim().lowercase()
      categories.flatMap { it.items }.filter {
        it.name.lowercase().contains(q) || it.descVi.lowercase().contains(q)
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Thư viện hàm Excel (fx)", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = filterText,
          onValueChange = { filterText = it },
          label = { Text("Tìm hàm (SUM, IF, VLOOKUP...)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("xlsx_fx_search_input"),
        )
        if (filterText.isBlank()) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            categories.forEachIndexed { idx, cat ->
              val sel = idx == selectedCatIdx
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (sel) DialogExcelGreen else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                  .clickable { selectedCatIdx = idx }
                  .testTag("xlsx_fx_cat_$idx"),
              ) {
                Text(
                  text = cat.labelVi,
                  fontSize = 12.sp,
                  fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                  color = if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }
          }
        }
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(visibleItems, key = { it.name }) { item ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  val shouldCommitDirectly = item.name in setOf("SUM", "AVERAGE", "COUNT", "COUNTA", "COUNTBLANK", "MIN", "MAX", "PRODUCT", "TODAY", "NOW")
                  onInsertFormula(item.template, shouldCommitDirectly)
                }
                .testTag("xlsx_fx_item_${item.name}"),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(
                  text = item.template,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.5.sp,
                  color = DialogExcelGreen,
                )
                Text(
                  text = item.descVi,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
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

/**
 * Column AutoFilter Dialog with checkboxes (distinct values) + Condition Filter (>, <, =, Chứa chữ).
 */
@Composable
fun XlsxAutoFilterDialog(
  colLabel: String,
  distinctValues: List<String>,
  currentAllowed: Set<String>?,
  onDismiss: () -> Unit,
  onApply: (allowedValues: Set<String>?, condition: XlsxFilterCondition, conditionInput: String) -> Unit,
  onClearColumnFilter: () -> Unit,
) {
  var selectedValues by remember(distinctValues, currentAllowed) {
    mutableStateOf(currentAllowed ?: distinctValues.toSet())
  }
  var condition by remember { mutableStateOf(XlsxFilterCondition.NONE) }
  var conditionInput by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Lọc cột $colLabel", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Lọc theo điều kiện (tùy chọn)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          XlsxFilterCondition.entries.forEach { cond ->
            val sel = condition == cond
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (sel) DialogExcelGreen else MaterialTheme.colorScheme.surfaceContainer,
              modifier = Modifier.clickable { condition = cond },
            ) {
              Text(
                text = cond.labelVi,
                fontSize = 11.5.sp,
                color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              )
            }
          }
        }
        if (condition != XlsxFilterCondition.NONE) {
          OutlinedTextField(
            value = conditionInput,
            onValueChange = { conditionInput = it },
            label = { Text("Nhập giá trị điều kiện") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("xlsx_filter_cond_input"),
          )
        }

        HorizontalDivider()

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Chọn giá trị (${selectedValues.size}/${distinctValues.size})", style = MaterialTheme.typography.labelMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Tất cả",
              color = DialogExcelGreen,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.clickable { selectedValues = distinctValues.toSet() },
            )
            Text(
              text = "Bỏ chọn",
              color = MaterialTheme.colorScheme.error,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.clickable { selectedValues = emptySet() },
            )
          }
        }

        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
          items(distinctValues, key = { it }) { item ->
            val checked = item in selectedValues
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  selectedValues = if (checked) selectedValues - item else selectedValues + item
                }
                .padding(vertical = 2.dp),
            ) {
              Checkbox(
                checked = checked,
                onCheckedChange = { isChecked ->
                  selectedValues = if (isChecked) selectedValues + item else selectedValues - item
                },
              )
              Text(text = item, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onApply(selectedValues, condition, conditionInput) },
        colors = ButtonDefaults.buttonColors(containerColor = DialogExcelGreen),
        modifier = Modifier.testTag("xlsx_filter_apply_btn"),
      ) {
        Text("Áp dụng")
      }
    },
    dismissButton = {
      Row {
        TextButton(onClick = onClearColumnFilter) { Text("Xóa lọc cột") }
        TextButton(onClick = onDismiss) { Text("Hủy") }
      }
    },
  )
}

/**
 * Full PC Find & Replace Dialog.
 */
@Composable
fun XlsxFindReplaceDialog(
  initialQuery: String,
  matches: List<XlsxFindMatch>,
  currentMatchIdx: Int,
  onQueryChanged: (String, Boolean) -> Unit,
  onJumpToMatch: (Int) -> Unit,
  onReplaceOne: (find: String, replace: String, matchCase: Boolean) -> Unit,
  onReplaceAll: (find: String, replace: String, matchCase: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var findText by remember { mutableStateOf(initialQuery) }
  var replaceText by remember { mutableStateOf("") }
  var matchCase by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Tìm & Thay thế", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = findText,
          onValueChange = {
            findText = it
            onQueryChanged(it, matchCase)
          },
          label = { Text("Tìm nội dung") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("xlsx_find_replace_query"),
        )
        OutlinedTextField(
          value = replaceText,
          onValueChange = { replaceText = it },
          label = { Text("Thay thế bằng") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("xlsx_find_replace_target"),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Checkbox(
            checked = matchCase,
            onCheckedChange = {
              matchCase = it
              onQueryChanged(findText, it)
            },
          )
          Text("Phân biệt chữ HOA / thường", style = MaterialTheme.typography.bodySmall)
        }
        if (findText.isNotEmpty()) {
          val cur = if (matches.isEmpty()) 0 else (currentMatchIdx.coerceIn(0, matches.lastIndex) + 1)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (matches.isEmpty()) "Không tìm thấy kết quả" else "Kết quả $cur / ${matches.size} (${matches[cur - 1].address})",
              style = MaterialTheme.typography.labelMedium,
              color = if (matches.isNotEmpty()) DialogExcelGreen else MaterialTheme.colorScheme.error,
            )
            if (matches.isNotEmpty()) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                  onClick = { onJumpToMatch((currentMatchIdx - 1 + matches.size) % matches.size) },
                ) { Text("Trước", fontSize = 12.sp) }
                OutlinedButton(
                  onClick = { onJumpToMatch((currentMatchIdx + 1) % matches.size) },
                ) { Text("Tiếp", fontSize = 12.sp) }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
          enabled = findText.isNotEmpty() && matches.isNotEmpty(),
          onClick = { onReplaceOne(findText, replaceText, matchCase) },
          modifier = Modifier.testTag("xlsx_replace_one_btn"),
        ) { Text("Thay 1") }
        Button(
          enabled = findText.isNotEmpty() && matches.isNotEmpty(),
          colors = ButtonDefaults.buttonColors(containerColor = DialogExcelGreen),
          onClick = { onReplaceAll(findText, replaceText, matchCase) },
          modifier = Modifier.testTag("xlsx_replace_all_btn"),
        ) { Text("Thay tất cả") }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

/**
 * Sheet Tab Management Dialog: Rename, Duplicate, Tab Color, Delete Sheet.
 */
@Composable
fun XlsxSheetTabMenuDialog(
  sheetName: String,
  currentTabColorHex: String?,
  canDelete: Boolean,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onSelectTabColor: (String?) -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tabColors = listOf(
    null,
    "#185C37",
    "#1D4ED8",
    "#DC2626",
    "#D97706",
    "#7C3AED",
    "#0891B2",
    "#475569",
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Quản lý trang tính \"$sheetName\"", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = onRename,
          modifier = Modifier.fillMaxWidth().testTag("xlsx_sheet_menu_rename"),
        ) { Text("Đổi tên trang tính") }
        OutlinedButton(
          onClick = onDuplicate,
          modifier = Modifier.fillMaxWidth().testTag("xlsx_sheet_menu_duplicate"),
        ) { Text("Nhân bản trang tính") }

        Text("Màu nhãn (Tab Color)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          tabColors.forEach { hex ->
            val selected = currentTabColorHex == hex
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (hex == null) Color.White else parseRibbonColorSafe(hex))
                .border(
                  width = if (selected) 2.5.dp else 1.dp,
                  color = if (selected) DialogExcelGreen else Color.Gray,
                  shape = CircleShape,
                )
                .clickable { onSelectTabColor(hex) },
            ) {
              if (hex == null) {
                Text("×", fontSize = 13.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        if (canDelete) {
          HorizontalDivider()
          OutlinedButton(
            onClick = onDelete,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().testTag("xlsx_sheet_menu_delete"),
          ) { Text("Xóa trang tính này") }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

/**
 * Export / Print PDF Dialog (A4 Portrait or A4 Landscape + Fit All Columns on One Page).
 */
@Composable
fun XlsxExportPdfDialog(
  sheetName: String,
  onExportSharePdf: (landscape: Boolean) -> Unit,
  onPrintPdf: (landscape: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var isLandscape by remember { mutableStateOf(true) }
  var fitAllColsOnePage by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Xuất / In PDF ($sheetName)", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Thiết lập trang in A4 chuẩn máy tính:",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth().clickable { isLandscape = true },
        ) {
          RadioButton(selected = isLandscape, onClick = { isLandscape = true })
          Text("Khổ ngang A4 (Landscape) — khuyên dùng cho nhiều cột", style = MaterialTheme.typography.bodyMedium)
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth().clickable { isLandscape = false },
        ) {
          RadioButton(selected = !isLandscape, onClick = { isLandscape = false })
          Text("Khổ dọc A4 (Portrait)", style = MaterialTheme.typography.bodyMedium)
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { fitAllColsOnePage = !fitAllColsOnePage },
        ) {
          Checkbox(
            checked = fitAllColsOnePage,
            onCheckedChange = { fitAllColsOnePage = it },
          )
          Text(
            "Co vừa tất cả cột vào 1 trang ngang (Fit All Columns on One Page)",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = { onExportSharePdf(isLandscape) },
          colors = ButtonDefaults.buttonColors(containerColor = DialogExcelGreen),
          modifier = Modifier.fillMaxWidth().testTag("xlsx_pdf_export_share_btn"),
        ) {
          Text("Xuất & Chia sẻ tệp PDF")
        }
        OutlinedButton(
          onClick = { onPrintPdf(isLandscape) },
          modifier = Modifier.fillMaxWidth().testTag("xlsx_pdf_print_btn"),
        ) {
          Text("In trực tiếp qua máy in Android")
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

/**
 * Conditional Formatting Dialog (Định dạng có điều kiện):
 * Highlights cells in [selectionRange] by rule (Lớn hơn, Nhỏ hơn, Bằng, Chứa chữ, Tô màu giá trị trùng lặp).
 */
@Composable
fun XlsxConditionalFormattingDialog(
  selectionRange: XlsxRange,
  onDismiss: () -> Unit,
  onApplyRule: (
    operator: XlsxConditionalOperator,
    thresholdText: String,
    fillColorHex: String,
    textColorHex: String,
  ) -> Unit,
) {
  var operator by remember { mutableStateOf(XlsxConditionalOperator.GREATER_THAN) }
  var thresholdText by remember { mutableStateOf("") }

  val colorPresets = remember {
    listOf(
      Triple("#FEE2E2", "#991B1B", "Đỏ nhạt — Chữ đỏ đậm"),
      Triple("#FEF9C3", "#854D0E", "Vàng nhạt — Chữ nâu vàng"),
      Triple("#DCFCE7", "#166534", "Xanh lá nhạt — Chữ xanh đậm"),
      Triple("#DBEAFE", "#1E40AF", "Xanh dương nhạt — Chữ xanh"),
    )
  }
  var selectedPresetIdx by remember { mutableIntStateOf(0) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        "Định dạng có điều kiện (${selectionRange.toRefLabel()})",
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Chọn quy tắc tô màu nổi bật các ô thỏa mãn điều kiện:",
          style = MaterialTheme.typography.labelMedium,
        )
        XlsxConditionalOperator.entries.forEach { op ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { operator = op }
              .padding(vertical = 2.dp),
          ) {
            RadioButton(selected = operator == op, onClick = { operator = op })
            Text(text = op.labelVi, style = MaterialTheme.typography.bodyMedium)
          }
        }
        if (operator != XlsxConditionalOperator.DUPLICATE_VALUES) {
          OutlinedTextField(
            value = thresholdText,
            onValueChange = { thresholdText = it },
            label = { Text("Giá trị so sánh (ví dụ: 5, 100, Đạt...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("xlsx_cond_fmt_value_input"),
          )
        }
        Text(
          "Kiểu tô màu:",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
        colorPresets.forEachIndexed { idx, (fillHex, textHex, label) ->
          val sel = idx == selectedPresetIdx
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = parseRibbonColorSafe(fillHex),
            border = BorderStroke(
              width = if (sel) 2.dp else 1.dp,
              color = if (sel) DialogExcelGreen else Color.Gray.copy(alpha = 0.4f),
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { selectedPresetIdx = idx },
          ) {
            Text(
              text = label,
              color = parseRibbonColorSafe(textHex),
              fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
              fontSize = 12.5.sp,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val (fillHex, textHex, _) = colorPresets[selectedPresetIdx]
          onApplyRule(operator, thresholdText, fillHex, textHex)
        },
        enabled = operator == XlsxConditionalOperator.DUPLICATE_VALUES || thresholdText.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = DialogExcelGreen),
        modifier = Modifier.testTag("xlsx_cond_fmt_apply_btn"),
      ) {
        Text("Áp dụng")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}

/**
 * Cell Note / Comment Dialog (Ghi chú ô):
 * Allows viewing, adding, editing, or deleting a note on a cell (displays a red top-right triangle on the cell).
 */
@Composable
fun XlsxCellNoteDialog(
  cellAddress: String,
  initialNote: String,
  isEditMode: Boolean,
  onDismiss: () -> Unit,
  onSaveNote: (String?) -> Unit,
) {
  var noteText by remember(cellAddress, initialNote) { mutableStateOf(initialNote) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Ghi chú ô $cellAddress", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isEditMode) {
          OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("Nội dung ghi chú cho ô $cellAddress") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth().testTag("xlsx_cell_note_input"),
          )
          Text(
            "Ô có ghi chú sẽ hiển thị dấu tam giác đỏ ở góc phải trên giống Excel PC.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFEF9C3),
            border = BorderStroke(1.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = noteText.ifBlank { "(Không có ghi chú)" },
              color = Color(0xFF1E293B),
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }
    },
    confirmButton = {
      if (isEditMode) {
        Button(
          onClick = { onSaveNote(noteText) },
          colors = ButtonDefaults.buttonColors(containerColor = DialogExcelGreen),
          modifier = Modifier.testTag("xlsx_cell_note_save_btn"),
        ) {
          Text("Lưu ghi chú")
        }
      } else {
        TextButton(onClick = onDismiss) { Text("Đóng") }
      }
    },
    dismissButton = {
      if (isEditMode) {
        Row {
          if (initialNote.isNotBlank()) {
            TextButton(
              onClick = { onSaveNote(null) },
              modifier = Modifier.testTag("xlsx_cell_note_delete_btn"),
            ) {
              Text("Xóa ghi chú", color = MaterialTheme.colorScheme.error)
            }
          }
          TextButton(onClick = onDismiss) { Text("Hủy") }
        }
      }
    },
  )
}

