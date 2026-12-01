package com.example.data.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Pure-Kotlin OOXML Excel (.xlsx) data models for PC-layout rendering.
 * Zero Apache POI or java.awt.* dependencies.
 */
data class XlsxBorderEdge(
  val style: String = "thin", // thin, medium, thick, dashed, dotted, double
  val colorHex: String = "#D1D5DB",
)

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
)

data class XlsxCell(
  val row: Int, // 0-based
  val col: Int, // 0-based
  val address: String, // e.g. "C12"
  val displayText: String,
  val formula: String? = null, // e.g. "=SUM(C2:C11)"
  val rawValue: String = "",
  val isNumeric: Boolean = false,
  val styleIndex: Int = 0,
)

data class XlsxMergeRegion(
  val startRow: Int,
  val startCol: Int,
  val endRow: Int,
  val endCol: Int,
) {
  val rowSpan: Int get() = (endRow - startRow + 1).coerceAtLeast(1)
  val colSpan: Int get() = (endCol - startCol + 1).coerceAtLeast(1)
}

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
  val defaultColWidthPx: Int = 88,
  val defaultRowHeightPx: Int = 24,
)

data class XlsxWorkbookDocument(
  val title: String,
  val sheets: List<XlsxWorksheet>,
  val styles: List<XlsxCellStyle>,
  val isDate1904: Boolean = false,
)

sealed interface XlsxParseResult {
  data class Success(val workbook: XlsxWorkbookDocument) : XlsxParseResult
  data class LegacyXls(val message: String) : XlsxParseResult
  data class InvalidOrHtml(val message: String, val looksLikeHtml: Boolean) : XlsxParseResult
  data class Error(val message: String) : XlsxParseResult
}

/**
 * Excel Number, Date (1900 & 1904 serial systems), Time, Percentage, and Thousand-Separator formatter.
 * Example: 46357 (1900 date system) -> 01/12/2026.
 */
object XlsxNumberFormatter {
  private val builtInFormats: Map<Int, String> = mapOf(
    0 to "General",
    1 to "0",
    2 to "0.00",
    3 to "#,##0",
    4 to "#,##0.00",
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

  fun formatNumericCell(
    raw: String,
    numFmtId: Int,
    customFormatCode: String?,
    isDate1904: Boolean = false,
  ): String {
    val value = raw.trim().toDoubleOrNull() ?: return raw
    if (value.isNaN() || value.isInfinite()) return raw

    val rawCode = customFormatCode?.takeIf { it.isNotBlank() }
      ?: builtInFormats[numFmtId]
      ?: "General"

    // Excel format codes can have up to 4 sections: positive;negative;zero;text
    val sections = splitFormatSections(rawCode)
    val chosenSection = when {
      value > 0.0 -> sections.getOrElse(0) { rawCode }
      value < 0.0 -> sections.getOrElse(1) { sections.getOrElse(0) { rawCode } }
      else -> sections.getOrElse(2) { sections.getOrElse(0) { rawCode } }
    }
    val useAbsForNegative = value < 0.0 && sections.size >= 2

    val cleaned = stripColorAndLocaleTokens(chosenSection)
    if (cleaned.equals("General", ignoreCase = true) || cleaned == "@" || cleaned.isBlank()) {
      return formatGeneralNumber(value)
    }

    // 1. Date / Time detection (standard numFmtIds 14..22, 45..47, or format containing y/d/m/h/s)
    if (isDateOrTimeFormat(numFmtId, cleaned)) {
      return formatExcelSerialDateTime(value, cleaned, isDate1904)
    }

    // 2. Percentage formatting (e.g., 0%, 0.0%, 0.00%)
    if (cleaned.contains('%')) {
      val decimals = countDecimalPlaces(cleaned)
      val pctValue = (if (useAbsForNegative) abs(value) else value) * 100.0
      val pattern = buildDecimalPattern(decimals, useGrouping = cleaned.contains(','))
      val formatted = formatWithPattern(pctValue, pattern)
      return applyNegativeParensIfNeeded(
        formatted = "$formatted%",
        section = cleaned,
        isNegative = value < 0.0 && useAbsForNegative,
      )
    }

    // 3. Number / Currency / Thousand-separator formatting (#,##0, #,##0.00, 0.0, etc.)
    val numericVal = if (useAbsForNegative) abs(value) else value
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
      isNegative = value < 0.0 && useAbsForNegative,
    )
  }

  fun isDateOrTimeFormat(numFmtId: Int, cleanedFormat: String): Boolean {
    if (numFmtId in 14..22 || numFmtId in 45..47) return true
    // Strip quoted literals before checking date tokens
    val unquoted = cleanedFormat.replace(Regex("\"[^\"]*\""), "").replace(Regex("\\\\."), "")
    val lower = unquoted.lowercase(Locale.US)
    if (lower.contains("e+") || lower.contains("e-") || lower.contains("%")) return false
    val hasDateToken = lower.contains("yy") || lower.contains("dd") ||
      (lower.contains("d") && (lower.contains("m") || lower.contains("y")))
    val hasTimeToken = lower.contains("h:m") || lower.contains("hh:") ||
      lower.contains(":mm") || lower.contains(":ss") || lower.contains("am/pm")
    return hasDateToken || hasTimeToken
  }

  fun formatExcelSerialDateTime(
    serial: Double,
    formatCode: String,
    isDate1904: Boolean = false,
  ): String {
    val unquoted = formatCode.replace(Regex("\"[^\"]*\""), "").replace(Regex("\\\\."), "")
    val lower = unquoted.lowercase(Locale.US)

    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
      clear()
      if (isDate1904) {
        set(1904, Calendar.JANUARY, 1, 0, 0, 0)
      } else {
        // Excel 1900 date system: serial 1 = 1900-01-01; Excel mistakenly treats 1900 as a leap year
        // (serial 60 = 1900-02-29), so for serial >= 60 base is 1899-12-30; for serial < 60 base is 1899-12-31.
        if (serial >= 60.0) {
          set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
        } else {
          set(1899, Calendar.DECEMBER, 31, 0, 0, 0)
        }
      }
    }

    val wholeDays = floor(serial).toInt()
    val fracDay = (serial - wholeDays).coerceIn(0.0, 0.9999999)
    val totalSeconds = (fracDay * 86400.0).roundToLong().toInt()
    cal.add(Calendar.DAY_OF_YEAR, wholeDays)
    cal.add(Calendar.SECOND, totalSeconds)

    val day = cal.get(Calendar.DAY_OF_MONTH)
    val month = cal.get(Calendar.MONTH) + 1
    val year = cal.get(Calendar.YEAR)
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val second = cal.get(Calendar.SECOND)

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

  fun formatGeneralNumber(value: Double): String {
    if (abs(value) < 1e-12) return "0"
    val roundedLong = value.roundToLong()
    if (abs(value - roundedLong.toDouble()) < 1e-9 && abs(value) < 1e15) {
      return roundedLong.toString()
    }
    if (abs(value) >= 1e11 || (abs(value) > 0 && abs(value) < 1e-5)) {
      return String.format(Locale.US, "%.4E", value)
    }
    val formatted = String.format(Locale.US, "%.6f", value)
      .trimEnd('0')
      .trimEnd('.')
    return if (formatted == "-0") "0" else formatted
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
    return count.coerceIn(0, 6)
  }

  private fun buildDecimalPattern(decimals: Int, useGrouping: Boolean): String {
    val intPart = if (useGrouping) "#,##0" else "0"
    return if (decimals > 0) "$intPart.${"0".repeat(decimals)}" else intPart
  }

  private fun formatWithPattern(value: Double, pattern: String): String {
    val symbols = DecimalFormatSymbols(Locale.US)
    val df = DecimalFormat(pattern, symbols)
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
