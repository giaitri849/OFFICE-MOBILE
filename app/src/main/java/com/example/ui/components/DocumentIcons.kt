package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DocumentType
import com.example.ui.theme.DocBlue
import com.example.ui.theme.DocBlueSoft
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NeutralGray
import com.example.ui.theme.NeutralGraySoft
import com.example.ui.theme.PdfRed
import com.example.ui.theme.PdfRedSoft
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SheetGreen
import com.example.ui.theme.SheetGreenSoft
import com.example.ui.theme.SlideOrange
import com.example.ui.theme.SlideOrangeSoft

fun DocumentType.accentColor(): Color = when (this) {
  DocumentType.DOC -> DocBlue
  DocumentType.SHEET -> SheetGreen
  DocumentType.SLIDE -> SlideOrange
  DocumentType.PDF -> PdfRed
  DocumentType.OTHER -> NeutralGray
}

fun DocumentType.softContainerColor(): Color = when (this) {
  DocumentType.DOC -> DocBlueSoft
  DocumentType.SHEET -> SheetGreenSoft
  DocumentType.SLIDE -> SlideOrangeSoft
  DocumentType.PDF -> PdfRedSoft
  DocumentType.OTHER -> NeutralGraySoft
}

/**
 * Original minimalist flat geometric icons for Edu Office categories.
 * Intentionally distinct from commercial office suites.
 */
@Composable
fun FlatCategoryGlyph(
  type: DocumentType,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.095f

    when (type) {
      DocumentType.DOC -> {
        // Minimalist folded page outline with 3 clean text bars
        val left = w * 0.18f
        val top = h * 0.12f
        val right = w * 0.82f
        val bottom = h * 0.88f
        val fold = w * 0.20f

        val pagePath = Path().apply {
          moveTo(left, top)
          lineTo(right - fold, top)
          lineTo(right, top + fold)
          lineTo(right, bottom)
          lineTo(left, bottom)
          close()
        }
        drawPath(
          path = pagePath,
          color = tint,
          style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawLine(
          color = tint,
          start = Offset(w * 0.31f, h * 0.44f),
          end = Offset(w * 0.69f, h * 0.44f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = tint,
          start = Offset(w * 0.31f, h * 0.58f),
          end = Offset(w * 0.69f, h * 0.58f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = tint,
          start = Offset(w * 0.31f, h * 0.72f),
          end = Offset(w * 0.54f, h * 0.72f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
      }

      DocumentType.SHEET -> {
        // Minimalist geometric 2x3 cell frame
        val left = w * 0.15f
        val top = h * 0.18f
        val rectW = w * 0.70f
        val rectH = h * 0.64f
        drawRoundRect(
          color = tint,
          topLeft = Offset(left, top),
          size = Size(rectW, rectH),
          cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
          style = Stroke(width = stroke),
        )
        drawLine(
          color = tint,
          start = Offset(left, top + rectH * 0.34f),
          end = Offset(left + rectW, top + rectH * 0.34f),
          strokeWidth = stroke * 0.85f,
        )
        drawLine(
          color = tint,
          start = Offset(left, top + rectH * 0.67f),
          end = Offset(left + rectW, top + rectH * 0.67f),
          strokeWidth = stroke * 0.85f,
        )
        drawLine(
          color = tint,
          start = Offset(left + rectW * 0.42f, top),
          end = Offset(left + rectW * 0.42f, top + rectH),
          strokeWidth = stroke * 0.85f,
        )
      }

      DocumentType.SLIDE -> {
        // Minimalist presentation screen with bar-chart accent
        val left = w * 0.13f
        val top = h * 0.20f
        val screenW = w * 0.74f
        val screenH = h * 0.52f
        drawRoundRect(
          color = tint,
          topLeft = Offset(left, top),
          size = Size(screenW, screenH),
          cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
          style = Stroke(width = stroke),
        )
        // Stand leg
        drawLine(
          color = tint,
          start = Offset(w * 0.50f, top + screenH),
          end = Offset(w * 0.50f, h * 0.84f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = tint,
          start = Offset(w * 0.34f, h * 0.84f),
          end = Offset(w * 0.66f, h * 0.84f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
        // Mini upward bars inside screen
        drawLine(
          color = tint,
          start = Offset(w * 0.34f, h * 0.57f),
          end = Offset(w * 0.34f, h * 0.45f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = tint,
          start = Offset(w * 0.50f, h * 0.57f),
          end = Offset(w * 0.50f, h * 0.36f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = tint,
          start = Offset(w * 0.66f, h * 0.57f),
          end = Offset(w * 0.66f, h * 0.41f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
      }

      DocumentType.PDF -> {
        // Minimalist document with bold bookmark ribbon
        val left = w * 0.18f
        val top = h * 0.12f
        val right = w * 0.82f
        val bottom = h * 0.88f
        drawRoundRect(
          color = tint,
          topLeft = Offset(left, top),
          size = Size(right - left, bottom - top),
          cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
          style = Stroke(width = stroke),
        )
        val ribbon = Path().apply {
          moveTo(w * 0.37f, top + stroke * 0.4f)
          lineTo(w * 0.63f, top + stroke * 0.4f)
          lineTo(w * 0.63f, h * 0.63f)
          lineTo(w * 0.50f, h * 0.52f)
          lineTo(w * 0.37f, h * 0.63f)
          close()
        }
        drawPath(path = ribbon, color = tint)
      }

      DocumentType.OTHER -> {
        drawCircle(
          color = tint,
          radius = w * 0.30f,
          style = Stroke(width = stroke),
        )
        drawCircle(
          color = tint,
          radius = w * 0.08f,
        )
      }
    }
  }
}

@Composable
fun DocumentTypeBadge(
  type: DocumentType,
  size: Dp = 44.dp,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(12.dp))
      .background(type.softContainerColor()),
    contentAlignment = Alignment.Center,
  ) {
    FlatCategoryGlyph(
      type = type,
      tint = type.accentColor(),
      modifier = Modifier.size(size * 0.58f),
    )
  }
}

@Composable
fun EduOfficeLogoMark(
  modifier: Modifier = Modifier,
  size: Dp = 32.dp,
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(PureWhite)
      .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Image(
      painter = painterResource(id = R.drawable.edu_office_logo),
      contentDescription = "Logo Edu Office",
      contentScale = ContentScale.Fit,
      modifier = Modifier
        .fillMaxSize()
        .padding(2.dp),
    )
  }
}
