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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ThemePreference
import com.example.data.model.ViewMode
import com.example.ui.EduOfficeUiState
import com.example.ui.components.AccountAvatar
import androidx.compose.foundation.layout.size
import com.example.data.repository.AppUpdateRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  uiState: EduOfficeUiState,
  onBack: () -> Unit,
  onSelectTheme: (ThemePreference) -> Unit,
  onSelectViewMode: (ViewMode) -> Unit,
  onToggleAutoSaveLinks: (Boolean) -> Unit,
  onOpenAccountDialog: () -> Unit,
  onClearOfflineCache: () -> Unit,
  onCheckForUpdates: () -> Unit,
) {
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
              .testTag("settings_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
            )
          }
        },
        title = { Text("Cài đặt", style = MaterialTheme.typography.titleLarge) },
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item {
          SettingsCard(title = "Tài khoản Google & Drive") {
            Row(verticalAlignment = Alignment.CenterVertically) {
              AccountAvatar(account = uiState.preferences.accountInfo, size = 46.dp)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = uiState.preferences.accountInfo?.displayName ?: "Chưa đăng nhập",
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = uiState.preferences.accountInfo?.email ?: "Kết nối Google Drive để đọc tất cả tệp Word, Excel, Powerpoint, PDF",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              OutlinedButton(onClick = onOpenAccountDialog) {
                Text("Quản lý")
              }
            }
          }
        }

        item {
          SettingsCard(title = "Giao diện") {
            Text(
              text = "Chủ đề màu sắc",
              style = MaterialTheme.typography.titleSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ThemePreference.entries.forEach { pref ->
                FilterChip(
                  selected = uiState.preferences.themePreference == pref,
                  onClick = { onSelectTheme(pref) },
                  label = { Text(pref.labelVi) },
                )
              }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = "Kiểu hiển thị mặc định",
              style = MaterialTheme.typography.titleSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = uiState.preferences.viewMode == ViewMode.LIST,
                onClick = { onSelectViewMode(ViewMode.LIST) },
                label = { Text("Danh sách") },
              )
              FilterChip(
                selected = uiState.preferences.viewMode == ViewMode.GRID,
                onClick = { onSelectViewMode(ViewMode.GRID) },
                label = { Text("Lưới") },
              )
            }
          }
        }

        item {
          SettingsCard(title = "Liên kết chia sẻ & Bộ nhớ") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Tự động lưu liên kết chia sẻ",
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = "Tự thêm link từ Google Docs/Sheets/Drive vào mục Mở gần đây",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = uiState.preferences.autoSaveSharedLinks,
                onCheckedChange = onToggleAutoSaveLinks,
              )
            }

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(
              onClick = onClearOfflineCache,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Rounded.CleaningServices, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Dọn bộ nhớ tệp offline")
            }
          }
        }

        item {
          SettingsCard(title = "Phiên bản & Nâng cấp (GitHub APK)") {
            val update = uiState.updateState
            Text(
              text = "Phiên bản hiện tại: v${update.currentVersionName} (build ${update.currentVersionCode})",
              style = MaterialTheme.typography.titleSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.VerifiedUser,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Phiên bản chính thức • Sử dụng vĩnh viễn",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.testTag("settings_permanent_license_text"),
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Nguồn phát hành: ${AppUpdateRepository.GITHUB_OWNER}/${AppUpdateRepository.GITHUB_REPO} (${AppUpdateRepository.WORKFLOW_FILE})",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!update.statusMessage.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = update.statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (update.availableUpdate != null) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
              onClick = onCheckForUpdates,
              enabled = !update.isChecking && !update.isDownloading,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_check_update_button"),
            ) {
              if (update.isChecking) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Đang kiểm tra...")
              } else {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  if (update.availableUpdate != null) {
                    "Nâng cấp lên v${update.availableUpdate.versionName}"
                  } else {
                    "Kiểm tra cập nhật"
                  }
                )
              }
            }
          }
        }

        item {
          SettingsCard(title = "Quyền & Bảo mật") {
            Row(verticalAlignment = Alignment.Top) {
              Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = "Edu Office sử dụng quyền Internet và tài khoản Google (Drive & Sheets) để liệt kê và mở trực tiếp tài liệu của bạn. Ứng dụng không lưu trữ dữ liệu trên máy chủ trung gian.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      Spacer(modifier = Modifier.height(10.dp))
      content()
    }
  }
}
