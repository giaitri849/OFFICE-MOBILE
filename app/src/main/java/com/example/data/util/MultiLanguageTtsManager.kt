package com.example.data.util

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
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

@Keep
class MultiLanguageTtsManager(
  private val context: Context,
) {
  private val mainHandler = Handler(Looper.getMainLooper())
  private var tts: TextToSpeech? = null
  private var isEngineReady = false

  var isSpeaking by mutableStateOf(false)
    private set

  var isPaused by mutableStateOf(false)
    private set

  var speechRate by mutableFloatStateOf(1.0f)
    private set

  var languageMode by mutableStateOf(TtsLanguageMode.AUTO)
    private set

  var activeLocaleLabel by mutableStateOf("Tự động")
    private set

  var currentChunkIndex by mutableIntStateOf(0)
    private set

  var totalChunks by mutableIntStateOf(0)
    private set

  var availableVoices by mutableStateOf<List<TtsVoiceOption>>(emptyList())
    private set

  var selectedVoiceId by mutableStateOf<String?>(null)
    private set

  var missingLanguageAlert by mutableStateOf<TtsLanguageMode?>(null)
    private set

  private var chunks: List<String> = emptyList()
  private var onAllChunksFinishedCallback: (() -> Unit)? = null
  private var pendingSpeakAfterInit: Boolean = false
  private val preferredVoiceByLang = mutableMapOf<String, String>()

  init {
    initEngine(preferGoogleEngine = isGoogleTtsInstalled(context))
  }

  private fun initEngine(preferGoogleEngine: Boolean) {
    val listener = TextToSpeech.OnInitListener { status ->
      mainHandler.post {
        if (status == TextToSpeech.SUCCESS) {
          isEngineReady = true
          configureUtteranceListener()
          refreshAvailableVoicesForCurrentMode()
          if (pendingSpeakAfterInit && chunks.isNotEmpty()) {
            pendingSpeakAfterInit = false
            speakChunkAt(currentChunkIndex)
          }
        } else if (preferGoogleEngine) {
          // Fallback to default system TTS engine if Google engine init failed
          runCatching { tts?.shutdown() }
          tts = null
          initEngine(preferGoogleEngine = false)
        }
      }
    }

    tts = try {
      if (preferGoogleEngine) {
        TextToSpeech(context.applicationContext, listener, GOOGLE_TTS_PACKAGE)
      } else {
        TextToSpeech(context.applicationContext, listener)
      }
    } catch (_: Throwable) {
      TextToSpeech(context.applicationContext, listener)
    }
  }

  private fun configureUtteranceListener() {
    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
      override fun onStart(utteranceId: String?) {
        mainHandler.post {
          isSpeaking = true
          isPaused = false
        }
      }

      override fun onDone(utteranceId: String?) {
        mainHandler.post {
          if (!isSpeaking || isPaused) return@post
          val nextIdx = currentChunkIndex + 1
          if (nextIdx < chunks.size) {
            currentChunkIndex = nextIdx
            speakChunkAt(nextIdx)
          } else {
            isSpeaking = false
            isPaused = false
            val finishedCb = onAllChunksFinishedCallback
            if (finishedCb != null) {
              finishedCb.invoke()
            }
          }
        }
      }

      @Deprecated("Deprecated in Java")
      override fun onError(utteranceId: String?) {
        mainHandler.post {
          isSpeaking = false
        }
      }

      override fun onError(utteranceId: String?, errorCode: Int) {
        mainHandler.post {
          isSpeaking = false
        }
      }
    })
  }

  fun playText(
    rawText: String,
    startImmediately: Boolean = true,
    onFinishedAllChunks: (() -> Unit)? = null,
  ) {
    val prepared = splitTextIntoChunks(rawText, MAX_UTTERANCE_CHARS)
    onAllChunksFinishedCallback = onFinishedAllChunks
    chunks = prepared
    totalChunks = prepared.size
    currentChunkIndex = 0

    if (prepared.isEmpty()) {
      isSpeaking = false
      isPaused = false
      return
    }

    if (!startImmediately) {
      isSpeaking = false
      isPaused = true
      return
    }

    if (!isEngineReady) {
      pendingSpeakAfterInit = true
      return
    }

    speakChunkAt(0)
  }

  fun togglePlayPause(fallbackTextProvider: (() -> String)? = null, onFinishedAllChunks: (() -> Unit)? = null) {
    if (isSpeaking) {
      pause()
      return
    }
    if (isPaused && chunks.isNotEmpty()) {
      resume()
      return
    }
    val text = fallbackTextProvider?.invoke().orEmpty().trim()
    if (text.isNotEmpty()) {
      playText(text, startImmediately = true, onFinishedAllChunks = onFinishedAllChunks)
    } else if (chunks.isNotEmpty()) {
      speakChunkAt(currentChunkIndex.coerceIn(0, chunks.lastIndex))
    } else {
      Toast.makeText(context, "Không có nội dung văn bản để đọc thành tiếng", Toast.LENGTH_SHORT).show()
    }
  }

  fun pause() {
    runCatching { tts?.stop() }
    isSpeaking = false
    isPaused = chunks.isNotEmpty()
  }

  fun resume() {
    if (chunks.isEmpty()) return
    isPaused = false
    speakChunkAt(currentChunkIndex.coerceIn(0, chunks.lastIndex))
  }

  fun stop() {
    pendingSpeakAfterInit = false
    onAllChunksFinishedCallback = null
    runCatching { tts?.stop() }
    isSpeaking = false
    isPaused = false
    currentChunkIndex = 0
  }

  fun previousChunk(onBoundaryReached: (() -> Boolean)? = null) {
    if (currentChunkIndex > 0) {
      currentChunkIndex -= 1
      speakChunkAt(currentChunkIndex)
    } else if (onBoundaryReached?.invoke() != true && chunks.isNotEmpty()) {
      currentChunkIndex = 0
      speakChunkAt(0)
    }
  }

  fun nextChunk(onBoundaryReached: (() -> Boolean)? = null) {
    if (currentChunkIndex + 1 < chunks.size) {
      currentChunkIndex += 1
      speakChunkAt(currentChunkIndex)
    } else {
      val handledByNextPage = onBoundaryReached?.invoke() == true
      if (!handledByNextPage) {
        stop()
      }
    }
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
    runCatching { tts?.setSpeechRate(speechRate) }
    if (isSpeaking && chunks.isNotEmpty()) {
      speakChunkAt(currentChunkIndex)
    }
  }

  fun updateLanguageMode(mode: TtsLanguageMode) {
    languageMode = mode
    refreshAvailableVoicesForCurrentMode()
    if (isSpeaking && chunks.isNotEmpty()) {
      speakChunkAt(currentChunkIndex)
    }
  }

  fun selectVoice(voiceId: String) {
    selectedVoiceId = voiceId
    val langKey = currentTargetLocaleForVoiceList().language.lowercase(Locale.ROOT)
    preferredVoiceByLang[langKey] = voiceId
    if (isSpeaking && chunks.isNotEmpty()) {
      speakChunkAt(currentChunkIndex)
    }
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

  private fun currentTargetLocaleForVoiceList(): Locale {
    val modeLocale = languageMode.fixedLocale
    if (modeLocale != null) return modeLocale
    val currentChunk = chunks.getOrNull(currentChunkIndex).orEmpty()
    return if (currentChunk.isNotBlank()) detectChunkLocale(currentChunk) else Locale("vi", "VN")
  }

  fun refreshAvailableVoicesForCurrentMode() {
    val engine = tts ?: return
    val targetLocale = currentTargetLocaleForVoiceList()
    val ranked = getRankedVoicesForLocale(engine, targetLocale, isDeviceOnline(context))
    availableVoices = ranked.map { voice ->
      val qualityLabel = when {
        voice.quality >= Voice.QUALITY_VERY_HIGH -> "Chất lượng rất cao"
        voice.quality >= Voice.QUALITY_HIGH -> "Chất lượng cao"
        else -> "Chuẩn"
      }
      val netLabel = if (voice.isNetworkConnectionRequired) "Online" else "Ngoại tuyến"
      TtsVoiceOption(
        id = voice.name,
        displayName = "${voice.locale.displayLanguage} • $qualityLabel ($netLabel)",
        localeTag = voice.locale.toLanguageTag(),
        quality = voice.quality,
        isOffline = !voice.isNetworkConnectionRequired,
      )
    }
    val langKey = targetLocale.language.lowercase(Locale.ROOT)
    selectedVoiceId = preferredVoiceByLang[langKey] ?: availableVoices.firstOrNull()?.id
  }

  private fun speakChunkAt(index: Int) {
    val engine = tts ?: return
    if (!isEngineReady || index !in chunks.indices) return

    val chunkText = chunks[index].trim()
    if (chunkText.isEmpty()) return

    val targetLocale = languageMode.fixedLocale ?: detectChunkLocale(chunkText)
    activeLocaleLabel = when (targetLocale.language.lowercase(Locale.ROOT)) {
      "km", "khm" -> "Khmer"
      "en", "eng" -> "Anh"
      else -> "Việt"
    }

    if (!applyBestVoiceOrLanguage(engine, targetLocale)) {
      isSpeaking = false
      isPaused = true
      missingLanguageAlert = modeFromLocale(targetLocale)
      return
    }

    refreshAvailableVoicesForCurrentMode()
    runCatching {
      engine.setSpeechRate(speechRate)
      engine.setPitch(1.0f)
      val params = Bundle().apply {
        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
      }
      isSpeaking = true
      isPaused = false
      engine.speak(
        chunkText,
        TextToSpeech.QUEUE_FLUSH,
        params,
        "edu_tts_${System.currentTimeMillis()}_$index",
      )
    }.onFailure {
      isSpeaking = false
    }
  }

  private fun applyBestVoiceOrLanguage(engine: TextToSpeech, targetLocale: Locale): Boolean {
    val availability = runCatching { engine.isLanguageAvailable(targetLocale) }
      .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)

    val rankedVoices = getRankedVoicesForLocale(engine, targetLocale, isDeviceOnline(context))
    if (availability == TextToSpeech.LANG_MISSING_DATA ||
      (availability == TextToSpeech.LANG_NOT_SUPPORTED && rankedVoices.isEmpty())
    ) {
      // Try alternate locale variants (e.g. en_GB if en_US missing, or Locale("km") without country)
      val fallbackLocale = when (targetLocale.language.lowercase(Locale.ROOT)) {
        "km", "khm" -> Locale("km")
        "en", "eng" -> Locale.UK
        "vi", "vie" -> Locale("vi")
        else -> targetLocale
      }
      val fallbackAvail = runCatching { engine.isLanguageAvailable(fallbackLocale) }
        .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
      if ((fallbackAvail == TextToSpeech.LANG_MISSING_DATA || fallbackAvail == TextToSpeech.LANG_NOT_SUPPORTED) &&
        rankedVoices.isEmpty()
      ) {
        return false
      }
    }

    val langKey = targetLocale.language.lowercase(Locale.ROOT)
    val userPreferredVoiceId = preferredVoiceByLang[langKey]
    val chosenVoice = rankedVoices.firstOrNull { it.name == userPreferredVoiceId }
      ?: rankedVoices.firstOrNull()

    if (chosenVoice != null) {
      val voiceApplied = runCatching {
        engine.voice = chosenVoice
        selectedVoiceId = chosenVoice.name
        true
      }.getOrDefault(false)
      if (voiceApplied) return true
    }

    val setLangRes = runCatching { engine.setLanguage(targetLocale) }
      .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
    return setLangRes != TextToSpeech.LANG_MISSING_DATA &&
      setLangRes != TextToSpeech.LANG_NOT_SUPPORTED
  }

  fun shutdown() {
    pendingSpeakAfterInit = false
    onAllChunksFinishedCallback = null
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
    isSpeaking = false
    isPaused = false
  }

  companion object {
    const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
    const val MAX_UTTERANCE_CHARS = 850

    private val VIETNAMESE_DIACRITIC_CHARS =
      "ăâđêôơưĂÂĐÊÔƠƯáàảãạắằẳẵặấầẩẫậéèẻẽẹếềểễệíìỉĩịóòỏõọốồổỗộớờởỡợúùủũụứừửữựýỳỷỹỵ" +
        "ÁÀẢÃẠẮẰẲẴẶẤẦẨẪẬÉÈẺẼẸẾỀỂỄỆÍÌỈĨỊÓÒỎÕỌỐỒỔỖỘỚỜỞỠỢÚÙỦŨỤỨỪỬỮỰÝỲỶỸỴ"

    fun isGoogleTtsInstalled(context: Context): Boolean {
      return runCatching {
        context.packageManager.getPackageInfo(GOOGLE_TTS_PACKAGE, 0)
        true
      }.getOrDefault(false)
    }

    fun isDeviceOnline(context: Context): Boolean {
      return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
          ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      }.getOrDefault(false)
    }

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

      if (khmerCount > 0) {
        return Locale("km", "KH")
      }
      if (viDiacriticCount > 0) {
        return Locale("vi", "VN")
      }
      if (latinLetterCount > 0) {
        return Locale.US
      }
      return Locale("vi", "VN")
    }

    /**
     * Splits arbitrary long text into clean sentence/paragraph chunks strictly under [maxChunkChars]
     * (< 1,000 characters) while respecting Latin (`.`, `!`, `?`, `;`, `\n`) and Khmer (`។`, `៕`) boundaries.
     */
    fun splitTextIntoChunks(rawText: String, maxChunkChars: Int = MAX_UTTERANCE_CHARS): List<String> {
      val safeLimit = maxChunkChars.coerceIn(200, 950)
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

        // If paragraph contains mixed Khmer and non-Khmer scripts, split sentences individually so
        // AUTO mode can switch voices accurately per sentence.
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
        var splitAt = sentence.lastIndexOf(' ', endCandidate)
        if (splitAt <= start + maxLen / 3) {
          splitAt = endCandidate
        }
        val piece = sentence.substring(start, splitAt).trim()
        if (piece.isNotEmpty()) out.add(piece)
        start = splitAt
      }
    }

    private fun getRankedVoicesForLocale(
      engine: TextToSpeech,
      targetLocale: Locale,
      isOnline: Boolean,
    ): List<Voice> {
      val allVoices = runCatching { engine.voices }.getOrNull() ?: return emptyList()
      val targetLang = targetLocale.language.lowercase(Locale.ROOT)
      val validLangCodes = when (targetLang) {
        "km", "khm" -> setOf("km", "khm")
        "en", "eng" -> setOf("en", "eng")
        else -> setOf("vi", "vie")
      }

      return allVoices
        .filter { voice ->
          val vLang = runCatching { voice.locale?.language?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
          vLang in validLangCodes &&
            voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
        }
        .sortedWith(
          compareByDescending<Voice> { voice ->
            // When offline, strictly prefer offline voices
            if (!isOnline) !voice.isNetworkConnectionRequired else true
          }
            .thenByDescending { it.quality }
            .thenByDescending { !it.isNetworkConnectionRequired }
            .thenBy { it.latency }
        )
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
