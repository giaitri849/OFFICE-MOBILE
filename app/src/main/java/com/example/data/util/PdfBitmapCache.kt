package com.example.data.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.annotation.Keep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Keep
enum class PdfReadingTheme(val labelVi: String) {
  LIGHT("Sáng"),
  SEPIA("Giấy vàng (Sepia)"),
  NIGHT("Ban đêm"),
}

/**
 * Memory-safe LRU bitmap cache capped at ~1/6 of max heap memory so high-DPI zoomed PDF pages
 * stay razor-sharp without triggering OutOfMemoryError.
 */
@Keep
object PdfBitmapMemoryCache {
  private val maxCacheKb: Int = run {
    val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
    (maxMemoryKb / 6).coerceAtLeast(8 * 1024)
  }

  private val cache = object : LruCache<String, Bitmap>(maxCacheKb) {
    override fun sizeOf(key: String, value: Bitmap): Int {
      return (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
  }

  @Synchronized
  fun get(key: String): Bitmap? {
    val bmp = cache.get(key)
    return if (bmp != null && !bmp.isRecycled) bmp else null
  }

  @Synchronized
  fun put(key: String, bitmap: Bitmap) {
    if (!bitmap.isRecycled) {
      cache.put(key, bitmap)
    }
  }

  @Synchronized
  fun evictDocument(filePath: String) {
    val snapshot = cache.snapshot()
    for (key in snapshot.keys) {
      if (key.startsWith("$filePath|")) {
        cache.remove(key)
      }
    }
  }
}

@Keep
class PdfHighDpiSession(private val file: File) {
  private val mutex = Mutex()
  private var pfd: ParcelFileDescriptor? = null
  private var renderer: PdfRenderer? = null
  private var isClosed = false

  fun cacheKey(pageIndex: Int, widthPx: Int, theme: PdfReadingTheme): String {
    return "${file.absolutePath}|p=$pageIndex|w=$widthPx|t=${theme.name}"
  }

  suspend fun getOrRenderPage(
    pageIndex: Int,
    targetWidthPx: Int,
    theme: PdfReadingTheme = PdfReadingTheme.LIGHT,
  ): Bitmap? = withContext(Dispatchers.IO) {
    val safeW = targetWidthPx.coerceIn(720, 4096)
    val key = cacheKey(pageIndex, safeW, theme)
    PdfBitmapMemoryCache.get(key)?.let { return@withContext it }

    // Check if base LIGHT bitmap is already cached to avoid re-running PdfRenderer when only theme changes
    val lightKey = cacheKey(pageIndex, safeW, PdfReadingTheme.LIGHT)
    val baseLight = PdfBitmapMemoryCache.get(lightKey) ?: mutex.withLock {
      if (isClosed) return@withLock null
      PdfBitmapMemoryCache.get(lightKey)?.let { return@withLock it }
      runCatching {
        if (renderer == null) {
          val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
          pfd = descriptor
          renderer = PdfRenderer(descriptor)
        }
        val activeRenderer = renderer ?: return@withLock null
        if (pageIndex !in 0 until activeRenderer.pageCount) return@withLock null
        activeRenderer.openPage(pageIndex).use { page ->
          val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
          // Cap total pixel count to ~10.5MP to prevent OOM on extreme aspect ratios
          val maxAllowedW = kotlin.math.sqrt(10_500_000f / aspect.coerceAtLeast(0.25f)).roundToInt()
          val finalW = minOf(safeW, maxAllowedW).coerceIn(480, 4096)
          val finalH = (finalW * aspect).roundToInt().coerceIn(200, 5600)
          val bitmap = Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888)
          bitmap.eraseColor(android.graphics.Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          PdfBitmapMemoryCache.put(lightKey, bitmap)
          bitmap
        }
      }.getOrNull()
    } ?: return@withContext null

    if (theme == PdfReadingTheme.LIGHT) {
      return@withContext baseLight
    }

    val themed = runCatching {
      applyThemeFilter(baseLight, theme)
    }.getOrDefault(baseLight)
    PdfBitmapMemoryCache.put(key, themed)
    themed
  }

  private fun applyThemeFilter(source: Bitmap, theme: PdfReadingTheme): Bitmap {
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val matrix = when (theme) {
      PdfReadingTheme.LIGHT -> return source
      PdfReadingTheme.SEPIA -> ColorMatrix(
        floatArrayOf(
          0.95f, 0.03f, 0.0f, 0f, 3f,
          0.02f, 0.90f, 0.02f, 0f, 0f,
          0.0f, 0.04f, 0.78f, 0f, -8f,
          0f, 0f, 0f, 1f, 0f,
        )
      )
      PdfReadingTheme.NIGHT -> ColorMatrix(
        floatArrayOf(
          -0.88f, 0f, 0f, 0f, 240f,
          0f, -0.88f, 0f, 0f, 242f,
          0f, 0f, -0.88f, 0f, 246f,
          0f, 0f, 0f, 1f, 0f,
        )
      )
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      colorFilter = ColorMatrixColorFilter(matrix)
    }
    canvas.drawBitmap(source, 0f, 0f, paint)
    return out
  }

  fun close() {
    isClosed = true
    runCatching { renderer?.close() }
    runCatching { pfd?.close() }
    renderer = null
    pfd = null
  }
}
