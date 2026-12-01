package com.example.data.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

object FormulaEvaluator {
  private val cellRefRegex = Regex("""\$?([A-Za-z]+)\$?(\d+)""")
  private val rangeRegex = Regex("""\$?([A-Za-z]+)\$?(\d+):\$?([A-Za-z]+)\$?(\d+)""")

  fun evaluateCell(
    row: Int,
    col: Int,
    grid: List<List<String>>,
    visited: Set<Pair<Int, Int>> = emptySet(),
  ): String {
    val raw = grid.getOrNull(row)?.getOrNull(col) ?: return ""
    if (!raw.startsWith("=")) return raw
    if ((row to col) in visited) return "#REF!"

    val nextVisited = visited + (row to col)
    val expr = raw.removePrefix("=").trim()
    return evaluateExpression(expr, grid, nextVisited)
  }

  fun colIndexToLetter(index: Int): String {
    var n = index.coerceAtLeast(0)
    val sb = StringBuilder()
    while (true) {
      val rem = n % 26
      sb.insert(0, ('A'.code + rem).toChar())
      n = (n / 26) - 1
      if (n < 0) break
    }
    return sb.toString()
  }

  private fun evaluateExpression(
    expr: String,
    grid: List<List<String>>,
    visited: Set<Pair<Int, Int>>,
  ): String {
    val trimmed = expr.trim()
    val upper = trimmed.uppercase(Locale.US)

    return runCatching {
      when {
        upper == "TODAY()" -> SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN")).format(Date())
        upper == "NOW()" -> SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN")).format(Date())

        upper.startsWith("SUM(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(4, trimmed.length - 1), grid, visited)
          formatNumber(nums.sum())
        }
        upper.startsWith("AVERAGE(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(8, trimmed.length - 1), grid, visited)
          if (nums.isEmpty()) "0" else formatNumber(nums.average())
        }
        upper.startsWith("AVG(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(4, trimmed.length - 1), grid, visited)
          if (nums.isEmpty()) "0" else formatNumber(nums.average())
        }
        upper.startsWith("MEDIAN(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(7, trimmed.length - 1), grid, visited).sorted()
          if (nums.isEmpty()) "0" else {
            val mid = nums.size / 2
            val med = if (nums.size % 2 == 0) (nums[mid - 1] + nums[mid]) / 2.0 else nums[mid]
            formatNumber(med)
          }
        }
        upper.startsWith("MIN(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(4, trimmed.length - 1), grid, visited)
          if (nums.isEmpty()) "0" else formatNumber(nums.min())
        }
        upper.startsWith("MAX(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(4, trimmed.length - 1), grid, visited)
          if (nums.isEmpty()) "0" else formatNumber(nums.max())
        }
        upper.startsWith("COUNT(") && upper.endsWith(")") -> {
          val nums = extractRangeNumbers(trimmed.substring(6, trimmed.length - 1), grid, visited)
          nums.size.toString()
        }
        upper.startsWith("COUNTA(") && upper.endsWith(")") -> {
          val vals = extractRangeStrings(trimmed.substring(7, trimmed.length - 1), grid, visited)
          vals.count { it.isNotBlank() }.toString()
        }
        upper.startsWith("COUNTIF(") && upper.endsWith(")") -> {
          evaluateCountIf(trimmed.substring(8, trimmed.length - 1), grid, visited)
        }
        upper.startsWith("SUMIF(") && upper.endsWith(")") -> {
          evaluateSumIf(trimmed.substring(6, trimmed.length - 1), grid, visited)
        }
        upper.startsWith("VLOOKUP(") && upper.endsWith(")") -> {
          evaluateVLookup(trimmed.substring(8, trimmed.length - 1), grid, visited)
        }
        upper.startsWith("ROUND(") && upper.endsWith(")") -> {
          val inner = trimmed.substring(6, trimmed.length - 1)
          val parts = splitTopLevelArgs(inner)
          val valExpr = parts.getOrNull(0)?.trim().orEmpty()
          val digits = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 6) ?: 0
          val v = resolveNumericArg(valExpr, grid, visited)
          if (v.isNaN() || v.isInfinite()) "#DIV/0!" else String.format(Locale.US, "%.${digits}f", v)
        }
        upper.startsWith("ABS(") && upper.endsWith(")") -> {
          val v = resolveNumericArg(trimmed.substring(4, trimmed.length - 1), grid, visited)
          formatNumber(abs(v))
        }
        upper.startsWith("SQRT(") && upper.endsWith(")") -> {
          val v = resolveNumericArg(trimmed.substring(5, trimmed.length - 1), grid, visited)
          if (v < 0.0) "#NUM!" else formatNumber(sqrt(v))
        }
        upper.startsWith("INT(") && upper.endsWith(")") -> {
          val v = resolveNumericArg(trimmed.substring(4, trimmed.length - 1), grid, visited)
          formatNumber(floor(v))
        }
        upper.startsWith("POWER(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(6, trimmed.length - 1))
          val base = resolveNumericArg(parts.getOrNull(0).orEmpty(), grid, visited)
          val exp = resolveNumericArg(parts.getOrNull(1).orEmpty(), grid, visited)
          formatNumber(base.pow(exp))
        }
        upper.startsWith("MOD(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(4, trimmed.length - 1))
          val a = resolveNumericArg(parts.getOrNull(0).orEmpty(), grid, visited)
          val b = resolveNumericArg(parts.getOrNull(1).orEmpty(), grid, visited)
          if (b == 0.0) "#DIV/0!" else formatNumber(a % b)
        }
        upper.startsWith("IF(") && upper.endsWith(")") -> {
          evaluateIfFormula(trimmed.substring(3, trimmed.length - 1), grid, visited)
        }
        upper.startsWith("AND(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(4, trimmed.length - 1))
          val ok = parts.all { evaluateCondition(it, grid, visited) }
          if (ok) "TRUE" else "FALSE"
        }
        upper.startsWith("OR(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(3, trimmed.length - 1))
          val ok = parts.any { evaluateCondition(it, grid, visited) }
          if (ok) "TRUE" else "FALSE"
        }
        upper.startsWith("CONCAT(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(7, trimmed.length - 1))
          parts.joinToString("") { resolveStringArg(it, grid, visited) }
        }
        upper.startsWith("CONCATENATE(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(12, trimmed.length - 1))
          parts.joinToString("") { resolveStringArg(it, grid, visited) }
        }
        upper.startsWith("UPPER(") && upper.endsWith(")") -> {
          resolveStringArg(trimmed.substring(6, trimmed.length - 1), grid, visited).uppercase(Locale.getDefault())
        }
        upper.startsWith("LOWER(") && upper.endsWith(")") -> {
          resolveStringArg(trimmed.substring(6, trimmed.length - 1), grid, visited).lowercase(Locale.getDefault())
        }
        upper.startsWith("TRIM(") && upper.endsWith(")") -> {
          resolveStringArg(trimmed.substring(5, trimmed.length - 1), grid, visited).trim()
        }
        upper.startsWith("LEN(") && upper.endsWith(")") -> {
          resolveStringArg(trimmed.substring(4, trimmed.length - 1), grid, visited).length.toString()
        }
        upper.startsWith("LEFT(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(5, trimmed.length - 1))
          val text = resolveStringArg(parts.getOrNull(0).orEmpty(), grid, visited)
          val count = resolveNumericArg(parts.getOrNull(1) ?: "1", grid, visited).toInt().coerceAtLeast(0)
          text.take(count)
        }
        upper.startsWith("RIGHT(") && upper.endsWith(")") -> {
          val parts = splitTopLevelArgs(trimmed.substring(6, trimmed.length - 1))
          val text = resolveStringArg(parts.getOrNull(0).orEmpty(), grid, visited)
          val count = resolveNumericArg(parts.getOrNull(1) ?: "1", grid, visited).toInt().coerceAtLeast(0)
          text.takeLast(count)
        }
        else -> {
          var propagatedError: String? = null
          val resolved = cellRefRegex.replace(trimmed) { match ->
            val targetCol = colIndex(match.groupValues[1])
            val targetRow = (match.groupValues[2].toIntOrNull() ?: 1) - 1
            val v = evaluateCell(targetRow, targetCol, grid, visited)
            if (v.startsWith("#")) {
              propagatedError = v
              "0"
            } else {
              v.toDoubleOrNull()?.toString() ?: "0"
            }
          }
          if (propagatedError != null) {
            propagatedError!!
          } else {
            val value = evalArithmetic(resolved)
            if (value.isNaN() || value.isInfinite()) "#DIV/0!" else formatNumber(value)
          }
        }
      }
    }.getOrDefault("#ERR!")
  }

  private fun splitTopLevelArgs(inner: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var depth = 0
    var inQuotes = false
    for (ch in inner) {
      when {
        ch == '"' -> {
          inQuotes = !inQuotes
          current.append(ch)
        }
        ch == '(' && !inQuotes -> {
          depth++
          current.append(ch)
        }
        ch == ')' && !inQuotes -> {
          depth = (depth - 1).coerceAtLeast(0)
          current.append(ch)
        }
        (ch == ',' || ch == ';') && depth == 0 && !inQuotes -> {
          result.add(current.toString().trim())
          current.clear()
        }
        else -> current.append(ch)
      }
    }
    if (current.isNotEmpty()) result.add(current.toString().trim())
    return result
  }

  private fun resolveNumericArg(arg: String, grid: List<List<String>>, visited: Set<Pair<Int, Int>>): Double {
    val trimmed = arg.trim()
    val evalStr = evaluateExpression(trimmed, grid, visited)
    return evalStr.toDoubleOrNull() ?: evalArithmetic(resolveCellRefs(trimmed, grid, visited))
  }

  private fun resolveStringArg(arg: String, grid: List<List<String>>, visited: Set<Pair<Int, Int>>): String {
    val trimmed = arg.trim()
    if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
      return trimmed.substring(1, trimmed.length - 1)
    }
    val singleMatch = cellRefRegex.matchEntire(trimmed)
    if (singleMatch != null) {
      val c = colIndex(singleMatch.groupValues[1])
      val r = (singleMatch.groupValues[2].toIntOrNull() ?: 1) - 1
      return evaluateCell(r, c, grid, visited)
    }
    return trimmed.trim('"')
  }

  private fun extractRangeStrings(
    arg: String,
    grid: List<List<String>>,
    visited: Set<Pair<Int, Int>>,
  ): List<String> {
    val vals = mutableListOf<String>()
    splitTopLevelArgs(arg).forEach { part ->
      val rangeMatch = rangeRegex.matchEntire(part)
      if (rangeMatch != null) {
        val c1 = colIndex(rangeMatch.groupValues[1])
        val r1 = (rangeMatch.groupValues[2].toIntOrNull() ?: 1) - 1
        val c2 = colIndex(rangeMatch.groupValues[3])
        val r2 = (rangeMatch.groupValues[4].toIntOrNull() ?: 1) - 1
        for (r in minOf(r1, r2)..maxOf(r1, r2)) {
          for (c in minOf(c1, c2)..maxOf(c1, c2)) {
            vals.add(evaluateCell(r, c, grid, visited))
          }
        }
      } else {
        vals.add(resolveStringArg(part, grid, visited))
      }
    }
    return vals
  }

  private fun extractRangeNumbers(
    arg: String,
    grid: List<List<String>>,
    visited: Set<Pair<Int, Int>>,
  ): List<Double> {
    val nums = mutableListOf<Double>()
    splitTopLevelArgs(arg).forEach { part ->
      val rangeMatch = rangeRegex.matchEntire(part)
      if (rangeMatch != null) {
        val c1 = colIndex(rangeMatch.groupValues[1])
        val r1 = (rangeMatch.groupValues[2].toIntOrNull() ?: 1) - 1
        val c2 = colIndex(rangeMatch.groupValues[3])
        val r2 = (rangeMatch.groupValues[4].toIntOrNull() ?: 1) - 1
        for (r in minOf(r1, r2)..maxOf(r1, r2)) {
          for (c in minOf(c1, c2)..maxOf(c1, c2)) {
            evaluateCell(r, c, grid, visited).toDoubleOrNull()?.let { nums.add(it) }
          }
        }
      } else {
        val singleMatch = cellRefRegex.matchEntire(part)
        if (singleMatch != null) {
          val c = colIndex(singleMatch.groupValues[1])
          val r = (singleMatch.groupValues[2].toIntOrNull() ?: 1) - 1
          evaluateCell(r, c, grid, visited).toDoubleOrNull()?.let { nums.add(it) }
        } else {
          part.toDoubleOrNull()?.let { nums.add(it) }
        }
      }
    }
    return nums
  }

  private fun matchesCriteria(cellVal: String, criteriaRaw: String): Boolean {
    val criteria = criteriaRaw.trim().trim('"')
    val ops = listOf(">=", "<=", "<>", "!=", "=", ">", "<")
    val op = ops.firstOrNull { criteria.startsWith(it) }
    return if (op != null) {
      val target = criteria.removePrefix(op).trim()
      val cellNum = cellVal.toDoubleOrNull()
      val targetNum = target.toDoubleOrNull()
      if (cellNum != null && targetNum != null) {
        when (op) {
          ">=" -> cellNum >= targetNum
          "<=" -> cellNum <= targetNum
          "<>", "!=" -> cellNum != targetNum
          "=" -> cellNum == targetNum
          ">" -> cellNum > targetNum
          "<" -> cellNum < targetNum
          else -> false
        }
      } else {
        when (op) {
          "=" -> cellVal.equals(target, ignoreCase = true)
          "<>", "!=" -> !cellVal.equals(target, ignoreCase = true)
          else -> false
        }
      }
    } else {
      val cellNum = cellVal.toDoubleOrNull()
      val critNum = criteria.toDoubleOrNull()
      if (cellNum != null && critNum != null) cellNum == critNum
      else cellVal.equals(criteria, ignoreCase = true)
    }
  }

  private fun evaluateCountIf(inner: String, grid: List<List<String>>, visited: Set<Pair<Int, Int>>): String {
    val parts = splitTopLevelArgs(inner)
    if (parts.size < 2) return "#ERR!"
    val values = extractRangeStrings(parts[0], grid, visited)
    val criteria = resolveStringArg(parts[1], grid, visited)
    return values.count { matchesCriteria(it, criteria) }.toString()
  }

  private fun evaluateSumIf(inner: String, grid: List<List<String>>, visited: Set<Pair<Int, Int>>): String {
    val parts = splitTopLevelArgs(inner)
    if (parts.size < 2) return "#ERR!"
    val checkValues = extractRangeStrings(parts[0], grid, visited)
    val criteria = resolveStringArg(parts[1], grid, visited)
    val sumValues = if (parts.size >= 3) extractRangeStrings(parts[2], grid, visited) else checkValues
    var sum = 0.0
    checkValues.forEachIndexed { idx, v ->
      if (matchesCriteria(v, criteria)) {
        sum += sumValues.getOrNull(idx)?.toDoubleOrNull() ?: 0.0
      }
    }
    return formatNumber(sum)
  }

  private fun evaluateVLookup(inner: String, grid: List<List<String>>, visited: Set<Pair<Int, Int>>): String {
    val parts = splitTopLevelArgs(inner)
    if (parts.size < 3) return "#ERR!"
    val lookupVal = resolveStringArg(parts[0], grid, visited)
    val rangeMatch = rangeRegex.matchEntire(parts[1].trim()) ?: return "#REF!"
    val colIdxOffset = (resolveNumericArg(parts[2], grid, visited).toInt() - 1).coerceAtLeast(0)
    val c1 = colIndex(rangeMatch.groupValues[1])
    val r1 = (rangeMatch.groupValues[2].toIntOrNull() ?: 1) - 1
    val c2 = colIndex(rangeMatch.groupValues[3])
    val r2 = (rangeMatch.groupValues[4].toIntOrNull() ?: 1) - 1
    val minC = minOf(c1, c2)
    val maxC = maxOf(c1, c2)
    val targetCol = minC + colIdxOffset
    if (targetCol > maxC) return "#REF!"
    for (r in minOf(r1, r2)..maxOf(r1, r2)) {
      val firstColVal = evaluateCell(r, minC, grid, visited)
      if (firstColVal.equals(lookupVal, ignoreCase = true) ||
        (firstColVal.toDoubleOrNull() != null && firstColVal.toDoubleOrNull() == lookupVal.toDoubleOrNull())
      ) {
        return evaluateCell(r, targetCol, grid, visited)
      }
    }
    return "#N/A"
  }

  private fun resolveCellRefs(
    expr: String,
    grid: List<List<String>>,
    visited: Set<Pair<Int, Int>>,
  ): String = cellRefRegex.replace(expr) { match ->
    val targetCol = colIndex(match.groupValues[1])
    val targetRow = (match.groupValues[2].toIntOrNull() ?: 1) - 1
    evaluateCell(targetRow, targetCol, grid, visited).toDoubleOrNull()?.toString() ?: "0"
  }

  private fun evaluateCondition(
    cond: String,
    grid: List<List<String>>,
    visited: Set<Pair<Int, Int>>,
  ): Boolean {
    val ops = listOf(">=", "<=", "<>", "!=", "=", ">", "<")
    val op = ops.firstOrNull { cond.contains(it) } ?: return false
    val sides = cond.split(op, limit = 2)
    if (sides.size < 2) return false
    val leftRaw = sides[0].trim()
    val rightRaw = sides[1].trim()
    val leftStr = resolveStringArg(leftRaw, grid, visited)
    val rightStr = resolveStringArg(rightRaw, grid, visited)
    val leftNum = if (leftRaw.startsWith("\"")) null else leftStr.toDoubleOrNull()
      ?: runCatching { evalArithmetic(resolveCellRefs(leftRaw, grid, visited)) }.getOrNull()
    val rightNum = if (rightRaw.startsWith("\"")) null else rightStr.toDoubleOrNull()
      ?: runCatching { evalArithmetic(resolveCellRefs(rightRaw, grid, visited)) }.getOrNull()

    return if (leftNum != null && rightNum != null && !leftRaw.startsWith("\"") && !rightRaw.startsWith("\"")) {
      when (op) {
        ">=" -> leftNum >= rightNum
        "<=" -> leftNum <= rightNum
        "<>", "!=" -> leftNum != rightNum
        "=" -> leftNum == rightNum
        ">" -> leftNum > rightNum
        "<" -> leftNum < rightNum
        else -> false
      }
    } else {
      when (op) {
        "=" -> leftStr.equals(rightStr, ignoreCase = true)
        "<>", "!=" -> !leftStr.equals(rightStr, ignoreCase = true)
        else -> false
      }
    }
  }

  private fun evaluateIfFormula(
    inner: String,
    grid: List<List<String>>,
    visited: Set<Pair<Int, Int>>,
  ): String {
    val parts = splitTopLevelArgs(inner)
    if (parts.size < 3) return "#ERR!"
    val matched = evaluateCondition(parts[0], grid, visited)
    val chosen = if (matched) parts[1] else parts[2]
    return if (chosen.startsWith("\"") && chosen.endsWith("\"")) {
      chosen.trim('"')
    } else if (chosen.contains("(") || chosen.any { it in "+-*/" }) {
      evaluateExpression(chosen, grid, visited)
    } else {
      resolveStringArg(chosen, grid, visited)
    }
  }

  private fun colIndex(letters: String): Int {
    var col = 0
    for (ch in letters.uppercase(Locale.US)) {
      col = col * 26 + (ch - 'A' + 1)
    }
    return (col - 1).coerceAtLeast(0)
  }

  private fun evalArithmetic(expr: String): Double = ArithmeticParser(expr.replace(" ", "")).parseExpression()

  private class ArithmeticParser(private val clean: String) {
    private var pos = 0

    fun parseExpression(): Double {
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
          else -> return x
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
          else -> return x
        }
      }
      return x
    }

    private fun parsePower(): Double {
      var x = parseFactor()
      while (pos < clean.length && clean[pos] == '^') {
        pos++
        x = x.pow(parseFactor())
      }
      return x
    }

    private fun parseFactor(): Double {
      if (pos < clean.length && clean[pos] == '+') {
        pos++
        return parseFactor()
      }
      if (pos < clean.length && clean[pos] == '-') {
        pos++
        return -parseFactor()
      }
      if (pos < clean.length && clean[pos] == '(') {
        pos++
        val x = parseExpression()
        if (pos < clean.length && clean[pos] == ')') pos++
        return x
      }
      val start = pos
      while (pos < clean.length && (clean[pos].isDigit() || clean[pos] == '.')) {
        pos++
      }
      if (start == pos) return 0.0
      return clean.substring(start, pos).toDoubleOrNull() ?: 0.0
    }
  }

  fun formatDisplayValue(
    rawOrEvaluated: String,
    format: CellNumberFormat,
    decimalPlaces: Int = 2,
  ): String {
    val num = rawOrEvaluated.toDoubleOrNull() ?: return rawOrEvaluated
    val dec = decimalPlaces.coerceIn(0, 4)
    val decPattern = if (dec == 0) "#,##0" else "#,##0." + "0".repeat(dec)
    return when (format) {
      CellNumberFormat.GENERAL -> formatNumber(num)
      CellNumberFormat.DECIMAL -> DecimalFormat(decPattern).format(num)
      CellNumberFormat.CURRENCY -> "${DecimalFormat("#,##0").format(num)} đ"
      CellNumberFormat.PERCENT -> "${DecimalFormat(if (dec == 0) "0" else "0." + "#".repeat(dec)).format(num * 100)}%"
      CellNumberFormat.ACCOUNTING -> "₫ ${DecimalFormat("#,##0").format(num)}"
      CellNumberFormat.INTEGER -> DecimalFormat("#,##0").format(num)
    }
  }

  fun formatNumber(num: Double): String {
    if (num.isNaN() || num.isInfinite()) return "#DIV/0!"
    val longVal = num.toLong()
    return if (num == longVal.toDouble()) {
      longVal.toString()
    } else {
      DecimalFormat("0.##").format(num)
    }
  }
}
