package com.example.data.util

import androidx.annotation.Keep
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/**
 * Pure-Kotlin OOXML parser for PowerPoint slide transitions (<p:transition>, <p14:transition>,
 * <p15:*>, <p159:morph>, <mc:AlternateContent>) and full 4-group object animation timelines
 * (<p:timing> -> <p:tnLst> & <p:bldLst>).
 *
 * Every XML step is isolated in runCatching so complex/unfamiliar OOXML constructs never crash.
 */
@Keep
object PptxTimingParser {

  private val RECOGNIZED_TRANSITIONS = setOf(
    // Subtle (Tinh tế)
    "cut", "fade", "push", "wipe", "split", "reveal", "randombar",
    "circle", "diamond", "plus", "pull", "cover", "flash", "fallover", "drape", "morph",
    // Exciting (Hấp dẫn)
    "curtains", "wind", "prestige", "fracture", "crush", "peeloff",
    "pagecurlsingle", "pagecurldouble", "airplane", "origami",
    "dissolve", "checker", "blinds", "wheel", "ripple", "honeycomb",
    "glitter", "vortex", "shred", "switch", "flip", "gallery",
    "cube", "doors", "box", "comb", "zoom", "newsflash",
    "wedge", "strips", "prism", "random",
    // Dynamic Content (Nội dung động)
    "pan", "ferris", "conveyor", "rotate", "window", "orbit", "flythrough",
  )

  fun parseAlternateTransition(
    parser: XmlPullParser,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
  ): PptxTransitionSpec? {
    val startDepth = parser.depth
    var choiceSpec: PptxTransitionSpec? = null
    var fallbackSpec: PptxTransitionSpec? = null
    var inChoice = false
    var inFallback = false

    runCatching {
      var event = parser.next()
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            when (localName(parser.name)) {
              "Choice" -> inChoice = true
              "Fallback" -> inFallback = true
              "transition" -> {
                val spec = parseTransition(parser, rels, mediaMap)
                if (inChoice && choiceSpec == null) {
                  choiceSpec = spec
                } else if (inFallback && fallbackSpec == null) {
                  fallbackSpec = spec
                }
              }
            }
          }
          XmlPullParser.END_TAG -> {
            when (localName(parser.name)) {
              "Choice" -> inChoice = false
              "Fallback" -> inFallback = false
            }
            if (parser.depth == startDepth) break
          }
        }
        event = parser.next()
      }
    }

    val chosen = choiceSpec ?: return fallbackSpec
    if (chosen.type == "none" && fallbackSpec != null && fallbackSpec.type != "none") {
      return fallbackSpec
    }
    val fb = fallbackSpec
    return if (fb != null) {
      chosen.copy(
        advTmMs = chosen.advTmMs ?: fb.advTmMs,
        soundMediaFileName = chosen.soundMediaFileName ?: fb.soundMediaFileName,
        soundPreset = chosen.soundPreset ?: fb.soundPreset,
      )
    } else {
      chosen
    }
  }

  fun parseTransition(
    parser: XmlPullParser,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
  ): PptxTransitionSpec {
    val startDepth = parser.depth
    val spd = attrValue(parser, "spd")?.lowercase(Locale.US)
    val explicitDur = attrInt(parser, "dur") // handles p14:dur and dur
    val durationMs = explicitDur?.takeIf { it > 0 } ?: when (spd) {
      "slow" -> 1000
      "fast" -> 400
      "med" -> 700
      else -> 600
    }
    val advClick = attrValue(parser, "advClick") != "0"
    val advTmMs = attrInt(parser, "advTm")?.takeIf { it > 0 }

    var type = "none"
    var dir = ""
    var orient = ""
    var inOut = ""
    var thruBlk = false
    var spokes = 1
    var morphOption = ""
    var soundFile: String? = null
    var soundPreset: String? = null

    runCatching {
      var event = parser.next()
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          val tag = localName(parser.name)
          val tagLower = tag.lowercase(Locale.US)
          when {
            tag == "sndAc" -> {
              val (file, preset) = parseSoundAction(parser, rels, mediaMap)
              if (file != null) soundFile = file
              if (preset != null) soundPreset = preset
            }
            tag == "extLst" || tag == "ext" -> {
              // Descend into extLst to read p159:transition / p159:morph / p15:* extensions
            }
            tagLower == "transition" -> {
              // Nested extension transition (e.g. p159:transition)
              attrInt(parser, "dur")?.takeIf { it > 0 }?.let { /* kept by outer if present */ }
            }
            tagLower == "prsttrans" -> {
              val prst = attrValue(parser, "prst").orEmpty().trim()
              if (prst.isNotEmpty() && prst.lowercase(Locale.US) in RECOGNIZED_TRANSITIONS) {
                type = normalizeTransitionName(prst)
                attrValue(parser, "dir")?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }?.let { rawD ->
                  if (rawD == "in" || rawD == "out") inOut = rawD else dir = rawD
                }
                attrValue(parser, "orient")?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }?.let { orient = it }
                attrValue(parser, "inOut")?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }?.let { inOut = it }
                if (dir.isEmpty() && (attrValue(parser, "invX") == "1" || attrValue(parser, "invX").equals("true", true))) {
                  dir = "r"
                }
                if (attrValue(parser, "invY") == "1" || attrValue(parser, "invY").equals("true", true)) {
                  dir = if (dir == "r") "rd" else "d"
                }
              }
            }
            tagLower in RECOGNIZED_TRANSITIONS -> {
              type = normalizeTransitionName(tag)
              val rawDir = attrValue(parser, "dir").orEmpty().lowercase(Locale.US)
              if (rawDir == "in" || rawDir == "out") {
                inOut = rawDir
              } else if (rawDir.isNotEmpty()) {
                dir = rawDir
              }
              attrValue(parser, "orient")?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }?.let { orient = it }
              attrValue(parser, "inOut")?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }?.let { inOut = it }
              attrValue(parser, "pattern")?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() && orient.isEmpty() }?.let {
                orient = it
              }
              if (attrValue(parser, "thruBlk") == "1" || attrValue(parser, "thruBlk").equals("true", true)) {
                thruBlk = true
              }
              attrInt(parser, "spokes")?.let { spokes = it.coerceIn(1, 8) }
              attrValue(parser, "option")?.trim()?.takeIf { it.isNotEmpty() }?.let { morphOption = it }
            }
          }
        } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
          break
        }
        event = parser.next()
      }
    }

    return PptxTransitionSpec(
      type = type,
      dir = dir,
      orient = orient,
      inOut = inOut,
      thruBlk = thruBlk,
      spokes = spokes,
      morphOption = morphOption,
      durationMs = durationMs,
      advClick = advClick,
      advTmMs = advTmMs,
      soundMediaFileName = soundFile,
      soundPreset = soundPreset,
    )
  }

  private fun normalizeTransitionName(raw: String): String = when (raw.lowercase(Locale.US)) {
    "randombar" -> "randomBar"
    "peeloff" -> "peelOff"
    "pagecurldouble" -> "pageCurlDouble"
    "pagecurlsingle" -> "pageCurlSingle"
    "fallover" -> "fallOver"
    else -> raw.lowercase(Locale.US)
  }

  private fun parseSoundAction(
    parser: XmlPullParser,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
  ): Pair<String?, String?> {
    val startDepth = parser.depth
    var foundFile: String? = null
    var foundPreset: String? = null
    runCatching {
      var event = parser.next()
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && localName(parser.name) == "snd") {
          val rId = attrValue(parser, "embed") ?: attrValue(parser, "link")
          val target = rId?.let { rels[it] }
          if (!target.isNullOrBlank()) {
            foundFile = mediaMap[target.lowercase(Locale.US)]
          }
          val sndName = attrValue(parser, "name").orEmpty()
          if (sndName.isNotBlank()) {
            foundPreset = mapBuiltInSoundNameToPreset(sndName)
          }
        } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
          break
        }
        event = parser.next()
      }
    }
    return foundFile to foundPreset
  }

  fun mapBuiltInSoundNameToPreset(rawName: String): String? {
    val n = rawName.lowercase(Locale.US)
    return when {
      n.contains("applause") || n.contains("vỗ tay") -> "applause"
      n.contains("arrow") || n.contains("mũi tên") -> "arrow"
      n.contains("breeze") || n.contains("gió nhẹ") -> "breeze"
      n.contains("camera") || n.contains("máy ảnh") -> "camera"
      n.contains("cash") || n.contains("tính tiền") -> "cash"
      n.contains("chime") || n.contains("chuông") -> "chime"
      n.contains("click") || n.contains("nhấp") -> "click"
      n.contains("coin") || n.contains("đồng xu") -> "coin"
      n.contains("drum") || n.contains("trống") -> "drumroll"
      n.contains("explo") || n.contains("nổ") -> "explosion"
      n.contains("laser") -> "laser"
      n.contains("push") || n.contains("đẩy") -> "push"
      n.contains("type") || n.contains("đánh chữ") -> "typewriter"
      n.contains("whoosh") || n.contains("lướt") -> "whoosh"
      n.contains("wind") || n.contains("gió") -> "wind"
      else -> null
    }
  }

  // ===== <p:timing> INTERMEDIATE TREE & COMPILER =====

  private data class TimingNode(
    val tag: String, // par, seq, set, anim, animEffect, animMotion, animScale, animRot, animClr, audio, video, cmd
    var nodeType: String? = null, // mainSeq, interactiveSeq, clickEffect, withEffect, afterEffect, tmRoot
    var presetClass: String? = null, // entr, emph, exit, path, mediacall
    var presetId: Int? = null,
    var presetSubtype: Int? = null,
    var filterName: String? = null,
    var filterTransition: String? = null,
    var durMs: Int? = null,
    var delayMs: Int = 0,
    var repeatCount: String = "1",
    var repeatUntilNextClick: Boolean = false,
    var autoRev: Boolean = false,
    var accel: Float = 0f,
    var decel: Float = 0f,
    var bounceEnd: Float = 0f,
    var iterateType: String? = null, // wd, lt
    var iterateDelayPct: Float = 0f,
    var iterateDelayAbsMs: Int? = null,
    var afterEffectFlag: Boolean = false,
    var afterEffectMode: String? = null,
    var afterEffectColorHex: String? = null,
    var targetSpid: String? = null,
    var paraStart: Int? = null,
    var paraEnd: Int? = null,
    var triggerOnClickSpid: String? = null,
    var scaleByX: Float? = null,
    var scaleByY: Float? = null,
    var rotByDeg: Float? = null,
    var colorToHex: String? = null,
    var colorAttrName: String? = null,
    var motionPath: String? = null,
    var motionOrigin: String? = null,
    var pathEditMode: String? = null,
    var autoRotatePath: Boolean = false,
    var cmdAction: String? = null,
    var soundMediaFileName: String? = null,
    var soundPreset: String? = null,
    val children: MutableList<TimingNode> = mutableListOf(),
  )

  fun parseTiming(
    parser: XmlPullParser,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    theme: PptxThemePalette,
  ): PptxSlideTimeline {
    val startDepth = parser.depth
    val rootNodes = mutableListOf<TimingNode>()
    val buildAfterEffects = mutableMapOf<String, Pair<String, String?>>() // spid -> (mode, colorHex)

    runCatching {
      var event = parser.next()
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          val tag = localName(parser.name)
          when (tag) {
            "par", "seq" -> {
              runCatching {
                rootNodes.add(parseTimingNode(parser, tag, rels, mediaMap, theme))
              }
            }
            "bldP" -> {
              // Parse build list (<p:bldLst><p:bldP spid="..." .../></p:bldLst>) for dim/hide after-effects
              val bSpid = attrValue(parser, "spid")
              val hideAfter = attrValue(parser, "hideAfter")
              if (!bSpid.isNullOrBlank() && (hideAfter == "1" || hideAfter.equals("true", true))) {
                buildAfterEffects[bSpid] = "hide" to null
              }
            }
          }
        } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
          break
        }
        event = parser.next()
      }
    }

    val autoStart = mutableListOf<PptxAnimEffect>()
    val mainSteps = mutableListOf<PptxClickStep>()
    val triggers = mutableListOf<PptxTriggerSequence>()

    fun walkForSequences(node: TimingNode) {
      when (node.nodeType) {
        "mainSeq" -> {
          extractSequenceSteps(
            seqNode = node,
            outAutoStart = autoStart,
            outSteps = mainSteps,
            allowLeadingAuto = true,
            buildAfterEffects = buildAfterEffects,
          )
          return
        }
        "interactiveSeq" -> {
          val triggerSpid = findTriggerSpid(node)
          if (!triggerSpid.isNullOrBlank()) {
            val trigSteps = mutableListOf<PptxClickStep>()
            extractSequenceSteps(
              seqNode = node,
              outAutoStart = null,
              outSteps = trigSteps,
              allowLeadingAuto = false,
              buildAfterEffects = buildAfterEffects,
            )
            if (trigSteps.isNotEmpty()) {
              triggers.add(PptxTriggerSequence(triggerSpid = triggerSpid, steps = trigSteps))
            }
          }
          return
        }
      }
      for (child in node.children) {
        walkForSequences(child)
      }
    }

    rootNodes.forEach { walkForSequences(it) }

    return PptxSlideTimeline(
      autoStartEffects = autoStart,
      mainSteps = mainSteps,
      triggers = triggers,
    )
  }

  private fun parseTimingNode(
    parser: XmlPullParser,
    tag: String,
    rels: Map<String, String>,
    mediaMap: Map<String, String>,
    theme: PptxThemePalette,
  ): TimingNode {
    val startDepth = parser.depth
    val node = TimingNode(tag = tag)

    when (tag) {
      "animEffect" -> {
        node.filterName = attrValue(parser, "filter")?.trim()
        node.filterTransition = attrValue(parser, "transition")?.trim()?.lowercase(Locale.US)
      }
      "animMotion" -> {
        node.motionPath = attrValue(parser, "path")?.trim()
        node.motionOrigin = attrValue(parser, "origin")?.trim()
        node.pathEditMode = attrValue(parser, "pathEditMode")?.trim()
        val autoRotAttr = attrValue(parser, "autoRot")
        if (autoRotAttr == "1" || autoRotAttr.equals("true", true)) {
          node.autoRotatePath = true
        }
      }
      "animRot" -> {
        attrInt(parser, "by")?.let { node.rotByDeg = it / 60000f }
      }
      "cmd" -> {
        val cmdVal = attrValue(parser, "cmd").orEmpty().lowercase(Locale.US)
        node.cmdAction = when {
          cmdVal.contains("play") -> "play"
          cmdVal.contains("pause") -> "pause"
          cmdVal.contains("stop") -> "stop"
          else -> null
        }
      }
    }

    var inStCondLst = false
    var inEndCondLst = false
    var inCondOnClick = false
    var inToColor = false
    var inIterate = false
    var inAfterEffect = false
    var inAttrName = false
    var inSetTo = false

    runCatching {
      var event = parser.next()
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val childTag = localName(parser.name)
            when (childTag) {
              "par", "seq", "set", "anim", "animEffect", "animMotion", "animScale", "animRot", "animClr", "audio", "video", "cmd" -> {
                runCatching {
                  node.children.add(parseTimingNode(parser, childTag, rels, mediaMap, theme))
                }
              }
              "cTn" -> {
                attrValue(parser, "nodeType")?.let { node.nodeType = it }
                attrValue(parser, "presetClass")?.let { node.presetClass = it }
                attrInt(parser, "presetID")?.let { node.presetId = it }
                attrInt(parser, "presetSubtype")?.let { node.presetSubtype = it }
                attrValue(parser, "dur")?.let { rawDur ->
                  if (!rawDur.equals("indefinite", ignoreCase = true)) {
                    rawDur.toIntOrNull()?.takeIf { it > 0 }?.let { node.durMs = it }
                  }
                }
                attrValue(parser, "repeatCount")?.let { rawRep ->
                  if (rawRep.equals("indefinite", ignoreCase = true)) {
                    node.repeatCount = "indefinite"
                  } else {
                    rawRep.toIntOrNull()?.let { rawInt ->
                      val times = (rawInt / 1000).coerceAtLeast(1)
                      node.repeatCount = times.toString()
                    }
                  }
                }
                if (attrValue(parser, "autoRev") == "1" || attrValue(parser, "autoRev").equals("true", true)) {
                  node.autoRev = true
                }
                attrInt(parser, "accel")?.let { node.accel = (it / 100000f).coerceIn(0f, 1f) }
                attrInt(parser, "decel")?.let { node.decel = (it / 100000f).coerceIn(0f, 1f) }
                attrInt(parser, "bounceEnd")?.let { node.bounceEnd = (it / 100000f).coerceIn(0f, 1f) }
                if (attrValue(parser, "afterEffect") == "1" || attrValue(parser, "afterEffect").equals("true", true)) {
                  node.afterEffectFlag = true
                  inAfterEffect = true
                }
              }
              "iterate" -> {
                inIterate = true
                val iterType = attrValue(parser, "type")?.lowercase(Locale.US)
                if (iterType == "wd" || iterType == "lt") {
                  node.iterateType = iterType
                }
              }
              "tmPct" -> if (inIterate) {
                attrInt(parser, "val")?.let { pct ->
                  node.iterateDelayPct = (pct / 100000f).coerceIn(0.01f, 2.0f)
                }
              }
              "tmAbs" -> if (inIterate) {
                attrInt(parser, "val")?.takeIf { it > 0 }?.let { ms ->
                  node.iterateDelayAbsMs = ms
                }
              }
              "stCondLst" -> inStCondLst = true
              "endCondLst" -> inEndCondLst = true
              "cond" -> {
                val evt = attrValue(parser, "evt")
                val d = attrValue(parser, "delay")
                if (inStCondLst) {
                  if (evt.equals("onClick", ignoreCase = true)) {
                    inCondOnClick = true
                  }
                  if (d != null && !d.equals("indefinite", ignoreCase = true)) {
                    d.toIntOrNull()?.takeIf { it > 0 }?.let { ms ->
                      if (ms > node.delayMs) node.delayMs = ms
                    }
                  }
                } else if (inEndCondLst) {
                  if (evt.equals("onNext", ignoreCase = true) || evt.equals("onClick", ignoreCase = true)) {
                    node.repeatUntilNextClick = true
                  }
                }
              }
              "spTgt" -> {
                val spid = attrValue(parser, "spid")
                if (!spid.isNullOrBlank()) {
                  if (inCondOnClick) {
                    node.triggerOnClickSpid = spid
                  } else if (node.targetSpid == null) {
                    node.targetSpid = spid
                  }
                }
              }
              "pRg" -> {
                val st = attrInt(parser, "st")
                val end = attrInt(parser, "end")
                if (st != null && !inCondOnClick) {
                  node.paraStart = st
                  node.paraEnd = end ?: st
                }
              }
              "attrName" -> {
                inAttrName = true
              }
              "by" -> {
                if (tag == "animScale") {
                  attrInt(parser, "x")?.let { node.scaleByX = it / 100000f }
                  attrInt(parser, "y")?.let { node.scaleByY = it / 100000f }
                }
              }
              "to" -> {
                if (tag == "animClr" || tag == "set" || inAfterEffect) {
                  inToColor = true
                  if (tag == "set") inSetTo = true
                }
              }
              "strVal" -> if (inSetTo && node.afterEffectFlag) {
                val v = attrValue(parser, "val").orEmpty().lowercase(Locale.US)
                if (v == "hidden") {
                  node.afterEffectMode = if (node.delayMs > 0 || node.triggerOnClickSpid != null) {
                    "hideOnNextClick"
                  } else {
                    "hide"
                  }
                }
              }
              "srgbClr" -> if (inToColor) {
                sanitizeHex(attrValue(parser, "val"))?.let { hex ->
                  if (node.afterEffectFlag) {
                    node.afterEffectMode = "dim"
                    node.afterEffectColorHex = hex
                  } else if (node.colorToHex == null) {
                    node.colorToHex = hex
                  }
                }
              }
              "schemeClr" -> if (inToColor) {
                attrValue(parser, "val")?.let { slot ->
                  val hex = theme.resolveSchemeColor(slot)
                  if (node.afterEffectFlag) {
                    node.afterEffectMode = "dim"
                    node.afterEffectColorHex = hex
                  } else if (node.colorToHex == null) {
                    node.colorToHex = hex
                  }
                }
              }
              "snd" -> {
                val rId = attrValue(parser, "embed") ?: attrValue(parser, "link")
                val target = rId?.let { rels[it] }
                if (!target.isNullOrBlank()) {
                  node.soundMediaFileName = mediaMap[target.lowercase(Locale.US)]
                }
                val sndName = attrValue(parser, "name").orEmpty()
                if (sndName.isNotBlank() && node.soundPreset == null) {
                  node.soundPreset = mapBuiltInSoundNameToPreset(sndName)
                }
              }
            }
          }
          XmlPullParser.TEXT -> {
            if (inAttrName) {
              val attrText = parser.text?.trim().orEmpty()
              if (attrText.isNotEmpty() && node.colorAttrName == null) {
                node.colorAttrName = attrText
              }
            }
          }
          XmlPullParser.END_TAG -> {
            val endTag = localName(parser.name)
            when (endTag) {
              "stCondLst" -> {
                inStCondLst = false
                inCondOnClick = false
              }
              "endCondLst" -> inEndCondLst = false
              "cond" -> inCondOnClick = false
              "iterate" -> inIterate = false
              "attrName" -> inAttrName = false
              "to" -> {
                inToColor = false
                inSetTo = false
              }
            }
            if (parser.depth == startDepth) break
          }
        }
        event = parser.next()
      }
    }

    return node
  }

  private fun findTriggerSpid(seqNode: TimingNode): String? {
    if (!seqNode.triggerOnClickSpid.isNullOrBlank()) return seqNode.triggerOnClickSpid
    for (child in seqNode.children) {
      if (!child.triggerOnClickSpid.isNullOrBlank()) return child.triggerOnClickSpid
      for (grand in child.children) {
        if (!grand.triggerOnClickSpid.isNullOrBlank()) return grand.triggerOnClickSpid
      }
    }
    return null
  }

  private fun extractSequenceSteps(
    seqNode: TimingNode,
    outAutoStart: MutableList<PptxAnimEffect>?,
    outSteps: MutableList<PptxClickStep>,
    allowLeadingAuto: Boolean,
    buildAfterEffects: Map<String, Pair<String, String?>>,
  ) {
    for (groupNode in seqNode.children) {
      val collected = mutableListOf<PptxAnimEffect>()
      collectEffectsFromSubtree(
        node = groupNode,
        inheritedDelayMs = groupNode.delayMs,
        out = collected,
        buildAfterEffects = buildAfterEffects,
      )
      if (collected.isEmpty()) continue

      val startsOnClick = collected.first().triggerType == "click"
      if (allowLeadingAuto && outAutoStart != null && outSteps.isEmpty() && !startsOnClick) {
        outAutoStart.addAll(collected)
      } else if (!startsOnClick && outSteps.isNotEmpty()) {
        val prev = outSteps.removeAt(outSteps.lastIndex)
        outSteps.add(PptxClickStep(prev.effects + collected))
      } else {
        outSteps.add(PptxClickStep(collected))
      }
    }
  }

  private fun collectEffectsFromSubtree(
    node: TimingNode,
    inheritedDelayMs: Int,
    out: MutableList<PptxAnimEffect>,
    buildAfterEffects: Map<String, Pair<String, String?>>,
  ) {
    val totalDelay = inheritedDelayMs + node.delayMs
    val isEffectContainer = node.presetClass != null ||
      node.nodeType == "clickEffect" ||
      node.nodeType == "withEffect" ||
      node.nodeType == "afterEffect" ||
      node.tag == "audio" ||
      node.tag == "video"

    if (isEffectContainer) {
      val compiled = compileEffectNode(node, totalDelay, buildAfterEffects)
      if (compiled != null) {
        out.add(compiled)
        return
      }
    }

    for (child in node.children) {
      collectEffectsFromSubtree(child, totalDelay, out, buildAfterEffects)
    }
  }

  private fun compileEffectNode(
    node: TimingNode,
    inheritedDelayMs: Int,
    buildAfterEffects: Map<String, Pair<String, String?>>,
  ): PptxAnimEffect? {
    var spid = node.targetSpid
    var paraStart = node.paraStart
    var paraEnd = node.paraEnd
    var durMs = node.durMs
    var repeatCount = node.repeatCount
    var repeatUntilNext = node.repeatUntilNextClick
    var autoRev = node.autoRev
    var accel = node.accel
    var decel = node.decel
    var bounceEnd = node.bounceEnd
    var filterName = node.filterName
    var filterTransition = node.filterTransition
    var iterateType = node.iterateType
    var iterateDelayPct = node.iterateDelayPct
    var iterateDelayAbsMs = node.iterateDelayAbsMs
    var afterEffectMode = node.afterEffectMode
    var afterEffectColorHex = node.afterEffectColorHex
    var scaleByX = node.scaleByX
    var scaleByY = node.scaleByY
    var rotByDeg = node.rotByDeg
    var colorToHex = node.colorToHex
    var colorAttrName = node.colorAttrName
    var motionPath = node.motionPath
    var motionOrigin = node.motionOrigin
    var pathEditMode = node.pathEditMode
    var autoRotatePath = node.autoRotatePath
    var mediaAction = node.cmdAction ?: if (node.tag == "audio" || node.tag == "video") "play" else null
    var soundFile = node.soundMediaFileName
    var soundPreset = node.soundPreset

    fun inspect(cur: TimingNode) {
      if (spid == null && cur.targetSpid != null) spid = cur.targetSpid
      if (paraStart == null && cur.paraStart != null) {
        paraStart = cur.paraStart
        paraEnd = cur.paraEnd
      }
      if ((durMs == null || durMs == 1) && cur.durMs != null && cur.durMs!! > 1) {
        durMs = cur.durMs
      }
      if (repeatCount == "1" && cur.repeatCount != "1") repeatCount = cur.repeatCount
      if (!repeatUntilNext && cur.repeatUntilNextClick) repeatUntilNext = true
      if (!autoRev && cur.autoRev) autoRev = true
      if (accel == 0f && cur.accel > 0f) accel = cur.accel
      if (decel == 0f && cur.decel > 0f) decel = cur.decel
      if (bounceEnd == 0f && cur.bounceEnd > 0f) bounceEnd = cur.bounceEnd
      if (filterName == null && cur.filterName != null) {
        filterName = cur.filterName
        filterTransition = cur.filterTransition
      }
      if (iterateType == null && cur.iterateType != null) {
        iterateType = cur.iterateType
        iterateDelayPct = cur.iterateDelayPct
        iterateDelayAbsMs = cur.iterateDelayAbsMs
      }
      if (afterEffectMode == null && cur.afterEffectMode != null) {
        afterEffectMode = cur.afterEffectMode
        afterEffectColorHex = cur.afterEffectColorHex
      }
      if (scaleByX == null && cur.scaleByX != null) scaleByX = cur.scaleByX
      if (scaleByY == null && cur.scaleByY != null) scaleByY = cur.scaleByY
      if (rotByDeg == null && cur.rotByDeg != null) rotByDeg = cur.rotByDeg
      if (colorToHex == null && cur.colorToHex != null) {
        colorToHex = cur.colorToHex
        colorAttrName = cur.colorAttrName ?: colorAttrName
      }
      if (colorAttrName == null && cur.colorAttrName != null) colorAttrName = cur.colorAttrName
      if (motionPath == null && cur.motionPath != null) {
        motionPath = cur.motionPath
        motionOrigin = cur.motionOrigin
        pathEditMode = cur.pathEditMode
      }
      if (!autoRotatePath && cur.autoRotatePath) autoRotatePath = true
      if (mediaAction == null && cur.cmdAction != null) mediaAction = cur.cmdAction
      if (mediaAction == null && (cur.tag == "audio" || cur.tag == "video")) mediaAction = "play"
      if (soundFile == null && cur.soundMediaFileName != null) soundFile = cur.soundMediaFileName
      if (soundPreset == null && cur.soundPreset != null) soundPreset = cur.soundPreset
      for (c in cur.children) inspect(c)
    }
    inspect(node)

    val resolvedSpid = spid ?: return null
    if (afterEffectMode == null) {
      buildAfterEffects[resolvedSpid]?.let { (m, c) ->
        afterEffectMode = m
        afterEffectColorHex = c
      }
    }

    val resolvedClass = when {
      !node.presetClass.isNullOrBlank() -> node.presetClass!!
      motionPath != null -> "path"
      mediaAction != null -> "mediacall"
      filterTransition == "out" -> "exit"
      scaleByX != null || scaleByY != null || rotByDeg != null || colorToHex != null -> "emph"
      else -> "entr"
    }
    val resolvedPid = node.presetId ?: inferPresetIdFromFilter(filterName, resolvedClass)
    val triggerType = when (node.nodeType) {
      "withEffect" -> "with"
      "afterEffect" -> "after"
      else -> "click"
    }
    val finalRepeat = if (repeatUntilNext && repeatCount == "indefinite") "untilNextClick" else repeatCount
    val defaultDur = when {
      (resolvedClass == "entr" || resolvedClass == "exit") && resolvedPid == 1 && filterName.isNullOrBlank() -> 10
      resolvedClass == "path" -> 1500
      else -> 500
    }

    return PptxAnimEffect(
      spid = resolvedSpid,
      paraStart = paraStart,
      paraEnd = paraEnd,
      presetClass = resolvedClass,
      presetId = resolvedPid,
      presetSubtype = node.presetSubtype ?: 0,
      filterName = filterName,
      filterTransition = filterTransition,
      triggerType = triggerType,
      durMs = durMs ?: defaultDur,
      delayMs = inheritedDelayMs.coerceAtLeast(0),
      repeatCount = finalRepeat,
      autoRev = autoRev,
      accel = accel,
      decel = decel,
      bounceEnd = bounceEnd,
      iterateType = iterateType,
      iterateDelayPct = iterateDelayPct,
      iterateDelayAbsMs = iterateDelayAbsMs,
      afterEffectMode = afterEffectMode,
      afterEffectColorHex = afterEffectColorHex,
      scaleByX = scaleByX,
      scaleByY = scaleByY,
      rotByDeg = rotByDeg,
      colorToHex = colorToHex,
      colorAttrName = colorAttrName,
      motionPath = motionPath,
      motionOrigin = motionOrigin,
      pathEditMode = pathEditMode,
      autoRotatePath = autoRotatePath,
      mediaAction = mediaAction,
      soundMediaFileName = soundFile,
      soundPreset = soundPreset,
    )
  }

  fun inferPresetIdFromFilter(filter: String?, presetClass: String): Int {
    val f = filter?.lowercase(Locale.US).orEmpty()
    if (f.isEmpty()) return 1
    return when {
      f.startsWith("fade") -> 10
      f.startsWith("wipe") -> 22
      f.startsWith("barn") || f.startsWith("split") -> 16
      f.startsWith("blinds") -> 3
      f.startsWith("box") -> 4
      f.startsWith("checker") -> 5
      f.startsWith("circle") -> 6
      f.startsWith("diamond") -> 8
      f.startsWith("dissolve") -> 9
      f.startsWith("plus") -> 13
      f.startsWith("randombar") -> 14
      f.startsWith("strips") -> 17
      f.startsWith("wedge") -> 19
      f.startsWith("wheel") -> 21
      f.startsWith("slide") -> 2
      else -> if (presetClass == "emph") 26 else 10
    }
  }

  private fun localName(raw: String?): String = raw?.substringAfter(':') ?: ""

  private fun attrValue(parser: XmlPullParser, name: String): String? {
    for (i in 0 until parser.attributeCount) {
      val attrName = parser.getAttributeName(i)
      if (attrName == name || attrName.substringAfter(':') == name) {
        return parser.getAttributeValue(i)
      }
    }
    return null
  }

  private fun attrInt(parser: XmlPullParser, name: String): Int? = attrValue(parser, name)?.toIntOrNull()

  private fun sanitizeHex(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim().removePrefix("#")
    if (cleaned.length == 6 && cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
      return "#${cleaned.uppercase(Locale.US)}"
    }
    return null
  }
}
