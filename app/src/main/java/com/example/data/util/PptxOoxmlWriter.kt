package com.example.data.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.Keep
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure-Kotlin OOXML (.pptx) writer, Landscape PDF exporter, MediaStore Documents/EduOffice saver,
 * and OOM-safe media importer for Edu Office PowerPoint.
 *
 * - Zero Apache POI, zero java.awt.*, 100% offline.
 * - Uses exact 1px = 9525 EMU coordinate standard so Microsoft PowerPoint on PC opens files cleanly
 *   with zero repair prompts and full Vietnamese/Khmer Unicode preservation.
 * - Writes atomically to a temp file and renames on completion so original files are never corrupted.
 */
@Keep
object PptxOoxmlWriter {

  private const val BUFFER_SIZE = 8192

  /**
   * Atomically writes [deck] into [outputFile] as a valid PC-standard OOXML `.pptx` package.
   */
  fun writePptx(outputFile: File, deck: PptxDeckDocument) {
    outputFile.parentFile?.mkdirs()
    val tempFile = File(outputFile.parentFile, "${outputFile.name}.${UUID.randomUUID()}.tmp")
    try {
      FileOutputStream(tempFile).buffered().use { fos ->
        writePptxToStream(fos, deck)
      }
      if (outputFile.exists()) outputFile.delete()
      if (!tempFile.renameTo(outputFile)) {
        tempFile.copyTo(outputFile, overwrite = true)
        tempFile.delete()
      }
    } catch (t: Throwable) {
      tempFile.delete()
      throw t
    }
  }

  /**
   * Streams a valid PC-standard OOXML `.pptx` package directly to any [OutputStream] (e.g. SAF Save As).
   */
  fun writePptxToStream(outputStream: OutputStream, deck: PptxDeckDocument) {
    val slides = deck.slides.ifEmpty { PptxDesignCatalog.createBlankDeck().slides }
    val cacheDir = deck.cacheDirPath?.let { File(it) }?.takeIf { it.exists() && it.isDirectory }

    // Collect all referenced media files (images, video, audio, slide backgrounds) -> ppt/media/mediaX.ext
    val mediaLocalToZipPath = LinkedHashMap<String, String>()
    val mediaExts = LinkedHashSet<String>()
    var mediaSeq = 1

    fun registerMedia(localName: String?): String? {
      if (localName.isNullOrBlank() || cacheDir == null) return null
      val f = File(cacheDir, localName)
      if (!f.exists() || !f.isFile) return null
      mediaLocalToZipPath[localName]?.let { return it }
      val ext = localName.substringAfterLast('.', "png").lowercase().ifBlank { "png" }
      val zipName = "ppt/media/media${mediaSeq++}.$ext"
      mediaLocalToZipPath[localName] = zipName
      mediaExts.add(ext)
      return zipName
    }

    // Also render any chart shapes into crisp PNGs so Microsoft PowerPoint PC renders them natively as images too
    val generatedChartBytes = LinkedHashMap<String, ByteArray>()
    val chartElementToZipPath = LinkedHashMap<String, String>()

    slides.forEachIndexed { sIdx, slide ->
      (slide.background as? PptxBackground.Image)?.let { registerMedia(it.mediaFileName) }
      registerMedia(slide.transition.soundMediaFileName)
      slide.timeline.flattenedMainEffects().forEach { registerMedia(it.soundMediaFileName) }
      slide.timeline.triggers.forEach { trig ->
        trig.steps.forEach { st -> st.effects.forEach { registerMedia(it.soundMediaFileName) } }
      }
      slide.elements.forEachIndexed { eIdx, el ->
        when (el) {
          is PptxImageElement -> {
            registerMedia(el.mediaFileName)
            registerMedia(el.mediaSourceFileName)
          }
          is PptxShapeElement -> {
            (el.fill as? PptxFill.Image)?.let { registerMedia(it.mediaFileName) }
            if (el.chartData != null) {
              val chartKey = "${sIdx}_${eIdx}"
              val pngBytes = runCatching { renderChartToPngBytes(el.chartData, EmuMetrics.emuToPx(el.cxEmu).roundToInt(), EmuMetrics.emuToPx(el.cyEmu).roundToInt()) }.getOrNull()
              if (pngBytes != null && pngBytes.isNotEmpty()) {
                val zipName = "ppt/media/chart_${sIdx + 1}_${eIdx + 1}.png"
                generatedChartBytes[zipName] = pngBytes
                chartElementToZipPath[chartKey] = zipName
                mediaExts.add("png")
              }
            }
          }
          is PptxTableElement -> Unit
        }
      }
    }

    ZipOutputStream(outputStream).use { zip ->
      // 1. [Content_Types].xml
      putXml(zip, "[Content_Types].xml", buildContentTypesXml(slides, mediaExts))

      // 2. _rels/.rels
      putXml(zip, "_rels/.rels", buildRootRelsXml())

      // 3. ppt/presentation.xml & ppt/_rels/presentation.xml.rels
      putXml(zip, "ppt/presentation.xml", buildPresentationXml(deck, slides.size))
      putXml(zip, "ppt/_rels/presentation.xml.rels", buildPresentationRelsXml(slides.size))

      // 4. ppt/theme/theme1.xml
      putXml(zip, "ppt/theme/theme1.xml", buildThemeXml(deck.theme))

      // 5. ppt/slideMasters/slideMaster1.xml + rels
      putXml(zip, "ppt/slideMasters/slideMaster1.xml", buildSlideMasterXml())
      putXml(zip, "ppt/slideMasters/_rels/slideMaster1.xml.rels", buildSlideMasterRelsXml())

      // 6. ppt/slideLayouts/slideLayout1.xml + rels
      putXml(zip, "ppt/slideLayouts/slideLayout1.xml", buildSlideLayoutXml())
      putXml(zip, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", buildSlideLayoutRelsXml())

      // 7. Slides + Rels + NotesSlides
      slides.forEachIndexed { idx, slide ->
        val num = idx + 1
        val slideRels = mutableListOf<SlideRel>()
        slideRels.add(SlideRel("rId1", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout", "../slideLayouts/slideLayout1.xml"))
        if (slide.speakerNotes.isNotBlank()) {
          slideRels.add(SlideRel("rId2", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/notesSlide", "../notesSlides/notesSlide$num.xml"))
        }

        val slideXml = buildSlideXml(
          slide = slide,
          slideIndex = idx,
          slideRels = slideRels,
          mediaLocalToZipPath = mediaLocalToZipPath,
          chartElementToZipPath = chartElementToZipPath,
          totalSlides = slides.size,
        )
        putXml(zip, "ppt/slides/slide$num.xml", slideXml)
        putXml(zip, "ppt/slides/_rels/slide$num.xml.rels", buildRelsXml(slideRels))

        if (slide.speakerNotes.isNotBlank()) {
          putXml(zip, "ppt/notesSlides/notesSlide$num.xml", buildNotesSlideXml(slide.speakerNotes))
          putXml(
            zip,
            "ppt/notesSlides/_rels/notesSlide$num.xml.rels",
            buildRelsXml(
              listOf(
                SlideRel("rId1", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide", "../slides/slide$num.xml"),
              ),
            ),
          )
        }
      }

      // 8. Stream all media assets with bounded 8KB buffer (zero OOM on large videos/audio!)
      if (cacheDir != null) {
        val buf = ByteArray(BUFFER_SIZE)
        for ((localName, zipPath) in mediaLocalToZipPath) {
          val file = File(cacheDir, localName)
          if (file.exists() && file.isFile) {
            zip.putNextEntry(ZipEntry(zipPath))
            FileInputStream(file).use { fis ->
              while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                zip.write(buf, 0, n)
              }
            }
            zip.closeEntry()
          }
        }
      }

      // 9. Generated chart PNGs
      for ((zipPath, bytes) in generatedChartBytes) {
        zip.putNextEntry(ZipEntry(zipPath))
        zip.write(bytes)
        zip.closeEntry()
      }
    }
  }

  private data class SlideRel(
    val id: String,
    val type: String,
    val target: String,
    val isExternal: Boolean = false,
  )

  private fun putXml(zip: ZipOutputStream, entryPath: String, xml: String) {
    zip.putNextEntry(ZipEntry(entryPath))
    zip.write(xml.toByteArray(Charsets.UTF_8))
    zip.closeEntry()
  }

  private fun buildContentTypesXml(slides: List<PptxSlidePage>, mediaExts: Set<String>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
    append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
    append("""<Default Extension="xml" ContentType="application/xml"/>""")
    val allExts = (mediaExts + setOf("png", "jpg", "jpeg")).distinct()
    for (ext in allExts) {
      val mime = when (ext.lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "m4a", "aac" -> "audio/mp4"
        "ogg" -> "audio/ogg"
        else -> "application/octet-stream"
      }
      append("""<Default Extension="$ext" ContentType="$mime"/>""")
    }
    append("""<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
    append("""<Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""")
    append("""<Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
    append("""<Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>""")
    slides.forEachIndexed { idx, slide ->
      val num = idx + 1
      append("""<Override PartName="/ppt/slides/slide$num.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
      if (slide.speakerNotes.isNotBlank()) {
        append("""<Override PartName="/ppt/notesSlides/notesSlide$num.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.notesSlide+xml"/>""")
      }
    }
    append("</Types>")
  }

  private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""

  private fun buildPresentationXml(deck: PptxDeckDocument, slideCount: Int): String = buildString {
    val cx = deck.slideWidthEmu.coerceAtLeast(4572000L)
    val cy = deck.slideHeightEmu.coerceAtLeast(3429000L)
    val szType = if (cx == EmuMetrics.DEFAULT_WIDTH_4_3_EMU) """ type="screen4x3"""" else """ type="screen16x9""""
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
    append("""<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>""")
    append("<p:sldIdLst>")
    for (i in 1..slideCount) {
      append("""<p:sldId id="${255 + i}" r:id="rId${i + 2}"/>""")
    }
    append("</p:sldIdLst>")
    append("""<p:sldSz cx="$cx" cy="$cy"$szType/>""")
    append("""<p:notesSz cx="6858000" cy="9144000"/>""")
    append("</p:presentation>")
  }

  private fun buildPresentationRelsXml(slideCount: Int): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
    append("""<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>""")
    for (i in 1..slideCount) {
      append("""<Relationship Id="rId${i + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide$i.xml"/>""")
    }
    append("</Relationships>")
  }

  private fun buildThemeXml(theme: PptxThemePalette): String {
    fun c(slot: String) = cleanHex6(theme.resolveSchemeColor(slot))
    val maj = escapeXml(theme.majorFont.ifBlank { "Calibri" })
    val min = escapeXml(theme.minorFont.ifBlank { "Calibri" })
    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="EduOfficeTheme">
  <a:themeElements>
    <a:clrScheme name="EduOfficeColors">
      <a:dk1><a:srgbClr val="${c("dk1")}"/></a:dk1>
      <a:lt1><a:srgbClr val="${c("lt1")}"/></a:lt1>
      <a:dk2><a:srgbClr val="${c("dk2")}"/></a:dk2>
      <a:lt2><a:srgbClr val="${c("lt2")}"/></a:lt2>
      <a:accent1><a:srgbClr val="${c("accent1")}"/></a:accent1>
      <a:accent2><a:srgbClr val="${c("accent2")}"/></a:accent2>
      <a:accent3><a:srgbClr val="${c("accent3")}"/></a:accent3>
      <a:accent4><a:srgbClr val="${c("accent4")}"/></a:accent4>
      <a:accent5><a:srgbClr val="${c("accent5")}"/></a:accent5>
      <a:accent6><a:srgbClr val="${c("accent6")}"/></a:accent6>
      <a:hlink><a:srgbClr val="${c("hlink")}"/></a:hlink>
      <a:folHlink><a:srgbClr val="${c("folHlink")}"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="EduOfficeFonts">
      <a:majorFont><a:latin typeface="$maj"/><a:ea typeface=""/><a:cs typeface="Noto Sans Khmer"/></a:majorFont>
      <a:minorFont><a:latin typeface="$min"/><a:ea typeface=""/><a:cs typeface="Noto Sans Khmer"/></a:minorFont>
    </a:fontScheme>
    <a:fmtScheme name="EduOfficeFmt">
      <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst>
      <a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="19050"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="28575"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst>
      <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
      <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst>
    </a:fmtScheme>
  </a:themeElements>
</a:theme>"""
  }

  private fun buildSlideMasterXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
    </p:spTree>
  </p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>"""

  private fun buildSlideMasterRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>"""

  private fun buildSlideLayoutXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
  <p:cSld name="Blank">
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
    </p:spTree>
  </p:cSld>
  <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>
</p:sldLayout>"""

  private fun buildSlideLayoutRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>"""

  private fun buildRelsXml(rels: List<SlideRel>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    for (r in rels) {
      val modeAttr = if (r.isExternal) """ TargetMode="External"""" else ""
      append("""<Relationship Id="${r.id}" Type="${r.type}" Target="${escapeXml(r.target)}"$modeAttr/>""")
    }
    append("</Relationships>")
  }

  private fun buildNotesSlideXml(notes: String): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<p:notes xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
    append("""<p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>""")
    append("""<p:sp><p:nvSpPr><p:cNvPr id="2" name="Notes Placeholder"/><p:cNvSpPr/><p:nvPr><p:ph type="body" idx="1"/></p:nvPr></p:nvSpPr><p:spPr/><p:txBody><a:bodyPr/><a:lstStyle/>""")
    notes.split('\n').forEach { line ->
      append("""<a:p><a:r><a:rPr lang="vi-VN"/><a:t>${escapeXml(line)}</a:t></a:r></a:p>""")
    }
    append("""</p:txBody></p:sp></p:spTree></p:cSld></p:notes>""")
  }

  private fun buildSlideXml(
    slide: PptxSlidePage,
    slideIndex: Int,
    slideRels: MutableList<SlideRel>,
    mediaLocalToZipPath: Map<String, String>,
    chartElementToZipPath: Map<String, String>,
    totalSlides: Int,
  ): String = buildString {
    var nextRelNum = slideRels.size + 1
    fun addRel(type: String, target: String, isExternal: Boolean = false): String {
      val id = "rId${nextRelNum++}"
      slideRels.add(SlideRel(id, type, target, isExternal))
      return id
    }

    fun addHyperlinkRel(action: PptxHyperlinkAction): Pair<String?, String?> = when (action) {
      is PptxHyperlinkAction.ExternalUrl -> {
        val id = addRel("http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink", action.url, isExternal = true)
        id to null
      }
      is PptxHyperlinkAction.SlideJump -> {
        val targetSlide = (action.targetSlideIndex + 1).coerceIn(1, totalSlides.coerceAtLeast(1))
        val id = addRel("http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide", "slide$targetSlide.xml")
        id to "ppaction://hlinksldjump"
      }
      is PptxHyperlinkAction.ShowJump -> {
        null to "ppaction://hlinkshowjump?jump=${action.action}"
      }
    }

    val showAttr = if (slide.isHidden) """ show="0"""" else ""
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006" xmlns:p14="http://schemas.microsoft.com/office/powerpoint/2010/main" xmlns:p15="http://schemas.microsoft.com/office/powerpoint/2012/main" xmlns:p159="http://schemas.microsoft.com/office/powerpoint/2015/09/main"$showAttr>""")
    append("<p:cSld>")

    // Slide Background
    append("<p:bg><p:bgPr>")
    when (val bg = slide.background) {
      is PptxBackground.Solid -> {
        append("""<a:solidFill><a:srgbClr val="${cleanHex6(bg.hexColor)}"/></a:solidFill>""")
      }
      is PptxBackground.Gradient -> {
        appendGradientXml(this, bg.stops, bg.angleDeg)
      }
      is PptxBackground.Image -> {
        val zipPath = mediaLocalToZipPath[bg.mediaFileName]
        if (zipPath != null) {
          val relId = addRel("http://schemas.openxmlformats.org/officeDocument/2006/relationships/image", "../media/${zipPath.substringAfterLast('/')}")
          append("""<a:blipFill><a:blip r:embed="$relId"/><a:stretch><a:fillRect/></a:stretch></a:blipFill>""")
        } else {
          append("""<a:solidFill><a:srgbClr val="${cleanHex6(bg.fallbackHex)}"/></a:solidFill>""")
        }
      }
    }
    append("<a:effectLst/></p:bgPr></p:bg>")

    append("<p:spTree>")
    append("""<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>""")
    append("""<p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>""")

    var autoSpid = 2
    slide.elements.forEachIndexed { eIdx, el ->
      val spidNum = el.spid.toIntOrNull()?.takeIf { it >= 2 } ?: autoSpid++
      if (spidNum >= autoSpid) autoSpid = spidNum + 1
      when (el) {
        is PptxShapeElement -> {
          val chartZip = chartElementToZipPath["${slideIndex}_${eIdx}"]
          if (el.chartData != null && chartZip != null) {
            val relId = addRel("http://schemas.openxmlformats.org/officeDocument/2006/relationships/image", "../media/${chartZip.substringAfterLast('/')}")
            appendPicXml(this, spidNum, el.name.ifBlank { "Chart $spidNum" }, el.xEmu, el.yEmu, el.cxEmu, el.cyEmu, el.rotationDeg, el.flipH, el.flipV, relId, null, null, null, null, el.hyperlink?.let { addHyperlinkRel(it) })
          } else {
            appendShapeXml(this, spidNum, el, ::addRel, ::addHyperlinkRel, mediaLocalToZipPath)
          }
        }
        is PptxImageElement -> {
          val imgZip = mediaLocalToZipPath[el.mediaFileName]
          val avZip = mediaLocalToZipPath[el.mediaSourceFileName]
          val imgRelId = imgZip?.let { addRel("http://schemas.openxmlformats.org/officeDocument/2006/relationships/image", "../media/${it.substringAfterLast('/')}") }
          val avRelId = avZip?.let {
            val relType = if (el.mediaKind == "video") {
              "http://schemas.openxmlformats.org/officeDocument/2006/relationships/video"
            } else {
              "http://schemas.openxmlformats.org/officeDocument/2006/relationships/audio"
            }
            addRel(relType, "../media/${it.substringAfterLast('/')}")
          }
          if (imgRelId != null || avRelId != null) {
            appendPicXml(
              sb = this,
              spid = spidNum,
              name = el.name.ifBlank { "Media $spidNum" },
              x = el.xEmu, y = el.yEmu, cx = el.cxEmu, cy = el.cyEmu,
              rot = el.rotationDeg, flipH = el.flipH, flipV = el.flipV,
              blipRelId = imgRelId,
              mediaKind = el.mediaKind,
              mediaRelId = avRelId,
              strokeColorHex = el.strokeColorHex,
              strokeWidthPt = el.strokeWidthPt,
              hyperlink = el.hyperlink?.let { addHyperlinkRel(it) },
            )
          }
        }
        is PptxTableElement -> {
          appendTableXml(this, spidNum, el, ::addHyperlinkRel)
        }
      }
    }

    // Header / Footer / Slide Number persisted as real PowerPoint shapes so PC opens them identically
    if (slide.headerText.isNotBlank()) {
      appendSimpleOverlayTextShape(this, autoSpid++, "Header", 342900L, 95250L, 11500000L, 285750L, slide.headerText, "r")
    }
    if (slide.footerText.isNotBlank()) {
      appendSimpleOverlayTextShape(this, autoSpid++, "Footer", 342900L, 6460000L, 9500000L, 285750L, slide.footerText, "l")
    }
    if (slide.showSlideNumber) {
      appendSimpleOverlayTextShape(this, autoSpid++, "Slide Number", 10400000L, 6460000L, 1440000L, 285750L, slide.slideNumber.toString(), "r")
    }

    append("</p:spTree></p:cSld>")
    append("""<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>""")

    // Slide Transition XML (<p:transition>, <p14:*>, <p15:prstTrans>, <p159:morph>, <p:sndAc>)
    appendTransitionXml(this, slide.transition, ::addRel, mediaLocalToZipPath)

    // Full Animation Timeline XML (<p:timing> -> mainSeq, interactiveSeq triggers, animMotion, iterate, afterEffect)
    appendTimingXml(this, slide.timeline, ::addRel, mediaLocalToZipPath)

    append("</p:sld>")
  }

  private fun appendSimpleOverlayTextShape(
    sb: StringBuilder,
    spid: Int,
    name: String,
    x: Long,
    y: Long,
    cx: Long,
    cy: Long,
    text: String,
    algn: String,
  ) {
    sb.append("""<p:sp><p:nvSpPr><p:cNvPr id="$spid" name="${escapeXml(name)}"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>""")
    sb.append("""<p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:noFill/></p:spPr>""")
    sb.append("""<p:txBody><a:bodyPr wrap="square"/><a:lstStyle/><a:p><a:pPr algn="$algn"/><a:r><a:rPr lang="vi-VN" sz="1200"><a:solidFill><a:srgbClr val="64748B"/></a:solidFill></a:rPr><a:t>${escapeXml(text)}</a:t></a:r></a:p></p:txBody></p:sp>""")
  }

  private fun appendShapeXml(
    sb: StringBuilder,
    spid: Int,
    el: PptxShapeElement,
    addRel: (String, String, Boolean) -> String,
    addHyperlinkRel: (PptxHyperlinkAction) -> Pair<String?, String?>,
    mediaLocalToZipPath: Map<String, String>,
  ) {
    val tag = if (el.isConnector) "p:cxnSp" else "p:sp"
    val nvTag = if (el.isConnector) "p:nvCxnSpPr" else "p:nvSpPr"
    val cNvTag = if (el.isConnector) "p:cNvCxnSpPr" else "p:cNvSpPr"

    sb.append("<$tag><$nvTag>")
    sb.append("""<p:cNvPr id="$spid" name="${escapeXml(el.name.ifBlank { "Shape $spid" })}">""")
    el.hyperlink?.let { hl ->
      val (rid, act) = addHyperlinkRel(hl)
      appendHlinkTag(sb, rid, act)
    }
    sb.append("</p:cNvPr>")
    if (!el.isConnector && el.fill is PptxFill.None && el.strokeColorHex == null) {
      sb.append("""<$cNvTag txBox="1"/>""")
    } else {
      sb.append("<$cNvTag/>")
    }
    sb.append("<p:nvPr/></$nvTag>")

    sb.append("<p:spPr>")
    appendXfrmXml(sb, el.xEmu, el.yEmu, el.cxEmu, el.cyEmu, el.rotationDeg, el.flipH, el.flipV)
    val prst = el.presetGeom.ifBlank { if (el.isConnector) "line" else "rect" }
    sb.append("""<a:prstGeom prst="${escapeXml(prst)}"><a:avLst>""")
    if (el.cornerRadiusRatio != null && prst.contains("round", ignoreCase = true)) {
      val v = (el.cornerRadiusRatio * 100000f).roundToInt().coerceIn(0, 50000)
      sb.append("""<a:gd name="adj" fmla="val $v"/>""")
    }
    sb.append("</a:avLst></a:prstGeom>")

    when (val fill = el.fill) {
      PptxFill.None -> sb.append("<a:noFill/>")
      is PptxFill.Solid -> {
        sb.append("""<a:solidFill><a:srgbClr val="${cleanHex6(fill.hexColor)}">""")
        if (fill.alpha < 0.995f) sb.append("""<a:alpha val="${(fill.alpha * 100000f).roundToInt().coerceIn(0, 100000)}"/>""")
        sb.append("</a:srgbClr></a:solidFill>")
      }
      is PptxFill.Gradient -> appendGradientXml(sb, fill.stops, fill.angleDeg)
      is PptxFill.Image -> {
        val zipPath = mediaLocalToZipPath[fill.mediaFileName]
        if (zipPath != null) {
          val relId = addRel("http://schemas.openxmlformats.org/officeDocument/2006/relationships/image", "../media/${zipPath.substringAfterLast('/')}", false)
          sb.append("""<a:blipFill><a:blip r:embed="$relId"/><a:stretch><a:fillRect/></a:stretch></a:blipFill>""")
        } else {
          sb.append("<a:noFill/>")
        }
      }
    }

    if (el.strokeColorHex != null && el.strokeWidthPt > 0f) {
      val wEmu = EmuMetrics.ptToEmu(el.strokeWidthPt).coerceAtLeast(6350L)
      sb.append("""<a:ln w="$wEmu"><a:solidFill><a:srgbClr val="${cleanHex6(el.strokeColorHex)}"/>""")
      sb.append("</a:solidFill>")
      if (!el.strokeDash.isNullOrBlank()) {
        sb.append("""<a:prstDash val="${escapeXml(el.strokeDash)}"/>""")
      }
      if (el.headArrow) sb.append("""<a:headEnd type="triangle" w="med" len="med"/>""")
      if (el.tailArrow) sb.append("""<a:tailEnd type="triangle" w="med" len="med"/>""")
      sb.append("</a:ln>")
    } else if (el.isConnector) {
      sb.append("""<a:ln w="19050"><a:solidFill><a:srgbClr val="1E293B"/></a:solidFill>""")
      if (el.headArrow) sb.append("""<a:headEnd type="triangle" w="med" len="med"/>""")
      if (el.tailArrow) sb.append("""<a:tailEnd type="triangle" w="med" len="med"/>""")
      sb.append("</a:ln>")
    } else {
      sb.append("<a:ln><a:noFill/></a:ln>")
    }

    if (el.hasShadow) {
      sb.append("""<a:effectLst><a:outerShdw blurRad="50800" dist="38100" dir="2700000"><a:srgbClr val="000000"><a:alpha val="35000"/></a:srgbClr></a:outerShdw></a:effectLst>""")
    }
    sb.append("</p:spPr>")

    if (!el.isConnector) {
      appendTxBodyXml(sb, el.paragraphs, el.verticalAlign, el.insets, el.wordWrap, addHyperlinkRel)
    }
    sb.append("</$tag>")
  }

  private fun appendPicXml(
    sb: StringBuilder,
    spid: Int,
    name: String,
    x: Long,
    y: Long,
    cx: Long,
    cy: Long,
    rot: Float,
    flipH: Boolean,
    flipV: Boolean,
    blipRelId: String?,
    mediaKind: String?,
    mediaRelId: String?,
    strokeColorHex: String?,
    strokeWidthPt: Float?,
    hyperlink: Pair<String?, String?>?,
  ) {
    sb.append("<p:pic><p:nvPicPr>")
    sb.append("""<p:cNvPr id="$spid" name="${escapeXml(name)}">""")
    if (hyperlink != null) appendHlinkTag(sb, hyperlink.first, hyperlink.second)
    sb.append("</p:cNvPr>")
    sb.append("""<p:cNvPicPr><a:picLocks noChangeAspect="1"/></p:cNvPicPr>""")
    sb.append("<p:nvPr>")
    if (mediaKind == "video" && mediaRelId != null) {
      sb.append("""<a:videoFile r:link="$mediaRelId"/>""")
    } else if (mediaKind == "audio" && mediaRelId != null) {
      sb.append("""<a:audioFile r:link="$mediaRelId"/>""")
    }
    sb.append("</p:nvPr></p:nvPicPr>")

    sb.append("<p:blipFill>")
    if (blipRelId != null) {
      sb.append("""<a:blip r:embed="$blipRelId"/>""")
    }
    sb.append("<a:stretch><a:fillRect/></a:stretch></p:blipFill>")

    sb.append("<p:spPr>")
    appendXfrmXml(sb, x, y, cx, cy, rot, flipH, flipV)
    sb.append("""<a:prstGeom prst="rect"><a:avLst/></a:prstGeom>""")
    if (!strokeColorHex.isNullOrBlank() && (strokeWidthPt ?: 0f) > 0f) {
      val wEmu = EmuMetrics.ptToEmu(strokeWidthPt ?: 1f)
      sb.append("""<a:ln w="$wEmu"><a:solidFill><a:srgbClr val="${cleanHex6(strokeColorHex)}"/></a:solidFill></a:ln>""")
    }
    sb.append("</p:spPr></p:pic>")
  }

  private fun appendTableXml(
    sb: StringBuilder,
    spid: Int,
    el: PptxTableElement,
    addHyperlinkRel: (PptxHyperlinkAction) -> Pair<String?, String?>,
  ) {
    sb.append("<p:graphicFrame><p:nvGraphicFramePr>")
    sb.append("""<p:cNvPr id="$spid" name="${escapeXml(el.name.ifBlank { "Table $spid" })}"/>""")
    sb.append("""<p:cNvGraphicFramePr><a:graphicFrameLocks noGrp="1"/></p:cNvGraphicFramePr><p:nvPr/></p:nvGraphicFramePr>""")
    appendXfrmXml(sb, el.xEmu, el.yEmu, el.cxEmu, el.cyEmu, el.rotationDeg, el.flipH, el.flipV, tag = "p:xfrm")
    sb.append("""<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/table"><a:tbl>""")
    sb.append("""<a:tblPr firstRow="${if (el.firstRowAccent) "1" else "0"}" bandRow="${if (el.bandRows) "1" else "0"}"/>""")
    val colCount = el.rows.maxOfOrNull { it.cells.size } ?: el.colWidthsEmu.size.coerceAtLeast(1)
    val widths = if (el.colWidthsEmu.size == colCount) {
      el.colWidthsEmu
    } else {
      List(colCount) { (el.cxEmu / colCount.coerceAtLeast(1)).coerceAtLeast(457200L) }
    }
    sb.append("<a:tblGrid>")
    widths.forEach { w -> sb.append("""<a:gridCol w="${w.coerceAtLeast(152400L)}"/>""") }
    sb.append("</a:tblGrid>")
    el.rows.forEach { row ->
      sb.append("""<a:tr h="${row.heightEmu.coerceAtLeast(228600L)}">""")
      row.cells.forEach { cell ->
        val spanAttrs = buildString {
          if (cell.gridSpan > 1) append(""" gridSpan="${cell.gridSpan}"""")
          if (cell.rowSpan > 1) append(""" rowSpan="${cell.rowSpan}"""")
          if (cell.hMerge) append(""" hMerge="1"""")
          if (cell.vMerge) append(""" vMerge="1"""")
        }
        sb.append("<a:tc$spanAttrs>")
        appendTxBodyXml(sb, cell.paragraphs, cell.verticalAlign, cell.insets, true, addHyperlinkRel, tag = "a:txBody")
        val anchor = when (cell.verticalAlign) {
          "top" -> "t"
          "bottom" -> "b"
          else -> "ctr"
        }
        sb.append("""<a:tcPr anchor="$anchor">""")
        appendCellBorderXml(sb, "a:lnL", cell.borderLeft)
        appendCellBorderXml(sb, "a:lnR", cell.borderRight)
        appendCellBorderXml(sb, "a:lnT", cell.borderTop)
        appendCellBorderXml(sb, "a:lnB", cell.borderBottom)
        if (!cell.fillHex.isNullOrBlank()) {
          sb.append("""<a:solidFill><a:srgbClr val="${cleanHex6(cell.fillHex)}"/></a:solidFill>""")
        }
        sb.append("</a:tcPr></a:tc>")
      }
      sb.append("</a:tr>")
    }
    sb.append("</a:tbl></a:graphicData></a:graphic></p:graphicFrame>")
  }

  private fun appendCellBorderXml(sb: StringBuilder, tag: String, border: PptxCellBorder?) {
    val b = border ?: PptxCellBorder("#CBD5E1", 0.75f)
    val wEmu = EmuMetrics.ptToEmu(b.widthPt).coerceAtLeast(6350L)
    sb.append("""<$tag w="$wEmu"><a:solidFill><a:srgbClr val="${cleanHex6(b.colorHex)}"/></a:solidFill></$tag>""")
  }

  private fun appendTxBodyXml(
    sb: StringBuilder,
    paragraphs: List<PptxParagraph>,
    verticalAlign: String,
    insets: PptxInsets,
    wordWrap: Boolean,
    addHyperlinkRel: (PptxHyperlinkAction) -> Pair<String?, String?>,
    tag: String = "p:txBody",
  ) {
    val anchor = when (verticalAlign) {
      "middle" -> "ctr"
      "bottom" -> "b"
      else -> "t"
    }
    val wrap = if (wordWrap) "square" else "none"
    val lIns = EmuMetrics.ptToEmu(insets.leftPt)
    val tIns = EmuMetrics.ptToEmu(insets.topPt)
    val rIns = EmuMetrics.ptToEmu(insets.rightPt)
    val bIns = EmuMetrics.ptToEmu(insets.bottomPt)
    sb.append("""<$tag><a:bodyPr wrap="$wrap" lIns="$lIns" tIns="$tIns" rIns="$rIns" bIns="$bIns" anchor="$anchor"/><a:lstStyle/>""")
    val list = paragraphs.ifEmpty { listOf(PptxParagraph()) }
    for (p in list) {
      val algn = when (p.alignment) {
        "center" -> "ctr"
        "right" -> "r"
        "justify" -> "just"
        else -> "l"
      }
      val marL = EmuMetrics.ptToEmu(p.marginLeftPt.coerceAtLeast(0f))
      sb.append("<a:p>")
      sb.append("""<a:pPr algn="$algn" lvl="${p.level.coerceIn(0, 6)}" marL="$marL">""")
      if (p.lineSpacingPercent != null && p.lineSpacingPercent > 0f) {
        sb.append("""<a:lnSpc><a:spcPct val="${(p.lineSpacingPercent * 1000f).roundToInt()}"/></a:lnSpc>""")
      }
      if (p.spaceBeforePt > 0f) {
        sb.append("""<a:spcBef><a:spcPts val="${(p.spaceBeforePt * 100f).roundToInt()}"/></a:spcBef>""")
      }
      if (p.spaceAfterPt > 0f) {
        sb.append("""<a:spcAft><a:spcPts val="${(p.spaceAfterPt * 100f).roundToInt()}"/></a:spcAft>""")
      }
      when {
        p.autoNumType != null -> sb.append("""<a:buAutoNum type="${escapeXml(p.autoNumType)}" startAt="${p.autoNumStartAt}"/>""")
        p.bulletChar != null -> sb.append("""<a:buChar char="${escapeXml(p.bulletChar)}"/>""")
        else -> sb.append("<a:buNone/>")
      }
      sb.append("</a:pPr>")
      if (p.runs.isEmpty()) {
        sb.append("""<a:endParaRPr lang="vi-VN" sz="1800"/>""")
      } else {
        for (run in p.runs) {
          if (run.isLineBreak) {
            sb.append("<a:br/>")
            continue
          }
          val sz = (run.fontSizePt * 100f).roundToInt().coerceIn(600, 16000)
          val bAttr = if (run.isBold) """ b="1"""" else """ b="0""""
          val iAttr = if (run.isItalic) """ i="1"""" else """ i="0""""
          val uAttr = if (run.isUnderline) """ u="sng"""" else ""
          val sAttr = if (run.isStrike) """ strike="sngStrike"""" else ""
          sb.append("""<a:r><a:rPr lang="vi-VN" sz="$sz"$bAttr$iAttr$uAttr$sAttr dirty="0">""")
          sb.append("""<a:solidFill><a:srgbClr val="${cleanHex6(run.colorHex)}"/></a:solidFill>""")
          if (!run.highlightColorHex.isNullOrBlank()) {
            sb.append("""<a:highlight><a:srgbClr val="${cleanHex6(run.highlightColorHex)}"/></a:highlight>""")
          }
          if (run.hasShadow) {
            sb.append("""<a:effectLst><a:outerShdw blurRad="38100" dist="25400" dir="2700000"><a:srgbClr val="000000"><a:alpha val="45000"/></a:srgbClr></a:outerShdw></a:effectLst>""")
          }
          val font = run.fontFamily?.takeIf { it.isNotBlank() }
          if (font != null) {
            sb.append("""<a:latin typeface="${escapeXml(font)}"/>""")
            sb.append("""<a:cs typeface="${escapeXml(font)}"/>""")
          }
          run.hyperlink?.let { hl ->
            val (rid, act) = addHyperlinkRel(hl)
            appendHlinkTag(sb, rid, act)
          }
          sb.append("""</a:rPr><a:t>${escapeXml(run.text)}</a:t></a:r>""")
        }
      }
      sb.append("</a:p>")
    }
    sb.append("</$tag>")
  }

  private fun appendXfrmXml(
    sb: StringBuilder,
    x: Long,
    y: Long,
    cx: Long,
    cy: Long,
    rotDeg: Float,
    flipH: Boolean,
    flipV: Boolean,
    tag: String = "a:xfrm",
  ) {
    val attrs = buildString {
      if (kotlin.math.abs(rotDeg) > 0.05f) append(""" rot="${(rotDeg * 60000f).roundToInt()}"""")
      if (flipH) append(""" flipH="1"""")
      if (flipV) append(""" flipV="1"""")
    }
    sb.append("""<$tag$attrs><a:off x="$x" y="$y"/><a:ext cx="${cx.coerceAtLeast(1L)}" cy="${cy.coerceAtLeast(1L)}"/></$tag>""")
  }

  private fun appendGradientXml(sb: StringBuilder, stops: List<PptxGradientStop>, angleDeg: Float) {
    sb.append("<a:gradFill><a:gsLst>")
    val safeStops = stops.ifEmpty {
      listOf(PptxGradientStop(0f, "#FFFFFF"), PptxGradientStop(100f, "#E2E8F0"))
    }
    safeStops.forEach { st ->
      val pos = (st.positionPercent * 1000f).roundToInt().coerceIn(0, 100000)
      sb.append("""<a:gs pos="$pos"><a:srgbClr val="${cleanHex6(st.hexColor)}"/></a:gs>""")
    }
    val ooxmlAng = ((((angleDeg - 90f) % 360f) + 360f) % 360f * 60000f).roundToInt()
    sb.append("""</a:gsLst><a:lin ang="$ooxmlAng" scaled="1"/></a:gradFill>""")
  }

  private fun appendHlinkTag(sb: StringBuilder, relId: String?, action: String?) {
    val rAttr = if (!relId.isNullOrBlank()) """ r:id="$relId"""" else ""
    val aAttr = if (!action.isNullOrBlank()) """ action="${escapeXml(action)}"""" else ""
    if (rAttr.isNotEmpty() || aAttr.isNotEmpty()) {
      sb.append("<a:hlinkClick$rAttr$aAttr/>")
    }
  }

  private val P14_TRANSITIONS = setOf(
    "flash", "vortex", "switch", "flip", "ripple", "honeycomb", "prism",
    "doors", "window", "ferris", "gallery", "conveyor", "pan", "glitter",
    "flythrough", "shred", "reveal",
  )

  private val P15_PRST_TRANSITIONS = setOf(
    "curtains", "wind", "prestige", "fracture", "crush", "peeloff",
    "pagecurlsingle", "pagecurldouble", "airplane", "origami",
    "fallover", "drape", "cube", "box", "rotate", "orbit",
  )

  private fun appendSoundActionXml(
    sb: StringBuilder,
    soundMediaFileName: String?,
    soundPreset: String?,
    addRel: (String, String, Boolean) -> String,
    mediaLocalToZipPath: Map<String, String>,
    wrapInSndAc: Boolean = true,
  ) {
    val zipPath = soundMediaFileName?.let { mediaLocalToZipPath[it] }
    val relId = zipPath?.let {
      addRel("http://schemas.openxmlformats.org/officeDocument/2006/relationships/audio", "../media/${it.substringAfterLast('/')}", false)
    }
    if (relId == null && soundPreset.isNullOrBlank()) return
    val nameVal = when {
      !soundMediaFileName.isNullOrBlank() -> soundMediaFileName
      !soundPreset.isNullOrBlank() -> "${soundPreset}.wav"
      else -> "sound.wav"
    }
    val embedAttr = if (relId != null) """ r:embed="$relId"""" else ""
    if (wrapInSndAc) sb.append("<p:sndAc>")
    sb.append("""<p:stSnd><p:snd$embedAttr name="${escapeXml(nameVal)}"/></p:stSnd>""")
    if (wrapInSndAc) sb.append("</p:sndAc>")
  }

  private fun appendTransitionXml(
    sb: StringBuilder,
    tr: PptxTransitionSpec,
    addRel: (String, String, Boolean) -> String,
    mediaLocalToZipPath: Map<String, String>,
  ) {
    val typeLower = tr.type.trim().lowercase()
    val hasTimingOrSound = !tr.advClick || (tr.advTmMs != null && tr.advTmMs > 0) ||
      !tr.soundPreset.isNullOrBlank() || !tr.soundMediaFileName.isNullOrBlank()
    if ((typeLower.isBlank() || typeLower == "none") && !hasTimingOrSound) return

    val spd = when {
      tr.durationMs <= 450 -> "fast"
      tr.durationMs >= 1100 -> "slow"
      else -> "med"
    }
    val durAttr = if (tr.durationMs > 0) """ p14:dur="${tr.durationMs.coerceIn(100, 10000)}"""" else ""
    val advAttr = if (tr.advTmMs != null && tr.advTmMs > 0) """ advTm="${tr.advTmMs}"""" else ""
    val clickAttr = if (!tr.advClick) """ advClick="0"""" else ""
    val openTag = """<p:transition spd="$spd"$durAttr$clickAttr$advAttr>"""

    fun appendTransitionBody(target: StringBuilder, mode: String) {
      when (mode) {
        "morph" -> {
          val opt = tr.morphOption.ifBlank { "byObject" }
          target.append("""<p159:morph option="${escapeXml(opt)}"/>""")
        }
        "fade" -> target.append("""<p:fade thruBlk="${if (tr.thruBlk) "1" else "0"}"/>""")
        "cut" -> target.append("""<p:cut thruBlk="${if (tr.thruBlk) "1" else "0"}"/>""")
        "push" -> target.append("""<p:push dir="${tr.dir.ifBlank { "l" }}"/>""")
        "wipe" -> target.append("""<p:wipe dir="${tr.dir.ifBlank { "l" }}"/>""")
        "split" -> target.append("""<p:split orient="${tr.orient.ifBlank { "horz" }}" dir="${tr.inOut.ifBlank { "out" }}"/>""")
        "zoom" -> target.append("""<p:zoom dir="${tr.inOut.ifBlank { "out" }}"/>""")
        "dissolve" -> target.append("<p:dissolve/>")
        "wheel" -> target.append("""<p:wheel spokes="${tr.spokes.coerceIn(1, 8)}"/>""")
        "blinds" -> target.append("""<p:blinds dir="${tr.orient.ifBlank { "horz" }}"/>""")
        "checker" -> target.append("""<p:checker dir="${tr.orient.ifBlank { "horz" }}"/>""")
        "comb" -> target.append("""<p:comb dir="${tr.orient.ifBlank { "horz" }}"/>""")
        "cover" -> target.append("""<p:cover dir="${tr.dir.ifBlank { "l" }}"/>""")
        "pull", "uncover" -> target.append("""<p:pull dir="${tr.dir.ifBlank { "l" }}"/>""")
        "circle" -> target.append("""<p:circle dir="${tr.inOut.ifBlank { "out" }}"/>""")
        "diamond" -> target.append("""<p:diamond dir="${tr.inOut.ifBlank { "out" }}"/>""")
        "plus" -> target.append("""<p:plus dir="${tr.inOut.ifBlank { "out" }}"/>""")
        "randombar" -> target.append("""<p:randomBar dir="${tr.orient.ifBlank { "horz" }}"/>""")
        "strips" -> target.append("""<p:strips dir="${tr.dir.ifBlank { "ld" }}"/>""")
        "newsflash" -> target.append("<p:newsflash/>")
        "wedge" -> target.append("<p:wedge/>")
        "none", "" -> Unit
        else -> {
          if (mode in P14_TRANSITIONS) {
            val attrs = buildString {
              if (tr.dir.isNotBlank()) append(""" dir="${escapeXml(tr.dir)}"""")
              if (tr.orient.isNotBlank()) append(""" orient="${escapeXml(tr.orient)}"""")
              if (tr.inOut.isNotBlank()) append(""" inOut="${escapeXml(tr.inOut)}"""")
              if (tr.thruBlk) append(""" thruBlk="1"""")
            }
            target.append("""<p14:$mode$attrs/>""")
          } else if (mode in P15_PRST_TRANSITIONS) {
            val prstName = tr.type.ifBlank { mode }
            val attrs = buildString {
              append(""" prst="${escapeXml(prstName)}"""")
              if (tr.dir.isNotBlank()) append(""" dir="${escapeXml(tr.dir)}"""")
              if (tr.orient.isNotBlank()) append(""" orient="${escapeXml(tr.orient)}"""")
              if (tr.inOut.isNotBlank()) append(""" inOut="${escapeXml(tr.inOut)}"""")
              if (tr.dir == "r") append(""" invX="1"""")
            }
            target.append("""<p15:prstTrans$attrs/>""")
          } else {
            target.append("<p:fade/>")
          }
        }
      }
    }

    val requiresExt = when {
      typeLower == "morph" -> "p159"
      typeLower in P15_PRST_TRANSITIONS -> "p15"
      typeLower in P14_TRANSITIONS -> "p14"
      else -> null
    }

    if (requiresExt != null) {
      sb.append("""<mc:AlternateContent><mc:Choice Requires="$requiresExt">""")
      sb.append(openTag)
      appendTransitionBody(sb, typeLower)
      appendSoundActionXml(sb, tr.soundMediaFileName, tr.soundPreset, addRel, mediaLocalToZipPath)
      sb.append("</p:transition></mc:Choice><mc:Fallback>")
      sb.append("""<p:transition spd="$spd"$clickAttr$advAttr><p:fade/></p:transition>""")
      sb.append("</mc:Fallback></mc:AlternateContent>")
    } else {
      sb.append(openTag)
      appendTransitionBody(sb, typeLower)
      appendSoundActionXml(sb, tr.soundMediaFileName, tr.soundPreset, addRel, mediaLocalToZipPath)
      sb.append("</p:transition>")
    }
  }

  private fun appendTimingXml(
    sb: StringBuilder,
    timeline: PptxSlideTimeline,
    addRel: (String, String, Boolean) -> String,
    mediaLocalToZipPath: Map<String, String>,
  ) {
    if (timeline.autoStartEffects.isEmpty() && timeline.mainSteps.isEmpty() && timeline.triggers.isEmpty()) return

    var nextTnId = 1
    fun allocId(): Int = nextTnId++

    fun appendTargetEl(fx: PptxAnimEffect) {
      sb.append("""<p:tgtEl><p:spTgt spid="${escapeXml(fx.spid)}">""")
      if (fx.paraStart != null) {
        val en = fx.paraEnd ?: fx.paraStart
        sb.append("""<p:txEl><p:pRg st="${fx.paraStart}" end="$en"/></p:txEl>""")
      }
      sb.append("</p:spTgt></p:tgtEl>")
    }

    fun appendSingleEffectPar(fx: PptxAnimEffect) {
      val nodeType = when (fx.triggerType) {
        "with" -> "withEffect"
        "after" -> "afterEffect"
        else -> "clickEffect"
      }
      val parId = allocId()
      val accelAttr = if (fx.accel > 0.005f) """ accel="${(fx.accel * 100000f).roundToInt().coerceIn(0, 100000)}"""" else ""
      val decelAttr = if (fx.decel > 0.005f) """ decel="${(fx.decel * 100000f).roundToInt().coerceIn(0, 100000)}"""" else ""
      val bounceAttr = if (fx.bounceEnd > 0.005f) """ bounceEnd="${(fx.bounceEnd * 100000f).roundToInt().coerceIn(0, 100000)}"""" else ""
      val autoRevAttr = if (fx.autoRev) """ autoRev="1"""" else ""
      val repeatAttr = when (fx.repeatCount) {
        "1", "" -> ""
        "indefinite", "untilNextClick" -> """ repeatCount="indefinite""""
        else -> {
          val n = fx.repeatCount.toIntOrNull()?.coerceIn(2, 50) ?: 2
          """ repeatCount="${n * 1000}""""
        }
      }
      val fillAttr = if (fx.presetClass == "exit") "remove" else "hold"

      sb.append("<p:par>")
      sb.append(
        """<p:cTn id="$parId" presetID="${fx.presetId}" presetClass="${escapeXml(fx.presetClass)}" presetSubtype="${fx.presetSubtype}" fill="$fillAttr" nodeType="$nodeType"$accelAttr$decelAttr$bounceAttr$autoRevAttr$repeatAttr>""",
      )
      sb.append("""<p:stCondLst><p:cond delay="${fx.delayMs.coerceAtLeast(0)}"/></p:stCondLst>""")
      if (fx.repeatCount == "untilNextClick") {
        sb.append("""<p:endCondLst><p:cond evt="onNext" delay="0"/></p:endCondLst>""")
      }
      if (!fx.iterateType.isNullOrBlank()) {
        val pct = (fx.iterateDelayPct.takeIf { it > 0f } ?: 0.12f)
        sb.append("""<p:iterate type="${escapeXml(fx.iterateType)}">""")
        if (fx.iterateDelayAbsMs != null && fx.iterateDelayAbsMs > 0) {
          sb.append("""<p:tmAbs val="${fx.iterateDelayAbsMs}"/>""")
        } else {
          sb.append("""<p:tmPct val="${(pct * 100000f).roundToInt().coerceIn(1000, 200000)}"/>""")
        }
        sb.append("</p:iterate>")
      }

      sb.append("<p:childTnLst>")
      val dur = fx.durMs.coerceIn(10, 30000)

      when (fx.presetClass) {
        "path" -> {
          val pathStr = fx.motionPath.orEmpty().ifBlank { "M 0 0 L 0 0.25 E" }
          val autoRotAttr = if (fx.autoRotatePath) """ autoRot="1"""" else ""
          val origin = fx.motionOrigin?.ifBlank { "layout" } ?: "layout"
          val editMode = fx.pathEditMode?.ifBlank { "relative" } ?: "relative"
          sb.append("""<p:animMotion origin="${escapeXml(origin)}" path="${escapeXml(pathStr)}" pathEditMode="${escapeXml(editMode)}" rAng="0"$autoRotAttr>""")
          sb.append("""<p:cBhvr><p:cTn id="${allocId()}" dur="$dur" fill="hold"/>""")
          appendTargetEl(fx)
          sb.append("""<p:attrNameLst><p:attrName>ppt_x</p:attrName><p:attrName>ppt_y</p:attrName></p:attrNameLst></p:cBhvr></p:animMotion>""")
        }
        "emph" -> {
          when {
            fx.rotByDeg != null -> {
              val byVal = (fx.rotByDeg * 60000f).roundToInt()
              sb.append("""<p:animRot by="$byVal"><p:cBhvr><p:cTn id="${allocId()}" dur="$dur" fill="hold"/>""")
              appendTargetEl(fx)
              sb.append("""<p:attrNameLst><p:attrName>r</p:attrName></p:attrNameLst></p:cBhvr></p:animRot>""")
            }
            fx.scaleByX != null || fx.scaleByY != null -> {
              val sx = ((fx.scaleByX ?: 1.25f) * 100000f).roundToInt()
              val sy = ((fx.scaleByY ?: fx.scaleByX ?: 1.25f) * 100000f).roundToInt()
              sb.append("""<p:animScale><p:cBhvr><p:cTn id="${allocId()}" dur="$dur" fill="hold"/>""")
              appendTargetEl(fx)
              sb.append("""</p:cBhvr><p:by x="$sx" y="$sy"/></p:animScale>""")
            }
            !fx.colorToHex.isNullOrBlank() -> {
              val attrN = fx.colorAttrName?.ifBlank { "fillcolor" } ?: "fillcolor"
              sb.append("""<p:animClr clrSpc="rgb"><p:cBhvr><p:cTn id="${allocId()}" dur="$dur" fill="hold"/>""")
              appendTargetEl(fx)
              sb.append("""<p:attrNameLst><p:attrName>${escapeXml(attrN)}</p:attrName></p:attrNameLst></p:cBhvr>""")
              sb.append("""<p:to><a:srgbClr val="${cleanHex6(fx.colorToHex)}"/></p:to></p:animClr>""")
            }
            else -> {
              sb.append("""<p:anim calcmode="lin" valueType="num"><p:cBhvr><p:cTn id="${allocId()}" dur="$dur" fill="hold"/>""")
              appendTargetEl(fx)
              sb.append("""<p:attrNameLst><p:attrName>style.opacity</p:attrName></p:attrNameLst></p:cBhvr></p:anim>""")
            }
          }
        }
        "mediacall" -> {
          val cmdStr = when (fx.mediaAction) {
            "pause" -> "pause"
            "stop" -> "stop"
            else -> "playFrom(0.0)"
          }
          sb.append("""<p:cmd type="call" cmd="$cmdStr"><p:cBhvr><p:cTn id="${allocId()}" dur="1" fill="hold"/>""")
          appendTargetEl(fx)
          sb.append("</p:cBhvr></p:cmd>")
        }
        else -> {
          // Entrance or Exit
          val isExit = fx.presetClass == "exit"
          val visVal = if (isExit) "hidden" else "visible"
          sb.append("""<p:set><p:cBhvr><p:cTn id="${allocId()}" dur="1" fill="hold"><p:stCondLst><p:cond delay="${if (isExit) dur else 0}"/></p:stCondLst></p:cTn>""")
          appendTargetEl(fx)
          sb.append("""<p:attrNameLst><p:attrName>style.visibility</p:attrName></p:attrNameLst></p:cBhvr><p:to><p:strVal val="$visVal"/></p:to></p:set>""")
          if (!fx.filterName.isNullOrBlank()) {
            val trDir = fx.filterTransition ?: if (isExit) "out" else "in"
            sb.append("""<p:animEffect transition="$trDir" filter="${escapeXml(fx.filterName)}"><p:cBhvr><p:cTn id="${allocId()}" dur="$dur"/>""")
            appendTargetEl(fx)
            sb.append("</p:cBhvr></p:animEffect>")
          } else {
            sb.append("""<p:anim calcmode="lin" valueType="num"><p:cBhvr><p:cTn id="${allocId()}" dur="$dur" fill="hold"/>""")
            appendTargetEl(fx)
            sb.append("""<p:attrNameLst><p:attrName>style.opacity</p:attrName></p:attrNameLst></p:cBhvr></p:anim>""")
          }
        }
      }

      // After-Effect (dim / hide / hideOnNextClick)
      when (fx.afterEffectMode) {
        "dim" -> {
          val dimHex = cleanHex6(fx.afterEffectColorHex ?: "#94A3B8")
          sb.append("""<p:set><p:cBhvr><p:cTn id="${allocId()}" dur="1" fill="hold" afterEffect="1"/>""")
          appendTargetEl(fx)
          sb.append("""<p:attrNameLst><p:attrName>style.color</p:attrName></p:attrNameLst></p:cBhvr><p:to><a:srgbClr val="$dimHex"/></p:to></p:set>""")
        }
        "hide" -> {
          sb.append("""<p:set><p:cBhvr><p:cTn id="${allocId()}" dur="1" fill="hold" afterEffect="1"/>""")
          appendTargetEl(fx)
          sb.append("""<p:attrNameLst><p:attrName>style.visibility</p:attrName></p:attrNameLst></p:cBhvr><p:to><p:strVal val="hidden"/></p:to></p:set>""")
        }
        "hideOnNextClick" -> {
          sb.append("""<p:set><p:cBhvr><p:cTn id="${allocId()}" dur="1" fill="hold" afterEffect="1"><p:stCondLst><p:cond delay="1"/></p:stCondLst></p:cTn>""")
          appendTargetEl(fx)
          sb.append("""<p:attrNameLst><p:attrName>style.visibility</p:attrName></p:attrNameLst></p:cBhvr><p:to><p:strVal val="hidden"/></p:to></p:set>""")
        }
      }

      sb.append("</p:childTnLst>")

      // Effect Sound
      if (!fx.soundMediaFileName.isNullOrBlank() || !fx.soundPreset.isNullOrBlank()) {
        appendSoundActionXml(sb, fx.soundMediaFileName, fx.soundPreset, addRel, mediaLocalToZipPath, wrapInSndAc = false)
      }

      sb.append("</p:cTn></p:par>")
    }

    fun appendStepGroup(effects: List<PptxAnimEffect>) {
      if (effects.isEmpty()) return
      sb.append("""<p:par><p:cTn id="${allocId()}" fill="hold"><p:stCondLst><p:cond delay="0"/></p:stCondLst><p:childTnLst>""")
      effects.forEach { appendSingleEffectPar(it) }
      sb.append("</p:childTnLst></p:cTn></p:par>")
    }

    sb.append("<p:timing><p:tnLst><p:par>")
    sb.append("""<p:cTn id="${allocId()}" dur="indefinite" restart="never" nodeType="tmRoot"><p:childTnLst>""")

    // 1. mainSeq
    if (timeline.autoStartEffects.isNotEmpty() || timeline.mainSteps.isNotEmpty()) {
      sb.append("""<p:seq concurrent="1" nextAc="seek"><p:cTn id="${allocId()}" dur="indefinite" nodeType="mainSeq"><p:childTnLst>""")
      if (timeline.autoStartEffects.isNotEmpty()) {
        appendStepGroup(timeline.autoStartEffects)
      }
      timeline.mainSteps.forEach { step ->
        appendStepGroup(step.effects)
      }
      sb.append("</p:childTnLst></p:cTn></p:seq>")
    }

    // 2. interactiveSeq (Triggers)
    timeline.triggers.forEach { trig ->
      if (trig.steps.isNotEmpty()) {
        sb.append("""<p:seq concurrent="1" nextAc="seek"><p:cTn id="${allocId()}" dur="indefinite" nodeType="interactiveSeq">""")
        sb.append("""<p:stCondLst><p:cond evt="onClick" delay="0"><p:tgtEl><p:spTgt spid="${escapeXml(trig.triggerSpid)}"/></p:tgtEl></p:cond></p:stCondLst>""")
        sb.append("<p:childTnLst>")
        trig.steps.forEach { step ->
          appendStepGroup(step.effects)
        }
        sb.append("</p:childTnLst></p:cTn></p:seq>")
      }
    }

    sb.append("</p:childTnLst></p:cTn></p:par></p:tnLst></p:timing>")
  }

  /**
   * Renders a [PptxChartData] cleanly to PNG bytes using Android Canvas (for embedding into `.pptx` for PC).
   */
  private fun renderChartToPngBytes(chart: PptxChartData, widthPx: Int, heightPx: Int): ByteArray {
    val w = widthPx.coerceIn(320, 1200)
    val h = heightPx.coerceIn(220, 900)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawChartOnCanvas(canvas, chart, RectF(0f, 0f, w.toFloat(), h.toFloat()))
    val out = java.io.ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
    bmp.recycle()
    return out.toByteArray()
  }

  /**
   * Exports all slides of [deck] into a Landscape PDF file using Android's built-in [PdfDocument].
   */
  fun exportDeckToPdf(context: Context, deck: PptxDeckDocument, outputFile: File) {
    outputFile.parentFile?.mkdirs()
    val pdf = PdfDocument()
    val pageW = 842 // A4 landscape points
    val pageH = 595
    val cacheDir = deck.cacheDirPath?.let { File(it) }
    val scaleX = pageW.toFloat() / deck.canvasWidthPx.toFloat().coerceAtLeast(1f)
    val scaleY = pageH.toFloat() / deck.canvasHeightPx.toFloat().coerceAtLeast(1f)
    val scale = minOf(scaleX, scaleY)
    val offsetX = (pageW - deck.canvasWidthPx * scale) / 2f
    val offsetY = (pageH - deck.canvasHeightPx * scale) / 2f

    try {
      deck.slides.forEachIndexed { idx, slide ->
        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)
        drawSlideOnAndroidCanvas(
          canvas = canvas,
          deck = deck,
          slide = slide,
          cacheDir = cacheDir,
        )
        canvas.restore()
        pdf.finishPage(page)
      }
      FileOutputStream(outputFile).buffered().use { pdf.writeTo(it) }
    } finally {
      pdf.close()
    }
  }

  private fun drawSlideOnAndroidCanvas(
    canvas: Canvas,
    deck: PptxDeckDocument,
    slide: PptxSlidePage,
    cacheDir: File?,
  ) {
    val w = deck.canvasWidthPx.toFloat()
    val h = deck.canvasHeightPx.toFloat()
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    when (val bg = slide.background) {
      is PptxBackground.Solid -> {
        bgPaint.color = parseAndroidColor(bg.hexColor, Color.WHITE)
        canvas.drawRect(0f, 0f, w, h, bgPaint)
      }
      is PptxBackground.Gradient -> {
        val c1 = parseAndroidColor(bg.stops.firstOrNull()?.hexColor ?: "#FFFFFF", Color.WHITE)
        val c2 = parseAndroidColor(bg.stops.lastOrNull()?.hexColor ?: "#E2E8F0", Color.LTGRAY)
        bgPaint.shader = LinearGradient(0f, 0f, w, h, c1, c2, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, bgPaint)
      }
      is PptxBackground.Image -> {
        bgPaint.color = parseAndroidColor(bg.fallbackHex, Color.WHITE)
        canvas.drawRect(0f, 0f, w, h, bgPaint)
        val file = cacheDir?.let { File(it, bg.mediaFileName) }
        if (file != null && file.exists()) {
          runCatching {
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            if (bmp != null) {
              canvas.drawBitmap(bmp, null, RectF(0f, 0f, w, h), null)
              bmp.recycle()
            }
          }
        }
      }
    }

    for (el in slide.elements) {
      val left = EmuMetrics.emuToPx(el.xEmu).toFloat()
      val top = EmuMetrics.emuToPx(el.yEmu).toFloat()
      val ew = EmuMetrics.emuToPx(el.cxEmu).toFloat().coerceAtLeast(2f)
      val eh = EmuMetrics.emuToPx(el.cyEmu).toFloat().coerceAtLeast(2f)
      val rect = RectF(left, top, left + ew, top + eh)

      canvas.save()
      if (kotlin.math.abs(el.rotationDeg) > 0.1f) {
        canvas.rotate(el.rotationDeg, rect.centerX(), rect.centerY())
      }
      when (el) {
        is PptxShapeElement -> {
          if (el.chartData != null) {
            drawChartOnCanvas(canvas, el.chartData, rect)
          } else {
            drawShapeOnCanvas(canvas, el, rect)
            drawParagraphsOnCanvas(canvas, el.paragraphs, rect, el.verticalAlign, el.insets)
          }
        }
        is PptxImageElement -> {
          val imgFile = cacheDir?.let { File(it, el.mediaFileName) }
          if (imgFile != null && imgFile.exists()) {
            runCatching {
              val bmp = BitmapFactory.decodeFile(imgFile.absolutePath)
              if (bmp != null) {
                canvas.drawBitmap(bmp, null, rect, null)
                bmp.recycle()
              }
            }
          } else {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
            canvas.drawRoundRect(rect, 12f, 12f, p)
          }
        }
        is PptxTableElement -> {
          drawTableOnCanvas(canvas, el, rect, deck.theme)
        }
      }
      canvas.restore()
    }

    // Header / Footer / Slide Number
    val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#64748B")
      textSize = 14f
    }
    if (slide.headerText.isNotBlank()) {
      metaPaint.textAlign = Paint.Align.RIGHT
      canvas.drawText(slide.headerText, w - 36f, 26f, metaPaint)
    }
    if (slide.footerText.isNotBlank()) {
      metaPaint.textAlign = Paint.Align.LEFT
      canvas.drawText(slide.footerText, 36f, h - 16f, metaPaint)
    }
    if (slide.showSlideNumber) {
      metaPaint.textAlign = Paint.Align.RIGHT
      canvas.drawText(slide.slideNumber.toString(), w - 36f, h - 16f, metaPaint)
    }
  }

  private fun drawShapeOnCanvas(canvas: Canvas, el: PptxShapeElement, rect: RectF) {
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val hasFill = when (val f = el.fill) {
      PptxFill.None -> false
      is PptxFill.Solid -> {
        fillPaint.color = parseAndroidColor(f.hexColor, Color.TRANSPARENT)
        fillPaint.alpha = (f.alpha * 255f).roundToInt().coerceIn(0, 255)
        true
      }
      is PptxFill.Gradient -> {
        val c1 = parseAndroidColor(f.stops.firstOrNull()?.hexColor ?: "#2563EB", Color.BLUE)
        val c2 = parseAndroidColor(f.stops.lastOrNull()?.hexColor ?: "#60A5FA", Color.CYAN)
        fillPaint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, c1, c2, Shader.TileMode.CLAMP)
        true
      }
      is PptxFill.Image -> false
    }

    val strokePaint = if (!el.strokeColorHex.isNullOrBlank() && el.strokeWidthPt > 0f) {
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = parseAndroidColor(el.strokeColorHex, Color.DKGRAY)
        strokeWidth = EmuMetrics.ptToPx(el.strokeWidthPt).toFloat().coerceAtLeast(1f)
      }
    } else null

    if (el.isConnector || el.presetGeom == "line") {
      val sp = strokePaint ?: Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#1E293B")
        strokeWidth = 2.5f
      }
      canvas.drawLine(rect.left, rect.centerY(), rect.right, rect.centerY(), sp)
      return
    }

    when (el.presetGeom) {
      "ellipse", "oval" -> {
        if (hasFill) canvas.drawOval(rect, fillPaint)
        if (strokePaint != null) canvas.drawOval(rect, strokePaint)
      }
      "roundRect" -> {
        val r = minOf(rect.width(), rect.height()) * (el.cornerRadiusRatio ?: 0.16f)
        if (hasFill) canvas.drawRoundRect(rect, r, r, fillPaint)
        if (strokePaint != null) canvas.drawRoundRect(rect, r, r, strokePaint)
      }
      else -> {
        if (hasFill) canvas.drawRect(rect, fillPaint)
        if (strokePaint != null) canvas.drawRect(rect, strokePaint)
      }
    }
  }

  private fun drawParagraphsOnCanvas(
    canvas: Canvas,
    paragraphs: List<PptxParagraph>,
    rect: RectF,
    verticalAlign: String,
    insets: PptxInsets,
  ) {
    if (paragraphs.isEmpty()) return
    val padL = EmuMetrics.ptToPx(insets.leftPt).toFloat()
    val padT = EmuMetrics.ptToPx(insets.topPt).toFloat()
    val padR = EmuMetrics.ptToPx(insets.rightPt).toFloat()
    val availW = (rect.width() - padL - padR).roundToInt().coerceAtLeast(24)

    var cursorY = rect.top + padT
    val layouts = paragraphs.map { p ->
      val firstRun = p.runs.firstOrNull()
      val text = buildString {
        if (p.bulletChar != null) append("${p.bulletChar} ")
        else if (p.autoNumType != null) append("• ")
        p.runs.forEach { append(it.text) }
      }
      val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = parseAndroidColor(firstRun?.colorHex ?: "#1F2937", Color.BLACK)
        textSize = EmuMetrics.ptToPx(firstRun?.fontSizePt ?: 18f).toFloat()
        typeface = Typeface.create(
          Typeface.DEFAULT,
          when {
            firstRun?.isBold == true && firstRun.isItalic -> Typeface.BOLD_ITALIC
            firstRun?.isBold == true -> Typeface.BOLD
            firstRun?.isItalic == true -> Typeface.ITALIC
            else -> Typeface.NORMAL
          },
        )
      }
      val align = when (p.alignment) {
        "center" -> Layout.Alignment.ALIGN_CENTER
        "right" -> Layout.Alignment.ALIGN_OPPOSITE
        else -> Layout.Alignment.ALIGN_NORMAL
      }
      StaticLayout.Builder.obtain(text, 0, text.length, tp, availW)
        .setAlignment(align)
        .setLineSpacing(0f, (p.lineSpacingPercent ?: 115f) / 100f)
        .build()
    }

    val totalH = layouts.sumOf { it.height }
    if (verticalAlign == "middle" && totalH < rect.height()) {
      cursorY = rect.top + (rect.height() - totalH) / 2f
    } else if (verticalAlign == "bottom" && totalH < rect.height()) {
      cursorY = rect.bottom - totalH - padT
    }

    canvas.save()
    canvas.clipRect(rect)
    for (sl in layouts) {
      canvas.save()
      canvas.translate(rect.left + padL, cursorY)
      sl.draw(canvas)
      canvas.restore()
      cursorY += sl.height + 6f
    }
    canvas.restore()
  }

  private fun drawTableOnCanvas(canvas: Canvas, el: PptxTableElement, rect: RectF, theme: PptxThemePalette) {
    if (el.rows.isEmpty()) return
    val rowCount = el.rows.size
    val colCount = el.rows.maxOfOrNull { it.cells.size }?.coerceAtLeast(1) ?: 1
    val cellW = rect.width() / colCount
    val cellH = rect.height() / rowCount
    val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      color = Color.parseColor("#CBD5E1")
      strokeWidth = 1.2f
    }
    val accent = parseAndroidColor(theme.resolveSchemeColor("accent1"), Color.parseColor("#2563EB"))

    el.rows.forEachIndexed { r, row ->
      row.cells.forEachIndexed { c, cell ->
        val cellRect = RectF(rect.left + c * cellW, rect.top + r * cellH, rect.left + (c + 1) * cellW, rect.top + (r + 1) * cellH)
        fillP.color = when {
          !cell.fillHex.isNullOrBlank() -> parseAndroidColor(cell.fillHex, Color.WHITE)
          r == 0 && el.firstRowAccent -> Color.argb(46, Color.red(accent), Color.green(accent), Color.blue(accent))
          el.bandRows && r % 2 == 1 -> Color.parseColor("#F8FAFC")
          else -> Color.WHITE
        }
        canvas.drawRect(cellRect, fillP)
        canvas.drawRect(cellRect, borderP)
        drawParagraphsOnCanvas(canvas, cell.paragraphs, cellRect, cell.verticalAlign, cell.insets)
      }
    }
  }

  private fun drawChartOnCanvas(canvas: Canvas, chart: PptxChartData, rect: RectF) {
    val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); style = Paint.Style.STROKE; strokeWidth = 2f }
    canvas.drawRoundRect(rect, 10f, 10f, bgP)
    canvas.drawRoundRect(rect, 10f, 10f, borderP)

    val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#0F172A")
      textSize = (rect.height() * 0.068f).coerceIn(14f, 24f)
      typeface = Typeface.DEFAULT_BOLD
      textAlign = Paint.Align.CENTER
    }
    canvas.drawText(chart.title, rect.centerX(), rect.top + titleP.textSize + 10f, titleP)

    val cats = chart.categories.ifEmpty { listOf("A", "B", "C") }
    val vals = chart.values.ifEmpty { listOf(40f, 70f, 55f) }
    val count = minOf(cats.size, vals.size).coerceAtLeast(1)
    val maxVal = max(1f, vals.take(count).maxOrNull() ?: 100f)
    val colors = listOf(
      parseAndroidColor(chart.seriesColorHex, Color.parseColor("#2563EB")),
      Color.parseColor("#EA580C"),
      Color.parseColor("#16A34A"),
      Color.parseColor("#7C3AED"),
      Color.parseColor("#0D9488"),
      Color.parseColor("#D97706"),
    )

    val padL = rect.left + 44f
    val padR = rect.right - 24f
    val padT = rect.top + titleP.textSize + 28f
    val padB = rect.bottom - 34f
    val plotW = (padR - padL).coerceAtLeast(30f)
    val plotH = (padB - padT).coerceAtLeast(30f)
    val barP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val labelP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#334155")
      textSize = 12f
      textAlign = Paint.Align.CENTER
    }

    when (chart.chartType.lowercase()) {
      "bar" -> {
        val slot = plotH / count
        val bh = slot * 0.56f
        for (i in 0 until count) {
          val bw = (vals[i].coerceAtLeast(0f) / maxVal) * (plotW - 40f)
          val y = padT + i * slot + (slot - bh) / 2f
          barP.color = colors[i % colors.size]
          canvas.drawRoundRect(RectF(padL + 30f, y, padL + 30f + bw, y + bh), 4f, 4f, barP)
          labelP.textAlign = Paint.Align.RIGHT
          canvas.drawText(cats[i].take(8), padL + 24f, y + bh / 2f + 4f, labelP)
        }
      }
      "line" -> {
        val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = colors[0]
          style = Paint.Style.STROKE
          strokeWidth = 3.5f
        }
        val path = Path()
        for (i in 0 until count) {
          val x = if (count == 1) padL + plotW / 2f else padL + plotW * i / (count - 1)
          val y = padB - (vals[i].coerceAtLeast(0f) / maxVal) * plotH
          if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, lineP)
        for (i in 0 until count) {
          val x = if (count == 1) padL + plotW / 2f else padL + plotW * i / (count - 1)
          val y = padB - (vals[i].coerceAtLeast(0f) / maxVal) * plotH
          barP.color = colors[0]
          canvas.drawCircle(x, y, 5.5f, barP)
          canvas.drawText(cats[i].take(8), x, padB + 18f, labelP)
        }
      }
      "pie" -> {
        val total = vals.take(count).sumOf { it.coerceAtLeast(0f).toDouble() }.coerceAtLeast(1.0)
        val radius = minOf(plotW * 0.32f, plotH * 0.45f)
        val cx = padL + plotW * 0.36f
        val cy = padT + plotH * 0.5f
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        var start = -90f
        for (i in 0 until count) {
          val sweep = ((vals[i].coerceAtLeast(0f) / total) * 360.0).toFloat()
          barP.color = colors[i % colors.size]
          canvas.drawArc(oval, start, sweep, true, barP)
          val legX = padL + plotW * 0.68f
          val legY = padT + 18f + i * 22f
          canvas.drawRect(legX, legY - 10f, legX + 12f, legY + 2f, barP)
          labelP.textAlign = Paint.Align.LEFT
          canvas.drawText(cats[i].take(10), legX + 18f, legY, labelP)
          start += sweep
        }
      }
      else -> {
        val slot = plotW / count
        val bw = slot * 0.54f
        for (i in 0 until count) {
          val bh = (vals[i].coerceAtLeast(0f) / maxVal) * plotH
          val x = padL + i * slot + (slot - bw) / 2f
          barP.color = colors[i % colors.size]
          canvas.drawRoundRect(RectF(x, padB - bh, x + bw, padB), 4f, 4f, barP)
          canvas.drawText(cats[i].take(8), x + bw / 2f, padB + 18f, labelP)
        }
      }
    }
  }

  /**
   * Saves a copy of [sourceFile] to `Documents/EduOffice/` via MediaStore (API 29+, zero permissions).
   */
  fun exportToPublicDocumentsEduOffice(
    context: Context,
    sourceFile: File,
    displayFileName: String,
  ): Boolean {
    if (!sourceFile.exists()) return false
    val safeName = if (displayFileName.endsWith(".pptx", true)) displayFileName else "$displayFileName.pptx"
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
          put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.openxmlformats-officedocument.presentationml.presentation")
          put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/EduOffice")
          put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values) ?: return false
        resolver.openOutputStream(uri)?.use { os ->
          FileInputStream(sourceFile).use { fis ->
            fis.copyTo(os, BUFFER_SIZE)
          }
        }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
      } else {
        val docsDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "EduOffice").apply { mkdirs() }
        sourceFile.copyTo(File(docsDir, safeName), overwrite = true)
        true
      }
    }.getOrDefault(false)
  }

  /**
   * Imports an image picked via Android Photo Picker into [cacheDir] with safe max-1600px downscaling (zero OOM).
   */
  fun copyOptimizedImageToCache(context: Context, uri: Uri, cacheDir: File): String? {
    cacheDir.mkdirs()
    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
      val maxDim = max(bounds.outWidth, bounds.outHeight)
      var sample = 1
      while (maxDim / sample > 1600) sample *= 2
      val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
      val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        ?: return null
      val outName = "img_${UUID.randomUUID().toString().take(8)}.jpg"
      val outFile = File(cacheDir, outName)
      FileOutputStream(outFile).use { fos ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
      }
      bmp.recycle()
      outName
    }.getOrNull()
  }

  /**
   * Streams video or audio picked via Photo Picker / SAF into [cacheDir] using an 8KB buffer (zero OOM).
   */
  fun copyStreamedMediaToCache(context: Context, uri: Uri, cacheDir: File, defaultExt: String): String? {
    cacheDir.mkdirs()
    return runCatching {
      val outName = "av_${UUID.randomUUID().toString().take(8)}.$defaultExt"
      val outFile = File(cacheDir, outName)
      context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(outFile).use { output ->
          val buf = ByteArray(BUFFER_SIZE)
          while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            output.write(buf, 0, n)
          }
        }
      } ?: return null
      if (outFile.length() > 0L) outName else {
        outFile.delete()
        null
      }
    }.getOrNull()
  }

  private fun parseAndroidColor(hex: String, fallback: Int): Int {
    return runCatching { Color.parseColor(if (hex.startsWith("#")) hex else "#$hex") }.getOrDefault(fallback)
  }

  private fun cleanHex6(hex: String): String {
    val clean = hex.trim().removePrefix("#").uppercase()
    return if (clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' }) clean else "1F2937"
  }

  private fun escapeXml(raw: String): String = buildString(raw.length + 12) {
    for (c in raw) {
      when (c) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&apos;")
        else -> append(c)
      }
    }
  }
}
