package com.example.ui.editors

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentSource
import com.example.data.model.OfficeDocument
import com.example.data.util.XlsxPcHtmlRenderer
import com.example.data.util.XlsxWorkbookDocument
import kotlin.math.roundToInt

private val ExcelPcGreen = Color(0xFF185C37)

/**
 * PC-Layout Excel (.xlsx) Viewer Screen:
 * - Authentic Excel top bar + Formula Bar (fx) with active cell address, original formula / text & Copy
 * - Collapsible in-sheet Search bar (yellow highlight + scroll to match)
 * - 100% offline PC HTML/CSS/JS WebView grid (sticky headers, auto freeze panes, merged cells, pinch-to-zoom, 500-row chunking)
 * - Bottom PC Sheet Tabs strip
 * - One-tap "Làm mới" for Google Drive / Google Sheets files
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XlsxPcViewerScreen(
  document: OfficeDocument?,
  workbook: XlsxWorkbookDocument,
  isRefreshingFromDrive: Boolean,
  onRefreshFromDrive: (() -> Unit)?,
  onOpenDriveOrSheetLink: () -> Unit,
  onSwitchToEditor: () -> Unit,
  onBack: () -> Unit,
  onShare: (OfficeDocument) -> Unit,
) {
  val context = LocalContext.current
  val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

  var activeSheetIdx by remember(workbook) { mutableIntStateOf(0) }
  val safeSheetIdx = activeSheetIdx.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0))
  val activeSheet = workbook.sheets[safeSheetIdx]

  // Track progressive loaded row limit per sheet (500-row batches for sheets > 2,000 rows)
  val loadedRowsBySheet = remember(workbook) { mutableStateMapOf<Int, Int>() }
  val visibleRowLimit = loadedRowsBySheet[safeSheetIdx] ?: XlsxPcHtmlRenderer.initialVisibleRowsFor(activeSheet)

  // Formula bar state
  var selectedAddress by remember(workbook, safeSheetIdx) { mutableStateOf("A1") }
  var selectedFormula by remember(workbook, safeSheetIdx) { mutableStateOf("") }
  var selectedDisplay by remember(workbook, safeSheetIdx) { mutableStateOf("") }

  // Search state
  var showSearchBar by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var searchCurrentMatch by remember { mutableIntStateOf(0) }
  var searchTotalMatches by remember { mutableIntStateOf(0) }
  var searchNextSignal by remember { mutableIntStateOf(0) }
  var searchPrevSignal by remember { mutableIntStateOf(0) }

  // Zoom state
  var currentZoom by remember { mutableFloatStateOf(1f) }
  var resetZoomSignal by remember { mutableIntStateOf(0) }

  LaunchedEffect(safeSheetIdx) {
    currentZoom = 1f
    searchCurrentMatch = 0
    searchTotalMatches = 0
  }

  val isDriveLinked = document != null && (
    document.source == DocumentSource.GOOGLE_DRIVE ||
      document.source == DocumentSource.SHARED_LINK ||
      !document.driveFileId.isNullOrBlank()
    )

  val freezeBadge = buildString {
    if (activeSheet.frozenRows > 0) append("${activeSheet.frozenRows}H")
    if (activeSheet.frozenCols > 0) {
      if (isNotEmpty()) append("/")
      append("${activeSheet.frozenCols}C")
    }
  }

  val formulaBarDisplay = if (selectedFormula.isNotBlank()) selectedFormula else selectedDisplay

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
          titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_back_btn"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
          }
        },
        title = {
          Column {
            Text(
              text = document?.title ?: workbook.title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = buildString {
                append("${activeSheet.rowCount} dòng × ${activeSheet.colCount} cột")
                if (freezeBadge.isNotEmpty()) append(" • Đóng băng $freezeBadge")
                append(" • Excel PC")
              },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          // Search in active sheet
          IconButton(
            onClick = {
              showSearchBar = !showSearchBar
              if (!showSearchBar) {
                searchQuery = ""
                searchCurrentMatch = 0
                searchTotalMatches = 0
              }
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_search_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = "Tìm kiếm trong trang tính",
              tint = if (showSearchBar) ExcelPcGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Refresh latest version from Google Drive / Sheets
          if (isDriveLinked && onRefreshFromDrive != null) {
            IconButton(
              onClick = { if (!isRefreshingFromDrive) onRefreshFromDrive() },
              enabled = !isRefreshingFromDrive,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_drive_refresh_btn"),
            ) {
              if (isRefreshingFromDrive) {
                CircularProgressIndicator(
                  strokeWidth = 2.dp,
                  color = ExcelPcGreen,
                  modifier = Modifier.size(20.dp),
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = "Làm mới từ Google Drive",
                  tint = ExcelPcGreen,
                )
              }
            }
          }

          // Paste Google Drive / Sheets link
          IconButton(
            onClick = onOpenDriveOrSheetLink,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_link_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Link,
              contentDescription = "Mở link Excel / Google Sheets",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Switch to Editor mode
          IconButton(
            onClick = onSwitchToEditor,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_edit_mode_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Chỉnh sửa bảng tính",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Share
          document?.let { doc ->
            IconButton(
              onClick = { onShare(doc) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("xlsx_pc_share_btn"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = "Chia sẻ",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      // 1. Collapsible In-Sheet Search Bar
      AnimatedVisibility(visible = showSearchBar) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.weight(1f).height(40.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
              ) {
                Icon(
                  Icons.Rounded.Search,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                  if (searchQuery.isEmpty()) {
                    Text(
                      text = "Tìm chữ, số hoặc công thức...",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                      color = MaterialTheme.colorScheme.onSurface,
                      fontSize = 13.sp,
                    ),
                    cursorBrush = SolidColor(ExcelPcGreen),
                    modifier = Modifier.fillMaxWidth().testTag("xlsx_pc_search_input"),
                  )
                }
                if (searchQuery.isNotEmpty()) {
                  Text(
                    text = if (searchTotalMatches > 0) "$searchCurrentMatch/$searchTotalMatches" else "0",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (searchTotalMatches > 0) ExcelPcGreen else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 6.dp),
                  )
                }
              }
            }
            IconButton(
              onClick = { searchPrevSignal += 1 },
              enabled = searchTotalMatches > 0,
              modifier = Modifier.size(38.dp).testTag("xlsx_pc_search_prev"),
            ) {
              Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Kết quả trước")
            }
            IconButton(
              onClick = { searchNextSignal += 1 },
              enabled = searchTotalMatches > 0,
              modifier = Modifier.size(38.dp).testTag("xlsx_pc_search_next"),
            ) {
              Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Kết quả tiếp")
            }
            IconButton(
              onClick = {
                searchQuery = ""
                showSearchBar = false
              },
              modifier = Modifier.size(38.dp).testTag("xlsx_pc_search_close"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Đóng tìm kiếm")
            }
          }
        }
      }

      // 2. Authentic PC Excel Formula Bar (fx)
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          // Active cell address box (e.g. C12)
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(min = 52.dp).height(34.dp),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 8.dp).testTag("xlsx_pc_cell_address"),
            ) {
              Text(
                text = selectedAddress,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = ExcelPcGreen,
              )
            }
          }

          // fx symbol
          Text(
            text = "fx",
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            fontFamily = FontFamily.Serif,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          VerticalDivider(modifier = Modifier.height(22.dp), color = MaterialTheme.colorScheme.outlineVariant)

          // Scrollable formula or full cell content
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f).height(34.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp)
                .testTag("xlsx_pc_formula_bar"),
            ) {
              Text(
                text = formulaBarDisplay.ifBlank { "(Trống)" },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = if (selectedFormula.isNotBlank()) FontFamily.Monospace else FontFamily.Default,
                color = if (formulaBarDisplay.isBlank()) {
                  MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
              )
              if (selectedFormula.isNotBlank() && selectedDisplay.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                  shape = RoundedCornerShape(4.dp),
                  color = ExcelPcGreen.copy(alpha = 0.12f),
                ) {
                  Text(
                    text = "= $selectedDisplay",
                    style = MaterialTheme.typography.labelSmall,
                    color = ExcelPcGreen,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                  )
                }
              }
            }
          }

          // Copy selected cell / formula to clipboard
          IconButton(
            onClick = {
              val toCopy = formulaBarDisplay.ifBlank { selectedDisplay }
              if (toCopy.isNotEmpty()) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Excel $selectedAddress", toCopy))
                Toast.makeText(context, "Đã sao chép ô $selectedAddress", Toast.LENGTH_SHORT).show()
              }
            },
            enabled = formulaBarDisplay.isNotBlank(),
            modifier = Modifier.size(36.dp).testTag("xlsx_pc_copy_cell_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = "Sao chép nội dung ô",
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // 3. Main 100% Offline PC-Layout Spreadsheet WebView Stage
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        XlsxPcWebViewStage(
          workbook = workbook,
          sheet = activeSheet,
          visibleRowLimit = visibleRowLimit,
          isDarkTheme = isDarkTheme,
          searchQuery = searchQuery,
          searchNextSignal = searchNextSignal,
          searchPrevSignal = searchPrevSignal,
          resetZoomSignal = resetZoomSignal,
          modifier = Modifier.fillMaxSize(),
          onCellSelected = { addr, formula, display ->
            selectedAddress = addr
            selectedFormula = formula
            selectedDisplay = display
          },
          onZoomChanged = { currentZoom = it },
          onLoadMoreRows = {
            val nextLimit = (visibleRowLimit + XlsxPcHtmlRenderer.ROW_CHUNK_SIZE)
              .coerceAtMost(activeSheet.rowCount)
            loadedRowsBySheet[safeSheetIdx] = nextLimit
          },
          onSearchStatus = { cur, tot ->
            searchCurrentMatch = cur
            searchTotalMatches = tot
          },
        )

        // Zoom reset floating badge when pinched away from 100%
        if (kotlin.math.abs(currentZoom - 1f) > 0.06f) {
          Surface(
            onClick = { resetZoomSignal += 1 },
            shape = RoundedCornerShape(18.dp),
            color = ExcelPcGreen,
            shadowElevation = 3.dp,
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(12.dp)
              .testTag("xlsx_pc_reset_zoom_btn"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Rounded.FitScreen, contentDescription = "Đặt lại thu phóng", tint = Color.White, modifier = Modifier.size(16.dp))
              Text(
                text = "${(currentZoom * 100).roundToInt()}%",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // 4. Bottom PC Excel Sheet Tabs Bar
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding(),
      ) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth().testTag("xlsx_pc_sheet_tabs"),
        ) {
          itemsIndexed(workbook.sheets, key = { idx, s -> "${idx}_${s.name}" }) { idx, sheet ->
            val selected = idx == safeSheetIdx
            Surface(
              shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
              color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
              border = if (selected) BorderStroke(1.dp, ExcelPcGreen) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
              modifier = Modifier
                .clickable { activeSheetIdx = idx }
                .testTag("xlsx_pc_sheet_tab_$idx"),
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(if (selected) 3.dp else 0.dp)
                    .background(ExcelPcGreen),
                )
                Text(
                  text = sheet.name,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color = if (selected) ExcelPcGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
