package com.example.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.example.R
import java.util.concurrent.ConcurrentHashMap

enum class FontCategory(val labelVi: String) {
  ALL("Tất cả"),
  SANS("Không chân (Sans)"),
  SERIF("Có chân (Serif)"),
  MONO("Cố định (Mono)"),
  DISPLAY("Tiêu đề (Display)"),
  HANDWRITING("Viết tay"),
}

data class OfficeFontSpec(
  val key: String,
  val displayName: String,
  val category: FontCategory,
  @FontRes val resId: Int,
)

/**
 * Registry of 110 bundled local `.ttf` fonts installed in `res/font/`.
 * Fonts are instantiated into [FontFamily] lazily and cached in memory so
 * opening the 100+ font picker or rendering documents remains smooth.
 */
object OfficeFontRegistry {
  val allFonts: List<OfficeFontSpec> = listOf(
    // Featured Office standard fonts
    OfficeFontSpec("times_new_roman", "Times New Roman", FontCategory.SERIF, R.font.tinos),
    // Sans-serif fonts (45)
    OfficeFontSpec("roboto", "Roboto", FontCategory.SANS, R.font.roboto),
    OfficeFontSpec("open_sans", "Open Sans", FontCategory.SANS, R.font.open_sans),
    OfficeFontSpec("inter", "Inter", FontCategory.SANS, R.font.inter),
    OfficeFontSpec("plus_jakarta_sans", "Plus Jakarta Sans", FontCategory.SANS, R.font.plus_jakarta_sans),
    OfficeFontSpec("be_vietnam_pro", "Be Vietnam Pro", FontCategory.SANS, R.font.be_vietnam_pro),
    OfficeFontSpec("lato", "Lato", FontCategory.SANS, R.font.lato),
    OfficeFontSpec("montserrat", "Montserrat", FontCategory.SANS, R.font.montserrat),
    OfficeFontSpec("poppins", "Poppins", FontCategory.SANS, R.font.poppins),
    OfficeFontSpec("noto_sans", "Noto Sans", FontCategory.SANS, R.font.noto_sans),
    OfficeFontSpec("nunito", "Nunito", FontCategory.SANS, R.font.nunito),
    OfficeFontSpec("raleway", "Raleway", FontCategory.SANS, R.font.raleway),
    OfficeFontSpec("ubuntu", "Ubuntu", FontCategory.SANS, R.font.ubuntu),
    OfficeFontSpec("rubik", "Rubik", FontCategory.SANS, R.font.rubik),
    OfficeFontSpec("work_sans", "Work Sans", FontCategory.SANS, R.font.work_sans),
    OfficeFontSpec("dm_sans", "DM Sans", FontCategory.SANS, R.font.dm_sans),
    OfficeFontSpec("manrope", "Manrope", FontCategory.SANS, R.font.manrope),
    OfficeFontSpec("outfit", "Outfit", FontCategory.SANS, R.font.outfit),
    OfficeFontSpec("barlow", "Barlow", FontCategory.SANS, R.font.barlow),
    OfficeFontSpec("mulish", "Mulish", FontCategory.SANS, R.font.mulish),
    OfficeFontSpec("quicksand", "Quicksand", FontCategory.SANS, R.font.quicksand),
    OfficeFontSpec("karla", "Karla", FontCategory.SANS, R.font.karla),
    OfficeFontSpec("josefin_sans", "Josefin Sans", FontCategory.SANS, R.font.josefin_sans),
    OfficeFontSpec("pt_sans", "PT Sans", FontCategory.SANS, R.font.pt_sans),
    OfficeFontSpec("fira_sans", "Fira Sans", FontCategory.SANS, R.font.fira_sans),
    OfficeFontSpec("cabin", "Cabin", FontCategory.SANS, R.font.cabin),
    OfficeFontSpec("oxygen", "Oxygen", FontCategory.SANS, R.font.oxygen),
    OfficeFontSpec("titillium_web", "Titillium Web", FontCategory.SANS, R.font.titillium_web),
    OfficeFontSpec("dosis", "Dosis", FontCategory.SANS, R.font.dosis),
    OfficeFontSpec("asap", "Asap", FontCategory.SANS, R.font.asap),
    OfficeFontSpec("heebo", "Heebo", FontCategory.SANS, R.font.heebo),
    OfficeFontSpec("varela_round", "Varela Round", FontCategory.SANS, R.font.varela_round),
    OfficeFontSpec("exo_2", "Exo 2", FontCategory.SANS, R.font.exo_2),
    OfficeFontSpec("maven_pro", "Maven Pro", FontCategory.SANS, R.font.maven_pro),
    OfficeFontSpec("prompt", "Prompt", FontCategory.SANS, R.font.prompt),
    OfficeFontSpec("kanit", "Kanit", FontCategory.SANS, R.font.kanit),
    OfficeFontSpec("sarabun", "Sarabun", FontCategory.SANS, R.font.sarabun),
    OfficeFontSpec("lexend", "Lexend", FontCategory.SANS, R.font.lexend),
    OfficeFontSpec("figtree", "Figtree", FontCategory.SANS, R.font.figtree),
    OfficeFontSpec("space_grotesk", "Space Grotesk", FontCategory.SANS, R.font.space_grotesk),
    OfficeFontSpec("overpass", "Overpass", FontCategory.SANS, R.font.overpass),
    OfficeFontSpec("catamaran", "Catamaran", FontCategory.SANS, R.font.catamaran),
    OfficeFontSpec("signika", "Signika", FontCategory.SANS, R.font.signika),
    OfficeFontSpec("hind", "Hind", FontCategory.SANS, R.font.hind),
    OfficeFontSpec("questrial", "Questrial", FontCategory.SANS, R.font.questrial),
    OfficeFontSpec("yantramanav", "Yantramanav", FontCategory.SANS, R.font.yantramanav),
    OfficeFontSpec("cairo", "Cairo", FontCategory.SANS, R.font.cairo),
    OfficeFontSpec("jost", "Jost", FontCategory.SANS, R.font.jost),
    OfficeFontSpec("urbanist", "Urbanist", FontCategory.SANS, R.font.urbanist),
    OfficeFontSpec("sora", "Sora", FontCategory.SANS, R.font.sora),
    OfficeFontSpec("readex_pro", "Readex Pro", FontCategory.SANS, R.font.readex_pro),
    OfficeFontSpec("ibm_plex_sans", "IBM Plex Sans", FontCategory.SANS, R.font.ibm_plex_sans),

    // Serif fonts (24)
    OfficeFontSpec("merriweather", "Merriweather", FontCategory.SERIF, R.font.merriweather),
    OfficeFontSpec("playfair_display", "Playfair Display", FontCategory.SERIF, R.font.playfair_display),
    OfficeFontSpec("lora", "Lora", FontCategory.SERIF, R.font.lora),
    OfficeFontSpec("pt_serif", "PT Serif", FontCategory.SERIF, R.font.pt_serif),
    OfficeFontSpec("noto_serif", "Noto Serif", FontCategory.SERIF, R.font.noto_serif),
    OfficeFontSpec("eb_garamond", "EB Garamond", FontCategory.SERIF, R.font.eb_garamond),
    OfficeFontSpec("libre_baskerville", "Libre Baskerville", FontCategory.SERIF, R.font.libre_baskerville),
    OfficeFontSpec("crimson_text", "Crimson Text", FontCategory.SERIF, R.font.crimson_text),
    OfficeFontSpec("bitter", "Bitter", FontCategory.SERIF, R.font.bitter),
    OfficeFontSpec("vollkorn", "Vollkorn", FontCategory.SERIF, R.font.vollkorn),
    OfficeFontSpec("cormorant_garamond", "Cormorant Garamond", FontCategory.SERIF, R.font.cormorant_garamond),
    OfficeFontSpec("arvo", "Arvo", FontCategory.SERIF, R.font.arvo),
    OfficeFontSpec("roboto_slab", "Roboto Slab", FontCategory.SERIF, R.font.roboto_slab),
    OfficeFontSpec("zilla_slab", "Zilla Slab", FontCategory.SERIF, R.font.zilla_slab),
    OfficeFontSpec("spectral", "Spectral", FontCategory.SERIF, R.font.spectral),
    OfficeFontSpec("domine", "Domine", FontCategory.SERIF, R.font.domine),
    OfficeFontSpec("cardo", "Cardo", FontCategory.SERIF, R.font.cardo),
    OfficeFontSpec("alegreya", "Alegreya", FontCategory.SERIF, R.font.alegreya),
    OfficeFontSpec("ibm_plex_serif", "IBM Plex Serif", FontCategory.SERIF, R.font.ibm_plex_serif),
    OfficeFontSpec("bree_serif", "Bree Serif", FontCategory.SERIF, R.font.bree_serif),
    OfficeFontSpec("crete_round", "Crete Round", FontCategory.SERIF, R.font.crete_round),
    OfficeFontSpec("noticia_text", "Noticia Text", FontCategory.SERIF, R.font.noticia_text),
    OfficeFontSpec("rokkitt", "Rokkitt", FontCategory.SERIF, R.font.rokkitt),

    // Display fonts (11)
    OfficeFontSpec("cinzel", "Cinzel", FontCategory.DISPLAY, R.font.cinzel),
    OfficeFontSpec("abril_fatface", "Abril Fatface", FontCategory.DISPLAY, R.font.abril_fatface),
    OfficeFontSpec("alfa_slab_one", "Alfa Slab One", FontCategory.DISPLAY, R.font.alfa_slab_one),
    OfficeFontSpec("oswald", "Oswald", FontCategory.DISPLAY, R.font.oswald),
    OfficeFontSpec("bebas_neue", "Bebas Neue", FontCategory.DISPLAY, R.font.bebas_neue),
    OfficeFontSpec("anton", "Anton", FontCategory.DISPLAY, R.font.anton),
    OfficeFontSpec("archivo_black", "Archivo Black", FontCategory.DISPLAY, R.font.archivo_black),
    OfficeFontSpec("righteous", "Righteous", FontCategory.DISPLAY, R.font.righteous),
    OfficeFontSpec("comfortaa", "Comfortaa", FontCategory.DISPLAY, R.font.comfortaa),
    OfficeFontSpec("fredoka", "Fredoka", FontCategory.DISPLAY, R.font.fredoka),
    OfficeFontSpec("lobster", "Lobster", FontCategory.DISPLAY, R.font.lobster),
    OfficeFontSpec("bangers", "Bangers", FontCategory.DISPLAY, R.font.bangers),

    // Handwriting / Script fonts (12)
    OfficeFontSpec("pacifico", "Pacifico", FontCategory.HANDWRITING, R.font.pacifico),
    OfficeFontSpec("dancing_script", "Dancing Script", FontCategory.HANDWRITING, R.font.dancing_script),
    OfficeFontSpec("caveat", "Caveat", FontCategory.HANDWRITING, R.font.caveat),
    OfficeFontSpec("satisfy", "Satisfy", FontCategory.HANDWRITING, R.font.satisfy),
    OfficeFontSpec("great_vibes", "Great Vibes", FontCategory.HANDWRITING, R.font.great_vibes),
    OfficeFontSpec("permanent_marker", "Permanent Marker", FontCategory.HANDWRITING, R.font.permanent_marker),
    OfficeFontSpec("indie_flower", "Indie Flower", FontCategory.HANDWRITING, R.font.indie_flower),
    OfficeFontSpec("shadows_into_light", "Shadows Into Light", FontCategory.HANDWRITING, R.font.shadows_into_light),
    OfficeFontSpec("amatic_sc", "Amatic SC", FontCategory.HANDWRITING, R.font.amatic_sc),
    OfficeFontSpec("kaushan_script", "Kaushan Script", FontCategory.HANDWRITING, R.font.kaushan_script),
    OfficeFontSpec("sacramento", "Sacramento", FontCategory.HANDWRITING, R.font.sacramento),
    OfficeFontSpec("yellowtail", "Yellowtail", FontCategory.HANDWRITING, R.font.yellowtail),
    OfficeFontSpec("courgette", "Courgette", FontCategory.HANDWRITING, R.font.courgette),

    // Monospace fonts (10)
    OfficeFontSpec("roboto_mono", "Roboto Mono", FontCategory.MONO, R.font.roboto_mono),
    OfficeFontSpec("jetbrains_mono", "JetBrains Mono", FontCategory.MONO, R.font.jetbrains_mono),
    OfficeFontSpec("fira_code", "Fira Code", FontCategory.MONO, R.font.fira_code),
    OfficeFontSpec("space_mono", "Space Mono", FontCategory.MONO, R.font.space_mono),
    OfficeFontSpec("ibm_plex_mono", "IBM Plex Mono", FontCategory.MONO, R.font.ibm_plex_mono),
    OfficeFontSpec("inconsolata", "Inconsolata", FontCategory.MONO, R.font.inconsolata),
    OfficeFontSpec("ubuntu_mono", "Ubuntu Mono", FontCategory.MONO, R.font.ubuntu_mono),
    OfficeFontSpec("courier_prime", "Courier Prime", FontCategory.MONO, R.font.courier_prime),
    OfficeFontSpec("overpass_mono", "Overpass Mono", FontCategory.MONO, R.font.overpass_mono),
    OfficeFontSpec("cousine", "Cousine", FontCategory.MONO, R.font.cousine),
  )

  private val byNormalizedLookup: Map<String, OfficeFontSpec> by lazy {
    buildMap {
      allFonts.forEach { spec ->
        put(spec.key.lowercase(), spec)
        put(spec.displayName.lowercase(), spec)
      }
      // Common Office / DOCX font aliases
      findSpec("roboto")?.let {
        put("sans", it)
        put("sans-serif", it)
        put("calibri", it)
        put("arial", it)
        put("helvetica", it)
        put("segoe ui", it)
      }
      findSpec("times_new_roman")?.let {
        put("serif", it)
        put("tinos", it)
        put("tinos (times)", it)
        put("times new roman", it)
        put("times", it)
        put("georgia", it)
        put("cambria", it)
      }
      findSpec("courier_prime")?.let {
        put("mono", it)
        put("monospace", it)
        put("courier new", it)
        put("consolas", it)
      }
    }
  }

  private val familyCache = ConcurrentHashMap<String, FontFamily>()

  private fun findSpec(key: String): OfficeFontSpec? =
    allFonts.firstOrNull { it.key.equals(key, ignoreCase = true) }

  fun findFontSpec(fontNameOrKey: String?): OfficeFontSpec? {
    val clean = fontNameOrKey?.trim()?.lowercase().orEmpty()
    if (clean.isEmpty()) return findSpec("roboto")
    return byNormalizedLookup[clean] ?: findSpec(clean.replace(" ", "_"))
  }

  fun displayLabel(fontNameOrKey: String?): String {
    val clean = fontNameOrKey?.trim().orEmpty()
    if (clean.isEmpty() || clean.equals("Sans", ignoreCase = true)) return "Roboto"
    if (clean.equals("Serif", ignoreCase = true)) return "Times New Roman"
    if (clean.equals("Mono", ignoreCase = true)) return "Courier Prime"
    return findFontSpec(clean)?.displayName ?: clean
  }

  fun fontFamilyForSpec(spec: OfficeFontSpec): FontFamily =
    familyCache.getOrPut(spec.key) {
      FontFamily(Font(spec.resId))
    }

  fun resolveFontFamily(fontNameOrKey: String?): FontFamily {
    val clean = fontNameOrKey?.trim().orEmpty()
    if (clean.equals("Serif", ignoreCase = true)) {
      val notoSerif = findSpec("noto_serif")
      return if (notoSerif != null) fontFamilyForSpec(notoSerif) else FontFamily.Serif
    }
    if (clean.equals("Mono", ignoreCase = true)) {
      val cp = findSpec("courier_prime")
      return if (cp != null) fontFamilyForSpec(cp) else FontFamily.Monospace
    }
    val spec = findFontSpec(clean) ?: return FontFamily.SansSerif
    return fontFamilyForSpec(spec)
  }
}
