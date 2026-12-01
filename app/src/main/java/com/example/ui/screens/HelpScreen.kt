package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(
  onBack: () -> Unit,
  onSendFeedback: () -> Unit,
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
              .testTag("help_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
            )
          }
        },
        title = { Text("Gửi phản hồi qua Zalo", style = MaterialTheme.typography.titleLarge) },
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          HelpCard(
            title = "1. Chạm nhanh nhu cầu thực tế",
            body = "Mở tài liệu Word, Excel, Powerpoint hay PDF chuẩn giao diện PC ngay trên điện thoại, bắt link Google Sheet tự động và an tâm bảo mật với quyền Google Drive tối thiểu (drive.file) — đó là Edu Office. Bạn thấy ứng dụng cần thêm tính năng gì hay có điểm nào chưa ưng ý? Gửi phản hồi qua Zalo ngay trong app để cùng tôi hoàn thiện nhé!",
          )
        }
        item {
          HelpCard(
            title = "2. Gợi mở cảm giác đồng hành",
            body = "Edu Office giúp bạn quản lý tệp gọn nhẹ, mở nhanh link Google Sheets/Docs/Drive như bản PC và lưu bản sao ngoại tuyến tiện lợi. Một sản phẩm tốt luôn bắt đầu từ trải nghiệm thật của người dùng — rất mong nhận được góp ý thẳng thắn từ bạn qua Zalo để phiên bản tiếp theo sát nhu cầu của bạn hơn nữa!",
          )
        }
        item {
          HelpCard(
            title = "3. Sắc gọn, dễ chia sẻ lên nhóm/cộng đồng",
            body = "Edu Office — trợ thủ mở file Word, Excel, Powerpoint, PDF, trình chiếu Slide Show đầy đủ hiệu ứng như bản PC và tôn trọng quyền riêng tư với quyền drive.file tối thiểu. Trải nghiệm ngay và cho tôi biết bạn thích điểm nào, cần sửa chỗ nào qua nút Gửi phản hồi qua Zalo nhé — mọi ý kiến của bạn đều vô cùng quý giá!",
          )
        }
        item {
          HelpCard(
            title = "4. Liên hệ hỗ trợ & góp ý trực tiếp qua Zalo",
            body = "Nhấn nút bên dưới để mở thẳng ứng dụng Zalo trên điện thoại và nhắn tin với Admin (0972 344 563).",
          )
        }
        item {
          Spacer(modifier = Modifier.height(6.dp))
          Button(
            onClick = onSendFeedback,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("help_send_feedback_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Gửi phản hồi qua Zalo")
          }
        }
      }
    }
  }
}

@Composable
private fun HelpCard(
  title: String,
  body: String,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall)
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
