package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DocumentType
import com.example.data.util.SharedLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name matches Edu Office`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Edu Office", appName)
  }

  @Test
  fun `parse shared Google Docs link`() {
    val parsed = SharedLinkParser.parseSharedText(
      sharedText = "Xem tài liệu này: https://docs.google.com/document/d/1abcXYZ_987/edit?usp=sharing",
      sharedSubject = "Đề cương môn học",
    )
    assertNotNull(parsed)
    assertEquals(DocumentType.DOC, parsed?.type)
    assertEquals("Đề cương môn học", parsed?.title)
    assertEquals("1abcXYZ_987", parsed?.driveFileId)
    assertTrue(parsed?.isTrustedGoogleHost == true)
  }

  @Test
  fun `parse shared Google Sheets and Slides links`() {
    val sheet = SharedLinkParser.parseSharedText("https://docs.google.com/spreadsheets/d/sheet123/edit")
    assertEquals(DocumentType.SHEET, sheet?.type)
    assertEquals("sheet123", sheet?.driveFileId)

    val slide = SharedLinkParser.parseSharedText("https://docs.google.com/presentation/d/slide456/edit")
    assertEquals(DocumentType.SLIDE, slide?.type)
    assertEquals("slide456", slide?.driveFileId)
  }

  @Test
  fun `reject non-https or unsafe schemes for WebView`() {
    assertFalse(SharedLinkParser.isTrustedWebViewUrl("javascript:alert(1)"))
    assertFalse(SharedLinkParser.isTrustedWebViewUrl("http://docs.google.com/document/d/123"))
    assertFalse(SharedLinkParser.isTrustedWebViewUrl("https://evil.example.com/phish"))
    assertNull(SharedLinkParser.parseSharedText("javascript:alert(1)"))
    assertTrue(SharedLinkParser.isTrustedWebViewUrl("https://docs.google.com/document/d/123/edit"))
  }

  @Test
  fun `category labels are renamed to Word Excel Powerpoint`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Word", context.getString(R.string.category_doc))
    assertEquals("Excel", context.getString(R.string.category_sheet))
    assertEquals("Powerpoint", context.getString(R.string.category_slide))
    assertEquals("Word", DocumentType.DOC.labelVi)
    assertEquals("Excel", DocumentType.SHEET.labelVi)
    assertEquals("Powerpoint", DocumentType.SLIDE.labelVi)
  }

  @Test
  fun `google sheet shared links build direct xlsx and csv export urls`() {
    val url = "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/edit?usp=sharing#gid=987654"
    val parsed = SharedLinkParser.parseSharedText(url)
    assertNotNull(parsed)
    assertEquals(DocumentType.SHEET, parsed?.type)
    assertTrue(SharedLinkParser.isGoogleSheetUrl(url))
    assertEquals("987654", SharedLinkParser.extractSheetGid(url))
    assertEquals(
      "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/export?format=xlsx",
      SharedLinkParser.buildGoogleSheetExportXlsxUrl(url, parsed?.driveFileId),
    )
    assertEquals(
      "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/export?format=csv&gid=987654",
      SharedLinkParser.buildGoogleSheetExportCsvUrl(url, parsed?.driveFileId),
    )
  }
}
