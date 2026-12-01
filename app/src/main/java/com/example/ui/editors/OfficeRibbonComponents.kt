package com.example.ui.editors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DocBlue
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PdfRed
import com.example.ui.theme.SheetGreen
import com.example.ui.theme.SlideOrange

data class InkStroke(
  val points: List<Offset>,
  val color: Color,
  val strokeWidthPx: Float,
)

@Composable
fun OfficeRibbonTabBar(
  tabs: List<String>,
  selectedTab: String,
  accentColor: Color,
  onSelectTab: (String) -> Unit,
  modifier: Modifier = Modifier,
  isRibbonExpanded: Boolean = true,
  onToggleRibbonExpanded: (() -> Unit)? = null,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LazyRow(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(tabs) { tab ->
          val selected = tab == selectedTab && isRibbonExpanded
          Surface(
            shape = RoundedCornerShape(9.dp),
            color = if (selected) accentColor else Color.Transparent,
            modifier = Modifier
              .clip(RoundedCornerShape(9.dp))
              .clickable { onSelectTab(tab) }
              .testTag("ribbon_tab_${tab.lowercase().replace(" ", "_")}"),
          ) {
            Text(
              text = tab,
              style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
              ),
              color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            )
          }
        }
      }
      if (onToggleRibbonExpanded != null) {
        IconButton(
          onClick = onToggleRibbonExpanded,
          modifier = Modifier.size(38.dp),
        ) {
          Icon(
            imageVector = if (isRibbonExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            contentDescription = if (isRibbonExpanded) "Thu gọn thanh công cụ" else "Mở rộng thanh công cụ",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
fun RibbonToolRow(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      content()
    }
  }
}

@Composable
fun RibbonGroupsRow(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 7.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Top,
    ) {
      content()
    }
  }
}

@Composable
fun RibbonGroupCard(
  title: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
    modifier = modifier.fillMaxHeight(),
  ) {
    Column(
      modifier = Modifier
        .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.SpaceBetween,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.Start,
        content = content,
      )
      Spacer(modifier = Modifier.height(5.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.2.sp,
        ),
        color = accentColor.copy(alpha = 0.88f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun CompactRibbonToolButton(
  label: String,
  icon: ImageVector? = null,
  selected: Boolean = false,
  enabled: Boolean = true,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = if (selected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
    border = BorderStroke(
      width = if (selected) 1.25.dp else 0.75.dp,
      color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
    ),
    modifier = modifier
      .heightIn(min = 32.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(enabled = enabled, onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            selected -> accentColor
            else -> MaterialTheme.colorScheme.onSurface
          },
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 11.5.sp,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        ),
        color = when {
          !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
          selected -> accentColor
          else -> MaterialTheme.colorScheme.onSurface
        },
        maxLines = 1,
      )
    }
  }
}

@Composable
fun RibbonActionChip(
  label: String,
  icon: ImageVector? = null,
  selected: Boolean = false,
  enabled: Boolean = true,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(9.dp),
    color = if (selected) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    border = BorderStroke(
      width = if (selected) 1.4.dp else 0.9.dp,
      color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier
      .clip(RoundedCornerShape(9.dp))
      .clickable(enabled = enabled, onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (!enabled) {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
          } else if (selected) {
            accentColor
          } else {
            MaterialTheme.colorScheme.onSurface
          },
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
        color = if (!enabled) {
          MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        } else if (selected) {
          accentColor
        } else {
          MaterialTheme.colorScheme.onSurface
        },
        maxLines = 1,
      )
    }
  }
}

@Composable
fun DrawRibbonControls(
  isDrawMode: Boolean,
  isHighlighter: Boolean = false,
  selectedColor: Color,
  strokeWidthPx: Float,
  canUndo: Boolean,
  onToggleDrawMode: () -> Unit,
  onToggleHighlighter: () -> Unit = {},
  onSelectColor: (Color) -> Unit,
  onSelectWidth: (Float) -> Unit,
  onUndoStroke: () -> Unit,
  onClearStrokes: () -> Unit,
) {
  val palette = listOf(NavyPrimary, DocBlue, PdfRed, SheetGreen, SlideOrange)

  RibbonGroupsRow {
    RibbonGroupCard(title = "Công cụ vẽ", accentColor = DocBlue) {
      Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        CompactRibbonToolButton(
          label = if (isDrawMode && !isHighlighter) "Đang vẽ (Tắt)" else "Bút vẽ",
          icon = Icons.Rounded.Edit,
          selected = isDrawMode && !isHighlighter,
          accentColor = DocBlue,
          onClick = onToggleDrawMode,
          modifier = Modifier.testTag("draw_toggle_button"),
        )
        CompactRibbonToolButton(
          label = "Bút nhớ",
          selected = isDrawMode && isHighlighter,
          accentColor = SlideOrange,
          onClick = onToggleHighlighter,
        )
      }
    }

    RibbonGroupCard(title = "Màu & Nét vẽ", accentColor = DocBlue) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        palette.forEach { color ->
          Box(
            modifier = Modifier
              .size(26.dp)
              .clip(CircleShape)
              .background(color)
              .border(
                width = if (selectedColor == color) 2.5.dp else 1.dp,
                color = if (selectedColor == color) MaterialTheme.colorScheme.onSurface else Color.White,
                shape = CircleShape,
              )
              .clickable { onSelectColor(color) },
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        listOf("Mỏng" to 5f, "Vừa" to 10f, "Dày" to 18f).forEach { (label, width) ->
          CompactRibbonToolButton(
            label = label,
            selected = strokeWidthPx == width,
            accentColor = DocBlue,
            onClick = { onSelectWidth(width) },
          )
        }
      }
    }

    RibbonGroupCard(title = "Thao tác", accentColor = DocBlue) {
      Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        CompactRibbonToolButton(
          label = "Hoàn tác nét",
          icon = Icons.AutoMirrored.Rounded.Undo,
          enabled = canUndo,
          accentColor = DocBlue,
          onClick = onUndoStroke,
        )
        CompactRibbonToolButton(
          label = "Xóa hết nét",
          icon = Icons.Rounded.DeleteSweep,
          enabled = canUndo,
          accentColor = PdfRed,
          onClick = onClearStrokes,
        )
      }
    }
  }
}

@Composable
fun InkOverlayCanvas(
  strokes: List<InkStroke>,
  isDrawEnabled: Boolean,
  penColor: Color,
  strokeWidthPx: Float,
  onAddStroke: (InkStroke) -> Unit,
  modifier: Modifier = Modifier,
) {
  val activePoints = remember { mutableStateListOf<Offset>() }
  var isDrawing by remember { mutableStateOf(false) }

  val touchModifier = if (isDrawEnabled) {
    Modifier.pointerInput(penColor, strokeWidthPx) {
      detectDragGestures(
        onDragStart = { start ->
          isDrawing = true
          activePoints.clear()
          activePoints.add(start)
        },
        onDrag = { change, _ ->
          change.consume()
          activePoints.add(change.position)
        },
        onDragEnd = {
          if (activePoints.size >= 2) {
            onAddStroke(
              InkStroke(
                points = activePoints.toList(),
                color = penColor,
                strokeWidthPx = strokeWidthPx,
              )
            )
          }
          activePoints.clear()
          isDrawing = false
        },
        onDragCancel = {
          activePoints.clear()
          isDrawing = false
        },
      )
    }
  } else {
    Modifier
  }

  Canvas(
    modifier = modifier
      .fillMaxSize()
      .then(touchModifier),
  ) {
    fun drawStroke(points: List<Offset>, color: Color, width: Float) {
      if (points.size < 2) return
      val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size) {
          lineTo(points[i].x, points[i].y)
        }
      }
      drawPath(
        path = path,
        color = color,
        style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }

    strokes.forEach { stroke ->
      drawStroke(stroke.points, stroke.color, stroke.strokeWidthPx)
    }
    if (isDrawing && activePoints.size >= 2) {
      drawStroke(activePoints, penColor, strokeWidthPx)
    }
  }
}

fun Modifier.twoFingerPinchZoom(
  currentZoom: Float,
  minZoom: Float = 0.75f,
  maxZoom: Float = 2.0f,
  onZoomChange: (Float) -> Unit,
): Modifier = this.pointerInput(currentZoom, minZoom, maxZoom) {
  awaitPointerEventScope {
    while (true) {
      val event = awaitPointerEvent()
      val pressedCount = event.changes.count { it.pressed }
      if (pressedCount >= 2) {
        var prevDist = -1f
        var liveZoom = currentZoom
        while (true) {
          val nextEvent = awaitPointerEvent()
          val pressed = nextEvent.changes.filter { it.pressed }
          if (pressed.size < 2) break
          val p1 = pressed[0].position
          val p2 = pressed[1].position
          val dist = (p1 - p2).getDistance()
          if (prevDist > 0f && dist > 0f) {
            val factor = dist / prevDist
            liveZoom = (liveZoom * factor).coerceIn(minZoom, maxZoom)
            onZoomChange(liveZoom)
          }
          prevDist = dist
          pressed.forEach { it.consume() }
        }
      }
    }
  }
}

@Composable
fun ZoomAutoFitBar(
  zoomScale: Float,
  accentColor: Color,
  onZoomOut: () -> Unit,
  onAutoFit: () -> Unit,
  onZoomIn: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      color = MaterialTheme.colorScheme.surface,
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onZoomOut),
    ) {
      Text(
        text = "−",
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      )
    }
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = accentColor.copy(alpha = 0.12f),
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onAutoFit)
        .testTag("zoom_autofit_button"),
    ) {
      Text(
        text = "${(zoomScale * 100).toInt()}% • Khớp màn hình",
        style = MaterialTheme.typography.labelSmall,
        color = accentColor,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
      )
    }
    Surface(
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      color = MaterialTheme.colorScheme.surface,
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onZoomIn),
    ) {
      Text(
        text = "+",
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      )
    }
  }
}
