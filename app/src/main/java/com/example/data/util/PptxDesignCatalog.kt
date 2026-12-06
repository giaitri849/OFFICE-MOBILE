package com.example.data.util

import androidx.annotation.Keep
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * PC PowerPoint Design Catalog for Edu Office:
 * - 7 standard PC Slide Layouts (Trang tiêu đề, Tiêu đề & Nội dung, Tiêu đề phần, Hai nội dung,
 *   So sánh, Chỉ tiêu đề, Slide trống) computed in exact EMU coordinates for 16:9 and 4:3.
 * - 8 PC Themes x 5 Color Variants each (40 complete palettes).
 * - 5 Shape Categories (Cơ bản, Mũi tên khối, Đường & Kết nối, Chú thích, Sao & Biểu ngữ).
 * - 100% offline SVG Chart generator (Column, Horizontal Bar, Line, Pie).
 * - Vietnamese + Khmer font recommendations.
 */
@Keep
enum class PptxSlideLayoutPreset(
  val id: String,
  val labelVi: String,
  val descriptionVi: String,
) {
  TITLE_SLIDE("title_slide", "Trang tiêu đề", "Tiêu đề lớn và phụ đề căn giữa"),
  TITLE_AND_CONTENT("title_and_content", "Tiêu đề & Nội dung", "Tiêu đề phía trên, danh sách gạch đầu dòng phía dưới"),
  SECTION_HEADER("section_header", "Tiêu đề phần", "Chuyển sang chương hoặc phần mới"),
  TWO_CONTENT("two_content", "Hai nội dung", "Tiêu đề trên và hai cột nội dung song song"),
  COMPARISON("comparison", "So sánh", "Hai cột có nhãn tiêu đề riêng để đối chiếu"),
  TITLE_ONLY("title_only", "Chỉ tiêu đề", "Khung tiêu đề trên cùng, khoảng trống lớn bên dưới"),
  BLANK("blank", "Slide trống", "Trang trắng hoàn toàn để tự do thiết kế"),
}

@Keep
data class PptxThemeVariant(
  val labelVi: String,
  val bgHex: String,
  val bgEndHex: String?,
  val surfaceHex: String,
  val titleHex: String,
  val bodyHex: String,
  val accentHex: String,
  val accent2Hex: String,
)

@Keep
data class PptxDesignTheme(
  val id: String,
  val nameVi: String,
  val majorFont: String,
  val minorFont: String,
  val variants: List<PptxThemeVariant>,
)

@Keep
enum class PptxShapeCategory(val labelVi: String) {
  BASIC("Hình cơ bản"),
  ARROWS("Mũi tên khối"),
  LINES("Đường & Kết nối"),
  CALLOUTS("Chú thích"),
  STARS("Sao & Biểu ngữ"),
}

@Keep
data class PptxShapePreset(
  val geom: String,
  val labelVi: String,
  val category: PptxShapeCategory,
  val isConnector: Boolean = false,
  val headArrow: Boolean = false,
  val tailArrow: Boolean = false,
  val defaultWidthPx: Double = 240.0,
  val defaultHeightPx: Double = 140.0,
)

@Keep
object PptxDesignCatalog {

  val KHMER_AND_VIETNAMESE_FONTS: List<String> = listOf(
    "Roboto",
    "Be Vietnam Pro",
    "Times New Roman",
    "Arial",
    "Calibri",
    "Inter",
    "Merriweather",
    "Plus Jakarta Sans",
    "Noto Sans Khmer",
    "Khmer OS Battambang",
    "Khmer OS Siemreap",
    "Khmer OS Muol Light",
    "Khmer OS Content",
  )

  val QUICK_PALETTE_COLORS: List<String> = listOf(
    "#0F172A", "#334155", "#64748B", "#FFFFFF", "#F8FAFC",
    "#DC2626", "#EA580C", "#D97706", "#16A34A", "#0D9488",
    "#2563EB", "#4F46E5", "#7C3AED", "#DB2777", "#FEF08A",
    "#DBEAFE", "#DCFCE7", "#FEE2E2", "#F3E8FF", "#FFEDD5",
  )

  val THEMES: List<PptxDesignTheme> = listOf(
    PptxDesignTheme(
      id = "office_standard",
      nameVi = "Office Chuẩn",
      majorFont = "Calibri",
      minorFont = "Calibri",
      variants = listOf(
        PptxThemeVariant("Xanh Office", "#FFFFFF", null, "#F1F5F9", "#1E3A8A", "#1E293B", "#2563EB", "#EA580C"),
        PptxThemeVariant("Cam PowerPoint", "#FFFFFF", null, "#FFF7ED", "#9A3412", "#1F2937", "#D24726", "#F59E0B"),
        PptxThemeVariant("Xanh Ngọc", "#FFFFFF", null, "#F0FDFA", "#115E59", "#1F2937", "#0D9488", "#0284C7"),
        PptxThemeVariant("Đỏ Đô", "#FFFFFF", null, "#FEF2F2", "#991B1B", "#1F2937", "#DC2626", "#D97706"),
        PptxThemeVariant("Xám Tối giản", "#F8FAFC", null, "#E2E8F0", "#0F172A", "#334155", "#475569", "#0EA5E9"),
      ),
    ),
    PptxDesignTheme(
      id = "academic_blue",
      nameVi = "Xanh Học thuật",
      majorFont = "Merriweather",
      minorFont = "Roboto",
      variants = listOf(
        PptxThemeVariant("Xanh Đại học", "#F8FAFC", "#E0F2FE", "#EFF6FF", "#1E3A8A", "#1E293B", "#1D4ED8", "#0284C7"),
        PptxThemeVariant("Xanh Biển sâu", "#0F172A", "#1E3A8A", "#1E293B", "#F8FAFC", "#E2E8F0", "#38BDF8", "#818CF8"),
        PptxThemeVariant("Xanh Hoàng gia", "#FFFFFF", "#EEF2FF", "#E0E7FF", "#312E81", "#1E293B", "#4F46E5", "#2563EB"),
        PptxThemeVariant("Xanh Da trời", "#F0F9FF", "#FFFFFF", "#E0F2FE", "#0C4A6E", "#1E293B", "#0284C7", "#14B8A6"),
        PptxThemeVariant("Xanh Than chì", "#1E293B", "#0F172A", "#334155", "#FFFFFF", "#CBD5E1", "#60A5FA", "#34D399"),
      ),
    ),
    PptxDesignTheme(
      id = "dark_luxury",
      nameVi = "Tối Sang trọng",
      majorFont = "Plus Jakarta Sans",
      minorFont = "Inter",
      variants = listOf(
        PptxThemeVariant("Vàng Kim", "#0B1120", "#1E293B", "#1E293B", "#FDE68A", "#E2E8F0", "#F59E0B", "#38BDF8"),
        PptxThemeVariant("Bạch Kim", "#111827", "#1F2937", "#1F2937", "#F9FAFB", "#D1D5DB", "#94A3B8", "#60A5FA"),
        PptxThemeVariant("Ngọc Lục bảo", "#022C22", "#064E3B", "#065F46", "#ECFDF5", "#D1FAE5", "#10B981", "#34D399"),
        PptxThemeVariant("Đỏ Nhung", "#1C1917", "#450A0A", "#292524", "#FEF2F2", "#E7E5E4", "#EF4444", "#F59E0B"),
        PptxThemeVariant("Tím Đêm", "#0F0A1F", "#2E1065", "#1E1B4B", "#F5F3FF", "#DDD6FE", "#A855F7", "#EC4899"),
      ),
    ),
    PptxDesignTheme(
      id = "minimal_green",
      nameVi = "Xanh Lá Tối giản",
      majorFont = "Be Vietnam Pro",
      minorFont = "Roboto",
      variants = listOf(
        PptxThemeVariant("Lá Non", "#F7FEE7", "#FFFFFF", "#ECFCCB", "#14532D", "#1F2937", "#16A34A", "#65A30D"),
        PptxThemeVariant("Rừng Thông", "#FFFFFF", "#ECFDF5", "#D1FAE5", "#065F46", "#1F2937", "#059669", "#0D9488"),
        PptxThemeVariant("Bạc Hà", "#F0FDFA", "#FFFFFF", "#CCFBF1", "#134E4A", "#1E293B", "#14B8A6", "#10B981"),
        PptxThemeVariant("Ô Liu", "#FAFAF9", "#F5F5F4", "#E7E5E4", "#365314", "#292524", "#65A30D", "#CA8A04"),
        PptxThemeVariant("Xanh Đậm", "#052E16", "#14532D", "#166534", "#F0FDF4", "#DCFCE7", "#4ADE80", "#FACC15"),
      ),
    ),
    PptxDesignTheme(
      id = "energetic_orange",
      nameVi = "Cam Năng động",
      majorFont = "Plus Jakarta Sans",
      minorFont = "Be Vietnam Pro",
      variants = listOf(
        PptxThemeVariant("Hoàng Hôn", "#FFF7ED", "#FFEDD5", "#FED7AA", "#9A3412", "#1F2937", "#EA580C", "#F59E0B"),
        PptxThemeVariant("San Hô", "#FFFFFF", "#FFF1F2", "#FFE4E6", "#9F1239", "#1F2937", "#F43F5E", "#FB923C"),
        PptxThemeVariant("Hổ Phách", "#FFFBEB", "#FFFFFF", "#FEF3C7", "#92400E", "#1F2937", "#D97706", "#EA580C"),
        PptxThemeVariant("Cam Rực", "#7C2D12", "#C2410C", "#9A3412", "#FFF7ED", "#FFEDD5", "#FBBF24", "#FB923C"),
        PptxThemeVariant("Đào Tươi", "#FFFFFF", "#FFF7ED", "#FFEDD5", "#C2410C", "#334155", "#F97316", "#0EA5E9"),
      ),
    ),
    PptxDesignTheme(
      id = "classic_paper",
      nameVi = "Giấy Cổ điển",
      majorFont = "Times New Roman",
      minorFont = "Times New Roman",
      variants = listOf(
        PptxThemeVariant("Giấy Kem", "#FFFDF7", "#FEF9E7", "#F5EFE0", "#451A03", "#292524", "#92400E", "#B45309"),
        PptxThemeVariant("Sách Cũ", "#F5F0E6", "#EDE4D3", "#E6DAC3", "#3E2723", "#3E2723", "#795548", "#8D6E63"),
        PptxThemeVariant("Mực Tàu", "#FAF9F6", null, "#EFECE6", "#1C1917", "#292524", "#44403C", "#B91C1C"),
        PptxThemeVariant("Vàng Nhạt", "#FEFCE8", "#FFFFFF", "#FEF9C3", "#713F12", "#292524", "#A16207", "#15803D"),
        PptxThemeVariant("Xanh Xám Cổ", "#F8FAFC", "#F1F5F9", "#E2E8F0", "#1E293B", "#334155", "#475569", "#9A3412"),
      ),
    ),
    PptxDesignTheme(
      id = "modern_tech",
      nameVi = "Công nghệ Hiện đại",
      majorFont = "Inter",
      minorFont = "Roboto",
      variants = listOf(
        PptxThemeVariant("Cyber Xanh", "#090D16", "#0F172A", "#1E293B", "#38BDF8", "#E2E8F0", "#06B6D4", "#8B5CF6"),
        PptxThemeVariant("Neon Tím", "#09090B", "#18181B", "#27272A", "#F4F4F5", "#D4D4D8", "#8B5CF6", "#06B6D4"),
        PptxThemeVariant("Sáng Tinh gọn", "#FFFFFF", "#F0F9FF", "#E0F2FE", "#0F172A", "#334155", "#0284C7", "#6366F1"),
        PptxThemeVariant("Ma Trận", "#020617", "#0F172A", "#1E293B", "#22D3EE", "#CBD5E1", "#10B981", "#3B82F6"),
        PptxThemeVariant("Hồng Quang", "#111827", "#1F2937", "#374151", "#FFFFFF", "#E5E7EB", "#EC4899", "#38BDF8"),
      ),
    ),
    PptxDesignTheme(
      id = "creative_purple",
      nameVi = "Tím Sáng tạo",
      majorFont = "Plus Jakarta Sans",
      minorFont = "Be Vietnam Pro",
      variants = listOf(
        PptxThemeVariant("Oải Hương", "#FAF5FF", "#F3E8FF", "#EDE9FE", "#581C87", "#1F2937", "#7C3AED", "#EC4899"),
        PptxThemeVariant("Tím Hoàng hôn", "#3B0764", "#6B21A8", "#581C87", "#FAF5FF", "#E9D5FF", "#E879F9", "#38BDF8"),
        PptxThemeVariant("Hồng Pastel", "#FDF2F8", "#FFFFFF", "#FCE7F3", "#831843", "#1F2937", "#DB2777", "#8B5CF6"),
        PptxThemeVariant("Chàm Sáng tạo", "#EEF2FF", "#FFFFFF", "#E0E7FF", "#3730A3", "#1E293B", "#4F46E5", "#06B6D4"),
        PptxThemeVariant("Tím Xanh", "#1E1B4B", "#312E81", "#3730A3", "#EEF2FF", "#C7D2FE", "#818CF8", "#F472B6"),
      ),
    ),
  )

  val SHAPE_GALLERY: List<PptxShapePreset> = listOf(
    // Basic
    PptxShapePreset("rect", "Hình chữ nhật", PptxShapeCategory.BASIC, defaultWidthPx = 280.0, defaultHeightPx = 150.0),
    PptxShapePreset("roundRect", "Bo góc", PptxShapeCategory.BASIC, defaultWidthPx = 280.0, defaultHeightPx = 150.0),
    PptxShapePreset("ellipse", "Hình tròn / Oval", PptxShapeCategory.BASIC, defaultWidthPx = 180.0, defaultHeightPx = 180.0),
    PptxShapePreset("triangle", "Tam giác", PptxShapeCategory.BASIC, defaultWidthPx = 180.0, defaultHeightPx = 160.0),
    PptxShapePreset("rtTriangle", "Tam giác vuông", PptxShapeCategory.BASIC, defaultWidthPx = 180.0, defaultHeightPx = 160.0),
    PptxShapePreset("diamond", "Hình thoi", PptxShapeCategory.BASIC, defaultWidthPx = 180.0, defaultHeightPx = 180.0),
    PptxShapePreset("hexagon", "Lục giác", PptxShapeCategory.BASIC, defaultWidthPx = 200.0, defaultHeightPx = 160.0),
    PptxShapePreset("parallelogram", "Hình bình hành", PptxShapeCategory.BASIC, defaultWidthPx = 240.0, defaultHeightPx = 140.0),
    PptxShapePreset("trapezoid", "Hình thang", PptxShapeCategory.BASIC, defaultWidthPx = 240.0, defaultHeightPx = 140.0),
    PptxShapePreset("plus", "Dấu cộng", PptxShapeCategory.BASIC, defaultWidthPx = 160.0, defaultHeightPx = 160.0),
    // Block Arrows
    PptxShapePreset("rightArrow", "Mũi tên phải", PptxShapeCategory.ARROWS, defaultWidthPx = 220.0, defaultHeightPx = 100.0),
    PptxShapePreset("leftArrow", "Mũi tên trái", PptxShapeCategory.ARROWS, defaultWidthPx = 220.0, defaultHeightPx = 100.0),
    PptxShapePreset("upArrow", "Mũi tên lên", PptxShapeCategory.ARROWS, defaultWidthPx = 110.0, defaultHeightPx = 200.0),
    PptxShapePreset("downArrow", "Mũi tên xuống", PptxShapeCategory.ARROWS, defaultWidthPx = 110.0, defaultHeightPx = 200.0),
    PptxShapePreset("chevron", "Mũi tên Chevron", PptxShapeCategory.ARROWS, defaultWidthPx = 220.0, defaultHeightPx = 110.0),
    PptxShapePreset("pentagon", "Mũi tên Ngũ giác", PptxShapeCategory.ARROWS, defaultWidthPx = 220.0, defaultHeightPx = 110.0),
    // Lines & Connectors
    PptxShapePreset("line", "Đường thẳng", PptxShapeCategory.LINES, isConnector = true, defaultWidthPx = 320.0, defaultHeightPx = 6.0),
    PptxShapePreset("straightConnector1", "Mũi tên đơn", PptxShapeCategory.LINES, isConnector = true, tailArrow = true, defaultWidthPx = 320.0, defaultHeightPx = 6.0),
    PptxShapePreset("straightConnector1", "Mũi tên hai đầu", PptxShapeCategory.LINES, isConnector = true, headArrow = true, tailArrow = true, defaultWidthPx = 320.0, defaultHeightPx = 6.0),
    PptxShapePreset("bentConnector3", "Đường gấp khúc", PptxShapeCategory.LINES, isConnector = true, tailArrow = true, defaultWidthPx = 240.0, defaultHeightPx = 120.0),
    // Callouts
    PptxShapePreset("wedgeRectCallout", "Chú thích chữ nhật", PptxShapeCategory.CALLOUTS, defaultWidthPx = 260.0, defaultHeightPx = 160.0),
    PptxShapePreset("wedgeRoundRectCallout", "Chú thích bo góc", PptxShapeCategory.CALLOUTS, defaultWidthPx = 260.0, defaultHeightPx = 160.0),
    // Stars & Banners
    PptxShapePreset("star5", "Ngôi sao 5 cánh", PptxShapeCategory.STARS, defaultWidthPx = 180.0, defaultHeightPx = 180.0),
    PptxShapePreset("homePlate", "Biểu ngữ thẻ", PptxShapeCategory.STARS, defaultWidthPx = 260.0, defaultHeightPx = 110.0),
  )

  fun findTheme(themeId: String): PptxDesignTheme =
    THEMES.firstOrNull { it.id == themeId } ?: THEMES.first()

  fun activeVariant(deck: PptxDeckDocument): PptxThemeVariant {
    val theme = findTheme(deck.themeId)
    return theme.variants[deck.variantIndex.coerceIn(0, theme.variants.lastIndex)]
  }

  fun createBlankDeck(title: String = "Bài thuyết trình mới", isWidescreen16x9: Boolean = true): PptxDeckDocument {
    val w = if (isWidescreen16x9) EmuMetrics.DEFAULT_WIDTH_16_9_EMU else EmuMetrics.DEFAULT_WIDTH_4_3_EMU
    val h = if (isWidescreen16x9) EmuMetrics.DEFAULT_HEIGHT_16_9_EMU else EmuMetrics.DEFAULT_HEIGHT_4_3_EMU
    val theme = THEMES.first()
    val variant = theme.variants.first()
    val slide1 = createSlideForLayout(
      slideNumber = 1,
      layout = PptxSlideLayoutPreset.TITLE_SLIDE,
      slideWidthEmu = w,
      slideHeightEmu = h,
      variant = variant,
      majorFont = theme.majorFont,
      minorFont = theme.minorFont,
      customTitle = title.ifBlank { "Bài thuyết trình mới" },
      customSubtitle = "Chạm đúp để nhập phụ đề hoặc tên tác giả",
    )
    return PptxDeckDocument(
      slideWidthEmu = w,
      slideHeightEmu = h,
      slides = listOf(slide1),
      theme = paletteFromVariant(theme, variant),
      themeId = theme.id,
      variantIndex = 0,
    )
  }

  fun createTemplateDeck(themeId: String, variantIndex: Int = 0): PptxDeckDocument {
    val theme = findTheme(themeId)
    val variant = theme.variants[variantIndex.coerceIn(0, theme.variants.lastIndex)]
    val w = EmuMetrics.DEFAULT_WIDTH_16_9_EMU
    val h = EmuMetrics.DEFAULT_HEIGHT_16_9_EMU
    val s1 = createSlideForLayout(1, PptxSlideLayoutPreset.TITLE_SLIDE, w, h, variant, theme.majorFont, theme.minorFont)
    val s2 = createSlideForLayout(2, PptxSlideLayoutPreset.TITLE_AND_CONTENT, w, h, variant, theme.majorFont, theme.minorFont)
    val s3 = createSlideForLayout(3, PptxSlideLayoutPreset.TWO_CONTENT, w, h, variant, theme.majorFont, theme.minorFont)
    return PptxDeckDocument(
      slideWidthEmu = w,
      slideHeightEmu = h,
      slides = listOf(s1, s2, s3),
      theme = paletteFromVariant(theme, variant),
      themeId = theme.id,
      variantIndex = variantIndex.coerceIn(0, theme.variants.lastIndex),
    )
  }

  fun paletteFromVariant(theme: PptxDesignTheme, variant: PptxThemeVariant): PptxThemePalette {
    val isDark = isDarkHex(variant.bgHex)
    return PptxThemePalette(
      schemeColors = mapOf(
        "dk1" to if (isDark) "#FFFFFF" else "#0F172A",
        "lt1" to variant.bgHex,
        "dk2" to variant.titleHex,
        "lt2" to variant.surfaceHex,
        "accent1" to variant.accentHex,
        "accent2" to variant.accent2Hex,
        "accent3" to "#64748B",
        "accent4" to "#F59E0B",
        "accent5" to "#0EA5E9",
        "accent6" to "#10B981",
        "hlink" to variant.accentHex,
        "folHlink" to variant.accent2Hex,
      ),
      majorFont = theme.majorFont,
      minorFont = theme.minorFont,
    )
  }

  fun backgroundFromVariant(variant: PptxThemeVariant): PptxBackground {
    return if (!variant.bgEndHex.isNullOrBlank()) {
      PptxBackground.Gradient(
        stops = listOf(
          PptxGradientStop(0f, variant.bgHex),
          PptxGradientStop(100f, variant.bgEndHex),
        ),
        angleDeg = 135f,
      )
    } else {
      PptxBackground.Solid(variant.bgHex)
    }
  }

  fun applyThemeToDeck(deck: PptxDeckDocument, themeId: String, variantIndex: Int): PptxDeckDocument {
    val theme = findTheme(themeId)
    val safeIdx = variantIndex.coerceIn(0, theme.variants.lastIndex)
    val variant = theme.variants[safeIdx]
    val newBg = backgroundFromVariant(variant)
    val newPalette = paletteFromVariant(theme, variant)

    val updatedSlides = deck.slides.map { slide ->
      val updatedElements = slide.elements.map { el ->
        when (el) {
          is PptxShapeElement -> {
            val isAccentBar = el.name.contains("accent", ignoreCase = true) ||
              (el.paragraphs.isEmpty() && el.fill is PptxFill.Solid && el.cyEmu < deck.slideHeightEmu / 10)
            val isTitleBox = el.name.contains("Tiêu đề", ignoreCase = true) ||
              el.paragraphs.firstOrNull()?.runs?.firstOrNull()?.fontSizePt?.let { it >= 28f } == true
            val updatedFill = when {
              isAccentBar -> PptxFill.Solid(variant.accentHex)
              el.fill is PptxFill.Solid && el.name.contains("Khung", ignoreCase = true) -> PptxFill.Solid(variant.surfaceHex)
              else -> el.fill
            }
            val updatedParas = el.paragraphs.map { p ->
              p.copy(
                runs = p.runs.map { run ->
                  val newFont = if (isTitleBox) theme.majorFont else theme.minorFont
                  val newColor = if (updatedFill is PptxFill.Solid && !isAccentBar) {
                    if (isDarkHex(updatedFill.hexColor)) "#FFFFFF" else variant.bodyHex
                  } else if (isTitleBox) {
                    variant.titleHex
                  } else {
                    variant.bodyHex
                  }
                  run.copy(colorHex = newColor, fontFamily = newFont)
                },
              )
            }
            el.copy(
              fill = updatedFill,
              paragraphs = updatedParas,
              chartData = el.chartData?.copy(seriesColorHex = variant.accentHex),
            )
          }
          else -> el
        }
      }
      slide.copy(background = newBg, elements = updatedElements)
    }

    return deck.copy(
      slides = updatedSlides,
      theme = newPalette,
      themeId = theme.id,
      variantIndex = safeIdx,
    )
  }

  fun createSlideForLayout(
    slideNumber: Int,
    layout: PptxSlideLayoutPreset,
    slideWidthEmu: Long,
    slideHeightEmu: Long,
    variant: PptxThemeVariant,
    majorFont: String = "Calibri",
    minorFont: String = "Calibri",
    customTitle: String? = null,
    customSubtitle: String? = null,
  ): PptxSlidePage {
    val w = slideWidthEmu.toDouble()
    val h = slideHeightEmu.toDouble()
    var nextId = slideNumber * 100 + 2

    fun textBox(
      name: String,
      xFrac: Double,
      yFrac: Double,
      wFrac: Double,
      hFrac: Double,
      paragraphs: List<PptxParagraph>,
      verticalAlign: String = "top",
      fill: PptxFill = PptxFill.None,
      strokeColor: String? = null,
      strokeWidth: Float = 0f,
      presetGeom: String = "rect",
    ): PptxShapeElement = PptxShapeElement(
      spid = (nextId++).toString(),
      name = name,
      xEmu = (w * xFrac).toLong(),
      yEmu = (h * yFrac).toLong(),
      cxEmu = (w * wFrac).toLong(),
      cyEmu = (h * hFrac).toLong(),
      presetGeom = presetGeom,
      fill = fill,
      strokeColorHex = strokeColor,
      strokeWidthPt = strokeWidth,
      paragraphs = paragraphs,
      verticalAlign = verticalAlign,
    )

    fun accentBar(xFrac: Double, yFrac: Double, wFrac: Double, hFrac: Double): PptxShapeElement = PptxShapeElement(
      spid = (nextId++).toString(),
      name = "Thanh nhấn Accent",
      xEmu = (w * xFrac).toLong(),
      yEmu = (h * yFrac).toLong(),
      cxEmu = (w * wFrac).toLong(),
      cyEmu = (h * hFrac).toLong(),
      presetGeom = "roundRect",
      cornerRadiusRatio = 0.45f,
      fill = PptxFill.Solid(variant.accentHex),
    )

    fun para(
      text: String,
      sizePt: Float,
      colorHex: String,
      bold: Boolean = false,
      align: String = "left",
      font: String = minorFont,
      bullet: String? = null,
    ): PptxParagraph = PptxParagraph(
      runs = listOf(
        PptxTextRun(
          text = text,
          fontSizePt = sizePt,
          isBold = bold,
          colorHex = colorHex,
          fontFamily = font,
        ),
      ),
      alignment = align,
      bulletChar = bullet,
      spaceAfterPt = 6f,
    )

    val elements: List<PptxElement> = when (layout) {
      PptxSlideLayoutPreset.TITLE_SLIDE -> listOf(
        accentBar(0.38, 0.25, 0.24, 0.014),
        textBox(
          name = "Tiêu đề chính",
          xFrac = 0.08, yFrac = 0.29, wFrac = 0.84, hFrac = 0.24,
          paragraphs = listOf(
            para(customTitle ?: "Tiêu đề bài thuyết trình", 44f, variant.titleHex, bold = true, align = "center", font = majorFont),
          ),
          verticalAlign = "middle",
        ),
        textBox(
          name = "Phụ đề",
          xFrac = 0.14, yFrac = 0.56, wFrac = 0.72, hFrac = 0.18,
          paragraphs = listOf(
            para(customSubtitle ?: "Chạm đúp để nhập phụ đề, ngày trình bày hoặc tên tác giả", 22f, variant.bodyHex, align = "center"),
          ),
          verticalAlign = "top",
        ),
      )

      PptxSlideLayoutPreset.TITLE_AND_CONTENT -> listOf(
        textBox(
          name = "Tiêu đề trang",
          xFrac = 0.06, yFrac = 0.06, wFrac = 0.88, hFrac = 0.14,
          paragraphs = listOf(para(customTitle ?: "Tiêu đề trang $slideNumber", 34f, variant.titleHex, bold = true, font = majorFont)),
          verticalAlign = "middle",
        ),
        accentBar(0.06, 0.21, 0.14, 0.01),
        textBox(
          name = "Nội dung chính",
          xFrac = 0.06, yFrac = 0.25, wFrac = 0.88, hFrac = 0.66,
          paragraphs = listOf(
            para("Ý chính thứ nhất — chạm đúp để chỉnh sửa", 22f, variant.bodyHex, bullet = "•"),
            para("Ý chính thứ hai với chi tiết minh họa rõ ràng", 22f, variant.bodyHex, bullet = "•"),
            para("Ý chính thứ ba và kết luận ngắn gọn", 22f, variant.bodyHex, bullet = "•"),
          ),
        ),
      )

      PptxSlideLayoutPreset.SECTION_HEADER -> listOf(
        accentBar(0.08, 0.36, 0.18, 0.016),
        textBox(
          name = "Tiêu đề phần",
          xFrac = 0.08, yFrac = 0.40, wFrac = 0.84, hFrac = 0.22,
          paragraphs = listOf(para(customTitle ?: "Phần $slideNumber: Tên chương mới", 40f, variant.titleHex, bold = true, font = majorFont)),
          verticalAlign = "middle",
        ),
        textBox(
          name = "Mô tả phần",
          xFrac = 0.08, yFrac = 0.63, wFrac = 0.78, hFrac = 0.16,
          paragraphs = listOf(para(customSubtitle ?: "Tóm tắt mục tiêu và nội dung chính của phần này", 20f, variant.bodyHex)),
        ),
      )

      PptxSlideLayoutPreset.TWO_CONTENT -> listOf(
        textBox(
          name = "Tiêu đề trang",
          xFrac = 0.06, yFrac = 0.06, wFrac = 0.88, hFrac = 0.14,
          paragraphs = listOf(para(customTitle ?: "Trình bày hai nội dung", 34f, variant.titleHex, bold = true, font = majorFont)),
          verticalAlign = "middle",
        ),
        textBox(
          name = "Khung nội dung trái",
          xFrac = 0.06, yFrac = 0.24, wFrac = 0.42, hFrac = 0.66,
          paragraphs = listOf(
            para("Nội dung cột trái 1", 20f, variant.bodyHex, bullet = "•"),
            para("Nội dung cột trái 2", 20f, variant.bodyHex, bullet = "•"),
          ),
          fill = PptxFill.Solid(variant.surfaceHex, 0.65f),
          strokeColor = variant.accentHex,
          strokeWidth = 0.75f,
          presetGeom = "roundRect",
        ),
        textBox(
          name = "Khung nội dung phải",
          xFrac = 0.52, yFrac = 0.24, wFrac = 0.42, hFrac = 0.66,
          paragraphs = listOf(
            para("Nội dung cột phải 1", 20f, variant.bodyHex, bullet = "•"),
            para("Nội dung cột phải 2", 20f, variant.bodyHex, bullet = "•"),
          ),
          fill = PptxFill.Solid(variant.surfaceHex, 0.65f),
          strokeColor = variant.accent2Hex,
          strokeWidth = 0.75f,
          presetGeom = "roundRect",
        ),
      )

      PptxSlideLayoutPreset.COMPARISON -> listOf(
        textBox(
          name = "Tiêu đề so sánh",
          xFrac = 0.06, yFrac = 0.05, wFrac = 0.88, hFrac = 0.13,
          paragraphs = listOf(para(customTitle ?: "So sánh hai phương án", 34f, variant.titleHex, bold = true, font = majorFont)),
          verticalAlign = "middle",
        ),
        textBox(
          name = "Nhãn cột A",
          xFrac = 0.06, yFrac = 0.21, wFrac = 0.42, hFrac = 0.10,
          paragraphs = listOf(para("Phương án A", 22f, "#FFFFFF", bold = true, align = "center", font = majorFont)),
          verticalAlign = "middle",
          fill = PptxFill.Solid(variant.accentHex),
          presetGeom = "roundRect",
        ),
        textBox(
          name = "Nhãn cột B",
          xFrac = 0.52, yFrac = 0.21, wFrac = 0.42, hFrac = 0.10,
          paragraphs = listOf(para("Phương án B", 22f, "#FFFFFF", bold = true, align = "center", font = majorFont)),
          verticalAlign = "middle",
          fill = PptxFill.Solid(variant.accent2Hex),
          presetGeom = "roundRect",
        ),
        textBox(
          name = "Khung so sánh A",
          xFrac = 0.06, yFrac = 0.34, wFrac = 0.42, hFrac = 0.56,
          paragraphs = listOf(
            para("Ưu điểm nổi bật của phương án A", 19f, variant.bodyHex, bullet = "•"),
            para("Chi phí và thời gian triển khai", 19f, variant.bodyHex, bullet = "•"),
          ),
          fill = PptxFill.Solid(variant.surfaceHex, 0.7f),
          presetGeom = "roundRect",
        ),
        textBox(
          name = "Khung so sánh B",
          xFrac = 0.52, yFrac = 0.34, wFrac = 0.42, hFrac = 0.56,
          paragraphs = listOf(
            para("Ưu điểm nổi bật của phương án B", 19f, variant.bodyHex, bullet = "•"),
            para("Khả năng mở rộng dài hạn", 19f, variant.bodyHex, bullet = "•"),
          ),
          fill = PptxFill.Solid(variant.surfaceHex, 0.7f),
          presetGeom = "roundRect",
        ),
      )

      PptxSlideLayoutPreset.TITLE_ONLY -> listOf(
        textBox(
          name = "Tiêu đề trang",
          xFrac = 0.06, yFrac = 0.06, wFrac = 0.88, hFrac = 0.14,
          paragraphs = listOf(para(customTitle ?: "Tiêu đề trang $slideNumber", 34f, variant.titleHex, bold = true, font = majorFont)),
          verticalAlign = "middle",
        ),
        accentBar(0.06, 0.21, 0.16, 0.01),
      )

      PptxSlideLayoutPreset.BLANK -> emptyList()
    }

    return PptxSlidePage(
      slideNumber = slideNumber,
      background = backgroundFromVariant(variant),
      elements = elements,
      layoutId = layout.id,
    )
  }

  /**
   * 100% offline SVG Chart Renderer supporting Column, Horizontal Bar, Line, and Pie charts.
   * Used identically by HTML Preview, Slideshow, and mirrored natively on Compose Editor Stage.
   */
  fun buildChartSvg(chart: PptxChartData, wPx: Double, hPx: Double): String {
    val w = wPx.coerceAtLeast(160.0)
    val h = hPx.coerceAtLeast(120.0)
    val cats = chart.categories.ifEmpty { listOf("A", "B", "C") }
    val vals = chart.values.ifEmpty { listOf(30f, 60f, 45f) }
    val count = minOf(cats.size, vals.size).coerceAtLeast(1)
    val maxVal = max(1f, vals.take(count).maxOrNull() ?: 100f)
    val palette = listOf(
      chart.seriesColorHex.ifBlank { "#2563EB" },
      "#EA580C", "#16A34A", "#7C3AED", "#0D9488", "#D97706", "#DB2777", "#0284C7",
    )
    val padL = 44.0
    val padR = 20.0
    val padT = 38.0
    val padB = 34.0
    val plotW = (w - padL - padR).coerceAtLeast(40.0)
    val plotH = (h - padT - padB).coerceAtLeast(40.0)

    val sb = StringBuilder()
    sb.append("""<svg class="shape-svg" viewBox="0 0 ${f(w)} ${f(h)}" preserveAspectRatio="none">""")
    sb.append("""<rect x="0" y="0" width="${f(w)}" height="${f(h)}" rx="8" fill="#FFFFFF" stroke="#CBD5E1" stroke-width="1.5"/>""")
    sb.append("""<text x="${f(w / 2.0)}" y="24" text-anchor="middle" font-size="16" font-weight="700" fill="#0F172A">${esc(chart.title)}</text>""")

    when (chart.chartType.lowercase()) {
      "bar" -> {
        val barSlot = plotH / count
        val barH = (barSlot * 0.58).coerceAtLeast(8.0)
        sb.append("""<line x1="${f(padL + 28)}" y1="${f(padT)}" x2="${f(padL + 28)}" y2="${f(padT + plotH)}" stroke="#94A3B8" stroke-width="1"/>""")
        val availW = (plotW - 36.0).coerceAtLeast(20.0)
        for (i in 0 until count) {
          val v = vals[i].coerceAtLeast(0f)
          val bw = (v / maxVal) * availW
          val y = padT + i * barSlot + (barSlot - barH) / 2.0
          val col = palette[i % palette.size]
          sb.append("""<rect x="${f(padL + 28)}" y="${f(y)}" width="${f(bw)}" height="${f(barH)}" rx="4" fill="$col"/>""")
          sb.append("""<text x="${f(padL + 22)}" y="${f(y + barH / 2.0 + 4)}" text-anchor="end" font-size="12" fill="#334155">${esc(cats[i].take(10))}</text>""")
          sb.append("""<text x="${f(padL + 34 + bw)}" y="${f(y + barH / 2.0 + 4)}" font-size="11" font-weight="700" fill="#0F172A">${fmtNum(v)}</text>""")
        }
      }

      "line" -> {
        for (g in 0..4) {
          val gy = padT + plotH * g / 4.0
          sb.append("""<line x1="${f(padL)}" y1="${f(gy)}" x2="${f(padL + plotW)}" y2="${f(gy)}" stroke="#E2E8F0" stroke-width="1"/>""")
        }
        val pts = (0 until count).map { i ->
          val x = if (count == 1) padL + plotW / 2.0 else padL + (plotW * i / (count - 1).toDouble())
          val y = padT + plotH - (vals[i].coerceAtLeast(0f) / maxVal) * plotH
          x to y
        }
        val polyPts = pts.joinToString(" ") { "${f(it.first)},${f(it.second)}" }
        sb.append("""<polyline points="$polyPts" fill="none" stroke="${palette[0]}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>""")
        pts.forEachIndexed { i, (px, py) ->
          sb.append("""<circle cx="${f(px)}" cy="${f(py)}" r="5" fill="#FFFFFF" stroke="${palette[0]}" stroke-width="2.5"/>""")
          sb.append("""<text x="${f(px)}" y="${f(py - 9)}" text-anchor="middle" font-size="11" font-weight="700" fill="#0F172A">${fmtNum(vals[i])}</text>""")
          sb.append("""<text x="${f(px)}" y="${f(padT + plotH + 18)}" text-anchor="middle" font-size="12" fill="#334155">${esc(cats[i].take(10))}</text>""")
        }
      }

      "pie" -> {
        val total = vals.take(count).sumOf { it.coerceAtLeast(0f).toDouble() }.coerceAtLeast(1.0)
        val cx = w * 0.38
        val cy = padT + plotH * 0.52
        val radius = (minOf(w * 0.30, plotH * 0.44)).coerceAtLeast(26.0)
        var startDeg = -90.0
        for (i in 0 until count) {
          val v = vals[i].coerceAtLeast(0f).toDouble()
          val sweep = (v / total) * 360.0
          val endDeg = startDeg + sweep
          val col = palette[i % palette.size]
          if (sweep >= 359.5) {
            sb.append("""<circle cx="${f(cx)}" cy="${f(cy)}" r="${f(radius)}" fill="$col"/>""")
          } else {
            val sr = Math.toRadians(startDeg)
            val er = Math.toRadians(endDeg)
            val x1 = cx + radius * cos(sr)
            val y1 = cy + radius * sin(sr)
            val x2 = cx + radius * cos(er)
            val y2 = cy + radius * sin(er)
            val large = if (sweep > 180.0) 1 else 0
            sb.append("""<path d="M ${f(cx)} ${f(cy)} L ${f(x1)} ${f(y1)} A ${f(radius)} ${f(radius)} 0 $large 1 ${f(x2)} ${f(y2)} Z" fill="$col" stroke="#FFFFFF" stroke-width="1.5"/>""")
          }
          val legX = w * 0.68
          val legY = padT + 14.0 + i * 24.0
          val pct = ((v / total) * 100.0).toInt()
          sb.append("""<rect x="${f(legX)}" y="${f(legY - 10)}" width="12" height="12" rx="3" fill="$col"/>""")
          sb.append("""<text x="${f(legX + 18)}" y="${f(legY)}" font-size="12" fill="#1E293B">${esc(cats[i].take(12))} ($pct%)</text>""")
          startDeg = endDeg
        }
      }

      else -> {
        // Column chart
        for (g in 0..4) {
          val gy = padT + plotH * g / 4.0
          sb.append("""<line x1="${f(padL)}" y1="${f(gy)}" x2="${f(padL + plotW)}" y2="${f(gy)}" stroke="#E2E8F0" stroke-width="1"/>""")
        }
        val slotW = plotW / count
        val barW = (slotW * 0.56).coerceAtLeast(10.0)
        for (i in 0 until count) {
          val v = vals[i].coerceAtLeast(0f)
          val bh = (v / maxVal) * plotH
          val x = padL + i * slotW + (slotW - barW) / 2.0
          val y = padT + plotH - bh
          val col = palette[i % palette.size]
          sb.append("""<rect x="${f(x)}" y="${f(y)}" width="${f(barW)}" height="${f(bh)}" rx="4" fill="$col"/>""")
          sb.append("""<text x="${f(x + barW / 2.0)}" y="${f(y - 6)}" text-anchor="middle" font-size="11" font-weight="700" fill="#0F172A">${fmtNum(v)}</text>""")
          sb.append("""<text x="${f(x + barW / 2.0)}" y="${f(padT + plotH + 18)}" text-anchor="middle" font-size="12" fill="#334155">${esc(cats[i].take(10))}</text>""")
        }
      }
    }
    sb.append("</svg>")
    return sb.toString()
  }

  fun isDarkHex(hex: String): Boolean {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return false
    val r = clean.substring(0, 2).toIntOrNull(16) ?: return false
    val g = clean.substring(2, 4).toIntOrNull(16) ?: return false
    val b = clean.substring(4, 6).toIntOrNull(16) ?: return false
    val lum = 0.299 * r + 0.587 * g + 0.114 * b
    return lum < 128.0
  }

  private fun f(v: Double): String = String.format(Locale.US, "%.1f", v)
  private fun fmtNum(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else String.format(Locale.US, "%.1f", v)
  private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
