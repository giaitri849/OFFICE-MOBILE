package com.example

import com.example.data.remote.DriveWordDownloader
import com.example.data.util.DocxPageSetup
import com.example.data.util.DocxParagraphBlock
import com.example.data.util.DocxParseResult
import com.example.data.util.DocxPcHtmlRenderer
import com.example.data.util.DocxPcParser
import com.example.data.util.DocxTableBlock
import com.example.data.util.SharedLinkParser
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

class DocxPcEngineTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var prevProvider: () -> XmlPullParser

  @Before
  fun setUp() {
    prevProvider = DocxPcParser.pullParserProvider
    DocxPcParser.pullParserProvider = { DocxJvmDomXmlPullParser() }
  }

  @After
  fun tearDown() {
    DocxPcParser.pullParserProvider = prevProvider
  }

  @Test
  fun convertsTwipsAndEmuAccuratelyForA4PageSetup() {
    assertEquals(794, DocxPageSetup.twipsToPx(11906))
    assertEquals(1123, DocxPageSetup.twipsToPx(16838))
    assertEquals(96, DocxPageSetup.twipsToPx(1440))
    assertEquals(96, DocxPageSetup.emuToPx(914400L))
  }

  @Test
  fun extractsDriveAndGoogleDocsFileIdsAccurately() {
    val docsUrl = "https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQrStUvWxYz012345/edit?usp=sharing"
    val driveUrl = "https://drive.google.com/file/d/9ZxYwVuTsRqPoNmLkJiHgFeDcBa98765/view?usp=drive_link"

    assertTrue(SharedLinkParser.isGoogleDocUrl(docsUrl))
    assertFalse(SharedLinkParser.isGoogleDocUrl(driveUrl))
    assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz012345", DriveWordDownloader.extractFileId(docsUrl))
    assertEquals("9ZxYwVuTsRqPoNmLkJiHgFeDcBa98765", DriveWordDownloader.extractFileId(driveUrl))
    assertEquals(
      "https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQrStUvWxYz012345/export?format=docx",
      SharedLinkParser.buildGoogleDocExportDocxUrl("1AbCdEfGhIjKlMnOpQrStUvWxYz012345"),
    )
  }

  @Test
  fun parsesCompleteOoxmlDocxWithStylesListsTablesMergesImagesHeaderFooterAndOfflineHtml() {
    val cacheRoot = tempFolder.newFolder("app_cache")
    val docxFile = tempFolder.newFile("bao_cao_chuan_pc.docx")

    // Minimal valid 1x1 PNG
    val tinyPng = byteArrayOf(
      0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
      0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
      0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
      0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4.toByte(),
      0x89.toByte(), 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E,
      0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
    )

    val zipBytes = buildZip(
      mapOf(
        "word/styles.xml" to """
          <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
            <w:docDefaults>
              <w:rPrDefault>
                <w:rPr>
                  <w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman"/>
                  <w:sz w:val="26"/>
                </w:rPr>
              </w:rPrDefault>
            </w:docDefaults>
            <w:style w:type="paragraph" w:styleId="Normal">
              <w:name w:val="Normal"/>
              <w:rPr>
                <w:rFonts w:ascii="Times New Roman"/>
                <w:sz w:val="26"/>
              </w:rPr>
            </w:style>
            <w:style w:type="paragraph" w:styleId="Heading1">
              <w:name w:val="Heading 1"/>
              <w:basedOn w:val="Normal"/>
              <w:pPr>
                <w:jc w:val="center"/>
                <w:outlineLvl w:val="0"/>
              </w:pPr>
              <w:rPr>
                <w:b/>
                <w:sz w:val="36"/>
                <w:color w:val="1E3A8A"/>
              </w:rPr>
            </w:style>
          </w:styles>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "word/numbering.xml" to """
          <w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
            <w:abstractNum w:abstractNumId="1">
              <w:lvl w:ilvl="0">
                <w:numFmt w:val="bullet"/>
                <w:lvlText w:val="•"/>
              </w:lvl>
            </w:abstractNum>
            <w:abstractNum w:abstractNumId="2">
              <w:lvl w:ilvl="0">
                <w:start w:val="1"/>
                <w:numFmt w:val="decimal"/>
                <w:lvlText w:val="%1."/>
              </w:lvl>
            </w:abstractNum>
            <w:num w:numId="10"><w:abstractNumId w:val="1"/></w:num>
            <w:num w:numId="20"><w:abstractNumId w:val="2"/></w:num>
          </w:numbering>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "word/_rels/document.xml.rels" to """
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rIdImg1" Target="media/image1.png"/>
            <Relationship Id="rIdHdr1" Target="header1.xml"/>
            <Relationship Id="rIdFtr1" Target="footer1.xml"/>
          </Relationships>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "word/header1.xml" to """
          <w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
            <w:p><w:r><w:t>SỞ GIÁO DỤC VÀ ĐÀO TẠO</w:t></w:r></w:p>
          </w:hdr>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "word/footer1.xml" to """
          <w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
            <w:p><w:pPr><w:jc w:val="right"/></w:pPr><w:r><w:t>Trang 1 / 1</w:t></w:r></w:p>
          </w:ftr>
        """.trimIndent().toByteArray(Charsets.UTF_8),
        "word/media/image1.png" to tinyPng,
        "word/document.xml" to """
          <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                      xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                      xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <w:body>
              <w:tbl>
                <w:tblPr>
                  <w:tblW w:w="5000" w:type="pct"/>
                  <w:tblBorders>
                    <w:top w:val="none"/>
                    <w:left w:val="none"/>
                    <w:bottom w:val="none"/>
                    <w:right w:val="none"/>
                    <w:insideH w:val="none"/>
                    <w:insideV w:val="none"/>
                  </w:tblBorders>
                </w:tblPr>
                <w:tblGrid><w:gridCol w:w="4500"/><w:gridCol w:w="4500"/></w:tblGrid>
                <w:tr>
                  <w:tc><w:p><w:r><w:t>CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</w:t></w:r></w:p></w:tc>
                  <w:tc><w:p><w:r><w:t>Độc lập - Tự do - Hạnh phúc</w:t></w:r></w:p></w:tc>
                </w:tr>
              </w:tbl>
              <w:p>
                <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                <w:r><w:t>BÁO CÁO KẾT QUẢ HỌC TẬP</w:t></w:r>
              </w:p>
              <w:p>
                <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="10"/></w:numPr></w:pPr>
                <w:r><w:rPr><w:b/><w:highlight w:val="yellow"/></w:rPr><w:t>Mục đầu dòng tiếng Việt</w:t></w:r>
              </w:p>
              <w:p>
                <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="20"/></w:numPr></w:pPr>
                <w:r><w:t>Bước thứ nhất</w:t></w:r>
              </w:p>
              <w:p>
                <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="20"/></w:numPr></w:pPr>
                <w:r><w:t>Bước thứ hai</w:t></w:r>
              </w:p>
              <w:tbl>
                <w:tblPr>
                  <w:tblW w:w="5000" w:type="pct"/>
                  <w:tblBorders>
                    <w:top w:val="single" w:sz="6" w:color="334155"/>
                    <w:left w:val="single" w:sz="6" w:color="334155"/>
                    <w:bottom w:val="single" w:sz="6" w:color="334155"/>
                    <w:right w:val="single" w:sz="6" w:color="334155"/>
                    <w:insideH w:val="single" w:sz="4" w:color="CBD5E1"/>
                    <w:insideV w:val="single" w:sz="4" w:color="CBD5E1"/>
                  </w:tblBorders>
                </w:tblPr>
                <w:tblGrid><w:gridCol w:w="3000"/><w:gridCol w:w="3000"/><w:gridCol w:w="3000"/></w:tblGrid>
                <w:tr>
                  <w:tc>
                    <w:tcPr><w:vMerge w:val="restart"/><w:shd w:fill="E2E8F0"/></w:tcPr>
                    <w:p><w:r><w:t>STT</w:t></w:r></w:p>
                  </w:tc>
                  <w:tc>
                    <w:tcPr><w:gridSpan w:val="2"/><w:shd w:fill="E2E8F0"/></w:tcPr>
                    <w:p><w:r><w:t>Thông tin học sinh</w:t></w:r></w:p>
                  </w:tc>
                </w:tr>
                <w:tr>
                  <w:tc><w:tcPr><w:vMerge/></w:tcPr><w:p/></w:tc>
                  <w:tc><w:p><w:r><w:t>Họ tên</w:t></w:r></w:p></w:tc>
                  <w:tc><w:p><w:r><w:t>Điểm TB</w:t></w:r></w:p></w:tc>
                </w:tr>
              </w:tbl>
              <w:p>
                <w:r>
                  <w:drawing>
                    <wp:inline>
                      <wp:extent cx="9144000" cy="4572000"/>
                      <wp:docPr id="1" name="BieuDo" descr="Biểu đồ kết quả"/>
                      <a:blip r:embed="rIdImg1"/>
                    </wp:inline>
                  </w:drawing>
                </w:r>
              </w:p>
              <w:sectPr>
                <w:headerReference w:type="default" r:id="rIdHdr1"/>
                <w:footerReference w:type="default" r:id="rIdFtr1"/>
                <w:pgSz w:w="11906" w:h="16838"/>
                <w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1701" w:header="720" w:footer="720"/>
              </w:sectPr>
            </w:body>
          </w:document>
        """.trimIndent().toByteArray(Charsets.UTF_8),
      )
    )
    docxFile.writeBytes(zipBytes)

    val parsed = DocxPcParser.parseDocxFile(docxFile, cacheRoot, "Báo cáo chuẩn PC.docx")
    assertTrue("Expected DocxParseResult.Success but got $parsed", parsed is DocxParseResult.Success)
    val doc = (parsed as DocxParseResult.Success).document

    // Page setup & header/footer checks
    assertEquals(794, doc.pageSetup.pageWidthPx)
    assertEquals(1123, doc.pageSetup.pageHeightPx)
    assertEquals(113, doc.pageSetup.marginLeftPx) // 1701 * 96 / 1440 = 113.4 -> 113
    assertEquals(1, doc.headers.size)
    assertEquals(1, doc.footers.size)

    // Heading TOC extraction
    assertEquals(1, doc.headings.size)
    assertEquals(1, doc.headings[0].level)
    assertEquals("BÁO CÁO KẾT QUẢ HỌC TẬP", doc.headings[0].title)

    // Lists check
    val listParas = doc.blocks.filterIsInstance<DocxParagraphBlock>().filter { !it.listMarker.isNullOrBlank() }
    assertEquals(3, listParas.size)
    assertEquals("•", listParas[0].listMarker)
    assertEquals("1.", listParas[1].listMarker)
    assertEquals("2.", listParas[2].listMarker)

    // Tables check (1 borderless header table + 1 merged data table)
    val tables = doc.blocks.filterIsInstance<DocxTableBlock>()
    assertEquals(2, tables.size)
    assertTrue(tables[0].tableBorders.top?.isNone == true)
    assertEquals(2, tables[1].rows[0].cells[0].rowSpan)
    assertEquals(2, tables[1].rows[0].cells[1].colSpan)

    // Embedded image extracted to temp cache (clamped to contentWidthPx)
    val mediaDirPath = doc.mediaCacheDirPath
    assertNotNull(mediaDirPath)
    assertTrue(File(mediaDirPath!!, "image1.png").exists())
    val imgRun = doc.blocks.filterIsInstance<DocxParagraphBlock>()
      .flatMap { it.runs }
      .firstOrNull { it.image != null }
    assertNotNull(imgRun?.image)
    assertTrue(imgRun!!.image!!.widthPx <= doc.pageSetup.contentWidthPx)

    // Offline HTML rendering checks (Mobile Reflow only + smooth horizontal table swipe)
    val html = DocxPcHtmlRenderer.renderDocumentHtml(doc, isDarkTheme = false)
    assertTrue(html.contains("mode-reflow"))
    assertFalse(html.contains("mode-print"))
    assertTrue(html.contains("'Times New Roman'"))
    assertTrue(html.contains("""colspan="2""""))
    assertTrue(html.contains("""rowspan="2""""))
    assertTrue(html.contains("border-top:none;"))
    assertTrue(html.contains("https://docx.local/media/image1.png"))
    assertTrue(html.contains("SỞ GIÁO DỤC VÀ ĐÀO TẠO"))
    assertTrue(html.contains("Trang 1 / 1"))
    assertTrue(html.contains("table-wrap"))
    assertTrue(html.contains("overflow-x: auto;"))
    assertTrue(html.contains("width: max-content;"))
    assertTrue(html.contains("touch-action: pan-x pan-y;"))
    assertTrue(html.contains("window.searchDocument"))
    assertTrue(html.contains("window.scrollToHeading"))

    // 100% offline verification: NO external HTTP/HTTPS CDN links outside https://docx.local/
    val externalUrls = Regex("""https?://[^\s"'<>]+""")
      .findAll(html)
      .map { it.value }
      .filterNot { it.startsWith(DocxPcHtmlRenderer.LOCAL_BASE_URL) }
      .toList()
    assertTrue("Found forbidden external URLs in offline Word HTML: $externalUrls", externalUrls.isEmpty())

    // Media cache cleanup verification
    DocxPcParser.cleanupMediaCacheDir(mediaDirPath, cacheRoot)
    assertFalse("Temp media cache directory should be deleted on cleanup", File(mediaDirPath).exists())
  }

  @Test
  fun detectsLegacyOle2DocAndHtmlResponsesSafelyWithoutCrashing() {
    val cacheRoot = tempFolder.newFolder("cache_safety")

    val legacyFile = tempFolder.newFile("cu_97_2003.doc")
    legacyFile.writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()))
    val legacyResult = DocxPcParser.parseDocxFile(legacyFile, cacheRoot, "cu_97_2003.doc")
    assertTrue(legacyResult is DocxParseResult.LegacyDoc)

    val htmlFile = tempFolder.newFile("private_drive_redirect.docx")
    htmlFile.writeText("<!DOCTYPE html><html><head><title>Sign in - Google Accounts</title></head><body>accounts.google.com</body></html>")
    val htmlResult = DocxPcParser.parseDocxFile(htmlFile, cacheRoot, "private_drive_redirect.docx")
    assertTrue(htmlResult is DocxParseResult.InvalidOrHtml)
    assertTrue((htmlResult as DocxParseResult.InvalidOrHtml).looksLikeHtml)
  }

  private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      entries.forEach { (name, bytes) ->
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
      }
    }
    return baos.toByteArray()
  }
}

/**
 * Pure-JVM DOM-backed XmlPullParser adapter so DocxPcParser can be unit-tested on the host JVM
 * without requiring Android's Xml.newPullParser() runtime.
 */
private class DocxJvmDomXmlPullParser : XmlPullParser {
  private data class Event(
    val type: Int,
    val depth: Int,
    val name: String? = null,
    val text: String? = null,
    val attrs: List<Pair<String, String>> = emptyList(),
  )

  private var events: List<Event> = listOf(Event(XmlPullParser.START_DOCUMENT, 0))
  private var index = 0

  override fun setInput(inputStream: InputStream, inputEncoding: String?) {
    val factory = DocumentBuilderFactory.newInstance().apply {
      isNamespaceAware = false
    }
    val doc = factory.newDocumentBuilder().parse(inputStream)
    val built = mutableListOf(Event(XmlPullParser.START_DOCUMENT, 0))
    fun walk(node: Node, depth: Int) {
      when (node.nodeType) {
        Node.ELEMENT_NODE -> {
          val el = node as Element
          val attrs = mutableListOf<Pair<String, String>>()
          val map = el.attributes
          for (i in 0 until map.length) {
            val a = map.item(i)
            attrs.add(a.nodeName to a.nodeValue)
          }
          built.add(Event(XmlPullParser.START_TAG, depth, name = el.nodeName, attrs = attrs))
          val children = el.childNodes
          for (i in 0 until children.length) {
            walk(children.item(i), depth + 1)
          }
          built.add(Event(XmlPullParser.END_TAG, depth, name = el.nodeName))
        }
        Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
          val v = node.nodeValue.orEmpty()
          if (v.isNotEmpty()) {
            built.add(Event(XmlPullParser.TEXT, depth, text = v))
          }
        }
      }
    }
    walk(doc.documentElement, 1)
    built.add(Event(XmlPullParser.END_DOCUMENT, 0))
    events = built
    index = 0
  }

  override fun next(): Int {
    if (index < events.lastIndex) index++
    return events[index].type
  }

  override fun getEventType(): Int = events[index].type
  override fun getDepth(): Int = events[index].depth
  override fun getName(): String? = events[index].name
  override fun getText(): String? = events[index].text
  override fun getAttributeCount(): Int = events[index].attrs.size
  override fun getAttributeName(i: Int): String = events[index].attrs[i].first
  override fun getAttributeValue(i: Int): String = events[index].attrs[i].second
  override fun getAttributeValue(namespace: String?, name: String?): String? =
    events[index].attrs.firstOrNull { it.first == name }?.second

  // Unused XmlPullParser methods
  override fun setFeature(name: String?, state: Boolean) = Unit
  override fun getFeature(name: String?): Boolean = false
  override fun setProperty(name: String?, value: Any?) = Unit
  override fun getProperty(name: String?): Any? = null
  override fun setInput(inReader: Reader?) = Unit
  override fun getInputEncoding(): String = "UTF-8"
  override fun defineEntityReplacementText(entityName: String?, replacementText: String?) = Unit
  override fun getNamespaceCount(depth: Int): Int = 0
  override fun getNamespacePrefix(pos: Int): String? = null
  override fun getNamespaceUri(pos: Int): String? = null
  override fun getNamespace(prefix: String?): String? = null
  override fun getPositionDescription(): String = ""
  override fun getLineNumber(): Int = -1
  override fun getColumnNumber(): Int = -1
  override fun isWhitespace(): Boolean = text?.isBlank() == true
  override fun getTextCharacters(holderForStartAndLength: IntArray?): CharArray = text.orEmpty().toCharArray()
  override fun getNamespace(): String = ""
  override fun getPrefix(): String? = null
  override fun isEmptyElementTag(): Boolean = false
  override fun getAttributeNamespace(index: Int): String = ""
  override fun getAttributePrefix(index: Int): String? = null
  override fun getAttributeType(index: Int): String = "CDATA"
  override fun isAttributeDefault(index: Int): Boolean = false
  override fun nextToken(): Int = next()
  override fun require(type: Int, namespace: String?, name: String?) = Unit
  override fun nextText(): String = ""
  override fun nextTag(): Int = next()
}
