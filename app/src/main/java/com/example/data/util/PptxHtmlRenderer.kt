package com.example.data.util

import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% offline HTML5 + CSS3 + SVG slide renderer for Edu Office PowerPoint.
 * - Uses ZERO CDN, ZERO external fonts/scripts/stylesheets.
 * - Renders slides inside an exact 96-DPI PC coordinate frame and scales cleanly via CSS transform
 *   so text, tables, shapes, and images keep exact PowerPoint PC layout on every Android screen.
 * - Supports smooth two-finger pinch-to-zoom, pan when zoomed, horizontal swipe navigation,
 *   and CSS slide transitions in Slideshow Mode.
 */
object PptxHtmlRenderer {
  const val LOCAL_BASE_URL = "https://pptx.local/"
  const val LOCAL_MEDIA_PREFIX = "https://pptx.local/media/"

  fun renderSlideElementsHtml(
    deck: PptxDeckDocument,
    slide: PptxSlidePage,
    isInteractiveSlideshow: Boolean = false,
  ): String {
    return buildString {
      for (el in slide.elements) {
        runCatching {
          when (el) {
            is PptxShapeElement -> append(renderShapeHtml(el, slide.slideNumber))
            is PptxImageElement -> append(renderImageHtml(el, isInteractiveSlideshow))
            is PptxTableElement -> append(renderTableHtml(el, deck.theme))
          }
        }
      }
      if (slide.headerText.isNotBlank()) {
        append(
          """<div class="el-box" style="left:36px;top:10px;right:36px;height:24px;font-size:13px;color:rgba(100,116,139,0.9);text-align:right;pointer-events:none;">${escapeHtml(slide.headerText)}</div>"""
        )
      }
      if (slide.footerText.isNotBlank() || slide.showSlideNumber) {
        val footerLeft = if (slide.footerText.isNotBlank()) escapeHtml(slide.footerText) else ""
        val numRight = if (slide.showSlideNumber) slide.slideNumber.toString() else ""
        append(
          """<div class="el-box" style="left:36px;bottom:10px;right:36px;height:24px;display:flex;justify-content:space-between;align-items:center;font-size:13px;color:rgba(100,116,139,0.92);pointer-events:none;"><span>$footerLeft</span><span>$numRight</span></div>"""
        )
      }
    }
  }

  fun renderSlideDocument(
    deck: PptxDeckDocument,
    slide: PptxSlidePage,
    isSlideshow: Boolean,
    stageBackgroundHex: String = if (isSlideshow) "#000000" else "#E2E8F0",
    transitionDirection: Int = 1, // 1 = forward, -1 = backward, 0 = none
    selectedSpid: String? = null,
    showAnimBadges: Boolean = false,
    prevSlideForPreview: PptxSlidePage? = null,
  ): String {
    val canvasW = deck.canvasWidthPx
    val canvasH = deck.canvasHeightPx
    val bgCss = buildBackgroundCss(slide.background)
    val elementsHtml = renderSlideElementsHtml(deck, slide, isInteractiveSlideshow = isSlideshow)
    val prevBgCss = prevSlideForPreview?.let { buildBackgroundCss(it.background) }
      ?: "background: linear-gradient(135deg, #1E293B 0%, #0F172A 100%);"
    val prevElementsHtml = prevSlideForPreview?.let { renderSlideElementsHtml(deck, it, isInteractiveSlideshow = false) }
      ?: """<div style="position:absolute;inset:0;display:flex;align-items:center;justify-content:center;color:rgba(255,255,255,0.45);font-size:28px;font-weight:700;">Slide trước</div>"""

    val badgesHtml = if (!isSlideshow && showAnimBadges) {
      buildAnimationBadgesHtml(slide)
    } else ""

    val trJson = StringBuilder().also { slide.transition.appendJsonTo(it) }.toString()
      .replace("</", "<\\/")
    val tlJson = StringBuilder().also { slide.timeline.appendJsonTo(it) }.toString()
      .replace("</", "<\\/")
    val safePrevBg = StringBuilder().also { appendJsonQuoted(it, prevBgCss) }.toString().replace("</", "<\\/")
    val safePrevHtml = StringBuilder().also { appendJsonQuoted(it, prevElementsHtml) }.toString().replace("</", "<\\/")
    val safeCurrBg = StringBuilder().also { appendJsonQuoted(it, bgCss) }.toString().replace("</", "<\\/")
    val safeCurrHtml = StringBuilder().also { appendJsonQuoted(it, elementsHtml) }.toString().replace("</", "<\\/")
    val safeSelectedSpid = StringBuilder().also { appendJsonQuoted(it, selectedSpid.orEmpty()) }.toString()

    val animClass = if (isSlideshow && transitionDirection != 0) {
      when (slide.transitionType) {
        "push" -> if (transitionDirection > 0) "anim-push-next" else "anim-push-prev"
        "wipe" -> "anim-wipe"
        "zoom" -> "anim-zoom"
        "none" -> ""
        else -> "anim-fade"
      }
    } else ""
    val animDur = slide.transitionDurationMs.coerceIn(180, 900)
    val safeStageBg = safeColor(stageBackgroundHex, "#000000")

    return """<!DOCTYPE html>
<html lang="vi">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
<style>
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden;
    background: $safeStageBg;
    touch-action: none;
    user-select: none;
    -webkit-user-select: none;
    font-family: -apple-system, 'Roboto', 'Segoe UI', 'Noto Sans', Arial, sans-serif;
  }
  #viewport {
    position: relative;
    width: 100%;
    height: 100%;
    overflow: hidden;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  #transform-layer {
    transform-origin: center center;
  }
  #slide-canvas {
    position: relative;
    width: ${canvasW}px;
    height: ${canvasH}px;
    overflow: hidden;
    perspective: 1400px;
    $bgCss
    ${if (isSlideshow) "box-shadow: 0 0 0 1px rgba(255,255,255,0.06);" else "box-shadow: 0 10px 30px rgba(15,23,42,0.22); border-radius: 3px;"}
  }
  .preview-layer {
    position: absolute;
    inset: 0;
    width: ${canvasW}px;
    height: ${canvasH}px;
    overflow: hidden;
    transform-style: preserve-3d;
    backface-visibility: hidden;
  }
  #pv-stage-bg { z-index: 0; display: none; pointer-events: none; }
  #pv-prev { z-index: 1; display: none; pointer-events: none; }
  #pv-curr { z-index: 2; }
  #pv-badges { position: absolute; inset: 0; z-index: 4; pointer-events: none; }
  #pv-flash { position: absolute; inset: 0; z-index: 5; background: #FFFFFF; opacity: 0; pointer-events: none; }
  #pv-canvas { position: absolute; inset: 0; width: ${canvasW}px; height: ${canvasH}px; z-index: 6; display: none; pointer-events: none; }
  .el-box {
    position: absolute;
    transform-origin: center center;
  }
  .el-box.el-selected {
    outline: 3px solid #D24726;
    outline-offset: 2px;
    box-shadow: 0 0 0 5px rgba(210, 71, 38, 0.22);
    z-index: 3;
  }
  .anim-order-badge {
    position: absolute;
    min-width: 24px;
    height: 24px;
    padding: 0 6px;
    border-radius: 6px;
    background: #D24726;
    color: #FFFFFF;
    font-size: 13px;
    font-weight: 800;
    display: flex;
    align-items: center;
    justify-content: center;
    box-shadow: 0 2px 6px rgba(15,23,42,0.35);
    border: 1.5px solid #FFFFFF;
    pointer-events: none;
  }
  .shape-svg {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    overflow: visible;
    pointer-events: none;
  }
  .shape-text {
    position: absolute;
    inset: 0;
    display: flex;
    flex-direction: column;
    overflow: hidden;
    word-break: break-word;
    overflow-wrap: break-word;
  }
  .para {
    margin: 0;
    padding: 0;
    line-height: 1.24;
  }
  .pptx-table {
    width: 100%;
    height: 100%;
    border-collapse: collapse;
    table-layout: fixed;
  }
  .pptx-table td {
    overflow: hidden;
    word-break: break-word;
    overflow-wrap: break-word;
  }
  .anim-fade { animation: pptFade ${animDur}ms cubic-bezier(0.22, 1, 0.36, 1) both; }
  .anim-push-next { animation: pptPushNext ${animDur}ms cubic-bezier(0.22, 1, 0.36, 1) both; }
  .anim-push-prev { animation: pptPushPrev ${animDur}ms cubic-bezier(0.22, 1, 0.36, 1) both; }
  .anim-wipe { animation: pptWipe ${animDur}ms ease-out both; }
  .anim-zoom { animation: pptZoom ${animDur}ms cubic-bezier(0.22, 1, 0.36, 1) both; }
  @keyframes pptFade { from { opacity: 0.08; } to { opacity: 1; } }
  @keyframes pptPushNext { from { transform: translateX(18%); opacity: 0.4; } to { transform: translateX(0); opacity: 1; } }
  @keyframes pptPushPrev { from { transform: translateX(-18%); opacity: 0.4; } to { transform: translateX(0); opacity: 1; } }
  @keyframes pptWipe { from { clip-path: inset(0 100% 0 0); } to { clip-path: inset(0 0 0 0); } }
  @keyframes pptZoom { from { transform: scale(0.92); opacity: 0.25; } to { transform: scale(1); opacity: 1; } }
</style>
</head>
<body>
<div id="viewport">
  <div id="transform-layer">
    <div id="slide-canvas" class="$animClass">
      <div id="pv-stage-bg" class="preview-layer"></div>
      <div id="pv-prev" class="preview-layer"></div>
      <div id="pv-curr" class="preview-layer" style="$bgCss">$elementsHtml</div>
      <div id="pv-badges">$badgesHtml</div>
      <div id="pv-flash"></div>
      <canvas id="pv-canvas" width="1" height="1"></canvas>
    </div>
  </div>
</div>
<script>
${PptxTransitionJsEngine.JS_CODE}
${PptxAnimationJsEngine.JS_CODE}
(function() {
  var CANVAS_W = $canvasW;
  var CANVAS_H = $canvasH;
  var IS_SLIDESHOW = ${if (isSlideshow) "true" else "false"};
  var MEDIA_PREFIX = '$LOCAL_MEDIA_PREFIX';
  var CURR_BG = $safeCurrBg;
  var CURR_HTML = $safeCurrHtml;
  var PREV_BG = $safePrevBg;
  var PREV_HTML = $safePrevHtml;
  var CURR_TR = $trJson;
  var CURR_TL = $tlJson;
  var INITIAL_SELECTED_SPID = $safeSelectedSpid;
  var viewport = document.getElementById('viewport');
  var layer = document.getElementById('transform-layer');
  var pvStageBg = document.getElementById('pv-stage-bg');
  var pvPrev = document.getElementById('pv-prev');
  var pvCurr = document.getElementById('pv-curr');
  var pvBadges = document.getElementById('pv-badges');
  var pvFlash = document.getElementById('pv-flash');
  var pvCanvas = document.getElementById('pv-canvas');

  var fitScale = 1.0;
  var userZoom = 1.0;
  var panX = 0;
  var panY = 0;

  function clampPan() {
    if (userZoom <= 1.01) {
      panX = 0;
      panY = 0;
      return;
    }
    var vw = viewport.clientWidth || window.innerWidth;
    var vh = viewport.clientHeight || window.innerHeight;
    var scaledW = CANVAS_W * fitScale * userZoom;
    var scaledH = CANVAS_H * fitScale * userZoom;
    var maxX = Math.max(0, (scaledW - vw) / 2 + 24);
    var maxY = Math.max(0, (scaledH - vh) / 2 + 24);
    if (panX > maxX) panX = maxX;
    if (panX < -maxX) panX = -maxX;
    if (panY > maxY) panY = maxY;
    if (panY < -maxY) panY = -maxY;
  }

  function applyTransform() {
    clampPan();
    var totalScale = fitScale * userZoom;
    layer.style.transform = 'translate(' + panX.toFixed(1) + 'px,' + panY.toFixed(1) + 'px) scale(' + totalScale.toFixed(5) + ')';
  }

  function recomputeFit() {
    var vw = viewport.clientWidth || window.innerWidth || 360;
    var vh = viewport.clientHeight || window.innerHeight || 240;
    var pad = IS_SLIDESHOW ? 0 : 12;
    var availW = Math.max(60, vw - pad);
    var availH = Math.max(60, vh - pad);
    fitScale = Math.min(availW / CANVAS_W, availH / CANVAS_H);
    applyTransform();
  }

  window.resetSlideZoom = function() {
    userZoom = 1.0;
    panX = 0;
    panY = 0;
    applyTransform();
    if (window.AndroidBridge && window.AndroidBridge.onZoomChanged) {
      window.AndroidBridge.onZoomChanged(1.0);
    }
  };

  if (typeof ResizeObserver !== 'undefined') {
    new ResizeObserver(recomputeFit).observe(viewport);
  }
  window.addEventListener('resize', recomputeFit);
  window.addEventListener('orientationchange', function() { setTimeout(recomputeFit, 60); });
  recomputeFit();

  // Touch handling: pinch-to-zoom, pan when zoomed, swipe left/right at 1x, and slideshow tap zones
  var pointers = {};
  var startX = 0, startY = 0, lastX = 0, lastY = 0;
  var moved = false;
  var pinchStartDist = 0;
  var pinchStartZoom = 1.0;
  var lastTapTime = 0;

  function dist(p1, p2) {
    var dx = p1.x - p2.x;
    var dy = p1.y - p2.y;
    return Math.sqrt(dx * dx + dy * dy);
  }

  var startTarget = null;
  viewport.addEventListener('touchstart', function(e) {
    if (e.touches.length === 1) {
      var t = e.touches[0];
      startX = lastX = t.clientX;
      startY = lastY = t.clientY;
      startTarget = e.target;
      moved = false;
    } else if (e.touches.length === 2) {
      moved = true;
      pinchStartDist = dist(
        {x: e.touches[0].clientX, y: e.touches[0].clientY},
        {x: e.touches[1].clientX, y: e.touches[1].clientY}
      );
      pinchStartZoom = userZoom;
    }
  }, { passive: false });

  viewport.addEventListener('touchmove', function(e) {
    if (e.touches.length === 2 && pinchStartDist > 10) {
      e.preventDefault();
      var curDist = dist(
        {x: e.touches[0].clientX, y: e.touches[0].clientY},
        {x: e.touches[1].clientX, y: e.touches[1].clientY}
      );
      userZoom = Math.min(4.0, Math.max(1.0, pinchStartZoom * (curDist / pinchStartDist)));
      applyTransform();
      if (window.AndroidBridge && window.AndroidBridge.onZoomChanged) {
        window.AndroidBridge.onZoomChanged(userZoom);
      }
      moved = true;
    } else if (e.touches.length === 1) {
      var t = e.touches[0];
      var dx = t.clientX - lastX;
      var dy = t.clientY - lastY;
      if (Math.abs(t.clientX - startX) > 10 || Math.abs(t.clientY - startY) > 10) {
        moved = true;
      }
      if (userZoom > 1.03) {
        e.preventDefault();
        panX += dx;
        panY += dy;
        applyTransform();
      }
      lastX = t.clientX;
      lastY = t.clientY;
    }
  }, { passive: false });

  viewport.addEventListener('touchend', function(e) {
    if (e.touches.length > 0) return;
    var totalDx = lastX - startX;
    var totalDy = lastY - startY;

    if (userZoom <= 1.05 && Math.abs(totalDx) > 52 && Math.abs(totalDx) > Math.abs(totalDy) * 1.3) {
      if (window.AndroidBridge) {
        if (totalDx < 0) window.AndroidBridge.onSwipeNext();
        else window.AndroidBridge.onSwipePrev();
      }
      return;
    }

    if (!moved) {
      var now = Date.now();
      if (!IS_SLIDESHOW && (now - lastTapTime) < 280) {
        lastTapTime = 0;
        userZoom = userZoom > 1.15 ? 1.0 : 2.0;
        if (userZoom === 1.0) { panX = 0; panY = 0; }
        applyTransform();
        if (window.AndroidBridge && window.AndroidBridge.onZoomChanged) {
          window.AndroidBridge.onZoomChanged(userZoom);
        }
        return;
      }
      lastTapTime = now;

      if (!IS_SLIDESHOW && startTarget && startTarget.closest) {
        var tappedBox = startTarget.closest('.el-box[data-spid]');
        if (tappedBox && !tappedBox.classList.contains('media-video-box')) {
          var spid = tappedBox.getAttribute('data-spid') || '';
          highlightSelectedSpid(spid);
          if (window.AndroidBridge && window.AndroidBridge.onObjectSelected) {
            window.AndroidBridge.onObjectSelected(spid);
          }
          return;
        }
      }

      if (IS_SLIDESHOW && window.AndroidBridge) {
        var vw = viewport.clientWidth || window.innerWidth || 1;
        var ratio = startX / vw;
        if (ratio < 0.28) window.AndroidBridge.onTapLeft();
        else if (ratio > 0.72) window.AndroidBridge.onTapRight();
        else window.AndroidBridge.onTapCenter();
      }
    }
  }, { passive: true });

  // ===== NORMAL VIEW OBJECT SELECTION & INLINE 60FPS PREVIEW =====
  var pvAnims = [], pvTimers = [], pvRafs = [];
  function highlightSelectedSpid(spid) {
    var all = pvCurr.querySelectorAll('.el-box');
    for (var i = 0; i < all.length; i++) {
      if (spid && all[i].getAttribute('data-spid') === String(spid)) {
        all[i].classList.add('el-selected');
      } else {
        all[i].classList.remove('el-selected');
      }
    }
  }
  window.highlightSelectedSpid = highlightSelectedSpid;
  if (!IS_SLIDESHOW && INITIAL_SELECTED_SPID) {
    highlightSelectedSpid(INITIAL_SELECTED_SPID);
  }

  function stopPreview() {
    for (var i = 0; i < pvTimers.length; i++) clearTimeout(pvTimers[i]);
    pvTimers = [];
    for (var r = 0; r < pvRafs.length; r++) cancelAnimationFrame(pvRafs[r]);
    pvRafs = [];
    for (var a = 0; a < pvAnims.length; a++) {
      try { pvAnims[a].cancel(); } catch (e) {}
    }
    pvAnims = [];
    if (window.PptxTransitionEngine) window.PptxTransitionEngine.cleanup(pvCanvas);
    pvPrev.style.display = 'none';
    pvStageBg.style.display = 'none';
    pvCurr.setAttribute('style', CURR_BG);
    pvCurr.innerHTML = CURR_HTML;
    pvBadges.style.display = '';
    if (!IS_SLIDESHOW && INITIAL_SELECTED_SPID) highlightSelectedSpid(INITIAL_SELECTED_SPID);
  }

  var pvDeps = {
    CANVAS_W: CANVAS_W,
    CANVAS_H: CANVAS_H,
    safeAnimate: function(el, kf, opts, onFinish) {
      if (!el || !el.animate) { if (onFinish) onFinish(); return null; }
      try {
        var an = el.animate(kf, opts);
        pvAnims.push(an);
        an.onfinish = function() { if (onFinish) onFinish(); };
        return an;
      } catch (e) { if (onFinish) onFinish(); return null; }
    },
    registerRaf: function(id) { pvRafs.push(id); },
    playSoundFile: function(fn) {
      try { var au = new Audio(MEDIA_PREFIX + fn); var pr = au.play(); if (pr && pr.catch) pr.catch(function(){}); } catch (e) {}
    }
  };

  window.previewCurrentTransition = function() {
    stopPreview();
    if (!window.PptxTransitionEngine) return;
    pvBadges.style.display = 'none';
    pvPrev.setAttribute('style', PREV_BG);
    pvPrev.innerHTML = PREV_HTML;
    pvCurr.setAttribute('style', CURR_BG);
    pvCurr.innerHTML = CURR_HTML;
    window.PptxTransitionEngine.play(
      pvStageBg, pvPrev, pvCurr, pvCanvas, pvFlash,
      CURR_TR, false, pvDeps, function() {
        pvBadges.style.display = '';
        if (INITIAL_SELECTED_SPID) highlightSelectedSpid(INITIAL_SELECTED_SPID);
      }
    );
  };

  window.previewCurrentAnimations = function() {
    stopPreview();
    if (!window.PptxAnimationEngine) return;
    pvBadges.style.display = 'none';
    pvCurr.setAttribute('style', CURR_BG);
    pvCurr.innerHTML = CURR_HTML;
    var tl = CURR_TL || { auto: [], steps: [] };
    var allGroups = [];
    if (tl.auto && tl.auto.length > 0) allGroups.push(tl.auto);
    var st = tl.steps || [];
    for (var i = 0; i < st.length; i++) {
      if (st[i] && st[i].length > 0) allGroups.push(st[i]);
    }
    if (allGroups.length === 0) {
      pvBadges.style.display = '';
      return;
    }
    // Pre-hide entrance targets
    var seen = {};
    for (var g = 0; g < allGroups.length; g++) {
      for (var k = 0; k < allGroups[g].length; k++) {
        var fx = allGroups[g][k];
        var key = fx.spid + '|' + (fx.paraStart != null ? fx.paraStart : '*');
        if (!seen[key]) {
          seen[key] = fx;
          if (fx.cls === 'entr') {
            var tg = window.PptxAnimationEngine.resolveTargets(pvCurr, fx);
            for (var j = 0; j < tg.length; j++) {
              tg[j].style.visibility = 'hidden';
              tg[j].style.opacity = '0';
            }
          }
        }
      }
    }
    var pvState = { pendingHideOnNextClick: [] };
    function playGroup(idx) {
      if (idx >= allGroups.length) {
        pvTimers.push(setTimeout(stopPreview, 900));
        return;
      }
      var list = allGroups[idx];
      var rem = list.length;
      var next = function() {
        rem--;
        if (rem <= 0) {
          pvTimers.push(setTimeout(function() { playGroup(idx + 1); }, 220));
        }
      };
      for (var m = 0; m < list.length; m++) {
        (function(eff) {
          var d = Math.max(0, eff.delay || 0);
          var fire = function() {
            window.PptxAnimationEngine.playSingleEffect(pvCurr, eff, false, pvDeps, pvState, next);
          };
          if (d > 0) pvTimers.push(setTimeout(fire, d)); else fire();
        })(list[m]);
      }
    }
    playGroup(0);
  };
})();
</script>
</body>
</html>"""
  }

  private fun buildAnimationBadgesHtml(slide: PptxSlidePage): String {
    val flat = slide.timeline.flattenedMainEffects()
    if (flat.isEmpty()) return ""
    val orderBySpid = LinkedHashMap<String, MutableList<Int>>()
    var stepCounter = 0
    flat.forEach { fx ->
      if (fx.triggerType == "click" || stepCounter == 0) {
        stepCounter += 1
      }
      orderBySpid.getOrPut(fx.spid) { mutableListOf() }.add(stepCounter)
    }
    val sb = StringBuilder()
    for (el in slide.elements) {
      val nums = orderBySpid[el.spid] ?: continue
      val left = (EmuMetrics.emuToPx(el.xEmu) - 8.0).coerceAtLeast(2.0)
      val top = (EmuMetrics.emuToPx(el.yEmu) - 8.0).coerceAtLeast(2.0)
      val label = nums.distinct().take(3).joinToString(",")
      sb.append("""<div class="anim-order-badge" style="left:${fmt(left)}px; top:${fmt(top)}px;">$label</div>""")
    }
    return sb.toString()
  }

  internal fun buildBackgroundCss(bg: PptxBackground): String = when (bg) {
    is PptxBackground.Solid -> "background-color: ${safeColor(bg.hexColor, "#FFFFFF")};"
    is PptxBackground.Gradient -> {
      val stopsCss = bg.stops.joinToString(", ") { stop ->
        "${rgbaCss(stop.hexColor, stop.alpha)} ${fmt(stop.positionPercent)}%"
      }
      "background: linear-gradient(${fmt(bg.angleDeg)}deg, $stopsCss);"
    }
    is PptxBackground.Image -> {
      val url = "$LOCAL_MEDIA_PREFIX${escapeAttr(bg.mediaFileName)}"
      "background-color: ${safeColor(bg.fallbackHex, "#FFFFFF")}; background-image: url('$url'); background-size: cover; background-position: center;"
    }
  }

  private fun buildElementIdentityAttrs(el: PptxElement): String = buildString {
    if (el.spid.isNotBlank()) append(""" data-spid="${escapeAttr(el.spid)}"""")
    if (el.name.isNotBlank()) {
      val escName = escapeAttr(el.name)
      append(""" data-spname="$escName" data-name="$escName"""")
    }
    if (el.rotationDeg != 0f) append(""" data-base-rot="${fmt(el.rotationDeg)}"""")
    if (el.flipH) append(""" data-flip-h="1"""")
    if (el.flipV) append(""" data-flip-v="1"""")
    el.hyperlink?.let { hl ->
      append(""" data-hlink="${escapeAttr(hl.toDataAttrValue())}"""")
    }
  }

  private fun renderShapeHtml(el: PptxShapeElement, slideNumber: Int): String {
    val left = EmuMetrics.emuToPx(el.xEmu)
    val top = EmuMetrics.emuToPx(el.yEmu)
    val w = EmuMetrics.emuToPx(el.cxEmu).coerceAtLeast(2.0)
    val h = EmuMetrics.emuToPx(el.cyEmu).coerceAtLeast(2.0)

    val boxTransform = buildTransformCss(el.rotationDeg, el.flipH, el.flipV)
    val shadowCss = if (el.hasShadow) "filter: drop-shadow(0px 4px 6px rgba(15,23,42,0.28));" else ""
    val idAttrs = buildElementIdentityAttrs(el)

    if (el.chartData != null) {
      val chartSvg = PptxDesignCatalog.buildChartSvg(el.chartData, w, h)
      return """<div class="el-box"$idAttrs style="left:${fmt(left)}px; top:${fmt(top)}px; width:${fmt(w)}px; height:${fmt(h)}px; $boxTransform $shadowCss">$chartSvg</div>"""
    }

    val hasVisualShape = el.fill !is PptxFill.None || (el.strokeColorHex != null && el.strokeWidthPt > 0f) || el.isConnector

    val svgPart = if (hasVisualShape) buildShapeSvg(el, w, h, slideNumber) else ""
    val textPart = if (el.paragraphs.any { p -> p.runs.any { it.text.isNotEmpty() } }) {
      val justify = when (el.verticalAlign) {
        "middle" -> "center"
        "bottom" -> "flex-end"
        else -> "flex-start"
      }
      val padT = EmuMetrics.ptToPx(el.insets.topPt)
      val padR = EmuMetrics.ptToPx(el.insets.rightPt)
      val padB = EmuMetrics.ptToPx(el.insets.bottomPt)
      val padL = EmuMetrics.ptToPx(el.insets.leftPt)
      val textFlip = buildTransformCss(0f, el.flipH, el.flipV)
      val wrapStyle = if (el.wordWrap) "" else "white-space: nowrap;"
      """<div class="shape-text" style="justify-content:$justify; padding:${fmt(padT)}px ${fmt(padR)}px ${fmt(padB)}px ${fmt(padL)}px; $textFlip $wrapStyle">${renderParagraphsHtml(el.paragraphs, includeParaIndex = true)}</div>"""
    } else ""

    return """<div class="el-box"$idAttrs style="left:${fmt(left)}px; top:${fmt(top)}px; width:${fmt(w)}px; height:${fmt(h)}px; $boxTransform $shadowCss">$svgPart$textPart</div>"""
  }

  private fun buildShapeSvg(el: PptxShapeElement, w: Double, h: Double, slideNumber: Int): String {
    val uid = "s${slideNumber}_${el.spid}_${(el.xEmu xor el.yEmu xor el.cxEmu).toString().replace("-", "n")}"
    val defs = StringBuilder()
    val fillAttr = when (val f = el.fill) {
      PptxFill.None -> "none"
      is PptxFill.Solid -> rgbaCss(f.hexColor, f.alpha)
      is PptxFill.Gradient -> {
        val rad = Math.toRadians(f.angleDeg.toDouble() - 90.0)
        val x1 = (50.0 - 50.0 * kotlin.math.cos(rad)).coerceIn(0.0, 100.0)
        val y1 = (50.0 - 50.0 * kotlin.math.sin(rad)).coerceIn(0.0, 100.0)
        val x2 = (50.0 + 50.0 * kotlin.math.cos(rad)).coerceIn(0.0, 100.0)
        val y2 = (50.0 + 50.0 * kotlin.math.sin(rad)).coerceIn(0.0, 100.0)
        defs.append("""<linearGradient id="g$uid" x1="${fmt(x1)}%" y1="${fmt(y1)}%" x2="${fmt(x2)}%" y2="${fmt(y2)}%">""")
        f.stops.forEach { st ->
          defs.append("""<stop offset="${fmt(st.positionPercent)}%" stop-color="${safeColor(st.hexColor, "#FFFFFF")}" stop-opacity="${fmt(st.alpha)}"/>""")
        }
        defs.append("</linearGradient>")
        "url(#g$uid)"
      }
      is PptxFill.Image -> {
        val imgUrl = "$LOCAL_MEDIA_PREFIX${escapeAttr(f.mediaFileName)}"
        defs.append("""<pattern id="p$uid" patternUnits="objectBoundingBox" width="1" height="1"><image href="$imgUrl" width="${fmt(w)}" height="${fmt(h)}" preserveAspectRatio="xMidYMid slice"/></pattern>""")
        "url(#p$uid)"
      }
    }

    val strokePx = if (el.strokeColorHex != null && el.strokeWidthPt > 0f) {
      EmuMetrics.ptToPx(el.strokeWidthPt).coerceIn(0.8, 18.0)
    } else 0.0
    val strokeAttr = if (strokePx > 0.0 && el.strokeColorHex != null) {
      rgbaCss(el.strokeColorHex, el.strokeAlpha)
    } else "none"
    val dashAttr = when (el.strokeDash) {
      "dash", "lgDash" -> """stroke-dasharray="${fmt(strokePx * 4)} ${fmt(strokePx * 2.5)}""""
      "sysDot", "dot" -> """stroke-dasharray="${fmt(strokePx * 1.4)} ${fmt(strokePx * 2)}""""
      "dashDot" -> """stroke-dasharray="${fmt(strokePx * 4)} ${fmt(strokePx * 2)} ${fmt(strokePx * 1.2)} ${fmt(strokePx * 2)}""""
      else -> ""
    }

    val markerAttrs = StringBuilder()
    if (el.isConnector || el.presetGeom == "line" || el.presetGeom.contains("Connector", true)) {
      if (el.tailArrow && strokeAttr != "none") {
        defs.append("""<marker id="me$uid" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse"><path d="M 0 1 L 10 5 L 0 9 z" fill="$strokeAttr"/></marker>""")
        markerAttrs.append(""" marker-end="url(#me$uid)"""")
      }
      if (el.headArrow && strokeAttr != "none") {
        defs.append("""<marker id="ms$uid" viewBox="0 0 10 10" refX="2" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse"><path d="M 10 1 L 0 5 L 10 9 z" fill="$strokeAttr"/></marker>""")
        markerAttrs.append(""" marker-start="url(#ms$uid)"""")
      }
    }

    val shapeTag = when (el.presetGeom) {
      "line", "straightConnector1", "bentConnector2", "bentConnector3", "curvedConnector3" -> {
        val y1 = if (h <= 4.0) h / 2.0 else 0.0
        val y2 = if (h <= 4.0) h / 2.0 else h
        val x1 = if (w <= 4.0) w / 2.0 else 0.0
        val x2 = if (w <= 4.0) w / 2.0 else w
        """<line x1="${fmt(x1)}" y1="${fmt(y1)}" x2="${fmt(x2)}" y2="${fmt(y2)}" stroke="$strokeAttr" stroke-width="${fmt(strokePx.coerceAtLeast(1.5))}" $dashAttr$markerAttrs/>"""
      }
      "ellipse", "oval" -> {
        """<ellipse cx="${fmt(w / 2)}" cy="${fmt(h / 2)}" rx="${fmt(w / 2)}" ry="${fmt(h / 2)}" fill="$fillAttr" stroke="$strokeAttr" stroke-width="${fmt(strokePx)}" $dashAttr/>"""
      }
      "roundRect", "snip1Rect", "round1Rect", "round2SameRect" -> {
        val r = (minOf(w, h) * (el.cornerRadiusRatio ?: 0.16f)).coerceIn(0.0, minOf(w, h) / 2.0)
        """<rect x="0" y="0" width="${fmt(w)}" height="${fmt(h)}" rx="${fmt(r)}" ry="${fmt(r)}" fill="$fillAttr" stroke="$strokeAttr" stroke-width="${fmt(strokePx)}" $dashAttr/>"""
      }
      "triangle" -> polygonSvg(listOf(w * 0.5 to 0.0, w to h, 0.0 to h), fillAttr, strokeAttr, strokePx, dashAttr)
      "rtTriangle" -> polygonSvg(listOf(0.0 to 0.0, w to h, 0.0 to h), fillAttr, strokeAttr, strokePx, dashAttr)
      "diamond" -> polygonSvg(listOf(w * 0.5 to 0.0, w to h * 0.5, w * 0.5 to h, 0.0 to h * 0.5), fillAttr, strokeAttr, strokePx, dashAttr)
      "pentagon", "homePlate" -> polygonSvg(
        listOf(0.0 to 0.0, w * 0.78 to 0.0, w to h * 0.5, w * 0.78 to h, 0.0 to h),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "chevron" -> polygonSvg(
        listOf(0.0 to 0.0, w * 0.76 to 0.0, w to h * 0.5, w * 0.76 to h, 0.0 to h, w * 0.24 to h * 0.5),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "hexagon" -> polygonSvg(
        listOf(w * 0.22 to 0.0, w * 0.78 to 0.0, w to h * 0.5, w * 0.78 to h, w * 0.22 to h, 0.0 to h * 0.5),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "parallelogram" -> polygonSvg(
        listOf(w * 0.2 to 0.0, w to 0.0, w * 0.8 to h, 0.0 to h),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "trapezoid" -> polygonSvg(
        listOf(w * 0.18 to 0.0, w * 0.82 to 0.0, w to h, 0.0 to h),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "rightArrow" -> polygonSvg(
        listOf(0.0 to h * 0.25, w * 0.64 to h * 0.25, w * 0.64 to 0.0, w to h * 0.5, w * 0.64 to h, w * 0.64 to h * 0.75, 0.0 to h * 0.75),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "leftArrow" -> polygonSvg(
        listOf(w to h * 0.25, w * 0.36 to h * 0.25, w * 0.36 to 0.0, 0.0 to h * 0.5, w * 0.36 to h, w * 0.36 to h * 0.75, w to h * 0.75),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "upArrow" -> polygonSvg(
        listOf(w * 0.5 to 0.0, w to h * 0.36, w * 0.75 to h * 0.36, w * 0.75 to h, w * 0.25 to h, w * 0.25 to h * 0.36, 0.0 to h * 0.36),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "downArrow" -> polygonSvg(
        listOf(w * 0.25 to 0.0, w * 0.75 to 0.0, w * 0.75 to h * 0.64, w to h * 0.64, w * 0.5 to h, 0.0 to h * 0.64, w * 0.25 to h * 0.64),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "star5" -> {
        val pts = (0 until 10).map { i ->
          val rRatio = if (i % 2 == 0) 0.5 else 0.21
          val angle = Math.toRadians(i * 36.0 - 90.0)
          (w * 0.5 + w * rRatio * kotlin.math.cos(angle)) to (h * 0.5 + h * rRatio * kotlin.math.sin(angle))
        }
        polygonSvg(pts, fillAttr, strokeAttr, strokePx, dashAttr)
      }
      "plus" -> polygonSvg(
        listOf(
          w * 0.33 to 0.0, w * 0.67 to 0.0, w * 0.67 to h * 0.33, w to h * 0.33,
          w to h * 0.67, w * 0.67 to h * 0.67, w * 0.67 to h, w * 0.33 to h,
          w * 0.33 to h * 0.67, 0.0 to h * 0.67, 0.0 to h * 0.33, w * 0.33 to h * 0.33
        ),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      "wedgeRectCallout", "wedgeRoundRectCallout" -> polygonSvg(
        listOf(
          0.0 to 0.0, w to 0.0, w to h * 0.78, w * 0.42 to h * 0.78,
          w * 0.22 to h, w * 0.26 to h * 0.78, 0.0 to h * 0.78
        ),
        fillAttr, strokeAttr, strokePx, dashAttr
      )
      else -> """<rect x="0" y="0" width="${fmt(w)}" height="${fmt(h)}" fill="$fillAttr" stroke="$strokeAttr" stroke-width="${fmt(strokePx)}" $dashAttr/>"""
    }

    val defsTag = if (defs.isNotEmpty()) "<defs>$defs</defs>" else ""
    return """<svg class="shape-svg" viewBox="0 0 ${fmt(w)} ${fmt(h)}" preserveAspectRatio="none">$defsTag$shapeTag</svg>"""
  }

  private fun polygonSvg(
    points: List<Pair<Double, Double>>,
    fill: String,
    stroke: String,
    strokePx: Double,
    dashAttr: String,
  ): String {
    val pts = points.joinToString(" ") { "${fmt(it.first)},${fmt(it.second)}" }
    return """<polygon points="$pts" fill="$fill" stroke="$stroke" stroke-width="${fmt(strokePx)}" $dashAttr/>"""
  }

  private fun renderImageHtml(el: PptxImageElement, isInteractiveSlideshow: Boolean): String {
    val left = EmuMetrics.emuToPx(el.xEmu)
    val top = EmuMetrics.emuToPx(el.yEmu)
    val w = EmuMetrics.emuToPx(el.cxEmu).coerceAtLeast(2.0)
    val h = EmuMetrics.emuToPx(el.cyEmu).coerceAtLeast(2.0)
    val transform = buildTransformCss(el.rotationDeg, el.flipH, el.flipV)
    val borderRadius = when (el.presetGeom) {
      "ellipse", "oval" -> "border-radius: 50%;"
      "roundRect" -> "border-radius: 12px;"
      else -> ""
    }
    val borderCss = if (el.strokeColorHex != null && el.strokeWidthPt > 0f) {
      "border: ${fmt(EmuMetrics.ptToPx(el.strokeWidthPt))}px solid ${safeColor(el.strokeColorHex, "#CBD5E1")};"
    } else ""

    val idAttrs = buildElementIdentityAttrs(el)
    val posterUrl = if (el.mediaFileName.isNotBlank()) "$LOCAL_MEDIA_PREFIX${escapeAttr(el.mediaFileName)}" else ""

    // Embedded Video element (tapping launches hardware-accelerated native VideoView/MediaPlayer overlay)
    if (el.mediaKind == "video" && !el.mediaSourceFileName.isNullOrBlank()) {
      val videoUrl = "$LOCAL_MEDIA_PREFIX${escapeAttr(el.mediaSourceFileName)}"
      val safeFileArg = escapeAttr(el.mediaSourceFileName).replace("'", "")
      val posterAttr = if (posterUrl.isNotEmpty()) """ poster="$posterUrl"""" else ""
      val controlsAttr = if (isInteractiveSlideshow) "" else ""
      val nativeClickJs = "event.stopPropagation();if(window.AndroidBridge&&window.AndroidBridge.onPlayEmbeddedVideo){window.AndroidBridge.onPlayEmbeddedVideo('$safeFileArg',${el.loop},${el.mute});}"
      val badge = """<div class="media-badge media-play-btn" data-media-toggle="${escapeAttr(el.spid)}" onclick="$nativeClickJs" style="position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);background:rgba(15,23,42,0.82);color:#fff;border:2px solid rgba(255,255,255,0.75);border-radius:999px;padding:10px 18px;font-size:15px;font-weight:700;display:flex;align-items:center;gap:6px;pointer-events:auto;cursor:pointer;">&#9654; Phát Video</div>"""
      return """<div class="el-box media-box media-video-box"$idAttrs data-media-kind="video" data-video-file="$safeFileArg" data-video-loop="${if (el.loop) "1" else "0"}" data-video-mute="${if (el.mute) "1" else "0"}" onclick="$nativeClickJs" style="left:${fmt(left)}px; top:${fmt(top)}px; width:${fmt(w)}px; height:${fmt(h)}px; overflow:hidden; background:#000; cursor:pointer; $borderRadius $borderCss $transform"><video class="pptx-media-video" data-media-spid="${escapeAttr(el.spid)}" src="$videoUrl"$posterAttr playsinline preload="metadata"$controlsAttr style="width:100%;height:100%;object-fit:contain;display:block;pointer-events:none;"></video>$badge</div>"""
    }

    // Embedded Audio element
    if (el.mediaKind == "audio" && !el.mediaSourceFileName.isNullOrBlank()) {
      val audioUrl = "$LOCAL_MEDIA_PREFIX${escapeAttr(el.mediaSourceFileName)}"
      val visual = if (posterUrl.isNotEmpty()) {
        """<img src="$posterUrl" alt="Audio" decoding="async" style="width:100%;height:100%;object-fit:contain;display:block;"/>"""
      } else {
        """<div style="width:100%;height:100%;display:flex;align-items:center;justify-content:center;background:rgba(15,23,42,0.82);border-radius:12px;color:#FFFFFF;"><svg viewBox="0 0 24 24" width="60%" height="60%" fill="currentColor"><path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z"/></svg></div>"""
      }
      return """<div class="el-box media-box media-audio-box"$idAttrs data-media-kind="audio" data-media-toggle="${escapeAttr(el.spid)}" style="left:${fmt(left)}px; top:${fmt(top)}px; width:${fmt(w)}px; height:${fmt(h)}px; overflow:hidden; cursor:pointer; $borderRadius $borderCss $transform">$visual<audio class="pptx-media-audio" data-media-spid="${escapeAttr(el.spid)}" src="$audioUrl" preload="metadata"></audio></div>"""
    }

    val hasCrop = el.cropLeftPct > 0.5f || el.cropTopPct > 0.5f || el.cropRightPct > 0.5f || el.cropBottomPct > 0.5f
    val imgStyle = if (hasCrop) {
      val visW = (100f - el.cropLeftPct - el.cropRightPct).coerceAtLeast(10f)
      val visH = (100f - el.cropTopPct - el.cropBottomPct).coerceAtLeast(10f)
      val scaleW = (100f / visW) * 100f
      val scaleH = (100f / visH) * 100f
      val shiftX = -(el.cropLeftPct / visW) * 100f
      val shiftY = -(el.cropTopPct / visH) * 100f
      "position:absolute; width:${fmt(scaleW)}%; height:${fmt(scaleH)}%; left:${fmt(shiftX)}%; top:${fmt(shiftY)}%; display:block;"
    } else {
      "width:100%; height:100%; object-fit:fill; display:block;"
    }

    return """<div class="el-box"$idAttrs style="left:${fmt(left)}px; top:${fmt(top)}px; width:${fmt(w)}px; height:${fmt(h)}px; overflow:hidden; $borderRadius $borderCss $transform"><img src="$posterUrl" alt="" decoding="async" style="$imgStyle"/></div>"""
  }

  private fun renderTableHtml(el: PptxTableElement, theme: PptxThemePalette): String {
    val left = EmuMetrics.emuToPx(el.xEmu)
    val top = EmuMetrics.emuToPx(el.yEmu)
    val w = EmuMetrics.emuToPx(el.cxEmu).coerceAtLeast(10.0)
    val h = EmuMetrics.emuToPx(el.cyEmu).coerceAtLeast(10.0)
    val transform = buildTransformCss(el.rotationDeg, el.flipH, el.flipV)

    val totalColEmu = el.colWidthsEmu.sum().coerceAtLeast(1L)
    val colGroup = if (el.colWidthsEmu.isNotEmpty()) {
      buildString {
        append("<colgroup>")
        el.colWidthsEmu.forEach { cw ->
          val pct = (cw.toDouble() / totalColEmu.toDouble()) * 100.0
          append("""<col style="width:${fmt(pct)}%"/>""")
        }
        append("</colgroup>")
      }
    } else ""

    val accent1 = theme.resolveSchemeColor("accent1")
    val defaultBorder = "1px solid #CBD5E1"
    val rowsHtml = buildString {
      el.rows.forEachIndexed { rIdx, row ->
        val rowHeightPx = EmuMetrics.emuToPx(row.heightEmu).coerceAtLeast(16.0)
        append("""<tr style="height:${fmt(rowHeightPx)}px;">""")
        row.cells.forEach { cell ->
          if (cell.hMerge || cell.vMerge) return@forEach
          val bgCss = when {
            cell.fillHex != null -> "background:${rgbaCss(cell.fillHex, cell.fillAlpha)};"
            rIdx == 0 && el.firstRowAccent -> "background:${rgbaCss(accent1, 0.18f)};"
            el.bandRows && rIdx % 2 == 1 -> "background:rgba(148,163,184,0.09);"
            else -> "background:#FFFFFF;"
          }
          val bTop = cellBorderCss(cell.borderTop) ?: defaultBorder
          val bRight = cellBorderCss(cell.borderRight) ?: defaultBorder
          val bBottom = cellBorderCss(cell.borderBottom) ?: defaultBorder
          val bLeft = cellBorderCss(cell.borderLeft) ?: defaultBorder
          val padT = EmuMetrics.ptToPx(cell.insets.topPt)
          val padR = EmuMetrics.ptToPx(cell.insets.rightPt)
          val padB = EmuMetrics.ptToPx(cell.insets.bottomPt)
          val padL = EmuMetrics.ptToPx(cell.insets.leftPt)
          val colspanAttr = if (cell.gridSpan > 1) """ colspan="${cell.gridSpan}"""" else ""
          val rowspanAttr = if (cell.rowSpan > 1) """ rowspan="${cell.rowSpan}"""" else ""
          append(
            """<td$colspanAttr$rowspanAttr style="$bgCss border-top:$bTop; border-right:$bRight; border-bottom:$bBottom; border-left:$bLeft; vertical-align:${cell.verticalAlign}; padding:${fmt(padT)}px ${fmt(padR)}px ${fmt(padB)}px ${fmt(padL)}px;">${renderParagraphsHtml(cell.paragraphs, includeParaIndex = false)}</td>"""
          )
        }
        append("</tr>")
      }
    }

    val idAttrs = buildElementIdentityAttrs(el)
    return """<div class="el-box"$idAttrs style="left:${fmt(left)}px; top:${fmt(top)}px; width:${fmt(w)}px; height:${fmt(h)}px; $transform"><table class="pptx-table">$colGroup<tbody>$rowsHtml</tbody></table></div>"""
  }

  private fun cellBorderCss(border: PptxCellBorder?): String? {
    if (border == null) return null
    val style = when (border.dash) {
      "dash", "lgDash" -> "dashed"
      "dot", "sysDot" -> "dotted"
      else -> "solid"
    }
    return "${fmt(EmuMetrics.ptToPx(border.widthPt).coerceIn(0.8, 5.0))}px $style ${safeColor(border.colorHex, "#94A3B8")}"
  }

  private fun renderParagraphsHtml(paragraphs: List<PptxParagraph>, includeParaIndex: Boolean = true): String {
    val sb = StringBuilder()
    val autoCounters = HashMap<Int, Int>()
    paragraphs.forEachIndexed { pIdx, p ->
      val padLeftPx = EmuMetrics.ptToPx(p.marginLeftPt.coerceAtLeast(p.level * 14f))
      val spcBefPx = EmuMetrics.ptToPx(p.spaceBeforePt)
      val spcAftPx = EmuMetrics.ptToPx(p.spaceAfterPt)
      val lineHeightCss = p.lineSpacingPercent?.let { "line-height:${fmt(it / 100f * 1.15f)};" }.orEmpty()

      val prefix = when {
        p.autoNumType != null -> {
          val cur = autoCounters[p.level]?.plus(1) ?: p.autoNumStartAt
          autoCounters[p.level] = cur
          formatAutoNum(p.autoNumType, cur) + " "
        }
        p.bulletChar != null -> "${escapeHtml(p.bulletChar)} "
        else -> {
          autoCounters.remove(p.level)
          ""
        }
      }

      val idxAttr = if (includeParaIndex) """ data-para-idx="$pIdx"""" else ""
      sb.append("""<p class="para"$idxAttr style="text-align:${p.alignment}; padding-left:${fmt(padLeftPx)}px; margin-top:${fmt(spcBefPx)}px; margin-bottom:${fmt(spcAftPx)}px; $lineHeightCss">""")
      if (p.runs.isEmpty()) {
        sb.append("&nbsp;")
      } else {
        if (prefix.isNotEmpty()) {
          val first = p.runs.first()
          val szPx = EmuMetrics.ptToPx(first.fontSizePt)
          sb.append("""<span style="font-size:${fmt(szPx)}px; color:${rgbaCss(first.colorHex, first.colorAlpha)}; font-weight:${if (first.isBold) "700" else "400"};">$prefix</span>""")
        }
        for (run in p.runs) {
          if (run.isLineBreak) {
            sb.append("<br/>")
            continue
          }
          val szPx = EmuMetrics.ptToPx(run.fontSizePt)
          val weight = if (run.isBold) "700" else "400"
          val style = if (run.isItalic) "italic" else "normal"
          val deco = when {
            run.isUnderline && run.isStrike -> "underline line-through"
            run.isUnderline || run.hyperlink != null -> "underline"
            run.isStrike -> "line-through"
            else -> "none"
          }
          val fontCss = run.fontFamily?.takeIf { it.isNotBlank() }?.let {
            "font-family:'${escapeAttr(it)}', 'Noto Sans Khmer', -apple-system, Roboto, sans-serif;"
          }.orEmpty()
          val highlightCss = run.highlightColorHex?.takeIf { it.isNotBlank() }?.let {
            "background-color:${safeColor(it, "#FEF08A")}; padding:0 2px; border-radius:2px;"
          }.orEmpty()
          val textShadowCss = if (run.hasShadow) "text-shadow: 1px 2px 3px rgba(15,23,42,0.42);" else ""
          val hlAttr = run.hyperlink?.let { """ class="hlink-run" data-hlink="${escapeAttr(it.toDataAttrValue())}"""" }.orEmpty()
          sb.append(
            """<span$hlAttr style="font-size:${fmt(szPx)}px; font-weight:$weight; font-style:$style; text-decoration:$deco; color:${rgbaCss(run.colorHex, run.colorAlpha)}; $fontCss $highlightCss $textShadowCss">${escapeHtml(run.text)}</span>"""
          )
        }
      }
      sb.append("</p>")
    }
    return sb.toString()
  }

  private fun formatAutoNum(type: String, number: Int): String = when {
    type.startsWith("alphaLc") -> "${('a'.code + ((number - 1) % 26)).toChar()}."
    type.startsWith("alphaUc") -> "${('A'.code + ((number - 1) % 26)).toChar()}."
    type.startsWith("roman") -> "${toRoman(number)}."
    type.contains("ParenR") -> "$number)"
    else -> "$number."
  }

  private fun toRoman(n: Int): String {
    if (n <= 0 || n > 50) return n.toString()
    val vals = intArrayOf(50, 40, 10, 9, 5, 4, 1)
    val syms = arrayOf("L", "XL", "X", "IX", "V", "IV", "I")
    var rem = n
    val sb = StringBuilder()
    for (i in vals.indices) {
      while (rem >= vals[i]) {
        sb.append(syms[i])
        rem -= vals[i]
      }
    }
    return sb.toString()
  }

  private fun buildTransformCss(rotDeg: Float, flipH: Boolean, flipV: Boolean): String {
    val ops = mutableListOf<String>()
    if (kotlin.math.abs(rotDeg) > 0.1f) ops.add("rotate(${fmt(rotDeg)}deg)")
    if (flipH) ops.add("scaleX(-1)")
    if (flipV) ops.add("scaleY(-1)")
    return if (ops.isEmpty()) "" else "transform: ${ops.joinToString(" ")};"
  }

  private fun rgbaCss(hex: String, alpha: Float): String {
    val clean = safeColor(hex, "#1F2937").removePrefix("#")
    val r = clean.substring(0, 2).toInt(16)
    val g = clean.substring(2, 4).toInt(16)
    val b = clean.substring(4, 6).toInt(16)
    return if (alpha >= 0.995f) "#$clean" else "rgba($r,$g,$b,${fmt(alpha.coerceIn(0f, 1f))})"
  }

  private fun safeColor(hex: String, fallback: String): String {
    val cleaned = hex.trim()
    return if (Regex("^#[0-9A-Fa-f]{6}$").matches(cleaned)) cleaned else fallback
  }

  private fun escapeHtml(raw: String): String = buildString(raw.length + 16) {
    for (ch in raw) {
      when (ch) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&#39;")
        '\n' -> append("<br/>")
        else -> append(ch)
      }
    }
  }

  private fun escapeAttr(raw: String): String =
    raw.replace("&", "&amp;").replace("'", "&#39;").replace("\"", "&quot;").replace("<", "").replace(">", "")

  private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)
  private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
}
