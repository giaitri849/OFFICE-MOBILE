package com.example.data.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.annotation.Keep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Keep
internal interface HybridTtsStateListener {
  fun onPlaybackStateChanged(isSpeaking: Boolean, isPaused: Boolean)
  fun onChunkProgressChanged(currentIndex: Int, totalChunks: Int)
  fun onActiveEngineChanged(isOnlineAi: Boolean, badgeText: String, localeLabel: String)
  fun onAvailableOfflineVoicesChanged(voices: List<TtsVoiceOption>, selectedVoiceId: String?)
  fun onMissingLanguageAlert(mode: TtsLanguageMode?)
  fun onPreviewStateChanged(previewingVoiceId: String?)
  fun onAllChunksFinished()
}

private data class PrefetchEntry(
  val chunkIndex: Int,
  val voiceId: String,
  val speed: Float,
  val file: File,
  val deferred: Deferred<File?>,
)

private data class PendingOfflineUtterance(
  val chunkIndex: Int,
  val text: String,
  val locale: Locale,
  val generation: Long,
  val isPreview: Boolean,
  val forcedVoiceId: String? = null,
)

/**
 * 3-Tier Hybrid TTS playback engine shared across Word and PDF viewers:
 * - Tier 1/2: Online Microsoft Neural voices (default Hoai My) played via MediaPlayer with 1-sentence prefetch.
 * - Tier 3: Instant automatic fallback to on-device Android TextToSpeech with 30-second online cooldown.
 */
@Keep
internal class HybridTtsEngine(
  private val context: Context,
  private val prefs: TtsPreferencesStore,
  private val listener: HybridTtsStateListener,
) {
  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private val onlineClient = OnlineNeuralTtsClient()
  private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)

  private val generationId = AtomicLong(0L)
  private val prefetchMap = ConcurrentHashMap<Int, PrefetchEntry>()

  private var tts: TextToSpeech? = null
  private var isOfflineReady = false
  private var pendingOfflineUtterance: PendingOfflineUtterance? = null

  private var mediaPlayer: MediaPlayer? = null
  private var mediaPlayerPaused = false
  private var activeMediaFile: File? = null
  private var activeMediaSynthRate: Float = 1.0f

  private var currentSynthJob: Job? = null
  private var previewJob: Job? = null

  @Volatile
  private var onlineCooldownUntilMs: Long = 0L

  var voiceSourceMode: TtsVoiceSourceMode = prefs.getVoiceSourceMode()
    private set

  var languageMode: TtsLanguageMode = prefs.getLanguageMode()
    private set

  var speechRate: Float = prefs.getSpeechRate()
    private set

  var isSpeaking: Boolean = false
    private set

  var isPaused: Boolean = false
    private set

  var currentChunkIndex: Int = 0
    private set

  private var chunks: List<String> = emptyList()
  private var isShutdown = false

  init {
    cacheDir.mkdirs()
    pruneCacheFilesAsync(keepFiles = emptySet())
    initOfflineTts(preferGoogleEngine = isGoogleTtsInstalled(appContext))
    emitIdleBadge()
  }

  private fun initOfflineTts(preferGoogleEngine: Boolean) {
    val initListener = TextToSpeech.OnInitListener { status ->
      mainHandler.post {
        if (isShutdown) return@post
        if (status == TextToSpeech.SUCCESS) {
          isOfflineReady = true
          configureOfflineUtteranceListener()
          refreshAvailableOfflineVoices()
          val pending = pendingOfflineUtterance
          pendingOfflineUtterance = null
          if (pending != null && pending.generation == generationId.get()) {
            speakOfflineNow(pending)
          }
        } else if (preferGoogleEngine) {
          runCatching { tts?.shutdown() }
          tts = null
          initOfflineTts(preferGoogleEngine = false)
        }
      }
    }

    tts = try {
      if (preferGoogleEngine) {
        TextToSpeech(appContext, initListener, GOOGLE_TTS_PACKAGE)
      } else {
        TextToSpeech(appContext, initListener)
      }
    } catch (_: Throwable) {
      TextToSpeech(appContext, initListener)
    }
  }

  private fun configureOfflineUtteranceListener() {
    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
      override fun onStart(utteranceId: String?) {
        mainHandler.post {
          if (isShutdown) return@post
          if (utteranceId?.startsWith(PREVIEW_UTTERANCE_PREFIX) == true) return@post
          if (!matchesCurrentGeneration(utteranceId)) return@post
          isSpeaking = true
          isPaused = false
          listener.onPlaybackStateChanged(isSpeaking = true, isPaused = false)
        }
      }

      override fun onDone(utteranceId: String?) {
        mainHandler.post {
          if (isShutdown) return@post
          if (utteranceId?.startsWith(PREVIEW_UTTERANCE_PREFIX) == true) {
            listener.onPreviewStateChanged(null)
            return@post
          }
          if (!matchesCurrentGeneration(utteranceId)) return@post
          if (!isSpeaking || isPaused) return@post
          advanceToNextChunk()
        }
      }

      @Deprecated("Deprecated in Java")
      override fun onError(utteranceId: String?) {
        handleOfflineError(utteranceId)
      }

      override fun onError(utteranceId: String?, errorCode: Int) {
        handleOfflineError(utteranceId)
      }
    })
  }

  private fun handleOfflineError(utteranceId: String?) {
    mainHandler.post {
      if (isShutdown) return@post
      if (utteranceId?.startsWith(PREVIEW_UTTERANCE_PREFIX) == true) {
        listener.onPreviewStateChanged(null)
        return@post
      }
      if (!matchesCurrentGeneration(utteranceId)) return@post
      // Skip failing chunk gracefully rather than stalling mid-document if more chunks exist
      if (isSpeaking && !isPaused && currentChunkIndex + 1 < chunks.size) {
        advanceToNextChunk()
      } else {
        isSpeaking = false
        listener.onPlaybackStateChanged(isSpeaking = false, isPaused = isPaused)
      }
    }
  }

  fun playChunks(prepared: List<String>, startImmediately: Boolean) {
    stopInternal(resetPosition = true)
    chunks = prepared
    currentChunkIndex = 0
    listener.onChunkProgressChanged(0, prepared.size)

    if (prepared.isEmpty()) {
      isSpeaking = false
      isPaused = false
      listener.onPlaybackStateChanged(isSpeaking = false, isPaused = false)
      emitIdleBadge()
      return
    }

    if (!startImmediately) {
      isSpeaking = false
      isPaused = true
      listener.onPlaybackStateChanged(isSpeaking = false, isPaused = true)
      emitIdleBadge()
      return
    }

    startChunkAt(0)
  }

  fun hasChunks(): Boolean = chunks.isNotEmpty()

  fun pause() {
    if (!isSpeaking) return
    val mp = mediaPlayer
    if (mp != null) {
      val pausedSuccessfully = runCatching {
        if (mp.isPlaying) {
          mp.pause()
          true
        } else {
          false
        }
      }.getOrDefault(false)
      if (pausedSuccessfully) {
        mediaPlayerPaused = true
        isSpeaking = false
        isPaused = true
        listener.onPlaybackStateChanged(isSpeaking = false, isPaused = true)
        return
      }
    }

    // Cancel any in-flight synthesis or offline TTS utterance
    generationId.incrementAndGet()
    currentSynthJob?.cancel()
    currentSynthJob = null
    pendingOfflineUtterance = null
    releaseMediaPlayer()
    runCatching { tts?.stop() }
    isSpeaking = false
    isPaused = chunks.isNotEmpty()
    listener.onPlaybackStateChanged(isSpeaking = false, isPaused = isPaused)
  }

  fun resume() {
    if (chunks.isEmpty()) return
    val mp = mediaPlayer
    if (mp != null && mediaPlayerPaused) {
      val resumed = runCatching {
        mp.start()
        true
      }.getOrDefault(false)
      if (resumed) {
        mediaPlayerPaused = false
        isSpeaking = true
        isPaused = false
        listener.onPlaybackStateChanged(isSpeaking = true, isPaused = false)
        return
      }
    }
    isPaused = false
    startChunkAt(currentChunkIndex.coerceIn(0, chunks.lastIndex))
  }

  fun stop() {
    stopInternal(resetPosition = true)
  }

  private fun stopInternal(resetPosition: Boolean) {
    generationId.incrementAndGet()
    currentSynthJob?.cancel()
    currentSynthJob = null
    previewJob?.cancel()
    previewJob = null
    pendingOfflineUtterance = null
    cancelAllPrefetches()
    releaseMediaPlayer()
    runCatching { tts?.stop() }
    isSpeaking = false
    isPaused = false
    if (resetPosition) {
      currentChunkIndex = 0
      listener.onChunkProgressChanged(0, chunks.size)
    }
    listener.onPlaybackStateChanged(isSpeaking = false, isPaused = false)
    listener.onPreviewStateChanged(null)
  }

  fun previousChunk(onBoundaryReached: (() -> Boolean)?): Boolean {
    if (currentChunkIndex > 0) {
      currentChunkIndex -= 1
      listener.onChunkProgressChanged(currentChunkIndex, chunks.size)
      startChunkAt(currentChunkIndex)
      return true
    }
    if (onBoundaryReached?.invoke() == true) {
      return true
    }
    if (chunks.isNotEmpty()) {
      currentChunkIndex = 0
      listener.onChunkProgressChanged(0, chunks.size)
      startChunkAt(0)
    }
    return false
  }

  fun nextChunk(onBoundaryReached: (() -> Boolean)?): Boolean {
    if (currentChunkIndex + 1 < chunks.size) {
      currentChunkIndex += 1
      listener.onChunkProgressChanged(currentChunkIndex, chunks.size)
      startChunkAt(currentChunkIndex)
      return true
    }
    val handled = onBoundaryReached?.invoke() == true
    if (!handled) {
      stop()
    }
    return handled
  }

  fun setSpeed(rate: Float) {
    val clamped = rate.coerceIn(0.5f, 2.0f)
    speechRate = clamped
    prefs.setSpeechRate(clamped)
    runCatching { tts?.setSpeechRate(clamped) }

    val mp = mediaPlayer
    if (isSpeaking && mp != null) {
      // Apply instant relative speed adjustment without stuttering MediaPlayer,
      // and re-prefetch the next chunk at the new rate.
      val relativeSpeed = (clamped / activeMediaSynthRate).coerceIn(0.5f, 2.0f)
      val applied = runCatching {
        val params = mp.playbackParams
        params.speed = relativeSpeed
        mp.playbackParams = params
        true
      }.getOrDefault(false)
      cancelAllPrefetches()
      val gen = generationId.get()
      schedulePrefetchIfEligible(currentChunkIndex + 1, gen)
      if (applied) return
    }

    if (isSpeaking && chunks.isNotEmpty()) {
      startChunkAt(currentChunkIndex)
    }
  }

  fun updateVoiceSourceMode(mode: TtsVoiceSourceMode) {
    voiceSourceMode = mode
    prefs.setVoiceSourceMode(mode)
    if (mode == TtsVoiceSourceMode.AUTO) {
      onlineCooldownUntilMs = 0L
    }
    cancelAllPrefetches()
    if (isSpeaking && chunks.isNotEmpty()) {
      startChunkAt(currentChunkIndex)
    } else {
      emitIdleBadge()
    }
  }

  fun updateLanguageMode(mode: TtsLanguageMode) {
    languageMode = mode
    prefs.setLanguageMode(mode)
    cancelAllPrefetches()
    refreshAvailableOfflineVoices()
    if (isSpeaking && chunks.isNotEmpty()) {
      startChunkAt(currentChunkIndex)
    } else {
      emitIdleBadge()
    }
  }

  fun selectAiVoice(preset: NeuralVoicePreset) {
    prefs.setSelectedAiVoiceId(preset.languageKey, preset.id)
    onlineCooldownUntilMs = 0L
    cancelAllPrefetches()
    if (isSpeaking && chunks.isNotEmpty()) {
      startChunkAt(currentChunkIndex)
    } else {
      emitIdleBadge()
    }
  }

  fun selectOfflineVoice(voiceId: String) {
    val langKey = NeuralVoiceCatalog.normalizeLangKey(currentTargetLocaleForVoiceList().language)
    prefs.setPreferredOfflineVoiceId(langKey, voiceId)
    refreshAvailableOfflineVoices()
    if (isSpeaking && chunks.isNotEmpty() && voiceSourceMode == TtsVoiceSourceMode.OFFLINE_ONLY) {
      startChunkAt(currentChunkIndex)
    }
  }

  fun saveAzureConfig(key: String, region: String) {
    prefs.setAzureConfig(key, region)
    onlineCooldownUntilMs = 0L
    cancelAllPrefetches()
  }

  fun previewAiVoice(preset: NeuralVoicePreset) {
    // Stop active document playback cleanly before previewing a voice
    stopInternal(resetPosition = false)
    val gen = generationId.incrementAndGet()
    listener.onPreviewStateChanged(preset.id)

    val canTryOnline = isDeviceOnlineValidated(appContext)
    if (!canTryOnline) {
      val fallbackLocale = localeForLangKey(preset.languageKey)
      speakOfflineOrQueue(
        PendingOfflineUtterance(
          chunkIndex = -1,
          text = preset.sampleText,
          locale = fallbackLocale,
          generation = gen,
          isPreview = true,
        )
      )
      return
    }

    onlineCooldownUntilMs = 0L
    val previewFile = File(cacheDir, "preview_${preset.id}_${gen}.mp3")
    previewJob = engineScope.launch {
      val result = onlineClient.synthesizeToMp3(
        text = preset.sampleText,
        voice = preset,
        speed = speechRate,
        outputFile = previewFile,
        azureKey = prefs.getAzureSpeechKey(),
        azureRegion = prefs.getAzureSpeechRegion(),
      )
      mainHandler.post {
        if (isShutdown || generationId.get() != gen) {
          runCatching { previewFile.delete() }
          return@post
        }
        val mp3 = result.getOrNull()
        if (mp3 != null && mp3.exists() && mp3.length() > 128L) {
          playMediaFile(
            file = mp3,
            synthRate = speechRate,
            generation = gen,
            isPreview = true,
            onErrorFallback = {
              runCatching { mp3.delete() }
              speakOfflineOrQueue(
                PendingOfflineUtterance(
                  chunkIndex = -1,
                  text = preset.sampleText,
                  locale = localeForLangKey(preset.languageKey),
                  generation = gen,
                  isPreview = true,
                )
              )
            },
          )
        } else {
          runCatching { previewFile.delete() }
          speakOfflineOrQueue(
            PendingOfflineUtterance(
              chunkIndex = -1,
              text = preset.sampleText,
              locale = localeForLangKey(preset.languageKey),
              generation = gen,
              isPreview = true,
            )
          )
        }
      }
    }
  }

  fun previewOfflineVoice(voiceId: String) {
    stopInternal(resetPosition = false)
    val gen = generationId.incrementAndGet()
    listener.onPreviewStateChanged(voiceId)
    val targetLocale = currentTargetLocaleForVoiceList()
    val langKey = NeuralVoiceCatalog.normalizeLangKey(targetLocale.language)
    val sample = NeuralVoiceCatalog.defaultForLang(langKey).sampleText
    speakOfflineOrQueue(
      PendingOfflineUtterance(
        chunkIndex = -1,
        text = sample,
        locale = targetLocale,
        generation = gen,
        isPreview = true,
        forcedVoiceId = voiceId,
      )
    )
  }

  fun refreshAvailableOfflineVoices() {
    val engine = tts ?: return
    val targetLocale = currentTargetLocaleForVoiceList()
    val ranked = getRankedOfflineVoicesForLocale(engine, targetLocale, isDeviceOnlineValidated(appContext))
    val options = ranked.map { voice ->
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
    val langKey = NeuralVoiceCatalog.normalizeLangKey(targetLocale.language)
    val selected = prefs.getPreferredOfflineVoiceId(langKey) ?: options.firstOrNull()?.id
    listener.onAvailableOfflineVoicesChanged(options, selected)
  }

  private fun startChunkAt(index: Int) {
    if (isShutdown || index !in chunks.indices) return
    val chunkText = chunks[index].trim()
    if (chunkText.isEmpty()) {
      advanceToNextChunk()
      return
    }

    val gen = generationId.incrementAndGet()
    currentSynthJob?.cancel()
    currentSynthJob = null
    previewJob?.cancel()
    previewJob = null
    pendingOfflineUtterance = null
    releaseMediaPlayer()
    runCatching { tts?.stop() }
    listener.onPreviewStateChanged(null)

    currentChunkIndex = index
    listener.onChunkProgressChanged(index, chunks.size)

    val targetLocale = languageMode.fixedLocale ?: MultiLanguageTtsManager.detectChunkLocale(chunkText)
    val langKey = NeuralVoiceCatalog.normalizeLangKey(targetLocale.language)
    val localeLabel = labelForLangKey(langKey)
    val aiPreset = resolveAiVoiceForLang(langKey)

    // Delete previous chunk file right away to keep cache lightweight (< 5MB)
    deleteObsoleteChunkFileAsync(index - 1)

    if (shouldAttemptOnline()) {
      isSpeaking = true
      isPaused = false
      listener.onPlaybackStateChanged(isSpeaking = true, isPaused = false)
      listener.onActiveEngineChanged(
        isOnlineAi = true,
        badgeText = "AI • ${aiPreset.shortName}",
        localeLabel = localeLabel,
      )

      val activeSpeed = speechRate
      val prefetched = takeMatchingPrefetch(index, aiPreset.id, activeSpeed)

      currentSynthJob = engineScope.launch {
        val file: File? = if (prefetched != null) {
          runCatching { prefetched.deferred.await() }.getOrNull()
        } else {
          val outFile = File(cacheDir, "chunk_${gen}_${index}.mp3")
          onlineClient.synthesizeToMp3(
            text = chunkText,
            voice = aiPreset,
            speed = activeSpeed,
            outputFile = outFile,
            azureKey = prefs.getAzureSpeechKey(),
            azureRegion = prefs.getAzureSpeechRegion(),
          ).getOrNull()
        }

        mainHandler.post {
          if (isShutdown || generationId.get() != gen) {
            if (file != null && file != activeMediaFile) {
              runCatching { file.delete() }
            }
            return@post
          }

          if (file != null && file.exists() && file.length() > 128L) {
            // Kick off 1-sentence lookahead prefetch for index + 1
            schedulePrefetchIfEligible(index + 1, gen)
            playMediaFile(
              file = file,
              synthRate = activeSpeed,
              generation = gen,
              isPreview = false,
              onErrorFallback = {
                runCatching { file.delete() }
                triggerOnlineCooldownAndFallback(index, chunkText, targetLocale, localeLabel, gen)
              },
            )
          } else {
            if (file != null) runCatching { file.delete() }
            triggerOnlineCooldownAndFallback(index, chunkText, targetLocale, localeLabel, gen)
          }
        }
      }
    } else {
      listener.onActiveEngineChanged(
        isOnlineAi = false,
        badgeText = OFFLINE_BADGE_TEXT,
        localeLabel = localeLabel,
      )
      speakOfflineOrQueue(
        PendingOfflineUtterance(
          chunkIndex = index,
          text = chunkText,
          locale = targetLocale,
          generation = gen,
          isPreview = false,
        )
      )
    }
  }

  private fun triggerOnlineCooldownAndFallback(
    index: Int,
    chunkText: String,
    targetLocale: Locale,
    localeLabel: String,
    gen: Long,
  ) {
    onlineCooldownUntilMs = System.currentTimeMillis() + ONLINE_COOLDOWN_MS
    cancelAllPrefetches()
    listener.onActiveEngineChanged(
      isOnlineAi = false,
      badgeText = OFFLINE_BADGE_TEXT,
      localeLabel = localeLabel,
    )
    speakOfflineOrQueue(
      PendingOfflineUtterance(
        chunkIndex = index,
        text = chunkText,
        locale = targetLocale,
        generation = gen,
        isPreview = false,
      )
    )
  }

  private fun playMediaFile(
    file: File,
    synthRate: Float,
    generation: Long,
    isPreview: Boolean,
    onErrorFallback: () -> Unit,
  ) {
    releaseMediaPlayer()
    val player = MediaPlayer()
    mediaPlayer = player
    mediaPlayerPaused = false
    activeMediaFile = file
    activeMediaSynthRate = synthRate

    val prepared = runCatching {
      player.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
      )
      player.setDataSource(file.absolutePath)
      player.setOnCompletionListener {
        mainHandler.post {
          if (isShutdown || generationId.get() != generation) return@post
          releaseMediaPlayer()
          runCatching { file.delete() }
          if (isPreview) {
            listener.onPreviewStateChanged(null)
          } else if (isSpeaking && !isPaused) {
            advanceToNextChunk()
          }
        }
      }
      player.setOnErrorListener { _, _, _ ->
        mainHandler.post {
          if (isShutdown || generationId.get() != generation) return@post
          releaseMediaPlayer()
          onErrorFallback()
        }
        true
      }
      player.prepare()
      player.start()
      true
    }.getOrDefault(false)

    if (!prepared) {
      releaseMediaPlayer()
      onErrorFallback()
    } else if (!isPreview) {
      isSpeaking = true
      isPaused = false
      listener.onPlaybackStateChanged(isSpeaking = true, isPaused = false)
    }
  }

  private fun schedulePrefetchIfEligible(nextIndex: Int, currentGen: Long) {
    if (isShutdown || nextIndex !in chunks.indices) return
    if (!shouldAttemptOnline()) return
    val nextText = chunks[nextIndex].trim()
    if (nextText.isEmpty()) return

    val targetLocale = languageMode.fixedLocale ?: MultiLanguageTtsManager.detectChunkLocale(nextText)
    val langKey = NeuralVoiceCatalog.normalizeLangKey(targetLocale.language)
    val aiPreset = resolveAiVoiceForLang(langKey)
    val rateSnapshot = speechRate

    val existing = prefetchMap[nextIndex]
    if (existing != null && existing.voiceId == aiPreset.id && existing.speed == rateSnapshot) {
      return
    }
    existing?.deferred?.cancel()

    val outFile = File(cacheDir, "prefetch_${currentGen}_${nextIndex}.mp3")
    val deferred = engineScope.async {
      onlineClient.synthesizeToMp3(
        text = nextText,
        voice = aiPreset,
        speed = rateSnapshot,
        outputFile = outFile,
        azureKey = prefs.getAzureSpeechKey(),
        azureRegion = prefs.getAzureSpeechRegion(),
      ).getOrNull()
    }
    prefetchMap[nextIndex] = PrefetchEntry(
      chunkIndex = nextIndex,
      voiceId = aiPreset.id,
      speed = rateSnapshot,
      file = outFile,
      deferred = deferred,
    )
  }

  private fun takeMatchingPrefetch(index: Int, voiceId: String, speed: Float): PrefetchEntry? {
    val entry = prefetchMap.remove(index) ?: return null
    return if (entry.voiceId == voiceId && entry.speed == speed) {
      entry
    } else {
      entry.deferred.cancel()
      runCatching { entry.file.delete() }
      null
    }
  }

  private fun cancelAllPrefetches() {
    val entries = prefetchMap.values.toList()
    prefetchMap.clear()
    for (entry in entries) {
      entry.deferred.cancel()
      runCatching { entry.file.delete() }
    }
  }

  private fun speakOfflineOrQueue(utterance: PendingOfflineUtterance) {
    if (!isOfflineReady || tts == null) {
      pendingOfflineUtterance = utterance
      return
    }
    speakOfflineNow(utterance)
  }

  private fun speakOfflineNow(utterance: PendingOfflineUtterance) {
    val engine = tts ?: return
    if (!applyOfflineVoiceOrLanguage(engine, utterance.locale, utterance.forcedVoiceId)) {
      if (utterance.isPreview) {
        listener.onPreviewStateChanged(null)
      } else {
        isSpeaking = false
        isPaused = true
        listener.onPlaybackStateChanged(isSpeaking = false, isPaused = true)
      }
      listener.onMissingLanguageAlert(MultiLanguageTtsManager.modeFromLocale(utterance.locale))
      return
    }

    refreshAvailableOfflineVoices()
    val utteranceId = if (utterance.isPreview) {
      "${PREVIEW_UTTERANCE_PREFIX}${utterance.generation}"
    } else {
      "${CHUNK_UTTERANCE_PREFIX}${utterance.generation}_${utterance.chunkIndex}"
    }

    runCatching {
      engine.setSpeechRate(speechRate)
      engine.setPitch(1.0f)
      val params = Bundle().apply {
        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
      }
      if (!utterance.isPreview) {
        isSpeaking = true
        isPaused = false
        listener.onPlaybackStateChanged(isSpeaking = true, isPaused = false)
      }
      engine.speak(utterance.text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }.onFailure {
      if (utterance.isPreview) {
        listener.onPreviewStateChanged(null)
      } else {
        isSpeaking = false
        listener.onPlaybackStateChanged(isSpeaking = false, isPaused = isPaused)
      }
    }
  }

  private fun applyOfflineVoiceOrLanguage(
    engine: TextToSpeech,
    targetLocale: Locale,
    forcedVoiceId: String?,
  ): Boolean {
    val availability = runCatching { engine.isLanguageAvailable(targetLocale) }
      .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
    val rankedVoices = getRankedOfflineVoicesForLocale(
      engine = engine,
      targetLocale = targetLocale,
      isOnline = isDeviceOnlineValidated(appContext),
    )

    if (availability == TextToSpeech.LANG_MISSING_DATA ||
      (availability == TextToSpeech.LANG_NOT_SUPPORTED && rankedVoices.isEmpty())
    ) {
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

    val langKey = NeuralVoiceCatalog.normalizeLangKey(targetLocale.language)
    val preferredId = forcedVoiceId ?: prefs.getPreferredOfflineVoiceId(langKey)
    val chosenVoice = rankedVoices.firstOrNull { it.name == preferredId }
      ?: rankedVoices.firstOrNull()

    if (chosenVoice != null) {
      val applied = runCatching {
        engine.voice = chosenVoice
        true
      }.getOrDefault(false)
      if (applied) return true
    }

    val setLangRes = runCatching { engine.setLanguage(targetLocale) }
      .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
    return setLangRes != TextToSpeech.LANG_MISSING_DATA &&
      setLangRes != TextToSpeech.LANG_NOT_SUPPORTED
  }

  private fun advanceToNextChunk() {
    val nextIdx = currentChunkIndex + 1
    if (nextIdx < chunks.size) {
      currentChunkIndex = nextIdx
      listener.onChunkProgressChanged(nextIdx, chunks.size)
      startChunkAt(nextIdx)
    } else {
      isSpeaking = false
      isPaused = false
      listener.onPlaybackStateChanged(isSpeaking = false, isPaused = false)
      listener.onAllChunksFinished()
    }
  }

  private fun shouldAttemptOnline(): Boolean {
    if (voiceSourceMode != TtsVoiceSourceMode.AUTO) return false
    if (System.currentTimeMillis() < onlineCooldownUntilMs) return false
    return isDeviceOnlineValidated(appContext)
  }

  private fun resolveAiVoiceForLang(langKey: String): NeuralVoicePreset {
    val storedId = prefs.getSelectedAiVoiceId(langKey)
    return NeuralVoiceCatalog.byId(storedId) ?: NeuralVoiceCatalog.defaultForLang(langKey)
  }

  private fun emitIdleBadge() {
    val locale = currentTargetLocaleForVoiceList()
    val langKey = NeuralVoiceCatalog.normalizeLangKey(locale.language)
    val localeLabel = labelForLangKey(langKey)
    if (shouldAttemptOnline()) {
      val preset = resolveAiVoiceForLang(langKey)
      listener.onActiveEngineChanged(
        isOnlineAi = true,
        badgeText = "AI • ${preset.shortName}",
        localeLabel = localeLabel,
      )
    } else {
      listener.onActiveEngineChanged(
        isOnlineAi = false,
        badgeText = OFFLINE_BADGE_TEXT,
        localeLabel = localeLabel,
      )
    }
  }

  private fun currentTargetLocaleForVoiceList(): Locale {
    val modeLocale = languageMode.fixedLocale
    if (modeLocale != null) return modeLocale
    val currentChunk = chunks.getOrNull(currentChunkIndex).orEmpty()
    return if (currentChunk.isNotBlank()) {
      MultiLanguageTtsManager.detectChunkLocale(currentChunk)
    } else {
      Locale("vi", "VN")
    }
  }

  private fun matchesCurrentGeneration(utteranceId: String?): Boolean {
    if (utteranceId == null || !utteranceId.startsWith(CHUNK_UTTERANCE_PREFIX)) return false
    val rest = utteranceId.removePrefix(CHUNK_UTTERANCE_PREFIX)
    val genStr = rest.substringBefore('_')
    return genStr.toLongOrNull() == generationId.get()
  }

  private fun releaseMediaPlayer() {
    val oldPlayer = mediaPlayer
    mediaPlayer = null
    mediaPlayerPaused = false
    val oldFile = activeMediaFile
    activeMediaFile = null
    if (oldPlayer != null) {
      runCatching {
        if (oldPlayer.isPlaying) {
          oldPlayer.stop()
        }
      }
      runCatching { oldPlayer.reset() }
      runCatching { oldPlayer.release() }
    }
    if (oldFile != null) {
      engineScope.launch {
        runCatching { oldFile.delete() }
      }
    }
  }

  private fun deleteObsoleteChunkFileAsync(obsoleteIndex: Int) {
    if (obsoleteIndex < 0) return
    val keepSet = buildSet {
      activeMediaFile?.let { add(it.name) }
      prefetchMap.values.forEach { add(it.file.name) }
    }
    engineScope.launch {
      runCatching {
        val files = cacheDir.listFiles() ?: return@runCatching
        val suffix = "_${obsoleteIndex}.mp3"
        for (f in files) {
          if (f.name.endsWith(suffix) && f.name !in keepSet) {
            f.delete()
          }
        }
      }
      pruneCacheFiles(keepSet)
    }
  }

  private fun pruneCacheFilesAsync(keepFiles: Set<String>) {
    engineScope.launch { pruneCacheFiles(keepFiles) }
  }

  private fun pruneCacheFiles(keepFiles: Set<String>) {
    runCatching {
      val files = cacheDir.listFiles()?.filter { it.isFile } ?: return@runCatching
      var totalBytes = files.sumOf { it.length() }
      if (totalBytes <= MAX_CACHE_BYTES) return@runCatching
      for (file in files.sortedBy { it.lastModified() }) {
        if (totalBytes <= MAX_CACHE_BYTES / 2) break
        if (file.name in keepFiles) continue
        val len = file.length()
        if (file.delete()) {
          totalBytes -= len
        }
      }
    }
  }

  fun shutdown() {
    isShutdown = true
    generationId.incrementAndGet()
    currentSynthJob?.cancel()
    previewJob?.cancel()
    cancelAllPrefetches()
    releaseMediaPlayer()
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
    engineScope.cancel()
    runCatching { cacheDir.deleteRecursively() }
  }

  companion object {
    const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
    const val OFFLINE_BADGE_TEXT = "Ngoại tuyến • Giọng máy"
    private const val CACHE_DIR_NAME = "tts_audio"
    private const val MAX_CACHE_BYTES = 4_500_000L
    private const val ONLINE_COOLDOWN_MS = 30_000L
    private const val CHUNK_UTTERANCE_PREFIX = "edu_tts_chunk_"
    private const val PREVIEW_UTTERANCE_PREFIX = "edu_tts_preview_"

    fun isGoogleTtsInstalled(context: Context): Boolean {
      return runCatching {
        context.packageManager.getPackageInfo(GOOGLE_TTS_PACKAGE, 0)
        true
      }.getOrDefault(false)
    }

    /**
     * Checks for genuine validated internet connectivity (not just Wi-Fi without internet).
     */
    fun isDeviceOnlineValidated(context: Context): Boolean {
      return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
          ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
          caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
      }.getOrDefault(false)
    }

    private fun labelForLangKey(langKey: String): String {
      return when (langKey) {
        "km" -> "Khmer"
        "en" -> "Anh"
        else -> "Việt"
      }
    }

    private fun localeForLangKey(langKey: String): Locale {
      return when (langKey) {
        "km" -> Locale("km", "KH")
        "en" -> Locale.US
        else -> Locale("vi", "VN")
      }
    }

    private fun getRankedOfflineVoicesForLocale(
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
          val vLang = runCatching { voice.locale?.language?.lowercase(Locale.ROOT).orEmpty() }
            .getOrDefault("")
          vLang in validLangCodes &&
            voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
        }
        .sortedWith(
          compareByDescending<Voice> { voice ->
            if (!isOnline) !voice.isNetworkConnectionRequired else true
          }
            .thenByDescending { it.quality }
            .thenByDescending { !it.isNetworkConnectionRequired }
            .thenBy { it.latency }
        )
    }
  }
}
