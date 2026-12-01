package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PersonAddAlt1
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.model.DocumentType
import com.example.data.model.GoogleAccountInfo
import com.example.data.model.OfficeDocument
import com.example.data.util.CompatibleExternalApp
import com.example.data.util.ExternalAppResolver
import com.example.data.util.ExternalAppSuggestion

@Composable
fun RenameDocumentDialog(
  document: OfficeDocument,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var name by remember(document.id) { mutableStateOf(document.title) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Đổi tên tệp", style = MaterialTheme.typography.titleLarge) },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Tên tệp mới") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("rename_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(name) },
        enabled = name.trim().isNotEmpty(),
        modifier = Modifier.testTag("rename_confirm_button"),
      ) {
        Text("Lưu")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Hủy")
      }
    },
  )
}

@Composable
fun AccountManagementDialog(
  account: GoogleAccountInfo?,
  isBusy: Boolean,
  errorMessage: String?,
  suggestAddGoogleAccount: Boolean,
  onSignIn: () -> Unit,
  onFallbackSignIn: () -> Unit,
  onAuthorizeDrive: () -> Unit,
  onOpenAddGoogleAccount: () -> Unit,
  onSwitchAccount: () -> Unit = {},
  onSignOut: () -> Unit,
  onDismiss: () -> Unit,
) {
  var confirmAction by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Quản lý tài khoản", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (account == null) {
          Text(
            text = "Đăng nhập một lần bằng tài khoản Google để xem và tải bản đọc tệp Google Drive / Google Sheets trong Edu Office. Phiên đăng nhập sẽ được ghi nhớ lâu dài.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            AccountAvatar(account = account, size = 52.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = account.displayName,
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = account.email.ifBlank { "Đã liên kết Google" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (account.hasDriveAccess) Icons.Rounded.VerifiedUser else Icons.Rounded.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (account.hasDriveAccess) {
                  "Đã ghi nhớ đăng nhập & kết nối chỉ đọc Google Drive (tự động duy trì)"
                } else {
                  "Đã ghi nhớ tài khoản Gmail. Nhấn \"Kết nối Drive\" để cấp quyền chỉ đọc Google Drive."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }

          OutlinedButton(
            onClick = { confirmAction = "switch" },
            enabled = !isBusy,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("dialog_switch_google_account_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.SwapHoriz,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Đổi tài khoản Google")
          }
        }

        if (isBusy) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
              text = "Đang kết nối tài khoản Google...",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        if (!errorMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              if (account == null) {
                OutlinedButton(
                  onClick = onFallbackSignIn,
                  enabled = !isBusy,
                  modifier = Modifier.testTag("dialog_fallback_google_signin_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Login,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Thử đăng nhập Google dự phòng")
                }
              }
              if (suggestAddGoogleAccount) {
                OutlinedButton(
                  onClick = onOpenAddGoogleAccount,
                  modifier = Modifier.testTag("dialog_add_google_account_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.PersonAddAlt1,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Thêm tài khoản Google trên máy")
                }
              }
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Text(
            text = "Bảo vệ dữ liệu tuyệt đối: Edu Office chỉ sử dụng quyền chỉ đọc Google Drive (drive.readonly) và không bao giờ sửa đổi, ghi đè hay xóa tệp gốc của bạn.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(10.dp),
          )
        }
      }
    },
    confirmButton = {
      if (account == null) {
        Button(
          onClick = onSignIn,
          enabled = !isBusy,
          modifier = Modifier.testTag("dialog_google_signin_button"),
        ) {
          Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isBusy) "Đang xử lý..." else "Đăng nhập Google")
        }
      } else if (!account.hasDriveAccess) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(onClick = onDismiss, enabled = !isBusy) {
            Text("Đóng")
          }
          Button(
            onClick = onAuthorizeDrive,
            enabled = !isBusy,
            modifier = Modifier.testTag("dialog_connect_drive_button"),
          ) {
            Text(if (isBusy) "Đang xử lý..." else "Kết nối Drive")
          }
        }
      } else {
        TextButton(onClick = onDismiss) {
          Text("Đóng")
        }
      }
    },
    dismissButton = {
      if (account != null) {
        OutlinedButton(
          onClick = { confirmAction = "signout" },
          enabled = !isBusy,
          modifier = Modifier.testTag("dialog_sign_out_button"),
        ) {
          Icon(
            Icons.AutoMirrored.Rounded.Logout,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Đăng xuất")
        }
      } else {
        TextButton(onClick = onDismiss, enabled = !isBusy) {
          Text("Đóng")
        }
      }
    },
  )

  confirmAction?.let { action ->
    val isSwitch = action == "switch"
    AlertDialog(
      onDismissRequest = { confirmAction = null },
      title = {
        Text(
          text = if (isSwitch) "Đổi tài khoản Google?" else "Xác nhận đăng xuất?",
          style = MaterialTheme.typography.titleMedium,
        )
      },
      text = {
        Text(
          text = if (isSwitch) {
            "Bạn muốn đăng xuất khỏi tài khoản hiện tại (${account?.email.orEmpty()}) và chọn một tài khoản Google khác?"
          } else {
            "Edu Office chỉ xóa phiên đăng nhập khi bạn xác nhận. Bạn có chắc muốn đăng xuất khỏi ${account?.email.orEmpty()} không?"
          },
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            confirmAction = null
            if (isSwitch) {
              onSwitchAccount()
            } else {
              onSignOut()
            }
            onDismiss()
          },
          modifier = Modifier.testTag("dialog_confirm_account_action_button"),
        ) {
          Text(if (isSwitch) "Đổi tài khoản" else "Đăng xuất")
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmAction = null }) {
          Text("Hủy")
        }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateDocumentSheet(
  initialType: DocumentType = DocumentType.DOC,
  isGoogleSignedIn: Boolean,
  onDismiss: () -> Unit,
  onCreate: (title: String, type: DocumentType, onGoogleDrive: Boolean) -> Unit,
) {
  var selectedType by remember(initialType) {
    mutableStateOf(
      if (initialType in listOf(DocumentType.DOC, DocumentType.SHEET, DocumentType.SLIDE)) {
        initialType
      } else {
        DocumentType.DOC
      }
    )
  }
  var title by remember { mutableStateOf("") }
  var saveToDrive by remember(isGoogleSignedIn) { mutableStateOf(isGoogleSignedIn) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Tạo tài liệu mới",
        style = MaterialTheme.typography.headlineSmall,
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(DocumentType.DOC, DocumentType.SHEET, DocumentType.SLIDE).forEach { type ->
          val appLabel = when (type) {
            DocumentType.DOC -> "Word"
            DocumentType.SHEET -> "Excel"
            DocumentType.SLIDE -> "Powerpoint"
            else -> type.labelVi
          }
          FilterChip(
            selected = selectedType == type,
            onClick = { selectedType = type },
            label = { Text(appLabel) },
            leadingIcon = {
              FlatCategoryGlyph(
                type = type,
                tint = type.accentColor(),
                modifier = Modifier.size(18.dp),
              )
            },
          )
        }
      }

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("Tên tài liệu") },
        placeholder = { Text("Ví dụ: Đề cương môn học") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("create_doc_title_input"),
      )

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.PhoneAndroid,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Lưu cục bộ trên thiết bị",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = when (selectedType) {
                DocumentType.DOC -> "Tạo tài liệu Word (.docx) trên bộ nhớ máy"
                DocumentType.SHEET -> "Tạo trang tính Excel (.xlsx) trên bộ nhớ máy (Google Drive luôn giữ chế độ chỉ đọc an toàn)"
                DocumentType.SLIDE -> "Tạo bài Powerpoint (.pptx) chuẩn PC có Slide Show"
                else -> "Lưu cục bộ trên thiết bị"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = onDismiss) {
          Text("Hủy")
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
          onClick = {
            val fallbackName = when (selectedType) {
              DocumentType.DOC -> "Tệp Word mới"
              DocumentType.SHEET -> "Trang tính Excel mới"
              DocumentType.SLIDE -> "Bài Powerpoint mới"
              else -> "Tài liệu mới"
            }
            onCreate(title.ifBlank { fallbackName }, selectedType, false)
          },
          modifier = Modifier.testTag("create_doc_confirm_button"),
        ) {
          Text("Tạo ngay")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryQuickActionSheet(
  type: DocumentType,
  onDismiss: () -> Unit,
  onCreateNew: () -> Unit,
  onPickFromDevice: () -> Unit,
  onBrowseCategory: () -> Unit,
  onOpenGoogleSheetLink: (() -> Unit)? = null,
  onOpenGoogleDocLink: (() -> Unit)? = null,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val appMappingTitle = when (type) {
        DocumentType.DOC -> "Word"
        DocumentType.SHEET -> "Excel"
        DocumentType.SLIDE -> "Powerpoint"
        DocumentType.PDF -> "PDF"
        DocumentType.OTHER -> type.labelVi
      }
      val fileExtHint = when (type) {
        DocumentType.DOC -> ".doc / .docx / .txt / .text"
        DocumentType.SHEET -> ".xls / .xlsx / .csv / Google Sheet"
        DocumentType.SLIDE -> ".ppt / .pptx"
        DocumentType.PDF -> ".pdf"
        DocumentType.OTHER -> ""
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        DocumentTypeBadge(type = type, size = 44.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column {
          Text(
            text = appMappingTitle,
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            text = "Mặc định $appMappingTitle ($fileExtHint)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

      if (type != DocumentType.PDF) {
        SheetActionRow(
          icon = Icons.Rounded.AddCircleOutline,
          title = "Tạo $appMappingTitle mới",
          subtitle = when (type) {
            DocumentType.SHEET -> "Mở trình bảng tính Excel chuẩn PC hoặc tạo trên Drive"
            DocumentType.SLIDE -> "Mở trình thiết kế & Slide Show Powerpoint chuẩn PC"
            else -> "Mở trình soạn thảo $appMappingTitle đầy đủ hoặc tạo trên Drive"
          },
          onClick = {
            onDismiss()
            onCreateNew()
          },
        )
      }

      if (type == DocumentType.DOC && onOpenGoogleDocLink != null) {
        SheetActionRow(
          icon = Icons.Rounded.Link,
          title = "Mở liên kết Google Docs / Drive",
          subtitle = "Dán link Google Docs hoặc tệp Word trên Drive để tải và đọc chuẩn PC",
          onClick = {
            onDismiss()
            onOpenGoogleDocLink()
          },
        )
      }

      if (type == DocumentType.SHEET && onOpenGoogleSheetLink != null) {
        SheetActionRow(
          icon = Icons.Rounded.Link,
          title = "Mở liên kết Google Sheet",
          subtitle = "Dán link Google Sheet chia sẻ để tải và mở trực tiếp như Excel PC",
          onClick = {
            onDismiss()
            onOpenGoogleSheetLink()
          },
        )
      }

      SheetActionRow(
        icon = Icons.Rounded.PhoneAndroid,
        title = "Mở tệp $fileExtHint từ thiết bị",
        subtitle = "Chọn tệp tương ứng bằng trình duyệt tệp Android",
        onClick = {
          onDismiss()
          onPickFromDevice()
        },
      )

      SheetActionRow(
        icon = Icons.Rounded.FolderOpen,
        title = "Xem tất cả tệp ${type.labelVi}",
        subtitle = "Lọc trong Google Drive và danh sách trên thiết bị",
        onClick = {
          onDismiss()
          onBrowseCategory()
        },
      )

      Spacer(modifier = Modifier.height(10.dp))
    }
  }
}

@Composable
private fun SheetActionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    color = MaterialTheme.colorScheme.surface,
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorrespondingAppSuggestionSheet(
  suggestion: ExternalAppSuggestion,
  onOpenInEduOffice: () -> Unit,
  onOpenWithApp: (CompatibleExternalApp) -> Unit,
  onOpenSystemChooser: () -> Unit,
  onDismiss: () -> Unit,
) {
  val doc = suggestion.document
  val typeLabel = when (doc.type) {
    DocumentType.DOC -> "Word"
    DocumentType.SHEET -> "Excel"
    DocumentType.SLIDE -> "Powerpoint"
    DocumentType.PDF -> "PDF"
    DocumentType.OTHER -> doc.type.labelVi
  }
  val extHint = ExternalAppResolver.fileExtensionLabel(doc)

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        DocumentTypeBadge(type = doc.type, size = 46.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = doc.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (extHint.isNotBlank()) "$typeLabel • $extHint" else typeLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Text(
        text = "Gợi ý mở bằng ứng dụng tương ứng trên thiết bị hoặc mở trực tiếp bằng trình đọc/soạn thảo của Edu Office:",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Button(
        onClick = onOpenInEduOffice,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("chooser_open_in_edu_office"),
      ) {
        Text("Mở trực tiếp trong Edu Office")
      }

      if (suggestion.compatibleApps.isNotEmpty()) {
        Text(
          text = "Ứng dụng tương ứng trên thiết bị",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.primary,
        )

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(
            items = suggestion.compatibleApps,
            key = { "${it.packageName}/${it.activityName}" },
          ) { app ->
            val iconBitmap = remember(app.packageName, app.activityName) {
              runCatching { app.icon?.toBitmap(width = 72, height = 72)?.asImageBitmap() }.getOrNull()
            }
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onOpenWithApp(app) }
                .testTag("chooser_app_${app.packageName}"),
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              color = MaterialTheme.colorScheme.surface,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (iconBitmap != null) {
                  Image(
                    bitmap = iconBitmap,
                    contentDescription = app.appLabel,
                    modifier = Modifier
                      .size(34.dp)
                      .clip(RoundedCornerShape(8.dp)),
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = app.appLabel,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = app.appLabel,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                  contentDescription = "Mở bằng ${app.appLabel}",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        OutlinedButton(
          onClick = onOpenSystemChooser,
          modifier = Modifier.testTag("chooser_system_picker"),
        ) {
          Text("Trình chọn hệ thống")
        }
        TextButton(onClick = onDismiss) {
          Text("Đóng")
        }
      }
    }
  }
}

@Composable
fun OpenGoogleSheetLinkDialog(
  onDismiss: () -> Unit,
  onConfirmUrl: (String) -> Unit,
) {
  var urlText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.Link,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Mở Excel / Google Sheets từ Drive", style = MaterialTheme.typography.titleLarge)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Dán liên kết Google Sheets (docs.google.com/spreadsheets/d/...) hoặc tệp Excel trên Google Drive (drive.google.com/file/d/...). Hệ thống sẽ tự tách mã tệp, tải an toàn về bộ nhớ đệm và mở chuẩn giao diện Excel PC.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = urlText,
          onValueChange = { urlText = it },
          label = { Text("Đường dẫn Google Sheets / Drive") },
          placeholder = { Text("https://docs.google.com/spreadsheets/d/... hoặc drive.google.com/file/d/...") },
          maxLines = 3,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("google_sheet_link_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmUrl(urlText.trim()) },
        enabled = urlText.trim().isNotEmpty(),
        modifier = Modifier.testTag("google_sheet_link_confirm"),
      ) {
        Text("Mở như Excel PC")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Hủy")
      }
    },
  )
}

@Composable
fun OpenGoogleDocLinkDialog(
  onDismiss: () -> Unit,
  onConfirmUrl: (String) -> Unit,
) {
  var urlText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.Link,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Mở Word / Google Docs từ Drive", style = MaterialTheme.typography.titleLarge)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Dán liên kết Google Docs (docs.google.com/document/d/...) hoặc tệp Word trên Google Drive (drive.google.com/file/d/...). Hệ thống sẽ tự tách mã tệp, tải về bộ nhớ đệm và hiển thị chuẩn Trang in PC hoặc Khớp màn hình.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = urlText,
          onValueChange = { urlText = it },
          label = { Text("Đường dẫn Google Docs / Drive") },
          placeholder = { Text("https://docs.google.com/document/d/... hoặc drive.google.com/file/d/...") },
          maxLines = 3,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("google_doc_link_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmUrl(urlText.trim()) },
        enabled = urlText.trim().isNotEmpty(),
        modifier = Modifier.testTag("google_doc_link_confirm"),
      ) {
        Text("Mở như Word PC")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Hủy")
      }
    },
  )
}
