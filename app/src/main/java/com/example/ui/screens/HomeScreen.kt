package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DocumentType
import com.example.data.model.OfficeDocument
import com.example.data.model.ViewMode
import com.example.data.util.XlsxWorkSessionManager
import com.example.data.util.XlsxWorkSessionSummary
import com.example.ui.EduOfficeUiState
import com.example.ui.components.AccountAvatar
import com.example.ui.components.CategoryQuickActionSheet
import com.example.ui.components.CategoryQuickCircleButton
import com.example.ui.components.DocumentGridCard
import com.example.ui.components.DocumentListRow
import com.example.ui.components.EduOfficeLogoMark
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.SheetGreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  uiState: EduOfficeUiState,
  onToggleViewMode: () -> Unit,
  onOpenBrowse: (tab: Int, filter: DocumentType?) -> Unit,
  onOpenLocalFilePicker: (Array<String>) -> Unit,
  onOpenDocument: (OfficeDocument, Boolean) -> Unit,
  onRenameDocument: (OfficeDocument) -> Unit,
  onDeleteDocument: (OfficeDocument) -> Unit,
  onDeleteAllSamples: () -> Unit = {},
  onShareDocument: (OfficeDocument) -> Unit,
  onDownloadOffline: (OfficeDocument) -> Unit,
  onOpenAccountDialog: () -> Unit,
  onOpenCreateSheet: (DocumentType) -> Unit,
  onOpenGoogleSheetLink: () -> Unit = {},
  onOpenGoogleDocLink: () -> Unit = {},
  onResumeExcelSession: (XlsxWorkSessionSummary) -> Unit = {},
  onDeleteExcelSession: (String) -> Unit = {},
  onNavigateSettings: () -> Unit,
  onCheckUpdates: () -> Unit,
  onNavigateHelp: () -> Unit,
) {
  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  var quickCategorySheet by remember { mutableStateOf<DocumentType?>(null) }
  var samplePendingDelete by remember { mutableStateOf<OfficeDocument?>(null) }

  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      ModalDrawerSheet(
        modifier = Modifier.width(308.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        ) {
          // Account header
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.primary)
              .padding(horizontal = 20.dp, vertical = 22.dp),
          ) {
            Column {
              Row(verticalAlignment = Alignment.CenterVertically) {
                AccountAvatar(account = uiState.preferences.accountInfo, size = 54.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                  val account = uiState.preferences.accountInfo
                  Text(
                    text = account?.displayName ?: stringResource(R.string.drawer_not_signed_in),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = account?.email ?: stringResource(R.string.drawer_sign_in_prompt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Spacer(modifier = Modifier.height(14.dp))
              OutlinedButton(
                onClick = {
                  scope.launch { drawerState.close() }
                  onOpenAccountDialog()
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("drawer_manage_account_button"),
              ) {
                Text(
                  text = stringResource(R.string.drawer_manage_account),
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          NavigationDrawerItem(
            label = { Text(stringResource(R.string.drawer_create_new)) },
            icon = { Icon(Icons.Rounded.AddCircleOutline, contentDescription = null) },
            selected = false,
            onClick = {
              scope.launch { drawerState.close() }
              onOpenCreateSheet(DocumentType.DOC)
            },
            modifier = Modifier
              .padding(horizontal = 12.dp)
              .testTag("drawer_create_new"),
          )

          NavigationDrawerItem(
            label = { Text(stringResource(R.string.drawer_open_file)) },
            icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
            selected = false,
            onClick = {
              scope.launch { drawerState.close() }
              onOpenLocalFilePicker(arrayOf("*/*"))
            },
            modifier = Modifier
              .padding(horizontal = 12.dp)
              .testTag("drawer_open_file"),
          )

          NavigationDrawerItem(
            label = { Text(stringResource(R.string.drawer_settings)) },
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            selected = false,
            onClick = {
              scope.launch { drawerState.close() }
              onNavigateSettings()
            },
            modifier = Modifier
              .padding(horizontal = 12.dp)
              .testTag("drawer_settings"),
          )

          NavigationDrawerItem(
            label = {
              val updateInfo = uiState.updateState.availableUpdate
              if (updateInfo != null) {
                Text("${stringResource(R.string.drawer_check_updates)} (v${updateInfo.versionName})")
              } else {
                Text(stringResource(R.string.drawer_check_updates))
              }
            },
            icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
            selected = false,
            onClick = {
              scope.launch { drawerState.close() }
              onCheckUpdates()
            },
            modifier = Modifier
              .padding(horizontal = 12.dp)
              .testTag("drawer_check_updates"),
          )

          NavigationDrawerItem(
            label = { Text(stringResource(R.string.drawer_help)) },
            icon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null) },
            selected = false,
            onClick = {
              scope.launch { drawerState.close() }
              onNavigateHelp()
            },
            modifier = Modifier
              .padding(horizontal = 12.dp)
              .testTag("drawer_help"),
          )

          Spacer(modifier = Modifier.weight(1f))

          HorizontalDivider()
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Sync,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            val syncText = if (uiState.preferences.lastSyncMillis > 0L) {
              "Đồng bộ lần cuối lúc ${formatTimestamp(uiState.preferences.lastSyncMillis)}"
            } else {
              stringResource(R.string.drawer_last_sync_never)
            }
            Text(
              text = syncText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("drawer_last_sync_text"),
            )
          }
        }
      }
    },
  ) {
    Scaffold(
      topBar = {
        TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
          ),
          navigationIcon = {
            IconButton(
              onClick = { scope.launch { drawerState.open() } },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("home_menu_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = stringResource(R.string.action_menu),
              )
            }
          },
          title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              EduOfficeLogoMark(size = 28.dp)
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              )
            }
          },
          actions = {
            IconButton(
              onClick = onToggleViewMode,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("home_view_toggle_button"),
            ) {
              Icon(
                imageVector = if (uiState.preferences.viewMode == ViewMode.LIST) {
                  Icons.Rounded.GridView
                } else {
                  Icons.AutoMirrored.Rounded.ViewList
                },
                contentDescription = stringResource(R.string.action_toggle_view),
              )
            }
          },
        )
      },
      floatingActionButton = {
        ExtendedFloatingActionButton(
          onClick = { onOpenBrowse(1, null) },
          icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
          text = { Text(stringResource(R.string.action_browse)) },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("home_browse_fab"),
        )
      },
      containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // 4 large flat circular quick category buttons
          item(key = "quick_categories") {
            Surface(
              shape = RoundedCornerShape(22.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 8.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
              ) {
                listOf(
                  DocumentType.DOC,
                  DocumentType.SHEET,
                  DocumentType.SLIDE,
                  DocumentType.PDF,
                ).forEach { docType ->
                  CategoryQuickCircleButton(
                    type = docType,
                    onClick = { quickCategorySheet = docType },
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          // In-progress Excel work sessions ("Phiên làm việc đang dở")
          if (uiState.excelWorkSessions.isNotEmpty()) {
            item(key = "work_sessions_header") {
              SectionHeader(
                title = "Phiên làm việc đang dở",
                count = uiState.excelWorkSessions.size,
                modifier = Modifier.padding(top = 6.dp),
              )
            }
            items(uiState.excelWorkSessions, key = { "session_${it.sessionId}" }) { session ->
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, SheetGreen.copy(alpha = 0.45f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onResumeExcelSession(session) }
                  .testTag("home_excel_session_${session.sessionId}"),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SheetGreen.copy(alpha = 0.14f),
                    modifier = Modifier.size(42.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = null,
                        tint = SheetGreen,
                        modifier = Modifier.size(24.dp),
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = session.fileName,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = "Sheet: ${session.activeSheetName} • Lưu lúc ${XlsxWorkSessionManager.formatSessionTime(session.lastEditedMillis)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SheetGreen,
                    modifier = Modifier.clickable { onResumeExcelSession(session) },
                  ) {
                    Text(
                      text = "Tiếp tục",
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = androidx.compose.ui.graphics.Color.White,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                  }
                  IconButton(
                    onClick = { onDeleteExcelSession(session.sessionId) },
                    modifier = Modifier
                      .size(36.dp)
                      .testTag("home_delete_session_${session.sessionId}"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Xóa phiên làm việc nháp",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(19.dp),
                    )
                  }
                }
              }
            }
          }

          // Recent files section header
          item(key = "recent_header") {
            SectionHeader(
              title = stringResource(R.string.section_recent),
              count = null,
              modifier = Modifier.padding(top = 6.dp),
            )
          }

          if (uiState.recentDocuments.isEmpty()) {
            item(key = "recent_empty") {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
              ) {
                Row(
                  modifier = Modifier.padding(18.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                  )
                  Spacer(modifier = Modifier.width(14.dp))
                  Column {
                    Text(
                      text = "Chưa có tệp mở gần đây",
                      style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = "Thử mở một Tệp mẫu bên dưới, chọn Duyệt hoặc chia sẻ liên kết từ Google Docs/Drive.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          } else {
            if (uiState.preferences.viewMode == ViewMode.LIST) {
              items(uiState.recentDocuments, key = { it.id }) { doc ->
                DocumentListRow(
                  document = doc,
                  onClick = { onOpenDocument(doc, false) },
                  onRename = { onRenameDocument(doc) },
                  onDelete = { onDeleteDocument(doc) },
                  onShare = { onShareDocument(doc) },
                  onDownloadOffline = if (doc.driveFileId != null) {
                    { onDownloadOffline(doc) }
                  } else null,
                  onOpenOffline = if (!doc.localOfflinePath.isNullOrBlank()) {
                    { onOpenDocument(doc, true) }
                  } else null,
                  isDownloading = uiState.downloadingDocId == doc.id,
                )
              }
            } else {
              val rows = uiState.recentDocuments.chunked(2)
              items(rows, key = { pair -> pair.joinToString("_") { it.id } }) { pair ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  pair.forEach { doc ->
                    Box(modifier = Modifier.weight(1f)) {
                      DocumentGridCard(
                        document = doc,
                        onClick = { onOpenDocument(doc, false) },
                        onRename = { onRenameDocument(doc) },
                        onDelete = { onDeleteDocument(doc) },
                        onShare = { onShareDocument(doc) },
                        onDownloadOffline = if (doc.driveFileId != null) {
                          { onDownloadOffline(doc) }
                        } else null,
                        onOpenOffline = if (!doc.localOfflinePath.isNullOrBlank()) {
                          { onOpenDocument(doc, true) }
                        } else null,
                        isDownloading = uiState.downloadingDocId == doc.id,
                      )
                    }
                  }
                  if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                  }
                }
              }
            }
          }

          // Sample files section header (hidden once all sample files are deleted)
          if (uiState.sampleDocuments.isNotEmpty()) {
            item(key = "sample_header") {
              SectionHeader(
                title = stringResource(R.string.section_samples),
                count = null,
                modifier = Modifier.padding(top = 8.dp),
              )
            }

            if (uiState.preferences.viewMode == ViewMode.LIST) {
              items(uiState.sampleDocuments, key = { it.id }) { sample ->
                DocumentListRow(
                  document = sample,
                  onClick = { onOpenDocument(sample, true) },
                  onDelete = { samplePendingDelete = sample },
                  onShare = { onShareDocument(sample) },
                )
              }
            } else {
              val sampleRows = uiState.sampleDocuments.chunked(2)
              items(sampleRows, key = { pair -> pair.joinToString("_") { it.id } }) { pair ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  pair.forEach { sample ->
                    Box(modifier = Modifier.weight(1f)) {
                      DocumentGridCard(
                        document = sample,
                        onClick = { onOpenDocument(sample, true) },
                        onDelete = { samplePendingDelete = sample },
                        onShare = { onShareDocument(sample) },
                      )
                    }
                  }
                  if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  samplePendingDelete?.let { sample ->
    AlertDialog(
      onDismissRequest = { samplePendingDelete = null },
      title = { Text("Xóa tệp mẫu?") },
      text = {
        Text("Xóa vĩnh viễn tệp mẫu \"${sample.title}\"? Tệp này sẽ không tự động tạo lại khi bạn mở lại ứng dụng.")
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteDocument(sample)
            samplePendingDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_delete_sample_button"),
        ) {
          Text("Xóa vĩnh viễn")
        }
      },
      dismissButton = {
        TextButton(onClick = { samplePendingDelete = null }) {
          Text("Hủy")
        }
      },
    )
  }

  quickCategorySheet?.let { selectedType ->
    CategoryQuickActionSheet(
      type = selectedType,
      onDismiss = { quickCategorySheet = null },
      onCreateNew = { onOpenCreateSheet(selectedType) },
      onPickFromDevice = {
        val mimes = when (selectedType) {
          DocumentType.DOC -> arrayOf(
            "text/plain",
            "text/markdown",
            "text/rtf",
            "text/*",
            "application/rtf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
          )
          DocumentType.SHEET -> arrayOf(
            "text/csv",
            "text/comma-separated-values",
            "text/tab-separated-values",
            "application/csv",
            "application/vnd.ms-excel",
            "application/msexcel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
          )
          DocumentType.SLIDE -> arrayOf(
            "application/vnd.ms-powerpoint",
            "application/mspowerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
            "text/plain",
          )
          DocumentType.PDF -> arrayOf("application/pdf")
          DocumentType.OTHER -> arrayOf("*/*")
        }
        onOpenLocalFilePicker(mimes)
      },
      onBrowseCategory = { onOpenBrowse(0, selectedType) },
      onOpenGoogleSheetLink = if (selectedType == DocumentType.SHEET) onOpenGoogleSheetLink else null,
      onOpenGoogleDocLink = if (selectedType == DocumentType.DOC) onOpenGoogleDocLink else null,
    )
  }
}

@Composable
private fun SectionHeader(
  title: String,
  count: Int? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
    if (count != null) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
      ) {
        Text(
          text = count.toString(),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
      }
    }
  }
}
