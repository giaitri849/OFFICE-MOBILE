package com.example

import com.example.data.util.AnimationGroup
import com.example.data.util.PptxAnimEffect
import com.example.data.util.PptxClickStep
import com.example.data.util.PptxDesignCatalog
import com.example.data.util.PptxEffectsCatalog
import com.example.data.util.PptxHtmlRenderer
import com.example.data.util.PptxLayoutParser
import com.example.data.util.PptxOoxmlWriter
import com.example.data.util.PptxSlideTimeline
import com.example.data.util.PptxSlideshowHtmlRenderer
import com.example.data.util.PptxTransitionSpec
import com.example.data.util.PptxTriggerSequence
import com.example.data.util.TransitionGroup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.xmlpull.v1.XmlPullParser
import java.io.File

class PptxEffectsTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var prevProvider: () -> XmlPullParser

  @Before
  fun setUp() {
    prevProvider = PptxLayoutParser.pullParserProvider
    PptxLayoutParser.pullParserProvider = { JvmDomXmlPullParser() }
  }

  @After
  fun tearDown() {
    PptxLayoutParser.pullParserProvider = prevProvider
  }

  @Test
  fun catalogContainsAllPcTransitionsAnimationsAndOfflineSounds() {
    val subtle = PptxEffectsCatalog.TRANSITIONS.filter { it.group == TransitionGroup.SUBTLE }
    val exciting = PptxEffectsCatalog.TRANSITIONS.filter { it.group == TransitionGroup.EXCITING }
    val dynamic = PptxEffectsCatalog.TRANSITIONS.filter { it.group == TransitionGroup.DYNAMIC }

    assertEquals(15, subtle.size)
    assertEquals(26, exciting.size)
    assertEquals(7, dynamic.size)

    // Verify 15 synthesized PC sounds + None
    assertEquals(16, PptxEffectsCatalog.SOUND_PRESETS.size)
    assertTrue(PptxEffectsCatalog.SOUND_PRESETS.any { it.id == "typewriter" })
    assertTrue(PptxEffectsCatalog.SOUND_PRESETS.any { it.id == "drumroll" })
    assertTrue(PptxEffectsCatalog.SOUND_PRESETS.any { it.id == "explosion" })

    // Verify all 4 Animation groups + Custom Path + Dynamic Effect Options
    assertEquals(26, PptxEffectsCatalog.ANIMATIONS.count { it.group == AnimationGroup.ENTRANCE })
    assertEquals(17, PptxEffectsCatalog.ANIMATIONS.count { it.group == AnimationGroup.EMPHASIS })
    assertEquals(20, PptxEffectsCatalog.ANIMATIONS.count { it.group == AnimationGroup.EXIT })
    val paths = PptxEffectsCatalog.ANIMATIONS.filter { it.group == AnimationGroup.MOTION_PATH }
    assertTrue(paths.any { it.isCustomPath })

    val flyPreset = PptxEffectsCatalog.ANIMATIONS.first { it.id == "entr_fly_in" }
    val flyOpts = PptxEffectsCatalog.animationEffectOptionsFor(flyPreset.toAnimEffect("10"))
    assertEquals(8, flyOpts.size)

    val spinPreset = PptxEffectsCatalog.ANIMATIONS.first { it.id == "emph_spin" }
    val spinOpts = PptxEffectsCatalog.animationEffectOptionsFor(spinPreset.toAnimEffect("10"))
    assertTrue(spinOpts.any { it.rotByDeg == 360f })
  }

  @Test
  fun ooxmlWriterAndParserRoundTripTransitionsAnimationsTriggersAndCustomPaths() {
    val workCache = tempFolder.newFolder("writer_cache")
    val parseCache = tempFolder.newFolder("parser_cache")
    val customAudio = File(workCache, "sfx_intro.mp3").apply {
      writeBytes(byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
    }

    val baseDeck = PptxDesignCatalog.createTemplateDeck("academic_blue", 0)
    val s1 = baseDeck.slides[0]
    val s2 = baseDeck.slides[1]
    val firstSpid = s1.elements.first().spid
    val secondSpid = s1.elements.getOrElse(1) { s1.elements.first() }.spid

    val mainEffects = listOf(
      PptxAnimEffect(
        spid = firstSpid,
        presetClass = "entr",
        presetId = 2,
        presetSubtype = 8,
        triggerType = "click",
        durMs = 750,
        delayMs = 250,
        accel = 0.2f,
        decel = 0.5f,
        bounceEnd = 0.4f,
        iterateType = "wd",
        iterateDelayPct = 0.14f,
        afterEffectMode = "dim",
        afterEffectColorHex = "#3B82F6",
        soundPreset = "chime",
      ),
      PptxAnimEffect(
        spid = firstSpid,
        presetClass = "emph",
        presetId = 8,
        triggerType = "after",
        durMs = 1000,
        delayMs = 0,
        rotByDeg = 360f,
        autoRev = true,
        repeatCount = "3",
      ),
      PptxAnimEffect(
        spid = secondSpid,
        presetClass = "path",
        presetId = 99,
        triggerType = "with",
        durMs = 1750,
        motionPath = "M 0 0 L 0.15 0.08 L 0.30 -0.05 E",
        motionOrigin = "layout",
        autoRotatePath = true,
      ),
    )

    val triggerSeq = PptxTriggerSequence(
      triggerSpid = secondSpid,
      steps = listOf(
        PptxClickStep(
          listOf(
            PptxAnimEffect(
              spid = firstSpid,
              presetClass = "exit",
              presetId = 10,
              filterName = "fade",
              filterTransition = "out",
              triggerType = "click",
              durMs = 500,
              soundMediaFileName = customAudio.name,
            ),
          ),
        ),
      ),
    )

    val editedSlide1 = s1.copy(
      transition = PptxTransitionSpec(
        type = "curtains",
        durationMs = 2000,
        advClick = false,
        advTmMs = 5250,
        soundPreset = "drumroll",
      ),
      transitionType = "curtains",
      transitionDurationMs = 2000,
      timeline = PptxSlideTimeline.fromFlattenedMainEffects(mainEffects, listOf(triggerSeq)),
    )

    val editedSlide2 = s2.copy(
      transition = PptxTransitionSpec(
        type = "morph",
        morphOption = "byWord",
        durationMs = 1500,
        advClick = true,
        soundMediaFileName = customAudio.name,
      ),
      transitionType = "morph",
      transitionDurationMs = 1500,
    )

    val deckToWrite = baseDeck.copy(
      cacheDirPath = workCache.absolutePath,
      slides = listOf(editedSlide1, editedSlide2) + baseDeck.slides.drop(2),
    )

    val outFile = tempFolder.newFile("roundtrip_effects.pptx")
    PptxOoxmlWriter.writePptx(outFile, deckToWrite)
    assertTrue(outFile.length() > 1000L)

    // Re-parse written PPTX with PptxLayoutParser (verifies lossless OOXML round-trip)
    val parsed = PptxLayoutParser.parsePptx(outFile, parseCache, "roundtrip_effects.pptx")
    assertFalse(parsed.isLegacyPpt)
    assertEquals(deckToWrite.slides.size, parsed.slides.size)

    val p1 = parsed.slides[0]
    assertEquals("curtains", p1.transition.type)
    assertEquals(2000, p1.transition.durationMs)
    assertFalse(p1.transition.advClick)
    assertEquals(5250, p1.transition.advTmMs)
    assertEquals("drumroll", p1.transition.soundPreset)

    val flatParsed = p1.timeline.flattenedMainEffects()
    assertEquals(3, flatParsed.size)
    assertEquals("entr", flatParsed[0].presetClass)
    assertEquals(2, flatParsed[0].presetId)
    assertEquals(8, flatParsed[0].presetSubtype)
    assertEquals(750, flatParsed[0].durMs)
    assertEquals(250, flatParsed[0].delayMs)
    assertEquals(0.2f, flatParsed[0].accel, 0.02f)
    assertEquals(0.5f, flatParsed[0].decel, 0.02f)
    assertEquals(0.4f, flatParsed[0].bounceEnd, 0.02f)
    assertEquals("wd", flatParsed[0].iterateType)
    assertEquals("dim", flatParsed[0].afterEffectMode)
    assertEquals("#3B82F6", flatParsed[0].afterEffectColorHex)
    assertEquals("chime", flatParsed[0].soundPreset)

    assertEquals("emph", flatParsed[1].presetClass)
    assertEquals("after", flatParsed[1].triggerType)
    assertEquals(360f, flatParsed[1].rotByDeg ?: 0f, 0.5f)
    assertTrue(flatParsed[1].autoRev)
    assertEquals("3", flatParsed[1].repeatCount)

    assertEquals("path", flatParsed[2].presetClass)
    assertEquals("with", flatParsed[2].triggerType)
    assertEquals("M 0 0 L 0.15 0.08 L 0.30 -0.05 E", flatParsed[2].motionPath)
    assertTrue(flatParsed[2].autoRotatePath)

    // Verify Trigger round-trip + custom audio extraction
    assertEquals(1, p1.timeline.triggers.size)
    assertEquals(secondSpid, p1.timeline.triggers[0].triggerSpid)
    val trigFx = p1.timeline.triggers[0].steps[0].effects[0]
    assertEquals("exit", trigFx.presetClass)
    assertNotNull(trigFx.soundMediaFileName)
    assertTrue(File(parsed.cacheDirPath!!, trigFx.soundMediaFileName!!).exists())

    // Verify Slide 2 Morph + embedded custom transition audio
    val p2 = parsed.slides[1]
    assertEquals("morph", p2.transition.type)
    assertEquals("byWord", p2.transition.morphOption)
    assertNotNull(p2.transition.soundMediaFileName)
    assertTrue(File(parsed.cacheDirPath!!, p2.transition.soundMediaFileName!!).exists())

    // Verify inline editor preview HTML is 100% offline (zero external URLs)
    val previewTrHtml = PptxSlideshowHtmlRenderer.renderEditorPreviewDocument(parsed, 0, "transition")
    val previewAnimHtml = PptxSlideshowHtmlRenderer.renderEditorPreviewDocument(parsed, 0, "animations", startEffectIndex = 0)
    assertTrue(previewTrHtml.contains("PreviewBridge"))
    assertTrue(previewAnimHtml.contains("PptxAnimationEngine"))
    val externalUrls = Regex("""https?://[^\s"'<>\\]+""")
      .findAll(previewTrHtml + "\n" + previewAnimHtml)
      .map { it.value }
      .filterNot { it.startsWith(PptxHtmlRenderer.LOCAL_BASE_URL) }
      .toList()
    assertTrue("Forbidden external URLs in editor preview HTML: $externalUrls", externalUrls.isEmpty())

    PptxLayoutParser.cleanupCacheDir(parsed.cacheDirPath, parseCache)
  }

  @Test
  fun timelineHelpersComputeBadgesAndManageTriggersCorrectly() {
    val fx1 = PptxAnimEffect(spid = "10", presetClass = "entr", presetId = 10, triggerType = "click")
    val fx2 = PptxAnimEffect(spid = "11", presetClass = "emph", presetId = 26, triggerType = "with")
    val fx3 = PptxAnimEffect(spid = "10", presetClass = "exit", presetId = 10, triggerType = "click")
    val tl = PptxSlideTimeline.fromFlattenedMainEffects(listOf(fx1, fx2, fx3))

    val badges = PptxSlideTimeline.computeOrderBadgesBySpid(tl)
    assertEquals(listOf("1", "2"), badges["10"])
    assertEquals(listOf("1"), badges["11"])

    val withTrigger = PptxSlideTimeline.moveMainEffectToTrigger(tl, mainFlatIndex = 2, triggerSpid = "11")
    assertEquals(1, withTrigger.triggers.size)
    assertEquals("11", withTrigger.triggers[0].triggerSpid)
    val trigBadges = PptxSlideTimeline.computeOrderBadgesBySpid(withTrigger)
    assertTrue(trigBadges["10"]?.contains("⚡") == true)

    val movedBack = PptxSlideTimeline.moveTriggerEffectToMain(withTrigger, "11", 0, 0)
    assertTrue(movedBack.triggers.isEmpty())
    assertEquals(3, movedBack.flattenedMainEffects().size)

    val removed = PptxSlideTimeline.removeEffectsForObject(movedBack, "10")
    assertEquals(1, removed.flattenedMainEffects().size)
    assertEquals("11", removed.flattenedMainEffects().first().spid)
  }
}
