package com.example.data.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.RecentDocumentEntity
import com.example.data.model.DocumentSource
import com.example.data.model.DocumentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object SampleFilesInitializer {
  const val PREFS_NAME = "edu_office_sample_prefs"
  const val KEY_DELETED_SAMPLES = "deleted_sample_files_set"
  const val KEY_SAMPLES_INITIALIZED = "samples_initialized"

  data class SampleSpec(
    val id: String,
    val fileName: String,
    val title: String,
    val type: DocumentType,
    val mimeType: String,
  )

  val ALL_SAMPLE_SPECS: List<SampleSpec> = listOf(
    SampleSpec(
      id = "sample_word_1",
      fileName = "De_cuong_on_tap_HK1.docx",
      title = "Đề cương ôn tập HK1.docx",
      type = DocumentType.DOC,
      mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    ),
    SampleSpec(
      id = "sample_excel_1",
      fileName = "Bang_diem_ca_nhan.xlsx",
      title = "Bảng điểm cá nhân.xlsx",
      type = DocumentType.SHEET,
      mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    ),
    SampleSpec(
      id = "sample_ppt_1",
      fileName = "Slide_thuyet_trinh_nhom.pptx",
      title = "Slide thuyết trình nhóm.pptx",
      type = DocumentType.SLIDE,
      mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    ),
    SampleSpec(
      id = "sample_pdf_1",
      fileName = "Huong_dan_su_dung_Edu_Office.pdf",
      title = "Hướng dẫn sử dụng Edu Office.pdf",
      type = DocumentType.PDF,
      mimeType = "application/pdf",
    ),
  )

  fun normalizeSampleId(rawId: String): String =
    rawId.removePrefix("recent_").trim()

  fun getDeletedSampleIds(context: Context): Set<String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return prefs.getStringSet(KEY_DELETED_SAMPLES, emptySet())?.toSet() ?: emptySet()
  }

  fun isSampleDeleted(
    context: Context,
    sampleId: String,
    fileName: String? = null,
  ): Boolean {
    val deleted = getDeletedSampleIds(context)
    return isSampleDeletedInSet(deleted, sampleId, fileName)
  }

  fun isSampleDeletedInSet(
    deletedSet: Set<String>,
    sampleId: String,
    fileName: String? = null,
  ): Boolean {
    val normId = normalizeSampleId(sampleId)
    if (normId in deletedSet || sampleId in deletedSet) return true
    if (!fileName.isNullOrBlank() && fileName in deletedSet) return true
    val matchedSpec = ALL_SAMPLE_SPECS.firstOrNull {
      it.id == normId || it.fileName.equals(fileName, ignoreCase = true)
    }
    if (matchedSpec != null) {
      if (matchedSpec.id in deletedSet || matchedSpec.fileName in deletedSet) return true
    }
    return false
  }

  fun markSampleDeleted(
    context: Context,
    sampleId: String,
    fileName: String? = null,
  ) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val current = prefs.getStringSet(KEY_DELETED_SAMPLES, emptySet())?.toMutableSet() ?: mutableSetOf()
    val normId = normalizeSampleId(sampleId)
    current.add(normId)
    current.add(sampleId)
    current.add("recent_$normId")
    if (!fileName.isNullOrBlank()) {
      current.add(fileName)
    }
    ALL_SAMPLE_SPECS.firstOrNull {
      it.id == normId || it.fileName.equals(fileName, ignoreCase = true)
    }?.let { spec ->
      current.add(spec.id)
      current.add("recent_${spec.id}")
      current.add(spec.fileName)
    }
    prefs.edit()
      .putStringSet(KEY_DELETED_SAMPLES, current)
      .putBoolean(KEY_SAMPLES_INITIALIZED, true)
      .apply()

    val sampleDir = File(context.filesDir, "samples")
    ALL_SAMPLE_SPECS.filter {
      it.id == normId || it.fileName.equals(fileName, ignoreCase = true)
    }.forEach { spec ->
      runCatching { File(sampleDir, spec.fileName).delete() }
    }
    if (!fileName.isNullOrBlank()) {
      runCatching { File(sampleDir, fileName).delete() }
    }
  }

  fun markAllSamplesDeleted(context: Context) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val current = prefs.getStringSet(KEY_DELETED_SAMPLES, emptySet())?.toMutableSet() ?: mutableSetOf()
    ALL_SAMPLE_SPECS.forEach { spec ->
      current.add(spec.id)
      current.add("recent_${spec.id}")
      current.add(spec.fileName)
    }
    prefs.edit()
      .putStringSet(KEY_DELETED_SAMPLES, current)
      .putBoolean(KEY_SAMPLES_INITIALIZED, true)
      .apply()

    val sampleDir = File(context.filesDir, "samples")
    if (sampleDir.exists()) {
      sampleDir.listFiles()?.forEach { file ->
        runCatching { file.delete() }
      }
    }
  }

  suspend fun ensureSampleFiles(context: Context): List<RecentDocumentEntity> =
    withContext(Dispatchers.IO) {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val deletedSet = getDeletedSampleIds(context)
      val sampleDir = File(context.filesDir, "samples").apply { mkdirs() }
      val now = System.currentTimeMillis()
      val activeEntities = mutableListOf<RecentDocumentEntity>()

      val wordSpec = ALL_SAMPLE_SPECS[0]
      val docxFile = File(sampleDir, wordSpec.fileName)
      if (isSampleDeletedInSet(deletedSet, wordSpec.id, wordSpec.fileName)) {
        if (docxFile.exists()) runCatching { docxFile.delete() }
      } else {
        if (!docxFile.exists() || docxFile.length() == 0L) {
          val sampleParagraphs = listOf(
            WordParagraph(
              id = "p_0",
              text = "ĐỀ CƯƠNG ÔN TẬP HỌC KỲ I",
              isHeading = true,
              isBold = true,
              alignment = WordAlignment.CENTER,
              fontSizeSp = 20,
            ),
            WordParagraph(
              id = "p_1",
              text = "Môn học: Kỹ năng Công nghệ & Quản lý Tri thức — Trình soạn thảo Word (.docx)",
              isItalic = true,
              alignment = WordAlignment.CENTER,
              fontSizeSp = 14,
            ),
            WordParagraph(
              id = "p_2",
              text = "1. Mục tiêu học phần",
              isHeading = true,
              isBold = true,
              fontSizeSp = 17,
            ),
            WordParagraph(
              id = "p_3",
              text = "• Nắm vững quy trình tổ chức văn bản, bảng tính Excel và bài trình chiếu PowerPoint.",
            ),
            WordParagraph(
              id = "p_4",
              text = "• Thực hành chỉnh sửa trực tiếp, chèn đề mục, vẽ ghi chú (Draw) và xuất bản PDF.",
            ),
            WordParagraph(
              id = "p_5",
              text = "2. Nội dung trọng tâm",
              isHeading = true,
              isBold = true,
              fontSizeSp = 17,
            ),
            WordParagraph(
              id = "p_6",
              text = "Bạn có thể dùng thanh menu File, Home, Insert, Draw, Layout và View ở phía trên để định dạng hoặc lưu lại tệp .docx này.",
            ),
          )
          OfficeXmlCodec.writeDocx(docxFile, sampleParagraphs)
        }
        activeEntities.add(
          RecentDocumentEntity(
            id = wordSpec.id,
            title = wordSpec.title,
            type = DocumentType.DOC.name,
            source = DocumentSource.SAMPLE.name,
            uriOrUrl = docxFile.absolutePath,
            mimeType = wordSpec.mimeType,
            sizeBytes = docxFile.length(),
            lastModifiedMillis = now - 3_600_000L,
            localOfflinePath = docxFile.absolutePath,
            isSample = true,
          )
        )
      }

      val excelSpec = ALL_SAMPLE_SPECS[1]
      val xlsxFile = File(sampleDir, excelSpec.fileName)
      if (isSampleDeletedInSet(deletedSet, excelSpec.id, excelSpec.fileName)) {
        if (xlsxFile.exists()) runCatching { xlsxFile.delete() }
      } else {
        if (!xlsxFile.exists() || xlsxFile.length() == 0L) {
          val rows = MutableList(14) { MutableList(7) { "" } }
          val seed = listOf(
            listOf("Mã môn", "Tên học phần", "Tín chỉ", "Giữa kỳ", "Cuối kỳ", "Tổng kết", "Xếp loại"),
            listOf("EDU101", "Tư duy học thuật số", "3", "8.5", "9.0", "=D2*0.4+E2*0.6", "Giỏi"),
            listOf("CS104", "Cấu trúc dữ liệu", "4", "8.0", "8.5", "=D3*0.4+E3*0.6", "Giỏi"),
            listOf("MTH202", "Xác suất thống kê", "3", "7.5", "8.0", "=D4*0.4+E4*0.6", "Khá"),
            listOf("ENG105", "Tiếng Anh chuyên ngành", "2", "9.0", "8.8", "=D5*0.4+E5*0.6", "Giỏi"),
            listOf("PRJ201", "Dự án nhóm liên ngành", "3", "8.8", "9.2", "=D6*0.4+E6*0.6", "Xuất sắc"),
            listOf("TỔNG", "Trung bình chung", "=SUM(C2:C6)", "=AVERAGE(D2:D6)", "=AVERAGE(E2:E6)", "=AVERAGE(F2:F6)", ""),
          )
          seed.forEachIndexed { r, line ->
            line.forEachIndexed { c, value -> rows[r][c] = value }
          }
          val summaryRows = MutableList(10) { MutableList(4) { "" } }
          val summarySeed = listOf(
            listOf("Học kỳ", "Tín chỉ đạt", "GPA", "Ghi chú"),
            listOf("HK1 2025", "15", "3.68", "Xuất sắc"),
            listOf("HK2 2025", "17", "3.75", "Học bổng loại Giỏi"),
            listOf("Tổng kết", "=SUM(B2:B3)", "=AVERAGE(C2:C3)", "Đạt chuẩn"),
          )
          summarySeed.forEachIndexed { r, line ->
            line.forEachIndexed { c, value -> summaryRows[r][c] = value }
          }
          val sheet1 = WorksheetData(name = "Bảng điểm", rows = rows)
          val sheet2 = WorksheetData(name = "Tổng hợp GPA", rows = summaryRows)
          OfficeXmlCodec.writeXlsx(
            xlsxFile,
            SpreadsheetModel(
              sheetName = sheet1.name,
              rows = sheet1.rows,
              sheets = listOf(sheet1, sheet2),
              activeSheetIndex = 0,
            ),
          )
        }
        activeEntities.add(
          RecentDocumentEntity(
            id = excelSpec.id,
            title = excelSpec.title,
            type = DocumentType.SHEET.name,
            source = DocumentSource.SAMPLE.name,
            uriOrUrl = xlsxFile.absolutePath,
            mimeType = excelSpec.mimeType,
            sizeBytes = xlsxFile.length(),
            lastModifiedMillis = now - 7_200_000L,
            localOfflinePath = xlsxFile.absolutePath,
            isSample = true,
          )
        )
      }

      val pptSpec = ALL_SAMPLE_SPECS[2]
      val pptxFile = File(sampleDir, pptSpec.fileName)
      if (isSampleDeletedInSet(deletedSet, pptSpec.id, pptSpec.fileName)) {
        if (pptxFile.exists()) runCatching { pptxFile.delete() }
      } else {
        if (!pptxFile.exists() || pptxFile.length() == 0L) {
          val deck = PresentationModel(
            theme = SlideThemeStyle.EDU_NAVY,
            transition = SlideTransitionType.SLIDE,
            showSlideNumbers = true,
            showFooter = true,
            footerText = "Edu Office • Powerpoint PC",
            slides = listOf(
              SlideData(
                id = "s_0",
                title = "PHƯƠNG PHÁP HỌC TẬP HIỆU QUẢ",
                subtitle = "Trình chiếu Powerpoint chuẩn PC trên Edu Office",
                layoutKind = SlideLayoutKind.TITLE_ONLY,
                transition = SlideTransitionType.ZOOM,
                entranceAnimation = SlideEntranceAnimation.ZOOM_IN,
                animationTrigger = SlideAnimationTrigger.AFTER_PREVIOUS,
                noteText = "Chào mừng thầy cô và các bạn. Nhấn vào màn hình hoặc nút Tiếp theo để xem hiệu ứng chuyển trang và hoạt ảnh từng ý.",
              ),
              SlideData(
                id = "s_1",
                title = "QUY TRÌNH 3 BƯỚC GHI CHÚ THÔNG MINH",
                subtitle = "Từ bài giảng đến ôn tập chuyên sâu",
                bodyLines = listOf(
                  "• Bước 1: Soạn đề cương chi tiết bằng Word (.docx).",
                  "• Bước 2: Tổng hợp điểm số & lịch trình bằng Excel (.xlsx) hoặc Google Sheet.",
                  "• Bước 3: Thiết kế bài Powerpoint (.pptx) và trình chiếu Slide Show chuẩn PC.",
                ),
                shapes = listOf(
                  SlideShapeItem(
                    id = "sh_tip",
                    kind = SlideShapeKind.STAR_HIGHLIGHT,
                    text = "Mẹo: Dùng Laser & Bút ghi chú khi đang Slide Show!",
                    fillHex = "#FEF3C7",
                    textHex = "#92400E",
                  )
                ),
                transition = SlideTransitionType.CUBE_3D,
                entranceAnimation = SlideEntranceAnimation.FLY_IN,
                animationTrigger = SlideAnimationTrigger.ON_CLICK,
                noteText = "Nhấn từng lần để từng ý bay vào theo thứ tự giống hệt PowerPoint trên máy tính.",
              ),
              SlideData(
                id = "s_2",
                title = "SO SÁNH HIỆU QUẢ HỌC TẬP",
                subtitle = "Kết quả thực nghiệm học kỳ I",
                layoutKind = SlideLayoutKind.TITLE_CONTENT,
                bodyLines = listOf(
                  "• Giảm 40% thời gian tổng hợp tài liệu trước kỳ thi.",
                  "• Hỗ trợ đồng bộ Google Drive và mở trực tiếp link Google Sheet.",
                ),
                tableRows = listOf(
                  listOf("Công cụ", "Định dạng", "Trải nghiệm"),
                  listOf("Word", ".docx / .doc", "Soạn thảo đầy đủ"),
                  listOf("Excel", ".xlsx / Google Sheet", "Đa sheet + Công thức PC"),
                  listOf("Powerpoint", ".pptx / .ppt", "Slide Show 11 hiệu ứng"),
                ),
                transition = SlideTransitionType.FLIP_3D,
                entranceAnimation = SlideEntranceAnimation.FLOAT_IN,
                animationTrigger = SlideAnimationTrigger.ON_CLICK,
                noteText = "Bảng so sánh cho thấy bộ 3 Word, Excel, Powerpoint hoạt động xuyên suốt.",
              ),
            )
          )
          OfficeXmlCodec.writePptx(pptxFile, deck)
        }
        activeEntities.add(
          RecentDocumentEntity(
            id = pptSpec.id,
            title = pptSpec.title,
            type = DocumentType.SLIDE.name,
            source = DocumentSource.SAMPLE.name,
            uriOrUrl = pptxFile.absolutePath,
            mimeType = pptSpec.mimeType,
            sizeBytes = pptxFile.length(),
            lastModifiedMillis = now - 10_800_000L,
            localOfflinePath = pptxFile.absolutePath,
            isSample = true,
          )
        )
      }

      val pdfSpec = ALL_SAMPLE_SPECS[3]
      val pdfFile = File(sampleDir, pdfSpec.fileName)
      if (isSampleDeletedInSet(deletedSet, pdfSpec.id, pdfSpec.fileName)) {
        if (pdfFile.exists()) runCatching { pdfFile.delete() }
      } else {
        if (!pdfFile.exists() || pdfFile.length() == 0L) {
          createSamplePdf(pdfFile)
        }
        activeEntities.add(
          RecentDocumentEntity(
            id = pdfSpec.id,
            title = pdfSpec.title,
            type = DocumentType.PDF.name,
            source = DocumentSource.SAMPLE.name,
            uriOrUrl = pdfFile.absolutePath,
            mimeType = pdfSpec.mimeType,
            sizeBytes = pdfFile.length(),
            lastModifiedMillis = now - 14_400_000L,
            localOfflinePath = pdfFile.absolutePath,
            isSample = true,
          )
        )
      }

      prefs.edit().putBoolean(KEY_SAMPLES_INITIALIZED, true).apply()
      activeEntities
    }

  private fun createSamplePdf(outputFile: File) {
    val pdf = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
    val page = pdf.startPage(pageInfo)
    val canvas = page.canvas

    val headerBgPaint = Paint().apply { color = Color.rgb(15, 45, 107) }
    canvas.drawRect(0f, 0f, 595f, 120f, headerBgPaint)

    val titlePaint = Paint().apply {
      color = Color.WHITE
      textSize = 26f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      isAntiAlias = true
    }
    val subTitlePaint = Paint().apply {
      color = Color.rgb(208, 224, 255)
      textSize = 13f
      isAntiAlias = true
    }
    canvas.drawText("EDU OFFICE", 44f, 58f, titlePaint)
    canvas.drawText("Tài liệu PDF mẫu - Bộ công cụ Word, Excel, PowerPoint & PDF", 44f, 86f, subTitlePaint)

    val sectionPaint = Paint().apply {
      color = Color.rgb(15, 45, 107)
      textSize = 16f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      isAntiAlias = true
    }
    val bodyPaint = Paint().apply {
      color = Color.rgb(30, 41, 59)
      textSize = 12.5f
      isAntiAlias = true
    }
    val dividerPaint = Paint().apply {
      color = Color.rgb(213, 223, 238)
      strokeWidth = 1.5f
    }

    var y = 170f
    canvas.drawText("1. Định dạng chuẩn hỗ trợ mặc định", 44f, y, sectionPaint)
    y += 28f
    val lines1 = listOf(
      "• Word: Mở và tạo mới tệp .doc / .docx với thanh menu File, Home, Insert, Draw.",
      "• Excel: Mở và tạo mới tệp .xls / .xlsx / .csv, hỗ trợ bắt link Google Sheet trực tiếp.",
      "• Powerpoint: Mở và trình chiếu Slide Show chuẩn PC với đầy đủ hiệu ứng chuyển trang.",
      "• Google Drive: Kết nối an toàn qua phạm vi drive.file và nhận link chia sẻ trực tiếp."
    )
    for (line in lines1) {
      canvas.drawText(line, 52f, y, bodyPaint)
      y += 24f
    }

    y += 14f
    canvas.drawLine(44f, y, 551f, y, dividerPaint)
    y += 32f

    canvas.drawText("2. Mẹo sử dụng nhanh", 44f, y, sectionPaint)
    y += 28f
    val lines2 = listOf(
      "• Nhấn Word / Excel / Powerpoint ở màn hình chính để tạo hoặc mở tệp.",
      "• Nhấn nút 'Duyệt' ở góc dưới phải để mở tệp từ bộ nhớ máy hoặc Google Drive.",
      "• Dán hoặc nhấn vào liên kết Google Sheet bất kỳ để mở ngay trong giao diện Excel PC."
    )
    for (line in lines2) {
      canvas.drawText(line, 52f, y, bodyPaint)
      y += 24f
    }

    y += 24f
    val boxPaint = Paint().apply { color = Color.rgb(235, 242, 255) }
    canvas.drawRoundRect(44f, y, 551f, y + 86f, 12f, 12f, boxPaint)
    canvas.drawText("Cam kết bảo mật Edu Office", 62f, y + 32f, sectionPaint)
    canvas.drawText("Không thu thập hay lưu trữ tệp của bạn trên máy chủ bên ngoài Google.", 62f, y + 58f, bodyPaint)

    pdf.finishPage(page)
    FileOutputStream(outputFile).use { out -> pdf.writeTo(out) }
    pdf.close()
  }
}
