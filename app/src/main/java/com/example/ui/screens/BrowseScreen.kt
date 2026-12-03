package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DocumentType
import com.example.data.model.OfficeDocument
import com.example.ui.DriveSyncState
import com.example.ui.EduOfficeUiState
import com.example.ui.components.DocumentListRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
  uiState: EduOfficeUiState,
  initialTab: Int,
  initialFilter: DocumentType?,
  onBack: () -> Unit,
  onSignInGoogle: () -> Unit,
  onAuthorizeDrive: () -> Unit,
  onSilentSyncDrive: () -> Unit,
  onRefreshDrive: () -> Unit,
  onPickLocalFile: (Array<String>) -> Unit,
  onOpenCreateSheet: (DocumentType) -> Unit,
  onOpenDocument: (OfficeDocument, Boolean) -> Unit,
  onDownloadOffline: (OfficeDocument) -> Unit,
  onRenameDocument: (OfficeDocument) -> Unit,
  onDeleteDocument: (OfficeDocument) -> Unit,
  onDeleteAllSamples: () -> Unit = {},
  onShareDocument: (OfficeDocument) -> Unit,
) {
  var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
  var selectedFilter by remember(initialFilter) { mutableStateOf(initialFilter) }
  var searchQuery by remember { mutableStateOf("") }
  var samplePendingDelete by remember { mutableStateOf<OfficeDocument?>(null) }

  LaunchedEffect(selectedTab, uiState.preferences.accountInfo?.email) {
    if (selectedTab == 0 && uiState.preferences.accountInfo != null &&
      uiState.driveState is DriveSyncState.NeedsDrivePermission
    ) {
      onSilentSyncDrive()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("browse_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
            )
          }
        },
        title = {
          Text(
            text = "Duyệt tài liệu",
            style = MaterialTheme.typography.titleLarge,
          )
        },
        actions = {
          if (selectedTab == 0 && uiState.preferences.accountInfo != null) {
            IconButton(
              onClick = onRefreshDrive,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("browse_refresh_drive_button"),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = "Làm mới Google Drive")
            }
          }
          IconButton(
            onClick = { onOpenCreateSheet(selectedFilter ?: DocumentType.DOC) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("browse_create_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = "Tạo tài liệu mới")
          }
        },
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
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 760.dp),
      ) {
        PrimaryTabRow(
          selectedTabIndex = selectedTab,
          containerColor = MaterialTheme.colorScheme.surface,
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text("Google Drive") },
            icon = { Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.testTag("browse_tab_drive"),
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("Trên thiết bị") },
            icon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.testTag("browse_tab_device"),
          )
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Tìm kiếm theo tên tệp...") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("browse_search_input"),
        )

        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          item {
            FilterChip(
              selected = selectedFilter == null,
              onClick = { selectedFilter = null },
              label = { Text("Tất cả") },
              modifier = Modifier.testTag("filter_all"),
            )
          }
          items(listOf(DocumentType.DOC, DocumentType.SHEET, DocumentType.SLIDE, DocumentType.PDF)) { type ->
            val chipLabel = when (type) {
              DocumentType.DOC -> "Word"
              DocumentType.SHEET -> "Excel"
              DocumentType.SLIDE -> "Powerpoint"
              DocumentType.PDF -> "PDF"
              else -> type.labelVi
            }
            FilterChip(
              selected = selectedFilter == type,
              onClick = { selectedFilter = if (selectedFilter == type) null else type },
              label = { Text(chipLabel) },
              modifier = Modifier.testTag("filter_${type.name.lowercase()}"),
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (selectedTab == 0) {
          DriveBrowseContent(
            uiState = uiState,
            selectedFilter = selectedFilter,
            searchQuery = searchQuery,
            onSignInGoogle = onSignInGoogle,
            onAuthorizeDrive = onAuthorizeDrive,
            onRefreshDrive = onRefreshDrive,
            onOpenCreateSheet = { onOpenCreateSheet(selectedFilter ?: DocumentType.DOC) },
            onOpenDocument = onOpenDocument,
            onDownloadOffline = onDownloadOffline,
            onRenameDocument = onRenameDocument,
            onShareDocument = onShareDocument,
          )
        } else {
          DeviceBrowseContent(
            deviceDocs = uiState.deviceDocuments,
            selectedFilter = selectedFilter,
            searchQuery = searchQuery,
            onPickLocalFile = {
              val mimes = when (selectedFilter) {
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
                else -> arrayOf("*/*")
              }
              onPickLocalFile(mimes)
            },
            onOpenDocument = onOpenDocument,
            onRenameDocument = onRenameDocument,
            onDeleteDocument = onDeleteDocument,
            sampleDocs = uiState.sampleDocuments,
            onDeleteSample = { samplePendingDelete = it },
            onShareDocument = onShareDocument,
          )
        }
      }
    }
  }

  samplePendingDelete?.let { sample ->
    AlertDialog(
      onDismissRequest = { samplePendingDelete = null },
      title = { Text("Xóa tệp mẫu?") },
      text = {
        Text("Xóa vĩnh viễn tệp mẫu \"${sample.title}\"? Tệp này sẽ không tự động tạo lại khi mở lại ứng dụng.")
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteDocument(sample)
            samplePendingDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("Xóa vĩnh viễn")
        }
      },
      dismissButton = {
        TextButton(onClick = { samplePendingDelete = null }) { Text("Hủy") }
      },
    )
  }
}

@Composable
private fun DriveBrowseContent(
  uiState: EduOfficeUiState,
  selectedFilter: DocumentType?,
  searchQuery: String,
  onSignInGoogle: () -> Unit,
  onAuthorizeDrive: () -> Unit,
  onRefreshDrive: () -> Unit,
  onOpenCreateSheet: () -> Unit,
  onOpenDocument: (OfficeDocument, Boolean) -> Unit,
  onDownloadOffline: (OfficeDocument) -> Unit,
  onRenameDocument: (OfficeDocument) -> Unit,
  onShareDocument: (OfficeDocument) -> Unit,
) {
  when (val state = uiState.driveState) {
    DriveSyncState.SignedOut -> {
      DriveConnectCard(
        title = "Đăng nhập Google để duyệt Drive",
        description = "Đăng nhập tài khoản Google để xem và đọc trực tiếp tất cả tệp Word, Excel, Powerpoint và PDF trên Google Drive.",
        buttonText = "Đăng nhập bằng Google",
        isBusy = uiState.isAuthBusy,
        onAction = onSignInGoogle,
      )
    }

    DriveSyncState.NeedsDrivePermission -> {
      DriveConnectCard(
        title = "Kết nối Google Drive",
        description = "Tài khoản ${uiState.preferences.accountInfo?.email.orEmpty()} đã đăng nhập. Nhấn bên dưới để cấp quyền và tải toàn bộ tài liệu Word, Excel, Powerpoint, PDF trên Google Drive.",
        buttonText = "Tải tài liệu Google Drive",
        isBusy = uiState.isAuthBusy,
        onAction = onAuthorizeDrive,
      )
    }

    DriveSyncState.Loading -> {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator()
          Spacer(modifier = Modifier.height(12.dp))
          Text("Đang tải danh sách từ Google Drive...", style = MaterialTheme.typography.bodyMedium)
        }
      }
    }

    is DriveSyncState.Error -> {
      DriveConnectCard(
        title = "Không thể tải Google Drive",
        description = state.message,
        buttonText = "Thử lại",
        isBusy = uiState.isAuthBusy,
        onAction = onRefreshDrive,
      )
    }

    is DriveSyncState.Loaded -> {
      val filtered = state.files.filter { doc ->
        (selectedFilter == null || doc.type == selectedFilter) &&
          (searchQuery.isBlank() || doc.title.contains(searchQuery, ignoreCase = true))
      }

      if (filtered.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Rounded.CloudOff,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Không tìm thấy tệp tương ứng trên Google Drive",
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Hãy thử đổi bộ lọc, làm mới danh sách hoặc tạo tệp Word, Excel, Powerpoint mới ngay trên Drive.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onOpenCreateSheet) {
              Icon(Icons.Rounded.Add, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Tạo mới trên Drive")
            }
          }
        }
      } else {
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item(key = "drive_count_header") {
            Text(
              text = "Hiển thị ${filtered.size} tài liệu trên Google Drive — chạm để đọc trực tiếp",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(bottom = 2.dp),
            )
          }
          items(filtered, key = { it.id }) { doc ->
            DocumentListRow(
              document = doc,
              onClick = { onOpenDocument(doc, false) },
              onRename = { onRenameDocument(doc) },
              onShare = { onShareDocument(doc) },
              onDownloadOffline = { onDownloadOffline(doc) },
              onOpenOffline = if (!doc.localOfflinePath.isNullOrBlank()) {
                { onOpenDocument(doc, true) }
              } else null,
              isDownloading = uiState.downloadingDocId == doc.id,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DeviceBrowseContent(
  deviceDocs: List<OfficeDocument>,
  sampleDocs: List<OfficeDocument>,
  selectedFilter: DocumentType?,
  searchQuery: String,
  onPickLocalFile: () -> Unit,
  onOpenDocument: (OfficeDocument, Boolean) -> Unit,
  onRenameDocument: (OfficeDocument) -> Unit,
  onDeleteDocument: (OfficeDocument) -> Unit,
  onDeleteSample: (OfficeDocument) -> Unit,
  onShareDocument: (OfficeDocument) -> Unit,
) {
  val filtered = deviceDocs.filter { doc ->
    (selectedFilter == null || doc.type == selectedFilter) &&
      (searchQuery.isBlank() || doc.title.contains(searchQuery, ignoreCase = true))
  }
  val filteredSamples = sampleDocs.filter { doc ->
    (selectedFilter == null || doc.type == selectedFilter) &&
      (searchQuery.isBlank() || doc.title.contains(searchQuery, ignoreCase = true))
  }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "pick_local_card") {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Trình duyệt tệp điện thoại",
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Chọn tệp PDF, DOC/DOCX, TXT/TEXT, XLS/XLSX/CSV, PPT/PPTX từ bộ nhớ máy an toàn, không cần quyền đọc toàn bộ bộ nhớ.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Button(
            onClick = onPickLocalFile,
            modifier = Modifier.testTag("browse_pick_device_file_button"),
          ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Chọn tệp")
          }
        }
      }
    }

    if (filtered.isEmpty() && filteredSamples.isEmpty()) {
      item(key = "empty_device") {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "Chưa có tệp cục bộ hoặc bản offline nào",
              style = MaterialTheme.typography.titleSmall,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Nhấn \"Chọn tệp\" để mở tài liệu từ điện thoại hoặc tải tệp từ Google Drive để xem offline.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      items(filtered, key = { it.id }) { doc ->
        DocumentListRow(
          document = doc,
          onClick = { onOpenDocument(doc, true) },
          onRename = { onRenameDocument(doc) },
          onDelete = { onDeleteDocument(doc) },
          onShare = { onShareDocument(doc) },
        )
      }

      if (filteredSamples.isNotEmpty()) {
        item(key = "browse_samples_header") {
          Text(
            text = "Tệp mẫu",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 6.dp),
          )
        }
        items(filteredSamples, key = { "browse_sample_${it.id}" }) { sample ->
          DocumentListRow(
            document = sample,
            onClick = { onOpenDocument(sample, true) },
            onDelete = { onDeleteSample(sample) },
            onShare = { onShareDocument(sample) },
          )
        }
      }
    }
  }
}

@Composable
private fun DriveConnectCard(
  title: String,
  description: String,
  buttonText: String,
  isBusy: Boolean,
  onAction: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(20.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(
          imageVector = Icons.Rounded.CloudDone,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(44.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
          onClick = onAction,
          enabled = !isBusy,
          modifier = Modifier.testTag("drive_connect_action_button"),
        ) {
          if (isBusy) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
          } else {
            Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
          }
          Text(buttonText)
        }
      }
    }
  }
}
