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
 * Prevents recurring `aw_browser_terminator.cc Renderer process crash detected (code -1)` crashes
 * caused by virtualized GPU compositing (emulators / SwiftShader), low-RAM LMK kills, or double-destroy.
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
   * Returns true if WebView should render using software layer compositing from the very first frame
   * (avoids GPU/Viz renderer process crashes on emulators, virtual GPUs, or after any prior crash).
   */
  fun shouldUseSoftwareLayer(context: Context): Boolean {
    if (forceSoftwareLayer.get()) return true
    if (isVirtualOrEmulatorDevice() || isLowRamDevice(context)) {
      forceSoftwareLayer.set(true)
      return true
    }
    return false
  }

  /**
   * Returns true when Chromium's WebView renderer has proven unstable in this app session,
   * allowing offline viewers (Excel/PowerPoint) to switch directly to native Compose rendering.
   */
  fun shouldPreferNativeFallback(): Boolean = totalRendererCrashes.get() >= 2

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
        // Waive importance when not visible so Android unbinds cleanly instead of SIGKILLing (-1)
        webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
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
