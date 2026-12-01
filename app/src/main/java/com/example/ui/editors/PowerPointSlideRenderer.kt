package com.example.ui.editors

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.util.SlideData
import com.example.data.util.SlideEmphasisAnimation
import com.example.data.util.SlideEntranceAnimation
import com.example.data.util.SlideLayoutKind
import com.example.data.util.SlideShapeItem
import com.example.data.util.SlideShapeKind
import com.example.data.util.SlideThemeStyle
import com.example.data.util.WordAlignment
import com.example.ui.theme.OfficeFontRegistry
import com.example.ui.theme.SlideOrange

fun computeSlideRevealSteps(slide: SlideData): Int {
  var steps = 0
  if (slide.title.isNotBlank() || slide.subtitle.isNotBlank()) steps++
  val bodyCount = slide.bodyLines.count { it.isNotBlank() }
  val secondaryCount = if (slide.layoutKind == SlideLayoutKind.TWO_COLUMN) {
    slide.secondaryLines.count { it.isNotBlank() }
  } else 0
  steps += bodyCount + secondaryCount
  steps += slide.shapes.size
  if (!slide.shapeTag.isNullOrBlank()) steps++
  if (slide.tableRows.isNotEmpty()) steps++
  if (!slide.imageUri.isNullOrBlank()) steps++
  return steps.coerceAtLeast(1)
}

@Composable
fun PowerPointSlideCanvas(
  slide: SlideData,
  theme: SlideThemeStyle,
  slideNumber: Int,
  totalSlides: Int,
  showSlideNumbers: Boolean,
  showFooter: Boolean,
  footerText: String,
  aspectRatioWide: Boolean,
  editable: Boolean,
  revealedStepCount: Int = Int.MAX_VALUE,
  animationReplayKey: Int = 0,
  showAnimationBadges: Boolean = false,
  compactThumbnail: Boolean = false,
  onSlideChange: (SlideData) -> Unit = {},
  onRemoveShape: (String) -> Unit = {},
  onRemoveImage: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val bgColor = slide.customBgHex?.let { parseHexColorSafe(it, Color(theme.bgHex)) } ?: Color(theme.bgHex)
  val headerColor = Color(theme.headerHex)
  val accentColor = Color(theme.accentHex)
  val titleColor = slide.titleColorHex?.let { parseHexColorSafe(it, Color(theme.titleHex)) } ?: Color(theme.titleHex)
  val bodyColor = slide.bodyColorHex?.let { parseHexColorSafe(it, Color(theme.bodyHex)) } ?: Color(theme.bodyHex)
  val slideFontFamily = remember(slide.fontFamilyName) {
    OfficeFontRegistry.resolveFontFamily(slide.fontFamilyName)
  }

  val scaleFactor = if (compactThumbnail) 0.44f else 1f
  val aspect = if (aspectRatioWide) 16f / 9f else 4f / 3f

  val textAlign = when (slide.bodyAlignment) {
    WordAlignment.CENTER -> TextAlign.Center
    WordAlignment.RIGHT -> TextAlign.End
    WordAlignment.JUSTIFY -> TextAlign.Justify
    WordAlignment.LEFT -> TextAlign.Start
  }
  val bodyDecoration = if (slide.isBodyUnderline) TextDecoration.Underline else TextDecoration.None

  Surface(
    shape = RoundedCornerShape(if (compactThumbnail) 8.dp else 14.dp),
    color = bgColor,
    shadowElevation = if (compactThumbnail) 2.dp else 6.dp,
    border = BorderStroke(
      width = if (compactThumbnail) 0.8.dp else 1.dp,
      color = headerColor.copy(alpha = 0.28f),
    ),
    modifier = modifier
      .fillMaxWidth()
      .aspectRatio(aspect),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      // Subtle geometric theme decoration (omitted for clean/imported MINIMAL_WHITE decks)
      if (theme != SlideThemeStyle.MINIMAL_WHITE && slide.customBgHex == null) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(if (compactThumbnail) 36.dp else 90.dp)
            .background(
              brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.14f), Color.Transparent),
              ),
              shape = CircleShape,
            ),
        )
      }

      var stepCursor = 0
      fun nextStepIndex(): Int = ++stepCursor

      Column(modifier = Modifier.fillMaxSize()) {
        // Header / Title zone depending on SlideLayoutKind
        when (slide.layoutKind) {
          SlideLayoutKind.TITLE_ONLY -> {
            val titleStep = nextStepIndex()
            Box(
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(
                  Brush.linearGradient(
                    colors = listOf(headerColor, headerColor.copy(alpha = 0.86f)),
                  )
                )
                .padding((20f * scaleFactor).dp),
              contentAlignment = Alignment.Center,
            ) {
              AnimatedSlideElement(
                stepIndex = titleStep,
                revealedStepCount = revealedStepCount,
                entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
                emphasis = if (editable || compactThumbnail) SlideEmphasisAnimation.NONE else slide.emphasisAnimation,
                replayKey = animationReplayKey,
                showBadge = showAnimationBadges && !compactThumbnail,
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy((8f * scaleFactor).dp),
                ) {
                  Box(
                    modifier = Modifier
                      .width((56f * scaleFactor).dp)
                      .height((4f * scaleFactor).dp)
                      .clip(RoundedCornerShape(999.dp))
                      .background(accentColor),
                  )
                  SlideEditableText(
                    value = slide.title,
                    placeholder = "Nhập tiêu đề trang bìa...",
                    editable = editable,
                    textStyle = TextStyle(
                      fontFamily = slideFontFamily,
                      fontSize = ((slide.titleFontSizeSp + 4) * scaleFactor).sp,
                      fontWeight = if (slide.isTitleBold) FontWeight.ExtraBold else FontWeight.SemiBold,
                      color = titleColor,
                      textAlign = TextAlign.Center,
                    ),
                    onValueChange = { onSlideChange(slide.copy(title = it)) },
                    testTag = "ppt_slide_title_input",
                  )
                  SlideEditableText(
                    value = slide.subtitle,
                    placeholder = "Phụ đề hoặc tên người thuyết trình...",
                    editable = editable,
                    textStyle = TextStyle(
                      fontFamily = slideFontFamily,
                      fontSize = ((slide.bodyFontSizeSp - 1) * scaleFactor).sp,
                      fontStyle = FontStyle.Italic,
                      color = titleColor.copy(alpha = 0.88f),
                      textAlign = TextAlign.Center,
                    ),
                    onValueChange = { onSlideChange(slide.copy(subtitle = it)) },
                    testTag = "ppt_slide_subtitle_input",
                  )
                }
              }
            }
          }

          SlideLayoutKind.SECTION_HEADER -> {
            val titleStep = nextStepIndex()
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
              Box(
                modifier = Modifier
                  .width((12f * scaleFactor).dp)
                  .fillMaxSize()
                  .background(accentColor),
              )
              Box(
                modifier = Modifier
                  .weight(1f)
                  .fillMaxSize()
                  .background(headerColor)
                  .padding((22f * scaleFactor).dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                AnimatedSlideElement(
                  stepIndex = titleStep,
                  revealedStepCount = revealedStepCount,
                  entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
                  emphasis = if (editable || compactThumbnail) SlideEmphasisAnimation.NONE else slide.emphasisAnimation,
                  replayKey = animationReplayKey,
                  showBadge = showAnimationBadges && !compactThumbnail,
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy((6f * scaleFactor).dp)) {
                    Text(
                      text = "PHẦN ${slideNumber}",
                      style = TextStyle(
                        fontFamily = slideFontFamily,
                        fontSize = (11f * scaleFactor).sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        letterSpacing = 1.5.sp,
                      ),
                    )
                    SlideEditableText(
                      value = slide.title,
                      placeholder = "Tiêu đề chương / phần...",
                      editable = editable,
                      textStyle = TextStyle(
                        fontFamily = slideFontFamily,
                        fontSize = ((slide.titleFontSizeSp + 3) * scaleFactor).sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = titleColor,
                      ),
                      onValueChange = { onSlideChange(slide.copy(title = it)) },
                      testTag = "ppt_slide_title_input",
                    )
                    SlideEditableText(
                      value = slide.subtitle,
                      placeholder = "Tóm tắt nội dung phần này...",
                      editable = editable,
                      textStyle = TextStyle(
                        fontFamily = slideFontFamily,
                        fontSize = (slide.bodyFontSizeSp * scaleFactor).sp,
                        color = titleColor.copy(alpha = 0.85f),
                      ),
                      onValueChange = { onSlideChange(slide.copy(subtitle = it)) },
                      testTag = "ppt_slide_subtitle_input",
                    )
                  }
                }
              }
            }
          }

          SlideLayoutKind.BLANK -> {
            // Blank slide: renders shapes, image, and table freely on clean canvas
            Column(
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding((14f * scaleFactor).dp),
              verticalArrangement = Arrangement.spacedBy((8f * scaleFactor).dp),
            ) {
              if (editable && slide.shapes.isEmpty() && slide.tableRows.isEmpty() && slide.imageUri.isNullOrBlank()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                  Text(
                    text = "Trang trống — Dùng tab Insert để chèn Hình ảnh, Hình khối hoặc Bảng",
                    style = MaterialTheme.typography.bodySmall,
                    color = bodyColor.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center,
                  )
                }
              }
              SlideVisualExtras(
                slide = slide,
                headerColor = headerColor,
                accentColor = accentColor,
                bodyColor = bodyColor,
                slideFontFamily = slideFontFamily,
                scaleFactor = scaleFactor,
                editable = editable,
                compactThumbnail = compactThumbnail,
                revealedStepCount = revealedStepCount,
                animationReplayKey = animationReplayKey,
                showAnimationBadges = showAnimationBadges,
                nextStepIndex = ::nextStepIndex,
                onRemoveShape = onRemoveShape,
                onRemoveImage = onRemoveImage,
              )
            }
          }

          else -> {
            // Header Band (TITLE_CONTENT, TWO_COLUMN, QUOTE) — skip header band if empty in view/present mode
            val showHeaderBand = editable || slide.title.isNotBlank() || slide.subtitle.isNotBlank()
            if (showHeaderBand) {
              val titleStep = nextStepIndex()
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .background(
                    if (theme == SlideThemeStyle.MINIMAL_WHITE) {
                      Brush.horizontalGradient(colors = listOf(bgColor, bgColor))
                    } else {
                      Brush.horizontalGradient(
                        colors = listOf(headerColor, headerColor.copy(alpha = 0.90f)),
                      )
                    }
                  )
                  .padding(horizontal = (16f * scaleFactor).dp, vertical = (10f * scaleFactor).dp),
              ) {
                AnimatedSlideElement(
                  stepIndex = titleStep,
                  revealedStepCount = revealedStepCount,
                  entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
                  emphasis = SlideEmphasisAnimation.NONE,
                  replayKey = animationReplayKey,
                  showBadge = showAnimationBadges && !compactThumbnail,
                ) {
                  val effectiveHeaderTitleColor = if (theme == SlideThemeStyle.MINIMAL_WHITE) bodyColor else titleColor
                  Column(verticalArrangement = Arrangement.spacedBy((2f * scaleFactor).dp)) {
                    SlideEditableText(
                      value = slide.title,
                      placeholder = "Tiêu đề slide...",
                      editable = editable,
                      textStyle = TextStyle(
                        fontFamily = slideFontFamily,
                        fontSize = (slide.titleFontSizeSp * scaleFactor).sp,
                        fontWeight = if (slide.isTitleBold) FontWeight.Bold else FontWeight.Medium,
                        color = effectiveHeaderTitleColor,
                      ),
                      onValueChange = { onSlideChange(slide.copy(title = it)) },
                      testTag = "ppt_slide_title_input",
                    )
                    if (editable || slide.subtitle.isNotBlank()) {
                      SlideEditableText(
                        value = slide.subtitle,
                        placeholder = "Phụ đề (tùy chọn)...",
                        editable = editable,
                        textStyle = TextStyle(
                          fontFamily = slideFontFamily,
                          fontSize = ((slide.bodyFontSizeSp - 2).coerceAtLeast(10) * scaleFactor).sp,
                          color = effectiveHeaderTitleColor.copy(alpha = 0.85f),
                        ),
                        onValueChange = { onSlideChange(slide.copy(subtitle = it)) },
                        testTag = "ppt_slide_subtitle_input",
                      )
                    }
                  }
                }
              }
              if (theme != SlideThemeStyle.MINIMAL_WHITE) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height((2.5f * scaleFactor).dp)
                    .background(accentColor),
                )
              }
            }

            // Main Body Content Zone
            Column(
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = (14f * scaleFactor).dp, vertical = (10f * scaleFactor).dp),
              verticalArrangement = Arrangement.spacedBy((6f * scaleFactor).dp),
            ) {
              when (slide.layoutKind) {
                SlideLayoutKind.QUOTE -> {
                  val quoteStep = nextStepIndex()
                  AnimatedSlideElement(
                    stepIndex = quoteStep,
                    revealedStepCount = revealedStepCount,
                    entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
                    emphasis = if (editable || compactThumbnail) SlideEmphasisAnimation.NONE else slide.emphasisAnimation,
                    replayKey = animationReplayKey,
                    showBadge = showAnimationBadges && !compactThumbnail,
                    modifier = Modifier.weight(1f),
                  ) {
                    Surface(
                      shape = RoundedCornerShape((12f * scaleFactor).dp),
                      color = accentColor.copy(alpha = 0.08f),
                      border = BorderStroke((1.5f * scaleFactor).dp, accentColor.copy(alpha = 0.35f)),
                      modifier = Modifier.fillMaxSize(),
                    ) {
                      Row(
                        modifier = Modifier.padding((12f * scaleFactor).dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.FormatQuote,
                          contentDescription = null,
                          tint = accentColor,
                          modifier = Modifier.size((32f * scaleFactor).dp),
                        )
                        Spacer(modifier = Modifier.width((8f * scaleFactor).dp))
                        SlideEditableText(
                          value = slide.bodyLines.joinToString("\n"),
                          placeholder = "Nhập câu trích dẫn nổi bật...",
                          editable = editable,
                          textStyle = TextStyle(
                            fontFamily = slideFontFamily,
                            fontSize = ((slide.bodyFontSizeSp + 2) * scaleFactor).sp,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.SemiBold,
                            color = bodyColor,
                            textAlign = textAlign,
                          ),
                          onValueChange = { onSlideChange(slide.copy(bodyLines = it.split("\n"))) },
                          modifier = Modifier.weight(1f),
                          testTag = "ppt_slide_body_input",
                        )
                      }
                    }
                  }
                }

                SlideLayoutKind.TWO_COLUMN -> {
                  Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy((10f * scaleFactor).dp),
                  ) {
                    Surface(
                      shape = RoundedCornerShape((8f * scaleFactor).dp),
                      color = headerColor.copy(alpha = 0.05f),
                      border = BorderStroke(0.6.dp, headerColor.copy(alpha = 0.16f)),
                      modifier = Modifier.weight(1f).fillMaxSize(),
                    ) {
                      SlideBulletColumn(
                        lines = slide.bodyLines,
                        placeholder = "Cột 1: nhập nội dung...",
                        editable = editable,
                        compactThumbnail = compactThumbnail,
                        textStyle = TextStyle(
                          fontFamily = slideFontFamily,
                          fontSize = (slide.bodyFontSizeSp * scaleFactor).sp,
                          fontWeight = if (slide.isBodyBold) FontWeight.Bold else FontWeight.Normal,
                          fontStyle = if (slide.isBodyItalic) FontStyle.Italic else FontStyle.Normal,
                          textDecoration = bodyDecoration,
                          color = bodyColor,
                          textAlign = textAlign,
                          lineHeight = ((slide.bodyFontSizeSp + 5) * scaleFactor).sp,
                        ),
                        entrance = slide.entranceAnimation,
                        emphasis = slide.emphasisAnimation,
                        revealedStepCount = revealedStepCount,
                        animationReplayKey = animationReplayKey,
                        showAnimationBadges = showAnimationBadges,
                        nextStepIndex = ::nextStepIndex,
                        onLinesChange = { onSlideChange(slide.copy(bodyLines = it)) },
                        testTag = "ppt_slide_body_input",
                        modifier = Modifier.padding((8f * scaleFactor).dp),
                      )
                    }
                    Surface(
                      shape = RoundedCornerShape((8f * scaleFactor).dp),
                      color = accentColor.copy(alpha = 0.06f),
                      border = BorderStroke(0.6.dp, accentColor.copy(alpha = 0.22f)),
                      modifier = Modifier.weight(1f).fillMaxSize(),
                    ) {
                      SlideBulletColumn(
                        lines = slide.secondaryLines,
                        placeholder = "Cột 2: nhập nội dung so sánh...",
                        editable = editable,
                        compactThumbnail = compactThumbnail,
                        textStyle = TextStyle(
                          fontFamily = slideFontFamily,
                          fontSize = (slide.bodyFontSizeSp * scaleFactor).sp,
                          fontWeight = if (slide.isBodyBold) FontWeight.Bold else FontWeight.Normal,
                          fontStyle = if (slide.isBodyItalic) FontStyle.Italic else FontStyle.Normal,
                          textDecoration = bodyDecoration,
                          color = bodyColor,
                          textAlign = textAlign,
                          lineHeight = ((slide.bodyFontSizeSp + 5) * scaleFactor).sp,
                        ),
                        entrance = slide.entranceAnimation,
                        emphasis = slide.emphasisAnimation,
                        revealedStepCount = revealedStepCount,
                        animationReplayKey = animationReplayKey,
                        showAnimationBadges = showAnimationBadges,
                        nextStepIndex = ::nextStepIndex,
                        onLinesChange = { onSlideChange(slide.copy(secondaryLines = it)) },
                        testTag = "ppt_slide_secondary_input",
                        modifier = Modifier.padding((8f * scaleFactor).dp),
                      )
                    }
                  }
                }

                else -> {
                  // Standard TITLE_CONTENT: splits nicely if image/table/shapes exist
                  val hasRightMedia = !slide.imageUri.isNullOrBlank()
                  Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy((10f * scaleFactor).dp),
                  ) {
                    Column(
                      modifier = Modifier.weight(if (hasRightMedia) 1.3f else 1f),
                      verticalArrangement = Arrangement.spacedBy((4f * scaleFactor).dp),
                    ) {
                      SlideBulletColumn(
                        lines = slide.bodyLines,
                        placeholder = "• Nhập các ý chính của slide...",
                        editable = editable,
                        compactThumbnail = compactThumbnail,
                        textStyle = TextStyle(
                          fontFamily = slideFontFamily,
                          fontSize = (slide.bodyFontSizeSp * scaleFactor).sp,
                          fontWeight = if (slide.isBodyBold) FontWeight.Bold else FontWeight.Normal,
                          fontStyle = if (slide.isBodyItalic) FontStyle.Italic else FontStyle.Normal,
                          textDecoration = bodyDecoration,
                          color = bodyColor,
                          textAlign = textAlign,
                          lineHeight = ((slide.bodyFontSizeSp + 6) * scaleFactor).sp,
                        ),
                        entrance = slide.entranceAnimation,
                        emphasis = slide.emphasisAnimation,
                        revealedStepCount = revealedStepCount,
                        animationReplayKey = animationReplayKey,
                        showAnimationBadges = showAnimationBadges,
                        nextStepIndex = ::nextStepIndex,
                        onLinesChange = { onSlideChange(slide.copy(bodyLines = it)) },
                        testTag = "ppt_slide_body_input",
                      )

                      // Shapes, Legacy shapeTag, and Table below bullets
                      SlideVisualExtras(
                        slide = slide.copy(imageUri = null), // Image rendered in right column
                        headerColor = headerColor,
                        accentColor = accentColor,
                        bodyColor = bodyColor,
                        slideFontFamily = slideFontFamily,
                        scaleFactor = scaleFactor,
                        editable = editable,
                        compactThumbnail = compactThumbnail,
                        revealedStepCount = revealedStepCount,
                        animationReplayKey = animationReplayKey,
                        showAnimationBadges = showAnimationBadges,
                        nextStepIndex = ::nextStepIndex,
                        onRemoveShape = onRemoveShape,
                        onRemoveImage = onRemoveImage,
                      )
                    }

                    if (hasRightMedia) {
                      val imgStep = nextStepIndex()
                      AnimatedSlideElement(
                        stepIndex = imgStep,
                        revealedStepCount = revealedStepCount,
                        entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
                        emphasis = SlideEmphasisAnimation.NONE,
                        replayKey = animationReplayKey,
                        showBadge = showAnimationBadges && !compactThumbnail,
                        modifier = Modifier.weight(0.9f),
                      ) {
                        SlideImageCard(
                          imageUri = slide.imageUri!!,
                          editable = editable && !compactThumbnail,
                          onRemove = onRemoveImage,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // Footer & Slide Number Strip
        if ((showSlideNumbers || showFooter) && !compactThumbnail) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (showFooter) footerText else "",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = bodyColor.copy(alpha = 0.55f),
            )
            if (showSlideNumbers) {
              Text(
                text = "$slideNumber / $totalSlides",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.SemiBold,
                ),
                color = bodyColor.copy(alpha = 0.65f),
              )
            }
          }
        }
      }

      // Hidden Slide Indicator Badge (only in editor/thumbnail view)
      if (slide.isHidden && (editable || compactThumbnail)) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xCC0F172A),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(if (compactThumbnail) 4.dp else 8.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.VisibilityOff,
              contentDescription = "Slide đang ẩn",
              tint = Color.White,
              modifier = Modifier.size(if (compactThumbnail) 11.dp else 14.dp),
            )
            if (!compactThumbnail) {
              Spacer(modifier = Modifier.width(4.dp))
              Text("Đang ẩn", style = MaterialTheme.typography.labelSmall, color = Color.White, fontSize = 10.sp)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SlideBulletColumn(
  lines: List<String>,
  placeholder: String,
  editable: Boolean,
  compactThumbnail: Boolean,
  textStyle: TextStyle,
  entrance: SlideEntranceAnimation,
  emphasis: SlideEmphasisAnimation,
  revealedStepCount: Int,
  animationReplayKey: Int,
  showAnimationBadges: Boolean,
  nextStepIndex: () -> Int,
  onLinesChange: (List<String>) -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  if (editable) {
    SlideEditableText(
      value = lines.joinToString("\n"),
      placeholder = placeholder,
      editable = true,
      textStyle = textStyle,
      onValueChange = { onLinesChange(it.split("\n")) },
      testTag = testTag,
      modifier = modifier.fillMaxWidth(),
    )
  } else {
    Column(
      modifier = modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(if (compactThumbnail) 2.dp else 5.dp),
    ) {
      lines.filter { it.isNotBlank() }.forEach { line ->
        val step = nextStepIndex()
        AnimatedSlideElement(
          stepIndex = step,
          revealedStepCount = revealedStepCount,
          entrance = if (compactThumbnail) SlideEntranceAnimation.NONE else entrance,
          emphasis = if (compactThumbnail) SlideEmphasisAnimation.NONE else emphasis,
          replayKey = animationReplayKey,
          showBadge = showAnimationBadges && !compactThumbnail,
        ) {
          Text(
            text = line,
            style = textStyle,
            maxLines = if (compactThumbnail) 2 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }
}

@Composable
private fun SlideVisualExtras(
  slide: SlideData,
  headerColor: Color,
  accentColor: Color,
  bodyColor: Color,
  slideFontFamily: androidx.compose.ui.text.font.FontFamily,
  scaleFactor: Float,
  editable: Boolean,
  compactThumbnail: Boolean,
  revealedStepCount: Int,
  animationReplayKey: Int,
  showAnimationBadges: Boolean,
  nextStepIndex: () -> Int,
  onRemoveShape: (String) -> Unit,
  onRemoveImage: () -> Unit,
) {
  // Legacy shapeTag support
  if (!slide.shapeTag.isNullOrBlank()) {
    val step = nextStepIndex()
    AnimatedSlideElement(
      stepIndex = step,
      revealedStepCount = revealedStepCount,
      entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
      emphasis = if (editable || compactThumbnail) SlideEmphasisAnimation.NONE else slide.emphasisAnimation,
      replayKey = animationReplayKey,
      showBadge = showAnimationBadges && !compactThumbnail,
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
      ) {
        Text(
          text = slide.shapeTag,
          style = TextStyle(
            fontFamily = slideFontFamily,
            fontSize = (11.5f * scaleFactor).sp,
            fontWeight = FontWeight.Bold,
            color = headerColor,
          ),
          modifier = Modifier.padding(horizontal = (10f * scaleFactor).dp, vertical = (4f * scaleFactor).dp),
        )
      }
    }
  }

  // Embedded Shapes / Callouts
  if (slide.shapes.isNotEmpty()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy((6f * scaleFactor).dp),
    ) {
      slide.shapes.take(3).forEach { shape ->
        val step = nextStepIndex()
        AnimatedSlideElement(
          stepIndex = step,
          revealedStepCount = revealedStepCount,
          entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
          emphasis = if (editable || compactThumbnail) SlideEmphasisAnimation.NONE else slide.emphasisAnimation,
          replayKey = animationReplayKey,
          showBadge = showAnimationBadges && !compactThumbnail,
          modifier = Modifier.weight(1f),
        ) {
          SlideShapeCard(
            shape = shape,
            scaleFactor = scaleFactor,
            editable = editable && !compactThumbnail,
            onRemove = { onRemoveShape(shape.id) },
          )
        }
      }
    }
  }

  // Embedded Table
  if (slide.tableRows.isNotEmpty()) {
    val step = nextStepIndex()
    AnimatedSlideElement(
      stepIndex = step,
      revealedStepCount = revealedStepCount,
      entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
      emphasis = SlideEmphasisAnimation.NONE,
      replayKey = animationReplayKey,
      showBadge = showAnimationBadges && !compactThumbnail,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape((6f * scaleFactor).dp))
          .border(0.8.dp, headerColor.copy(alpha = 0.35f), RoundedCornerShape((6f * scaleFactor).dp)),
      ) {
        slide.tableRows.take(12).forEachIndexed { rIdx, row ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(if (rIdx == 0) headerColor.copy(alpha = 0.14f) else Color.Transparent),
          ) {
            row.forEach { cell ->
              Box(
                modifier = Modifier
                  .weight(1f)
                  .border(0.5.dp, headerColor.copy(alpha = 0.2f))
                  .padding(horizontal = (5f * scaleFactor).dp, vertical = (3f * scaleFactor).dp),
              ) {
                Text(
                  text = cell,
                  style = TextStyle(
                    fontFamily = slideFontFamily,
                    fontSize = (10.5f * scaleFactor).sp,
                    fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                    color = bodyColor,
                  ),
                  maxLines = if (compactThumbnail) 1 else 3,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }

  // Embedded Image (for BLANK layout where image isn't in right split)
  if (!slide.imageUri.isNullOrBlank()) {
    val step = nextStepIndex()
    AnimatedSlideElement(
      stepIndex = step,
      revealedStepCount = revealedStepCount,
      entrance = if (editable || compactThumbnail) SlideEntranceAnimation.NONE else slide.entranceAnimation,
      emphasis = SlideEmphasisAnimation.NONE,
      replayKey = animationReplayKey,
      showBadge = showAnimationBadges && !compactThumbnail,
    ) {
      SlideImageCard(
        imageUri = slide.imageUri,
        editable = editable && !compactThumbnail,
        onRemove = onRemoveImage,
      )
    }
  }
}

@Composable
private fun SlideShapeCard(
  shape: SlideShapeItem,
  scaleFactor: Float,
  editable: Boolean,
  onRemove: () -> Unit,
) {
  val fill = parseHexColorSafe(shape.fillHex, Color(0xFFFEF3C7))
  val txtColor = parseHexColorSafe(shape.textHex, Color(0xFF92400E))
  val shapeRadius = when (shape.kind) {
    SlideShapeKind.RECTANGLE -> 2.dp
    SlideShapeKind.PILL_BADGE -> 999.dp
    SlideShapeKind.ROUNDED_CARD, SlideShapeKind.CALLOUT, SlideShapeKind.STAR_HIGHLIGHT -> (10f * scaleFactor).dp
  }
  Surface(
    shape = RoundedCornerShape(shapeRadius),
    color = fill,
    border = BorderStroke(1.dp, txtColor.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = (8f * scaleFactor).dp, vertical = (5f * scaleFactor).dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (shape.kind == SlideShapeKind.STAR_HIGHLIGHT) {
        Icon(Icons.Rounded.Star, contentDescription = null, tint = txtColor, modifier = Modifier.size((14f * scaleFactor).dp))
      } else if (shape.kind == SlideShapeKind.CALLOUT) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = txtColor, modifier = Modifier.size((13f * scaleFactor).dp))
      }
      Text(
        text = shape.text,
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = (11f * scaleFactor).sp,
          fontWeight = FontWeight.SemiBold,
        ),
        color = txtColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (editable) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Xóa hình khối",
          tint = txtColor.copy(alpha = 0.7f),
          modifier = Modifier
            .size(15.dp)
            .clickable(onClick = onRemove),
        )
      }
    }
  }
}

@Composable
private fun SlideImageCard(
  imageUri: String,
  editable: Boolean,
  onRemove: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp, max = 140.dp)
      .clip(RoundedCornerShape(10.dp))
      .border(1.dp, Color(0x33000000), RoundedCornerShape(10.dp)),
  ) {
    AsyncImage(
      model = imageUri,
      contentDescription = "Hình ảnh trên slide",
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize(),
    )
    if (editable) {
      Surface(
        shape = CircleShape,
        color = Color(0xAA0F172A),
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(4.dp)
          .size(22.dp)
          .clickable(onClick = onRemove),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.Close, contentDescription = "Xóa ảnh", tint = Color.White, modifier = Modifier.size(14.dp))
        }
      }
    }
  }
}

@Composable
private fun SlideEditableText(
  value: String,
  placeholder: String,
  editable: Boolean,
  textStyle: TextStyle,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  testTag: String = "",
) {
  if (editable) {
    Box(modifier = modifier.fillMaxWidth()) {
      if (value.isEmpty()) {
        Text(
          text = placeholder,
          style = textStyle.copy(color = textStyle.color.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = textStyle,
        cursorBrush = SolidColor(SlideOrange),
        modifier = Modifier
          .fillMaxWidth()
          .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
      )
    }
  } else {
    Text(
      text = value,
      style = textStyle,
      modifier = modifier.fillMaxWidth(),
    )
  }
}

@Composable
fun AnimatedSlideElement(
  stepIndex: Int,
  revealedStepCount: Int,
  entrance: SlideEntranceAnimation,
  emphasis: SlideEmphasisAnimation,
  replayKey: Int,
  showBadge: Boolean,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val isRevealed = stepIndex <= revealedStepCount
  val progress = remember(stepIndex, entrance, replayKey) {
    Animatable(if (entrance == SlideEntranceAnimation.NONE) 1f else 0f)
  }

  LaunchedEffect(isRevealed, entrance, replayKey) {
    if (!isRevealed) {
      progress.snapTo(0f)
    } else {
      when (entrance) {
        SlideEntranceAnimation.NONE, SlideEntranceAnimation.APPEAR -> progress.snapTo(1f)
        SlideEntranceAnimation.BOUNCE -> {
          progress.snapTo(0f)
          progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessLow,
            ),
          )
        }
        else -> {
          progress.snapTo(0f)
          progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
          )
        }
      }
    }
  }

  val infiniteTransition = rememberInfiniteTransition(label = "emphasis_$stepIndex")
  val emphasisPhase by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "emphasis_phase",
  )

  val p = progress.value
  val emphasisScale = when {
    !isRevealed || p < 0.99f -> 1f
    emphasis == SlideEmphasisAnimation.PULSE -> 1f + 0.035f * emphasisPhase
    emphasis == SlideEmphasisAnimation.GROW -> 1f + 0.06f * emphasisPhase
    else -> 1f
  }
  val highlightAlpha = if (isRevealed && p >= 0.99f && emphasis == SlideEmphasisAnimation.HIGHLIGHT) {
    0.18f * emphasisPhase
  } else 0f

  Box(modifier = modifier) {
    Box(
      modifier = Modifier
        .then(
          if (entrance == SlideEntranceAnimation.WIPE && isRevealed && p < 1f) {
            Modifier.drawWithContent {
              clipRect(right = size.width * p.coerceIn(0f, 1f)) {
                this@drawWithContent.drawContent()
              }
            }
          } else Modifier
        )
        .graphicsLayer {
          if (!isRevealed) {
            alpha = 0f
            return@graphicsLayer
          }
          when (entrance) {
            SlideEntranceAnimation.NONE, SlideEntranceAnimation.APPEAR -> {
              alpha = 1f
              scaleX = emphasisScale
              scaleY = emphasisScale
            }
            SlideEntranceAnimation.FADE -> {
              alpha = p.coerceIn(0f, 1f)
              scaleX = emphasisScale
              scaleY = emphasisScale
            }
            SlideEntranceAnimation.FLY_IN -> {
              alpha = (p * 1.4f).coerceIn(0f, 1f)
              translationX = (1f - p) * 140f
              scaleX = emphasisScale
              scaleY = emphasisScale
            }
            SlideEntranceAnimation.FLOAT_IN -> {
              alpha = p.coerceIn(0f, 1f)
              translationY = (1f - p) * 54f
              scaleX = emphasisScale
              scaleY = emphasisScale
            }
            SlideEntranceAnimation.ZOOM_IN -> {
              alpha = p.coerceIn(0f, 1f)
              val s = (0.62f + 0.38f * p) * emphasisScale
              scaleX = s
              scaleY = s
            }
            SlideEntranceAnimation.BOUNCE -> {
              alpha = p.coerceIn(0f, 1f)
              val s = (0.55f + 0.45f * p) * emphasisScale
              scaleX = s
              scaleY = s
              translationY = (1f - p) * -28f
            }
            SlideEntranceAnimation.WIPE -> {
              alpha = 1f
              scaleX = emphasisScale
              scaleY = emphasisScale
            }
            SlideEntranceAnimation.SWIVEL -> {
              alpha = p.coerceIn(0f, 1f)
              rotationY = (1f - p) * 90f
              cameraDistance = 14f * density
              scaleX = emphasisScale
              scaleY = emphasisScale
            }
          }
        }
        .background(
          color = if (highlightAlpha > 0f) Color(0xFFFACC15).copy(alpha = highlightAlpha) else Color.Transparent,
          shape = RoundedCornerShape(6.dp),
        ),
    ) {
      content()
    }

    if (showBadge) {
      Surface(
        shape = RoundedCornerShape(4.dp),
        color = SlideOrange,
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(1.dp),
      ) {
        Text(
          text = stepIndex.toString(),
          style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
          ),
          color = Color.White,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
        )
      }
    }
  }
}
