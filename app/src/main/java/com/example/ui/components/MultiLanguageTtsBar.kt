package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.util.MultiLanguageTtsManager
import com.example.data.util.TtsLanguageMode

@Composable
fun MultiLanguageTtsBar(
  ttsManager: MultiLanguageTtsManager,
  statusLabel: String? = null,
  onPlayPauseClick: () -> Unit,
  onPreviousClick: () -> Unit,
  onNextClick: () -> Unit,
  onStopAndClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showLanguageDialog by remember { mutableStateOf(false) }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation = 2.dp,
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .testTag("multi_lang_tts_bar"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      // Language & Voice Selector Chip
      FilterChip(
        selected = true,
        onClick = {
          ttsManager.refreshAvailableVoicesForCurrentMode()
          showLanguageDialog = true
        },
        label = {
          val modeText = if (ttsManager.languageMode == TtsLanguageMode.AUTO) {
            "Tự động (${ttsManager.activeLocaleLabel})"
          } else {
            ttsManager.languageMode.shortLabelVi
          }
          Text(
            text = modeText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Rounded.Language,
            contentDescription = "Chọn ngôn ngữ giọng đọc",
            modifier = Modifier.size(16.dp),
          )
        },
        modifier = Modifier.testTag("tts_language_selector_chip"),
      )

      // Previous sentence/page
      IconButton(
        onClick = onPreviousClick,
        modifier = Modifier
          .size(34.dp)
          .testTag("tts_prev_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipPrevious,
          contentDescription = "Đoạn trước",
          modifier = Modifier.size(20.dp),
        )
      }

      // Play / Pause
      IconButton(
        onClick = onPlayPauseClick,
        modifier = Modifier
          .size(36.dp)
          .testTag("tts_play_pause_button"),
      ) {
        Icon(
          imageVector = if (ttsManager.isSpeaking) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription = if (ttsManager.isSpeaking) "Tạm dừng đọc" else "Bắt đầu đọc",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }

      // Next sentence/page
      IconButton(
        onClick = onNextClick,
        modifier = Modifier
          .size(34.dp)
          .testTag("tts_next_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipNext,
          contentDescription = "Đoạn tiếp",
          modifier = Modifier.size(20.dp),
        )
      }

      // Stop playback
      IconButton(
        onClick = { ttsManager.stop() },
        enabled = ttsManager.isSpeaking || ttsManager.isPaused,
        modifier = Modifier
          .size(34.dp)
          .testTag("tts_stop_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Stop,
          contentDescription = "Dừng đọc",
          modifier = Modifier.size(18.dp),
        )
      }

      // Speed Selector Chip (0.75x / 1.0x / 1.25x / 1.5x)
      FilterChip(
        selected = false,
        onClick = { ttsManager.cycleSpeed() },
        label = {
          Text(
            text = "${ttsManager.speechRate}x",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
          )
        },
        modifier = Modifier.testTag("tts_speed_chip"),
      )

      // Optional progress / page status label
      val chunkText = if (ttsManager.totalChunks > 0) {
        "Câu ${ttsManager.currentChunkIndex + 1}/${ttsManager.totalChunks}"
      } else {
        null
      }
      val combinedStatus = listOfNotNull(statusLabel, chunkText).joinToString(" • ")
      if (combinedStatus.isNotBlank()) {
        Text(
          text = combinedStatus,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 4.dp),
        )
      }

      // Close TTS toolbar
      IconButton(
        onClick = onStopAndClose,
        modifier = Modifier
          .size(32.dp)
          .testTag("tts_close_bar_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Đóng thanh đọc văn bản",
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }

  // Language & Native Voice Picker Dialog
  if (showLanguageDialog) {
    AlertDialog(
      onDismissRequest = { showLanguageDialog = false },
      icon = {
        Icon(
          imageVector = Icons.Rounded.RecordVoiceOver,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      title = {
        Text(
          text = "Chọn ngôn ngữ & Giọng đọc bản địa",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Chế độ ngôn ngữ",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
          TtsLanguageMode.entries.forEach { mode ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  ttsManager.updateLanguageMode(mode)
                }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = ttsManager.languageMode == mode,
                onClick = { ttsManager.updateLanguageMode(mode) },
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = mode.labelVi,
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }

          if (ttsManager.availableVoices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Giọng đọc trên thiết bị (${ttsManager.availableVoices.size})",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.SemiBold,
            )
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 170.dp),
            ) {
              items(ttsManager.availableVoices, key = { it.id }) { voiceOption ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { ttsManager.selectVoice(voiceOption.id) }
                    .padding(vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  RadioButton(
                    selected = ttsManager.selectedVoiceId == voiceOption.id,
                    onClick = { ttsManager.selectVoice(voiceOption.id) },
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Column {
                    Text(
                      text = voiceOption.displayName,
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.Medium,
                    )
                    Text(
                      text = voiceOption.id,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(onClick = { showLanguageDialog = false }) {
          Text("Xong")
        }
      },
      dismissButton = {
        TextButton(onClick = { ttsManager.openInstallTtsDataSettings() }) {
          Text("Cài gói giọng nói")
        }
      },
    )
  }

  // Missing Native Voice Data Alert Dialog (e.g. Khmer km-KH or English voice pack not yet downloaded)
  MultiLanguageTtsMissingVoiceDialog(ttsManager = ttsManager)
}

@Composable
fun MultiLanguageTtsMissingVoiceDialog(
  ttsManager: MultiLanguageTtsManager,
) {
  val missingMode = ttsManager.missingLanguageAlert ?: return
  val langDisplay = when (missingMode) {
    TtsLanguageMode.KM -> "Tiếng Khmer (Campuchia)"
    TtsLanguageMode.EN -> "Tiếng Anh"
    TtsLanguageMode.VI -> "Tiếng Việt"
    TtsLanguageMode.AUTO -> "Tiếng Khmer (hoặc Tiếng Anh)"
  }

  AlertDialog(
    onDismissRequest = { ttsManager.dismissMissingLanguageAlert() },
    icon = {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "Cần tải gói giọng đọc $langDisplay",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Text(
        text = "Thiết bị chưa cài gói giọng đọc bản địa cho $langDisplay. Nhấn nút bên dưới để mở Cài đặt giọng nói Google và tải miễn phí (chỉ cần tải 1 lần, dùng mãi ngoại tuyến).",
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(
        onClick = { ttsManager.openInstallTtsDataSettings() },
        modifier = Modifier.testTag("tts_install_voice_pack_button"),
      ) {
        Text("Tải gói giọng đọc")
      }
    },
    dismissButton = {
      TextButton(onClick = { ttsManager.dismissMissingLanguageAlert() }) {
        Text("Đóng")
      }
    },
  )
}
