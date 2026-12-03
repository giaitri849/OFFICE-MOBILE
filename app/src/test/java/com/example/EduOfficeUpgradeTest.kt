package com.example

import com.example.data.util.DocxParagraphBlock
import com.example.data.util.DocxPcDocument
import com.example.data.util.DocxTableBlock
import com.example.data.util.DocxTableCell
import com.example.data.util.DocxTableRow
import com.example.data.util.DocxTextRun
import com.example.data.util.PdfDocumentReflowAnalysis
import com.example.data.util.PdfGlyphToken
import com.example.data.util.PdfPageReflowResult
import com.example.data.util.PdfReadingTheme
import com.example.data.util.PdfReflowAnalyzer
import com.example.data.util.PdfReflowBlock
import com.example.data.util.PptxImageElement
import com.example.data.util.PptxLayoutParser
import com.example.data.util.SampleFilesInitializer
import com.example.data.util.XlsxCell
import com.example.data.util.XlsxCellStyle
import com.example.data.util.XlsxConditionalOperator
import com.example.data.util.XlsxEditEngine
import com.example.data.util.XlsxFormulaEngine
import com.example.data.util.XlsxPcParser
import com.example.data.util.XlsxRange
import com.example.data.util.XlsxWorkbookDocument
import com.example.data.util.XlsxWorksheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EduOfficeUpgradeTest {

  @Test
  fun sampleFilesDeletionPersistsAndNeverRecreates() {
    val context = RuntimeEnvironment.getApplication()
    val prefs = context.getSharedPreferences(SampleFilesInitializer.PREFS_NAME, 0)
    prefs.edit().clear().commit()

    val spec = SampleFilesInitializer.ALL_SAMPLE_SPECS.first()
    SampleFilesInitializer.markSampleDeleted(context, spec.id, spec.fileName)
    assertTrue(SampleFilesInitializer.isSampleDeleted(context, spec.id, spec.fileName))
    assertTrue(SampleFilesInitializer.isSampleDeleted(context, "recent_${spec.id}", null))

    SampleFilesInitializer.markAllSamplesDeleted(context)
    SampleFilesInitializer.ALL_SAMPLE_SPECS.forEach { s ->
      assertTrue(SampleFilesInitializer.isSampleDeleted(context, s.id, s.fileName))
    }
  }

  @Test
  fun pdfReflowAnalyzerDetectsScannedAndBuildsTablesAndHtml() {
    // 1. Scanned / low-text PDF page detection
    assertTrue(
      PdfReflowAnalyzer.detectScannedOrBrokenOcrPage(
        rawText = "ab",
        tokens = emptyList(),
        imageCount = 1,
        maxImagePixels = 1_200_000L,
      )
    )
    // Normal digital text PDF
    assertFalse(
      PdfReflowAnalyzer.detectScannedOrBrokenOcrPage(
        rawText = "Đây là tài liệu học tập Edu Office có đầy đủ nội dung văn bản rõ nét.",
        tokens = emptyList(),
        imageCount = 0,
        maxImagePixels = 0L,
      )
    )

    // 2. Multi-column table grouping from glyph tokens
    val tokens = listOf(
      PdfGlyphToken("Môn học", x = 50f, y = 100f, width = 50f, height = 12f, fontSizePt = 12f, isBold = true),
      PdfGlyphToken("Điểm", x = 220f, y = 100f, width = 35f, height = 12f, fontSizePt = 12f, isBold = true),
      PdfGlyphToken("Toán", x = 50f, y = 120f, width = 35f, height = 12f, fontSizePt = 12f),
      PdfGlyphToken("9.5", x = 220f, y = 120f, width = 22f, height = 12f, fontSizePt = 12f),
    )
    val blocks = PdfReflowAnalyzer.buildReflowBlocksFromTokens(tokens, 595f, 842f, "")
    assertTrue(blocks.any { it is PdfReflowBlock.TableBlock })

    // 3. Offline responsive HTML with .pdf-table-scroll and Sepia theme
    val analysis = PdfDocumentReflowAnalysis(
      pageCount = 1,
      isScannedOrOcrDocument = false,
      pages = listOf(
        PdfPageReflowResult(
          pageIndex = 0,
          isScannedOrOcr = false,
          blocks = blocks,
          plainText = "Môn học Điểm Toán 9.5",
        )
      ),
      outlineItems = emptyList(),
    )
    val html = PdfReflowAnalyzer.renderReflowHtml(analysis, fontScalePercent = 120, theme = PdfReadingTheme.SEPIA)
    assertTrue(html.contains("pdf-table-scroll"))
    assertTrue(html.contains("#FBF0D9"))
    assertTrue(PdfReflowAnalyzer.searchInAnalysis(analysis, "Toán").size == 1)
  }

  @Test
  fun docxComputeStatsCountsWordsCharsParagraphsTables() {
    val doc = DocxPcDocument(
      title = "BaiTap.docx",
      blocks = listOf(
        DocxParagraphBlock(
          id = "p1",
          runs = listOf(DocxTextRun(text = "Xin chào Edu Office")),
        ),
        DocxTableBlock(
          id = "t1",
          rows = listOf(
            DocxTableRow(
              cells = listOf(
                DocxTableCell(
                  blocks = listOf(
                    DocxParagraphBlock(id = "tp1", runs = listOf(DocxTextRun(text = "Toán 10")))
                  )
                )
              )
            )
          ),
        ),
      ),
    )
    val stats = doc.computeStats()
    assertEquals(6, stats.wordCount)
    assertEquals(2, stats.paragraphCount)
    assertEquals(1, stats.tableCount)
    assertTrue(stats.charCountNoSpaces > 0)
    assertTrue(stats.estimatedPages >= 1)
  }

  @Test
  fun excelNew12FormulasConditionalFormatNotesAndQuickStats() {
    val cells = mutableMapOf<Int, MutableMap<Int, XlsxCell>>()
    fun put(r: Int, c: Int, v: String, num: Boolean = false) {
      cells.getOrPut(r) { mutableMapOf() }[c] = XlsxCell(
        row = r,
        col = c,
        address = "${XlsxPcParser.colIndexToLetters(c)}${r + 1}",
        rawValue = v,
        displayText = v,
        isNumeric = num,
      )
    }
    // Row 0: A1=Toán, B1=10, C1=2
    // Row 1: A2=Toán, B2=8,  C2=3
    // Row 2: A3=Văn,  B3=9,  C3=4
    // Row 3: A4=Edu Office, B4=01/01/2026, C4=15/03/2026
    put(0, 0, "Toán"); put(0, 1, "10", true); put(0, 2, "2", true)
    put(1, 0, "Toán"); put(1, 1, "8", true); put(1, 2, "3", true)
    put(2, 0, "Văn"); put(2, 1, "9", true); put(2, 2, "4", true)
    put(3, 0, "Edu Office"); put(3, 1, "2026-01-01"); put(3, 2, "2026-03-15")

    val sheet = XlsxWorksheet(
      name = "Sheet1",
      sheetIndex = 0,
      rowCount = 10,
      colCount = 6,
      cellsByRow = cells,
    )
    val wb = XlsxWorkbookDocument(
      title = "Test.xlsx",
      sheets = listOf(sheet),
      styles = listOf(XlsxCellStyle()),
    )

    val eval: (String) -> String = { formula ->
      XlsxFormulaEngine.evaluate(formula.removePrefix("="), emptySet(), false) { r, c, _ ->
        sheet.cellsByRow[r]?.get(c)?.rawValue.orEmpty()
      }
    }

    assertEquals("80", eval("=SUMPRODUCT(B1:B3, C1:C3)")) // 10*2 + 8*3 + 9*4 = 80
    assertEquals("2", eval("=COUNTIFS(A1:A3, \"Toán\", B1:B3, \">=8\")"))
    assertEquals("9", eval("=AVERAGEIFS(B1:B3, A1:A3, \"Toán\")"))
    assertEquals("10", eval("=MAXIFS(B1:B3, A1:A3, \"Toán\")"))
    assertEquals("8", eval("=MINIFS(B1:B3, A1:A3, \"Toán\")"))
    assertEquals("9", eval("=XLOOKUP(\"Văn\", A1:A3, B1:B3, \"N/A\")"))
    assertEquals("Edu Pro", eval("=SUBSTITUTE(A4, \"Office\", \"Pro\")"))
    assertEquals("5", eval("=FIND(\"Office\", A4)"))
    assertEquals("5", eval("=SEARCH(\"office\", A4)"))
    assertEquals("2", eval("=DATEDIF(B4, C4, \"M\")"))
    assertEquals("4", eval("=WEEKDAY(\"2026-01-01\", 2)")) // Thursday = 4 (Mon=1..Sun=7)
    assertEquals("31/01/2026", eval("=EOMONTH(\"2026-01-01\", 0)"))

    // Quick Status Bar stats on B1:B3 (10, 8, 9)
    val stats = XlsxEditEngine.computeRangeQuickStats(sheet, XlsxRange(0, 1, 2, 1))
    assertNotNull(stats)
    assertEquals(3, stats!!.nonEmptyCount)
    assertEquals("27", stats.sumFormatted)
    assertEquals("9", stats.avgFormatted)
    assertEquals("8", stats.minFormatted)
    assertEquals("10", stats.maxFormatted)

    // Cell Note
    val withNote = XlsxEditEngine.setCellNote(wb, 0, 0, 1, "Điểm cao nhất")
    assertEquals("Điểm cao nhất", withNote.sheets[0].cellNotes["B1"])

    // Conditional Formatting (> 8 highlights B1=10 and B3=9)
    val withCond = XlsxEditEngine.applyConditionalFormattingRule(
      workbook = withNote,
      sheetIndex = 0,
      range = XlsxRange(0, 1, 2, 1),
      operator = XlsxConditionalOperator.GREATER_THAN,
      valueText = "8",
      fillColorHex = "#DCFCE7",
      textColorHex = "#166534",
    )
    val b1Style = withCond.styles[withCond.sheets[0].cellsByRow[0]!![1]!!.styleIndex]
    val b2Style = withCond.styles[withCond.sheets[0].cellsByRow[1]!![1]!!.styleIndex]
    assertEquals("#DCFCE7", b1Style.fillColorHex)
    assertFalse(b2Style.fillColorHex == "#DCFCE7")
  }

  @Test
  fun pptxParserExtractsEmbeddedVideoViaStreaming() {
    val context = RuntimeEnvironment.getApplication()
    val tmpPptx = File(context.cacheDir, "test_embedded_video.pptx")
    ZipOutputStream(FileOutputStream(tmpPptx)).use { zos ->
      fun putEntry(name: String, content: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content)
        zos.closeEntry()
      }
      putEntry(
        "ppt/presentation.xml",
        """<p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><p:sldIdLst><p:sldId id="256" r:id="rId1"/></p:sldIdLst><p:sldSz cx="12192000" cy="6858000"/></p:presentation>""".toByteArray(),
      )
      putEntry(
        "ppt/_rels/presentation.xml.rels",
        """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/></Relationships>""".toByteArray(),
      )
      putEntry(
        "ppt/slides/slide1.xml",
        """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p14="http://schemas.microsoft.com/office/powerpoint/2010/main"><p:cSld><p:spTree><p:pic><p:nvPicPr><p:cNvPr id="7" name="LectureVideo"/><p:cNvPicPr/><p:nvPr><a:videoFile r:link="rId2"/><p:extLst><p:ext><p14:media r:embed="rId2" loop="1"/></p:ext></p:extLst></p:nvPr></p:nvPicPr><p:blipFill><a:blip r:embed="rId3"/></p:blipFill><p:spPr><a:xfrm><a:off x="1000000" y="1000000"/><a:ext cx="6000000" cy="3400000"/></a:xfrm></p:spPr></p:pic></p:spTree></p:cSld></p:sld>""".toByteArray(),
      )
      putEntry(
        "ppt/slides/_rels/slide1.xml.rels",
        """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId2" Type="http://schemas.microsoft.com/office/2007/relationships/media" Target="../media/video1.mp4"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/poster1.png"/></Relationships>""".toByteArray(),
      )
      putEntry("ppt/media/video1.mp4", byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
      putEntry("ppt/media/poster1.png", byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
    }

    val deck = PptxLayoutParser.parsePptx(tmpPptx, context.cacheDir)
    assertEquals(1, deck.slides.size)
    val videoEl = deck.slides[0].elements.filterIsInstance<PptxImageElement>().firstOrNull()
    assertNotNull(videoEl)
    assertEquals("video", videoEl!!.mediaKind)
    assertNotNull(videoEl.mediaSourceFileName)
    assertTrue(videoEl.mediaSourceFileName!!.endsWith(".mp4"))
    assertTrue(videoEl.loop)
    assertTrue(File(deck.cacheDirPath, videoEl.mediaSourceFileName).exists())

    PptxLayoutParser.cleanupCacheDir(deck.cacheDirPath, context.cacheDir)
    tmpPptx.delete()
  }
}
