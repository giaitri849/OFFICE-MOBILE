package com.example

import com.example.data.remote.DriveExcelDownloader
import com.example.data.util.XlsxBorderPreset
import com.example.data.util.XlsxCell
import com.example.data.util.XlsxCellStyle
import com.example.data.util.XlsxClearMode
import com.example.data.util.XlsxDataOps
import com.example.data.util.XlsxEditEngine
import com.example.data.util.XlsxFileSaver
import com.example.data.util.XlsxFilterCondition
import com.example.data.util.XlsxNumberFormatter
import com.example.data.util.XlsxParseResult
import com.example.data.util.XlsxPcHtmlRenderer
import com.example.data.util.XlsxPcParser
import com.example.data.util.XlsxRange
import com.example.data.util.XlsxSurgicalWriter
import com.example.data.util.XlsxWorkSessionManager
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
import java.io.FileInputStream
import java.io.InputStream
import java.io.Reader
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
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
    assertEquals("readonly_excel_cache", driveDir.name)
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

  @Test
  fun preservesExactBigDecimalNumbersLeadingZerosCachedFormulasAnd1904Dates() {
    // General format must NEVER use scientific drift (1.23E+11) or truncate decimals
    assertEquals("123456789012", XlsxNumberFormatter.formatNumericCell("123456789012", numFmtId = 0, customFormatCode = null))
    assertEquals("3.14159265", XlsxNumberFormatter.formatNumericCell("3.14159265", numFmtId = 0, customFormatCode = null))
    assertEquals("1250.5", XlsxNumberFormatter.formatNumericCell("1250.500", numFmtId = 0, customFormatCode = null))
    // 1900 Excel leap year bug (serial 60 = 29/02/1900, serial 61 = 01/03/1900)
    assertEquals("29/02/1900", XlsxNumberFormatter.formatNumericCell("60", numFmtId = 14, customFormatCode = null, isDate1904 = false))
    assertEquals("01/03/1900", XlsxNumberFormatter.formatNumericCell("61", numFmtId = 14, customFormatCode = null, isDate1904 = false))
    // 1904 Mac Excel date system (serial 0 = 01/01/1904)
    assertEquals("01/01/1904", XlsxNumberFormatter.formatNumericCell("0", numFmtId = 14, customFormatCode = null, isDate1904 = true))

    val xlsxFile = tempFolder.newFile("exact_readonly_data.xlsx")
    val zipBytes = buildZip(
      mapOf(
        "xl/workbook.xml" to """
          <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <sheets>
              <sheet name="HoSo" sheetId="1" r:id="rId1"/>
            </sheets>
          </workbook>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/_rels/workbook.xml.rels" to """
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
          </Relationships>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/sharedStrings.xml" to """
          <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="2" uniqueCount="2">
            <si><t>001092001234</t></si>
            <si><t>0987654321</t></si>
          </sst>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/worksheets/sheet1.xml" to """
          <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <sheetData>
              <row r="1">
                <c r="A1" t="s"><v>0</v></c>
                <c r="B1" t="s"><v>1</v></c>
                <c r="C1" t="inlineStr"><is><t>00045</t></is></c>
                <c r="D1"><v>123456789012</v></c>
                <c r="E1"><f>VLOOKUP(A1,Sheet2!A:B,2,FALSE)</f><v>987654321</v></c>
              </row>
            </sheetData>
          </worksheet>
        """.trimIndent().toByteArray(Charsets.UTF_8),
      )
    )
    xlsxFile.writeBytes(zipBytes)

    val parsed = XlsxPcParser.parseXlsxFile(xlsxFile, "exact_readonly_data.xlsx") as XlsxParseResult.Success
    val sheet = parsed.workbook.sheets.first()
    // Leading zeros strictly preserved
    assertEquals("001092001234", sheet.cellsByRow[0]?.get(0)?.displayText)
    assertEquals("0987654321", sheet.cellsByRow[0]?.get(1)?.displayText)
    assertEquals("00045", sheet.cellsByRow[0]?.get(2)?.displayText)
    // Large integer preserved without scientific notation
    assertEquals("123456789012", sheet.cellsByRow[0]?.get(3)?.displayText)
    // Formula cell shows exact cached <v> value without re-evaluating
    assertEquals("987654321", sheet.cellsByRow[0]?.get(4)?.displayText)
    assertEquals("=VLOOKUP(A1,Sheet2!A:B,2,FALSE)", sheet.cellsByRow[0]?.get(4)?.formula)
  }

  @Test
  fun unfrozenSheetEmitsZeroPositionStickyAndStrictReadOnlyAttributes() {
    val xlsxFile = tempFolder.newFile("unfrozen_split_only.xlsx")
    val zipBytes = buildZip(
      mapOf(
        "xl/workbook.xml" to """
          <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <sheets>
              <sheet name="NoFreeze" sheetId="1" r:id="rId1"/>
            </sheets>
          </workbook>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/_rels/workbook.xml.rels" to """
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
          </Relationships>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/styles.xml" to """
          <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>
            <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
            <borders count="2">
              <border><left/><right/><top/><bottom/></border>
              <border>
                <left style="thin"><color rgb="FF000000"/></left>
                <right style="medium"><color rgb="FF112233"/></right>
                <top style="thin"><color rgb="FF000000"/></top>
                <bottom style="double"><color rgb="FF445566"/></bottom>
              </border>
            </borders>
            <cellXfs count="2">
              <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
              <xf numFmtId="0" fontId="0" fillId="0" borderId="1"/>
            </cellXfs>
          </styleSheet>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "xl/worksheets/sheet1.xml" to """
          <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <sheetViews>
              <sheetView workbookViewId="0">
                <pane xSplit="2" ySplit="2" state="split"/>
              </sheetView>
            </sheetViews>
            <sheetData>
              <row r="1">
                <c r="A1" t="inlineStr" s="0"><is><t>Gộp ô</t></is></c>
                <c r="B1" s="1"/>
              </row>
              <row r="2">
                <c r="A2" t="inlineStr"><is><t>Bình thường</t></is></c>
              </row>
            </sheetData>
            <mergeCells count="1"><mergeCell ref="A1:B1"/></mergeCells>
          </worksheet>
        """.trimIndent().toByteArray(Charsets.UTF_8),
      )
    )
    xlsxFile.writeBytes(zipBytes)

    val parsed = XlsxPcParser.parseXlsxFile(xlsxFile, "unfrozen_split_only.xlsx") as XlsxParseResult.Success
    val sheet = parsed.workbook.sheets.first()

    // state="split" (not frozen) MUST produce 0 frozen rows and 0 frozen cols
    assertEquals(0, sheet.frozenRows)
    assertEquals(0, sheet.frozenCols)

    val html = XlsxPcHtmlRenderer.renderWorksheetHtml(parsed.workbook, sheet, visibleRowLimit = sheet.rowCount)
    assertFalse("Unfrozen sheet MUST NOT contain position: sticky anywhere", html.contains("position: sticky"))
    assertFalse("Unfrozen sheet MUST NOT contain position:sticky anywhere", html.contains("position:sticky"))
    assertTrue("Must enforce fixed table layout", html.contains("table-layout: fixed"))
    assertTrue("Must enforce max-content table width", html.contains("width: max-content"))
    assertTrue("Must enforce strict read-only contenteditable=false", html.contains("contenteditable=\"false\""))
    // Merged cell A1:B1 inherits right & bottom border from slave B1 (borderId=1)
    assertTrue("Merged cell must inherit right outer border from slave cell", html.contains("border-right:2px solid #112233"))
    assertTrue("Merged cell must inherit bottom outer border from slave cell", html.contains("border-bottom:3px double #445566"))
  }

  @Test
  fun editEnginePreservesLeadingZerosEvaluatesLiveFormulasAndShiftsRowsCols() {
    var wb = XlsxWorkbookDocument(
      title = "edit_test.xlsx",
      sheets = listOf(XlsxWorksheet(name = "BangTinh", sheetIndex = 0, rowCount = 10, colCount = 6)),
      styles = listOf(XlsxCellStyle()),
    )

    // Leading zeros protection: phone, CCCD, apostrophe prefix
    wb = XlsxEditEngine.editCell(wb, 0, 0, 0, "0912345678")
    wb = XlsxEditEngine.editCell(wb, 0, 0, 1, "089091001234")
    wb = XlsxEditEngine.editCell(wb, 0, 0, 2, "'00042")
    assertEquals("0912345678", wb.sheets[0].cellsByRow[0]?.get(0)?.displayText)
    assertFalse(wb.sheets[0].cellsByRow[0]?.get(0)?.isNumeric ?: true)
    assertEquals("089091001234", wb.sheets[0].cellsByRow[0]?.get(1)?.displayText)
    assertEquals("00042", wb.sheets[0].cellsByRow[0]?.get(2)?.displayText)

    // Live formula evaluation & dependent propagation
    wb = XlsxEditEngine.editCell(wb, 0, 1, 0, "10")
    wb = XlsxEditEngine.editCell(wb, 0, 2, 0, "20")
    wb = XlsxEditEngine.editCell(wb, 0, 3, 0, "30")
    wb = XlsxEditEngine.editCell(wb, 0, 4, 0, "=SUM(A2:A4)")
    wb = XlsxEditEngine.editCell(wb, 0, 4, 1, "=AVERAGE(A2:A4)")
    wb = XlsxEditEngine.editCell(wb, 0, 4, 2, "=IF(A5>=50,\"Đạt\",\"Chưa đạt\")")
    wb = XlsxEditEngine.editCell(wb, 0, 4, 3, "=10/0")
    wb = XlsxEditEngine.editCell(wb, 0, 4, 4, "=CONCAT(\"KQ: \", A5)")

    assertEquals("60", wb.sheets[0].cellsByRow[4]?.get(0)?.displayText)
    assertEquals("20", wb.sheets[0].cellsByRow[4]?.get(1)?.displayText)
    assertEquals("Đạt", wb.sheets[0].cellsByRow[4]?.get(2)?.displayText)
    assertEquals("#DIV/0!", wb.sheets[0].cellsByRow[4]?.get(3)?.displayText)
    assertEquals("KQ: 60", wb.sheets[0].cellsByRow[4]?.get(4)?.displayText)

    // Dependent propagation when A2 changes from 10 to 40 -> SUM becomes 90, AVG becomes 30
    wb = XlsxEditEngine.editCell(wb, 0, 1, 0, "40")
    assertEquals("90", wb.sheets[0].cellsByRow[4]?.get(0)?.displayText)
    assertEquals("30", wb.sheets[0].cellsByRow[4]?.get(1)?.displayText)
    assertEquals("KQ: 90", wb.sheets[0].cellsByRow[4]?.get(4)?.displayText)

    // Insert row at index 1 shifts A2:A4 -> A3:A5 and updates SUM formula cleanly
    wb = XlsxEditEngine.insertRow(wb, 0, 1)
    assertEquals("=SUM(A3:A5)", wb.sheets[0].cellsByRow[5]?.get(0)?.formula)
    assertEquals("90", wb.sheets[0].cellsByRow[5]?.get(0)?.displayText)
  }

  @Test
  fun workSessionManagerSavesListsRestoresAndDeletesJsonDrafts() {
    val appFilesDir = tempFolder.newFolder("files_dir")
    val origWb = XlsxWorkbookDocument(
      title = "diem_thi.xlsx",
      sheets = listOf(
        XlsxWorksheet(name = "Lop10A", sheetIndex = 0, rowCount = 5, colCount = 4, xmlEntryPath = "xl/worksheets/sheet1.xml"),
        XlsxWorksheet(name = "Lop10B", sheetIndex = 1, rowCount = 5, colCount = 4, xmlEntryPath = "xl/worksheets/sheet2.xml"),
      ),
      styles = listOf(XlsxCellStyle()),
      originalStyleCount = 1,
    )

    var editedWb = XlsxEditEngine.editCell(origWb, 0, 0, 0, "Nguyễn Văn A")
    editedWb = XlsxEditEngine.applyStyleToRange(editedWb, 0, XlsxRange(0, 0, 0, 0)) {
      it.copy(isBold = true, fillColorHex = "#FEF9C3")
    }

    val sid = XlsxWorkSessionManager.computeSessionId("content://local/diem_thi.xlsx", "diem_thi.xlsx")
    assertEquals(64, sid.length) // SHA-256 hex

    val snap = XlsxWorkSessionManager.createSessionSnapshot(
      sessionId = sid,
      docId = "doc_123",
      fileName = "diem_thi.xlsx",
      sourceUri = "content://local/diem_thi.xlsx",
      localOfflinePath = "/tmp/diem_thi.xlsx",
      sourceType = "LOCAL",
      driveFileId = null,
      workbook = editedWb,
      modifiedSheetIndices = setOf(0),
      activeSheetIndex = 0,
      scrollX = 120,
      scrollY = 340,
    )

    assertTrue(XlsxWorkSessionManager.saveSession(appFilesDir, snap).isSuccess)
    val summaries = XlsxWorkSessionManager.listSessionSummaries(appFilesDir)
    assertEquals(1, summaries.size)
    assertEquals("diem_thi.xlsx", summaries.first().fileName)
    assertEquals("Lop10A", summaries.first().activeSheetName)

    val loaded = XlsxWorkSessionManager.loadSession(appFilesDir, sid)
    assertNotNull(loaded)
    assertEquals(120, loaded!!.scrollX)
    assertEquals(340, loaded.scrollY)

    val (restoredWb, modSheets) = XlsxWorkSessionManager.restoreWorkbook(loaded, origWb)
    assertEquals(setOf(0), modSheets)
    assertEquals("Nguyễn Văn A", restoredWb.sheets[0].cellsByRow[0]?.get(0)?.displayText)
    val restoredStyleIdx = restoredWb.sheets[0].cellsByRow[0]?.get(0)?.styleIndex ?: 0
    assertTrue(restoredWb.styles[restoredStyleIdx].isBold)
    assertEquals("#FEF9C3", restoredWb.styles[restoredStyleIdx].fillColorHex)

    assertTrue(XlsxWorkSessionManager.deleteSession(appFilesDir, sid))
    assertTrue(XlsxWorkSessionManager.listSessionSummaries(appFilesDir).isEmpty())
  }

  @Test
  fun surgicalWriterRoundTripPreservesMediaSharedStringsRemovesCalcChainAndAppendsStyles() {
    val origFile = tempFolder.newFile("orig_roundtrip.xlsx")
    val mediaPayload = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x42, 0x43)
    val sharedStringsXml = """
      <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="2" uniqueCount="2">
        <si><t>Báo cáo gốc</t></si>
        <si><t>Sheet không sửa</t></si>
      </sst>
    """.trimIndent().toByteArray(Charsets.UTF_8)

    origFile.writeBytes(
      buildZip(
        mapOf(
          "[Content_Types].xml" to """
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
              <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
              <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
              <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
              <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
              <Override PartName="/xl/calcChain.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.calcChain+xml"/>
            </Types>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "_rels/.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/workbook.xml" to """
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets>
                <sheet name="Chinh" sheetId="1" r:id="rId1"/>
                <sheet name="GiuNguyen" sheetId="2" r:id="rId2"/>
              </sheets>
            </workbook>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/_rels/workbook.xml.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
              <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
              <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
              <Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/calcChain" Target="calcChain.xml"/>
            </Relationships>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/styles.xml" to """
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>
              <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
              <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
              <cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellXfs>
            </styleSheet>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/sharedStrings.xml" to sharedStringsXml,
          "xl/calcChain.xml" to """<calcChain xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"/>""".toByteArray(Charsets.UTF_8),
          "xl/media/logo.png" to mediaPayload,
          "xl/worksheets/sheet1.xml" to """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetViews><sheetView workbookViewId="0"/></sheetViews>
              <sheetData>
                <row r="1"><c r="A1" t="s"><v>0</v></c></row>
                <row r="2"><c r="A2"><v>100</v></c><c r="B2"><v>250</v></c></row>
              </sheetData>
            </worksheet>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/worksheets/sheet2.xml" to """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData><row r="1"><c r="A1" t="s"><v>1</v></c></row></sheetData>
            </worksheet>
          """.trimIndent().toByteArray(Charsets.UTF_8),
        )
      )
    )

    val parsed = XlsxPcParser.parseXlsxFile(origFile, "orig_roundtrip.xlsx") as XlsxParseResult.Success
    var wb = parsed.workbook

    // Modify Sheet 0: edit phone with leading zero, add formula, apply bold+fill+borders, merge & freeze
    wb = XlsxEditEngine.editCell(wb, 0, 0, 1, "0988776655")
    wb = XlsxEditEngine.editCell(wb, 0, 1, 2, "=SUM(A2:B2)")
    wb = XlsxEditEngine.applyStyleToRange(wb, 0, XlsxRange(1, 2, 1, 2)) {
      it.copy(isBold = true, fillColorHex = "#DCFCE7")
    }
    wb = XlsxEditEngine.applyBordersToRange(wb, 0, XlsxRange(1, 0, 1, 2), XlsxBorderPreset.ALL)
    wb = XlsxEditEngine.toggleMergeRange(wb, 0, XlsxRange(3, 0, 3, 2))
    wb = XlsxEditEngine.setFreezePanes(wb, 0, frozenRows = 1, frozenCols = 0)
    // Add a brand-new sheet 3
    val (wbWithNewSheet, newSheetIdx) = XlsxEditEngine.addSheet(wb, "TongKetMoi")
    wb = XlsxEditEngine.editCell(wbWithNewSheet, newSheetIdx, 0, 0, "Dữ liệu mới")

    val outFile = tempFolder.newFile("roundtrip_saved.xlsx")
    val writeRes = XlsxSurgicalWriter.writeRoundTripToFile(
      originalXlsxFile = origFile,
      workbook = wb,
      modifiedSheetIndices = setOf(0, newSheetIdx),
      targetFile = outFile,
    )
    assertTrue("Round-trip write failed: ${writeRes.exceptionOrNull()}", writeRes.isSuccess)

    // Inspect raw ZIP entries to verify surgical OOXML guarantees
    val outEntries = HashMap<String, ByteArray>()
    FileInputStream(outFile).use { fis ->
      ZipInputStream(fis).use { zis ->
        var e = zis.nextEntry
        while (e != null) {
          outEntries[e.name] = zis.readBytes()
          zis.closeEntry()
          e = zis.nextEntry
        }
      }
    }

    // 1. Untouched media & sharedStrings preserved byte-for-byte
    assertTrue("xl/media/logo.png must be preserved byte-for-byte", outEntries["xl/media/logo.png"].contentEquals(mediaPayload))
    assertTrue("xl/sharedStrings.xml must be preserved byte-for-byte", outEntries["xl/sharedStrings.xml"].contentEquals(sharedStringsXml))
    // 2. xl/calcChain.xml stripped cleanly from ZIP, [Content_Types].xml & workbook.xml.rels
    assertFalse("xl/calcChain.xml must be removed", outEntries.containsKey("xl/calcChain.xml"))
    assertFalse(String(outEntries["[Content_Types].xml"]!!).contains("calcChain.xml"))
    assertFalse(String(outEntries["xl/_rels/workbook.xml.rels"]!!).contains("calcChain.xml"))
    // 3. Edited sheet uses inlineStr (never corrupting sharedStrings)
    val sheet1XmlOut = String(outEntries["xl/worksheets/sheet1.xml"]!!)
    assertTrue("Edited text must use inlineStr", sheet1XmlOut.contains("t=\"inlineStr\""))
    assertTrue("Leading-zero phone must be in inlineStr", sheet1XmlOut.contains("0988776655"))
    assertTrue("Formula tag must be present", sheet1XmlOut.contains("<f>SUM(A2:B2)</f>"))

    // 4. Re-parsing saved .xlsx with XlsxPcParser succeeds and preserves every value, formula, style, merge, freeze, & untouched sheet!
    val reparsed = XlsxPcParser.parseXlsxFile(outFile, "roundtrip_saved.xlsx")
    assertTrue("Re-parse failed: $reparsed", reparsed is XlsxParseResult.Success)
    val rWb = (reparsed as XlsxParseResult.Success).workbook
    assertEquals(listOf("Chinh", "GiuNguyen", "TongKetMoi"), rWb.sheets.map { it.name })
    assertEquals("0988776655", rWb.sheets[0].cellsByRow[0]?.get(1)?.displayText)
    assertEquals("=SUM(A2:B2)", rWb.sheets[0].cellsByRow[1]?.get(2)?.formula)
    assertEquals("350", rWb.sheets[0].cellsByRow[1]?.get(2)?.displayText)
    assertEquals(1, rWb.sheets[0].frozenRows)
    assertEquals(1, rWb.sheets[0].merges.size)
    // Appended style preserved on C2
    val c2StyleIdx = rWb.sheets[0].cellsByRow[1]?.get(2)?.styleIndex ?: 0
    assertTrue(rWb.styles[c2StyleIdx].isBold)
    assertEquals("#DCFCE7", rWb.styles[c2StyleIdx].fillColorHex)
    // Untouched Sheet 2 still resolves sharedString[1] accurately!
    assertEquals("Sheet không sửa", rWb.sheets[1].cellsByRow[0]?.get(0)?.displayText)
    // Newly added Sheet 3 has its data!
    assertEquals("Dữ liệu mới", rWb.sheets[2].cellsByRow[0]?.get(0)?.displayText)
  }

  @Test
  fun widePcGridInitializesAtLeast26ColsBy100RowsAndExpandsCleanly() {
    val smallFile = tempFolder.newFile("small_2x2.xlsx")
    smallFile.writeBytes(
      buildZip(
        mapOf(
          "xl/workbook.xml" to """
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets>
            </workbook>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/_rels/workbook.xml.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
            </Relationships>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/worksheets/sheet1.xml" to """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <dimension ref="A1:B2"/>
              <sheetData>
                <row r="1"><c r="A1" t="inlineStr"><is><t>STT</t></is></c><c r="B1" t="inlineStr"><is><t>Tên</t></is></c></row>
                <row r="2"><c r="A2"><v>1</v></c><c r="B2" t="inlineStr"><is><t>An</t></is></c></row>
              </sheetData>
            </worksheet>
          """.trimIndent().toByteArray(Charsets.UTF_8),
        )
      )
    )
    val parsed = XlsxPcParser.parseXlsxFile(smallFile, "small_2x2.xlsx") as XlsxParseResult.Success
    val s = parsed.workbook.sheets[0]
    assertTrue("Sheet must have at least 26 columns (A..Z)", s.colCount >= 26)
    assertTrue("Sheet must have at least 100 rows", s.rowCount >= 100)

    var wb = parsed.workbook
    wb = XlsxEditEngine.expandRows(wb, 0, 50)
    wb = XlsxEditEngine.expandCols(wb, 0, 10)
    assertEquals(s.rowCount + 50, wb.sheets[0].rowCount)
    assertEquals(s.colCount + 10, wb.sheets[0].colCount)
  }

  @Test
  fun formulaEngineEvaluates35PlusMathLogicLookupTextAndDateFunctions() {
    var wb = XlsxWorkbookDocument(
      title = "formulas.xlsx",
      sheets = listOf(XlsxWorksheet(name = "Main", sheetIndex = 0, rowCount = 100, colCount = 26)),
      styles = listOf(XlsxCellStyle()),
    )
    // Populate lookup & numeric table rows 1..5 (0-based 0..4)
    val seed = listOf(
      Triple(0, 0, "SP01"), Triple(0, 1, "Bút bi"), Triple(0, 2, "10"), Triple(0, 3, "5000"),
      Triple(1, 0, "SP02"), Triple(1, 1, "Vở 200T"), Triple(1, 2, "20"), Triple(1, 3, "12000"),
      Triple(2, 0, "SP03"), Triple(2, 1, "Thước"), Triple(2, 2, "30"), Triple(2, 3, "8000"),
      Triple(3, 0, "SP01"), Triple(3, 1, "Bút chì"), Triple(3, 2, "40"), Triple(3, 3, "3000"),
    )
    for ((r, c, v) in seed) {
      wb = XlsxEditEngine.editCell(wb, 0, r, c, v)
    }

    val checks = listOf(
      "=SUM(C1:C4)" to "100",
      "=AVERAGE(C1:C4)" to "25",
      "=MIN(C1:C4)" to "10",
      "=MAX(C1:C4)" to "40",
      "=COUNT(C1:C4)" to "4",
      "=COUNTA(A1:A5)" to "4",
      "=COUNTBLANK(A1:A5)" to "1",
      "=SUMIF(A1:A4,\"SP01\",C1:C4)" to "50",
      "=SUMIFS(C1:C4,A1:A4,\"SP01\",D1:D4,\">=4000\")" to "10",
      "=COUNTIF(A1:A4,\"SP01\")" to "2",
      "=AVERAGEIF(A1:A4,\"SP01\",C1:C4)" to "25",
      "=ROUND(3.14159, 2)" to "3.14",
      "=ROUNDUP(3.12, 1)" to "3.2",
      "=ROUNDDOWN(3.98, 1)" to "3.9",
      "=INT(7.89)" to "7",
      "=ABS(-42)" to "42",
      "=MOD(17, 5)" to "2",
      "=POWER(2, 5)" to "32",
      "=SQRT(81)" to "9",
      "=PRODUCT(C1:C2)" to "200",
      "=RANK(30, C1:C4, 0)" to "2",
      "=IF(AND(C1>=10, OR(D1=5000, D1=0)), IFERROR(10/2, 0), NOT(TRUE))" to "5",
      "=VLOOKUP(\"SP02\", A1:D4, 2, FALSE)" to "Vở 200T",
      "=INDEX(A1:D4, 3, 2)" to "Thước",
      "=MATCH(\"SP03\", A1:A4, 0)" to "3",
      "=CHOOSE(2, \"A\", \"B\", \"C\")" to "B",
      "=CONCAT(LEFT(\"EduOffice\", 3), \"-\", UPPER(TRIM(\"  ok \")))" to "Edu-OK",
      "=PROPER(\"nguyễn văn an\")" to "Nguyễn Văn An",
      "=MID(\"XinChao\", 4, 4)" to "Chao",
      "=RIGHT(\"ABC123\", 3)" to "123",
      "=LEN(\"Hello\")" to "5",
      "=LOWER(\"VN\")" to "vn",
      "=TEXT(15000, \"#,##0\")" to "15,000",
      "=VALUE(\"250\") + 50" to "300",
      "=YEAR(DATE(2026, 9, 5))" to "2026",
      "=MONTH(DATE(2026, 9, 5))" to "9",
      "=DAY(DATE(2026, 9, 5))" to "5",
    )

    checks.forEachIndexed { idx, (formula, expected) ->
      wb = XlsxEditEngine.editCell(wb, 0, idx, 5, formula)
      val actual = wb.sheets[0].cellsByRow[idx]?.get(5)?.displayText
      assertEquals("Formula failed at $formula", expected, actual)
    }

    // TODAY() & NOW() return formatted current date strings (non-empty, zero error)
    wb = XlsxEditEngine.editCell(wb, 0, 40, 5, "=TODAY()")
    assertFalse(wb.sheets[0].cellsByRow[40]?.get(5)?.displayText.orEmpty().startsWith("#"))
    wb = XlsxEditEngine.editCell(wb, 0, 41, 5, "=NOW()")
    assertFalse(wb.sheets[0].cellsByRow[41]?.get(5)?.displayText.orEmpty().startsWith("#"))
  }

  @Test
  fun editEngineSupportsAutoSumFillClipboardFormatPainterSortFilterDedupFindReplaceAndExactFilename() {
    var wb = XlsxWorkbookDocument(
      title = "Bang_diem_Goc.xlsx",
      sheets = listOf(XlsxWorksheet(name = "Diem", sheetIndex = 0, rowCount = 100, colCount = 26)),
      styles = listOf(XlsxCellStyle()),
    )
    wb = XlsxEditEngine.editCell(wb, 0, 0, 0, "Tên")
    wb = XlsxEditEngine.editCell(wb, 0, 0, 1, "Điểm")
    wb = XlsxEditEngine.editCell(wb, 0, 1, 0, "Cường")
    wb = XlsxEditEngine.editCell(wb, 0, 1, 1, "7")
    wb = XlsxEditEngine.editCell(wb, 0, 2, 0, "An")
    wb = XlsxEditEngine.editCell(wb, 0, 2, 1, "9")
    wb = XlsxEditEngine.editCell(wb, 0, 3, 0, "An")
    wb = XlsxEditEngine.editCell(wb, 0, 3, 1, "9")

    // Remove Duplicates (header + 3 rows -> removes 1 duplicate An/9)
    val (dedupWb, removed) = XlsxDataOps.removeDuplicates(wb, 0, XlsxRange(0, 0, 3, 1))
    assertEquals(1, removed)
    wb = dedupWb

    // Sort Ascending by column B (7 before 9 -> Cường then An)
    wb = XlsxDataOps.sortByColumn(wb, 0, sortCol = 1, ascending = true, hasHeaderRow = true)
    assertEquals("Cường", wb.sheets[0].cellsByRow[1]?.get(0)?.displayText)
    assertEquals("An", wb.sheets[0].cellsByRow[2]?.get(0)?.displayText)

    // AutoSum below B2:B3 -> "=SUM(B2:B3)"
    val autoSum = XlsxEditEngine.buildAutoSumFormula(wb.sheets[0], 3, 1, "SUM")
    assertEquals("=SUM(B2:B3)", autoSum)
    wb = XlsxEditEngine.editCell(wb, 0, 3, 1, autoSum)
    assertEquals("16", wb.sheets[0].cellsByRow[3]?.get(1)?.displayText)

    // AutoFilter hides rows not matching "An"
    wb = XlsxDataOps.toggleAutoFilter(wb, 0, headerRow = 0)
    wb = XlsxDataOps.applyColumnFilter(wb, 0, col = 0, allowedValues = setOf("An"))
    assertTrue(1 in wb.sheets[0].hiddenRows)
    assertFalse(2 in wb.sheets[0].hiddenRows)
    wb = XlsxDataOps.clearAllFilters(wb, 0)
    assertFalse(1 in wb.sheets[0].hiddenRows)

    // Fill Down numeric series 1, 2 -> 3, 4
    wb = XlsxEditEngine.editCell(wb, 0, 5, 0, "1")
    wb = XlsxEditEngine.editCell(wb, 0, 6, 0, "2")
    wb = XlsxEditEngine.fillDown(wb, 0, XlsxRange(5, 0, 8, 0))
    assertEquals("3", wb.sheets[0].cellsByRow[7]?.get(0)?.displayText)
    assertEquals("4", wb.sheets[0].cellsByRow[8]?.get(0)?.displayText)

    // Style + Indent + Strikethrough + Format Painter + Paste Values + Find & Replace
    wb = XlsxEditEngine.applyStyleToRange(wb, 0, XlsxRange(0, 0, 0, 0)) {
      it.copy(isBold = true, isStrike = true, fillColorHex = "#DCFCE7")
    }
    wb = XlsxEditEngine.adjustIndent(wb, 0, XlsxRange(0, 0, 0, 0), +1)
    val a1Style = wb.styles[wb.sheets[0].cellsByRow[0]?.get(0)?.styleIndex ?: 0]
    assertTrue(a1Style.isStrike)
    assertEquals(1, a1Style.indentLevel)

    wb = XlsxEditEngine.applyFormatPainter(wb, 0, XlsxRange(0, 1, 0, 1), a1Style)
    val b1Style = wb.styles[wb.sheets[0].cellsByRow[0]?.get(1)?.styleIndex ?: 0]
    assertTrue(b1Style.isBold && b1Style.isStrike)

    val clip = XlsxEditEngine.copyRange(wb, 0, XlsxRange(3, 1, 3, 1), isCut = false)!!
    wb = XlsxEditEngine.pasteRange(wb, 0, targetRow = 3, targetCol = 2, clipboard = clip, valuesOnly = true)
    assertEquals("16", wb.sheets[0].cellsByRow[3]?.get(2)?.displayText)
    assertEquals(null, wb.sheets[0].cellsByRow[3]?.get(2)?.formula)

    val (replacedWb, replCount) = XlsxDataOps.replaceAll(wb, 0, "Cường", "Bình", matchCase = false)
    assertEquals(1, replCount)
    assertEquals("Bình", replacedWb.sheets[0].cellsByRow[1]?.get(0)?.displayText)

    // Exact filename preservation checks (never adds _edited, _copy, or (1))
    assertEquals("BaoCao_Thang12.xlsx", XlsxFileSaver.normalizeExactXlsxFileName("BaoCao_Thang12.xlsx"))
    assertEquals("BaoCao_Thang12.xlsx", XlsxFileSaver.normalizeExactXlsxFileName("BaoCao_Thang12.xls"))
    assertEquals("BaoCao_Thang12.xlsx", XlsxFileSaver.normalizeExactXlsxFileName("BaoCao_Thang12"))
  }

  @Test
  fun surgicalWriterHandlesDeletedSheetDuplicatedSheetTabColorIndentAndAutoFilterRoundTrip() {
    val origFile = tempFolder.newFile("multi_sheet_ops.xlsx")
    origFile.writeBytes(
      buildZip(
        mapOf(
          "[Content_Types].xml" to """
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
              <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
              <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
              <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
            </Types>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "_rels/.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/workbook.xml" to """
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets>
                <sheet name="XoaSheetNay" sheetId="1" r:id="rId1"/>
                <sheet name="ChinhThuc" sheetId="2" r:id="rId2"/>
              </sheets>
            </workbook>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/_rels/workbook.xml.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
              <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            </Relationships>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/styles.xml" to """
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>
              <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
              <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
              <cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellXfs>
            </styleSheet>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/worksheets/sheet1.xml" to """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Tạm</t></is></c></row></sheetData>
            </worksheet>
          """.trimIndent().toByteArray(Charsets.UTF_8),
          "xl/worksheets/sheet2.xml" to """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <dimension ref="A1:A2"/>
              <sheetViews><sheetView workbookViewId="0"/></sheetViews>
              <sheetData>
                <row r="1"><c r="A1" t="inlineStr"><is><t>Hạng mục</t></is></c></row>
                <row r="2"><c r="A2" t="inlineStr"><is><t>Toán</t></is></c></row>
              </sheetData>
            </worksheet>
          """.trimIndent().toByteArray(Charsets.UTF_8),
        )
      )
    )

    var wb = (XlsxPcParser.parseXlsxFile(origFile, "multi_sheet_ops.xlsx") as XlsxParseResult.Success).workbook
    // Delete sheet 0 ("XoaSheetNay"), customize sheet 0 ("ChinhThuc"), duplicate it
    wb = XlsxEditEngine.deleteSheet(wb, 0).first
    wb = XlsxEditEngine.setSheetTabColor(wb, 0, "#DC2626")
    wb = XlsxEditEngine.adjustIndent(wb, 0, XlsxRange(1, 0, 1, 0), +2)
    wb = XlsxDataOps.toggleAutoFilter(wb, 0, headerRow = 0)
    val (wbWithDup, dupIdx) = XlsxEditEngine.duplicateSheet(wb, 0)
    wb = wbWithDup

    val outFile = tempFolder.newFile("multi_sheet_saved.xlsx")
    val res = XlsxSurgicalWriter.writeRoundTripToFile(origFile, wb, setOf(0, dupIdx), outFile)
    assertTrue("Round-trip failed: ${res.exceptionOrNull()}", res.isSuccess)

    val reparsed = XlsxPcParser.parseXlsxFile(outFile, "multi_sheet_saved.xlsx") as XlsxParseResult.Success
    assertEquals(listOf("ChinhThuc", "ChinhThuc (2)"), reparsed.workbook.sheets.map { it.name })
    val sheet0 = reparsed.workbook.sheets[0]
    assertEquals(0, sheet0.autoFilterRow)
    assertEquals("#DC2626", sheet0.tabColorHex)
    val a2Style = reparsed.workbook.styles[sheet0.cellsByRow[1]?.get(0)?.styleIndex ?: 0]
    assertEquals(2, a2Style.indentLevel)
    assertEquals("Toán", reparsed.workbook.sheets[1].cellsByRow[1]?.get(0)?.displayText)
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
