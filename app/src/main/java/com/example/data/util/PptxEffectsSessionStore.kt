package com.example.data.util

import android.content.Context
import androidx.annotation.Keep
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local per-file session store for user Transition & Animation customizations made in PowerPoint Normal View.
 * Stores overrides safely in SharedPreferences without altering or risking corruption of the original .pptx file.
 */
@Keep
object PptxEffectsSessionStore {
  private const val PREFS_NAME = "edu_office_pptx_effects_session_v1"

  private fun storageKey(docKey: String): String = "deck_fx_${docKey.hashCode()}"

  fun saveDeckEffects(context: Context, docKey: String, deck: PptxDeckDocument) {
    if (docKey.isBlank() || deck.slides.isEmpty()) return
    runCatching {
      val slidesJson = JSONArray()
      deck.slides.forEach { slide ->
        val obj = JSONObject()
        obj.put("slideNumber", slide.slideNumber)
        val trSb = StringBuilder()
        slide.transition.appendJsonTo(trSb)
        obj.put("transition", JSONObject(trSb.toString()))
        val tlSb = StringBuilder()
        slide.timeline.appendJsonTo(tlSb)
        obj.put("timeline", JSONObject(tlSb.toString()))
        slidesJson.put(obj)
      }
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(storageKey(docKey), slidesJson.toString())
        .apply()
    }
  }

  fun applySavedEffects(context: Context, docKey: String, deck: PptxDeckDocument): PptxDeckDocument {
    if (docKey.isBlank() || deck.slides.isEmpty()) return deck
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(storageKey(docKey), null)
      ?: return deck

    return runCatching {
      val arr = JSONArray(raw)
      val bySlideNum = HashMap<Int, Pair<PptxTransitionSpec?, PptxSlideTimeline?>>()
      for (i in 0 until arr.length()) {
        val item = arr.optJSONObject(i) ?: continue
        val num = item.optInt("slideNumber", -1)
        if (num <= 0) continue
        val tr = item.optJSONObject("transition")?.let { parseTransitionJson(it) }
        val tl = item.optJSONObject("timeline")?.let { parseTimelineJson(it) }
        bySlideNum[num] = tr to tl
      }
      if (bySlideNum.isEmpty()) return@runCatching deck
      deck.copy(
        slides = deck.slides.map { slide ->
          val override = bySlideNum[slide.slideNumber]
          if (override != null) {
            val newTr = override.first ?: slide.transition
            val newTl = override.second ?: slide.timeline
            slide.copy(
              transition = newTr,
              transitionType = newTr.type,
              transitionDurationMs = newTr.durationMs,
              timeline = newTl,
            )
          } else {
            slide
          }
        }
      )
    }.getOrDefault(deck)
  }

  private fun parseTransitionJson(j: JSONObject): PptxTransitionSpec = PptxTransitionSpec(
    type = j.optString("type", "none"),
    dir = j.optString("dir", ""),
    orient = j.optString("orient", ""),
    inOut = j.optString("inOut", ""),
    thruBlk = j.optBoolean("thruBlk", false),
    spokes = j.optInt("spokes", 1).coerceIn(1, 8),
    morphOption = j.optString("morphOpt", ""),
    durationMs = j.optInt("dur", 600).coerceIn(0, 10000),
    advClick = j.optBoolean("advClick", true),
    advTmMs = if (j.has("advTm")) j.optInt("advTm").takeIf { it > 0 } else null,
    soundMediaFileName = j.optString("sound", "").ifBlank { null },
    soundPreset = j.optString("soundPreset", "").ifBlank { null },
  )

  private fun parseTimelineJson(j: JSONObject): PptxSlideTimeline {
    val auto = parseEffectArray(j.optJSONArray("auto"))
    val stepsArr = j.optJSONArray("steps")
    val steps = mutableListOf<PptxClickStep>()
    if (stepsArr != null) {
      for (i in 0 until stepsArr.length()) {
        val sArr = stepsArr.optJSONArray(i) ?: continue
        steps.add(PptxClickStep(parseEffectArray(sArr)))
      }
    }
    val trigArr = j.optJSONArray("triggers")
    val triggers = mutableListOf<PptxTriggerSequence>()
    if (trigArr != null) {
      for (i in 0 until trigArr.length()) {
        val tObj = trigArr.optJSONObject(i) ?: continue
        val spid = tObj.optString("triggerSpid", "")
        if (spid.isBlank()) continue
        val tSteps = mutableListOf<PptxClickStep>()
        val tsArr = tObj.optJSONArray("steps")
        if (tsArr != null) {
          for (k in 0 until tsArr.length()) {
            val sArr = tsArr.optJSONArray(k) ?: continue
            tSteps.add(PptxClickStep(parseEffectArray(sArr)))
          }
        }
        triggers.add(PptxTriggerSequence(spid, tSteps))
      }
    }
    return PptxSlideTimeline(autoStartEffects = auto, mainSteps = steps, triggers = triggers)
  }

  private fun parseEffectArray(arr: JSONArray?): List<PptxAnimEffect> {
    if (arr == null) return emptyList()
    val list = ArrayList<PptxAnimEffect>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      val spid = o.optString("spid", "")
      if (spid.isBlank()) continue
      list.add(
        PptxAnimEffect(
          spid = spid,
          paraStart = if (o.has("paraStart")) o.optInt("paraStart") else null,
          paraEnd = if (o.has("paraEnd")) o.optInt("paraEnd") else null,
          presetClass = o.optString("cls", "entr"),
          presetId = o.optInt("pid", 1),
          presetSubtype = o.optInt("sub", 0),
          filterName = o.optString("filter", "").ifBlank { null },
          filterTransition = o.optString("filterTr", "").ifBlank { null },
          triggerType = o.optString("trig", "click"),
          durMs = o.optInt("dur", 500).coerceIn(1, 30000),
          delayMs = o.optInt("delay", 0).coerceAtLeast(0),
          repeatCount = o.optString("rep", "1"),
          autoRev = o.optBoolean("autoRev", false),
          accel = o.optDouble("accel", 0.0).toFloat(),
          decel = o.optDouble("decel", 0.0).toFloat(),
          bounceEnd = o.optDouble("bounceEnd", 0.0).toFloat(),
          iterateType = o.optString("iter", "").ifBlank { null },
          iterateDelayPct = o.optDouble("iterPct", 0.0).toFloat(),
          iterateDelayAbsMs = if (o.has("iterAbs")) o.optInt("iterAbs") else null,
          afterEffectMode = o.optString("afterMode", "").ifBlank { null },
          afterEffectColorHex = o.optString("afterClr", "").ifBlank { null },
          scaleByX = if (o.has("sx")) o.optDouble("sx").toFloat() else null,
          scaleByY = if (o.has("sy")) o.optDouble("sy").toFloat() else null,
          rotByDeg = if (o.has("rot")) o.optDouble("rot").toFloat() else null,
          colorToHex = o.optString("clr", "").ifBlank { null },
          colorAttrName = o.optString("clrAttr", "").ifBlank { null },
          motionPath = o.optString("path", "").ifBlank { null },
          motionOrigin = o.optString("origin", "").ifBlank { null },
          pathEditMode = o.optString("pathMode", "").ifBlank { null },
          autoRotatePath = o.optBoolean("autoRot", false),
          mediaAction = o.optString("media", "").ifBlank { null },
          soundMediaFileName = o.optString("sound", "").ifBlank { null },
          soundPreset = o.optString("soundPreset", "").ifBlank { null },
        )
      )
    }
    return list
  }
}
