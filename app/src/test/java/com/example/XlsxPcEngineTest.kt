package com.example

import com.example.data.remote.DriveExcelDownloader
import com.example.data.util.XlsxCell
import com.example.data.util.XlsxCellStyle
import com.example.data.util.XlsxNumberFormatter
import com.example.data.util.XlsxParseResult
import com.example.data.util.XlsxPcHtmlRenderer
import com.example.data.util.XlsxPcParser
import com.example.data.util.XlsxWorkbookDocument
import com.example.data.util.XlsxWorksheet
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.Reader
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

class XlsxPcEngineTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var prevProvider: () -> XmlPullParser

  @Before
  fun setUp() {
    prevProvider = XlsxPcParser.pullParserProvider
    XlsxPcParser.pullParserProvider = { XlsxJvmDomXmlPullParser() }
  }

  @After
  fun tearDown() {
    XlsxPcParser.pullParserProvider = prevProvider
  }

  @Test
  fun formatsExcelDatesPercentagesAndThousandSeparatorsAccurately() {
    // 1900 Excel serial 46357 -> 01/12/2026
    assertEquals("01/12/2026", XlsxNumberFormatter.formatNumericCell("46357", numFmtId = 14, customFormatCode = null))
    assertEquals("01/12/2026 12:00", XlsxNumberFormatter.formatNumericCell("46357.5", numFmtId = 22, customFormatCode = null))
    assertEquals("12.5%", XlsxNumberFormatter.formatNumericCell("0.125", numFmtId = 165, customFormatCode = "0.0%"))
    assertEquals("1,250,000", XlsxNumberFormatter.formatNumericCell("1250000", numFmtId = 3, customFormatCode = "#,##0"))
    assertEquals("(4,500.50)", XlsxNumberFormatter.formatNumericCell("-4500.5", numFmtId = 39, customFormatCode = "#,##0.00;(#,##0.00)"))
  }

  @Test
  fun parsesCompleteOoxmlWorkbookWithVietnameseRichTextStylesMergesFreezeAndFormulas() {
    val xlsxFile = tempFolder.newFile("bang_diem_pc.xlsx")
    val zipBytes = buildZip(
      mapOf(
        "xl/workbook.xml" to """
          <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <workbookPr date1904="0"/>
            <sheets>
              <sheet name="Bảng điểm" sheetId="1" r:id="rId1"/>
              <sheet name="Tổng hợp" sheetId="2" r:id="rId2"/>
            </sheets>
          </workbook>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/_rels/workbook.xml.rels" to """
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
            <Relationship Id="rId2" Target="worksheets/sheet2.xml"/>
          </Relationships>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/theme/theme1.xml" to """
          <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <a:themeElements>
              <a:clrScheme name="EduExcel">
                <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
                <a:dk1><a:srgbClr val="111827"/></a:dk1>
                <a:lt2><a:srgbClr val="F3F4F6"/></a:lt2>
                <a:dk2><a:srgbClr val="1F2937"/></a:dk2>
                <a:accent1><a:srgbClr val="185C37"/></a:accent1>
              </a:clrScheme>
            </a:themeElements>
          </a:theme>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/sharedStrings.xml" to """
          <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="3" uniqueCount="3">
            <si><t>BẢNG ĐIỂM HỌC KỲ I &lt;2026&gt;</t></si>
            <si>
              <r><t>Nguyễn </t></r>
              <r><rPr><b/></rPr><t>Thị Hương</t></r>
              <rPh sb="0" eb="1"><t>IGNORED</t></rPh>
            </si>
            <si><t>Đạt yêu cầu</t></si>
          </sst>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/styles.xml" to """
          <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <numFmts count="1">
              <numFmt numFmtId="165" formatCode="0.0%"/>
            </numFmts>
            <fonts count="2">
              <font><sz val="11"/><name val="Calibri"/><color rgb="FF111827"/></font>
              <font><b/><sz val="13"/><name val="Arial"/><color rgb="FFFFFFFF"/></font>
            </fonts>
            <fills count="3">
              <fill><patternFill patternType="none"/></fill>
              <fill><patternFill patternType="gray125"/></fill>
              <fill><patternFill patternType="solid"><fgColor theme="4" tint="0.0"/></patternFill></fill>
            </fills>
            <borders count="2">
              <border><left/><right/><top/><bottom/></border>
              <border>
                <left style="thin"><color rgb="FF374151"/></left>
                <right style="thin"><color rgb="FF374151"/></right>
                <top style="medium"><color rgb="FF185C37"/></top>
                <bottom style="thin"><color rgb="FF374151"/></bottom>
              </border>
            </borders>
            <cellXfs count="5">
              <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
              <xf numFmtId="0" fontId="1" fillId="2" borderId="1">
                <alignment horizontal="center" vertical="center" wrapText="1"/>
              </xf>
              <xf numFmtId="14" fontId="0" fillId="0" borderId="1"/>
              <xf numFmtId="165" fontId="0" fillId="0" borderId="1"/>
              <xf numFmtId="3" fontId="0" fillId="0" borderId="1"/>
            </cellXfs>
          </styleSheet>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/worksheets/sheet1.xml" to """
          <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <sheetViews>
              <sheetView tabSelected="1" workbookViewId="0">
                <pane xSplit="1" ySplit="1" topLeftCell="B2" activePane="bottomRight" state="frozen"/>
              </sheetView>
            </sheetViews>
            <cols>
              <col min="1" max="1" width="24" customWidth="1"/>
              <col min="2" max="4" width="14" customWidth="1"/>
            </cols>
            <sheetData>
              <row r="1" ht="30" customHeight="1">
                <c r="A1" t="s" s="1"><v>0</v></c>
              </row>
              <row r="2" ht="22">
                <c r="A2" t="s"><v>1</v></c>
                <c r="B2" s="2"><v>46357</v></c>
                <c r="C2" s="3"><v>0.875</v></c>
                <c r="D2" s="4"><f>SUM(B3:B4)</f><v>1500000</v></c>
              </row>
            </sheetData>
            <mergeCells count="1">
              <mergeCell ref="A1:D1"/>
            </mergeCells>
          </worksheet>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/worksheets/sheet2.xml" to """
          <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <sheetData>
              <row r="1">
                <c r="A1" t="s"><v>2</v></c>
              </row>
            </sheetData>
          </worksheet>
        """.trimIndent().toByteArray(Charsets.UTF_8),
      )
    )
    xlsxFile.writeBytes(zipBytes)

    val result = XlsxPcParser.parseXlsxFile(xlsxFile, "bang_diem_pc.xlsx")
    assertTrue("Expected Success but got $result", result is XlsxParseResult.Success)
    val wb = (result as XlsxParseResult.Success).workbook

    // Sheet names & exact order from workbook.xml
    assertEquals(listOf("Bảng điểm", "Tổng hợp"), wb.sheets.map { it.name })

    val sheet1 = wb.sheets[0]
    assertEquals(1, sheet1.frozenRows)
    assertEquals(1, sheet1.frozenCols)
    assertEquals(1, sheet1.merges.size)
    assertEquals(4, sheet1.merges.first().colSpan)
    assertNotNull(sheet1.colWidthsPx[0])
    assertTrue((sheet1.colWidthsPx[0] ?: 0) > (sheet1.colWidthsPx[1] ?: 0))
    assertEquals(40, sheet1.rowHeightsPx[0]) // 30pt * 1.333 = 40px

    // Rich Vietnamese text without phonetic duplication
    assertEquals("BẢNG ĐIỂM HỌC KỲ I <2026>", sheet1.cellsByRow[0]?.get(0)?.displayText)
    assertEquals("Nguyễn Thị Hương", sheet1.cellsByRow[1]?.get(0)?.displayText)
    // Date, percentage, thousand-separator + preserved formula
    assertEquals("01/12/2026", sheet1.cellsByRow[1]?.get(1)?.displayText)
    assertEquals("87.5%", sheet1.cellsByRow[1]?.get(2)?.displayText)
    val formulaCell = sheet1.cellsByRow[1]?.get(3)
    assertNotNull(formulaCell)
    assertEquals("1,500,000", formulaCell!!.displayText)
    assertEquals("=SUM(B3:B4)", formulaCell.formula)

    // Style #1 resolves theme4 accent1 (#185C37), bold white text, wrapText, borders
    val headerStyle = wb.styles[1]
    assertTrue(headerStyle.isBold)
    assertTrue(headerStyle.wrapText)
    assertEquals("#185C37", headerStyle.fillColorHex)
    assertEquals("#FFFFFF", headerStyle.textColorHex)
    assertEquals("center", headerStyle.horizontalAlign)
    assertNotNull(headerStyle.borderTop)

    // Offline HTML rendering checks (zero CDN, sticky freeze panes, colspan, escaped HTML, data-f)
    val html = XlsxPcHtmlRenderer.renderWorksheetHtml(wb, sheet1, visibleRowLimit = sheet1.rowCount, isDarkTheme = false)
    assertTrue(html.contains("colspan=\"4\""))
    assertTrue(html.contains("BẢNG ĐIỂM HỌC KỲ I &lt;2026&gt;"))
    assertTrue(html.contains("data-f=\"=SUM(B3:B4)\""))
    assertTrue(html.contains("freeze-bottom"))
    assertTrue(html.contains("freeze-right"))
    assertFalse("Must not load any external HTTP URLs", html.contains("http://"))
    assertFalse("Must not load any external HTTPS CDN URLs", html.contains("https://"))
  }

  @Test
  fun largeSheetRendersIn500RowProgressiveBatches() {
    val totalRows = 2350
    val cellsByRow = HashMap<Int, Map<Int, XlsxCell>>()
    cellsByRow[0] = mapOf(0 to XlsxCell(0, 0, "A1", "Tiêu đề"))
    cellsByRow[totalRows - 1] = mapOf(0 to XlsxCell(totalRows - 1, 0, "A2350", "Dòng cuối"))

    val largeSheet = XlsxWorksheet(
      name = "Dữ liệu lớn",
      sheetIndex = 0,
      rowCount = totalRows,
      colCount = 3,
      cellsByRow = cellsByRow,
    )
    val wb = XlsxWorkbookDocument("large.xlsx", listOf(largeSheet), listOf(XlsxCellStyle()))

    val initialRows = XlsxPcHtmlRenderer.initialVisibleRowsFor(largeSheet)
    assertEquals(XlsxPcHtmlRenderer.ROW_CHUNK_SIZE, initialRows)

    val html = XlsxPcHtmlRenderer.renderWorksheetHtml(wb, largeSheet, visibleRowLimit = initialRows)
    assertTrue(html.contains("id=\"load-more-btn\""))
    assertTrue(html.contains("Tải thêm 500 dòng"))
    assertFalse("Row 2350 must not be rendered in initial 500-row batch", html.contains("Dòng cuối"))
  }

  @Test
  fun rejectsLegacyXlsAndGoogleDriveHtmlErrorPagesSafely() {
    val legacyXls = tempFolder.newFile("ke_hoach_cu.xls")
    legacyXls.writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte()))
    val xlsResult = XlsxPcParser.parseXlsxFile(legacyXls, "ke_hoach_cu.xls")
    assertTrue(xlsResult is XlsxParseResult.LegacyXls)

    val htmlPage = tempFolder.newFile("drive_login_redirect.xlsx")
    htmlPage.writeText("<!DOCTYPE html><html><head><title>Google Drive - Virus scan warning</title></head><body>Sign in</body></html>")
    val htmlResult = XlsxPcParser.parseXlsxFile(htmlPage, "drive_login_redirect.xlsx")
    assertTrue(htmlResult is XlsxParseResult.InvalidOrHtml)
    assertTrue((htmlResult as XlsxParseResult.InvalidOrHtml).looksLikeHtml)

    val badBytes = tempFolder.newFile("corrupt.xlsx")
    badBytes.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04))
    val badResult = XlsxPcParser.parseXlsxFile(badBytes, "corrupt.xlsx")
    assertTrue(badResult is XlsxParseResult.InvalidOrHtml)
    assertFalse((badResult as XlsxParseResult.InvalidOrHtml).looksLikeHtml)
  }

  @Test
  fun extractsGoogleSheetsAndDriveFileIdsAndCleansStaleCache() {
    assertEquals(
      "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
      DriveExcelDownloader.extractFileId("https://docs.google.com/spreadsheets/d/1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms/edit?gid=0#gid=0")
    )
    assertEquals(
      "1a2B3c4D5e6F7g8H9i0J_kLmNoPqRsTuV",
      DriveExcelDownloader.extractFileId("https://drive.google.com/file/d/1a2B3c4D5e6F7g8H9i0J_kLmNoPqRsTuV/view?usp=sharing")
    )
    assertEquals(
      "9z8Y7x6W5v4U3t2S1r0Q",
      DriveExcelDownloader.extractFileId("https://drive.google.com/open?id=9z8Y7x6W5v4U3t2S1r0Q")
    )

    val appCache = tempFolder.newFolder("cache_root")
    val driveDir = DriveExcelDownloader.cacheDirFor(appCache)
    val oldFile = File(driveDir, "drive_old.xlsx").apply {
      writeText("stale")
      setLastModified(System.currentTimeMillis() - 48L * 60L * 60L * 1000L)
    }
    val freshFile = File(driveDir, "drive_fresh.xlsx").apply {
      writeText("fresh")
    }

    DriveExcelDownloader.cleanupStaleCache(appCache, maxAgeMillis = 24L * 60L * 60L * 1000L)
    assertFalse("Stale file should be cleaned up", oldFile.exists())
    assertTrue("Fresh file should remain", freshFile.exists())
  }

  private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      for ((name, data) in entries) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(data)
        zos.closeEntry()
      }
    }
    return baos.toByteArray()
  }
}

private class XlsxJvmDomXmlPullParser : XmlPullParser {
  private data class Event(
    val type: Int,
    val depth: Int,
    val name: String? = null,
    val text: String? = null,
    val attrs: List<Pair<String, String>> = emptyList(),
  )

  private val events = mutableListOf<Event>()
  private var pos = 0

  override fun setInput(inputStream: InputStream?, inputEncoding: String?) {
    events.clear()
    pos = 0
    events.add(Event(XmlPullParser.START_DOCUMENT, 0))
    if (inputStream != null) {
      val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
      val doc = factory.newDocumentBuilder().parse(inputStream)
      emitNode(doc.documentElement, 1)
    }
    events.add(Event(XmlPullParser.END_DOCUMENT, 0))
  }

  private fun emitNode(node: Node, depth: Int) {
    when (node.nodeType) {
      Node.ELEMENT_NODE -> {
        val el = node as Element
        val attrs = mutableListOf<Pair<String, String>>()
        val nnm = el.attributes
        for (i in 0 until nnm.length) {
          val a = nnm.item(i)
          attrs.add(a.nodeName to a.nodeValue)
        }
        events.add(Event(XmlPullParser.START_TAG, depth, name = el.tagName, attrs = attrs))
        val children = el.childNodes
        for (i in 0 until children.length) {
          emitNode(children.item(i), depth + 1)
        }
        events.add(Event(XmlPullParser.END_TAG, depth, name = el.tagName))
      }
      Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
        events.add(Event(XmlPullParser.TEXT, depth, text = node.nodeValue))
      }
    }
  }

  private fun cur(): Event = events[pos.coerceIn(0, events.lastIndex)]
  override fun getEventType(): Int = cur().type
  override fun next(): Int {
    if (pos < events.lastIndex) pos++
    return cur().type
  }
  override fun nextText(): String {
    val sb = StringBuilder()
    while (next() == XmlPullParser.TEXT) {
      sb.append(cur().text.orEmpty())
    }
    return sb.toString()
  }
  override fun getDepth(): Int = cur().depth
  override fun getName(): String? = cur().name
  override fun getText(): String? = cur().text
  override fun getAttributeCount(): Int = cur().attrs.size
  override fun getAttributeName(index: Int): String = cur().attrs[index].first
  override fun getAttributeValue(index: Int): String = cur().attrs[index].second
  override fun getAttributeValue(namespace: String?, name: String?): String? =
    cur().attrs.firstOrNull { it.first == name }?.second

  override fun setFeature(name: String?, state: Boolean) = Unit
  override fun getFeature(name: String?): Boolean = false
  override fun setProperty(name: String?, value: Any?) = Unit
  override fun getProperty(name: String?): Any? = null
  override fun setInput(`in`: Reader?) = Unit
  override fun getInputEncoding(): String? = "UTF-8"
  override fun defineEntityReplacementText(entityName: String?, replacementText: String?) = Unit
  override fun getNamespaceCount(depth: Int): Int = 0
  override fun getNamespacePrefix(pos: Int): String? = null
  override fun getNamespaceUri(pos: Int): String? = null
  override fun getNamespace(prefix: String?): String? = null
  override fun getPositionDescription(): String = "pos=$pos"
  override fun getLineNumber(): Int = -1
  override fun getColumnNumber(): Int = -1
  override fun isWhitespace(): Boolean = cur().text?.isBlank() == true
  override fun getTextCharacters(holderForStartAndLength: IntArray?): CharArray = cur().text?.toCharArray() ?: CharArray(0)
  override fun getNamespace(): String = ""
  override fun getPrefix(): String? = null
  override fun isEmptyElementTag(): Boolean = false
  override fun getAttributeNamespace(index: Int): String = ""
  override fun getAttributePrefix(index: Int): String? = null
  override fun getAttributeType(index: Int): String = "CDATA"
  override fun isAttributeDefault(index: Int): Boolean = false
  override fun nextToken(): Int = next()
  override fun require(type: Int, namespace: String?, name: String?) = Unit
  override fun nextTag(): Int = next()
}
