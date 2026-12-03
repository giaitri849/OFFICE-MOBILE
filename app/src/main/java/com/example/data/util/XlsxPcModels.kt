package com.example.data.util

import androidx.annotation.Keep
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-Kotlin OOXML Excel (.xlsx) data models for read-only PC-layout rendering.
 * Zero Apache POI or java.awt.* dependencies.
 */
@Keep
data class XlsxBorderEdge(
  val style: String = "thin", // thin, medium, thick, dashed, dotted, double
  val colorHex: String = "#D1D5DB",
)

@Keep
data class XlsxCellStyle(
  val fontFamily: String? = null,
  val fontSizePt: Float = 11f,
  val isBold: Boolean = false,
  val isItalic: Boolean = false,
  val isUnderline: Boolean = false,
  val isStrike: Boolean = false,
  val textColorHex: String = "#111827",
  val fillColorHex: String? = null,
  val horizontalAlign: String? = null, // left, center, right, justify
  val verticalAlign: String = "bottom", // top, middle, bottom
  val wrapText: Boolean = false,
  val borderTop: XlsxBorderEdge? = null,
  val borderRight: XlsxBorderEdge? = null,
  val borderBottom: XlsxBorderEdge? = null,
  val borderLeft: XlsxBorderEdge? = null,
  val numFmtId: Int = 0,
  val formatCode: String? = null,
  val indentLevel: Int = 0,
)

@Keep
data class XlsxCell(
  val row: Int, // 0-based
  val col: Int, // 0-based
  val address: String, // e.g. "C12"
  val displayText: String,
  val formula: String? = null, // e.g. "=SUM(C2:C11)"
  val rawValue: String = "",
  val isNumeric: Boolean = false,
  val styleIndex: Int = 0,
  val isForceText: Boolean = false,
)

@Keep
data class XlsxMergeRegion(
  val startRow: Int,
  val startCol: Int,
  val endRow: Int,
  val endCol: Int,
) {
  val rowSpan: Int get() = (endRow - startRow + 1).coerceAtLeast(1)
  val colSpan: Int get() = (endCol - startCol + 1).coerceAtLeast(1)
}

@Keep
enum class XlsxConditionalOperator(val labelVi: String) {
  GREATER_THAN("Lớn hơn (>)"),
  LESS_THAN("Nhỏ hơn (<)"),
  EQUAL("Bằng (=)"),
  CONTAINS_TEXT("Chứa chữ"),
  DUPLICATE_VALUES("Tô màu giá trị trùng lặp"),
}

@Keep
data class XlsxConditionalFormatRule(
  val minRow: Int,
  val minCol: Int,
  val maxRow: Int,
  val maxCol: Int,
  val operator: XlsxConditionalOperator,
  val thresholdText: String = "",
  val fillColorHex: String = "#FEF08A",
  val textColorHex: String = "#991B1B",
)

@Keep
data class XlsxQuickRangeStats(
  val nonEmptyCount: Int,
  val numericCount: Int,
  val sumFormatted: String?,
  val avgFormatted: String?,
  val minFormatted: String?,
  val maxFormatted: String?,
)

@Keep
data class XlsxWorksheet(
  val name: String,
  val sheetIndex: Int,
  val rowCount: Int,
  val colCount: Int,
  val frozenRows: Int = 0,
  val frozenCols: Int = 0,
  val colWidthsPx: Map<Int, Int> = emptyMap(), // 0-based col -> width in px
  val rowHeightsPx: Map<Int, Int> = emptyMap(), // 0-based row -> height in px
  val hiddenRows: Set<Int> = emptySet(),
  val hiddenCols: Set<Int> = emptySet(),
  val merges: List<XlsxMergeRegion> = emptyList(),
  val cellsByRow: Map<Int, Map<Int, XlsxCell>> = emptyMap(), // 0-based row -> (0-based col -> cell)
  val defaultColWidthPx: Int = 64,
  val defaultRowHeightPx: Int = 24,
  val xmlEntryPath: String? = null,
  val tabColorHex: String? = null,
  val autoFilterRow: Int? = null,
  val activeColumnFilters: Map<Int, Set<String>> = emptyMap(),
  val cellNotes: Map<String, String> = emptyMap(), // Cell address e.g. "B3" -> Note text
  val conditionalRules: List<XlsxConditionalFormatRule> = emptyList(),
)

@Keep
data class XlsxWorkbookDocument(
  val title: String,
  val sheets: List<XlsxWorksheet>,
  val styles: List<XlsxCellStyle>,
  val isDate1904: Boolean = false,
  val originalStyleCount: Int = styles.size,
)

@Keep
sealed interface XlsxParseResult {
  data class Success(val workbook: XlsxWorkbookDocument) : XlsxParseResult
  data class LegacyXls(val message: String) : XlsxParseResult
  data class InvalidOrHtml(val message: String, val looksLikeHtml: Boolean) : XlsxParseResult
  data class Error(val message: String) : XlsxParseResult
}

/**
 * Exact BigDecimal-based Excel Number, Date (1900 & 1904 pure-calendar systems), Time,
 * Percentage, Currency, and Thousand-Separator formatter.
 * - Preserves exact digits on General format without float rounding or 1.23E+11 scientific drift.
 * - Never loses precision on large integers or multi-decimal financial figures.
 */
object XlsxNumberFormatter {
  private val builtInFormats: Map<Int, String> = mapOf(
    0 to "General",
    1 to "0",
    2 to "0.00",
    3 to "#,##0",
    4 to "#,##0.00",
    5 to "#,##0;(#,##0)",
    6 to "#,##0;(#,##0)",
    7 to "#,##0.00;(#,##0.00)",
    8 to "#,##0.00;(#,##0.00)",
    9 to "0%",
    10 to "0.00%",
    11 to "0.00E+00",
    14 to "dd/MM/yyyy",
    15 to "d-mmm-yy",
    16 to "d-mmm",
    17 to "mmm-yy",
    18 to "h:mm AM/PM",
    19 to "h:mm:ss AM/PM",
    20 to "HH:mm",
    21 to "HH:mm:ss",
    22 to "dd/MM/yyyy HH:mm",
    37 to "#,##0 ;(#,##0)",
    38 to "#,##0 ;(#,##0)",
    39 to "#,##0.00;(#,##0.00)",
    40 to "#,##0.00;(#,##0.00)",
    44 to "#,##0.00",
    45 to "mm:ss",
    46 to "[h]:mm:ss",
    47 to "mm:ss.0",
    48 to "##0.0E+0",
    49 to "@",
  )

  private val HUNDRED = BigDecimal("100")
  private val SECONDS_PER_DAY = BigDecimal("86400")

  fun parseExactBigDecimalOrNull(raw: String): BigDecimal? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return runCatching { BigDecimal(trimmed) }.getOrNull()
  }

  fun formatNumericCell(
    raw: String,
    numFmtId: Int,
    customFormatCode: String?,
    isDate1904: Boolean = false,
  ): String {
    val bd = parseExactBigDecimalOrNull(raw) ?: return raw

    val rawCode = customFormatCode?.takeIf { it.isNotBlank() }
      ?: builtInFormats[numFmtId]
      ?: "General"

    // Excel format codes can have up to 4 sections: positive;negative;zero;text
    val sections = splitFormatSections(rawCode)
    val sign = bd.signum()
    val chosenSection = when {
      sign > 0 -> sections.getOrElse(0) { rawCode }
      sign < 0 -> sections.getOrElse(1) { sections.getOrElse(0) { rawCode } }
      else -> sections.getOrElse(2) { sections.getOrElse(0) { rawCode } }
    }
    val useAbsForNegative = sign < 0 && sections.size >= 2

    val cleaned = stripColorAndLocaleTokens(chosenSection)
    if (cleaned.equals("General", ignoreCase = true) || cleaned == "@" || cleaned.isBlank()) {
      return formatGeneralNumber(bd)
    }

    // 1. Date / Time detection (standard numFmtIds 14..22, 45..47, or format containing y/d/m/h/s)
    if (isDateOrTimeFormat(numFmtId, cleaned)) {
      return formatExcelSerialDateTime(bd, cleaned, isDate1904)
    }

    // 2. Explicit scientific notation format only when format code explicitly asks for E+/E-
    val unquotedLower = cleaned.replace(Regex("\"[^\"]*\""), "").lowercase(Locale.US)
    if (unquotedLower.contains("e+") || unquotedLower.contains("e-")) {
      val decimals = countDecimalPlaces(cleaned)
      val sciPattern = if (decimals > 0) "0.${"0".repeat(decimals)}E00" else "0E00"
      return formatWithPattern(if (useAbsForNegative) bd.abs() else bd, sciPattern)
    }

    // 3. Percentage formatting (e.g., 0%, 0.0%, 0.00%)
    if (cleaned.contains('%')) {
      val decimals = countDecimalPlaces(cleaned)
      val pctValue = (if (useAbsForNegative) bd.abs() else bd).multiply(HUNDRED)
      val pattern = buildDecimalPattern(decimals, useGrouping = cleaned.contains(','))
      val formatted = formatWithPattern(pctValue, pattern)
      return applyNegativeParensIfNeeded(
        formatted = "$formatted%",
        section = cleaned,
        isNegative = sign < 0 && useAbsForNegative,
      )
    }

    // 4. Number / Currency / Thousand-separator formatting (#,##0, #,##0.00, 0.0, ₫, $, etc.)
    val numericVal = if (useAbsForNegative) bd.abs() else bd
    val hasGrouping = cleaned.contains(',') && !cleaned.endsWith(',')
    val decimals = countDecimalPlaces(cleaned)
    val currencyPrefix = extractCurrencyPrefix(chosenSection)
    val currencySuffix = extractCurrencySuffix(chosenSection)
    val pattern = buildDecimalPattern(decimals, useGrouping = hasGrouping)
    val formattedCore = formatWithPattern(numericVal, pattern)
    val withCurrency = "$currencyPrefix$formattedCore$currencySuffix"
    return applyNegativeParensIfNeeded(
      formatted = withCurrency,
      section = cleaned,
      isNegative = sign < 0 && useAbsForNegative,
    )
  }

  fun isDateOrTimeFormat(numFmtId: Int, cleanedFormat: String): Boolean {
    if (numFmtId in 14..22 || numFmtId in 45..47) return true
    val unquoted = cleanedFormat.replace(Regex("\"[^\"]*\""), "").replace(Regex("\\\\."), "")
    val lower = unquoted.lowercase(Locale.US)
    if (lower.contains("e+") || lower.contains("e-") || lower.contains("%")) return false
    val hasDateToken = lower.contains("yy") || lower.contains("dd") ||
      (lower.contains("d") && (lower.contains("m") || lower.contains("y")))
    val hasTimeToken = lower.contains("h:m") || lower.contains("hh:") ||
      lower.contains(":mm") || lower.contains(":ss") || lower.contains("am/pm")
    return hasDateToken || hasTimeToken
  }

  /**
   * Pure UTC calendar conversion from Excel serial number (1900 leap-year-bug aware and 1904).
   * Immune to device timezone offsets.
   */
  fun formatExcelSerialDateTime(
    serial: BigDecimal,
    formatCode: String,
    isDate1904: Boolean = false,
  ): String {
    val unquoted = formatCode.replace(Regex("\"[^\"]*\""), "").replace(Regex("\\\\."), "")
    val lower = unquoted.lowercase(Locale.US)

    val wholeDaysBd = serial.setScale(0, RoundingMode.FLOOR)
    val wholeDays = wholeDaysBd.toInt()
    val fracDay = serial.subtract(wholeDaysBd)
      .coerceAtLeast(BigDecimal.ZERO)
      .coerceAtMost(BigDecimal("0.99999999"))
    val totalSeconds = fracDay.multiply(SECONDS_PER_DAY)
      .setScale(0, RoundingMode.HALF_UP)
      .toInt()

    // Special Excel 1900 leap-year bug date: serial 60 is literally 29/02/1900 in Excel
    val day: Int
    val month: Int
    val year: Int
    val hour24: Int
    val minute: Int
    val second: Int

    if (!isDate1904 && wholeDays == 60) {
      year = 1900
      month = 2
      day = 29
      val clampedSec = totalSeconds.coerceIn(0, 86399)
      hour24 = clampedSec / 3600
      minute = (clampedSec % 3600) / 60
      second = clampedSec % 60
    } else {
      val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
        clear()
        if (isDate1904) {
          set(1904, Calendar.JANUARY, 1, 0, 0, 0)
        } else {
          // 1900 system: serial 1 = 1900-01-01; for serial >= 60 base is 1899-12-30; for serial < 60 base is 1899-12-31
          if (wholeDays >= 60) {
            set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
          } else {
            set(1899, Calendar.DECEMBER, 31, 0, 0, 0)
          }
        }
        add(Calendar.DAY_OF_YEAR, wholeDays)
        add(Calendar.SECOND, totalSeconds)
      }
      day = cal.get(Calendar.DAY_OF_MONTH)
      month = cal.get(Calendar.MONTH) + 1
      year = cal.get(Calendar.YEAR)
      hour24 = cal.get(Calendar.HOUR_OF_DAY)
      minute = cal.get(Calendar.MINUTE)
      second = cal.get(Calendar.SECOND)
    }

    val hasDate = lower.contains("y") || lower.contains("d") ||
      (lower.contains("m") && !lower.contains("h") && !lower.contains(":"))
    val hasTime = lower.contains("h") || lower.contains(":mm") || lower.contains(":ss") || lower.contains("am/pm")

    val dd = "%02d".format(Locale.US, day)
    val mm = "%02d".format(Locale.US, month)
    val yyyy = "%04d".format(Locale.US, year)
    val hh = "%02d".format(Locale.US, hour24)
    val min = "%02d".format(Locale.US, minute)
    val ss = "%02d".format(Locale.US, second)

    val datePart = when {
      !hasDate -> ""
      lower.startsWith("yyyy") -> {
        val sep = if (lower.contains('-')) "-" else "/"
        "$yyyy$sep$mm$sep$dd"
      }
      lower.contains("mm/dd") || lower.contains("m/d/y") -> "$mm/$dd/$yyyy"
      lower.contains("d-m") || lower.contains("dd-mm") -> "$dd-$mm-$yyyy"
      else -> "$dd/$mm/$yyyy"
    }

    val timePart = when {
      !hasTime -> ""
      lower.contains("am/pm") -> {
        val amPm = if (hour24 < 12) "AM" else "PM"
        val h12 = when {
          hour24 == 0 -> 12
          hour24 > 12 -> hour24 - 12
          else -> hour24
        }
        if (lower.contains("s")) "$h12:$min:$ss $amPm" else "$h12:$min $amPm"
      }
      lower.contains("s") -> "$hh:$min:$ss"
      else -> "$hh:$min"
    }

    return when {
      datePart.isNotEmpty() && timePart.isNotEmpty() -> "$datePart $timePart"
      datePart.isNotEmpty() -> datePart
      timePart.isNotEmpty() -> timePart
      else -> "$dd/$mm/$yyyy"
    }
  }

  /**
   * Preserves exact BigDecimal plain representation without scientific notation (no 1.23E+11)
   * and without truncating/rounding decimal digits on General cells.
   */
  fun formatGeneralNumber(value: BigDecimal): String {
    if (value.compareTo(BigDecimal.ZERO) == 0) return "0"
    val plain = value.stripTrailingZeros().toPlainString()
    return if (plain == "-0") "0" else plain
  }

  private fun splitFormatSections(code: String): List<String> {
    val result = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    for (ch in code) {
      if (ch == '"') {
        inQuotes = !inQuotes
        cur.append(ch)
      } else if (ch == ';' && !inQuotes) {
        result.add(cur.toString())
        cur.setLength(0)
      } else {
        cur.append(ch)
      }
    }
    result.add(cur.toString())
    return result
  }

  private fun stripColorAndLocaleTokens(section: String): String {
    return section
      .replace(Regex("\\[[^\\]]*]"), "")
      .replace("_)", "")
      .replace("_(", "")
      .replace(Regex("_."), "")
      .replace(Regex("\\*."), "")
      .trim()
  }

  private fun countDecimalPlaces(cleaned: String): Int {
    val dotIdx = cleaned.indexOf('.')
    if (dotIdx < 0) return 0
    var count = 0
    for (i in (dotIdx + 1) until cleaned.length) {
      val ch = cleaned[i]
      if (ch == '0' || ch == '#' || ch == '?') {
        count++
      } else if (count > 0) {
        break
      }
    }
    return count.coerceIn(0, 12)
  }

  private fun buildDecimalPattern(decimals: Int, useGrouping: Boolean): String {
    val intPart = if (useGrouping) "#,##0" else "0"
    return if (decimals > 0) "$intPart.${"0".repeat(decimals)}" else intPart
  }

  private fun formatWithPattern(value: BigDecimal, pattern: String): String {
    val symbols = DecimalFormatSymbols(Locale.US)
    val df = DecimalFormat(pattern, symbols).apply {
      roundingMode = RoundingMode.HALF_UP
    }
    return df.format(value)
  }

  private fun extractCurrencyPrefix(section: String): String {
    val localeCurrency = Regex("\\[\\$([^-\\]]+)").find(section)?.groupValues?.getOrNull(1)
    if (!localeCurrency.isNullOrBlank() && section.indexOf("[$") < section.indexOfAny(charArrayOf('#', '0'))) {
      return localeCurrency
    }
    val beforeDigits = section.substringBefore('#').substringBefore('0')
    return when {
      beforeDigits.contains("$") -> "$"
      beforeDigits.contains("€") -> "€"
      beforeDigits.contains("£") -> "£"
      beforeDigits.contains("¥") -> "¥"
      beforeDigits.contains("₫") -> "₫"
      else -> ""
    }
  }

  private fun extractCurrencySuffix(section: String): String {
    val localeCurrency = Regex("\\[\\$([^-\\]]+)").find(section)?.groupValues?.getOrNull(1)
    val firstDigit = section.indexOfAny(charArrayOf('#', '0'))
    if (!localeCurrency.isNullOrBlank() && firstDigit >= 0 && section.indexOf("[$") > firstDigit) {
      return " $localeCurrency"
    }
    val afterDigits = section.substringAfterLast('0', "").substringAfterLast('#', "")
    return when {
      afterDigits.contains("₫") -> " ₫"
      afterDigits.contains("VND", ignoreCase = true) -> " VND"
      afterDigits.contains("đ") -> " đ"
      else -> ""
    }
  }

  private fun applyNegativeParensIfNeeded(formatted: String, section: String, isNegative: Boolean): String {
    if (!isNegative) return formatted
    return if (section.contains('(') && section.contains(')')) {
      "($formatted)"
    } else if (!formatted.startsWith("-")) {
      "-$formatted"
    } else {
      formatted
    }
  }
}
