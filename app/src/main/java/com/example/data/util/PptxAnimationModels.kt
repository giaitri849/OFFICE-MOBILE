package com.example.data.util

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

sealed interface PptxHyperlinkAction {
  data class SlideJump(val targetSlideIndex: Int) : PptxHyperlinkAction
  data class ShowJump(val action: String) : PptxHyperlinkAction // nextslide, previousslide, firstslide, lastslide, endshow
  data class ExternalUrl(val url: String) : PptxHyperlinkAction

  fun toDataAttrValue(): String = when (this) {
    is SlideJump -> "slide:$targetSlideIndex"
    is ShowJump -> "show:$action"
    is ExternalUrl -> "url:$url"
  }
}

data class PptxTransitionSpec(
  val type: String = "none",
  val dir: String = "",
  val orient: String = "",
  val inOut: String = "",
  val durationMs: Int = 500,
  val advClick: Boolean = true,
  val advTmMs: Int? = null,
  val soundMediaFileName: String? = null,
) {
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
    sb.append(",\"dur\":").append(durationMs.coerceIn(0, 5000))
    sb.append(",\"advClick\":").append(advClick)
    if (advTmMs != null && advTmMs > 0) {
      sb.append(",\"advTm\":").append(advTmMs)
    }
    if (!soundMediaFileName.isNullOrBlank()) {
      sb.append(",\"sound\":")
      appendJsonQuoted(sb, soundMediaFileName)
    }
    sb.append('}')
  }
}

data class PptxAnimEffect(
  val spid: String,
  val paraStart: Int? = null,
  val paraEnd: Int? = null,
  val presetClass: String = "entr", // entr, emph, exit, path, mediacall
  val presetId: Int = 1,
  val presetSubtype: Int = 0,
  val triggerType: String = "click", // click, with, after
  val durMs: Int = 500,
  val delayMs: Int = 0,
  val repeatCount: String = "1", // "1", "2", ..., "indefinite"
  val autoRev: Boolean = false,
  val accel: Float = 0f,
  val decel: Float = 0f,
  val scaleByX: Float? = null,
  val scaleByY: Float? = null,
  val rotByDeg: Float? = null,
  val colorToHex: String? = null,
  val motionPath: String? = null,
  val motionOrigin: String? = null,
  val mediaAction: String? = null, // play, pause, stop
  val soundMediaFileName: String? = null,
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
    if (!motionPath.isNullOrBlank()) {
      sb.append(",\"path\":")
      appendJsonQuoted(sb, motionPath)
    }
    if (!motionOrigin.isNullOrBlank()) {
      sb.append(",\"origin\":")
      appendJsonQuoted(sb, motionOrigin)
    }
    if (!mediaAction.isNullOrBlank()) {
      sb.append(",\"media\":")
      appendJsonQuoted(sb, mediaAction)
    }
    if (!soundMediaFileName.isNullOrBlank()) {
      sb.append(",\"sound\":")
      appendJsonQuoted(sb, soundMediaFileName)
    }
    sb.append('}')
  }
}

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

data class PptxSlideTimeline(
  val autoStartEffects: List<PptxAnimEffect> = emptyList(),
  val mainSteps: List<PptxClickStep> = emptyList(),
  val triggers: List<PptxTriggerSequence> = emptyList(),
) {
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
}
