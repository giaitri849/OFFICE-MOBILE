package com.example.data.util

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.util.Xml
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class WordTableCell(
  val text: String = "",
  val colSpan: Int = 1,
  val isHeader: Boolean = false,
  val isBold: Boolean = false,
  val alignment: WordAlignment = WordAlignment.LEFT,
  val shadingHex: String? = null,
)

data class WordTableRow(
  val cells: List<WordTableCell>,
  val isHeaderRow: Boolean = false,
)

data class WordTableData(
  val rows: List<WordTableRow>,
  val columnWeights: List<Float> = emptyList(),
) {
  val columnCount: Int
    get() = rows.maxOfOrNull { row ->
      row.cells.sumOf { it.colSpan.coerceAtLeast(1) }
    }?.coerceAtLeast(1) ?: 1
}

data class WordParagraph(
  val id: String,
  val text: String,
  val isHeading: Boolean = false,
  val isBold: Boolean = false,
  val isItalic: Boolean = false,
  val isUnderline: Boolean = false,
  val isStrikethrough: Boolean = false,
  val isSuperscript: Boolean = false,
  val isSubscript: Boolean = false,
  val alignment: WordAlignment = WordAlignment.LEFT,
  val fontSizeSp: Int = 15,
  val fontFamilyName: String = "Sans",
  val colorHex: String = "#0F172A",
  val highlightHex: String? = null,
  val indentLevel: Int = 0,
  val firstLineIndent: Boolean = false,
  val hasBorderBox: Boolean = false,
  val comment: String? = null,
  val tableData: WordTableData? = null,
)

enum class WordAlignment(val labelVi: String) {
  LEFT("Trái"),
  CENTER("Giữa"),
  RIGHT("Phải"),
  JUSTIFY("Đều 2 bên"),
}

@Serializable
data class CellStyleData(
  val isBold: Boolean = false,
  val isItalic: Boolean = false,
  val isUnderline: Boolean = false,
  val isStrikethrough: Boolean = false,
  val fontSizeSp: Int = 13,
  val fontFamilyName: String = "Roboto",
  val bgHex: String? = null,
  val textHex: String? = null,
  val alignRight: Boolean = false,
  val alignCenter: Boolean = false,
  val wrapText: Boolean = true,
  val hasThickBorder: Boolean = false,
  val comment: String? = null,
  val numberFormat: CellNumberFormat = CellNumberFormat.GENERAL,
  val decimalPlaces: Int = 2,
)

@Serializable
enum class CellNumberFormat(val labelVi: String) {
  GENERAL("Thường"),
  DECIMAL("Thập phân"),
  CURRENCY("Tiền tệ (đ)"),
  PERCENT("Phần trăm (%)"),
  ACCOUNTING("Kế toán (₫)"),
  INTEGER("Số nguyên"),
}

data class WorksheetData(
  val name: String = "Sheet1",
  val rows: List<List<String>>,
  val styles: Map<Pair<Int, Int>, CellStyleData> = emptyMap(),
  val colWidthsDp: Map<Int, Int> = emptyMap(),
  val rowHeightsDp: Map<Int, Int> = emptyMap(),
)

data class SpreadsheetModel(
  val sheetName: String = "Sheet1",
  val rows: List<List<String>>,
  val styles: Map<Pair<Int, Int>, CellStyleData> = emptyMap(),
  val sheets: List<WorksheetData> = emptyList(),
  val activeSheetIndex: Int = 0,
) {
  fun allWorksheets(): List<WorksheetData> {
    if (sheets.isNotEmpty()) return sheets
    return listOf(WorksheetData(name = sheetName, rows = rows, styles = styles))
  }
}

@Serializable
enum class SlideThemeStyle(
  val labelVi: String,
  val headerHex: Long,
  val bgHex: Long,
  val titleHex: Long,
  val bodyHex: Long,
  val accentHex: Long = 0xFFD97706,
) {
  EDU_NAVY("Edu Navy", 0xFF0F2D6B, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF0F172A, 0xFF2563EB),
  OFFICE_CLASSIC("Office Chuẩn", 0xFFB7472A, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF1F2937, 0xFFD97706),
  MINIMAL_WHITE("Trắng Tối Giản", 0xFFEAF2FF, 0xFFFFFFFF, 0xFF0F2D6B, 0xFF1E293B, 0xFF2563EB),
  MIDNIGHT_PRO("Đêm Sang Trọng", 0xFF1E293B, 0xFF0F172A, 0xFFF8FAFC, 0xFFE2E8F0, 0xFF38BDF8),
  ACADEMIC_TEAL("Xanh Học Thuật", 0xFF0D5C63, 0xFFF8FCFC, 0xFFFFFFFF, 0xFF132A2E, 0xFF14B8A6),
  WARM_AMBER("Ấm Áp", 0xFFB45309, 0xFFFFFBF5, 0xFFFFFFFF, 0xFF292524, 0xFFF59E0B),
  EMERALD_FRESH("Lục Bảo", 0xFF065F46, 0xFFF0FDF4, 0xFFFFFFFF, 0xFF064E3B, 0xFF10B981),
  SLATE_PRO("Xám Chuyên Nghiệp", 0xFF334155, 0xFFF8FAFC, 0xFFFFFFFF, 0xFF0F172A, 0xFF6366F1),
}

@Serializable
enum class SlideTransitionType(val labelVi: String) {
  NONE("Không"),
  FADE("Mờ dần"),
  SLIDE("Đẩy (Push)"),
  WIPE("Gạt (Wipe)"),
  SPLIT("Tách đôi"),
  REVEAL("Hé lộ"),
  COVER("Che phủ"),
  ZOOM("Phóng to"),
  FLIP_3D("Lật 3D"),
  CUBE_3D("Khối 3D"),
  MORPH("Biến hình"),
}

@Serializable
enum class SlideTransitionDirection(val labelVi: String) {
  FROM_RIGHT("Từ phải"),
  FROM_LEFT("Từ trái"),
  FROM_BOTTOM("Từ dưới"),
  FROM_TOP("Từ trên"),
}

@Serializable
enum class SlideEntranceAnimation(val labelVi: String) {
  NONE("Không"),
  APPEAR("Xuất hiện"),
  FADE("Mờ dần"),
  FLY_IN("Bay vào"),
  FLOAT_IN("Trôi lên"),
  ZOOM_IN("Phóng to"),
  BOUNCE("Nảy đàn hồi"),
  WIPE("Gạt ngang"),
  SWIVEL("Xoay 3D"),
}

@Serializable
enum class SlideEmphasisAnimation(val labelVi: String) {
  NONE("Không"),
  PULSE("Nhịp đập"),
  GROW("Phóng nhẹ"),
  HIGHLIGHT("Tô sáng"),
}

@Serializable
enum class SlideAnimationTrigger(val labelVi: String) {
  ON_CLICK("Khi nhấn (Từng ý)"),
  AFTER_PREVIOUS("Tự động nối tiếp"),
  WITH_PREVIOUS("Cùng lúc"),
}

@Serializable
enum class SlideLayoutKind(val labelVi: String) {
  TITLE_CONTENT("Tiêu đề & Nội dung"),
  TITLE_ONLY("Trang bìa"),
  TWO_COLUMN("So sánh 2 cột"),
  QUOTE("Trích dẫn nổi bật"),
  SECTION_HEADER("Đầu chương"),
  BLANK("Trang trống"),
}

@Serializable
enum class SlideShapeKind(val labelVi: String) {
  RECTANGLE("Khung chữ nhật"),
  ROUNDED_CARD("Thẻ bo góc"),
  PILL_BADGE("Nhãn nổi bật"),
  CALLOUT("Ghi chú mũi tên"),
  STAR_HIGHLIGHT("Điểm nhấn sao"),
}

@Serializable
data class SlideShapeItem(
  val id: String,
  val kind: SlideShapeKind = SlideShapeKind.ROUNDED_CARD,
  val text: String = "Nội dung nhấn mạnh",
  val fillHex: String = "#FEF3C7",
  val textHex: String = "#92400E",
)

data class SlideData(
  val id: String,
  val title: String,
  val subtitle: String = "",
  val bodyLines: List<String> = emptyList(),
  val secondaryLines: List<String> = emptyList(),
  val layoutKind: SlideLayoutKind = SlideLayoutKind.TITLE_CONTENT,
  val shapeTag: String? = null,
  val noteText: String = "",
  val entranceAnimation: SlideEntranceAnimation = SlideEntranceAnimation.FADE,
  val fontFamilyName: String = "Plus Jakarta Sans",
  val transition: SlideTransitionType? = null,
  val transitionDurationMs: Int = 550,
  val transitionDirection: SlideTransitionDirection = SlideTransitionDirection.FROM_RIGHT,
  val animationTrigger: SlideAnimationTrigger = SlideAnimationTrigger.ON_CLICK,
  val emphasisAnimation: SlideEmphasisAnimation = SlideEmphasisAnimation.NONE,
  val autoAdvanceSeconds: Int = 0,
  val isHidden: Boolean = false,
  val isTitleBold: Boolean = true,
  val isBodyBold: Boolean = false,
  val isBodyItalic: Boolean = false,
  val isBodyUnderline: Boolean = false,
  val bodyAlignment: WordAlignment = WordAlignment.LEFT,
  val titleFontSizeSp: Int = 20,
  val bodyFontSizeSp: Int = 15,
  val titleColorHex: String? = null,
  val bodyColorHex: String? = null,
  val customBgHex: String? = null,
  val shapes: List<SlideShapeItem> = emptyList(),
  val tableRows: List<List<String>> = emptyList(),
  val imageUri: String? = null,
)

data class PresentationModel(
  val slides: List<SlideData>,
  val theme: SlideThemeStyle = SlideThemeStyle.EDU_NAVY,
  val transition: SlideTransitionType = SlideTransitionType.FADE,
  val showSlideNumbers: Boolean = true,
  val transitionDurationMs: Int = 550,
  val autoAdvanceSeconds: Int = 0,
  val loopContinuously: Boolean = false,
  val aspectRatioWide: Boolean = true,
  val showFooter: Boolean = false,
  val footerText: String = "Edu Office",
)

@Serializable
private data class SerializedCellStyleEntry(
  val r: Int,
  val c: Int,
  val style: CellStyleData,
)

@Serializable
private data class SerializedWorksheetMeta(
  val name: String,
  val styles: List<SerializedCellStyleEntry> = emptyList(),
  val colWidthsDp: Map<Int, Int> = emptyMap(),
  val rowHeightsDp: Map<Int, Int> = emptyMap(),
)

@Serializable
private data class SerializedWorkbookMeta(
  val activeSheetIndex: Int = 0,
  val sheets: List<SerializedWorksheetMeta> = emptyList(),
)

@Serializable
private data class SerializedSlideMeta(
  val id: String,
  val title: String,
  val subtitle: String = "",
  val bodyLines: List<String> = emptyList(),
  val secondaryLines: List<String> = emptyList(),
  val layoutKind: SlideLayoutKind = SlideLayoutKind.TITLE_CONTENT,
  val shapeTag: String? = null,
  val noteText: String = "",
  val entranceAnimation: SlideEntranceAnimation = SlideEntranceAnimation.FADE,
  val fontFamilyName: String = "Plus Jakarta Sans",
  val transition: SlideTransitionType? = null,
  val transitionDurationMs: Int = 550,
  val transitionDirection: SlideTransitionDirection = SlideTransitionDirection.FROM_RIGHT,
  val animationTrigger: SlideAnimationTrigger = SlideAnimationTrigger.ON_CLICK,
  val emphasisAnimation: SlideEmphasisAnimation = SlideEmphasisAnimation.NONE,
  val autoAdvanceSeconds: Int = 0,
  val isHidden: Boolean = false,
  val isTitleBold: Boolean = true,
  val isBodyBold: Boolean = false,
  val isBodyItalic: Boolean = false,
  val isBodyUnderline: Boolean = false,
  val bodyAlignmentName: String = WordAlignment.LEFT.name,
  val titleFontSizeSp: Int = 20,
  val bodyFontSizeSp: Int = 15,
  val titleColorHex: String? = null,
  val bodyColorHex: String? = null,
  val customBgHex: String? = null,
  val shapes: List<SlideShapeItem> = emptyList(),
  val tableRows: List<List<String>> = emptyList(),
  val imageUri: String? = null,
)

@Serializable
private data class SerializedPresentationMeta(
  val theme: SlideThemeStyle = SlideThemeStyle.EDU_NAVY,
  val transition: SlideTransitionType = SlideTransitionType.FADE,
  val showSlideNumbers: Boolean = true,
  val transitionDurationMs: Int = 550,
  val autoAdvanceSeconds: Int = 0,
  val loopContinuously: Boolean = false,
  val aspectRatioWide: Boolean = true,
  val showFooter: Boolean = false,
  val footerText: String = "Edu Office",
  val slides: List<SerializedSlideMeta> = emptyList(),
)

object OfficeXmlCodec {
  private const val MAX_ENTRY_BYTES = 5 * 1024 * 1024
  private val metaJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun readWordFile(file: File): List<WordParagraph> {
    if (!file.exists()) return defaultWordParagraphs("Tài liệu trống")
    val lower = file.name.lowercase()
    return when {
      lower.endsWith(".docx") -> readDocx(file)
      lower.endsWith(".doc") || lower.endsWith(".rtf") -> LegacyOfficeReader.readLegacyDocFile(file)
      else -> readPlainTextParagraphs(file)
    }
  }

  private const val WORD_XML_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

  fun tablePlainText(table: WordTableData): String =
    table.rows.joinToString("\n") { row ->
      row.cells.joinToString(" ") { it.text }
    }

  fun tableToMarkdown(table: WordTableData): String {
    if (table.rows.isEmpty()) return ""
    val lines = mutableListOf<String>()
    table.rows.forEachIndexed { rIdx, row ->
      val expanded = row.cells.flatMap { cell ->
        val safe = cell.text.replace("\n", " ").replace("|", "\\|")
        val span = cell.colSpan.coerceAtLeast(1)
        List(span) { idx -> if (idx == 0) safe else "" }
      }
      lines.add("| " + expanded.joinToString(" | ") + " |")
      if (rIdx == 0) {
        lines.add("| " + List(expanded.size.coerceAtLeast(1)) { "---" }.joinToString(" | ") + " |")
      }
    }
    return lines.joinToString("\n")
  }

  private fun isPipeTableLine(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.count { it == '|' } >= 2
  }

  private fun isMarkdownSeparatorLine(line: String): Boolean {
    val inner = line.trim().removePrefix("|").removeSuffix("|")
    val cells = inner.split("|").map { it.trim() }
    return cells.isNotEmpty() && cells.all { cell ->
      cell.isNotEmpty() && cell.all { ch -> ch == '-' || ch == ':' || ch == ' ' }
    }
  }

  private fun parsePipeTableCells(line: String): List<String> {
    val inner = line.trim().removePrefix("|").removeSuffix("|")
    return inner.split("|").map { it.trim().replace("\\|", "|") }
  }

  private fun normalizeTableRows(
    rawRows: List<WordTableRow>,
    rawColWidths: List<Int>,
  ): WordTableData {
    val maxCols = rawRows.maxOfOrNull { row ->
      row.cells.sumOf { it.colSpan.coerceAtLeast(1) }
    }?.coerceAtLeast(1) ?: 1

    val hasExplicitHeader = rawRows.any { it.isHeaderRow }
    val normalizedRows = rawRows.mapIndexed { rowIndex, row ->
      val usedCols = row.cells.sumOf { it.colSpan.coerceAtLeast(1) }
      val paddedCells = if (usedCols < maxCols) {
        row.cells + List(maxCols - usedCols) { WordTableCell(text = "") }
      } else {
        row.cells
      }
      val inferredHeader = if (hasExplicitHeader) {
        row.isHeaderRow
      } else {
        rowIndex == 0 && rawRows.size > 1 && paddedCells.any { it.isBold || it.shadingHex != null }
      }
      WordTableRow(
        cells = paddedCells.map { cell ->
          if (inferredHeader) cell.copy(isHeader = true, isBold = true) else cell
        },
        isHeaderRow = inferredHeader,
      )
    }

    val weights = if (rawColWidths.size == maxCols && rawColWidths.all { it > 0 }) {
      val total = rawColWidths.sum().toFloat().coerceAtLeast(1f)
      rawColWidths.map { (it / total).coerceAtLeast(0.05f) }
    } else {
      emptyList()
    }

    return WordTableData(rows = normalizedRows, columnWeights = weights)
  }

  private fun readPlainTextParagraphs(file: File): List<WordParagraph> {
    val bytes = LegacyOfficeReader.readBoundedFileBytes(file)
      ?: return listOf(WordParagraph(id = "p_0", text = ""))
    if (bytes.isEmpty()) return listOf(WordParagraph(id = "p_0", text = ""))
    if (LegacyOfficeReader.isZipBytes(bytes)) return readDocx(file)
    if (LegacyOfficeReader.isOle2Bytes(bytes)) return LegacyOfficeReader.readLegacyDocFile(file)
    val decoded = LegacyOfficeReader.decodeTextWithBom(bytes)
    if (decoded.trimStart().startsWith("{\\rtf", ignoreCase = true)) {
      val rtf = LegacyOfficeReader.parseRtfToParagraphs(decoded)
      if (rtf.isNotEmpty()) return rtf
    }
    val lines = decoded.replace("\r\n", "\n").replace('\r', '\n').lines()
    if (lines.isEmpty()) return listOf(WordParagraph(id = "p_0", text = ""))
    val isMarkdown = file.name.endsWith(".md", ignoreCase = true) ||
      file.name.endsWith(".markdown", ignoreCase = true)
    val out = mutableListOf<WordParagraph>()
    var i = 0
    while (i < lines.size) {
      if (isMarkdown && isPipeTableLine(lines[i])) {
        val tableLines = mutableListOf<String>()
        while (i < lines.size && isPipeTableLine(lines[i])) {
          tableLines.add(lines[i])
          i++
        }
        val dataLines = tableLines.filterNot { isMarkdownSeparatorLine(it) }
        if (dataLines.size >= 2) {
          val rows = dataLines.mapIndexed { rIdx, line ->
            val cells = parsePipeTableCells(line).map { cellText ->
              WordTableCell(
                text = cellText,
                isHeader = rIdx == 0,
                isBold = rIdx == 0,
              )
            }
            WordTableRow(cells = cells, isHeaderRow = rIdx == 0)
          }
          val table = normalizeTableRows(rows, emptyList())
          out.add(
            WordParagraph(
              id = "p_${out.size}",
              text = "",
              tableData = table,
            )
          )
        } else {
          tableLines.forEach { raw ->
            out.add(WordParagraph(id = "p_${out.size}", text = raw))
          }
        }
      } else {
        val raw = lines[i]
        val isHeading = isMarkdown && (raw.startsWith("# ") || raw.startsWith("## "))
        val text = if (isHeading) raw.removePrefix("## ").removePrefix("# ") else raw
        out.add(
          WordParagraph(
            id = "p_${out.size}",
            text = text,
            isHeading = isHeading,
            isBold = isHeading,
            fontSizeSp = if (isMarkdown && raw.startsWith("# ")) 20 else if (isMarkdown && raw.startsWith("## ")) 17 else 15,
          )
        )
        i++
      }
    }
    return out.ifEmpty { listOf(WordParagraph(id = "p_0", text = "")) }
  }



  private fun getWordAttr(parser: XmlPullParser, localName: String): String? =
    parser.getAttributeValue(WORD_XML_NS, localName)
      ?: parser.getAttributeValue(null, "w:$localName")
      ?: parser.getAttributeValue(null, localName)

  private fun isOoxmlToggleEnabled(parser: XmlPullParser): Boolean {
    val v = getWordAttr(parser, "val")?.trim()?.lowercase()
    return v == null || (v != "0" && v != "false" && v != "none" && v != "off")
  }

  private fun sanitizeHex6(raw: String?): String? {
    val clean = raw?.trim()?.removePrefix("#") ?: return null
    if (clean.equals("auto", ignoreCase = true) || clean.length != 6) return null
    return if (clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) "#${clean.uppercase()}" else null
  }

  fun readDocx(file: File): List<WordParagraph> {
    val result = mutableListOf<WordParagraph>()
    runCatching {
      ZipInputStream(file.inputStream()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
          if (entry.name == "word/document.xml") {
            val xmlBytes = readEntryBounded(zip)
            val parser = Xml.newPullParser().apply {
              setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            }

            // Paragraph state (outside tables)
            var inParagraph = false
            var inTextElement = false
            var currentText = StringBuilder()
            var isBold = false
            var isItalic = false
            var isUnderline = false
            var isStrikethrough = false
            var isHeading = false
            var alignment = WordAlignment.LEFT
            var fontSizeSp = 15
            var fontFamilyName = "Sans"
            var colorHex = "#0F172A"

            // Table state (supports top-level tables and safely flattens nested tables inside cells)
            var fallbackDepth = 0
            var tblDepth = 0
            var tableGridWidths = mutableListOf<Int>()
            var tableRows = mutableListOf<WordTableRow>()
            var inRow = false
            var rowIsHeader = false
            var rowCells = mutableListOf<WordTableCell>()
            var inCell = false
            var cellColSpan = 1
            var cellShadingHex: String? = null
            var cellBold = false
            var cellAlignment = WordAlignment.LEFT
            var cellParagraphs = mutableListOf<String>()
            var inCellParagraph = false
            var cellParaText = StringBuilder()

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT && result.size < 10000) {
              when (eventType) {
                XmlPullParser.START_TAG -> {
                  val tag = parser.name.substringAfter(':')
                  if (tag == "Fallback") {
                    fallbackDepth++
                    eventType = parser.next()
                    continue
                  }
                  if (fallbackDepth > 0) {
                    eventType = parser.next()
                    continue
                  }
                  when (tag) {
                    "tbl" -> {
                      tblDepth++
                      if (tblDepth == 1) {
                        tableGridWidths = mutableListOf()
                        tableRows = mutableListOf()
                      }
                    }
                    "gridCol" -> {
                      if (tblDepth == 1) {
                        val w = getWordAttr(parser, "w")?.toIntOrNull()
                        if (w != null && w > 0) tableGridWidths.add(w)
                      }
                    }
                    "tr" -> {
                      if (tblDepth == 1) {
                        inRow = true
                        rowIsHeader = false
                        rowCells = mutableListOf()
                      }
                    }
                    "tblHeader" -> {
                      if (tblDepth == 1 && inRow && isOoxmlToggleEnabled(parser)) {
                        rowIsHeader = true
                      }
                    }
                    "tc" -> {
                      if (tblDepth == 1 && inRow) {
                        inCell = true
                        cellColSpan = 1
                        cellShadingHex = null
                        cellBold = false
                        cellAlignment = WordAlignment.LEFT
                        cellParagraphs = mutableListOf()
                      }
                    }
                    "gridSpan" -> {
                      if (tblDepth == 1 && inCell) {
                        val span = getWordAttr(parser, "val")?.toIntOrNull()
                        if (span != null && span > 1) cellColSpan = span
                      }
                    }
                    "shd" -> {
                      if (tblDepth == 1 && inCell && !inCellParagraph) {
                        val fill = sanitizeHex6(getWordAttr(parser, "fill"))
                        if (fill != null && fill != "#FFFFFF") {
                          cellShadingHex = fill
                        }
                      }
                    }
                    "p" -> {
                      if (tblDepth >= 1 && inCell) {
                        inCellParagraph = true
                        cellParaText = StringBuilder()
                      } else if (tblDepth == 0) {
                        inParagraph = true
                        currentText = StringBuilder()
                        isBold = false
                        isItalic = false
                        isUnderline = false
                        isStrikethrough = false
                        isHeading = false
                        alignment = WordAlignment.LEFT
                        fontSizeSp = 15
                        fontFamilyName = "Sans"
                        colorHex = "#0F172A"
                      }
                    }
                    "t" -> {
                      if (inParagraph || inCellParagraph) {
                        inTextElement = true
                      }
                    }
                    "br", "cr" -> {
                      if (inCellParagraph) cellParaText.append('\n')
                      else if (inParagraph) currentText.append('\n')
                    }
                    "tab" -> {
                      if (inCellParagraph) cellParaText.append("  ")
                      else if (inParagraph) currentText.append("    ")
                    }
                    "b" -> {
                      if (isOoxmlToggleEnabled(parser)) {
                        if (inCellParagraph) cellBold = true
                        else if (inParagraph) isBold = true
                      }
                    }
                    "i" -> {
                      if (inParagraph && isOoxmlToggleEnabled(parser)) isItalic = true
                    }
                    "u" -> {
                      if (inParagraph && isOoxmlToggleEnabled(parser)) isUnderline = true
                    }
                    "strike" -> {
                      if (inParagraph && isOoxmlToggleEnabled(parser)) isStrikethrough = true
                    }
                    "color" -> {
                      if (inParagraph) {
                        val parsedHex = sanitizeHex6(getWordAttr(parser, "val"))
                        if (parsedHex != null) colorHex = parsedHex
                      }
                    }
                    "rFonts" -> if (inParagraph) {
                      val ascii = getWordAttr(parser, "ascii")
                        ?: getWordAttr(parser, "hAnsi")
                      if (!ascii.isNullOrBlank()) {
                        fontFamilyName = ascii
                      }
                    }
                    "pStyle" -> {
                      if (inParagraph) {
                        val styleVal = getWordAttr(parser, "val")
                        if (styleVal?.contains("Heading", ignoreCase = true) == true ||
                          styleVal?.contains("Title", ignoreCase = true) == true
                        ) {
                          isHeading = true
                          isBold = true
                          fontSizeSp = 19
                        }
                      }
                    }
                    "jc" -> {
                      val jcVal = getWordAttr(parser, "val")
                      val parsedAlign = when (jcVal?.lowercase()) {
                        "center" -> WordAlignment.CENTER
                        "right", "end" -> WordAlignment.RIGHT
                        "both" -> WordAlignment.JUSTIFY
                        else -> WordAlignment.LEFT
                      }
                      if (inCellParagraph) cellAlignment = parsedAlign
                      else if (inParagraph) alignment = parsedAlign
                    }
                    "sz" -> {
                      if (inParagraph) {
                        val szVal = getWordAttr(parser, "val")?.toIntOrNull()
                        if (szVal != null && szVal in 16..72) {
                          fontSizeSp = szVal / 2
                        }
                      }
                    }
                  }
                }
                XmlPullParser.TEXT -> {
                  if (fallbackDepth == 0 && inTextElement) {
                    if (inCellParagraph) cellParaText.append(parser.text)
                    else if (inParagraph) currentText.append(parser.text)
                  }
                }
                XmlPullParser.END_TAG -> {
                  val tag = parser.name.substringAfter(':')
                  if (tag == "Fallback") {
                    if (fallbackDepth > 0) fallbackDepth--
                    eventType = parser.next()
                    continue
                  }
                  if (fallbackDepth > 0) {
                    eventType = parser.next()
                    continue
                  }
                  when (tag) {
                    "t" -> inTextElement = false
                    "p" -> {
                      if (inCellParagraph) {
                        inCellParagraph = false
                        inTextElement = false
                        val pStr = cellParaText.toString().trimEnd()
                        if (pStr.isNotEmpty() || cellParagraphs.isNotEmpty()) {
                          cellParagraphs.add(pStr)
                        }
                      } else if (inParagraph) {
                        inParagraph = false
                        inTextElement = false
                        val textValue = currentText.toString()
                        result.add(
                          WordParagraph(
                            id = "p_${result.size}",
                            text = textValue,
                            isHeading = isHeading,
                            isBold = isBold,
                            isItalic = isItalic,
                            isUnderline = isUnderline,
                            isStrikethrough = isStrikethrough,
                            alignment = alignment,
                            fontSizeSp = fontSizeSp,
                            fontFamilyName = fontFamilyName,
                            colorHex = colorHex,
                          )
                        )
                      }
                    }
                    "tc" -> {
                      if (tblDepth == 1 && inCell) {
                        inCell = false
                        val joined = cellParagraphs.dropLastWhile { it.isEmpty() }.joinToString("\n")
                        rowCells.add(
                          WordTableCell(
                            text = joined,
                            colSpan = cellColSpan,
                            isHeader = rowIsHeader,
                            isBold = cellBold || rowIsHeader,
                            alignment = cellAlignment,
                            shadingHex = cellShadingHex,
                          )
                        )
                      }
                    }
                    "tr" -> {
                      if (tblDepth == 1 && inRow) {
                        inRow = false
                        if (rowCells.isNotEmpty()) {
                          tableRows.add(
                            WordTableRow(
                              cells = rowCells.toList(),
                              isHeaderRow = rowIsHeader,
                            )
                          )
                        }
                      }
                    }
                    "tbl" -> {
                      if (tblDepth == 1) {
                        if (tableRows.isNotEmpty()) {
                          val normalized = normalizeTableRows(tableRows, tableGridWidths)
                          result.add(
                            WordParagraph(
                              id = "p_${result.size}",
                              text = "",
                              tableData = normalized,
                            )
                          )
                        }
                      }
                      if (tblDepth > 0) tblDepth--
                    }
                  }
                }
              }
              eventType = parser.next()
            }
            break
          }
          entry = zip.nextEntry
        }
      }
    }
    return if (result.isEmpty()) listOf(WordParagraph(id = "p_0", text = "")) else result
  }

  fun writeDocx(file: File, paragraphs: List<WordParagraph>) {
    val contentTypes = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
        <Default Extension="xml" ContentType="application/xml"/>
        <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
      </Types>
    """.trimIndent()

    val rootRels = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
      </Relationships>
    """.trimIndent()

    val docBody = buildString {
      paragraphs.forEach { p ->
        val table = p.tableData
        if (table != null) {
          val colCount = table.columnCount
          val totalTwips = 9600
          val colTwips = if (table.columnWeights.size == colCount && table.columnWeights.sum() > 0f) {
            val weightSum = table.columnWeights.sum()
            table.columnWeights.map { ((it / weightSum) * totalTwips).toInt().coerceAtLeast(600) }
          } else {
            List(colCount) { (totalTwips / colCount).coerceAtLeast(600) }
          }

          append("<w:tbl>")
          append("<w:tblPr>")
          append("<w:tblW w:w=\"$totalTwips\" w:type=\"dxa\"/>")
          append("<w:tblBorders>")
          append("<w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
          append("<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
          append("<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
          append("<w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
          append("<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
          append("<w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
          append("</w:tblBorders>")
          append("</w:tblPr>")
          append("<w:tblGrid>")
          colTwips.forEach { w -> append("<w:gridCol w:w=\"$w\"/>") }
          append("</w:tblGrid>")

          table.rows.forEach { row ->
            append("<w:tr>")
            if (row.isHeaderRow) {
              append("<w:trPr><w:tblHeader/></w:trPr>")
            }
            var colCursor = 0
            row.cells.forEach { cell ->
              val span = cell.colSpan.coerceAtLeast(1)
              val spanWidth = (colCursor until (colCursor + span).coerceAtMost(colTwips.size))
                .sumOf { colTwips[it] }
                .coerceAtLeast(600)
              colCursor += span

              append("<w:tc>")
              append("<w:tcPr>")
              append("<w:tcW w:w=\"$spanWidth\" w:type=\"dxa\"/>")
              if (span > 1) {
                append("<w:gridSpan w:val=\"$span\"/>")
              }
              val shd = cell.shadingHex?.removePrefix("#")?.takeIf { it.length == 6 }
                ?: if (row.isHeaderRow || cell.isHeader) "EBF2FF" else null
              if (shd != null) {
                append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$shd\"/>")
              }
              append("</w:tcPr>")

              val jc = when (cell.alignment) {
                WordAlignment.LEFT -> "left"
                WordAlignment.CENTER -> "center"
                WordAlignment.RIGHT -> "right"
                WordAlignment.JUSTIFY -> "both"
              }
              val cellLines = cell.text.split("\n")
              cellLines.forEach { line ->
                append("<w:p>")
                append("<w:pPr><w:jc w:val=\"$jc\"/></w:pPr>")
                append("<w:r>")
                append("<w:rPr>")
                if (cell.isBold || cell.isHeader || row.isHeaderRow) append("<w:b/>")
                append("<w:sz w:val=\"22\"/>")
                append("</w:rPr>")
                append("<w:t xml:space=\"preserve\">${escapeXml(line)}</w:t>")
                append("</w:r>")
                append("</w:p>")
              }
              append("</w:tc>")
            }
            append("</w:tr>")
          }
          append("</w:tbl>")
        } else {
          append("<w:p>")
          append("<w:pPr>")
          if (p.isHeading) {
            append("<w:pStyle w:val=\"Heading1\"/>")
          }
          val jc = when (p.alignment) {
            WordAlignment.LEFT -> "left"
            WordAlignment.CENTER -> "center"
            WordAlignment.RIGHT -> "right"
            WordAlignment.JUSTIFY -> "both"
          }
          append("<w:jc w:val=\"$jc\"/>")
          append("</w:pPr>")
          append("<w:r>")
          append("<w:rPr>")
          if (p.fontFamilyName.isNotBlank() && p.fontFamilyName != "Sans") {
            val safeFont = escapeXml(p.fontFamilyName)
            append("<w:rFonts w:ascii=\"$safeFont\" w:hAnsi=\"$safeFont\"/>")
          }
          if (p.isBold || p.isHeading) append("<w:b/>")
          if (p.isItalic) append("<w:i/>")
          if (p.isUnderline) append("<w:u w:val=\"single\"/>")
          if (p.isStrikethrough) append("<w:strike/>")
          val hex = p.colorHex.removePrefix("#").takeIf { it.length == 6 && !it.equals("0F172A", true) }
          if (hex != null) {
            append("<w:color w:val=\"$hex\"/>")
          }
          append("<w:sz w:val=\"${(p.fontSizeSp * 2).coerceIn(20, 64)}\"/>")
          append("</w:rPr>")
          append("<w:t xml:space=\"preserve\">${escapeXml(p.text)}</w:t>")
          append("</w:r>")
          append("</w:p>")
        }
      }
    }

    val documentXml = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
        <w:body>
          $docBody
          <w:sectPr><w:pgSz w:w="11906" w:h="16838"/></w:sectPr>
        </w:body>
      </w:document>
    """.trimIndent()

    ZipOutputStream(FileOutputStream(file)).use { zip ->
      writeZipEntry(zip, "[Content_Types].xml", contentTypes)
      writeZipEntry(zip, "_rels/.rels", rootRels)
      writeZipEntry(zip, "word/document.xml", documentXml)
    }
  }

  fun readSpreadsheetFile(file: File): SpreadsheetModel {
    if (!file.exists()) return defaultSpreadsheet()
    val lower = file.name.lowercase()
    return when {
      lower.endsWith(".xlsx") || lower.endsWith(".xlsm") -> readXlsx(file)
      lower.endsWith(".xls") -> LegacyOfficeReader.readLegacyXlsFile(file)
      lower.endsWith(".csv") || lower.endsWith(".tsv") -> readCsv(file)
      else -> {
        val bytes = LegacyOfficeReader.readBoundedFileBytes(file, 512)
        when {
          bytes != null && LegacyOfficeReader.isZipBytes(bytes) -> readXlsx(file)
          bytes != null && LegacyOfficeReader.isOle2Bytes(bytes) -> LegacyOfficeReader.readLegacyXlsFile(file)
          else -> readCsv(file)
        }
      }
    }
  }

  fun readCsv(file: File): SpreadsheetModel {
    val emptySheetName = file.nameWithoutExtension.ifBlank { "Sheet1" }
    val bytes = LegacyOfficeReader.readBoundedFileBytes(file)
      ?: return SpreadsheetModel(sheetName = emptySheetName, rows = listOf(listOf("")))
    val rawLines = LegacyOfficeReader.decodeTextWithBom(bytes)
      .replace("\r\n", "\n")
      .replace('\r', '\n')
      .lines()
      .dropLastWhile { it.isEmpty() }
    if (rawLines.isEmpty()) {
      return SpreadsheetModel(sheetName = emptySheetName, rows = listOf(listOf("")))
    }
    val firstNonBlank = rawLines.firstOrNull { it.isNotBlank() }.orEmpty()
    val useTab = file.name.endsWith(".tsv", ignoreCase = true) ||
      (firstNonBlank.count { it == '\t' } > firstNonBlank.count { it == ',' })
    val parsedRows = rawLines.map { line ->
      if (useTab) line.split('\t') else parseCsvLine(line)
    }
    val colCount = (parsedRows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
    val normalized = parsedRows.map { src ->
      List(colCount) { c -> src.getOrElse(c) { "" } }
    }
    return SpreadsheetModel(
      sheetName = emptySheetName,
      rows = normalized,
      sheets = listOf(WorksheetData(name = emptySheetName, rows = normalized)),
      activeSheetIndex = 0,
    )
  }

  fun readXlsx(file: File): SpreadsheetModel {
    val sharedStrings = mutableListOf<String>()
    val sheetEntries = mutableMapOf<String, ByteArray>()
    var workbookBytes: ByteArray? = null
    var workbookRelsBytes: ByteArray? = null
    var eduMetaBytes: ByteArray? = null

    runCatching {
      ZipInputStream(file.inputStream()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
          when {
            entry.name == "xl/sharedStrings.xml" -> {
              val bytes = readEntryBounded(zip)
              sharedStrings.addAll(parseXlsxSharedStrings(bytes))
            }
            entry.name == "xl/workbook.xml" -> {
              workbookBytes = readEntryBounded(zip)
            }
            entry.name == "xl/_rels/workbook.xml.rels" -> {
              workbookRelsBytes = readEntryBounded(zip)
            }
            entry.name == "xl/eduoffice_meta.json" -> {
              eduMetaBytes = readEntryBounded(zip)
            }
            entry.name.startsWith("xl/worksheets/") && entry.name.endsWith(".xml") -> {
              sheetEntries[entry.name] = readEntryBounded(zip)
            }
          }
          entry = zip.nextEntry
        }
      }
    }

    if (sheetEntries.isEmpty()) {
      val emptyRows = listOf(listOf(""))
      return SpreadsheetModel(
        sheetName = "Sheet1",
        rows = emptyRows,
        sheets = listOf(WorksheetData(name = "Sheet1", rows = emptyRows)),
        activeSheetIndex = 0,
      )
    }

    val meta = eduMetaBytes?.let { bytes ->
      runCatching { metaJson.decodeFromString<SerializedWorkbookMeta>(bytes.toString(Charsets.UTF_8)) }.getOrNull()
    }

    // Resolve sheet names and order from xl/workbook.xml + xl/_rels/workbook.xml.rels
    val relMap = parseWorkbookRels(workbookRelsBytes)
    val orderedSheetsMeta = parseWorkbookSheets(workbookBytes)

    val worksheets = mutableListOf<WorksheetData>()
    if (orderedSheetsMeta.isNotEmpty()) {
      orderedSheetsMeta.forEachIndexed { idx, (name, relId) ->
        val targetRel = relMap[relId]
        val normalizedPath = when {
          targetRel == null -> "xl/worksheets/sheet${idx + 1}.xml"
          targetRel.startsWith("/") -> targetRel.removePrefix("/")
          targetRel.startsWith("xl/") -> targetRel
          else -> "xl/$targetRel"
        }
        val bytes = sheetEntries[normalizedPath] ?: sheetEntries["xl/worksheets/sheet${idx + 1}.xml"]
        if (bytes != null) {
          val grid = parseWorksheetXmlToGrid(bytes, sharedStrings)
          val savedMeta = meta?.sheets?.getOrNull(idx)
          worksheets.add(
            WorksheetData(
              name = name.ifBlank { "Sheet${idx + 1}" },
              rows = grid,
              styles = savedMeta?.styles?.associate { (it.r to it.c) to it.style } ?: emptyMap(),
              colWidthsDp = savedMeta?.colWidthsDp ?: emptyMap(),
              rowHeightsDp = savedMeta?.rowHeightsDp ?: emptyMap(),
            )
          )
        }
      }
    }

    if (worksheets.isEmpty()) {
      sheetEntries.toSortedMap().entries.forEachIndexed { idx, (_, bytes) ->
        val grid = parseWorksheetXmlToGrid(bytes, sharedStrings)
        val savedMeta = meta?.sheets?.getOrNull(idx)
        worksheets.add(
          WorksheetData(
            name = savedMeta?.name?.ifBlank { "Sheet${idx + 1}" } ?: "Sheet${idx + 1}",
            rows = grid,
            styles = savedMeta?.styles?.associate { (it.r to it.c) to it.style } ?: emptyMap(),
            colWidthsDp = savedMeta?.colWidthsDp ?: emptyMap(),
            rowHeightsDp = savedMeta?.rowHeightsDp ?: emptyMap(),
          )
        )
      }
    }

    val activeIdx = (meta?.activeSheetIndex ?: 0).coerceIn(0, worksheets.lastIndex)
    val active = worksheets[activeIdx]
    return SpreadsheetModel(
      sheetName = active.name,
      rows = active.rows,
      styles = active.styles,
      sheets = worksheets,
      activeSheetIndex = activeIdx,
    )
  }

  private fun parseWorkbookRels(bytes: ByteArray?): Map<String, String> {
    if (bytes == null) return emptyMap()
    val map = mutableMapOf<String, String>()
    runCatching {
      val parser = Xml.newPullParser().apply { setInput(ByteArrayInputStream(bytes), "UTF-8") }
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "Relationship") {
          val id = parser.getAttributeValue(null, "Id")
          val target = parser.getAttributeValue(null, "Target")
          if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
            map[id] = target
          }
        }
        event = parser.next()
      }
    }
    return map
  }

  private fun parseWorkbookSheets(bytes: ByteArray?): List<Pair<String, String>> {
    if (bytes == null) return emptyList()
    val list = mutableListOf<Pair<String, String>>()
    runCatching {
      val parser = Xml.newPullParser().apply { setInput(ByteArrayInputStream(bytes), "UTF-8") }
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "sheet") {
          val name = parser.getAttributeValue(null, "name").orEmpty()
          var relId = parser.getAttributeValue(null, "r:id").orEmpty()
          if (relId.isBlank()) {
            for (i in 0 until parser.attributeCount) {
              if (parser.getAttributeName(i).substringAfter(':') == "id") {
                relId = parser.getAttributeValue(i).orEmpty()
                break
              }
            }
          }
          list.add(name to relId)
        }
        event = parser.next()
      }
    }
    return list
  }

  private fun parseWorksheetXmlToGrid(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
    val cellMap = mutableMapOf<Pair<Int, Int>, String>()
    var maxRow = -1
    var maxCol = -1

    runCatching {
      val parser = Xml.newPullParser().apply {
        setInput(ByteArrayInputStream(bytes), "UTF-8")
      }
      var activeRowIdx = -1
      var nextSequentialCol = 0
      var currentRow = 0
      var currentCol = 0
      var currentType: String? = null
      var inValue = false
      var inFormula = false
      var valueText = StringBuilder()
      var formulaText = StringBuilder()

      var eventType = parser.eventType
      while (eventType != XmlPullParser.END_DOCUMENT) {
        when (eventType) {
          XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
            "row" -> {
              val rowAttr = parser.getAttributeValue(null, "r")?.toIntOrNull()
              activeRowIdx = if (rowAttr != null && rowAttr > 0) rowAttr - 1 else (activeRowIdx + 1)
              nextSequentialCol = 0
            }
            "c" -> {
              val ref = parser.getAttributeValue(null, "r")
              val parsedRef = parseCellReference(ref)
              if (parsedRef != null) {
                currentRow = parsedRef.first
                currentCol = parsedRef.second
                nextSequentialCol = currentCol + 1
              } else {
                currentRow = activeRowIdx.coerceAtLeast(0)
                currentCol = nextSequentialCol
                nextSequentialCol++
              }
              currentType = parser.getAttributeValue(null, "t")
              valueText = StringBuilder()
              formulaText = StringBuilder()
            }
            "v", "t" -> inValue = true
            "f" -> inFormula = true
          }
          XmlPullParser.TEXT -> {
            if (inValue) valueText.append(parser.text)
            if (inFormula) formulaText.append(parser.text)
          }
          XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
            "v", "t" -> inValue = false
            "f" -> inFormula = false
            "c" -> {
              val formula = formulaText.toString().trim()
              val rawVal = valueText.toString()
              val trimmedVal = rawVal.trim()
              val cellStr = when {
                formula.isNotEmpty() -> "=$formula"
                currentType == "s" -> {
                  val idx = trimmedVal.toIntOrNull()
                  if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else rawVal
                }
                currentType == "b" -> when (trimmedVal) {
                  "1" -> "TRUE"
                  "0" -> "FALSE"
                  else -> trimmedVal
                }
                currentType == "inlineStr" || currentType == "str" -> rawVal
                else -> trimmedVal
              }
              if (cellStr.isNotEmpty()) {
                cellMap[currentRow to currentCol] = cellStr
                if (currentRow > maxRow) maxRow = currentRow
                if (currentCol > maxCol) maxCol = currentCol
              }
              currentType = null
            }
          }
        }
        eventType = parser.next()
      }
    }

    if (maxRow < 0 || maxCol < 0) {
      return listOf(listOf(""))
    }
    val totalRows = maxRow + 1
    val totalCols = maxCol + 1
    return List(totalRows) { r ->
      List(totalCols) { c -> cellMap[r to c].orEmpty() }
    }
  }

  fun writeXlsx(file: File, model: SpreadsheetModel) {
    val worksheets = model.allWorksheets()
    val sheetOverrides = worksheets.indices.joinToString("\n") { i ->
      """<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
    }
    val contentTypes = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
        <Default Extension="xml" ContentType="application/xml"/>
        <Default Extension="json" ContentType="application/json"/>
        <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
        $sheetOverrides
        <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
      </Types>
    """.trimIndent()

    val rootRels = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
      </Relationships>
    """.trimIndent()

    val sheetsXmlEntries = worksheets.mapIndexed { idx, ws ->
      """<sheet name="${escapeXml(ws.name.ifBlank { "Sheet${idx + 1}" })}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
    }.joinToString("\n")

    val workbookXml = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
        <sheets>
          $sheetsXmlEntries
        </sheets>
      </workbook>
    """.trimIndent()

    val sheetRelsEntries = worksheets.indices.joinToString("\n") { i ->
      """<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
    }
    val sharedStringsRelId = "rId${worksheets.size + 1}"
    val workbookRels = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        $sheetRelsEntries
        <Relationship Id="$sharedStringsRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
      </Relationships>
    """.trimIndent()

    val sharedStringsList = mutableListOf<String>()
    val sharedStringIndex = mutableMapOf<String, Int>()
    fun intern(value: String): Int = sharedStringIndex.getOrPut(value) {
      sharedStringsList.add(value)
      sharedStringsList.lastIndex
    }

    val builtSheetXmls = worksheets.map { ws ->
      val sheetRowsXml = buildString {
        ws.rows.forEachIndexed { r, row ->
          val nonEmpty = row.mapIndexedNotNull { c, cell ->
            if (cell.isBlank()) null else c to cell
          }
          if (nonEmpty.isNotEmpty()) {
            append("<row r=\"${r + 1}\">")
            nonEmpty.forEach { (c, rawCell) ->
              val ref = "${columnLetter(c)}${r + 1}"
              val numVal = rawCell.toDoubleOrNull()
              when {
                rawCell.startsWith("=") -> {
                  val formulaBody = escapeXml(rawCell.removePrefix("="))
                  val evaluated = FormulaEvaluator.evaluateCell(r, c, ws.rows).toDoubleOrNull()
                  append("<c r=\"$ref\"><f>$formulaBody</f>")
                  if (evaluated != null) append("<v>$evaluated</v>")
                  append("</c>")
                }
                numVal != null -> {
                  append("<c r=\"$ref\"><v>$numVal</v></c>")
                }
                else -> {
                  val idx = intern(rawCell)
                  append("<c r=\"$ref\" t=\"s\"><v>$idx</v></c>")
                }
              }
            }
            append("</row>")
          }
        }
      }
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
        <sheetData>
          $sheetRowsXml
        </sheetData>
      </worksheet>
      """.trimIndent()
    }

    val sharedStringsXml = buildString {
      append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
      append("<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" count=\"${sharedStringsList.size}\" uniqueCount=\"${sharedStringsList.size}\">")
      sharedStringsList.forEach { str ->
        append("<si><t xml:space=\"preserve\">${escapeXml(str)}</t></si>")
      }
      append("</sst>")
    }

    val workbookMeta = SerializedWorkbookMeta(
      activeSheetIndex = model.activeSheetIndex.coerceIn(0, worksheets.lastIndex),
      sheets = worksheets.map { ws ->
        SerializedWorksheetMeta(
          name = ws.name,
          styles = ws.styles.entries.map { (pos, st) -> SerializedCellStyleEntry(pos.first, pos.second, st) },
          colWidthsDp = ws.colWidthsDp,
          rowHeightsDp = ws.rowHeightsDp,
        )
      },
    )

    ZipOutputStream(FileOutputStream(file)).use { zip ->
      writeZipEntry(zip, "[Content_Types].xml", contentTypes)
      writeZipEntry(zip, "_rels/.rels", rootRels)
      writeZipEntry(zip, "xl/workbook.xml", workbookXml)
      writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRels)
      writeZipEntry(zip, "xl/sharedStrings.xml", sharedStringsXml)
      builtSheetXmls.forEachIndexed { idx, xml ->
        writeZipEntry(zip, "xl/worksheets/sheet${idx + 1}.xml", xml)
      }
      writeZipEntry(zip, "xl/eduoffice_meta.json", metaJson.encodeToString(workbookMeta))
    }
  }

  fun readPresentationFile(file: File): PresentationModel {
    if (!file.exists()) return defaultPresentation(file.nameWithoutExtension)
    val lower = file.name.lowercase()
    return when {
      lower.endsWith(".pptx") || lower.endsWith(".ppsx") -> readPptx(file)
      lower.endsWith(".ppt") || lower.endsWith(".pps") -> LegacyOfficeReader.readLegacyPptFile(file)
      lower.endsWith(".eduppt") -> readLegacyEduPpt(file)
      else -> {
        val bytes = LegacyOfficeReader.readBoundedFileBytes(file, 512)
        when {
          bytes != null && LegacyOfficeReader.isZipBytes(bytes) -> readPptx(file)
          bytes != null && LegacyOfficeReader.isOle2Bytes(bytes) -> LegacyOfficeReader.readLegacyPptFile(file)
          else -> readLegacyEduPpt(file)
        }
      }
    }
  }

  private fun readLegacyEduPpt(file: File): PresentationModel {
    val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
    return parseEduPptText(raw, file.nameWithoutExtension)
  }

  fun parseEduPptText(raw: String, fallbackTitle: String = "Trình chiếu"): PresentationModel {
    val blocks = raw.split("---SLIDE---").map { it.trim() }.filter { it.isNotEmpty() }
    if (blocks.isEmpty()) return defaultPresentation(fallbackTitle)
    val slides = blocks.mapIndexed { idx, block ->
      var title = "Trang ${idx + 1}"
      var subtitle = ""
      val bullets = mutableListOf<String>()
      var inContent = false
      block.lines().forEach { lineRaw ->
        val line = lineRaw.trim()
        when {
          line.startsWith("TIÊU ĐỀ:") -> title = line.removePrefix("TIÊU ĐỀ:").trim()
          line.startsWith("PHỤ ĐỀ:") -> subtitle = line.removePrefix("PHỤ ĐỀ:").trim()
          line.startsWith("NỘI DUNG:") -> inContent = true
          inContent && line.isNotEmpty() -> bullets.add(line)
          line.isNotEmpty() -> bullets.add(line)
        }
      }
      SlideData(id = "s_$idx", title = title, subtitle = subtitle, bodyLines = bullets)
    }
    return PresentationModel(slides = slides)
  }

  fun readPptx(file: File): PresentationModel {
    val slideXmlByPath = mutableMapOf<String, ByteArray>()
    val slideRelsBySlidePath = mutableMapOf<String, ByteArray>()
    val notesXmlByPath = mutableMapOf<String, ByteArray>()
    val mediaBytesByPath = mutableMapOf<String, ByteArray>()
    var presentationXmlBytes: ByteArray? = null
    var presentationRelsBytes: ByteArray? = null
    var eduMetaBytes: ByteArray? = null

    val slideRegex = Regex("""ppt/slides/slide(\d+)\.xml""", RegexOption.IGNORE_CASE)
    val slideRelRegex = Regex("""ppt/slides/_rels/(slide\d+\.xml)\.rels""", RegexOption.IGNORE_CASE)
    val notesRegex = Regex("""ppt/notesSlides/notesSlide\d+\.xml""", RegexOption.IGNORE_CASE)

    runCatching {
      ZipInputStream(file.inputStream()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
          val name = entry.name
          when {
            name == "ppt/eduoffice_meta.json" -> eduMetaBytes = readEntryBounded(zip)
            name == "ppt/presentation.xml" -> presentationXmlBytes = readEntryBounded(zip)
            name == "ppt/_rels/presentation.xml.rels" -> presentationRelsBytes = readEntryBounded(zip)
            slideRegex.matches(name) -> slideXmlByPath[name] = readEntryBounded(zip)
            slideRelRegex.matches(name) -> {
              val m = slideRelRegex.matchEntire(name)
              if (m != null) {
                slideRelsBySlidePath["ppt/slides/${m.groupValues[1]}"] = readEntryBounded(zip)
              }
            }
            notesRegex.matches(name) -> notesXmlByPath[name] = readEntryBounded(zip)
            name.startsWith("ppt/media/", ignoreCase = true) && !entry.isDirectory -> {
              val ext = name.substringAfterLast('.', "").lowercase()
              if (ext in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")) {
                mediaBytesByPath[name] = readEntryBounded(zip)
              }
            }
          }
          entry = zip.nextEntry
        }
      }
    }

    // Restore full lossless Edu Office metadata if saved by Edu Office PowerPoint
    eduMetaBytes?.let { bytes ->
      val parsedMeta = runCatching {
        metaJson.decodeFromString<SerializedPresentationMeta>(bytes.toString(Charsets.UTF_8))
      }.getOrNull()
      if (parsedMeta != null && parsedMeta.slides.isNotEmpty()) {
        return PresentationModel(
          slides = parsedMeta.slides.map { s ->
            SlideData(
              id = s.id,
              title = s.title,
              subtitle = s.subtitle,
              bodyLines = s.bodyLines,
              secondaryLines = s.secondaryLines,
              layoutKind = s.layoutKind,
              shapeTag = s.shapeTag,
              noteText = s.noteText,
              entranceAnimation = s.entranceAnimation,
              fontFamilyName = s.fontFamilyName,
              transition = s.transition,
              transitionDurationMs = s.transitionDurationMs,
              transitionDirection = s.transitionDirection,
              animationTrigger = s.animationTrigger,
              emphasisAnimation = s.emphasisAnimation,
              autoAdvanceSeconds = s.autoAdvanceSeconds,
              isHidden = s.isHidden,
              isTitleBold = s.isTitleBold,
              isBodyBold = s.isBodyBold,
              isBodyItalic = s.isBodyItalic,
              isBodyUnderline = s.isBodyUnderline,
              bodyAlignment = WordAlignment.entries.firstOrNull { it.name == s.bodyAlignmentName } ?: WordAlignment.LEFT,
              titleFontSizeSp = s.titleFontSizeSp,
              bodyFontSizeSp = s.bodyFontSizeSp,
              titleColorHex = s.titleColorHex,
              bodyColorHex = s.bodyColorHex,
              customBgHex = s.customBgHex,
              shapes = s.shapes,
              tableRows = s.tableRows,
              imageUri = s.imageUri,
            )
          },
          theme = parsedMeta.theme,
          transition = parsedMeta.transition,
          showSlideNumbers = parsedMeta.showSlideNumbers,
          transitionDurationMs = parsedMeta.transitionDurationMs,
          autoAdvanceSeconds = parsedMeta.autoAdvanceSeconds,
          loopContinuously = parsedMeta.loopContinuously,
          aspectRatioWide = parsedMeta.aspectRatioWide,
          showFooter = parsedMeta.showFooter,
          footerText = parsedMeta.footerText,
        )
      }
    }

    if (slideXmlByPath.isEmpty()) {
      return PresentationModel(
        slides = listOf(SlideData(id = "s_0", title = "", bodyLines = emptyList(), layoutKind = SlideLayoutKind.BLANK)),
        theme = SlideThemeStyle.MINIMAL_WHITE,
        showSlideNumbers = false,
      )
    }

    // Resolve authentic slide order from ppt/presentation.xml + ppt/_rels/presentation.xml.rels
    val orderedSlidePaths = resolvePptxSlideOrder(presentationXmlBytes, presentationRelsBytes, slideXmlByPath)
    val aspectWide = detectPptxWidescreen(presentationXmlBytes)

    val mediaCacheDir by lazy {
      File(file.parentFile ?: file.absoluteFile.parentFile, ".pptx_media_${file.name.hashCode().toUInt()}").apply {
        mkdirs()
      }
    }

    val slides = orderedSlidePaths.mapIndexed { idx, slidePath ->
      val xmlBytes = slideXmlByPath[slidePath] ?: ByteArray(0)
      val relMap = parseWorkbookRels(slideRelsBySlidePath[slidePath])

      var titleText = ""
      var subtitleText = ""
      val bodyParagraphs = mutableListOf<String>()
      val extractedTableRows = mutableListOf<List<String>>()
      var firstImageRelId: String? = null
      var detectedTransition: SlideTransitionType? = null
      var detectedBgHex: String? = null
      var isHiddenSlide = false

      runCatching {
        val parser = Xml.newPullParser().apply {
          setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        }
        var inSp = false
        var currentPhType: String? = null
        val shapeParagraphs = mutableListOf<String>()
        var inPara = false
        var inText = false
        var currentPara = StringBuilder()

        var inTable = false
        var inTableRow = false
        var inTableCell = false
        var currentTableRow = mutableListOf<String>()
        var currentCellText = StringBuilder()

        var inTransition = false
        var inBg = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
          when (eventType) {
            XmlPullParser.START_TAG -> {
              val tag = parser.name.substringAfter(':')
              when (tag) {
                "sld" -> {
                  val showAttr = parser.getAttributeValue(null, "show")
                  if (showAttr == "0" || showAttr.equals("false", ignoreCase = true)) {
                    isHiddenSlide = true
                  }
                }
                "bg" -> inBg = true
                "srgbClr" -> if (inBg && detectedBgHex == null) {
                  val hex = sanitizeHex6(parser.getAttributeValue(null, "val"))
                  if (hex != null) detectedBgHex = hex
                }
                "sp" -> {
                  inSp = true
                  currentPhType = null
                  shapeParagraphs.clear()
                }
                "ph" -> if (inSp) {
                  currentPhType = parser.getAttributeValue(null, "type")
                }
                "tbl" -> inTable = true
                "tr" -> if (inTable) {
                  inTableRow = true
                  currentTableRow = mutableListOf()
                }
                "tc" -> if (inTableRow) {
                  inTableCell = true
                  currentCellText = StringBuilder()
                }
                "p" -> {
                  if (inTableCell) {
                    if (currentCellText.isNotEmpty()) currentCellText.append("\n")
                    inPara = true
                  } else if (inSp || !inTable) {
                    inPara = true
                    currentPara = StringBuilder()
                  }
                }
                "t" -> if (inPara) inText = true
                "br" -> {
                  if (inTableCell && inPara) currentCellText.append('\n')
                  else if (inPara) currentPara.append('\n')
                }
                "blip" -> if (firstImageRelId == null) {
                  var rEmbed = parser.getAttributeValue(null, "r:embed")
                  if (rEmbed.isNullOrBlank()) {
                    for (i in 0 until parser.attributeCount) {
                      if (parser.getAttributeName(i).substringAfter(':') == "embed") {
                        rEmbed = parser.getAttributeValue(i)
                        break
                      }
                    }
                  }
                  if (!rEmbed.isNullOrBlank()) firstImageRelId = rEmbed
                }
                "transition" -> inTransition = true
                else -> if (inTransition) {
                  detectedTransition = when (tag) {
                    "fade" -> SlideTransitionType.FADE
                    "push" -> SlideTransitionType.SLIDE
                    "wipe" -> SlideTransitionType.WIPE
                    "split" -> SlideTransitionType.SPLIT
                    "pull", "reveal" -> SlideTransitionType.REVEAL
                    "cover" -> SlideTransitionType.COVER
                    "zoom" -> SlideTransitionType.ZOOM
                    "flip" -> SlideTransitionType.FLIP_3D
                    "cube" -> SlideTransitionType.CUBE_3D
                    "morph" -> SlideTransitionType.MORPH
                    else -> detectedTransition
                  }
                }
              }
            }
            XmlPullParser.TEXT -> {
              if (inText) {
                if (inTableCell) currentCellText.append(parser.text)
                else if (inPara) currentPara.append(parser.text)
              }
            }
            XmlPullParser.END_TAG -> {
              val tag = parser.name.substringAfter(':')
              when (tag) {
                "bg" -> inBg = false
                "t" -> inText = false
                "p" -> {
                  if (inTableCell) {
                    inPara = false
                    inText = false
                  } else if (inPara) {
                    inPara = false
                    inText = false
                    val txt = currentPara.toString().trim()
                    if (txt.isNotEmpty()) {
                      if (inSp) shapeParagraphs.add(txt) else bodyParagraphs.add(txt)
                    }
                  }
                }
                "sp" -> {
                  if (inSp && shapeParagraphs.isNotEmpty()) {
                    when (currentPhType?.lowercase()) {
                      "title", "ctrtitle" -> {
                        if (titleText.isBlank()) titleText = shapeParagraphs.joinToString("\n")
                        else bodyParagraphs.addAll(shapeParagraphs)
                      }
                      "subtitle" -> {
                        if (subtitleText.isBlank()) subtitleText = shapeParagraphs.joinToString("\n")
                        else bodyParagraphs.addAll(shapeParagraphs)
                      }
                      "sldnum", "ftr", "dt" -> Unit // Slide number / footer metadata
                      else -> bodyParagraphs.addAll(shapeParagraphs)
                    }
                  }
                  inSp = false
                  currentPhType = null
                  shapeParagraphs.clear()
                }
                "tc" -> if (inTableCell) {
                  inTableCell = false
                  currentTableRow.add(currentCellText.toString().trim())
                }
                "tr" -> if (inTableRow) {
                  inTableRow = false
                  if (currentTableRow.any { it.isNotEmpty() }) {
                    extractedTableRows.add(currentTableRow.toList())
                  }
                }
                "tbl" -> inTable = false
                "transition" -> inTransition = false
              }
            }
          }
          eventType = parser.next()
        }
      }

      // If no explicit title placeholder was found, use the first paragraph ONLY if present (never invent fake text!)
      val finalTitle: String
      val finalBody: List<String>
      if (titleText.isNotBlank()) {
        finalTitle = titleText
        finalBody = bodyParagraphs
      } else if (bodyParagraphs.isNotEmpty()) {
        finalTitle = bodyParagraphs.first()
        finalBody = bodyParagraphs.drop(1)
      } else {
        finalTitle = ""
        finalBody = emptyList()
      }

      // Extract embedded image to cache if referenced
      val resolvedImageUri = firstImageRelId?.let { relId ->
        val rawTarget = relMap[relId] ?: return@let null
        val normalizedMedia = resolveRelativeZipPath("ppt/slides", rawTarget)
        val imgBytes = mediaBytesByPath[normalizedMedia] ?: return@let null
        val safeName = "s${idx}_" + normalizedMedia.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outImg = File(mediaCacheDir, safeName)
        runCatching {
          if (!outImg.exists() || outImg.length() != imgBytes.size.toLong()) {
            outImg.writeBytes(imgBytes)
          }
          android.net.Uri.fromFile(outImg).toString()
        }.getOrNull()
      }

      // Extract speaker notes if linked in slide rels
      val noteTarget = relMap.values.firstOrNull { it.contains("notesSlide", ignoreCase = true) }
      val noteText = noteTarget?.let { target ->
        val notePath = resolveRelativeZipPath("ppt/slides", target)
        notesXmlByPath[notePath]?.let { extractPlainTextFromPptxXml(it) }
      }.orEmpty()

      val resolvedLayout = when {
        finalTitle.isBlank() && finalBody.isEmpty() -> SlideLayoutKind.BLANK
        finalBody.isEmpty() && extractedTableRows.isEmpty() && resolvedImageUri == null -> SlideLayoutKind.TITLE_ONLY
        else -> SlideLayoutKind.TITLE_CONTENT
      }

      SlideData(
        id = "s_$idx",
        title = finalTitle,
        subtitle = subtitleText,
        bodyLines = finalBody,
        layoutKind = resolvedLayout,
        noteText = noteText,
        transition = detectedTransition,
        isHidden = isHiddenSlide,
        customBgHex = detectedBgHex,
        tableRows = extractedTableRows,
        imageUri = resolvedImageUri,
      )
    }

    return PresentationModel(
      slides = slides,
      theme = SlideThemeStyle.MINIMAL_WHITE,
      transition = SlideTransitionType.NONE,
      showSlideNumbers = false,
      aspectRatioWide = aspectWide,
    )
  }

  private fun resolvePptxSlideOrder(
    presentationXmlBytes: ByteArray?,
    presentationRelsBytes: ByteArray?,
    slideXmlByPath: Map<String, ByteArray>,
  ): List<String> {
    val ordered = mutableListOf<String>()
    if (presentationXmlBytes != null && presentationRelsBytes != null) {
      val relMap = parseWorkbookRels(presentationRelsBytes)
      runCatching {
        val parser = Xml.newPullParser().apply {
          setInput(ByteArrayInputStream(presentationXmlBytes), "UTF-8")
        }
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
          if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "sldId") {
            var relId = parser.getAttributeValue(null, "r:id").orEmpty()
            if (relId.isBlank()) {
              for (i in 0 until parser.attributeCount) {
                if (parser.getAttributeName(i).substringAfter(':') == "id") {
                  relId = parser.getAttributeValue(i).orEmpty()
                  break
                }
              }
            }
            val target = relMap[relId]
            if (!target.isNullOrBlank()) {
              val path = resolveRelativeZipPath("ppt", target)
              if (slideXmlByPath.containsKey(path) && path !in ordered) {
                ordered.add(path)
              }
            }
          }
          event = parser.next()
        }
      }
    }
    if (ordered.isNotEmpty()) return ordered
    val numRegex = Regex("""slide(\d+)\.xml""", RegexOption.IGNORE_CASE)
    return slideXmlByPath.keys.sortedBy { path ->
      numRegex.find(path)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE
    }
  }

  private fun detectPptxWidescreen(presentationXmlBytes: ByteArray?): Boolean {
    if (presentationXmlBytes == null) return true
    var wide = true
    runCatching {
      val parser = Xml.newPullParser().apply {
        setInput(ByteArrayInputStream(presentationXmlBytes), "UTF-8")
      }
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "sldSz") {
          val cx = parser.getAttributeValue(null, "cx")?.toLongOrNull()
          val cy = parser.getAttributeValue(null, "cy")?.toLongOrNull()
          if (cx != null && cy != null && cy > 0L) {
            wide = (cx.toDouble() / cy.toDouble()) >= 1.5
          }
          break
        }
        event = parser.next()
      }
    }
    return wide
  }

  private fun resolveRelativeZipPath(baseDir: String, target: String): String {
    if (target.startsWith("/")) return target.removePrefix("/")
    val stack = baseDir.split('/').filter { it.isNotEmpty() }.toMutableList()
    target.split('/').forEach { seg ->
      when (seg) {
        "", "." -> Unit
        ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        else -> stack.add(seg)
      }
    }
    return stack.joinToString("/")
  }

  private fun extractPlainTextFromPptxXml(xmlBytes: ByteArray): String {
    val lines = mutableListOf<String>()
    runCatching {
      val parser = Xml.newPullParser().apply { setInput(ByteArrayInputStream(xmlBytes), "UTF-8") }
      var inPara = false
      var inText = false
      var sb = StringBuilder()
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
            "p" -> {
              inPara = true
              sb = StringBuilder()
            }
            "t" -> if (inPara) inText = true
          }
          XmlPullParser.TEXT -> if (inText) sb.append(parser.text)
          XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
            "t" -> inText = false
            "p" -> if (inPara) {
              inPara = false
              val s = sb.toString().trim()
              if (s.isNotEmpty()) lines.add(s)
            }
          }
        }
        event = parser.next()
      }
    }
    return lines.joinToString("\n")
  }

  fun writePptx(file: File, model: PresentationModel) {
    val slides = model.slides.ifEmpty { defaultPresentation("Powerpoint").slides }
    val slideOverrides = slides.indices.joinToString("\n") { i ->
      """<Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
    }
    val contentTypes = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
        <Default Extension="xml" ContentType="application/xml"/>
        <Default Extension="json" ContentType="application/json"/>
        <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
        $slideOverrides
      </Types>
    """.trimIndent()

    val rootRels = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
      </Relationships>
    """.trimIndent()

    val sldIdLst = slides.indices.joinToString("\n") { i ->
      """<p:sldId id="${256 + i}" r:id="rId${i + 1}"/>"""
    }
    val cyVal = if (model.aspectRatioWide) "5143500" else "6858000"
    val presentationXml = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
        <p:sldIdLst>
          $sldIdLst
        </p:sldIdLst>
        <p:sldSz cx="9144000" cy="$cyVal"/>
      </p:presentation>
    """.trimIndent()

    val presRelsEntries = slides.indices.joinToString("\n") { i ->
      """<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>"""
    }
    val presRels = """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        $presRelsEntries
      </Relationships>
    """.trimIndent()

    val serializedMeta = SerializedPresentationMeta(
      theme = model.theme,
      transition = model.transition,
      showSlideNumbers = model.showSlideNumbers,
      transitionDurationMs = model.transitionDurationMs,
      autoAdvanceSeconds = model.autoAdvanceSeconds,
      loopContinuously = model.loopContinuously,
      aspectRatioWide = model.aspectRatioWide,
      showFooter = model.showFooter,
      footerText = model.footerText,
      slides = slides.map { s ->
        SerializedSlideMeta(
          id = s.id,
          title = s.title,
          subtitle = s.subtitle,
          bodyLines = s.bodyLines,
          secondaryLines = s.secondaryLines,
          layoutKind = s.layoutKind,
          shapeTag = s.shapeTag,
          noteText = s.noteText,
          entranceAnimation = s.entranceAnimation,
          fontFamilyName = s.fontFamilyName,
          transition = s.transition,
          transitionDurationMs = s.transitionDurationMs,
          transitionDirection = s.transitionDirection,
          animationTrigger = s.animationTrigger,
          emphasisAnimation = s.emphasisAnimation,
          autoAdvanceSeconds = s.autoAdvanceSeconds,
          isHidden = s.isHidden,
          isTitleBold = s.isTitleBold,
          isBodyBold = s.isBodyBold,
          isBodyItalic = s.isBodyItalic,
          isBodyUnderline = s.isBodyUnderline,
          bodyAlignmentName = s.bodyAlignment.name,
          titleFontSizeSp = s.titleFontSizeSp,
          bodyFontSizeSp = s.bodyFontSizeSp,
          titleColorHex = s.titleColorHex,
          bodyColorHex = s.bodyColorHex,
          customBgHex = s.customBgHex,
          shapes = s.shapes,
          tableRows = s.tableRows,
          imageUri = s.imageUri,
        )
      },
    )

    ZipOutputStream(FileOutputStream(file)).use { zip ->
      writeZipEntry(zip, "[Content_Types].xml", contentTypes)
      writeZipEntry(zip, "_rels/.rels", rootRels)
      writeZipEntry(zip, "ppt/presentation.xml", presentationXml)
      writeZipEntry(zip, "ppt/_rels/presentation.xml.rels", presRels)
      writeZipEntry(zip, "ppt/eduoffice_meta.json", metaJson.encodeToString(serializedMeta))

      slides.forEachIndexed { index, slide ->
        val bodyParagraphs = buildString {
          if (slide.subtitle.isNotBlank()) {
            append("<a:p><a:r><a:t>PHỤ ĐỀ: ${escapeXml(slide.subtitle)}</a:t></a:r></a:p>")
          }
          slide.bodyLines.forEach { line ->
            append("<a:p><a:r><a:t>${escapeXml(line)}</a:t></a:r></a:p>")
          }
        }
        val effectiveTrans = slide.transition ?: model.transition
        val transitionXml = when (effectiveTrans) {
          SlideTransitionType.NONE -> ""
          SlideTransitionType.FADE -> "<p:transition><p:fade/></p:transition>"
          SlideTransitionType.SLIDE -> "<p:transition><p:push dir=\"l\"/></p:transition>"
          SlideTransitionType.WIPE -> "<p:transition><p:wipe dir=\"l\"/></p:transition>"
          SlideTransitionType.SPLIT -> "<p:transition><p:split/></p:transition>"
          SlideTransitionType.REVEAL -> "<p:transition><p:pull dir=\"l\"/></p:transition>"
          SlideTransitionType.COVER -> "<p:transition><p:cover dir=\"l\"/></p:transition>"
          SlideTransitionType.ZOOM -> "<p:transition><p:zoom/></p:transition>"
          SlideTransitionType.FLIP_3D -> "<p:transition><p:fade/></p:transition>"
          SlideTransitionType.CUBE_3D -> "<p:transition><p:push dir=\"l\"/></p:transition>"
          SlideTransitionType.MORPH -> "<p:transition><p:fade/></p:transition>"
        }
        val slideXml = """
          <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
          <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
            <p:cSld>
              <p:spTree>
                <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                <p:grpSpPr/>
                <p:sp>
                  <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                  <p:txBody>
                    <a:bodyPr/>
                    <a:p><a:r><a:t>${escapeXml(slide.title)}</a:t></a:r></a:p>
                    $bodyParagraphs
                  </p:txBody>
                </p:sp>
              </p:spTree>
            </p:cSld>
            $transitionXml
          </p:sld>
        """.trimIndent()
        writeZipEntry(zip, "ppt/slides/slide${index + 1}.xml", slideXml)
      }
    }
  }

  fun exportWordToPdf(paragraphs: List<WordParagraph>, outPdf: File) {
    val pdf = PdfDocument()
    var pageNum = 1
    var page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
    var canvas = page.canvas
    var y = 60f

    fun ensureSpace(neededHeight: Float) {
      if (y + neededHeight > 790f) {
        pdf.finishPage(page)
        pageNum++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
        canvas = page.canvas
        y = 60f
      }
    }

    val headingPaint = Paint().apply {
      color = Color.rgb(15, 45, 107)
      textSize = 18f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      isAntiAlias = true
    }
    val bodyPaint = Paint().apply {
      color = Color.rgb(15, 23, 42)
      textSize = 12.5f
      isAntiAlias = true
    }
    val tableBorderPaint = Paint().apply {
      color = Color.rgb(180, 194, 214)
      style = Paint.Style.STROKE
      strokeWidth = 0.8f
      isAntiAlias = true
    }
    val tableHeaderFillPaint = Paint().apply {
      color = Color.rgb(235, 242, 255)
      style = Paint.Style.FILL
    }
    val tableCellPaint = Paint().apply {
      color = Color.rgb(15, 23, 42)
      textSize = 10.5f
      isAntiAlias = true
    }

    paragraphs.forEach { p ->
      val table = p.tableData
      if (table != null && table.rows.isNotEmpty()) {
        val tableLeft = 44f
        val tableWidth = 507f
        val colCount = table.columnCount
        val weights = if (table.columnWeights.size == colCount && table.columnWeights.sum() > 0f) {
          val sum = table.columnWeights.sum()
          table.columnWeights.map { it / sum }
        } else {
          List(colCount) { 1f / colCount }
        }
        val colWidths = weights.map { tableWidth * it }

        y += 4f
        table.rows.forEach { row ->
          val cellWrappedLines = mutableListOf<Pair<Float, List<String>>>()
          var colCursor = 0
          row.cells.forEach { cell ->
            val span = cell.colSpan.coerceAtLeast(1)
            val spanW = (colCursor until (colCursor + span).coerceAtMost(colWidths.size))
              .sumOf { colWidths[it].toDouble() }
              .toFloat()
              .coerceAtLeast(30f)
            colCursor += span
            val maxChars = ((spanW - 10f) / 5.6f).toInt().coerceAtLeast(6)
            val lines = cell.text.split("\n").flatMap { sub ->
              if (sub.isEmpty()) listOf("") else wrapLine(sub, maxChars)
            }
            cellWrappedLines.add(spanW to lines)
          }
          val maxLines = cellWrappedLines.maxOfOrNull { it.second.size }?.coerceAtLeast(1) ?: 1
          val rowHeight = (maxLines * 14f + 12f).coerceAtLeast(24f)
          ensureSpace(rowHeight)

          var xCursor = tableLeft
          row.cells.forEachIndexed { cIdx, cell ->
            val (cellW, lines) = cellWrappedLines[cIdx]
            if (row.isHeaderRow || cell.isHeader) {
              canvas.drawRect(xCursor, y, xCursor + cellW, y + rowHeight, tableHeaderFillPaint)
            } else if (!cell.shadingHex.isNullOrBlank()) {
              val customFill = Paint().apply {
                color = runCatching { Color.parseColor(cell.shadingHex) }.getOrDefault(Color.WHITE)
                style = Paint.Style.FILL
              }
              canvas.drawRect(xCursor, y, xCursor + cellW, y + rowHeight, customFill)
            }
            canvas.drawRect(xCursor, y, xCursor + cellW, y + rowHeight, tableBorderPaint)
            tableCellPaint.typeface = Typeface.create(
              Typeface.SANS_SERIF,
              if (cell.isBold || cell.isHeader || row.isHeaderRow) Typeface.BOLD else Typeface.NORMAL,
            )
            var textY = y + 15f
            lines.forEach { line ->
              canvas.drawText(line, xCursor + 5f, textY, tableCellPaint)
              textY += 14f
            }
            xCursor += cellW
          }
          y += rowHeight
        }
        y += 10f
        return@forEach
      }

      val isSerif = p.fontFamilyName.contains("Times", ignoreCase = true) ||
        p.fontFamilyName.contains("Serif", ignoreCase = true) ||
        p.fontFamilyName.contains("Tinos", ignoreCase = true) ||
        p.fontFamilyName.contains("Lora", ignoreCase = true) ||
        p.fontFamilyName.contains("Garamond", ignoreCase = true)
      val baseFamily = if (isSerif) Typeface.SERIF else Typeface.SANS_SERIF
      val styleFlags = when {
        (p.isBold || p.isHeading) && p.isItalic -> Typeface.BOLD_ITALIC
        p.isBold || p.isHeading -> Typeface.BOLD
        p.isItalic -> Typeface.ITALIC
        else -> Typeface.NORMAL
      }
      val paint = if (p.isHeading) headingPaint else bodyPaint
      paint.typeface = Typeface.create(baseFamily, styleFlags)
      val wrapped = wrapLine(p.text, 70)
      wrapped.forEach { seg ->
        ensureSpace(if (p.isHeading) 26f else 20f)
        canvas.drawText(seg, 44f, y, paint)
        y += if (p.isHeading) 26f else 20f
      }
      y += 6f
    }

    pdf.finishPage(page)
    FileOutputStream(outPdf).use { pdf.writeTo(it) }
    pdf.close()
  }

  fun exportSlidesToPdf(model: PresentationModel, outPdf: File) {
    val pdf = PdfDocument()
    val headerPaint = Paint().apply { color = Color.rgb(15, 45, 107) }
    val titlePaint = Paint().apply {
      color = Color.WHITE
      textSize = 22f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      isAntiAlias = true
    }
    val subPaint = Paint().apply {
      color = Color.rgb(212, 226, 255)
      textSize = 13f
      isAntiAlias = true
    }
    val bodyPaint = Paint().apply {
      color = Color.rgb(15, 23, 42)
      textSize = 14f
      isAntiAlias = true
    }

    model.slides.forEachIndexed { index, slide ->
      val isSlideSerif = slide.fontFamilyName.contains("Times", ignoreCase = true) ||
        slide.fontFamilyName.contains("Serif", ignoreCase = true) ||
        slide.fontFamilyName.contains("Tinos", ignoreCase = true) ||
        slide.fontFamilyName.contains("Lora", ignoreCase = true) ||
        slide.fontFamilyName.contains("Garamond", ignoreCase = true)
      val slideBaseFamily = if (isSlideSerif) Typeface.SERIF else Typeface.SANS_SERIF
      titlePaint.typeface = Typeface.create(slideBaseFamily, Typeface.BOLD)
      subPaint.typeface = Typeface.create(slideBaseFamily, Typeface.NORMAL)
      bodyPaint.typeface = Typeface.create(slideBaseFamily, Typeface.NORMAL)

      val page = pdf.startPage(PdfDocument.PageInfo.Builder(842, 595, index + 1).create())
      val canvas = page.canvas
      canvas.drawRect(0f, 0f, 842f, 130f, headerPaint)
      canvas.drawText(slide.title, 44f, 64f, titlePaint)
      if (slide.subtitle.isNotBlank()) {
        canvas.drawText(slide.subtitle, 44f, 96f, subPaint)
      }
      var y = 180f
      slide.bodyLines.forEach { line ->
        wrapLine(line, 86).forEach { seg ->
          if (y < 550f) {
            canvas.drawText(seg, 44f, y, bodyPaint)
            y += 26f
          }
        }
        y += 8f
      }
      pdf.finishPage(page)
    }

    FileOutputStream(outPdf).use { pdf.writeTo(it) }
    pdf.close()
  }

  private fun parseXlsxSharedStrings(bytes: ByteArray): List<String> {
    val strings = mutableListOf<String>()
    runCatching {
      val parser = Xml.newPullParser().apply {
        setInput(ByteArrayInputStream(bytes), "UTF-8")
      }
      var inSi = false
      var inT = false
      var current = StringBuilder()
      var eventType = parser.eventType
      while (eventType != XmlPullParser.END_DOCUMENT) {
        when (eventType) {
          XmlPullParser.START_TAG -> when (parser.name) {
            "si" -> {
              inSi = true
              current = StringBuilder()
            }
            "t" -> if (inSi) inT = true
          }
          XmlPullParser.TEXT -> if (inSi && inT) current.append(parser.text)
          XmlPullParser.END_TAG -> when (parser.name) {
            "t" -> inT = false
            "si" -> {
              inSi = false
              strings.add(current.toString())
            }
          }
        }
        eventType = parser.next()
      }
    }
    return strings
  }

  private fun parseCellReference(ref: String?): Pair<Int, Int>? {
    if (ref.isNullOrBlank()) return null
    val letters = ref.takeWhile { it.isLetter() }.uppercase()
    val digits = ref.dropWhile { it.isLetter() }.toIntOrNull() ?: return null
    if (letters.isEmpty() || digits < 1) return null
    var col = 0
    for (ch in letters) {
      col = col * 26 + (ch - 'A' + 1)
    }
    return (digits - 1) to (col - 1)
  }

  fun columnLetter(index: Int): String {
    var i = index
    val sb = StringBuilder()
    while (i >= 0) {
      sb.append(('A' + (i % 26)))
      i = i / 26 - 1
    }
    return sb.reverse().toString()
  }

  fun parseCsvLine(line: String): List<String> {
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    for (ch in line) {
      when {
        ch == '"' -> inQuotes = !inQuotes
        ch == ',' && !inQuotes -> {
          out.add(cur.toString().trim())
          cur.clear()
        }
        else -> cur.append(ch)
      }
    }
    out.add(cur.toString().trim())
    return out
  }

  private fun readEntryBounded(zip: ZipInputStream): ByteArray {
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    var total = 0
    while (total < MAX_ENTRY_BYTES) {
      val count = zip.read(buffer)
      if (count <= 0) break
      val toWrite = minOf(count, MAX_ENTRY_BYTES - total)
      out.write(buffer, 0, toWrite)
      total += toWrite
    }
    return out.toByteArray()
  }

  private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
    zip.putNextEntry(ZipEntry(name))
    zip.write(content.toByteArray(Charsets.UTF_8))
    zip.closeEntry()
  }

  private fun escapeXml(input: String): String =
    input
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")

  private fun wrapLine(line: String, maxChars: Int): List<String> {
    if (line.length <= maxChars) return listOf(line)
    val words = line.split(" ")
    val out = mutableListOf<String>()
    var cur = StringBuilder()
    for (w in words) {
      if (cur.length + w.length + 1 > maxChars && cur.isNotEmpty()) {
        out.add(cur.toString())
        cur = StringBuilder(w)
      } else {
        if (cur.isNotEmpty()) cur.append(' ')
        cur.append(w)
      }
    }
    if (cur.isNotEmpty()) out.add(cur.toString())
    return out
  }

  fun defaultWordParagraphs(@Suppress("UNUSED_PARAMETER") title: String = ""): List<WordParagraph> = listOf(
    WordParagraph(id = "p_0", text = ""),
  )

  fun defaultSpreadsheet(): SpreadsheetModel {
    val rows = MutableList(14) { r ->
      MutableList(6) { c ->
        if (r == 0 && c == 0) "Mục"
        else if (r == 0 && c == 1) "Số lượng"
        else if (r == 0 && c == 2) "Đơn giá"
        else if (r == 0 && c == 3) "Thành tiền"
        else if (r == 1 && c == 0) "Tài liệu A"
        else if (r == 1 && c == 1) "2"
        else if (r == 1 && c == 2) "50000"
        else if (r == 1 && c == 3) "=B2*C2"
        else ""
      }
    }
    return SpreadsheetModel(rows = rows)
  }

  fun defaultPresentation(title: String): PresentationModel = PresentationModel(
    slides = listOf(
      SlideData(
        id = "s_0",
        title = title.ifBlank { "Bài trình chiếu mới" },
        subtitle = "Soạn thảo bằng Edu Office PowerPoint",
        bodyLines = listOf(
          "• Nhấn đúp hoặc dùng thanh Home để chỉnh sửa tiêu đề và nội dung.",
          "• Chọn Design để thay đổi giao diện hoặc Slide Show để trình chiếu.",
        ),
      )
    )
  )
}
