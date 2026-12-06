package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.util.MultiLanguageTtsManager
import com.example.data.util.NeuralVoiceCatalog
import com.example.data.util.NeuralVoicePreset
import com.example.data.util.OnlineNeuralTtsClient
import com.example.data.util.TtsLanguageMode
import com.example.data.util.TtsVoiceSourceMode

@Composable
internal fun TtsVoiceSettingsDialog(
  ttsManager: MultiLanguageTtsManager,
  onDismiss: () -> Unit,
) {
  var showAzureSection by remember { mutableStateOf(false) }
  var azureKeyInput by remember(ttsManager.azureSpeechKey) { mutableStateOf(ttsManager.azureSpeechKey) }
  var azureRegionInput by remember(ttsManager.azureSpeechRegion) { mutableStateOf(ttsManager.azureSpeechRegion) }
  var showAzureKeyPlain by remember { mutableStateOf(false) }
  var azureFeedback by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.RecordVoiceOver,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "Cài đặt giọng đọc",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // 1. Voice Source Mode (Auto AI vs Offline Only)
        Text(
          text = "Nguồn giọng đọc",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        TtsVoiceSourceMode.entries.forEach { mode ->
          val selected = ttsManager.voiceSourceMode == mode
          val subtitle = if (mode == TtsVoiceSourceMode.AUTO) {
            "Ưu tiên giọng AI tự nhiên khi có mạng, tự chuyển giọng máy khi ngoại tuyến"
          } else {
            "Luôn dùng giọng máy trên thiết bị, tiết kiệm dung lượng mạng"
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (selected) {
              MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
              MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
              width = if (selected) 1.dp else 0.5.dp,
              color = if (selected) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.outlineVariant
              },
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { ttsManager.updateVoiceSourceMode(mode) }
              .testTag("tts_source_mode_${mode.name.lowercase()}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = selected,
                onClick = { ttsManager.updateVoiceSourceMode(mode) },
              )
              Spacer(modifier = Modifier.width(4.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = mode.labelVi,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = subtitle,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        HorizontalDivider()

        // 2. Language Mode Selector
        Text(
          text = "Chế độ ngôn ngữ",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          TtsLanguageMode.entries.forEach { mode ->
            FilterChip(
              selected = ttsManager.languageMode == mode,
              onClick = { ttsManager.updateLanguageMode(mode) },
              label = {
                Text(
                  text = mode.shortLabelVi,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Medium,
                )
              },
              modifier = Modifier.testTag("tts_lang_mode_${mode.name.lowercase()}"),
            )
          }
        }

        HorizontalDivider()

        // 3. Online Microsoft Neural AI Voices
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "Giọng AI trực tuyến (Microsoft Neural)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
        }

        val aiGroups = listOf(
          "Tiếng Việt" to NeuralVoiceCatalog.forLang("vi"),
          "Tiếng Anh" to NeuralVoiceCatalog.forLang("en"),
          "Tiếng Khmer" to NeuralVoiceCatalog.forLang("km"),
        )
        aiGroups.forEach { (groupTitle, voices) ->
          Text(
            text = groupTitle,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
          )
          voices.forEach { preset ->
            AiVoicePresetRow(
              preset = preset,
              selected = ttsManager.selectedAiVoiceFor(preset.languageKey).id == preset.id,
              isPreviewing = ttsManager.previewingVoiceId == preset.id,
              onSelect = { ttsManager.selectAiVoice(preset) },
              onPreview = { ttsManager.previewAiVoice(preset) },
            )
          }
        }

        HorizontalDivider()

        // 4. Offline Device Fallback Voices
        Text(
          text = "Giọng máy ngoại tuyến dự phòng (${ttsManager.availableVoices.size})",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        if (ttsManager.availableVoices.isEmpty()) {
          Text(
            text = "Chưa có giọng đọc ngoại tuyến cho ngôn ngữ đang chọn. Nhấn \"Cài gói giọng nói\" để tải thêm từ Google.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          ttsManager.availableVoices.take(8).forEach { voiceOption ->
            val isSelected = ttsManager.selectedVoiceId == voiceOption.id
            val isPreviewing = ttsManager.previewingVoiceId == voiceOption.id
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { ttsManager.selectVoice(voiceOption.id) }
                .padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = isSelected,
                onClick = { ttsManager.selectVoice(voiceOption.id) },
              )
              Spacer(modifier = Modifier.width(4.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = voiceOption.displayName,
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = voiceOption.id,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              TextButton(
                onClick = { ttsManager.previewOfflineVoice(voiceOption.id) },
                modifier = Modifier.testTag("tts_preview_offline_${voiceOption.id}"),
              ) {
                Icon(
                  imageVector = if (isPreviewing) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.PlayArrow,
                  contentDescription = "Nghe thử giọng máy",
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                  text = if (isPreviewing) "Đang phát" else "Nghe thử",
                  style = MaterialTheme.typography.labelSmall,
                )
              }
            }
          }
        }

        HorizontalDivider()

        // 5. Collapsible Optional Azure Speech Advanced Config
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { showAzureSection = !showAzureSection }
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .testTag("tts_azure_advanced_toggle"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Key,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
                Column {
                  Text(
                    text = "Cấu hình Azure Speech (Nâng cao)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = if (ttsManager.azureSpeechKey.isNotBlank() && ttsManager.azureSpeechRegion.isNotBlank()) {
                      "Đã cấu hình (${ttsManager.azureSpeechRegion})"
                    } else {
                      "Tùy chọn — bỏ trống vẫn dùng được AI Hoài My"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Icon(
                imageVector = if (showAzureSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (showAzureSection) "Thu gọn" else "Mở rộng",
              )
            }

            AnimatedVisibility(visible = showAzureSection) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = azureKeyInput,
                  onValueChange = {
                    azureKeyInput = it
                    azureFeedback = null
                  },
                  label = { Text("Azure Speech Key (tùy chọn)") },
                  singleLine = true,
                  visualTransformation = if (showAzureKeyPlain) {
                    VisualTransformation.None
                  } else {
                    PasswordVisualTransformation()
                  },
                  trailingIcon = {
                    IconButton(onClick = { showAzureKeyPlain = !showAzureKeyPlain }) {
                      Icon(
                        imageVector = if (showAzureKeyPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showAzureKeyPlain) "Ẩn khóa" else "Hiện khóa",
                      )
                    }
                  },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tts_azure_key_input"),
                )

                OutlinedTextField(
                  value = azureRegionInput,
                  onValueChange = {
                    azureRegionInput = it
                    azureFeedback = null
                  },
                  label = { Text("Region (ví dụ: southeastasia)") },
                  singleLine = true,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tts_azure_region_input"),
                )

                if (azureFeedback != null) {
                  Text(
                    text = azureFeedback!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.End,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  TextButton(
                    onClick = {
                      azureKeyInput = ""
                      azureRegionInput = ""
                      ttsManager.saveAzureConfig("", "")
                      azureFeedback = "Đã xóa cấu hình Azure (dùng mặc định không cần khóa)."
                    },
                    modifier = Modifier.testTag("tts_azure_clear_button"),
                  ) {
                    Text("Xóa")
                  }
                  Spacer(modifier = Modifier.width(6.dp))
                  FilledTonalButton(
                    onClick = {
                      val trimmedRegion = azureRegionInput.trim().lowercase()
                      val trimmedKey = azureKeyInput.trim()
                      if (trimmedKey.isNotEmpty() && !OnlineNeuralTtsClient.isValidAzureRegion(trimmedRegion)) {
                        azureFeedback = "Region không hợp lệ (chỉ dùng chữ thường, số và dấu gạch ngang, ví dụ: southeastasia)."
                      } else {
                        ttsManager.saveAzureConfig(trimmedKey, trimmedRegion)
                        azureFeedback = if (trimmedKey.isEmpty()) {
                          "Đã lưu (dùng mặc định không cần khóa)."
                        } else {
                          "Đã lưu cấu hình Azure Speech."
                        }
                      }
                    },
                    modifier = Modifier.testTag("tts_azure_save_button"),
                  ) {
                    Text("Lưu")
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("tts_settings_done_button"),
      ) {
        Text("Xong")
      }
    },
    dismissButton = {
      TextButton(
        onClick = { ttsManager.openInstallTtsDataSettings() },
        modifier = Modifier.testTag("tts_settings_install_pack_button"),
      ) {
        Text("Cài gói giọng nói")
      }
    },
  )
}

@Composable
private fun AiVoicePresetRow(
  preset: NeuralVoicePreset,
  selected: Boolean,
  isPreviewing: Boolean,
  onSelect: () -> Unit,
  onPreview: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onSelect)
      .padding(vertical = 2.dp)
      .testTag("tts_ai_voice_${preset.id}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(
      selected = selected,
      onClick = onSelect,
    )
    Spacer(modifier = Modifier.width(4.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = preset.displayNameVi,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = preset.id,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    TextButton(
      onClick = onPreview,
      modifier = Modifier.testTag("tts_preview_ai_${preset.id}"),
    ) {
      Icon(
        imageVector = if (isPreviewing) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.PlayArrow,
        contentDescription = "Nghe thử giọng ${preset.shortName}",
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(2.dp))
      Text(
        text = if (isPreviewing) "Đang phát" else "Nghe thử",
        style = MaterialTheme.typography.labelSmall,
      )
    }
  }
}
