package com.example.data.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure-Kotlin 100% offline .pptx parser using java.util.zip.ZipInputStream + android.util.Xml.
 * - Reads exact slide dimensions from ppt/presentation.xml (<p:sldSz>)
 * - Extracts ppt/media/ into a dedicated session cache directory with memory-safe image downscaling
 * - Inherits theme colors, color maps, backgrounds, and placeholder geometry from theme -> slideMaster -> slideLayout
 * - Isolates every element and slide with try-catch so complex SmartArt/charts never crash rendering
 */
object PptxLayoutParser {
  private const val MAX_XML_ENTRY_BYTES = 4 * 1024 * 1024
  private const val MAX_MEDIA_BYTES = 18 * 1024 * 1024
  private const val MAX_AV_MEDIA_BYTES = 128 * 1024 * 1024
  private const val MAX_IMAGE_DIMENSION = 1920
  private const val CACHE_DIR_PREFIX = "pptx_render_"
  private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "svg")
  private val VIDEO_EXTS = setOf("mp4", "m4v", "webm", "mkv", "3gp", "mov")
  private val AV_EXTS = setOf("mp3", "wav", "m4a", "mp4", "m4v", "mkv", "3gp", "mov", "ogg", "webm", "aac")

  private data class Xfrm(
    val x: Long = 0L,
    val y: Long = 0L,
    val cx: Long = 0L,
    val cy: Long = 0L,
    val rotDeg: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val chOffX: Long = 0L,
    val chOffY: Long = 0L,
    val chExtCx: Long = 0L,
    val chExtCy: Long = 0L,
    val hasPosition: Boolean = false,
  )

  private data class PlaceholderDefaults(
    val xfrm: Xfrm? = null,
    val defaultFontSizePt: Float? = null,
    val defaultColorHex: String? = null,
    val defaultBold: Boolean? = null,
    val defaultAlign: String? = null,
    val defaultAnchor: String? = null,
  )

  private data class MasterOrLayoutData(
    val background: PptxBackground? = null,
    val colorMap: Map<String, String> = emptyMap(),
    val placeholdersByKey: Map<String, PlaceholderDefaults> = emptyMap(),
    val staticElements: List<PptxElement> = emptyList(),
    val titleFontSizePt: Float = 40f,
    val titleColorHex: String? = null,
    val bodyFontSizePt: Float = 20f,
    val bodyColorHex: String? = null,
    val otherFontSizePt: Float = 18f,
  )

  private data class ParsedColor(
    val hex: String,
    val alpha: Float = 1f,
  )

  fun isLegacyBinaryPpt(file: File, titleHint: String = ""): Boolean {
    val lower = "${file.name} $titleHint".lowercase()
    val hasOle2Magic = runCatching {
      file.inputStream().use { input ->
        val header = ByteArray(4)
        val n = input.read(header)
        n >= 4 &&
          header[0] == 0xD0.toByte() &&
          header[1] == 0xCF.toByte() &&
          header[2] == 0x11.toByte() &&
          header[3] == 0xE0.toByte()
      }
    }.getOrDefault(false)
    if (hasOle2Magic) return true
    val hasZipMagic = runCatching {
      file.inputStream().use { input ->
        val header = ByteArray(2)
        val n = input.read(header)
        n >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
      }
    }.getOrDefault(false)
    if (hasZipMagic) return false
    return lower.contains(".ppt") && !lower.contains(".pptx") && !lower.contains(".ppsx")
  }

  fun cleanupCacheDir(cacheDirPath: String?, appCacheDir: File) {
    if (cacheDirPath.isNullOrBlank()) return
    runCatching {
      val target = File(cacheDirPath).canonicalFile
      val root = appCacheDir.canonicalFile
      if (target.exists() && target.path.startsWith(root.path) && target.name.startsWith(CACHE_DIR_PREFIX)) {
        target.deleteRecursively()
      }
    }
  }

  fun parsePptx(file: File, appCacheDir: File, titleHint: String = ""): PptxDeckDocument {
    if (isLegacyBinaryPpt(file, titleHint)) {
      return PptxDeckDocument(isLegacyPpt = true)
    }

    val sessionCacheDir = File(appCacheDir, "$CACHE_DIR_PREFIX${UUID.randomUUID()}").apply { mkdirs() }
    val xmlEntries = LinkedHashMap<String, ByteArray>()
    val mediaPathToLocalFile = LinkedHashMap<String, String>()

    runCatching {
      ZipInputStream(file.inputStream().buffered()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
          val entryName = entry.name.replace('\\', '/').trimStart('/')
          if (!entry.isDirectory) {
            when {
              entryName.endsWith(".xml", ignoreCase = true) ||
                entryName.endsWith(".rels", ignoreCase = true) -> {
                xmlEntries[entryName] = readBounded(zip, MAX_XML_ENTRY_BYTES)
              }
              entryName.startsWith("ppt/media/", ignoreCase = true) -> {
                val ext = entryName.substringAfterLast('.', "").lowercase()
                if (ext in IMAGE_EXTS) {
                  val rawBytes = readBounded(zip, MAX_MEDIA_BYTES)
                  if (rawBytes.isNotEmpty()) {
                    val savedName = saveMediaOptimized(rawBytes, ext, sessionCacheDir, mediaPathToLocalFile.size)
                    if (savedName != null) {
                      mediaPathToLocalFile[entryName.lowercase()] = savedName
                    }
                  }
                } else if (ext in AV_EXTS) {
                  val savedName = saveStreamMediaToFile(zip, ext, sessionCacheDir, mediaPathToLocalFile.size, MAX_AV_MEDIA_BYTES)
                  if (savedName != null) {
                    mediaPathToLocalFile[entryName.lowercase()] = savedName
                  }
                }
              }
            }
          }
          entry = zip.nextEntry
        }
      }
    }

    if (xmlEntries.isEmpty()) {
      cleanupCacheDir(sessionCacheDir.absolutePath, appCacheDir)
      return PptxDeckDocument(isLegacyPpt = isLegacyBinaryPpt(file, titleHint))
    }

    // 1. Parse presentation.xml (slide dimensions + ordered slide rIds)
    val presRels = parseRels(xmlEntries["ppt/_rels/presentation.xml.rels"], "ppt/")
    var slideWidthEmu = EmuMetrics.DEFAULT_WIDTH_16_9_EMU
    var slideHeightEmu = EmuMetrics.DEFAULT_HEIGHT_16_9_EMU
    val orderedSlidePaths = mutableListOf<String>()
    val presXml = xmlEntries["ppt/presentation.xml"]
    if (presXml != null) {
      runCatching {
        val parser = newParser(presXml)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
          if (event == XmlPullParser.START_TAG) {
            when (localName(parser.name)) {
              "sldSz" -> {
                attrLong(parser, "cx")?.takeIf { it > 0L }?.let { slideWidthEmu = it }
                attrLong(parser, "cy")?.takeIf { it > 0L }?.let { slideHeightEmu = it }
              }
              "sldId" -> {
                val rId = attrValue(parser, "id")
                val target = rId?.let { presRels[it] }
                if (!target.isNullOrBlank()) orderedSlidePaths.add(target)
              }
            }
          }
          event = parser.next()
        }
      }
    }
    if (orderedSlidePaths.isEmpty()) {
      val slideRegex = Regex("""^ppt/slides/slide(\d+)\.xml$""", RegexOption.IGNORE_CASE)
      orderedSlidePaths.addAll(
        xmlEntries.keys
          .mapNotNull { path -> slideRegex.matchEntire(path)?.let { it.groupValues[1].toInt() to path } }
          .sortedBy { it.first }
          .map { it.second }
      )
    }

    // 2. Parse Theme (theme1.xml or first theme in ppt/theme/)
    val baseTheme = parseTheme(
      xmlEntries["ppt/theme/theme1.xml"]
        ?: xmlEntries.entries.firstOrNull { it.key.startsWith("ppt/theme/") && it.key.endsWith(".xml") }?.value
    )

    // 3. Parse SlideMasters & SlideLayouts lazily/cached
    val masterCache = HashMap<String, Pair<MasterOrLayoutData, PptxThemePalette>>()
    val layoutCache = HashMap<String, Pair<MasterOrLayoutData, String?>>() // layoutData + masterPath

    fun getMaster(masterPath: String?): Pair<MasterOrLayoutData, PptxThemePalette> {
      val key = masterPath ?: xmlEntries.keys.firstOrNull {
        it.startsWith("ppt/slideMasters/") && it.endsWith(".xml") && !it.contains("_rels")
      } ?: return MasterOrLayoutData() to baseTheme

      masterCache[key]?.let { return it }
      val bytes = xmlEntries[key] ?: return MasterOrLayoutData() to baseTheme
      val rels = parseRels(xmlEntries[relsPathFor(key)], dirOf(key))
      // Check if master links a specific theme
      val themeTarget = rels.values.firstOrNull { it.contains("ppt/theme/", ignoreCase = true) }
      val masterBaseTheme = themeTarget?.let { xmlEntries[it] }?.let { parseTheme(it) } ?: baseTheme
      val colorMap = parseColorMap(bytes)
      val mergedTheme = if (colorMap.isNotEmpty()) {
        masterBaseTheme.copy(colorMap = masterBaseTheme.colorMap + colorMap)
      } else {
        masterBaseTheme
      }
      val parsed = parseMasterOrLayout(
        xmlBytes = bytes,
        rels = rels,
        theme = mergedTheme,
        mediaMap = mediaPathToLocalFile,
        parentPlaceholders = emptyMap(),
        isMaster = true,
      )
      val result = parsed to mergedTheme
      masterCache[key] = result
      return result
    }

    fun getLayout(layoutPath: String?): Triple<MasterOrLayoutData, MasterOrLayoutData, PptxThemePalette> {
      if (layoutPath == null) {
        val (mData, mTheme) = getMaster(null)
        return Triple(MasterOrLayoutData(), mData, mTheme)
      }
      layoutCache[layoutPath]?.let { (lData, mPath) ->
        val (mData, mTheme) = getMaster(mPath)
        return Triple(lData, mData, mTheme)
      }
      val bytes = xmlEntries[layoutPath]
      val rels = parseRels(xmlEntries[relsPathFor(layoutPath)], dirOf(layoutPath))
      val masterPath = rels.values.firstOrNull { it.contains("slideMasters/", ignoreCase = true) }
      val (mData, mTheme) = getMaster(masterPath)
      val lData = if (bytes != null) {
        parseMasterOrLayout(
          xmlBytes = bytes,
          rels = rels,
          theme = mTheme,
          mediaMap = mediaPathToLocalFile,
          parentPlaceholders = mData.placeholdersByKey,
          isMaster = false,
        )
      } else {
        MasterOrLayoutData()
      }
      layoutCache[layoutPath] = lData to masterPath
      return Triple(lData, mData, mTheme)
    }

    // Build slide path -> 0-based index lookup for <a:hlinkClick ppaction="hlinksldjump">
    val slidePathToIndex = LinkedHashMap<String, Int>()
    orderedSlidePaths.forEachIndexed { i, p ->
      slidePathToIndex[p.lowercase()] = i
    }

    // 4. Parse every slide independently inside try-catch
    val slides = orderedSlidePaths.mapIndexedNotNull { idx, slidePath ->
      runCatching {
        val slideBytes = xmlEntries[slidePath] ?: return@mapIndexedNotNull null
        val slideRels = parseRels(xmlEntries[relsPathFor(slidePath)], dirOf(slidePath))
        val layoutPath = slideRels.values.firstOrNull { it.contains("slideLayouts/", ignoreCase = true) }
        val notesPath = slideRels.values.firstOrNull { it.contains("notesSlides/", ignoreCase = true) }

        val (layoutData, masterData, slideTheme) = getLayout(layoutPath)
        val mergedPlaceholders = LinkedHashMap<String, PlaceholderDefaults>().apply {
          putAll(masterData.placeholdersByKey)
          layoutData.placeholdersByKey.forEach { (k, v) ->
            val prev = this[k]
            this[k] = if (prev == null) v else PlaceholderDefaults(
              xfrm = v.xfrm ?: prev.xfrm,
              defaultFontSizePt = v.defaultFontSizePt ?: prev.defaultFontSizePt,
              defaultColorHex = v.defaultColorHex ?: prev.defaultColorHex,
              defaultBold = v.defaultBold ?: prev.defaultBold,
              defaultAlign = v.defaultAlign ?: prev.defaultAlign,
              defaultAnchor = v.defaultAnchor ?: prev.defaultAnchor,
            )
          }
        }

        val parsedSlide = parseSlideXml(
          xmlBytes = slideBytes,
          slideNumber = idx + 1,
          rels = slideRels,
          theme = slideTheme,
          mediaMap = mediaPathToLocalFile,
          slidePathToIndex = slidePathToIndex,
          placeholders = mergedPlaceholders,
          masterData = masterData,
          layoutData = layoutData,
        )
        val speakerNotes = notesPath?.let { xmlEntries[it] }?.let { parseNotesXml(it) }.orEmpty()
        parsedSlide.copy(speakerNotes = speakerNotes)
      }.getOrNull()
    }

    return PptxDeckDocument(
      slideWidthEmu = slideWidthEmu,
      slideHeightEmu = slideHeightEmu,
      slides = slides,
      theme = baseTheme,
      cacheDirPath = sessionCacheDir.absolutePath,
      isLegacyPpt = false,
    )
  }

  private fun saveStreamMediaToFile(
    zip: ZipInputStream,
    ext: String,
    cacheDir: File,
    index: Int,
    maxBytes: Int,
  ): String? {
    return runCatching {
      val outName = "av_${index}.$ext"
      val outFile = File(cacheDir, outName)
      val buf = ByteArray(16384)
      var total = 0
      FileOutputStream(outFile).use { fos ->
        while (total < maxBytes) {
          val n = zip.read(buf)
          if (n <= 0) break
          val take = minOf(n, maxBytes - total)
          fos.write(buf, 0, take)
          total += take
        }
      }
      if (total > 0) outName else {
        outFile.delete()
        null
      }
    }.getOrNull()
  }

  private fun saveMediaOptimized(
    rawBytes: ByteArray,
    ext: String,
    cacheDir: File,
    index: Int,
  ): String? {
    return runCatching {
      if (ext == "svg" || ext == "gif") {
        val outName = "media_${index}.$ext"
        File(cacheDir, outName).writeBytes(rawBytes)
        return outName
      }
      val bounds = runCatching {
        BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { opts ->
          BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
        }
      }.getOrNull()
      val origW = bounds?.outWidth ?: 0
      val origH = bounds?.outHeight ?: 0
      if (origW <= 0 || origH <= 0 || (origW <= MAX_IMAGE_DIMENSION && origH <= MAX_IMAGE_DIMENSION && rawBytes.size <= 1_500_000)) {
        val outName = "media_${index}.$ext"
        File(cacheDir, outName).writeBytes(rawBytes)
        return outName
      }

      var sample = 1
      val maxDim = max(origW, origH)
      while (maxDim / sample > MAX_IMAGE_DIMENSION) {
        sample *= 2
      }
      val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
      val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
      if (bmp == null) {
        val outName = "media_${index}.$ext"
        File(cacheDir, outName).writeBytes(rawBytes)
        return outName
      }
      val usePng = ext == "png" || ext == "webp"
      val outExt = if (usePng) "png" else "jpg"
      val outName = "media_${index}.$outExt"
      val outFile = File(cacheDir, outName)
      FileOutputStream(outFile).use { fos ->
        if (usePng) {
          bmp.compress(Bitmap.CompressFormat.PNG, 92, fos)
        } else {
          bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
        }
      }
      bmp.recycle()
      outName
    }.getOrNull()
  }

  private fun parseTheme(xmlBytes: ByteArray?): PptxThemePalette {
    if (xmlBytes == null) return PptxThemePalette()
    val colors = LinkedHashMap<String, String>(PptxThemePalette.defaultSchemeColors())
    var majorFont = "Calibri"
    var minorFont = "Calibri"
    runCatching {
      val parser = newParser(xmlBytes)
      var inClrScheme = false
      var currentSlot: String? = null
      var inMajor = false
      var inMinor = false
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val tag = localName(parser.name)
            when (tag) {
              "clrScheme" -> inClrScheme = true
              "majorFont" -> inMajor = true
              "minorFont" -> inMinor = true
              "latin" -> {
                val tf = attrValue(parser, "typeface")
                if (!tf.isNullOrBlank() && !tf.startsWith("+")) {
                  if (inMajor) majorFont = tf
                  else if (inMinor) minorFont = tf
                }
              }
              "srgbClr" -> if (inClrScheme && currentSlot != null) {
                attrValue(parser, "val")?.let { v ->
                  sanitizeHex(v)?.let { colors[currentSlot!!] = it }
                }
              }
              "sysClr" -> if (inClrScheme && currentSlot != null) {
                attrValue(parser, "lastClr")?.let { v ->
                  sanitizeHex(v)?.let { colors[currentSlot!!] = it }
                }
              }
              else -> if (inClrScheme && tag in setOf(
                  "dk1", "lt1", "dk2", "lt2",
                  "accent1", "accent2", "accent3", "accent4", "accent5", "accent6",
                  "hlink", "folHlink"
                )
              ) {
                currentSlot = tag
              }
            }
          }
          XmlPullParser.END_TAG -> {
            val tag = localName(parser.name)
            if (tag == "clrScheme") inClrScheme = false
            if (tag == currentSlot) currentSlot = null
            if (tag == "majorFont") inMajor = false
            if (tag == "minorFont") inMinor = false
          }
        }
        event = parser.next()
      }
    }
    return PptxThemePalette(
      schemeColors = colors,
      majorFont = majorFont,
      minorFont = minorFont,
    )
  }

  private fun parseColorMap(xmlBytes: ByteArray): Map<String, String> {
    val map = LinkedHashMap<String, String>()
    runCatching {
      val parser = newParser(xmlBytes)
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && localName(parser.name) == "clrMap") {
          for (i in 0 until parser.attributeCount) {
            val k = localName(parser.getAttributeName(i))
            val v = parser.getAttributeValue(i)
            if (k.isNotBlank() && v.isNotBlank()) map[k] = v
          }
          break
        }
        event = parser.next()
      }
    }
    return map
  }

  private fun parseMasterOrLayout(
    xmlBytes: ByteArray,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    mediaMap: Map<String, String>,
    parentPlaceholders: Map<String, PlaceholderDefaults>,
    isMaster: Boolean,
  ): MasterOrLayoutData {
    var background: PptxBackground? = null
    val placeholders = LinkedHashMap<String, PlaceholderDefaults>()
    val staticElements = mutableListOf<PptxElement>()
    var titleFontSizePt = 40f
    var titleColorHex: String? = null
    var bodyFontSizePt = 20f
    var bodyColorHex: String? = null
    var otherFontSizePt = 18f

    runCatching {
      val parser = newParser(xmlBytes)
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          when (localName(parser.name)) {
            "bg" -> {
              background = parseBackground(parser, rels, theme, mediaMap)
            }
            "txStyles" -> if (isMaster) {
              val styles = parseTxStyles(parser, theme)
              titleFontSizePt = styles.titleSize ?: titleFontSizePt
              titleColorHex = styles.titleColor
              bodyFontSizePt = styles.bodySize ?: bodyFontSizePt
              bodyColorHex = styles.bodyColor
              otherFontSizePt = styles.otherSize ?: otherFontSizePt
            }
            "spTree" -> {
              parseSpTree(
                parser = parser,
                rels = rels,
                theme = theme,
                mediaMap = mediaMap,
                slidePathToIndex = emptyMap(),
                placeholders = parentPlaceholders,
                masterData = null,
                slideNumber = 0,
                collectPlaceholdersInto = placeholders,
                outElements = staticElements,
                skipPlaceholdersInElements = true,
              )
            }
          }
        }
        event = parser.next()
      }
    }

    return MasterOrLayoutData(
      background = background,
      placeholdersByKey = placeholders,
      staticElements = staticElements,
      titleFontSizePt = titleFontSizePt,
      titleColorHex = titleColorHex,
      bodyFontSizePt = bodyFontSizePt,
      bodyColorHex = bodyColorHex,
      otherFontSizePt = otherFontSizePt,
    )
  }

  private data class MasterTxStyleResult(
    val titleSize: Float? = null,
    val titleColor: String? = null,
    val bodySize: Float? = null,
    val bodyColor: String? = null,
    val otherSize: Float? = null,
  )

  private fun parseTxStyles(parser: XmlPullParser, theme: PptxThemePalette): MasterTxStyleResult {
    var titleSize: Float? = null
    var titleColor: String? = null
    var bodySize: Float? = null
    var bodyColor: String? = null
    var otherSize: Float? = null
    var section = ""
    var inLvl1 = false
    val startDepth = parser.depth
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = localName(parser.name)
          when (tag) {
            "titleStyle", "bodyStyle", "otherStyle" -> section = tag
            "lvl1pPr" -> inLvl1 = true
            "defRPr" -> if (inLvl1) {
              val sz = attrInt(parser, "sz")?.let { it / 100f }
              if (sz != null && sz > 4f) {
                when (section) {
                  "titleStyle" -> titleSize = sz
                  "bodyStyle" -> bodySize = sz
                  "otherStyle" -> otherSize = sz
                }
              }
              val color = readDefRPrColor(parser, theme)
              if (color != null) {
                when (section) {
                  "titleStyle" -> titleColor = color.hex
                  "bodyStyle" -> bodyColor = color.hex
                }
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localName(parser.name)
          if (tag == "lvl1pPr") inLvl1 = false
          if (tag == "txStyles" && parser.depth == startDepth) break
        }
      }
      event = parser.next()
    }
    return MasterTxStyleResult(titleSize, titleColor, bodySize, bodyColor, otherSize)
  }

  private fun readDefRPrColor(parser: XmlPullParser, theme: PptxThemePalette): ParsedColor? {
    val startDepth = parser.depth
    var found: ParsedColor? = null
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && localName(parser.name) == "solidFill") {
        found = parseSolidFillColor(parser, theme)
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return found
  }

  private fun parseSlideXml(
    xmlBytes: ByteArray,
    slideNumber: Int,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    mediaMap: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
    placeholders: Map<String, PlaceholderDefaults>,
    masterData: MasterOrLayoutData,
    layoutData: MasterOrLayoutData,
  ): PptxSlidePage {
    var slideBg: PptxBackground? = null
    var showMasterSp = true
    var isHidden = false
    var transitionSpec: PptxTransitionSpec? = null
    var timeline = PptxSlideTimeline()
    val slideElements = mutableListOf<PptxElement>()

    runCatching {
      val parser = newParser(xmlBytes)
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          when (localName(parser.name)) {
            "sld" -> {
              if (attrValue(parser, "showMasterSp") == "0") showMasterSp = false
              if (attrValue(parser, "show") == "0") isHidden = true
            }
            "bg" -> {
              slideBg = parseBackground(parser, rels, theme, mediaMap)
            }
            "spTree" -> {
              parseSpTree(
                parser = parser,
                rels = rels,
                theme = theme,
                mediaMap = mediaMap,
                slidePathToIndex = slidePathToIndex,
                placeholders = placeholders,
                masterData = masterData,
                slideNumber = slideNumber,
                collectPlaceholdersInto = null,
                outElements = slideElements,
                skipPlaceholdersInElements = false,
              )
            }
            "transition" -> {
              runCatching {
                transitionSpec = PptxTimingParser.parseTransition(parser, rels, mediaMap)
              }
            }
            "AlternateContent" -> {
              runCatching {
                PptxTimingParser.parseAlternateTransition(parser, rels, mediaMap)?.let { parsed ->
                  transitionSpec = parsed
                }
              }
            }
            "timing" -> {
              runCatching {
                timeline = PptxTimingParser.parseTiming(parser, rels, mediaMap, theme)
              }
            }
          }
        }
        event = parser.next()
      }
    }

    val finalBg = slideBg ?: layoutData.background ?: masterData.background ?: PptxBackground.Solid(
      theme.resolveSchemeColor("bg1")
    )

    val combinedElements = ArrayList<PptxElement>(
      (if (showMasterSp) masterData.staticElements.size + layoutData.staticElements.size else 0) + slideElements.size
    )
    if (showMasterSp) {
      combinedElements.addAll(masterData.staticElements)
      combinedElements.addAll(layoutData.staticElements)
    }
    combinedElements.addAll(slideElements)

    val resolvedSpec = transitionSpec ?: PptxTransitionSpec(type = "none", durationMs = 400)
    val legacyType = when (resolvedSpec.type) {
      "none" -> if (transitionSpec == null) "fade" else "none"
      "cut" -> "none"
      "pull", "cover" -> "push"
      "strips", "comb" -> "wipe"
      "circle", "diamond" -> "zoom"
      else -> resolvedSpec.type
    }

    return PptxSlidePage(
      slideNumber = slideNumber,
      background = finalBg,
      elements = combinedElements,
      transitionType = legacyType,
      transitionDurationMs = resolvedSpec.durationMs,
      transition = resolvedSpec,
      timeline = timeline,
      isHidden = isHidden,
    )
  }

  private fun parseSpTree(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    mediaMap: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
    placeholders: Map<String, PlaceholderDefaults>,
    masterData: MasterOrLayoutData?,
    slideNumber: Int,
    collectPlaceholdersInto: MutableMap<String, PlaceholderDefaults>?,
    outElements: MutableList<PptxElement>,
    skipPlaceholdersInElements: Boolean,
  ) {
    val startDepth = parser.depth
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && parser.depth == startDepth + 1) {
        val tag = localName(parser.name)
        when (tag) {
          "sp" -> runCatching {
            parseShapeElement(
              parser = parser,
              rels = rels,
              theme = theme,
              mediaMap = mediaMap,
              slidePathToIndex = slidePathToIndex,
              placeholders = placeholders,
              masterData = masterData,
              slideNumber = slideNumber,
              collectPlaceholdersInto = collectPlaceholdersInto,
              skipPlaceholdersInElements = skipPlaceholdersInElements,
              isConnector = false,
            )?.let { outElements.add(it) }
          }.onFailure { skipToDepth(parser, startDepth + 1) }

          "cxnSp" -> runCatching {
            parseShapeElement(
              parser = parser,
              rels = rels,
              theme = theme,
              mediaMap = mediaMap,
              slidePathToIndex = slidePathToIndex,
              placeholders = placeholders,
              masterData = masterData,
              slideNumber = slideNumber,
              collectPlaceholdersInto = null,
              skipPlaceholdersInElements = false,
              isConnector = true,
            )?.let { outElements.add(it) }
          }.onFailure { skipToDepth(parser, startDepth + 1) }

          "pic" -> runCatching {
            parsePicElement(parser, rels, theme, mediaMap, slidePathToIndex)?.let { outElements.add(it) }
          }.onFailure { skipToDepth(parser, startDepth + 1) }

          "graphicFrame" -> runCatching {
            parseGraphicFrame(parser, rels, theme, slidePathToIndex)?.let { outElements.add(it) }
          }.onFailure { skipToDepth(parser, startDepth + 1) }

          "grpSp" -> runCatching {
            parseGroupElement(
              parser = parser,
              rels = rels,
              theme = theme,
              mediaMap = mediaMap,
              slidePathToIndex = slidePathToIndex,
              placeholders = placeholders,
              masterData = masterData,
              slideNumber = slideNumber,
              outElements = outElements,
            )
          }.onFailure { skipToDepth(parser, startDepth + 1) }

          "AlternateContent" -> {
            parseAlternateContent(
              parser = parser,
              rels = rels,
              theme = theme,
              mediaMap = mediaMap,
              slidePathToIndex = slidePathToIndex,
              placeholders = placeholders,
              masterData = masterData,
              slideNumber = slideNumber,
              outElements = outElements,
            )
          }

          else -> skipCurrentElement(parser)
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
  }

  private fun parseAlternateContent(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    mediaMap: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
    placeholders: Map<String, PlaceholderDefaults>,
    masterData: MasterOrLayoutData?,
    slideNumber: Int,
    outElements: MutableList<PptxElement>,
  ) {
    val startDepth = parser.depth
    var handledBranch = false
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && parser.depth == startDepth + 1) {
        val tag = localName(parser.name)
        if ((tag == "Fallback" || tag == "Choice") && !handledBranch) {
          val beforeSize = outElements.size
          parseSpTree(
            parser = parser,
            rels = rels,
            theme = theme,
            mediaMap = mediaMap,
            slidePathToIndex = slidePathToIndex,
            placeholders = placeholders,
            masterData = masterData,
            slideNumber = slideNumber,
            collectPlaceholdersInto = null,
            outElements = outElements,
            skipPlaceholdersInElements = false,
          )
          if (outElements.size > beforeSize) handledBranch = true
        } else {
          skipCurrentElement(parser)
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
  }

  private fun parseGroupElement(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    mediaMap: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
    placeholders: Map<String, PlaceholderDefaults>,
    masterData: MasterOrLayoutData?,
    slideNumber: Int,
    outElements: MutableList<PptxElement>,
  ) {
    val startDepth = parser.depth
    var groupXfrm = Xfrm()
    val childElements = mutableListOf<PptxElement>()
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && parser.depth == startDepth + 1) {
        when (localName(parser.name)) {
          "grpSpPr" -> groupXfrm = parseXfrmContainer(parser)
          "sp" -> runCatching {
            parseShapeElement(
              parser, rels, theme, mediaMap, slidePathToIndex, placeholders, masterData, slideNumber,
              null, skipPlaceholdersInElements = false, isConnector = false
            )?.let { childElements.add(it) }
          }.onFailure { skipToDepth(parser, startDepth + 1) }
          "cxnSp" -> runCatching {
            parseShapeElement(
              parser, rels, theme, mediaMap, slidePathToIndex, placeholders, masterData, slideNumber,
              null, skipPlaceholdersInElements = false, isConnector = true
            )?.let { childElements.add(it) }
          }.onFailure { skipToDepth(parser, startDepth + 1) }
          "pic" -> runCatching {
            parsePicElement(parser, rels, theme, mediaMap, slidePathToIndex)?.let { childElements.add(it) }
          }.onFailure { skipToDepth(parser, startDepth + 1) }
          "graphicFrame" -> runCatching {
            parseGraphicFrame(parser, rels, theme, slidePathToIndex)?.let { childElements.add(it) }
          }.onFailure { skipToDepth(parser, startDepth + 1) }
          "grpSp" -> runCatching {
            parseGroupElement(parser, rels, theme, mediaMap, slidePathToIndex, placeholders, masterData, slideNumber, childElements)
          }.onFailure { skipToDepth(parser, startDepth + 1) }
          else -> skipCurrentElement(parser)
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }

    val scaleX = if (groupXfrm.chExtCx > 0L && groupXfrm.cx > 0L) {
      groupXfrm.cx.toDouble() / groupXfrm.chExtCx.toDouble()
    } else 1.0
    val scaleY = if (groupXfrm.chExtCy > 0L && groupXfrm.cy > 0L) {
      groupXfrm.cy.toDouble() / groupXfrm.chExtCy.toDouble()
    } else 1.0

    for (child in childElements) {
      val mappedX = groupXfrm.x + ((child.xEmu - groupXfrm.chOffX) * scaleX).toLong()
      val mappedY = groupXfrm.y + ((child.yEmu - groupXfrm.chOffY) * scaleY).toLong()
      val mappedCx = (child.cxEmu * scaleX).toLong().coerceAtLeast(1L)
      val mappedCy = (child.cyEmu * scaleY).toLong().coerceAtLeast(1L)
      val mappedRot = (child.rotationDeg + groupXfrm.rotDeg) % 360f
      val transformed: PptxElement = when (child) {
        is PptxShapeElement -> child.copy(xEmu = mappedX, yEmu = mappedY, cxEmu = mappedCx, cyEmu = mappedCy, rotationDeg = mappedRot)
        is PptxImageElement -> child.copy(xEmu = mappedX, yEmu = mappedY, cxEmu = mappedCx, cyEmu = mappedCy, rotationDeg = mappedRot)
        is PptxTableElement -> child.copy(xEmu = mappedX, yEmu = mappedY, cxEmu = mappedCx, cyEmu = mappedCy, rotationDeg = mappedRot)
      }
      outElements.add(transformed)
    }
  }

  private fun parseShapeElement(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    mediaMap: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
    placeholders: Map<String, PlaceholderDefaults>,
    masterData: MasterOrLayoutData?,
    slideNumber: Int,
    collectPlaceholdersInto: MutableMap<String, PlaceholderDefaults>?,
    skipPlaceholdersInElements: Boolean,
    isConnector: Boolean,
  ): PptxShapeElement? {
    val startDepth = parser.depth
    var spid = ""
    var spName = ""
    var shapeHyperlink: PptxHyperlinkAction? = null
    var phType: String? = null
    var phIdx: String? = null
    var isPlaceholder = false
    var xfrm = Xfrm()
    var presetGeom = if (isConnector) "line" else "rect"
    var cornerRadiusRatio: Float? = null
    var fill: PptxFill? = null
    var styleFill: PptxFill? = null
    var styleLnColor: ParsedColor? = null
    var styleFontColor: ParsedColor? = null
    var strokeColor: String? = null
    var strokeAlpha = 1f
    var strokeWidthPt = 0f
    var strokeDash: String? = null
    var headArrow = false
    var tailArrow = false
    var hasExplicitNoLn = false
    var paragraphs = emptyList<PptxParagraph>()
    var verticalAlign = "top"
    var insets = PptxInsets()
    var wordWrap = true

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "cNvPr" -> {
            if (spid.isEmpty()) {
              spid = attrValue(parser, "id").orEmpty()
              spName = attrValue(parser, "name").orEmpty()
            }
          }
          "hlinkClick" -> {
            if (shapeHyperlink == null) {
              shapeHyperlink = parseHyperlinkAction(parser, rels, slidePathToIndex)
            }
          }
          "ph" -> {
            isPlaceholder = true
            phType = attrValue(parser, "type")
            phIdx = attrValue(parser, "idx")
          }
          "spPr" -> {
            val spPrDepth = parser.depth
            var inner = parser.next()
            while (inner != XmlPullParser.END_DOCUMENT) {
              if (inner == XmlPullParser.START_TAG) {
                when (localName(parser.name)) {
                  "xfrm" -> xfrm = parseXfrmElement(parser)
                  "prstGeom" -> {
                    attrValue(parser, "prst")?.let { presetGeom = it }
                    cornerRadiusRatio = parsePrstGeomAdjust(parser)
                  }
                  "noFill" -> fill = PptxFill.None
                  "solidFill" -> parseSolidFillColor(parser, theme)?.let {
                    fill = PptxFill.Solid(it.hex, it.alpha)
                  }
                  "gradFill" -> parseGradientFill(parser, theme)?.let { fill = it }
                  "blipFill" -> parseBlipMediaName(parser, rels, mediaMap)?.let {
                    fill = PptxFill.Image(it)
                  }
                  "ln" -> {
                    val wEmu = attrLong(parser, "w")
                    val lnInfo = parseLineProperties(parser, theme)
                    if (lnInfo.noFill) {
                      hasExplicitNoLn = true
                    } else {
                      strokeWidthPt = wEmu?.let { EmuMetrics.emuToPt(it) } ?: if (lnInfo.color != null) 1f else 0f
                      lnInfo.color?.let {
                        strokeColor = it.hex
                        strokeAlpha = it.alpha
                      }
                      strokeDash = lnInfo.dash
                      headArrow = lnInfo.headArrow
                      tailArrow = lnInfo.tailArrow
                    }
                  }
                }
              } else if (inner == XmlPullParser.END_TAG && parser.depth == spPrDepth) {
                break
              }
              inner = parser.next()
            }
          }
          "style" -> {
            val styleDepth = parser.depth
            var inner = parser.next()
            while (inner != XmlPullParser.END_DOCUMENT) {
              if (inner == XmlPullParser.START_TAG) {
                when (localName(parser.name)) {
                  "fillRef" -> {
                    val idxVal = attrInt(parser, "idx") ?: 0
                    val col = parseFirstColorInside(parser, theme)
                    if (idxVal > 0 && col != null) {
                      styleFill = PptxFill.Solid(col.hex, col.alpha)
                    }
                  }
                  "lnRef" -> {
                    val idxVal = attrInt(parser, "idx") ?: 0
                    val col = parseFirstColorInside(parser, theme)
                    if (idxVal > 0 && col != null) {
                      styleLnColor = col
                    }
                  }
                  "fontRef" -> {
                    styleFontColor = parseFirstColorInside(parser, theme)
                  }
                }
              } else if (inner == XmlPullParser.END_TAG && parser.depth == styleDepth) {
                break
              }
              inner = parser.next()
            }
          }
          "txBody" -> {
            val phDefaults = resolvePlaceholderDefaults(phType, phIdx, placeholders)
            val isTitlePh = phType == "title" || phType == "ctrTitle"
            val isSubTitlePh = phType == "subTitle"
            val defaultSize = phDefaults?.defaultFontSizePt ?: when {
              isTitlePh -> masterData?.titleFontSizePt ?: 40f
              isSubTitlePh -> 24f
              isPlaceholder -> masterData?.bodyFontSizePt ?: 20f
              else -> masterData?.otherFontSizePt ?: 18f
            }
            val defaultColor = phDefaults?.defaultColorHex
              ?: styleFontColor?.hex
              ?: (if (isTitlePh) masterData?.titleColorHex else masterData?.bodyColorHex)
              ?: theme.resolveSchemeColor("tx1")
            val defaultAlign = phDefaults?.defaultAlign ?: if (isTitlePh || isSubTitlePh) "center" else "left"
            val txBody = parseTxBody(
              parser = parser,
              rels = rels,
              slidePathToIndex = slidePathToIndex,
              theme = theme,
              defaultFontSizePt = defaultSize,
              defaultColorHex = defaultColor,
              defaultBold = phDefaults?.defaultBold ?: isTitlePh,
              defaultAlign = defaultAlign,
              defaultAnchor = phDefaults?.defaultAnchor ?: if (isTitlePh || isSubTitlePh) "middle" else "top",
              slideNumber = slideNumber,
            )
            paragraphs = txBody.paragraphs
            verticalAlign = txBody.verticalAlign
            insets = txBody.insets
            wordWrap = txBody.wordWrap
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }

    // Record placeholder defaults for master/layout inheritance
    if (collectPlaceholdersInto != null && isPlaceholder) {
      val firstRun = paragraphs.firstOrNull()?.runs?.firstOrNull()
      val def = PlaceholderDefaults(
        xfrm = if (xfrm.hasPosition) xfrm else null,
        defaultFontSizePt = firstRun?.fontSizePt,
        defaultColorHex = firstRun?.colorHex,
        defaultBold = firstRun?.isBold,
        defaultAlign = paragraphs.firstOrNull()?.alignment,
        defaultAnchor = verticalAlign,
      )
      placeholderKeys(phType, phIdx).forEach { key -> collectPlaceholdersInto[key] = def }
    }

    if (skipPlaceholdersInElements && isPlaceholder) {
      return null
    }

    // Inherit missing xfrm from layout/master placeholder!
    val finalXfrm = if (xfrm.hasPosition) {
      xfrm
    } else {
      resolvePlaceholderDefaults(phType, phIdx, placeholders)?.xfrm ?: xfrm
    }

    if (finalXfrm.cx <= 0L && finalXfrm.cy <= 0L) return null

    val finalFill = fill ?: styleFill ?: PptxFill.None
    val finalStrokeColor = if (hasExplicitNoLn) null else strokeColor ?: styleLnColor?.hex
    val finalStrokeWidth = if (hasExplicitNoLn) {
      0f
    } else if (strokeWidthPt > 0f) {
      strokeWidthPt
    } else if (finalStrokeColor != null) {
      1f
    } else {
      0f
    }

    // Skip invisible empty shapes with no fill, no border, no text, and no hyperlink
    val hasAnyText = paragraphs.any { p -> p.runs.any { it.text.isNotEmpty() } }
    if (finalFill is PptxFill.None && finalStrokeColor == null && !hasAnyText && shapeHyperlink == null) {
      return null
    }

    return PptxShapeElement(
      spid = spid,
      name = spName,
      hyperlink = shapeHyperlink,
      xEmu = finalXfrm.x,
      yEmu = finalXfrm.y,
      cxEmu = finalXfrm.cx,
      cyEmu = finalXfrm.cy,
      rotationDeg = finalXfrm.rotDeg,
      flipH = finalXfrm.flipH,
      flipV = finalXfrm.flipV,
      presetGeom = presetGeom,
      cornerRadiusRatio = cornerRadiusRatio,
      fill = finalFill,
      strokeColorHex = finalStrokeColor,
      strokeAlpha = strokeAlpha,
      strokeWidthPt = finalStrokeWidth,
      strokeDash = strokeDash,
      headArrow = headArrow,
      tailArrow = tailArrow,
      isConnector = isConnector,
      paragraphs = paragraphs,
      verticalAlign = verticalAlign,
      insets = insets,
      wordWrap = wordWrap,
    )
  }

  private fun placeholderKeys(phType: String?, phIdx: String?): List<String> {
    val keys = mutableListOf<String>()
    if (!phType.isNullOrBlank() && !phIdx.isNullOrBlank()) keys.add("type:$phType|idx:$phIdx")
    if (!phIdx.isNullOrBlank()) keys.add("idx:$phIdx")
    if (!phType.isNullOrBlank()) keys.add("type:$phType")
    if (keys.isEmpty()) keys.add("type:body")
    return keys
  }

  private fun resolvePlaceholderDefaults(
    phType: String?,
    phIdx: String?,
    placeholders: Map<String, PlaceholderDefaults>,
  ): PlaceholderDefaults? {
    for (k in placeholderKeys(phType, phIdx)) {
      placeholders[k]?.let { return it }
    }
    return null
  }

  private fun parsePicElement(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    mediaMap: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
  ): PptxImageElement? {
    val startDepth = parser.depth
    var spid = ""
    var spName = ""
    var hyperlink: PptxHyperlinkAction? = null
    var xfrm = Xfrm()
    var mediaName: String? = null
    var mediaKind: String? = null
    var mediaSourceFileName: String? = null
    var mediaAutoPlay = false
    var mediaLoop = false
    var mediaMute = false
    var cropL = 0f
    var cropT = 0f
    var cropR = 0f
    var cropB = 0f
    var presetGeom: String? = null
    var strokeColor: String? = null
    var strokeWidthPt = 0f

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "cNvPr" -> {
            if (spid.isEmpty()) {
              spid = attrValue(parser, "id").orEmpty()
              spName = attrValue(parser, "name").orEmpty()
            }
          }
          "hlinkClick" -> {
            if (hyperlink == null) {
              hyperlink = parseHyperlinkAction(parser, rels, slidePathToIndex)
            }
          }
          "audioFile" -> {
            mediaKind = "audio"
            val rId = attrValue(parser, "link") ?: attrValue(parser, "embed")
            val target = rId?.let { rels[it] }
            if (!target.isNullOrBlank()) {
              mediaSourceFileName = mediaMap[target.lowercase()] ?: mediaSourceFileName
            }
          }
          "videoFile" -> {
            mediaKind = "video"
            val rId = attrValue(parser, "link") ?: attrValue(parser, "embed")
            val target = rId?.let { rels[it] }
            if (!target.isNullOrBlank()) {
              mediaSourceFileName = mediaMap[target.lowercase()] ?: mediaSourceFileName
            }
          }
          "media" -> {
            val rId = attrValue(parser, "embed") ?: attrValue(parser, "link")
            val target = rId?.let { rels[it] }
            if (!target.isNullOrBlank()) {
              val resolved = mediaMap[target.lowercase()]
              if (resolved != null) {
                mediaSourceFileName = resolved
                if (mediaKind == null) {
                  val ext = resolved.substringAfterLast('.', "").lowercase()
                  mediaKind = if (ext in VIDEO_EXTS) "video" else "audio"
                }
              }
            }
            if (attrValue(parser, "loop") == "1" || attrValue(parser, "loop") == "true") {
              mediaLoop = true
            }
            if (attrValue(parser, "mute") == "1" || attrValue(parser, "mute") == "true") {
              mediaMute = true
            }
            if (attrValue(parser, "autoPlay") == "1" || attrValue(parser, "autoPlay") == "true") {
              mediaAutoPlay = true
            }
          }
          "blip" -> {
            val embedId = attrValue(parser, "embed") ?: attrValue(parser, "link")
            val targetPath = embedId?.let { rels[it] }
            if (!targetPath.isNullOrBlank()) {
              mediaName = mediaMap[targetPath.lowercase()]
            }
          }
          "srcRect" -> {
            cropL = (attrInt(parser, "l") ?: 0) / 1000f
            cropT = (attrInt(parser, "t") ?: 0) / 1000f
            cropR = (attrInt(parser, "r") ?: 0) / 1000f
            cropB = (attrInt(parser, "b") ?: 0) / 1000f
          }
          "xfrm" -> xfrm = parseXfrmElement(parser)
          "prstGeom" -> presetGeom = attrValue(parser, "prst")
          "ln" -> {
            val wEmu = attrLong(parser, "w")
            val lnInfo = parseLineProperties(parser, theme)
            if (!lnInfo.noFill && lnInfo.color != null) {
              strokeColor = lnInfo.color.hex
              strokeWidthPt = wEmu?.let { EmuMetrics.emuToPt(it) } ?: 1f
            }
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }

    if (mediaName == null && mediaSourceFileName == null) return null
    if (xfrm.cx <= 0L || xfrm.cy <= 0L) return null

    return PptxImageElement(
      spid = spid,
      name = spName,
      hyperlink = hyperlink,
      xEmu = xfrm.x,
      yEmu = xfrm.y,
      cxEmu = xfrm.cx,
      cyEmu = xfrm.cy,
      rotationDeg = xfrm.rotDeg,
      flipH = xfrm.flipH,
      flipV = xfrm.flipV,
      mediaFileName = mediaName.orEmpty(),
      cropLeftPct = cropL.coerceIn(0f, 45f),
      cropTopPct = cropT.coerceIn(0f, 45f),
      cropRightPct = cropR.coerceIn(0f, 45f),
      cropBottomPct = cropB.coerceIn(0f, 45f),
      presetGeom = presetGeom,
      strokeColorHex = strokeColor,
      strokeWidthPt = strokeWidthPt,
      mediaKind = mediaKind,
      mediaSourceFileName = mediaSourceFileName,
      autoPlay = mediaAutoPlay,
      loop = mediaLoop,
      mute = mediaMute,
    )
  }

  private fun parseGraphicFrame(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    slidePathToIndex: Map<String, Int>,
  ): PptxTableElement? {
    val startDepth = parser.depth
    var spid = ""
    var spName = ""
    var hyperlink: PptxHyperlinkAction? = null
    var xfrm = Xfrm()
    val colWidths = mutableListOf<Long>()
    val rows = mutableListOf<PptxTableRow>()
    var firstRowAccent = true
    var bandRows = true
    var hasTable = false

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "cNvPr" -> {
            if (spid.isEmpty()) {
              spid = attrValue(parser, "id").orEmpty()
              spName = attrValue(parser, "name").orEmpty()
            }
          }
          "hlinkClick" -> {
            if (hyperlink == null) {
              hyperlink = parseHyperlinkAction(parser, rels, slidePathToIndex)
            }
          }
          "xfrm" -> xfrm = parseXfrmElement(parser)
          "tbl" -> hasTable = true
          "tblPr" -> {
            firstRowAccent = attrValue(parser, "firstRow") != "0"
            bandRows = attrValue(parser, "bandRow") != "0"
          }
          "gridCol" -> {
            attrLong(parser, "w")?.takeIf { it > 0L }?.let { colWidths.add(it) }
          }
          "tr" -> if (hasTable) {
            rows.add(parseTableRow(parser, rels, theme, slidePathToIndex))
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }

    if (!hasTable || rows.isEmpty() || xfrm.cx <= 0L) return null
    val resolvedCy = if (xfrm.cy > 0L) xfrm.cy else rows.sumOf { it.heightEmu }.coerceAtLeast(370840L)
    return PptxTableElement(
      spid = spid,
      name = spName,
      hyperlink = hyperlink,
      xEmu = xfrm.x,
      yEmu = xfrm.y,
      cxEmu = xfrm.cx,
      cyEmu = resolvedCy,
      rotationDeg = xfrm.rotDeg,
      colWidthsEmu = colWidths,
      rows = rows,
      firstRowAccent = firstRowAccent,
      bandRows = bandRows,
    )
  }

  private fun parseTableRow(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    slidePathToIndex: Map<String, Int>,
  ): PptxTableRow {
    val startDepth = parser.depth
    val heightEmu = attrLong(parser, "h") ?: 370840L
    val cells = mutableListOf<PptxTableCell>()
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && localName(parser.name) == "tc") {
        cells.add(parseTableCell(parser, rels, theme, slidePathToIndex))
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return PptxTableRow(heightEmu = heightEmu, cells = cells)
  }

  private fun parseTableCell(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    slidePathToIndex: Map<String, Int>,
  ): PptxTableCell {
    val startDepth = parser.depth
    val gridSpan = (attrInt(parser, "gridSpan") ?: 1).coerceAtLeast(1)
    val rowSpan = (attrInt(parser, "rowSpan") ?: 1).coerceAtLeast(1)
    val hMerge = attrValue(parser, "hMerge") == "1" || attrValue(parser, "hMerge") == "true"
    val vMerge = attrValue(parser, "vMerge") == "1" || attrValue(parser, "vMerge") == "true"

    var fillHex: String? = null
    var fillAlpha = 1f
    var borderL: PptxCellBorder? = null
    var borderR: PptxCellBorder? = null
    var borderT: PptxCellBorder? = null
    var borderB: PptxCellBorder? = null
    var anchor = "middle"
    var insets = PptxInsets(5f, 3f, 5f, 3f)
    var paragraphs = emptyList<PptxParagraph>()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "txBody" -> {
            val body = parseTxBody(
              parser = parser,
              rels = rels,
              slidePathToIndex = slidePathToIndex,
              theme = theme,
              defaultFontSizePt = 14f,
              defaultColorHex = theme.resolveSchemeColor("tx1"),
              defaultBold = false,
              defaultAlign = "left",
              defaultAnchor = anchor,
              slideNumber = 0,
            )
            paragraphs = body.paragraphs
          }
          "tcPr" -> {
            anchor = mapAnchor(attrValue(parser, "anchor")) ?: anchor
            val lIns = attrLong(parser, "marL")?.let { EmuMetrics.emuToPt(it) } ?: 5f
            val tIns = attrLong(parser, "marT")?.let { EmuMetrics.emuToPt(it) } ?: 3f
            val rIns = attrLong(parser, "marR")?.let { EmuMetrics.emuToPt(it) } ?: 5f
            val bIns = attrLong(parser, "marB")?.let { EmuMetrics.emuToPt(it) } ?: 3f
            insets = PptxInsets(lIns, tIns, rIns, bIns)
            val tcPrDepth = parser.depth
            var inner = parser.next()
            while (inner != XmlPullParser.END_DOCUMENT) {
              if (inner == XmlPullParser.START_TAG) {
                when (localName(parser.name)) {
                  "solidFill" -> parseSolidFillColor(parser, theme)?.let {
                    fillHex = it.hex
                    fillAlpha = it.alpha
                  }
                  "lnL" -> borderL = parseCellBorder(parser, theme)
                  "lnR" -> borderR = parseCellBorder(parser, theme)
                  "lnT" -> borderT = parseCellBorder(parser, theme)
                  "lnB" -> borderB = parseCellBorder(parser, theme)
                }
              } else if (inner == XmlPullParser.END_TAG && parser.depth == tcPrDepth) {
                break
              }
              inner = parser.next()
            }
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }

    return PptxTableCell(
      gridSpan = gridSpan,
      rowSpan = rowSpan,
      hMerge = hMerge,
      vMerge = vMerge,
      fillHex = fillHex,
      fillAlpha = fillAlpha,
      borderTop = borderT,
      borderRight = borderR,
      borderBottom = borderB,
      borderLeft = borderL,
      paragraphs = paragraphs,
      verticalAlign = anchor,
      insets = insets,
    )
  }

  private fun parseCellBorder(parser: XmlPullParser, theme: PptxThemePalette): PptxCellBorder? {
    val wEmu = attrLong(parser, "w")
    val info = parseLineProperties(parser, theme)
    if (info.noFill || info.color == null) return null
    val wPt = wEmu?.let { EmuMetrics.emuToPt(it) }?.coerceIn(0.5f, 6f) ?: 0.75f
    return PptxCellBorder(colorHex = info.color.hex, widthPt = wPt, dash = info.dash)
  }

  private data class ParsedTxBody(
    val paragraphs: List<PptxParagraph>,
    val verticalAlign: String,
    val insets: PptxInsets,
    val wordWrap: Boolean,
  )

  private fun parseTxBody(
    parser: XmlPullParser,
    rels: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
    theme: PptxThemePalette,
    defaultFontSizePt: Float,
    defaultColorHex: String,
    defaultBold: Boolean,
    defaultAlign: String,
    defaultAnchor: String,
    slideNumber: Int,
  ): ParsedTxBody {
    val startDepth = parser.depth
    var verticalAlign = defaultAnchor
    var insets = PptxInsets()
    var wordWrap = true
    val paragraphs = mutableListOf<PptxParagraph>()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "bodyPr" -> {
            mapAnchor(attrValue(parser, "anchor"))?.let { verticalAlign = it }
            if (attrValue(parser, "wrap") == "none") wordWrap = false
            val l = attrLong(parser, "lIns")?.let { EmuMetrics.emuToPt(it) } ?: 7.2f
            val t = attrLong(parser, "tIns")?.let { EmuMetrics.emuToPt(it) } ?: 3.6f
            val r = attrLong(parser, "rIns")?.let { EmuMetrics.emuToPt(it) } ?: 7.2f
            val b = attrLong(parser, "bIns")?.let { EmuMetrics.emuToPt(it) } ?: 3.6f
            insets = PptxInsets(l, t, r, b)
          }
          "p" -> {
            paragraphs.add(
              parseParagraph(
                parser = parser,
                rels = rels,
                slidePathToIndex = slidePathToIndex,
                theme = theme,
                defaultFontSizePt = defaultFontSizePt,
                defaultColorHex = defaultColorHex,
                defaultBold = defaultBold,
                defaultAlign = defaultAlign,
                slideNumber = slideNumber,
              )
            )
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return ParsedTxBody(paragraphs, verticalAlign, insets, wordWrap)
  }

  private fun parseParagraph(
    parser: XmlPullParser,
    rels: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
    theme: PptxThemePalette,
    defaultFontSizePt: Float,
    defaultColorHex: String,
    defaultBold: Boolean,
    defaultAlign: String,
    slideNumber: Int,
  ): PptxParagraph {
    val startDepth = parser.depth
    var align = defaultAlign
    var level = 0
    var marLPt = 0f
    var indentPt = 0f
    var bulletChar: String? = null
    var autoNumType: String? = null
    var autoNumStartAt = 1
    var buNone = false
    var spcBefPt = 0f
    var spcAftPt = 4f
    var lnSpcPct: Float? = null
    val runs = mutableListOf<PptxTextRun>()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "pPr" -> {
            mapAlign(attrValue(parser, "algn"))?.let { align = it }
            level = (attrInt(parser, "lvl") ?: 0).coerceIn(0, 6)
            attrLong(parser, "marL")?.let { marLPt = EmuMetrics.emuToPt(it).coerceIn(0f, 180f) }
            attrLong(parser, "indent")?.let { indentPt = EmuMetrics.emuToPt(it).coerceIn(-80f, 80f) }
            val pPrDepth = parser.depth
            var inner = parser.next()
            while (inner != XmlPullParser.END_DOCUMENT) {
              if (inner == XmlPullParser.START_TAG) {
                when (localName(parser.name)) {
                  "buNone" -> {
                    buNone = true
                    bulletChar = null
                    autoNumType = null
                  }
                  "buChar" -> if (!buNone) {
                    bulletChar = attrValue(parser, "char")?.takeIf { it.isNotEmpty() }
                  }
                  "buAutoNum" -> if (!buNone) {
                    autoNumType = attrValue(parser, "type") ?: "arabicPeriod"
                    autoNumStartAt = attrInt(parser, "startAt") ?: 1
                  }
                  "spcBef" -> spcBefPt = parseSpacingPt(parser) ?: spcBefPt
                  "spcAft" -> spcAftPt = parseSpacingPt(parser) ?: spcAftPt
                  "lnSpc" -> lnSpcPct = parseLineSpacingPct(parser)
                }
              } else if (inner == XmlPullParser.END_TAG && parser.depth == pPrDepth) {
                break
              }
              inner = parser.next()
            }
          }
          "r", "fld" -> {
            val isField = localName(parser.name) == "fld"
            val fieldType = if (isField) attrValue(parser, "type") else null
            parseTextRun(
              parser = parser,
              rels = rels,
              slidePathToIndex = slidePathToIndex,
              theme = theme,
              defaultFontSizePt = defaultFontSizePt,
              defaultColorHex = defaultColorHex,
              defaultBold = defaultBold,
              slideNumber = if (fieldType == "slidenum") slideNumber else null,
            )?.let { runs.add(it) }
          }
          "br" -> {
            runs.add(PptxTextRun(text = "\n", fontSizePt = defaultFontSizePt, colorHex = defaultColorHex, isLineBreak = true))
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }

    return PptxParagraph(
      runs = runs,
      alignment = align,
      level = level,
      marginLeftPt = marLPt,
      indentPt = indentPt,
      bulletChar = if (buNone) null else bulletChar,
      autoNumType = if (buNone) null else autoNumType,
      autoNumStartAt = autoNumStartAt,
      spaceBeforePt = spcBefPt,
      spaceAfterPt = spcAftPt,
      lineSpacingPercent = lnSpcPct,
    )
  }

  private fun parseTextRun(
    parser: XmlPullParser,
    rels: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
    theme: PptxThemePalette,
    defaultFontSizePt: Float,
    defaultColorHex: String,
    defaultBold: Boolean,
    slideNumber: Int?,
  ): PptxTextRun? {
    val startDepth = parser.depth
    var fontSizePt = defaultFontSizePt
    var isBold = defaultBold
    var isItalic = false
    var isUnderline = false
    var isStrike = false
    var colorHex = defaultColorHex
    var colorAlpha = 1f
    var fontFamily: String? = null
    var hyperlink: PptxHyperlinkAction? = null
    var highlightColorHex: String? = null
    var hasShadow = false
    val textBuilder = StringBuilder()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "rPr" -> {
            attrInt(parser, "sz")?.takeIf { it > 0 }?.let { fontSizePt = (it / 100f).coerceIn(6f, 160f) }
            attrValue(parser, "b")?.let { isBold = it == "1" || it.equals("true", true) }
            attrValue(parser, "i")?.let { isItalic = it == "1" || it.equals("true", true) }
            attrValue(parser, "u")?.let { isUnderline = it != "none" && it.isNotBlank() }
            attrValue(parser, "strike")?.let { isStrike = it != "noStrike" && it.isNotBlank() }

            val rPrDepth = parser.depth
            var inner = parser.next()
            while (inner != XmlPullParser.END_DOCUMENT) {
              if (inner == XmlPullParser.START_TAG) {
                when (localName(parser.name)) {
                  "solidFill" -> parseSolidFillColor(parser, theme)?.let {
                    colorHex = it.hex
                    colorAlpha = it.alpha
                  }
                  "highlight" -> parseFirstColorInside(parser, theme)?.let {
                    highlightColorHex = it.hex
                  }
                  "outerShdw" -> {
                    hasShadow = true
                  }
                  "hlinkClick" -> {
                    hyperlink = parseHyperlinkAction(parser, rels, slidePathToIndex) ?: hyperlink
                  }
                  "latin", "ea", "cs" -> {
                    val tf = attrValue(parser, "typeface")
                    if (!tf.isNullOrBlank() && (fontFamily == null || localName(parser.name) == "latin")) {
                      fontFamily = when {
                        tf.startsWith("+mj") -> theme.majorFont
                        tf.startsWith("+mn") -> theme.minorFont
                        else -> tf
                      }
                    }
                  }
                }
              } else if (inner == XmlPullParser.END_TAG && parser.depth == rPrDepth) {
                break
              }
              inner = parser.next()
            }
          }
          "t" -> {
            textBuilder.append(parser.nextText())
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }

    val text = if (slideNumber != null && slideNumber > 0 && textBuilder.isBlank()) {
      slideNumber.toString()
    } else {
      textBuilder.toString()
    }
    if (text.isEmpty()) return null
    return PptxTextRun(
      text = text,
      fontSizePt = fontSizePt,
      isBold = isBold,
      isItalic = isItalic,
      isUnderline = isUnderline,
      isStrike = isStrike,
      colorHex = colorHex,
      colorAlpha = colorAlpha,
      fontFamily = fontFamily,
      hyperlink = hyperlink,
      highlightColorHex = highlightColorHex,
      hasShadow = hasShadow,
    )
  }

  private fun parseHyperlinkAction(
    parser: XmlPullParser,
    rels: Map<String, String>,
    slidePathToIndex: Map<String, Int>,
  ): PptxHyperlinkAction? {
    val action = attrValue(parser, "action").orEmpty()
    val rId = attrValue(parser, "id")
    if (action.startsWith("ppaction://hlinkshowjump", ignoreCase = true)) {
      val jump = action.substringAfter("jump=", "").substringBefore('&').lowercase()
      if (jump.isNotBlank()) return PptxHyperlinkAction.ShowJump(jump)
    }
    if (action.startsWith("ppaction://hlinksldjump", ignoreCase = true) || rId != null) {
      val target = rId?.let { rels[it] }
      if (!target.isNullOrBlank()) {
        val idx = slidePathToIndex[target.lowercase()]
        if (idx != null) return PptxHyperlinkAction.SlideJump(idx)
      }
    }
    return null
  }

  private fun parseBackground(
    parser: XmlPullParser,
    rels: Map<String, String>,
    theme: PptxThemePalette,
    mediaMap: Map<String, String>,
  ): PptxBackground? {
    val startDepth = parser.depth
    var result: PptxBackground? = null
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "solidFill" -> parseSolidFillColor(parser, theme)?.let {
            result = PptxBackground.Solid(it.hex)
          }
          "gradFill" -> parseGradientFill(parser, theme)?.let { g ->
            result = PptxBackground.Gradient(g.stops, g.angleDeg)
          }
          "blipFill" -> parseBlipMediaName(parser, rels, mediaMap)?.let { media ->
            result = PptxBackground.Image(media, theme.resolveSchemeColor("bg1"))
          }
          "bgRef" -> {
            parseFirstColorInside(parser, theme)?.let {
              result = PptxBackground.Solid(it.hex)
            }
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return result
  }

  private fun parseNotesXml(xmlBytes: ByteArray): String {
    val lines = mutableListOf<String>()
    runCatching {
      val parser = newParser(xmlBytes)
      var inSlideNumPh = false
      var inTxBody = false
      var currentPara = StringBuilder()
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            when (localName(parser.name)) {
              "ph" -> {
                if (attrValue(parser, "type") == "sldNum") inSlideNumPh = true
              }
              "txBody" -> inTxBody = true
              "p" -> currentPara = StringBuilder()
              "t" -> if (inTxBody && !inSlideNumPh) {
                currentPara.append(parser.nextText())
              }
            }
          }
          XmlPullParser.END_TAG -> {
            when (localName(parser.name)) {
              "sp" -> inSlideNumPh = false
              "txBody" -> inTxBody = false
              "p" -> if (inTxBody && !inSlideNumPh) {
                val text = currentPara.toString().trim()
                if (text.isNotEmpty()) lines.add(text)
              }
            }
          }
        }
        event = parser.next()
      }
    }
    return lines.joinToString("\n")
  }

  private data class LinePropResult(
    val color: ParsedColor? = null,
    val dash: String? = null,
    val headArrow: Boolean = false,
    val tailArrow: Boolean = false,
    val noFill: Boolean = false,
  )

  private fun parseLineProperties(parser: XmlPullParser, theme: PptxThemePalette): LinePropResult {
    val startDepth = parser.depth
    var color: ParsedColor? = null
    var dash: String? = null
    var headArrow = false
    var tailArrow = false
    var noFill = false
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "noFill" -> noFill = true
          "solidFill" -> color = parseSolidFillColor(parser, theme)
          "prstDash" -> dash = attrValue(parser, "val")
          "headEnd" -> {
            val t = attrValue(parser, "type")
            headArrow = !t.isNullOrBlank() && t != "none"
          }
          "tailEnd" -> {
            val t = attrValue(parser, "type")
            tailArrow = !t.isNullOrBlank() && t != "none"
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return LinePropResult(color, dash, headArrow, tailArrow, noFill)
  }

  private fun parseSolidFillColor(parser: XmlPullParser, theme: PptxThemePalette): ParsedColor? {
    return parseFirstColorInside(parser, theme)
  }

  private fun parseFirstColorInside(parser: XmlPullParser, theme: PptxThemePalette): ParsedColor? {
    val startDepth = parser.depth
    var baseHex: String? = null
    var alpha = 1f
    var lumMod = 1f
    var lumOff = 0f
    var tint: Float? = null
    var shade: Float? = null
    var insideColorTag = false
    var colorDepth = -1

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        val tag = localName(parser.name)
        if (!insideColorTag && baseHex == null) {
          when (tag) {
            "srgbClr" -> {
              baseHex = sanitizeHex(attrValue(parser, "val"))
              insideColorTag = true
              colorDepth = parser.depth
            }
            "schemeClr" -> {
              val slot = attrValue(parser, "val")
              if (!slot.isNullOrBlank()) {
                baseHex = theme.resolveSchemeColor(slot)
              }
              insideColorTag = true
              colorDepth = parser.depth
            }
            "sysClr" -> {
              baseHex = sanitizeHex(attrValue(parser, "lastClr")) ?: "#000000"
              insideColorTag = true
              colorDepth = parser.depth
            }
            "prstClr" -> {
              baseHex = presetColorHex(attrValue(parser, "val"))
              insideColorTag = true
              colorDepth = parser.depth
            }
          }
        } else if (insideColorTag) {
          val v = attrInt(parser, "val")
          when (tag) {
            "alpha" -> if (v != null) alpha = (v / 100000f).coerceIn(0f, 1f)
            "lumMod" -> if (v != null) lumMod = (v / 100000f).coerceIn(0f, 2f)
            "lumOff" -> if (v != null) lumOff = (v / 100000f).coerceIn(-1f, 1f)
            "tint" -> if (v != null) tint = (v / 100000f).coerceIn(0f, 1f)
            "shade" -> if (v != null) shade = (v / 100000f).coerceIn(0f, 1f)
          }
        }
      } else if (event == XmlPullParser.END_TAG) {
        if (insideColorTag && parser.depth == colorDepth) {
          insideColorTag = false
        }
        if (parser.depth == startDepth) break
      }
      event = parser.next()
    }

    val raw = baseHex ?: return null
    val adjusted = applyColorTransforms(raw, lumMod, lumOff, tint, shade)
    return ParsedColor(hex = adjusted, alpha = alpha)
  }

  private fun parseGradientFill(parser: XmlPullParser, theme: PptxThemePalette): PptxFill.Gradient? {
    val startDepth = parser.depth
    val stops = mutableListOf<PptxGradientStop>()
    var angleDeg = 135f
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "gs" -> {
            val pos = ((attrInt(parser, "pos") ?: 0) / 1000f).coerceIn(0f, 100f)
            val col = parseFirstColorInside(parser, theme)
            if (col != null) {
              stops.add(PptxGradientStop(pos, col.hex, col.alpha))
            }
          }
          "lin" -> {
            // OOXML lin ang is in 60000ths of a degree clockwise from +X (left-to-right = 0)
            // CSS linear-gradient 90deg = left-to-right, so cssAngle = (angDeg + 90) % 360
            val ang = attrInt(parser, "ang")
            if (ang != null) {
              angleDeg = ((ang / 60000f) + 90f) % 360f
            }
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    if (stops.isEmpty()) return null
    return PptxFill.Gradient(stops = stops.sortedBy { it.positionPercent }, angleDeg = angleDeg)
  }

  private fun parseBlipMediaName(
    parser: XmlPullParser,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
  ): String? {
    val startDepth = parser.depth
    var mediaName: String? = null
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && localName(parser.name) == "blip") {
        val embedId = attrValue(parser, "embed") ?: attrValue(parser, "link")
        val targetPath = embedId?.let { rels[it] }
        if (!targetPath.isNullOrBlank()) {
          mediaName = mediaMap[targetPath.lowercase()]
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return mediaName
  }

  private fun parseXfrmContainer(parser: XmlPullParser): Xfrm {
    val startDepth = parser.depth
    var xfrm = Xfrm()
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && localName(parser.name) == "xfrm") {
        xfrm = parseXfrmElement(parser)
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return xfrm
  }

  private fun parseXfrmElement(parser: XmlPullParser): Xfrm {
    val startDepth = parser.depth
    val rotDeg = (attrInt(parser, "rot") ?: 0) / 60000f
    val flipH = attrValue(parser, "flipH") == "1" || attrValue(parser, "flipH") == "true"
    val flipV = attrValue(parser, "flipV") == "1" || attrValue(parser, "flipV") == "true"
    var x = 0L
    var y = 0L
    var cx = 0L
    var cy = 0L
    var chOffX = 0L
    var chOffY = 0L
    var chExtCx = 0L
    var chExtCy = 0L
    var hasPos = false

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "off" -> {
            x = attrLong(parser, "x") ?: 0L
            y = attrLong(parser, "y") ?: 0L
            hasPos = true
          }
          "ext" -> {
            cx = attrLong(parser, "cx") ?: 0L
            cy = attrLong(parser, "cy") ?: 0L
            hasPos = true
          }
          "chOff" -> {
            chOffX = attrLong(parser, "x") ?: 0L
            chOffY = attrLong(parser, "y") ?: 0L
          }
          "chExt" -> {
            chExtCx = attrLong(parser, "cx") ?: 0L
            chExtCy = attrLong(parser, "cy") ?: 0L
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return Xfrm(x, y, cx, cy, rotDeg, flipH, flipV, chOffX, chOffY, chExtCx, chExtCy, hasPos)
  }

  private fun parsePrstGeomAdjust(parser: XmlPullParser): Float? {
    val startDepth = parser.depth
    var ratio: Float? = null
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && localName(parser.name) == "gd") {
        val fmla = attrValue(parser, "fmla").orEmpty()
        if (fmla.startsWith("val ")) {
          fmla.removePrefix("val ").trim().toFloatOrNull()?.let { v ->
            ratio = (v / 100000f).coerceIn(0f, 0.5f)
          }
        }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return ratio
  }

  private fun parseSpacingPt(parser: XmlPullParser): Float? {
    val startDepth = parser.depth
    var pt: Float? = null
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && localName(parser.name) == "spcPts") {
        attrInt(parser, "val")?.let { pt = (it / 100f).coerceIn(0f, 60f) }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return pt
  }

  private fun parseLineSpacingPct(parser: XmlPullParser): Float? {
    val startDepth = parser.depth
    var pct: Float? = null
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && localName(parser.name) == "spcPct") {
        attrInt(parser, "val")?.let { pct = (it / 1000f).coerceIn(80f, 260f) }
      } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
        break
      }
      event = parser.next()
    }
    return pct
  }

  private fun parseRels(xmlBytes: ByteArray?, baseDir: String): Map<String, String> {
    if (xmlBytes == null) return emptyMap()
    val map = LinkedHashMap<String, String>()
    runCatching {
      val parser = newParser(xmlBytes)
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship") {
          val id = attrValue(parser, "Id")
          val target = attrValue(parser, "Target")
          val targetMode = attrValue(parser, "TargetMode")
          if (!id.isNullOrBlank() && !target.isNullOrBlank() && !targetMode.equals("External", true)) {
            map[id] = resolveRelativePath(baseDir, target)
          }
        }
        event = parser.next()
      }
    }
    return map
  }

  private fun resolveRelativePath(baseDir: String, target: String): String {
    val cleanTarget = target.replace('\\', '/')
    if (cleanTarget.startsWith("/")) return cleanTarget.trimStart('/')
    val parts = ArrayDeque<String>()
    baseDir.trim('/').split('/').filter { it.isNotEmpty() }.forEach { parts.addLast(it) }
    for (seg in cleanTarget.split('/')) {
      when (seg) {
        "", "." -> Unit
        ".." -> if (parts.isNotEmpty()) parts.removeLast()
        else -> parts.addLast(seg)
      }
    }
    return parts.joinToString("/")
  }

  private fun relsPathFor(partPath: String): String {
    val dir = dirOf(partPath)
    val fileName = partPath.substringAfterLast('/')
    return "${dir}_rels/$fileName.rels"
  }

  private fun dirOf(partPath: String): String {
    val idx = partPath.lastIndexOf('/')
    return if (idx >= 0) partPath.substring(0, idx + 1) else ""
  }

  internal var pullParserProvider: () -> XmlPullParser = { Xml.newPullParser() }

  private fun newParser(bytes: ByteArray): XmlPullParser {
    val parser = pullParserProvider()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
    return parser
  }

  private fun localName(raw: String?): String = raw?.substringAfter(':') ?: ""

  private fun attrValue(parser: XmlPullParser, name: String): String? {
    for (i in 0 until parser.attributeCount) {
      val attrName = parser.getAttributeName(i)
      if (attrName == name || attrName.substringAfter(':') == name) {
        return parser.getAttributeValue(i)
      }
    }
    return null
  }

  private fun attrInt(parser: XmlPullParser, name: String): Int? = attrValue(parser, name)?.toIntOrNull()
  private fun attrLong(parser: XmlPullParser, name: String): Long? = attrValue(parser, name)?.toLongOrNull()

  private fun skipCurrentElement(parser: XmlPullParser) {
    val startDepth = parser.depth
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.END_TAG && parser.depth == startDepth) break
      event = parser.next()
    }
  }

  private fun skipToDepth(parser: XmlPullParser, targetDepth: Int) {
    runCatching {
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.END_TAG && parser.depth <= targetDepth) break
        event = parser.next()
      }
    }
  }

  private fun mapAlign(algn: String?): String? = when (algn) {
    "ctr" -> "center"
    "r" -> "right"
    "just", "dist" -> "justify"
    "l" -> "left"
    else -> null
  }

  private fun mapAnchor(anchor: String?): String? = when (anchor) {
    "ctr", "mid" -> "middle"
    "b" -> "bottom"
    "t" -> "top"
    else -> null
  }

  private fun sanitizeHex(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim().removePrefix("#")
    if (cleaned.length == 6 && cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
      return "#${cleaned.uppercase()}"
    }
    return null
  }

  private fun presetColorHex(name: String?): String = when (name?.lowercase()) {
    "white" -> "#FFFFFF"
    "black" -> "#000000"
    "red" -> "#DC2626"
    "blue" -> "#2563EB"
    "green" -> "#16A34A"
    "yellow" -> "#EAB308"
    "orange" -> "#EA580C"
    "gray", "grey" -> "#6B7280"
    "lightgray", "lightgrey" -> "#D1D5DB"
    "darkgray", "darkgrey" -> "#374151"
    "navy" -> "#1E3A8A"
    "purple" -> "#7C3AED"
    else -> "#1F2937"
  }

  private fun applyColorTransforms(
    hex: String,
    lumMod: Float,
    lumOff: Float,
    tint: Float?,
    shade: Float?,
  ): String {
    if (lumMod == 1f && lumOff == 0f && tint == null && shade == null) return hex
    val clean = hex.removePrefix("#")
    if (clean.length != 6) return hex
    var r = clean.substring(0, 2).toInt(16) / 255f
    var g = clean.substring(2, 4).toInt(16) / 255f
    var b = clean.substring(4, 6).toInt(16) / 255f

    if (tint != null) {
      r = r * tint + (1f - tint)
      g = g * tint + (1f - tint)
      b = b * tint + (1f - tint)
    }
    if (shade != null) {
      r *= shade
      g *= shade
      b *= shade
    }
    if (lumMod != 1f || lumOff != 0f) {
      // RGB -> HSL luminance adjustment per OOXML spec
      val maxC = maxOf(r, g, b)
      val minC = minOf(r, g, b)
      var l = (maxC + minC) / 2f
      val d = maxC - minC
      val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
      val h = when {
        d == 0f -> 0f
        maxC == r -> (((g - b) / d) % 6f + 6f) % 6f / 6f
        maxC == g -> ((b - r) / d + 2f) / 6f
        else -> ((r - g) / d + 4f) / 6f
      }
      l = (l * lumMod + lumOff).coerceIn(0f, 1f)
      val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
      val x = c * (1f - kotlin.math.abs((h * 6f) % 2f - 1f))
      val m = l - c / 2f
      val (nr, ng, nb) = when ((h * 6f).toInt().coerceIn(0, 5)) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
      }
      r = nr + m
      g = ng + m
      b = nb + m
    }

    val ri = (r.coerceIn(0f, 1f) * 255f).roundToInt()
    val gi = (g.coerceIn(0f, 1f) * 255f).roundToInt()
    val bi = (b.coerceIn(0f, 1f) * 255f).roundToInt()
    return "#%02X%02X%02X".format(ri, gi, bi)
  }

  private fun readBounded(zip: ZipInputStream, maxBytes: Int): ByteArray {
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    var total = 0
    while (total < maxBytes) {
      val n = zip.read(buffer)
      if (n <= 0) break
      val take = minOf(n, maxBytes - total)
      out.write(buffer, 0, take)
      total += take
    }
    return out.toByteArray()
  }
}
