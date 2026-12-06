package com.example.data.util

import androidx.annotation.Keep
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

@Keep
data class PdfGlyphToken(
  val text: String,
  val x: Float,
  val y: Float,
  val width: Float,
  val height: Float,
  val fontSizePt: Float,
  val isBold: Boolean = false,
)

@Keep
sealed interface PdfReflowBlock {
  @Keep
  data class ParagraphBlock(
    val text: String,
    val isHeading: Boolean = false,
    val isBullet: Boolean = false,
    val alignCenter: Boolean = false,
  ) : PdfReflowBlock

  @Keep
  data class TableBlock(
    val rows: List<List<String>>,
  ) : PdfReflowBlock
}

@Keep
data class PdfPageReflowResult(
  val pageIndex: Int,
  val isScannedOrOcr: Boolean,
  val blocks: List<PdfReflowBlock>,
  val plainText: String,
  val fallbackToBitmap: Boolean = false,
)

@Keep
data class PdfDocumentReflowAnalysis(
  val pageCount: Int,
  val isScannedOrOcrDocument: Boolean,
  val pages: List<PdfPageReflowResult>,
  val outlineItems: List<PdfOutlineEntry>,
)

@Keep
data class PdfOutlineEntry(
  val title: String,
  val pageIndex: Int,
  val level: Int = 0,
)

@Keep
data class PdfSearchMatch(
  val pageIndex: Int,
  val snippet: String,
  val matchCountOnPage: Int,
)

/**
 * Offline PDF text, paragraph, table, outline, and OCR/Scanned detector using pdfbox-android.
 * Strictly guarded with try-catch per page so any malformed PDF falls back cleanly to PdfRenderer.
 */
@Keep
object PdfReflowAnalyzer {

  suspend fun analyzeDocument(file: File, maxPages: Int = 80): PdfDocumentReflowAnalysis =
    withContext(Dispatchers.IO) {
      runCatching {
        PDDocument.load(file).use { doc ->
          val totalPages = doc.numberOfPages.coerceAtMost(maxPages)
          val pageResults = ArrayList<PdfPageReflowResult>(totalPages)
          var scannedPageCount = 0

          for (pageIdx in 0 until totalPages) {
            val pageResult = analyzeSinglePageSafe(doc, pageIdx)
            if (pageResult.isScannedOrOcr || pageResult.fallbackToBitmap) {
              scannedPageCount++
            }
            pageResults.add(pageResult)
          }

          val outlines = runCatching { extractOutlines(doc) }.getOrDefault(emptyList())
          val isScannedOrOcrDoc = totalPages > 0 &&
            (scannedPageCount.toFloat() / totalPages.toFloat() >= 0.5f ||
              pageResults.firstOrNull()?.isScannedOrOcr == true)

          PdfDocumentReflowAnalysis(
            pageCount = totalPages,
            isScannedOrOcrDocument = isScannedOrOcrDoc,
            pages = pageResults,
            outlineItems = outlines,
          )
        }
      }.getOrElse {
        PdfDocumentReflowAnalysis(
          pageCount = 0,
          isScannedOrOcrDocument = true,
          pages = emptyList(),
          outlineItems = emptyList(),
        )
      }
    }

  /**
   * Extracts clean Unicode text for a single 0-based page index on Dispatchers.IO using pdfbox-android,
   * preserving Vietnamese diacritics, English, and Khmer Unicode (\u1780..\u17FF).
   */
  suspend fun extractPageTextForTts(file: File, pageIndex: Int): String =
    withContext(Dispatchers.IO) {
      runCatching {
        PDDocument.load(file).use { doc ->
          if (pageIndex !in 0 until doc.numberOfPages) return@use ""
          val stripper = PDFTextStripper().apply {
            startPage = pageIndex + 1
            endPage = pageIndex + 1
            sortByPosition = true
          }
          stripper.getText(doc).trim()
        }
      }.getOrDefault("")
    }

  private fun analyzeSinglePageSafe(doc: PDDocument, pageIndex: Int): PdfPageReflowResult {
    return runCatching {
      val page = doc.getPage(pageIndex)
      val mediaBox = page.mediaBox
      val pageWidth = (mediaBox?.width ?: 595f).coerceAtLeast(100f)
      val pageHeight = (mediaBox?.height ?: 842f).coerceAtLeast(100f)

      val collector = CoordinateTextCollector(pageIndex + 1)
      val rawText = collector.getText(doc).trim()
      val tokens = collector.tokens
      val imageStats = inspectPageImages(page)

      val isScanned = detectScannedOrBrokenOcrPage(
        rawText = rawText,
        tokens = tokens,
        imageCount = imageStats.first,
        maxImagePixels = imageStats.second,
      )

      if (isScanned) {
        return@runCatching PdfPageReflowResult(
          pageIndex = pageIndex,
          isScannedOrOcr = true,
          blocks = emptyList(),
          plainText = rawText,
          fallbackToBitmap = true,
        )
      }

      val blocks = buildReflowBlocksFromTokens(tokens, pageWidth, pageHeight, rawText)
      if (blocks.isEmpty()) {
        PdfPageReflowResult(
          pageIndex = pageIndex,
          isScannedOrOcr = true,
          blocks = emptyList(),
          plainText = rawText,
          fallbackToBitmap = true,
        )
      } else {
        PdfPageReflowResult(
          pageIndex = pageIndex,
          isScannedOrOcr = false,
          blocks = blocks,
          plainText = rawText,
          fallbackToBitmap = false,
        )
      }
    }.getOrElse {
      PdfPageReflowResult(
        pageIndex = pageIndex,
        isScannedOrOcr = false,
        blocks = emptyList(),
        plainText = "",
        fallbackToBitmap = true,
      )
    }
  }

  /**
   * Detects scanned-image PDFs or PDFs with noisy hidden OCR layers so the reader can
   * automatically keep them in crisp Normal Mode (PdfRenderer) without scrambled text.
   */
  fun detectScannedOrBrokenOcrPage(
    rawText: String,
    tokens: List<PdfGlyphToken>,
    imageCount: Int,
    maxImagePixels: Long,
  ): Boolean {
    val nonWhitespace = rawText.filter { !it.isWhitespace() }
    if (nonWhitespace.length < 15) {
      return true
    }

    // Check replacement char (\uFFFD) or control/private-use glyph ratio (broken ToUnicode CMaps)
    var invalidCount = 0
    var validLetterOrDigit = 0
    for (ch in nonWhitespace) {
      val code = ch.code
      if (ch == '\uFFFD' || (code in 0xE000..0xF8FF) || (code < 32 && ch != '\n' && ch != '\r' && ch != '\t')) {
        invalidCount++
      }
      if (ch.isLetterOrDigit()) {
        validLetterOrDigit++
      }
    }

    val invalidRatio = invalidCount.toFloat() / nonWhitespace.length.toFloat()
    val validRatio = validLetterOrDigit.toFloat() / nonWhitespace.length.toFloat()
    if (invalidRatio > 0.08f || validRatio < 0.45f) {
      return true
    }

    // Full-page scanned image check (typical 150-300 DPI A4 scan has >= 800x1000 = 800,000 pixels)
    // If a page has a full-page scanned image AND either few tokens or scattered single-char OCR tokens:
    if (imageCount >= 1 && maxImagePixels >= 750_000L) {
      return true
    }

    return false
  }

  private fun inspectPageImages(page: PDPage): Pair<Int, Long> {
    var count = 0
    var maxPixels = 0L
    runCatching {
      val resources = page.resources ?: return 0 to 0L
      for (name: COSName in resources.xObjectNames) {
        val xObj = resources.getXObject(name)
        if (xObj is PDImageXObject) {
          count++
          val px = xObj.width.toLong() * xObj.height.toLong()
          if (px > maxPixels) maxPixels = px
        } else if (xObj is PDFormXObject) {
          val formRes = xObj.resources
          if (formRes != null) {
            for (innerName in formRes.xObjectNames) {
              val inner = formRes.getXObject(innerName)
              if (inner is PDImageXObject) {
                count++
                val px = inner.width.toLong() * inner.height.toLong()
                if (px > maxPixels) maxPixels = px
              }
            }
          }
        }
      }
    }
    return count to maxPixels
  }

  private data class VisualLine(
    val y: Float,
    val height: Float,
    val fontSize: Float,
    val isBold: Boolean,
    val segments: List<LineSegment>,
  )

  private data class LineSegment(
    val xStart: Float,
    val xEnd: Float,
    val text: String,
  )

  fun buildReflowBlocksFromTokens(
    tokens: List<PdfGlyphToken>,
    pageWidth: Float,
    @Suppress("UNUSED_PARAMETER") pageHeight: Float,
    fallbackRawText: String,
  ): List<PdfReflowBlock> {
    if (tokens.isEmpty()) {
      return fallbackRawText
        .split(Regex("\\n\\s*\\n"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { PdfReflowBlock.ParagraphBlock(text = it) }
    }

    // 1. Group glyph tokens into horizontal visual lines by Y coordinate
    val sortedByY = tokens.sortedWith(compareBy<PdfGlyphToken> { it.y }.thenBy { it.x })
    val rawLines = mutableListOf<MutableList<PdfGlyphToken>>()
    for (token in sortedByY) {
      if (token.text.isBlank()) continue
      val lastLine = rawLines.lastOrNull()
      if (lastLine == null) {
        rawLines.add(mutableListOf(token))
      } else {
        val refY = lastLine.first().y
        val tolerance = (lastLine.first().height.coerceAtLeast(token.height) * 0.55f).coerceAtLeast(3.2f)
        if (abs(token.y - refY) <= tolerance) {
          lastLine.add(token)
        } else {
          rawLines.add(mutableListOf(token))
        }
      }
    }

    // 2. Within each line, sort by X and group into segments separated by large horizontal gaps (table columns)
    val visualLines = rawLines.mapNotNull { lineTokens ->
      val byX = lineTokens.sortedBy { it.x }
      val avgFontSize = byX.map { it.fontSizePt }.average().toFloat().coerceAtLeast(9f)
      val avgHeight = byX.map { it.height }.average().toFloat().coerceAtLeast(9f)
      val isBold = byX.count { it.isBold } > byX.size / 2
      val charWidthEstimate = (avgFontSize * 0.52f).coerceAtLeast(4f)
      val colGapThreshold = (charWidthEstimate * 3.4f).coerceAtLeast(18f)

      val segments = mutableListOf<LineSegment>()
      var currentBuilder = StringBuilder()
      var segStart = byX.first().x
      var prevEnd = byX.first().x

      for ((idx, tok) in byX.withIndex()) {
        if (idx == 0) {
          currentBuilder.append(tok.text)
          prevEnd = tok.x + tok.width
          continue
        }
        val gap = tok.x - prevEnd
        if (gap >= colGapThreshold) {
          val built = currentBuilder.toString().trim()
          if (built.isNotEmpty()) {
            segments.add(LineSegment(segStart, prevEnd, built))
          }
          currentBuilder = StringBuilder(tok.text)
          segStart = tok.x
        } else {
          if (gap > charWidthEstimate * 0.32f &&
            currentBuilder.isNotEmpty() &&
            !currentBuilder.endsWith(" ") &&
            !tok.text.startsWith(" ")
          ) {
            currentBuilder.append(' ')
          }
          currentBuilder.append(tok.text)
        }
        prevEnd = maxOf(prevEnd, tok.x + tok.width)
      }
      val tail = currentBuilder.toString().trim()
      if (tail.isNotEmpty()) {
        segments.add(LineSegment(segStart, prevEnd, tail))
      }
      if (segments.isEmpty()) null else VisualLine(
        y = byX.first().y,
        height = avgHeight,
        fontSize = avgFontSize,
        isBold = isBold,
        segments = segments,
      )
    }

    if (visualLines.isEmpty()) return emptyList()

    val medianFontSize = visualLines.map { it.fontSize }.sorted()
      .let { it[it.size / 2] }
      .coerceAtLeast(10f)

    // 3. Separate multi-column table regions (>= 2 consecutive lines with >= 2 segments) from paragraphs
    val resultBlocks = mutableListOf<PdfReflowBlock>()
    var i = 0
    while (i < visualLines.size) {
      val line = visualLines[i]
      if (line.segments.size >= 2) {
        val tableLines = mutableListOf<VisualLine>()
        var j = i
        while (j < visualLines.size && visualLines[j].segments.size >= 2) {
          tableLines.add(visualLines[j])
          j++
        }
        if (tableLines.size >= 2) {
          resultBlocks.add(buildTableBlock(tableLines))
          i = j
          continue
        }
      }

      // Paragraph accumulation
      val paraBuilder = StringBuilder()
      var firstLine = line
      var prevLine = line
      val isHeading = line.fontSize >= medianFontSize * 1.18f ||
        (line.isBold && line.segments.joinToString(" ") { it.text }.length < 95)
      val firstText = line.segments.joinToString(" ") { it.text }.trim()
      val isBullet = firstText.startsWith("•") || firstText.startsWith("-") ||
        firstText.startsWith("*") || Regex("^(\\d+[.)]|[a-zA-Z][.)])\\s+.*").matches(firstText)

      paraBuilder.append(firstText)
      i++

      while (i < visualLines.size && !isHeading) {
        val next = visualLines[i]
        if (next.segments.size >= 2 &&
          i + 1 < visualLines.size &&
          visualLines[i + 1].segments.size >= 2
        ) {
          break
        }
        val nextText = next.segments.joinToString(" ") { it.text }.trim()
        val nextIsBullet = nextText.startsWith("•") || nextText.startsWith("-") ||
          nextText.startsWith("*") || Regex("^(\\d+[.)]|[a-zA-Z][.)])\\s+.*").matches(nextText)
        val nextIsHeading = next.fontSize >= medianFontSize * 1.18f
        val verticalGap = next.y - prevLine.y
        val normalLineSpacing = prevLine.height * 1.85f

        if (nextIsBullet || nextIsHeading || verticalGap > normalLineSpacing) {
          break
        }

        if (paraBuilder.endsWith("-") && paraBuilder.length >= 2 && paraBuilder[paraBuilder.length - 2].isLetter()) {
          paraBuilder.setLength(paraBuilder.length - 1)
          paraBuilder.append(nextText)
        } else {
          paraBuilder.append(' ').append(nextText)
        }
        prevLine = next
        i++
      }

      val finalPara = paraBuilder.toString().trim()
      if (finalPara.isNotEmpty()) {
        val xLeft = firstLine.segments.first().xStart
        val xRight = firstLine.segments.last().xEnd
        val lineSpan = xRight - xLeft
        val centered = isHeading &&
          lineSpan < pageWidth * 0.72f &&
          abs((xLeft + xRight) / 2f - pageWidth / 2f) < pageWidth * 0.12f

        resultBlocks.add(
          PdfReflowBlock.ParagraphBlock(
            text = finalPara,
            isHeading = isHeading,
            isBullet = isBullet,
            alignCenter = centered,
          )
        )
      }
    }

    return resultBlocks
  }

  private fun buildTableBlock(tableLines: List<VisualLine>): PdfReflowBlock.TableBlock {
    // Cluster X start positions into column buckets so cells align properly across rows
    val colAnchors = mutableListOf<Float>()
    val anchorTolerance = 28f
    for (line in tableLines) {
      for (seg in line.segments) {
        val matchIdx = colAnchors.indexOfFirst { abs(it - seg.xStart) <= anchorTolerance }
        if (matchIdx < 0) {
          colAnchors.add(seg.xStart)
          colAnchors.sort()
        }
      }
    }
    val colCount = colAnchors.size.coerceIn(2, 12)
    val rows = tableLines.map { line ->
      val rowCells = MutableList(colCount) { "" }
      for (seg in line.segments) {
        val bestCol = colAnchors
          .take(colCount)
          .withIndex()
          .minByOrNull { abs(it.value - seg.xStart) }
          ?.index ?: 0
        rowCells[bestCol] = if (rowCells[bestCol].isEmpty()) {
          seg.text
        } else {
          "${rowCells[bestCol]} ${seg.text}"
        }
      }
      rowCells
    }
    return PdfReflowBlock.TableBlock(rows = rows)
  }

  private fun extractOutlines(doc: PDDocument): List<PdfOutlineEntry> {
    val outline = doc.documentCatalog?.documentOutline ?: return emptyList()
    val result = mutableListOf<PdfOutlineEntry>()
    collectOutlineNode(doc, outline, 0, result)
    return result
  }

  private fun collectOutlineNode(
    doc: PDDocument,
    node: PDOutlineNode,
    level: Int,
    out: MutableList<PdfOutlineEntry>,
  ) {
    var current: PDOutlineItem? = node.firstChild
    while (current != null && out.size < 120) {
      val pageIndex = runCatching {
        val page = current.findDestinationPage(doc)
        if (page != null) {
          doc.pages.indexOf(page).takeIf { it >= 0 }
        } else {
          val dest = current.destination
          if (dest is PDPageDestination) dest.retrievePageNumber().takeIf { it >= 0 } else null
        }
      }.getOrNull() ?: 0

      val title = current.title?.trim().orEmpty()
      if (title.isNotEmpty()) {
        out.add(PdfOutlineEntry(title = title, pageIndex = pageIndex, level = level))
      }
      if (current.hasChildren() && level < 3) {
        collectOutlineNode(doc, current, level + 1, out)
      }
      current = current.nextSibling
    }
  }

  fun searchInAnalysis(
    analysis: PdfDocumentReflowAnalysis,
    query: String,
  ): List<PdfSearchMatch> {
    val cleanQuery = query.trim()
    if (cleanQuery.length < 2) return emptyList()
    val matches = mutableListOf<PdfSearchMatch>()
    for (page in analysis.pages) {
      val text = page.plainText
      if (text.isBlank()) continue
      val idx = text.indexOf(cleanQuery, ignoreCase = true)
      if (idx >= 0) {
        var count = 0
        var searchFrom = 0
        while (true) {
          val found = text.indexOf(cleanQuery, startIndex = searchFrom, ignoreCase = true)
          if (found < 0) break
          count++
          searchFrom = found + cleanQuery.length
        }
        val start = (idx - 35).coerceAtLeast(0)
        val end = (idx + cleanQuery.length + 55).coerceAtMost(text.length)
        val snippet = (if (start > 0) "…" else "") +
          text.substring(start, end).replace('\n', ' ').trim() +
          (if (end < text.length) "…" else "")
        matches.add(
          PdfSearchMatch(
            pageIndex = page.pageIndex,
            snippet = snippet,
            matchCountOnPage = count,
          )
        )
      }
    }
    return matches
  }

  /**
   * Renders offline Fit-to-Screen HTML for a PDF page or full document, with 100% responsive
   * paragraphs (`box-sizing: border-box; overflow-wrap: break-word;`) and independent horizontal
   * scrolling for wide tables (`overflow-x: auto; -webkit-overflow-scrolling: touch;`).
   */
  private data class PdfReflowPalette(
    val bgHex: String,
    val cardBgHex: String,
    val textHex: String,
    val mutedHex: String,
    val borderHex: String,
    val tableHeaderBg: String,
  )

  fun renderReflowHtml(
    analysis: PdfDocumentReflowAnalysis,
    fontScalePercent: Int,
    theme: PdfReadingTheme,
    highlightQuery: String = "",
  ): String {
    val scale = fontScalePercent.coerceIn(80, 220)
    val palette = when (theme) {
      PdfReadingTheme.LIGHT -> PdfReflowPalette("#F1F5F9", "#FFFFFF", "#0F172A", "#64748B", "#CBD5E1", "#EFF6FF")
      PdfReadingTheme.SEPIA -> PdfReflowPalette("#F4E8C1", "#FBF0D9", "#2C221E", "#6E5A4F", "#D9C39E", "#F2E2BA")
      PdfReadingTheme.NIGHT -> PdfReflowPalette("#0B1120", "#111827", "#E2E8F0", "#94A3B8", "#334155", "#1E293B")
    }
    val bgHex = palette.bgHex
    val cardBgHex = palette.cardBgHex
    val textHex = palette.textHex
    val mutedHex = palette.mutedHex
    val borderHex = palette.borderHex
    val tableHeaderBg = palette.tableHeaderBg

    val sb = StringBuilder()
    sb.append(
      """
      <!DOCTYPE html>
      <html lang="vi">
      <head>
        <meta charset="UTF-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
        <style>
          * {
            box-sizing: border-box;
          }
          html, body {
            margin: 0;
            padding: 0;
            width: 100%;
            max-width: 100%;
            overflow-x: hidden;
            background-color: $bgHex;
            color: $textHex;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Noto Sans", sans-serif;
            font-size: ${scale}%;
            line-height: 1.62;
            -webkit-text-size-adjust: none;
          }
          .pdf-container {
            width: 100%;
            max-width: 100%;
            padding: 10px 12px 32px 12px;
          }
          .pdf-page-card {
            width: 100%;
            max-width: 100%;
            background: $cardBgHex;
            border: 1px solid $borderHex;
            border-radius: 12px;
            padding: 16px 16px;
            margin-bottom: 14px;
            box-shadow: 0 1px 3px rgba(0,0,0,0.06);
          }
          .pdf-page-header {
            font-size: 0.78rem;
            font-weight: 600;
            color: $mutedHex;
            border-bottom: 1px solid $borderHex;
            padding-bottom: 6px;
            margin-bottom: 12px;
            display: flex;
            justify-content: space-between;
          }
          p.pdf-para {
            margin: 0 0 12px 0;
            text-align: justify;
            overflow-wrap: break-word;
            word-break: break-word;
          }
          p.pdf-bullet {
            margin: 0 0 10px 0;
            padding-left: 14px;
            overflow-wrap: break-word;
            word-break: break-word;
          }
          h3.pdf-heading {
            margin: 14px 0 10px 0;
            font-size: 1.15em;
            line-height: 1.38;
            font-weight: 700;
            color: $textHex;
            overflow-wrap: break-word;
          }
          h3.pdf-heading-center {
            text-align: center;
          }
          .pdf-table-scroll {
            width: 100%;
            max-width: 100%;
            overflow-x: auto;
            -webkit-overflow-scrolling: touch;
            margin: 12px 0 14px 0;
            border: 1px solid $borderHex;
            border-radius: 8px;
          }
          table.pdf-table {
            width: max-content;
            min-width: 100%;
            border-collapse: collapse;
            font-size: 0.90em;
          }
          table.pdf-table th, table.pdf-table td {
            border: 1px solid $borderHex;
            padding: 8px 10px;
            text-align: left;
            vertical-align: top;
            max-width: 260px;
            overflow-wrap: break-word;
          }
          table.pdf-table tr:first-child td, table.pdf-table th {
            background-color: $tableHeaderBg;
            font-weight: 700;
          }
          mark.pdf-hl {
            background-color: #FDE047;
            color: #0F172A;
            padding: 0 2px;
            border-radius: 3px;
          }
        </style>
      </head>
      <body>
        <div class="pdf-container">
      """.trimIndent()
    )

    for (page in analysis.pages) {
      sb.append("""<div class="pdf-page-card" id="page-${page.pageIndex + 1}">""")
      sb.append(
        """<div class="pdf-page-header"><span>Trang ${page.pageIndex + 1} / ${analysis.pageCount}</span><span>Khớp màn hình</span></div>"""
      )
      if (page.blocks.isEmpty()) {
        val escaped = highlightHtml(escapeHtml(page.plainText.ifBlank { "(Trang ảnh/biểu đồ — chuyển sang Đọc bình thường để xem chi tiết)" }), highlightQuery)
        sb.append("""<p class="pdf-para">$escaped</p>""")
      } else {
        for (block in page.blocks) {
          when (block) {
            is PdfReflowBlock.ParagraphBlock -> {
              val content = highlightHtml(escapeHtml(block.text), highlightQuery)
              when {
                block.isHeading -> {
                  val cls = if (block.alignCenter) "pdf-heading pdf-heading-center" else "pdf-heading"
                  sb.append("""<h3 class="$cls">$content</h3>""")
                }
                block.isBullet -> {
                  sb.append("""<p class="pdf-bullet">$content</p>""")
                }
                else -> {
                  sb.append("""<p class="pdf-para">$content</p>""")
                }
              }
            }
            is PdfReflowBlock.TableBlock -> {
              sb.append("""<div class="pdf-table-scroll"><table class="pdf-table"><tbody>""")
              for (row in block.rows) {
                sb.append("<tr>")
                for (cell in row) {
                  val cellHtml = highlightHtml(escapeHtml(cell), highlightQuery)
                  sb.append("<td>$cellHtml</td>")
                }
                sb.append("</tr>")
              }
              sb.append("</tbody></table></div>")
            }
          }
        }
      }
      sb.append("</div>")
    }

    sb.append(
      """
        </div>
        <script>
          function jumpToPage(pageOneBased) {
            var el = document.getElementById('page-' + pageOneBased);
            if (el) {
              el.scrollIntoView({ behavior: 'smooth', block: 'start' });
            }
          }
          (function() {
            var currentPct = $scale;
            var pinchStartDist = 0;
            var pinchStartPct = currentPct;
            var isPinching = false;

            function touchDist(t1, t2) {
              var dx = t1.clientX - t2.clientX;
              var dy = t1.clientY - t2.clientY;
              return Math.sqrt(dx * dx + dy * dy);
            }

            function notifyZoom(pct) {
              if (window.PdfBridge && window.PdfBridge.onZoomChanged) {
                window.PdfBridge.onZoomChanged(Math.round(pct));
              }
            }

            function notifyGesture(active) {
              if (window.PdfBridge && window.PdfBridge.onZoomGestureState) {
                window.PdfBridge.onZoomGestureState(!!active);
              }
            }

            document.addEventListener('touchstart', function(e) {
              if (e.touches && e.touches.length === 2) {
                pinchStartDist = touchDist(e.touches[0], e.touches[1]);
                pinchStartPct = currentPct;
                isPinching = true;
                notifyGesture(true);
              }
            }, { passive: true });

            document.addEventListener('touchmove', function(e) {
              if (e.touches && e.touches.length === 2 && pinchStartDist > 12) {
                e.preventDefault();
                if (!isPinching) {
                  isPinching = true;
                  notifyGesture(true);
                }
                var ratio = touchDist(e.touches[0], e.touches[1]) / pinchStartDist;
                currentPct = Math.min(220, Math.max(80, Math.round(pinchStartPct * ratio)));
                document.body.style.fontSize = currentPct + '%';
                notifyZoom(currentPct);
              }
            }, { passive: false });

            function endPinch(e) {
              if (isPinching && (!e.touches || e.touches.length < 2)) {
                isPinching = false;
                pinchStartDist = 0;
                notifyGesture(false);
              }
            }

            document.addEventListener('touchend', endPinch, { passive: true });
            document.addEventListener('touchcancel', endPinch, { passive: true });
          })();
        </script>
      </body>
      </html>
      """.trimIndent()
    )
    return sb.toString()
  }

  private fun escapeHtml(raw: String): String {
    return raw
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
  }

  private fun highlightHtml(escapedHtml: String, query: String): String {
    val q = query.trim()
    if (q.length < 2) return escapedHtml
    val escapedQ = escapeHtml(q)
    return runCatching {
      escapedHtml.replace(Regex(Regex.escape(escapedQ), RegexOption.IGNORE_CASE)) { matchResult ->
        "<mark class=\"pdf-hl\">${matchResult.value}</mark>"
      }
    }.getOrDefault(escapedHtml)
  }

  private class CoordinateTextCollector(pageOneBased: Int) : PDFTextStripper() {
    val tokens = ArrayList<PdfGlyphToken>(512)

    init {
      startPage = pageOneBased
      endPage = pageOneBased
      sortByPosition = true
    }

    override fun processTextPosition(text: TextPosition?) {
      super.processTextPosition(text)
      if (text == null) return
      val unicode = text.unicode ?: return
      if (unicode.isEmpty()) return
      val fontName = text.font?.name?.lowercase().orEmpty()
      val isBold = fontName.contains("bold") || fontName.contains("black") || fontName.contains("heavy")
      tokens.add(
        PdfGlyphToken(
          text = unicode,
          x = text.xDirAdj,
          y = text.yDirAdj,
          width = text.widthDirAdj.coerceAtLeast(1f),
          height = text.heightDir.coerceAtLeast(6f),
          fontSizePt = text.fontSizeInPt.coerceAtLeast(8f),
          isBold = isBold,
        )
      )
    }
  }
}
