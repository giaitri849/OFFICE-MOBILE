package com.example.ui.editors

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentSource
import com.example.data.model.OfficeDocument
import com.example.data.util.DocxBookmarkNote
import com.example.data.util.DocxHeadingTocItem
import com.example.data.util.DocxPcDocument
import com.example.data.util.DocxReadingTheme
import com.example.data.util.DocxTableBlock
import com.example.ui.theme.DocBlue
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private const val DOCX_READER_PREFS = "edu_office_docx_reader_prefs"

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
  val context = LocalContext.current
  val isSystemDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val docKey = remember(document?.id, pcDocument.title) {
    document?.id ?: pcDocument.title
  }
  val prefs = remember(context) {
    context.getSharedPreferences(DOCX_READER_PREFS, Context.MODE_PRIVATE)
  }

  var readingTheme by remember(docKey) {
    mutableStateOf(if (isSystemDark) DocxReadingTheme.DARK else DocxReadingTheme.LIGHT)
  }
  var lineSpacingScale by remember(docKey) { mutableFloatStateOf(1.0f) }

  var zoomPercent by remember(pcDocument.title) { mutableIntStateOf(100) }
  var isZooming by remember(pcDocument.title) { mutableStateOf(false) }
  var printDocumentSignal by remember { mutableIntStateOf(0) }

  // Remember & restore last scroll position per document
  val savedScrollY = remember(docKey) { prefs.getInt("scroll_y_$docKey", 0) }

  // Search state
  var showSearchBar by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var searchCurrentMatch by remember { mutableIntStateOf(0) }
  var searchTotalMatches by remember { mutableIntStateOf(0) }
  var searchNextSignal by remember { mutableIntStateOf(0) }
  var searchPrevSignal by remember { mutableIntStateOf(0) }

  // Quick TOC & Theme/Line Spacing bottom sheet
  var showTocSheet by remember { mutableStateOf(false) }
  var showThemeAndSpacingSheet by remember { mutableStateOf(false) }
  var jumpHeadingSignal by remember { mutableStateOf(0 to "") }

  // Text-to-Speech (Vietnamese)
  var ttsInstance by remember { mutableStateOf<TextToSpeech?>(null) }
  var isTtsSpeaking by remember { mutableStateOf(false) }
  var ttsSpeed by remember { mutableFloatStateOf(1.0f) }

  DisposableEffect(context) {
    var engine: TextToSpeech? = null
    engine = TextToSpeech(context) { status ->
      if (status == TextToSpeech.SUCCESS) {
        val viResult = engine?.setLanguage(Locale("vi", "VN"))
        if (viResult == TextToSpeech.LANG_MISSING_DATA || viResult == TextToSpeech.LANG_NOT_SUPPORTED) {
          engine?.setLanguage(Locale.getDefault())
        }
      }
    }
    ttsInstance = engine
    onDispose {
      runCatching {
        engine?.stop()
        engine?.shutdown()
      }
      ttsInstance = null
    }
  }

  fun toggleTtsPlayback() {
    val engine = ttsInstance ?: return
    if (isTtsSpeaking) {
      runCatching { engine.stop() }
      isTtsSpeaking = false
    } else {
      val plainText = pcDocument.extractFullPlainText().trim()
      if (plainText.isEmpty()) {
        Toast.makeText(context, "Không có nội dung văn bản để đọc thành tiếng", Toast.LENGTH_SHORT).show()
        return
      }
      engine.setSpeechRate(ttsSpeed)
      // Speak in chunks of up to 3500 chars to respect Android TTS max utterance length
      val chunks = plainText.chunked(3500)
      chunks.forEachIndexed { idx, chunk ->
        val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        engine.speak(chunk, queueMode, null, "docx_tts_$idx")
      }
      isTtsSpeaking = true
    }
  }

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
              text = readingTheme.labelVi,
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

          // Switch to Editor mode (Pencil button)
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

          // Theme & Line Spacing icon right next to Edit button
          IconButton(
            onClick = { showThemeAndSpacingSheet = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("docx_pc_theme_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Contrast,
              contentDescription = "Nền và giãn dòng",
              tint = if (readingTheme != DocxReadingTheme.LIGHT || lineSpacingScale != 1.0f) {
                DocBlue
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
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
      // Compact Tools Strip: TTS, Print PDF, Copy Text
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {

          FilterChip(
            selected = isTtsSpeaking,
            onClick = { toggleTtsPlayback() },
            label = {
              Text(
                if (isTtsSpeaking) "Dừng đọc (${ttsSpeed}x)" else "Đọc to (${ttsSpeed}x)",
                style = MaterialTheme.typography.labelSmall,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = if (isTtsSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
              )
            },
            modifier = Modifier.testTag("docx_pc_tts_chip"),
          )

          if (isTtsSpeaking) {
            FilterChip(
              selected = false,
              onClick = {
                ttsSpeed = when (ttsSpeed) {
                  0.8f -> 1.0f
                  1.0f -> 1.25f
                  1.25f -> 1.5f
                  else -> 0.8f
                }
                ttsInstance?.setSpeechRate(ttsSpeed)
              },
              label = { Text("Tốc độ ${ttsSpeed}x", style = MaterialTheme.typography.labelSmall) },
              modifier = Modifier.testTag("docx_pc_tts_speed_chip"),
            )
          }

          FilterChip(
            selected = false,
            onClick = { printDocumentSignal += 1 },
            label = { Text("In / Xuất PDF", style = MaterialTheme.typography.labelSmall) },
            leadingIcon = {
              Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(15.dp))
            },
            modifier = Modifier.testTag("docx_pc_print_pdf_chip"),
          )

          FilterChip(
            selected = false,
            onClick = {
              val text = pcDocument.extractFullPlainText()
              val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              clipboard?.setPrimaryClip(ClipData.newPlainText(pcDocument.title, text))
              Toast.makeText(context, "Đã sao chép văn bản vào bộ nhớ tạm", Toast.LENGTH_SHORT).show()
            },
            label = { Text("Sao chép văn bản", style = MaterialTheme.typography.labelSmall) },
            leadingIcon = {
              Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
            },
            modifier = Modifier.testTag("docx_pc_copy_text_chip"),
          )
        }
      }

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

      // Main 100% Offline Word Reflow WebView Stage with translucent pinch-zoom HUD
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
      ) {
        DocxPcWebViewStage(
          doc = pcDocument,
          isDarkTheme = readingTheme == DocxReadingTheme.DARK,
          readingTheme = readingTheme,
          lineSpacingScale = lineSpacingScale,
          initialScrollY = savedScrollY,
          printDocumentSignal = printDocumentSignal,
          zoomInSignal = 0,
          zoomOutSignal = 0,
          resetZoomSignal = 0,
          searchQuery = searchQuery,
          searchNextSignal = searchNextSignal,
          searchPrevSignal = searchPrevSignal,
          jumpHeadingSignal = jumpHeadingSignal,
          modifier = Modifier.fillMaxSize(),
          onZoomChanged = { pct ->
            zoomPercent = pct
          },
          onZoomGestureActive = { active ->
            isZooming = active
          },
          onSearchStatus = { cur, tot ->
            searchCurrentMatch = cur
            searchTotalMatches = tot
          },
          onScrollYChanged = { y ->
            prefs.edit().putInt("scroll_y_$docKey", y).apply()
          },
        )

        androidx.compose.animation.AnimatedVisibility(
          visible = isZooming,
          enter = fadeIn(animationSpec = tween(100)),
          exit = fadeOut(animationSpec = tween(160)),
          modifier = Modifier.align(Alignment.Center),
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.42f),
            modifier = Modifier.testTag("docx_pc_zoom_hud"),
          ) {
            Text(
              text = "${zoomPercent}%",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = Color.White.copy(alpha = 0.92f),
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
          }
        }
      }
    }
  }

  // Reading Themes (Sáng / Giấy vàng Sepia / Ban đêm) & Line Spacing Sheet
  if (showThemeAndSpacingSheet) {
    ModalBottomSheet(onDismissRequest = { showThemeAndSpacingSheet = false }) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Chế độ nền đọc & Giãn dòng",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        Text(
          text = "Màu nền bảo vệ mắt",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DocxReadingTheme.entries.forEach { themeOption ->
            FilterChip(
              selected = readingTheme == themeOption,
              onClick = { readingTheme = themeOption },
              label = { Text(themeOption.labelVi) },
            )
          }
        }

        HorizontalDivider()

        Text(
          text = "Độ giãn dòng (Line Spacing)",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.FormatLineSpacing, contentDescription = null, tint = DocBlue)
          listOf(0.85f to "1.15", 1.0f to "1.35", 1.15f to "1.5", 1.48f to "2.0").forEach { (scale, label) ->
            FilterChip(
              selected = kotlin.math.abs(lineSpacingScale - scale) < 0.05f,
              onClick = { lineSpacingScale = scale },
              label = { Text(label) },
            )
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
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
