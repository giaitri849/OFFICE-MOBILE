package com.example

import com.example.data.remote.GitHubAssetDto
import com.example.data.remote.GitHubReleaseDto
import com.example.data.remote.GitHubUpdateApi
import com.example.data.remote.GitHubWorkflowRunsResponse
import com.example.data.repository.AppUpdateRepository
import com.example.data.repository.UpdateCheckResult
import com.example.data.repository.VersionComparator
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
  fun `date tag V_dd_MM_yyyy converts to yyyyMMdd and handles leading V dot`() {
    assertEquals("04.12.2026", VersionComparator.normalizeVersionName("V.04.12.2026"))
    assertEquals("01.01.2027", VersionComparator.normalizeVersionName("v.01.01.2027"))
    assertEquals(20261204, VersionComparator.parseDateTagToYyyyMmDd("V.04.12.2026"))
    assertEquals(20270101, VersionComparator.parseDateTagToYyyyMmDd("V.01.01.2027"))
    assertNull(VersionComparator.parseDateTagToYyyyMmDd("v1.0.5"))

    // V.04.12.2026 is newer than initial 1.0 build
    assertTrue(
      VersionComparator.isNewerVersion(
        currentVersionName = "1.0",
        currentVersionCode = 1,
        remoteTag = "V.04.12.2026",
        remoteVersionCode = null,
      )
    )

    // V.01.01.2027 (20270101) is newer than V.04.12.2026 (20261204) even though day 01 < 04
    assertTrue(
      VersionComparator.isNewerVersion(
        currentVersionName = "V.04.12.2026",
        currentVersionCode = 1,
        remoteTag = "V.01.01.2027",
        remoteVersionCode = null,
      )
    )
    assertFalse(
      VersionComparator.isNewerVersion(
        currentVersionName = "V.01.01.2027",
        currentVersionCode = 1,
        remoteTag = "V.04.12.2026",
        remoteVersionCode = null,
      )
    )

    // Same release ID already installed -> not newer
    assertFalse(
      VersionComparator.isNewerVersion(
        currentVersionName = "1.0",
        currentVersionCode = 1,
        remoteTag = "V.04.12.2026",
        remoteVersionCode = null,
        remoteReleaseId = 998877L,
        lastInstalledReleaseId = 998877L,
        lastInstalledTag = "V.04.12.2026",
      )
    )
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
  fun `update repository points to giaitri849 OFFICE-MOBILE and parses APK asset and HTTP errors`() = runBlocking {
    assertEquals("giaitri849", AppUpdateRepository.GITHUB_OWNER)
    assertEquals("OFFICE-MOBILE", AppUpdateRepository.GITHUB_REPO)
    assertEquals(
      "https://api.github.com/repos/giaitri849/OFFICE-MOBILE/releases/latest",
      AppUpdateRepository.LATEST_RELEASE_API_URL,
    )
    assertEquals(
      "https://github.com/giaitri849/OFFICE-MOBILE/actions/workflows/main.yml",
      AppUpdateRepository.WORKFLOW_URL,
    )

    val context = RuntimeEnvironment.getApplication()
    val fakeSuccessApi = object : GitHubUpdateApi {
      override suspend fun getLatestRelease(
        owner: String,
        repo: String,
        accept: String,
        userAgent: String,
      ): Response<GitHubReleaseDto> {
        assertEquals("giaitri849", owner)
        assertEquals("OFFICE-MOBILE", repo)
        assertEquals("application/vnd.github+json", accept)
        assertEquals("EduOffice-Android", userAgent)
        return Response.success(
          GitHubReleaseDto(
            id = 2026120401L,
            tagName = "V.04.12.2026",
            name = "Edu Office V.04.12.2026",
            body = "Cap nhat ban chinh thuc",
            htmlUrl = "https://github.com/giaitri849/OFFICE-MOBILE/releases/tag/V.04.12.2026",
            assets = listOf(
              GitHubAssetDto(
                id = 10L,
                name = "Edu.Office.V.04.12.2026.APK",
                size = 25_000_000L,
                browserDownloadUrl = "https://github.com/giaitri849/OFFICE-MOBILE/releases/download/V.04.12.2026/Edu.Office.V.04.12.2026.APK",
              )
            ),
          )
        )
      }

      override suspend fun listReleases(
        owner: String,
        repo: String,
        perPage: Int,
        accept: String,
        userAgent: String,
      ): Response<List<GitHubReleaseDto>> = Response.success(emptyList())

      override suspend fun listWorkflowRuns(
        owner: String,
        repo: String,
        workflowId: String,
        status: String,
        perPage: Int,
        accept: String,
        userAgent: String,
      ): Response<GitHubWorkflowRunsResponse> = Response.success(GitHubWorkflowRunsResponse())
    }

    val repo = AppUpdateRepository(context, fakeSuccessApi)
    val res = repo.checkLatestRelease()
    assertTrue(res is UpdateCheckResult.UpdateAvailable)
    val info = (res as UpdateCheckResult.UpdateAvailable).info
    assertEquals("04.12.2026", info.versionName)
    assertEquals(2026120401L, info.releaseId)
    assertEquals(
      "https://github.com/giaitri849/OFFICE-MOBILE/releases/download/V.04.12.2026/Edu.Office.V.04.12.2026.APK",
      info.apkDownloadUrl,
    )

    // Once marked as installed in SharedPreferences, the same release ID reports UpToDate
    repo.saveLastInstalledRelease(info.releaseId, info.rawTagName)
    val afterInstall = repo.checkLatestRelease()
    assertTrue(afterInstall is UpdateCheckResult.UpToDate)

    // Verify HTTP error displays exact HTTP code and giaitri849/OFFICE-MOBILE
    val fake404Api = object : GitHubUpdateApi by fakeSuccessApi {
      override suspend fun getLatestRelease(
        owner: String,
        repo: String,
        accept: String,
        userAgent: String,
      ): Response<GitHubReleaseDto> {
        return Response.error(
          404,
          """{"message":"Not Found"}""".toResponseBody("application/json".toMediaType()),
        )
      }
    }
    val errRes = AppUpdateRepository(context, fake404Api).checkLatestRelease()
    assertTrue(errRes is UpdateCheckResult.Error)
    val errMsg = (errRes as UpdateCheckResult.Error).message
    assertTrue(errMsg.contains("HTTP 404"))
    assertTrue(errMsg.contains("giaitri849/OFFICE-MOBILE"))
  }

  @Test
  fun `MultiLanguageTtsManager detects Khmer Vietnamese English and chunks under 1000 chars and PdfZoomMath computes full bleed bounds`() {
    // 1. Language auto-detection
    val khmerLocale = com.example.data.util.MultiLanguageTtsManager.detectChunkLocale("សួស្តី កម្ពុជា។ ឯកសារអប់រំ៕")
    assertEquals("km", khmerLocale.language)

    val viLocale = com.example.data.util.MultiLanguageTtsManager.detectChunkLocale("Xin chào giáo viên, đây là tài liệu học tập tiếng Việt.")
    assertEquals("vi", viLocale.language)

    val enLocale = com.example.data.util.MultiLanguageTtsManager.detectChunkLocale("Welcome to the international education office platform.")
    assertEquals("en", enLocale.language)

    // 2. Sentence chunking < 1000 chars & Khmer punctuation splitting
    val longParagraph = buildString {
      repeat(30) { idx ->
        append("Câu thứ ${idx + 1} trong tài liệu học tập đa ngôn ngữ. ")
      }
      append("សូមស្វាគមន៍មកកាន់កម្មវិធីសិក្សា។ នេះជាប្រយោគទីពីរ៕ ")
      append("English summary sentence at the end.")
    }
    val chunks = com.example.data.util.MultiLanguageTtsManager.splitTextIntoChunks(longParagraph)
    assertTrue(chunks.isNotEmpty())
    assertTrue(chunks.all { it.length < 1000 })
    // Verify mixed-script paragraph split separates Khmer sentences so AUTO mode switches voices cleanly
    assertTrue(chunks.any { com.example.data.util.MultiLanguageTtsManager.detectChunkLocale(it).language == "km" })
    assertTrue(chunks.any { com.example.data.util.MultiLanguageTtsManager.detectChunkLocale(it).language == "vi" })
    assertTrue(chunks.any { com.example.data.util.MultiLanguageTtsManager.detectChunkLocale(it).language == "en" })

    // 3. PDF Normal Mode full-bleed zoom (100%..400%) & horizontal pan bounds
    val viewportW = 1080f
    assertEquals(1080f, com.example.ui.editors.PdfZoomMath.computeRenderedWidth(viewportW, 100), 0.01f)
    assertEquals(0f, com.example.ui.editors.PdfZoomMath.computeMaxHorizontalPan(viewportW, 1080f), 0.01f)

    // At 200% zoom, renderedWidth = 2160px, maxPan = (2160 - 1080) / 2 = 540px
    val rendered200 = com.example.ui.editors.PdfZoomMath.computeRenderedWidth(viewportW, 200)
    assertEquals(2160f, rendered200, 0.01f)
    val maxPan200 = com.example.ui.editors.PdfZoomMath.computeMaxHorizontalPan(viewportW, rendered200)
    assertEquals(540f, maxPan200, 0.01f)
    assertEquals(540f, com.example.ui.editors.PdfZoomMath.clampHorizontalPan(999f, viewportW, rendered200), 0.01f)
    assertEquals(-540f, com.example.ui.editors.PdfZoomMath.clampHorizontalPan(-999f, viewportW, rendered200), 0.01f)

    // At 400% zoom, renderedWidth = 4320px, maxPan = (4320 - 1080) / 2 = 1620px
    val rendered400 = com.example.ui.editors.PdfZoomMath.computeRenderedWidth(viewportW, 400)
    assertEquals(4320f, rendered400, 0.01f)
    assertEquals(1620f, com.example.ui.editors.PdfZoomMath.computeMaxHorizontalPan(viewportW, rendered400), 0.01f)
  }
}
