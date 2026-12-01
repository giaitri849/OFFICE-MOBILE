package com.example

import com.example.data.repository.VersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
  @Test
  fun `parseVersionCodeFromBody extracts versionCode`() {
    val body = """
      Phien ban: v1.0.5
      versionCode: 6
      Cap nhat tinh nang moi.
    """.trimIndent()
    assertEquals(6, VersionComparator.parseVersionCodeFromBody(body))
    assertNull(VersionComparator.parseVersionCodeFromBody("Release notes without code"))
  }

  @Test
  fun `isNewerVersion detects higher versionCode or semver`() {
    assertTrue(
      VersionComparator.isNewerVersion(
        currentVersionName = "1.0",
        currentVersionCode = 1,
        remoteTag = "v1.0.2",
        remoteVersionCode = 3,
      )
    )
    assertTrue(
      VersionComparator.isNewerVersion(
        currentVersionName = "1.0.2",
        currentVersionCode = 3,
        remoteTag = "v1.1.0",
        remoteVersionCode = null,
      )
    )
    assertFalse(
      VersionComparator.isNewerVersion(
        currentVersionName = "1.0.5",
        currentVersionCode = 6,
        remoteTag = "v1.0.5",
        remoteVersionCode = 6,
      )
    )
    assertFalse(
      VersionComparator.isNewerVersion(
        currentVersionName = "1.1.0",
        currentVersionCode = 10,
        remoteTag = "v1.0.9",
        remoteVersionCode = 9,
      )
    )
  }

  @Test
  fun `update repository points to giaitri849 EDU-OFFICE main workflow`() {
    assertEquals("giaitri849", com.example.data.repository.AppUpdateRepository.GITHUB_OWNER)
    assertEquals("EDU-OFFICE", com.example.data.repository.AppUpdateRepository.GITHUB_REPO)
    assertEquals(
      "https://github.com/giaitri849/EDU-OFFICE/actions/workflows/main.yml",
      com.example.data.repository.AppUpdateRepository.WORKFLOW_URL,
    )
  }
}
