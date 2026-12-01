package com.example.data.util

import android.util.Xml
import com.example.data.remote.DriveWordDownloader
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

/**
 * Pure-Kotlin OOXML Word (.docx) parser using Android's built-in ZipInputStream & XmlPullParser.
 * - Zero Apache POI, docx4j, or java.awt.* dependencies. 100% offline.
 * - Extracts word/media/ files directly to an isolated session cache folder (no Base64 RAM bloat).
 * - Resolves page setup (twips->px), style inheritance, numbering.xml lists, full tables (gridSpan,
 *   vMerge rowspan, percentage column widths, explicit none/nil borders), headers & footers.
 */
object DocxPcParser {
  private const val MAX_XML_ENTRY_BYTES = 24 * 1024 * 1024
  private const val MAX_MEDIA_FILE_BYTES = 12 * 1024 * 1024
  private const val MEDIA_DIR_PREFIX = "docx_render_"

  internal var pullParserProvider: () -> XmlPullParser = { Xml.newPullParser() }

  private val highlightColorMap: Map<String, String> = mapOf(
    "yellow" to "#FEF08A",
    "green" to "#BBF7D0",
    "cyan" to "#A5F3FC",
    "magenta" to "#F5D0FE",
    "blue" to "#BFDBFE",
    "red" to "#FECACA",
    "darkblue" to "#1E3A8A",
    "darkcyan" to "#155E75",
    "darkgreen" to "#166534",
    "darkmagenta" to "#701A75",
    "darkred" to "#991B1B",
    "darkyellow" to "#A16207",
    "darkgray" to "#9CA3AF",
    "lightgray" to "#E5E7EB",
    "black" to "#111827",
    "white" to "#FFFFFF",
  )

  private data class RunStyle(
    val fontFamily: String? = null,
    val fontSizePt: Float? = null,
    val isBold: Boolean? = null,
    val isItalic: Boolean? = null,
    val isUnderline: Boolean? = null,
    val isStrike: Boolean? = null,
    val isSuperscript: Boolean? = null,
    val isSubscript: Boolean? = null,
    val colorHex: String? = null,
    val highlightHex: String? = null,
    val shadingHex: String? = null,
  ) {
    fun mergeWith(child: RunStyle): RunStyle = RunStyle(
      fontFamily = child.fontFamily ?: fontFamily,
      fontSizePt = child.fontSizePt ?: fontSizePt,
      isBold = child.isBold ?: isBold,
      isItalic = child.isItalic ?: isItalic,
      isUnderline = child.isUnderline ?: isUnderline,
      isStrike = child.isStrike ?: isStrike,
      isSuperscript = child.isSuperscript ?: isSuperscript,
      isSubscript = child.isSubscript ?: isSubscript,
      colorHex = child.colorHex ?: colorHex,
      highlightHex = child.highlightHex ?: highlightHex,
      shadingHex = child.shadingHex ?: shadingHex,
    )
  }

  private data class ParaStyle(
    val alignment: String? = null,
    val spaceBeforePx: Int? = null,
    val spaceAfterPx: Int? = null,
    val lineHeightMultiple: Float? = null,
    val indentLeftPx: Int? = null,
    val indentRightPx: Int? = null,
    val firstLineIndentPx: Int? = null,
    val shadingHex: String? = null,
    val borderBottom: DocxBorderEdge? = null,
    val numId: Int? = null,
    val ilvl: Int? = null,
    val outlineLvl: Int? = null,
  ) {
    fun mergeWith(child: ParaStyle): ParaStyle = ParaStyle(
      alignment = child.alignment ?: alignment,
      spaceBeforePx = child.spaceBeforePx ?: spaceBeforePx,
      spaceAfterPx = child.spaceAfterPx ?: spaceAfterPx,
      lineHeightMultiple = child.lineHeightMultiple ?: lineHeightMultiple,
      indentLeftPx = child.indentLeftPx ?: indentLeftPx,
      indentRightPx = child.indentRightPx ?: indentRightPx,
      firstLineIndentPx = child.firstLineIndentPx ?: firstLineIndentPx,
      shadingHex = child.shadingHex ?: shadingHex,
      borderBottom = child.borderBottom ?: borderBottom,
      numId = child.numId ?: numId,
      ilvl = child.ilvl ?: ilvl,
      outlineLvl = child.outlineLvl ?: outlineLvl,
    )
  }

  private data class StyleDefinition(
    val styleId: String,
    val name: String = "",
    val type: String = "paragraph",
    val basedOn: String? = null,
    val para: ParaStyle = ParaStyle(),
    val run: RunStyle = RunStyle(),
  )

  private data class StylesCatalog(
    val defaultPara: ParaStyle = ParaStyle(),
    val defaultRun: RunStyle = RunStyle(fontFamily = "Times New Roman", fontSizePt = 12f),
    val stylesById: Map<String, StyleDefinition> = emptyMap(),
  ) {
    fun resolveParaStyle(styleId: String?): ParaStyle {
      if (styleId.isNullOrBlank()) return defaultPara
      val chain = buildChain(styleId)
      var acc = defaultPara
      for (def in chain) acc = acc.mergeWith(def.para)
      return acc
    }

    fun resolveRunStyle(paraStyleId: String?, runStyleId: String? = null): RunStyle {
      var acc = defaultRun
      if (!paraStyleId.isNullOrBlank()) {
        for (def in buildChain(paraStyleId)) acc = acc.mergeWith(def.run)
      }
      if (!runStyleId.isNullOrBlank()) {
        for (def in buildChain(runStyleId)) acc = acc.mergeWith(def.run)
      }
      return acc
    }

    fun headingLevelFor(styleId: String?, directOutlineLvl: Int?): Int {
      if (directOutlineLvl != null && directOutlineLvl in 0..2) return directOutlineLvl + 1
      if (styleId.isNullOrBlank()) return 0
      val chain = buildChain(styleId)
      for (def in chain.asReversed()) {
        val out = def.para.outlineLvl
        if (out != null && out in 0..2) return out + 1
        val lowerId = def.styleId.lowercase(Locale.US)
        val lowerName = def.name.lowercase(Locale.US)
        when {
          lowerId == "heading1" || lowerId == "1" || lowerName == "heading 1" || lowerName.startsWith("tiêu đề 1") -> return 1
          lowerId == "heading2" || lowerId == "2" || lowerName == "heading 2" || lowerName.startsWith("tiêu đề 2") -> return 2
          lowerId == "heading3" || lowerId == "3" || lowerName == "heading 3" || lowerName.startsWith("tiêu đề 3") -> return 3
          lowerId == "title" || lowerName == "title" -> return 1
        }
      }
      return 0
    }

    private fun buildChain(styleId: String): List<StyleDefinition> {
      val result = mutableListOf<StyleDefinition>()
      val visited = HashSet<String>()
      var current: String? = styleId
      while (!current.isNullOrBlank() && visited.add(current)) {
        val def = stylesById[current] ?: break
        result.add(def)
        current = def.basedOn
      }
      return result.asReversed()
    }
  }

  private data class NumberingLevel(
    val ilvl: Int,
    val start: Int = 1,
    val numFmt: String = "decimal",
    val lvlText: String = "%1.",
    val indentLeftPx: Int? = null,
    val hangingPx: Int? = null,
  )

  private data class NumberingCatalog(
    val abstractLevels: Map<Int, Map<Int, NumberingLevel>> = emptyMap(),
    val numToAbstract: Map<Int, Int> = emptyMap(),
    val startOverrides: Map<Pair<Int, Int>, Int> = emptyMap(),
  ) {
    private val counters = HashMap<Pair<Int, Int>, Int>()

    fun nextMarker(numId: Int, ilvl: Int): Pair<String, NumberingLevel?> {
      val abstractId = numToAbstract[numId] ?: return ("•" to null)
      val levelsMap = abstractLevels[abstractId] ?: return ("•" to null)
      val level = levelsMap[ilvl] ?: levelsMap[0] ?: return ("•" to null)

      if (level.numFmt.equals("bullet", ignoreCase = true)) {
        val bullet = when (ilvl % 3) {
          0 -> "•"
          1 -> "◦"
          else -> "▪"
        }
        return bullet to level
      }
      if (level.numFmt.equals("none", ignoreCase = true)) {
        return "" to level
      }

      // Reset deeper sub-level counters when parent level increments
      for (sub in (ilvl + 1)..8) {
        counters.remove(numId to sub)
      }
      val key = numId to ilvl
      val startVal = startOverrides[key] ?: level.start
      val nextVal = (counters[key]?.plus(1)) ?: startVal
      counters[key] = nextVal

      var formatted = level.lvlText.ifBlank { "%${ilvl + 1}." }
      for (lv in 0..ilvl) {
        val lvDef = levelsMap[lv] ?: level
        val lvCount = counters[numId to lv] ?: (startOverrides[numId to lv] ?: lvDef.start)
        val token = formatCounter(lvCount, lvDef.numFmt)
        formatted = formatted.replace("%${lv + 1}", token)
      }
      return formatted to level
    }

    private fun formatCounter(value: Int, fmt: String): String = when (fmt.lowercase(Locale.US)) {
      "lowerletter" -> toAlpha(value, uppercase = false)
      "upperletter" -> toAlpha(value, uppercase = true)
      "lowerroman" -> toRoman(value).lowercase(Locale.US)
      "upperroman" -> toRoman(value)
      else -> value.toString()
    }

    private fun toAlpha(n: Int, uppercase: Boolean): String {
      var v = n.coerceAtLeast(1)
      val sb = StringBuilder()
      val base = if (uppercase) 'A'.code else 'a'.code
      while (v > 0) {
        v--
        sb.append((base + (v % 26)).toChar())
        v /= 26
      }
      return sb.reverse().toString()
    }

    private fun toRoman(n: Int): String {
      var v = n.coerceIn(1, 3999)
      val pairs = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
        100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
      )
      val sb = StringBuilder()
      for ((num, sym) in pairs) {
        while (v >= num) {
          sb.append(sym)
          v -= num
        }
      }
      return sb.toString()
    }
  }

  fun cleanupMediaCacheDir(cacheDirPath: String?, appCacheDir: File) {
    if (cacheDirPath.isNullOrBlank()) return
    runCatching {
      val target = File(cacheDirPath).canonicalFile
      val root = appCacheDir.canonicalFile
      if (target.exists() && target.isDirectory &&
        target.name.startsWith(MEDIA_DIR_PREFIX) &&
        target.path.startsWith(root.path)
      ) {
        target.deleteRecursively()
      }
    }
  }

  fun cleanupStaleMediaCaches(appCacheDir: File, maxAgeMillis: Long = 24L * 60L * 60L * 1000L) {
    runCatching {
      val cutoff = System.currentTimeMillis() - maxAgeMillis
      appCacheDir.listFiles()?.forEach { dir ->
        if (dir.isDirectory && dir.name.startsWith(MEDIA_DIR_PREFIX) &&
          (maxAgeMillis == 0L || dir.lastModified() < cutoff)
        ) {
          dir.deleteRecursively()
        }
      }
    }
  }

  fun parseDocxFile(
    file: File,
    appCacheDir: File,
    titleHint: String? = null,
  ): DocxParseResult {
    if (!file.exists() || file.length() == 0L) {
      return DocxParseResult.Error("Tệp văn bản trống hoặc không tồn tại trên thiết bị.")
    }

    val headerBytes = runCatching {
      FileInputStream(file).use { fis ->
        val buf = ByteArray(512)
        val read = fis.read(buf)
        if (read <= 0) ByteArray(0) else buf.copyOf(read)
      }
    }.getOrElse {
      return DocxParseResult.Error("Không thể đọc tệp Word: ${it.localizedMessage ?: "Lỗi I/O"}")
    }

    // 1. Detect legacy Word 97–2003 (.doc OLE2 binary header 0xD0, 0xCF, 0x11, 0xE0)
    val lowerName = (titleHint.orEmpty() + " " + file.name).lowercase(Locale.US)
    if (DriveWordDownloader.isOle2Magic(headerBytes) ||
      (lowerName.endsWith(".doc") && !DriveWordDownloader.isZipMagic(headerBytes))
    ) {
      return DocxParseResult.LegacyDoc(
        "Tệp này thuộc định dạng Word cũ (.doc 97–2003). Vui lòng mở tệp trên máy tính hoặc Google Docs rồi lưu lại thành định dạng .docx để hiển thị trọn vẹn bố cục, bảng biểu, hình ảnh và lề trang chuẩn PC."
      )
    }

    // 2. Verify ZIP magic signature (0x50, 0x4B = "PK") before unzipping
    if (!DriveWordDownloader.isZipMagic(headerBytes)) {
      val isHtml = DriveWordDownloader.looksLikeHtml(headerBytes)
      val msg = if (isHtml) {
        "Tệp tải từ Google Drive trả về trang HTML thay vì tài liệu Word (.docx). Có thể tệp đang đặt ở chế độ riêng tư, phiên đăng nhập Google đã hết hạn, hoặc cần xác nhận quyền truy cập. Vui lòng đăng nhập Google hoặc bật chia sẻ công khai liên kết."
      } else {
        "Định dạng tệp không phải tài liệu Word .docx hợp lệ (thiếu chữ ký nén ZIP chuẩn)."
      }
      return DocxParseResult.InvalidOrHtml(message = msg, looksLikeHtml = isHtml)
    }

    val sessionMediaDir = File(appCacheDir, "${MEDIA_DIR_PREFIX}${UUID.randomUUID().toString().take(12)}").apply {
      mkdirs()
    }
    var extractedAnyMedia = false

    return try {
      val xmlEntries = HashMap<String, ByteArray>()
      val extractedMediaMap = HashMap<String, String>() // normalized zip path -> safe fileName in sessionMediaDir

      FileInputStream(file).use { fis ->
        ZipInputStream(fis.buffered()).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            if (!entry.isDirectory) {
              val normPath = entry.name.replace('\\', '/').trimStart('/')
              when {
                isRelevantXmlEntry(normPath) -> {
                  readBoundedBytes(zis, MAX_XML_ENTRY_BYTES)?.let { bytes ->
                    xmlEntries[normPath] = bytes
                  }
                }
                normPath.startsWith("word/media/") -> {
                  val rawFileName = normPath.substringAfterLast('/')
                  val safeFileName = rawFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                  if (safeFileName.isNotBlank()) {
                    val outFile = File(sessionMediaDir, safeFileName)
                    val written = copyBoundedToFile(zis, outFile, MAX_MEDIA_FILE_BYTES)
                    if (written > 0L) {
                      extractedMediaMap[normPath] = safeFileName
                      extractedAnyMedia = true
                    } else {
                      outFile.delete()
                    }
                  }
                }
              }
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
      }

      if (!extractedAnyMedia) {
        sessionMediaDir.deleteRecursively()
      }

      val documentXml = xmlEntries["word/document.xml"]
        ?: return DocxParseResult.Error("Tệp .docx không chứa nội dung chính (word/document.xml).")

      val stylesCatalog = xmlEntries["word/styles.xml"]
        ?.let { runCatching { parseStylesXml(it) }.getOrNull() }
        ?: StylesCatalog()

      val numberingCatalog = xmlEntries["word/numbering.xml"]
        ?.let { runCatching { parseNumberingXml(it) }.getOrNull() }
        ?: NumberingCatalog()

      val mainRels = xmlEntries["word/_rels/document.xml.rels"]
        ?.let { runCatching { parseRelationships(it) }.getOrNull() }
        ?: emptyMap()

      // First pass: extract sectPr page setup & header/footer rIds from document.xml
      val (pageSetup, headerRelIds, footerRelIds) = runCatching {
        parseSectionMetadata(documentXml)
      }.getOrElse { Triple(DocxPageSetup(), emptyList(), emptyList()) }

      val headings = mutableListOf<DocxHeadingTocItem>()
      val bodyBlocks = parseStoryBlocks(
        xmlBytes = documentXml,
        styles = stylesCatalog,
        numbering = numberingCatalog,
        rels = mainRels,
        mediaMap = extractedMediaMap,
        maxContentWidthPx = pageSetup.contentWidthPx,
        idPrefix = "b",
        collectHeadings = headings,
      )

      // Parse headers (referenced by sectPr or fallback word/header1.xml)
      val headerBlocks = parseHeaderFooterParts(
        relIds = headerRelIds,
        fallbackPath = "word/header1.xml",
        mainRels = mainRels,
        xmlEntries = xmlEntries,
        styles = stylesCatalog,
        numbering = numberingCatalog,
        mediaMap = extractedMediaMap,
        maxContentWidthPx = pageSetup.contentWidthPx,
        idPrefix = "hdr",
      )

      // Parse footers (referenced by sectPr or fallback word/footer1.xml)
      val footerBlocks = parseHeaderFooterParts(
        relIds = footerRelIds,
        fallbackPath = "word/footer1.xml",
        mainRels = mainRels,
        xmlEntries = xmlEntries,
        styles = stylesCatalog,
        numbering = numberingCatalog,
        mediaMap = extractedMediaMap,
        maxContentWidthPx = pageSetup.contentWidthPx,
        idPrefix = "ftr",
      )

      DocxParseResult.Success(
        DocxPcDocument(
          title = titleHint?.takeIf { it.isNotBlank() } ?: file.name,
          pageSetup = pageSetup,
          headers = headerBlocks,
          footers = footerBlocks,
          blocks = bodyBlocks,
          headings = headings,
          mediaCacheDirPath = if (extractedAnyMedia) sessionMediaDir.absolutePath else null,
        )
      )
    } catch (e: Exception) {
      sessionMediaDir.deleteRecursively()
      DocxParseResult.Error("Không thể giải mã tệp Word: ${e.localizedMessage ?: "Tệp bị lỗi cấu trúc"}")
    }
  }

  private fun parseHeaderFooterParts(
    relIds: List<String>,
    fallbackPath: String,
    mainRels: Map<String, String>,
    xmlEntries: Map<String, ByteArray>,
    styles: StylesCatalog,
    numbering: NumberingCatalog,
    mediaMap: Map<String, String>,
    maxContentWidthPx: Int,
    idPrefix: String,
  ): List<DocxBlock> {
    val paths = relIds.mapNotNull { rId ->
      mainRels[rId]?.let { resolveWordTargetPath(it) }
    }.ifEmpty {
      if (xmlEntries.containsKey(fallbackPath)) listOf(fallbackPath) else emptyList()
    }
    val blocks = mutableListOf<DocxBlock>()
    for (partPath in paths.distinct().take(2)) {
      val bytes = xmlEntries[partPath] ?: continue
      val relsPath = partPath.substringBeforeLast('/') + "/_rels/" + partPath.substringAfterLast('/') + ".rels"
      val partRels = xmlEntries[relsPath]?.let { runCatching { parseRelationships(it) }.getOrNull() } ?: emptyMap()
      val parsed = runCatching {
        parseStoryBlocks(
          xmlBytes = bytes,
          styles = styles,
          numbering = numbering,
          rels = partRels,
          mediaMap = mediaMap,
          maxContentWidthPx = maxContentWidthPx,
          idPrefix = idPrefix,
          collectHeadings = null,
        )
      }.getOrDefault(emptyList())
      blocks.addAll(parsed)
    }
    return blocks
  }

  private fun isRelevantXmlEntry(path: String): Boolean {
    return path == "word/document.xml" ||
      path == "word/styles.xml" ||
      path == "word/numbering.xml" ||
      path == "word/_rels/document.xml.rels" ||
      (path.startsWith("word/header") && path.endsWith(".xml")) ||
      (path.startsWith("word/footer") && path.endsWith(".xml")) ||
      (path.startsWith("word/_rels/header") && path.endsWith(".rels")) ||
      (path.startsWith("word/_rels/footer") && path.endsWith(".rels"))
  }

  private fun resolveWordTargetPath(target: String): String {
    val clean = target.replace('\\', '/').trim()
    return when {
      clean.startsWith("/word/") -> clean.removePrefix("/")
      clean.startsWith("word/") -> clean
      clean.startsWith("/") -> clean.removePrefix("/")
      clean.startsWith("../") -> clean.removePrefix("../")
      else -> "word/$clean"
    }
  }

  private fun createParser(bytes: ByteArray): XmlPullParser {
    val parser = pullParserProvider()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
    return parser
  }

  private fun localTag(rawName: String?): String = rawName?.substringAfter(':').orEmpty()

  private fun attr(parser: XmlPullParser, name: String): String? {
    val direct = parser.getAttributeValue(null, name)
    if (direct != null) return direct
    for (i in 0 until parser.attributeCount) {
      val aName = parser.getAttributeName(i)
      if (aName == name || aName.substringAfter(':') == name) {
        return parser.getAttributeValue(i)
      }
    }
    return null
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

  private fun parseSectionMetadata(xmlBytes: ByteArray): Triple<DocxPageSetup, List<String>, List<String>> {
    val parser = createParser(xmlBytes)
    var setup = DocxPageSetup()
    val headerIds = mutableListOf<String>()
    val footerIds = mutableListOf<String>()
    var inSectPr = false

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "sectPr" -> inSectPr = true
            "pgSz" -> if (inSectPr) {
              val wTwips = attr(parser, "w")?.toIntOrNull()
              val hTwips = attr(parser, "h")?.toIntOrNull()
              val orient = attr(parser, "orient")
              var wPx = wTwips?.let { DocxPageSetup.twipsToPx(it) } ?: DocxPageSetup.DEFAULT_A4_WIDTH_PX
              var hPx = hTwips?.let { DocxPageSetup.twipsToPx(it) } ?: DocxPageSetup.DEFAULT_A4_HEIGHT_PX
              val isLand = orient.equals("landscape", ignoreCase = true) || wPx > hPx
              if (orient.equals("landscape", ignoreCase = true) && wPx < hPx) {
                val tmp = wPx
                wPx = hPx
                hPx = tmp
              }
              setup = setup.copy(
                pageWidthPx = wPx.coerceIn(360, 2000),
                pageHeightPx = hPx.coerceIn(480, 2600),
                isLandscape = isLand,
              )
            }
            "pgMar" -> if (inSectPr) {
              val top = attr(parser, "top")?.toIntOrNull()?.let { DocxPageSetup.twipsToPx(it).coerceIn(16, 280) }
              val right = attr(parser, "right")?.toIntOrNull()?.let { DocxPageSetup.twipsToPx(it).coerceIn(16, 280) }
              val bottom = attr(parser, "bottom")?.toIntOrNull()?.let { DocxPageSetup.twipsToPx(it).coerceIn(16, 280) }
              val left = attr(parser, "left")?.toIntOrNull()?.let { DocxPageSetup.twipsToPx(it).coerceIn(16, 280) }
              val hdr = attr(parser, "header")?.toIntOrNull()?.let { DocxPageSetup.twipsToPx(it).coerceIn(12, 160) }
              val ftr = attr(parser, "footer")?.toIntOrNull()?.let { DocxPageSetup.twipsToPx(it).coerceIn(12, 160) }
              setup = setup.copy(
                marginTopPx = top ?: setup.marginTopPx,
                marginRightPx = right ?: setup.marginRightPx,
                marginBottomPx = bottom ?: setup.marginBottomPx,
                marginLeftPx = left ?: setup.marginLeftPx,
                headerDistancePx = hdr ?: setup.headerDistancePx,
                footerDistancePx = ftr ?: setup.footerDistancePx,
              )
            }
            "headerReference" -> if (inSectPr) {
              val type = attr(parser, "type") ?: "default"
              val id = attr(parser, "id")
              if (!id.isNullOrBlank() && (type == "default" || headerIds.isEmpty())) {
                headerIds.add(id)
              }
            }
            "footerReference" -> if (inSectPr) {
              val type = attr(parser, "type") ?: "default"
              val id = attr(parser, "id")
              if (!id.isNullOrBlank() && (type == "default" || footerIds.isEmpty())) {
                footerIds.add(id)
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          if (localTag(parser.name) == "sectPr") inSectPr = false
        }
      }
      event = parser.next()
    }
    return Triple(setup, headerIds, footerIds)
  }

  private fun parseStylesXml(xmlBytes: ByteArray): StylesCatalog {
    val parser = createParser(xmlBytes)
    var defaultPara = ParaStyle()
    var defaultRun = RunStyle(fontFamily = "Times New Roman", fontSizePt = 12f)
    val stylesById = LinkedHashMap<String, StyleDefinition>()

    var inDocDefaults = false
    var inStyle = false
    var curStyleId = ""
    var curStyleType = "paragraph"
    var curStyleName = ""
    var curBasedOn: String? = null
    var curPara = ParaStyle()
    var curRun = RunStyle()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "docDefaults" -> inDocDefaults = true
            "style" -> {
              inStyle = true
              curStyleId = attr(parser, "styleId").orEmpty()
              curStyleType = attr(parser, "type") ?: "paragraph"
              curStyleName = ""
              curBasedOn = null
              curPara = ParaStyle()
              curRun = RunStyle()
            }
            "name" -> if (inStyle) {
              curStyleName = attr(parser, "val").orEmpty()
            }
            "basedOn" -> if (inStyle) {
              curBasedOn = attr(parser, "val")
            }
            "pPr" -> {
              val parsedP = readParagraphProperties(parser).first
              if (inDocDefaults) defaultPara = defaultPara.mergeWith(parsedP)
              else if (inStyle) curPara = curPara.mergeWith(parsedP)
            }
            "rPr" -> {
              val parsedR = readRunProperties(parser).first
              if (inDocDefaults) defaultRun = defaultRun.mergeWith(parsedR)
              else if (inStyle) curRun = curRun.mergeWith(parsedR)
            }
          }
        }
        XmlPullParser.END_TAG -> {
          when (localTag(parser.name)) {
            "docDefaults" -> inDocDefaults = false
            "style" -> {
              if (inStyle && curStyleId.isNotBlank()) {
                stylesById[curStyleId] = StyleDefinition(
                  styleId = curStyleId,
                  name = curStyleName,
                  type = curStyleType,
                  basedOn = curBasedOn,
                  para = curPara,
                  run = curRun,
                )
              }
              inStyle = false
            }
          }
        }
      }
      event = parser.next()
    }
    return StylesCatalog(defaultPara, defaultRun, stylesById)
  }

  private fun parseNumberingXml(xmlBytes: ByteArray): NumberingCatalog {
    val parser = createParser(xmlBytes)
    val abstractLevels = HashMap<Int, MutableMap<Int, NumberingLevel>>()
    val numToAbstract = HashMap<Int, Int>()
    val startOverrides = HashMap<Pair<Int, Int>, Int>()

    var curAbstractId: Int? = null
    var curIlvl: Int? = null
    var curStart = 1
    var curFmt = "decimal"
    var curLvlText = "%1."
    var curIndLeftPx: Int? = null
    var curHangingPx: Int? = null

    var curNumId: Int? = null
    var curOverrideIlvl: Int? = null

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "abstractNum" -> curAbstractId = attr(parser, "abstractNumId")?.toIntOrNull()
            "lvl" -> if (curAbstractId != null) {
              curIlvl = attr(parser, "ilvl")?.toIntOrNull() ?: 0
              curStart = 1
              curFmt = "decimal"
              curLvlText = "%${(curIlvl ?: 0) + 1}."
              curIndLeftPx = null
              curHangingPx = null
            }
            "start" -> if (curIlvl != null) {
              curStart = attr(parser, "val")?.toIntOrNull() ?: 1
            }
            "numFmt" -> if (curIlvl != null) {
              curFmt = attr(parser, "val") ?: "decimal"
            }
            "lvlText" -> if (curIlvl != null) {
              curLvlText = attr(parser, "val") ?: curLvlText
            }
            "ind" -> if (curIlvl != null) {
              attr(parser, "left")?.toIntOrNull()?.let { curIndLeftPx = DocxPageSetup.twipsToPx(it).coerceIn(0, 360) }
              attr(parser, "hanging")?.toIntOrNull()?.let { curHangingPx = DocxPageSetup.twipsToPx(it).coerceIn(0, 160) }
            }
            "num" -> curNumId = attr(parser, "numId")?.toIntOrNull()
            "abstractNumId" -> if (curNumId != null) {
              attr(parser, "val")?.toIntOrNull()?.let { numToAbstract[curNumId!!] = it }
            }
            "lvlOverride" -> if (curNumId != null) {
              curOverrideIlvl = attr(parser, "ilvl")?.toIntOrNull()
            }
            "startOverride" -> if (curNumId != null && curOverrideIlvl != null) {
              attr(parser, "val")?.toIntOrNull()?.let { startOverrides[curNumId!! to curOverrideIlvl!!] = it }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          when (localTag(parser.name)) {
            "lvl" -> {
              val absId = curAbstractId
              val lv = curIlvl
              if (absId != null && lv != null) {
                val map = abstractLevels.getOrPut(absId) { HashMap() }
                map[lv] = NumberingLevel(
                  ilvl = lv,
                  start = curStart,
                  numFmt = curFmt,
                  lvlText = curLvlText,
                  indentLeftPx = curIndLeftPx,
                  hangingPx = curHangingPx,
                )
              }
              curIlvl = null
            }
            "abstractNum" -> curAbstractId = null
            "lvlOverride" -> curOverrideIlvl = null
            "num" -> curNumId = null
          }
        }
      }
      event = parser.next()
    }
    return NumberingCatalog(abstractLevels, numToAbstract, startOverrides)
  }

  private fun parseStoryBlocks(
    xmlBytes: ByteArray,
    styles: StylesCatalog,
    numbering: NumberingCatalog,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    maxContentWidthPx: Int,
    idPrefix: String,
    collectHeadings: MutableList<DocxHeadingTocItem>?,
  ): List<DocxBlock> {
    val blocks = mutableListOf<DocxBlock>()
    val parser = createParser(xmlBytes)
    var blockCounter = 0

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localTag(parser.name)) {
          "p" -> {
            val id = "${idPrefix}_p_${blockCounter++}"
            val para = runCatching {
              parseParagraph(
                parser = parser,
                blockId = id,
                styles = styles,
                numbering = numbering,
                rels = rels,
                mediaMap = mediaMap,
                maxContentWidthPx = maxContentWidthPx,
              )
            }.getOrNull()
            if (para != null) {
              blocks.add(para)
              if (collectHeadings != null && para.headingLevel in 1..3) {
                val title = para.plainText()
                if (title.isNotBlank()) {
                  collectHeadings.add(
                    DocxHeadingTocItem(
                      anchorId = para.id,
                      level = para.headingLevel,
                      title = title.take(120),
                    )
                  )
                }
              }
            }
          }
          "tbl" -> {
            val id = "${idPrefix}_tbl_${blockCounter++}"
            val table = runCatching {
              parseTable(
                parser = parser,
                blockId = id,
                styles = styles,
                numbering = numbering,
                rels = rels,
                mediaMap = mediaMap,
                maxContentWidthPx = maxContentWidthPx,
              )
            }.getOrNull()
            if (table != null && table.rows.isNotEmpty()) {
              blocks.add(table)
            }
          }
        }
      }
      event = parser.next()
    }
    return blocks
  }

  private fun parseParagraph(
    parser: XmlPullParser,
    blockId: String,
    styles: StylesCatalog,
    numbering: NumberingCatalog,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    maxContentWidthPx: Int,
  ): DocxParagraphBlock {
    val startDepth = parser.depth
    var directPara = ParaStyle()
    var styleId: String? = null
    val runs = mutableListOf<DocxTextRun>()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "pPr" -> {
              val (pStyle, pStyleId) = readParagraphProperties(parser)
              directPara = directPara.mergeWith(pStyle)
              if (!pStyleId.isNullOrBlank()) styleId = pStyleId
            }
            "r" -> {
              val runList = runCatching {
                parseRun(parser, styles, styleId, rels, mediaMap, maxContentWidthPx)
              }.getOrDefault(emptyList())
              runs.addAll(runList)
            }
            "hyperlink" -> {
              // Descend naturally to capture inner <w:r> elements
            }
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.depth == startDepth && localTag(parser.name) == "p") {
            break
          }
        }
      }
      event = parser.next()
    }

    val inheritedPara = styles.resolveParaStyle(styleId).mergeWith(directPara)
    val headingLevel = styles.headingLevelFor(styleId, directPara.outlineLvl)

    var listMarker: String? = null
    var listLevel = 0
    var finalIndentLeft = inheritedPara.indentLeftPx ?: 0
    var finalFirstLine = inheritedPara.firstLineIndentPx ?: 0

    val numId = inheritedPara.numId
    if (numId != null && numId > 0) {
      listLevel = (inheritedPara.ilvl ?: 0).coerceIn(0, 8)
      val (marker, lvlDef) = numbering.nextMarker(numId, listLevel)
      if (marker.isNotEmpty()) {
        listMarker = marker
      }
      if (inheritedPara.indentLeftPx == null) {
        finalIndentLeft = lvlDef?.indentLeftPx ?: ((listLevel + 1) * 28)
      }
      if (inheritedPara.firstLineIndentPx == null && lvlDef?.hangingPx != null) {
        finalFirstLine = -lvlDef.hangingPx
      }
    }

    return DocxParagraphBlock(
      id = blockId,
      styleId = styleId,
      headingLevel = headingLevel,
      alignment = inheritedPara.alignment ?: "left",
      spaceBeforePx = (inheritedPara.spaceBeforePx ?: if (headingLevel > 0) 14 else 0).coerceIn(0, 120),
      spaceAfterPx = (inheritedPara.spaceAfterPx ?: if (headingLevel > 0) 6 else 8).coerceIn(0, 120),
      lineHeightMultiple = (inheritedPara.lineHeightMultiple ?: 1.25f).coerceIn(1.0f, 3.0f),
      indentLeftPx = finalIndentLeft.coerceIn(0, 380),
      indentRightPx = (inheritedPara.indentRightPx ?: 0).coerceIn(0, 320),
      firstLineIndentPx = finalFirstLine.coerceIn(-160, 240),
      shadingHex = inheritedPara.shadingHex,
      borderBottom = inheritedPara.borderBottom,
      listMarker = listMarker,
      listLevel = listLevel,
      runs = runs,
    )
  }

  private fun parseRun(
    parser: XmlPullParser,
    styles: StylesCatalog,
    paraStyleId: String?,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    maxContentWidthPx: Int,
  ): List<DocxTextRun> {
    val startDepth = parser.depth
    var directRun = RunStyle()
    var runStyleId: String? = null
    val results = mutableListOf<DocxTextRun>()
    val textBuf = StringBuilder()

    fun currentEffectiveRun(): RunStyle = styles.resolveRunStyle(paraStyleId, runStyleId).mergeWith(directRun)

    fun flushText() {
      if (textBuf.isNotEmpty()) {
        val eff = currentEffectiveRun()
        results.add(
          DocxTextRun(
            text = textBuf.toString(),
            fontFamily = eff.fontFamily,
            fontSizePt = (eff.fontSizePt ?: 12f).coerceIn(7f, 64f),
            isBold = eff.isBold == true,
            isItalic = eff.isItalic == true,
            isUnderline = eff.isUnderline == true,
            isStrike = eff.isStrike == true,
            isSuperscript = eff.isSuperscript == true,
            isSubscript = eff.isSubscript == true,
            colorHex = eff.colorHex,
            highlightHex = eff.highlightHex,
            shadingHex = eff.shadingHex,
          )
        )
        textBuf.setLength(0)
      }
    }

    var inTextTag = false
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "rPr" -> {
              val (rStyle, rId) = readRunProperties(parser)
              directRun = directRun.mergeWith(rStyle)
              if (!rId.isNullOrBlank()) runStyleId = rId
            }
            "t" -> inTextTag = true
            "tab" -> {
              flushText()
              results.add(DocxTextRun(isTab = true))
            }
            "br" -> {
              flushText()
              val brType = attr(parser, "type")
              if (brType.equals("page", ignoreCase = true)) {
                results.add(DocxTextRun(isPageBreak = true))
              } else {
                results.add(DocxTextRun(isLineBreak = true))
              }
            }
            "cr" -> {
              flushText()
              results.add(DocxTextRun(isLineBreak = true))
            }
            "drawing", "pict" -> {
              flushText()
              val img = runCatching {
                parseEmbeddedImage(parser, rels, mediaMap, maxContentWidthPx)
              }.getOrNull()
              if (img != null) {
                results.add(DocxTextRun(image = img))
              }
            }
          }
        }
        XmlPullParser.TEXT -> {
          if (inTextTag) {
            textBuf.append(parser.text.orEmpty())
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localTag(parser.name)
          if (tag == "t") inTextTag = false
          if (parser.depth == startDepth && tag == "r") {
            flushText()
            break
          }
        }
      }
      event = parser.next()
    }
    return results
  }

  private fun parseEmbeddedImage(
    parser: XmlPullParser,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    maxContentWidthPx: Int,
  ): DocxEmbeddedImage? {
    val startDepth = parser.depth
    val endTag = localTag(parser.name)
    var cxEmu = 0L
    var cyEmu = 0L
    var relId: String? = null
    var altText = ""

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "extent" -> {
              val cx = attr(parser, "cx")?.toLongOrNull() ?: 0L
              val cy = attr(parser, "cy")?.toLongOrNull() ?: 0L
              if (cx > 0L && cy > 0L) {
                cxEmu = cx
                cyEmu = cy
              }
            }
            "ext" -> if (cxEmu <= 0L) {
              val cx = attr(parser, "cx")?.toLongOrNull() ?: 0L
              val cy = attr(parser, "cy")?.toLongOrNull() ?: 0L
              if (cx > 0L && cy > 0L) {
                cxEmu = cx
                cyEmu = cy
              }
            }
            "docPr" -> {
              altText = attr(parser, "descr")?.takeIf { it.isNotBlank() }
                ?: attr(parser, "name").orEmpty()
            }
            "blip" -> {
              relId = attr(parser, "embed") ?: attr(parser, "link") ?: relId
            }
            "imagedata" -> {
              relId = attr(parser, "id") ?: attr(parser, "relid") ?: relId
            }
            "shape" -> if (cxEmu <= 0L) {
              // Parse VML style="width:240pt;height:160pt"
              val styleAttr = attr(parser, "style").orEmpty()
              val wPt = Regex("""width\s*:\s*([0-9.]+)\s*pt""", RegexOption.IGNORE_CASE)
                .find(styleAttr)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
              val hPt = Regex("""height\s*:\s*([0-9.]+)\s*pt""", RegexOption.IGNORE_CASE)
                .find(styleAttr)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
              if (wPt != null && hPt != null) {
                cxEmu = (wPt * 12700.0).toLong()
                cyEmu = (hPt * 12700.0).toLong()
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.depth == startDepth && localTag(parser.name) == endTag) {
            break
          }
        }
      }
      event = parser.next()
    }

    val target = relId?.let { rels[it] } ?: return null
    val normalizedTarget = resolveWordTargetPath(target)
    val mediaFileName = mediaMap[normalizedTarget]
      ?: mediaMap.entries.firstOrNull { it.key.endsWith("/" + target.substringAfterLast('/')) }?.value
      ?: return null

    var widthPx = if (cxEmu > 0L) DocxPageSetup.emuToPx(cxEmu) else 360
    var heightPx = if (cyEmu > 0L) DocxPageSetup.emuToPx(cyEmu) else 240
    if (widthPx > maxContentWidthPx && widthPx > 0) {
      val ratio = maxContentWidthPx.toFloat() / widthPx.toFloat()
      widthPx = maxContentWidthPx
      heightPx = (heightPx * ratio).roundToInt().coerceAtLeast(20)
    }

    return DocxEmbeddedImage(
      mediaFileName = mediaFileName,
      widthPx = widthPx.coerceIn(16, maxContentWidthPx),
      heightPx = heightPx.coerceIn(16, 1800),
      altText = altText,
    )
  }

  private fun parseTable(
    parser: XmlPullParser,
    blockId: String,
    styles: StylesCatalog,
    numbering: NumberingCatalog,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    maxContentWidthPx: Int,
  ): DocxTableBlock {
    val startDepth = parser.depth
    var tableAlign = "left"
    var tableWidthPct = 100f
    var tableBorders = DocxBorders()
    var padTop = 4
    var padRight = 6
    var padBottom = 4
    var padLeft = 6
    val gridColsTwips = mutableListOf<Int>()
    val rawRows = mutableListOf<DocxTableRow>()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "tblPr" -> {
              val tblPr = readTableProperties(parser, maxContentWidthPx)
              tableAlign = tblPr.alignment
              tableWidthPct = tblPr.widthPercent
              tableBorders = tblPr.borders
              padTop = tblPr.padTop
              padRight = tblPr.padRight
              padBottom = tblPr.padBottom
              padLeft = tblPr.padLeft
            }
            "gridCol" -> {
              attr(parser, "w")?.toIntOrNull()?.takeIf { it > 0 }?.let { gridColsTwips.add(it) }
            }
            "tr" -> {
              val row = runCatching {
                parseTableRow(
                  parser = parser,
                  rowIdx = rawRows.size,
                  blockId = blockId,
                  styles = styles,
                  numbering = numbering,
                  rels = rels,
                  mediaMap = mediaMap,
                  maxContentWidthPx = maxContentWidthPx,
                  gridColsTwips = gridColsTwips,
                )
              }.getOrNull()
              if (row != null && row.cells.isNotEmpty()) {
                rawRows.add(row)
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.depth == startDepth && localTag(parser.name) == "tbl") {
            break
          }
        }
      }
      event = parser.next()
    }

    // Resolve vertical merges (vMerge restart + continue -> exact rowSpan!)
    val resolvedRows = resolveVerticalMerges(rawRows)

    // Convert tblGrid widths to normalized percentage list summing to 100%
    val totalGrid = gridColsTwips.sum().toFloat()
    val colWidthsPct = if (totalGrid > 0f) {
      gridColsTwips.map { (it / totalGrid * 100f).coerceIn(2f, 100f) }
    } else {
      emptyList()
    }

    return DocxTableBlock(
      id = blockId,
      alignment = tableAlign,
      widthPercent = tableWidthPct.coerceIn(20f, 100f),
      colWidthsPercent = colWidthsPct,
      tableBorders = tableBorders,
      cellPaddingTopPx = padTop,
      cellPaddingRightPx = padRight,
      cellPaddingBottomPx = padBottom,
      cellPaddingLeftPx = padLeft,
      rows = resolvedRows,
    )
  }

  private data class ParsedTableProps(
    val alignment: String = "left",
    val widthPercent: Float = 100f,
    val borders: DocxBorders = DocxBorders(),
    val padTop: Int = 4,
    val padRight: Int = 6,
    val padBottom: Int = 4,
    val padLeft: Int = 6,
  )

  private fun readTableProperties(parser: XmlPullParser, maxContentWidthPx: Int): ParsedTableProps {
    val startDepth = parser.depth
    var align = "left"
    var widthPct = 100f
    var borders = DocxBorders()
    var padTop = 4
    var padRight = 6
    var padBottom = 4
    var padLeft = 6
    var inCellMar = false

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "jc" -> align = mapAlignment(attr(parser, "val")) ?: align
            "tblW" -> {
              val w = attr(parser, "w")?.toFloatOrNull()
              val type = attr(parser, "type")
              if (w != null && w > 0f) {
                widthPct = when (type) {
                  "pct" -> (w / 50f).coerceIn(20f, 100f)
                  "dxa" -> ((DocxPageSetup.twipsToPx(w.toInt()).toFloat() / maxContentWidthPx.toFloat()) * 100f).coerceIn(20f, 100f)
                  else -> 100f
                }
              }
            }
            "tblBorders" -> borders = readBordersElement(parser, "tblBorders")
            "tblCellMar" -> inCellMar = true
            "top" -> if (inCellMar) attr(parser, "w")?.toIntOrNull()?.let { padTop = DocxPageSetup.twipsToPx(it).coerceIn(1, 20) }
            "right", "end" -> if (inCellMar) attr(parser, "w")?.toIntOrNull()?.let { padRight = DocxPageSetup.twipsToPx(it).coerceIn(2, 24) }
            "bottom" -> if (inCellMar) attr(parser, "w")?.toIntOrNull()?.let { padBottom = DocxPageSetup.twipsToPx(it).coerceIn(1, 20) }
            "left", "start" -> if (inCellMar) attr(parser, "w")?.toIntOrNull()?.let { padLeft = DocxPageSetup.twipsToPx(it).coerceIn(2, 24) }
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localTag(parser.name)
          if (tag == "tblCellMar") inCellMar = false
          if (parser.depth == startDepth && tag == "tblPr") break
        }
      }
      event = parser.next()
    }
    return ParsedTableProps(align, widthPct, borders, padTop, padRight, padBottom, padLeft)
  }

  private fun parseTableRow(
    parser: XmlPullParser,
    rowIdx: Int,
    blockId: String,
    styles: StylesCatalog,
    numbering: NumberingCatalog,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    maxContentWidthPx: Int,
    gridColsTwips: List<Int>,
  ): DocxTableRow {
    val startDepth = parser.depth
    var isHeader = false
    var minHeightPx: Int? = null
    val cells = mutableListOf<DocxTableCell>()
    val totalGridTwips = gridColsTwips.sum().toFloat()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "tblHeader" -> isHeader = true
            "trHeight" -> {
              attr(parser, "val")?.toIntOrNull()?.let { tw ->
                minHeightPx = DocxPageSetup.twipsToPx(tw).coerceIn(16, 400)
              }
            }
            "tc" -> {
              val cell = runCatching {
                parseTableCell(
                  parser = parser,
                  cellPrefix = "${blockId}_r${rowIdx}_c${cells.size}",
                  styles = styles,
                  numbering = numbering,
                  rels = rels,
                  mediaMap = mediaMap,
                  maxContentWidthPx = maxContentWidthPx,
                  totalGridTwips = totalGridTwips,
                )
              }.getOrNull()
              if (cell != null) cells.add(cell)
            }
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.depth == startDepth && localTag(parser.name) == "tr") break
        }
      }
      event = parser.next()
    }
    return DocxTableRow(cells = cells, isHeaderRow = isHeader, minHeightPx = minHeightPx)
  }

  private fun parseTableCell(
    parser: XmlPullParser,
    cellPrefix: String,
    styles: StylesCatalog,
    numbering: NumberingCatalog,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    maxContentWidthPx: Int,
    totalGridTwips: Float,
  ): DocxTableCell {
    val startDepth = parser.depth
    var colSpan = 1
    var widthPct: Float? = null
    var shadingHex: String? = null
    var vAlign = "top"
    var borders = DocxBorders()
    var isVMergeContinue = false
    val cellBlocks = mutableListOf<DocxBlock>()
    var pIdx = 0

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "tcPr" -> {
              val tcPrDepth = parser.depth
              var ev = parser.next()
              while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                  XmlPullParser.START_TAG -> {
                    when (localTag(parser.name)) {
                      "gridSpan" -> colSpan = (attr(parser, "val")?.toIntOrNull() ?: 1).coerceIn(1, 32)
                      "vMerge" -> {
                        val vVal = attr(parser, "val")
                        // In OOXML, <w:vMerge/> without val or val="continue" means merged into cell above
                        isVMergeContinue = vVal == null || vVal.equals("continue", ignoreCase = true)
                      }
                      "tcW" -> {
                        val w = attr(parser, "w")?.toFloatOrNull()
                        val type = attr(parser, "type")
                        if (w != null && w > 0f) {
                          widthPct = when (type) {
                            "pct" -> (w / 50f).coerceIn(2f, 100f)
                            "dxa" -> {
                              val denom = if (totalGridTwips > 0f) totalGridTwips else (maxContentWidthPx * 15f)
                              ((w / denom) * 100f).coerceIn(2f, 100f)
                            }
                            else -> null
                          }
                        }
                      }
                      "shd" -> {
                        shadingHex = parseHexColor(attr(parser, "fill")) ?: shadingHex
                      }
                      "vAlign" -> {
                        vAlign = when (attr(parser, "val")?.lowercase(Locale.US)) {
                          "center" -> "middle"
                          "bottom" -> "bottom"
                          else -> "top"
                        }
                      }
                      "tcBorders" -> borders = readBordersElement(parser, "tcBorders")
                    }
                  }
                  XmlPullParser.END_TAG -> {
                    if (parser.depth == tcPrDepth && localTag(parser.name) == "tcPr") break
                  }
                }
                ev = parser.next()
              }
            }
            "p" -> {
              val childWidth = ((widthPct ?: 50f) / 100f * maxContentWidthPx).roundToInt().coerceAtLeast(100)
              val p = runCatching {
                parseParagraph(
                  parser = parser,
                  blockId = "${cellPrefix}_p${pIdx++}",
                  styles = styles,
                  numbering = numbering,
                  rels = rels,
                  mediaMap = mediaMap,
                  maxContentWidthPx = childWidth,
                )
              }.getOrNull()
              if (p != null) cellBlocks.add(p)
            }
            "tbl" -> {
              val nested = runCatching {
                parseTable(
                  parser = parser,
                  blockId = "${cellPrefix}_t${pIdx++}",
                  styles = styles,
                  numbering = numbering,
                  rels = rels,
                  mediaMap = mediaMap,
                  maxContentWidthPx = (maxContentWidthPx * 0.85f).roundToInt().coerceAtLeast(160),
                )
              }.getOrNull()
              if (nested != null && nested.rows.isNotEmpty()) cellBlocks.add(nested)
            }
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.depth == startDepth && localTag(parser.name) == "tc") break
        }
      }
      event = parser.next()
    }

    return DocxTableCell(
      colSpan = colSpan,
      rowSpan = 1,
      widthPercent = widthPct,
      shadingHex = shadingHex,
      vAlign = vAlign,
      borders = borders,
      blocks = cellBlocks,
      isVerticalMergeContinue = isVMergeContinue,
    )
  }

  /**
   * Computes exact HTML rowspan values from OOXML <w:vMerge/> continuation cells by grid column index.
   */
  private fun resolveVerticalMerges(rows: List<DocxTableRow>): List<DocxTableRow> {
    if (rows.isEmpty()) return rows
    val mutableGrid = rows.map { it.cells.toMutableList() }
    // Track last non-continue master cell position (rowIndex, cellIndex) per logical grid column
    val activeMasterByGridCol = HashMap<Int, Pair<Int, Int>>()

    for (r in mutableGrid.indices) {
      var gridCol = 0
      val rowCells = mutableGrid[r]
      for (cIdx in rowCells.indices) {
        val cell = rowCells[cIdx]
        if (cell.isVerticalMergeContinue) {
          val masterPos = activeMasterByGridCol[gridCol]
          if (masterPos != null) {
            val (mr, mc) = masterPos
            val master = mutableGrid[mr][mc]
            mutableGrid[mr][mc] = master.copy(rowSpan = master.rowSpan + 1)
          }
        } else {
          for (spanOffset in 0 until cell.colSpan) {
            activeMasterByGridCol[gridCol + spanOffset] = r to cIdx
          }
        }
        gridCol += cell.colSpan
      }
    }

    return rows.mapIndexed { r, row ->
      row.copy(cells = mutableGrid[r].filterNot { it.isVerticalMergeContinue })
    }
  }

  private fun readParagraphProperties(parser: XmlPullParser): Pair<ParaStyle, String?> {
    val startDepth = parser.depth
    var styleId: String? = null
    var alignment: String? = null
    var spaceBefore: Int? = null
    var spaceAfter: Int? = null
    var lineMult: Float? = null
    var indentLeft: Int? = null
    var indentRight: Int? = null
    var firstLine: Int? = null
    var shading: String? = null
    var borderBottom: DocxBorderEdge? = null
    var numId: Int? = null
    var ilvl: Int? = null
    var outlineLvl: Int? = null
    var inNumPr = false
    var inPBdr = false

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "pStyle" -> styleId = attr(parser, "val")
            "jc" -> alignment = mapAlignment(attr(parser, "val")) ?: alignment
            "spacing" -> {
              attr(parser, "before")?.toIntOrNull()?.let { spaceBefore = DocxPageSetup.twipsToPx(it) }
              attr(parser, "after")?.toIntOrNull()?.let { spaceAfter = DocxPageSetup.twipsToPx(it) }
              val lineVal = attr(parser, "line")?.toFloatOrNull()
              val lineRule = attr(parser, "lineRule")
              if (lineVal != null && lineVal > 0f) {
                lineMult = when (lineRule) {
                  "exact", "atLeast" -> (lineVal / 240f).coerceIn(1.0f, 3.0f)
                  else -> (lineVal / 240f).coerceIn(1.0f, 3.0f)
                }
              }
            }
            "ind" -> {
              (attr(parser, "left") ?: attr(parser, "start"))?.toIntOrNull()?.let {
                indentLeft = DocxPageSetup.twipsToPx(it)
              }
              (attr(parser, "right") ?: attr(parser, "end"))?.toIntOrNull()?.let {
                indentRight = DocxPageSetup.twipsToPx(it)
              }
              attr(parser, "firstLine")?.toIntOrNull()?.let {
                firstLine = DocxPageSetup.twipsToPx(it)
              }
              attr(parser, "hanging")?.toIntOrNull()?.let {
                firstLine = -DocxPageSetup.twipsToPx(it)
              }
            }
            "shd" -> shading = parseHexColor(attr(parser, "fill")) ?: shading
            "numPr" -> inNumPr = true
            "ilvl" -> if (inNumPr) ilvl = attr(parser, "val")?.toIntOrNull()
            "numId" -> if (inNumPr) numId = attr(parser, "val")?.toIntOrNull()
            "outlineLvl" -> outlineLvl = attr(parser, "val")?.toIntOrNull()
            "pBdr" -> inPBdr = true
            "bottom" -> if (inPBdr) borderBottom = readBorderEdgeAttr(parser)
            "rPr" -> skipSubtree(parser) // Skip paragraph mark rPr inside pPr
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localTag(parser.name)
          if (tag == "numPr") inNumPr = false
          if (tag == "pBdr") inPBdr = false
          if (parser.depth == startDepth && tag == "pPr") break
        }
      }
      event = parser.next()
    }

    return ParaStyle(
      alignment = alignment,
      spaceBeforePx = spaceBefore,
      spaceAfterPx = spaceAfter,
      lineHeightMultiple = lineMult,
      indentLeftPx = indentLeft,
      indentRightPx = indentRight,
      firstLineIndentPx = firstLine,
      shadingHex = shading,
      borderBottom = borderBottom,
      numId = numId,
      ilvl = ilvl,
      outlineLvl = outlineLvl,
    ) to styleId
  }

  private fun readRunProperties(parser: XmlPullParser): Pair<RunStyle, String?> {
    val startDepth = parser.depth
    var runStyleId: String? = null
    var fontFamily: String? = null
    var fontSizePt: Float? = null
    var isBold: Boolean? = null
    var isItalic: Boolean? = null
    var isUnderline: Boolean? = null
    var isStrike: Boolean? = null
    var isSup: Boolean? = null
    var isSub: Boolean? = null
    var colorHex: String? = null
    var highlightHex: String? = null
    var shadingHex: String? = null

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "rStyle" -> runStyleId = attr(parser, "val")
            "rFonts" -> {
              fontFamily = attr(parser, "ascii")
                ?: attr(parser, "hAnsi")
                ?: attr(parser, "cs")
                ?: fontFamily
            }
            "sz" -> {
              // OOXML half-points: val="26" -> 13pt
              attr(parser, "val")?.toFloatOrNull()?.let { halfPts ->
                fontSizePt = (halfPts / 2f).coerceIn(7f, 64f)
              }
            }
            "b" -> isBold = parseToggleAttr(attr(parser, "val"))
            "i" -> isItalic = parseToggleAttr(attr(parser, "val"))
            "u" -> {
              val v = attr(parser, "val")
              isUnderline = v == null || !v.equals("none", ignoreCase = true)
            }
            "strike", "dstrike" -> isStrike = parseToggleAttr(attr(parser, "val"))
            "vertAlign" -> {
              when (attr(parser, "val")?.lowercase(Locale.US)) {
                "superscript" -> { isSup = true; isSub = false }
                "subscript" -> { isSub = true; isSup = false }
              }
            }
            "color" -> colorHex = parseHexColor(attr(parser, "val")) ?: colorHex
            "highlight" -> {
              val key = attr(parser, "val")?.lowercase(Locale.US)
              if (key != null && key != "none") {
                highlightHex = highlightColorMap[key] ?: parseHexColor(key)
              }
            }
            "shd" -> shadingHex = parseHexColor(attr(parser, "fill")) ?: shadingHex
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.depth == startDepth && localTag(parser.name) == "rPr") break
        }
      }
      event = parser.next()
    }

    return RunStyle(
      fontFamily = fontFamily,
      fontSizePt = fontSizePt,
      isBold = isBold,
      isItalic = isItalic,
      isUnderline = isUnderline,
      isStrike = isStrike,
      isSuperscript = isSup,
      isSubscript = isSub,
      colorHex = colorHex,
      highlightHex = highlightHex,
      shadingHex = shadingHex,
    ) to runStyleId
  }

  private fun readBordersElement(parser: XmlPullParser, containerTag: String): DocxBorders {
    val startDepth = parser.depth
    var top: DocxBorderEdge? = null
    var right: DocxBorderEdge? = null
    var bottom: DocxBorderEdge? = null
    var left: DocxBorderEdge? = null
    var insideH: DocxBorderEdge? = null
    var insideV: DocxBorderEdge? = null

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localTag(parser.name)) {
            "top" -> top = readBorderEdgeAttr(parser)
            "right", "end" -> right = readBorderEdgeAttr(parser)
            "bottom" -> bottom = readBorderEdgeAttr(parser)
            "left", "start" -> left = readBorderEdgeAttr(parser)
            "insideH" -> insideH = readBorderEdgeAttr(parser)
            "insideV" -> insideV = readBorderEdgeAttr(parser)
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.depth == startDepth && localTag(parser.name) == containerTag) break
        }
      }
      event = parser.next()
    }
    return DocxBorders(top = top, right = right, bottom = bottom, left = left, insideH = insideH, insideV = insideV)
  }

  private fun readBorderEdgeAttr(parser: XmlPullParser): DocxBorderEdge {
    val style = attr(parser, "val")?.lowercase(Locale.US) ?: "single"
    val szEighthPt = attr(parser, "sz")?.toFloatOrNull() ?: 4f
    val widthPx = (szEighthPt / 8f * 1.33f).coerceIn(0.75f, 4f)
    val colorHex = parseHexColor(attr(parser, "color")) ?: "#334155"
    return DocxBorderEdge(style = style, widthPx = widthPx, colorHex = colorHex)
  }

  private fun skipSubtree(parser: XmlPullParser) {
    val depth = parser.depth
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.END_TAG && parser.depth == depth) break
      event = parser.next()
    }
  }

  private fun mapAlignment(raw: String?): String? = when (raw?.lowercase(Locale.US)) {
    "center" -> "center"
    "right", "end" -> "right"
    "both", "distribute" -> "justify"
    "left", "start" -> "left"
    else -> null
  }

  private fun parseToggleAttr(raw: String?): Boolean =
    raw == null || (raw != "0" && !raw.equals("false", ignoreCase = true))

  private fun parseHexColor(raw: String?): String? {
    val clean = raw?.trim()?.removePrefix("#") ?: return null
    if (clean.equals("auto", ignoreCase = true) || clean.equals("none", ignoreCase = true)) return null
    if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
      return "#${clean.uppercase(Locale.US)}"
    }
    return null
  }

  private fun readBoundedBytes(zis: ZipInputStream, maxBytes: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (true) {
      val n = zis.read(buf)
      if (n <= 0) break
      total += n
      if (total > maxBytes) return null
      out.write(buf, 0, n)
    }
    return out.toByteArray()
  }

  private fun copyBoundedToFile(zis: ZipInputStream, dest: File, maxBytes: Int): Long {
    var total = 0L
    val buf = ByteArray(8192)
    FileOutputStream(dest).use { fos ->
      while (true) {
        val n = zis.read(buf)
        if (n <= 0) break
        total += n
        if (total > maxBytes) return -1L
        fos.write(buf, 0, n)
      }
    }
    return total
  }
}
