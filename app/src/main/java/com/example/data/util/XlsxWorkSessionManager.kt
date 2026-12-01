package com.example.data.util

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class SerializedBorderEdge(
  val style: String = "thin",
  val colorHex: String = "#D1D5DB",
)

@Serializable
data class SerializedCellStyle(
  val fontFamily: String? = null,
  val fontSizePt: Float = 11f,
  val isBold: Boolean = false,
  val isItalic: Boolean = false,
  val isUnderline: Boolean = false,
  val isStrike: Boolean = false,
  val textColorHex: String = "#111827",
  val fillColorHex: String? = null,
  val horizontalAlign: String? = null,
  val verticalAlign: String = "bottom",
  val wrapText: Boolean = false,
  val borderTop: SerializedBorderEdge? = null,
  val borderRight: SerializedBorderEdge? = null,
  val borderBottom: SerializedBorderEdge? = null,
  val borderLeft: SerializedBorderEdge? = null,
  val numFmtId: Int = 0,
  val formatCode: String? = null,
)

@Serializable
data class SerializedCell(
  val row: Int,
  val col: Int,
  val address: String,
  val displayText: String,
  val formula: String? = null,
  val rawValue: String = "",
  val isNumeric: Boolean = false,
  val styleIndex: Int = 0,
  val isForceText: Boolean = false,
)

@Serializable
data class SerializedMergeRegion(
  val startRow: Int,
  val startCol: Int,
  val endRow: Int,
  val endCol: Int,
)

@Serializable
data class SerializedWorksheet(
  val name: String,
  val sheetIndex: Int,
  val rowCount: Int,
  val colCount: Int,
  val frozenRows: Int = 0,
  val frozenCols: Int = 0,
  val colWidthsPx: Map<Int, Int> = emptyMap(),
  val rowHeightsPx: Map<Int, Int> = emptyMap(),
  val hiddenRows: List<Int> = emptyList(),
  val hiddenCols: List<Int> = emptyList(),
  val merges: List<SerializedMergeRegion> = emptyList(),
  val cells: List<SerializedCell> = emptyList(),
  val defaultColWidthPx: Int = 64,
  val defaultRowHeightPx: Int = 24,
  val xmlEntryPath: String? = null,
  val isModified: Boolean = false,
)

@Serializable
data class XlsxWorkSession(
  val sessionId: String,
  val docId: String,
  val fileName: String,
  val sourceUri: String,
  val localOfflinePath: String? = null,
  val sourceType: String = "LOCAL", // LOCAL, GOOGLE_DRIVE, SHARED_LINK
  val driveFileId: String? = null,
  val lastEditedMillis: Long = System.currentTimeMillis(),
  val activeSheetIndex: Int = 0,
  val scrollX: Int = 0,
  val scrollY: Int = 0,
  val originalStyleCount: Int = 1,
  val appendedStyles: List<SerializedCellStyle> = emptyList(),
  val isDate1904: Boolean = false,
  val modifiedSheetIndices: List<Int> = emptyList(),
  val sheets: List<SerializedWorksheet> = emptyList(),
)

data class XlsxWorkSessionSummary(
  val sessionId: String,
  val docId: String,
  val fileName: String,
  val sourceUri: String,
  val sourceType: String,
  val activeSheetName: String,
  val lastEditedMillis: Long,
  val modifiedSheetCount: Int,
)

/**
 * Pure-Kotlin Auto-Save Work Session manager stored in `filesDir/excel_sessions/{sessionId}.json`.
 * - Deterministic sessionId = SHA-256(sourceUri + "|" + fileName).
 * - Atomic JSON write (.tmp -> rename) so draft sessions are never corrupted on crash or process kill.
 * - Enables instant resume from Home ("Phiên làm việc đang dở") or on re-opening the file.
 */
object XlsxWorkSessionManager {
  const val SESSIONS_DIR_NAME = "excel_sessions"

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun sessionsDir(filesDir: File): File =
    File(filesDir, SESSIONS_DIR_NAME).apply { mkdirs() }

  fun computeSessionId(sourceUri: String, fileName: String): String {
    val input = "${sourceUri.trim()}|${fileName.trim()}"
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(Locale.US, it) }
  }

  fun sessionFile(filesDir: File, sessionId: String): File {
    val safeId = sessionId.replace(Regex("[^a-fA-F0-9_-]"), "").ifBlank { "default" }
    return File(sessionsDir(filesDir), "$safeId.json")
  }

  fun createSessionSnapshot(
    sessionId: String,
    docId: String,
    fileName: String,
    sourceUri: String,
    localOfflinePath: String?,
    sourceType: String,
    driveFileId: String?,
    workbook: XlsxWorkbookDocument,
    modifiedSheetIndices: Set<Int>,
    activeSheetIndex: Int,
    scrollX: Int = 0,
    scrollY: Int = 0,
  ): XlsxWorkSession {
    val origCount = workbook.originalStyleCount.coerceIn(0, workbook.styles.size)
    val appended = workbook.styles.drop(origCount).map { it.toSerialized() }

    val serializedSheets = workbook.sheets.mapIndexed { idx, ws ->
      val isMod = idx in modifiedSheetIndices || ws.xmlEntryPath == null
      val flatCells = if (isMod) {
        val list = ArrayList<SerializedCell>(256)
        for ((_, rowMap) in ws.cellsByRow) {
          for ((_, cell) in rowMap) {
            list.add(
              SerializedCell(
                row = cell.row,
                col = cell.col,
                address = cell.address,
                displayText = cell.displayText,
                formula = cell.formula,
                rawValue = cell.rawValue,
                isNumeric = cell.isNumeric,
                styleIndex = cell.styleIndex,
                isForceText = cell.isForceText,
              ),
            )
          }
        }
        list
      } else {
        emptyList()
      }

      SerializedWorksheet(
        name = ws.name,
        sheetIndex = idx,
        rowCount = ws.rowCount,
        colCount = ws.colCount,
        frozenRows = ws.frozenRows,
        frozenCols = ws.frozenCols,
        colWidthsPx = if (isMod) ws.colWidthsPx else emptyMap(),
        rowHeightsPx = if (isMod) ws.rowHeightsPx else emptyMap(),
        hiddenRows = if (isMod) ws.hiddenRows.toList() else emptyList(),
        hiddenCols = if (isMod) ws.hiddenCols.toList() else emptyList(),
        merges = if (isMod) ws.merges.map { SerializedMergeRegion(it.startRow, it.startCol, it.endRow, it.endCol) } else emptyList(),
        cells = flatCells,
        defaultColWidthPx = ws.defaultColWidthPx,
        defaultRowHeightPx = ws.defaultRowHeightPx,
        xmlEntryPath = ws.xmlEntryPath,
        isModified = isMod,
      )
    }

    return XlsxWorkSession(
      sessionId = sessionId,
      docId = docId,
      fileName = fileName,
      sourceUri = sourceUri,
      localOfflinePath = localOfflinePath,
      sourceType = sourceType,
      driveFileId = driveFileId,
      lastEditedMillis = System.currentTimeMillis(),
      activeSheetIndex = activeSheetIndex.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0)),
      scrollX = scrollX,
      scrollY = scrollY,
      originalStyleCount = origCount,
      appendedStyles = appended,
      isDate1904 = workbook.isDate1904,
      modifiedSheetIndices = modifiedSheetIndices.sorted(),
      sheets = serializedSheets,
    )
  }

  fun saveSession(filesDir: File, session: XlsxWorkSession): Result<File> = runCatching {
    val target = sessionFile(filesDir, session.sessionId)
    val tmp = File(target.parentFile, "${target.name}.tmp")
    val encoded = json.encodeToString(session)
    tmp.writeText(encoded, Charsets.UTF_8)
    if (target.exists()) target.delete()
    if (!tmp.renameTo(target)) {
      tmp.copyTo(target, overwrite = true)
      tmp.delete()
    }
    target
  }

  fun loadSession(filesDir: File, sessionId: String): XlsxWorkSession? {
    val file = sessionFile(filesDir, sessionId)
    if (!file.exists() || !file.isFile) return null
    return runCatching {
      json.decodeFromString<XlsxWorkSession>(file.readText(Charsets.UTF_8))
    }.getOrNull()
  }

  fun listSessionSummaries(filesDir: File): List<XlsxWorkSessionSummary> {
    val dir = sessionsDir(filesDir)
    val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
    return files.mapNotNull { file ->
      runCatching {
        val s = json.decodeFromString<XlsxWorkSession>(file.readText(Charsets.UTF_8))
        val activeName = s.sheets.getOrNull(s.activeSheetIndex)?.name
          ?: s.sheets.firstOrNull()?.name
          ?: "Sheet1"
        XlsxWorkSessionSummary(
          sessionId = s.sessionId,
          docId = s.docId,
          fileName = s.fileName,
          sourceUri = s.sourceUri,
          sourceType = s.sourceType,
          activeSheetName = activeName,
          lastEditedMillis = s.lastEditedMillis,
          modifiedSheetCount = s.modifiedSheetIndices.size.coerceAtLeast(1),
        )
      }.getOrNull()
    }.sortedByDescending { it.lastEditedMillis }
  }

  fun deleteSession(filesDir: File, sessionId: String): Boolean {
    val file = sessionFile(filesDir, sessionId)
    return runCatching { if (file.exists()) file.delete() else true }.getOrDefault(false)
  }

  /**
   * Restores a saved [session] cleanly on top of the parsed [originalWorkbook], preserving
   * all untouched sheets & original styles while replaying every modified/new sheet & appended style.
   */
  fun restoreWorkbook(
    session: XlsxWorkSession,
    originalWorkbook: XlsxWorkbookDocument,
  ): Pair<XlsxWorkbookDocument, Set<Int>> {
    val baseStyles = originalWorkbook.styles.take(session.originalStyleCount.coerceIn(0, originalWorkbook.styles.size))
    val restoredStyles = baseStyles + session.appendedStyles.map { it.toModel() }

    val origByPath = originalWorkbook.sheets.mapNotNull { ws -> ws.xmlEntryPath?.let { it to ws } }.toMap()
    val restoredSheets = session.sheets.mapIndexed { idx, ser ->
      if (ser.isModified) {
        val cellsByRow = LinkedHashMap<Int, MutableMap<Int, XlsxCell>>()
        for (c in ser.cells) {
          cellsByRow.getOrPut(c.row) { HashMap() }[c.col] = XlsxCell(
            row = c.row,
            col = c.col,
            address = c.address,
            displayText = c.displayText,
            formula = c.formula,
            rawValue = c.rawValue,
            isNumeric = c.isNumeric,
            styleIndex = c.styleIndex.coerceIn(0, (restoredStyles.size - 1).coerceAtLeast(0)),
            isForceText = c.isForceText,
          )
        }
        XlsxWorksheet(
          name = ser.name,
          sheetIndex = idx,
          rowCount = ser.rowCount.coerceAtLeast(1),
          colCount = ser.colCount.coerceAtLeast(1),
          frozenRows = ser.frozenRows,
          frozenCols = ser.frozenCols,
          colWidthsPx = ser.colWidthsPx,
          rowHeightsPx = ser.rowHeightsPx,
          hiddenRows = ser.hiddenRows.toSet(),
          hiddenCols = ser.hiddenCols.toSet(),
          merges = ser.merges.map { XlsxMergeRegion(it.startRow, it.startCol, it.endRow, it.endCol) },
          cellsByRow = cellsByRow,
          defaultColWidthPx = ser.defaultColWidthPx,
          defaultRowHeightPx = ser.defaultRowHeightPx,
          xmlEntryPath = ser.xmlEntryPath,
        )
      } else {
        val matched = (ser.xmlEntryPath?.let { origByPath[it] } ?: originalWorkbook.sheets.getOrNull(idx))
        matched?.copy(name = ser.name, sheetIndex = idx) ?: XlsxWorksheet(
          name = ser.name,
          sheetIndex = idx,
          rowCount = ser.rowCount.coerceAtLeast(1),
          colCount = ser.colCount.coerceAtLeast(1),
          xmlEntryPath = ser.xmlEntryPath,
        )
      }
    }

    val restoredWb = originalWorkbook.copy(
      sheets = restoredSheets.ifEmpty { originalWorkbook.sheets },
      styles = restoredStyles.ifEmpty { originalWorkbook.styles },
      originalStyleCount = originalWorkbook.styles.size,
    )
    return restoredWb to session.modifiedSheetIndices.toSet()
  }

  fun formatSessionTime(millis: Long): String =
    SimpleDateFormat("HH:mm dd/MM/yyyy", Locale("vi", "VN")).format(Date(millis))

  private fun XlsxCellStyle.toSerialized(): SerializedCellStyle = SerializedCellStyle(
    fontFamily = fontFamily,
    fontSizePt = fontSizePt,
    isBold = isBold,
    isItalic = isItalic,
    isUnderline = isUnderline,
    isStrike = isStrike,
    textColorHex = textColorHex,
    fillColorHex = fillColorHex,
    horizontalAlign = horizontalAlign,
    verticalAlign = verticalAlign,
    wrapText = wrapText,
    borderTop = borderTop?.let { SerializedBorderEdge(it.style, it.colorHex) },
    borderRight = borderRight?.let { SerializedBorderEdge(it.style, it.colorHex) },
    borderBottom = borderBottom?.let { SerializedBorderEdge(it.style, it.colorHex) },
    borderLeft = borderLeft?.let { SerializedBorderEdge(it.style, it.colorHex) },
    numFmtId = numFmtId,
    formatCode = formatCode,
  )

  private fun SerializedCellStyle.toModel(): XlsxCellStyle = XlsxCellStyle(
    fontFamily = fontFamily,
    fontSizePt = fontSizePt,
    isBold = isBold,
    isItalic = isItalic,
    isUnderline = isUnderline,
    isStrike = isStrike,
    textColorHex = textColorHex,
    fillColorHex = fillColorHex,
    horizontalAlign = horizontalAlign,
    verticalAlign = verticalAlign,
    wrapText = wrapText,
    borderTop = borderTop?.let { XlsxBorderEdge(it.style, it.colorHex) },
    borderRight = borderRight?.let { XlsxBorderEdge(it.style, it.colorHex) },
    borderBottom = borderBottom?.let { XlsxBorderEdge(it.style, it.colorHex) },
    borderLeft = borderLeft?.let { XlsxBorderEdge(it.style, it.colorHex) },
    numFmtId = numFmtId,
    formatCode = formatCode,
  )
}
