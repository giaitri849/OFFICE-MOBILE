package com.example.data.util

import androidx.annotation.Keep
import java.util.Locale

/**
 * Structured OOXML animation, transition, trigger, motion-path, media, and hyperlink models
 * exported to compact JSON for the 100% offline 60fps HTML5/Web-Animations-API Slide Show engine.
 * Uses pure-Kotlin JSON serialization (zero Android org.json dependency) so it runs identically
 * on both Android devices and pure-JVM unit tests.
 */
internal fun appendJsonQuoted(sb: StringBuilder, value: String) {
  sb.append('"')
  for (i in value.indices) {
    when (val c = value[i]) {
      '"' -> sb.append("\\\"")
      '\\' -> sb.append("\\\\")
      '\b' -> sb.append("\\b")
      '\u000C' -> sb.append("\\f")
      '\n' -> sb.append("\\n")
      '\r' -> sb.append("\\r")
      '\t' -> sb.append("\\t")
      else -> {
        if (c.code < 0x20) {
          sb.append(String.format(Locale.US, "\\u%04x", c.code))
        } else {
          sb.append(c)
        }
      }
    }
  }
  sb.append('"')
}

internal fun appendJsonFloat(sb: StringBuilder, value: Float) {
  if (value.isNaN() || value.isInfinite()) {
    sb.append("0")
  } else {
    sb.append(String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" })
  }
}

@Keep
sealed interface PptxHyperlinkAction {
  @Keep
  data class SlideJump(val targetSlideIndex: Int) : PptxHyperlinkAction

  @Keep
  data class ShowJump(val action: String) : PptxHyperlinkAction // nextslide, previousslide, firstslide, lastslide, endshow

  @Keep
  data class ExternalUrl(val url: String) : PptxHyperlinkAction

  fun toDataAttrValue(): String = when (this) {
    is SlideJump -> "slide:$targetSlideIndex"
    is ShowJump -> "show:$action"
    is ExternalUrl -> "url:$url"
  }
}

@Keep
data class PptxTransitionSpec(
  val type: String = "none",
  val dir: String = "",
  val orient: String = "",
  val inOut: String = "",
  val thruBlk: Boolean = false,
  val spokes: Int = 1,
  val morphOption: String = "", // byObject, byWord, byChar
  val durationMs: Int = 600,
  val advClick: Boolean = true,
  val advTmMs: Int? = null,
  val soundMediaFileName: String? = null,
  val soundPreset: String? = null, // click, chime, whoosh, breeze, camera, applause, laser, drumroll
) {
  val isDynamicContent: Boolean
    get() = type in DYNAMIC_CONTENT_TYPES

  fun appendJsonTo(sb: StringBuilder) {
    sb.append("{\"type\":")
    appendJsonQuoted(sb, type)
    if (dir.isNotEmpty()) {
      sb.append(",\"dir\":")
      appendJsonQuoted(sb, dir)
    }
    if (orient.isNotEmpty()) {
      sb.append(",\"orient\":")
      appendJsonQuoted(sb, orient)
    }
    if (inOut.isNotEmpty()) {
      sb.append(",\"inOut\":")
      appendJsonQuoted(sb, inOut)
    }
    if (thruBlk) {
      sb.append(",\"thruBlk\":true")
    }
    if (spokes > 1) {
      sb.append(",\"spokes\":").append(spokes.coerceIn(1, 8))
    }
    if (morphOption.isNotEmpty()) {
      sb.append(",\"morphOpt\":")
      appendJsonQuoted(sb, morphOption)
    }
    if (isDynamicContent) {
      sb.append(",\"dynamic\":true")
    }
    sb.append(",\"dur\":").append(durationMs.coerceIn(0, 10000))
    sb.append(",\"advClick\":").append(advClick)
    if (advTmMs != null && advTmMs > 0) {
      sb.append(",\"advTm\":").append(advTmMs)
    }
    if (!soundMediaFileName.isNullOrBlank()) {
      sb.append(",\"sound\":")
      appendJsonQuoted(sb, soundMediaFileName)
    }
    if (!soundPreset.isNullOrBlank()) {
      sb.append(",\"soundPreset\":")
      appendJsonQuoted(sb, soundPreset)
    }
    sb.append('}')
  }

  companion object {
    val DYNAMIC_CONTENT_TYPES = setOf(
      "pan", "ferris", "conveyor", "rotate", "window", "orbit", "flythrough"
    )
  }
}

@Keep
data class PptxAnimEffect(
  val spid: String,
  val paraStart: Int? = null,
  val paraEnd: Int? = null,
  val presetClass: String = "entr", // entr, emph, exit, path, mediacall
  val presetId: Int = 1,
  val presetSubtype: Int = 0,
  val filterName: String? = null, // from <p:animEffect filter="..." transition="in|out"/>
  val filterTransition: String? = null, // in, out
  val triggerType: String = "click", // click, with, after
  val durMs: Int = 500,
  val delayMs: Int = 0,
  val repeatCount: String = "1", // "1", "2", ..., "indefinite", "untilNextClick"
  val autoRev: Boolean = false,
  val accel: Float = 0f,
  val decel: Float = 0f,
  val bounceEnd: Float = 0f,
  val iterateType: String? = null, // wd (word), lt (letter)
  val iterateDelayPct: Float = 0f, // e.g., 0.1 = 10% of dur per token
  val iterateDelayAbsMs: Int? = null,
  val afterEffectMode: String? = null, // dim, hide, hideOnNextClick
  val afterEffectColorHex: String? = null,
  val scaleByX: Float? = null,
  val scaleByY: Float? = null,
  val rotByDeg: Float? = null,
  val colorToHex: String? = null,
  val colorAttrName: String? = null, // style.color (font), fillcolor (shape fill)
  val motionPath: String? = null,
  val motionOrigin: String? = null,
  val pathEditMode: String? = null, // relative, fixed
  val autoRotatePath: Boolean = false,
  val mediaAction: String? = null, // play, pause, stop
  val soundMediaFileName: String? = null,
  val soundPreset: String? = null,
) {
  fun appendJsonTo(sb: StringBuilder) {
    sb.append("{\"spid\":")
    appendJsonQuoted(sb, spid)
    if (paraStart != null) sb.append(",\"paraStart\":").append(paraStart)
    if (paraEnd != null) sb.append(",\"paraEnd\":").append(paraEnd)
    sb.append(",\"cls\":")
    appendJsonQuoted(sb, presetClass)
    sb.append(",\"pid\":").append(presetId)
    sb.append(",\"sub\":").append(presetSubtype)
    if (!filterName.isNullOrBlank()) {
      sb.append(",\"filter\":")
      appendJsonQuoted(sb, filterName)
    }
    if (!filterTransition.isNullOrBlank()) {
      sb.append(",\"filterTr\":")
      appendJsonQuoted(sb, filterTransition)
    }
    sb.append(",\"trig\":")
    appendJsonQuoted(sb, triggerType)
    sb.append(",\"dur\":").append(durMs.coerceIn(1, 30000))
    if (delayMs > 0) sb.append(",\"delay\":").append(delayMs)
    if (repeatCount != "1") {
      sb.append(",\"rep\":")
      appendJsonQuoted(sb, repeatCount)
    }
    if (autoRev) sb.append(",\"autoRev\":true")
    if (accel > 0f) {
      sb.append(",\"accel\":")
      appendJsonFloat(sb, accel)
    }
    if (decel > 0f) {
      sb.append(",\"decel\":")
      appendJsonFloat(sb, decel)
    }
    if (bounceEnd > 0f) {
      sb.append(",\"bounceEnd\":")
      appendJsonFloat(sb, bounceEnd)
    }
    if (!iterateType.isNullOrBlank()) {
      sb.append(",\"iter\":")
      appendJsonQuoted(sb, iterateType)
      if (iterateDelayPct > 0f) {
        sb.append(",\"iterPct\":")
        appendJsonFloat(sb, iterateDelayPct)
      }
      if (iterateDelayAbsMs != null && iterateDelayAbsMs > 0) {
        sb.append(",\"iterAbs\":").append(iterateDelayAbsMs)
      }
    }
    if (!afterEffectMode.isNullOrBlank()) {
      sb.append(",\"afterMode\":")
      appendJsonQuoted(sb, afterEffectMode)
      if (!afterEffectColorHex.isNullOrBlank()) {
        sb.append(",\"afterClr\":")
        appendJsonQuoted(sb, afterEffectColorHex)
      }
    }
    if (scaleByX != null) {
      sb.append(",\"sx\":")
      appendJsonFloat(sb, scaleByX)
    }
    if (scaleByY != null) {
      sb.append(",\"sy\":")
      appendJsonFloat(sb, scaleByY)
    }
    if (rotByDeg != null) {
      sb.append(",\"rot\":")
      appendJsonFloat(sb, rotByDeg)
    }
    if (!colorToHex.isNullOrBlank()) {
      sb.append(",\"clr\":")
      appendJsonQuoted(sb, colorToHex)
    }
    if (!colorAttrName.isNullOrBlank()) {
      sb.append(",\"clrAttr\":")
      appendJsonQuoted(sb, colorAttrName)
    }
    if (!motionPath.isNullOrBlank()) {
      sb.append(",\"path\":")
      appendJsonQuoted(sb, motionPath)
    }
    if (!motionOrigin.isNullOrBlank()) {
      sb.append(",\"origin\":")
      appendJsonQuoted(sb, motionOrigin)
    }
    if (!pathEditMode.isNullOrBlank()) {
      sb.append(",\"pathMode\":")
      appendJsonQuoted(sb, pathEditMode)
    }
    if (autoRotatePath) sb.append(",\"autoRot\":true")
    if (!mediaAction.isNullOrBlank()) {
      sb.append(",\"media\":")
      appendJsonQuoted(sb, mediaAction)
    }
    if (!soundMediaFileName.isNullOrBlank()) {
      sb.append(",\"sound\":")
      appendJsonQuoted(sb, soundMediaFileName)
    }
    if (!soundPreset.isNullOrBlank()) {
      sb.append(",\"soundPreset\":")
      appendJsonQuoted(sb, soundPreset)
    }
    sb.append('}')
  }
}

@Keep
data class PptxClickStep(
  val effects: List<PptxAnimEffect> = emptyList(),
) {
  fun appendJsonArrayTo(sb: StringBuilder) {
    sb.append('[')
    for (i in effects.indices) {
      if (i > 0) sb.append(',')
      effects[i].appendJsonTo(sb)
    }
    sb.append(']')
  }
}

@Keep
data class PptxTriggerSequence(
  val triggerSpid: String,
  val steps: List<PptxClickStep> = emptyList(),
) {
  fun appendJsonTo(sb: StringBuilder) {
    sb.append("{\"triggerSpid\":")
    appendJsonQuoted(sb, triggerSpid)
    sb.append(",\"steps\":[")
    for (i in steps.indices) {
      if (i > 0) sb.append(',')
      steps[i].appendJsonArrayTo(sb)
    }
    sb.append("]}")
  }
}

@Keep
data class PptxSlideTimeline(
  val autoStartEffects: List<PptxAnimEffect> = emptyList(),
  val mainSteps: List<PptxClickStep> = emptyList(),
  val triggers: List<PptxTriggerSequence> = emptyList(),
) {
  /**
   * Returns a flat ordered list of all main-timeline effects (autoStart + mainSteps)
   * suitable for the PC Animation Pane UI.
   */
  fun flattenedMainEffects(): List<PptxAnimEffect> {
    val out = ArrayList<PptxAnimEffect>(autoStartEffects.size + mainSteps.sumOf { it.effects.size })
    out.addAll(autoStartEffects)
    mainSteps.forEach { step -> out.addAll(step.effects) }
    return out
  }

  fun appendJsonTo(sb: StringBuilder) {
    sb.append("{\"auto\":[")
    for (i in autoStartEffects.indices) {
      if (i > 0) sb.append(',')
      autoStartEffects[i].appendJsonTo(sb)
    }
    sb.append("],\"steps\":[")
    for (i in mainSteps.indices) {
      if (i > 0) sb.append(',')
      mainSteps[i].appendJsonArrayTo(sb)
    }
    sb.append("],\"triggers\":[")
    for (i in triggers.indices) {
      if (i > 0) sb.append(',')
      triggers[i].appendJsonTo(sb)
    }
    sb.append("]}")
  }

  companion object {
    /**
     * Rebuilds [PptxSlideTimeline] cleanly from a flat user-edited effect list in the Animation Pane,
     * preserving existing interactive triggers untouched.
     */
    fun fromFlattenedMainEffects(
      flat: List<PptxAnimEffect>,
      existingTriggers: List<PptxTriggerSequence> = emptyList(),
    ): PptxSlideTimeline {
      val autoList = mutableListOf<PptxAnimEffect>()
      val steps = mutableListOf<MutableList<PptxAnimEffect>>()
      for (fx in flat) {
        if (fx.triggerType == "click") {
          steps.add(mutableListOf(fx))
        } else {
          if (steps.isEmpty()) {
            autoList.add(fx)
          } else {
            steps.last().add(fx)
          }
        }
      }
      return PptxSlideTimeline(
        autoStartEffects = autoList,
        mainSteps = steps.map { PptxClickStep(it) },
        triggers = existingTriggers,
      )
    }

    /**
     * Collects all effects (main + triggered) targeting [spid] for Animation Painter.
     */
    fun effectsForObject(timeline: PptxSlideTimeline, spid: String): List<PptxAnimEffect> {
      val main = timeline.flattenedMainEffects().filter { it.spid == spid }
      val trig = timeline.triggers.flatMap { t -> t.steps.flatMap { it.effects } }.filter { it.spid == spid }
      return main + trig
    }

    /**
     * Removes all effects (main + triggered) targeting [spid].
     */
    fun removeEffectsForObject(timeline: PptxSlideTimeline, spid: String): PptxSlideTimeline {
      val newMain = timeline.flattenedMainEffects().filterNot { it.spid == spid }
      val newTriggers = timeline.triggers.mapNotNull { trig ->
        val filteredSteps = trig.steps.mapNotNull { st ->
          val kept = st.effects.filterNot { it.spid == spid }
          if (kept.isEmpty()) null else PptxClickStep(kept)
        }
        if (filteredSteps.isEmpty()) null else trig.copy(steps = filteredSteps)
      }
      return fromFlattenedMainEffects(newMain, newTriggers)
    }

    /**
     * Moves the main-timeline effect at [mainFlatIndex] into an interactive trigger sequence
     * fired when clicking [triggerSpid].
     */
    fun moveMainEffectToTrigger(
      timeline: PptxSlideTimeline,
      mainFlatIndex: Int,
      triggerSpid: String,
    ): PptxSlideTimeline {
      val flat = timeline.flattenedMainEffects()
      if (mainFlatIndex !in flat.indices) return timeline
      val fx = flat[mainFlatIndex].copy(triggerType = "click")
      val remainingMain = flat.filterIndexed { i, _ -> i != mainFlatIndex }
      val existingIdx = timeline.triggers.indexOfFirst { it.triggerSpid == triggerSpid }
      val updatedTriggers = if (existingIdx >= 0) {
        timeline.triggers.mapIndexed { idx, seq ->
          if (idx == existingIdx) seq.copy(steps = seq.steps + PptxClickStep(listOf(fx))) else seq
        }
      } else {
        timeline.triggers + PptxTriggerSequence(triggerSpid = triggerSpid, steps = listOf(PptxClickStep(listOf(fx))))
      }
      return fromFlattenedMainEffects(remainingMain, updatedTriggers)
    }

    /**
     * Moves a triggered effect back into the main slide timeline.
     */
    fun moveTriggerEffectToMain(
      timeline: PptxSlideTimeline,
      triggerSpid: String,
      stepIndex: Int,
      effectIndex: Int,
    ): PptxSlideTimeline {
      var extracted: PptxAnimEffect? = null
      val updatedTriggers = timeline.triggers.mapNotNull { seq ->
        if (seq.triggerSpid != triggerSpid) return@mapNotNull seq
        val newSteps = seq.steps.mapIndexedNotNull { sIdx, st ->
          if (sIdx != stepIndex) return@mapIndexedNotNull st
          val kept = st.effects.filterIndexed { eIdx, fx ->
            if (eIdx == effectIndex) {
              extracted = fx
              false
            } else true
          }
          if (kept.isEmpty()) null else PptxClickStep(kept)
        }
        if (newSteps.isEmpty()) null else seq.copy(steps = newSteps)
      }
      val fx = extracted ?: return timeline
      val newMain = timeline.flattenedMainEffects() + fx.copy(triggerType = "click")
      return fromFlattenedMainEffects(newMain, updatedTriggers)
    }

    /**
     * Computes PC-style order badge labels per spid (e.g. "1", "2", or "⚡" for triggered targets).
     */
    fun computeOrderBadgesBySpid(timeline: PptxSlideTimeline): Map<String, List<String>> {
      val map = LinkedHashMap<String, MutableList<String>>()
      val flat = timeline.flattenedMainEffects()
      var stepNum = 0
      for (fx in flat) {
        if (fx.triggerType == "click" || stepNum == 0) stepNum += 1
        val list = map.getOrPut(fx.spid) { mutableListOf() }
        val badge = stepNum.toString()
        if (badge !in list) list.add(badge)
      }
      for (trig in timeline.triggers) {
        for (st in trig.steps) {
          for (fx in st.effects) {
            val list = map.getOrPut(fx.spid) { mutableListOf() }
            if ("⚡" !in list) list.add("⚡")
          }
        }
      }
      return map
    }
  }
}
