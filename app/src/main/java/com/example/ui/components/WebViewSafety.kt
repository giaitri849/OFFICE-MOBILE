package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Process-wide Chromium WebView stability manager.
 * Prevents `aw_browser_terminator.cc Renderer process crash detected (code -1)` crashes caused by:
 * - Virtualized GPU / Cuttlefish / SwiftShader emulators where Chromium's sandboxed renderer crashes.
 * - Premature LMK/ActivityManager renderer kills from `waivedWhenNotVisible = true`.
 * - Double-destroy or repeated WebView respawns after an initial renderer failure.
 */
object WebViewSafety {
  private val forceSoftwareLayer = AtomicBoolean(false)
  private val totalRendererCrashes = AtomicInteger(0)
  private val destroyedWebViews = Collections.synchronizedSet(
    Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())
  )

  fun isVirtualOrEmulatorDevice(): Boolean {
    val fingerprint = Build.FINGERPRINT.lowercase(Locale.US)
    val model = Build.MODEL.lowercase(Locale.US)
    val product = Build.PRODUCT.lowercase(Locale.US)
    val hardware = Build.HARDWARE.lowercase(Locale.US)
    val manufacturer = Build.MANUFACTURER.lowercase(Locale.US)
    val brand = Build.BRAND.lowercase(Locale.US)
    val device = Build.DEVICE.lowercase(Locale.US)

    return fingerprint.startsWith("generic") ||
      fingerprint.startsWith("unknown") ||
      fingerprint.contains("emulator") ||
      fingerprint.contains("test-keys") ||
      model.contains("google_sdk") ||
      model.contains("emulator") ||
      model.contains("android sdk built for") ||
      model.contains("cuttlefish") ||
      hardware.contains("goldfish") ||
      hardware.contains("ranchu") ||
      hardware.contains("cutf_cvm") ||
      manufacturer.contains("genymotion") ||
      product.contains("sdk_gphone") ||
      product.contains("emulator") ||
      product.contains("simulator") ||
      product.contains("vsoc") ||
      (brand.startsWith("generic") && device.startsWith("generic"))
  }

  fun isLowRamDevice(context: Context): Boolean {
    val am = runCatching { context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
    return am?.isLowRamDevice == true
  }

  /**
   * Returns true if a newly created WebView should use software layer compositing
   * (only after a prior renderer crash or on explicitly low-RAM devices, avoiding unnecessary
   * oversized software bitmap allocations on healthy physical hardware).
   */
  fun shouldUseSoftwareLayer(context: Context): Boolean {
    if (forceSoftwareLayer.get()) return true
    if (isLowRamDevice(context)) {
      forceSoftwareLayer.set(true)
      return true
    }
    return false
  }

  /**
   * Returns true when offline document viewers (Word, Excel, PowerPoint) should render directly
   * with our native Jetpack Compose PC-layout engines instead of spawning Chromium's sandboxed
   * renderer process:
   * - On virtualized/cloud emulators (Cuttlefish/SwiftShader/AVD), Chromium's sandboxed renderer
   *   terminates with `code -1`; using native Compose immediately guarantees 0 renderer crashes.
   * - On physical devices, WebView runs by default and switches immediately to native Compose
   *   after the very first crash (`>= 1`) so no second crash can occur.
   */
  fun shouldPreferNativeFallback(): Boolean =
    isVirtualOrEmulatorDevice() || totalRendererCrashes.get() >= 1

  fun hasRendererCrashed(): Boolean = totalRendererCrashes.get() > 0

  fun recordRendererCrash(): Int {
    forceSoftwareLayer.set(true)
    return totalRendererCrashes.incrementAndGet()
  }

  fun configureRendererSafety(webView: WebView, useSoftwareLayer: Boolean) {
    if (useSoftwareLayer) {
      webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching {
        // Keep RENDERER_PRIORITY_IMPORTANT even when temporarily obscured (dialogs, mode switches,
        // Compose layout transitions) so Android does not SIGKILL (-1) the renderer process.
        webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
      }
    }
  }

  /**
   * Idempotent teardown for Android WebView.
   * Guarantees destroy() is invoked at most once even if both onRenderProcessGone and onRelease trigger.
   */
  fun safeDestroyWebView(
    wv: WebView,
    jsBridgeName: String? = null,
    rendererAlreadyGone: Boolean = false,
  ) {
    if (!destroyedWebViews.add(wv)) return
    runCatching {
      if (!rendererAlreadyGone) {
        wv.stopLoading()
        wv.onPause()
      }
      if (!jsBridgeName.isNullOrBlank()) {
        wv.removeJavascriptInterface(jsBridgeName)
      }
      wv.webChromeClient = null
      wv.webViewClient = WebViewClient()
      (wv.parent as? ViewGroup)?.removeView(wv)
      wv.removeAllViews()
      wv.destroy()
    }
  }
}
