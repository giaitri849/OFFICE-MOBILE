package com.example

import com.example.data.model.DocumentType
import com.example.data.util.ExternalAppResolver
import com.example.data.util.OfficeXmlCodec
import com.example.data.util.SharedLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LegacyOfficeReaderTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun detectsExtendedTextAndLegacyDocumentTypesAndMimes() {
    assertEquals(
      DocumentType.DOC,
      SharedLinkParser.detectDocumentTypeFromMimeOrName("application/octet-stream", "notes.text"),
    )
    assertEquals(
      DocumentType.DOC,
      SharedLinkParser.detectDocumentTypeFromMimeOrName("application/msword", "bao_cao.doc"),
    )
    assertEquals(
      DocumentType.DOC,
      SharedLinkParser.detectDocumentTypeFromMimeOrName("text/plain", "log_app.log"),
    )
    assertEquals(
      DocumentType.DOC,
      SharedLinkParser.detectDocumentTypeFromMimeOrName("application/rtf", "van_ban.rtf"),
    )
    assertEquals(
      DocumentType.SHEET,
      SharedLinkParser.detectDocumentTypeFromMimeOrName("application/octet-stream", "bang_diem.xls"),
    )
    assertEquals(
      DocumentType.SHEET,
      SharedLinkParser.detectDocumentTypeFromMimeOrName("text/tab-separated-values", "data.tsv"),
    )
    assertEquals(
      DocumentType.SLIDE,
      SharedLinkParser.detectDocumentTypeFromMimeOrName("application/octet-stream", "bai_giang.ppt"),
    )
    assertEquals(
      DocumentType.PDF,
      SharedLinkParser.detectDocumentTypeFromMimeOrName("application/octet-stream", "tailieu.pdf"),
    )

    assertEquals("text/plain", ExternalAppResolver.resolveMimeType("ghi_chu.text", null))
    assertEquals("application/msword", ExternalAppResolver.resolveMimeType("vanban.doc", "application/octet-stream"))
    assertEquals("application/vnd.ms-excel", ExternalAppResolver.resolveMimeType("bang.xls", "application/octet-stream"))
    assertEquals("application/vnd.ms-powerpoint", ExternalAppResolver.resolveMimeType("slide.ppt", null))
    assertEquals("application/pdf", ExternalAppResolver.resolveMimeType("sach.pdf", null))
  }

  @Test
  fun readsPlainTextWithDotTextAndUtf16Bom() {
    val file = tempFolder.newFile("sample.text")
    val content = "# Tiêu đề văn bản\nNội dung tiếng Việt dòng 2"
    val bom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
    file.writeBytes(bom + content.toByteArray(Charsets.UTF_16LE))

    val paragraphs = OfficeXmlCodec.readWordFile(file)
    assertEquals(2, paragraphs.size)
    assertEquals("# Tiêu đề văn bản", paragraphs[0].text)
    assertEquals("Nội dung tiếng Việt dòng 2", paragraphs[1].text)

    val mdFile = tempFolder.newFile("sample.md")
    mdFile.writeText(content, Charsets.UTF_8)
    val mdParagraphs = OfficeXmlCodec.readWordFile(mdFile)
    assertEquals(2, mdParagraphs.size)
    assertTrue(mdParagraphs[0].isHeading)
    assertEquals("Tiêu đề văn bản", mdParagraphs[0].text)
  }

  @Test
  fun readsRtfAndHtmlDisguisedDoc() {
    val rtfFile = tempFolder.newFile("legacy.rtf")
    rtfFile.writeText(
      "{\\rtf1\\ansi{\\fonttbl{\\f0 Arial;}}Gi\\u225?o \\u225?n m\\u7851?u\\par D\\u242?ng th\\u7913? hai}",
      Charsets.US_ASCII,
    )
    val rtfParas = OfficeXmlCodec.readWordFile(rtfFile)
    assertTrue(rtfParas.any { it.text.contains("Giáo án mẫu") })
    assertTrue(rtfParas.any { it.text.contains("Dòng thứ hai") })

    val htmlDoc = tempFolder.newFile("export.doc")
    htmlDoc.writeText("<html><body><h1>Kế hoạch</h1><p>Học kỳ 1</p></body></html>", Charsets.UTF_8)
    val htmlParas = OfficeXmlCodec.readWordFile(htmlDoc)
    assertTrue(htmlParas.any { it.text.contains("Kế hoạch") })
    assertTrue(htmlParas.any { it.text.contains("Học kỳ 1") })
  }

  @Test
  fun readsBinaryOle2WordDocWithPieceTable() {
    val text = "Xin chào Edu Office!\rĐoạn văn bản .doc nhị phân."
    val utf16Text = text.toByteArray(Charsets.UTF_16LE)

    val wordStream = ByteArray(0x400 + utf16Text.size)
    val wBuf = ByteBuffer.wrap(wordStream).order(ByteOrder.LITTLE_ENDIAN)
    wBuf.putShort(0x00, 0xA5EC.toShort()) // FIB wIdent
    wBuf.putShort(0x0A, 0x0200.toShort()) // fWhichTblStm = 1 (1Table)
    wBuf.putInt(0x18, 0x400) // fcMin
    wBuf.putInt(0x4C, text.length) // ccpText
    wBuf.putInt(0x01A2, 0) // fcClx

    // Build Clx: clxt=0x02, cb=16 (4*(1+1) + 8*1), CP[0]=0, CP[1]=text.length, PCD(fc=0x400, Unicode bit30=0)
    val tableStream = ByteArray(21)
    val tBuf = ByteBuffer.wrap(tableStream).order(ByteOrder.LITTLE_ENDIAN)
    tBuf.put(0, 0x02)
    tBuf.putInt(1, 16)
    tBuf.putInt(5, 0)
    tBuf.putInt(9, text.length)
    tBuf.putInt(15, 0x400) // fc at pcdBase(13) + 2 = 15, bit 30 clear => UTF-16LE

    System.arraycopy(utf16Text, 0, wordStream, 0x400, utf16Text.size)

    val oleBytes = buildOle2File(
      mapOf(
        "WordDocument" to wordStream,
        "1Table" to tableStream,
      )
    )
    val docFile = tempFolder.newFile("binary.doc")
    docFile.writeBytes(oleBytes)

    val paragraphs = OfficeXmlCodec.readWordFile(docFile)
    assertTrue(paragraphs.any { it.text.contains("Xin chào Edu Office!") })
    assertTrue(paragraphs.any { it.text.contains("Đoạn văn bản .doc nhị phân.") })
  }

  @Test
  fun readsBinaryOle2Biff8XlsSpreadsheet() {
    val wb = ByteArrayOutputStream()
    fun writeRec(opcode: Int, payload: ByteArray) {
      val hdr = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
      hdr.putShort(opcode.toShort())
      hdr.putShort(payload.size.toShort())
      wb.write(hdr.array())
      wb.write(payload)
    }

    // Workbook Globals BOF (dt=0x0005)
    writeRec(0x0809, shortArrayToLe(0x0600, 0x0005))
    // BOUNDSHEET: sheet name "Diem" (short 1-byte)
    val sheetName = "Diem".toByteArray(Charsets.ISO_8859_1)
    val bsPayload = ByteArray(8 + sheetName.size)
    bsPayload[6] = sheetName.size.toByte()
    bsPayload[7] = 0x00
    System.arraycopy(sheetName, 0, bsPayload, 8, sheetName.size)
    writeRec(0x0085, bsPayload)

    // SST with 2 strings: "Họ tên", "Điểm"
    val sstOut = ByteArrayOutputStream()
    sstOut.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(2).putInt(2).array())
    for (s in listOf("Họ tên", "Điểm")) {
      val b = s.toByteArray(Charsets.UTF_16LE)
      sstOut.write(byteArrayOf((s.length and 0xFF).toByte(), ((s.length ushr 8) and 0xFF).toByte(), 0x01))
      sstOut.write(b)
    }
    writeRec(0x00FC, sstOut.toByteArray())
    writeRec(0x000A, ByteArray(0)) // Globals EOF

    // Worksheet 1 BOF (dt=0x0010)
    writeRec(0x0809, shortArrayToLe(0x0600, 0x0010))
    // LABELSST (0,0) -> sst[0]
    writeRec(0x00FD, ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).putShort(0).putShort(0).putShort(0).putInt(0).array())
    // LABELSST (0,1) -> sst[1]
    writeRec(0x00FD, ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).putShort(0).putShort(1).putShort(0).putInt(1).array())
    // NUMBER (1,1) -> 9.5
    writeRec(0x0203, ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN).putShort(1).putShort(1).putShort(0).putDouble(9.5).array())
    // RK integer (2,1) -> 10 ((10 shl 2) or 2)
    writeRec(0x027E, ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).putShort(2).putShort(1).putShort(0).putInt((10 shl 2) or 0x02).array())
    writeRec(0x000A, ByteArray(0)) // Worksheet EOF

    val xlsFile = tempFolder.newFile("scores.xls")
    xlsFile.writeBytes(buildOle2File(mapOf("Workbook" to wb.toByteArray())))

    val sheet = OfficeXmlCodec.readSpreadsheetFile(xlsFile)
    assertEquals("Diem", sheet.sheetName)
    assertEquals("Họ tên", sheet.rows[0][0])
    assertEquals("Điểm", sheet.rows[0][1])
    assertEquals("9.5", sheet.rows[1][1])
    assertEquals("10", sheet.rows[2][1])
  }

  @Test
  fun readsBinaryOle2PptPresentation() {
    fun rec(verInst: Int, type: Int, payload: ByteArray): ByteArray {
      return ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(verInst.toShort())
        .putShort(type.toShort())
        .putInt(payload.size)
        .put(payload)
        .array()
    }

    val slide1Persist = rec(0x0000, 0x03F3, ByteArray(20))
    val slide1Title = rec(0x0000, 0x0FA0, "Bài giảng AI".toByteArray(Charsets.UTF_16LE))
    val slide1Body = rec(0x0000, 0x0FA0, "Giới thiệu mô hình".toByteArray(Charsets.UTF_16LE))
    val slide2Persist = rec(0x0000, 0x03F3, ByteArray(20))
    val slide2Title = rec(0x0000, 0x0FA8, "Slide 2".toByteArray(Charsets.ISO_8859_1))

    val slwtBody = ByteArrayOutputStream().apply {
      write(slide1Persist)
      write(slide1Title)
      write(slide1Body)
      write(slide2Persist)
      write(slide2Title)
    }.toByteArray()

    // SlideListWithText (recVer=0xF container, recInst=0 => 0x000F)
    val slideListWithText = rec(0x000F, 0x0FF0, slwtBody)
    // DocumentContainer (0x03E8, recVer=0xF)
    val docContainer = rec(0x000F, 0x03E8, slideListWithText)

    val pptFile = tempFolder.newFile("lesson.ppt")
    pptFile.writeBytes(buildOle2File(mapOf("PowerPoint Document" to docContainer)))

    val deck = OfficeXmlCodec.readPresentationFile(pptFile)
    assertEquals(2, deck.slides.size)
    assertEquals("Bài giảng AI", deck.slides[0].title)
    assertEquals(listOf("Giới thiệu mô hình"), deck.slides[0].bodyLines)
    assertEquals("Slide 2", deck.slides[1].title)
  }

  private fun shortArrayToLe(vararg values: Int): ByteArray {
    val b = ByteBuffer.allocate(values.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    values.forEach { b.putShort(it.toShort()) }
    return b.array()
  }

  /**
   * Minimal valid OLE2 Compound File writer (512-byte sectors) so binary unit tests use genuine CFBF containers.
   */
  private fun buildOle2File(streams: Map<String, ByteArray>): ByteArray {
    val sectorSize = 512
    val streamEntries = streams.entries.toList()
    val dataSectorLists = mutableListOf<List<ByteArray>>()
    val dirEntriesData = mutableListOf<Triple<String, Int, Int>>() // name, startSector, size

    var nextSector = 0
    for ((name, rawData) in streamEntries) {
      // Force >= 4096 bytes padded in sectors (or mark miniCutoff higher so regular FAT always applies cleanly)
      val chunks = mutableListOf<ByteArray>()
      if (rawData.isEmpty()) {
        dirEntriesData.add(Triple(name, -2, 0))
      } else {
        val start = nextSector
        var pos = 0
        while (pos < rawData.size) {
          val sector = ByteArray(sectorSize)
          val take = minOf(sectorSize, rawData.size - pos)
          System.arraycopy(rawData, pos, sector, 0, take)
          chunks.add(sector)
          pos += take
          nextSector++
        }
        dirEntriesData.add(Triple(name, start, rawData.size))
      }
      dataSectorLists.add(chunks)
    }

    val dirSectorId = nextSector
    nextSector++

    val totalFatEntriesNeeded = nextSector + 1
    val fatSectorCount = (totalFatEntriesNeeded + 127) / 128
    val fatStartSector = nextSector
    nextSector += fatSectorCount

    val fatEntries = IntArray(fatSectorCount * 128) { -1 }
    var cur = 0
    for (chunks in dataSectorLists) {
      if (chunks.isNotEmpty()) {
        for (i in chunks.indices) {
          fatEntries[cur] = if (i == chunks.lastIndex) -2 else (cur + 1)
          cur++
        }
      }
    }
    fatEntries[dirSectorId] = -2
    for (i in 0 until fatSectorCount) {
      fatEntries[fatStartSector + i] = -3 // FATSECT
    }

    val totalFileSectors = 1 + nextSector // +1 for header
    val fileBytes = ByteArray(totalFileSectors * sectorSize)
    val hdr = ByteBuffer.wrap(fileBytes, 0, sectorSize).order(ByteOrder.LITTLE_ENDIAN)
    byteArrayOf(
      0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
      0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
    ).copyInto(fileBytes, 0)
    hdr.putShort(0x18, 0x003E)
    hdr.putShort(0x1A, 0x0003)
    hdr.putShort(0x1C, 0xFFFE.toShort())
    hdr.putShort(0x1E, 9) // 512 byte sectors
    hdr.putShort(0x20, 6) // 64 byte mini sectors
    hdr.putInt(0x2C, fatSectorCount)
    hdr.putInt(0x30, dirSectorId)
    hdr.putInt(0x38, 0) // miniStreamCutoff = 0 so every stream uses normal FAT
    hdr.putInt(0x3C, -2) // no miniFAT
    hdr.putInt(0x44, -2) // no DIFAT
    for (i in 0 until 109) {
      hdr.putInt(0x4C + i * 4, if (i < fatSectorCount) fatStartSector + i else -1)
    }

    // Write stream data sectors
    var writeSec = 0
    for (chunks in dataSectorLists) {
      for (chunk in chunks) {
        System.arraycopy(chunk, 0, fileBytes, (writeSec + 1) * sectorSize, sectorSize)
        writeSec++
      }
    }

    // Write directory sector (Root Entry + up to 3 streams cleanly)
    val dirOff = (dirSectorId + 1) * sectorSize
    fun writeDirEntry(slot: Int, name: String, type: Int, startSec: Int, size: Int) {
      val off = dirOff + slot * 128
      val nameBytes = name.toByteArray(Charsets.UTF_16LE)
      val copyLen = minOf(62, nameBytes.size)
      System.arraycopy(nameBytes, 0, fileBytes, off, copyLen)
      val b = ByteBuffer.wrap(fileBytes, off, 128).slice().order(ByteOrder.LITTLE_ENDIAN)
      b.putShort(0x40, (copyLen + 2).toShort())
      fileBytes[off + 0x42] = type.toByte()
      b.putInt(0x74, startSec)
      b.putInt(0x78, size)
    }
    writeDirEntry(0, "Root Entry", 5, -2, 0)
    dirEntriesData.take(3).forEachIndexed { i, (name, start, sz) ->
      writeDirEntry(i + 1, name, 2, start, sz)
    }

    // Write FAT sectors
    for (f in 0 until fatSectorCount) {
      val off = (fatStartSector + f + 1) * sectorSize
      val b = ByteBuffer.wrap(fileBytes, off, sectorSize).slice().order(ByteOrder.LITTLE_ENDIAN)
      for (j in 0 until 128) {
        b.putInt(j * 4, fatEntries[f * 128 + j])
      }
    }

    return fileBytes
  }
}
