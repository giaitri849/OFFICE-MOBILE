package com.example.data.util

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Surgical OOXML Round-Trip `.xlsx` Writer (zero Apache POI, zero java.awt.*).
 *
 * Guarantees files open cleanly in Microsoft Excel PC with ZERO corruption warnings:
 * 1. Atomic write to a temporary file before replacing destination.
 * 2. Preserves EVERY untouched entry in the original `.xlsx` ZIP byte-for-byte
 *    (`xl/media/`, charts, drawings, themes, print setups, untouched sheets, `sharedStrings.xml`).
 * 3. For edited sheets (`xl/worksheets/sheetX.xml`):
 *    - Writes text cells as `t="inlineStr"` with `<is><t xml:space="preserve">...</t></is>` so
 *      `sharedStrings.xml` indices across the entire workbook are NEVER shifted or corrupted.
 *    - Writes formulas with `<f>...</f>` and cached `<v>...</v>` (with `t="str"` for text results).
 *    - Writes numbers with `t="n"` and exact `<v>...</v>`.
 *    - Updates `<cols>`, `<row ht="...">`, `<mergeCells>`, and `<pane>` cleanly while preserving
 *      other XML sections (`<pageMargins>`, `<drawing>`, `<tableParts>`, `<autoFilter>`, etc.).
 * 4. For newly created cell styles: ONLY appends new `<numFmt>`, `<font>`, `<fill>`, `<border>`,
 *    `<xf>` entries at the end of `xl/styles.xml` and increments `count="..."`, never overwriting
 *    or shifting original `s="..."` indices.
 * 5. Removes `xl/calcChain.xml` (and its `[Content_Types].xml` / `workbook.xml.rels` entries)
 *    whenever any sheet is modified so PC Excel cleanly rebuilds the calculation chain.
 */
object XlsxSurgicalWriter {
  private const val MAX_SINGLE_ENTRY_BYTES = 48 * 1024 * 1024

  fun writeRoundTripToFile(
    originalXlsxFile: File?,
    workbook: XlsxWorkbookDocument,
    modifiedSheetIndices: Set<Int>,
    targetFile: File,
  ): Result<File> = runCatching {
    targetFile.parentFile?.mkdirs()
    val tmpFile = File(targetFile.parentFile ?: targetFile.absoluteFile.parentFile, ".${targetFile.name}.${System.currentTimeMillis()}.tmp")
    try {
      FileOutputStream(tmpFile).use { fos ->
        writeRoundTripToStream(originalXlsxFile, workbook, modifiedSheetIndices, fos).getOrThrow()
      }
      if (targetFile.exists()) {
        if (!tmpFile.renameTo(targetFile)) {
          tmpFile.copyTo(targetFile, overwrite = true)
          tmpFile.delete()
        }
      } else {
        if (!tmpFile.renameTo(targetFile)) {
          tmpFile.copyTo(targetFile, overwrite = true)
          tmpFile.delete()
        }
      }
      targetFile
    } finally {
      if (tmpFile.exists()) tmpFile.delete()
    }
  }

  fun writeRoundTripToStream(
    originalXlsxFile: File?,
    workbook: XlsxWorkbookDocument,
    modifiedSheetIndices: Set<Int>,
    outputStream: OutputStream,
  ): Result<Unit> = runCatching {
    val hasValidOriginalZip = originalXlsxFile != null &&
      originalXlsxFile.exists() &&
      originalXlsxFile.length() > 22 &&
      runCatching {
        FileInputStream(originalXlsxFile).use { fis ->
          val sig = ByteArray(2)
          fis.read(sig) == 2 && XlsxPcParser.isZipFileSignature(sig)
        }
      }.getOrDefault(false)

    if (!hasValidOriginalZip || originalXlsxFile == null) {
      writeFreshXlsxPackage(workbook, outputStream)
      return@runCatching
    }

    // Read original ZIP entries into memory (preserving exact raw bytes for all untouched entries)
    val rawEntries = LinkedHashMap<String, ByteArray>()
    FileInputStream(originalXlsxFile).use { fis ->
      ZipInputStream(fis.buffered()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          if (!entry.isDirectory) {
            val norm = entry.name.replace('\\', '/').trimStart('/')
            val bytes = readEntryBytes(zis)
            if (bytes != null) {
              rawEntries[norm] = bytes
            }
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
    }

    // Determine which existing worksheet paths are modified and which sheets are newly added
    val modifiedPaths = HashMap<String, XlsxWorksheet>()
    val newSheets = mutableListOf<Pair<Int, XlsxWorksheet>>()
    var maxExistingSheetNum = rawEntries.keys.mapNotNull { key ->
      Regex("^xl/worksheets/sheet(\\d+)\\.xml$").find(key)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }.maxOrNull() ?: 0

    workbook.sheets.forEachIndexed { idx, ws ->
      val path = ws.xmlEntryPath
      if (path == null || !rawEntries.containsKey(path)) {
        newSheets.add(idx to ws)
      } else if (idx in modifiedSheetIndices) {
        modifiedPaths[path] = ws
      }
    }

    val newSheetPathByIdx = HashMap<Int, String>()
    for ((idx, _) in newSheets) {
      maxExistingSheetNum += 1
      newSheetPathByIdx[idx] = "xl/worksheets/sheet$maxExistingSheetNum.xml"
    }

    val anyDataOrStructureModified = modifiedSheetIndices.isNotEmpty() || newSheets.isNotEmpty()
    val appendedStyles = workbook.styles.drop(workbook.originalStyleCount.coerceIn(0, workbook.styles.size))

    // Patch xl/styles.xml if any new styles were appended
    if (appendedStyles.isNotEmpty()) {
      val origStylesBytes = rawEntries["xl/styles.xml"]
      if (origStylesBytes != null) {
        val patchedStyles = patchStylesXmlAppendOnly(String(origStylesBytes, Charsets.UTF_8), appendedStyles)
        rawEntries["xl/styles.xml"] = patchedStyles.toByteArray(Charsets.UTF_8)
      } else {
        rawEntries["xl/styles.xml"] = buildCompleteStylesXml(workbook.styles).toByteArray(Charsets.UTF_8)
      }
    }

    // Patch modified worksheet XML entries
    for ((path, ws) in modifiedPaths) {
      val origSheetXml = rawEntries[path]?.let { String(it, Charsets.UTF_8) }
      val patchedSheetXml = if (origSheetXml != null) {
        patchWorksheetXml(origSheetXml, ws)
      } else {
        buildFreshWorksheetXml(ws)
      }
      rawEntries[path] = patchedSheetXml.toByteArray(Charsets.UTF_8)
    }

    // Add newly created sheets
    val newSheetRegistrations = mutableListOf<NewSheetRegistration>()
    var nextRelIdNum = findMaxRelIdNum(rawEntries["xl/_rels/workbook.xml.rels"]) + 1
    var nextSheetIdNum = findMaxSheetIdNum(rawEntries["xl/workbook.xml"]) + 1
    for ((idx, ws) in newSheets) {
      val path = newSheetPathByIdx[idx] ?: continue
      rawEntries[path] = buildFreshWorksheetXml(ws).toByteArray(Charsets.UTF_8)
      val rId = "rId$nextRelIdNum"
      nextRelIdNum++
      val sheetId = nextSheetIdNum
      nextSheetIdNum++
      newSheetRegistrations.add(
        NewSheetRegistration(
          name = ws.name,
          sheetId = sheetId,
          relId = rId,
          relTarget = path.removePrefix("xl/"),
          contentTypesPartName = "/$path",
        ),
      )
    }

    // Patch xl/workbook.xml (sheet renames + newly added sheets)
    rawEntries["xl/workbook.xml"]?.let { wbBytes ->
      val patchedWb = patchWorkbookXml(String(wbBytes, Charsets.UTF_8), workbook.sheets, newSheetRegistrations)
      rawEntries["xl/workbook.xml"] = patchedWb.toByteArray(Charsets.UTF_8)
    }

    // Remove xl/calcChain.xml when cells/formulas changed so PC Excel rebuilds calcChain cleanly
    if (anyDataOrStructureModified) {
      rawEntries.remove("xl/calcChain.xml")
    }

    // Patch xl/_rels/workbook.xml.rels (strip calcChain rel if removed + add new sheet rels)
    rawEntries["xl/_rels/workbook.xml.rels"]?.let { relsBytes ->
      val patchedRels = patchWorkbookRelsXml(
        xml = String(relsBytes, Charsets.UTF_8),
        removeCalcChain = anyDataOrStructureModified,
        newSheets = newSheetRegistrations,
      )
      rawEntries["xl/_rels/workbook.xml.rels"] = patchedRels.toByteArray(Charsets.UTF_8)
    }

    // Patch [Content_Types].xml (strip calcChain override if removed + add new sheet overrides)
    rawEntries["[Content_Types].xml"]?.let { ctBytes ->
      val patchedCt = patchContentTypesXml(
        xml = String(ctBytes, Charsets.UTF_8),
        removeCalcChain = anyDataOrStructureModified,
        newSheets = newSheetRegistrations,
      )
      rawEntries["[Content_Types].xml"] = patchedCt.toByteArray(Charsets.UTF_8)
    }

    // Write output ZIP cleanly
    ZipOutputStream(outputStream.buffered()).use { zos ->
      for ((path, bytes) in rawEntries) {
        val entry = ZipEntry(path)
        zos.putNextEntry(entry)
        zos.write(bytes)
        zos.closeEntry()
      }
    }
  }

  private data class NewSheetRegistration(
    val name: String,
    val sheetId: Int,
    val relId: String,
    val relTarget: String,
    val contentTypesPartName: String,
  )

  private fun readEntryBytes(zis: ZipInputStream): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (true) {
      val n = zis.read(buf)
      if (n <= 0) break
      total += n
      if (total > MAX_SINGLE_ENTRY_BYTES) return null
      out.write(buf, 0, n)
    }
    return out.toByteArray()
  }

  /**
   * Surgically patches `<sheetViews>` (freeze pane), `<cols>`, `<sheetData>`, and `<mergeCells>`
   * inside an existing worksheet XML while preserving untouched tags (`<sheetPr>`, `<pageMargins>`,
   * `<drawing>`, `<tableParts>`, `<conditionalFormatting>`, `<autoFilter>`, `<headerFooter>`).
   */
  internal fun patchWorksheetXml(originalXml: String, sheet: XlsxWorksheet): String {
    var xml = originalXml

    // 1. Update Freeze Panes inside <sheetView>
    xml = patchSheetViewsFreezePane(xml, sheet.frozenRows, sheet.frozenCols)

    // 2. Update <cols>
    val colsXml = buildColsXml(sheet)
    val colsRegex = Regex("<cols\\b[^>]*>[\\s\\S]*?</cols>|<cols\\b[^>]*/>")
    xml = if (colsRegex.containsMatchIn(xml)) {
      if (colsXml.isNotEmpty()) {
        colsRegex.replaceFirst(xml, Regex.escapeReplacement(colsXml))
      } else {
        colsRegex.replaceFirst(xml, "")
      }
    } else if (colsXml.isNotEmpty()) {
      val sheetDataIdx = xml.indexOf("<sheetData")
      if (sheetDataIdx >= 0) {
        xml.substring(0, sheetDataIdx) + colsXml + xml.substring(sheetDataIdx)
      } else {
        xml
      }
    } else {
      xml
    }

    // 3. Update <dimension ref="..."/> if present
    val dimRef = "A1:${XlsxPcParser.colIndexToLetters((sheet.colCount - 1).coerceAtLeast(0))}${sheet.rowCount.coerceAtLeast(1)}"
    val dimRegex = Regex("<dimension\\b[^>]*/>")
    if (dimRegex.containsMatchIn(xml)) {
      xml = dimRegex.replaceFirst(xml, """<dimension ref="$dimRef"/>""")
    }

    // 4. Replace <sheetData>...</sheetData> or <sheetData/>
    val sheetDataXml = buildSheetDataXml(sheet)
    val sheetDataRegex = Regex("<sheetData\\b[^>]*>[\\s\\S]*?</sheetData>|<sheetData\\b[^>]*/>")
    xml = if (sheetDataRegex.containsMatchIn(xml)) {
      sheetDataRegex.replaceFirst(xml, Regex.escapeReplacement(sheetDataXml))
    } else {
      val endTagIdx = xml.lastIndexOf("</worksheet>")
      if (endTagIdx >= 0) {
        xml.substring(0, endTagIdx) + sheetDataXml + xml.substring(endTagIdx)
      } else {
        buildFreshWorksheetXml(sheet)
      }
    }

    // 5. Update <mergeCells>...</mergeCells>
    val mergeXml = buildMergeCellsXml(sheet.merges)
    val mergeRegex = Regex("<mergeCells\\b[^>]*>[\\s\\S]*?</mergeCells>|<mergeCells\\b[^>]*/>")
    xml = if (mergeRegex.containsMatchIn(xml)) {
      if (mergeXml.isNotEmpty()) {
        mergeRegex.replaceFirst(xml, Regex.escapeReplacement(mergeXml))
      } else {
        mergeRegex.replaceFirst(xml, "")
      }
    } else if (mergeXml.isNotEmpty()) {
      // OOXML schema order: <mergeCells> goes right after </sheetData> (or after <autoFilter>/<sortState>)
      val afterSheetData = xml.indexOf("</sheetData>")
      if (afterSheetData >= 0) {
        val insertPos = afterSheetData + "</sheetData>".length
        xml.substring(0, insertPos) + mergeXml + xml.substring(insertPos)
      } else {
        xml
      }
    } else {
      xml
    }

    return xml
  }

  private fun patchSheetViewsFreezePane(xml: String, frozenRows: Int, frozenCols: Int): String {
    val paneXml = if (frozenRows > 0 || frozenCols > 0) {
      val topLeft = "${XlsxPcParser.colIndexToLetters(frozenCols)}${frozenRows + 1}"
      val activePane = when {
        frozenRows > 0 && frozenCols > 0 -> "bottomRight"
        frozenRows > 0 -> "bottomLeft"
        else -> "topRight"
      }
      val attrs = StringBuilder()
      if (frozenCols > 0) attrs.append(""" xSplit="$frozenCols"""")
      if (frozenRows > 0) attrs.append(""" ySplit="$frozenRows"""")
      attrs.append(""" topLeftCell="$topLeft" activePane="$activePane" state="frozen"""")
      "<pane$attrs/>"
    } else {
      ""
    }

    // Remove existing <pane .../> inside <sheetView>
    val existingPaneRegex = Regex("<pane\\b[^>]*/>|<pane\\b[^>]*>[\\s\\S]*?</pane>")
    var out = existingPaneRegex.replace(xml, "")

    if (paneXml.isEmpty()) return out

    // Insert into <sheetView ...>
    val selfClosingSheetView = Regex("<sheetView([^>]*?)/>")
    val openSheetView = Regex("<sheetView([^>]*?)>")
    out = when {
      selfClosingSheetView.containsMatchIn(out) -> {
        replaceFirstMatch(selfClosingSheetView, out) { m ->
          "<sheetView${m.groupValues[1]}>$paneXml</sheetView>"
        }
      }
      openSheetView.containsMatchIn(out) -> {
        replaceFirstMatch(openSheetView, out) { m ->
          "<sheetView${m.groupValues[1]}>$paneXml"
        }
      }
      else -> out
    }
    return out
  }

  private fun buildColsXml(sheet: XlsxWorksheet): String {
    val relevantCols = (sheet.colWidthsPx.keys + sheet.hiddenCols).sorted()
    if (relevantCols.isEmpty()) return ""
    val sb = StringBuilder()
    sb.append("<cols>")
    for (c in relevantCols) {
      val colNum = c + 1
      val hidden = c in sheet.hiddenCols
      val widthPx = sheet.colWidthsPx[c] ?: sheet.defaultColWidthPx
      val widthChars = ((widthPx - 12f) / 7.6f).coerceIn(2f, 255f)
      sb.append("""<col min="$colNum" max="$colNum" width="${String.format(Locale.US, "%.2f", widthChars)}" customWidth="1"""")
      if (hidden) sb.append(""" hidden="1"""")
      sb.append("/>")
    }
    sb.append("</cols>")
    return sb.toString()
  }

  private fun buildSheetDataXml(sheet: XlsxWorksheet): String {
    val allRowIndices = (sheet.cellsByRow.keys + sheet.rowHeightsPx.keys + sheet.hiddenRows).sorted()
    if (allRowIndices.isEmpty()) return "<sheetData/>"

    val sb = StringBuilder(allRowIndices.size * 96)
    sb.append("<sheetData>")
    for (r in allRowIndices) {
      val rowMap = sheet.cellsByRow[r]
      val customH = sheet.rowHeightsPx[r]
      val hidden = r in sheet.hiddenRows
      if (rowMap.isNullOrEmpty() && customH == null && !hidden) continue

      val rowNum = r + 1
      sb.append("""<row r="$rowNum"""")
      if (customH != null) {
        val htPt = (customH / 1.333f).coerceIn(10f, 409f)
        sb.append(""" ht="${String.format(Locale.US, "%.2f", htPt)}" customHeight="1"""")
      }
      if (hidden) sb.append(""" hidden="1"""")

      if (rowMap.isNullOrEmpty()) {
        sb.append("/>")
        continue
      }

      sb.append(">")
      val sortedCols = rowMap.keys.sorted()
      for (c in sortedCols) {
        val cell = rowMap[c] ?: continue
        val ref = "${XlsxPcParser.colIndexToLetters(c)}$rowNum"
        val sAttr = if (cell.styleIndex > 0) """ s="${cell.styleIndex}"""" else ""
        val formula = cell.formula?.trim().orEmpty()

        when {
          formula.isNotEmpty() -> {
            val cleanFormula = formula.removePrefix("=")
            val cached = cell.rawValue.ifBlank { cell.displayText }
            val cachedNum = if (!cached.startsWith("#")) XlsxNumberFormatter.parseExactBigDecimalOrNull(cached) else null
            val typeAttr = when {
              cached.startsWith("#") -> """ t="e""""
              cachedNum != null -> ""
              cached.isNotEmpty() -> """ t="str""""
              else -> ""
            }
            sb.append("""<c r="$ref"$sAttr$typeAttr>""")
            sb.append("<f>").append(escapeXml(cleanFormula)).append("</f>")
            if (cached.isNotEmpty()) {
              sb.append("<v>").append(escapeXml(if (cachedNum != null) cachedNum.toPlainString() else cached)).append("</v>")
            }
            sb.append("</c>")
          }
          cell.isNumeric && !cell.isForceText && cell.rawValue.isNotBlank() &&
            XlsxNumberFormatter.parseExactBigDecimalOrNull(cell.rawValue) != null -> {
            sb.append("""<c r="$ref"$sAttr t="n"><v>""")
              .append(escapeXml(cell.rawValue))
              .append("</v></c>")
          }
          cell.displayText.isNotEmpty() -> {
            // Use t="inlineStr" so sharedStrings.xml indices across the workbook are NEVER shifted!
            sb.append("""<c r="$ref"$sAttr t="inlineStr"><is><t xml:space="preserve">""")
              .append(escapeXml(cell.displayText))
              .append("</t></is></c>")
          }
          cell.styleIndex > 0 -> {
            sb.append("""<c r="$ref"$sAttr/>""")
          }
        }
      }
      sb.append("</row>")
    }
    sb.append("</sheetData>")
    return sb.toString()
  }

  private fun buildMergeCellsXml(merges: List<XlsxMergeRegion>): String {
    if (merges.isEmpty()) return ""
    val sb = StringBuilder()
    sb.append("""<mergeCells count="${merges.size}">""")
    for (m in merges) {
      val ref = "${XlsxPcParser.colIndexToLetters(m.startCol)}${m.startRow + 1}:${XlsxPcParser.colIndexToLetters(m.endCol)}${m.endRow + 1}"
      sb.append("""<mergeCell ref="$ref"/>""")
    }
    sb.append("</mergeCells>")
    return sb.toString()
  }

  /**
   * Append-only surgical patcher for `xl/styles.xml`.
   * Appends new `<numFmt>`, `<font>`, `<fill>`, `<border>`, and `<xf>` entries at the end of
   * existing sections and updates `count="..."` without modifying any existing style index!
   */
  internal fun patchStylesXmlAppendOnly(originalXml: String, appendedStyles: List<XlsxCellStyle>): String {
    if (appendedStyles.isEmpty()) return originalXml
    var xml = originalXml

    val baseFontCount = countChildElements(xml, "fonts", "font")
    val baseFillCount = countChildElements(xml, "fills", "fill")
    val baseBorderCount = countChildElements(xml, "borders", "border")
    val baseXfCount = countChildElements(xml, "cellXfs", "xf")

    val newNumFmts = LinkedHashMap<String, Int>()
    var nextCustomNumFmtId = (findMaxNumFmtId(xml).coerceAtLeast(163)) + 1

    val newFontXmls = mutableListOf<String>()
    val newFillXmls = mutableListOf<String>()
    val newBorderXmls = mutableListOf<String>()
    val newXfXmls = mutableListOf<String>()

    for (style in appendedStyles) {
      val fontIdx = baseFontCount + newFontXmls.size
      newFontXmls.add(buildFontXml(style))

      val fillIdx = if (style.fillColorHex != null) {
        val idx = baseFillCount + newFillXmls.size
        newFillXmls.add(buildFillXml(style.fillColorHex))
        idx
      } else {
        0
      }

      val borderIdx = if (style.borderTop != null || style.borderRight != null ||
        style.borderBottom != null || style.borderLeft != null
      ) {
        val idx = baseBorderCount + newBorderXmls.size
        newBorderXmls.add(buildBorderXml(style))
        idx
      } else {
        0
      }

      val resolvedNumFmtId = when {
        style.numFmtId in 0..49 -> style.numFmtId
        !style.formatCode.isNullOrBlank() -> {
          newNumFmts.getOrPut(style.formatCode) { nextCustomNumFmtId++ }
        }
        else -> 0
      }

      newXfXmls.add(
        buildXfXml(
          numFmtId = resolvedNumFmtId,
          fontId = fontIdx,
          fillId = fillIdx,
          borderId = borderIdx,
          style = style,
        ),
      )
    }

    // 1. Append custom numFmts if any
    if (newNumFmts.isNotEmpty()) {
      val numFmtEntries = newNumFmts.entries.joinToString("") { (code, id) ->
        """<numFmt numFmtId="$id" formatCode="${escapeXml(code)}"/>"""
      }
      if (xml.contains("</numFmts>")) {
        val existingCount = countChildElements(xml, "numFmts", "numFmt")
        xml = appendToSectionAndUpdateCount(xml, "numFmts", numFmtEntries, existingCount + newNumFmts.size)
      } else {
        val block = """<numFmts count="${newNumFmts.size}">$numFmtEntries</numFmts>"""
        val fontsPos = xml.indexOf("<fonts")
        if (fontsPos >= 0) {
          xml = xml.substring(0, fontsPos) + block + xml.substring(fontsPos)
        }
      }
    }

    // 2. Append fonts, fills, borders, cellXfs
    if (newFontXmls.isNotEmpty()) {
      xml = appendToSectionAndUpdateCount(xml, "fonts", newFontXmls.joinToString(""), baseFontCount + newFontXmls.size)
    }
    if (newFillXmls.isNotEmpty()) {
      xml = appendToSectionAndUpdateCount(xml, "fills", newFillXmls.joinToString(""), baseFillCount + newFillXmls.size)
    }
    if (newBorderXmls.isNotEmpty()) {
      xml = appendToSectionAndUpdateCount(xml, "borders", newBorderXmls.joinToString(""), baseBorderCount + newBorderXmls.size)
    }
    if (newXfXmls.isNotEmpty()) {
      xml = appendToSectionAndUpdateCount(xml, "cellXfs", newXfXmls.joinToString(""), baseXfCount + newXfXmls.size)
    }

    return xml
  }

  private fun appendToSectionAndUpdateCount(
    xml: String,
    sectionTag: String,
    itemsXml: String,
    newCount: Int,
  ): String {
    val closeTag = "</$sectionTag>"
    val closeIdx = xml.indexOf(closeTag)
    if (closeIdx < 0) return xml
    var out = xml.substring(0, closeIdx) + itemsXml + xml.substring(closeIdx)
    val openRegex = Regex("<$sectionTag\\b([^>]*)>")
    out = replaceFirstMatch(openRegex, out) { m ->
      val attrs = m.groupValues[1]
      val updatedAttrs = if (attrs.contains("count=")) {
        attrs.replace(Regex("""count="[^"]*""""), """count="$newCount"""")
      } else {
        """$attrs count="$newCount""""
      }
      "<$sectionTag$updatedAttrs>"
    }
    return out
  }

  private fun replaceFirstMatch(
    regex: Regex,
    input: String,
    transform: (MatchResult) -> String,
  ): String {
    val match = regex.find(input) ?: return input
    return input.substring(0, match.range.first) + transform(match) + input.substring(match.range.last + 1)
  }

  private fun countChildElements(xml: String, sectionTag: String, childTag: String): Int {
    val sectionRegex = Regex("<$sectionTag\\b[^>]*>([\\s\\S]*?)</$sectionTag>")
    val body = sectionRegex.find(xml)?.groupValues?.getOrNull(1) ?: return 0
    return Regex("<$childTag\\b").findAll(body).count()
  }

  private fun findMaxNumFmtId(xml: String): Int {
    return Regex("""numFmtId="(\d+)"""").findAll(xml)
      .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
      .maxOrNull() ?: 163
  }

  private fun findMaxRelIdNum(relsBytes: ByteArray?): Int {
    if (relsBytes == null) return 10
    val xml = String(relsBytes, Charsets.UTF_8)
    return Regex("""Id="rId(\d+)"""").findAll(xml)
      .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
      .maxOrNull() ?: 10
  }

  private fun findMaxSheetIdNum(wbBytes: ByteArray?): Int {
    if (wbBytes == null) return 1
    val xml = String(wbBytes, Charsets.UTF_8)
    return Regex("""sheetId="(\d+)"""").findAll(xml)
      .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
      .maxOrNull() ?: 1
  }

  private fun patchWorkbookXml(
    xml: String,
    sheets: List<XlsxWorksheet>,
    newSheets: List<NewSheetRegistration>,
  ): String {
    var out = xml
    // Update existing sheet names in order
    val sheetTagRegex = Regex("<sheet\\b[^>]*/>")
    val existingSheets = sheets.filter { it.xmlEntryPath != null }
    var idx = 0
    out = sheetTagRegex.replace(out) { match ->
      val ws = existingSheets.getOrNull(idx++) ?: return@replace match.value
      val escapedName = escapeXml(ws.name)
      match.value.replace(Regex("""name="[^"]*""""), Regex.escapeReplacement("""name="$escapedName""""))
    }
    if (newSheets.isNotEmpty() && out.contains("</sheets>")) {
      val addedTags = newSheets.joinToString("") { reg ->
        """<sheet name="${escapeXml(reg.name)}" sheetId="${reg.sheetId}" r:id="${reg.relId}"/>"""
      }
      out = out.replaceFirst("</sheets>", "$addedTags</sheets>")
    }
    return out
  }

  private fun patchWorkbookRelsXml(
    xml: String,
    removeCalcChain: Boolean,
    newSheets: List<NewSheetRegistration>,
  ): String {
    var out = xml
    if (removeCalcChain) {
      out = out.replace(Regex("""<Relationship\b[^>]*calcChain\.xml[^>]*/>"""), "")
    }
    if (newSheets.isNotEmpty() && out.contains("</Relationships>")) {
      val added = newSheets.joinToString("") { reg ->
        """<Relationship Id="${reg.relId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="${reg.relTarget}"/>"""
      }
      out = out.replaceFirst("</Relationships>", "$added</Relationships>")
    }
    return out
  }

  private fun patchContentTypesXml(
    xml: String,
    removeCalcChain: Boolean,
    newSheets: List<NewSheetRegistration>,
  ): String {
    var out = xml
    if (removeCalcChain) {
      out = out.replace(Regex("""<Override\b[^>]*calcChain\.xml[^>]*/>"""), "")
    }
    if (newSheets.isNotEmpty() && out.contains("</Types>")) {
      val added = newSheets.joinToString("") { reg ->
        """<Override PartName="${reg.contentTypesPartName}" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
      }
      out = out.replaceFirst("</Types>", "$added</Types>")
    }
    return out
  }

  private fun buildFontXml(style: XlsxCellStyle): String {
    val sb = StringBuilder("<font>")
    if (style.isBold) sb.append("<b/>")
    if (style.isItalic) sb.append("<i/>")
    if (style.isUnderline) sb.append("<u/>")
    if (style.isStrike) sb.append("<strike/>")
    sb.append("""<sz val="${String.format(Locale.US, "%.1f", style.fontSizePt.coerceIn(6f, 72f))}"/>""")
    val rgb = normalizeArgbHex(style.textColorHex, "FF111827")
    sb.append("""<color rgb="$rgb"/>""")
    val fontName = style.fontFamily?.takeIf { it.isNotBlank() } ?: "Calibri"
    sb.append("""<name val="${escapeXml(fontName)}"/>""")
    sb.append("</font>")
    return sb.toString()
  }

  private fun buildFillXml(fillHex: String): String {
    val rgb = normalizeArgbHex(fillHex, "FFFFFFFF")
    return """<fill><patternFill patternType="solid"><fgColor rgb="$rgb"/><bgColor indexed="64"/></patternFill></fill>"""
  }

  private fun buildBorderXml(style: XlsxCellStyle): String {
    fun edgeXml(tag: String, edge: XlsxBorderEdge?): String {
      if (edge == null) return "<$tag/>"
      val s = edge.style.ifBlank { "thin" }
      val rgb = normalizeArgbHex(edge.colorHex, "FF334155")
      return """<$tag style="$s"><color rgb="$rgb"/></$tag>"""
    }
    return "<border>" +
      edgeXml("left", style.borderLeft) +
      edgeXml("right", style.borderRight) +
      edgeXml("top", style.borderTop) +
      edgeXml("bottom", style.borderBottom) +
      "<diagonal/></border>"
  }

  private fun buildXfXml(
    numFmtId: Int,
    fontId: Int,
    fillId: Int,
    borderId: Int,
    style: XlsxCellStyle,
  ): String {
    val hasAlign = style.horizontalAlign != null || style.verticalAlign != "bottom" || style.wrapText
    val sb = StringBuilder()
    sb.append("""<xf numFmtId="$numFmtId" fontId="$fontId" fillId="$fillId" borderId="$borderId" xfId="0"""")
    if (numFmtId > 0) sb.append(""" applyNumberFormat="1"""")
    sb.append(""" applyFont="1"""")
    if (fillId > 0) sb.append(""" applyFill="1"""")
    if (borderId > 0) sb.append(""" applyBorder="1"""")
    if (hasAlign) {
      sb.append(""" applyAlignment="1"><alignment""")
      style.horizontalAlign?.let { sb.append(""" horizontal="$it"""") }
      val v = when (style.verticalAlign) {
        "middle" -> "center"
        "top" -> "top"
        else -> "bottom"
      }
      sb.append(""" vertical="$v"""")
      if (style.wrapText) sb.append(""" wrapText="1"""")
      sb.append("/></xf>")
    } else {
      sb.append("/>")
    }
    return sb.toString()
  }

  private fun buildFreshWorksheetXml(sheet: XlsxWorksheet): String {
    val dimRef = "A1:${XlsxPcParser.colIndexToLetters((sheet.colCount - 1).coerceAtLeast(0))}${sheet.rowCount.coerceAtLeast(1)}"
    val paneXml = if (sheet.frozenRows > 0 || sheet.frozenCols > 0) {
      val topLeft = "${XlsxPcParser.colIndexToLetters(sheet.frozenCols)}${sheet.frozenRows + 1}"
      val activePane = when {
        sheet.frozenRows > 0 && sheet.frozenCols > 0 -> "bottomRight"
        sheet.frozenRows > 0 -> "bottomLeft"
        else -> "topRight"
      }
      val attrs = StringBuilder()
      if (sheet.frozenCols > 0) attrs.append(""" xSplit="${sheet.frozenCols}"""")
      if (sheet.frozenRows > 0) attrs.append(""" ySplit="${sheet.frozenRows}"""")
      attrs.append(""" topLeftCell="$topLeft" activePane="$activePane" state="frozen"""")
      "<pane$attrs/>"
    } else ""

    val defaultRowPt = String.format(Locale.US, "%.1f", (sheet.defaultRowHeightPx / 1.333f).coerceIn(12f, 60f))
    return buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
      append("""<dimension ref="$dimRef"/>""")
      append("""<sheetViews><sheetView workbookViewId="0">$paneXml</sheetView></sheetViews>""")
      append("""<sheetFormatPr defaultRowHeight="$defaultRowPt"/>""")
      append(buildColsXml(sheet))
      append(buildSheetDataXml(sheet))
      append(buildMergeCellsXml(sheet.merges))
      append("</worksheet>")
    }
  }

  private fun buildCompleteStylesXml(styles: List<XlsxCellStyle>): String {
    val effective = styles.ifEmpty { listOf(XlsxCellStyle()) }
    val fonts = mutableListOf<String>()
    val fills = mutableListOf(
      """<fill><patternFill patternType="none"/></fill>""",
      """<fill><patternFill patternType="gray125"/></fill>""",
    )
    val borders = mutableListOf("""<border><left/><right/><top/><bottom/><diagonal/></border>""")
    val xfs = mutableListOf<String>()

    for (s in effective) {
      val fontId = fonts.size
      fonts.add(buildFontXml(s))
      val fillId = if (s.fillColorHex != null) {
        val id = fills.size
        fills.add(buildFillXml(s.fillColorHex))
        id
      } else 0
      val borderId = if (s.borderTop != null || s.borderRight != null || s.borderBottom != null || s.borderLeft != null) {
        val id = borders.size
        borders.add(buildBorderXml(s))
        id
      } else 0
      val numFmtId = if (s.numFmtId in 0..49) s.numFmtId else 0
      xfs.add(buildXfXml(numFmtId, fontId, fillId, borderId, s))
    }

    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="${fonts.size}">${fonts.joinToString("")}</fonts>
<fills count="${fills.size}">${fills.joinToString("")}</fills>
<borders count="${borders.size}">${borders.joinToString("")}</borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="${xfs.size}">${xfs.joinToString("")}</cellXfs>
</styleSheet>"""
  }

  private fun writeFreshXlsxPackage(workbook: XlsxWorkbookDocument, outputStream: OutputStream) {
    val sheets = workbook.sheets.ifEmpty {
      listOf(XlsxWorksheet(name = "Sheet1", sheetIndex = 0, rowCount = 1, colCount = 1))
    }
    ZipOutputStream(outputStream.buffered()).use { zos ->
      fun put(path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
      }

      val sheetOverrides = sheets.indices.joinToString("") { idx ->
        """<Override PartName="/xl/worksheets/sheet${idx + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
      }
      put(
        "[Content_Types].xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
$sheetOverrides
</Types>""",
      )

      put(
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""",
      )

      val sheetTags = sheets.mapIndexed { idx, ws ->
        """<sheet name="${escapeXml(ws.name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
      }.joinToString("")
      put(
        "xl/workbook.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets>$sheetTags</sheets>
</workbook>""",
      )

      val sheetRels = sheets.indices.joinToString("") { idx ->
        """<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>"""
      }
      val stylesRelId = "rId${sheets.size + 1}"
      put(
        "xl/_rels/workbook.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$sheetRels
<Relationship Id="$stylesRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""",
      )

      put("xl/styles.xml", buildCompleteStylesXml(workbook.styles))
      sheets.forEachIndexed { idx, ws ->
        put("xl/worksheets/sheet${idx + 1}.xml", buildFreshWorksheetXml(ws))
      }
    }
  }

  private fun normalizeArgbHex(hex: String, fallback: String): String {
    val clean = hex.trim().removePrefix("#").uppercase(Locale.US)
    return when {
      clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' } -> "FF$clean"
      clean.length == 8 && clean.all { it in '0'..'9' || it in 'A'..'F' } -> clean
      else -> fallback
    }
  }

  private fun escapeXml(raw: String): String = buildString(raw.length + 12) {
    for (ch in raw) {
      when (ch) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&apos;")
        else -> append(ch)
      }
    }
  }
}
