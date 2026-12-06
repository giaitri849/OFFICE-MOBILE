package com.example

import com.example.data.util.MultiLanguageTtsManager
import com.example.data.util.NeuralVoiceCatalog
import com.example.data.util.OnlineNeuralTtsClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class HybridTtsEngineTest {

  @Test
  fun secMsGec_produces64CharUppercaseHexAndHonors300SecondWindow() {
    val t0 = 1_735_689_600L // divisible by 300
    val gec0 = OnlineNeuralTtsClient.computeSecMsGec(t0)
    val gecWithinBucket = OnlineNeuralTtsClient.computeSecMsGec(t0 + 299L)
    val gecNextBucket = OnlineNeuralTtsClient.computeSecMsGec(t0 + 300L)

    assertEquals(64, gec0.length)
    assertTrue(gec0.matches(Regex("^[0-9A-F]{64}$")))
    assertEquals(gec0, gecWithinBucket)
    assertNotEquals(gec0, gecNextBucket)
  }

  @Test
  fun buildSsml_escapesSpecialCharactersAndFormatsProsodyRate() {
    val ssml = OnlineNeuralTtsClient.buildSsml(
      text = "Giá trị < 5 & > 1 \"Chuẩn\" 'OK'",
      voice = NeuralVoiceCatalog.VI_HOAI_MY,
      speed = 1.25f,
    )
    assertTrue(ssml.contains("xml:lang='vi-VN'"))
    assertTrue(ssml.contains("name='vi-VN-HoaiMyNeural'"))
    assertTrue(ssml.contains("rate='+25%'"))
    assertTrue(ssml.contains("Giá trị &lt; 5 &amp; &gt; 1 &quot;Chuẩn&quot; &apos;OK&apos;"))

    assertEquals("-25%", OnlineNeuralTtsClient.formatProsodyRate(0.75f))
    assertEquals("+0%", OnlineNeuralTtsClient.formatProsodyRate(1.0f))
    assertEquals("+50%", OnlineNeuralTtsClient.formatProsodyRate(1.5f))
  }

  @Test
  fun extractAudioPayload_parsesBinaryEdgeWebSocketFrame() {
    val header = "X-RequestId:abc123\r\nContent-Type:audio/mpeg\r\nPath:audio\r\n"
      .toByteArray(StandardCharsets.UTF_8)
    val mp3Bytes = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64.toByte(), 0x11, 0x22)
    val frame = ByteArray(2 + header.size + mp3Bytes.size)
    frame[0] = ((header.size shr 8) and 0xFF).toByte()
    frame[1] = (header.size and 0xFF).toByte()
    System.arraycopy(header, 0, frame, 2, header.size)
    System.arraycopy(mp3Bytes, 0, frame, 2 + header.size, mp3Bytes.size)

    val extracted = OnlineNeuralTtsClient.extractAudioPayload(frame)
    assertArrayEquals(mp3Bytes, extracted)

    val nonAudioHeader = "Path:audio.metadata\r\n".toByteArray(StandardCharsets.UTF_8)
    val nonAudioFrame = ByteArray(2 + nonAudioHeader.size)
    nonAudioFrame[0] = 0
    nonAudioFrame[1] = nonAudioHeader.size.toByte()
    System.arraycopy(nonAudioHeader, 0, nonAudioFrame, 2, nonAudioHeader.size)
    assertNull(OnlineNeuralTtsClient.extractAudioPayload(nonAudioFrame))
  }

  @Test
  fun azureRegionValidation_acceptsValidAndRejectsInjection() {
    assertTrue(OnlineNeuralTtsClient.isValidAzureRegion("southeastasia"))
    assertTrue(OnlineNeuralTtsClient.isValidAzureRegion("eastus2"))
    assertTrue(OnlineNeuralTtsClient.isValidAzureRegion("west-europe"))
    assertFalse(OnlineNeuralTtsClient.isValidAzureRegion(""))
    assertFalse(OnlineNeuralTtsClient.isValidAzureRegion("evil.com/path#"))
    assertFalse(OnlineNeuralTtsClient.isValidAzureRegion("southeast asia"))
  }

  @Test
  fun neuralVoiceCatalog_defaultsToHoaiMyAriaAndSreymom() {
    assertEquals("vi-VN-HoaiMyNeural", NeuralVoiceCatalog.defaultForLang("vi").id)
    assertEquals("en-US-AriaNeural", NeuralVoiceCatalog.defaultForLang("en").id)
    assertEquals("km-KH-SreymomNeural", NeuralVoiceCatalog.defaultForLang("km").id)
    assertEquals(6, NeuralVoiceCatalog.ALL_VOICES.size)
  }

  @Test
  fun splitTextIntoChunks_splitsResponsivelyAndRespectsMixedScriptsAndKhmer() {
    val sample =
      "Chào mừng bạn đến với Edu Office, ứng dụng đọc tài liệu thông minh trên điện thoại. " +
        "Hệ thống hỗ trợ đọc giọng AI Hoài My tự nhiên khi có mạng và tự chuyển giọng máy khi ngoại tuyến. " +
        "Welcome to Edu Office hybrid speech engine! " +
        "សួស្តី កម្ពុជា។ កម្មវិធីនេះគាំទ្រភាសាខ្មែរ។"

    val chunks = MultiLanguageTtsManager.splitTextIntoChunks(
      rawText = sample,
      maxChunkChars = MultiLanguageTtsManager.HYBRID_TARGET_CHUNK_CHARS,
    )

    assertTrue("Expected at least 3 chunks for mixed VI/EN/KM text", chunks.size >= 3)
    assertTrue(chunks.all { it.length <= MultiLanguageTtsManager.HYBRID_TARGET_CHUNK_CHARS })

    val locales = chunks.map { MultiLanguageTtsManager.detectChunkLocale(it).language }
    assertTrue(locales.contains("vi"))
    assertTrue(locales.contains("en"))
    assertTrue(locales.contains("km"))
  }
}
