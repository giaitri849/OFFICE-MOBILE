package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.model.DocumentType
import com.example.data.util.SharedLinkParser
import com.example.ui.components.WebViewSafety

private const val DESKTOP_CHROME_USER_AGENT =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewerScreen(
  url: String,
  title: String,
  docType: DocumentType,
  driveFileId: String?,
  onBack: () -> Unit,
  onOpenInExternalApp: (String) -> Unit,
  onDownloadOffline: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val isAllowedUrl = remember(url) { SharedLinkParser.isTrustedWebViewUrl(url) }
  var progress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var desktopMode by remember(docType) { mutableStateOf(false) }
  var defaultUserAgent by remember { mutableStateOf<String?>(null) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var lastRequestedUrl by remember(url) { mutableStateOf<String?>(null) }
  var showRecoveryFallback by remember(url) {
    mutableStateOf(WebViewSafety.shouldPreferNativeFallback())
  }
  var webViewInstanceKey by remember(url) { mutableIntStateOf(0) }
  var useSoftwareLayer by remember(url) {
    mutableStateOf(WebViewSafety.shouldUseSoftwareLayer(context))
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("web_viewer_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
            )
          }
        },
        title = {
          Column {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${docType.labelVi} • ${if (desktopMode) "Chế độ PC" else "Di động"}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = {
              desktopMode = !desktopMode
              webViewRef?.let { wv ->
                wv.settings.userAgentString = if (desktopMode) DESKTOP_CHROME_USER_AGENT else defaultUserAgent
                wv.settings.useWideViewPort = true
                wv.settings.loadWithOverviewMode = true
                wv.reload()
              }
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("web_viewer_desktop_toggle"),
          ) {
            Icon(
              imageVector = if (desktopMode) Icons.Rounded.DesktopWindows else Icons.Rounded.PhoneAndroid,
              contentDescription = if (desktopMode) "Đang bật chế độ PC" else "Đang bật chế độ Di động",
              tint = if (desktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (driveFileId != null && onDownloadOffline != null) {
            IconButton(
              onClick = onDownloadOffline,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("web_viewer_download_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DownloadForOffline,
                contentDescription = stringResource(R.string.action_download_offline),
              )
            }
          }
          IconButton(
            onClick = {
              if (showRecoveryFallback) {
                showRecoveryFallback = false
                useSoftwareLayer = true
                lastRequestedUrl = null
                webViewInstanceKey += 1
              } else {
                webViewRef?.reload()
              }
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Tải lại")
          }
          IconButton(
            onClick = { onOpenInExternalApp(url) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("web_viewer_external_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
              contentDescription = stringResource(R.string.action_open_google_app),
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      if (isAllowedUrl && !showRecoveryFallback && isLoading && progress < 100) {
        LinearProgressIndicator(
          progress = { (progress / 100f).coerceIn(0.05f, 1f) },
          modifier = Modifier.fillMaxWidth(),
        )
      }

      if (!isAllowedUrl) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Liên kết ngoài tên miền Google chính thức",
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Vì lý do bảo mật, trình xem nội bộ chỉ tải các trang chính thức của Google Docs/Sheets/Slides/Drive.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = { onOpenInExternalApp(url) }) {
              Text("Mở bằng trình duyệt")
            }
          }
        }
      } else if (showRecoveryFallback) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = if (WebViewSafety.hasRendererCrashed()) {
                "Trình hiển thị web vừa tự khôi phục"
              } else {
                "Chế độ xem an toàn cho tài liệu trực tuyến"
              },
              style = MaterialTheme.typography.titleMedium,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Thiết bị hiện tại có thể không ổn định khi chạy WebView trực tuyến. Bạn nên mở bằng trình duyệt hoặc tải về đọc ngoại tuyến chuẩn PC.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              if (driveFileId != null && onDownloadOffline != null) {
                Button(onClick = onDownloadOffline) {
                  Text("Tải xem ngoại tuyến")
                }
              }
              Button(onClick = { onOpenInExternalApp(url) }) {
                Text("Mở trình duyệt")
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
              onClick = {
                desktopMode = false
                useSoftwareLayer = true
                showRecoveryFallback = false
                lastRequestedUrl = null
                webViewInstanceKey += 1
              },
            ) {
              Text("Thử mở trong ứng dụng")
            }
          }
        }
      } else {
        key(webViewInstanceKey) {
          AndroidView(
            modifier = Modifier
              .fillMaxSize()
              .testTag("google_docs_webview"),
            factory = { ctx ->
              WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.MATCH_PARENT,
                )
                WebViewSafety.configureRendererSafety(this, useSoftwareLayer)
                runCatching {
                  CookieManager.getInstance().setAcceptCookie(true)
                  CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                }
                defaultUserAgent = settings.userAgentString
                settings.apply {
                  javaScriptEnabled = true
                  domStorageEnabled = true
                  databaseEnabled = false
                  allowFileAccess = false
                  allowContentAccess = false
                  mediaPlaybackRequiresUserGesture = true
                  loadWithOverviewMode = true
                  useWideViewPort = true
                  layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
                  setSupportZoom(true)
                  builtInZoomControls = true
                  displayZoomControls = false
                  mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                  if (desktopMode) {
                    userAgentString = DESKTOP_CHROME_USER_AGENT
                  }
                }
                webChromeClient = object : WebChromeClient() {
                  override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress = newProgress
                    isLoading = newProgress < 100
                  }
                }
                webViewClient = object : WebViewClient() {
                  override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    isLoading = true
                  }

                  override fun onPageFinished(view: WebView?, url: String?) {
                    isLoading = false
                  }

                  override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                  ): Boolean {
                    val target = request?.url?.toString() ?: return true
                    if (SharedLinkParser.isTrustedWebViewUrl(target) ||
                      target.contains(".google.com/") ||
                      target.contains("accounts.google.com")
                    ) {
                      return false
                    }
                    onOpenInExternalApp(target)
                    return true
                  }

                  override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                  ): Boolean {
                    WebViewSafety.recordRendererCrash()
                    view?.let { deadView ->
                      if (webViewRef === deadView) {
                        webViewRef = null
                      }
                      WebViewSafety.safeDestroyWebView(deadView, rendererAlreadyGone = true)
                    }
                    isLoading = false
                    desktopMode = false
                    lastRequestedUrl = null
                    showRecoveryFallback = true
                    return true
                  }
                }
                lastRequestedUrl = url
                loadUrl(url)
                webViewRef = this
              }
            },
            update = { view ->
              // Only reload when the requested input URL genuinely changes (not on redirects or progress updates)
              if (lastRequestedUrl != url) {
                lastRequestedUrl = url
                view.loadUrl(url)
              }
            },
            onRelease = { view ->
              if (webViewRef === view) {
                webViewRef = null
              }
              WebViewSafety.safeDestroyWebView(view, rendererAlreadyGone = false)
            },
          )
        }
      }
    }
  }
}

