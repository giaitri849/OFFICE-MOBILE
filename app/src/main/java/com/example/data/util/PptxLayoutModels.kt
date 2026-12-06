package com.example.data.util

import androidx.annotation.Keep
import kotlin.math.roundToInt

/**
 * Pure-Kotlin OOXML (.pptx) layout models preserving exact PC coordinates in EMU,
 * theme color inheritance, backgrounds, shapes, tables, images, speaker notes, and transitions.
 */
@Keep
object EmuMetrics {
  const val EMU_PER_INCH: Double = 914400.0
  const val EMU_PER_PT: Double = 12700.0
  /** 1 CSS pixel at 96 DPI = 914400 / 96 = 9525 EMU */
  const val EMU_PER_PX: Double = 9525.0

  const val DEFAULT_WIDTH_16_9_EMU: Long = 12192000L // 13.333 in -> 1280px
  const val DEFAULT_HEIGHT_16_9_EMU: Long = 6858000L // 7.5 in -> 720px
  const val DEFAULT_WIDTH_4_3_EMU: Long = 9144000L // 10.0 in -> 960px
  const val DEFAULT_HEIGHT_4_3_EMU: Long = 6858000L // 7.5 in -> 720px

  fun pxToEmu(px: Double): Long = (px * EMU_PER_PX).roundToInt().toLong()
  fun ptToEmu(pt: Float): Long = (pt.toDouble() * EMU_PER_PT).roundToInt().toLong()
  fun emuToPx(emu: Long): Double = emu.toDouble() / EMU_PER_PX
  fun emuToPt(emu: Long): Float = (emu.toDouble() / EMU_PER_PT).toFloat()
  fun ptToPx(pt: Float): Double = pt.toDouble() * (96.0 / 72.0)
  fun emuToPercent(value: Long, total: Long): Double {
    if (total <= 0L) return 0.0
    return (value.toDouble() / total.toDouble()) * 100.0
  }
}

@Keep
data class PptxThemePalette(
  val schemeColors: Map<String, String> = defaultSchemeColors(),
  val colorMap: Map<String, String> = defaultColorMap(),
  val majorFont: String = "Calibri",
  val minorFont: String = "Calibri",
) {
  fun resolveSchemeColor(name: String): String {
    val key = name.trim()
    val mapped = colorMap[key] ?: key
    return schemeColors[mapped] ?: schemeColors[key] ?: when (key) {
      "lt1", "bg1" -> "#FFFFFF"
      "dk1", "tx1" -> "#1F2937"
      "lt2", "bg2" -> "#E7E6E6"
      "dk2", "tx2" -> "#44546A"
      "accent1" -> "#4472C4"
      "accent2" -> "#ED7D31"
      "accent3" -> "#A5A5A5"
      "accent4" -> "#FFC000"
      "accent5" -> "#5B9BD5"
      "accent6" -> "#70AD47"
      "hlink" -> "#0563C1"
      "folHlink" -> "#954F72"
      else -> "#1F2937"
    }
  }

  companion object {
    fun defaultSchemeColors(): Map<String, String> = mapOf(
      "dk1" to "#000000",
      "lt1" to "#FFFFFF",
      "dk2" to "#44546A",
      "lt2" to "#E7E6E6",
      "accent1" to "#4472C4",
      "accent2" to "#ED7D31",
      "accent3" to "#A5A5A5",
      "accent4" to "#FFC000",
      "accent5" to "#5B9BD5",
      "accent6" to "#70AD47",
      "hlink" to "#0563C1",
      "folHlink" to "#954F72",
    )

    fun defaultColorMap(): Map<String, String> = mapOf(
      "bg1" to "lt1",
      "tx1" to "dk1",
      "bg2" to "lt2",
      "tx2" to "dk2",
      "accent1" to "accent1",
      "accent2" to "accent2",
      "accent3" to "accent3",
      "accent4" to "accent4",
      "accent5" to "accent5",
      "accent6" to "accent6",
      "hlink" to "hlink",
      "folHlink" to "folHlink",
    )
  }
}

@Keep
data class PptxGradientStop(
  val positionPercent: Float,
  val hexColor: String,
  val alpha: Float = 1f,
)

@Keep
sealed interface PptxFill {
  @Keep data object None : PptxFill
  @Keep data class Solid(val hexColor: String, val alpha: Float = 1f) : PptxFill
  @Keep data class Gradient(
    val stops: List<PptxGradientStop>,
    val angleDeg: Float = 135f,
  ) : PptxFill
  @Keep data class Image(val mediaFileName: String) : PptxFill
}

@Keep
sealed interface PptxBackground {
  @Keep data class Solid(val hexColor: String) : PptxBackground
  @Keep data class Gradient(
    val stops: List<PptxGradientStop>,
    val angleDeg: Float = 135f,
  ) : PptxBackground
  @Keep data class Image(
    val mediaFileName: String,
    val fallbackHex: String = "#FFFFFF",
  ) : PptxBackground
}

@Keep
data class PptxInsets(
  val leftPt: Float = 7.2f,
  val topPt: Float = 3.6f,
  val rightPt: Float = 7.2f,
  val bottomPt: Float = 3.6f,
)

@Keep
data class PptxChartData(
  val chartType: String = "column", // column, bar, line, pie
  val title: String = "Biểu đồ doanh số",
  val categories: List<String> = listOf("Quý 1", "Quý 2", "Quý 3", "Quý 4"),
  val values: List<Float> = listOf(42f, 68f, 55f, 84f),
  val seriesColorHex: String = "#2563EB",
)

@Keep
data class PptxTextRun(
  val text: String,
  val fontSizePt: Float = 18f,
  val isBold: Boolean = false,
  val isItalic: Boolean = false,
  val isUnderline: Boolean = false,
  val isStrike: Boolean = false,
  val colorHex: String = "#1F2937",
  val colorAlpha: Float = 1f,
  val fontFamily: String? = null,
  val isLineBreak: Boolean = false,
  val hyperlink: PptxHyperlinkAction? = null,
  val highlightColorHex: String? = null,
  val hasShadow: Boolean = false,
)

@Keep
data class PptxParagraph(
  val runs: List<PptxTextRun> = emptyList(),
  val alignment: String = "left", // left, center, right, justify
  val level: Int = 0,
  val marginLeftPt: Float = 0f,
  val indentPt: Float = 0f,
  val bulletChar: String? = null,
  val autoNumType: String? = null,
  val autoNumStartAt: Int = 1,
  val spaceBeforePt: Float = 0f,
  val spaceAfterPt: Float = 4f,
  val lineSpacingPercent: Float? = null,
)

@Keep
sealed interface PptxElement {
  val spid: String
  val name: String
  val hyperlink: PptxHyperlinkAction?
  val xEmu: Long
  val yEmu: Long
  val cxEmu: Long
  val cyEmu: Long
  val rotationDeg: Float
  val flipH: Boolean
  val flipV: Boolean
}

@Keep
data class PptxShapeElement(
  override val spid: String = "",
  override val name: String = "",
  override val hyperlink: PptxHyperlinkAction? = null,
  override val xEmu: Long,
  override val yEmu: Long,
  override val cxEmu: Long,
  override val cyEmu: Long,
  override val rotationDeg: Float = 0f,
  override val flipH: Boolean = false,
  override val flipV: Boolean = false,
  val presetGeom: String = "rect",
  val cornerRadiusRatio: Float? = null,
  val fill: PptxFill = PptxFill.None,
  val strokeColorHex: String? = null,
  val strokeAlpha: Float = 1f,
  val strokeWidthPt: Float = 0f,
  val strokeDash: String? = null,
  val headArrow: Boolean = false,
  val tailArrow: Boolean = false,
  val isConnector: Boolean = false,
  val paragraphs: List<PptxParagraph> = emptyList(),
  val verticalAlign: String = "top", // top, middle, bottom
  val insets: PptxInsets = PptxInsets(),
  val wordWrap: Boolean = true,
  val hasShadow: Boolean = false,
  val chartData: PptxChartData? = null,
) : PptxElement

@Keep
data class PptxImageElement(
  override val spid: String = "",
  override val name: String = "",
  override val hyperlink: PptxHyperlinkAction? = null,
  override val xEmu: Long,
  override val yEmu: Long,
  override val cxEmu: Long,
  override val cyEmu: Long,
  override val rotationDeg: Float = 0f,
  override val flipH: Boolean = false,
  override val flipV: Boolean = false,
  val mediaFileName: String,
  val cropLeftPct: Float = 0f,
  val cropTopPct: Float = 0f,
  val cropRightPct: Float = 0f,
  val cropBottomPct: Float = 0f,
  val presetGeom: String? = null,
  val strokeColorHex: String? = null,
  val strokeWidthPt: Float = 0f,
  val mediaKind: String? = null, // "audio" | "video" | null
  val mediaSourceFileName: String? = null,
  val autoPlay: Boolean = false,
  val loop: Boolean = false,
  val mute: Boolean = false,
) : PptxElement

@Keep
data class PptxCellBorder(
  val colorHex: String,
  val widthPt: Float = 0.75f,
  val dash: String? = null,
)

@Keep
data class PptxTableCell(
  val gridSpan: Int = 1,
  val rowSpan: Int = 1,
  val hMerge: Boolean = false,
  val vMerge: Boolean = false,
  val fillHex: String? = null,
  val fillAlpha: Float = 1f,
  val borderTop: PptxCellBorder? = null,
  val borderRight: PptxCellBorder? = null,
  val borderBottom: PptxCellBorder? = null,
  val borderLeft: PptxCellBorder? = null,
  val paragraphs: List<PptxParagraph> = emptyList(),
  val verticalAlign: String = "middle",
  val insets: PptxInsets = PptxInsets(5f, 3f, 5f, 3f),
)

@Keep
data class PptxTableRow(
  val heightEmu: Long = 370840L,
  val cells: List<PptxTableCell> = emptyList(),
)

@Keep
data class PptxTableElement(
  override val spid: String = "",
  override val name: String = "",
  override val hyperlink: PptxHyperlinkAction? = null,
  override val xEmu: Long,
  override val yEmu: Long,
  override val cxEmu: Long,
  override val cyEmu: Long,
  override val rotationDeg: Float = 0f,
  override val flipH: Boolean = false,
  override val flipV: Boolean = false,
  val colWidthsEmu: List<Long> = emptyList(),
  val rows: List<PptxTableRow> = emptyList(),
  val firstRowAccent: Boolean = true,
  val bandRows: Boolean = true,
) : PptxElement

@Keep
data class PptxSlidePage(
  val slideNumber: Int,
  val background: PptxBackground = PptxBackground.Solid("#FFFFFF"),
  val elements: List<PptxElement> = emptyList(),
  val speakerNotes: String = "",
  val transitionType: String = "fade",
  val transitionDurationMs: Int = 400,
  val transition: PptxTransitionSpec = PptxTransitionSpec(),
  val timeline: PptxSlideTimeline = PptxSlideTimeline(),
  val isHidden: Boolean = false,
  val headerText: String = "",
  val footerText: String = "",
  val showSlideNumber: Boolean = false,
  val layoutId: String = "title_and_content",
)

@Keep
data class PptxDeckDocument(
  val slideWidthEmu: Long = EmuMetrics.DEFAULT_WIDTH_16_9_EMU,
  val slideHeightEmu: Long = EmuMetrics.DEFAULT_HEIGHT_16_9_EMU,
  val slides: List<PptxSlidePage> = emptyList(),
  val theme: PptxThemePalette = PptxThemePalette(),
  val cacheDirPath: String? = null,
  val isLegacyPpt: Boolean = false,
  val loopSlideshow: Boolean = false,
  val useTimings: Boolean = true,
  val themeId: String = "office_standard",
  val variantIndex: Int = 0,
) {
  val aspectRatio: Float
    get() = if (slideHeightEmu > 0L) {
      (slideWidthEmu.toDouble() / slideHeightEmu.toDouble()).toFloat().coerceIn(0.5f, 3.0f)
    } else {
      16f / 9f
    }

  val canvasWidthPx: Int
    get() = EmuMetrics.emuToPx(slideWidthEmu).roundToInt().coerceIn(480, 2560)

  val canvasHeightPx: Int
    get() = EmuMetrics.emuToPx(slideHeightEmu).roundToInt().coerceIn(320, 1600)
}
