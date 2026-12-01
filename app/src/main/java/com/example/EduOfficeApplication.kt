package com.example

import android.app.Application
import com.example.data.auth.GoogleAuthManager
import com.example.data.local.EduOfficeDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.data.remote.GitHubUpdateApi
import com.example.data.remote.GoogleDriveApi
import com.example.data.remote.GoogleSheetsApi
import com.example.data.repository.AppUpdateRepository
import com.example.data.repository.DocumentRepository

class EduOfficeApplication : Application() {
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
  }
}
