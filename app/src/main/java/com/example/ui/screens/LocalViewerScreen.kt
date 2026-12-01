package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DocumentType
import com.example.data.model.OfficeDocument
import com.example.ui.components.DocumentTypeBadge
import com.example.ui.components.formatFileSize
import com.example.ui.editors.ZoomAutoFitBar
import com.example.ui.editors.twoFingerPinchZoom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import com.example.data.util.OfficeXmlCodec
import com.example.data.util.WordParagraph
import com.example.ui.editors.WordTableBlock
import com.example.ui.theme.OfficeFontRegistry

sealed interface LocalContentState {
  data object Loading : LocalContentState
  data class PdfDocumentState(
    val file: File,
    val pageSizes: List<Pair<Int, Int>>,
  ) : LocalContentState
  data class CsvTable(val rows: List<List<String>>) : LocalContentState
  data class SlideDeck(val slides: List<SlideItem>) : LocalContentState
  data class WordDocumentState(val paragraphs: List<WordParagraph>) : LocalContentState
  data class TextContent(val lines: List<String>) : LocalContentState
  data class ExternalOnly(val message: String) : LocalContentState
}

data class SlideItem(
  val title: String,
  val subtitle: String,
  val bullets: List<String>,
)

private class PdfSessionRenderer(private val file: File) {
  private val mutex = Mutex()
  private var pfd: ParcelFileDescriptor? = null
  private var renderer: PdfRenderer? = null
  private var isClosed = false

  suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
    mutex.withLock {
      if (isClosed) return@withLock null
      runCatching {
        if (renderer == null) {
          val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
          pfd = descriptor
          renderer = PdfRenderer(descriptor)
        }
        val activeRenderer = renderer ?: return@withLock null
        if (pageIndex !in 0 until activeRenderer.pageCount) return@withLock null
        activeRenderer.openPage(pageIndex).use { page ->
          val safeW = targetWidthPx.coerceIn(720, 3000)
          val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
          val safeH = (safeW * aspect).roundToInt().coerceIn(200, 4200)
          val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
          bitmap.eraseColor(android.graphics.Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          bitmap
        }
      }.getOrNull()
    }
  }

  fun close() {
    isClosed = true
    runCatching { renderer?.close() }
    runCatching { pfd?.close() }
    renderer = null
    pfd = null
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalViewerScreen(
  docId: String,
  loadDocument: suspend (String) -> OfficeDocument?,
  onBack: () -> Unit,
  onShare: (OfficeDocument) -> Unit,
  onOpenWithSystemApp: (OfficeDocument) -> Unit,
) {
  var document by remember(docId) { mutableStateOf<OfficeDocument?>(null) }
  var contentState by remember(docId) { mutableStateOf<LocalContentState>(LocalContentState.Loading) }
  var zoomScale by remember { mutableFloatStateOf(1.0f) }

  LaunchedEffect(docId) {
    val loaded = loadDocument(docId)
    document = loaded
    contentState = if (loaded == null) {
      LocalContentState.ExternalOnly("Không tìm thấy tệp trong bộ nhớ ứng dụng.")
    } else {
      loadLocalContent(loaded)
    }
  }

  val isPdfState = contentState is LocalContentState.PdfDocumentState
  val maxZoomForContent = if (isPdfState) 4.0f else 2.0f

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
              .testTag("local_viewer_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
            )
          }
        },
        title = {
          Column {
            Text(
              text = document?.title ?: "Đang tải...",
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            document?.let { doc ->
              Text(
                text = "${doc.type.labelVi} • ${formatFileSize(doc.sizeBytes, doc.source, doc.type)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        actions = {
          document?.let { doc ->
            IconButton(
              onClick = { onShare(doc) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share))
            }
            IconButton(
              onClick = { onOpenWithSystemApp(doc) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Mở bằng ứng dụng khác")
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
      BoxWithConstraints(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .twoFingerPinchZoom(currentZoom = zoomScale, maxZoom = maxZoomForContent) { zoomScale = it },
        contentAlignment = Alignment.TopCenter,
      ) {
        val fittedWidth = minOf(maxWidth, 760.dp)
        val adaptivePadding = (14f / zoomScale.coerceAtLeast(1f)).coerceAtLeast(6f).dp
        val density = LocalDensity.current

        when (val state = contentState) {
          LocalContentState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
          }

          is LocalContentState.PdfDocumentState -> {
            val session = remember(state.file.absolutePath) { PdfSessionRenderer(state.file) }
            DisposableEffect(session) {
              onDispose { session.close() }
            }

            // Re-rasterize pages dynamically at crisp DPI when zoom bucket changes; preserves exact vector glyphs without blur or broken fonts.
            var settledZoomBucket by remember { mutableFloatStateOf(1.0f) }
            LaunchedEffect(zoomScale) {
              delay(130)
              settledZoomBucket = ((zoomScale * 4f).roundToInt() / 4f).coerceIn(1.0f, 4.0f)
            }

            val baseRenderWidthPx = with(density) { (fittedWidth - 16.dp).toPx().coerceAtLeast(720f) }
            val targetBitmapWidthPx = (baseRenderWidthPx * settledZoomBucket * 1.25f)
              .roundToInt()
              .coerceIn(960, 3000)

            val bitmapCache = remember(state.file.absolutePath) { mutableStateMapOf<Int, Pair<Int, Bitmap>>() }
            val hScroll = rememberScrollState()
            val pageCardWidth = (fittedWidth - 16.dp) * zoomScale

            LaunchedEffect(zoomScale) {
              if (zoomScale <= 1.02f && hScroll.value != 0) {
                hScroll.scrollTo(0)
              }
            }

            Box(
              modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(hScroll, enabled = zoomScale > 1.02f),
              contentAlignment = Alignment.TopCenter,
            ) {
              LazyColumn(
                modifier = Modifier
                  .width(maxOf(fittedWidth, pageCardWidth + 24.dp))
                  .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                itemsIndexed(state.pageSizes) { index, (origW, origH) ->
                  val aspect = origW.toFloat() / origH.toFloat().coerceAtLeast(1f)
                  val cachedEntry = bitmapCache[index]

                  LaunchedEffect(index, targetBitmapWidthPx) {
                    val existingW = bitmapCache[index]?.first ?: 0
                    val diffRatio = if (existingW == 0) 1f else kotlin.math.abs(existingW - targetBitmapWidthPx).toFloat() / existingW
                    if (existingW == 0 || diffRatio > 0.16f) {
                      val rendered = session.renderPage(index, targetBitmapWidthPx)
                      if (rendered != null) {
                        bitmapCache[index] = targetBitmapWidthPx to rendered
                      }
                    }
                  }

                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    shadowElevation = 2.dp,
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.width(pageCardWidth),
                  ) {
                    Column {
                      if (cachedEntry != null) {
                        Image(
                          bitmap = cachedEntry.second.asImageBitmap(),
                          contentDescription = "Trang PDF ${index + 1}",
                          contentScale = ContentScale.FillWidth,
                          filterQuality = FilterQuality.High,
                          modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect),
                        )
                      } else {
                        Box(
                          modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                            .background(Color.White),
                          contentAlignment = Alignment.Center,
                        ) {
                          CircularProgressIndicator(strokeWidth = 2.dp)
                        }
                      }
                      Text(
                        text = "Trang ${index + 1} / ${state.pageSizes.size} • ${(zoomScale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                          .align(Alignment.End)
                          .padding(horizontal = 12.dp, vertical = 6.dp),
                      )
                    }
                  }
                }
              }
            }
          }

          is LocalContentState.CsvTable -> {
            val vScroll = rememberScrollState()
            val colCount = state.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
            val cellWidth = ((fittedWidth - (adaptivePadding * 2) - 8.dp) / colCount).coerceAtLeast(52.dp)
            Column(
              modifier = Modifier
                .width(fittedWidth)
                .fillMaxSize()
                .padding(horizontal = adaptivePadding, vertical = 12.dp)
                .verticalScroll(vScroll),
            ) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                  state.rows.forEachIndexed { rowIndex, rowCells ->
                    val isHeader = rowIndex == 0
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .background(
                          if (isHeader) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    ) {
                      rowCells.forEach { cell ->
                        Text(
                          text = cell,
                          style = (if (isHeader) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium).copy(
                            fontSize = (13.5f * zoomScale).coerceIn(10f, 22f).sp,
                            lineHeight = (18f * zoomScale).coerceIn(14f, 28f).sp,
                          ),
                          color = if (isHeader) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                          softWrap = true,
                          modifier = Modifier
                            .width(cellWidth)
                            .padding(horizontal = 6.dp),
                        )
                      }
                    }
                    if (rowIndex < state.rows.lastIndex) {
                      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                  }
                }
              }
            }
          }

          is LocalContentState.SlideDeck -> {
            var currentIndex by remember { mutableIntStateOf(0) }
            val slides = state.slides
            val slide = slides.getOrNull(currentIndex)
            Column(
              modifier = Modifier
                .width(fittedWidth)
                .fillMaxSize()
                .padding(horizontal = adaptivePadding, vertical = 14.dp),
              verticalArrangement = Arrangement.SpaceBetween,
            ) {
              if (slide != null) {
                Surface(
                  modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                  shape = RoundedCornerShape(22.dp),
                  color = MaterialTheme.colorScheme.surface,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  shadowElevation = 2.dp,
                ) {
                  Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                      modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(20.dp),
                    ) {
                      Column {
                        Text(
                          text = "SLIDE ${currentIndex + 1} / ${slides.size}",
                          style = MaterialTheme.typography.labelMedium,
                          color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                          text = slide.title,
                          style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = (20f * zoomScale).coerceIn(15f, 30f).sp,
                          ),
                          color = MaterialTheme.colorScheme.onPrimary,
                          softWrap = true,
                        )
                        if (slide.subtitle.isNotBlank()) {
                          Spacer(modifier = Modifier.height(4.dp))
                          Text(
                            text = slide.subtitle,
                            style = MaterialTheme.typography.bodyMedium.copy(
                              fontSize = (14f * zoomScale).coerceIn(11f, 22f).sp,
                            ),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                            softWrap = true,
                          )
                        }
                      }
                    }
                    Column(
                      modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                      verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      slide.bullets.forEach { bullet ->
                        Text(
                          text = bullet,
                          style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = (15.5f * zoomScale).coerceIn(12f, 26f).sp,
                            lineHeight = (22f * zoomScale).coerceIn(16f, 34f).sp,
                          ),
                          color = MaterialTheme.colorScheme.onSurface,
                          softWrap = true,
                        )
                      }
                    }
                  }
                }
              }
              Spacer(modifier = Modifier.height(14.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                OutlinedButton(
                  onClick = { if (currentIndex > 0) currentIndex-- },
                  enabled = currentIndex > 0,
                ) {
                  Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = null)
                  Text("Trang trước")
                }
                Text(
                  text = "${currentIndex + 1} / ${slides.size}",
                  style = MaterialTheme.typography.titleSmall,
                )
                Button(
                  onClick = { if (currentIndex < slides.lastIndex) currentIndex++ },
                  enabled = currentIndex < slides.lastIndex,
                ) {
                  Text("Trang sau")
                  Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
              }
            }
          }

          is LocalContentState.WordDocumentState -> {
            LazyColumn(
              modifier = Modifier
                .width(fittedWidth)
                .fillMaxSize(),
              contentPadding = PaddingValues(horizontal = adaptivePadding, vertical = 14.dp),
            ) {
              item {
                Surface(
                  shape = RoundedCornerShape(18.dp),
                  color = Color.White,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(adaptivePadding + 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    state.paragraphs.forEach { para ->
                      val family = remember(para.fontFamilyName) {
                        OfficeFontRegistry.resolveFontFamily(para.fontFamilyName)
                      }
                      val tbl = para.tableData
                      if (tbl != null) {
                        WordTableBlock(
                          table = tbl,
                          fontFamily = family,
                          baseFontSizeSp = para.fontSizeSp,
                          zoomScale = zoomScale,
                          readOnly = true,
                          isSelected = false,
                        )
                      } else {
                        val sizeSp = (para.fontSizeSp * zoomScale).coerceIn(11f, 32f).sp
                        Text(
                          text = para.text.ifEmpty { " " },
                          style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = family,
                            fontSize = sizeSp,
                            lineHeight = ((para.fontSizeSp * 1.4f) * zoomScale).coerceIn(16f, 42f).sp,
                            fontWeight = if (para.isBold || para.isHeading) FontWeight.Bold else FontWeight.Normal,
                          ),
                          color = if (para.isHeading) MaterialTheme.colorScheme.primary else Color(0xFF0F172A),
                          softWrap = true,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          is LocalContentState.TextContent -> {
            LazyColumn(
              modifier = Modifier
                .width(fittedWidth)
                .fillMaxSize(),
              contentPadding = PaddingValues(horizontal = adaptivePadding, vertical = 14.dp),
            ) {
              item {
                Surface(
                  shape = RoundedCornerShape(18.dp),
                  color = MaterialTheme.colorScheme.surface,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(adaptivePadding + 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    state.lines.forEach { line ->
                      when {
                        line.startsWith("# ") -> Text(
                          text = line.removePrefix("# "),
                          style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = (20f * zoomScale).coerceIn(14f, 32f).sp,
                            lineHeight = (27f * zoomScale).coerceIn(20f, 40f).sp,
                          ),
                          color = MaterialTheme.colorScheme.primary,
                          softWrap = true,
                        )
                        line.startsWith("## ") -> Text(
                          text = line.removePrefix("## "),
                          style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = (17f * zoomScale).coerceIn(13f, 27f).sp,
                            lineHeight = (23f * zoomScale).coerceIn(18f, 34f).sp,
                          ),
                          color = MaterialTheme.colorScheme.onSurface,
                          softWrap = true,
                          modifier = Modifier.padding(top = 6.dp),
                        )
                        else -> Text(
                          text = line,
                          style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = (15f * zoomScale).coerceIn(11f, 26f).sp,
                            lineHeight = (22f * zoomScale).coerceIn(16f, 34f).sp,
                          ),
                          color = MaterialTheme.colorScheme.onSurface,
                          softWrap = true,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          is LocalContentState.ExternalOnly -> {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                document?.let { DocumentTypeBadge(type = it.type, size = 64.dp) }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                  text = document?.title.orEmpty(),
                  style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = state.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(18.dp))
                document?.let { doc ->
                  Button(onClick = { onOpenWithSystemApp(doc) }) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Mở bằng ứng dụng trên máy")
                  }
                }
              }
            }
          }
        }
      }

      if (contentState !is LocalContentState.Loading && contentState !is LocalContentState.ExternalOnly) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isPdfState) "Thu phóng PDF sắc nét" else "Tự động khớp màn hình",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            ZoomAutoFitBar(
              zoomScale = zoomScale,
              accentColor = MaterialTheme.colorScheme.primary,
              onZoomOut = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.75f) },
              onAutoFit = { zoomScale = 1.0f },
              onZoomIn = { zoomScale = (zoomScale + 0.25f).coerceAtMost(maxZoomForContent) },
            )
          }
        }
      }
    }
  }
}

private suspend fun loadLocalContent(doc: OfficeDocument): LocalContentState =
  withContext(Dispatchers.IO) {
    val path = doc.localOfflinePath ?: doc.uriOrUrl
    val file = File(path)
    if (!file.exists()) {
      return@withContext LocalContentState.ExternalOnly(
        "Tệp chưa có bản lưu offline hoặc không thể đọc trực tiếp."
      )
    }

    val lowerName = (doc.title + " " + file.name).lowercase()
    return@withContext when {
      doc.type == DocumentType.PDF || lowerName.endsWith(".pdf") -> {
        inspectPdfMetadata(file)
      }
      lowerName.endsWith(".csv") || lowerName.endsWith(".tsv") ||
        lowerName.endsWith(".xls") || lowerName.endsWith(".xlsx") || lowerName.endsWith(".xlsm") -> {
        val model = OfficeXmlCodec.readSpreadsheetFile(file)
        val nonEmptyRows = model.rows.filter { row -> row.any { it.isNotBlank() } }
        if (nonEmptyRows.isNotEmpty()) {
          LocalContentState.CsvTable(nonEmptyRows)
        } else {
          LocalContentState.ExternalOnly("Bảng tính trống hoặc cần mở bằng ứng dụng bảng tính khác.")
        }
      }
      lowerName.endsWith(".eduppt") || lowerName.endsWith(".ppt") ||
        lowerName.endsWith(".pptx") || lowerName.endsWith(".pps") || lowerName.endsWith(".ppsx") -> {
        val deck = OfficeXmlCodec.readPresentationFile(file)
        if (deck.slides.isNotEmpty()) {
          LocalContentState.SlideDeck(
            deck.slides.map { s -> SlideItem(s.title, s.subtitle, s.bodyLines) }
          )
        } else {
          LocalContentState.ExternalOnly("Bài trình chiếu này cần mở bằng ứng dụng tương thích.")
        }
      }
      lowerName.endsWith(".docx") || lowerName.endsWith(".doc") || lowerName.endsWith(".rtf") -> {
        val parsed = OfficeXmlCodec.readWordFile(file)
        if (parsed.isNotEmpty()) {
          LocalContentState.WordDocumentState(parsed)
        } else {
          LocalContentState.ExternalOnly("Tệp văn bản này cần mở bằng ứng dụng đọc Office tương thích.")
        }
      }
      lowerName.endsWith(".txt") || lowerName.endsWith(".text") ||
        lowerName.endsWith(".md") || lowerName.endsWith(".markdown") ||
        lowerName.endsWith(".log") || doc.mimeType.startsWith("text/") -> {
        val parsed = OfficeXmlCodec.readWordFile(file)
        LocalContentState.WordDocumentState(parsed)
      }
      else -> {
        LocalContentState.ExternalOnly(
          "Định dạng này được hỗ trợ mở nhanh qua ứng dụng văn phòng cài đặt trên thiết bị."
        )
      }
    }
  }

private fun inspectPdfMetadata(file: File): LocalContentState {
  return runCatching {
    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = PdfRenderer(pfd)
    val maxPages = renderer.pageCount.coerceAtMost(80)
    val pageSizes = (0 until maxPages).map { i ->
      renderer.openPage(i).use { page ->
        page.width.coerceAtLeast(100) to page.height.coerceAtLeast(100)
      }
    }
    renderer.close()
    pfd.close()
    if (pageSizes.isEmpty()) {
      LocalContentState.ExternalOnly("Tệp PDF không có trang hiển thị.")
    } else {
      LocalContentState.PdfDocumentState(file = file, pageSizes = pageSizes)
    }
  }.getOrElse {
    LocalContentState.ExternalOnly("Không thể giải mã tệp PDF này.")
  }
}
