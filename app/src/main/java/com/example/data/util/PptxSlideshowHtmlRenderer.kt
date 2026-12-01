package com.example.data.util

/**
 * 100% offline 60fps HTML5 + CSS3 + Web Animations API Slide Show engine for Edu Office PowerPoint.
 * - Zero CDN, zero external libraries.
 * - Double-buffered #slide-prev / #slide-curr layers with exact aspect-ratio fitScale.
 * - Full OOXML Slide Transitions (including 3D Cube/Doors/Box and FLIP Morph),
 *   Timeline State Machine (mainSeq click/with/after, paragraph-by-paragraph reveal, fast-forward,
 *   accurate back-revert, interactiveSeq Triggers, Motion Paths via RAF Bezier interpolation,
 *   Hyperlinks, embedded Audio/Video, Auto-Advance advTm, and deterministic teardown cleanup).
 */
object PptxSlideshowHtmlRenderer {
  const val LOCAL_SLIDESHOW_URL = "${PptxHtmlRenderer.LOCAL_BASE_URL}slideshow.html"

  fun renderSlideshowDocument(
    deck: PptxDeckDocument,
    startSlideIndex: Int = 0,
  ): String {
    val canvasW = deck.canvasWidthPx
    val canvasH = deck.canvasHeightPx
    val safeStart = startSlideIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))

    val jsonBuilder = StringBuilder(deck.slides.size * 2048 + 256)
    jsonBuilder.append('[')
    deck.slides.forEachIndexed { idx, slide ->
      if (idx > 0) jsonBuilder.append(',')
      jsonBuilder.append("{\"index\":").append(idx)
      jsonBuilder.append(",\"bgStyle\":")
      appendJsonQuoted(jsonBuilder, PptxHtmlRenderer.buildBackgroundCss(slide.background))
      jsonBuilder.append(",\"html\":")
      appendJsonQuoted(
        jsonBuilder,
        PptxHtmlRenderer.renderSlideElementsHtml(deck, slide, isInteractiveSlideshow = true),
      )
      jsonBuilder.append(",\"transition\":")
      slide.transition.appendJsonTo(jsonBuilder)
      jsonBuilder.append(",\"timeline\":")
      slide.timeline.appendJsonTo(jsonBuilder)
      jsonBuilder.append('}')
    }
    jsonBuilder.append(']')

    // Escape </script> defensively so slide text containing script tags cannot break inline JS
    val safeJsonPayload = jsonBuilder.toString()
      .replace("</", "<\\/")
      .replace("\u2028", "\\u2028")
      .replace("\u2029", "\\u2029")

    return """<!DOCTYPE html>
<html lang="vi">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
<style>
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden;
    background: #000000;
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
    background: #000000;
  }
  #stage-scaler {
    position: relative;
    width: ${canvasW}px;
    height: ${canvasH}px;
    transform-origin: center center;
    perspective: 1400px;
    overflow: hidden;
    background: #000000;
  }
  .slide-layer {
    position: absolute;
    inset: 0;
    width: ${canvasW}px;
    height: ${canvasH}px;
    overflow: hidden;
    transform-style: preserve-3d;
    backface-visibility: hidden;
    will-change: transform, opacity, clip-path;
  }
  #slide-prev { z-index: 1; display: none; }
  #slide-curr { z-index: 2; }
  #flash-overlay {
    position: absolute;
    inset: 0;
    background: #FFFFFF;
    opacity: 0;
    pointer-events: none;
    z-index: 5;
  }
  .el-box {
    position: absolute;
    transform-origin: center center;
    will-change: transform, opacity, clip-path;
  }
  .el-box[data-hlink], .hlink-run, .is-trigger, .media-box {
    cursor: pointer;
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
    transform-origin: left center;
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
</style>
</head>
<body>
<div id="viewport">
  <div id="stage-scaler">
    <div id="slide-prev" class="slide-layer"></div>
    <div id="slide-curr" class="slide-layer"></div>
    <div id="flash-overlay"></div>
  </div>
</div>
<script>
(function() {
  var CANVAS_W = $canvasW;
  var CANVAS_H = $canvasH;
  var MEDIA_PREFIX = '${PptxHtmlRenderer.LOCAL_MEDIA_PREFIX}';
  var SLIDES = $safeJsonPayload;
  var START_INDEX = $safeStart;

  var viewport = document.getElementById('viewport');
  var scaler = document.getElementById('stage-scaler');
  var prevLayer = document.getElementById('slide-prev');
  var currLayer = document.getElementById('slide-curr');
  var flashOverlay = document.getElementById('flash-overlay');

  var currentSlideIdx = START_INDEX;
  var currentStep = 0;
  var totalSteps = 0;
  var isTransitioning = false;
  var activeAnims = [];
  var activeTimers = [];
  var activeRafs = [];
  var activeSounds = [];
  var triggerStepMap = {};
  var autoAdvanceTimer = null;
  var isAutoPlayEnabled = true;
  var currentHasAdvTm = false;
  var currentAdvTmMs = 0;

  function recomputeFit() {
    var vw = viewport.clientWidth || window.innerWidth || 360;
    var vh = viewport.clientHeight || window.innerHeight || 240;
    var scale = Math.min(vw / CANVAS_W, vh / CANVAS_H);
    scaler.style.transform = 'scale(' + scale.toFixed(5) + ')';
  }
  if (typeof ResizeObserver !== 'undefined') {
    new ResizeObserver(recomputeFit).observe(viewport);
  }
  window.addEventListener('resize', recomputeFit);
  window.addEventListener('orientationchange', function() { setTimeout(recomputeFit, 60); });
  recomputeFit();

  function notifyHostState() {
    if (window.AndroidBridge && window.AndroidBridge.onStateChanged) {
      window.AndroidBridge.onStateChanged(
        currentSlideIdx,
        currentStep,
        totalSteps,
        currentHasAdvTm,
        isAutoPlayEnabled
      );
    }
  }

  function clearAutoAdvance() {
    if (autoAdvanceTimer) {
      clearTimeout(autoAdvanceTimer);
      autoAdvanceTimer = null;
    }
  }

  function stopAllMediaIn(container) {
    if (!container) return;
    var mediaEls = container.querySelectorAll('audio, video');
    for (var i = 0; i < mediaEls.length; i++) {
      try {
        mediaEls[i].pause();
        mediaEls[i].currentTime = 0;
      } catch (e) {}
    }
  }

  function stopAllActiveSounds() {
    for (var i = 0; i < activeSounds.length; i++) {
      try {
        activeSounds[i].pause();
        activeSounds[i].currentTime = 0;
      } catch (e) {}
    }
    activeSounds = [];
  }

  function playSoundFile(fileName) {
    if (!fileName) return;
    try {
      var audio = new Audio(MEDIA_PREFIX + fileName);
      audio.preload = 'auto';
      activeSounds.push(audio);
      var p = audio.play();
      if (p && p.catch) p.catch(function() {});
    } catch (e) {}
  }

  function cancelPendingWork(keepInfinite) {
    clearAutoAdvance();
    for (var i = 0; i < activeTimers.length; i++) {
      clearTimeout(activeTimers[i]);
    }
    activeTimers = [];
    for (var j = 0; j < activeRafs.length; j++) {
      cancelAnimationFrame(activeRafs[j].id);
    }
    activeRafs = [];
    var remaining = [];
    for (var k = 0; k < activeAnims.length; k++) {
      var rec = activeAnims[k];
      if (keepInfinite && rec.infinite) {
        remaining.push(rec);
      } else {
        try { rec.anim.cancel(); } catch (e) {}
      }
    }
    activeAnims = remaining;
  }

  function finishRunningAnimations() {
    var didFinish = false;
    var timersCopy = activeTimers.slice();
    activeTimers = [];
    for (var i = 0; i < timersCopy.length; i++) {
      clearTimeout(timersCopy[i]);
      didFinish = true;
    }
    var rafsCopy = activeRafs.slice();
    activeRafs = [];
    for (var j = 0; j < rafsCopy.length; j++) {
      cancelAnimationFrame(rafsCopy[j].id);
      if (rafsCopy[j].finish) rafsCopy[j].finish();
      didFinish = true;
    }
    var keep = [];
    for (var k = 0; k < activeAnims.length; k++) {
      var rec = activeAnims[k];
      if (rec.infinite) {
        keep.push(rec);
      } else {
        try {
          if (rec.anim.playState === 'running' || rec.anim.playState === 'pending') {
            rec.anim.finish();
            didFinish = true;
          }
        } catch (e) {}
        if (rec.onFinish) {
          try { rec.onFinish(); } catch (e) {}
        }
      }
    }
    activeAnims = keep;
    if (isTransitioning) {
      isTransitioning = false;
      prevLayer.style.display = 'none';
      prevLayer.innerHTML = '';
      currLayer.style.opacity = '1';
      currLayer.style.transform = '';
      currLayer.style.clipPath = '';
      currLayer.style.webkitClipPath = '';
      didFinish = true;
    }
    return didFinish;
  }

  function safeAnimate(el, keyframes, opts, onFinish) {
    if (!el || !el.animate) {
      if (onFinish) onFinish();
      return null;
    }
    try {
      var anim = el.animate(keyframes, opts);
      var isInf = opts.iterations === Infinity;
      var rec = { anim: anim, infinite: isInf, onFinish: onFinish, done: false };
      activeAnims.push(rec);
      anim.onfinish = function() {
        if (rec.done) return;
        rec.done = true;
        if (onFinish) onFinish();
      };
      anim.oncancel = function() {
        rec.done = true;
      };
      return anim;
    } catch (e) {
      if (onFinish) onFinish();
      return null;
    }
  }

  function computeEasing(accel, decel) {
    var a = accel || 0;
    var d = decel || 0;
    if (a > 0.1 && d > 0.1) return 'cubic-bezier(0.42, 0, 0.58, 1)';
    if (a > 0.1) return 'cubic-bezier(0.42, 0, 1, 1)';
    if (d > 0.1) return 'cubic-bezier(0, 0, 0.58, 1)';
    return 'cubic-bezier(0.22, 1, 0.36, 1)';
  }

  function resolveTargets(container, fx) {
    var selector = '[data-spid="' + CSS.escape(String(fx.spid)) + '"]';
    var baseEl = container.querySelector(selector);
    if (!baseEl) return [];
    if (typeof fx.paraStart === 'number') {
      var st = fx.paraStart;
      var en = typeof fx.paraEnd === 'number' ? fx.paraEnd : st;
      var paras = baseEl.querySelectorAll('p[data-para-idx]');
      var matched = [];
      for (var i = 0; i < paras.length; i++) {
        var pIdx = parseInt(paras[i].getAttribute('data-para-idx'), 10);
        if (!isNaN(pIdx) && pIdx >= st && pIdx <= en) {
          matched.push(paras[i]);
        }
      }
      if (matched.length > 0) return matched;
    }
    return [baseEl];
  }

  function rememberBaseTransform(el) {
    if (el.dataset.baseTransform === undefined) {
      el.dataset.baseTransform = el.style.transform || '';
    }
    if (el.dataset.motionDx === undefined) el.dataset.motionDx = '0';
    if (el.dataset.motionDy === undefined) el.dataset.motionDy = '0';
    if (el.dataset.emphTransform === undefined) el.dataset.emphTransform = '';
  }

  function composeTransform(el, extra) {
    rememberBaseTransform(el);
    var parts = [];
    var dx = parseFloat(el.dataset.motionDx || '0') || 0;
    var dy = parseFloat(el.dataset.motionDy || '0') || 0;
    if (dx !== 0 || dy !== 0) parts.push('translate3d(' + dx.toFixed(2) + 'px,' + dy.toFixed(2) + 'px,0)');
    if (el.dataset.baseTransform) parts.push(el.dataset.baseTransform);
    if (el.dataset.emphTransform) parts.push(el.dataset.emphTransform);
    if (extra) parts.push(extra);
    return parts.join(' ').trim() || 'none';
  }

  function commitTransform(el) {
    var t = composeTransform(el, '');
    el.style.transform = t === 'none' ? '' : t;
  }

  function hideTarget(el) {
    el.style.opacity = '0';
    el.style.visibility = 'hidden';
  }

  function showTarget(el) {
    el.style.visibility = 'visible';
    el.style.opacity = '1';
  }

  function markInteractiveElements(container, timeline) {
    if (!timeline) return;
    var trigs = timeline.triggers || [];
    for (var i = 0; i < trigs.length; i++) {
      var spid = trigs[i].triggerSpid;
      var el = container.querySelector('[data-spid="' + CSS.escape(String(spid)) + '"]');
      if (el) {
        el.classList.add('is-trigger');
        el.dataset.triggerSpid = String(spid);
      }
    }
  }

  function collectAllInitialEntranceTargets(container, timeline) {
    if (!timeline) return;
    var firstClassByKey = {};
    function inspectEffects(list) {
      if (!list) return;
      for (var i = 0; i < list.length; i++) {
        var fx = list[i];
        var targets = resolveTargets(container, fx);
        for (var t = 0; t < targets.length; t++) {
          var el = targets[t];
          var key = fx.spid + ':' + (el.getAttribute('data-para-idx') || 'box');
          if (!firstClassByKey[key]) {
            firstClassByKey[key] = fx.cls;
            if (fx.cls === 'entr') {
              hideTarget(el);
            }
          }
        }
      }
    }
    inspectEffects(timeline.auto);
    var steps = timeline.steps || [];
    for (var s = 0; s < steps.length; s++) inspectEffects(steps[s]);
    var trigs = timeline.triggers || [];
    for (var tr = 0; tr < trigs.length; tr++) {
      var tSteps = trigs[tr].steps || [];
      for (var ts = 0; ts < tSteps.length; ts++) inspectEffects(tSteps[ts]);
    }
  }

  // ===== MOTION PATH (M / L / C / Z / E) PARSER & RAF INTERPOLATOR =====
  function parseMotionPathSegments(pathStr) {
    if (!pathStr) return [];
    var tokens = pathStr.trim().match(/[MLCZEmlcze]|-?\d*\.?\d+(?:e[-+]?\d+)?/g);
    if (!tokens || tokens.length === 0) return [];
    var segs = [];
    var curX = 0, curY = 0, startX = 0, startY = 0;
    var idx = 0;
    function nextNum() { return idx < tokens.length ? parseFloat(tokens[idx++]) || 0 : 0; }
    while (idx < tokens.length) {
      var cmd = tokens[idx++];
      if (cmd === 'M' || cmd === 'm') {
        var mx = nextNum(), my = nextNum();
        curX = cmd === 'm' ? curX + mx : mx;
        curY = cmd === 'm' ? curY + my : my;
        startX = curX; startY = curY;
      } else if (cmd === 'L' || cmd === 'l') {
        var lx = nextNum(), ly = nextNum();
        var nx = cmd === 'l' ? curX + lx : lx;
        var ny = cmd === 'l' ? curY + ly : ly;
        segs.push({ type: 'L', x0: curX, y0: curY, x1: nx, y1: ny });
        curX = nx; curY = ny;
      } else if (cmd === 'C' || cmd === 'c') {
        var c1x = nextNum(), c1y = nextNum();
        var c2x = nextNum(), c2y = nextNum();
        var ex = nextNum(), ey = nextNum();
        if (cmd === 'c') {
          c1x += curX; c1y += curY;
          c2x += curX; c2y += curY;
          ex += curX; ey += curY;
        }
        segs.push({ type: 'C', x0: curX, y0: curY, c1x: c1x, c1y: c1y, c2x: c2x, c2y: c2y, x1: ex, y1: ey });
        curX = ex; curY = ey;
      } else if (cmd === 'Z' || cmd === 'z') {
        if (curX !== startX || curY !== startY) {
          segs.push({ type: 'L', x0: curX, y0: curY, x1: startX, y1: startY });
          curX = startX; curY = startY;
        }
      } else if (cmd === 'E' || cmd === 'e') {
        break;
      }
    }
    return segs;
  }

  function evalMotionPath(segs, t) {
    if (!segs || segs.length === 0) return { x: 0, y: 0 };
    var clamped = Math.max(0, Math.min(1, t));
    var total = segs.length;
    var scaled = clamped * total;
    var segIdx = Math.min(total - 1, Math.floor(scaled));
    var u = Math.max(0, Math.min(1, scaled - segIdx));
    var s = segs[segIdx];
    if (s.type === 'L') {
      return {
        x: s.x0 + (s.x1 - s.x0) * u,
        y: s.y0 + (s.y1 - s.y0) * u
      };
    }
    var inv = 1 - u;
    var b0 = inv * inv * inv;
    var b1 = 3 * inv * inv * u;
    var b2 = 3 * inv * u * u;
    var b3 = u * u * u;
    return {
      x: b0 * s.x0 + b1 * s.c1x + b2 * s.c2x + b3 * s.x1,
      y: b0 * s.y0 + b1 * s.c1y + b2 * s.c2y + b3 * s.y1
    };
  }

  function runMotionPath(el, fx, isInstant) {
    var segs = parseMotionPathSegments(fx.path);
    if (segs.length === 0) return;
    rememberBaseTransform(el);
    var startDx = parseFloat(el.dataset.motionDx || '0') || 0;
    var startDy = parseFloat(el.dataset.motionDy || '0') || 0;
    var p0 = evalMotionPath(segs, 0);
    var pEnd = evalMotionPath(segs, fx.autoRev ? 0 : 1);

    function applyFinal() {
      el.dataset.motionDx = String(startDx + (pEnd.x - p0.x) * CANVAS_W);
      el.dataset.motionDy = String(startDy + (pEnd.y - p0.y) * CANVAS_H);
      commitTransform(el);
    }

    if (isInstant) {
      applyFinal();
      return;
    }

    var dur = Math.max(80, fx.dur || 1500);
    var isInf = fx.rep === 'indefinite';
    var loops = isInf ? Infinity : Math.max(1, parseInt(fx.rep || '1', 10) || 1);
    var startTs = performance.now();
    var rafEntry = { id: 0, finish: applyFinal };

    function tick(now) {
      var elapsed = now - startTs;
      var cycle = elapsed / dur;
      if (!isInf && cycle >= loops) {
        applyFinal();
        return;
      }
      var frac = cycle - Math.floor(cycle);
      var t = fx.autoRev ? (frac < 0.5 ? frac * 2 : (1 - frac) * 2) : frac;
      // Smooth ease-in-out
      var eased = t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
      var pt = evalMotionPath(segs, eased);
      el.dataset.motionDx = String(startDx + (pt.x - p0.x) * CANVAS_W);
      el.dataset.motionDy = String(startDy + (pt.y - p0.y) * CANVAS_H);
      commitTransform(el);
      rafEntry.id = requestAnimationFrame(tick);
    }
    rafEntry.id = requestAnimationFrame(tick);
    activeRafs.push(rafEntry);
  }

  // ===== ENTRANCE / EMPHASIS / EXIT KEYFRAMES =====
  function flyOffsetForSubtype(sub) {
    // OOXML presetSubtype directions: 4=bottom, 8=left, 2=right, 1=top, 12=bottom-left, 6=bottom-right, 9=top-left, 3=top-right
    switch (sub) {
      case 1: return 'translate3d(0,' + (-CANVAS_H) + 'px,0)';
      case 2: return 'translate3d(' + CANVAS_W + 'px,0,0)';
      case 8: return 'translate3d(' + (-CANVAS_W) + 'px,0,0)';
      case 3: return 'translate3d(' + CANVAS_W + 'px,' + (-CANVAS_H) + 'px,0)';
      case 6: return 'translate3d(' + CANVAS_W + 'px,' + CANVAS_H + 'px,0)';
      case 9: return 'translate3d(' + (-CANVAS_W) + 'px,' + (-CANVAS_H) + 'px,0)';
      case 12: return 'translate3d(' + (-CANVAS_W) + 'px,' + CANVAS_H + 'px,0)';
      case 4:
      default: return 'translate3d(0,' + CANVAS_H + 'px,0)';
    }
  }

  function wipeClipForSubtype(sub) {
    switch (sub) {
      case 1: return 'inset(0 0 100% 0)'; // from top
      case 2: return 'inset(0 0 0 100%)'; // from right
      case 8: return 'inset(0 100% 0 0)'; // from left
      case 4:
      default: return 'inset(100% 0 0 0)'; // from bottom
    }
  }

  function buildEntranceKeyframes(el, fx) {
    var base = composeTransform(el, '');
    var pid = fx.pid || 10;
    var sub = fx.sub || 0;
    switch (pid) {
      case 1: // Appear
        return [{ opacity: 1 }, { opacity: 1 }];
      case 2: // Fly In
        return [
          { opacity: 1, transform: composeTransform(el, flyOffsetForSubtype(sub)) },
          { opacity: 1, transform: base }
        ];
      case 42: // Float In
        var dy = (sub === 1) ? -54 : 54;
        return [
          { opacity: 0, transform: composeTransform(el, 'translate3d(0,' + dy + 'px,0)') },
          { opacity: 1, transform: base }
        ];
      case 12: // Peek In
        var py = (sub === 1) ? '-45%' : '45%';
        return [
          { opacity: 0, clipPath: 'inset(0 0 100% 0)', transform: composeTransform(el, 'translate3d(0,' + py + ',0)') },
          { opacity: 1, clipPath: 'inset(0 0 0 0)', transform: base }
        ];
      case 22: // Wipe
      case 3:  // Blinds
      case 14: // Random Bars
      case 17: // Strips
        return [
          { opacity: 1, clipPath: wipeClipForSubtype(sub) },
          { opacity: 1, clipPath: 'inset(0 0 0 0)' }
        ];
      case 16: // Split
      case 4:  // Box
        var splitStart = (sub === 16 || sub === 32) ? 'inset(50% 0 50% 0)' : 'inset(0 50% 0 50%)';
        return [
          { opacity: 1, clipPath: splitStart },
          { opacity: 1, clipPath: 'inset(0 0 0 0)' }
        ];
      case 19: // Wedge
      case 21: // Wheel
        return [
          { opacity: 0.2, clipPath: 'circle(0% at 50% 50%)' },
          { opacity: 1, clipPath: 'circle(75% at 50% 50%)' }
        ];
      case 23: // Zoom
        return [
          { opacity: 0, transform: composeTransform(el, 'scale(0.15)') },
          { opacity: 1, transform: base }
        ];
      case 26: // Bounce
        return [
          { opacity: 0, transform: composeTransform(el, 'translate3d(0,-90px,0) scale(0.85)'), offset: 0 },
          { opacity: 1, transform: composeTransform(el, 'translate3d(0,0,0) scale(1.04)'), offset: 0.45 },
          { opacity: 1, transform: composeTransform(el, 'translate3d(0,-28px,0) scale(0.98)'), offset: 0.65 },
          { opacity: 1, transform: composeTransform(el, 'translate3d(0,0,0) scale(1.02)'), offset: 0.82 },
          { opacity: 1, transform: composeTransform(el, 'translate3d(0,-8px,0)'), offset: 0.92 },
          { opacity: 1, transform: base, offset: 1 }
        ];
      case 18: // Swivel
        return [
          { opacity: 0, transform: composeTransform(el, 'rotateY(-90deg)') },
          { opacity: 1, transform: composeTransform(el, 'rotateY(90deg)'), offset: 0.5 },
          { opacity: 1, transform: base }
        ];
      case 31: // Grow & Turn
        return [
          { opacity: 0, transform: composeTransform(el, 'scale(0.3) rotate(-90deg)') },
          { opacity: 1, transform: base }
        ];
      case 5:  // Checkerboard
      case 9:  // Dissolve
      case 10: // Fade
      default:
        return [
          { opacity: 0 },
          { opacity: 1 }
        ];
    }
  }

  function runSingleEffect(container, fx, isInstant) {
    if (!isInstant && fx.sound) playSoundFile(fx.sound);

    // Media control effect (<p:audio> / <p:video> / <p:cmd>)
    if (fx.cls === 'mediacall' || fx.media) {
      if (!isInstant) {
        var mediaEl = container.querySelector('[data-media-spid="' + CSS.escape(String(fx.spid)) + '"]');
        if (mediaEl) {
          try {
            if (fx.media === 'pause') mediaEl.pause();
            else if (fx.media === 'stop') { mediaEl.pause(); mediaEl.currentTime = 0; }
            else { var pr = mediaEl.play(); if (pr && pr.catch) pr.catch(function() {}); }
          } catch (e) {}
        }
      }
      return;
    }

    var targets = resolveTargets(container, fx);
    if (targets.length === 0) return;

    var dur = Math.max(10, fx.dur || 500);
    var easing = computeEasing(fx.accel, fx.decel);
    var isInf = fx.rep === 'indefinite';
    var repNum = isInf ? Infinity : Math.max(1, parseInt(fx.rep || '1', 10) || 1);
    var iterations = fx.autoRev ? (isInf ? Infinity : repNum * 2) : repNum;
    var direction = fx.autoRev ? 'alternate' : 'normal';

    for (var i = 0; i < targets.length; i++) {
      (function(el) {
        rememberBaseTransform(el);

        if (fx.cls === 'path' && fx.path) {
          showTarget(el);
          runMotionPath(el, fx, isInstant);
          return;
        }

        if (fx.cls === 'entr') {
          showTarget(el);
          if (isInstant || fx.pid === 1 || dur <= 20) {
            el.style.opacity = '1';
            el.style.clipPath = '';
            commitTransform(el);
            return;
          }
          var kf = buildEntranceKeyframes(el, fx);
          safeAnimate(el, kf, { duration: dur, easing: easing, fill: 'both', iterations: iterations, direction: direction }, function() {
            el.style.opacity = '1';
            el.style.visibility = 'visible';
            el.style.clipPath = '';
            commitTransform(el);
          });
          return;
        }

        if (fx.cls === 'exit') {
          if (isInstant || fx.pid === 1 || dur <= 20) {
            hideTarget(el);
            return;
          }
          var exitKf = buildEntranceKeyframes(el, fx).slice().reverse();
          // Fix offset ordering if bounce
          for (var x = 0; x < exitKf.length; x++) {
            if (exitKf[x].offset !== undefined) delete exitKf[x].offset;
          }
          safeAnimate(el, exitKf, { duration: dur, easing: easing, fill: 'forwards', iterations: iterations, direction: direction }, function() {
            hideTarget(el);
            el.style.clipPath = '';
            commitTransform(el);
          });
          return;
        }

        if (fx.cls === 'emph') {
          var base = composeTransform(el, '');
          if (fx.sx != null || fx.sy != null) {
            var sx = fx.sx || 1.25;
            var sy = fx.sy || 1.25;
            var scaleOp = 'scale(' + sx.toFixed(3) + ',' + sy.toFixed(3) + ')';
            if (isInstant) {
              if (!fx.autoRev) {
                el.dataset.emphTransform = (el.dataset.emphTransform + ' ' + scaleOp).trim();
                commitTransform(el);
              }
              return;
            }
            safeAnimate(el, [
              { transform: base },
              { transform: composeTransform(el, scaleOp) }
            ], { duration: dur, easing: easing, fill: 'forwards', iterations: iterations, direction: direction }, function() {
              if (!fx.autoRev) {
                el.dataset.emphTransform = (el.dataset.emphTransform + ' ' + scaleOp).trim();
              }
              commitTransform(el);
            });
            return;
          }
          if (fx.rot != null) {
            var deg = fx.rot;
            var rotOp = 'rotate(' + deg.toFixed(1) + 'deg)';
            if (isInstant) {
              if (!fx.autoRev) {
                el.dataset.emphTransform = (el.dataset.emphTransform + ' ' + rotOp).trim();
                commitTransform(el);
              }
              return;
            }
            safeAnimate(el, [
              { transform: base },
              { transform: composeTransform(el, rotOp) }
            ], { duration: dur, easing: easing, fill: 'forwards', iterations: iterations, direction: direction }, function() {
              if (!fx.autoRev) {
                el.dataset.emphTransform = (el.dataset.emphTransform + ' ' + rotOp).trim();
              }
              commitTransform(el);
            });
            return;
          }
          if (fx.clr) {
            if (isInstant) {
              if (!fx.autoRev) el.style.color = fx.clr;
              return;
            }
            var spans = el.querySelectorAll('span');
            if (spans.length > 0) {
              for (var sp = 0; sp < spans.length; sp++) {
                safeAnimate(spans[sp], [{ color: spans[sp].style.color || 'inherit' }, { color: fx.clr }], { duration: dur, easing: easing, fill: 'forwards', iterations: iterations, direction: direction });
              }
            } else {
              safeAnimate(el, [{ filter: 'brightness(1)' }, { filter: 'brightness(1.35)' }, { filter: 'brightness(1)' }], { duration: dur, easing: easing, iterations: iterations });
            }
            return;
          }
          if (fx.pid === 33) { // Teeter
            if (isInstant) return;
            safeAnimate(el, [
              { transform: base },
              { transform: composeTransform(el, 'rotate(-6deg)') },
              { transform: composeTransform(el, 'rotate(6deg)') },
              { transform: composeTransform(el, 'rotate(-4deg)') },
              { transform: composeTransform(el, 'rotate(4deg)') },
              { transform: base }
            ], { duration: dur, easing: 'ease-in-out', iterations: iterations });
            return;
          }
          if (fx.pid === 9) { // Transparency
            if (isInstant) { el.style.opacity = '0.5'; return; }
            safeAnimate(el, [{ opacity: 1 }, { opacity: 0.45 }], { duration: dur, easing: easing, fill: 'forwards', iterations: iterations, direction: direction }, function() {
              el.style.opacity = fx.autoRev ? '1' : '0.45';
            });
            return;
          }
          // Default Pulse (pid 26 or generic emphasis)
          if (isInstant) return;
          safeAnimate(el, [
            { transform: base, opacity: 1 },
            { transform: composeTransform(el, 'scale(1.12)'), opacity: 0.82 },
            { transform: base, opacity: 1 }
          ], { duration: dur, easing: 'ease-in-out', iterations: iterations });
        }
      })(targets[i]);
    }
  }

  function runEffectList(container, effects, isInstant, onAllDone) {
    if (!effects || effects.length === 0) {
      if (onAllDone) onAllDone();
      return;
    }
    if (isInstant) {
      for (var i = 0; i < effects.length; i++) {
        runSingleEffect(container, effects[i], true);
      }
      if (onAllDone) onAllDone();
      return;
    }

    var cursorStart = 0;
    var prevEnd = 0;
    var maxFinish = 0;

    for (var i = 0; i < effects.length; i++) {
      var fx = effects[i];
      var startAt = 0;
      if (i === 0 || fx.trig === 'click') {
        startAt = fx.delay || 0;
        cursorStart = startAt;
      } else if (fx.trig === 'with') {
        startAt = cursorStart + (fx.delay || 0);
      } else if (fx.trig === 'after') {
        startAt = prevEnd + (fx.delay || 0);
        cursorStart = startAt;
      }
      var effDur = fx.rep === 'indefinite' ? (fx.dur || 600) : ((fx.dur || 500) * (parseInt(fx.rep || '1', 10) || 1));
      prevEnd = startAt + effDur;
      if (prevEnd > maxFinish) maxFinish = prevEnd;

      (function(effectObj, waitMs) {
        if (waitMs <= 0) {
          runSingleEffect(container, effectObj, false);
        } else {
          var tid = setTimeout(function() {
            runSingleEffect(container, effectObj, false);
          }, waitMs);
          activeTimers.push(tid);
        }
      })(fx, startAt);
    }

    if (onAllDone) {
      var doneId = setTimeout(onAllDone, maxFinish + 30);
      activeTimers.push(doneId);
    }
  }

  // ===== DOUBLE-BUFFERED SLIDE TRANSITIONS (INCLUDING 3D & MORPH FLIP) =====
  function runMorphTransition(prevEl, currEl, dur, doneCb) {
    var prevMap = {};
    var prevBoxes = prevEl.querySelectorAll('.el-box');
    for (var i = 0; i < prevBoxes.length; i++) {
      var b = prevBoxes[i];
      var nm = b.getAttribute('data-spname') || '';
      var spid = b.getAttribute('data-spid') || '';
      var key = nm.indexOf('!!') === 0 ? ('nm:' + nm) : (spid ? ('id:' + spid) : '');
      if (key) {
        prevMap[key] = {
          left: parseFloat(b.style.left) || 0,
          top: parseFloat(b.style.top) || 0,
          w: parseFloat(b.style.width) || 1,
          h: parseFloat(b.style.height) || 1,
          opacity: b.style.opacity === '' ? 1 : parseFloat(b.style.opacity)
        };
      }
    }

    currEl.style.opacity = '1';
    safeAnimate(prevEl, [{ opacity: 1 }, { opacity: 0 }], { duration: dur, easing: 'ease-in-out', fill: 'forwards' });

    var currBoxes = currEl.querySelectorAll('.el-box');
    for (var j = 0; j < currBoxes.length; j++) {
      var cb = currBoxes[j];
      var cnm = cb.getAttribute('data-spname') || '';
      var cspid = cb.getAttribute('data-spid') || '';
      var ckey = cnm.indexOf('!!') === 0 ? ('nm:' + cnm) : (cspid ? ('id:' + cspid) : '');
      var prevMeta = ckey ? prevMap[ckey] : null;
      if (prevMeta) {
        var nLeft = parseFloat(cb.style.left) || 0;
        var nTop = parseFloat(cb.style.top) || 0;
        var nW = parseFloat(cb.style.width) || 1;
        var nH = parseFloat(cb.style.height) || 1;
        var dx = prevMeta.left - nLeft;
        var dy = prevMeta.top - nTop;
        var sx = prevMeta.w / nW;
        var sy = prevMeta.h / nH;
        rememberBaseTransform(cb);
        var fromT = 'translate3d(' + dx.toFixed(1) + 'px,' + dy.toFixed(1) + 'px,0) scale(' + sx.toFixed(3) + ',' + sy.toFixed(3) + ') ' + (cb.dataset.baseTransform || '');
        var toT = composeTransform(cb, '');
        safeAnimate(cb, [{ transform: fromT.trim() }, { transform: toT }], { duration: dur, easing: 'cubic-bezier(0.22, 1, 0.36, 1)' });
      } else {
        safeAnimate(cb, [{ opacity: 0 }, { opacity: 1 }], { duration: dur, easing: 'ease-out' });
      }
    }
    var tid = setTimeout(doneCb, dur + 20);
    activeTimers.push(tid);
  }

  function playSlideTransition(prevEl, currEl, tr, isBackward, doneCb) {
    var type = (tr && tr.type) ? tr.type : 'none';
    var dur = (tr && tr.dur) ? Math.max(120, Math.min(3000, tr.dur)) : 500;
    var dir = (tr && tr.dir) ? tr.dir : 'l';
    var orient = (tr && tr.orient) ? tr.orient : 'horz';
    var inOut = (tr && tr.inOut) ? tr.inOut : 'out';

    if (tr && tr.sound) playSoundFile(tr.sound);

    if (type === 'none' || type === 'cut') {
      doneCb();
      return;
    }

    isTransitioning = true;
    prevEl.style.display = 'block';
    prevEl.style.zIndex = '1';
    currEl.style.zIndex = '2';

    // Reverse horizontal/vertical direction smoothly on backward navigation
    var effDir = dir;
    if (isBackward) {
      if (dir === 'l') effDir = 'r';
      else if (dir === 'r') effDir = 'l';
      else if (dir === 'u') effDir = 'd';
      else if (dir === 'd') effDir = 'u';
    }

    var easing = 'cubic-bezier(0.22, 1, 0.36, 1)';
    var finish = function() {
      isTransitioning = false;
      prevEl.style.display = 'none';
      prevEl.innerHTML = '';
      currEl.style.opacity = '1';
      currEl.style.transform = '';
      currEl.style.clipPath = '';
      currEl.style.webkitClipPath = '';
      doneCb();
    };

    if (type === 'morph') {
      runMorphTransition(prevEl, currEl, dur, finish);
      return;
    }

    if (type === 'push' || type === 'pan') {
      var fromT = 'translate3d(100%,0,0)', outT = 'translate3d(-100%,0,0)';
      if (effDir === 'r') { fromT = 'translate3d(-100%,0,0)'; outT = 'translate3d(100%,0,0)'; }
      else if (effDir === 'u') { fromT = 'translate3d(0,100%,0)'; outT = 'translate3d(0,-100%,0)'; }
      else if (effDir === 'd') { fromT = 'translate3d(0,-100%,0)'; outT = 'translate3d(0,100%,0)'; }
      safeAnimate(prevEl, [{ transform: 'translate3d(0,0,0)' }, { transform: outT }], { duration: dur, easing: easing, fill: 'forwards' });
      safeAnimate(currEl, [{ transform: fromT }, { transform: 'translate3d(0,0,0)' }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'cover') {
      var covFrom = 'translate3d(100%,0,0)';
      if (effDir === 'r') covFrom = 'translate3d(-100%,0,0)';
      else if (effDir === 'u') covFrom = 'translate3d(0,100%,0)';
      else if (effDir === 'd') covFrom = 'translate3d(0,-100%,0)';
      else if (effDir === 'lu') covFrom = 'translate3d(100%,100%,0)';
      else if (effDir === 'ru') covFrom = 'translate3d(-100%,100%,0)';
      else if (effDir === 'ld') covFrom = 'translate3d(100%,-100%,0)';
      else if (effDir === 'rd') covFrom = 'translate3d(-100%,-100%,0)';
      safeAnimate(currEl, [{ transform: covFrom }, { transform: 'translate3d(0,0,0)' }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'pull') {
      prevEl.style.zIndex = '3';
      currEl.style.zIndex = '2';
      var pullTo = 'translate3d(-100%,0,0)';
      if (effDir === 'r') pullTo = 'translate3d(100%,0,0)';
      else if (effDir === 'u') pullTo = 'translate3d(0,-100%,0)';
      else if (effDir === 'd') pullTo = 'translate3d(0,100%,0)';
      safeAnimate(prevEl, [{ transform: 'translate3d(0,0,0)' }, { transform: pullTo }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'wipe' || type === 'strips' || type === 'blinds' || type === 'comb' || type === 'randomBar') {
      var wClip = 'inset(0 0 0 100%)';
      if (effDir === 'r') wClip = 'inset(0 100% 0 0)';
      else if (effDir === 'u') wClip = 'inset(100% 0 0 0)';
      else if (effDir === 'd') wClip = 'inset(0 0 100% 0)';
      safeAnimate(currEl, [{ clipPath: wClip }, { clipPath: 'inset(0 0 0 0)' }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'split' || type === 'doors' || type === 'curtains') {
      var sClip = orient === 'vert' ? 'inset(0 50% 0 50%)' : 'inset(50% 0 50% 0)';
      if (type === 'doors' || type === 'curtains') sClip = 'inset(0 50% 0 50%)';
      if (inOut === 'in') {
        prevEl.style.zIndex = '3';
        currEl.style.zIndex = '2';
        safeAnimate(prevEl, [{ clipPath: 'inset(0 0 0 0)' }, { clipPath: sClip }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      } else {
        safeAnimate(currEl, [{ clipPath: sClip, transform: 'scale(0.96)' }, { clipPath: 'inset(0 0 0 0)', transform: 'scale(1)' }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      }
      return;
    }

    if (type === 'zoom') {
      var sc = inOut === 'out' ? 1.35 : 0.25;
      safeAnimate(prevEl, [{ opacity: 1 }, { opacity: 0 }], { duration: dur, easing: easing, fill: 'forwards' });
      safeAnimate(currEl, [{ opacity: 0, transform: 'scale(' + sc + ')' }, { opacity: 1, transform: 'scale(1)' }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'circle' || type === 'plus' || type === 'wheel' || type === 'wedge' || type === 'ripple') {
      safeAnimate(currEl, [
        { clipPath: 'circle(0% at 50% 50%)', opacity: 0.7 },
        { clipPath: 'circle(85% at 50% 50%)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'diamond') {
      safeAnimate(currEl, [
        { clipPath: 'polygon(50% 50%, 50% 50%, 50% 50%, 50% 50%)' },
        { clipPath: 'polygon(50% -60%, 160% 50%, 50% 160%, -60% 50%)' }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'cube' || type === 'box' || type === 'flip' || type === 'rotate') {
      var sign = effDir === 'r' ? -1 : 1;
      prevEl.style.transformOrigin = sign > 0 ? 'right center' : 'left center';
      currEl.style.transformOrigin = sign > 0 ? 'left center' : 'right center';
      safeAnimate(prevEl, [
        { transform: 'translate3d(0,0,0) rotateY(0deg)', opacity: 1 },
        { transform: 'translate3d(' + (-sign * 50) + '%,0,0) rotateY(' + (-sign * 88) + 'deg)', opacity: 0.3 }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      safeAnimate(currEl, [
        { transform: 'translate3d(' + (sign * 50) + '%,0,0) rotateY(' + (sign * 88) + 'deg)', opacity: 0.3 },
        { transform: 'translate3d(0,0,0) rotateY(0deg)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, function() {
        prevEl.style.transformOrigin = 'center center';
        currEl.style.transformOrigin = 'center center';
        finish();
      });
      return;
    }

    if (type === 'flash') {
      safeAnimate(flashOverlay, [
        { opacity: 0, offset: 0 },
        { opacity: 0.95, offset: 0.35 },
        { opacity: 0, offset: 1 }
      ], { duration: dur, easing: 'ease-out' });
      safeAnimate(currEl, [{ opacity: 0 }, { opacity: 1 }], { duration: dur, easing: 'ease-in-out', fill: 'forwards' }, finish);
      return;
    }

    if (type === 'vortex') {
      safeAnimate(prevEl, [{ opacity: 1, transform: 'scale(1) rotate(0deg)' }, { opacity: 0, transform: 'scale(0.85) rotate(-14deg)' }], { duration: dur, easing: easing, fill: 'forwards' });
      safeAnimate(currEl, [{ opacity: 0, transform: 'scale(1.15) rotate(14deg)' }, { opacity: 1, transform: 'scale(1) rotate(0deg)' }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    // Default / Fade / Dissolve / Checker / Graceful Fallback for unmapped 3D effects
    safeAnimate(prevEl, [{ opacity: 1 }, { opacity: 0 }], { duration: dur, easing: easing, fill: 'forwards' });
    safeAnimate(currEl, [{ opacity: 0 }, { opacity: 1 }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
  }

  function scheduleAutoAdvanceIfNeeded() {
    clearAutoAdvance();
    if (!currentHasAdvTm || !isAutoPlayEnabled || currentAdvTmMs <= 0) return;
    autoAdvanceTimer = setTimeout(function() {
      autoAdvanceTimer = null;
      window.slideshowNext();
    }, currentAdvTmMs);
  }

  function renderSlideAt(idx, options) {
    if (!SLIDES || SLIDES.length === 0) return;
    var targetIdx = Math.max(0, Math.min(SLIDES.length - 1, idx));
    var opts = options || {};
    var useTransition = !!opts.animateTransition && currLayer.innerHTML !== '';
    var atEndState = !!opts.atEndState;
    var isBackward = !!opts.isBackward;

    cancelPendingWork(false);
    stopAllActiveSounds();
    stopAllMediaIn(currLayer);

    if (useTransition) {
      prevLayer.setAttribute('style', currLayer.getAttribute('style') || '');
      prevLayer.innerHTML = currLayer.innerHTML;
    } else {
      prevLayer.style.display = 'none';
      prevLayer.innerHTML = '';
    }

    var slideData = SLIDES[targetIdx];
    currentSlideIdx = targetIdx;
    triggerStepMap = {};

    var tl = slideData.timeline || { auto: [], steps: [], triggers: [] };
    totalSteps = (tl.steps || []).length;
    currentStep = atEndState ? totalSteps : 0;

    var tr = slideData.transition || { type: 'none', dur: 400, advClick: true };
    currentAdvTmMs = tr.advTm || 0;
    currentHasAdvTm = currentAdvTmMs > 0;

    currLayer.setAttribute('style', slideData.bgStyle || 'background-color:#FFFFFF;');
    currLayer.innerHTML = slideData.html || '';

    markInteractiveElements(currLayer, tl);
    collectAllInitialEntranceTargets(currLayer, tl);

    if (atEndState) {
      runEffectList(currLayer, tl.auto, true);
      for (var s = 0; s < totalSteps; s++) {
        runEffectList(currLayer, tl.steps[s], true);
      }
    }

    notifyHostState();

    var afterTransition = function() {
      if (!atEndState) {
        runEffectList(currLayer, tl.auto, false, function() {
          if (currentStep >= totalSteps) scheduleAutoAdvanceIfNeeded();
        });
      }
    };

    if (useTransition) {
      playSlideTransition(prevLayer, currLayer, tr, isBackward, afterTransition);
    } else {
      afterTransition();
    }
  }

  // Deterministically revert slide to exact stepIndex without animation artifacts
  function restoreSlideToStep(stepIndex) {
    var slideData = SLIDES[currentSlideIdx];
    if (!slideData) return;
    cancelPendingWork(false);
    stopAllActiveSounds();
    stopAllMediaIn(currLayer);

    var tl = slideData.timeline || { auto: [], steps: [], triggers: [] };
    currLayer.setAttribute('style', slideData.bgStyle || 'background-color:#FFFFFF;');
    currLayer.innerHTML = slideData.html || '';
    markInteractiveElements(currLayer, tl);
    collectAllInitialEntranceTargets(currLayer, tl);

    runEffectList(currLayer, tl.auto, true);
    for (var s = 0; s < stepIndex; s++) {
      runEffectList(currLayer, tl.steps[s], true);
    }
    currentStep = stepIndex;
    notifyHostState();
  }

  // ===== PUBLIC CONTROL API (CALLED BY ANDROID HOST & USER GESTURES) =====
  window.slideshowNext = function() {
    clearAutoAdvance();
    if (finishRunningAnimations()) {
      return;
    }
    var slideData = SLIDES[currentSlideIdx];
    if (!slideData) return;
    var tl = slideData.timeline || { auto: [], steps: [], triggers: [] };
    var steps = tl.steps || [];

    if (currentStep < steps.length) {
      var stepEffects = steps[currentStep];
      currentStep += 1;
      notifyHostState();
      runEffectList(currLayer, stepEffects, false, function() {
        if (currentStep >= steps.length) scheduleAutoAdvanceIfNeeded();
      });
      return;
    }

    if (currentSlideIdx < SLIDES.length - 1) {
      renderSlideAt(currentSlideIdx + 1, { animateTransition: true, isBackward: false, atEndState: false });
    } else if (window.AndroidBridge && window.AndroidBridge.onEndOfShow) {
      window.AndroidBridge.onEndOfShow();
    }
  };

  window.slideshowPrev = function() {
    clearAutoAdvance();
    if (finishRunningAnimations()) {
      // Allow immediate revert on back tap
    }
    if (currentStep > 0) {
      restoreSlideToStep(currentStep - 1);
      return;
    }
    if (currentSlideIdx > 0) {
      renderSlideAt(currentSlideIdx - 1, { animateTransition: true, isBackward: true, atEndState: true });
    }
  };

  window.jumpToSlide = function(idx, animate) {
    renderSlideAt(idx, { animateTransition: !!animate, isBackward: idx < currentSlideIdx, atEndState: false });
  };

  window.toggleAutoPlay = function() {
    isAutoPlayEnabled = !isAutoPlayEnabled;
    if (isAutoPlayEnabled) {
      if (currentStep >= totalSteps) scheduleAutoAdvanceIfNeeded();
    } else {
      clearAutoAdvance();
    }
    notifyHostState();
  };

  window.cleanupSlideshow = function() {
    cancelPendingWork(false);
    stopAllActiveSounds();
    stopAllMediaIn(currLayer);
    stopAllMediaIn(prevLayer);
  };

  // ===== INTERACTIVE TRIGGERS, HYPERLINKS & MEDIA PLAYBACK =====
  function handleInteractiveTap(target) {
    if (!target || !target.closest) return false;

    // 1. Media audio/video tap toggle
    var mediaBox = target.closest('[data-media-toggle], .media-video-box');
    if (mediaBox && currLayer.contains(mediaBox)) {
      var spid = mediaBox.getAttribute('data-media-toggle') || mediaBox.getAttribute('data-spid');
      var mediaEl = mediaBox.querySelector('audio, video');
      if (mediaEl) {
        if (mediaEl.paused) {
          var p = mediaEl.play();
          if (p && p.catch) p.catch(function() {});
        } else {
          mediaEl.pause();
        }
        return true;
      }
    }

    // 2. Interactive Trigger sequence (interactiveSeq)
    var trigEl = target.closest('[data-trigger-spid]');
    if (trigEl && currLayer.contains(trigEl)) {
      var tSpid = trigEl.getAttribute('data-trigger-spid');
      var slideData = SLIDES[currentSlideIdx];
      var trigs = (slideData && slideData.timeline && slideData.timeline.triggers) || [];
      for (var i = 0; i < trigs.length; i++) {
        if (String(trigs[i].triggerSpid) === String(tSpid)) {
          var tSteps = trigs[i].steps || [];
          if (tSteps.length > 0) {
            var idx = triggerStepMap[tSpid] || 0;
            if (idx >= tSteps.length) idx = 0;
            triggerStepMap[tSpid] = idx + 1;
            runEffectList(currLayer, tSteps[idx], false);
            return true;
          }
        }
      }
    }

    // 3. Hyperlink (<a:hlinkClick>)
    var hlEl = target.closest('[data-hlink]');
    if (hlEl && currLayer.contains(hlEl)) {
      var val = hlEl.getAttribute('data-hlink') || '';
      if (val.indexOf('slide:') === 0) {
        var dest = parseInt(val.substring(6), 10);
        if (!isNaN(dest)) {
          window.jumpToSlide(dest, true);
          return true;
        }
      } else if (val.indexOf('show:') === 0) {
        var act = val.substring(5);
        if (act === 'nextslide') window.jumpToSlide(currentSlideIdx + 1, true);
        else if (act === 'previousslide') window.jumpToSlide(currentSlideIdx - 1, true);
        else if (act === 'firstslide') window.jumpToSlide(0, true);
        else if (act === 'lastslide') window.jumpToSlide(SLIDES.length - 1, true);
        else if (act === 'endshow' && window.AndroidBridge && window.AndroidBridge.onExitRequested) {
          window.AndroidBridge.onExitRequested();
        }
        return true;
      }
    }
    return false;
  }

  // ===== TOUCH, SWIPE & KEYBOARD NAVIGATION =====
  var startX = 0, startY = 0, lastX = 0, lastY = 0, moved = false, startTarget = null;

  viewport.addEventListener('touchstart', function(e) {
    if (e.touches.length === 1) {
      var t = e.touches[0];
      startX = lastX = t.clientX;
      startY = lastY = t.clientY;
      startTarget = e.target;
      moved = false;
    }
  }, { passive: true });

  viewport.addEventListener('touchmove', function(e) {
    if (e.touches.length === 1) {
      var t = e.touches[0];
      if (Math.abs(t.clientX - startX) > 12 || Math.abs(t.clientY - startY) > 12) moved = true;
      lastX = t.clientX;
      lastY = t.clientY;
    }
  }, { passive: true });

  viewport.addEventListener('touchend', function(e) {
    if (e.touches.length > 0) return;
    var dx = lastX - startX;
    var dy = lastY - startY;

    if (Math.abs(dx) > 52 && Math.abs(dx) > Math.abs(dy) * 1.3) {
      if (dx < 0) window.slideshowNext();
      else window.slideshowPrev();
      return;
    }

    if (!moved) {
      // Interactive Triggers, Media & Hyperlinks ALWAYS take priority over stage advance
      if (handleInteractiveTap(startTarget)) {
        e.stopPropagation();
        return;
      }
      var vw = viewport.clientWidth || window.innerWidth || 1;
      var vh = viewport.clientHeight || window.innerHeight || 1;
      var rx = startX / vw;
      var ry = startY / vh;
      // Top edge tap toggles floating HUD cleanly
      if (ry < 0.16) {
        if (window.AndroidBridge && window.AndroidBridge.onToggleHud) {
          window.AndroidBridge.onToggleHud();
        }
        return;
      }
      if (rx < 0.26) window.slideshowPrev();
      else window.slideshowNext();
    }
  }, { passive: true });

  window.addEventListener('keydown', function(e) {
    if (e.key === 'ArrowRight' || e.key === ' ' || e.key === 'PageDown' || e.key === 'Enter') {
      e.preventDefault();
      window.slideshowNext();
    } else if (e.key === 'ArrowLeft' || e.key === 'PageUp' || e.key === 'Backspace') {
      e.preventDefault();
      window.slideshowPrev();
    } else if (e.key === 'Escape') {
      if (window.AndroidBridge && window.AndroidBridge.onExitRequested) {
        window.AndroidBridge.onExitRequested();
      }
    }
  });

  // Boot initial slide immediately
  renderSlideAt(START_INDEX, { animateTransition: false, atEndState: false });
})();
</script>
</body>
</html>"""
  }
}
