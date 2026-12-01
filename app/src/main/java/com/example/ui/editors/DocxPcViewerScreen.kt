package com.example.ui.editors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentSource
import com.example.data.model.OfficeDocument
import com.example.data.util.DocxHeadingTocItem
import com.example.data.util.DocxPcDocument
import com.example.ui.theme.DocBlue

/**
 * PC-Layout & Mobile-Reflow Word (.docx) Viewer Screen:
 * - Instant toggle between "Trang in PC" (Print Layout default, autofit + anti-clipping zoom 50%..300%)
 *   and "Khớp màn hình" (Mobile Reflow 100% viewport text wrap + direct font-size zoom 80%..220%).
 * - Collapsible keyword Search bar (yellow highlight + Prev/Next jump).
 * - Quick Table of Contents (TOC) bottom sheet extracted from Heading 1..3 styles.
 * - One-tap "Làm mới" for Google Docs / Word Drive files and Paste Link dialog trigger.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocxPcViewerScreen(
  document: OfficeDocument?,
  pcDocument: DocxPcDocument,
  isRefreshingFromDrive: Boolean,
  onRefreshFromDrive: (() -> Unit)?,
  onOpenGoogleDocLink: () -> Unit,
  onSwitchToEditor: () -> Unit,
  onBack: () -> Unit,
  onShare: (OfficeDocument) -> Unit,
) {
  val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

  var viewMode by rememberSaveable(pcDocument.title) { mutableStateOf("print") } // "print" | "reflow"
  var zoomPercent by remember(pcDocument.title) { mutableIntStateOf(100) }
  var zoomInSignal by remember { mutableIntStateOf(0) }
  var zoomOutSignal by remember { mutableIntStateOf(0) }
  var resetZoomSignal by remember { mutableIntStateOf(0) }

  // Search state
  var showSearchBar by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var searchCurrentMatch by remember { mutableIntStateOf(0) }
  var searchTotalMatches by remember { mutableIntStateOf(0) }
  var searchNextSignal by remember { mutableIntStateOf(0) }
  var searchPrevSignal by remember { mutableIntStateOf(0) }

  // Quick TOC bottom sheet
  var showTocSheet by remember { mutableStateOf(false) }
  var jumpHeadingSignal by remember { mutableStateOf(0 to "") }

  val isDriveLinked = document != null && (
    document.source == DocumentSource.GOOGLE_DRIVE ||
      document.source == DocumentSource.SHARED_LINK ||
      !document.driveFileId.isNullOrBlank()
    )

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
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("docx_pc_back_btn"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
          }
        },
        title = {
          Column {
            Text(
              text = document?.title ?: pcDocument.title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = if (viewMode == "print") {
                "Trang in PC • ${pcDocument.pageSetup.paperLabel}"
              } else {
                "Khớp màn hình • Cỡ chữ ${zoomPercent}%"
              },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          // Search inside document
          IconButton(
            onClick = {
              showSearchBar = !showSearchBar
              if (!showSearchBar) {
                searchQuery = ""
                searchCurrentMatch = 0
                searchTotalMatches = 0
              }
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("docx_pc_search_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = "Tìm kiếm trong văn bản",
              tint = if (showSearchBar) DocBlue else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Quick TOC (Heading 1..3)
          if (pcDocument.headings.isNotEmpty()) {
            IconButton(
              onClick = { showTocSheet = true },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("docx_pc_toc_btn"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                contentDescription = "Mục lục nhanh",
                tint = if (showTocSheet) DocBlue else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          // Refresh latest from Google Drive / Docs
          if (isDriveLinked && onRefreshFromDrive != null) {
            IconButton(
              onClick = { if (!isRefreshingFromDrive) onRefreshFromDrive() },
              enabled = !isRefreshingFromDrive,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("docx_pc_drive_refresh_btn"),
            ) {
              if (isRefreshingFromDrive) {
                CircularProgressIndicator(
                  strokeWidth = 2.dp,
                  color = DocBlue,
                  modifier = Modifier.size(20.dp),
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = "Làm mới từ Google Drive",
                  tint = DocBlue,
                )
              }
            }
          }

          // Paste Google Docs / Drive link
          IconButton(
            onClick = onOpenGoogleDocLink,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("docx_pc_link_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Link,
              contentDescription = "Mở liên kết Google Docs / Drive",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Switch to Editor mode
          IconButton(
            onClick = onSwitchToEditor,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("docx_pc_edit_mode_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Chỉnh sửa văn bản",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Share
          document?.let { doc ->
            IconButton(
              onClick = { onShare(doc) },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("docx_pc_share_btn"),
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
      // Collapsible In-Document Search Bar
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
              modifier = Modifier
                .weight(1f)
                .height(40.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxSize()
                  .padding(horizontal = 10.dp),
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
                      text = "Tìm từ khóa trong văn bản...",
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
                    cursorBrush = SolidColor(DocBlue),
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("docx_pc_search_input"),
                  )
                }
                if (searchQuery.isNotEmpty()) {
                  Text(
                    text = if (searchTotalMatches > 0) "$searchCurrentMatch/$searchTotalMatches" else "0",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (searchTotalMatches > 0) DocBlue else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 6.dp),
                  )
                }
              }
            }
            IconButton(
              onClick = { searchPrevSignal += 1 },
              enabled = searchTotalMatches > 0,
              modifier = Modifier
                .size(38.dp)
                .testTag("docx_pc_search_prev"),
            ) {
              Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Kết quả trước")
            }
            IconButton(
              onClick = { searchNextSignal += 1 },
              enabled = searchTotalMatches > 0,
              modifier = Modifier
                .size(38.dp)
                .testTag("docx_pc_search_next"),
            ) {
              Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Kết quả tiếp")
            }
            IconButton(
              onClick = {
                searchQuery = ""
                showSearchBar = false
              },
              modifier = Modifier
                .size(38.dp)
                .testTag("docx_pc_search_close"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Đóng tìm kiếm")
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // Main 100% Offline Word PC / Reflow WebView Stage
      DocxPcWebViewStage(
        doc = pcDocument,
        isDarkTheme = isDarkTheme,
        viewMode = viewMode,
        zoomInSignal = zoomInSignal,
        zoomOutSignal = zoomOutSignal,
        resetZoomSignal = resetZoomSignal,
        searchQuery = searchQuery,
        searchNextSignal = searchNextSignal,
        searchPrevSignal = searchPrevSignal,
        jumpHeadingSignal = jumpHeadingSignal,
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
        onZoomChanged = { pct, mode ->
          zoomPercent = pct
          if (mode == "print" || mode == "reflow") {
            viewMode = mode
          }
        },
        onSearchStatus = { cur, tot ->
          searchCurrentMatch = cur
          searchTotalMatches = tot
        },
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // Bottom Control Bar: Dual Mode Toggle ("Trang in PC" vs "Khớp màn hình") + Zoom (- / Khớp / +)
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          // Segmented Mode Toggle
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(modifier = Modifier.padding(2.dp)) {
              ModePillButton(
                label = "Trang in PC",
                icon = Icons.Rounded.Description,
                selected = viewMode == "print",
                tag = "docx_pc_mode_print",
                onClick = { viewMode = "print" },
              )
              ModePillButton(
                label = "Khớp màn hình",
                icon = Icons.Rounded.Smartphone,
                selected = viewMode == "reflow",
                tag = "docx_pc_mode_reflow",
                onClick = { viewMode = "reflow" },
              )
            }
          }

          // Zoom Controls (- / Khớp % / +)
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { zoomOutSignal += 1 },
                modifier = Modifier
                  .size(40.dp)
                  .testTag("docx_pc_zoom_out"),
              ) {
                Icon(
                  Icons.Rounded.Remove,
                  contentDescription = "Thu nhỏ",
                  modifier = Modifier.size(18.dp),
                )
              }
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = DocBlue.copy(alpha = 0.12f),
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { resetZoomSignal += 1 }
                  .testTag("docx_pc_zoom_reset"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Icon(
                    Icons.Rounded.FitScreen,
                    contentDescription = "Khớp màn hình",
                    tint = DocBlue,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = "${zoomPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = DocBlue,
                  )
                }
              }
              IconButton(
                onClick = { zoomInSignal += 1 },
                modifier = Modifier
                  .size(40.dp)
                  .testTag("docx_pc_zoom_in"),
              ) {
                Icon(
                  Icons.Rounded.Add,
                  contentDescription = "Phóng to",
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    }
  }

  // Quick TOC Modal Bottom Sheet (Heading 1..3)
  if (showTocSheet) {
    ModalBottomSheet(onDismissRequest = { showTocSheet = false }) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 18.dp, vertical = 6.dp),
      ) {
        Text(
          text = "Mục lục nhanh (${pcDocument.headings.size} đề mục)",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider()
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp),
          contentPadding = PaddingValues(vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          items(pcDocument.headings, key = { it.anchorId }) { item: DocxHeadingTocItem ->
            val indentDp = when (item.level) {
              1 -> 4.dp
              2 -> 20.dp
              else -> 36.dp
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = Color.Transparent,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  showTocSheet = false
                  jumpHeadingSignal = (jumpHeadingSignal.first + 1) to item.anchorId
                }
                .testTag("docx_toc_item_${item.anchorId}"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = indentDp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(4.dp),
                  color = DocBlue.copy(alpha = if (item.level == 1) 0.16f else 0.08f),
                ) {
                  Text(
                    text = "H${item.level}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = DocBlue,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                  )
                }
                Text(
                  text = item.title,
                  style = if (item.level == 1) {
                    MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                  } else {
                    MaterialTheme.typography.bodySmall
                  },
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
      }
    }
  }
}

@Composable
private fun ModePillButton(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (selected) DocBlue else Color.Transparent,
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .testTag(tag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(15.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}
