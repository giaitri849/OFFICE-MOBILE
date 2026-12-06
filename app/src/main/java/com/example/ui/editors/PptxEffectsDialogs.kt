package com.example.ui.editors

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.Keep
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.util.AnimationGroup
import com.example.data.util.AnimationPresetInfo
import com.example.data.util.PptxAnimEffect
import com.example.data.util.PptxDeckDocument
import com.example.data.util.PptxEffectsCatalog
import com.example.data.util.PptxElement
import com.example.data.util.PptxHtmlRenderer
import com.example.data.util.PptxSlideshowHtmlRenderer
import com.example.ui.components.WebViewSafety
import com.example.ui.theme.SlideOrange
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

private const val PPTX_EDITOR_PREVIEW_URL = "${PptxHtmlRenderer.LOCAL_BASE_URL}editor-preview.html"

@Keep
data class PptxEditorPreviewRequest(
  val mode: String, // "transition" | "animations" | "sound"
  val startIndex: Int = 0,
  val soundPreset: String? = null,
  val nonce: Long = System.nanoTime(),
)

@Keep
private class PptxPreviewJsBridge(
  private val onFinishedCb: () -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onPreviewFinished() {
    mainHandler.post { onFinishedCb() }
  }
}

/**
 * 100% offline 60fps inline stage Preview overlay inside the PowerPoint Editor.
 * Runs the exact Transition or Animation timeline directly on the editor stage without
 * leaving Edit Mode, and auto-closes when playback finishes or when the user taps Stop.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PptxEditorLivePreviewOverlay(
  deck: PptxDeckDocument,
  slideIndex: Int,
  request: PptxEditorPreviewRequest,
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val latestFinished by rememberUpdatedState(onFinished)

  // If device requires native fallback (e.g., after WebView crash), gracefully auto-close after short notice
  if (WebViewSafety.shouldPreferNativeFallback()) {
    LaunchedEffect(request.nonce) {
      kotlinx.coroutines.delay(900)
      latestFinished()
    }
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(Color(0x990F172A))
        .clickable { latestFinished() },
      contentAlignment = Alignment.Center,
    ) {
      Surface(shape = RoundedCornerShape(12.dp), color = Color(0xEE1E293B)) {
        Text(
          text = "Đang chạy xem trước...",
          color = Color.White,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
      }
    }
    return
  }

  val html = remember(deck, slideIndex, request) {
    PptxSlideshowHtmlRenderer.renderEditorPreviewDocument(
      deck = deck,
      slideIndex = slideIndex,
      previewMode = request.mode,
      startEffectIndex = request.startIndex,
      soundPresetOnly = request.soundPreset,
    )
  }
  val htmlRef = remember { AtomicReference(html) }
  htmlRef.set(html)
  val useSoftwareLayer = remember { WebViewSafety.shouldUseSoftwareLayer(context) }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color(0xFF0F172A))
      .testTag("pptx_inline_live_preview_overlay"),
  ) {
    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { ctx ->
        WebView(ctx).apply {
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
          WebViewSafety.configureRendererSafety(this, useSoftwareLayer)
          setBackgroundColor(AndroidColor.parseColor("#0F172A"))
          isHorizontalScrollBarEnabled = false
          isVerticalScrollBarEnabled = false
          overScrollMode = WebView.OVER_SCROLL_NEVER

          settings.apply {
            javaScriptEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            domStorageEnabled = false
            @Suppress("DEPRECATION")
            databaseEnabled = false
            loadsImagesAutomatically = true
          }

          addJavascriptInterface(
            PptxPreviewJsBridge(onFinishedCb = { latestFinished() }),
            "PreviewBridge",
          )

          val cacheRoot = deck.cacheDirPath?.let { File(it).canonicalFile }
          webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun shouldInterceptRequest(
              view: WebView?,
              req: WebResourceRequest?,
            ): WebResourceResponse? {
              val url = req?.url?.toString().orEmpty()
              if (url.startsWith(PPTX_EDITOR_PREVIEW_URL)) {
                return WebResourceResponse(
                  "text/html",
                  "UTF-8",
                  200,
                  "OK",
                  mapOf("Cache-Control" to "no-store"),
                  ByteArrayInputStream(htmlRef.get().toByteArray(Charsets.UTF_8)),
                )
              }
              if (url.startsWith(PptxHtmlRenderer.LOCAL_MEDIA_PREFIX) && cacheRoot != null) {
                val fileName = url.removePrefix(PptxHtmlRenderer.LOCAL_MEDIA_PREFIX).substringBefore('?')
                if (fileName.isNotBlank() && !fileName.contains("..") && !fileName.contains('/')) {
                  val target = runCatching { File(cacheRoot, fileName).canonicalFile }.getOrNull()
                  if (target != null && target.exists() && target.path.startsWith(cacheRoot.path)) {
                    val mime = guessPreviewMediaMime(target.name)
                    return runCatching { WebResourceResponse(mime, null, FileInputStream(target)) }.getOrNull()
                  }
                }
                return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
              }
              if (url == PptxHtmlRenderer.LOCAL_BASE_URL || url.startsWith("data:") || url == "about:blank") {
                return null
              }
              return WebResourceResponse("text/plain", "UTF-8", 403, "Offline Only", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
              WebViewSafety.recordRendererCrash()
              view?.let { WebViewSafety.safeDestroyWebView(it, jsBridgeName = "PreviewBridge", rendererAlreadyGone = true) }
              latestFinished()
              return true
            }
          }

          tag = request.nonce
          loadUrl("$PPTX_EDITOR_PREVIEW_URL?v=${request.nonce}")
        }
      },
      update = { wv ->
        if (wv.tag != request.nonce) {
          wv.tag = request.nonce
          wv.loadUrl("$PPTX_EDITOR_PREVIEW_URL?v=${request.nonce}")
        }
      },
      onRelease = { wv ->
        runCatching { wv.evaluateJavascript("window.stopPreview && window.stopPreview();", null) }
        WebViewSafety.safeDestroyWebView(wv, jsBridgeName = "PreviewBridge", rendererAlreadyGone = false)
      },
    )

    if (request.mode != "sound") {
      Surface(
        onClick = { latestFinished() },
        shape = RoundedCornerShape(20.dp),
        color = Color(0xCC0F172A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 10.dp)
          .testTag("pptx_inline_preview_stop_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Rounded.Stop, contentDescription = "Dừng xem trước", tint = SlideOrange, modifier = Modifier.size(16.dp))
          Text(
            text = if (request.mode == "transition") "Đang xem trước chuyển trang · Chạm để dừng" else "Đang xem trước hoạt họa · Chạm để dừng",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

private fun guessPreviewMediaMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
  "png" -> "image/png"
  "jpg", "jpeg" -> "image/jpeg"
  "webp" -> "image/webp"
  "gif" -> "image/gif"
  "svg" -> "image/svg+xml"
  "mp4", "m4v" -> "video/mp4"
  "mp3" -> "audio/mpeg"
  "wav" -> "audio/wav"
  "m4a", "aac" -> "audio/mp4"
  "ogg" -> "audio/ogg"
  else -> "application/octet-stream"
}

/**
 * PC "Thêm hoạt họa (Add Animation)" Dialog:
 * Appends an additional Entrance / Emphasis / Exit / Motion Path effect onto the same object
 * without overwriting its existing animation chain.
 */
@Composable
fun PptxAddAnimationDialog(
  targetObjectName: String,
  onSelectPreset: (AnimationPresetInfo) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedGroup by remember { mutableStateOf(AnimationGroup.ENTRANCE) }
  val items = remember(selectedGroup) {
    PptxEffectsCatalog.ANIMATIONS.filter { it.group == selectedGroup && !it.isNoneRemover }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text("Thêm hoạt họa (Add Animation)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
          text = "Gắn thêm hiệu ứng nối tiếp cho: $targetObjectName",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(AnimationGroup.entries) { grp ->
            val accent = Color(grp.badgeHex)
            val isSel = selectedGroup == grp
            FilterChip(
              selected = isSel,
              onClick = { selectedGroup = grp },
              label = { Text(grp.labelVi, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = accent,
                selectedLabelColor = Color.White,
              ),
              modifier = Modifier.testTag("pptx_add_anim_grp_${grp.name.lowercase()}"),
            )
          }
        }

        LazyVerticalGrid(
          columns = GridCells.Fixed(2),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp),
        ) {
          items(items, key = { it.id }) { preset ->
            val accent = Color(preset.group.badgeHex)
            Surface(
              onClick = {
                onSelectPreset(preset)
                onDismiss()
              },
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
              modifier = Modifier.testTag("pptx_add_anim_item_${preset.id}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (preset.isCustomPath) {
                  Icon(Icons.Rounded.Draw, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                } else {
                  Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                }
                Text(
                  text = preset.labelVi,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Medium,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

private val DIM_SWATCHES = listOf(
  "#64748B", "#94A3B8", "#3B82F6", "#16A34A", "#F59E0B", "#EA580C", "#DC2626", "#7C3AED", "#1E293B",
)

/**
 * PC "Effect Options & Timing" Dialog (2 Tabs: Hiệu ứng | Thời gian):
 * - Smooth Start (accel), Smooth End (decel), Bounce End, Auto-Reverse
 * - Sound (15 offline presets or device audio via SAF)
 * - After Animation (None / Dim with color / Hide / Hide on Next Click)
 * - Animate Text (All at once / By Word / By Letter)
 * - Start (On Click / With Previous / After Previous), Delay, Duration, Repeat, Trigger
 */
@Composable
fun PptxEffectOptionsTimingDialog(
  effect: PptxAnimEffect,
  objectName: String,
  currentTriggerSpid: String?,
  slideElements: List<PptxElement>,
  onSave: (updated: PptxAnimEffect, targetTriggerSpid: String?) -> Unit,
  onPickDeviceSound: () -> Unit,
  onTestSoundPreset: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var accel by remember(effect) { mutableFloatStateOf(effect.accel.coerceIn(0f, 1f)) }
  var decel by remember(effect) { mutableFloatStateOf(effect.decel.coerceIn(0f, 1f)) }
  var bounceEnd by remember(effect) { mutableFloatStateOf(effect.bounceEnd.coerceIn(0f, 1f)) }
  var autoRev by remember(effect) { mutableStateOf(effect.autoRev) }
  var afterMode by remember(effect) { mutableStateOf(effect.afterEffectMode) }
  var afterColor by remember(effect) { mutableStateOf(effect.afterEffectColorHex ?: "#64748B") }
  var iterateType by remember(effect) { mutableStateOf(effect.iterateType) }
  var soundPreset by remember(effect) { mutableStateOf(effect.soundPreset) }
  var soundMedia by remember(effect) { mutableStateOf(effect.soundMediaFileName) }

  var triggerType by remember(effect) { mutableStateOf(effect.triggerType) }
  var durMs by remember(effect) { mutableIntStateOf(effect.durMs.coerceIn(250, 10000)) }
  var delayMs by remember(effect) { mutableIntStateOf(effect.delayMs.coerceIn(0, 10000)) }
  var repeatCount by remember(effect) { mutableStateOf(effect.repeatCount) }
  var triggerSpid by remember(currentTriggerSpid) { mutableStateOf(currentTriggerSpid) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(
          text = PptxEffectsCatalog.labelForEffect(effect),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "Tùy chọn nâng cao · $objectName",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth()) {
        TabRow(selectedTabIndex = selectedTab) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text("Hiệu ứng", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("pptx_fx_dlg_tab_effect"),
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("Thời gian", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("pptx_fx_dlg_tab_timing"),
          )
        }
        Spacer(Modifier.height(10.dp))

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 370.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (selectedTab == 0) {
            // Smooth Start / Smooth End / Bounce End
            LabeledPercentSlider(
              label = "Bắt đầu mượt (Smooth Start)",
              value = accel,
              onValueChange = { accel = it },
            )
            LabeledPercentSlider(
              label = "Kết thúc mượt (Smooth End)",
              value = decel,
              onValueChange = { decel = it },
            )
            LabeledPercentSlider(
              label = "Nảy cuối (Bounce End)",
              value = bounceEnd,
              onValueChange = { bounceEnd = it },
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Tự động đảo ngược (Auto-Reverse)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Chạy ngược về trạng thái ban đầu sau khi kết thúc", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Switch(
                checked = autoRev,
                onCheckedChange = { autoRev = it },
                modifier = Modifier.testTag("pptx_fx_dlg_autorev_switch"),
              )
            }

            HorizontalDivider()

            // Sound
            Text("Âm thanh đi kèm (Sound)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(PptxEffectsCatalog.SOUND_PRESETS, key = { it.id }) { snd ->
                val isSel = soundMedia.isNullOrBlank() && (soundPreset.orEmpty() == snd.id)
                FilterChip(
                  selected = isSel,
                  onClick = {
                    soundPreset = snd.id.ifEmpty { null }
                    soundMedia = null
                    if (snd.id.isNotEmpty()) onTestSoundPreset(snd.id)
                  },
                  label = { Text(snd.labelVi.substringBefore(" ("), fontSize = 11.sp) },
                )
              }
            }
            OutlinedButton(
              onClick = onPickDeviceSound,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(
                text = if (!soundMedia.isNullOrBlank()) "Đang dùng: $soundMedia (Đổi tệp...)" else "Chọn tệp âm thanh từ máy...",
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            HorizontalDivider()

            // After Animation
            Text("Sau hoạt họa (After Animation)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val afterChoices = listOf(
              null to "Không đổi",
              "dim" to "Làm mờ đổi màu",
              "hide" to "Ẩn ngay sau hoạt họa",
              "hideOnNextClick" to "Ẩn ở lần click kế tiếp",
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(afterChoices) { (mode, lbl) ->
                FilterChip(
                  selected = afterMode == mode,
                  onClick = { afterMode = mode },
                  label = { Text(lbl, fontSize = 11.sp) },
                )
              }
            }
            if (afterMode == "dim") {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DIM_SWATCHES) { hex ->
                  val isSel = afterColor.equals(hex, ignoreCase = true)
                  Box(
                    modifier = Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(parseComposeColor(hex, Color.Gray))
                      .border(if (isSel) 2.5.dp else 1.dp, if (isSel) SlideOrange else Color.White, CircleShape)
                      .clickable { afterColor = hex },
                    contentAlignment = Alignment.Center,
                  ) {
                    if (isSel) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                  }
                }
              }
            }

            HorizontalDivider()

            // Animate Text
            Text("Hoạt họa văn bản (Animate Text)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(null to "Tất cả cùng lúc", "wd" to "Từng từ", "lt" to "Từng ký tự").forEach { (iter, lbl) ->
                FilterChip(
                  selected = iterateType == iter,
                  onClick = { iterateType = iter },
                  label = { Text(lbl, fontSize = 11.sp) },
                )
              }
            }
          } else {
            // TAB 2: TIMING
            Text("Bắt đầu (Start)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf("click" to "Khi nhấp", "with" to "Cùng trước", "after" to "Sau trước").forEach { (id, lbl) ->
                FilterChip(
                  selected = triggerType == id,
                  onClick = { triggerType = id },
                  label = { Text(lbl, fontSize = 11.sp) },
                )
              }
            }

            TimingStepperRow(
              label = "Thời lượng (Duration)",
              valueMs = durMs,
              minMs = 250,
              maxMs = 10000,
              stepMs = 250,
              onChange = { durMs = it },
            )
            TimingStepperRow(
              label = "Độ trễ (Delay)",
              valueMs = delayMs,
              minMs = 0,
              maxMs = 10000,
              stepMs = 250,
              onChange = { delayMs = it },
            )

            HorizontalDivider()

            Text("Lặp lại (Repeat)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val repeats = listOf(
              "1" to "Không (1)",
              "2" to "2 lần",
              "3" to "3 lần",
              "5" to "5 lần",
              "untilNextClick" to "Đến lần click kế",
              "indefinite" to "Đến hết slide",
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(repeats) { (rep, lbl) ->
                FilterChip(
                  selected = repeatCount == rep,
                  onClick = { repeatCount = rep },
                  label = { Text(lbl, fontSize = 11.sp) },
                )
              }
            }

            HorizontalDivider()

            Text("Kích hoạt (Trigger)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Surface(
              onClick = { triggerSpid = null },
              shape = RoundedCornerShape(8.dp),
              color = if (triggerSpid == null) SlideOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, if (triggerSpid == null) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = SlideOrange, modifier = Modifier.size(16.dp))
                Text("Chạy trong Trình tự chính (Main Sequence)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
              }
            }

            if (slideElements.isNotEmpty()) {
              Text("Hoặc bắt đầu khi nhấp vào đối tượng:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
              slideElements.forEach { el ->
                val isSel = triggerSpid == el.spid
                Surface(
                  onClick = { triggerSpid = el.spid },
                  shape = RoundedCornerShape(8.dp),
                  color = if (isSel) Color(0xFF7C3AED).copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, if (isSel) Color(0xFF7C3AED) else MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(15.dp))
                    Text(
                      text = PptxEffectsCatalog.objectDisplayName(el),
                      fontSize = 12.sp,
                      fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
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
        onClick = {
          val updated = effect.copy(
            accel = accel,
            decel = decel,
            bounceEnd = bounceEnd,
            autoRev = autoRev,
            afterEffectMode = afterMode,
            afterEffectColorHex = if (afterMode == "dim") afterColor else null,
            iterateType = iterateType,
            iterateDelayPct = if (iterateType != null) effect.iterateDelayPct.takeIf { it > 0f } ?: 0.12f else 0f,
            soundPreset = soundPreset,
            soundMediaFileName = soundMedia,
            triggerType = triggerType,
            durMs = durMs,
            delayMs = delayMs,
            repeatCount = repeatCount,
          )
          onSave(updated, triggerSpid)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
        modifier = Modifier.testTag("pptx_fx_dlg_save_btn"),
      ) {
        Text("Áp dụng")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}

@Composable
private fun LabeledPercentSlider(
  label: String,
  value: Float,
  onValueChange: (Float) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
      Text("${(value * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SlideOrange)
    }
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = 0f..1f,
      colors = SliderDefaults.colors(thumbColor = SlideOrange, activeTrackColor = SlideOrange),
      modifier = Modifier.height(28.dp),
    )
  }
}

@Composable
private fun TimingStepperRow(
  label: String,
  valueMs: Int,
  minMs: Int,
  maxMs: Int,
  stepMs: Int,
  onChange: (Int) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
        IconButton(
          onClick = { onChange((valueMs - stepMs).coerceAtLeast(minMs)) },
          enabled = valueMs > minMs,
          modifier = Modifier.size(30.dp),
        ) {
          Icon(Icons.Rounded.Remove, contentDescription = "Giảm", modifier = Modifier.size(16.dp))
        }
        Text(
          text = String.format(Locale.US, "%.2fs", valueMs / 1000f),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 8.dp),
        )
        IconButton(
          onClick = { onChange((valueMs + stepMs).coerceAtMost(maxMs)) },
          enabled = valueMs < maxMs,
          modifier = Modifier.size(30.dp),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "Tăng", modifier = Modifier.size(16.dp))
        }
      }
    }
  }
}

/**
 * PC "Kích hoạt (Trigger) -> Khi nhấp vào đối tượng (On Click of)" Dialog.
 */
@Composable
fun PptxTriggerPickerDialog(
  effectLabel: String,
  slideElements: List<PptxElement>,
  currentTriggerSpid: String?,
  onSelectTrigger: (triggerSpid: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text("Kích hoạt (Trigger)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
          text = "Chọn đối tượng kích hoạt cho: $effectLabel",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    text = {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        item {
          val isMain = currentTriggerSpid == null
          Surface(
            onClick = {
              onSelectTrigger(null)
              onDismiss()
            },
            shape = RoundedCornerShape(10.dp),
            color = if (isMain) SlideOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, if (isMain) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("pptx_trigger_main_seq"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = SlideOrange, modifier = Modifier.size(18.dp))
              Text("Chạy theo thứ tự Slide (Main Sequence)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
        items(slideElements, key = { it.spid }) { el ->
          val isSel = currentTriggerSpid == el.spid
          Surface(
            onClick = {
              onSelectTrigger(el.spid)
              onDismiss()
            },
            shape = RoundedCornerShape(10.dp),
            color = if (isSel) Color(0xFF7C3AED).copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, if (isSel) Color(0xFF7C3AED) else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("pptx_trigger_el_${el.spid}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(18.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text("Khi nhấp vào: ${PptxEffectsCatalog.objectDisplayName(el)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("ID #${el.spid}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

/**
 * PC Transition Sound Picker Dialog with 15 offline synthesized sounds + SAF device audio picker.
 */
@Composable
fun PptxTransitionSoundDialog(
  currentSoundPreset: String?,
  currentSoundMedia: String?,
  onSelectPreset: (String?) -> Unit,
  onTestPreset: (String) -> Unit,
  onPickFromDevice: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Âm thanh chuyển trang (Sound)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = {
            onDismiss()
            onPickFromDevice()
          },
          modifier = Modifier.fillMaxWidth().testTag("pptx_tr_sound_pick_device"),
        ) {
          Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = SlideOrange, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (!currentSoundMedia.isNullOrBlank()) "Tệp máy: $currentSoundMedia (Chọn tệp khác...)" else "Chọn âm thanh từ máy (MP3/WAV)...",
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          items(PptxEffectsCatalog.SOUND_PRESETS, key = { it.id }) { snd ->
            val isSel = currentSoundMedia.isNullOrBlank() && currentSoundPreset.orEmpty() == snd.id
            Surface(
              onClick = {
                onSelectPreset(snd.id.ifEmpty { null })
                onDismiss()
              },
              shape = RoundedCornerShape(8.dp),
              color = if (isSel) SlideOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, if (isSel) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().testTag("pptx_tr_sound_item_${snd.id.ifEmpty { "none" }}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = if (isSel) SlideOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = snd.labelVi,
                    fontSize = 12.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSel) SlideOrange else MaterialTheme.colorScheme.onSurface,
                  )
                }
                if (snd.id.isNotEmpty()) {
                  IconButton(
                    onClick = { onTestPreset(snd.id) },
                    modifier = Modifier.size(30.dp),
                  ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Nghe thử", tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

/**
 * Exact mm:ss.ms picker for Transition "Advance Slide -> After" timer.
 */
@Composable
fun PptxTransitionAdvanceTimerDialog(
  initialMs: Int?,
  onConfirm: (Int?) -> Unit,
  onDismiss: () -> Unit,
) {
  val safeInit = (initialMs ?: 3000).coerceIn(250, 3599_750)
  var minutes by remember { mutableIntStateOf(safeInit / 60_000) }
  var seconds by remember { mutableIntStateOf((safeInit % 60_000) / 1000) }
  var centis by remember { mutableIntStateOf((safeInit % 1000) / 10) }

  fun totalMs(): Int = (minutes * 60_000) + (seconds * 1000) + (centis * 10)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = SlideOrange)
        Text("Tự chuyển sau (mm:ss.ms)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        // Digital readout
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, SlideOrange.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(
              text = formatAdvanceTimerMmSsMs(totalMs()),
              fontSize = 24.sp,
              fontWeight = FontWeight.Bold,
              color = SlideOrange,
            )
          }
        }

        // Minutes / Seconds / Centiseconds steppers
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          TimerUnitColumn("Phút", minutes, 0, 59, 1) { minutes = it }
          TimerUnitColumn("Giây", seconds, 0, 59, 1) { seconds = it }
          TimerUnitColumn("1/100s", centis, 0, 75, 25) { centis = it }
        }

        // Quick presets
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          listOf(2000 to "00:02.00", 5000 to "00:05.00", 10000 to "00:10.00").forEach { (ms, lbl) ->
            FilterChip(
              selected = totalMs() == ms,
              onClick = {
                minutes = ms / 60_000
                seconds = (ms % 60_000) / 1000
                centis = (ms % 1000) / 10
              },
              label = { Text(lbl, fontSize = 11.sp) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(totalMs().coerceAtLeast(250))
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = SlideOrange),
        modifier = Modifier.testTag("pptx_tr_timer_confirm_btn"),
      ) {
        Text("Áp dụng")
      }
    },
    dismissButton = {
      Row {
        TextButton(onClick = { onConfirm(null); onDismiss() }) { Text("Tắt tự chuyển", color = Color(0xFFDC2626)) }
        TextButton(onClick = onDismiss) { Text("Hủy") }
      }
    },
  )
}

@Composable
private fun TimerUnitColumn(
  label: String,
  value: Int,
  min: Int,
  max: Int,
  step: Int,
  onChange: (Int) -> Unit,
) {
  Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
    IconButton(
      onClick = { onChange(if (value + step > max) min else value + step) },
      modifier = Modifier.size(34.dp),
    ) {
      Icon(Icons.Rounded.Add, contentDescription = "Tăng $label")
    }
    Text(String.format(Locale.US, "%02d", value), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    IconButton(
      onClick = { onChange(if (value - step < min) max else value - step) },
      modifier = Modifier.size(34.dp),
    ) {
      Icon(Icons.Rounded.Remove, contentDescription = "Giảm $label")
    }
  }
}

internal fun formatAdvanceTimerMmSsMs(ms: Int): String {
  val clamped = ms.coerceAtLeast(0)
  val m = clamped / 60_000
  val s = (clamped % 60_000) / 1000
  val cs = (clamped % 1000) / 10
  return String.format(Locale.US, "%02d:%02d.%02d", m, s, cs)
}
