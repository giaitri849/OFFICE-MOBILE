package com.example

import com.example.data.util.FormulaEvaluator
import com.example.data.util.OfficeXmlCodec
import com.example.data.util.PresentationModel
import com.example.data.util.SlideData
import com.example.data.util.SpreadsheetModel
import com.example.data.util.WordAlignment
import com.example.data.util.WordParagraph
import com.example.data.util.WordTableCell
import com.example.data.util.WordTableData
import com.example.data.util.WordTableRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfficeCodecAndFormulaTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun `docx write and read round trip preserves formatting and text`() {
    val file = tempFolder.newFile("test_doc.docx")
    val input = listOf(
      WordParagraph(id = "p0", text = "Tiêu đề chính", isHeading = true, isBold = true, alignment = WordAlignment.CENTER),
      WordParagraph(id = "p1", text = "Nội dung nghiêng và gạch chân", isItalic = true, isUnderline = true),
    )

    OfficeXmlCodec.writeDocx(file, input)
    val output = OfficeXmlCodec.readDocx(file)

    assertEquals(2, output.size)
    assertEquals("Tiêu đề chính", output[0].text)
    assertTrue(output[0].isBold)
    assertEquals(WordAlignment.CENTER, output[0].alignment)
    assertEquals("Nội dung nghiêng và gạch chân", output[1].text)
    assertTrue(output[1].isItalic)
    assertTrue(output[1].isUnderline)
  }

  @Test
  fun `xlsx write and read round trip preserves strings numbers and formulas`() {
    val file = tempFolder.newFile("test_sheet.xlsx")
    val grid = listOf(
      listOf("Môn", "Điểm 1", "Điểm 2", "TB"),
      listOf("Toán", "8", "10", "=AVERAGE(B2:C2)"),
      listOf("Tổng", "=SUM(B2:B2)", "=SUM(C2:C2)", "=B2+C2"),
    )

    OfficeXmlCodec.writeXlsx(file, SpreadsheetModel(sheetName = "Test", rows = grid))
    val readBack = OfficeXmlCodec.readXlsx(file)

    assertEquals("Môn", readBack.rows[0][0])
    assertEquals("Toán", readBack.rows[1][0])
    assertEquals("=AVERAGE(B2:C2)", readBack.rows[1][3])
    assertEquals("9", FormulaEvaluator.evaluateCell(1, 3, readBack.rows))
    assertEquals("18", FormulaEvaluator.evaluateCell(2, 3, readBack.rows))
  }

  @Test
  fun `pptx write and read round trip preserves slides`() {
    val file = tempFolder.newFile("test_slides.pptx")
    val deck = PresentationModel(
      slides = listOf(
        SlideData(id = "s0", title = "Slide Một", subtitle = "Phụ đề 1", bodyLines = listOf("Dòng A", "Dòng B")),
        SlideData(id = "s1", title = "Slide Hai", bodyLines = listOf("Kết luận")),
      )
    )

    OfficeXmlCodec.writePptx(file, deck)
    val readBack = OfficeXmlCodec.readPptx(file)

    assertEquals(2, readBack.slides.size)
    assertEquals("Slide Một", readBack.slides[0].title)
    assertEquals("Phụ đề 1", readBack.slides[0].subtitle)
    assertEquals(listOf("Dòng A", "Dòng B"), readBack.slides[0].bodyLines)
    assertEquals("Slide Hai", readBack.slides[1].title)
  }

  @Test
  fun `formula evaluator handles divide by zero and circular reference safely`() {
    val grid = listOf(
      listOf("10", "0", "=A1/B1"),
      listOf("=B2", "=A2", "=SUM(A1:A1)"),
    )
    assertEquals("#DIV/0!", FormulaEvaluator.evaluateCell(0, 2, grid))
    assertEquals("#REF!", FormulaEvaluator.evaluateCell(1, 0, grid))
    assertEquals("10", FormulaEvaluator.evaluateCell(1, 2, grid))
  }

  @Test
  fun `formula evaluator handles ROUND and IF functions`() {
    val grid = listOf(
      listOf("7.346", "=ROUND(A1, 2)", "=IF(A1>=5, \"Đạt\", \"Chưa đạt\")"),
      listOf("4.0", "=ROUND(A2, 0)", "=IF(A2>=5, \"Đạt\", \"Chưa đạt\")"),
    )
    assertEquals("7.35", FormulaEvaluator.evaluateCell(0, 1, grid))
    assertEquals("Đạt", FormulaEvaluator.evaluateCell(0, 2, grid))
    assertEquals("4", FormulaEvaluator.evaluateCell(1, 1, grid))
    assertEquals("Chưa đạt", FormulaEvaluator.evaluateCell(1, 2, grid))
  }

  @Test
  fun `docx round trip preserves justify alignment and strikethrough`() {
    val file = tempFolder.newFile("justify_strike.docx")
    val input = listOf(
      WordParagraph(
        id = "p0",
        text = "Đoạn canh đều hai bên và gạch ngang",
        isStrikethrough = true,
        alignment = WordAlignment.JUSTIFY,
      )
    )
    OfficeXmlCodec.writeDocx(file, input)
    val output = OfficeXmlCodec.readDocx(file)
    assertEquals(WordAlignment.JUSTIFY, output[0].alignment)
    assertTrue(output[0].isStrikethrough)
  }

  @Test
  fun `defaultWordParagraphs creates empty blank Word workspace`() {
    val file = tempFolder.newFile("blank_word.docx")
    val blank = OfficeXmlCodec.defaultWordParagraphs()
    assertEquals(1, blank.size)
    assertEquals("", blank[0].text)

    OfficeXmlCodec.writeDocx(file, blank)
    val readBack = OfficeXmlCodec.readDocx(file)
    assertEquals(1, readBack.size)
    assertEquals("", readBack[0].text)
  }

  @Test
  fun `office font registry provides at least 100 local fonts and resolves lazily`() {
    val fonts = com.example.ui.theme.OfficeFontRegistry.allFonts
    assertTrue("Expected >= 100 fonts but found ${fonts.size}", fonts.size >= 100)
    val uniqueKeys = fonts.map { it.key }.toSet()
    assertEquals(fonts.size, uniqueKeys.size)
    fonts.forEach { spec ->
      assertTrue(spec.resId != 0)
      com.example.ui.theme.OfficeFontRegistry.fontFamilyForSpec(spec)
    }
    assertEquals("Roboto", com.example.ui.theme.OfficeFontRegistry.displayLabel("Sans"))
    assertEquals("Playfair Display", com.example.ui.theme.OfficeFontRegistry.displayLabel("Playfair Display"))
  }

  @Test
  fun `docx round trip preserves selected custom font family name`() {
    val file = tempFolder.newFile("font_preserve.docx")
    val input = listOf(
      WordParagraph(
        id = "p0",
        text = "Văn bản sử dụng font Playfair Display",
        fontFamilyName = "Playfair Display",
      )
    )
    OfficeXmlCodec.writeDocx(file, input)
    val output = OfficeXmlCodec.readDocx(file)
    assertEquals("Playfair Display", output[0].fontFamilyName)
  }

  @Test
  fun `times new roman is registered resolved and preserved across word and excel`() {
    val tnrSpec = com.example.ui.theme.OfficeFontRegistry.findFontSpec("Times New Roman")
    assertTrue("Times New Roman must exist in OfficeFontRegistry", tnrSpec != null)
    assertEquals("Times New Roman", tnrSpec!!.displayName)
    assertEquals("times_new_roman", tnrSpec.key)
    assertEquals("Times New Roman", com.example.ui.theme.OfficeFontRegistry.displayLabel("Times New Roman"))
    com.example.ui.theme.OfficeFontRegistry.resolveFontFamily("Times New Roman")

    val cellStyle = com.example.data.util.CellStyleData(fontFamilyName = "Times New Roman")
    assertEquals("Times New Roman", cellStyle.fontFamilyName)

    val file = tempFolder.newFile("times_doc.docx")
    val input = listOf(
      WordParagraph(
        id = "p0",
        text = "Tài liệu chuẩn Times New Roman",
        fontFamilyName = "Times New Roman",
      )
    )
    OfficeXmlCodec.writeDocx(file, input)
    val output = OfficeXmlCodec.readDocx(file)
    assertEquals("Times New Roman", output[0].fontFamilyName)
  }

  @Test
  fun `docx write and read round trip preserves structured tables and merged cells without breaking`() {
    val file = tempFolder.newFile("table_roundtrip.docx")
    val table = WordTableData(
      rows = listOf(
        WordTableRow(
          cells = listOf(
            WordTableCell(text = "STT", isHeader = true, isBold = true, alignment = WordAlignment.CENTER),
            WordTableCell(text = "Nội dung báo cáo", isHeader = true, isBold = true),
            WordTableCell(text = "Ghi chú", isHeader = true, isBold = true),
          ),
          isHeaderRow = true,
        ),
        WordTableRow(
          cells = listOf(
            WordTableCell(text = "1", alignment = WordAlignment.CENTER),
            WordTableCell(text = "Dòng một\nDòng hai"),
            WordTableCell(text = "Hoàn thành", shadingHex = "#DCFCE7"),
          ),
        ),
        WordTableRow(
          cells = listOf(
            WordTableCell(text = "Tổng kết toàn bộ", colSpan = 2, isBold = true),
            WordTableCell(text = "100%", alignment = WordAlignment.RIGHT),
          ),
        ),
      ),
      columnWeights = listOf(0.15f, 0.55f, 0.30f),
    )

    val input = listOf(
      WordParagraph(id = "p0", text = "Báo cáo học kỳ", isHeading = true, isBold = true),
      WordParagraph(id = "p1", text = "", tableData = table),
      WordParagraph(id = "p2", text = "Kết luận sau bảng"),
    )

    OfficeXmlCodec.writeDocx(file, input)
    val output = OfficeXmlCodec.readDocx(file)

    assertEquals(3, output.size)
    assertEquals("Báo cáo học kỳ", output[0].text)
    val parsedTable = output[1].tableData
    assertNotNull("Expected structured tableData to be preserved", parsedTable)
    assertEquals(3, parsedTable!!.rows.size)
    assertEquals(3, parsedTable.columnCount)
    assertTrue(parsedTable.rows[0].isHeaderRow)
    assertEquals("STT", parsedTable.rows[0].cells[0].text)
    assertEquals("Dòng một\nDòng hai", parsedTable.rows[1].cells[1].text)
    assertEquals("#DCFCE7", parsedTable.rows[1].cells[2].shadingHex)
    assertEquals(2, parsedTable.rows[2].cells[0].colSpan)
    assertEquals("Tổng kết toàn bộ", parsedTable.rows[2].cells[0].text)
    assertEquals("100%", parsedTable.rows[2].cells[1].text)
    assertEquals("Kết luận sau bảng", output[2].text)
  }

  @Test
  fun `multi sheet xlsx round trip preserves worksheets styles and column widths`() {
    val file = tempFolder.newFile("multi_sheet.xlsx")
    val sheet1 = com.example.data.util.WorksheetData(
      name = "Doanh thu",
      rows = listOf(
        listOf("Tháng", "Số tiền"),
        listOf("T1", "1000"),
        listOf("T2", "2500"),
        listOf("Tổng", "=SUM(B2:B3)"),
      ),
      styles = mapOf(
        (0 to 0) to com.example.data.util.CellStyleData(isBold = true, isUnderline = true, fontSizeSp = 15),
        (3 to 1) to com.example.data.util.CellStyleData(
          isBold = true,
          numberFormat = com.example.data.util.CellNumberFormat.ACCOUNTING,
        ),
      ),
      colWidthsDp = mapOf(0 to 140, 1 to 160),
    )
    val sheet2 = com.example.data.util.WorksheetData(
      name = "Ghi chú",
      rows = listOf(
        listOf("Mục", "Trạng thái"),
        listOf("Kiểm toán", "Hoàn tất"),
      ),
    )
    val workbook = SpreadsheetModel(
      sheetName = sheet1.name,
      rows = sheet1.rows,
      styles = sheet1.styles,
      sheets = listOf(sheet1, sheet2),
      activeSheetIndex = 1,
    )

    OfficeXmlCodec.writeXlsx(file, workbook)
    val readBack = OfficeXmlCodec.readXlsx(file)

    val allSheets = readBack.allWorksheets()
    assertEquals(2, allSheets.size)
    assertEquals("Doanh thu", allSheets[0].name)
    assertEquals("Ghi chú", allSheets[1].name)
    assertEquals("=SUM(B2:B3)", allSheets[0].rows[3][1])
    assertEquals("Hoàn tất", allSheets[1].rows[1][1])
    assertEquals(1, readBack.activeSheetIndex)
    assertTrue(allSheets[0].styles[0 to 0]?.isUnderline == true)
    assertEquals(140, allSheets[0].colWidthsDp[0])
  }

  @Test
  fun `rich pptx round trip preserves transitions animations shapes tables and notes`() {
    val file = tempFolder.newFile("rich_deck.pptx")
    val deck = PresentationModel(
      theme = com.example.data.util.SlideThemeStyle.MIDNIGHT_PRO,
      transition = com.example.data.util.SlideTransitionType.CUBE_3D,
      autoAdvanceSeconds = 5,
      loopContinuously = true,
      showFooter = true,
      footerText = "Edu Office PC",
      slides = listOf(
        SlideData(
          id = "s_0",
          title = "Báo cáo tổng kết",
          subtitle = "Học kỳ I",
          layoutKind = com.example.data.util.SlideLayoutKind.SECTION_HEADER,
          transition = com.example.data.util.SlideTransitionType.FLIP_3D,
          transitionDirection = com.example.data.util.SlideTransitionDirection.FROM_BOTTOM,
          transitionDurationMs = 750,
          entranceAnimation = com.example.data.util.SlideEntranceAnimation.BOUNCE,
          emphasisAnimation = com.example.data.util.SlideEmphasisAnimation.PULSE,
          animationTrigger = com.example.data.util.SlideAnimationTrigger.ON_CLICK,
          noteText = "Ghi chú cho diễn giả slide 1",
          shapes = listOf(
            com.example.data.util.SlideShapeItem(
              id = "sh1",
              kind = com.example.data.util.SlideShapeKind.STAR_HIGHLIGHT,
              text = "Đạt 100% KPI",
            )
          ),
          tableRows = listOf(
            listOf("Chỉ tiêu", "Kết quả"),
            listOf("Điểm TB", "9.2"),
          ),
          isHidden = false,
        ),
      ),
    )

    OfficeXmlCodec.writePptx(file, deck)
    val readBack = OfficeXmlCodec.readPptx(file)

    assertEquals(com.example.data.util.SlideThemeStyle.MIDNIGHT_PRO, readBack.theme)
    assertEquals(com.example.data.util.SlideTransitionType.CUBE_3D, readBack.transition)
    assertTrue(readBack.loopContinuously)
    assertEquals(5, readBack.autoAdvanceSeconds)
    assertEquals(1, readBack.slides.size)
    val s0 = readBack.slides[0]
    assertEquals(com.example.data.util.SlideTransitionType.FLIP_3D, s0.transition)
    assertEquals(com.example.data.util.SlideEntranceAnimation.BOUNCE, s0.entranceAnimation)
    assertEquals(com.example.data.util.SlideEmphasisAnimation.PULSE, s0.emphasisAnimation)
    assertEquals("Ghi chú cho diễn giả slide 1", s0.noteText)
    assertEquals(1, s0.shapes.size)
    assertEquals("Đạt 100% KPI", s0.shapes[0].text)
    assertEquals(2, s0.tableRows.size)
  }

  @Test
  fun `expanded formula evaluator handles COUNTIF SUMIF MEDIAN CONCAT VLOOKUP and absolute refs`() {
    val grid = listOf(
      listOf("A10", "10", "=COUNTIF(B1:B4, \">=10\")", "=SUMIF(B1:B4, \">5\")"),
      listOf("B20", "20", "=MEDIAN(B1:B3)", "=VLOOKUP(\"B20\", A1:B4, 2, FALSE)"),
      listOf("C30", "30", "=CONCAT(A1, \"-\", B1)", "=UPPER(\"excel\")"),
      listOf("D04", "4", "=\$B\$1+\$B\$2", "=POWER(2, 3)"),
    )
    assertEquals("3", FormulaEvaluator.evaluateCell(0, 2, grid))
    assertEquals("60", FormulaEvaluator.evaluateCell(0, 3, grid))
    assertEquals("20", FormulaEvaluator.evaluateCell(1, 2, grid))
    assertEquals("20", FormulaEvaluator.evaluateCell(1, 3, grid))
    assertEquals("A10-10", FormulaEvaluator.evaluateCell(2, 2, grid))
    assertEquals("EXCEL", FormulaEvaluator.evaluateCell(2, 3, grid))
    assertEquals("30", FormulaEvaluator.evaluateCell(3, 2, grid))
    assertEquals("8", FormulaEvaluator.evaluateCell(3, 3, grid))
  }
}
