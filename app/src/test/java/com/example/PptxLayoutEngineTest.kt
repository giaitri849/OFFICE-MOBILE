package com.example

import com.example.data.util.PptxBackground
import com.example.data.util.PptxFill
import com.example.data.util.PptxHtmlRenderer
import com.example.data.util.PptxImageElement
import com.example.data.util.PptxLayoutParser
import com.example.data.util.PptxShapeElement
import com.example.data.util.PptxTableElement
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

class PptxLayoutEngineTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var prevProvider: () -> XmlPullParser

  @Before
  fun setUp() {
    prevProvider = PptxLayoutParser.pullParserProvider
    PptxLayoutParser.pullParserProvider = { JvmDomXmlPullParser() }
  }

  @After
  fun tearDown() {
    PptxLayoutParser.pullParserProvider = prevProvider
  }

  @Test
  fun parsesPptxDimensionsThemeLayoutMediaTableShapesNotesAndCleansCache() {
    val pptxFile = tempFolder.newFile("pc_layout_demo.pptx")
    val cacheDir = tempFolder.newFolder("app_cache")

    // Minimal 1x1 PNG bytes
    val tinyPng = byteArrayOf(
      0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
      0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
      0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
      0x08, 0x02, 0x00, 0x00, 0x00, 0x90.toByte(), 0x77, 0x53, 0xDE.toByte(),
      0x00, 0x00, 0x00, 0x0C, 0x49, 0x44, 0x41, 0x54,
      0x08, 0xD7.toByte(), 0x63, 0xF8.toByte(), 0xCF.toByte(), 0xC0.toByte(), 0x00, 0x00,
      0x03, 0x01, 0x01, 0x00, 0x18, 0xDD.toByte(), 0x8D.toByte(), 0xB0.toByte(),
      0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
      0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
    )

    val zipBytes = buildZip(
      mapOf(
        "ppt/presentation.xml" to """
          <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <p:sldIdLst><p:sldId id="256" r:id="rId2"/></p:sldIdLst>
            <p:sldSz cx="9144000" cy="6858000"/>
          </p:presentation>
        """.trimIndent().toByteArray(),
        "ppt/_rels/presentation.xml.rels" to """
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId2" Target="slides/slide1.xml"/>
          </Relationships>
        """.trimIndent().toByteArray(),
        "ppt/theme/theme1.xml" to """
          <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <a:themeElements>
              <a:clrScheme name="Edu">
                <a:dk1><a:srgbClr val="112233"/></a:dk1>
                <a:lt1><a:srgbClr val="FAFAFA"/></a:lt1>
                <a:accent1><a:srgbClr val="1A73E8"/></a:accent1>
              </a:clrScheme>
              <a:fontScheme name="Edu">
                <a:majorFont><a:latin typeface="Be Vietnam Pro"/></a:majorFont>
                <a:minorFont><a:latin typeface="Roboto"/></a:minorFont>
              </a:fontScheme>
            </a:themeElements>
          </a:theme>
        """.trimIndent().toByteArray(),
        "ppt/slideMasters/slideMaster1.xml" to """
          <p:sldMaster xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                       xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <p:cSld>
              <p:bg>
                <p:bgPr>
                  <a:gradFill>
                    <a:gsLst>
                      <a:gs pos="0"><a:srgbClr val="FFFFFF"/></a:gs>
                      <a:gs pos="100000"><a:srgbClr val="E2E8F0"/></a:gs>
                    </a:gsLst>
                    <a:lin ang="5400000"/>
                  </a:gradFill>
                </p:bgPr>
              </p:bg>
              <p:spTree/>
            </p:cSld>
            <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1"/>
          </p:sldMaster>
        """.trimIndent().toByteArray(),
        "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to """
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Target="../slideMasters/slideMaster1.xml"/>
          </Relationships>
        """.trimIndent().toByteArray(),
        "ppt/slideLayouts/slideLayout1.xml" to """
          <p:sldLayout xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                       xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <p:cSld>
              <p:spTree>
                <p:sp>
                  <p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                  <p:spPr>
                    <a:xfrm><a:off x="600000" y="300000"/><a:ext cx="8000000" cy="1200000"/></a:xfrm>
                  </p:spPr>
                </p:sp>
              </p:spTree>
            </p:cSld>
          </p:sldLayout>
        """.trimIndent().toByteArray(),
        "ppt/slides/_rels/slide1.xml.rels" to """
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rIdLayout" Target="../slideLayouts/slideLayout1.xml"/>
            <Relationship Id="rIdImg" Target="../media/image1.png"/>
            <Relationship Id="rIdNotes" Target="../notesSlides/notesSlide1.xml"/>
          </Relationships>
        """.trimIndent().toByteArray(),
        "ppt/slides/slide1.xml" to """
          <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                 xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                 xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <p:cSld>
              <p:spTree>
                <p:sp>
                  <p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                  <p:spPr/>
                  <p:txBody>
                    <a:bodyPr anchor="ctr"/>
                    <a:p>
                      <a:pPr algn="ctr"/>
                      <a:r>
                        <a:rPr sz="3600" b="1"><a:solidFill><a:schemeClr val="accent1"/></a:solidFill></a:rPr>
                        <a:t>Bài giảng &lt;Toán&gt; 12</a:t>
                      </a:r>
                    </a:p>
                  </p:txBody>
                </p:sp>
                <p:sp>
                  <p:spPr>
                    <a:xfrm rot="900000"><a:off x="700000" y="2000000"/><a:ext cx="3000000" cy="1400000"/></a:xfrm>
                    <a:prstGeom prst="roundRect"/>
                    <a:solidFill><a:srgbClr val="F59E0B"/></a:solidFill>
                  </p:spPr>
                </p:sp>
                <p:pic>
                  <p:blipFill><a:blip r:embed="rIdImg"/></p:blipFill>
                  <p:spPr>
                    <a:xfrm><a:off x="4200000" y="2000000"/><a:ext cx="2500000" cy="1800000"/></a:xfrm>
                  </p:spPr>
                </p:pic>
                <p:graphicFrame>
                  <p:xfrm><a:off x="700000" y="4200000"/><a:ext cx="7600000" cy="1800000"/></p:xfrm>
                  <a:graphic><a:graphicData>
                    <a:tbl>
                      <a:tblPr firstRow="1" bandRow="1"/>
                      <a:tblGrid><a:gridCol w="3800000"/><a:gridCol w="3800000"/></a:tblGrid>
                      <a:tr h="900000">
                        <a:tc gridSpan="2"><a:txBody><a:p><a:r><a:t>Tổng kết</a:t></a:r></a:p></a:txBody></a:tc>
                        <a:tc hMerge="1"/>
                      </a:tr>
                    </a:tbl>
                  </a:graphicData></a:graphic>
                </p:graphicFrame>
              </p:spTree>
            </p:cSld>
            <p:transition spd="med"><p:push/></p:transition>
          </p:sld>
        """.trimIndent().toByteArray(),
        "ppt/notesSlides/notesSlide1.xml" to """
          <p:notes xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <p:cSld><p:spTree><p:sp>
              <p:txBody><a:p><a:r><a:t>Nhớ nhấn mạnh định lý chính</a:t></a:r></a:p></p:txBody>
            </p:sp></p:spTree></p:cSld>
          </p:notes>
        """.trimIndent().toByteArray(),
        "ppt/media/image1.png" to tinyPng,
      )
    )
    pptxFile.writeBytes(zipBytes)

    val deck = PptxLayoutParser.parsePptx(pptxFile, cacheDir, "pc_layout_demo.pptx")
    assertFalse(deck.isLegacyPpt)
    // Verify 4:3 exact sldSz parsing (proves XML was genuinely parsed, not defaulted)
    assertEquals(9144000L, deck.slideWidthEmu)
    assertEquals(6858000L, deck.slideHeightEmu)
    assertEquals(960, deck.canvasWidthPx)
    assertEquals(720, deck.canvasHeightPx)
    assertEquals(1, deck.slides.size)

    val slide = deck.slides.first()
    assertTrue(slide.background is PptxBackground.Gradient)
    assertEquals("Nhớ nhấn mạnh định lý chính", slide.speakerNotes)
    assertEquals("push", slide.transitionType)

    // Title inherited placeholder xfrm from slideLayout1 + accent1 color from theme1
    val titleShape = slide.elements.filterIsInstance<PptxShapeElement>().first()
    assertEquals(600000L, titleShape.xEmu)
    assertEquals(300000L, titleShape.yEmu)
    assertEquals("#1A73E8", titleShape.paragraphs.first().runs.first().colorHex)

    // Rotated rounded shape
    val rounded = slide.elements.filterIsInstance<PptxShapeElement>()[1]
    assertEquals("roundRect", rounded.presetGeom)
    assertEquals(15f, rounded.rotationDeg, 0.01f)
    assertTrue(rounded.fill is PptxFill.Solid)

    // Extracted image cached on disk
    val imgEl = slide.elements.filterIsInstance<PptxImageElement>().first()
    val cachePath = deck.cacheDirPath
    assertNotNull(cachePath)
    assertTrue(File(cachePath!!, imgEl.mediaFileName).exists())

    // Table with gridSpan="2"
    val tableEl = slide.elements.filterIsInstance<PptxTableElement>().first()
    assertEquals(2, tableEl.rows.first().cells.first().gridSpan)

    // Offline HTML generation check (zero CDN, escaped HTML, colspan, local media prefix)
    val html = PptxHtmlRenderer.renderSlideDocument(deck, slide, isSlideshow = true)
    assertTrue(html.contains("width: 960px"))
    assertTrue(html.contains("height: 720px"))
    assertTrue(html.contains("colspan=\"2\""))
    assertTrue(html.contains("${PptxHtmlRenderer.LOCAL_MEDIA_PREFIX}${imgEl.mediaFileName}"))
    assertTrue(html.contains("Bài giảng &lt;Toán&gt; 12"))
    assertFalse(html.contains("cdn."))
    assertFalse(html.contains("googleapis.com"))

    // Automatic cache cleanup
    PptxLayoutParser.cleanupCacheDir(cachePath, cacheDir)
    assertFalse(File(cachePath).exists())
  }

  @Test
  fun detectsLegacyBinaryPptSafely() {
    val legacyPpt = tempFolder.newFile("old_presentation.ppt")
    val cacheDir = tempFolder.newFolder("cache_legacy")
    legacyPpt.writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte()))

    val result = PptxLayoutParser.parsePptx(legacyPpt, cacheDir, "old_presentation.ppt")
    assertTrue(result.isLegacyPpt)
    assertTrue(result.slides.isEmpty())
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

/**
 * Test-only XmlPullParser backed by standard JDK DOM DocumentBuilderFactory so JVM unit tests
 * execute the exact same XmlPullParser traversal as Android's android.util.Xml.newPullParser().
 */
private class JvmDomXmlPullParser : XmlPullParser {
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
