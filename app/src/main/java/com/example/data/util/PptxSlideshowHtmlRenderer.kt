package com.example.data.util

import androidx.annotation.Keep

/**
 * 100% offline 60fps 3-Layer HTML5 + CSS3 + Canvas 2D + Web Animations API Slide Show engine
 * for Edu Office PowerPoint.
 *
 * - Zero CDN, zero external libraries.
 * - Dedicated 3-layer stage: #stage-bg (stationary background for Dynamic Content transitions),
 *   #slide-prev, #slide-curr, #flash-overlay, and single reusable #transition-canvas (cleared
 *   immediately after every transition to avoid RAM spikes on 50+ slide decks).
 * - Delegates all 3 PC Transition Groups + Web Audio Synth + FLIP Morph to [PptxTransitionJsEngine].
 * - Delegates all 4 PC Animation Groups + Motion Paths + Word/Letter Iteration + After-Effects
 *   to [PptxAnimationJsEngine].
 * - Deterministic Timeline State Machine with zero-flicker Entrance hide, fast-forward on rapid
 *   tap, exact Back-revert, Interactive Triggers, Hyperlinks, embedded Video/Audio, Auto-Advance,
 *   and full teardown cleanup.
 */
@Keep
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
  #stage-bg { z-index: 0; display: none; pointer-events: none; }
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
  #transition-canvas {
    position: absolute;
    inset: 0;
    width: ${canvasW}px;
    height: ${canvasH}px;
    display: none;
    pointer-events: none;
    z-index: 6;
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
    <div id="stage-bg" class="slide-layer"></div>
    <div id="slide-prev" class="slide-layer"></div>
    <div id="slide-curr" class="slide-layer"></div>
    <div id="flash-overlay"></div>
    <canvas id="transition-canvas" width="1" height="1"></canvas>
  </div>
</div>
<script>
${PptxTransitionJsEngine.JS_CODE}
${PptxAnimationJsEngine.JS_CODE}
(function() {
  var CANVAS_W = $canvasW;
  var CANVAS_H = $canvasH;
  var MEDIA_PREFIX = '${PptxHtmlRenderer.LOCAL_MEDIA_PREFIX}';
  var SLIDES = $safeJsonPayload;
  var START_INDEX = $safeStart;

  var viewport = document.getElementById('viewport');
  var scaler = document.getElementById('stage-scaler');
  var stageBg = document.getElementById('stage-bg');
  var prevLayer = document.getElementById('slide-prev');
  var currLayer = document.getElementById('slide-curr');
  var flashOverlay = document.getElementById('flash-overlay');
  var transitionCanvas = document.getElementById('transition-canvas');

  var currentSlideIdx = START_INDEX;
  var currentStep = 0;
  var totalSteps = 0;
  var isTransitioning = false;
  var activeAnims = [];
  var untilNextClickAnims = [];
  var activeTimers = [];
  var activeRafs = [];
  var untilNextClickRafs = [];
  var activeSounds = [];
  var triggerStepMap = {};
  var runtimeState = { pendingHideOnNextClick: [] };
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
    if (window.PptxTransitionEngine) {
      window.PptxTransitionEngine.cleanup(transitionCanvas);
    }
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

  function flushPendingClickActions() {
    if (runtimeState.pendingHideOnNextClick.length > 0) {
      for (var i = 0; i < runtimeState.pendingHideOnNextClick.length; i++) {
        var el = runtimeState.pendingHideOnNextClick[i];
        el.style.visibility = 'hidden';
        el.style.opacity = '0';
      }
      runtimeState.pendingHideOnNextClick = [];
    }
    for (var j = 0; j < untilNextClickAnims.length; j++) {
      try { untilNextClickAnims[j].cancel(); } catch (e) {}
    }
    untilNextClickAnims = [];
    for (var k = 0; k < untilNextClickRafs.length; k++) {
      cancelAnimationFrame(untilNextClickRafs[k]);
    }
    untilNextClickRafs = [];
  }

  function cancelPendingWork(keepInfinite) {
    clearAutoAdvance();
    if (window.PptxTransitionEngine) {
      window.PptxTransitionEngine.stopCanvas(transitionCanvas);
    }
    for (var i = 0; i < activeTimers.length; i++) {
      clearTimeout(activeTimers[i]);
    }
    activeTimers = [];
    for (var r = 0; r < activeRafs.length; r++) {
      cancelAnimationFrame(activeRafs[r]);
    }
    activeRafs = [];
    if (!keepInfinite) {
      for (var u = 0; u < untilNextClickRafs.length; u++) {
        cancelAnimationFrame(untilNextClickRafs[u]);
      }
      untilNextClickRafs = [];
      for (var a = 0; a < untilNextClickAnims.length; a++) {
        try { untilNextClickAnims[a].cancel(); } catch (e) {}
      }
      untilNextClickAnims = [];
      runtimeState.pendingHideOnNextClick = [];
    }
    var kept = [];
    for (var j = 0; j < activeAnims.length; j++) {
      var anim = activeAnims[j];
      try {
        var isInf = anim && anim.__isInfinite;
        if (keepInfinite && isInf) {
          kept.push(anim);
        } else {
          anim.cancel();
        }
      } catch (e) {}
    }
    activeAnims = kept;
    isTransitioning = false;
  }

  function finishRunningAnimations() {
    var hadRunning = isTransitioning || activeTimers.length > 0;
    for (var i = 0; i < activeAnims.length; i++) {
      var a = activeAnims[i];
      if (!a || a.__isInfinite) continue;
      if (a.playState === 'running' || a.playState === 'pending') {
        hadRunning = true;
        try { a.finish(); } catch (e) { try { a.cancel(); } catch (e2) {} }
      }
    }
    if (isTransitioning) {
      if (window.PptxTransitionEngine) {
        window.PptxTransitionEngine.stopCanvas(transitionCanvas);
      }
      prevLayer.style.display = 'none';
      stageBg.style.display = 'none';
      currLayer.style.opacity = '1';
      currLayer.style.transform = '';
      currLayer.style.clipPath = '';
      isTransitioning = false;
    }
    return hadRunning;
  }

  function safeAnimate(el, keyframes, opts, onFinish) {
    if (!el || typeof el.animate !== 'function') {
      if (onFinish) onFinish();
      return null;
    }
    try {
      var anim = el.animate(keyframes, opts);
      var isInf = opts && opts.iterations === Infinity;
      anim.__isInfinite = isInf;
      if (opts && opts.untilNextClick) {
        untilNextClickAnims.push(anim);
      } else {
        activeAnims.push(anim);
      }
      anim.onfinish = function() {
        var idx = activeAnims.indexOf(anim);
        if (idx >= 0) activeAnims.splice(idx, 1);
        if (onFinish) onFinish();
      };
      anim.oncancel = function() {
        var idx = activeAnims.indexOf(anim);
        if (idx >= 0) activeAnims.splice(idx, 1);
      };
      return anim;
    } catch (e) {
      if (onFinish) onFinish();
      return null;
    }
  }

  function registerRaf(rafId, isUntilNextClick) {
    if (isUntilNextClick) untilNextClickRafs.push(rafId);
    else activeRafs.push(rafId);
  }

  var engineDeps = {
    CANVAS_W: CANVAS_W,
    CANVAS_H: CANVAS_H,
    safeAnimate: safeAnimate,
    registerRaf: registerRaf,
    playSoundFile: playSoundFile
  };

  function markInteractiveElements(container, tl) {
    if (!tl || !tl.triggers) return;
    for (var i = 0; i < tl.triggers.length; i++) {
      var spid = tl.triggers[i].triggerSpid;
      if (!spid) continue;
      var el = container.querySelector('.el-box[data-spid="' + spid + '"]');
      if (el) {
        el.classList.add('is-trigger');
        el.setAttribute('data-trigger-spid', spid);
      }
    }
  }

  // Zero-flicker Entrance target pre-hiding before slide becomes visible
  function collectAllInitialEntranceTargets(container, tl) {
    if (!tl) return;
    var firstActionByKey = {};
    function inspectList(list) {
      if (!list) return;
      for (var i = 0; i < list.length; i++) {
        var fx = list[i];
        var key = fx.spid + '|' + (fx.paraStart != null ? fx.paraStart : '*') + '|' + (fx.paraEnd != null ? fx.paraEnd : '*');
        if (!firstActionByKey[key]) {
          firstActionByKey[key] = fx;
        }
      }
    }
    inspectList(tl.auto);
    var steps = tl.steps || [];
    for (var s = 0; s < steps.length; s++) inspectList(steps[s]);
    var trigs = tl.triggers || [];
    for (var t = 0; t < trigs.length; t++) {
      var tSteps = trigs[t].steps || [];
      for (var ts = 0; ts < tSteps.length; ts++) inspectList(tSteps[ts]);
    }
    for (var k in firstActionByKey) {
      if (!Object.prototype.hasOwnProperty.call(firstActionByKey, k)) continue;
      var firstFx = firstActionByKey[k];
      if (firstFx.cls === 'entr') {
        var targets = window.PptxAnimationEngine.resolveTargets(container, firstFx);
        for (var j = 0; j < targets.length; j++) {
          targets[j].style.visibility = 'hidden';
          targets[j].style.opacity = '0';
        }
      }
    }
  }

  function runEffectList(container, effectList, instant, onAllDone) {
    if (!effectList || effectList.length === 0) {
      if (onAllDone) onAllDone();
      return;
    }
    if (instant) {
      for (var i = 0; i < effectList.length; i++) {
        window.PptxAnimationEngine.playSingleEffect(container, effectList[i], true, engineDeps, runtimeState);
      }
      if (onAllDone) onAllDone();
      return;
    }

    // Group effects into sequential waves split by trig === 'after'
    var waves = [];
    for (var k = 0; k < effectList.length; k++) {
      var fx = effectList[k];
      if (waves.length === 0 || fx.trig === 'after') {
        waves.push([fx]);
      } else {
        waves[waves.length - 1].push(fx);
      }
    }

    function runWave(waveIdx) {
      if (waveIdx >= waves.length) {
        if (onAllDone) onAllDone();
        return;
      }
      var wave = waves[waveIdx];
      var pending = wave.length;
      var waveDone = function() {
        pending--;
        if (pending <= 0) runWave(waveIdx + 1);
      };
      for (var w = 0; w < wave.length; w++) {
        (function(effect) {
          var delay = Math.max(0, effect.delay || 0);
          if (delay > 0) {
            var tid = setTimeout(function() {
              window.PptxAnimationEngine.playSingleEffect(container, effect, false, engineDeps, runtimeState, waveDone);
            }, delay);
            activeTimers.push(tid);
          } else {
            window.PptxAnimationEngine.playSingleEffect(container, effect, false, engineDeps, runtimeState, waveDone);
          }
        })(wave[w]);
      }
    }
    runWave(0);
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
    runtimeState.pendingHideOnNextClick = [];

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
        if (s > 0) flushPendingClickActions();
        runEffectList(currLayer, tl.steps[s], true);
      }
    }

    notifyHostState();

    var afterTransition = function() {
      isTransitioning = false;
      if (!atEndState) {
        runEffectList(currLayer, tl.auto, false, function() {
          if (currentStep >= totalSteps) scheduleAutoAdvanceIfNeeded();
        });
      }
    };

    if (useTransition && window.PptxTransitionEngine) {
      isTransitioning = true;
      window.PptxTransitionEngine.play(
        stageBg, prevLayer, currLayer, transitionCanvas, flashOverlay,
        tr, isBackward, engineDeps, afterTransition
      );
    } else {
      afterTransition();
    }
  }

  // Deterministically revert slide to exact stepIndex (zero visual artifacts)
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
      if (s > 0) flushPendingClickActions();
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
    flushPendingClickActions();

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
    finishRunningAnimations();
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

    // 1. Embedded Video box -> native Android hardware VideoView overlay
    var videoBox = target.closest('.media-video-box');
    if (videoBox && currLayer.contains(videoBox)) {
      var vFile = videoBox.getAttribute('data-video-file') || '';
      var vLoop = videoBox.getAttribute('data-video-loop') === '1';
      var vMute = videoBox.getAttribute('data-video-mute') === '1';
      if (vFile && window.AndroidBridge && window.AndroidBridge.onPlayEmbeddedVideo) {
        window.AndroidBridge.onPlayEmbeddedVideo(vFile, vLoop, vMute);
        return true;
      }
    }

    // 2. Embedded Audio tap toggle
    var mediaBox = target.closest('[data-media-toggle]');
    if (mediaBox && currLayer.contains(mediaBox)) {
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

    // 3. Interactive Trigger sequence (interactiveSeq)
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

    // 4. Hyperlink (<a:hlinkClick>)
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
      if (handleInteractiveTap(startTarget)) {
        e.stopPropagation();
        return;
      }
      var vw = viewport.clientWidth || window.innerWidth || 1;
      var vh = viewport.clientHeight || window.innerHeight || 1;
      var rx = startX / vw;
      var ry = startY / vh;
      if (ry < 0.16) {
        if (window.AndroidBridge && window.AndroidBridge.onToggleHud) {
          window.AndroidBridge.onToggleHud();
        }
        return;
      }
      if (rx < 0.26) window.slideshowPrev();
      else {
        var curSlide = SLIDES[currentSlideIdx];
        var curTr = (curSlide && curSlide.transition) || { advClick: true };
        var canClickAdvanceSlide = curTr.advClick !== false;
        if (currentStep < totalSteps || canClickAdvanceSlide) {
          window.slideshowNext();
        }
      }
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

  renderSlideAt(START_INDEX, { animateTransition: false, atEndState: false });
})();
</script>
</body>
</html>"""
  }

  /**
   * Renders a self-contained 100% offline 60fps inline preview document for the Editor Stage:
   * - [previewMode] == "transition": plays the current slide's exact Transition from the previous slide
   *   (or a subtle slate backdrop when on Slide 1) directly on the stage, then notifies host.
   * - [previewMode] == "animations": plays the slide's animation timeline sequentially from
   *   [startEffectIndex] (auto-playing every click step without pausing) directly on the stage,
   *   then notifies host.
   */
  fun renderEditorPreviewDocument(
    deck: PptxDeckDocument,
    slideIndex: Int,
    previewMode: String, // "transition" | "animations" | "sound"
    startEffectIndex: Int = 0,
    soundPresetOnly: String? = null,
  ): String {
    val canvasW = deck.canvasWidthPx
    val canvasH = deck.canvasHeightPx
    val safeIdx = slideIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
    val currSlide = deck.slides[safeIdx]
    val prevSlide = if (safeIdx > 0) deck.slides[safeIdx - 1] else null

    val currBg = PptxHtmlRenderer.buildBackgroundCss(currSlide.background)
    val currHtml = PptxHtmlRenderer.renderSlideElementsHtml(deck, currSlide, isInteractiveSlideshow = false)
    val prevBg = prevSlide?.let { PptxHtmlRenderer.buildBackgroundCss(it.background) }
      ?: "background: linear-gradient(135deg, #1E293B 0%, #334155 100%);"
    val prevHtml = prevSlide?.let { PptxHtmlRenderer.renderSlideElementsHtml(deck, it, isInteractiveSlideshow = false) }
      ?: """<div class="el-box" style="left:0;top:0;width:${canvasW}px;height:${canvasH}px;display:flex;align-items:center;justify-content:center;color:rgba(255,255,255,0.45);font-size:32px;font-weight:700;">Trang trước</div>"""

    val payload = buildString(4096) {
      append("{\"prevBg\":"); appendJsonQuoted(this, prevBg)
      append(",\"prevHtml\":"); appendJsonQuoted(this, prevHtml)
      append(",\"currBg\":"); appendJsonQuoted(this, currBg)
      append(",\"currHtml\":"); appendJsonQuoted(this, currHtml)
      append(",\"transition\":"); currSlide.transition.appendJsonTo(this)
      append(",\"timeline\":"); currSlide.timeline.appendJsonTo(this)
      append(",\"mode\":"); appendJsonQuoted(this, previewMode)
      append(",\"startIdx\":").append(startEffectIndex.coerceAtLeast(0))
      if (!soundPresetOnly.isNullOrBlank()) {
        append(",\"soundOnly\":"); appendJsonQuoted(this, soundPresetOnly)
      }
      append('}')
    }
      .replace("</", "<\\/")
      .replace("\u2028", "\\u2028")
      .replace("\u2029", "\\u2029")

    return """<!DOCTYPE html>
<html lang="vi">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
<style>
  * { box-sizing: border-box; }
  html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #0F172A; font-family: -apple-system, 'Roboto', 'Segoe UI', 'Noto Sans', Arial, sans-serif; }
  #viewport { position: relative; width: 100%; height: 100%; display: flex; align-items: center; justify-content: center; overflow: hidden; }
  #stage-scaler { position: relative; width: ${canvasW}px; height: ${canvasH}px; transform-origin: center center; perspective: 1400px; overflow: hidden; }
  .slide-layer { position: absolute; inset: 0; width: ${canvasW}px; height: ${canvasH}px; overflow: hidden; transform-style: preserve-3d; backface-visibility: hidden; will-change: transform, opacity, clip-path; }
  #stage-bg { z-index: 0; display: none; }
  #slide-prev { z-index: 1; display: none; }
  #slide-curr { z-index: 2; }
  #flash-overlay { position: absolute; inset: 0; opacity: 0; pointer-events: none; z-index: 5; }
  #transition-canvas { position: absolute; inset: 0; width: ${canvasW}px; height: ${canvasH}px; display: none; pointer-events: none; z-index: 6; }
  .el-box { position: absolute; transform-origin: center center; will-change: transform, opacity, clip-path; }
  .shape-svg { position: absolute; inset: 0; width: 100%; height: 100%; overflow: visible; }
  .shape-text { position: absolute; inset: 0; display: flex; flex-direction: column; overflow: hidden; word-break: break-word; }
  .para { margin: 0; padding: 0; line-height: 1.24; }
  .pptx-table { width: 100%; height: 100%; border-collapse: collapse; table-layout: fixed; }
</style>
</head>
<body>
<div id="viewport">
  <div id="stage-scaler">
    <div id="stage-bg" class="slide-layer"></div>
    <div id="slide-prev" class="slide-layer"></div>
    <div id="slide-curr" class="slide-layer"></div>
    <div id="flash-overlay"></div>
    <canvas id="transition-canvas" width="1" height="1"></canvas>
  </div>
</div>
<script>
${PptxTransitionJsEngine.JS_CODE}
${PptxAnimationJsEngine.JS_CODE}
(function() {
  var CANVAS_W = $canvasW;
  var CANVAS_H = $canvasH;
  var MEDIA_PREFIX = '${PptxHtmlRenderer.LOCAL_MEDIA_PREFIX}';
  var DATA = $payload;
  var viewport = document.getElementById('viewport');
  var scaler = document.getElementById('stage-scaler');
  var stageBg = document.getElementById('stage-bg');
  var prevLayer = document.getElementById('slide-prev');
  var currLayer = document.getElementById('slide-curr');
  var flashOverlay = document.getElementById('flash-overlay');
  var transitionCanvas = document.getElementById('transition-canvas');
  var activeAnims = [], activeTimers = [], activeRafs = [], activeSounds = [];
  var runtimeState = { pendingHideOnNextClick: [] };

  function fit() {
    var vw = viewport.clientWidth || window.innerWidth || 360;
    var vh = viewport.clientHeight || window.innerHeight || 200;
    var s = Math.min(vw / CANVAS_W, vh / CANVAS_H);
    scaler.style.transform = 'scale(' + s.toFixed(5) + ')';
  }
  window.addEventListener('resize', fit);
  fit();

  function doneNotify() {
    setTimeout(function() {
      if (window.PreviewBridge && window.PreviewBridge.onPreviewFinished) {
        window.PreviewBridge.onPreviewFinished();
      }
    }, 350);
  }

  function safeAnimate(el, kf, opts, onFinish) {
    if (!el || typeof el.animate !== 'function') { if (onFinish) onFinish(); return null; }
    try {
      var safeOpts = Object.assign({}, opts);
      if (safeOpts.iterations === Infinity) safeOpts.iterations = 2;
      var a = el.animate(kf, safeOpts);
      activeAnims.push(a);
      a.onfinish = function() { if (onFinish) onFinish(); };
      return a;
    } catch (e) { if (onFinish) onFinish(); return null; }
  }

  function playSoundFile(fileName) {
    if (!fileName) return;
    try {
      var audio = new Audio(MEDIA_PREFIX + fileName);
      activeSounds.push(audio);
      var p = audio.play();
      if (p && p.catch) p.catch(function() {});
    } catch (e) {}
  }

  var deps = {
    CANVAS_W: CANVAS_W,
    CANVAS_H: CANVAS_H,
    safeAnimate: safeAnimate,
    registerRaf: function(id) { activeRafs.push(id); },
    playSoundFile: playSoundFile
  };

  window.stopPreview = function() {
    for (var i = 0; i < activeTimers.length; i++) clearTimeout(activeTimers[i]);
    for (var r = 0; r < activeRafs.length; r++) cancelAnimationFrame(activeRafs[r]);
    for (var j = 0; j < activeAnims.length; j++) { try { activeAnims[j].cancel(); } catch (e) {} }
    for (var s = 0; s < activeSounds.length; s++) { try { activeSounds[s].pause(); } catch (e) {} }
    if (window.PptxTransitionEngine) window.PptxTransitionEngine.cleanup(transitionCanvas);
  };

  currLayer.setAttribute('style', DATA.currBg);
  currLayer.innerHTML = DATA.currHtml;

  if (DATA.mode === 'sound' && DATA.soundOnly) {
    if (window.PptxTransitionEngine) window.PptxTransitionEngine.playSoundPreset(DATA.soundOnly);
    doneNotify();
    return;
  }

  if (DATA.mode === 'transition') {
    prevLayer.setAttribute('style', DATA.prevBg);
    prevLayer.innerHTML = DATA.prevHtml;
    prevLayer.style.display = 'block';
    setTimeout(function() {
      if (window.PptxTransitionEngine) {
        window.PptxTransitionEngine.play(stageBg, prevLayer, currLayer, transitionCanvas, flashOverlay, DATA.transition, false, deps, doneNotify);
      } else {
        doneNotify();
      }
    }, 60);
    return;
  }

  // Animations preview (plays all main effects sequentially from DATA.startIdx)
  var tl = DATA.timeline || { auto: [], steps: [] };
  var flat = [];
  if (tl.auto) for (var a = 0; a < tl.auto.length; a++) flat.push(tl.auto[a]);
  if (tl.steps) {
    for (var st = 0; st < tl.steps.length; st++) {
      var list = tl.steps[st] || [];
      for (var k = 0; k < list.length; k++) flat.push(list[k]);
    }
  }
  if (flat.length === 0) { doneNotify(); return; }

  // Pre-hide entrance targets first
  var firstByKey = {};
  for (var f = 0; f < flat.length; f++) {
    var fx0 = flat[f];
    var key = fx0.spid + '|' + (fx0.paraStart != null ? fx0.paraStart : '*') + '|' + (fx0.paraEnd != null ? fx0.paraEnd : '*');
    if (!firstByKey[key]) firstByKey[key] = fx0;
  }
  for (var k0 in firstByKey) {
    if (firstByKey[k0].cls === 'entr') {
      var tgts = window.PptxAnimationEngine.resolveTargets(currLayer, firstByKey[k0]);
      for (var t0 = 0; t0 < tgts.length; t0++) {
        tgts[t0].style.visibility = 'hidden';
        tgts[t0].style.opacity = '0';
      }
    }
  }

  var startIdx = Math.min(DATA.startIdx || 0, Math.max(0, flat.length - 1));
  for (var pre = 0; pre < startIdx; pre++) {
    window.PptxAnimationEngine.playSingleEffect(currLayer, flat[pre], true, deps, runtimeState);
  }

  // Build waves from startIdx onwards
  var waves = [];
  for (var idx = startIdx; idx < flat.length; idx++) {
    var fx = flat[idx];
    if (waves.length === 0 || fx.trig === 'click' || fx.trig === 'after') {
      waves.push([fx]);
    } else {
      waves[waves.length - 1].push(fx);
    }
  }

  function runWave(wIdx) {
    if (wIdx >= waves.length) { doneNotify(); return; }
    var wave = waves[wIdx];
    var rem = wave.length;
    var onOne = function() {
      rem--;
      if (rem <= 0) {
        var tid = setTimeout(function() { runWave(wIdx + 1); }, 180);
        activeTimers.push(tid);
      }
    };
    for (var wi = 0; wi < wave.length; wi++) {
      (function(ef) {
        var d = Math.max(0, ef.delay || 0);
        if (d > 0) {
          activeTimers.push(setTimeout(function() {
            window.PptxAnimationEngine.playSingleEffect(currLayer, ef, false, deps, runtimeState, onOne);
          }, d));
        } else {
          window.PptxAnimationEngine.playSingleEffect(currLayer, ef, false, deps, runtimeState, onOne);
        }
      })(wave[wi]);
    }
  }
  setTimeout(function() { runWave(0); }, 80);
})();
</script>
</body>
</html>"""
  }
}
