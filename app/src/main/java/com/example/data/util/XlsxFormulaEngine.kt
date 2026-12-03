package com.example.data.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 100% offline Pure-Kotlin Excel Live Formula Engine.
 * Supports Math/Stats, Logic/Lookup, Text, and Date/Time functions with nested calls,
 * `&` string concatenation, comparisons, and PC Excel error codes (#DIV/0!, #N/A, #REF!, #VALUE!, #NUM!, #ERR!).
 */
object XlsxFormulaEngine {
  private val cellRefRegex = Regex("""\$?([A-Za-z]+)\$?(\d+)""")
  private val rangeRegex = Regex("""\$?([A-Za-z]+)\$?(\d+):\$?([A-Za-z]+)\$?(\d+)""")

  fun evaluate(
    rawExpression: String,
    visited: Set<Long>,
    isDate1904: Boolean = false,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): String {
    val expr = stripOuterParens(rawExpression.trim())
    if (expr.isEmpty()) return ""

    return runCatching {
      // 1. Top-level string concatenation operator '&'
      val concatParts = splitTopLevelByChar(expr, '&')
      if (concatParts.size > 1) {
        val sb = StringBuilder()
        for (part in concatParts) {
          val v = evaluate(part, visited, isDate1904, evalCell)
          if (v.startsWith("#")) return@runCatching v
          sb.append(v)
        }
        return@runCatching sb.toString()
      }

      // 2. Top-level comparison operator (=, <>, !=, >=, <=, >, <)
      val comparison = splitTopLevelComparison(expr)
      if (comparison != null) {
        val (leftRaw, op, rightRaw) = comparison
        val ok = compareSides(leftRaw, op, rightRaw, visited, isDate1904, evalCell)
        return if (ok) "TRUE" else "FALSE"
      }

      // 3. String literal
      if (expr.startsWith("\"") && expr.endsWith("\"") && expr.length >= 2 && isSingleQuotedLiteral(expr)) {
        return expr.substring(1, expr.length - 1).replace("\"\"", "\"")
      }

      // 4. Boolean literal
      if (expr.equals("TRUE", ignoreCase = true)) return "TRUE"
      if (expr.equals("FALSE", ignoreCase = true)) return "FALSE"

      // 5. Direct single cell reference
      val directCell = cellRefRegex.matchEntire(expr)
      if (directCell != null) {
        val c = colLettersToIndex(directCell.groupValues[1])
        val r = (directCell.groupValues[2].toIntOrNull() ?: 1) - 1
        return evalCell(r, c, visited)
      }

      // 6. Direct function call: FUNC(args...) where the matching ')' is the very last character
      val funcMatch = matchWholeFunctionCall(expr)
      if (funcMatch != null) {
        val (funcName, innerArgs) = funcMatch
        return evaluateFunction(funcName, innerArgs, visited, isDate1904, evalCell)
      }

      // 7. Compound arithmetic expression (supports nested functions, parentheses, cell refs, +, -, *, /, ^, %)
      evaluateArithmeticExpression(expr, visited, isDate1904, evalCell)
    }.getOrDefault("#ERR!")
  }

  private fun evaluateFunction(
    rawName: String,
    inner: String,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): String {
    val name = rawName.uppercase(Locale.US)
    val args = if (inner.isBlank()) emptyList() else splitTopLevelArgs(inner)

    return when (name) {
      // ---- Math & Statistics ----
      "SUM" -> {
        val nums = extractNumbers(args, visited, isDate1904, evalCell)
        formatDoubleClean(nums.sum())
      }
      "SUMIF" -> {
        if (args.size < 2) return "#VALUE!"
        val criteriaRange = expandRangeCoords(args[0]) ?: return "#VALUE!"
        val criteriaStr = evaluate(args[1], visited, isDate1904, evalCell)
        val sumRange = if (args.size >= 3) expandRangeCoords(args[2]) ?: return "#VALUE!" else criteriaRange
        val count = minOf(criteriaRange.size, sumRange.size)
        var total = 0.0
        for (i in 0 until count) {
          val (cr, cc) = criteriaRange[i]
          val cellVal = evalCell(cr, cc, visited)
          if (matchesCriteria(cellVal, criteriaStr)) {
            val (sr, sc) = sumRange[i]
            parseNumberOrNull(evalCell(sr, sc, visited))?.let { total += it }
          }
        }
        formatDoubleClean(total)
      }
      "SUMIFS" -> {
        if (args.size < 3 || (args.size - 1) % 2 != 0) return "#VALUE!"
        val sumRange = expandRangeCoords(args[0]) ?: return "#VALUE!"
        val pairs = mutableListOf<Pair<List<Pair<Int, Int>>, String>>()
        var idx = 1
        while (idx + 1 < args.size) {
          val cRange = expandRangeCoords(args[idx]) ?: return "#VALUE!"
          val crit = evaluate(args[idx + 1], visited, isDate1904, evalCell)
          pairs.add(cRange to crit)
          idx += 2
        }
        var total = 0.0
        for (i in sumRange.indices) {
          val allMatch = pairs.all { (cRange, crit) ->
            if (i >= cRange.size) false
            else {
              val (cr, cc) = cRange[i]
              matchesCriteria(evalCell(cr, cc, visited), crit)
            }
          }
          if (allMatch) {
            val (sr, sc) = sumRange[i]
            parseNumberOrNull(evalCell(sr, sc, visited))?.let { total += it }
          }
        }
        formatDoubleClean(total)
      }
      "AVERAGE", "AVG" -> {
        val nums = extractNumbers(args, visited, isDate1904, evalCell)
        if (nums.isEmpty()) "#DIV/0!" else formatDoubleClean(nums.average())
      }
      "AVERAGEIF" -> {
        if (args.size < 2) return "#VALUE!"
        val criteriaRange = expandRangeCoords(args[0]) ?: return "#VALUE!"
        val criteriaStr = evaluate(args[1], visited, isDate1904, evalCell)
        val avgRange = if (args.size >= 3) expandRangeCoords(args[2]) ?: return "#VALUE!" else criteriaRange
        val count = minOf(criteriaRange.size, avgRange.size)
        var total = 0.0
        var matched = 0
        for (i in 0 until count) {
          val (cr, cc) = criteriaRange[i]
          if (matchesCriteria(evalCell(cr, cc, visited), criteriaStr)) {
            val (ar, ac) = avgRange[i]
            parseNumberOrNull(evalCell(ar, ac, visited))?.let {
              total += it
              matched++
            }
          }
        }
        if (matched == 0) "#DIV/0!" else formatDoubleClean(total / matched)
      }
      "COUNT" -> extractNumbers(args, visited, isDate1904, evalCell).size.toString()
      "COUNTA" -> extractStrings(args, visited, isDate1904, evalCell).count { it.isNotBlank() }.toString()
      "COUNTBLANK" -> {
        if (args.isEmpty()) return "#VALUE!"
        var blanks = 0
        for (a in args) {
          val coords = expandRangeCoords(a)
          if (coords != null) {
            blanks += coords.count { (r, c) -> evalCell(r, c, visited).isEmpty() }
          } else {
            if (evaluate(a, visited, isDate1904, evalCell).isEmpty()) blanks++
          }
        }
        blanks.toString()
      }
      "COUNTIF" -> {
        if (args.size < 2) return "#VALUE!"
        val range = expandRangeCoords(args[0]) ?: return "#VALUE!"
        val crit = evaluate(args[1], visited, isDate1904, evalCell)
        range.count { (r, c) -> matchesCriteria(evalCell(r, c, visited), crit) }.toString()
      }
      "MIN" -> {
        val nums = extractNumbers(args, visited, isDate1904, evalCell)
        if (nums.isEmpty()) "0" else formatDoubleClean(nums.min())
      }
      "MAX" -> {
        val nums = extractNumbers(args, visited, isDate1904, evalCell)
        if (nums.isEmpty()) "0" else formatDoubleClean(nums.max())
      }
      "PRODUCT" -> {
        val nums = extractNumbers(args, visited, isDate1904, evalCell)
        if (nums.isEmpty()) "0" else {
          var prod = 1.0
          nums.forEach { prod *= it }
          formatDoubleClean(prod)
        }
      }
      "ROUND" -> roundWithMode(args, RoundingMode.HALF_UP, visited, isDate1904, evalCell)
      "ROUNDUP" -> roundWithMode(args, RoundingMode.UP, visited, isDate1904, evalCell)
      "ROUNDDOWN" -> roundWithMode(args, RoundingMode.DOWN, visited, isDate1904, evalCell)
      "INT" -> {
        val v = resolveNumericArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        formatDoubleClean(floor(v))
      }
      "ABS" -> {
        val v = resolveNumericArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        formatDoubleClean(abs(v))
      }
      "MOD" -> {
        val a = resolveNumericArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        val b = resolveNumericArg(args.getOrNull(1).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        if (b == 0.0) "#DIV/0!" else {
          // Excel MOD always has the same sign as divisor b
          val rem = a - b * floor(a / b)
          formatDoubleClean(rem)
        }
      }
      "POWER" -> {
        val b = resolveNumericArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        val e = resolveNumericArg(args.getOrNull(1).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        val res = b.pow(e)
        if (res.isNaN() || res.isInfinite()) "#NUM!" else formatDoubleClean(res)
      }
      "SQRT" -> {
        val v = resolveNumericArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        if (v < 0.0) "#NUM!" else formatDoubleClean(sqrt(v))
      }
      "RANK", "RANK.EQ" -> {
        if (args.size < 2) return "#VALUE!"
        val num = resolveNumericArg(args[0], visited, isDate1904, evalCell) ?: return "#VALUE!"
        val refNums = extractNumbers(listOf(args[1]), visited, isDate1904, evalCell)
        val ascending = (resolveNumericArg(args.getOrNull(2) ?: "0", visited, isDate1904, evalCell) ?: 0.0) != 0.0
        if (refNums.none { abs(it - num) < 1e-9 }) return "#N/A"
        val betterCount = if (ascending) refNums.count { it < num - 1e-9 } else refNums.count { it > num + 1e-9 }
        (betterCount + 1).toString()
      }

      // ---- Logic & Lookup ----
      "IF" -> {
        if (args.size < 2) return "#VALUE!"
        val condVal = evaluateBoolean(args[0], visited, isDate1904, evalCell)
        val chosen = if (condVal) args[1] else args.getOrElse(2) { "FALSE" }
        evaluate(chosen, visited, isDate1904, evalCell)
      }
      "IFERROR" -> {
        if (args.size < 2) return "#VALUE!"
        val primary = evaluate(args[0], visited, isDate1904, evalCell)
        if (primary.startsWith("#")) evaluate(args[1], visited, isDate1904, evalCell) else primary
      }
      "AND" -> {
        if (args.isEmpty()) return "#VALUE!"
        val allTrue = args.all { evaluateBoolean(it, visited, isDate1904, evalCell) }
        if (allTrue) "TRUE" else "FALSE"
      }
      "OR" -> {
        if (args.isEmpty()) return "#VALUE!"
        val anyTrue = args.any { evaluateBoolean(it, visited, isDate1904, evalCell) }
        if (anyTrue) "TRUE" else "FALSE"
      }
      "NOT" -> {
        if (args.isEmpty()) return "#VALUE!"
        if (!evaluateBoolean(args[0], visited, isDate1904, evalCell)) "TRUE" else "FALSE"
      }
      "VLOOKUP" -> {
        if (args.size < 3) return "#VALUE!"
        val lookupVal = evaluate(args[0], visited, isDate1904, evalCell)
        val bounds = parseRangeBounds(args[1]) ?: return "#VALUE!"
        val colIdx = (resolveNumericArg(args[2], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        val approx = args.getOrNull(3)?.let { evaluateBoolean(it, visited, isDate1904, evalCell) } ?: true
        val width = bounds.maxCol - bounds.minCol + 1
        if (colIdx < 1 || colIdx > width) return "#REF!"
        val targetCol = bounds.minCol + colIdx - 1
        val lookupNum = parseNumberOrNull(lookupVal)

        if (!approx) {
          for (r in bounds.minRow..bounds.maxRow) {
            val cand = evalCell(r, bounds.minCol, visited)
            if (valuesEqual(cand, lookupVal)) {
              return evalCell(r, targetCol, visited)
            }
          }
          "#N/A"
        } else {
          var matchedRow: Int? = null
          for (r in bounds.minRow..bounds.maxRow) {
            val cand = evalCell(r, bounds.minCol, visited)
            val candNum = parseNumberOrNull(cand)
            val le = if (lookupNum != null && candNum != null) {
              candNum <= lookupNum + 1e-9
            } else {
              cand.lowercase(Locale.getDefault()) <= lookupVal.lowercase(Locale.getDefault())
            }
            if (le) matchedRow = r
          }
          if (matchedRow != null) evalCell(matchedRow, targetCol, visited) else "#N/A"
        }
      }
      "HLOOKUP" -> {
        if (args.size < 3) return "#VALUE!"
        val lookupVal = evaluate(args[0], visited, isDate1904, evalCell)
        val bounds = parseRangeBounds(args[1]) ?: return "#VALUE!"
        val rowIdx = (resolveNumericArg(args[2], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        val approx = args.getOrNull(3)?.let { evaluateBoolean(it, visited, isDate1904, evalCell) } ?: true
        val height = bounds.maxRow - bounds.minRow + 1
        if (rowIdx < 1 || rowIdx > height) return "#REF!"
        val targetRow = bounds.minRow + rowIdx - 1
        val lookupNum = parseNumberOrNull(lookupVal)

        if (!approx) {
          for (c in bounds.minCol..bounds.maxCol) {
            val cand = evalCell(bounds.minRow, c, visited)
            if (valuesEqual(cand, lookupVal)) {
              return evalCell(targetRow, c, visited)
            }
          }
          "#N/A"
        } else {
          var matchedCol: Int? = null
          for (c in bounds.minCol..bounds.maxCol) {
            val cand = evalCell(bounds.minRow, c, visited)
            val candNum = parseNumberOrNull(cand)
            val le = if (lookupNum != null && candNum != null) {
              candNum <= lookupNum + 1e-9
            } else {
              cand.lowercase(Locale.getDefault()) <= lookupVal.lowercase(Locale.getDefault())
            }
            if (le) matchedCol = c
          }
          if (matchedCol != null) evalCell(targetRow, matchedCol, visited) else "#N/A"
        }
      }
      "INDEX" -> {
        if (args.size < 2) return "#VALUE!"
        val bounds = parseRangeBounds(args[0]) ?: return "#VALUE!"
        val rNum = (resolveNumericArg(args[1], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        val cNum = (resolveNumericArg(args.getOrNull(2) ?: "1", visited, isDate1904, evalCell) ?: 1.0).toInt()
        val targetRow = bounds.minRow + (rNum - 1).coerceAtLeast(0)
        val targetCol = bounds.minCol + (cNum - 1).coerceAtLeast(0)
        if (targetRow !in bounds.minRow..bounds.maxRow || targetCol !in bounds.minCol..bounds.maxCol) {
          "#REF!"
        } else {
          evalCell(targetRow, targetCol, visited)
        }
      }
      "MATCH" -> {
        if (args.size < 2) return "#VALUE!"
        val lookupVal = evaluate(args[0], visited, isDate1904, evalCell)
        val coords = expandRangeCoords(args[1]) ?: return "#VALUE!"
        val matchType = (resolveNumericArg(args.getOrNull(2) ?: "1", visited, isDate1904, evalCell) ?: 1.0).toInt()
        val lookupNum = parseNumberOrNull(lookupVal)
        when (matchType) {
          0 -> {
            coords.forEachIndexed { idx, (r, c) ->
              if (valuesEqual(evalCell(r, c, visited), lookupVal)) return (idx + 1).toString()
            }
            "#N/A"
          }
          1 -> {
            var best = -1
            coords.forEachIndexed { idx, (r, c) ->
              val cand = evalCell(r, c, visited)
              val candNum = parseNumberOrNull(cand)
              val ok = if (lookupNum != null && candNum != null) candNum <= lookupNum + 1e-9
              else cand.lowercase(Locale.getDefault()) <= lookupVal.lowercase(Locale.getDefault())
              if (ok) best = idx + 1
            }
            if (best > 0) best.toString() else "#N/A"
          }
          else -> {
            var best = -1
            coords.forEachIndexed { idx, (r, c) ->
              val cand = evalCell(r, c, visited)
              val candNum = parseNumberOrNull(cand)
              val ok = if (lookupNum != null && candNum != null) candNum >= lookupNum - 1e-9
              else cand.lowercase(Locale.getDefault()) >= lookupVal.lowercase(Locale.getDefault())
              if (ok) best = idx + 1
            }
            if (best > 0) best.toString() else "#N/A"
          }
        }
      }
      "CHOOSE" -> {
        if (args.size < 2) return "#VALUE!"
        val idx = (resolveNumericArg(args[0], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        if (idx < 1 || idx >= args.size) "#VALUE!" else evaluate(args[idx], visited, isDate1904, evalCell)
      }

      // ---- Text Functions ----
      "LEFT" -> {
        val s = evaluate(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell)
        val n = (resolveNumericArg(args.getOrNull(1) ?: "1", visited, isDate1904, evalCell) ?: return "#VALUE!").toInt().coerceAtLeast(0)
        s.take(n)
      }
      "RIGHT" -> {
        val s = evaluate(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell)
        val n = (resolveNumericArg(args.getOrNull(1) ?: "1", visited, isDate1904, evalCell) ?: return "#VALUE!").toInt().coerceAtLeast(0)
        s.takeLast(n)
      }
      "MID" -> {
        if (args.size < 3) return "#VALUE!"
        val s = evaluate(args[0], visited, isDate1904, evalCell)
        val start = (resolveNumericArg(args[1], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        val count = (resolveNumericArg(args[2], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        if (start < 1 || count < 0) return "#VALUE!"
        val zeroStart = start - 1
        if (zeroStart >= s.length) "" else s.substring(zeroStart, minOf(s.length, zeroStart + count))
      }
      "LEN" -> evaluate(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell).length.toString()
      "TRIM" -> evaluate(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell).trim().replace(Regex("\\s+"), " ")
      "UPPER" -> evaluate(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell).uppercase(Locale.getDefault())
      "LOWER" -> evaluate(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell).lowercase(Locale.getDefault())
      "PROPER" -> {
        val s = evaluate(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell)
        val sb = StringBuilder(s.length)
        var capNext = true
        for (ch in s) {
          if (ch.isLetter()) {
            sb.append(if (capNext) ch.uppercaseChar() else ch.lowercaseChar())
            capNext = false
          } else {
            sb.append(ch)
            capNext = true
          }
        }
        sb.toString()
      }
      "CONCAT", "CONCATENATE" -> {
        extractStrings(args, visited, isDate1904, evalCell).joinToString("")
      }
      "TEXT" -> {
        if (args.size < 2) return "#VALUE!"
        val rawVal = evaluate(args[0], visited, isDate1904, evalCell)
        val fmt = evaluate(args[1], visited, isDate1904, evalCell)
        val bd = XlsxNumberFormatter.parseExactBigDecimalOrNull(rawVal.replace(",", ""))
        if (bd != null) {
          XlsxNumberFormatter.formatNumericCell(bd.toPlainString(), 0, fmt, isDate1904)
        } else {
          rawVal
        }
      }
      "VALUE" -> {
        val rawVal = evaluate(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell).trim()
        val cleaned = rawVal.replace(",", "").replace("₫", "").replace("$", "").replace("%", "").trim()
        val num = cleaned.toDoubleOrNull() ?: return "#VALUE!"
        val adjusted = if (rawVal.endsWith("%")) num / 100.0 else num
        formatDoubleClean(adjusted)
      }

      // ---- Date & Time Functions ----
      "TODAY" -> {
        val cal = Calendar.getInstance()
        val serial = dateToExcelSerial(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), isDate1904)
        XlsxNumberFormatter.formatExcelSerialDateTime(BigDecimal(serial), "dd/MM/yyyy", isDate1904)
      }
      "NOW" -> SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date())
      "DATE" -> {
        if (args.size < 3) return "#VALUE!"
        val y = (resolveNumericArg(args[0], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        val m = (resolveNumericArg(args[1], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        val d = (resolveNumericArg(args[2], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        val serial = dateToExcelSerial(y, m, d, isDate1904)
        XlsxNumberFormatter.formatExcelSerialDateTime(BigDecimal(serial), "dd/MM/yyyy", isDate1904)
      }
      "DAY" -> {
        val cal = parseDateArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        cal.get(Calendar.DAY_OF_MONTH).toString()
      }
      "MONTH" -> {
        val cal = parseDateArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        (cal.get(Calendar.MONTH) + 1).toString()
      }
      "YEAR" -> {
        val cal = parseDateArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
        cal.get(Calendar.YEAR).toString()
      }
      "SUMPRODUCT" -> {
        if (args.isEmpty()) return "#VALUE!"
        val matrices = args.map { arg ->
          val coords = expandRangeCoords(arg)
          if (coords != null) {
            coords.map { (r, c) -> parseNumberOrNull(evalCell(r, c, visited)) ?: 0.0 }
          } else {
            listOf(resolveNumericArg(arg, visited, isDate1904, evalCell) ?: 0.0)
          }
        }
        val firstSize = matrices.first().size
        if (matrices.any { it.size != firstSize }) return "#VALUE!"
        var total = 0.0
        for (i in 0 until firstSize) {
          var prod = 1.0
          for (m in matrices) {
            prod *= m[i]
          }
          total += prod
        }
        formatDoubleClean(total)
      }
      "COUNTIFS" -> {
        if (args.size < 2 || args.size % 2 != 0) return "#VALUE!"
        val firstRange = parseRangeBounds(args[0]) ?: return "#VALUE!"
        val rowSpan = firstRange.maxRow - firstRange.minRow
        val colSpan = firstRange.maxCol - firstRange.minCol
        val critPairs = mutableListOf<Pair<XlsxRange, String>>()
        var p = 0
        while (p + 1 < args.size) {
          val cr = parseRangeBounds(args[p]) ?: return "#VALUE!"
          if ((cr.maxRow - cr.minRow) != rowSpan || (cr.maxCol - cr.minCol) != colSpan) return "#VALUE!"
          val cv = evaluate(args[p + 1], visited, isDate1904, evalCell)
          critPairs.add(cr to cv)
          p += 2
        }
        var count = 0
        for (dr in 0..rowSpan) {
          for (dc in 0..colSpan) {
            val allMatch = critPairs.all { (cr, cv) ->
              matchesCriteria(evalCell(cr.minRow + dr, cr.minCol + dc, visited), cv)
            }
            if (allMatch) count++
          }
        }
        count.toString()
      }
      "AVERAGEIFS" -> {
        if (args.size < 3 || args.size % 2 == 0) return "#VALUE!"
        val avgRange = parseRangeBounds(args[0]) ?: return "#VALUE!"
        val rowSpan = avgRange.maxRow - avgRange.minRow
        val colSpan = avgRange.maxCol - avgRange.minCol
        val critPairs = mutableListOf<Pair<XlsxRange, String>>()
        var p = 1
        while (p + 1 < args.size) {
          val cr = parseRangeBounds(args[p]) ?: return "#VALUE!"
          if ((cr.maxRow - cr.minRow) != rowSpan || (cr.maxCol - cr.minCol) != colSpan) return "#VALUE!"
          val cv = evaluate(args[p + 1], visited, isDate1904, evalCell)
          critPairs.add(cr to cv)
          p += 2
        }
        var sum = 0.0
        var count = 0
        for (dr in 0..rowSpan) {
          for (dc in 0..colSpan) {
            val allMatch = critPairs.all { (cr, cv) ->
              matchesCriteria(evalCell(cr.minRow + dr, cr.minCol + dc, visited), cv)
            }
            if (allMatch) {
              parseNumberOrNull(evalCell(avgRange.minRow + dr, avgRange.minCol + dc, visited))?.let {
                sum += it
                count++
              }
            }
          }
        }
        if (count == 0) "#DIV/0!" else formatDoubleClean(sum / count)
      }
      "MAXIFS", "MINIFS" -> {
        if (args.size < 3 || args.size % 2 == 0) return "#VALUE!"
        val targetRange = parseRangeBounds(args[0]) ?: return "#VALUE!"
        val rowSpan = targetRange.maxRow - targetRange.minRow
        val colSpan = targetRange.maxCol - targetRange.minCol
        val critPairs = mutableListOf<Pair<XlsxRange, String>>()
        var p = 1
        while (p + 1 < args.size) {
          val cr = parseRangeBounds(args[p]) ?: return "#VALUE!"
          if ((cr.maxRow - cr.minRow) != rowSpan || (cr.maxCol - cr.minCol) != colSpan) return "#VALUE!"
          val cv = evaluate(args[p + 1], visited, isDate1904, evalCell)
          critPairs.add(cr to cv)
          p += 2
        }
        val matchedNums = mutableListOf<Double>()
        for (dr in 0..rowSpan) {
          for (dc in 0..colSpan) {
            val allMatch = critPairs.all { (cr, cv) ->
              matchesCriteria(evalCell(cr.minRow + dr, cr.minCol + dc, visited), cv)
            }
            if (allMatch) {
              parseNumberOrNull(evalCell(targetRange.minRow + dr, targetRange.minCol + dc, visited))?.let {
                matchedNums.add(it)
              }
            }
          }
        }
        if (matchedNums.isEmpty()) "0"
        else formatDoubleClean(if (name == "MAXIFS") matchedNums.maxOrNull()!! else matchedNums.minOrNull()!!)
      }
      "XLOOKUP" -> {
        if (args.size < 3) return "#VALUE!"
        val lookupVal = evaluate(args[0], visited, isDate1904, evalCell)
        val lookupCoords = expandRangeCoords(args[1]) ?: parseRangeBounds(args[1])?.let { listOf(it.minRow to it.minCol) } ?: return "#VALUE!"
        val returnCoords = expandRangeCoords(args[2]) ?: parseRangeBounds(args[2])?.let { listOf(it.minRow to it.minCol) } ?: return "#VALUE!"
        if (lookupCoords.isEmpty() || returnCoords.isEmpty()) return "#N/A"
        val ifNotFound = if (args.size >= 4 && args[3].isNotBlank()) evaluate(args[3], visited, isDate1904, evalCell) else "#N/A"
        val matchMode = (args.getOrNull(4)?.takeIf { it.isNotBlank() }?.let { resolveNumericArg(it, visited, isDate1904, evalCell) } ?: 0.0).toInt()
        val searchMode = (args.getOrNull(5)?.takeIf { it.isNotBlank() }?.let { resolveNumericArg(it, visited, isDate1904, evalCell) } ?: 1.0).toInt()
        val indices = if (searchMode < 0) lookupCoords.indices.reversed() else lookupCoords.indices
        val lookupNum = parseNumberOrNull(lookupVal)

        var matchedIdx = -1
        for (idx in indices) {
          val (r, c) = lookupCoords[idx]
          val cand = evalCell(r, c, visited)
          val exact = if (matchMode == 2) wildcardEquals(cand, lookupVal) else valuesEqual(cand, lookupVal)
          if (exact) {
            matchedIdx = idx
            break
          }
        }
        if (matchedIdx < 0 && (matchMode == -1 || matchMode == 1)) {
          var bestDiff = Double.POSITIVE_INFINITY
          for (idx in indices) {
            val (r, c) = lookupCoords[idx]
            val cand = evalCell(r, c, visited)
            val candNum = parseNumberOrNull(cand)
            if (lookupNum != null && candNum != null) {
              if (matchMode == -1 && candNum <= lookupNum) {
                val diff = lookupNum - candNum
                if (diff < bestDiff) {
                  bestDiff = diff
                  matchedIdx = idx
                }
              } else if (matchMode == 1 && candNum >= lookupNum) {
                val diff = candNum - lookupNum
                if (diff < bestDiff) {
                  bestDiff = diff
                  matchedIdx = idx
                }
              }
            }
          }
        }
        if (matchedIdx in returnCoords.indices) {
          val (rr, rc) = returnCoords[matchedIdx]
          evalCell(rr, rc, visited)
        } else {
          ifNotFound
        }
      }
      "SUBSTITUTE" -> {
        if (args.size < 3) return "#VALUE!"
        val text = evaluate(args[0], visited, isDate1904, evalCell)
        val oldText = evaluate(args[1], visited, isDate1904, evalCell)
        val newText = evaluate(args[2], visited, isDate1904, evalCell)
        if (oldText.isEmpty()) return text
        if (args.size >= 4 && args[3].isNotBlank()) {
          val instanceNum = (resolveNumericArg(args[3], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
          if (instanceNum < 1) return "#VALUE!"
          var found = 0
          var searchFrom = 0
          while (searchFrom <= text.length) {
            val idx = text.indexOf(oldText, searchFrom)
            if (idx < 0) break
            found++
            if (found == instanceNum) {
              return text.substring(0, idx) + newText + text.substring(idx + oldText.length)
            }
            searchFrom = idx + oldText.length
          }
          text
        } else {
          text.replace(oldText, newText)
        }
      }
      "FIND" -> {
        if (args.size < 2) return "#VALUE!"
        val findText = evaluate(args[0], visited, isDate1904, evalCell)
        val withinText = evaluate(args[1], visited, isDate1904, evalCell)
        val startNum = (args.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { resolveNumericArg(it, visited, isDate1904, evalCell) } ?: 1.0).toInt()
        if (startNum < 1 || startNum > withinText.length + 1) return "#VALUE!"
        if (findText.isEmpty()) return startNum.toString()
        val idx = withinText.indexOf(findText, startNum - 1, ignoreCase = false)
        if (idx < 0) "#VALUE!" else (idx + 1).toString()
      }
      "SEARCH" -> {
        if (args.size < 2) return "#VALUE!"
        val findText = evaluate(args[0], visited, isDate1904, evalCell)
        val withinText = evaluate(args[1], visited, isDate1904, evalCell)
        val startNum = (args.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { resolveNumericArg(it, visited, isDate1904, evalCell) } ?: 1.0).toInt()
        if (startNum < 1 || startNum > withinText.length + 1) return "#VALUE!"
        if (findText.isEmpty()) return startNum.toString()
        val sub = withinText.substring((startNum - 1).coerceAtMost(withinText.length))
        val idx = if (findText.contains('*') || findText.contains('?')) {
          val pat = buildString {
            for (ch in findText) {
              when (ch) {
                '*' -> append(".*")
                '?' -> append('.')
                else -> append(Regex.escape(ch.toString()))
              }
            }
          }
          Regex(pat, RegexOption.IGNORE_CASE).find(sub)?.range?.first ?: -1
        } else {
          sub.indexOf(findText, ignoreCase = true)
        }
        if (idx < 0) "#VALUE!" else (startNum + idx).toString()
      }
      "DATEDIF" -> {
        if (args.size < 3) return "#VALUE!"
        val startCal = parseDateArg(args[0], visited, isDate1904, evalCell) ?: return "#VALUE!"
        val endCal = parseDateArg(args[1], visited, isDate1904, evalCell) ?: return "#VALUE!"
        val unit = evaluate(args[2], visited, isDate1904, evalCell).trim().uppercase(Locale.US)
        if (startCal.timeInMillis > endCal.timeInMillis) return "#NUM!"
        val y1 = startCal.get(Calendar.YEAR)
        val m1 = startCal.get(Calendar.MONTH) + 1
        val d1 = startCal.get(Calendar.DAY_OF_MONTH)
        val y2 = endCal.get(Calendar.YEAR)
        val m2 = endCal.get(Calendar.MONTH) + 1
        val d2 = endCal.get(Calendar.DAY_OF_MONTH)
        val totalDays = ((endCal.timeInMillis - startCal.timeInMillis) / 86_400_000L).toInt()
        var years = y2 - y1
        if (m2 < m1 || (m2 == m1 && d2 < d1)) years--
        var totalMonths = (y2 - y1) * 12 + (m2 - m1)
        if (d2 < d1) totalMonths--
        when (unit) {
          "Y" -> years.coerceAtLeast(0).toString()
          "M" -> totalMonths.coerceAtLeast(0).toString()
          "D" -> totalDays.coerceAtLeast(0).toString()
          "YM" -> ((totalMonths.coerceAtLeast(0)) % 12).toString()
          "MD" -> {
            val md = if (d2 >= d1) d2 - d1 else {
              val prevMonthCal = (endCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
              val maxDaysPrev = prevMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
              (maxDaysPrev - d1) + d2
            }
            md.coerceAtLeast(0).toString()
          }
          "YD" -> {
            val anniv = (startCal.clone() as Calendar).apply { set(Calendar.YEAR, y1 + years.coerceAtLeast(0)) }
            val yd = ((endCal.timeInMillis - anniv.timeInMillis) / 86_400_000L).toInt()
            yd.coerceAtLeast(0).toString()
          }
          else -> "#VALUE!"
        }
      }
      "WEEKDAY" -> {
        if (args.isEmpty()) return "#VALUE!"
        val cal = parseDateArg(args[0], visited, isDate1904, evalCell) ?: return "#VALUE!"
        val returnType = (args.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { resolveNumericArg(it, visited, isDate1904, evalCell) } ?: 1.0).toInt()
        // Calendar.SUNDAY = 1 .. Calendar.SATURDAY = 7
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val res = when (returnType) {
          1 -> dow // Sun=1..Sat=7
          2 -> if (dow == Calendar.SUNDAY) 7 else dow - 1 // Mon=1..Sun=7
          3 -> if (dow == Calendar.SUNDAY) 6 else dow - 2 // Mon=0..Sun=6
          else -> return "#NUM!"
        }
        res.toString()
      }
      "EOMONTH" -> {
        if (args.size < 2) return "#VALUE!"
        val startCal = parseDateArg(args[0], visited, isDate1904, evalCell) ?: return "#VALUE!"
        val months = (resolveNumericArg(args[1], visited, isDate1904, evalCell) ?: return "#VALUE!").toInt()
        val target = (startCal.clone() as Calendar).apply {
          set(Calendar.DAY_OF_MONTH, 1)
          add(Calendar.MONTH, months)
          set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        val serial = dateToExcelSerial(
          target.get(Calendar.YEAR),
          target.get(Calendar.MONTH) + 1,
          target.get(Calendar.DAY_OF_MONTH),
          isDate1904,
        )
        XlsxNumberFormatter.formatExcelSerialDateTime(BigDecimal(serial), "dd/MM/yyyy", isDate1904)
      }

      else -> "#NAME?"
    }
  }

  private fun roundWithMode(
    args: List<String>,
    mode: RoundingMode,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): String {
    val v = resolveNumericArg(args.getOrNull(0).orEmpty(), visited, isDate1904, evalCell) ?: return "#VALUE!"
    val digits = (resolveNumericArg(args.getOrNull(1) ?: "0", visited, isDate1904, evalCell) ?: 0.0).toInt().coerceIn(-6, 10)
    if (v.isNaN() || v.isInfinite()) return "#DIV/0!"
    val bd = BigDecimal.valueOf(v)
    val rounded = if (digits >= 0) {
      bd.setScale(digits, mode)
    } else {
      val factor = BigDecimal.TEN.pow(-digits)
      bd.divide(factor, 0, mode).multiply(factor)
    }
    val plain = rounded.stripTrailingZeros().toPlainString()
    return if (plain == "-0") "0" else plain
  }

  private fun parseDateArg(
    arg: String,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): Calendar? {
    val raw = evaluate(arg, visited, isDate1904, evalCell).trim()
    if (raw.isEmpty()) return null

    // 1. Check Excel serial number
    val serial = parseNumberOrNull(raw)
    if (serial != null && serial >= 1.0 && serial < 2958466.0) {
      val wholeDays = floor(serial).toInt()
      return Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
        clear()
        if (isDate1904) set(1904, Calendar.JANUARY, 1)
        else if (wholeDays >= 60) set(1899, Calendar.DECEMBER, 30)
        else set(1899, Calendar.DECEMBER, 31)
        add(Calendar.DAY_OF_YEAR, wholeDays)
      }
    }

    // 2. Check dd/MM/yyyy, yyyy-MM-dd, dd-MM-yyyy
    val patterns = listOf("dd/MM/yyyy HH:mm", "dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "yyyy/MM/dd", "d/M/yyyy")
    for (pat in patterns) {
      val parsed = runCatching {
        SimpleDateFormat(pat, Locale.US).apply { isLenient = false }.parse(raw)
      }.getOrNull()
      if (parsed != null) {
        return Calendar.getInstance().apply { time = parsed }
      }
    }
    return null
  }

  fun dateToExcelSerial(year: Int, month: Int, day: Int, isDate1904: Boolean = false): Int {
    val target = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
      clear()
      set(year, month - 1, day, 0, 0, 0)
    }
    val base = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
      clear()
      if (isDate1904) set(1904, Calendar.JANUARY, 1, 0, 0, 0)
      else set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
    }
    val diffMs = target.timeInMillis - base.timeInMillis
    return (diffMs / 86_400_000L).toInt()
  }

  private fun evaluateArithmeticExpression(
    expr: String,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): String {
    // Expand nested function calls from innermost outward
    var expanded = expr
    var guard = 0
    while (guard++ < 32) {
      val innerCall = findInnermostFunctionCall(expanded) ?: break
      val evaluated = evaluateFunction(innerCall.name, innerCall.args, visited, isDate1904, evalCell)
      if (evaluated.startsWith("#")) return evaluated
      val replacement = parseNumberOrNull(evaluated)?.toString() ?: return "#VALUE!"
      expanded = expanded.substring(0, innerCall.start) + replacement + expanded.substring(innerCall.end)
    }

    var propagatedError: String? = null
    val resolved = cellRefRegex.replace(expanded) { m ->
      val c = colLettersToIndex(m.groupValues[1])
      val r = (m.groupValues[2].toIntOrNull() ?: 1) - 1
      val v = evalCell(r, c, visited)
      if (v.startsWith("#")) {
        propagatedError = v
        "0"
      } else if (v.isBlank()) {
        "0"
      } else {
        parseNumberOrNull(v)?.toString() ?: run {
          propagatedError = "#VALUE!"
          "0"
        }
      }
    }
    if (propagatedError != null) return propagatedError!!

    val parser = ArithmeticParser(resolved.replace(" ", ""))
    val value = parser.parseAll()
    return if (value.isNaN() || value.isInfinite()) "#DIV/0!" else formatDoubleClean(value)
  }

  private data class InnerCall(val name: String, val args: String, val start: Int, val end: Int)

  private fun findInnermostFunctionCall(text: String): InnerCall? {
    var i = 0
    var inQuotes = false
    var best: InnerCall? = null
    while (i < text.length) {
      val ch = text[i]
      if (ch == '"') {
        inQuotes = !inQuotes
        i++
        continue
      }
      if (!inQuotes && (ch.isLetter() || ch == '_')) {
        val start = i
        while (i < text.length && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '.')) i++
        val name = text.substring(start, i)
        if (i < text.length && text[i] == '(') {
          val closeIdx = findMatchingCloseParen(text, i)
          if (closeIdx > i) {
            val args = text.substring(i + 1, closeIdx)
            // Prefer calls that have no nested function calls inside
            if (findInnermostFunctionCall(args) == null) {
              return InnerCall(name, args, start, closeIdx + 1)
            } else {
              best = InnerCall(name, args, start, closeIdx + 1)
            }
          }
        }
      } else {
        i++
      }
    }
    return best
  }

  private fun matchWholeFunctionCall(expr: String): Pair<String, String>? {
    if (expr.isEmpty() || !(expr[0].isLetter() || expr[0] == '_')) return null
    var i = 0
    while (i < expr.length && (expr[i].isLetterOrDigit() || expr[i] == '_' || expr[i] == '.')) i++
    if (i >= expr.length || expr[i] != '(') return null
    val closeIdx = findMatchingCloseParen(expr, i)
    if (closeIdx != expr.lastIndex) return null
    return expr.substring(0, i) to expr.substring(i + 1, closeIdx)
  }

  private fun findMatchingCloseParen(text: String, openIdx: Int): Int {
    var depth = 0
    var inQuotes = false
    for (i in openIdx until text.length) {
      val ch = text[i]
      if (ch == '"') inQuotes = !inQuotes
      else if (!inQuotes) {
        if (ch == '(') depth++
        else if (ch == ')') {
          depth--
          if (depth == 0) return i
        }
      }
    }
    return -1
  }

  private fun stripOuterParens(expr: String): String {
    var s = expr.trim()
    while (s.startsWith("(") && s.endsWith(")") && findMatchingCloseParen(s, 0) == s.lastIndex) {
      s = s.substring(1, s.length - 1).trim()
    }
    return s
  }

  private fun isSingleQuotedLiteral(expr: String): Boolean {
    var i = 1
    while (i < expr.length - 1) {
      if (expr[i] == '"') {
        if (i + 1 < expr.length - 1 && expr[i + 1] == '"') {
          i += 2
          continue
        }
        return false
      }
      i++
    }
    return true
  }

  private fun splitTopLevelByChar(expr: String, sep: Char): List<String> {
    val parts = mutableListOf<String>()
    val cur = StringBuilder()
    var depth = 0
    var inQuotes = false
    for (ch in expr) {
      when {
        ch == '"' -> {
          inQuotes = !inQuotes
          cur.append(ch)
        }
        ch == '(' && !inQuotes -> {
          depth++
          cur.append(ch)
        }
        ch == ')' && !inQuotes -> {
          depth = (depth - 1).coerceAtLeast(0)
          cur.append(ch)
        }
        ch == sep && depth == 0 && !inQuotes -> {
          parts.add(cur.toString().trim())
          cur.setLength(0)
        }
        else -> cur.append(ch)
      }
    }
    parts.add(cur.toString().trim())
    return parts
  }

  private fun splitTopLevelComparison(expr: String): Triple<String, String, String>? {
    var depth = 0
    var inQuotes = false
    var i = 0
    while (i < expr.length) {
      val ch = expr[i]
      when {
        ch == '"' -> inQuotes = !inQuotes
        ch == '(' && !inQuotes -> depth++
        ch == ')' && !inQuotes -> depth = (depth - 1).coerceAtLeast(0)
        depth == 0 && !inQuotes -> {
          val two = if (i + 1 < expr.length) expr.substring(i, i + 2) else ""
          if (two in setOf(">=", "<=", "<>", "!=")) {
            return Triple(expr.substring(0, i).trim(), two, expr.substring(i + 2).trim())
          }
          if (ch == '=' || ch == '>' || ch == '<') {
            return Triple(expr.substring(0, i).trim(), ch.toString(), expr.substring(i + 1).trim())
          }
        }
      }
      i++
    }
    return null
  }

  private fun compareSides(
    leftRaw: String,
    op: String,
    rightRaw: String,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): Boolean {
    val leftStr = evaluate(leftRaw, visited, isDate1904, evalCell)
    val rightStr = evaluate(rightRaw, visited, isDate1904, evalCell)
    val leftNum = if (leftRaw.startsWith("\"")) null else parseNumberOrNull(leftStr)
    val rightNum = if (rightRaw.startsWith("\"")) null else parseNumberOrNull(rightStr)

    return if (leftNum != null && rightNum != null) {
      when (op) {
        ">=" -> leftNum >= rightNum - 1e-12
        "<=" -> leftNum <= rightNum + 1e-12
        "<>", "!=" -> abs(leftNum - rightNum) > 1e-12
        "=" -> abs(leftNum - rightNum) <= 1e-12
        ">" -> leftNum > rightNum + 1e-12
        "<" -> leftNum < rightNum - 1e-12
        else -> false
      }
    } else {
      val cmp = leftStr.lowercase(Locale.getDefault()).compareTo(rightStr.lowercase(Locale.getDefault()))
      when (op) {
        "=" -> cmp == 0
        "<>", "!=" -> cmp != 0
        ">" -> cmp > 0
        "<" -> cmp < 0
        ">=" -> cmp >= 0
        "<=" -> cmp <= 0
        else -> false
      }
    }
  }

  private fun evaluateBoolean(
    expr: String,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): Boolean {
    val v = evaluate(expr, visited, isDate1904, evalCell).trim()
    if (v.equals("TRUE", ignoreCase = true)) return true
    if (v.equals("FALSE", ignoreCase = true) || v.isEmpty()) return false
    val n = parseNumberOrNull(v)
    if (n != null) return n != 0.0
    return false
  }

  private fun matchesCriteria(cellVal: String, criteria: String): Boolean {
    val crit = criteria.trim()
    val ops = listOf(">=", "<=", "<>", "!=", "=", ">", "<")
    val op = ops.firstOrNull { crit.startsWith(it) }
    if (op != null) {
      val rhs = crit.removePrefix(op).trim()
      val lhsNum = parseNumberOrNull(cellVal)
      val rhsNum = parseNumberOrNull(rhs)
      return if (lhsNum != null && rhsNum != null) {
        when (op) {
          ">=" -> lhsNum >= rhsNum - 1e-12
          "<=" -> lhsNum <= rhsNum + 1e-12
          "<>", "!=" -> abs(lhsNum - rhsNum) > 1e-12
          "=" -> abs(lhsNum - rhsNum) <= 1e-12
          ">" -> lhsNum > rhsNum + 1e-12
          "<" -> lhsNum < rhsNum - 1e-12
          else -> false
        }
      } else {
        val eq = wildcardEquals(cellVal, rhs)
        when (op) {
          "=" -> eq
          "<>", "!=" -> !eq
          else -> false
        }
      }
    }
    return valuesEqual(cellVal, crit) || wildcardEquals(cellVal, crit)
  }

  private fun wildcardEquals(text: String, pattern: String): Boolean {
    if (!pattern.contains('*') && !pattern.contains('?')) {
      return text.equals(pattern, ignoreCase = true)
    }
    val regexStr = buildString {
      append('^')
      for (ch in pattern) {
        when (ch) {
          '*' -> append(".*")
          '?' -> append('.')
          else -> append(Regex.escape(ch.toString()))
        }
      }
      append('$')
    }
    return Regex(regexStr, RegexOption.IGNORE_CASE).matches(text)
  }

  private fun valuesEqual(a: String, b: String): Boolean {
    val na = parseNumberOrNull(a)
    val nb = parseNumberOrNull(b)
    return if (na != null && nb != null) {
      abs(na - nb) <= 1e-9
    } else {
      a.trim().equals(b.trim(), ignoreCase = true)
    }
  }

  private fun resolveNumericArg(
    arg: String,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): Double? {
    val v = evaluate(arg, visited, isDate1904, evalCell)
    if (v.startsWith("#")) return null
    return parseNumberOrNull(v)
  }

  private fun extractNumbers(
    args: List<String>,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): List<Double> {
    val nums = mutableListOf<Double>()
    for (part in args) {
      val coords = expandRangeCoords(part)
      if (coords != null) {
        for ((r, c) in coords) {
          parseNumberOrNull(evalCell(r, c, visited))?.let { nums.add(it) }
        }
      } else {
        parseNumberOrNull(evaluate(part, visited, isDate1904, evalCell))?.let { nums.add(it) }
      }
    }
    return nums
  }

  private fun extractStrings(
    args: List<String>,
    visited: Set<Long>,
    isDate1904: Boolean,
    evalCell: (Int, Int, Set<Long>) -> String,
  ): List<String> {
    val out = mutableListOf<String>()
    for (part in args) {
      val coords = expandRangeCoords(part)
      if (coords != null) {
        for ((r, c) in coords) {
          out.add(evalCell(r, c, visited))
        }
      } else {
        out.add(evaluate(part, visited, isDate1904, evalCell))
      }
    }
    return out
  }

  private fun parseRangeBounds(token: String): XlsxRange? {
    val t = token.trim()
    val rangeM = rangeRegex.matchEntire(t)
    if (rangeM != null) {
      val c1 = colLettersToIndex(rangeM.groupValues[1])
      val r1 = (rangeM.groupValues[2].toIntOrNull() ?: 1) - 1
      val c2 = colLettersToIndex(rangeM.groupValues[3])
      val r2 = (rangeM.groupValues[4].toIntOrNull() ?: 1) - 1
      return XlsxRange(minOf(r1, r2), minOf(c1, c2), maxOf(r1, r2), maxOf(c1, c2))
    }
    val cellM = cellRefRegex.matchEntire(t)
    if (cellM != null) {
      val c = colLettersToIndex(cellM.groupValues[1])
      val r = (cellM.groupValues[2].toIntOrNull() ?: 1) - 1
      return XlsxRange(r, c, r, c)
    }
    return null
  }

  private fun expandRangeCoords(token: String): List<Pair<Int, Int>>? {
    val rangeM = rangeRegex.matchEntire(token.trim()) ?: return null
    val c1 = colLettersToIndex(rangeM.groupValues[1])
    val r1 = (rangeM.groupValues[2].toIntOrNull() ?: 1) - 1
    val c2 = colLettersToIndex(rangeM.groupValues[3])
    val r2 = (rangeM.groupValues[4].toIntOrNull() ?: 1) - 1
    val coords = ArrayList<Pair<Int, Int>>()
    for (r in minOf(r1, r2)..maxOf(r1, r2)) {
      for (c in minOf(c1, c2)..maxOf(c1, c2)) {
        coords.add(r to c)
      }
    }
    return coords
  }

  fun splitTopLevelArgs(inner: String): List<String> {
    val result = mutableListOf<String>()
    val cur = StringBuilder()
    var depth = 0
    var inQuotes = false
    for (ch in inner) {
      when {
        ch == '"' -> {
          inQuotes = !inQuotes
          cur.append(ch)
        }
        ch == '(' && !inQuotes -> {
          depth++
          cur.append(ch)
        }
        ch == ')' && !inQuotes -> {
          depth = (depth - 1).coerceAtLeast(0)
          cur.append(ch)
        }
        (ch == ',' || ch == ';') && depth == 0 && !inQuotes -> {
          result.add(cur.toString().trim())
          cur.setLength(0)
        }
        else -> cur.append(ch)
      }
    }
    if (cur.isNotEmpty() || result.isNotEmpty()) result.add(cur.toString().trim())
    return result
  }

  private fun parseNumberOrNull(raw: String): Double? {
    val t = raw.trim()
    if (t.isEmpty() || t.startsWith("#")) return null
    if (t.endsWith("%")) {
      return t.dropLast(1).replace(",", "").trim().toDoubleOrNull()?.div(100.0)
    }
    return t.replace(",", "").toDoubleOrNull()
  }

  fun formatDoubleClean(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return "#DIV/0!"
    val bd = BigDecimal.valueOf(value).stripTrailingZeros()
    val plain = bd.toPlainString()
    return if (plain == "-0") "0" else plain
  }

  fun colLettersToIndex(letters: String): Int {
    var col = 0
    for (ch in letters.uppercase(Locale.US)) {
      col = col * 26 + (ch - 'A' + 1)
    }
    return (col - 1).coerceAtLeast(0)
  }

  private class ArithmeticParser(private val clean: String) {
    private var pos = 0

    fun parseAll(): Double {
      if (clean.isEmpty()) throw IllegalArgumentException("Empty expression")
      val result = parseExpression()
      if (pos != clean.length) throw IllegalArgumentException("Unexpected token at $pos")
      return result
    }

    private fun parseExpression(): Double {
      var x = parseTerm()
      while (pos < clean.length) {
        when (clean[pos]) {
          '+' -> {
            pos++
            x += parseTerm()
          }
          '-' -> {
            pos++
            x -= parseTerm()
          }
          else -> break
        }
      }
      return x
    }

    private fun parseTerm(): Double {
      var x = parsePower()
      while (pos < clean.length) {
        when (clean[pos]) {
          '*' -> {
            pos++
            x *= parsePower()
          }
          '/' -> {
            pos++
            val denom = parsePower()
            x = if (denom == 0.0) Double.NaN else x / denom
          }
          else -> break
        }
      }
      return x
    }

    private fun parsePower(): Double {
      var base = parseUnary()
      while (pos < clean.length && clean[pos] == '^') {
        pos++
        val exp = parseUnary()
        base = base.pow(exp)
      }
      return base
    }

    private fun parseUnary(): Double {
      if (pos < clean.length && clean[pos] == '+') {
        pos++
        return parseUnary()
      }
      if (pos < clean.length && clean[pos] == '-') {
        pos++
        return -parseUnary()
      }
      var v = parsePrimary()
      while (pos < clean.length && clean[pos] == '%') {
        pos++
        v /= 100.0
      }
      return v
    }

    private fun parsePrimary(): Double {
      if (pos < clean.length && clean[pos] == '(') {
        pos++
        val v = parseExpression()
        if (pos >= clean.length || clean[pos] != ')') {
          throw IllegalArgumentException("Unmatched '('")
        }
        pos++
        return v
      }
      val start = pos
      while (pos < clean.length && (clean[pos].isDigit() || clean[pos] == '.')) pos++
      if (pos < clean.length && (clean[pos] == 'E' || clean[pos] == 'e')) {
        val expStart = pos
        pos++
        if (pos < clean.length && (clean[pos] == '+' || clean[pos] == '-')) pos++
        val digitsStart = pos
        while (pos < clean.length && clean[pos].isDigit()) pos++
        if (pos == digitsStart) pos = expStart
      }
      if (start == pos) throw IllegalArgumentException("Expected number at $pos")
      return clean.substring(start, pos).toDouble()
    }
  }
}
