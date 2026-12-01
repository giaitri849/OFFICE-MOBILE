package com.example.data.util

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import kotlin.math.abs

object LegacyOfficeReader {
  private const val MAX_FILE_BYTES = 16 * 1024 * 1024
  private const val MAX_CELLS = 20_000
  private val OLE2_MAGIC = byteArrayOf(
    0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
    0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
  )
  private val WINDOWS_1258: Charset = runCatching { Charset.forName("windows-1258") }
    .getOrElse { Charsets.ISO_8859_1 }

  fun isZipBytes(bytes: ByteArray): Boolean =
    bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

  fun isOle2Bytes(bytes: ByteArray): Boolean =
    bytes.size >= 512 && OLE2_MAGIC.indices.all { bytes[it] == OLE2_MAGIC[it] }

  fun readBoundedFileBytes(file: File, maxBytes: Int = MAX_FILE_BYTES): ByteArray? {
    if (!file.exists() || !file.isFile) return null
    val len = file.length().coerceAtMost(maxBytes.toLong()).toInt()
    if (len <= 0) return ByteArray(0)
    return runCatching {
      file.inputStream().use { input ->
        val out = ByteArray(len)
        var readTotal = 0
        while (readTotal < len) {
          val n = input.read(out, readTotal, len - readTotal)
          if (n <= 0) break
          readTotal += n
        }
        if (readTotal == len) out else out.copyOf(readTotal)
      }
    }.getOrNull()
  }

  fun decodeTextWithBom(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    if (bytes.size >= 3 &&
      bytes[0] == 0xEF.toByte() &&
      bytes[1] == 0xBB.toByte() &&
      bytes[2] == 0xBF.toByte()
    ) {
      return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
      return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
      return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    }
    val strictUtf8 = runCatching {
      Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
    }.getOrNull()
    return strictUtf8 ?: String(bytes, WINDOWS_1258)
  }

  // ==================== WORD / TEXT (.doc, .rtf, .txt, .text, .log, .md) ====================

  fun readLegacyDocFile(file: File): List<WordParagraph> {
    val bytes = readBoundedFileBytes(file) ?: return OfficeXmlCodec.defaultWordParagraphs(file.nameWithoutExtension)
    if (bytes.isEmpty()) return listOf(WordParagraph(id = "p_0", text = ""))

    if (isZipBytes(bytes)) {
      val docx = OfficeXmlCodec.readDocx(file)
      if (docx.isNotEmpty()) return docx
    }

    val headerProbe = String(bytes, 0, minOf(bytes.size, 512), Charsets.ISO_8859_1)
      .trimStart()
      .lowercase(Locale.US)

    if (headerProbe.startsWith("{\\rtf")) {
      val parsed = parseRtfToParagraphs(String(bytes, WINDOWS_1258))
      if (parsed.isNotEmpty()) return parsed
    }

    if (headerProbe.startsWith("<!doctype html") ||
      headerProbe.startsWith("<html") ||
      headerProbe.contains("<body") ||
      headerProbe.contains("<w:worddocument")
    ) {
      val htmlOrXml = decodeTextWithBom(bytes)
      val parsed = if (headerProbe.contains("<w:worddocument")) {
        parseWord2003Xml(htmlOrXml)
      } else {
        parseHtmlToParagraphs(htmlOrXml)
      }
      if (parsed.isNotEmpty()) return parsed
    }

    if (isOle2Bytes(bytes)) {
      val ole = Ole2CompoundFile.parse(bytes)
      if (ole != null) {
        val docText = extractWordTextFromOle2(ole)
        if (!docText.isNullOrBlank()) {
          return rawTextToWordParagraphs(docText)
        }
      }
    }

    val fallbackText = decodeTextWithBom(bytes)
    val cleanLines = fallbackText.lines()
      .map { line -> line.filter { ch -> ch == '\t' || ch >= ' ' }.trim() }
      .filter { it.length >= 2 }
      .take(400)
    return if (cleanLines.isNotEmpty()) {
      cleanLines.mapIndexed { idx, line -> WordParagraph(id = "p_$idx", text = line) }
    } else {
      OfficeXmlCodec.defaultWordParagraphs(file.nameWithoutExtension)
    }
  }

  private fun extractWordTextFromOle2(ole: Ole2CompoundFile): String? {
    val wordStream = ole.readStream("WordDocument") ?: return null
    if (wordStream.size < 0x1AE) return extractReadableRunsFallback(wordStream, 0)

    val buf = ByteBuffer.wrap(wordStream).order(ByteOrder.LITTLE_ENDIAN)
    val flags = buf.getShort(0x0A).toInt() and 0xFFFF
    val fcMin = (buf.getInt(0x18).toLong() and 0xFFFFFFFFL).toInt().coerceIn(0, wordStream.size)
    val ccpText = buf.getInt(0x4C).coerceAtLeast(0)
    val tableName = if ((flags and 0x0200) != 0) "1Table" else "0Table"
    val tableStream = ole.readStream(tableName)
      ?: ole.readStream(if (tableName == "1Table") "0Table" else "1Table")

    if (tableStream != null && tableStream.isNotEmpty()) {
      val fcClx = (buf.getInt(0x01A2).toLong() and 0xFFFFFFFFL).toInt()
      val lcbClx = (buf.getInt(0x01A6).toLong() and 0xFFFFFFFFL).toInt()
      if (fcClx >= 0 && lcbClx > 0 && fcClx.toLong() + lcbClx <= tableStream.size) {
        val extracted = parseWordClxPieces(wordStream, tableStream, fcClx, lcbClx, ccpText)
        if (!extracted.isNullOrBlank()) return extracted
      }
    }

    return extractReadableRunsFallback(wordStream, fcMin)
  }

  private fun parseWordClxPieces(
    wordStream: ByteArray,
    tableStream: ByteArray,
    fcClx: Int,
    lcbClx: Int,
    ccpText: Int,
  ): String? {
    var pos = fcClx
    val end = minOf(tableStream.size, fcClx + lcbClx)
    while (pos < end) {
      val clxt = tableStream[pos].toInt() and 0xFF
      if (clxt == 0x01) {
        if (pos + 3 > end) return null
        val cb = ((tableStream[pos + 1].toInt() and 0xFF) or
          ((tableStream[pos + 2].toInt() and 0xFF) shl 8))
        pos += 3 + cb
      } else if (clxt == 0x02) {
        if (pos + 5 > end) return null
        val cb = i32Le(tableStream, pos + 1)
        val pcdtStart = pos + 5
        val pcdtEnd = minOf(end, pcdtStart + cb)
        if (cb < 12 || pcdtStart + 12 > pcdtEnd) return null
        // cb = 4*(n+1) + 8*n => n = (cb - 4) / 12
        val pieceCount = (cb - 4) / 12
        if (pieceCount <= 0) return null

        val cps = IntArray(pieceCount + 1) { idx -> i32Le(tableStream, pcdtStart + idx * 4) }
        val pcdBase = pcdtStart + (pieceCount + 1) * 4

        val out = StringBuilder()
        val targetBodyChars = if (ccpText > 0) ccpText else Int.MAX_VALUE
        for (i in 0 until pieceCount) {
          val cpStart = cps[i]
          val cpEnd = cps[i + 1]
          if (cpStart >= targetBodyChars) break
          val clampedEnd = minOf(cpEnd, targetBodyChars)
          val charCount = (clampedEnd - cpStart).coerceAtLeast(0)
          if (charCount == 0) continue

          val pcdOffset = pcdBase + i * 8
          if (pcdOffset + 8 > pcdtEnd) break
          val fcRaw = i32Le(tableStream, pcdOffset + 2)
          val isCompressed = (fcRaw and 0x40000000) != 0
          val fcClean = fcRaw and 0x3FFFFFFF

          if (isCompressed) {
            val byteOffset = fcClean / 2
            val available = (wordStream.size - byteOffset).coerceAtLeast(0)
            val take = minOf(charCount, available)
            if (take > 0) {
              out.append(String(wordStream, byteOffset, take, WINDOWS_1258))
            }
          } else {
            val byteOffset = fcClean
            val availableChars = ((wordStream.size - byteOffset) / 2).coerceAtLeast(0)
            val take = minOf(charCount, availableChars)
            if (take > 0) {
              out.append(String(wordStream, byteOffset, take * 2, Charsets.UTF_16LE))
            }
          }
        }
        return out.toString()
      } else {
        break
      }
    }
    return null
  }

  private fun extractReadableRunsFallback(wordStream: ByteArray, fcMin: Int): String? {
    val start = fcMin.coerceIn(0, wordStream.size)
    if (start >= wordStream.size) return null
    val slice = wordStream.copyOfRange(start, wordStream.size)
    val utf16Runs = extractUtf16LeRuns(slice)
    val latinRuns = extractAsciiOrLatinRuns(slice)
    return if (utf16Runs.length >= latinRuns.length / 2 && utf16Runs.length >= 16) {
      utf16Runs
    } else {
      latinRuns.ifBlank { utf16Runs }
    }.takeIf { it.isNotBlank() }
  }

  private fun extractUtf16LeRuns(bytes: ByteArray): String {
    val sb = StringBuilder()
    val current = StringBuilder()
    var i = 0
    while (i + 1 < bytes.size) {
      val code = (bytes[i].toInt() and 0xFF) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
      val ch = code.toChar()
      if (ch == '\r' || ch == '\n' || ch == '\t' || (code in 0x20..0x7E) || (code in 0x00A0..0x2FFF)) {
        current.append(if (ch == '\r') '\n' else ch)
      } else {
        if (current.length >= 4) {
          sb.append(current).append('\n')
        }
        current.clear()
      }
      i += 2
    }
    if (current.length >= 4) sb.append(current)
    return sb.toString()
  }

  private fun extractAsciiOrLatinRuns(bytes: ByteArray): String {
    val sb = StringBuilder()
    val current = StringBuilder()
    for (b in bytes) {
      val v = b.toInt() and 0xFF
      if (v == 0x0D || v == 0x0A || v == 0x09 || v in 0x20..0x7E) {
        current.append(if (v == 0x0D) '\n' else v.toChar())
      } else {
        if (current.length >= 4) {
          sb.append(current).append('\n')
        }
        current.clear()
      }
    }
    if (current.length >= 4) sb.append(current)
    return sb.toString()
  }

  private fun rawTextToWordParagraphs(raw: String): List<WordParagraph> {
    val cleaned = raw
      .replace("\r\n", "\n")
      .replace('\r', '\n')
      .replace('\u000B', '\n')
      .replace('\u000C', '\n')
      .replace('\u0007', '\t')
    val lines = cleaned.lines().map { line ->
      buildString {
        for (ch in line) {
          when {
            ch == '\t' -> append("  ")
            ch >= ' ' -> append(ch)
          }
        }
      }.trimEnd()
    }
    val nonTrailing = lines.dropLastWhile { it.isBlank() }
    if (nonTrailing.isEmpty()) return emptyList()
    return nonTrailing.mapIndexed { idx, line ->
      val trimmed = line.trim()
      val looksHeading = idx == 0 && trimmed.length in 3..90
      WordParagraph(
        id = "p_$idx",
        text = line,
        isHeading = looksHeading,
        isBold = looksHeading,
        fontSizeSp = if (looksHeading) 19 else 15,
      )
    }
  }

  fun parseRtfToParagraphs(rtf: String): List<WordParagraph> {
    val out = StringBuilder()
    val skipStack = ArrayDeque<Boolean>()
    val ucStack = ArrayDeque<Int>()
    var skipGroup = false
    var ucCount = 1
    var skipNextChars = 0
    var i = 0
    val ignorableDestinations = setOf(
      "fonttbl", "colortbl", "stylesheet", "info", "pict", "object",
      "header", "footer", "headerl", "headerr", "headerf",
      "footerl", "footerr", "footerf", "fldinst", "datastore",
      "themedata", "colorschememapping", "latentstyles", "xmlnstbl",
    )

    while (i < rtf.length) {
      val ch = rtf[i]
      when (ch) {
        '{' -> {
          skipStack.addLast(skipGroup)
          ucStack.addLast(ucCount)
          i++
        }
        '}' -> {
          skipGroup = if (skipStack.isNotEmpty()) skipStack.removeLast() else false
          ucCount = if (ucStack.isNotEmpty()) ucStack.removeLast() else 1
          i++
        }
        '\\' -> {
          i++
          if (i >= rtf.length) break
          val next = rtf[i]
          when (next) {
            '\\', '{', '}' -> {
              if (!skipGroup) {
                if (skipNextChars > 0) skipNextChars-- else out.append(next)
              }
              i++
            }
            '*' -> {
              skipGroup = true
              i++
            }
            '\'' -> {
              if (i + 2 < rtf.length) {
                val hex = rtf.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null && !skipGroup) {
                  if (skipNextChars > 0) {
                    skipNextChars--
                  } else {
                    out.append(String(byteArrayOf(hex.toByte()), WINDOWS_1258))
                  }
                }
                i += 3
              } else {
                i++
              }
            }
            '~' -> {
              if (!skipGroup && skipNextChars == 0) out.append(' ')
              i++
            }
            '\n', '\r' -> {
              if (!skipGroup) out.append('\n')
              i++
            }
            else -> {
              if (next.isLetter()) {
                val start = i
                while (i < rtf.length && rtf[i].isLetter()) i++
                val word = rtf.substring(start, i)
                var hasParam = false
                var sign = 1
                var param = 0
                if (i < rtf.length && (rtf[i] == '-' || rtf[i].isDigit())) {
                  hasParam = true
                  if (rtf[i] == '-') {
                    sign = -1
                    i++
                  }
                  while (i < rtf.length && rtf[i].isDigit()) {
                    param = param * 10 + (rtf[i] - '0')
                    i++
                  }
                  param *= sign
                }
                if (i < rtf.length && rtf[i] == ' ') i++

                when (word) {
                  in ignorableDestinations -> skipGroup = true
                  "uc" -> if (hasParam) ucCount = param.coerceAtLeast(0)
                  "u" -> if (hasParam && !skipGroup) {
                    val codePoint = if (param < 0) param + 65536 else param
                    out.append(codePoint.toChar())
                    skipNextChars = ucCount
                  }
                  "par", "line", "row" -> if (!skipGroup) out.append('\n')
                  "tab", "cell" -> if (!skipGroup) out.append("  ")
                  "emdash" -> if (!skipGroup) out.append('—')
                  "endash" -> if (!skipGroup) out.append('–')
                  "lquote" -> if (!skipGroup) out.append('‘')
                  "rquote" -> if (!skipGroup) out.append('’')
                  "ldblquote" -> if (!skipGroup) out.append('“')
                  "rdblquote" -> if (!skipGroup) out.append('”')
                  "bullet" -> if (!skipGroup) out.append("• ")
                }
              } else {
                i++
              }
            }
          }
        }
        '\r', '\n' -> i++
        else -> {
          if (!skipGroup) {
            if (skipNextChars > 0) skipNextChars-- else out.append(ch)
          }
          i++
        }
      }
    }
    return rawTextToWordParagraphs(out.toString())
  }

  private fun parseWord2003Xml(xmlText: String): List<WordParagraph> {
    val paragraphs = mutableListOf<WordParagraph>()
    runCatching {
      val parser = Xml.newPullParser().apply {
        setInput(ByteArrayInputStream(xmlText.toByteArray(Charsets.UTF_8)), "UTF-8")
      }
      var inP = false
      var inT = false
      val sb = StringBuilder()
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val tag = parser.name.substringAfter(':')
            if (tag == "p") {
              inP = true
              sb.clear()
            } else if (tag == "t" && inP) {
              inT = true
            }
          }
          XmlPullParser.TEXT -> if (inT) sb.append(parser.text)
          XmlPullParser.END_TAG -> {
            val tag = parser.name.substringAfter(':')
            if (tag == "t") inT = false
            else if (tag == "p" && inP) {
              inP = false
              val txt = sb.toString().trim()
              if (txt.isNotEmpty()) {
                paragraphs.add(WordParagraph(id = "p_${paragraphs.size}", text = txt))
              }
            }
          }
        }
        event = parser.next()
      }
    }
    return paragraphs
  }

  private fun parseHtmlToParagraphs(html: String): List<WordParagraph> {
    val cleaned = html
      .replace(Regex("(?is)<style.*?</style>"), "")
      .replace(Regex("(?is)<script.*?</script>"), "")
      .replace(Regex("(?i)<br\\s*/?>"), "\n")
      .replace(Regex("(?i)</(p|div|li|h[1-6]|tr)>"), "\n")
      .replace(Regex("(?i)</(td|th)>"), "  ")
      .replace(Regex("<[^>]+>"), "")
    val decoded = decodeHtmlEntities(cleaned)
    return rawTextToWordParagraphs(decoded)
  }

  private fun decodeHtmlEntities(input: String): String {
    var result = input
      .replace("&nbsp;", " ")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&apos;", "'")
    result = Regex("&#(\\d+);").replace(result) { m ->
      val code = m.groupValues[1].toIntOrNull()
      if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
    }
    result = Regex("&#x([0-9a-fA-F]+);").replace(result) { m ->
      val code = m.groupValues[1].toIntOrNull(16)
      if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
    }
    return result
  }

  // ==================== EXCEL (.xls: BIFF8 OLE2, XML Spreadsheet 2003, HTML, CSV/TSV) ====================

  fun readLegacyXlsFile(file: File): SpreadsheetModel {
    val bytes = readBoundedFileBytes(file) ?: return OfficeXmlCodec.defaultSpreadsheet()
    if (bytes.isEmpty()) return OfficeXmlCodec.defaultSpreadsheet()

    if (isZipBytes(bytes)) {
      return OfficeXmlCodec.readXlsx(file)
    }

    if (isOle2Bytes(bytes)) {
      val ole = Ole2CompoundFile.parse(bytes)
      if (ole != null) {
        val stream = ole.readStream("Workbook") ?: ole.readStream("Book")
        if (stream != null && stream.isNotEmpty()) {
          val model = parseBiffWorkbook(stream)
          if (model != null) return model
        }
      }
    }

    val probe = String(bytes, 0, minOf(bytes.size, 1024), Charsets.ISO_8859_1)
      .trimStart()
      .lowercase(Locale.US)
    if (probe.startsWith("<?xml") || probe.contains("<workbook")) {
      val xmlModel = parseXmlSpreadsheet2003(decodeTextWithBom(bytes))
      if (xmlModel != null) return xmlModel
    }
    if (probe.contains("<table") || probe.contains("<tr")) {
      val htmlModel = parseHtmlTableToSpreadsheet(decodeTextWithBom(bytes))
      if (htmlModel != null) return htmlModel
    }

    // Fallback: TSV or CSV saved with .xls extension
    val text = decodeTextWithBom(bytes)
    val lines = text.lines().filter { it.isNotBlank() }
    if (lines.isEmpty()) return OfficeXmlCodec.defaultSpreadsheet()
    val useTab = lines.first().count { it == '\t' } > lines.first().count { it == ',' }
    val parsed = lines.map { line ->
      if (useTab) line.split('\t').map { it.trim() }
      else OfficeXmlCodec.parseCsvLine(line)
    }
    return normalizeGrid("Trang tính 1", parsed.mapIndexed { r, row ->
      row.mapIndexedNotNull { c, v -> if (v.isBlank()) null else (r to c) to v }
    }.flatten().toMap())
  }

  private fun parseBiffWorkbook(stream: ByteArray): SpreadsheetModel? {
    val records = mutableListOf<BiffRecord>()
    var offset = 0
    while (offset + 4 <= stream.size) {
      val opcode = u16Le(stream, offset)
      val len = u16Le(stream, offset + 2)
      offset += 4
      if (len < 0 || offset + len > stream.size) break
      records.add(BiffRecord(opcode, stream.copyOfRange(offset, offset + len)))
      offset += len
    }
    if (records.isEmpty()) return null

    var firstSheetName = "Trang tính 1"
    val sharedStrings = mutableListOf<String>()
    val cellMap = mutableMapOf<Pair<Int, Int>, String>()

    var idx = 0
    var sheetIndex = -1
    var inTargetSheet = false
    var pendingFormulaCell: Pair<Int, Int>? = null

    while (idx < records.size && cellMap.size < MAX_CELLS) {
      val rec = records[idx]
      when (rec.opcode) {
        0x0809 -> { // BOF
          val dt = if (rec.data.size >= 4) u16Le(rec.data, 2) else 0x0010
          if (dt == 0x0010) {
            sheetIndex++
            inTargetSheet = (sheetIndex == 0)
          } else {
            inTargetSheet = false
          }
          pendingFormulaCell = null
        }
        0x000A -> { // EOF
          if (inTargetSheet) break
          pendingFormulaCell = null
        }
        0x0085 -> { // BOUNDSHEET
          if (firstSheetName == "Trang tính 1" && rec.data.size >= 8) {
            val len = rec.data[6].toInt() and 0xFF
            val flags = rec.data[7].toInt() and 0xFF
            val isUtf16 = (flags and 0x01) != 0
            val name = readBiffChars(rec.data, 8, len, isUtf16)
            if (name.isNotBlank()) firstSheetName = name
          }
        }
        0x00FC -> { // SST + optional CONTINUE (0x003C)
          val chunks = mutableListOf(rec.data)
          while (idx + 1 < records.size && records[idx + 1].opcode == 0x003C) {
            idx++
            chunks.add(records[idx].data)
          }
          sharedStrings.clear()
          sharedStrings.addAll(parseBiff8Sst(chunks))
        }
        else -> if (inTargetSheet) {
          when (rec.opcode) {
            0x00FD -> { // LABELSST
              pendingFormulaCell = null
              if (rec.data.size >= 10) {
                val r = u16Le(rec.data, 0)
                val c = u16Le(rec.data, 2)
                val sstIdx = i32Le(rec.data, 6)
                if (sstIdx in sharedStrings.indices) {
                  cellMap[r to c] = sharedStrings[sstIdx]
                }
              }
            }
            0x0204, 0x00D6 -> { // LABEL / RSTRING
              pendingFormulaCell = null
              if (rec.data.size >= 9) {
                val r = u16Le(rec.data, 0)
                val c = u16Le(rec.data, 2)
                val text = readBiff8UnicodeStringSimple(rec.data, 6)
                if (text.isNotEmpty()) cellMap[r to c] = text
              }
            }
            0x0203 -> { // NUMBER
              pendingFormulaCell = null
              if (rec.data.size >= 14) {
                val r = u16Le(rec.data, 0)
                val c = u16Le(rec.data, 2)
                val num = f64Le(rec.data, 6)
                cellMap[r to c] = formatExcelNumber(num)
              }
            }
            0x027E -> { // RK
              pendingFormulaCell = null
              if (rec.data.size >= 10) {
                val r = u16Le(rec.data, 0)
                val c = u16Le(rec.data, 2)
                val rk = i32Le(rec.data, 6)
                cellMap[r to c] = formatExcelNumber(decodeRk(rk))
              }
            }
            0x00BD -> { // MULRK
              pendingFormulaCell = null
              if (rec.data.size >= 12) {
                val r = u16Le(rec.data, 0)
                val firstCol = u16Le(rec.data, 2)
                val lastCol = u16Le(rec.data, rec.data.size - 2)
                var pos = 4
                var col = firstCol
                while (col <= lastCol && pos + 6 <= rec.data.size - 2) {
                  val rk = i32Le(rec.data, pos + 2)
                  cellMap[r to col] = formatExcelNumber(decodeRk(rk))
                  pos += 6
                  col++
                }
              }
            }
            0x0205 -> { // BOOLERR
              pendingFormulaCell = null
              if (rec.data.size >= 8) {
                val r = u16Le(rec.data, 0)
                val c = u16Le(rec.data, 2)
                val bVal = rec.data[6].toInt() and 0xFF
                val isErr = (rec.data[7].toInt() and 0xFF) != 0
                cellMap[r to c] = if (isErr) "#ERR" else if (bVal != 0) "TRUE" else "FALSE"
              }
            }
            0x0006 -> { // FORMULA
              if (rec.data.size >= 14) {
                val r = u16Le(rec.data, 0)
                val c = u16Le(rec.data, 2)
                val b6 = rec.data[12].toInt() and 0xFF
                val b7 = rec.data[13].toInt() and 0xFF
                if (b6 == 0xFF && b7 == 0xFF) {
                  val kind = rec.data[6].toInt() and 0xFF
                  when (kind) {
                    0 -> pendingFormulaCell = r to c // Expect STRING (0x0207) next
                    1 -> {
                      pendingFormulaCell = null
                      cellMap[r to c] = if (rec.data[8].toInt() != 0) "TRUE" else "FALSE"
                    }
                    2 -> {
                      pendingFormulaCell = null
                      cellMap[r to c] = "#ERR"
                    }
                    else -> pendingFormulaCell = null
                  }
                } else {
                  pendingFormulaCell = null
                  cellMap[r to c] = formatExcelNumber(f64Le(rec.data, 6))
                }
              }
            }
            0x0207 -> { // STRING (cached formula string result)
              val target = pendingFormulaCell
              pendingFormulaCell = null
              if (target != null && rec.data.size >= 3) {
                val text = readBiff8UnicodeStringSimple(rec.data, 0)
                if (text.isNotEmpty()) cellMap[target] = text
              }
            }
            else -> pendingFormulaCell = null
          }
        }
      }
      idx++
    }

    return normalizeGrid(firstSheetName, cellMap)
  }

  private data class BiffRecord(val opcode: Int, val data: ByteArray)

  private class BiffChunkReader(private val chunks: List<ByteArray>) {
    var chunkIndex = 0
    var pos = 0

    fun hasMore(): Boolean {
      while (chunkIndex < chunks.size && pos >= chunks[chunkIndex].size) {
        chunkIndex++
        pos = 0
      }
      return chunkIndex < chunks.size
    }

    fun readByte(): Int {
      while (chunkIndex < chunks.size && pos >= chunks[chunkIndex].size) {
        chunkIndex++
        pos = 0
      }
      if (chunkIndex >= chunks.size) return -1
      return chunks[chunkIndex][pos++].toInt() and 0xFF
    }

    fun readU16(): Int {
      val b0 = readByte()
      val b1 = readByte()
      if (b0 < 0 || b1 < 0) return -1
      return b0 or (b1 shl 8)
    }

    fun readI32(): Int {
      val b0 = readByte()
      val b1 = readByte()
      val b2 = readByte()
      val b3 = readByte()
      if (b0 < 0 || b1 < 0 || b2 < 0 || b3 < 0) return -1
      return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun skipBytes(count: Int) {
      var remaining = count
      while (remaining > 0 && hasMore()) {
        val avail = chunks[chunkIndex].size - pos
        val take = minOf(remaining, avail)
        pos += take
        remaining -= take
      }
    }

    fun readBiffString(): String? {
      val charCount = readU16()
      if (charCount < 0) return null
      val flags = readByte()
      if (flags < 0) return null
      var isUtf16 = (flags and 0x01) != 0
      val hasAsianPhonetic = (flags and 0x04) != 0
      val hasRichText = (flags and 0x08) != 0
      val richRuns = if (hasRichText) readU16().coerceAtLeast(0) else 0
      val phoneticSize = if (hasAsianPhonetic) readI32().coerceAtLeast(0) else 0

      val sb = StringBuilder(charCount.coerceAtMost(4096))
      var remainingChars = charCount
      while (remainingChars > 0) {
        if (chunkIndex >= chunks.size) break
        if (pos >= chunks[chunkIndex].size) {
          chunkIndex++
          pos = 0
          if (chunkIndex >= chunks.size) break
          // BIFF8 CONTINUE mid-string starts with a 1-byte compression flag!
          val contFlag = readByte()
          if (contFlag < 0) break
          isUtf16 = (contFlag and 0x01) != 0
          continue
        }
        if (isUtf16) {
          val availBytes = chunks[chunkIndex].size - pos
          if (availBytes < 2) {
            val lo = readByte()
            val hi = readByte()
            if (lo >= 0 && hi >= 0) sb.append((lo or (hi shl 8)).toChar())
            remainingChars--
          } else {
            val availChars = availBytes / 2
            val takeChars = minOf(remainingChars, availChars)
            sb.append(String(chunks[chunkIndex], pos, takeChars * 2, Charsets.UTF_16LE))
            pos += takeChars * 2
            remainingChars -= takeChars
          }
        } else {
          val avail = chunks[chunkIndex].size - pos
          val take = minOf(remainingChars, avail)
          sb.append(String(chunks[chunkIndex], pos, take, WINDOWS_1258))
          pos += take
          remainingChars -= take
        }
      }
      if (richRuns > 0) skipBytes(richRuns * 4)
      if (phoneticSize > 0) skipBytes(phoneticSize)
      return sb.toString()
    }
  }

  private fun parseBiff8Sst(chunks: List<ByteArray>): List<String> {
    val reader = BiffChunkReader(chunks)
    reader.readI32() // totalStrings
    val uniqueCount = reader.readI32().coerceIn(0, 100_000)
    val result = ArrayList<String>(uniqueCount.coerceAtMost(4096))
    for (i in 0 until uniqueCount) {
      val s = reader.readBiffString() ?: break
      result.add(s)
    }
    return result
  }

  private fun readBiff8UnicodeStringSimple(data: ByteArray, offset: Int): String {
    if (offset + 3 > data.size) return ""
    val charCount = u16Le(data, offset)
    val flags = data[offset + 2].toInt() and 0xFF
    val isUtf16 = (flags and 0x01) != 0
    var pos = offset + 3
    if ((flags and 0x08) != 0) pos += 2
    if ((flags and 0x04) != 0) pos += 4
    return readBiffChars(data, pos, charCount, isUtf16)
  }

  private fun readBiffChars(data: ByteArray, offset: Int, charCount: Int, isUtf16: Boolean): String {
    if (offset >= data.size || charCount <= 0) return ""
    return if (isUtf16) {
      val takeChars = minOf(charCount, (data.size - offset) / 2)
      String(data, offset, takeChars * 2, Charsets.UTF_16LE)
    } else {
      val takeChars = minOf(charCount, data.size - offset)
      String(data, offset, takeChars, WINDOWS_1258)
    }
  }

  private fun decodeRk(rk: Int): Double {
    val div100 = (rk and 0x01) != 0
    val isInt = (rk and 0x02) != 0
    val base = if (isInt) {
      (rk shr 2).toDouble()
    } else {
      val highBits = (rk and -4).toLong() shl 32
      java.lang.Double.longBitsToDouble(highBits)
    }
    return if (div100) base / 100.0 else base
  }

  private fun formatExcelNumber(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return ""
    val rounded = kotlin.math.round(value)
    return if (abs(value - rounded) < 1e-9 && abs(rounded) <= 9_000_000_000_000_000.0) {
      rounded.toLong().toString()
    } else {
      String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
    }
  }

  private fun parseXmlSpreadsheet2003(xmlText: String): SpreadsheetModel? {
    val cellMap = mutableMapOf<Pair<Int, Int>, String>()
    var sheetName = "Trang tính 1"
    var gotFirstSheet = false
    runCatching {
      val parser = Xml.newPullParser().apply {
        setInput(ByteArrayInputStream(xmlText.toByteArray(Charsets.UTF_8)), "UTF-8")
      }
      var inFirstWorksheet = false
      var rowIdx = -1
      var colIdx = -1
      var inData = false
      val dataSb = StringBuilder()
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT && cellMap.size < MAX_CELLS) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val tag = parser.name.substringAfter(':')
            when (tag) {
              "Worksheet" -> {
                if (!gotFirstSheet) {
                  gotFirstSheet = true
                  inFirstWorksheet = true
                  sheetName = parser.getAttributeValue(null, "ss:Name")
                    ?: parser.getAttributeValue(null, "Name")
                    ?: sheetName
                } else {
                  inFirstWorksheet = false
                }
              }
              "Row" -> if (inFirstWorksheet) {
                val explicit = (parser.getAttributeValue(null, "ss:Index")
                  ?: parser.getAttributeValue(null, "Index"))?.toIntOrNull()
                rowIdx = if (explicit != null) explicit - 1 else rowIdx + 1
                colIdx = -1
              }
              "Cell" -> if (inFirstWorksheet) {
                val explicit = (parser.getAttributeValue(null, "ss:Index")
                  ?: parser.getAttributeValue(null, "Index"))?.toIntOrNull()
                colIdx = if (explicit != null) explicit - 1 else colIdx + 1
              }
              "Data" -> if (inFirstWorksheet) {
                inData = true
                dataSb.clear()
              }
            }
          }
          XmlPullParser.TEXT -> if (inData) dataSb.append(parser.text)
          XmlPullParser.END_TAG -> {
            val tag = parser.name.substringAfter(':')
            when (tag) {
              "Data" -> {
                inData = false
                val v = dataSb.toString().trim()
                if (inFirstWorksheet && rowIdx >= 0 && colIdx >= 0 && v.isNotEmpty()) {
                  cellMap[rowIdx to colIdx] = v
                }
              }
              "Worksheet" -> inFirstWorksheet = false
            }
          }
        }
        event = parser.next()
      }
    }
    if (cellMap.isEmpty()) return null
    return normalizeGrid(sheetName, cellMap)
  }

  private fun parseHtmlTableToSpreadsheet(html: String): SpreadsheetModel? {
    val rows = mutableListOf<List<String>>()
    val rowMatches = Regex("(?is)<tr[^>]*>(.*?)</tr>").findAll(html)
    for (rm in rowMatches) {
      val cells = Regex("(?is)<t[dh][^>]*>(.*?)</t[dh]>").findAll(rm.groupValues[1])
        .map { cm ->
          decodeHtmlEntities(cm.groupValues[1].replace(Regex("<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ")
            .trim()
        }
        .toList()
      if (cells.any { it.isNotEmpty() }) {
        rows.add(cells)
      }
      if (rows.size >= 500) break
    }
    if (rows.isEmpty()) return null
    val cellMap = mutableMapOf<Pair<Int, Int>, String>()
    rows.forEachIndexed { r, row ->
      row.forEachIndexed { c, value ->
        if (value.isNotEmpty()) cellMap[r to c] = value
      }
    }
    return normalizeGrid("Trang tính 1", cellMap)
  }

  private fun normalizeGrid(sheetName: String, cellMap: Map<Pair<Int, Int>, String>): SpreadsheetModel {
    val maxRow = cellMap.keys.maxOfOrNull { it.first } ?: 0
    val maxCol = cellMap.keys.maxOfOrNull { it.second } ?: 0
    val totalRows = maxOf(16, (maxRow + 5).coerceAtMost(500))
    val totalCols = maxOf(7, (maxCol + 2).coerceAtMost(40))
    val grid = List(totalRows) { r ->
      List(totalCols) { c -> cellMap[r to c].orEmpty() }
    }
    return SpreadsheetModel(sheetName = sheetName, rows = grid)
  }

  // ==================== POWERPOINT (.ppt binary OLE2 & fallback) ====================

  fun readLegacyPptFile(file: File): PresentationModel {
    val bytes = readBoundedFileBytes(file) ?: return OfficeXmlCodec.defaultPresentation(file.nameWithoutExtension)
    if (bytes.isEmpty()) return OfficeXmlCodec.defaultPresentation(file.nameWithoutExtension)

    if (isZipBytes(bytes)) {
      return OfficeXmlCodec.readPptx(file)
    }

    if (isOle2Bytes(bytes)) {
      val ole = Ole2CompoundFile.parse(bytes)
      if (ole != null) {
        val pptStream = ole.readStream("PowerPoint Document")
        if (pptStream != null && pptStream.isNotEmpty()) {
          val parsed = parsePptBinaryStream(pptStream)
          if (parsed != null && parsed.slides.isNotEmpty()) return parsed
        }
      }
    }

    val fallback = decodeTextWithBom(bytes)
    if (fallback.contains("---SLIDE---")) {
      return OfficeXmlCodec.parseEduPptText(fallback, file.nameWithoutExtension)
    }

    val runs = if (isOle2Bytes(bytes)) {
      extractUtf16LeRuns(bytes)
    } else {
      fallback
    }
    val lines = runs.lines()
      .map { line -> line.filter { it >= ' ' }.trim() }
      .filter { it.length >= 2 }
      .take(120)
    if (lines.isEmpty()) return OfficeXmlCodec.defaultPresentation(file.nameWithoutExtension)

    val slides = lines.chunked(6).mapIndexed { idx, chunk ->
      SlideData(
        id = "s_$idx",
        title = chunk.firstOrNull() ?: "Slide ${idx + 1}",
        bodyLines = chunk.drop(1),
      )
    }
    return PresentationModel(slides = slides)
  }

  private fun parsePptBinaryStream(stream: ByteArray): PresentationModel? {
    val slidesFromList = mutableListOf<MutableList<String>>()
    val slidesFromContainers = mutableListOf<MutableList<String>>()

    fun readSlideTextAtoms(start: Int, end: Int, collector: MutableList<String>) {
      var pos = start
      while (pos + 8 <= end) {
        val verInst = u16Le(stream, pos)
        val recVer = verInst and 0x0F
        val recType = u16Le(stream, pos + 2)
        val recLen = (i32Le(stream, pos + 4).toLong() and 0xFFFFFFFFL).toInt()
        val bodyStart = pos + 8
        if (recLen < 0 || bodyStart.toLong() + recLen > end) break
        val bodyEnd = bodyStart + recLen

        if (recVer == 0x0F) {
          readSlideTextAtoms(bodyStart, bodyEnd, collector)
        } else if (recType == 0x0FA0) { // TextCharsAtom (UTF-16LE)
          val text = String(stream, bodyStart, recLen - (recLen % 2), Charsets.UTF_16LE)
          text.split('\r', '\n', '\u000B').map { it.trim() }.filter { it.isNotEmpty() }.forEach(collector::add)
        } else if (recType == 0x0FA8) { // TextBytesAtom (CP1252)
          val text = String(stream, bodyStart, recLen, WINDOWS_1258)
          text.split('\r', '\n', '\u000B').map { it.trim() }.filter { it.isNotEmpty() }.forEach(collector::add)
        }
        pos = bodyEnd
      }
    }

    fun walkSlideListWithText(start: Int, end: Int) {
      var pos = start
      var currentLines: MutableList<String>? = null
      while (pos + 8 <= end) {
        val verInst = u16Le(stream, pos)
        val recVer = verInst and 0x0F
        val recType = u16Le(stream, pos + 2)
        val recLen = (i32Le(stream, pos + 4).toLong() and 0xFFFFFFFFL).toInt()
        val bodyStart = pos + 8
        if (recLen < 0 || bodyStart.toLong() + recLen > end) break
        val bodyEnd = bodyStart + recLen

        when {
          recType == 0x03F3 -> { // SlidePersistAtom -> starts a slide entry
            currentLines = mutableListOf()
            slidesFromList.add(currentLines)
          }
          recType == 0x0FA0 -> {
            val target = currentLines ?: mutableListOf<String>().also {
              currentLines = it
              slidesFromList.add(it)
            }
            val text = String(stream, bodyStart, recLen - (recLen % 2), Charsets.UTF_16LE)
            text.split('\r', '\n', '\u000B').map { it.trim() }.filter { it.isNotEmpty() }.forEach(target::add)
          }
          recType == 0x0FA8 -> {
            val target = currentLines ?: mutableListOf<String>().also {
              currentLines = it
              slidesFromList.add(it)
            }
            val text = String(stream, bodyStart, recLen, WINDOWS_1258)
            text.split('\r', '\n', '\u000B').map { it.trim() }.filter { it.isNotEmpty() }.forEach(target::add)
          }
          recVer == 0x0F -> {
            readSlideTextAtoms(
              bodyStart,
              bodyEnd,
              currentLines ?: mutableListOf<String>().also {
                currentLines = it
                slidesFromList.add(it)
              },
            )
          }
        }
        pos = bodyEnd
      }
    }

    fun walkDocument(start: Int, end: Int) {
      var pos = start
      while (pos + 8 <= end) {
        val verInst = u16Le(stream, pos)
        val recVer = verInst and 0x0F
        val recInst = (verInst ushr 4) and 0x0FFF
        val recType = u16Le(stream, pos + 2)
        val recLen = (i32Le(stream, pos + 4).toLong() and 0xFFFFFFFFL).toInt()
        val bodyStart = pos + 8
        if (recLen < 0 || bodyStart.toLong() + recLen > end) break
        val bodyEnd = bodyStart + recLen

        when {
          recType == 0x0FF0 && recInst == 0 -> { // SlideListWithText (regular slides only)
            walkSlideListWithText(bodyStart, bodyEnd)
          }
          recType == 0x03EE -> { // SlideContainer fallback
            val lines = mutableListOf<String>()
            readSlideTextAtoms(bodyStart, bodyEnd, lines)
            if (lines.isNotEmpty()) slidesFromContainers.add(lines)
          }
          recVer == 0x0F -> {
            walkDocument(bodyStart, bodyEnd)
          }
        }
        pos = bodyEnd
      }
    }

    walkDocument(0, stream.size)

    val chosen = slidesFromList.filter { it.isNotEmpty() }.ifEmpty { slidesFromContainers }
    if (chosen.isEmpty()) return null

    val slides = chosen.mapIndexed { idx, lines ->
      val title = lines.firstOrNull() ?: "Slide ${idx + 1}"
      val body = lines.drop(1)
      SlideData(
        id = "s_$idx",
        title = title,
        bodyLines = body,
      )
    }
    return PresentationModel(slides = slides)
  }

  // ==================== PURE KOTLIN OLE2 CFBF PARSER ====================

  private class Ole2CompoundFile(
    private val bytes: ByteArray,
    private val sectorSize: Int,
    private val miniSectorSize: Int,
    private val miniCutoff: Int,
    private val fat: IntArray,
    private val miniFat: IntArray,
    private val entries: List<DirEntry>,
    private val rootMiniStream: ByteArray,
  ) {
    data class DirEntry(
      val name: String,
      val type: Int,
      val startSector: Int,
      val size: Long,
    )

    fun readStream(targetName: String): ByteArray? {
      val entry = entries.firstOrNull {
        it.type == 2 && it.name.equals(targetName, ignoreCase = true)
      } ?: return null
      if (entry.size <= 0L) return ByteArray(0)
      val boundedSize = entry.size.coerceAtMost(MAX_FILE_BYTES.toLong()).toInt()

      return if (entry.size < miniCutoff && rootMiniStream.isNotEmpty()) {
        readChain(rootMiniStream, miniFat, entry.startSector, miniSectorSize, boundedSize, hasFileHeader = false)
      } else {
        readChain(bytes, fat, entry.startSector, sectorSize, boundedSize, hasFileHeader = true)
      }
    }

    companion object {
      private const val FREESECT = -1
      private const val ENDOFCHAIN = -2
      private const val FATSECT = -3
      private const val DIFSECT = -4

      fun parse(bytes: ByteArray): Ole2CompoundFile? {
        if (!isOle2Bytes(bytes)) return null
        val hdr = ByteBuffer.wrap(bytes, 0, 512).order(ByteOrder.LITTLE_ENDIAN)
        val sectorShift = hdr.getShort(0x1E).toInt() and 0xFFFF
        val miniSectorShift = hdr.getShort(0x20).toInt() and 0xFFFF
        if (sectorShift !in 7..16 || miniSectorShift !in 4..sectorShift) return null
        val sectorSize = 1 shl sectorShift
        val miniSectorSize = 1 shl miniSectorShift

        val numFatSectors = hdr.getInt(0x2C).coerceAtLeast(0)
        val firstDirSector = hdr.getInt(0x30)
        val miniCutoff = hdr.getInt(0x38).coerceAtLeast(4096)
        val firstMiniFatSector = hdr.getInt(0x3C)
        val numMiniFatSectors = hdr.getInt(0x40).coerceAtLeast(0)
        var firstDifatSector = hdr.getInt(0x44)
        val numDifatSectors = hdr.getInt(0x48).coerceAtLeast(0)

        val fatSectorIds = mutableListOf<Int>()
        for (i in 0 until 109) {
          val sid = hdr.getInt(0x4C + i * 4)
          if (sid >= 0) fatSectorIds.add(sid)
        }

        var difatLoops = 0
        while (firstDifatSector >= 0 && difatLoops < numDifatSectors + 2 && difatLoops < 256) {
          val off = sectorOffset(firstDifatSector, sectorSize)
          if (off < 0 || off + sectorSize > bytes.size) break
          val intsPerSector = sectorSize / 4
          for (i in 0 until intsPerSector - 1) {
            val sid = i32Le(bytes, off + i * 4)
            if (sid >= 0 && fatSectorIds.size < numFatSectors + 109) {
              fatSectorIds.add(sid)
            }
          }
          firstDifatSector = i32Le(bytes, off + (intsPerSector - 1) * 4)
          difatLoops++
        }

        val intsPerSector = sectorSize / 4
        val fatList = IntArray(fatSectorIds.size * intsPerSector) { ENDOFCHAIN }
        fatSectorIds.forEachIndexed { idx, sid ->
          val off = sectorOffset(sid, sectorSize)
          if (off >= 0 && off + sectorSize <= bytes.size) {
            for (j in 0 until intsPerSector) {
              fatList[idx * intsPerSector + j] = i32Le(bytes, off + j * 4)
            }
          }
        }

        val dirBytes = readChain(bytes, fatList, firstDirSector, sectorSize, MAX_FILE_BYTES, hasFileHeader = true)
        if (dirBytes.size < 128) return null

        val entries = mutableListOf<DirEntry>()
        var pos = 0
        while (pos + 128 <= dirBytes.size) {
          val nameLenBytes = u16Le(dirBytes, pos + 0x40).coerceIn(0, 64)
          val type = dirBytes[pos + 0x42].toInt() and 0xFF
          val startSector = i32Le(dirBytes, pos + 0x74)
          val size = i32Le(dirBytes, pos + 0x78).toLong() and 0xFFFFFFFFL
          val name = if (nameLenBytes >= 2) {
            String(dirBytes, pos, nameLenBytes - 2, Charsets.UTF_16LE).trimEnd('\u0000')
          } else ""
          if (type != 0) {
            entries.add(DirEntry(name, type, startSector, size))
          }
          pos += 128
        }

        val miniFatBytes = if (firstMiniFatSector >= 0 && numMiniFatSectors > 0) {
          readChain(bytes, fatList, firstMiniFatSector, sectorSize, numMiniFatSectors * sectorSize, hasFileHeader = true)
        } else {
          ByteArray(0)
        }
        val miniFat = IntArray(miniFatBytes.size / 4) { ENDOFCHAIN }
        if (miniFat.isNotEmpty()) {
          val mfBuf = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN)
          for (i in miniFat.indices) {
            miniFat[i] = mfBuf.getInt(i * 4)
          }
        }

        val rootEntry = entries.firstOrNull { it.type == 5 }
        val rootMiniStream = if (rootEntry != null && rootEntry.startSector >= 0 && rootEntry.size > 0L) {
          readChain(
            bytes,
            fatList,
            rootEntry.startSector,
            sectorSize,
            rootEntry.size.coerceAtMost(MAX_FILE_BYTES.toLong()).toInt(),
            hasFileHeader = true,
          )
        } else {
          ByteArray(0)
        }

        return Ole2CompoundFile(
          bytes = bytes,
          sectorSize = sectorSize,
          miniSectorSize = miniSectorSize,
          miniCutoff = miniCutoff,
          fat = fatList,
          miniFat = miniFat,
          entries = entries,
          rootMiniStream = rootMiniStream,
        )
      }

      private fun sectorOffset(sectorId: Int, sectorSize: Int): Int {
        if (sectorId < 0) return -1
        val off = (sectorId.toLong() + 1L) * sectorSize.toLong()
        return if (off > Int.MAX_VALUE) -1 else off.toInt()
      }

      private fun readChain(
        source: ByteArray,
        table: IntArray,
        startSector: Int,
        unitSize: Int,
        expectedMaxBytes: Int,
        hasFileHeader: Boolean,
      ): ByteArray {
        if (startSector < 0 || expectedMaxBytes <= 0) return ByteArray(0)
        val maxSteps = (expectedMaxBytes / unitSize) + 4
        val chunks = mutableListOf<ByteArray>()
        var total = 0
        var sid = startSector
        var steps = 0
        val visited = HashSet<Int>()

        while (sid >= 0 && total < expectedMaxBytes && steps < maxSteps) {
          if (!visited.add(sid)) break
          val rawOff = if (hasFileHeader) {
            (sid.toLong() + 1L) * unitSize.toLong()
          } else {
            sid.toLong() * unitSize.toLong()
          }
          if (rawOff < 0 || rawOff >= source.size) break
          val off = rawOff.toInt()
          val remaining = expectedMaxBytes - total
          val avail = source.size - off
          val take = minOf(unitSize, remaining, avail)
          if (take <= 0) break
          chunks.add(source.copyOfRange(off, off + take))
          total += take
          sid = if (sid < table.size) table[sid] else ENDOFCHAIN
          if (sid == FREESECT || sid == ENDOFCHAIN || sid == FATSECT || sid == DIFSECT) break
          steps++
        }

        val out = ByteArray(total)
        var cursor = 0
        for (c in chunks) {
          System.arraycopy(c, 0, out, cursor, c.size)
          cursor += c.size
        }
        return out
      }
    }
  }

  private fun u16Le(data: ByteArray, offset: Int): Int =
    (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)

  private fun i32Le(data: ByteArray, offset: Int): Int =
    (data[offset].toInt() and 0xFF) or
      ((data[offset + 1].toInt() and 0xFF) shl 8) or
      ((data[offset + 2].toInt() and 0xFF) shl 16) or
      ((data[offset + 3].toInt() and 0xFF) shl 24)

  private fun f64Le(data: ByteArray, offset: Int): Double =
    ByteBuffer.wrap(data, offset, 8).order(ByteOrder.LITTLE_ENDIAN).double
}
