package com.example.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.AppUpdateUiState

@Composable
fun AppUpdateDialog(
  updateState: AppUpdateUiState,
  onStartUpdate: () -> Unit,
  onOpenInstallPermissionSettings: () -> Unit,
  onOpenGitHubReleasePage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val info = updateState.availableUpdate ?: return
  val context = LocalContext.current

  AlertDialog(
    onDismissRequest = {
      if (!updateState.isDownloading) onDismiss()
    },
    icon = {
      Icon(
        imageVector = Icons.Rounded.NewReleases,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(32.dp),
      )
    },
    title = {
      Text(
        text = "Có phiên bản mới v${info.versionName}",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val currentBuildText = "Phiên bản hiện tại: v${updateState.currentVersionName} (#${updateState.currentVersionCode})"
        val sizeText = if (info.apkSizeBytes > 0L) {
          " • Dung lượng: ${Formatter.formatShortFileSize(context, info.apkSizeBytes)}"
        } else {
          ""
        }
        Text(
          text = "$currentBuildText$sizeText",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 180.dp),
        ) {
          Text(
            text = info.changelog,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
              .verticalScroll(rememberScrollState())
              .padding(12.dp),
          )
        }

        if (updateState.isDownloading) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (updateState.downloadProgress in 0f..1f) {
              LinearProgressIndicator(
                progress = { updateState.downloadProgress },
                modifier = Modifier.fillMaxWidth(),
              )
              val pct = (updateState.downloadProgress * 100).toInt()
              Text(
                text = "Đang tải tệp cài đặt APK... $pct%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
              )
            } else {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
              Text(
                text = "Đang tải tệp cài đặt APK từ GitHub...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        if (updateState.needsInstallPermission) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.Security,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Android yêu cầu bật \"Cho phép cài đặt ứng dụng từ nguồn này\" cho Edu Office để tiến hành nâng cấp APK.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
              OutlinedButton(
                onClick = onOpenInstallPermissionSettings,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("update_grant_install_permission_button"),
              ) {
                Text("Mở Cài đặt cấp quyền")
              }
            }
          }
        }

        if (!updateState.statusMessage.isNullOrBlank() && !updateState.isDownloading) {
          Text(
            text = updateState.statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      if (info.apkDownloadUrl != null) {
        Button(
          onClick = onStartUpdate,
          enabled = !updateState.isDownloading,
          modifier = Modifier.testTag("update_install_now_button"),
        ) {
          Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            when {
              updateState.isDownloading -> "Đang tải..."
              updateState.downloadedApkFile != null -> "Cài đặt ngay"
              else -> "Cập nhật ngay"
            }
          )
        }
      } else {
        Button(
          onClick = { onOpenGitHubReleasePage(info.releasePageUrl) },
          modifier = Modifier.testTag("update_open_github_button"),
        ) {
          Text("Mở GitHub Releases")
        }
      }
    },
    dismissButton = {
      Row {
        if (info.apkDownloadUrl != null) {
          TextButton(
            onClick = { onOpenGitHubReleasePage(info.releasePageUrl) },
            enabled = !updateState.isDownloading,
          ) {
            Text("Xem trên GitHub")
          }
        }
        TextButton(
          onClick = onDismiss,
          enabled = !updateState.isDownloading,
        ) {
          Text("Để sau")
        }
      }
    },
  )
}
