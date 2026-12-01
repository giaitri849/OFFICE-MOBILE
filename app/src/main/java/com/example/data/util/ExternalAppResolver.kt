package com.example.data.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.data.model.DocumentType
import com.example.data.model.OfficeDocument
import java.io.File

data class CompatibleExternalApp(
  val packageName: String,
  val activityName: String,
  val appLabel: String,
  val icon: Drawable?,
)

data class ExternalAppSuggestion(
  val document: OfficeDocument,
  val resolvedMimeType: String,
  val compatibleApps: List<CompatibleExternalApp>,
)

object ExternalAppResolver {
  private val ignoredSystemPackages = setOf(
    "com.android.fallback",
    "com.google.android.fallback",
  )

  fun resolveMimeType(fileNameOrTitle: String, rawMimeType: String? = null): String {
    val lower = fileNameOrTitle.lowercase()
    return when {
      lower.endsWith(".docx") ->
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
      lower.endsWith(".doc") -> "application/msword"
      lower.endsWith(".rtf") -> "application/rtf"
      lower.endsWith(".md") || lower.endsWith(".markdown") -> "text/markdown"
      lower.endsWith(".txt") || lower.endsWith(".text") || lower.endsWith(".log") -> "text/plain"
      lower.endsWith(".xlsx") || lower.endsWith(".xlsm") ->
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      lower.endsWith(".xls") -> "application/vnd.ms-excel"
      lower.endsWith(".csv") -> "text/csv"
      lower.endsWith(".tsv") -> "text/tab-separated-values"
      lower.endsWith(".pptx") || lower.endsWith(".ppsx") ->
        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
      lower.endsWith(".ppt") || lower.endsWith(".pps") -> "application/vnd.ms-powerpoint"
      lower.endsWith(".pdf") -> "application/pdf"
      else -> {
        val clean = rawMimeType?.trim().orEmpty()
        if (clean.isNotEmpty() && clean != "application/octet-stream") clean else "*/*"
      }
    }
  }

  fun fileExtensionLabel(doc: OfficeDocument): String {
    val candidate = doc.localOfflinePath?.let { File(it).name } ?: doc.title
    val ext = candidate.substringAfterLast('.', "").lowercase()
    return if (ext.isNotEmpty() && ext.length <= 8) ".$ext" else when (doc.type) {
      DocumentType.DOC -> ".doc/.docx"
      DocumentType.SHEET -> ".xls/.xlsx"
      DocumentType.SLIDE -> ".ppt/.pptx"
      DocumentType.PDF -> ".pdf"
      DocumentType.OTHER -> ""
    }
  }

  fun buildViewIntent(context: Context, doc: OfficeDocument): Intent? {
    val candidateName = doc.localOfflinePath?.let { File(it).name }.orEmpty().ifBlank { doc.title }
    val mime = resolveMimeType(candidateName, doc.mimeType)
    val localPath = doc.localOfflinePath
    val uri: Uri? = if (!localPath.isNullOrBlank() && File(localPath).exists()) {
      runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(localPath))
      }.getOrNull()
    } else {
      runCatching { Uri.parse(doc.uriOrUrl) }.getOrNull()
        ?.takeIf { it.scheme == "content" || it.scheme == "file" }
    }
    uri ?: return null
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, mime)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }

  fun findCompatibleExternalApps(context: Context, doc: OfficeDocument): ExternalAppSuggestion {
    val candidateName = doc.localOfflinePath?.let { File(it).name }.orEmpty().ifBlank { doc.title }
    val mime = resolveMimeType(candidateName, doc.mimeType)
    val intent = buildViewIntent(context, doc)
      ?: return ExternalAppSuggestion(doc, mime, emptyList())

    val pm = context.packageManager
    val resolved: List<ResolveInfo> = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(
          intent,
          PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        )
      } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
      }
    }.getOrDefault(emptyList())

    val seenPackages = HashSet<String>()
    val apps = mutableListOf<CompatibleExternalApp>()
    for (info in resolved) {
      val activityInfo = info.activityInfo ?: continue
      val pkg = activityInfo.packageName ?: continue
      if (pkg == context.packageName || pkg in ignoredSystemPackages) continue
      if (!activityInfo.exported) continue
      if (!seenPackages.add(pkg)) continue
      val label = runCatching { info.loadLabel(pm).toString() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: pkg
      val icon = runCatching { info.loadIcon(pm) }.getOrNull()
      apps.add(
        CompatibleExternalApp(
          packageName = pkg,
          activityName = activityInfo.name,
          appLabel = label,
          icon = icon,
        )
      )
    }
    return ExternalAppSuggestion(
      document = doc,
      resolvedMimeType = mime,
      compatibleApps = apps,
    )
  }

  fun launchSpecificApp(
    context: Context,
    doc: OfficeDocument,
    app: CompatibleExternalApp,
  ): Boolean {
    val base = buildViewIntent(context, doc) ?: return false
    base.component = ComponentName(app.packageName, app.activityName)
    base.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
      context.startActivity(base)
      true
    }.getOrDefault(false)
  }

  fun launchSystemChooser(context: Context, doc: OfficeDocument): Boolean {
    val base = buildViewIntent(context, doc) ?: return false
    val chooser = Intent.createChooser(base, "Mở \"${doc.title}\" bằng ứng dụng tương ứng").apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
      context.startActivity(chooser)
      true
    }.getOrDefault(false)
  }
}
