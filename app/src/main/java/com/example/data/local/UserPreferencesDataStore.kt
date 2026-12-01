package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.GoogleAccountInfo
import com.example.data.model.ThemePreference
import com.example.data.model.ViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "edu_office_prefs")

data class AppPreferences(
  val viewMode: ViewMode = ViewMode.LIST,
  val themePreference: ThemePreference = ThemePreference.LIGHT,
  val autoSaveSharedLinks: Boolean = true,
  val lastSyncMillis: Long = 0L,
  val accountInfo: GoogleAccountInfo? = null,
)

class UserPreferencesDataStore(private val context: Context) {
  private object Keys {
    val VIEW_MODE = stringPreferencesKey("view_mode")
    val THEME_PREF = stringPreferencesKey("theme_preference")
    val AUTO_SAVE_LINKS = booleanPreferencesKey("auto_save_shared_links")
    val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
    val ACCOUNT_EMAIL = stringPreferencesKey("account_email")
    val ACCOUNT_NAME = stringPreferencesKey("account_name")
    val ACCOUNT_PHOTO = stringPreferencesKey("account_photo")
    val HAS_DRIVE_ACCESS = booleanPreferencesKey("has_drive_access")
  }

  val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
    val viewMode = runCatching {
      ViewMode.valueOf(prefs[Keys.VIEW_MODE] ?: ViewMode.LIST.name)
    }.getOrDefault(ViewMode.LIST)

    val theme = runCatching {
      ThemePreference.valueOf(prefs[Keys.THEME_PREF] ?: ThemePreference.LIGHT.name)
    }.getOrDefault(ThemePreference.LIGHT)

    val email = prefs[Keys.ACCOUNT_EMAIL]
    val account = if (!email.isNullOrBlank()) {
      GoogleAccountInfo(
        email = email,
        displayName = prefs[Keys.ACCOUNT_NAME].orEmpty().ifBlank { email },
        photoUrl = prefs[Keys.ACCOUNT_PHOTO],
        hasDriveAccess = prefs[Keys.HAS_DRIVE_ACCESS] ?: false,
      )
    } else {
      null
    }

    AppPreferences(
      viewMode = viewMode,
      themePreference = theme,
      autoSaveSharedLinks = prefs[Keys.AUTO_SAVE_LINKS] ?: true,
      lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS] ?: 0L,
      accountInfo = account,
    )
  }

  suspend fun setViewMode(mode: ViewMode) {
    context.dataStore.edit { it[Keys.VIEW_MODE] = mode.name }
  }

  suspend fun setThemePreference(theme: ThemePreference) {
    context.dataStore.edit { it[Keys.THEME_PREF] = theme.name }
  }

  suspend fun setAutoSaveSharedLinks(enabled: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_SAVE_LINKS] = enabled }
  }

  suspend fun updateLastSyncMillis(timestamp: Long) {
    context.dataStore.edit { it[Keys.LAST_SYNC_MILLIS] = timestamp }
  }

  suspend fun saveAccountInfo(info: GoogleAccountInfo?) {
    context.dataStore.edit { prefs ->
      if (info == null) {
        prefs.remove(Keys.ACCOUNT_EMAIL)
        prefs.remove(Keys.ACCOUNT_NAME)
        prefs.remove(Keys.ACCOUNT_PHOTO)
        prefs.remove(Keys.HAS_DRIVE_ACCESS)
      } else {
        prefs[Keys.ACCOUNT_EMAIL] = info.email
        prefs[Keys.ACCOUNT_NAME] = info.displayName
        if (info.photoUrl != null) {
          prefs[Keys.ACCOUNT_PHOTO] = info.photoUrl
        } else {
          prefs.remove(Keys.ACCOUNT_PHOTO)
        }
        prefs[Keys.HAS_DRIVE_ACCESS] = info.hasDriveAccess
      }
    }
  }
}
