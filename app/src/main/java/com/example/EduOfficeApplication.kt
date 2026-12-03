package com.example

import android.app.Application
import com.example.data.auth.GoogleAuthManager
import com.example.data.local.EduOfficeDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.data.remote.DriveExcelDownloader
import com.example.data.remote.DriveWordDownloader
import com.example.data.remote.GitHubUpdateApi
import com.example.data.remote.GoogleDriveApi
import com.example.data.remote.GoogleSheetsApi
import com.example.data.repository.AppUpdateRepository
import com.example.data.repository.DocumentRepository
import com.example.data.util.DocxPcParser
import com.example.data.util.LegacyTrialCleanup
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class EduOfficeApplication : Application() {
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  lateinit var database: EduOfficeDatabase
    private set

  lateinit var preferencesDataStore: UserPreferencesDataStore
    private set

  lateinit var driveApi: GoogleDriveApi
    private set

  lateinit var sheetsApi: GoogleSheetsApi
    private set

  lateinit var authManager: GoogleAuthManager
    private set

  lateinit var repository: DocumentRepository
    private set

  lateinit var appUpdateRepository: AppUpdateRepository
    private set

  override fun onCreate() {
    super.onCreate()
    runCatching { PDFBoxResourceLoader.init(applicationContext) }
    LegacyTrialCleanup.purgeLegacyTrialData(this)
    database = EduOfficeDatabase.getInstance(this)
    preferencesDataStore = UserPreferencesDataStore(this)
    driveApi = GoogleDriveApi.create()
    sheetsApi = GoogleSheetsApi.create()
    authManager = GoogleAuthManager(this)
    repository = DocumentRepository(
      context = this,
      dao = database.recentDocumentDao(),
      prefsDataStore = preferencesDataStore,
      driveApi = driveApi,
      sheetsApi = sheetsApi,
    )
    val updateHttpClient = GitHubUpdateApi.createOkHttpClient()
    appUpdateRepository = AppUpdateRepository(
      context = this,
      api = GitHubUpdateApi.create(updateHttpClient),
      httpClient = updateHttpClient,
    )

    // Automatically prune stale temporary cache files on startup to protect storage/RAM
    appScope.launch {
      DriveExcelDownloader.cleanupStaleCache(cacheDir)
      DriveWordDownloader.cleanupStaleCache(cacheDir)
      DocxPcParser.cleanupStaleMediaCaches(cacheDir)
      runCatching {
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        cacheDir.listFiles()?.forEach { dir ->
          if (dir.isDirectory && dir.name.startsWith("pptx_render_") && dir.lastModified() < cutoff) {
            dir.deleteRecursively()
          }
        }
      }
    }
  }
}
