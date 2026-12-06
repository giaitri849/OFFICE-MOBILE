package com.example.ui.editors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.util.EmuMetrics
import com.example.data.util.PptxBackground
import com.example.data.util.PptxChartData
import com.example.data.util.PptxDeckDocument
import com.example.data.util.PptxElement
import com.example.data.util.PptxFill
import com.example.data.util.PptxImageElement
import com.example.data.util.PptxParagraph
import com.example.data.util.PptxShapeElement
import com.example.data.util.PptxSlidePage
import com.example.data.util.PptxSlideTimeline
import com.example.data.util.PptxTableElement
import com.example.ui.theme.SlideOrange
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun parseComposeColor(hex: String?, fallback: Color = Color(0xFF1F2937)): Color {
  if (hex.isNullOrBlank()) return fallback
  return runCatching {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLong(16)
    when (clean.length) {
      6 -> Color((0xFF000000L or parsed).toInt())
      8 -> Color(parsed.toInt())
      else -> fallback
    }
  }.getOrDefault(fallback)
}

/**
 * Interactive PC-grade PowerPoint Slide Canvas:
 * - Exact 16:9 / 4:3 coordinate mapping (EMU -> scaled stage px)
 * - Tap to select, tap empty background to deselect
 * - Drag to move with Smart Alignment Snap Guides (center X/Y and sibling edges)
 * - 8 resize handles + top rotation handle on the selected element
 * - Double-tap to edit text, table cells, or chart data directly
 * - Optional Gridlines, Center Guides, and 50%..200% Zoom
 */
@Composable
fun PptxInteractiveSlideStage(
  deck: PptxDeckDocument,
  slide: PptxSlidePage,
  selectedSpid: String?,
  zoomFactor: Float,
  showGridlines: Boolean,
  showGuides: Boolean,
  onSelectElement: (String?) -> Unit,
  onDoubleTapElement: (PptxElement) -> Unit,
  onTransformElement: (spid: String, xEmu: Long, yEmu: Long, cxEmu: Long, cyEmu: Long, rotDeg: Float) -> Unit,
  onCommitTransform: () -> Unit,
  modifier: Modifier = Modifier,
  showAnimBadges: Boolean = false,
  showMotionPaths: Boolean = false,
  isDrawingCustomPath: Boolean = false,
  onFinishCustomPath: (ooxmlPath: String) -> Unit = {},
  onCancelCustomPath: () -> Unit = {},
  onClickAnimBadge: (spid: String) -> Unit = {},
) {
  val density = LocalDensity.current
  val hScroll = rememberScrollState()
  val vScroll = rememberScrollState()

  var snapLineXFrac by remember { mutableStateOf<Float?>(null) }
  var snapLineYFrac by remember { mutableStateOf<Float?>(null) }
  val animBadgesBySpid = remember(slide.timeline, showAnimBadges) {
    if (showAnimBadges) PptxSlideTimeline.computeOrderBadgesBySpid(slide.timeline) else emptyMap()
  }
  val customPathPoints = remember(isDrawingCustomPath) { mutableStateListOf<Offset>() }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surfaceContainerHighest)
      .testTag("pptx_interactive_stage"),
    contentAlignment = Alignment.Center,
  ) {
    val availW = (maxWidth - 20.dp).coerceAtLeast(180.dp)
    val availH = (maxHeight - 20.dp).coerceAtLeast(120.dp)
    val aspect = deck.aspectRatio

    val baseFitW = if (availW / availH > aspect) availH * aspect else availW
    val baseFitH = baseFitW / aspect

    val stageW = baseFitW * zoomFactor.coerceIn(0.5f, 2.0f)
    val stageH = baseFitH * zoomFactor.coerceIn(0.5f, 2.0f)
    val stageWPx = with(density) { stageW.toPx() }.coerceAtLeast(1f)
    val stageHPx = with(density) { stageH.toPx() }.coerceAtLeast(1f)
    val emuToStageX = stageWPx / deck.slideWidthEmu.toFloat().coerceAtLeast(1f)
    val emuToStageY = stageHPx / deck.slideHeightEmu.toFloat().coerceAtLeast(1f)
    val textScale = stageWPx / deck.canvasWidthPx.toFloat().coerceAtLeast(1f)

    Box(
      modifier = Modifier
        .fillMaxSize()
        .horizontalScroll(hScroll)
        .verticalScroll(vScroll)
        .padding(10.dp),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier = Modifier
          .size(stageW, stageH)
          .shadow(8.dp, RoundedCornerShape(4.dp))
          .clip(RoundedCornerShape(4.dp))
          .pointerInput(slide.slideNumber) {
            detectTapGestures(onTap = { onSelectElement(null) })
          },
      ) {
        // 1. Slide Background
        SlideBackgroundLayer(
          background = slide.background,
          cacheDirPath = deck.cacheDirPath,
          modifier = Modifier.fillMaxSize(),
        )

        // 2. Optional Gridlines & Guides
        if (showGridlines || showGuides) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            if (showGridlines) {
              val cols = 16
              val rows = 9
              val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)
              for (i in 1 until cols) {
                val x = size.width * i / cols
                drawLine(Color(0x3364748B), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f, pathEffect = dash)
              }
              for (j in 1 until rows) {
                val y = size.height * j / rows
                drawLine(Color(0x3364748B), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f, pathEffect = dash)
              }
            }
            if (showGuides) {
              val guideDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
              drawLine(Color(0x99D24726), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = 1.5f, pathEffect = guideDash)
              drawLine(Color(0x99D24726), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 1.5f, pathEffect = guideDash)
            }
          }
        }

        // 3. Elements Layer
        val currentSlide by rememberUpdatedState(slide)
        slide.elements.forEach { element ->
          val isSelected = element.spid.isNotBlank() && element.spid == selectedSpid
          val leftPx = element.xEmu * emuToStageX
          val topPx = element.yEmu * emuToStageY
          val wPx = (element.cxEmu * emuToStageX).coerceAtLeast(18f)
          val hPx = (element.cyEmu * emuToStageY).coerceAtLeast(14f)

          val elState by rememberUpdatedState(element)

          Box(
            modifier = Modifier
              .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
              .size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
              .rotate(element.rotationDeg)
              .pointerInput(element.spid, emuToStageX, emuToStageY) {
                detectTapGestures(
                  onTap = { onSelectElement(elState.spid) },
                  onDoubleTap = {
                    onSelectElement(elState.spid)
                    onDoubleTapElement(elState)
                  },
                )
              }
              .pointerInput(element.spid, emuToStageX, emuToStageY) {
                var dragStartX = 0L
                var dragStartY = 0L
                var accumDx = 0f
                var accumDy = 0f
                detectDragGestures(
                  onDragStart = {
                    onSelectElement(elState.spid)
                    dragStartX = elState.xEmu
                    dragStartY = elState.yEmu
                    accumDx = 0f
                    accumDy = 0f
                  },
                  onDragEnd = {
                    snapLineXFrac = null
                    snapLineYFrac = null
                    onCommitTransform()
                  },
                  onDragCancel = {
                    snapLineXFrac = null
                    snapLineYFrac = null
                  },
                  onDrag = { change, dragAmount ->
                    change.consume()
                    accumDx += dragAmount.x
                    accumDy += dragAmount.y
                    var nx = dragStartX + (accumDx / emuToStageX).toLong()
                    var ny = dragStartY + (accumDy / emuToStageY).toLong()

                    // Smart Snap Guides to slide center and sibling edges
                    val snapThresholdX = (deck.slideWidthEmu * 0.014).toLong()
                    val snapThresholdY = (deck.slideHeightEmu * 0.018).toLong()
                    val centerX = deck.slideWidthEmu / 2L
                    val centerY = deck.slideHeightEmu / 2L
                    var sx: Float? = null
                    var sy: Float? = null

                    if (abs((nx + elState.cxEmu / 2L) - centerX) < snapThresholdX) {
                      nx = centerX - elState.cxEmu / 2L
                      sx = 0.5f
                    } else {
                      for (other in currentSlide.elements) {
                        if (other.spid == elState.spid) continue
                        if (abs(nx - other.xEmu) < snapThresholdX) {
                          nx = other.xEmu
                          sx = other.xEmu.toFloat() / deck.slideWidthEmu.toFloat()
                          break
                        }
                      }
                    }

                    if (abs((ny + elState.cyEmu / 2L) - centerY) < snapThresholdY) {
                      ny = centerY - elState.cyEmu / 2L
                      sy = 0.5f
                    } else {
                      for (other in currentSlide.elements) {
                        if (other.spid == elState.spid) continue
                        if (abs(ny - other.yEmu) < snapThresholdY) {
                          ny = other.yEmu
                          sy = other.yEmu.toFloat() / deck.slideHeightEmu.toFloat()
                          break
                        }
                      }
                    }

                    snapLineXFrac = sx
                    snapLineYFrac = sy
                    onTransformElement(elState.spid, nx, ny, elState.cxEmu, elState.cyEmu, elState.rotationDeg)
                  },
                )
              },
          ) {
            SlideElementContent(
              element = element,
              deck = deck,
              textScale = textScale,
            )

            // Selection Border + 8 Resize Handles + Rotation Knob
            if (isSelected) {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .border(2.dp, SlideOrange, RoundedCornerShape(2.dp)),
              )

              val handleSize = 11.dp
              val halfHandle = 5.5.dp
              val handleSpecs = listOf(
                Triple(Alignment.TopStart, -1, -1),
                Triple(Alignment.TopCenter, 0, -1),
                Triple(Alignment.TopEnd, 1, -1),
                Triple(Alignment.CenterStart, -1, 0),
                Triple(Alignment.CenterEnd, 1, 0),
                Triple(Alignment.BottomStart, -1, 1),
                Triple(Alignment.BottomCenter, 0, 1),
                Triple(Alignment.BottomEnd, 1, 1),
              )
              handleSpecs.forEach { (align, dirX, dirY) ->
                Box(
                  modifier = Modifier
                    .align(align)
                    .offset(x = halfHandle * dirX, y = halfHandle * dirY)
                    .size(handleSize)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.8.dp, SlideOrange, CircleShape)
                    .pointerInput(element.spid, dirX, dirY, emuToStageX, emuToStageY) {
                      var sX = 0L; var sY = 0L; var sW = 0L; var sH = 0L
                      var aDx = 0f; var aDy = 0f
                      detectDragGestures(
                        onDragStart = {
                          sX = elState.xEmu; sY = elState.yEmu; sW = elState.cxEmu; sH = elState.cyEmu
                          aDx = 0f; aDy = 0f
                        },
                        onDragEnd = { onCommitTransform() },
                        onDrag = { change, drag ->
                          change.consume()
                          aDx += drag.x
                          aDy += drag.y
                          val dEmuX = (aDx / emuToStageX).toLong()
                          val dEmuY = (aDy / emuToStageY).toLong()
                          val minW = (deck.slideWidthEmu * 0.04).toLong()
                          val minH = (deck.slideHeightEmu * 0.04).toLong()
                          var nx = sX; var ny = sY; var nw = sW; var nh = sH
                          if (dirX < 0) {
                            nw = (sW - dEmuX).coerceAtLeast(minW)
                            nx = sX + (sW - nw)
                          } else if (dirX > 0) {
                            nw = (sW + dEmuX).coerceAtLeast(minW)
                          }
                          if (dirY < 0) {
                            nh = (sH - dEmuY).coerceAtLeast(minH)
                            ny = sY + (sH - nh)
                          } else if (dirY > 0) {
                            nh = (sH + dEmuY).coerceAtLeast(minH)
                          }
                          onTransformElement(elState.spid, nx, ny, nw, nh, elState.rotationDeg)
                        },
                      )
                    },
                )
              }

              // Top Rotation Handle
              Box(
                modifier = Modifier
                  .align(Alignment.TopCenter)
                  .offset(y = (-24).dp)
                  .size(20.dp)
                  .clip(CircleShape)
                  .background(SlideOrange)
                  .border(1.5.dp, Color.White, CircleShape)
                  .pointerInput(element.spid) {
                    var startRot by mutableFloatStateOf(0f)
                    var totalDx = 0f
                    detectDragGestures(
                      onDragStart = {
                        startRot = elState.rotationDeg
                        totalDx = 0f
                      },
                      onDragEnd = { onCommitTransform() },
                      onDrag = { change, drag ->
                        change.consume()
                        totalDx += drag.x
                        val newRot = ((startRot + totalDx * 0.7f) % 360f + 360f) % 360f
                        val snappedRot = if (abs(newRot) < 4f || abs(newRot - 360f) < 4f) 0f
                        else if (abs(newRot - 90f) < 4f) 90f
                        else if (abs(newRot - 180f) < 4f) 180f
                        else if (abs(newRot - 270f) < 4f) 270f
                        else newRot
                        onTransformElement(elState.spid, elState.xEmu, elState.yEmu, elState.cxEmu, elState.cyEmu, snappedRot)
                      },
                    )
                  },
                contentAlignment = Alignment.Center,
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Xoay đối tượng", tint = Color.White, modifier = Modifier.size(13.dp))
              }
            }
          }
        }

        // 4. Header / Footer / Slide Number overlay
        if (slide.headerText.isNotBlank()) {
          Text(
            text = slide.headerText,
            fontSize = (11f * textScale).coerceIn(6f, 16f).sp,
            color = Color(0xFF64748B),
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
          )
        }
        if (slide.footerText.isNotBlank() || slide.showSlideNumber) {
          Row(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = slide.footerText,
              fontSize = (11f * textScale).coerceIn(6f, 16f).sp,
              color = Color(0xFF64748B),
              maxLines = 1,
            )
            if (slide.showSlideNumber) {
              Text(
                text = slide.slideNumber.toString(),
                fontSize = (11f * textScale).coerceIn(6f, 16f).sp,
                color = Color(0xFF64748B),
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }

        // 5. Smart Snap Guides overlay while dragging
        if (snapLineXFrac != null || snapLineYFrac != null) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val snapColor = Color(0xFFEC4899)
            snapLineXFrac?.let { fx ->
              val x = size.width * fx
              drawLine(snapColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
            }
            snapLineYFrac?.let { fy ->
              val y = size.height * fy
              drawLine(snapColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
            }
          }
        }

        // 6. Motion Paths Visual Preview Overlay (Dashed line + Green start arrow + Red end arrow)
        if (showMotionPaths) {
          val pathEffects = remember(slide.timeline) {
            (slide.timeline.flattenedMainEffects() +
              slide.timeline.triggers.flatMap { t -> t.steps.flatMap { it.effects } })
              .filter { it.presetClass == "path" && !it.motionPath.isNullOrBlank() }
          }
          if (pathEffects.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
              val elemById = slide.elements.associateBy { it.spid }
              for (fx in pathEffects) {
                val el = elemById[fx.spid] ?: continue
                val cx = (el.xEmu + el.cxEmu / 2L) * emuToStageX
                val cy = (el.yEmu + el.cyEmu / 2L) * emuToStageY
                val pts = sampleOoxmlMotionPathPx(fx.motionPath!!, cx, cy, size.width, size.height)
                if (pts.size >= 2) {
                  val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                  }
                  val isSel = fx.spid == selectedSpid
                  drawPath(
                    path = path,
                    color = if (isSel) Color(0xFF7C3AED) else Color(0xAA7C3AED),
                    style = Stroke(width = if (isSel) 3f else 2f, pathEffect = dash, cap = StrokeCap.Round),
                  )
                  drawMotionArrowMarker(pts[0], pts[1], Color(0xFF16A34A))
                  drawMotionArrowMarker(pts[pts.lastIndex - 1], pts.last(), Color(0xFFDC2626))
                }
              }
            }
          }
        }

        // 7. Edit-Mode-Only Animation Order Badges (1, 2, 3..., ⚡) beside animated objects
        if (showAnimBadges && animBadgesBySpid.isNotEmpty()) {
          slide.elements.forEach { el ->
            val badges = animBadgesBySpid[el.spid] ?: return@forEach
            val bx = (el.xEmu * emuToStageX - 6f).coerceIn(2f, (stageWPx - 26f).coerceAtLeast(2f))
            val by = (el.yEmu * emuToStageY - 10f).coerceIn(2f, (stageHPx - 22f).coerceAtLeast(2f))
            Row(
              modifier = Modifier
                .offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                .clickable { onClickAnimBadge(el.spid) }
                .testTag("pptx_anim_badge_${el.spid}"),
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              badges.take(4).forEach { badge ->
                val isTrig = badge == "⚡"
                Surface(
                  shape = RoundedCornerShape(5.dp),
                  color = if (isTrig) Color(0xFF7C3AED) else SlideOrange,
                  border = BorderStroke(1.dp, Color.White),
                  shadowElevation = 2.dp,
                ) {
                  Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                  )
                }
              }
            }
          }
        }

        // 8. Interactive Finger-Drawn Custom Motion Path Overlay
        if (isDrawingCustomPath) {
          val latestFinish by rememberUpdatedState(onFinishCustomPath)
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Color(0x227C3AED))
              .pointerInput(stageWPx, stageHPx) {
                detectDragGestures(
                  onDragStart = { start ->
                    customPathPoints.clear()
                    customPathPoints.add(start)
                  },
                  onDrag = { change, _ ->
                    change.consume()
                    val pos = change.position
                    val prev = customPathPoints.lastOrNull()
                    if (prev == null || hypot(pos.x - prev.x, pos.y - prev.y) >= 8f) {
                      customPathPoints.add(pos)
                    }
                  },
                  onDragEnd = {
                    val ooxml = buildOoxmlPathFromStagePoints(customPathPoints, stageWPx, stageHPx)
                    customPathPoints.clear()
                    if (ooxml != null) latestFinish(ooxml)
                  },
                  onDragCancel = { customPathPoints.clear() },
                )
              }
              .testTag("pptx_custom_path_draw_canvas"),
          ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              if (customPathPoints.size >= 2) {
                val p = Path().apply {
                  moveTo(customPathPoints.first().x, customPathPoints.first().y)
                  for (i in 1 until customPathPoints.size) lineTo(customPathPoints[i].x, customPathPoints[i].y)
                }
                drawPath(
                  path = p,
                  color = Color(0xFF7C3AED),
                  style = Stroke(
                    width = 3.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                    cap = StrokeCap.Round,
                  ),
                )
                drawMotionArrowMarker(customPathPoints[0], customPathPoints[1], Color(0xFF16A34A))
                drawMotionArrowMarker(customPathPoints[customPathPoints.lastIndex - 1], customPathPoints.last(), Color(0xFFDC2626))
              }
            }

            Surface(
              shape = RoundedCornerShape(18.dp),
              color = Color(0xDD4C1D95),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
              modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Rounded.Draw, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text(
                  text = "Vẽ đường chuyển động bằng ngón tay · Thả tay để xong",
                  color = Color.White,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                )
                Surface(
                  onClick = onCancelCustomPath,
                  shape = CircleShape,
                  color = Color(0xFFDC2626),
                  modifier = Modifier.size(20.dp).testTag("pptx_custom_path_cancel_btn"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = "Hủy vẽ", tint = Color.White, modifier = Modifier.size(12.dp))
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun DrawScope.drawMotionArrowMarker(from: Offset, to: Offset, color: Color) {
  val angle = atan2(to.y - from.y, to.x - from.x)
  val r = 9f
  val tip = Offset(to.x + cos(angle) * 3f, to.y + sin(angle) * 3f)
  val left = Offset(tip.x - r * cos(angle - 0.55f), tip.y - r * sin(angle - 0.55f))
  val right = Offset(tip.x - r * cos(angle + 0.55f), tip.y - r * sin(angle + 0.55f))
  val tri = Path().apply {
    moveTo(tip.x, tip.y)
    lineTo(left.x, left.y)
    lineTo(right.x, right.y)
    close()
  }
  drawPath(tri, color = color)
}

private fun sampleOoxmlMotionPathPx(
  ooxmlPath: String,
  originX: Float,
  originY: Float,
  stageW: Float,
  stageH: Float,
): List<Offset> {
  val tokens = ooxmlPath.trim().split(Regex("\\s+"))
  val pts = mutableListOf<Offset>()
  var i = 0
  var curX = 0f
  var curY = 0f
  var startX = 0f
  var startY = 0f
  fun pt(nx: Float, ny: Float) = Offset(originX + nx * stageW, originY + ny * stageH)
  while (i < tokens.size) {
    when (tokens[i]) {
      "M", "m" -> {
        val x = tokens.getOrNull(i + 1)?.toFloatOrNull() ?: 0f
        val y = tokens.getOrNull(i + 2)?.toFloatOrNull() ?: 0f
        curX = x; curY = y; startX = x; startY = y
        pts.add(pt(curX, curY))
        i += 3
      }
      "L", "l" -> {
        val x = tokens.getOrNull(i + 1)?.toFloatOrNull() ?: curX
        val y = tokens.getOrNull(i + 2)?.toFloatOrNull() ?: curY
        curX = x; curY = y
        pts.add(pt(curX, curY))
        i += 3
      }
      "C", "c" -> {
        val x1 = tokens.getOrNull(i + 1)?.toFloatOrNull() ?: curX
        val y1 = tokens.getOrNull(i + 2)?.toFloatOrNull() ?: curY
        val x2 = tokens.getOrNull(i + 3)?.toFloatOrNull() ?: curX
        val y2 = tokens.getOrNull(i + 4)?.toFloatOrNull() ?: curY
        val x3 = tokens.getOrNull(i + 5)?.toFloatOrNull() ?: curX
        val y3 = tokens.getOrNull(i + 6)?.toFloatOrNull() ?: curY
        val x0 = curX; val y0 = curY
        for (s in 1..10) {
          val t = s / 10f
          val mt = 1f - t
          val bx = mt * mt * mt * x0 + 3 * mt * mt * t * x1 + 3 * mt * t * t * x2 + t * t * t * x3
          val by = mt * mt * mt * y0 + 3 * mt * mt * t * y1 + 3 * mt * t * t * y2 + t * t * t * y3
          pts.add(pt(bx, by))
        }
        curX = x3; curY = y3
        i += 7
      }
      "Z", "z" -> {
        pts.add(pt(startX, startY))
        curX = startX; curY = startY
        i += 1
      }
      else -> i += 1
    }
  }
  return pts
}

private fun buildOoxmlPathFromStagePoints(
  points: List<Offset>,
  stageW: Float,
  stageH: Float,
): String? {
  if (points.size < 2 || stageW <= 1f || stageH <= 1f) return null
  val origin = points.first()
  // Decimate to at most 28 points for clean, lightweight OOXML path
  val step = (points.size / 26).coerceAtLeast(1)
  val sampled = mutableListOf<Offset>()
  var idx = 0
  while (idx < points.size) {
    sampled.add(points[idx])
    idx += step
  }
  if (sampled.last() != points.last()) sampled.add(points.last())
  val sb = StringBuilder("M 0 0")
  for (i in 1 until sampled.size) {
    val dx = ((sampled[i].x - origin.x) / stageW).coerceIn(-0.95f, 0.95f)
    val dy = ((sampled[i].y - origin.y) / stageH).coerceIn(-0.95f, 0.95f)
    sb.append(String.format(Locale.US, " L %.4f %.4f", dx, dy))
  }
  sb.append(" E")
  return sb.toString()
}

@Composable
fun SlideBackgroundLayer(
  background: PptxBackground,
  cacheDirPath: String?,
  modifier: Modifier = Modifier,
) {
  when (background) {
    is PptxBackground.Solid -> {
      Box(modifier = modifier.background(parseComposeColor(background.hexColor, Color.White)))
    }
    is PptxBackground.Gradient -> {
      val colors = background.stops.map { parseComposeColor(it.hexColor, Color.White) }
        .ifEmpty { listOf(Color.White, Color(0xFFE2E8F0)) }
      val safeColors = if (colors.size == 1) listOf(colors.first(), colors.first()) else colors
      Box(modifier = modifier.background(Brush.linearGradient(safeColors)))
    }
    is PptxBackground.Image -> {
      val imgFile = remember(cacheDirPath, background.mediaFileName) {
        cacheDirPath?.let { File(it, background.mediaFileName) }
      }
      Box(modifier = modifier.background(parseComposeColor(background.fallbackHex, Color.White))) {
        if (imgFile != null && imgFile.exists()) {
          AsyncImage(
            model = imgFile,
            contentDescription = "Hình nền slide",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}

@Composable
private fun SlideElementContent(
  element: PptxElement,
  deck: PptxDeckDocument,
  textScale: Float,
) {
  when (element) {
    is PptxShapeElement -> {
      if (element.chartData != null) {
        NativeChartPreview(chart = element.chartData, modifier = Modifier.fillMaxSize())
      } else {
        Box(modifier = Modifier.fillMaxSize()) {
          ShapeVectorCanvas(element = element, modifier = Modifier.fillMaxSize())
          if (element.paragraphs.isNotEmpty()) {
            val vAlign = when (element.verticalAlign) {
              "middle" -> Arrangement.Center
              "bottom" -> Arrangement.Bottom
              else -> Arrangement.Top
            }
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = (6f * textScale).coerceIn(2f, 10f).dp, vertical = (4f * textScale).coerceIn(1f, 8f).dp),
              verticalArrangement = vAlign,
            ) {
              ParagraphsPreviewColumn(paragraphs = element.paragraphs, textScale = textScale)
            }
          }
        }
      }
    }

    is PptxImageElement -> {
      val cacheDir = deck.cacheDirPath
      val posterFile = remember(cacheDir, element.mediaFileName) {
        if (cacheDir != null && element.mediaFileName.isNotBlank()) File(cacheDir, element.mediaFileName) else null
      }
      val shape = when (element.presetGeom) {
        "ellipse", "oval" -> CircleShape
        "roundRect" -> RoundedCornerShape(10.dp)
        else -> RoundedCornerShape(2.dp)
      }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clip(shape)
          .background(if (element.mediaKind == "video") Color(0xFF0F172A) else Color(0xFFE2E8F0)),
        contentAlignment = Alignment.Center,
      ) {
        if (posterFile != null && posterFile.exists()) {
          AsyncImage(
            model = posterFile,
            contentDescription = element.name.ifBlank { "Hình ảnh" },
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
          )
        }
        if (element.mediaKind == "video") {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.PlayCircle, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(32.dp))
            Text("Video", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
          }
        } else if (element.mediaKind == "audio") {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Audiotrack, contentDescription = "Âm thanh", tint = SlideOrange, modifier = Modifier.size(28.dp))
            Text("Âm thanh", color = Color(0xFF1E293B), fontSize = 9.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    is PptxTableElement -> {
      val accent = parseComposeColor(deck.theme.resolveSchemeColor("accent1"), Color(0xFF2563EB))
      Column(
        modifier = Modifier
          .fillMaxSize()
          .border(1.dp, Color(0xFF94A3B8)),
      ) {
        element.rows.forEachIndexed { rIdx, row ->
          Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
            row.cells.forEach { cell ->
              val bg = when {
                !cell.fillHex.isNullOrBlank() -> parseComposeColor(cell.fillHex, Color.White)
                rIdx == 0 && element.firstRowAccent -> accent.copy(alpha = 0.2f)
                element.bandRows && rIdx % 2 == 1 -> Color(0xFFF8FAFC)
                else -> Color.White
              }
              val bColor = parseComposeColor(cell.borderBottom?.colorHex ?: cell.borderRight?.colorHex, Color(0xFFCBD5E1))
              Box(
                modifier = Modifier
                  .weight(cell.gridSpan.coerceAtLeast(1).toFloat())
                  .fillMaxHeight()
                  .background(bg)
                  .border(0.6.dp, bColor)
                  .padding(2.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                ParagraphsPreviewColumn(paragraphs = cell.paragraphs, textScale = textScale * 0.85f)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ParagraphsPreviewColumn(
  paragraphs: List<PptxParagraph>,
  textScale: Float,
) {
  var numCounter = 0
  paragraphs.forEach { p ->
    val prefix = when {
      p.autoNumType != null -> "${++numCounter}. "
      p.bulletChar != null -> "${p.bulletChar} "
      else -> {
        numCounter = 0
        ""
      }
    }
    val align = when (p.alignment) {
      "center" -> TextAlign.Center
      "right" -> TextAlign.End
      "justify" -> TextAlign.Justify
      else -> TextAlign.Start
    }
    val firstRun = p.runs.firstOrNull()
    val annotated = buildAnnotatedString {
      if (prefix.isNotEmpty() && firstRun != null) {
        withStyle(
          SpanStyle(
            color = parseComposeColor(firstRun.colorHex, Color(0xFF1F2937)),
            fontSize = (firstRun.fontSizePt * 1.33f * textScale).coerceIn(5.5f, 44f).sp,
            fontWeight = if (firstRun.isBold) FontWeight.Bold else FontWeight.Normal,
          ),
        ) {
          append(prefix)
        }
      }
      p.runs.forEach { run ->
        val deco = when {
          run.isUnderline && run.isStrike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
          run.isUnderline -> TextDecoration.Underline
          run.isStrike -> TextDecoration.LineThrough
          else -> TextDecoration.None
        }
        withStyle(
          SpanStyle(
            color = parseComposeColor(run.colorHex, Color(0xFF1F2937)),
            background = run.highlightColorHex?.let { parseComposeColor(it, Color.Transparent) } ?: Color.Unspecified,
            fontSize = (run.fontSizePt * 1.33f * textScale).coerceIn(5.5f, 44f).sp,
            fontWeight = if (run.isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (run.isItalic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = deco,
            shadow = if (run.hasShadow) Shadow(Color(0x66000000), Offset(1.5f, 2f), 3f) else null,
          ),
        ) {
          append(run.text)
        }
      }
    }
    val indentDp = (p.level * 12f * textScale).coerceIn(0f, 36f).dp
    val lineH = (p.lineSpacingPercent ?: 115f) / 100f
    Text(
      text = annotated,
      textAlign = align,
      style = TextStyle(lineHeight = ((firstRun?.fontSizePt ?: 18f) * 1.4f * lineH * textScale).coerceIn(7f, 54f).sp),
      overflow = TextOverflow.Clip,
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = indentDp, bottom = (p.spaceAfterPt * textScale * 0.5f).coerceIn(0f, 8f).dp),
    )
  }
}

@Composable
private fun ShapeVectorCanvas(
  element: PptxShapeElement,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val fillBrush: Brush? = when (val f = element.fill) {
      PptxFill.None -> null
      is PptxFill.Solid -> Brush.linearGradient(
        listOf(
          parseComposeColor(f.hexColor, Color.Transparent).copy(alpha = f.alpha),
          parseComposeColor(f.hexColor, Color.Transparent).copy(alpha = f.alpha),
        ),
      )
      is PptxFill.Gradient -> {
        val cols = f.stops.map { parseComposeColor(it.hexColor, Color.Blue).copy(alpha = it.alpha) }
          .ifEmpty { listOf(Color(0xFF2563EB), Color(0xFF60A5FA)) }
        Brush.linearGradient(if (cols.size == 1) listOf(cols[0], cols[0]) else cols)
      }
      is PptxFill.Image -> null
    }
    val strokeColor = element.strokeColorHex?.let { parseComposeColor(it, Color(0xFF334155)) }
    val strokePx = if (strokeColor != null && element.strokeWidthPt > 0f) {
      (element.strokeWidthPt * 1.4f).coerceIn(1f, 10f)
    } else 0f
    val pathEffect = when (element.strokeDash) {
      "dash", "lgDash" -> PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
      "dot", "sysDot" -> PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)
      else -> null
    }
    val strokeStyle = if (strokePx > 0f) Stroke(width = strokePx, pathEffect = pathEffect, cap = StrokeCap.Round) else null

    if (element.isConnector || element.presetGeom == "line" || element.presetGeom.contains("Connector", true)) {
      val lc = strokeColor ?: Color(0xFF1E293B)
      val sw = strokePx.coerceAtLeast(2.5f)
      val yMid = size.height / 2f
      drawLine(lc, Offset(0f, yMid), Offset(size.width, yMid), strokeWidth = sw, pathEffect = pathEffect)
      if (element.tailArrow) {
        val p = Path().apply {
          moveTo(size.width, yMid)
          lineTo(size.width - 12f, yMid - 6f)
          lineTo(size.width - 12f, yMid + 6f)
          close()
        }
        drawPath(p, color = lc)
      }
      if (element.headArrow) {
        val p = Path().apply {
          moveTo(0f, yMid)
          lineTo(12f, yMid - 6f)
          lineTo(12f, yMid + 6f)
          close()
        }
        drawPath(p, color = lc)
      }
      return@Canvas
    }

    if (fillBrush == null && strokeStyle == null) return@Canvas

    val w = size.width
    val h = size.height
    when (element.presetGeom) {
      "ellipse", "oval" -> {
        if (fillBrush != null) drawOval(brush = fillBrush)
        if (strokeStyle != null && strokeColor != null) drawOval(color = strokeColor, style = strokeStyle)
      }
      "roundRect" -> {
        val r = minOf(w, h) * (element.cornerRadiusRatio ?: 0.16f)
        if (fillBrush != null) drawRoundRect(brush = fillBrush, cornerRadius = CornerRadius(r, r))
        if (strokeStyle != null && strokeColor != null) drawRoundRect(color = strokeColor, cornerRadius = CornerRadius(r, r), style = strokeStyle)
      }
      else -> {
        val path = buildPresetPath(element.presetGeom, w, h)
        if (path != null) {
          if (fillBrush != null) drawPath(path, brush = fillBrush)
          if (strokeStyle != null && strokeColor != null) drawPath(path, color = strokeColor, style = strokeStyle)
        } else {
          if (fillBrush != null) drawRect(brush = fillBrush)
          if (strokeStyle != null && strokeColor != null) drawRect(color = strokeColor, style = strokeStyle)
        }
      }
    }
  }
}

private fun buildPresetPath(geom: String, w: Float, h: Float): Path? {
  fun poly(vararg pts: Pair<Float, Float>): Path = Path().apply {
    pts.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
    close()
  }
  return when (geom) {
    "triangle" -> poly(w * 0.5f to 0f, w to h, 0f to h)
    "rtTriangle" -> poly(0f to 0f, w to h, 0f to h)
    "diamond" -> poly(w * 0.5f to 0f, w to h * 0.5f, w * 0.5f to h, 0f to h * 0.5f)
    "hexagon" -> poly(w * 0.22f to 0f, w * 0.78f to 0f, w to h * 0.5f, w * 0.78f to h, w * 0.22f to h, 0f to h * 0.5f)
    "parallelogram" -> poly(w * 0.2f to 0f, w to 0f, w * 0.8f to h, 0f to h)
    "trapezoid" -> poly(w * 0.18f to 0f, w * 0.82f to 0f, w to h, 0f to h)
    "rightArrow" -> poly(0f to h * 0.25f, w * 0.64f to h * 0.25f, w * 0.64f to 0f, w to h * 0.5f, w * 0.64f to h, w * 0.64f to h * 0.75f, 0f to h * 0.75f)
    "leftArrow" -> poly(w to h * 0.25f, w * 0.36f to h * 0.25f, w * 0.36f to 0f, 0f to h * 0.5f, w * 0.36f to h, w * 0.36f to h * 0.75f, w to h * 0.75f)
    "upArrow" -> poly(w * 0.5f to 0f, w to h * 0.36f, w * 0.75f to h * 0.36f, w * 0.75f to h, w * 0.25f to h, w * 0.25f to h * 0.36f, 0f to h * 0.36f)
    "downArrow" -> poly(w * 0.25f to 0f, w * 0.75f to 0f, w * 0.75f to h * 0.64f, w to h * 0.64f, w * 0.5f to h, 0f to h * 0.64f, w * 0.25f to h * 0.64f)
    "chevron" -> poly(0f to 0f, w * 0.76f to 0f, w to h * 0.5f, w * 0.76f to h, 0f to h, w * 0.24f to h * 0.5f)
    "pentagon", "homePlate" -> poly(0f to 0f, w * 0.78f to 0f, w to h * 0.5f, w * 0.78f to h, 0f to h)
    "plus" -> poly(
      w * 0.33f to 0f, w * 0.67f to 0f, w * 0.67f to h * 0.33f, w to h * 0.33f,
      w to h * 0.67f, w * 0.67f to h * 0.67f, w * 0.67f to h, w * 0.33f to h,
      w * 0.33f to h * 0.67f, 0f to h * 0.67f, 0f to h * 0.33f, w * 0.33f to h * 0.33f,
    )
    "wedgeRectCallout", "wedgeRoundRectCallout" -> poly(
      0f to 0f, w to 0f, w to h * 0.78f, w * 0.42f to h * 0.78f, w * 0.22f to h, w * 0.26f to h * 0.78f, 0f to h * 0.78f,
    )
    "star5" -> Path().apply {
      for (i in 0 until 10) {
        val r = if (i % 2 == 0) 0.5f else 0.21f
        val rad = Math.toRadians(i * 36.0 - 90.0)
        val px = (w * 0.5f + w * r * cos(rad)).toFloat()
        val py = (h * 0.5f + h * r * sin(rad)).toFloat()
        if (i == 0) moveTo(px, py) else lineTo(px, py)
      }
      close()
    }
    else -> null
  }
}

@Composable
fun NativeChartPreview(
  chart: PptxChartData,
  modifier: Modifier = Modifier,
) {
  val palette = listOf(
    parseComposeColor(chart.seriesColorHex, Color(0xFF2563EB)),
    Color(0xFFEA580C),
    Color(0xFF16A34A),
    Color(0xFF7C3AED),
    Color(0xFF0D9488),
    Color(0xFFD97706),
  )
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(6.dp))
      .background(Color.White)
      .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(6.dp))
      .padding(6.dp),
  ) {
    Text(
      text = chart.title,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      color = Color(0xFF0F172A),
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.fillMaxWidth(),
    )
    Canvas(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp)) {
      val vals = chart.values.ifEmpty { listOf(40f, 70f, 55f) }
      val count = vals.size.coerceAtLeast(1)
      val maxVal = max(1f, vals.maxOrNull() ?: 100f)
      when (chart.chartType.lowercase()) {
        "bar" -> {
          val slot = size.height / count
          val bh = slot * 0.6f
          vals.forEachIndexed { i, v ->
            val bw = (v.coerceAtLeast(0f) / maxVal) * size.width * 0.88f
            drawRoundRect(
              color = palette[i % palette.size],
              topLeft = Offset(4f, i * slot + (slot - bh) / 2f),
              size = Size(bw.coerceAtLeast(4f), bh),
              cornerRadius = CornerRadius(4f, 4f),
            )
          }
        }
        "line" -> {
          val pts = vals.mapIndexed { i, v ->
            val x = if (count == 1) size.width / 2f else 8f + (size.width - 16f) * i / (count - 1)
            val y = size.height - 6f - (v.coerceAtLeast(0f) / maxVal) * (size.height - 12f)
            Offset(x, y)
          }
          for (i in 0 until pts.lastIndex) {
            drawLine(palette[0], pts[i], pts[i + 1], strokeWidth = 3f)
          }
          pts.forEach { drawCircle(palette[0], radius = 4f, center = it) }
        }
        "pie" -> {
          val total = vals.sumOf { it.coerceAtLeast(0f).toDouble() }.coerceAtLeast(1.0)
          val d = minOf(size.width, size.height) * 0.86f
          val tl = Offset((size.width - d) / 2f, (size.height - d) / 2f)
          var start = -90f
          vals.forEachIndexed { i, v ->
            val sweep = ((v.coerceAtLeast(0f) / total) * 360.0).toFloat()
            drawArc(palette[i % palette.size], start, sweep, useCenter = true, topLeft = tl, size = Size(d, d))
            start += sweep
          }
        }
        else -> {
          val slot = size.width / count
          val bw = slot * 0.56f
          vals.forEachIndexed { i, v ->
            val bh = (v.coerceAtLeast(0f) / maxVal) * (size.height - 8f)
            drawRoundRect(
              color = palette[i % palette.size],
              topLeft = Offset(i * slot + (slot - bw) / 2f, size.height - bh),
              size = Size(bw, bh.coerceAtLeast(3f)),
              cornerRadius = CornerRadius(4f, 4f),
            )
          }
        }
      }
    }
  }
}

/**
 * Fast native Compose miniature slide preview used in bottom Filmstrip & Slide Sorter Grid.
 */
@Composable
fun PptxMiniSlideThumbnail(
  deck: PptxDeckDocument,
  slide: PptxSlidePage,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(modifier = modifier.clip(RoundedCornerShape(4.dp))) {
    val density = LocalDensity.current
    val wPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
    val hPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
    val sx = wPx / deck.slideWidthEmu.toFloat().coerceAtLeast(1f)
    val sy = hPx / deck.slideHeightEmu.toFloat().coerceAtLeast(1f)

    SlideBackgroundLayer(background = slide.background, cacheDirPath = deck.cacheDirPath, modifier = Modifier.fillMaxSize())
    slide.elements.take(12).forEach { el ->
      val lx = (el.xEmu * sx).roundToInt()
      val ty = (el.yEmu * sy).roundToInt()
      val ew = with(density) { (el.cxEmu * sx).coerceAtLeast(3f).toDp() }
      val eh = with(density) { (el.cyEmu * sy).coerceAtLeast(2f).toDp() }
      Box(
        modifier = Modifier
          .offset { IntOffset(lx, ty) }
          .size(ew, eh),
      ) {
        when (el) {
          is PptxShapeElement -> {
            val bg = when (val f = el.fill) {
              is PptxFill.Solid -> parseComposeColor(f.hexColor, Color.Transparent).copy(alpha = f.alpha)
              is PptxFill.Gradient -> parseComposeColor(f.stops.firstOrNull()?.hexColor, SlideOrange)
              else -> Color.Transparent
            }
            val firstText = el.paragraphs.firstOrNull()?.runs?.joinToString("") { it.text }.orEmpty()
            val textColor = parseComposeColor(el.paragraphs.firstOrNull()?.runs?.firstOrNull()?.colorHex, Color(0xFF1F2937))
            Box(modifier = Modifier.fillMaxSize().background(bg)) {
              if (firstText.isNotBlank()) {
                Text(
                  text = firstText,
                  color = textColor,
                  fontSize = 5.sp,
                  lineHeight = 6.sp,
                  maxLines = 2,
                  overflow = TextOverflow.Clip,
                  modifier = Modifier.padding(1.dp),
                )
              }
            }
          }
          is PptxImageElement -> {
            Box(modifier = Modifier.fillMaxSize().background(Color(0xFF64748B).copy(alpha = 0.45f)))
          }
          is PptxTableElement -> {
            Box(modifier = Modifier.fillMaxSize().border(0.5.dp, Color(0xFF475569)))
          }
        }
      }
    }
  }
}
