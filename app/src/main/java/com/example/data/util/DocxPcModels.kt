package com.example.data.util

import kotlin.math.roundToInt

/**
 * Pure-Kotlin OOXML Word (.docx) data models for Microsoft Word PC Layout & Mobile Reflow rendering.
 * Zero Apache POI, docx4j, or java.awt.* dependencies.
 */
data class DocxPageSetup(
  val pageWidthPx: Int = DEFAULT_A4_WIDTH_PX,
  val pageHeightPx: Int = DEFAULT_A4_HEIGHT_PX,
  val marginTopPx: Int = 96,
  val marginRightPx: Int = 96,
  val marginBottomPx: Int = 96,
  val marginLeftPx: Int = 96,
  val headerDistancePx: Int = 48,
  val footerDistancePx: Int = 48,
  val isLandscape: Boolean = false,
) {
  val contentWidthPx: Int
    get() = (pageWidthPx - marginLeftPx - marginRightPx).coerceAtLeast(240)

  val paperLabel: String
    get() {
      val orient = if (isLandscape) "Ngang" else "Đứng"
      val isLetter = (pageWidthPx in 805..828 && pageHeightPx in 1045..1068) ||
        (pageHeightPx in 805..828 && pageWidthPx in 1045..1068)
      val paper = if (isLetter) "Letter" else "A4"
      return "$paper $orient"
    }

  companion object {
    const val DEFAULT_A4_WIDTH_PX = 794 // 11906 twips * 96 / 1440
    const val DEFAULT_A4_HEIGHT_PX = 1123 // 16838 twips * 96 / 1440

    fun twipsToPx(twips: Int): Int = (twips * 96.0 / 1440.0).roundToInt()

    fun emuToPx(emu: Long): Int = (emu * 96.0 / 914400.0).roundToInt()
  }
}

data class DocxBorderEdge(
  val style: String = "none", // none, nil, single, double, dashed, dotted, thick
  val widthPx: Float = 1f,
  val colorHex: String = "#334155",
) {
  val isNone: Boolean
    get() = style.equals("none", ignoreCase = true) ||
      style.equals("nil", ignoreCase = true) ||
      style.isBlank()
}

data class DocxBorders(
  val top: DocxBorderEdge? = null,
  val right: DocxBorderEdge? = null,
  val bottom: DocxBorderEdge? = null,
  val left: DocxBorderEdge? = null,
  val insideH: DocxBorderEdge? = null,
  val insideV: DocxBorderEdge? = null,
)

data class DocxEmbeddedImage(
  val mediaFileName: String,
  val widthPx: Int,
  val heightPx: Int,
  val altText: String = "",
)

data class DocxTextRun(
  val text: String = "",
  val fontFamily: String? = null,
  val fontSizePt: Float = 12f,
  val isBold: Boolean = false,
  val isItalic: Boolean = false,
  val isUnderline: Boolean = false,
  val isStrike: Boolean = false,
  val isSuperscript: Boolean = false,
  val isSubscript: Boolean = false,
  val colorHex: String? = null,
  val highlightHex: String? = null,
  val shadingHex: String? = null,
  val isTab: Boolean = false,
  val isLineBreak: Boolean = false,
  val isPageBreak: Boolean = false,
  val image: DocxEmbeddedImage? = null,
)

sealed interface DocxBlock {
  val id: String
}

data class DocxParagraphBlock(
  override val id: String,
  val styleId: String? = null,
  val headingLevel: Int = 0, // 0 = normal, 1..3 = Heading 1..3
  val alignment: String = "left", // left, center, right, justify
  val spaceBeforePx: Int = 0,
  val spaceAfterPx: Int = 8,
  val lineHeightMultiple: Float = 1.25f,
  val indentLeftPx: Int = 0,
  val indentRightPx: Int = 0,
  val firstLineIndentPx: Int = 0,
  val shadingHex: String? = null,
  val borderBottom: DocxBorderEdge? = null,
  val listMarker: String? = null,
  val listLevel: Int = 0,
  val runs: List<DocxTextRun> = emptyList(),
) : DocxBlock {
  fun plainText(): String = buildString {
    if (!listMarker.isNullOrBlank()) {
      append(listMarker).append(' ')
    }
    runs.forEach { r ->
      when {
        r.isTab -> append('\t')
        r.isLineBreak -> append('\n')
        else -> append(r.text)
      }
    }
  }.trim()
}

data class DocxTableCell(
  val colSpan: Int = 1,
  val rowSpan: Int = 1,
  val widthPercent: Float? = null,
  val shadingHex: String? = null,
  val vAlign: String = "top", // top, middle, bottom
  val borders: DocxBorders = DocxBorders(),
  val blocks: List<DocxBlock> = emptyList(),
  val isVerticalMergeContinue: Boolean = false,
)

data class DocxTableRow(
  val cells: List<DocxTableCell> = emptyList(),
  val isHeaderRow: Boolean = false,
  val minHeightPx: Int? = null,
)

data class DocxTableBlock(
  override val id: String,
  val alignment: String = "left", // left, center, right
  val widthPercent: Float = 100f,
  val colWidthsPercent: List<Float> = emptyList(),
  val tableBorders: DocxBorders = DocxBorders(),
  val cellPaddingTopPx: Int = 4,
  val cellPaddingRightPx: Int = 6,
  val cellPaddingBottomPx: Int = 4,
  val cellPaddingLeftPx: Int = 6,
  val rows: List<DocxTableRow> = emptyList(),
) : DocxBlock

data class DocxHeadingTocItem(
  val anchorId: String,
  val level: Int, // 1..3
  val title: String,
)

data class DocxPcDocument(
  val title: String,
  val pageSetup: DocxPageSetup = DocxPageSetup(),
  val headers: List<DocxBlock> = emptyList(),
  val footers: List<DocxBlock> = emptyList(),
  val blocks: List<DocxBlock> = emptyList(),
  val headings: List<DocxHeadingTocItem> = emptyList(),
  val mediaCacheDirPath: String? = null,
)

sealed interface DocxParseResult {
  data class Success(val document: DocxPcDocument) : DocxParseResult
  data class LegacyDoc(val message: String) : DocxParseResult
  data class InvalidOrHtml(val message: String, val looksLikeHtml: Boolean) : DocxParseResult
  data class Error(val message: String) : DocxParseResult
}
