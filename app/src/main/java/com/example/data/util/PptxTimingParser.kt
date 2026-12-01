package com.example.data.util

import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/**
 * Pure-Kotlin OOXML parser for PowerPoint slide transitions (<p:transition>, <p14:transition>,
 * <mc:AlternateContent>) and object animation timelines (<p:timing> -> <p:tnLst>).
 *
 * Isolates every XML node in runCatching so complex/unfamiliar OOXML constructs never crash.
 */
object PptxTimingParser {

  private val RECOGNIZED_TRANSITIONS = setOf(
    "fade", "push", "wipe", "split", "cover", "pull", "cut", "zoom", "wheel",
    "blinds", "checker", "comb", "dissolve", "randombar", "wedge", "strips",
    "circle", "diamond", "plus", "cube", "doors", "box", "pan", "flash",
    "curtains", "ripple", "vortex", "morph", "prism", "ferris", "gallery",
    "conveyor", "rotate", "window", "orbit", "flythrough", "shred", "glitter",
    "honeycomb", "origami", "airplane", "wind", "prestige", "fracture", "crush",
    "peeloff", "pagecurldouble", "pagecurlsingle", "drape", "fallover", "reveal",
    "switch", "flip", "newsflash", "random"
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
    if (chosen.type == "none" && fallbackSpec != null && fallbackSpec!!.type != "none") {
      return fallbackSpec
    }
    // Preserve sound or advTm from fallback if missing in Choice
    val fb = fallbackSpec
    return if (fb != null) {
      chosen.copy(
        advTmMs = chosen.advTmMs ?: fb.advTmMs,
        soundMediaFileName = chosen.soundMediaFileName ?: fb.soundMediaFileName,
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
    var soundFile: String? = null

    runCatching {
      var event = parser.next()
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          val tag = localName(parser.name)
          val tagLower = tag.lowercase(Locale.US)
          when {
            tag == "sndAc" -> {
              soundFile = parseSoundAction(parser, rels, mediaMap) ?: soundFile
            }
            tag == "extLst" -> {
              // Inside p:transition -> p:extLst may contain p159:transition or p14 extensions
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
              if (type == "cut" && attrValue(parser, "thruBlk") == "1") {
                type = "fade"
              }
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
      durationMs = durationMs,
      advClick = advClick,
      advTmMs = advTmMs,
      soundMediaFileName = soundFile,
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
  ): String? {
    val startDepth = parser.depth
    var found: String? = null
    runCatching {
      var event = parser.next()
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && localName(parser.name) == "snd") {
          val rId = attrValue(parser, "embed") ?: attrValue(parser, "link")
          val target = rId?.let { rels[it] }
          if (!target.isNullOrBlank()) {
            found = mediaMap[target.lowercase(Locale.US)]
          }
        } else if (event == XmlPullParser.END_TAG && parser.depth == startDepth) {
          break
        }
        event = parser.next()
      }
    }
    return found
  }

  // ===== <p:timing> INTERMEDIATE TREE & COMPILER =====

  private data class TimingNode(
    val tag: String, // par, seq, set, anim, animEffect, animMotion, animScale, animRot, animClr, audio, video, cmd
    var nodeType: String? = null, // mainSeq, interactiveSeq, clickEffect, withEffect, afterEffect, tmRoot
    var presetClass: String? = null, // entr, emph, exit, path, mediacall
    var presetId: Int? = null,
    var presetSubtype: Int? = null,
    var durMs: Int? = null,
    var delayMs: Int = 0,
    var repeatCount: String = "1",
    var autoRev: Boolean = false,
    var accel: Float = 0f,
    var decel: Float = 0f,
    var targetSpid: String? = null,
    var paraStart: Int? = null,
    var paraEnd: Int? = null,
    var triggerOnClickSpid: String? = null,
    var scaleByX: Float? = null,
    var scaleByY: Float? = null,
    var rotByDeg: Float? = null,
    var colorToHex: String? = null,
    var motionPath: String? = null,
    var motionOrigin: String? = null,
    var cmdAction: String? = null,
    var soundMediaFileName: String? = null,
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

    runCatching {
      var event = parser.next()
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          val tag = localName(parser.name)
          if (tag == "par" || tag == "seq") {
            runCatching {
              rootNodes.add(parseTimingNode(parser, tag, rels, mediaMap, theme))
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

    // Capture attributes directly on animMotion / cmd / animRot / etc.
    when (tag) {
      "animMotion" -> {
        node.motionPath = attrValue(parser, "path")?.trim()
        node.motionOrigin = attrValue(parser, "origin")?.trim()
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
    var inCondOnClick = false
    var inToColor = false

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
              }
              "stCondLst" -> inStCondLst = true
              "cond" -> if (inStCondLst) {
                val evt = attrValue(parser, "evt")
                val d = attrValue(parser, "delay")
                if (evt.equals("onClick", ignoreCase = true)) {
                  inCondOnClick = true
                }
                if (d != null && !d.equals("indefinite", ignoreCase = true)) {
                  d.toIntOrNull()?.takeIf { it > 0 }?.let { ms ->
                    if (ms > node.delayMs) node.delayMs = ms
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
              "by" -> {
                if (tag == "animScale") {
                  attrInt(parser, "x")?.let { node.scaleByX = it / 100000f }
                  attrInt(parser, "y")?.let { node.scaleByY = it / 100000f }
                }
              }
              "to" -> {
                if (tag == "animClr") inToColor = true
              }
              "srgbClr" -> if (inToColor && node.colorToHex == null) {
                sanitizeHex(attrValue(parser, "val"))?.let { node.colorToHex = it }
              }
              "schemeClr" -> if (inToColor && node.colorToHex == null) {
                attrValue(parser, "val")?.let { slot ->
                  node.colorToHex = theme.resolveSchemeColor(slot)
                }
              }
              "snd" -> {
                val rId = attrValue(parser, "embed") ?: attrValue(parser, "link")
                val target = rId?.let { rels[it] }
                if (!target.isNullOrBlank()) {
                  node.soundMediaFileName = mediaMap[target.lowercase(Locale.US)]
                }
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
              "cond" -> inCondOnClick = false
              "to" -> inToColor = false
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
  ) {
    // In OOXML, <p:seq nodeType="mainSeq"> has <p:par> click-step groups,
    // which in turn contain <p:par> sub-groups holding actual effect <p:par> nodes (clickEffect/withEffect/afterEffect).
    for (groupNode in seqNode.children) {
      val collected = mutableListOf<PptxAnimEffect>()
      collectEffectsFromSubtree(groupNode, inheritedDelayMs = groupNode.delayMs, out = collected)
      if (collected.isEmpty()) continue

      val startsOnClick = collected.first().triggerType == "click"
      if (allowLeadingAuto && outAutoStart != null && outSteps.isEmpty() && !startsOnClick) {
        outAutoStart.addAll(collected)
      } else if (!startsOnClick && outSteps.isNotEmpty()) {
        // Attach trailing withEffect / afterEffect group to previous click step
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
  ) {
    val totalDelay = inheritedDelayMs + node.delayMs
    val isEffectContainer = node.presetClass != null ||
      node.nodeType == "clickEffect" ||
      node.nodeType == "withEffect" ||
      node.nodeType == "afterEffect" ||
      node.tag == "audio" ||
      node.tag == "video"

    if (isEffectContainer) {
      val compiled = compileEffectNode(node, totalDelay)
      if (compiled != null) {
        out.add(compiled)
        return
      }
    }

    for (child in node.children) {
      collectEffectsFromSubtree(child, totalDelay, out)
    }
  }

  private fun compileEffectNode(node: TimingNode, inheritedDelayMs: Int): PptxAnimEffect? {
    // Gather all leaf details from this effect container and its descendants
    var spid = node.targetSpid
    var paraStart = node.paraStart
    var paraEnd = node.paraEnd
    var durMs = node.durMs
    var repeatCount = node.repeatCount
    var autoRev = node.autoRev
    var accel = node.accel
    var decel = node.decel
    var scaleByX = node.scaleByX
    var scaleByY = node.scaleByY
    var rotByDeg = node.rotByDeg
    var colorToHex = node.colorToHex
    var motionPath = node.motionPath
    var motionOrigin = node.motionOrigin
    var mediaAction = node.cmdAction ?: if (node.tag == "audio" || node.tag == "video") "play" else null
    var soundFile = node.soundMediaFileName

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
      if (!autoRev && cur.autoRev) autoRev = true
      if (accel == 0f && cur.accel > 0f) accel = cur.accel
      if (decel == 0f && cur.decel > 0f) decel = cur.decel
      if (scaleByX == null && cur.scaleByX != null) scaleByX = cur.scaleByX
      if (scaleByY == null && cur.scaleByY != null) scaleByY = cur.scaleByY
      if (rotByDeg == null && cur.rotByDeg != null) rotByDeg = cur.rotByDeg
      if (colorToHex == null && cur.colorToHex != null) colorToHex = cur.colorToHex
      if (motionPath == null && cur.motionPath != null) {
        motionPath = cur.motionPath
        motionOrigin = cur.motionOrigin
      }
      if (mediaAction == null && cur.cmdAction != null) mediaAction = cur.cmdAction
      if (mediaAction == null && (cur.tag == "audio" || cur.tag == "video")) mediaAction = "play"
      if (soundFile == null && cur.soundMediaFileName != null) soundFile = cur.soundMediaFileName
      for (c in cur.children) inspect(c)
    }
    inspect(node)

    val resolvedSpid = spid ?: return null
    val resolvedClass = when {
      !node.presetClass.isNullOrBlank() -> node.presetClass!!
      motionPath != null -> "path"
      mediaAction != null -> "mediacall"
      scaleByX != null || scaleByY != null || rotByDeg != null || colorToHex != null -> "emph"
      else -> "entr"
    }
    val triggerType = when (node.nodeType) {
      "withEffect" -> "with"
      "afterEffect" -> "after"
      else -> "click"
    }
    val defaultDur = when {
      resolvedClass == "entr" && (node.presetId ?: 1) == 1 -> 10
      resolvedClass == "exit" && (node.presetId ?: 1) == 1 -> 10
      resolvedClass == "path" -> 1500
      else -> 500
    }

    return PptxAnimEffect(
      spid = resolvedSpid,
      paraStart = paraStart,
      paraEnd = paraEnd,
      presetClass = resolvedClass,
      presetId = node.presetId ?: 1,
      presetSubtype = node.presetSubtype ?: 0,
      triggerType = triggerType,
      durMs = durMs ?: defaultDur,
      delayMs = inheritedDelayMs.coerceAtLeast(0),
      repeatCount = repeatCount,
      autoRev = autoRev,
      accel = accel,
      decel = decel,
      scaleByX = scaleByX,
      scaleByY = scaleByY,
      rotByDeg = rotByDeg,
      colorToHex = colorToHex,
      motionPath = motionPath,
      motionOrigin = motionOrigin,
      mediaAction = mediaAction,
      soundMediaFileName = soundFile,
    )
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
