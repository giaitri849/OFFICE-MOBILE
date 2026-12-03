package com.example.data.util

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Automatic one-time startup cleanup that removes any legacy trial expiration preferences,
 * lock flags, and open-count limits from previous test builds so the app operates permanently
 * without any expiration gate.
 */
object LegacyTrialCleanup {
    private const val TAG = "LegacyTrialCleanup"

    val LEGACY_PREFS_FILES: List<String> = listOf(
        "edu_office_trial_guard_v1",
        "edu_trial_policy_prefs",
        "edu_license_prefs"
    )

    val LEGACY_LOCK_KEYS: List<String> = listOf(
        "locked_version_code",
        "max_seen_time_ms",
        "max_seen_utc_ms",
        "is_expired",
        "expired_latched",
        "open_count",
        "guard_sig",
        "anchor_utc_ms",
        "anchor_elapsed_ms",
        "trial_expired",
        "trial_lock_flag"
    )

    private const val CLEANUP_MARKER_PREFS = "edu_office_permanent_release_v1"
    private const val KEY_LEGACY_PURGED = "legacy_trial_purged"

    fun purgeLegacyTrialData(context: Context) {
        val appContext = context.applicationContext ?: context
        val markerPrefs = appContext.getSharedPreferences(CLEANUP_MARKER_PREFS, Context.MODE_PRIVATE)
        if (markerPrefs.getBoolean(KEY_LEGACY_PURGED, false)) return

        runCatching {
            LEGACY_PREFS_FILES.forEach { prefsName ->
                appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
                appContext.deleteSharedPreferences(prefsName)
            }

            // Also scrub legacy lock keys from default and app-level preference files if any exist.
            val sharedPrefsDir = File(appContext.applicationInfo.dataDir, "shared_prefs")
            val candidateNames = mutableSetOf<String>()
            candidateNames.add("${appContext.packageName}_preferences")
            candidateNames.add("edu_office_prefs")
            sharedPrefsDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".xml")) {
                    val base = file.name.removeSuffix(".xml")
                    if (base != CLEANUP_MARKER_PREFS) {
                        candidateNames.add(base)
                    }
                }
            }

            candidateNames.forEach { prefsName ->
                val prefs = appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                val editor = prefs.edit()
                var modified = false
                LEGACY_LOCK_KEYS.forEach { key ->
                    if (prefs.contains(key)) {
                        editor.remove(key)
                        modified = true
                    }
                }
                if (modified) {
                    editor.commit()
                }
            }

            markerPrefs.edit().putBoolean(KEY_LEGACY_PURGED, true).apply()
        }.onFailure { err ->
            Log.w(TAG, "Legacy trial cleanup encountered a non-fatal error: ${err.message}")
        }
    }
}
