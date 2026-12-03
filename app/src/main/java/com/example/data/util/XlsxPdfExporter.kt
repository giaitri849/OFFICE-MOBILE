package com.example.data.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

/**
 * 100% Offline Android PdfDocument Exporter & PrintManager Adapter for Excel (.xlsx) worksheets.
 * Supports A4 Portrait (595x842 pt) and A4 Landscape (842x595 pt) with automatic fit-to-page-width scaling
 * and multi-page vertical pagination.
 */
object XlsxPdfExporter {
  private const val A4_SHORT_PT = 595
  private const val A4_LONG_PT = 842
  private const val MARGIN_PT = 24f
  private const val HEADER_H_PT = 22f
  private const val FOOTER_H_PT = 16f

  fun exportSheetToPdfFile(
    context: Context,
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    landscape: Boolean,
    showGridlines: Boolean,
    baseFileName: String,
  ): Result<File> = runCatching {
    val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
    val cleanBase = baseFileName
      .removeSuffix(".xlsx")
      .removeSuffix(".XLSX")
      .removeSuffix(".pdf")
      .replace(Regex("[\\\\/:*?\"<>|]"), "_")
      .trim()
      .ifBlank { "Bang_tinh" }
    val outFile = File(sharedDir, "$cleanBase.pdf")
    val pdf = renderPdfDocument(workbook, sheetIndex, landscape, showGridlines, cleanBase)
    try {
      FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
    } finally {
      pdf.close()
    }
    outFile
  }

  fun sharePdfFile(context: Context, pdfFile: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, pdfFile.name)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Chia sẻ tệp PDF"))
  }

  fun printSheet(
    context: Context,
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    landscape: Boolean,
    showGridlines: Boolean,
    jobName: String,
  ) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val adapter = object : PrintDocumentAdapter() {
      private var renderedPdf: PdfDocument? = null
      private var pageCount = 1

      override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
      ) {
        if (cancellationSignal?.isCanceled == true) {
          callback.onLayoutCancelled()
          return
        }
        renderedPdf?.close()
        val isLand = newAttributes.mediaSize?.isPortrait == false || landscape
        val doc = renderPdfDocument(workbook, sheetIndex, isLand, showGridlines, jobName)
        renderedPdf = doc
        pageCount = doc.pages.size.coerceAtLeast(1)
        val info = PrintDocumentInfo.Builder("$jobName.pdf")
          .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
          .setPageCount(pageCount)
          .build()
        callback.onLayoutFinished(info, true)
      }

      override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
      ) {
        val doc = renderedPdf
        if (doc == null || cancellationSignal?.isCanceled == true) {
          callback.onWriteCancelled()
          return
        }
        try {
          FileOutputStream(destination.fileDescriptor).use { out ->
            doc.writeTo(out)
          }
          callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (t: Throwable) {
          callback.onWriteFailed(t.localizedMessage ?: "Lỗi ghi trang in PDF")
        }
      }

      override fun onFinish() {
        renderedPdf?.close()
        renderedPdf = null
      }
    }

    val attrs = PrintAttributes.Builder()
      .setMediaSize(if (landscape) PrintAttributes.MediaSize.ISO_A4.asLandscape() else PrintAttributes.MediaSize.ISO_A4)
      .build()
    printManager.print(jobName, adapter, attrs)
  }

  internal fun renderPdfDocument(
    workbook: XlsxWorkbookDocument,
    sheetIndex: Int,
    landscape: Boolean,
    showGridlines: Boolean,
    titleText: String,
  ): PdfDocument {
    val sheet = workbook.sheets.getOrElse(sheetIndex) { workbook.sheets.first() }
    val pageW = if (landscape) A4_LONG_PT else A4_SHORT_PT
    val pageH = if (landscape) A4_SHORT_PT else A4_LONG_PT
    val contentW = pageW - MARGIN_PT * 2f
    val contentH = pageH - MARGIN_PT * 2f - HEADER_H_PT - FOOTER_H_PT

    // Compute populated print area (avoid printing 80 empty trailing rows)
    val maxPopRow = maxOf(
      sheet.cellsByRow.entries.filter { (_, rowMap) ->
        rowMap.values.any { it.displayText.isNotBlank() || !it.formula.isNullOrBlank() }
      }.maxOfOrNull { it.key } ?: 0,
      sheet.merges.maxOfOrNull { it.endRow } ?: 0,
    ).coerceIn(0, (sheet.rowCount - 1).coerceAtLeast(0))

    val maxPopCol = maxOf(
      sheet.cellsByRow.values.flatMap { rowMap ->
        rowMap.entries.filter { it.value.displayText.isNotBlank() || !it.value.formula.isNullOrBlank() }.map { it.key }
      }.maxOrNull() ?: 0,
      sheet.merges.maxOfOrNull { it.endCol } ?: 0,
    ).coerceIn(0, (sheet.colCount - 1).coerceAtLeast(0))

    val visibleCols = (0..maxPopCol).filter { it !in sheet.hiddenCols }.ifEmpty { listOf(0) }
    val visibleRows = (0..maxPopRow).filter { it !in sheet.hiddenRows }.ifEmpty { listOf(0) }

    val colWidthsRaw = visibleCols.map { c -> (sheet.colWidthsPx[c] ?: sheet.defaultColWidthPx).toFloat() }
    val totalRawW = colWidthsRaw.sum().coerceAtLeast(1f)
    val scale = (contentW / totalRawW).coerceAtMost(1.0f)

    // Precompute scaled column X positions
    val colXMap = HashMap<Int, Pair<Float, Float>>()
    var curX = MARGIN_PT
    visibleCols.forEachIndexed { idx, c ->
      val w = colWidthsRaw[idx] * scale
      colXMap[c] = curX to w
      curX += w
    }

    // Merge maps
    val mergeOriginMap = HashMap<Long, XlsxMergeRegion>()
    val mergeCovered = HashSet<Long>()
    for (m in sheet.merges) {
      mergeOriginMap[keyOf(m.startRow, m.startCol)] = m
      for (r in m.startRow..m.endRow) {
        for (c in m.startCol..m.endCol) {
          if (r != m.startRow || c != m.startCol) mergeCovered.add(keyOf(r, c))
        }
      }
    }

    // Group visibleRows into vertical pages
    val rowHeightsScaled = visibleRows.associateWith { r ->
      ((sheet.rowHeightsPx[r] ?: sheet.defaultRowHeightPx).toFloat() * scale).coerceAtLeast(12f)
    }

    val pages = mutableListOf<List<Int>>()
    var curPageRows = mutableListOf<Int>()
    var usedH = 0f
    for (r in visibleRows) {
      val rh = rowHeightsScaled[r] ?: 16f
      if (curPageRows.isNotEmpty() && usedH + rh > contentH) {
        pages.add(curPageRows)
        curPageRows = mutableListOf()
        usedH = 0f
      }
      curPageRows.add(r)
      usedH += rh
    }
    if (curPageRows.isNotEmpty()) pages.add(curPageRows)
    if (pages.isEmpty()) pages.add(listOf(0))

    val pdf = PdfDocument()
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#185C37")
      textSize = 10f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#64748B")
      textSize = 8.5f
    }
    val fillPaint = Paint().apply { style = Paint.Style.FILL }
    val gridPaint = Paint().apply {
      style = Paint.Style.STROKE
      color = Color.parseColor("#D1D5DB")
      strokeWidth = 0.5f
    }
    val borderPaint = Paint().apply { style = Paint.Style.STROKE }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    pages.forEachIndexed { pageIdx, pageRows ->
      val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageIdx + 1).create()
      val page = pdf.startPage(pageInfo)
      val canvas: Canvas = page.canvas

      canvas.drawColor(Color.WHITE)
      canvas.drawText("$titleText — ${sheet.name}", MARGIN_PT, MARGIN_PT + 12f, headerPaint)

      // Compute Y coordinates on this page
      val rowYMap = HashMap<Int, Pair<Float, Float>>()
      var curY = MARGIN_PT + HEADER_H_PT
      for (r in pageRows) {
        val h = rowHeightsScaled[r] ?: 16f
        rowYMap[r] = curY to h
        curY += h
      }

      for (r in pageRows) {
        val (y, h) = rowYMap[r] ?: continue
        val rowMap = sheet.cellsByRow[r]
        for (c in visibleCols) {
          if (keyOf(r, c) in mergeCovered) continue
          val (x, baseW) = colXMap[c] ?: continue
          val merge = mergeOriginMap[keyOf(r, c)]

          val cellW = if (merge != null) {
            (merge.startCol..merge.endCol).sumOf { mc -> (colXMap[mc]?.second ?: 0f).toDouble() }.toFloat()
              .coerceAtLeast(baseW)
          } else baseW

          val cellH = if (merge != null) {
            (merge.startRow..merge.endRow).sumOf { mr -> (rowYMap[mr]?.second ?: 0f).toDouble() }.toFloat()
              .coerceAtLeast(h)
          } else h

          val rect = RectF(x, y, x + cellW, y + cellH)
          val cell = rowMap?.get(c)
          val style = workbook.styles.getOrNull(cell?.styleIndex ?: 0)

          // Cell fill
          if (!style?.fillColorHex.isNullOrBlank()) {
            fillPaint.color = parseColorOr(style!!.fillColorHex!!, Color.WHITE)
            canvas.drawRect(rect, fillPaint)
          }

          // Gridline
          if (showGridlines) {
            canvas.drawRect(rect, gridPaint)
          }

          // Cell borders
          drawEdge(canvas, borderPaint, style?.borderTop, rect.left, rect.top, rect.right, rect.top)
          drawEdge(canvas, borderPaint, style?.borderBottom, rect.left, rect.bottom, rect.right, rect.bottom)
          drawEdge(canvas, borderPaint, style?.borderLeft, rect.left, rect.top, rect.left, rect.bottom)
          drawEdge(canvas, borderPaint, style?.borderRight, rect.right, rect.top, rect.right, rect.bottom)

          // Cell text
          val display = cell?.displayText.orEmpty()
          if (display.isNotBlank()) {
            textPaint.color = parseColorOr(style?.textColorHex, Color.parseColor("#0F172A"))
            textPaint.textSize = ((style?.fontSizePt ?: 11f) * 0.85f * scale).coerceIn(5.5f, 22f)
            val tfStyle = when {
              style?.isBold == true && style.isItalic -> Typeface.BOLD_ITALIC
              style?.isBold == true -> Typeface.BOLD
              style?.isItalic == true -> Typeface.ITALIC
              else -> Typeface.NORMAL
            }
            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, tfStyle)
            textPaint.isUnderlineText = style?.isUnderline == true
            textPaint.isStrikeThruText = style?.isStrike == true

            val align = style?.horizontalAlign ?: if (cell?.isNumeric == true) "right" else "left"
            val padX = (3f * scale).coerceAtLeast(2f) + ((style?.indentLevel ?: 0) * 6f * scale)
            val availW = (cellW - padX * 2f).coerceAtLeast(4f)
            val truncated = ellipsizeLine(display.replace("\n", " "), textPaint, availW)
            val textW = textPaint.measureText(truncated)

            val drawX = when (align) {
              "center" -> rect.left + ((cellW - textW) / 2f).coerceAtLeast(padX)
              "right" -> (rect.right - padX - textW).coerceAtLeast(rect.left + 2f)
              else -> rect.left + padX
            }
            val fm = textPaint.fontMetrics
            val textH = fm.descent - fm.ascent
            val drawY = when (style?.verticalAlign) {
              "top" -> rect.top - fm.ascent + 2f
              "center" -> rect.top + (cellH - textH) / 2f - fm.ascent
              else -> rect.bottom - fm.descent - 2f
            }

            canvas.save()
            canvas.clipRect(rect)
            canvas.drawText(truncated, drawX, drawY, textPaint)
            canvas.restore()
          }
        }
      }

      val footerText = "Trang ${pageIdx + 1} / ${pages.size}"
      canvas.drawText(footerText, pageW - MARGIN_PT - footerPaint.measureText(footerText), pageH - MARGIN_PT + 8f, footerPaint)
      pdf.finishPage(page)
    }

    return pdf
  }

  private fun drawEdge(
    canvas: Canvas,
    paint: Paint,
    edge: XlsxBorderEdge?,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
  ) {
    if (edge == null) return
    paint.color = parseColorOr(edge.colorHex, Color.parseColor("#334155"))
    paint.strokeWidth = when (edge.style) {
      "thick" -> 1.8f
      "medium" -> 1.2f
      "double" -> 1.4f
      else -> 0.7f
    }
    canvas.drawLine(x1, y1, x2, y2, paint)
  }

  private fun ellipsizeLine(text: String, paint: Paint, maxWidth: Float): String {
    if (paint.measureText(text) <= maxWidth) return text
    val count = paint.breakText(text, true, maxWidth, null)
    return if (count <= 1) text.take(1) else text.take(count - 1) + "…"
  }

  private fun parseColorOr(hex: String?, fallback: Int): Int {
    if (hex.isNullOrBlank()) return fallback
    return try {
      Color.parseColor(hex)
    } catch (_: Throwable) {
      fallback
    }
  }

  private fun keyOf(r: Int, c: Int): Long = (r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)
}
