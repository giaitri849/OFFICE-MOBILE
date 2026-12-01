package com.example

import com.example.data.auth.GoogleAuthManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAuthLogicTest {
  @Test
  fun fastCancellationTriggersFallback() {
    assertFalse(GoogleAuthManager.isLikelyUserDismissal("activity is cancelled by the user.", 120L))
  }

  @Test
  fun technicalPlayServicesCancelTriggersFallbackEvenWhenSlow() {
    assertFalse(GoogleAuthManager.isLikelyUserDismissal("16: Cannot find a matching credential.", 1400L))
    assertFalse(GoogleAuthManager.isLikelyUserDismissal("Caller has been temporarily blocked [28436].", 950L))
    assertFalse(GoogleAuthManager.isLikelyUserDismissal("Developer console is not set up correctly.", 1100L))
  }

  @Test
  fun explicitUserDismissalIsRecognized() {
    assertTrue(GoogleAuthManager.isLikelyUserDismissal("activity is cancelled by the user.", 900L))
  }

  @Test
  fun enforcesStrictlyReadOnlyDriveScopeAndPermanentSessionPrefs() {
    assertEquals("https://www.googleapis.com/auth/drive.readonly", GoogleAuthManager.SCOPE_DRIVE_READONLY)
    assertEquals("oauth2:https://www.googleapis.com/auth/drive.readonly", GoogleAuthManager.OAUTH2_DRIVE_READONLY_SCOPE)
    assertEquals("google_auth_prefs", GoogleAuthManager.PREFS_NAME)
    assertEquals("is_signed_in", GoogleAuthManager.KEY_IS_SIGNED_IN)
    assertEquals("user_email", GoogleAuthManager.KEY_USER_EMAIL)
    assertEquals("user_display_name", GoogleAuthManager.KEY_USER_DISPLAY_NAME)
    assertEquals("user_photo_url", GoogleAuthManager.KEY_USER_PHOTO_URL)
  }
}
