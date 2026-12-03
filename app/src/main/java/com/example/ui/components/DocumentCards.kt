package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.DocumentSource
import com.example.data.model.DocumentType
import com.example.data.model.GoogleAccountInfo
import com.example.data.model.OfficeDocument
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatFileSize(bytes: Long, source: DocumentSource, type: DocumentType): String {
  if (bytes <= 0L) {
    return when (source) {
      DocumentSource.GOOGLE_DRIVE -> "Google ${type.labelVi}"
      DocumentSource.SHARED_LINK -> "Liên kết web"
      else -> "< 1 KB"
    }
  }
  return when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
  }
}

fun formatTimestamp(millis: Long): String {
  if (millis <= 0L) return ""
  val sdf = SimpleDateFormat("HH:mm · dd/MM/yyyy", Locale("vi", "VN"))
  return sdf.format(Date(millis))
}

@Composable
fun CategoryQuickCircleButton(
  type: DocumentType,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp, horizontal = 4.dp)
      .testTag("category_button_${type.name.lowercase()}"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(
      modifier = Modifier.size(62.dp),
      shape = CircleShape,
      color = type.accentColor(),
      shadowElevation = 2.dp,
    ) {
      Box(contentAlignment = Alignment.Center) {
        FlatCategoryGlyph(
          type = type,
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(30.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = type.labelVi,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun DocumentListRow(
  document: OfficeDocument,
  onClick: () -> Unit,
  onRename: (() -> Unit)? = null,
  onDelete: (() -> Unit)? = null,
  onShare: () -> Unit,
  onDownloadOffline: (() -> Unit)? = null,
  onOpenOffline: (() -> Unit)? = null,
  isDownloading: Boolean = false,
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("doc_row_${document.id}"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    onClick = onClick,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DocumentTypeBadge(type = document.type, size = 46.dp)
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = document.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "${formatTimestamp(document.lastModifiedMillis)} • ${
              formatFileSize(document.sizeBytes, document.source, document.type)
            }",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (document.source == DocumentSource.GOOGLE_DRIVE) {
            Icon(
              imageVector = if (!document.localOfflinePath.isNullOrBlank()) {
                Icons.Rounded.OfflinePin
              } else {
                Icons.Rounded.CloudDone
              },
              contentDescription = if (!document.localOfflinePath.isNullOrBlank()) {
                "Đã lưu offline"
              } else {
                "Google Drive"
              },
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }

      if (isDownloading) {
        CircularProgressIndicator(
          modifier = Modifier
            .padding(horizontal = 12.dp)
            .size(20.dp),
          strokeWidth = 2.dp,
        )
      } else {
        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("doc_menu_${document.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = "Tùy chọn tệp ${document.title}",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          DocumentOverflowMenu(
            expanded = menuExpanded,
            onDismiss = { menuExpanded = false },
            document = document,
            onRename = onRename,
            onDelete = onDelete,
            onShare = onShare,
            onDownloadOffline = onDownloadOffline,
            onOpenOffline = onOpenOffline,
          )
        }
      }
    }
  }
}

@Composable
fun DocumentGridCard(
  document: OfficeDocument,
  onClick: () -> Unit,
  onRename: (() -> Unit)? = null,
  onDelete: (() -> Unit)? = null,
  onShare: () -> Unit,
  onDownloadOffline: (() -> Unit)? = null,
  onOpenOffline: (() -> Unit)? = null,
  isDownloading: Boolean = false,
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("doc_grid_${document.id}"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    onClick = onClick,
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        DocumentTypeBadge(type = document.type, size = 44.dp)
        if (isDownloading) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
          Box {
            IconButton(
              onClick = { menuExpanded = true },
              modifier = Modifier
                .size(36.dp)
                .testTag("doc_grid_menu_${document.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Tùy chọn tệp ${document.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            DocumentOverflowMenu(
              expanded = menuExpanded,
              onDismiss = { menuExpanded = false },
              document = document,
              onRename = onRename,
              onDelete = onDelete,
              onShare = onShare,
              onDownloadOffline = onDownloadOffline,
              onOpenOffline = onOpenOffline,
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = document.title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        minLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = formatFileSize(document.sizeBytes, document.source, document.type),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
      )
      Text(
        text = formatTimestamp(document.lastModifiedMillis),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun DocumentOverflowMenu(
  expanded: Boolean,
  onDismiss: () -> Unit,
  document: OfficeDocument,
  onRename: (() -> Unit)?,
  onDelete: (() -> Unit)?,
  onShare: () -> Unit,
  onDownloadOffline: (() -> Unit)?,
  onOpenOffline: (() -> Unit)?,
) {
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    if (onOpenOffline != null && !document.localOfflinePath.isNullOrBlank() &&
      document.source == DocumentSource.GOOGLE_DRIVE
    ) {
      DropdownMenuItem(
        text = { Text("Xem bản offline đã lưu") },
        leadingIcon = { Icon(Icons.Rounded.OfflinePin, contentDescription = null) },
        onClick = {
          onDismiss()
          onOpenOffline()
        },
      )
    }
    if (onDownloadOffline != null && document.driveFileId != null) {
      DropdownMenuItem(
        text = { Text("Tải về xem offline") },
        leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, contentDescription = null) },
        onClick = {
          onDismiss()
          onDownloadOffline()
        },
      )
    }
    if (onRename != null && !document.isSample) {
      DropdownMenuItem(
        text = { Text("Đổi tên") },
        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
        onClick = {
          onDismiss()
          onRename()
        },
      )
    }
    DropdownMenuItem(
      text = { Text("Chia sẻ") },
      leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
      onClick = {
        onDismiss()
        onShare()
      },
    )
    if (onDelete != null) {
      DropdownMenuItem(
        text = {
          Text(
            text = if (document.isSample) "Xóa tệp mẫu" else "Xóa",
            color = MaterialTheme.colorScheme.error,
          )
        },
        leadingIcon = {
          Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
          )
        },
        onClick = {
          onDismiss()
          onDelete()
        },
      )
    }
  }
}

@Composable
fun AccountAvatar(
  account: GoogleAccountInfo?,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier,
) {
  if (account?.photoUrl != null) {
    AsyncImage(
      model = account.photoUrl,
      contentDescription = "Ảnh đại diện ${account.displayName}",
      modifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.primaryContainer),
      contentScale = ContentScale.Crop,
    )
  } else {
    Box(
      modifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      val initial = account?.displayName?.firstOrNull()?.uppercaseChar()
      if (initial != null) {
        Text(
          text = initial.toString(),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      } else {
        Icon(
          imageVector = Icons.Rounded.Person,
          contentDescription = "Chưa đăng nhập",
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
    }
  }
}
