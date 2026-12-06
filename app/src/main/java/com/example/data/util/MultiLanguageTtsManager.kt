package com.example.data.util

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.annotation.Keep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

@Keep
enum class TtsLanguageMode(
  val labelVi: String,
  val shortLabelVi: String,
  val fixedLocale: Locale?,
) {
  AUTO("Tự động nhận diện (Việt / Anh / Khmer)", "Tự động", null),
  VI("Tiếng Việt (vi-VN)", "Tiếng Việt", Locale("vi", "VN")),
  EN("Tiếng Anh (en-US)", "Tiếng Anh", Locale.US),
  KM("Tiếng Khmer (km-KH)", "Tiếng Khmer", Locale("km", "KH")),
}

@Keep
data class TtsVoiceOption(
  val id: String,
  val displayName: String,
  val localeTag: String,
  val quality: Int,
  val isOffline: Boolean,
)

/**
 * Shared Compose-observable TTS manager used by both Word and PDF viewers.
 * Delegates internally to [HybridTtsEngine] for online Microsoft Neural AI voices
 * (Hoài My default) with seamless offline Android TTS fallback.
 */
@Keep
class MultiLanguageTtsManager(
  private val context: Context,
) {
  private val prefsStore = TtsPreferencesStore(context)

  var isSpeaking by mutableStateOf(false)
    private set

  var isPaused by mutableStateOf(false)
    private set

  var speechRate by mutableFloatStateOf(prefsStore.getSpeechRate())
    private set

  var languageMode by mutableStateOf(prefsStore.getLanguageMode())
    private set

  var voiceSourceMode by mutableStateOf(prefsStore.getVoiceSourceMode())
    private set

  var activeLocaleLabel by mutableStateOf("Việt")
    private set

  var isUsingOnlineAi by mutableStateOf(voiceSourceMode == TtsVoiceSourceMode.AUTO)
    private set

  var activeEngineBadgeText by mutableStateOf(
    if (voiceSourceMode == TtsVoiceSourceMode.AUTO) {
      "AI • ${NeuralVoiceCatalog.VI_HOAI_MY.shortName}"
    } else {
      HybridTtsEngine.OFFLINE_BADGE_TEXT
    }
  )
    private set

  var currentChunkIndex by mutableIntStateOf(0)
    private set

  var totalChunks by mutableIntStateOf(0)
    private set

  var availableVoices by mutableStateOf<List<TtsVoiceOption>>(emptyList())
    private set

  var selectedVoiceId by mutableStateOf<String?>(null)
    private set

  var selectedAiVoiceByLang by mutableStateOf<Map<String, String>>(prefsStore.getAllSelectedAiVoiceMap())
    private set

  var azureSpeechKey by mutableStateOf(prefsStore.getAzureSpeechKey())
    private set

  var azureSpeechRegion by mutableStateOf(prefsStore.getAzureSpeechRegion())
    private set

  var previewingVoiceId by mutableStateOf<String?>(null)
    private set

  var missingLanguageAlert by mutableStateOf<TtsLanguageMode?>(null)
    private set

  private var onAllChunksFinishedCallback: (() -> Unit)? = null

  private val engine = HybridTtsEngine(
    context = context,
    prefs = prefsStore,
    listener = object : HybridTtsStateListener {
      override fun onPlaybackStateChanged(isSpeaking: Boolean, isPaused: Boolean) {
        this@MultiLanguageTtsManager.isSpeaking = isSpeaking
        this@MultiLanguageTtsManager.isPaused = isPaused
      }

      override fun onChunkProgressChanged(currentIndex: Int, totalChunks: Int) {
        this@MultiLanguageTtsManager.currentChunkIndex = currentIndex
        this@MultiLanguageTtsManager.totalChunks = totalChunks
      }

      override fun onActiveEngineChanged(isOnlineAi: Boolean, badgeText: String, localeLabel: String) {
        this@MultiLanguageTtsManager.isUsingOnlineAi = isOnlineAi
        this@MultiLanguageTtsManager.activeEngineBadgeText = badgeText
        this@MultiLanguageTtsManager.activeLocaleLabel = localeLabel
      }

      override fun onAvailableOfflineVoicesChanged(voices: List<TtsVoiceOption>, selectedVoiceId: String?) {
        this@MultiLanguageTtsManager.availableVoices = voices
        this@MultiLanguageTtsManager.selectedVoiceId = selectedVoiceId
      }

      override fun onMissingLanguageAlert(mode: TtsLanguageMode?) {
        this@MultiLanguageTtsManager.missingLanguageAlert = mode
      }

      override fun onPreviewStateChanged(previewingVoiceId: String?) {
        this@MultiLanguageTtsManager.previewingVoiceId = previewingVoiceId
      }

      override fun onAllChunksFinished() {
        onAllChunksFinishedCallback?.invoke()
      }
    },
  )

  fun playText(
    rawText: String,
    startImmediately: Boolean = true,
    onFinishedAllChunks: (() -> Unit)? = null,
  ) {
    val prepared = splitTextIntoChunks(rawText, HYBRID_TARGET_CHUNK_CHARS)
    onAllChunksFinishedCallback = onFinishedAllChunks
    engine.playChunks(prepared, startImmediately = startImmediately)
  }

  fun togglePlayPause(
    fallbackTextProvider: (() -> String)? = null,
    onFinishedAllChunks: (() -> Unit)? = null,
  ) {
    if (isSpeaking) {
      pause()
      return
    }
    if (isPaused && engine.hasChunks()) {
      resume()
      return
    }
    val text = fallbackTextProvider?.invoke().orEmpty().trim()
    if (text.isNotEmpty()) {
      playText(text, startImmediately = true, onFinishedAllChunks = onFinishedAllChunks)
    } else if (engine.hasChunks()) {
      resume()
    } else {
      Toast.makeText(context, "Không có nội dung văn bản để đọc thành tiếng", Toast.LENGTH_SHORT).show()
    }
  }

  fun pause() {
    engine.pause()
  }

  fun resume() {
    engine.resume()
  }

  fun stop() {
    onAllChunksFinishedCallback = null
    engine.stop()
  }

  fun previousChunk(onBoundaryReached: (() -> Boolean)? = null) {
    engine.previousChunk(onBoundaryReached)
  }

  fun nextChunk(onBoundaryReached: (() -> Boolean)? = null) {
    engine.nextChunk(onBoundaryReached)
  }

  fun cycleSpeed() {
    val nextSpeed = when (speechRate) {
      0.75f -> 1.0f
      1.0f -> 1.25f
      1.25f -> 1.5f
      else -> 0.75f
    }
    setSpeed(nextSpeed)
  }

  fun setSpeed(rate: Float) {
    speechRate = rate.coerceIn(0.5f, 2.0f)
    engine.setSpeed(speechRate)
  }

  fun updateVoiceSourceMode(mode: TtsVoiceSourceMode) {
    voiceSourceMode = mode
    engine.updateVoiceSourceMode(mode)
  }

  fun updateLanguageMode(mode: TtsLanguageMode) {
    languageMode = mode
    engine.updateLanguageMode(mode)
  }

  fun selectAiVoice(preset: NeuralVoicePreset) {
    engine.selectAiVoice(preset)
    selectedAiVoiceByLang = prefsStore.getAllSelectedAiVoiceMap()
  }

  fun selectedAiVoiceFor(langKey: String): NeuralVoicePreset {
    val norm = NeuralVoiceCatalog.normalizeLangKey(langKey)
    val id = selectedAiVoiceByLang[norm]
    return NeuralVoiceCatalog.byId(id) ?: NeuralVoiceCatalog.defaultForLang(norm)
  }

  fun selectVoice(voiceId: String) {
    selectedVoiceId = voiceId
    engine.selectOfflineVoice(voiceId)
  }

  fun previewAiVoice(preset: NeuralVoicePreset) {
    engine.previewAiVoice(preset)
  }

  fun previewOfflineVoice(voiceId: String) {
    engine.previewOfflineVoice(voiceId)
  }

  fun saveAzureConfig(key: String, region: String) {
    val cleanKey = key.trim()
    val cleanRegion = region.trim().lowercase(Locale.ROOT)
    azureSpeechKey = cleanKey
    azureSpeechRegion = cleanRegion
    engine.saveAzureConfig(cleanKey, cleanRegion)
  }

  fun refreshAvailableVoicesForCurrentMode() {
    engine.refreshAvailableOfflineVoices()
    selectedAiVoiceByLang = prefsStore.getAllSelectedAiVoiceMap()
  }

  fun dismissMissingLanguageAlert() {
    missingLanguageAlert = null
  }

  fun openInstallTtsDataSettings() {
    missingLanguageAlert = null
    val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching {
      context.startActivity(installIntent)
      true
    }.getOrDefault(false)

    if (!launched) {
      val fallbackIntent = Intent("com.android.settings.TTS_SETTINGS").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      val fallbackLaunched = runCatching {
        context.startActivity(fallbackIntent)
        true
      }.getOrDefault(false)
      if (!fallbackLaunched) {
        runCatching {
          context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          )
        }
      }
    }
  }

  fun shutdown() {
    onAllChunksFinishedCallback = null
    engine.shutdown()
    isSpeaking = false
    isPaused = false
    previewingVoiceId = null
  }

  companion object {
    const val GOOGLE_TTS_PACKAGE = HybridTtsEngine.GOOGLE_TTS_PACKAGE
    const val MAX_UTTERANCE_CHARS = 850
    const val HYBRID_TARGET_CHUNK_CHARS = 240

    private val VIETNAMESE_DIACRITIC_CHARS =
      "ăâđêôơưĂÂĐÊÔƠƯáàảãạắằẳẵặấầẩẫậéèẻẽẹếềểễệíìỉĩịóòỏõọốồổỗộớờởỡợúùủũụứừửữựýỳỷỹỵ" +
        "ÁÀẢÃẠẮẰẲẴẶẤẦẨẪẬÉÈẺẼẸẾỀỂỄỆÍÌỈĨỊÓÒỎÕỌỐỒỔỖỘỚỜỞỠỢÚÙỦŨỤỨỪỬỮỰÝỲỶỸỴ"

    fun isGoogleTtsInstalled(context: Context): Boolean = HybridTtsEngine.isGoogleTtsInstalled(context)

    fun isDeviceOnline(context: Context): Boolean = HybridTtsEngine.isDeviceOnlineValidated(context)

    fun modeFromLocale(locale: Locale): TtsLanguageMode {
      return when (locale.language.lowercase(Locale.ROOT)) {
        "km", "khm" -> TtsLanguageMode.KM
        "en", "eng" -> TtsLanguageMode.EN
        else -> TtsLanguageMode.VI
      }
    }

    /**
     * Automatically detects the primary language of a sentence/chunk:
     * 1. Khmer script (\u1780..\u17FF or \u19E0..\u19FF) -> Locale("km", "KH")
     * 2. Vietnamese diacritics -> Locale("vi", "VN")
     * 3. Pure Latin without Vietnamese diacritics -> Locale.US
     */
    fun detectChunkLocale(text: String): Locale {
      var khmerCount = 0
      var viDiacriticCount = 0
      var latinLetterCount = 0

      for (ch in text) {
        val code = ch.code
        if (code in 0x1780..0x17FF || code in 0x19E0..0x19FF) {
          khmerCount++
        } else if (VIETNAMESE_DIACRITIC_CHARS.indexOf(ch) >= 0) {
          viDiacriticCount++
        } else if (ch in 'a'..'z' || ch in 'A'..'Z') {
          latinLetterCount++
        }
      }

      if (khmerCount > 0) return Locale("km", "KH")
      if (viDiacriticCount > 0) return Locale("vi", "VN")
      if (latinLetterCount > 0) return Locale.US
      return Locale("vi", "VN")
    }

    /**
     * Splits arbitrary long text into responsive sentence chunks (~120–280 chars by default)
     * so online AI voices start speaking in < 1 second while honoring Latin (`.`, `!`, `?`, `;`, `\n`)
     * and Khmer (`។`, `៕`) sentence boundaries and language switches.
     */
    fun splitTextIntoChunks(
      rawText: String,
      maxChunkChars: Int = HYBRID_TARGET_CHUNK_CHARS,
    ): List<String> {
      val safeLimit = maxChunkChars.coerceIn(120, 950)
      val normalized = rawText
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .trim()
      if (normalized.isEmpty()) return emptyList()

      val result = mutableListOf<String>()
      val paragraphs = normalized.split(Regex("\\n+"))

      for (para in paragraphs) {
        val cleanPara = para.trim()
        if (cleanPara.isEmpty()) continue

        val sentences = splitIntoSentences(cleanPara)
        var currentBuilder = StringBuilder()
        var currentScriptLocale: String? = null

        for (sentence in sentences) {
          val s = sentence.trim()
          if (s.isEmpty()) continue
          val sentenceLocaleKey = detectChunkLocale(s).language

          if (s.length > safeLimit) {
            if (currentBuilder.isNotEmpty()) {
              result.add(currentBuilder.toString().trim())
              currentBuilder = StringBuilder()
              currentScriptLocale = null
            }
            splitOversizedSentence(s, safeLimit, result)
            continue
          }

          val scriptChanged = currentScriptLocale != null && currentScriptLocale != sentenceLocaleKey
          val exceedsLimit = currentBuilder.isNotEmpty() && (currentBuilder.length + 1 + s.length > safeLimit)

          if (scriptChanged || exceedsLimit) {
            result.add(currentBuilder.toString().trim())
            currentBuilder = StringBuilder(s)
            currentScriptLocale = sentenceLocaleKey
          } else {
            if (currentBuilder.isNotEmpty()) {
              currentBuilder.append(' ')
            }
            currentBuilder.append(s)
            currentScriptLocale = sentenceLocaleKey
          }
        }

        if (currentBuilder.isNotEmpty()) {
          result.add(currentBuilder.toString().trim())
        }
      }

      return result.filter { it.isNotBlank() }
    }

    private fun splitIntoSentences(paragraph: String): List<String> {
      val list = mutableListOf<String>()
      val sb = StringBuilder()
      for (i in paragraph.indices) {
        val ch = paragraph[i]
        sb.append(ch)
        val isDelimiter = ch == '.' || ch == '!' || ch == '?' || ch == ';' ||
          ch == '\u17D4' || ch == '\u17D5' // Khmer Khan (។) and Bariyoosan (៕)
        if (isDelimiter) {
          val nextChar = paragraph.getOrNull(i + 1)
          if (nextChar == null || nextChar.isWhitespace() || ch == '\u17D4' || ch == '\u17D5') {
            val built = sb.toString().trim()
            if (built.isNotEmpty()) {
              list.add(built)
            }
            sb.setLength(0)
          }
        }
      }
      val tail = sb.toString().trim()
      if (tail.isNotEmpty()) {
        list.add(tail)
      }
      return list
    }

    private fun splitOversizedSentence(sentence: String, maxLen: Int, out: MutableList<String>) {
      var start = 0
      while (start < sentence.length) {
        val endCandidate = (start + maxLen).coerceAtMost(sentence.length)
        if (endCandidate == sentence.length) {
          val piece = sentence.substring(start, endCandidate).trim()
          if (piece.isNotEmpty()) out.add(piece)
          break
        }
        var splitAt = sentence.lastIndexOf(',', endCandidate).takeIf { it > start + maxLen / 2 }
          ?: sentence.lastIndexOf(' ', endCandidate)
        if (splitAt <= start + maxLen / 3) {
          splitAt = endCandidate
        } else if (sentence[splitAt] == ',') {
          splitAt += 1
        }
        val piece = sentence.substring(start, splitAt).trim()
        if (piece.isNotEmpty()) out.add(piece)
        start = splitAt
      }
    }
  }
}

@Composable
fun rememberMultiLanguageTtsManager(): MultiLanguageTtsManager {
  val context = LocalContext.current
  val manager = remember(context) { MultiLanguageTtsManager(context) }
  DisposableEffect(manager) {
    onDispose {
      manager.shutdown()
    }
  }
  return manager
}
