package com.example.data.util

import androidx.annotation.Keep

@Keep
enum class TransitionGroup(val labelVi: String) {
  SUBTLE("Tinh tế"),
  EXCITING("Hấp dẫn"),
  DYNAMIC("Nội dung động"),
}

@Keep
data class TransitionOptionChoice(
  val labelVi: String,
  val dir: String = "",
  val orient: String = "",
  val inOut: String = "",
  val thruBlk: Boolean = false,
  val spokes: Int = 1,
  val morphOption: String = "",
  val overrideType: String? = null,
)

@Keep
data class TransitionPresetInfo(
  val type: String,
  val labelVi: String,
  val group: TransitionGroup,
  val defaultDurMs: Int = 700,
  val options: List<TransitionOptionChoice> = emptyList(),
  val iconGlyph: String = "✦",
  val aliasTypes: Set<String> = emptySet(),
)

@Keep
enum class AnimationGroup(val labelVi: String, val badgeHex: Long) {
  ENTRANCE("Xuất hiện", 0xFF16A34A),
  EMPHASIS("Nhấn mạnh", 0xFFD97706),
  EXIT("Biến mất", 0xFFDC2626),
  MOTION_PATH("Đường đi", 0xFF7C3AED),
}

@Keep
data class AnimationEffectOptionChoice(
  val id: String,
  val labelVi: String,
  val presetSubtype: Int? = null,
  val filterName: String? = null,
  val rotByDeg: Float? = null,
  val scaleByX: Float? = null,
  val scaleByY: Float? = null,
  val colorToHex: String? = null,
  val motionPath: String? = null,
  val autoRotatePath: Boolean? = null,
)

@Keep
data class AnimationPresetInfo(
  val id: String,
  val labelVi: String,
  val group: AnimationGroup,
  val presetClass: String,
  val presetId: Int,
  val presetSubtype: Int = 0,
  val filterName: String? = null,
  val defaultDurMs: Int = 550,
  val scaleByX: Float? = null,
  val scaleByY: Float? = null,
  val rotByDeg: Float? = null,
  val colorToHex: String? = null,
  val colorAttrName: String? = null,
  val motionPath: String? = null,
  val iterateType: String? = null,
  val isCustomPath: Boolean = false,
  val isNoneRemover: Boolean = false,
) {
  fun toAnimEffect(
    spid: String,
    triggerType: String = "click",
    delayMs: Int = 0,
  ): PptxAnimEffect = PptxAnimEffect(
    spid = spid,
    presetClass = presetClass,
    presetId = presetId,
    presetSubtype = presetSubtype,
    filterName = filterName,
    filterTransition = when (presetClass) {
      "entr" -> "in"
      "exit" -> "out"
      else -> null
    },
    triggerType = triggerType,
    durMs = defaultDurMs,
    delayMs = delayMs,
    iterateType = iterateType,
    iterateDelayPct = if (iterateType != null) 0.12f else 0f,
    scaleByX = scaleByX,
    scaleByY = scaleByY,
    rotByDeg = rotByDeg,
    colorToHex = colorToHex,
    colorAttrName = colorAttrName,
    motionPath = motionPath,
    motionOrigin = if (motionPath != null) "layout" else null,
  )
}

@Keep
data class TransitionSoundOption(
  val id: String,
  val labelVi: String,
)

/**
 * Complete PC-grade Vietnamese catalog of Microsoft PowerPoint Transitions (3 groups, all 48+ effects),
 * offline synthesized Transition Sounds, and Animations (4 color-coded groups + Custom Path + Dynamic Effect Options).
 */
@Keep
object PptxEffectsCatalog {

  private val DIR_4 = listOf(
    TransitionOptionChoice("Từ dưới", dir = "u"),
    TransitionOptionChoice("Từ trái", dir = "r"),
    TransitionOptionChoice("Từ phải", dir = "l"),
    TransitionOptionChoice("Từ trên", dir = "d"),
  )

  private val DIR_8 = DIR_4 + listOf(
    TransitionOptionChoice("Từ dưới-phải", dir = "lu"),
    TransitionOptionChoice("Từ dưới-trái", dir = "ru"),
    TransitionOptionChoice("Từ trên-phải", dir = "ld"),
    TransitionOptionChoice("Từ trên-trái", dir = "rd"),
  )

  private val SPLIT_4 = listOf(
    TransitionOptionChoice("Dọc mở ra", orient = "vert", inOut = "out"),
    TransitionOptionChoice("Dọc thu vào", orient = "vert", inOut = "in"),
    TransitionOptionChoice("Ngang mở ra", orient = "horz", inOut = "out"),
    TransitionOptionChoice("Ngang thu vào", orient = "horz", inOut = "in"),
  )

  private val ORIENT_2 = listOf(
    TransitionOptionChoice("Ngang", orient = "horz"),
    TransitionOptionChoice("Dọc", orient = "vert"),
  )

  private val IN_OUT_2 = listOf(
    TransitionOptionChoice("Mở ra", inOut = "out"),
    TransitionOptionChoice("Thu vào", inOut = "in"),
  )

  private val LR_2 = listOf(
    TransitionOptionChoice("Từ phải", dir = "l"),
    TransitionOptionChoice("Từ trái", dir = "r"),
  )

  private val SHAPE_OPTIONS = listOf(
    TransitionOptionChoice("Hình tròn (Mở ra)", inOut = "out", overrideType = "circle"),
    TransitionOptionChoice("Hình tròn (Thu vào)", inOut = "in", overrideType = "circle"),
    TransitionOptionChoice("Hình thoi (Mở ra)", inOut = "out", overrideType = "diamond"),
    TransitionOptionChoice("Hình thoi (Thu vào)", inOut = "in", overrideType = "diamond"),
    TransitionOptionChoice("Dấu cộng (Mở ra)", inOut = "out", overrideType = "plus"),
    TransitionOptionChoice("Dấu cộng (Thu vào)", inOut = "in", overrideType = "plus"),
  )

  private val PAGE_CURL_OPTIONS = listOf(
    TransitionOptionChoice("Trang đơn từ phải", dir = "l", overrideType = "pageCurlSingle"),
    TransitionOptionChoice("Trang đơn từ trái", dir = "r", overrideType = "pageCurlSingle"),
    TransitionOptionChoice("Trang đôi từ giữa", dir = "l", overrideType = "pageCurlDouble"),
  )

  val SOUND_PRESETS: List<TransitionSoundOption> = listOf(
    TransitionSoundOption("", "Không âm thanh"),
    TransitionSoundOption("applause", "Vỗ tay (Applause)"),
    TransitionSoundOption("arrow", "Mũi tên (Arrow)"),
    TransitionSoundOption("breeze", "Gió nhẹ (Breeze)"),
    TransitionSoundOption("camera", "Máy ảnh (Camera)"),
    TransitionSoundOption("cash", "Máy tính tiền (Cash Register)"),
    TransitionSoundOption("chime", "Chuông (Chime)"),
    TransitionSoundOption("click", "Nhấp chuột (Click)"),
    TransitionSoundOption("coin", "Đồng xu (Coin)"),
    TransitionSoundOption("drumroll", "Trống dồn (Drum Roll)"),
    TransitionSoundOption("explosion", "Tiếng nổ (Explosion)"),
    TransitionSoundOption("laser", "Tia Laser"),
    TransitionSoundOption("push", "Đẩy nhẹ (Push)"),
    TransitionSoundOption("typewriter", "Máy đánh chữ (Typewriter)"),
    TransitionSoundOption("whoosh", "Gió lướt (Whoosh)"),
    TransitionSoundOption("wind", "Gió mạnh (Wind)"),
  )

  val TRANSITIONS: List<TransitionPresetInfo> = listOf(
    // ===== GROUP 1: SUBTLE (TINH TẾ — 15 PC presets) =====
    TransitionPresetInfo("none", "Không có (None)", TransitionGroup.SUBTLE, 0, iconGlyph = "⊘"),
    TransitionPresetInfo(
      "cut", "Cắt (Cut)", TransitionGroup.SUBTLE, 250,
      listOf(
        TransitionOptionChoice("Cắt ngay", thruBlk = false),
        TransitionOptionChoice("Qua nền đen", thruBlk = true),
      ),
      iconGlyph = "✂",
    ),
    TransitionPresetInfo(
      "fade", "Mờ dần (Fade)", TransitionGroup.SUBTLE, 750,
      listOf(
        TransitionOptionChoice("Mượt mà", thruBlk = false),
        TransitionOptionChoice("Qua nền đen", thruBlk = true),
      ),
      iconGlyph = "◐",
    ),
    TransitionPresetInfo("push", "Đẩy (Push)", TransitionGroup.SUBTLE, 1000, DIR_4, iconGlyph = "⬆"),
    TransitionPresetInfo("wipe", "Lau (Wipe)", TransitionGroup.SUBTLE, 1000, DIR_8, iconGlyph = "▰"),
    TransitionPresetInfo("split", "Tách đôi (Split)", TransitionGroup.SUBTLE, 1000, SPLIT_4, iconGlyph = "⬌"),
    TransitionPresetInfo(
      "reveal", "Hé lộ (Reveal)", TransitionGroup.SUBTLE, 1250,
      listOf(
        TransitionOptionChoice("Mượt từ phải", dir = "l", thruBlk = false),
        TransitionOptionChoice("Mượt từ trái", dir = "r", thruBlk = false),
        TransitionOptionChoice("Qua nền đen (Phải)", dir = "l", thruBlk = true),
        TransitionOptionChoice("Qua nền đen (Trái)", dir = "r", thruBlk = true),
      ),
      iconGlyph = "◫",
    ),
    TransitionPresetInfo("randomBar", "Sọc ngẫu nhiên", TransitionGroup.SUBTLE, 1000, ORIENT_2, iconGlyph = "▤"),
    TransitionPresetInfo(
      "circle", "Hình dạng (Shape)", TransitionGroup.SUBTLE, 1000,
      SHAPE_OPTIONS,
      iconGlyph = "◈",
      aliasTypes = setOf("diamond", "plus"),
    ),
    TransitionPresetInfo("pull", "Mở phủ (Uncover)", TransitionGroup.SUBTLE, 1000, DIR_8, iconGlyph = "◰"),
    TransitionPresetInfo("cover", "Phủ lên (Cover)", TransitionGroup.SUBTLE, 1000, DIR_8, iconGlyph = "◳"),
    TransitionPresetInfo("flash", "Chớp sáng (Flash)", TransitionGroup.SUBTLE, 750, iconGlyph = "⚡"),
    TransitionPresetInfo("fallOver", "Đổ gập (Fall Over)", TransitionGroup.SUBTLE, 1500, LR_2, iconGlyph = "⤓"),
    TransitionPresetInfo("drape", "Kéo màn (Drape)", TransitionGroup.SUBTLE, 1500, LR_2, iconGlyph = "◨"),
    TransitionPresetInfo(
      "morph", "Biến hóa (Morph)", TransitionGroup.SUBTLE, 1500,
      listOf(
        TransitionOptionChoice("Theo đối tượng", morphOption = "byObject"),
        TransitionOptionChoice("Theo từ", morphOption = "byWord"),
        TransitionOptionChoice("Theo ký tự", morphOption = "byChar"),
      ),
      iconGlyph = "✦",
    ),

    // ===== GROUP 2: EXCITING (HẤP DẪN — 26 PC presets) =====
    TransitionPresetInfo("curtains", "Rèm sân khấu", TransitionGroup.EXCITING, 2000, iconGlyph = "◧"),
    TransitionPresetInfo("wind", "Gió thổi (Wind)", TransitionGroup.EXCITING, 1250, LR_2, iconGlyph = "≈"),
    TransitionPresetInfo("prestige", "Dải sáng (Prestige)", TransitionGroup.EXCITING, 1500, iconGlyph = "✧"),
    TransitionPresetInfo("fracture", "Vỡ mảnh (Fracture)", TransitionGroup.EXCITING, 1750, iconGlyph = "❖"),
    TransitionPresetInfo("crush", "Vò giấy (Crush)", TransitionGroup.EXCITING, 1500, iconGlyph = "✹"),
    TransitionPresetInfo("peelOff", "Bóc trang (Peel Off)", TransitionGroup.EXCITING, 1250, LR_2, iconGlyph = "◹"),
    TransitionPresetInfo(
      "pageCurlSingle", "Lật trang (Page Curl)", TransitionGroup.EXCITING, 1250,
      PAGE_CURL_OPTIONS,
      iconGlyph = "⤿",
      aliasTypes = setOf("pageCurlDouble"),
    ),
    TransitionPresetInfo("airplane", "Máy bay giấy", TransitionGroup.EXCITING, 1500, LR_2, iconGlyph = "✈"),
    TransitionPresetInfo("origami", "Hạc giấy Origami", TransitionGroup.EXCITING, 1750, LR_2, iconGlyph = "❖"),
    TransitionPresetInfo("dissolve", "Hòa tan (Dissolve)", TransitionGroup.EXCITING, 1000, iconGlyph = "▒"),
    TransitionPresetInfo("checker", "Bàn cờ (Checkerboard)", TransitionGroup.EXCITING, 1250, ORIENT_2, iconGlyph = "▦"),
    TransitionPresetInfo("blinds", "Cửa chớp (Blinds)", TransitionGroup.EXCITING, 1250, ORIENT_2, iconGlyph = "☰"),
    TransitionPresetInfo(
      "wheel", "Đồng hồ (Clock)", TransitionGroup.EXCITING, 1250,
      listOf(
        TransitionOptionChoice("1 kim đồng hồ", spokes = 1),
        TransitionOptionChoice("2 nan hoa", spokes = 2),
        TransitionOptionChoice("3 nan hoa", spokes = 3),
        TransitionOptionChoice("4 nan hoa", spokes = 4),
        TransitionOptionChoice("8 nan hoa", spokes = 8),
      ),
      iconGlyph = "◔",
    ),
    TransitionPresetInfo("ripple", "Gợn sóng (Ripple)", TransitionGroup.EXCITING, 1500, iconGlyph = "◎"),
    TransitionPresetInfo("honeycomb", "Tổ ong (Honeycomb)", TransitionGroup.EXCITING, 1750, iconGlyph = "⬡"),
    TransitionPresetInfo("glitter", "Lấp lánh (Glitter)", TransitionGroup.EXCITING, 1750, LR_2, iconGlyph = "✴"),
    TransitionPresetInfo("vortex", "Lốc xoáy (Vortex)", TransitionGroup.EXCITING, 1750, DIR_4, iconGlyph = "🌀"),
    TransitionPresetInfo("shred", "Cắt sợi (Shred)", TransitionGroup.EXCITING, 1500, ORIENT_2, iconGlyph = "▥"),
    TransitionPresetInfo("switch", "Đổi thẻ (Switch)", TransitionGroup.EXCITING, 1250, LR_2, iconGlyph = "⇄"),
    TransitionPresetInfo("flip", "Lật thẻ 3D (Flip)", TransitionGroup.EXCITING, 1250, LR_2, iconGlyph = "⟳"),
    TransitionPresetInfo("gallery", "Phòng tranh (Gallery)", TransitionGroup.EXCITING, 1250, LR_2, iconGlyph = "▭"),
    TransitionPresetInfo("cube", "Lập phương (Cube)", TransitionGroup.EXCITING, 1250, DIR_4, iconGlyph = " Cubes".trim().let { "❐" }),
    TransitionPresetInfo("doors", "Cánh cửa (Doors)", TransitionGroup.EXCITING, 1250, ORIENT_2, iconGlyph = "▯"),
    TransitionPresetInfo("box", "Hộp 3D (Box)", TransitionGroup.EXCITING, 1250, DIR_4, iconGlyph = "❏"),
    TransitionPresetInfo("comb", "Răng lược (Comb)", TransitionGroup.EXCITING, 1250, ORIENT_2, iconGlyph = "≡"),
    TransitionPresetInfo("zoom", "Thu phóng (Zoom)", TransitionGroup.EXCITING, 1000, IN_OUT_2, iconGlyph = "⊕"),

    // ===== GROUP 3: DYNAMIC CONTENT (NỘI DUNG ĐỘNG — 7 PC presets) =====
    TransitionPresetInfo("pan", "Trượt nền tĩnh (Pan)", TransitionGroup.DYNAMIC, 1000, DIR_4, iconGlyph = "⇔"),
    TransitionPresetInfo("ferris", "Đu quay (Ferris Wheel)", TransitionGroup.DYNAMIC, 1500, LR_2, iconGlyph = "☸"),
    TransitionPresetInfo("conveyor", "Băng chuyền (Conveyor)", TransitionGroup.DYNAMIC, 1250, LR_2, iconGlyph = "⇒"),
    TransitionPresetInfo("rotate", "Xoay nội dung (Rotate)", TransitionGroup.DYNAMIC, 1250, DIR_4, iconGlyph = "↻"),
    TransitionPresetInfo("window", "Cửa sổ (Window)", TransitionGroup.DYNAMIC, 1250, ORIENT_2, iconGlyph = "⊞"),
    TransitionPresetInfo("orbit", "Quỹ đạo 3D (Orbit)", TransitionGroup.DYNAMIC, 1500, DIR_4, iconGlyph = "◌"),
    TransitionPresetInfo("flythrough", "Bay xuyên (Fly Through)", TransitionGroup.DYNAMIC, 1500, IN_OUT_2, iconGlyph = "⤢"),
  )

  val ANIMATIONS: List<AnimationPresetInfo> = listOf(
    // ===== 1. ENTRANCE (XUẤT HIỆN — Xanh lá — 26 PC presets) =====
    AnimationPresetInfo("entr_none", "Không có (None)", AnimationGroup.ENTRANCE, "entr", 0, defaultDurMs = 0, isNoneRemover = true),
    AnimationPresetInfo("entr_appear", "Hiện ngay (Appear)", AnimationGroup.ENTRANCE, "entr", 1, defaultDurMs = 250),
    AnimationPresetInfo("entr_fade", "Mờ dần (Fade)", AnimationGroup.ENTRANCE, "entr", 10, filterName = "fade", defaultDurMs = 500),
    AnimationPresetInfo("entr_fly_in", "Bay vào (Fly In)", AnimationGroup.ENTRANCE, "entr", 2, 4, defaultDurMs = 500),
    AnimationPresetInfo("entr_float_in", "Trôi vào (Float In)", AnimationGroup.ENTRANCE, "entr", 42, 4, defaultDurMs = 1000),
    AnimationPresetInfo("entr_split", "Tách mở (Split)", AnimationGroup.ENTRANCE, "entr", 16, 16, filterName = "barn(inVertical)", defaultDurMs = 500),
    AnimationPresetInfo("entr_wipe", "Lau vào (Wipe)", AnimationGroup.ENTRANCE, "entr", 22, 4, filterName = "wipe(up)", defaultDurMs = 500),
    AnimationPresetInfo("entr_shape", "Hình dạng (Shape)", AnimationGroup.ENTRANCE, "entr", 6, 16, filterName = "circle(in)", defaultDurMs = 500),
    AnimationPresetInfo("entr_wheel", "Bánh xe (Wheel)", AnimationGroup.ENTRANCE, "entr", 21, 4, filterName = "wheel(4)", defaultDurMs = 1000),
    AnimationPresetInfo("entr_random_bars", "Sọc ngẫu nhiên", AnimationGroup.ENTRANCE, "entr", 14, 10, filterName = "randombar(horizontal)", defaultDurMs = 500),
    AnimationPresetInfo("entr_grow_turn", "Phóng & Xoay", AnimationGroup.ENTRANCE, "entr", 31, defaultDurMs = 750),
    AnimationPresetInfo("entr_zoom", "Phóng to (Zoom)", AnimationGroup.ENTRANCE, "entr", 23, 16, defaultDurMs = 500),
    AnimationPresetInfo("entr_swivel", "Xoay trục (Swivel)", AnimationGroup.ENTRANCE, "entr", 18, defaultDurMs = 1000),
    AnimationPresetInfo("entr_bounce", "Nảy vào (Bounce)", AnimationGroup.ENTRANCE, "entr", 26, defaultDurMs = 1500),
    AnimationPresetInfo("entr_blinds", "Cửa chớp (Blinds)", AnimationGroup.ENTRANCE, "entr", 3, 10, filterName = "blinds(horizontal)", defaultDurMs = 500),
    AnimationPresetInfo("entr_checker", "Bàn cờ (Checkerboard)", AnimationGroup.ENTRANCE, "entr", 5, 10, filterName = "checkerboard(across)", defaultDurMs = 750),
    AnimationPresetInfo("entr_dissolve", "Hòa tan (Dissolve In)", AnimationGroup.ENTRANCE, "entr", 9, filterName = "dissolve", defaultDurMs = 500),
    AnimationPresetInfo("entr_peek", "Ló dạng (Peek In)", AnimationGroup.ENTRANCE, "entr", 12, 4, defaultDurMs = 500),
    AnimationPresetInfo("entr_strips", "Dải chéo (Strips)", AnimationGroup.ENTRANCE, "entr", 17, 6, filterName = "strips(downRight)", defaultDurMs = 750),
    AnimationPresetInfo("entr_wedge", "Quạt mở (Wedge)", AnimationGroup.ENTRANCE, "entr", 19, filterName = "wedge", defaultDurMs = 750),
    AnimationPresetInfo("entr_expand", "Giãn rộng (Expand)", AnimationGroup.ENTRANCE, "entr", 55, defaultDurMs = 750),
    AnimationPresetInfo("entr_spiral", "Xoắn ốc (Spiral In)", AnimationGroup.ENTRANCE, "entr", 15, defaultDurMs = 1000),
    AnimationPresetInfo("entr_pinwheel", "Chong chóng (Pinwheel)", AnimationGroup.ENTRANCE, "entr", 39, defaultDurMs = 1000),
    AnimationPresetInfo("entr_whip", "Quất nhanh (Whip)", AnimationGroup.ENTRANCE, "entr", 49, defaultDurMs = 500),
    AnimationPresetInfo("entr_drop", "Rơi xuống (Drop)", AnimationGroup.ENTRANCE, "entr", 37, defaultDurMs = 1000, iterateType = "lt"),
    AnimationPresetInfo("entr_light_speed", "Tốc độ ánh sáng", AnimationGroup.ENTRANCE, "entr", 38, defaultDurMs = 750),

    // ===== 2. EMPHASIS (NHẤN MẠNH — Vàng — 17 PC presets) =====
    AnimationPresetInfo("emph_pulse", "Nhịp đập (Pulse)", AnimationGroup.EMPHASIS, "emph", 26, defaultDurMs = 500),
    AnimationPresetInfo("emph_color_pulse", "Nháy màu (Color Pulse)", AnimationGroup.EMPHASIS, "emph", 27, defaultDurMs = 750, colorToHex = "#F59E0B"),
    AnimationPresetInfo("emph_teeter", "Lắc lư (Teeter)", AnimationGroup.EMPHASIS, "emph", 33, defaultDurMs = 1000),
    AnimationPresetInfo("emph_spin", "Xoay (Spin)", AnimationGroup.EMPHASIS, "emph", 8, defaultDurMs = 1000, rotByDeg = 360f),
    AnimationPresetInfo("emph_grow_shrink", "Phóng/Thu (Grow/Shrink)", AnimationGroup.EMPHASIS, "emph", 6, defaultDurMs = 750, scaleByX = 1.5f, scaleByY = 1.5f),
    AnimationPresetInfo("emph_desaturate", "Khử màu (Desaturate)", AnimationGroup.EMPHASIS, "emph", 28, defaultDurMs = 750),
    AnimationPresetInfo("emph_darken", "Làm tối (Darken)", AnimationGroup.EMPHASIS, "emph", 29, defaultDurMs = 750),
    AnimationPresetInfo("emph_lighten", "Làm sáng (Lighten)", AnimationGroup.EMPHASIS, "emph", 30, defaultDurMs = 750),
    AnimationPresetInfo("emph_transparency", "Trong suốt (Transparency)", AnimationGroup.EMPHASIS, "emph", 9, defaultDurMs = 750),
    AnimationPresetInfo("emph_object_color", "Màu đối tượng (Object Color)", AnimationGroup.EMPHASIS, "emph", 20, defaultDurMs = 750, colorToHex = "#2563EB", colorAttrName = "object"),
    AnimationPresetInfo("emph_fill_color", "Đổi màu nền (Fill Color)", AnimationGroup.EMPHASIS, "emph", 3, defaultDurMs = 750, colorToHex = "#F97316", colorAttrName = "fillcolor"),
    AnimationPresetInfo("emph_font_color", "Đổi màu chữ (Font Color)", AnimationGroup.EMPHASIS, "emph", 19, defaultDurMs = 750, colorToHex = "#DC2626", colorAttrName = "style.color"),
    AnimationPresetInfo("emph_underline", "Gạch chân (Underline)", AnimationGroup.EMPHASIS, "emph", 35, defaultDurMs = 500),
    AnimationPresetInfo("emph_bold_flash", "Chớp in đậm (Bold Flash)", AnimationGroup.EMPHASIS, "emph", 14, defaultDurMs = 750),
    AnimationPresetInfo("emph_wave", "Làn sóng chữ (Wave)", AnimationGroup.EMPHASIS, "emph", 36, defaultDurMs = 1000, iterateType = "lt"),
    AnimationPresetInfo("emph_blink", "Nhấp nháy (Blink)", AnimationGroup.EMPHASIS, "emph", 13, defaultDurMs = 750),
    AnimationPresetInfo("emph_shimmer", "Lung linh (Shimmer)", AnimationGroup.EMPHASIS, "emph", 23, defaultDurMs = 1000, iterateType = "lt"),

    // ===== 3. EXIT (BIẾN MẤT — Đỏ — 20 PC presets) =====
    AnimationPresetInfo("exit_disappear", "Ẩn ngay (Disappear)", AnimationGroup.EXIT, "exit", 1, defaultDurMs = 250),
    AnimationPresetInfo("exit_fade", "Mờ biến mất (Fade Out)", AnimationGroup.EXIT, "exit", 10, filterName = "fade", defaultDurMs = 500),
    AnimationPresetInfo("exit_fly_out", "Bay ra (Fly Out)", AnimationGroup.EXIT, "exit", 2, 4, defaultDurMs = 500),
    AnimationPresetInfo("exit_float_out", "Trôi đi (Float Out)", AnimationGroup.EXIT, "exit", 42, 4, defaultDurMs = 1000),
    AnimationPresetInfo("exit_split", "Tách ẩn (Split Out)", AnimationGroup.EXIT, "exit", 16, 16, filterName = "barn(outVertical)", defaultDurMs = 500),
    AnimationPresetInfo("exit_wipe", "Lau đi (Wipe Out)", AnimationGroup.EXIT, "exit", 22, 4, filterName = "wipe(up)", defaultDurMs = 500),
    AnimationPresetInfo("exit_shape", "Hình dạng (Shape Out)", AnimationGroup.EXIT, "exit", 6, 16, filterName = "circle(out)", defaultDurMs = 500),
    AnimationPresetInfo("exit_wheel", "Bánh xe ra (Wheel Out)", AnimationGroup.EXIT, "exit", 21, 4, filterName = "wheel(4)", defaultDurMs = 1000),
    AnimationPresetInfo("exit_random_bars", "Sọc biến mất", AnimationGroup.EXIT, "exit", 14, 10, filterName = "randombar(horizontal)", defaultDurMs = 500),
    AnimationPresetInfo("exit_shrink_turn", "Thu & Xoay (Shrink & Turn)", AnimationGroup.EXIT, "exit", 31, defaultDurMs = 750),
    AnimationPresetInfo("exit_zoom", "Thu nhỏ (Zoom Out)", AnimationGroup.EXIT, "exit", 23, 16, defaultDurMs = 500),
    AnimationPresetInfo("exit_swivel", "Xoay trục ra (Swivel Out)", AnimationGroup.EXIT, "exit", 18, defaultDurMs = 1000),
    AnimationPresetInfo("exit_bounce", "Nảy ra (Bounce Out)", AnimationGroup.EXIT, "exit", 26, defaultDurMs = 1500),
    AnimationPresetInfo("exit_blinds", "Cửa chớp ra (Blinds Out)", AnimationGroup.EXIT, "exit", 3, 10, filterName = "blinds(horizontal)", defaultDurMs = 500),
    AnimationPresetInfo("exit_dissolve", "Hòa tan ra (Dissolve Out)", AnimationGroup.EXIT, "exit", 9, filterName = "dissolve", defaultDurMs = 500),
    AnimationPresetInfo("exit_peek", "Lùi ẩn (Peek Out)", AnimationGroup.EXIT, "exit", 12, 4, defaultDurMs = 500),
    AnimationPresetInfo("exit_collapse", "Thu gọn (Collapse)", AnimationGroup.EXIT, "exit", 55, defaultDurMs = 750),
    AnimationPresetInfo("exit_sink_down", "Chìm xuống (Sink Down)", AnimationGroup.EXIT, "exit", 41, defaultDurMs = 750),
    AnimationPresetInfo("exit_pinwheel", "Chong chóng ra", AnimationGroup.EXIT, "exit", 39, defaultDurMs = 1000),
    AnimationPresetInfo("exit_light_speed", "Tốc độ ánh sáng ra", AnimationGroup.EXIT, "exit", 38, defaultDurMs = 750),

    // ===== 4. MOTION PATHS (ĐƯỜNG CHUYỂN ĐỘNG — Tím) =====
    AnimationPresetInfo("path_lines", "Đường thẳng (Lines)", AnimationGroup.MOTION_PATH, "path", 1, defaultDurMs = 1500, motionPath = "M 0 0 L 0 0.25 E"),
    AnimationPresetInfo("path_arcs", "Đường cung (Arcs)", AnimationGroup.MOTION_PATH, "path", 2, defaultDurMs = 1500, motionPath = "M 0 0 C 0.08 0.22 0.22 0.22 0.30 0 E"),
    AnimationPresetInfo("path_turns", "Rẽ góc (Turns)", AnimationGroup.MOTION_PATH, "path", 3, defaultDurMs = 1500, motionPath = "M 0 0 C 0 0.18 0.08 0.24 0.28 0.24 E"),
    AnimationPresetInfo("path_circle", "Vòng tròn (Circle)", AnimationGroup.MOTION_PATH, "path", 4, defaultDurMs = 2000, motionPath = "M 0 0 C 0.12 0 0.16 0.12 0.16 0.18 C 0.16 0.26 0.08 0.32 0 0.32 C -0.10 0.32 -0.16 0.24 -0.16 0.16 C -0.16 0.06 -0.08 0 0 0 Z E"),
    AnimationPresetInfo("path_square", "Hình vuông (Square)", AnimationGroup.MOTION_PATH, "path", 5, defaultDurMs = 2000, motionPath = "M 0 0 L 0.22 0 L 0.22 0.22 L 0 0.22 Z E"),
    AnimationPresetInfo("path_loop", "Vòng lặp (Loop)", AnimationGroup.MOTION_PATH, "path", 6, defaultDurMs = 2250, motionPath = "M 0 0 C 0.14 -0.14 0.24 0.14 0.12 0.18 C 0 0.22 -0.14 -0.14 -0.24 0.08 C -0.30 0.20 -0.10 0.12 0 0 Z E"),
    AnimationPresetInfo("path_star", "Ngôi sao (Star)", AnimationGroup.MOTION_PATH, "path", 7, defaultDurMs = 2500, motionPath = "M 0 0 L 0.08 0.22 L -0.12 0.08 L 0.12 0.08 L -0.08 0.22 Z E"),
    AnimationPresetInfo("path_custom", "Tự vẽ (Custom Path)", AnimationGroup.MOTION_PATH, "path", 99, defaultDurMs = 2000, motionPath = "M 0 0 L 0.25 0.12 E", isCustomPath = true),
  )

  /**
   * Returns dynamic PC Effect Options for the given animation effect (8 fly directions,
   * Spin rotations, Grow/Shrink scales, Color targets, Split/Wipe/Shape/Motion Path options).
   */
  fun animationEffectOptionsFor(fx: PptxAnimEffect): List<AnimationEffectOptionChoice> {
    if (fx.presetClass == "path") {
      return when (fx.presetId) {
        1 -> listOf(
          AnimationEffectOptionChoice("p_down", "Xuống dưới", motionPath = "M 0 0 L 0 0.25 E"),
          AnimationEffectOptionChoice("p_up", "Lên trên", motionPath = "M 0 0 L 0 -0.25 E"),
          AnimationEffectOptionChoice("p_right", "Sang phải", motionPath = "M 0 0 L 0.28 0 E"),
          AnimationEffectOptionChoice("p_left", "Sang trái", motionPath = "M 0 0 L -0.28 0 E"),
          AnimationEffectOptionChoice("p_diag_dr", "Chéo xuống-phải", motionPath = "M 0 0 L 0.24 0.22 E"),
          AnimationEffectOptionChoice("p_diag_ur", "Chéo lên-phải", motionPath = "M 0 0 L 0.24 -0.22 E"),
        )
        2 -> listOf(
          AnimationEffectOptionChoice("arc_down", "Cung xuống", motionPath = "M 0 0 C 0.08 0.22 0.22 0.22 0.30 0 E"),
          AnimationEffectOptionChoice("arc_up", "Cung lên", motionPath = "M 0 0 C 0.08 -0.22 0.22 -0.22 0.30 0 E"),
          AnimationEffectOptionChoice("arc_left", "Cung trái", motionPath = "M 0 0 C -0.08 0.22 -0.22 0.22 -0.30 0 E"),
        )
        3 -> listOf(
          AnimationEffectOptionChoice("turn_dr", "Xuống rồi rẽ phải", motionPath = "M 0 0 C 0 0.18 0.08 0.24 0.28 0.24 E"),
          AnimationEffectOptionChoice("turn_dl", "Xuống rồi rẽ trái", motionPath = "M 0 0 C 0 0.18 -0.08 0.24 -0.28 0.24 E"),
          AnimationEffectOptionChoice("turn_ur", "Lên rồi rẽ phải", motionPath = "M 0 0 C 0 -0.18 0.08 -0.24 0.28 -0.24 E"),
        )
        else -> listOf(
          AnimationEffectOptionChoice("rot_off", "Giữ nguyên hướng", autoRotatePath = false),
          AnimationEffectOptionChoice("rot_on", "Tự xoay theo đường", autoRotatePath = true),
        )
      }
    }

    if (fx.presetClass == "emph") {
      return when (fx.presetId) {
        8 -> listOf(
          AnimationEffectOptionChoice("spin_90", "1/4 vòng (90°)", rotByDeg = 90f),
          AnimationEffectOptionChoice("spin_180", "Nửa vòng (180°)", rotByDeg = 180f),
          AnimationEffectOptionChoice("spin_360", "1 vòng (360°)", rotByDeg = 360f),
          AnimationEffectOptionChoice("spin_720", "2 vòng (720°)", rotByDeg = 720f),
          AnimationEffectOptionChoice("spin_ccw_180", "Ngược -180°", rotByDeg = -180f),
          AnimationEffectOptionChoice("spin_ccw_360", "Ngược -360°", rotByDeg = -360f),
        )
        6 -> listOf(
          AnimationEffectOptionChoice("gs_50", "Thu nhỏ 50%", scaleByX = 0.5f, scaleByY = 0.5f),
          AnimationEffectOptionChoice("gs_75", "Thu nhỏ 75%", scaleByX = 0.75f, scaleByY = 0.75f),
          AnimationEffectOptionChoice("gs_125", "Phóng 125%", scaleByX = 1.25f, scaleByY = 1.25f),
          AnimationEffectOptionChoice("gs_150", "Phóng 150%", scaleByX = 1.5f, scaleByY = 1.5f),
          AnimationEffectOptionChoice("gs_200", "Phóng 200%", scaleByX = 2.0f, scaleByY = 2.0f),
        )
        3, 19, 20, 27 -> listOf(
          AnimationEffectOptionChoice("clr_orange", "Cam nổi bật", colorToHex = "#F97316"),
          AnimationEffectOptionChoice("clr_red", "Đỏ rực", colorToHex = "#DC2626"),
          AnimationEffectOptionChoice("clr_blue", "Xanh dương", colorToHex = "#2563EB"),
          AnimationEffectOptionChoice("clr_green", "Xanh lá", colorToHex = "#16A34A"),
          AnimationEffectOptionChoice("clr_amber", "Vàng sáng", colorToHex = "#F59E0B"),
          AnimationEffectOptionChoice("clr_purple", "Tím đậm", colorToHex = "#7C3AED"),
        )
        else -> emptyList()
      }
    }

    // Entrance & Exit options
    return when (fx.presetId) {
      2 -> listOf( // Fly In / Fly Out: 8 PC directions
        AnimationEffectOptionChoice("dir_b", "Từ dưới", presetSubtype = 4),
        AnimationEffectOptionChoice("dir_bl", "Dưới-trái", presetSubtype = 12),
        AnimationEffectOptionChoice("dir_l", "Từ trái", presetSubtype = 8),
        AnimationEffectOptionChoice("dir_tl", "Trên-trái", presetSubtype = 9),
        AnimationEffectOptionChoice("dir_t", "Từ trên", presetSubtype = 1),
        AnimationEffectOptionChoice("dir_tr", "Trên-phải", presetSubtype = 3),
        AnimationEffectOptionChoice("dir_r", "Từ phải", presetSubtype = 2),
        AnimationEffectOptionChoice("dir_br", "Dưới-phải", presetSubtype = 6),
      )
      42, 41 -> listOf(
        AnimationEffectOptionChoice("flt_up", "Trôi lên", presetSubtype = 4),
        AnimationEffectOptionChoice("flt_down", "Trôi xuống", presetSubtype = 1),
      )
      22 -> listOf(
        AnimationEffectOptionChoice("wp_up", "Từ dưới lên", presetSubtype = 4, filterName = "wipe(up)"),
        AnimationEffectOptionChoice("wp_right", "Từ trái sang", presetSubtype = 8, filterName = "wipe(right)"),
        AnimationEffectOptionChoice("wp_left", "Từ phải sang", presetSubtype = 2, filterName = "wipe(left)"),
        AnimationEffectOptionChoice("wp_down", "Từ trên xuống", presetSubtype = 1, filterName = "wipe(down)"),
      )
      12 -> listOf(
        AnimationEffectOptionChoice("pk_b", "Từ dưới", presetSubtype = 4),
        AnimationEffectOptionChoice("pk_l", "Từ trái", presetSubtype = 8),
        AnimationEffectOptionChoice("pk_r", "Từ phải", presetSubtype = 2),
        AnimationEffectOptionChoice("pk_t", "Từ trên", presetSubtype = 1),
      )
      16 -> listOf(
        AnimationEffectOptionChoice("sp_ho", "Ngang mở ra", presetSubtype = 26, filterName = "barn(outHorizontal)"),
        AnimationEffectOptionChoice("sp_hi", "Ngang thu vào", presetSubtype = 10, filterName = "barn(inHorizontal)"),
        AnimationEffectOptionChoice("sp_vo", "Dọc mở ra", presetSubtype = 32, filterName = "barn(outVertical)"),
        AnimationEffectOptionChoice("sp_vi", "Dọc thu vào", presetSubtype = 16, filterName = "barn(inVertical)"),
      )
      6, 8, 13 -> listOf(
        AnimationEffectOptionChoice("sh_cir", "Hình tròn", presetSubtype = 16, filterName = "circle(in)"),
        AnimationEffectOptionChoice("sh_dia", "Hình thoi", presetSubtype = 16, filterName = "diamond(in)"),
        AnimationEffectOptionChoice("sh_plu", "Dấu cộng", presetSubtype = 16, filterName = "plus(in)"),
      )
      21 -> listOf(
        AnimationEffectOptionChoice("wh_1", "1 nan hoa", presetSubtype = 1, filterName = "wheel(1)"),
        AnimationEffectOptionChoice("wh_2", "2 nan hoa", presetSubtype = 2, filterName = "wheel(2)"),
        AnimationEffectOptionChoice("wh_4", "4 nan hoa", presetSubtype = 4, filterName = "wheel(4)"),
        AnimationEffectOptionChoice("wh_8", "8 nan hoa", presetSubtype = 8, filterName = "wheel(8)"),
      )
      3, 5, 14 -> listOf(
        AnimationEffectOptionChoice("or_h", "Ngang", presetSubtype = 10, filterName = if (fx.presetId == 3) "blinds(horizontal)" else if (fx.presetId == 5) "checkerboard(across)" else "randombar(horizontal)"),
        AnimationEffectOptionChoice("or_v", "Dọc", presetSubtype = 5, filterName = if (fx.presetId == 3) "blinds(vertical)" else if (fx.presetId == 5) "checkerboard(down)" else "randombar(vertical)"),
      )
      else -> emptyList()
    }
  }

  fun findTransition(type: String): TransitionPresetInfo {
    return TRANSITIONS.firstOrNull {
      it.type.equals(type, ignoreCase = true) ||
        it.aliasTypes.any { a -> a.equals(type, ignoreCase = true) }
    } ?: TRANSITIONS.first()
  }

  fun labelForTransition(type: String): String = when (type.lowercase()) {
    "diamond" -> "Hình dạng (Thoi)"
    "plus" -> "Hình dạng (Cộng)"
    "pagecurldouble" -> "Lật trang đôi"
    else -> findTransition(type).labelVi
  }

  fun labelForSound(soundPreset: String?, soundMediaFileName: String?): String {
    if (!soundMediaFileName.isNullOrBlank()) {
      return "Tệp: ${soundMediaFileName.take(14)}"
    }
    val key = soundPreset.orEmpty()
    return SOUND_PRESETS.firstOrNull { it.id.equals(key, ignoreCase = true) }?.labelVi ?: "Không âm thanh"
  }

  fun groupForEffect(fx: PptxAnimEffect): AnimationGroup = when (fx.presetClass) {
    "emph" -> AnimationGroup.EMPHASIS
    "exit" -> AnimationGroup.EXIT
    "path" -> AnimationGroup.MOTION_PATH
    else -> AnimationGroup.ENTRANCE
  }

  fun labelForEffect(fx: PptxAnimEffect): String {
    if (fx.presetClass == "mediacall") {
      return when (fx.mediaAction) {
        "pause" -> "Tạm dừng Media"
        "stop" -> "Dừng Media"
        else -> "Phát Media"
      }
    }
    if (fx.presetClass == "path") {
      if (fx.presetId == 99) return "Đường tự vẽ (Custom)"
      return ANIMATIONS.firstOrNull { it.presetClass == "path" && (it.presetId == fx.presetId || it.motionPath == fx.motionPath) }?.labelVi
        ?: "Đường chuyển động"
    }
    val exact = ANIMATIONS.firstOrNull {
      !it.isNoneRemover &&
        it.presetClass == fx.presetClass &&
        it.presetId == fx.presetId
    }
    if (exact != null) return exact.labelVi
    return when (fx.presetClass) {
      "entr" -> "Xuất hiện (#${fx.presetId})"
      "emph" -> "Nhấn mạnh (#${fx.presetId})"
      "exit" -> "Biến mất (#${fx.presetId})"
      else -> "Hoạt họa (#${fx.presetId})"
    }
  }

  fun objectDisplayName(el: PptxElement): String {
    if (el is PptxShapeElement) {
      val snippet = el.paragraphs.firstOrNull { p -> p.runs.any { it.text.isNotBlank() } }
        ?.runs?.joinToString("") { it.text }?.trim().orEmpty()
      if (snippet.isNotBlank()) return snippet.take(28)
    }
    if (el.name.isNotBlank()) return el.name.take(28)
    return when (el) {
      is PptxImageElement -> if (el.mediaKind == "video") "Video #${el.spid}" else "Hình ảnh #${el.spid}"
      is PptxTableElement -> "Bảng biểu #${el.spid}"
      is PptxShapeElement -> "Khối #${el.spid}"
    }
  }
}
