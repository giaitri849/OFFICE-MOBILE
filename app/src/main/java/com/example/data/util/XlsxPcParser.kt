package com.example.data.util

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

/**
 * Pure-Kotlin OOXML (.xlsx) parser using Android's built-in ZipInputStream and XmlPullParser.
 * Zero Apache POI or java.awt.* dependencies. 100% offline.
 */
object XlsxPcParser {
  private const val MAX_ENTRY_BYTES = 24 * 1024 * 1024 // 24 MB guard per XML entry
  const val MAX_SHEET_COLS = 512
  const val MIN_PC_GRID_COLS = 26 // A -> Z
  const val MIN_PC_GRID_ROWS = 100 // 1 -> 100
  const val EXTRA_BUFFER_COLS = 15
  const val EXTRA_BUFFER_ROWS = 50

  internal var pullParserProvider: () -> XmlPullParser = { Xml.newPullParser() }

  private data class SheetMeta(
    val name: String,
    val relId: String,
    val sheetId: Int,
  )

  private data class ParsedFont(
    val name: String? = null,
    val sizePt: Float = 11f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val isStrike: Boolean = false,
    val colorHex: String = "#111827",
  )

  private data class ParsedBorder(
    val top: XlsxBorderEdge? = null,
    val right: XlsxBorderEdge? = null,
    val bottom: XlsxBorderEdge? = null,
    val left: XlsxBorderEdge? = null,
  )

  /**
   * Standard Excel 64-entry indexed color palette (OOXML section 18.8.27).
   */
  private val indexedPalette: List<String> = listOf(
    "#000000", "#FFFFFF", "#FF0000", "#00FF00", "#0000FF", "#FFFF00", "#FF00FF", "#00FFFF",
    "#000000", "#FFFFFF", "#FF0000", "#00FF00", "#0000FF", "#FFFF00", "#FF00FF", "#00FFFF",
    "#800000", "#008000", "#000080", "#808000", "#800080", "#008080", "#C0C0C0", "#808080",
    "#9999FF", "#993366", "#FFFFCC", "#CCFFFF", "#660066", "#FF8080", "#0066CC", "#CCCCFF",
    "#000080", "#FF00FF", "#FFFF00", "#00FFFF", "#800080", "#800000", "#008080", "#0000FF",
    "#00CCFF", "#CCFFFF", "#CCFFCC", "#FFFF99", "#99CCFF", "#FF99CC", "#CC99FF", "#FFCC99",
    "#3366FF", "#33CCCC", "#99CC00", "#FFCC00", "#FF9900", "#FF6600", "#666699", "#969696",
    "#003366", "#339966", "#003300", "#333300", "#993300", "#993366", "#333399", "#333333",
  )

  /** Default Office theme color order (index 0..11 in Excel styles.xml theme attribute). */
  private val defaultThemeColors: List<String> = listOf(
    "#FFFFFF", // 0: lt1
    "#000000", // 1: dk1
    "#E7E6E6", // 2: lt2
    "#44546A", // 3: dk2
    "#4472C4", // 4: accent1
    "#ED7D31", // 5: accent2
    "#A5A5A5", // 6: accent3
    "#FFC000", // 7: accent4
    "#5B9BD5", // 8: accent5
    "#70AD47", // 9: accent6
    "#0563C1", // 10: hlink
    "#954F72", // 11: folHlink
  )

  fun isZipFileSignature(bytes: ByteArray): Boolean =
    bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

  fun isOle2BinarySignature(bytes: ByteArray): Boolean =
    bytes.size >= 4 &&
      bytes[0] == 0xD0.toByte() &&
      bytes[1] == 0xCF.toByte() &&
      bytes[2] == 0x11.toByte() &&
      bytes[3] == 0xE0.toByte()

  fun looksLikeHtmlResponse(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val sample = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8).trimStart().lowercase(Locale.US)
    return sample.startsWith("<!doctype") ||
      sample.startsWith("<html") ||
      sample.startsWith("<head") ||
      sample.startsWith("<script") ||
      sample.contains("<html") ||
      sample.contains("accounts.google.com") ||
      sample.contains("servicelogin") ||
      sample.contains("virus scan")
  }

  fun parseXlsxFile(file: File, titleHint: String? = null): XlsxParseResult {
    if (!file.exists() || file.length() == 0L) {
      return XlsxParseResult.Error("Tệp bảng tính trống hoặc không tồn tại trên thiết bị.")
    }

    val headerBytes = runCatching {
      FileInputStream(file).use { fis ->
        val buf = ByteArray(512)
        val read = fis.read(buf)
        if (read <= 0) ByteArray(0) else buf.copyOf(read)
      }
    }.getOrElse {
      return XlsxParseResult.Error("Không thể đọc tệp bảng tính: ${it.localizedMessage ?: "Lỗi I/O"}")
    }

    // 1. Detect legacy .xls (Excel 97–2003 OLE2 binary) before attempting ZIP decompression
    val lowerName = (titleHint.orEmpty() + " " + file.name).lowercase(Locale.US)
    if (isOle2BinarySignature(headerBytes) ||
      (lowerName.endsWith(".xls") && !isZipFileSignature(headerBytes))
    ) {
      return XlsxParseResult.LegacyXls(
        "Tệp này thuộc định dạng Excel cũ (.xls 97–2003). Vui lòng lưu lại thành định dạng .xlsx trên máy tính hoặc Google Sheets để xem đầy đủ bố cục, màu sắc và công thức như bản PC."
      )
    }

    // 2. Validate ZIP magic signature (0x50, 0x4B = "PK") before unzipping
    if (!isZipFileSignature(headerBytes)) {
      val isHtml = looksLikeHtmlResponse(headerBytes)
      val msg = if (isHtml) {
        "Tệp tải từ Google Drive trả về trang web thay vì tệp Excel (.xlsx). Có thể tệp đang đặt ở chế độ riêng tư, phiên đăng nhập đã hết hạn, hoặc tệp quá lớn cần xác nhận tải xuống. Vui lòng đăng nhập Google hoặc kiểm tra quyền chia sẻ của liên kết."
      } else {
        "Định dạng tệp không phải là Excel .xlsx hợp lệ (thiếu chữ ký nén ZIP chuẩn)."
      }
      return XlsxParseResult.InvalidOrHtml(message = msg, looksLikeHtml = isHtml)
    }

    return runCatching {
      FileInputStream(file).use { fis ->
        parseXlsxStream(fis, titleHint ?: file.name)
      }
    }.getOrElse { err ->
      XlsxParseResult.Error("Không thể giải mã tệp Excel: ${err.localizedMessage ?: "Tệp bị lỗi cấu trúc"}")
    }
  }

  fun parseXlsxStream(input: InputStream, title: String): XlsxParseResult {
    val entries = HashMap<String, ByteArray>()
    ZipInputStream(input.buffered()).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val normalized = normalizeZipPath(entry.name)
          if (isRelevantEntry(normalized)) {
            val bytes = readBoundedBytes(zis, MAX_ENTRY_BYTES)
            if (bytes != null) {
              entries[normalized] = bytes
            }
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    if (entries.isEmpty()) {
      return XlsxParseResult.Error("Tệp không chứa dữ liệu trang tính Excel hợp lệ.")
    }

    // 1. Parse theme colors (optional)
    val themeColors = entries["xl/theme/theme1.xml"]
      ?.let { runCatching { parseThemeColors(it) }.getOrNull() }
      ?: defaultThemeColors

    // 2. Parse sharedStrings.xml (full UTF-8 Vietnamese + rich text runs)
    val sharedStrings = entries["xl/sharedStrings.xml"]
      ?.let { runCatching { parseSharedStrings(it) }.getOrNull() }
      ?: emptyList()

    // 3. Parse styles.xml (fonts, fills, borders, alignments, numFmts)
    val styles = entries["xl/styles.xml"]
      ?.let { runCatching { parseStyles(it, themeColors) }.getOrNull() }
      ?: listOf(XlsxCellStyle())

    // 4. Parse workbook.xml & workbook.xml.rels
    val relMap = entries["xl/_rels/workbook.xml.rels"]
      ?.let { runCatching { parseRelationships(it) }.getOrNull() }
      ?: emptyMap()

    val (sheetMetas, isDate1904) = entries["xl/workbook.xml"]
      ?.let { runCatching { parseWorkbook(it) }.getOrNull() }
      ?: (emptyList<SheetMeta>() to false)

    val worksheets = mutableListOf<XlsxWorksheet>()
    if (sheetMetas.isNotEmpty()) {
      sheetMetas.forEachIndexed { idx, meta ->
        val rawTarget = relMap[meta.relId]
        val resolvedPath = resolveWorksheetPath(rawTarget, idx + 1)
        val actualPath = if (entries.containsKey(resolvedPath)) resolvedPath else "xl/worksheets/sheet${idx + 1}.xml"
        val sheetBytes = entries[actualPath]
        if (sheetBytes != null) {
          val parsedSheet = runCatching {
            parseWorksheet(
              xmlBytes = sheetBytes,
              name = meta.name,
              sheetIndex = idx,
              sharedStrings = sharedStrings,
              styles = styles,
              isDate1904 = isDate1904,
              themeColors = themeColors,
              xmlEntryPath = actualPath,
            )
          }.getOrElse {
            XlsxWorksheet(name = meta.name, sheetIndex = idx, rowCount = MIN_PC_GRID_ROWS, colCount = MIN_PC_GRID_COLS, xmlEntryPath = actualPath)
          }
          worksheets.add(parsedSheet)
        }
      }
    }

    // Fallback if workbook.xml didn't map cleanly: scan xl/worksheets/sheet*.xml in numeric order
    if (worksheets.isEmpty()) {
      val sheetKeys = entries.keys
        .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
        .sortedBy { key ->
          Regex("sheet(\\d+)\\.xml$").find(key)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE
        }
      sheetKeys.forEachIndexed { idx, key ->
        val bytes = entries[key] ?: return@forEachIndexed
        val ws = runCatching {
          parseWorksheet(
            xmlBytes = bytes,
            name = "Sheet${idx + 1}",
            sheetIndex = idx,
            sharedStrings = sharedStrings,
            styles = styles,
            isDate1904 = isDate1904,
            themeColors = themeColors,
            xmlEntryPath = key,
          )
        }.getOrElse {
          XlsxWorksheet(name = "Sheet${idx + 1}", sheetIndex = idx, rowCount = MIN_PC_GRID_ROWS, colCount = MIN_PC_GRID_COLS, xmlEntryPath = key)
        }
        worksheets.add(ws)
      }
    }

    if (worksheets.isEmpty()) {
      return XlsxParseResult.Error("Không tìm thấy trang tính nào trong tệp Excel.")
    }

    return XlsxParseResult.Success(
      XlsxWorkbookDocument(
        title = title,
        sheets = worksheets,
        styles = styles,
        isDate1904 = isDate1904,
      )
    )
  }

  private fun isRelevantEntry(path: String): Boolean {
    return path == "xl/workbook.xml" ||
      path == "xl/_rels/workbook.xml.rels" ||
      path == "xl/sharedStrings.xml" ||
      path == "xl/styles.xml" ||
      path == "xl/theme/theme1.xml" ||
      (path.startsWith("xl/worksheets/") && path.endsWith(".xml"))
  }

  private fun normalizeZipPath(raw: String): String =
    raw.replace('\\', '/').trimStart('/')

  private fun resolveWorksheetPath(target: String?, fallbackIndex: Int): String {
    if (target.isNullOrBlank()) return "xl/worksheets/sheet$fallbackIndex.xml"
    val clean = target.replace('\\', '/').trim()
    return when {
      clean.startsWith("/xl/") -> clean.removePrefix("/")
      clean.startsWith("xl/") -> clean
      clean.startsWith("/") -> clean.removePrefix("/")
      clean.startsWith("../") -> clean.removePrefix("../")
      else -> "xl/$clean"
    }
  }

  private fun readBoundedBytes(zis: ZipInputStream, maxBytes: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (true) {
      val read = zis.read(buf)
      if (read <= 0) break
      total += read
      if (total > maxBytes) return null
      out.write(buf, 0, read)
    }
    return out.toByteArray()
  }

  private fun createParser(bytes: ByteArray): XmlPullParser {
    val parser = pullParserProvider()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
    return parser
  }

  private fun localTag(rawName: String?): String =
    rawName?.substringAfter(':').orEmpty()

  private fun attr(parser: XmlPullParser, name: String): String? {
    val direct = parser.getAttributeValue(null, name)
    if (direct != null) return direct
    for (i in 0 until parser.attributeCount) {
      val attrName = parser.getAttributeName(i)
      if (attrName == name || attrName.substringAfter(':') == name) {
        return parser.getAttributeValue(i)
      }
    }
    return null
  }

  private fun parseThemeColors(xmlBytes: ByteArray): List<String> {
    val slots = LinkedHashMap<String, String>()
    val parser = createParser(xmlBytes)
    var inClrScheme = false
    var currentSlot: String? = null

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = localTag(parser.name)
          when {
            tag == "clrScheme" -> inClrScheme = true
            inClrScheme && tag in setOf("lt1", "dk1", "lt2", "dk2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink") -> {
              currentSlot = tag
            }
            inClrScheme && currentSlot != null && tag == "srgbClr" -> {
              attr(parser, "val")?.takeIf { it.length == 6 }?.let { hex ->
                slots[currentSlot!!] = "#${hex.uppercase(Locale.US)}"
              }
            }
            inClrScheme && currentSlot != null && tag == "sysClr" -> {
              attr(parser, "lastClr")?.takeIf { it.length == 6 }?.let { hex ->
                slots[currentSlot!!] = "#${hex.uppercase(Locale.US)}"
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localTag(parser.name)
          if (tag == "clrScheme") inClrScheme = false
          if (tag == currentSlot) currentSlot = null
        }
      }
      event = parser.next()
    }

    val order = listOf("lt1", "dk1", "lt2", "dk2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink")
    return order.mapIndexed { i, key -> slots[key] ?: defaultThemeColors[i] }
  }

  private fun parseRelationships(xmlBytes: ByteArray): Map<String, String> {
    val map = HashMap<String, String>()
    val parser = createParser(xmlBytes)
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && localTag(parser.name) == "Relationship") {
        val id = attr(parser, "Id")
        val target = attr(parser, "Target")
        if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
          map[id] = target
        }
      }
      event = parser.next()
    }
    return map
  }

  private fun parseWorkbook(xmlBytes: ByteArray): Pair<List<SheetMeta>, Boolean> {
    val sheets = mutableListOf<SheetMeta>()
    var isDate1904 = false
    val parser = createParser(xmlBytes)
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localTag(parser.name)) {
          "workbookPr" -> {
            val d1904 = attr(parser, "date1904")
            isDate1904 = d1904 == "1" || d1904.equals("true", ignoreCase = true)
          }
          "sheet" -> {
            val state = attr(parser, "state")
            // Include visible sheets (skip veryHidden only if desired; keep hidden tabs omitted? Show all except veryHidden)
            if (state != "veryHidden") {
              val name = attr(parser, "name")?.ifBlank { "Sheet${sheets.size + 1}" } ?: "Sheet${sheets.size + 1}"
              val relId = attr(parser, "id").orEmpty()
              val sheetId = attr(parser, "sheetId")?.toIntOrNull() ?: (sheets.size + 1)
              sheets.add(SheetMeta(name = name, relId = relId, sheetId = sheetId))
            }
          }
        }
      }
      event = parser.next()
    }
    return sheets to isDate1904
  }

  /**
   * Parses xl/sharedStrings.xml including plain <si><t> and rich-text <si><r><t> Vietnamese strings.
   * Skips phonetic <rPh> blocks so duplicate furigana/phonetic runs aren't appended.
   */
  private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
    val list = ArrayList<String>(256)
    val parser = createParser(xmlBytes)
    var inSi = false
    var inPhonetic = false
    var inText = false
    val sb = StringBuilder()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "si" -> {
              inSi = true
              sb.setLength(0)
            }
            "rPh" -> inPhonetic = true
            "t" -> if (inSi && !inPhonetic) inText = true
          }
        }
        XmlPullParser.TEXT -> {
          if (inSi && inText && !inPhonetic) {
            sb.append(parser.text.orEmpty())
          }
        }
        XmlPullParser.END_TAG -> {
          when (localTag(parser.name)) {
            "t" -> inText = false
            "rPh" -> inPhonetic = false
            "si" -> {
              list.add(sb.toString())
              inSi = false
              inText = false
            }
          }
        }
      }
      event = parser.next()
    }
    return list
  }

  private fun parseStyles(xmlBytes: ByteArray, themeColors: List<String>): List<XlsxCellStyle> {
    val numFmts = HashMap<Int, String>()
    val fonts = mutableListOf<ParsedFont>()
    val fills = mutableListOf<String?>()
    val borders = mutableListOf<ParsedBorder>()
    val cellXfs = mutableListOf<XlsxCellStyle>()

    val parser = createParser(xmlBytes)
    var section = ""

    // Font parsing state
    var curFontName: String? = null
    var curFontSize = 11f
    var curBold = false
    var curItalic = false
    var curUnderline = false
    var curStrike = false
    var curFontColor = "#111827"

    // Fill parsing state
    var curPatternType: String? = null
    var curFillFg: String? = null
    var curFillBg: String? = null

    // Border parsing state
    var curBorderEdgeName: String? = null
    var curBorderEdgeStyle: String? = null
    var curBorderEdgeColor = "#9CA3AF"
    var curTop: XlsxBorderEdge? = null
    var curRight: XlsxBorderEdge? = null
    var curBottom: XlsxBorderEdge? = null
    var curLeft: XlsxBorderEdge? = null

    // cellXfs parsing state
    var inCellXfs = false
    var curXfNumFmtId = 0
    var curXfFontId = 0
    var curXfFillId = 0
    var curXfBorderId = 0
    var curXfHAlign: String? = null
    var curXfVAlign = "bottom"
    var curXfWrap = false
    var curXfIndent = 0

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = localTag(parser.name)
          when (tag) {
            "numFmts" -> section = "numFmts"
            "fonts" -> section = "fonts"
            "fills" -> section = "fills"
            "borders" -> section = "borders"
            "cellXfs" -> {
              section = "cellXfs"
              inCellXfs = true
            }
            "cellStyleXfs" -> section = "cellStyleXfs"

            "numFmt" -> if (section == "numFmts") {
              val id = attr(parser, "numFmtId")?.toIntOrNull()
              val code = attr(parser, "formatCode")
              if (id != null && !code.isNullOrBlank()) {
                numFmts[id] = code
              }
            }

            "font" -> if (section == "fonts") {
              curFontName = null
              curFontSize = 11f
              curBold = false
              curItalic = false
              curUnderline = false
              curStrike = false
              curFontColor = "#111827"
            }
            "b" -> if (section == "fonts") {
              val v = attr(parser, "val")
              curBold = v == null || (v != "0" && !v.equals("false", true))
            }
            "i" -> if (section == "fonts") {
              val v = attr(parser, "val")
              curItalic = v == null || (v != "0" && !v.equals("false", true))
            }
            "u" -> if (section == "fonts") {
              val v = attr(parser, "val")
              curUnderline = v == null || !v.equals("none", true)
            }
            "strike" -> if (section == "fonts") {
              val v = attr(parser, "val")
              curStrike = v == null || (v != "0" && !v.equals("false", true))
            }
            "sz" -> if (section == "fonts") {
              attr(parser, "val")?.toFloatOrNull()?.let { curFontSize = it.coerceIn(7f, 48f) }
            }
            "name" -> if (section == "fonts") {
              attr(parser, "val")?.takeIf { it.isNotBlank() }?.let { curFontName = it }
            }
            "color" -> {
              val resolved = resolveExcelColor(parser, themeColors)
              when {
                section == "fonts" && resolved != null -> curFontColor = resolved
                section == "borders" && curBorderEdgeName != null && resolved != null -> curBorderEdgeColor = resolved
              }
            }

            "fill" -> if (section == "fills") {
              curPatternType = null
              curFillFg = null
              curFillBg = null
            }
            "patternFill" -> if (section == "fills") {
              curPatternType = attr(parser, "patternType")
            }
            "fgColor" -> if (section == "fills") {
              curFillFg = resolveExcelColor(parser, themeColors)
            }
            "bgColor" -> if (section == "fills") {
              curFillBg = resolveExcelColor(parser, themeColors)
            }

            "border" -> if (section == "borders") {
              curTop = null
              curRight = null
              curBottom = null
              curLeft = null
              curBorderEdgeName = null
            }
            "top", "right", "bottom", "left" -> if (section == "borders") {
              curBorderEdgeName = tag
              curBorderEdgeStyle = attr(parser, "style")
              curBorderEdgeColor = "#9CA3AF"
            }

            "xf" -> if (inCellXfs && section == "cellXfs") {
              curXfNumFmtId = attr(parser, "numFmtId")?.toIntOrNull() ?: 0
              curXfFontId = attr(parser, "fontId")?.toIntOrNull() ?: 0
              curXfFillId = attr(parser, "fillId")?.toIntOrNull() ?: 0
              curXfBorderId = attr(parser, "borderId")?.toIntOrNull() ?: 0
              curXfHAlign = null
              curXfVAlign = "bottom"
              curXfWrap = false
              curXfIndent = 0
            }
            "alignment" -> if (inCellXfs && section == "cellXfs") {
              curXfHAlign = when (attr(parser, "horizontal")?.lowercase(Locale.US)) {
                "center", "centercontinuous" -> "center"
                "right" -> "right"
                "left" -> "left"
                "justify", "distributed" -> "justify"
                else -> null
              }
              curXfVAlign = when (attr(parser, "vertical")?.lowercase(Locale.US)) {
                "top" -> "top"
                "center", "distributed", "justify" -> "middle"
                else -> "bottom"
              }
              val wrap = attr(parser, "wrapText")
              curXfWrap = wrap == "1" || wrap.equals("true", ignoreCase = true)
              curXfIndent = attr(parser, "indent")?.toIntOrNull()?.coerceIn(0, 12) ?: 0
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localTag(parser.name)
          when (tag) {
            "font" -> if (section == "fonts") {
              fonts.add(
                ParsedFont(
                  name = curFontName,
                  sizePt = curFontSize,
                  isBold = curBold,
                  isItalic = curItalic,
                  isUnderline = curUnderline,
                  isStrike = curStrike,
                  colorHex = curFontColor,
                )
              )
            }
            "fill" -> if (section == "fills") {
              val resolvedFill = when (curPatternType?.lowercase(Locale.US)) {
                "solid" -> curFillFg ?: curFillBg
                "none", null -> null
                else -> curFillFg ?: curFillBg
              }
              fills.add(resolvedFill)
            }
            "top", "right", "bottom", "left" -> if (section == "borders") {
              val edge = curBorderEdgeStyle
                ?.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) }
                ?.let { XlsxBorderEdge(style = it, colorHex = curBorderEdgeColor) }
              when (tag) {
                "top" -> curTop = edge
                "right" -> curRight = edge
                "bottom" -> curBottom = edge
                "left" -> curLeft = edge
              }
              curBorderEdgeName = null
            }
            "border" -> if (section == "borders") {
              borders.add(ParsedBorder(curTop, curRight, curBottom, curLeft))
            }
            "xf" -> if (inCellXfs && section == "cellXfs") {
              val font = fonts.getOrNull(curXfFontId) ?: ParsedFont()
              val fillColor = fills.getOrNull(curXfFillId)
              val border = borders.getOrNull(curXfBorderId) ?: ParsedBorder()
              cellXfs.add(
                XlsxCellStyle(
                  fontFamily = font.name,
                  fontSizePt = font.sizePt,
                  isBold = font.isBold,
                  isItalic = font.isItalic,
                  isUnderline = font.isUnderline,
                  isStrike = font.isStrike,
                  textColorHex = font.colorHex,
                  fillColorHex = fillColor,
                  horizontalAlign = curXfHAlign,
                  verticalAlign = curXfVAlign,
                  wrapText = curXfWrap,
                  borderTop = border.top,
                  borderRight = border.right,
                  borderBottom = border.bottom,
                  borderLeft = border.left,
                  numFmtId = curXfNumFmtId,
                  formatCode = numFmts[curXfNumFmtId],
                  indentLevel = curXfIndent,
                )
              )
            }
            "cellXfs" -> {
              inCellXfs = false
              section = ""
            }
            "numFmts", "fonts", "fills", "borders", "cellStyleXfs" -> section = ""
          }
        }
      }
      event = parser.next()
    }

    return if (cellXfs.isEmpty()) listOf(XlsxCellStyle()) else cellXfs
  }

  private fun resolveExcelColor(parser: XmlPullParser, themeColors: List<String>): String? {
    val rgb = attr(parser, "rgb")?.trim()
    if (!rgb.isNullOrBlank()) {
      val hex6 = when {
        rgb.length == 8 -> rgb.substring(2) // AARRGGBB -> RRGGBB
        rgb.length == 6 -> rgb
        else -> null
      }
      if (hex6 != null && hex6.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
        return "#${hex6.uppercase(Locale.US)}"
      }
    }

    val themeIdx = attr(parser, "theme")?.toIntOrNull()
    if (themeIdx != null) {
      val base = themeColors.getOrElse(themeIdx) { defaultThemeColors.getOrElse(themeIdx) { "#111827" } }
      val tint = attr(parser, "tint")?.toDoubleOrNull() ?: 0.0
      return applyTint(base, tint)
    }

    val indexed = attr(parser, "indexed")?.toIntOrNull()
    if (indexed != null && indexed in indexedPalette.indices) {
      return indexedPalette[indexed]
    }
    return null
  }

  /**
   * Applies OOXML color tint (-1.0 darkens toward black, +1.0 lightens toward white).
   */
  private fun applyTint(hex: String, tint: Double): String {
    if (kotlin.math.abs(tint) < 0.001) return hex
    val clean = hex.removePrefix("#")
    if (clean.length != 6) return hex
    val r = clean.substring(0, 2).toIntOrNull(16) ?: return hex
    val g = clean.substring(2, 4).toIntOrNull(16) ?: return hex
    val b = clean.substring(4, 6).toIntOrNull(16) ?: return hex

    fun adjust(channel: Int): Int {
      val out = if (tint < 0.0) {
        channel * (1.0 + tint)
      } else {
        channel * (1.0 - tint) + 255.0 * tint
      }
      return out.roundToInt().coerceIn(0, 255)
    }

    return "#%02X%02X%02X".format(Locale.US, adjust(r), adjust(g), adjust(b))
  }

  private fun parseWorksheet(
    xmlBytes: ByteArray,
    name: String,
    sheetIndex: Int,
    sharedStrings: List<String>,
    styles: List<XlsxCellStyle>,
    isDate1904: Boolean,
    themeColors: List<String> = defaultThemeColors,
    xmlEntryPath: String? = null,
  ): XlsxWorksheet {
    val colWidthsPx = HashMap<Int, Int>()
    val rowHeightsPx = HashMap<Int, Int>()
    val hiddenRows = HashSet<Int>()
    val hiddenCols = HashSet<Int>()
    val merges = mutableListOf<XlsxMergeRegion>()
    val cellsByRow = LinkedHashMap<Int, MutableMap<Int, XlsxCell>>()

    var frozenRows = 0
    var frozenCols = 0
    var maxRowIdx = -1
    var maxColIdx = -1
    var defaultColWidthPx = 76
    var defaultRowHeightPx = 24
    var tabColorHex: String? = null
    var autoFilterRow: Int? = null

    val parser = createParser(xmlBytes)
    var currentRowIndex = -1
    var nextAutoCol = 0

    // Active cell state
    var inCell = false
    var cellRef = ""
    var cellRow = 0
    var cellCol = 0
    var cellType = ""
    var cellStyleIdx = 0
    var inValue = false
    var inFormula = false
    var inInlineStr = false
    var inInlinePhonetic = false
    var inInlineText = false
    val valueSb = StringBuilder()
    val formulaSb = StringBuilder()
    val inlineSb = StringBuilder()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = localTag(parser.name)
          when (tag) {
            "tabColor" -> {
              tabColorHex = resolveExcelColor(parser, themeColors)
            }
            "autoFilter" -> {
              attr(parser, "ref")?.let { ref ->
                parseMergeRegion(ref)?.let { reg ->
                  autoFilterRow = reg.startRow
                }
              }
            }
            "sheetFormatPr" -> {
              attr(parser, "defaultRowHeight")?.toFloatOrNull()?.let { pt ->
                defaultRowHeightPx = (pt * 1.333f).roundToInt().coerceIn(20, 120)
              }
              attr(parser, "defaultColWidth")?.toFloatOrNull()?.let { chars ->
                defaultColWidthPx = excelCharsToPx(chars)
              }
            }
            "pane" -> {
              // STRICT FREEZE PANES RULE: ONLY freeze rows/cols when original file explicitly specifies
              // state="frozen" or state="frozenSplit". Never auto-freeze otherwise.
              val state = attr(parser, "state").orEmpty().trim().lowercase(Locale.US)
              if (state == "frozen" || state == "frozensplit") {
                val xSplit = attr(parser, "xSplit")?.toDoubleOrNull()?.roundToInt() ?: 0
                val ySplit = attr(parser, "ySplit")?.toDoubleOrNull()?.roundToInt() ?: 0
                frozenCols = xSplit.coerceIn(0, 20)
                frozenRows = ySplit.coerceIn(0, 50)
              }
            }
            "col" -> {
              val minC = (attr(parser, "min")?.toIntOrNull() ?: 1) - 1
              val maxC = (attr(parser, "max")?.toIntOrNull() ?: (minC + 1)) - 1
              val hidden = attr(parser, "hidden") == "1" || attr(parser, "hidden").equals("true", true)
              val widthChars = attr(parser, "width")?.toFloatOrNull()
              val cappedMax = minOf(maxC, MAX_SHEET_COLS - 1)
              for (c in minC.coerceAtLeast(0)..cappedMax) {
                if (hidden) {
                  hiddenCols.add(c)
                } else if (widthChars != null) {
                  colWidthsPx[c] = excelCharsToPx(widthChars)
                }
              }
            }
            "row" -> {
              val rNum = attr(parser, "r")?.toIntOrNull()
              currentRowIndex = if (rNum != null) (rNum - 1).coerceAtLeast(0) else currentRowIndex + 1
              nextAutoCol = 0
              if (currentRowIndex > maxRowIdx) maxRowIdx = currentRowIndex
              val hidden = attr(parser, "hidden") == "1" || attr(parser, "hidden").equals("true", true)
              if (hidden) {
                hiddenRows.add(currentRowIndex)
              } else {
                attr(parser, "ht")?.toFloatOrNull()?.let { htPt ->
                  rowHeightsPx[currentRowIndex] = (htPt * 1.333f).roundToInt().coerceIn(18, 260)
                }
              }
            }
            "c" -> {
              inCell = true
              cellRef = attr(parser, "r").orEmpty()
              val parsedCoord = parseCellAddress(cellRef)
              if (parsedCoord != null) {
                cellRow = parsedCoord.first
                cellCol = parsedCoord.second
                nextAutoCol = cellCol + 1
              } else {
                cellRow = currentRowIndex.coerceAtLeast(0)
                cellCol = nextAutoCol++
                cellRef = "${colIndexToLetters(cellCol)}${cellRow + 1}"
              }
              cellType = attr(parser, "t").orEmpty()
              cellStyleIdx = attr(parser, "s")?.toIntOrNull() ?: 0
              valueSb.setLength(0)
              formulaSb.setLength(0)
              inlineSb.setLength(0)
              inValue = false
              inFormula = false
              inInlineStr = false
              inInlinePhonetic = false
              inInlineText = false
            }
            "v" -> if (inCell) inValue = true
            "f" -> if (inCell) inFormula = true
            "is" -> if (inCell) {
              inInlineStr = true
              inInlinePhonetic = false
            }
            "rPh" -> if (inCell && inInlineStr) inInlinePhonetic = true
            "t" -> if (inCell && inInlineStr && !inInlinePhonetic) inInlineText = true
            "mergeCell" -> {
              attr(parser, "ref")?.let { ref ->
                parseMergeRegion(ref)?.let { region ->
                  merges.add(region)
                  if (region.endRow > maxRowIdx) maxRowIdx = region.endRow
                  if (region.endCol > maxColIdx) maxColIdx = region.endCol
                }
              }
            }
          }
        }
        XmlPullParser.TEXT -> {
          if (inCell) {
            when {
              inValue -> valueSb.append(parser.text.orEmpty())
              inFormula -> formulaSb.append(parser.text.orEmpty())
              inInlineStr && inInlineText && !inInlinePhonetic -> inlineSb.append(parser.text.orEmpty())
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localTag(parser.name)
          when (tag) {
            "v" -> inValue = false
            "f" -> inFormula = false
            "t" -> inInlineText = false
            "rPh" -> inInlinePhonetic = false
            "is" -> {
              inInlineStr = false
              inInlinePhonetic = false
              inInlineText = false
            }
            "c" -> {
              if (inCell && cellCol < MAX_SHEET_COLS) {
                runCatching {
                  val style = styles.getOrElse(cellStyleIdx) { styles.firstOrNull() ?: XlsxCellStyle() }
                  val rawV = valueSb.toString()
                  val rawF = formulaSb.toString().trim()
                  val formula = if (rawF.isNotEmpty()) {
                    if (rawF.startsWith("=")) rawF else "=$rawF"
                  } else null

                  var isNum = false
                  // STRICT DATA INTEGRITY:
                  // - String cells (s, inlineStr, str) are preserved verbatim (never coerce leading zeros on CCCD/phone/IDs).
                  // - Formula cells ALWAYS display the cached <v> computed by PC Excel / Google Sheets (never re-evaluate).
                  // - Numeric cells (n or omitted t) are parsed via BigDecimal to avoid float drift & 1.23E+11 truncation.
                  val displayText = when (cellType) {
                    "s" -> {
                      val idx = rawV.trim().toIntOrNull()
                      if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    "inlineStr" -> inlineSb.toString()
                    "str" -> rawV
                    "b" -> if (rawV.trim() == "1" || rawV.trim().equals("true", true)) "TRUE" else "FALSE"
                    "e" -> rawV.ifBlank { "#ERROR!" }
                    else -> {
                      if (rawV.isBlank()) {
                        ""
                      } else if (XlsxNumberFormatter.parseExactBigDecimalOrNull(rawV) != null) {
                        isNum = true
                        XlsxNumberFormatter.formatNumericCell(
                          raw = rawV,
                          numFmtId = style.numFmtId,
                          customFormatCode = style.formatCode,
                          isDate1904 = isDate1904,
                        )
                      } else {
                        rawV
                      }
                    }
                  }

                  val hasBorderOrFill = style.fillColorHex != null ||
                    style.borderTop != null || style.borderBottom != null ||
                    style.borderLeft != null || style.borderRight != null

                  if (displayText.isNotEmpty() || formula != null || hasBorderOrFill) {
                    if (cellRow > maxRowIdx) maxRowIdx = cellRow
                    if (cellCol > maxColIdx) maxColIdx = cellCol
                    val rowMap = cellsByRow.getOrPut(cellRow) { HashMap() }
                    rowMap[cellCol] = XlsxCell(
                      row = cellRow,
                      col = cellCol,
                      address = cellRef,
                      displayText = displayText,
                      formula = formula,
                      rawValue = rawV,
                      isNumeric = isNum,
                      styleIndex = cellStyleIdx,
                      isForceText = (cellType == "s" || cellType == "inlineStr" || cellType == "str" || style.numFmtId == 49 || style.formatCode == "@"),
                    )
                  }
                }
              }
              inCell = false
            }
          }
        }
      }
      event = parser.next()
    }

    val dataRows = (maxRowIdx + 1).coerceAtLeast(0)
    val dataCols = (maxColIdx + 1).coerceAtLeast(0)
    // Always initialize a wide PC Excel canvas: at least 26 cols (A->Z) x 100 rows (1->100),
    // and when data is larger, expand by +15 cols and +50 rows so the user always has open workspace.
    val finalRows = maxOf(dataRows + EXTRA_BUFFER_ROWS, MIN_PC_GRID_ROWS)
    val finalCols = maxOf(dataCols + EXTRA_BUFFER_COLS, MIN_PC_GRID_COLS).coerceIn(MIN_PC_GRID_COLS, MAX_SHEET_COLS)

    return XlsxWorksheet(
      name = name,
      sheetIndex = sheetIndex,
      rowCount = finalRows,
      colCount = finalCols,
      frozenRows = frozenRows.coerceAtMost(finalRows - 1).coerceAtLeast(0),
      frozenCols = frozenCols.coerceAtMost(finalCols - 1).coerceAtLeast(0),
      colWidthsPx = colWidthsPx,
      rowHeightsPx = rowHeightsPx,
      hiddenRows = hiddenRows,
      hiddenCols = hiddenCols,
      merges = merges,
      cellsByRow = cellsByRow,
      defaultColWidthPx = defaultColWidthPx,
      defaultRowHeightPx = defaultRowHeightPx,
      xmlEntryPath = xmlEntryPath,
      tabColorHex = tabColorHex,
      autoFilterRow = autoFilterRow,
    )
  }

  private fun excelCharsToPx(chars: Float): Int =
    (chars * 7.6f + 12f).roundToInt().coerceIn(36, 460)

  fun parseCellAddress(ref: String): Pair<Int, Int>? {
    if (ref.isBlank()) return null
    var col = 0
    var row = 0
    var inDigits = false
    for (ch in ref) {
      when {
        ch in 'A'..'Z' && !inDigits -> col = col * 26 + (ch - 'A' + 1)
        ch in 'a'..'z' && !inDigits -> col = col * 26 + (ch - 'a' + 1)
        ch in '0'..'9' -> {
          inDigits = true
          row = row * 10 + (ch - '0')
        }
        else -> return null
      }
    }
    if (col <= 0 || row <= 0) return null
    return (row - 1) to (col - 1)
  }

  fun parseMergeRegion(ref: String): XlsxMergeRegion? {
    val parts = ref.split(':')
    if (parts.size != 2) return null
    val start = parseCellAddress(parts[0].trim()) ?: return null
    val end = parseCellAddress(parts[1].trim()) ?: return null
    return XlsxMergeRegion(
      startRow = minOf(start.first, end.first),
      startCol = minOf(start.second, end.second),
      endRow = maxOf(start.first, end.first),
      endCol = maxOf(start.second, end.second),
    )
  }

  fun colIndexToLetters(index: Int): String {
    var n = index
    val sb = StringBuilder()
    while (n >= 0) {
      sb.append(('A'.code + (n % 26)).toChar())
      n = n / 26 - 1
    }
    return sb.reverse().toString()
  }
}
