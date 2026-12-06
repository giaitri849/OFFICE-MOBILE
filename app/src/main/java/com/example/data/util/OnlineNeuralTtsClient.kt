package com.example.data.util

import android.content.Context
import androidx.annotation.Keep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.roundToInt

@Keep
enum class TtsVoiceSourceMode(
  val labelVi: String,
  val shortLabelVi: String,
) {
  AUTO("Tự động (AI Hoài My + dự phòng ngoại tuyến)", "Tự động"),
  OFFLINE_ONLY("Chỉ giọng máy ngoại tuyến", "Ngoại tuyến"),
}

@Keep
data class NeuralVoicePreset(
  val id: String,
  val shortName: String,
  val displayNameVi: String,
  val localeTag: String,
  val languageKey: String,
  val genderVi: String,
  val sampleText: String,
)

@Keep
object NeuralVoiceCatalog {
  val VI_HOAI_MY = NeuralVoicePreset(
    id = "vi-VN-HoaiMyNeural",
    shortName = "Hoài My",
    displayNameVi = "Hoài My (AI Nữ - Mặc định)",
    localeTag = "vi-VN",
    languageKey = "vi",
    genderVi = "Nữ",
    sampleText = "Xin chào, tôi là Hoài My. Edu Office sẵn sàng hỗ trợ bạn đọc tài liệu rõ ràng và tự nhiên.",
  )
  val VI_NAM_MINH = NeuralVoicePreset(
    id = "vi-VN-NamMinhNeural",
    shortName = "Nam Minh",
    displayNameVi = "Nam Minh (AI Nam)",
    localeTag = "vi-VN",
    languageKey = "vi",
    genderVi = "Nam",
    sampleText = "Xin chào, tôi là Nam Minh. Edu Office sẵn sàng hỗ trợ bạn đọc tài liệu rõ ràng và tự nhiên.",
  )
  val EN_ARIA = NeuralVoicePreset(
    id = "en-US-AriaNeural",
    shortName = "Aria",
    displayNameVi = "Aria (AI Nữ)",
    localeTag = "en-US",
    languageKey = "en",
    genderVi = "Nữ",
    sampleText = "Hello, I am Aria. Edu Office is ready to read your documents aloud naturally.",
  )
  val EN_GUY = NeuralVoicePreset(
    id = "en-US-GuyNeural",
    shortName = "Guy",
    displayNameVi = "Guy (AI Nam)",
    localeTag = "en-US",
    languageKey = "en",
    genderVi = "Nam",
    sampleText = "Hello, I am Guy. Edu Office is ready to read your documents aloud naturally.",
  )
  val KM_SREYMOM = NeuralVoicePreset(
    id = "km-KH-SreymomNeural",
    shortName = "Sreymom",
    displayNameVi = "Sreymom (AI Nữ)",
    localeTag = "km-KH",
    languageKey = "km",
    genderVi = "Nữ",
    sampleText = "សួស្តី ខ្ញុំឈ្មោះស្រីមុំ។ កម្មវិធី Edu Office រួចរាល់ក្នុងការអានឯកសារជូនអ្នក។",
  )
  val KM_PISETH = NeuralVoicePreset(
    id = "km-KH-PisethNeural",
    shortName = "Piseth",
    displayNameVi = "Piseth (AI Nam)",
    localeTag = "km-KH",
    languageKey = "km",
    genderVi = "Nam",
    sampleText = "សួស្តី ខ្ញុំឈ្មោះពិសិដ្ឋ។ កម្មវិធី Edu Office រួចរាល់ក្នុងការអានឯកសារជូនអ្នក។",
  )

  val ALL_VOICES: List<NeuralVoicePreset> = listOf(
    VI_HOAI_MY,
    VI_NAM_MINH,
    EN_ARIA,
    EN_GUY,
    KM_SREYMOM,
    KM_PISETH,
  )

  fun normalizeLangKey(rawLang: String?): String {
    return when (rawLang?.lowercase(Locale.ROOT).orEmpty()) {
      "km", "khm" -> "km"
      "en", "eng" -> "en"
      else -> "vi"
    }
  }

  fun defaultForLang(langKey: String): NeuralVoicePreset {
    return when (normalizeLangKey(langKey)) {
      "km" -> KM_SREYMOM
      "en" -> EN_ARIA
      else -> VI_HOAI_MY
    }
  }

  fun forLang(langKey: String): List<NeuralVoicePreset> {
    val norm = normalizeLangKey(langKey)
    return ALL_VOICES.filter { it.languageKey == norm }
  }

  fun byId(id: String?): NeuralVoicePreset? {
    if (id.isNullOrBlank()) return null
    return ALL_VOICES.firstOrNull { it.id == id }
  }
}

@Keep
class TtsPreferencesStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun getVoiceSourceMode(): TtsVoiceSourceMode {
    val stored = prefs.getString(KEY_SOURCE_MODE, TtsVoiceSourceMode.AUTO.name)
    return TtsVoiceSourceMode.entries.firstOrNull { it.name == stored } ?: TtsVoiceSourceMode.AUTO
  }

  fun setVoiceSourceMode(mode: TtsVoiceSourceMode) {
    prefs.edit().putString(KEY_SOURCE_MODE, mode.name).apply()
  }

  fun getLanguageMode(): TtsLanguageMode {
    val stored = prefs.getString(KEY_LANGUAGE_MODE, TtsLanguageMode.AUTO.name)
    return TtsLanguageMode.entries.firstOrNull { it.name == stored } ?: TtsLanguageMode.AUTO
  }

  fun setLanguageMode(mode: TtsLanguageMode) {
    prefs.edit().putString(KEY_LANGUAGE_MODE, mode.name).apply()
  }

  fun getSpeechRate(): Float {
    return prefs.getFloat(KEY_SPEECH_RATE, 1.0f).coerceIn(0.5f, 2.0f)
  }

  fun setSpeechRate(rate: Float) {
    prefs.edit().putFloat(KEY_SPEECH_RATE, rate.coerceIn(0.5f, 2.0f)).apply()
  }

  fun getSelectedAiVoiceId(langKey: String): String {
    val norm = NeuralVoiceCatalog.normalizeLangKey(langKey)
    val stored = prefs.getString("$KEY_AI_VOICE_PREFIX$norm", null)
    val preset = NeuralVoiceCatalog.byId(stored)?.takeIf { it.languageKey == norm }
    return preset?.id ?: NeuralVoiceCatalog.defaultForLang(norm).id
  }

  fun setSelectedAiVoiceId(langKey: String, voiceId: String) {
    val norm = NeuralVoiceCatalog.normalizeLangKey(langKey)
    prefs.edit().putString("$KEY_AI_VOICE_PREFIX$norm", voiceId).apply()
  }

  fun getAllSelectedAiVoiceMap(): Map<String, String> {
    return mapOf(
      "vi" to getSelectedAiVoiceId("vi"),
      "en" to getSelectedAiVoiceId("en"),
      "km" to getSelectedAiVoiceId("km"),
    )
  }

  fun getPreferredOfflineVoiceId(langKey: String): String? {
    val norm = NeuralVoiceCatalog.normalizeLangKey(langKey)
    return prefs.getString("$KEY_OFFLINE_VOICE_PREFIX$norm", null)?.takeIf { it.isNotBlank() }
  }

  fun setPreferredOfflineVoiceId(langKey: String, voiceId: String) {
    val norm = NeuralVoiceCatalog.normalizeLangKey(langKey)
    prefs.edit().putString("$KEY_OFFLINE_VOICE_PREFIX$norm", voiceId).apply()
  }

  fun getAzureSpeechKey(): String {
    return prefs.getString(KEY_AZURE_SPEECH_KEY, "")?.trim().orEmpty()
  }

  fun getAzureSpeechRegion(): String {
    return prefs.getString(KEY_AZURE_SPEECH_REGION, "")?.trim()?.lowercase(Locale.ROOT).orEmpty()
  }

  fun setAzureConfig(key: String, region: String) {
    prefs.edit()
      .putString(KEY_AZURE_SPEECH_KEY, key.trim())
      .putString(KEY_AZURE_SPEECH_REGION, region.trim().lowercase(Locale.ROOT))
      .apply()
  }

  companion object {
    const val PREFS_NAME = "edu_tts_prefs"
    private const val KEY_SOURCE_MODE = "tts_voice_source_mode"
    private const val KEY_LANGUAGE_MODE = "tts_language_mode"
    private const val KEY_SPEECH_RATE = "tts_speech_rate"
    private const val KEY_AI_VOICE_PREFIX = "tts_ai_voice_"
    private const val KEY_OFFLINE_VOICE_PREFIX = "tts_offline_voice_"
    private const val KEY_AZURE_SPEECH_KEY = "azure_speech_key"
    private const val KEY_AZURE_SPEECH_REGION = "azure_speech_region"
  }
}

/**
 * Lightweight, zero-SDK online Microsoft Neural TTS synthesizer running strictly on [Dispatchers.IO].
 * - Tier 1 (optional): User-provided Azure Cognitive Services Speech REST API.
 * - Tier 2 (default keyless): Microsoft Edge Neural Read-Aloud WebSocket via OkHttp.
 * Enforces a strict 4-second timeout so slow/blocked networks never stall document reading.
 */
@Keep
class OnlineNeuralTtsClient {
  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(SYNTHESIS_TIMEOUT_MS, TimeUnit.MILLISECONDS)
      .readTimeout(SYNTHESIS_TIMEOUT_MS, TimeUnit.MILLISECONDS)
      .writeTimeout(SYNTHESIS_TIMEOUT_MS, TimeUnit.MILLISECONDS)
      .callTimeout(SYNTHESIS_TIMEOUT_MS, TimeUnit.MILLISECONDS)
      .retryOnConnectionFailure(false)
      .build()
  }

  suspend fun synthesizeToMp3(
    text: String,
    voice: NeuralVoicePreset,
    speed: Float,
    outputFile: File,
    azureKey: String = "",
    azureRegion: String = "",
  ): Result<File> = withContext(Dispatchers.IO) {
    val cleanText = text.trim()
    if (cleanText.isEmpty()) {
      return@withContext Result.failure(IllegalArgumentException("Empty TTS text"))
    }

    val ssml = buildSsml(cleanText, voice, speed)

    // Tier 1: Optional Azure Speech REST API if both key and valid region are configured
    val trimmedKey = azureKey.trim()
    val trimmedRegion = azureRegion.trim().lowercase(Locale.ROOT)
    if (trimmedKey.isNotEmpty() && isValidAzureRegion(trimmedRegion)) {
      val azureResult = runCatching {
        withTimeout(SYNTHESIS_TIMEOUT_MS) {
          synthesizeViaAzureRest(ssml, trimmedKey, trimmedRegion, outputFile)
        }
      }
      if (azureResult.isSuccess) {
        return@withContext azureResult
      }
    }

    // Tier 2: Default keyless Edge Neural WebSocket
    runCatching {
      withTimeout(SYNTHESIS_TIMEOUT_MS) {
        synthesizeViaEdgeWebSocket(ssml, outputFile)
      }
    }
  }

  private fun synthesizeViaAzureRest(
    ssml: String,
    azureKey: String,
    azureRegion: String,
    outputFile: File,
  ): File {
    val endpoint = "https://$azureRegion.tts.speech.microsoft.com/cognitiveservices/v1"
    val request = Request.Builder()
      .url(endpoint)
      .header("Ocp-Apim-Subscription-Key", azureKey)
      .header("Content-Type", "application/ssml+xml")
      .header("X-Microsoft-OutputFormat", OUTPUT_FORMAT)
      .header("User-Agent", "EduOffice-Android")
      .post(ssml.toRequestBody("application/ssml+xml; charset=utf-8".toMediaType()))
      .build()

    httpClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        error("Azure TTS HTTP ${response.code}")
      }
      val bytes = response.body?.bytes() ?: error("Azure TTS empty body")
      if (bytes.size < MIN_VALID_MP3_BYTES) {
        error("Azure TTS audio too small (${bytes.size} bytes)")
      }
      writeFileAtomically(outputFile, bytes)
      return outputFile
    }
  }

  private suspend fun synthesizeViaEdgeWebSocket(
    ssml: String,
    outputFile: File,
  ): File = suspendCancellableCoroutine { cont ->
    val connectionId = UUID.randomUUID().toString().replace("-", "")
    val requestId = UUID.randomUUID().toString().replace("-", "")
    val gec = computeSecMsGec()
    val url = "$EDGE_WSS_ENDPOINT?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
      "&Sec-MS-GEC=$gec" +
      "&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION" +
      "&ConnectionId=$connectionId"

    val request = Request.Builder()
      .url(url)
      .header("Pragma", "no-cache")
      .header("Cache-Control", "no-cache")
      .header("Origin", EDGE_ORIGIN)
      .header("User-Agent", EDGE_USER_AGENT)
      .header("Accept-Encoding", "gzip, deflate, br")
      .header("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7")
      .build()

    val audioBuffer = ByteArrayOutputStream(32 * 1024)
    var settled = false

    fun failOnce(t: Throwable) {
      if (!settled) {
        settled = true
        if (cont.isActive) {
          cont.resumeWith(Result.failure(t))
        }
      }
    }

    fun succeedOnce(ws: WebSocket) {
      if (!settled) {
        settled = true
        runCatching { ws.close(1000, "done") }
        val bytes = audioBuffer.toByteArray()
        if (bytes.size < MIN_VALID_MP3_BYTES) {
          if (cont.isActive) {
            cont.resumeWith(Result.failure(IllegalStateException("Empty Edge TTS audio")))
          }
          return
        }
        runCatching {
          writeFileAtomically(outputFile, bytes)
          outputFile
        }.onSuccess { file ->
          if (cont.isActive) cont.resume(file)
        }.onFailure { err ->
          if (cont.isActive) cont.resumeWith(Result.failure(err))
        }
      }
    }

    val webSocket = httpClient.newWebSocket(
      request,
      object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
          val timestamp = formatRfc1123Timestamp()
          val configFrame = buildString {
            append("X-Timestamp:").append(timestamp).append("\r\n")
            append("Content-Type:application/json; charset=utf-8\r\n")
            append("Path:speech.config\r\n\r\n")
            append("{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{")
            append("\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"")
            append("},\"outputFormat\":\"").append(OUTPUT_FORMAT).append("\"}}}}")
          }
          val ssmlFrame = buildString {
            append("X-RequestId:").append(requestId).append("\r\n")
            append("Content-Type:application/ssml+xml\r\n")
            append("X-Timestamp:").append(timestamp).append("\r\n")
            append("Path:ssml\r\n\r\n")
            append(ssml)
          }
          val sentConfig = webSocket.send(configFrame)
          val sentSsml = webSocket.send(ssmlFrame)
          if (!sentConfig || !sentSsml) {
            runCatching { webSocket.cancel() }
            failOnce(IllegalStateException("Failed to send Edge TTS frames"))
          }
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
          if (settled) return
          val payload = extractAudioPayload(bytes.toByteArray())
          if (payload != null && payload.isNotEmpty()) {
            audioBuffer.write(payload)
          }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
          if (settled) return
          if (text.contains("Path:turn.end", ignoreCase = true)) {
            succeedOnce(webSocket)
          }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
          if (!settled) {
            if (audioBuffer.size() >= MIN_VALID_MP3_BYTES) {
              succeedOnce(webSocket)
            } else {
              failOnce(IllegalStateException("Edge TTS closing early ($code)"))
            }
          }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
          if (!settled) {
            if (audioBuffer.size() >= MIN_VALID_MP3_BYTES) {
              succeedOnce(webSocket)
            } else {
              failOnce(IllegalStateException("Edge TTS closed without audio ($code)"))
            }
          }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
          failOnce(t)
        }
      },
    )

    cont.invokeOnCancellation {
      settled = true
      runCatching { webSocket.cancel() }
    }
  }

  private fun writeFileAtomically(target: File, bytes: ByteArray) {
    target.parentFile?.mkdirs()
    val tmp = File(target.parentFile, "${target.name}.tmp")
    tmp.writeBytes(bytes)
    if (target.exists()) {
      target.delete()
    }
    if (!tmp.renameTo(target)) {
      target.writeBytes(bytes)
      tmp.delete()
    }
  }

  private fun formatRfc1123Timestamp(): String {
    val fmt = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date())
  }

  companion object {
    const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    const val SEC_MS_GEC_VERSION = "1-130.0.2849.68"
    const val OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3"
    const val SYNTHESIS_TIMEOUT_MS = 4000L
    private const val MIN_VALID_MP3_BYTES = 128
    private const val WIN_EPOCH_OFFSET_SECONDS = 11644473600L
    private const val EDGE_WSS_ENDPOINT =
      "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
    private const val EDGE_ORIGIN = "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold"
    private const val EDGE_USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0"

    private val AZURE_REGION_REGEX = Regex("^[a-z0-9-]{2,32}$")
    private val PATH_AUDIO_MARKER = "Path:audio\r\n".toByteArray(StandardCharsets.US_ASCII)

    fun isValidAzureRegion(region: String): Boolean {
      return AZURE_REGION_REGEX.matches(region.trim().lowercase(Locale.ROOT))
    }

    /**
     * Computes Microsoft Edge `Sec-MS-GEC` SHA-256 token in pure Kotlin:
     * 1. Convert Unix epoch seconds to Windows FILETIME seconds (+11644473600).
     * 2. Round down to a multiple of 300 seconds (5-minute window).
     * 3. Multiply by 10_000_000 (100-nanosecond ticks).
     * 4. Concatenate with TRUSTED_CLIENT_TOKEN and SHA-256 hash to uppercase hex.
     */
    fun computeSecMsGec(nowSeconds: Long = System.currentTimeMillis() / 1000L): String {
      val winSeconds = nowSeconds + WIN_EPOCH_OFFSET_SECONDS
      val roundedSeconds = winSeconds - (winSeconds % 300L)
      val ticks = roundedSeconds * 10_000_000L
      val payload = "${ticks}$TRUSTED_CLIENT_TOKEN"
      val digest = MessageDigest.getInstance("SHA-256")
        .digest(payload.toByteArray(StandardCharsets.US_ASCII))
      val hex = StringBuilder(digest.size * 2)
      for (b in digest) {
        hex.append(String.format(Locale.US, "%02X", b.toInt() and 0xFF))
      }
      return hex.toString()
    }

    fun escapeXml(raw: String): String {
      val sb = StringBuilder(raw.length + 16)
      for (ch in raw) {
        when (ch) {
          '&' -> sb.append("&amp;")
          '<' -> sb.append("&lt;")
          '>' -> sb.append("&gt;")
          '"' -> sb.append("&quot;")
          '\'' -> sb.append("&apos;")
          else -> {
            val code = ch.code
            val isLegalXmlChar = code == 0x9 || code == 0xA || code == 0xD ||
              (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (isLegalXmlChar) {
              sb.append(ch)
            }
          }
        }
      }
      return sb.toString()
    }

    fun formatProsodyRate(speed: Float): String {
      val pct = ((speed.coerceIn(0.5f, 2.0f) - 1.0f) * 100f).roundToInt()
      return if (pct >= 0) "+$pct%" else "$pct%"
    }

    fun buildSsml(text: String, voice: NeuralVoicePreset, speed: Float): String {
      val rate = formatProsodyRate(speed)
      val escaped = escapeXml(text)
      return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='${voice.localeTag}'>" +
        "<voice name='${voice.id}'>" +
        "<prosody pitch='+0Hz' rate='$rate' volume='+0%'>$escaped</prosody>" +
        "</voice>" +
        "</speak>"
    }

    /**
     * Extracts raw MP3 bytes from a Microsoft Edge WebSocket binary audio frame.
     */
    fun extractAudioPayload(frame: ByteArray): ByteArray? {
      if (frame.size <= 2) return null
      val headerLen = ((frame[0].toInt() and 0xFF) shl 8) or (frame[1].toInt() and 0xFF)
      val payloadStart = 2 + headerLen
      if (headerLen > 0 && payloadStart <= frame.size) {
        val header = String(frame, 2, headerLen, StandardCharsets.UTF_8)
        if (header.contains("Path:audio", ignoreCase = true)) {
          return if (payloadStart < frame.size) {
            frame.copyOfRange(payloadStart, frame.size)
          } else {
            null
          }
        }
      }
      // Fallback: search for literal "Path:audio\r\n" marker
      val markerIdx = indexOfBytes(frame, PATH_AUDIO_MARKER)
      if (markerIdx >= 0) {
        val start = markerIdx + PATH_AUDIO_MARKER.size
        if (start < frame.size) {
          return frame.copyOfRange(start, frame.size)
        }
      }
      return null
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
      if (needle.isEmpty() || haystack.size < needle.size) return -1
      outer@ for (i in 0..(haystack.size - needle.size)) {
        for (j in needle.indices) {
          if (haystack[i + j] != needle[j]) continue@outer
        }
        return i
      }
      return -1
    }
  }
}
