package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class BrowseRoute(
  val initialTab: Int = 0,
  val initialFilter: String = "ALL",
)

@Serializable
data class WebViewerRoute(
  val url: String,
  val title: String,
  val docType: String,
  val driveFileId: String? = null,
)

@Serializable
data class LocalViewerRoute(
  val docId: String,
)

@Serializable
data class WordEditorRoute(
  val docId: String,
)

@Serializable
data class ExcelEditorRoute(
  val docId: String,
  val autoResumeSession: Boolean = false,
)

@Serializable
data class PowerPointEditorRoute(
  val docId: String,
)

@Serializable
data object SettingsRoute

@Serializable
data object HelpRoute
