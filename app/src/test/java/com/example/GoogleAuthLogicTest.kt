package com.example

import com.example.data.auth.GoogleAuthManager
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
}
