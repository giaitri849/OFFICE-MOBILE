package com.example.data.util

import androidx.annotation.Keep

/**
 * 100% offline 60fps JavaScript Transition & Web Audio Synthesizer Engine for Edu Office PowerPoint.
 * Embedded inside both the Fullscreen Slide Show WebView and Normal View inline Preview WebView.
 *
 * Architecture:
 * - Zero CDN, zero external scripts.
 * - Single reusable #transition-canvas cleared immediately after every transition (`width=1; height=1`)
 *   to guarantee zero memory leaks on 50+ slide decks.
 * - Offline DOM-to-Canvas rasterizer (`<= 768px` max dimension) so Canvas 2D Mesh/Tile Slicer effects
 *   (Curtains, Fracture, Vortex, Honeycomb, Shred, Glitter, Ripple, Wind, Prestige, Crush, Peel Off,
 *   Page Curl Single/Double, Airplane, Origami, Dissolve, Checker, Blinds, Comb, Random Bars, Strips,
 *   Wedge, Wheel/Clock) run at silky 60fps with zero CORS taint.
 * - CSS 3D Transforms for Cube, Box, Doors, Flip, Switch, Gallery, Fall Over, Drape, Newsflash, Prism.
 * - Dynamic Content 3-layer mode (#stage-bg stationary while #slide-prev / #slide-curr move) for
 *   Pan, Ferris, Conveyor, Rotate, Window, Orbit, Fly Through.
 * - FLIP Morph supporting `byObject`, `byWord`, and `byChar` across `!!name`, `spid`, and identical text.
 */
@Keep
object PptxTransitionJsEngine {

  val JS_CODE: String = """
(function() {
  var audioCtx = null;
  var activeOscNodes = [];
  var activeCanvasRaf = 0;

  function ensureAudioCtx() {
    try {
      var Ctx = window.AudioContext || window.webkitAudioContext;
      if (!Ctx) return null;
      if (!audioCtx) audioCtx = new Ctx();
      if (audioCtx.state === 'suspended' && audioCtx.resume) {
        audioCtx.resume().catch(function() {});
      }
      return audioCtx;
    } catch (e) {
      return null;
    }
  }

  function stopSynthSounds() {
    for (var i = 0; i < activeOscNodes.length; i++) {
      try { activeOscNodes[i].stop(); } catch (e) {}
    }
    activeOscNodes = [];
  }

  function makeNoiseBuffer(ctx, durationSec) {
    var sr = ctx.sampleRate || 22050;
    var len = Math.max(256, Math.floor(sr * durationSec));
    var buf = ctx.createBuffer(1, len, sr);
    var data = buf.getChannelData(0);
    for (var i = 0; i < len; i++) data[i] = Math.random() * 2 - 1;
    return buf;
  }

  function playSoundPreset(preset) {
    if (!preset) return;
    var ctx = ensureAudioCtx();
    if (!ctx) return;
    try {
      var now = ctx.currentTime;
      if (preset === 'click') {
        var osc = ctx.createOscillator();
        var g = ctx.createGain();
        osc.type = 'triangle';
        osc.frequency.setValueAtTime(1100, now);
        osc.frequency.exponentialRampToValueAtTime(220, now + 0.045);
        g.gain.setValueAtTime(0.18, now);
        g.gain.exponentialRampToValueAtTime(0.001, now + 0.05);
        osc.connect(g); g.connect(ctx.destination);
        osc.start(now); osc.stop(now + 0.055);
        activeOscNodes.push(osc);
      } else if (preset === 'chime') {
        var freqs = [587.33, 880, 1174.66];
        for (var i = 0; i < freqs.length; i++) {
          var o = ctx.createOscillator();
          var gn = ctx.createGain();
          o.type = 'sine';
          var st = now + i * 0.07;
          o.frequency.setValueAtTime(freqs[i], st);
          gn.gain.setValueAtTime(0.001, st);
          gn.gain.linearRampToValueAtTime(0.11, st + 0.02);
          gn.gain.exponentialRampToValueAtTime(0.001, st + 0.55);
          o.connect(gn); gn.connect(ctx.destination);
          o.start(st); o.stop(st + 0.6);
          activeOscNodes.push(o);
        }
      } else if (preset === 'whoosh' || preset === 'breeze') {
        var dur = preset === 'breeze' ? 0.55 : 0.32;
        var src = ctx.createBufferSource();
        src.buffer = makeNoiseBuffer(ctx, dur);
        var flt = ctx.createBiquadFilter();
        flt.type = 'bandpass';
        flt.frequency.setValueAtTime(preset === 'breeze' ? 420 : 280, now);
        flt.frequency.exponentialRampToValueAtTime(preset === 'breeze' ? 1400 : 2200, now + dur * 0.45);
        flt.frequency.exponentialRampToValueAtTime(320, now + dur);
        flt.Q.value = preset === 'breeze' ? 2.4 : 1.4;
        var gW = ctx.createGain();
        gW.gain.setValueAtTime(0.001, now);
        gW.gain.linearRampToValueAtTime(preset === 'breeze' ? 0.12 : 0.18, now + dur * 0.35);
        gW.gain.exponentialRampToValueAtTime(0.001, now + dur);
        src.connect(flt); flt.connect(gW); gW.connect(ctx.destination);
        src.start(now); src.stop(now + dur + 0.02);
        activeOscNodes.push(src);
      } else if (preset === 'camera') {
        for (var k = 0; k < 2; k++) {
          var s = ctx.createBufferSource();
          s.buffer = makeNoiseBuffer(ctx, 0.045);
          var f = ctx.createBiquadFilter();
          f.type = 'highpass'; f.frequency.value = 1600;
          var gc = ctx.createGain();
          var t0 = now + k * 0.07;
          gc.gain.setValueAtTime(0.22, t0);
          gc.gain.exponentialRampToValueAtTime(0.001, t0 + 0.04);
          s.connect(f); f.connect(gc); gc.connect(ctx.destination);
          s.start(t0); s.stop(t0 + 0.045);
          activeOscNodes.push(s);
        }
      } else if (preset === 'applause') {
        var sa = ctx.createBufferSource();
        sa.buffer = makeNoiseBuffer(ctx, 0.85);
        var fa = ctx.createBiquadFilter();
        fa.type = 'bandpass'; fa.frequency.value = 1150; fa.Q.value = 0.8;
        var ga = ctx.createGain();
        ga.gain.setValueAtTime(0.01, now);
        ga.gain.linearRampToValueAtTime(0.16, now + 0.12);
        ga.gain.setValueAtTime(0.14, now + 0.55);
        ga.gain.exponentialRampToValueAtTime(0.001, now + 0.85);
        sa.connect(fa); fa.connect(ga); ga.connect(ctx.destination);
        sa.start(now); sa.stop(now + 0.88);
        activeOscNodes.push(sa);
      } else if (preset === 'laser') {
        var ol = ctx.createOscillator();
        var gl = ctx.createGain();
        ol.type = 'sawtooth';
        ol.frequency.setValueAtTime(1750, now);
        ol.frequency.exponentialRampToValueAtTime(160, now + 0.24);
        gl.gain.setValueAtTime(0.12, now);
        gl.gain.exponentialRampToValueAtTime(0.001, now + 0.25);
        ol.connect(gl); gl.connect(ctx.destination);
        ol.start(now); ol.stop(now + 0.26);
        activeOscNodes.push(ol);
      } else if (preset === 'drumroll') {
        for (var d = 0; d < 9; d++) {
          var sd = ctx.createBufferSource();
          sd.buffer = makeNoiseBuffer(ctx, 0.045);
          var fd = ctx.createBiquadFilter();
          fd.type = 'lowpass'; fd.frequency.value = 520;
          var gd = ctx.createGain();
          var td = now + d * 0.065;
          gd.gain.setValueAtTime(0.09 + d * 0.012, td);
          gd.gain.exponentialRampToValueAtTime(0.001, td + 0.042);
          sd.connect(fd); fd.connect(gd); gd.connect(ctx.destination);
          sd.start(td); sd.stop(td + 0.046);
          activeOscNodes.push(sd);
        }
      } else if (preset === 'arrow' || preset === 'wind') {
        var durA = preset === 'wind' ? 0.72 : 0.24;
        var sa2 = ctx.createBufferSource();
        sa2.buffer = makeNoiseBuffer(ctx, durA);
        var fa2 = ctx.createBiquadFilter();
        fa2.type = 'bandpass';
        fa2.frequency.setValueAtTime(preset === 'wind' ? 340 : 1400, now);
        fa2.frequency.exponentialRampToValueAtTime(preset === 'wind' ? 1600 : 280, now + durA);
        fa2.Q.value = preset === 'wind' ? 1.8 : 2.6;
        var ga2 = ctx.createGain();
        ga2.gain.setValueAtTime(0.001, now);
        ga2.gain.linearRampToValueAtTime(0.18, now + durA * 0.28);
        ga2.gain.exponentialRampToValueAtTime(0.001, now + durA);
        sa2.connect(fa2); fa2.connect(ga2); ga2.connect(ctx.destination);
        sa2.start(now); sa2.stop(now + durA + 0.02);
        activeOscNodes.push(sa2);
      } else if (preset === 'cash' || preset === 'coin') {
        var cFreqs = preset === 'cash' ? [1046.5, 1318.5, 2093] : [987.77, 1318.51];
        for (var ci = 0; ci < cFreqs.length; ci++) {
          var oc = ctx.createOscillator();
          var gcn = ctx.createGain();
          oc.type = 'sine';
          var cst = now + ci * 0.065;
          oc.frequency.setValueAtTime(cFreqs[ci], cst);
          gcn.gain.setValueAtTime(0.14, cst);
          gcn.gain.exponentialRampToValueAtTime(0.001, cst + 0.34);
          oc.connect(gcn); gcn.connect(ctx.destination);
          oc.start(cst); oc.stop(cst + 0.36);
          activeOscNodes.push(oc);
        }
      } else if (preset === 'explosion') {
        var se = ctx.createBufferSource();
        se.buffer = makeNoiseBuffer(ctx, 0.75);
        var fe = ctx.createBiquadFilter();
        fe.type = 'lowpass';
        fe.frequency.setValueAtTime(620, now);
        fe.frequency.exponentialRampToValueAtTime(80, now + 0.7);
        var ge = ctx.createGain();
        ge.gain.setValueAtTime(0.28, now);
        ge.gain.exponentialRampToValueAtTime(0.001, now + 0.74);
        se.connect(fe); fe.connect(ge); ge.connect(ctx.destination);
        se.start(now); se.stop(now + 0.76);
        activeOscNodes.push(se);
      } else if (preset === 'push') {
        var op = ctx.createOscillator();
        var gp = ctx.createGain();
        op.type = 'sine';
        op.frequency.setValueAtTime(220, now);
        op.frequency.exponentialRampToValueAtTime(480, now + 0.16);
        gp.gain.setValueAtTime(0.14, now);
        gp.gain.exponentialRampToValueAtTime(0.001, now + 0.18);
        op.connect(gp); gp.connect(ctx.destination);
        op.start(now); op.stop(now + 0.2);
        activeOscNodes.push(op);
      } else if (preset === 'typewriter') {
        for (var ti2 = 0; ti2 < 4; ti2++) {
          var st2 = ctx.createBufferSource();
          st2.buffer = makeNoiseBuffer(ctx, 0.025);
          var ft2 = ctx.createBiquadFilter();
          ft2.type = 'highpass'; ft2.frequency.value = 1800;
          var gt2 = ctx.createGain();
          var tt2 = now + ti2 * 0.075;
          gt2.gain.setValueAtTime(0.18, tt2);
          gt2.gain.exponentialRampToValueAtTime(0.001, tt2 + 0.024);
          st2.connect(ft2); ft2.connect(gt2); gt2.connect(ctx.destination);
          st2.start(tt2); st2.stop(tt2 + 0.028);
          activeOscNodes.push(st2);
        }
      }
    } catch (e) {}
  }

  function clearCanvas(canvasEl) {
    if (activeCanvasRaf) {
      cancelAnimationFrame(activeCanvasRaf);
      activeCanvasRaf = 0;
    }
    if (!canvasEl) return;
    canvasEl.style.display = 'none';
    try {
      var ctx = canvasEl.getContext('2d');
      if (ctx) ctx.clearRect(0, 0, canvasEl.width, canvasEl.height);
    } catch (e) {}
    canvasEl.width = 1;
    canvasEl.height = 1;
  }

  // Lightweight 100% offline DOM-to-Canvas rasterizer (<= 768px max dim, zero CORS taint)
  function snapshotLayerToCanvas(layerEl, logicalW, logicalH, outW, outH) {
    var off = document.createElement('canvas');
    off.width = outW;
    off.height = outH;
    var ctx = off.getContext('2d');
    if (!ctx) return off;

    var sx = outW / (logicalW || 1);
    var sy = outH / (logicalH || 1);

    // 1. Background fill / gradient
    var bgColor = '#FFFFFF';
    var styleAttr = layerEl.getAttribute('style') || '';
    var bgMatch = styleAttr.match(/background-color\s*:\s*([^;]+)/i);
    if (bgMatch) bgColor = bgMatch[1].trim();
    ctx.fillStyle = bgColor;
    ctx.fillRect(0, 0, outW, outH);

    var gradMatch = styleAttr.match(/linear-gradient\(([^)]+)\)/i);
    if (gradMatch) {
      var colors = gradMatch[1].match(/#[0-9a-fA-F]{3,8}|rgba?\([^)]+\)/g);
      if (colors && colors.length >= 2) {
        var lg = ctx.createLinearGradient(0, 0, outW, outH);
        for (var gi = 0; gi < colors.length; gi++) {
          lg.addColorStop(gi / (colors.length - 1), colors[gi]);
        }
        ctx.fillStyle = lg;
        ctx.fillRect(0, 0, outW, outH);
      }
    }

    // 2. Render visible slide elements in z-order
    var boxes = layerEl.querySelectorAll('.el-box');
    for (var i = 0; i < boxes.length; i++) {
      var box = boxes[i];
      if (box.style.visibility === 'hidden' || box.style.opacity === '0' || box.style.display === 'none') continue;
      var bx = (parseFloat(box.style.left) || 0) * sx;
      var by = (parseFloat(box.style.top) || 0) * sy;
      var bw = (parseFloat(box.style.width) || 0) * sx;
      var bh = (parseFloat(box.style.height) || 0) * sy;
      if (bw <= 0 || bh <= 0) continue;

      ctx.save();
      var rot = parseFloat(box.getAttribute('data-base-rot') || '0') || 0;
      if (rot) {
        ctx.translate(bx + bw * 0.5, by + bh * 0.5);
        ctx.rotate(rot * Math.PI / 180);
        ctx.translate(-(bx + bw * 0.5), -(by + bh * 0.5));
      }

      // Draw embedded <img> if already loaded
      var img = box.querySelector('img');
      if (img && img.complete && img.naturalWidth > 0) {
        try { ctx.drawImage(img, bx, by, bw, bh); } catch (e) {}
      } else {
        // Draw SVG shape fill if present
        var svgShape = box.querySelector('svg path, svg rect, svg ellipse, svg polygon');
        if (svgShape) {
          var fill = svgShape.getAttribute('fill');
          if (fill && fill !== 'none' && fill.indexOf('url(') !== 0) {
            ctx.fillStyle = fill;
            ctx.fillRect(bx, by, bw, bh);
          }
          var stroke = svgShape.getAttribute('stroke');
          if (stroke && stroke !== 'none') {
            ctx.strokeStyle = stroke;
            ctx.lineWidth = Math.max(1, sx * 1.5);
            ctx.strokeRect(bx, by, bw, bh);
          }
        }
        // Draw table cells if present
        var table = box.querySelector('table');
        if (table) {
          ctx.fillStyle = 'rgba(241,245,249,0.92)';
          ctx.fillRect(bx, by, bw, bh);
          ctx.strokeStyle = '#94A3B8';
          ctx.lineWidth = 1;
          ctx.strokeRect(bx, by, bw, bh);
        }
      }

      // Draw crisp text summary inside text boxes
      var textWrap = box.querySelector('.shape-text');
      if (textWrap) {
        var paras = textWrap.querySelectorAll('.para');
        var curY = by + Math.max(4, bh * 0.08);
        for (var p = 0; p < paras.length && curY < by + bh - 4; p++) {
          var txt = (paras[p].textContent || '').trim();
          if (!txt) continue;
          var firstSpan = paras[p].querySelector('span');
          var fColor = '#1E293B';
          var fSize = 14;
          var isBold = false;
          if (firstSpan && firstSpan.style) {
            if (firstSpan.style.color) fColor = firstSpan.style.color;
            if (firstSpan.style.fontSize) fSize = parseFloat(firstSpan.style.fontSize) || 14;
            if (firstSpan.style.fontWeight === 'bold' || parseInt(firstSpan.style.fontWeight, 10) >= 600) isBold = true;
          }
          var scaledFs = Math.max(7, Math.min(42, fSize * sy));
          ctx.fillStyle = fColor;
          ctx.font = (isBold ? 'bold ' : '') + scaledFs.toFixed(1) + 'px sans-serif';
          ctx.textBaseline = 'top';
          var maxChars = Math.max(6, Math.floor((bw - 8) / (scaledFs * 0.52)));
          var line = txt.length > maxChars ? txt.slice(0, maxChars - 1) + '…' : txt;
          ctx.fillText(line, bx + 4, curY, Math.max(8, bw - 8));
          curY += scaledFs * 1.28;
        }
      }
      ctx.restore();
    }
    return off;
  }

  function easeInOutCubic(t) {
    return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
  }
  function easeOutCubic(t) {
    return 1 - Math.pow(1 - t, 3);
  }

  var CANVAS_TRANSITION_TYPES = {
    curtains: 1, wind: 1, prestige: 1, fracture: 1, crush: 1,
    peelOff: 1, pageCurlSingle: 1, pageCurlDouble: 1, airplane: 1, origami: 1,
    dissolve: 1, checker: 1, blinds: 1, wheel: 1, ripple: 1,
    honeycomb: 1, glitter: 1, vortex: 1, shred: 1, comb: 1,
    randomBar: 1, strips: 1, wedge: 1
  };

  function runCanvasTransition(prevEl, currEl, canvasEl, tr, dur, isBackward, deps, onDone) {
    var logicalW = deps.CANVAS_W;
    var logicalH = deps.CANVAS_H;
    var maxDim = 768;
    var ratio = Math.min(1, maxDim / Math.max(logicalW, logicalH));
    var cw = Math.max(160, Math.round(logicalW * ratio));
    var ch = Math.max(90, Math.round(logicalH * ratio));

    var prevSnap = snapshotLayerToCanvas(prevEl, logicalW, logicalH, cw, ch);
    var currSnap = snapshotLayerToCanvas(currEl, logicalW, logicalH, cw, ch);

    canvasEl.width = cw;
    canvasEl.height = ch;
    canvasEl.style.display = 'block';
    prevEl.style.display = 'none';
    currEl.style.opacity = '0';

    var ctx = canvasEl.getContext('2d');
    var type = tr.type;
    var dir = tr.dir || 'l';
    var orient = tr.orient || 'horz';
    var spokes = Math.max(1, Math.min(8, tr.spokes || 1));

    // Precompute deterministic tiles/shards for zero GC during RAF
    var items = [];
    var seed = 1337;
    function rand() {
      seed = (seed * 16807) % 2147483647;
      return (seed - 1) / 2147483646;
    }

    if (type === 'fracture') {
      var colsF = 6, rowsF = 4;
      var twF = cw / colsF, thF = ch / rowsF;
      for (var r = 0; r < rowsF; r++) {
        for (var c = 0; c < colsF; c++) {
          var cx = (c + 0.5) * twF, cy = (r + 0.5) * thF;
          var dx = (cx - cw * 0.5) / cw, dy = (cy - ch * 0.5) / ch;
          items.push({
            x: c * twF, y: r * thF, w: twF + 1, h: thF + 1,
            vx: dx * cw * (0.45 + rand() * 0.65),
            vy: ch * (0.55 + rand() * 0.65) + dy * ch * 0.3,
            rot: (rand() - 0.5) * 3.8,
            delay: (Math.hypot(dx, dy) * 0.28) + rand() * 0.14
          });
        }
      }
    } else if (type === 'vortex' || type === 'glitter' || type === 'honeycomb' || type === 'dissolve' || type === 'checker') {
      var cols = (type === 'vortex' || type === 'glitter') ? 14 : (type === 'honeycomb' ? 10 : 12);
      var rows = (type === 'vortex' || type === 'glitter') ? 9 : (type === 'honeycomb' ? 7 : 8);
      var tw = cw / cols, th = ch / rows;
      for (var rr = 0; rr < rows; rr++) {
        for (var cc = 0; cc < cols; cc++) {
          var nx = cc / Math.max(1, cols - 1);
          var ny = rr / Math.max(1, rows - 1);
          var dly = type === 'dissolve'
            ? rand() * 0.68
            : type === 'checker'
              ? (((cc + rr) % 2) * 0.25 + (orient === 'vert' ? ny : nx) * 0.45)
              : type === 'glitter'
                ? ((dir === 'r' ? (1 - nx) : nx) * 0.55 + rand() * 0.18)
                : type === 'honeycomb'
                  ? (Math.hypot(nx - 0.5, ny - 0.5) * 0.65 + rand() * 0.12)
                  : ((dir === 'r' ? (1 - nx) : nx) * 0.48 + Math.abs(ny - 0.5) * 0.22);
          items.push({
            x: cc * tw, y: rr * th, w: tw + 0.8, h: th + 0.8,
            cx: (cc + 0.5) * tw, cy: (rr + 0.5) * th,
            delay: dly,
            ang: (rand() - 0.5) * 6.28,
            rad: Math.min(cw, ch) * (0.14 + rand() * 0.22),
            spark: rand()
          });
        }
      }
    } else if (type === 'shred' || type === 'randomBar' || type === 'blinds' || type === 'comb') {
      var count = type === 'blinds' ? 10 : (type === 'comb' ? 8 : (type === 'shred' ? 16 : 22));
      for (var si = 0; si < count; si++) {
        items.push({
          idx: si,
          count: count,
          delay: type === 'randomBar' ? rand() * 0.6 : (si / count) * 0.35,
          sign: si % 2 === 0 ? 1 : -1
        });
      }
    } else if (type === 'wind') {
      var stripsW = 24;
      for (var wi = 0; wi < stripsW; wi++) {
        items.push({
          idx: wi,
          count: stripsW,
          delay: (wi / stripsW) * 0.48 + rand() * 0.08,
          lift: (rand() - 0.5) * ch * 0.22
        });
      }
    }

    var startTs = performance.now();
    var finished = false;

    function finishNow() {
      if (finished) return;
      finished = true;
      clearCanvas(canvasEl);
      currEl.style.opacity = '1';
      prevEl.style.display = 'none';
      if (onDone) onDone();
    }

    function drawFrame(now) {
      if (finished) return;
      var raw = Math.min(1, Math.max(0, (now - startTs) / Math.max(120, dur)));
      var t = easeInOutCubic(raw);
      ctx.clearRect(0, 0, cw, ch);

      if (type === 'curtains') {
        ctx.drawImage(currSnap, 0, 0);
        var openW = (cw * 0.5) * (1 - t);
        if (openW > 0.5) {
          // Left velvet curtain fold
          var folds = 7;
          ctx.save();
          ctx.drawImage(prevSnap, 0, 0, cw * 0.5, ch, 0, 0, openW, ch);
          var gL = ctx.createLinearGradient(0, 0, openW, 0);
          for (var f = 0; f <= folds; f++) {
            gL.addColorStop(f / folds, f % 2 === 0 ? 'rgba(0,0,0,0.28)' : 'rgba(255,255,255,0.06)');
          }
          ctx.fillStyle = gL;
          ctx.fillRect(0, 0, openW, ch);
          // Right curtain fold
          ctx.drawImage(prevSnap, cw * 0.5, 0, cw * 0.5, ch, cw - openW, 0, openW, ch);
          var gR = ctx.createLinearGradient(cw - openW, 0, cw, 0);
          for (var f2 = 0; f2 <= folds; f2++) {
            gR.addColorStop(f2 / folds, f2 % 2 === 0 ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.28)');
          }
          ctx.fillStyle = gR;
          ctx.fillRect(cw - openW, 0, openW, ch);
          ctx.restore();
        }
      } else if (type === 'fracture') {
        ctx.drawImage(currSnap, 0, 0);
        for (var fi = 0; fi < items.length; fi++) {
          var sh = items[fi];
          var lt = Math.min(1, Math.max(0, (raw - sh.delay) / Math.max(0.15, 1 - sh.delay)));
          var ltE = lt * lt;
          ctx.save();
          ctx.globalAlpha = Math.max(0, 1 - ltE * 0.95);
          ctx.translate(sh.x + sh.w * 0.5 + sh.vx * ltE, sh.y + sh.h * 0.5 + sh.vy * ltE);
          ctx.rotate(sh.rot * ltE);
          var sc = Math.max(0.2, 1 - ltE * 0.45);
          ctx.scale(sc, sc);
          ctx.drawImage(prevSnap, sh.x, sh.y, sh.w, sh.h, -sh.w * 0.5, -sh.h * 0.5, sh.w, sh.h);
          ctx.strokeStyle = 'rgba(255,255,255,0.32)';
          ctx.lineWidth = 1;
          ctx.strokeRect(-sh.w * 0.5, -sh.h * 0.5, sh.w, sh.h);
          ctx.restore();
        }
      } else if (type === 'vortex') {
        ctx.fillStyle = '#0B1120';
        ctx.fillRect(0, 0, cw, ch);
        for (var vi = 0; vi < items.length; vi++) {
          var vt = items[vi];
          var p = Math.min(1, Math.max(0, (raw - vt.delay) / 0.52));
          var pe = easeInOutCubic(p);
          var arch = Math.sin(pe * Math.PI);
          var angle = pe * Math.PI * 2 + vt.ang * 0.25;
          var ox = Math.cos(angle) * vt.rad * arch;
          var oy = Math.sin(angle) * vt.rad * 0.55 * arch;
          var scaleX = Math.max(0.06, Math.abs(Math.cos(pe * Math.PI)));
          var srcImg = pe < 0.5 ? prevSnap : currSnap;
          ctx.save();
          ctx.translate(vt.cx + ox, vt.cy + oy);
          ctx.scale(scaleX, 1 - arch * 0.22);
          ctx.drawImage(srcImg, vt.x, vt.y, vt.w, vt.h, -vt.w * 0.5, -vt.h * 0.5, vt.w, vt.h);
          ctx.restore();
        }
      } else if (type === 'honeycomb') {
        ctx.drawImage(currSnap, 0, 0);
        for (var hi = 0; hi < items.length; hi++) {
          var ht = items[hi];
          var hp = Math.min(1, Math.max(0, (raw - ht.delay) / 0.42));
          var scH = Math.max(0, 1 - easeInOutCubic(hp));
          if (scH <= 0.02) continue;
          ctx.save();
          ctx.translate(ht.cx, ht.cy);
          ctx.scale(scH, scH);
          // Hexagonal clip mask
          var radX = ht.w * 0.62, radY = ht.h * 0.62;
          ctx.beginPath();
          for (var side = 0; side < 6; side++) {
            var a = (Math.PI / 3) * side;
            var px = Math.cos(a) * radX, py = Math.sin(a) * radY;
            if (side === 0) ctx.moveTo(px, py); else ctx.lineTo(px, py);
          }
          ctx.closePath();
          ctx.clip();
          ctx.drawImage(prevSnap, ht.x, ht.y, ht.w, ht.h, -ht.w * 0.5, -ht.h * 0.5, ht.w, ht.h);
          ctx.strokeStyle = 'rgba(255,255,255,0.45)';
          ctx.lineWidth = 1.5;
          ctx.stroke();
          ctx.restore();
        }
      } else if (type === 'glitter') {
        ctx.drawImage(prevSnap, 0, 0);
        for (var gi2 = 0; gi2 < items.length; gi2++) {
          var gt = items[gi2];
          var gp = Math.min(1, Math.max(0, (raw - gt.delay) / 0.35));
          if (gp <= 0) continue;
          var flipScale = Math.abs(Math.cos(gp * Math.PI));
          var imgG = gp < 0.5 ? prevSnap : currSnap;
          ctx.save();
          ctx.translate(gt.cx, gt.cy);
          ctx.rotate(Math.sin(gp * Math.PI) * 0.35);
          ctx.scale(Math.max(0.05, flipScale), 1);
          ctx.drawImage(imgG, gt.x, gt.y, gt.w, gt.h, -gt.w * 0.5, -gt.h * 0.5, gt.w, gt.h);
          var flash = Math.sin(gp * Math.PI);
          if (flash > 0.45) {
            ctx.fillStyle = 'rgba(255,255,255,' + ((flash - 0.45) * 0.95).toFixed(2) + ')';
            ctx.fillRect(-gt.w * 0.5, -gt.h * 0.5, gt.w, gt.h);
          }
          ctx.restore();
        }
      } else if (type === 'dissolve' || type === 'checker') {
        ctx.drawImage(prevSnap, 0, 0);
        for (var di = 0; di < items.length; di++) {
          var dt = items[di];
          var dp = Math.min(1, Math.max(0, (raw - dt.delay) / 0.32));
          if (dp <= 0) continue;
          ctx.save();
          ctx.globalAlpha = dp;
          if (type === 'checker') {
            var wC = orient === 'vert' ? dt.w : dt.w * dp;
            var hC = orient === 'vert' ? dt.h * dp : dt.h;
            ctx.drawImage(currSnap, dt.x, dt.y, wC, hC, dt.x, dt.y, wC, hC);
          } else {
            ctx.drawImage(currSnap, dt.x, dt.y, dt.w, dt.h, dt.x, dt.y, dt.w, dt.h);
          }
          ctx.restore();
        }
      } else if (type === 'shred') {
        ctx.fillStyle = '#0F172A';
        ctx.fillRect(0, 0, cw, ch);
        var isVert = orient === 'vert';
        for (var sIdx = 0; sIdx < items.length; sIdx++) {
          var st = items[sIdx];
          var sp = Math.min(1, Math.max(0, (raw - st.delay * 0.4) / 0.72));
          var se = easeInOutCubic(sp);
          if (isVert) {
            var sw = cw / st.count;
            var sx0 = sIdx * sw;
            if (se < 0.5) {
              var k = se * 2;
              ctx.drawImage(prevSnap, sx0, 0, sw + 0.5, ch, sx0, st.sign * ch * k, sw + 0.5, ch);
            } else {
              var k2 = (1 - se) * 2;
              ctx.drawImage(currSnap, sx0, 0, sw + 0.5, ch, sx0, -st.sign * ch * k2, sw + 0.5, ch);
            }
          } else {
            var shH = ch / st.count;
            var sy0 = sIdx * shH;
            if (se < 0.5) {
              var kh = se * 2;
              ctx.drawImage(prevSnap, 0, sy0, cw, shH + 0.5, st.sign * cw * kh, sy0, cw, shH + 0.5);
            } else {
              var kh2 = (1 - se) * 2;
              ctx.drawImage(currSnap, 0, sy0, cw, shH + 0.5, -st.sign * cw * kh2, sy0, cw, shH + 0.5);
            }
          }
        }
      } else if (type === 'comb' || type === 'blinds' || type === 'randomBar') {
        ctx.drawImage(prevSnap, 0, 0);
        var isV = orient === 'vert';
        for (var bi = 0; bi < items.length; bi++) {
          var bt = items[bi];
          if (type === 'comb') {
            if (isV) {
              var cw2 = cw / bt.count;
              var cx0 = bi * cw2;
              var offY = bt.sign * ch * (1 - t);
              ctx.drawImage(currSnap, cx0, 0, cw2 + 0.6, ch, cx0, offY, cw2 + 0.6, ch);
            } else {
              var ch2 = ch / bt.count;
              var cy0 = bi * ch2;
              var offX = bt.sign * cw * (1 - t);
              ctx.drawImage(currSnap, 0, cy0, cw, ch2 + 0.6, offX, cy0, cw, ch2 + 0.6);
            }
          } else {
            var bp = type === 'randomBar' ? Math.min(1, Math.max(0, (raw - bt.delay) / 0.4)) : t;
            if (bp <= 0) continue;
            if (isV) {
              var bw2 = cw / bt.count;
              ctx.drawImage(currSnap, bi * bw2, 0, bw2 * bp + 0.5, ch, bi * bw2, 0, bw2 * bp + 0.5, ch);
            } else {
              var bh2 = ch / bt.count;
              ctx.drawImage(currSnap, 0, bi * bh2, cw, bh2 * bp + 0.5, 0, bi * bh2, cw, bh2 * bp + 0.5);
            }
          }
        }
      } else if (type === 'wind') {
        ctx.drawImage(currSnap, 0, 0);
        var fromLeft = dir === 'r';
        var swW = cw / items.length;
        for (var wIdx = 0; wIdx < items.length; wIdx++) {
          var wt = items[wIdx];
          var idxW = fromLeft ? wIdx : (items.length - 1 - wIdx);
          var wp = Math.min(1, Math.max(0, (raw - wt.delay) / 0.52));
          var we = wp * wp;
          if (we >= 1) continue;
          ctx.save();
          ctx.globalAlpha = 1 - we;
          var shiftX = (fromLeft ? 1 : -1) * cw * 1.15 * we;
          var shiftY = wt.lift * we;
          ctx.drawImage(prevSnap, idxW * swW, 0, swW + 0.8, ch, idxW * swW + shiftX, shiftY, swW + 0.8, ch);
          ctx.restore();
        }
      } else if (type === 'ripple') {
        ctx.drawImage(currSnap, 0, 0);
        var rings = 12;
        var maxR = Math.hypot(cw * 0.5, ch * 0.5);
        var waveFront = t * maxR * 1.35;
        ctx.save();
        ctx.globalAlpha = Math.max(0, 1 - t);
        ctx.drawImage(prevSnap, 0, 0);
        ctx.restore();
        // Concentric shimmering water wave rings
        for (var ri = 0; ri < rings; ri++) {
          var rRad = waveFront - ri * (maxR * 0.085);
          if (rRad > 4 && rRad < maxR * 1.2) {
            var amp = Math.max(0, 1 - Math.abs(rRad - waveFront) / (maxR * 0.5)) * (1 - raw * 0.7);
            ctx.save();
            ctx.beginPath();
            ctx.arc(cw * 0.5, ch * 0.5, rRad, 0, Math.PI * 2);
            ctx.strokeStyle = ri % 2 === 0
              ? 'rgba(255,255,255,' + (amp * 0.45).toFixed(2) + ')'
              : 'rgba(15,23,42,' + (amp * 0.25).toFixed(2) + ')';
            ctx.lineWidth = Math.max(1.5, 6 * amp);
            ctx.stroke();
            ctx.restore();
          }
        }
      } else if (type === 'prestige') {
        ctx.drawImage(prevSnap, 0, 0);
        var splitX = cw * t;
        ctx.drawImage(currSnap, 0, 0, Math.max(1, splitX), ch, 0, 0, Math.max(1, splitX), ch);
        // Glowing prestige light beam
        var beamW = Math.max(18, cw * 0.14);
        var glB = ctx.createLinearGradient(splitX - beamW, 0, splitX + beamW, 0);
        glB.addColorStop(0, 'rgba(255,255,255,0)');
        glB.addColorStop(0.5, 'rgba(255,248,220,' + (0.88 * Math.sin(t * Math.PI)).toFixed(2) + ')');
        glB.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = glB;
        ctx.fillRect(splitX - beamW, 0, beamW * 2, ch);
      } else if (type === 'crush') {
        ctx.drawImage(currSnap, 0, 0);
        var scX = Math.max(0.08, 1 - t * 0.88);
        var scY = Math.max(0.08, 1 - t * 0.85);
        var dropY = t * t * ch * 0.9;
        ctx.save();
        ctx.translate(cw * 0.5, ch * 0.5 + dropY);
        ctx.rotate(t * 0.45);
        ctx.scale(scX, scY);
        ctx.globalAlpha = Math.max(0, 1 - t * 0.9);
        ctx.drawImage(prevSnap, -cw * 0.5, -ch * 0.5, cw, ch);
        // Paper crumple crease shadows
        ctx.strokeStyle = 'rgba(15,23,42,0.45)';
        ctx.lineWidth = 3;
        ctx.beginPath();
        ctx.moveTo(-cw * 0.45, -ch * 0.35); ctx.lineTo(cw * 0.1, ch * 0.12); ctx.lineTo(cw * 0.4, -ch * 0.25);
        ctx.moveTo(-cw * 0.3, ch * 0.4); ctx.lineTo(cw * 0.05, -ch * 0.1); ctx.lineTo(cw * 0.35, ch * 0.32);
        ctx.stroke();
        ctx.restore();
      } else if (type === 'peelOff' || type === 'pageCurlSingle' || type === 'pageCurlDouble') {
        ctx.drawImage(currSnap, 0, 0);
        var isRight = dir === 'r';
        if (type === 'pageCurlDouble') {
          var halfW = cw * 0.5;
          var curlW = halfW * (1 - t);
          if (curlW > 1) {
            ctx.drawImage(prevSnap, 0, 0, curlW, ch, 0, 0, curlW, ch);
            ctx.drawImage(prevSnap, cw - curlW, 0, curlW, ch, cw - curlW, 0, curlW, ch);
            // Curl lip highlights
            var lip = Math.min(28, halfW * 0.18 * Math.sin(t * Math.PI));
            var g1 = ctx.createLinearGradient(curlW - lip, 0, curlW + 4, 0);
            g1.addColorStop(0, 'rgba(0,0,0,0.35)');
            g1.addColorStop(0.6, 'rgba(255,255,255,0.85)');
            g1.addColorStop(1, 'rgba(0,0,0,0.2)');
            ctx.fillStyle = g1;
            ctx.fillRect(Math.max(0, curlW - lip), 0, lip + 4, ch);
            ctx.fillRect(cw - curlW - 4, 0, lip + 4, ch);
          }
        } else {
          var remain = cw * (1 - t);
          if (remain > 1) {
            if (isRight) {
              ctx.drawImage(prevSnap, cw - remain, 0, remain, ch, cw - remain, 0, remain, ch);
            } else {
              ctx.drawImage(prevSnap, 0, 0, remain, ch, 0, 0, remain, ch);
            }
            var edgeX = isRight ? (cw - remain) : remain;
            var curlSize = Math.min(cw * 0.22, 18 + Math.sin(t * Math.PI) * cw * 0.16);
            var cg = ctx.createLinearGradient(edgeX - curlSize, 0, edgeX + curlSize * 0.3, 0);
            cg.addColorStop(0, 'rgba(15,23,42,0.34)');
            cg.addColorStop(0.55, 'rgba(255,255,255,0.92)');
            cg.addColorStop(1, 'rgba(15,23,42,0.28)');
            ctx.fillStyle = cg;
            ctx.fillRect(edgeX - curlSize * 0.7, 0, curlSize, ch);
          }
        }
      } else if (type === 'airplane' || type === 'origami') {
        ctx.drawImage(currSnap, 0, 0);
        var foldPhase = Math.min(1, raw * 2.1);
        var flyPhase = Math.max(0, (raw - 0.38) / 0.62);
        var flyE = flyPhase * flyPhase;
        var dirSign = dir === 'r' ? -1 : 1;
        ctx.save();
        var tx = cw * 0.5 + dirSign * cw * 1.15 * flyE;
        var ty = ch * 0.5 - ch * 0.35 * Math.sin(flyPhase * Math.PI);
        ctx.translate(tx, ty);
        ctx.rotate(dirSign * (-0.18 * foldPhase + 0.12 * flyE));
        var sX = 1 - foldPhase * 0.55;
        var sY = 1 - foldPhase * 0.62;
        ctx.scale(Math.max(0.18, sX), Math.max(0.18, sY));
        ctx.globalAlpha = Math.max(0, 1 - flyE * 0.95);
        // Paper craft polygon silhouette
        ctx.beginPath();
        if (type === 'airplane') {
          ctx.moveTo(dirSign * cw * 0.5, 0);
          ctx.lineTo(-dirSign * cw * 0.45, -ch * 0.46);
          ctx.lineTo(-dirSign * cw * 0.28, 0);
          ctx.lineTo(-dirSign * cw * 0.45, ch * 0.46);
        } else {
          // Origami bird wings flapping
          var wingY = Math.sin(raw * Math.PI * 5) * ch * 0.25;
          ctx.moveTo(dirSign * cw * 0.46, -ch * 0.12);
          ctx.lineTo(0, -ch * 0.48 + wingY);
          ctx.lineTo(-dirSign * cw * 0.45, -ch * 0.08);
          ctx.lineTo(0, ch * 0.38 - wingY * 0.5);
        }
        ctx.closePath();
        ctx.clip();
        ctx.drawImage(prevSnap, -cw * 0.5, -ch * 0.5, cw, ch);
        ctx.strokeStyle = 'rgba(255,255,255,0.75)';
        ctx.lineWidth = 3;
        ctx.stroke();
        ctx.restore();
      } else if (type === 'wheel' || type === 'wedge') {
        ctx.drawImage(prevSnap, 0, 0);
        ctx.save();
        ctx.beginPath();
        var rad = Math.hypot(cw, ch);
        var cxW = cw * 0.5, cyW = ch * 0.5;
        if (type === 'wedge') {
          var halfSweep = Math.PI * t;
          ctx.moveTo(cxW, cyW);
          ctx.arc(cxW, cyW, rad, -Math.PI * 0.5 - halfSweep, -Math.PI * 0.5 + halfSweep);
          ctx.closePath();
        } else {
          var stepAngle = (Math.PI * 2) / spokes;
          var sweep = stepAngle * t;
          for (var spk = 0; spk < spokes; spk++) {
            var a0 = -Math.PI * 0.5 + spk * stepAngle;
            ctx.moveTo(cxW, cyW);
            ctx.arc(cxW, cyW, rad, a0, a0 + sweep);
            ctx.closePath();
          }
        }
        ctx.clip();
        ctx.drawImage(currSnap, 0, 0);
        ctx.restore();
      } else if (type === 'strips') {
        ctx.drawImage(prevSnap, 0, 0);
        ctx.save();
        ctx.beginPath();
        var prog = t * 2.0;
        ctx.moveTo(0, 0);
        ctx.lineTo(cw * prog, 0);
        ctx.lineTo(0, ch * prog);
        ctx.closePath();
        ctx.clip();
        ctx.drawImage(currSnap, 0, 0);
        ctx.restore();
      } else {
        ctx.drawImage(prevSnap, 0, 0);
        ctx.globalAlpha = t;
        ctx.drawImage(currSnap, 0, 0);
      }

      if (raw >= 1) {
        finishNow();
      } else {
        activeCanvasRaf = requestAnimationFrame(drawFrame);
        if (deps.registerRaf) deps.registerRaf(activeCanvasRaf);
      }
    }

    activeCanvasRaf = requestAnimationFrame(drawFrame);
    if (deps.registerRaf) deps.registerRaf(activeCanvasRaf);
  }

  function runMorphTransition(prevEl, currEl, dur, morphOpt, deps, onDone) {
    var prevBoxes = prevEl.querySelectorAll('.el-box[data-spid]');
    var currBoxes = currEl.querySelectorAll('.el-box[data-spid]');
    var prevByBang = {}, prevBySpid = {}, prevByText = {};

    for (var i = 0; i < prevBoxes.length; i++) {
      var pb = prevBoxes[i];
      var nm = (pb.getAttribute('data-name') || '').trim();
      var sp = pb.getAttribute('data-spid') || '';
      var tx = (pb.textContent || '').trim();
      if (nm.indexOf('!!') === 0) prevByBang[nm] = pb;
      if (sp) prevBySpid[sp] = pb;
      if (tx && tx.length >= 2 && tx.length <= 160 && !prevByText[tx]) prevByText[tx] = pb;
    }

    var matched = [];
    for (var j = 0; j < currBoxes.length; j++) {
      var cb = currBoxes[j];
      var cnm = (cb.getAttribute('data-name') || '').trim();
      var csp = cb.getAttribute('data-spid') || '';
      var ctxTxt = (cb.textContent || '').trim();
      var src = (cnm.indexOf('!!') === 0 && prevByBang[cnm])
        || prevBySpid[csp]
        || (ctxTxt && prevByText[ctxTxt]);
      if (src) matched.push({ src: src, dst: cb });
    }

    var easing = 'cubic-bezier(0.25, 0.85, 0.25, 1)';
    deps.safeAnimate(prevEl, [{ opacity: 1 }, { opacity: 0 }], { duration: dur, easing: easing, fill: 'forwards' });
    deps.safeAnimate(currEl, [{ opacity: 0.15 }, { opacity: 1 }], { duration: dur, easing: easing, fill: 'forwards' }, onDone);

    for (var m = 0; m < matched.length; m++) {
      var sEl = matched[m].src;
      var dEl = matched[m].dst;
      var sx = parseFloat(sEl.style.left) || 0;
      var sy = parseFloat(sEl.style.top) || 0;
      var sw = parseFloat(sEl.style.width) || 1;
      var sh = parseFloat(sEl.style.height) || 1;
      var sr = parseFloat(sEl.getAttribute('data-base-rot') || '0') || 0;
      var dx = parseFloat(dEl.style.left) || 0;
      var dy = parseFloat(dEl.style.top) || 0;
      var dw = parseFloat(dEl.style.width) || 1;
      var dh = parseFloat(dEl.style.height) || 1;
      var dr = parseFloat(dEl.getAttribute('data-base-rot') || '0') || 0;
      var txM = sx - dx;
      var tyM = sy - dy;
      var scX = Math.max(0.15, Math.min(6, sw / dw));
      var scY = Math.max(0.15, Math.min(6, sh / dh));
      deps.safeAnimate(dEl, [
        { transform: 'translate(' + txM.toFixed(1) + 'px,' + tyM.toFixed(1) + 'px) scale(' + scX.toFixed(3) + ',' + scY.toFixed(3) + ') rotate(' + sr + 'deg)' },
        { transform: 'translate(0px,0px) scale(1,1) rotate(' + dr + 'deg)' }
      ], { duration: dur, easing: easing });

      // Word / Char level FLIP polish for morphOpt = byWord / byChar
      if ((morphOpt === 'byWord' || morphOpt === 'byChar') && dEl.querySelector('.para')) {
        var paras = dEl.querySelectorAll('.para');
        for (var pIdx = 0; pIdx < paras.length; pIdx++) {
          deps.safeAnimate(paras[pIdx], [
            { opacity: 0.35, letterSpacing: morphOpt === 'byChar' ? '6px' : '2px', transform: 'translateY(6px)' },
            { opacity: 1, letterSpacing: '0px', transform: 'translateY(0px)' }
          ], { duration: Math.round(dur * 0.85), delay: Math.min(200, pIdx * 45), easing: easing });
        }
      }
    }
  }

  function play(stageBg, prevEl, currEl, canvasEl, flashEl, tr, isBackward, deps, onDone) {
    clearCanvas(canvasEl);
    var type = (tr && tr.type) || 'none';
    var dur = (tr && tr.dur != null) ? tr.dur : 600;
    var dir = (tr && tr.dir) || 'l';
    var orient = (tr && tr.orient) || 'horz';
    var inOut = (tr && tr.inOut) || 'out';
    var thruBlk = !!(tr && tr.thruBlk);
    var morphOpt = (tr && tr.morphOpt) || 'byObject';
    var isDynamic = !!(tr && tr.dynamic);

    if (tr && tr.sound && deps.playSoundFile) {
      deps.playSoundFile(tr.sound);
    } else if (tr && tr.soundPreset) {
      playSoundPreset(tr.soundPreset);
    }

    if (type === 'none' || dur <= 0) {
      prevEl.style.display = 'none';
      if (onDone) onDone();
      return;
    }

    var easing = 'cubic-bezier(0.25, 0.85, 0.25, 1)';
    prevEl.style.display = 'block';
    prevEl.style.zIndex = '1';
    currEl.style.zIndex = '2';

    var savedPrevBg = prevEl.style.background;
    var savedCurrBg = currEl.style.background;
    var savedPrevBgColor = prevEl.style.backgroundColor;
    var savedCurrBgColor = currEl.style.backgroundColor;

    // Dynamic Content 3-layer separation: keep #stage-bg static while content layers move!
    if (isDynamic && stageBg) {
      stageBg.setAttribute('style', currEl.getAttribute('style') || 'background-color:#FFFFFF;');
      stageBg.style.display = 'block';
      prevEl.style.background = 'transparent';
      prevEl.style.backgroundColor = 'transparent';
      currEl.style.background = 'transparent';
      currEl.style.backgroundColor = 'transparent';
    }

    var finish = function() {
      clearCanvas(canvasEl);
      prevEl.style.display = 'none';
      prevEl.style.transform = '';
      prevEl.style.opacity = '';
      prevEl.style.clipPath = '';
      currEl.style.transform = '';
      currEl.style.opacity = '';
      currEl.style.clipPath = '';
      if (isDynamic && stageBg) {
        currEl.style.background = savedCurrBg;
        currEl.style.backgroundColor = savedCurrBgColor;
        prevEl.style.background = savedPrevBg;
        prevEl.style.backgroundColor = savedPrevBgColor;
        stageBg.style.display = 'none';
      }
      if (onDone) onDone();
    };

    // 1. Canvas 2D Mesh/Tile Slicer effects
    if (CANVAS_TRANSITION_TYPES[type] && canvasEl) {
      runCanvasTransition(prevEl, currEl, canvasEl, tr, dur, isBackward, deps, finish);
      return;
    }

    // 2. FLIP Morph
    if (type === 'morph') {
      runMorphTransition(prevEl, currEl, dur, morphOpt, deps, finish);
      return;
    }

    // Direction vector helper (8 directions)
    var vx = 100, vy = 0;
    if (dir === 'l') { vx = 100; vy = 0; }
    else if (dir === 'r') { vx = -100; vy = 0; }
    else if (dir === 'u') { vx = 0; vy = 100; }
    else if (dir === 'd') { vx = 0; vy = -100; }
    else if (dir === 'lu') { vx = 100; vy = 100; }
    else if (dir === 'ru') { vx = -100; vy = 100; }
    else if (dir === 'ld') { vx = 100; vy = -100; }
    else if (dir === 'rd') { vx = -100; vy = -100; }
    if (isBackward) { vx = -vx; vy = -vy; }

    // 3. Subtle Transitions
    if (type === 'cut') {
      if (thruBlk && flashEl) {
        flashEl.style.background = '#000000';
        deps.safeAnimate(flashEl, [{ opacity: 0 }, { opacity: 1, offset: 0.45 }, { opacity: 0 }], { duration: Math.max(220, dur) });
        deps.safeAnimate(currEl, [{ opacity: 0 }, { opacity: 0, offset: 0.48 }, { opacity: 1, offset: 0.52 }, { opacity: 1 }], { duration: Math.max(220, dur), fill: 'forwards' }, finish);
        return;
      }
      finish();
      return;
    }

    if (type === 'fade' || type === 'reveal') {
      if (thruBlk && flashEl) {
        flashEl.style.background = '#000000';
        deps.safeAnimate(flashEl, [{ opacity: 0 }, { opacity: 1, offset: 0.5 }, { opacity: 0 }], { duration: dur, easing: 'ease-in-out' });
        deps.safeAnimate(prevEl, [{ opacity: 1 }, { opacity: 0, offset: 0.5 }, { opacity: 0 }], { duration: dur, fill: 'forwards' });
        deps.safeAnimate(currEl, [{ opacity: 0 }, { opacity: 0, offset: 0.5 }, { opacity: 1 }], { duration: dur, fill: 'forwards' }, finish);
        return;
      }
      var revShift = type === 'reveal' ? (dir === 'r' ? -12 : 12) : 0;
      deps.safeAnimate(prevEl, [
        { opacity: 1, transform: 'translateX(0%)' },
        { opacity: 0, transform: 'translateX(' + (-revShift) + '%)' }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { opacity: 0, transform: 'translateX(' + revShift + '%)' },
        { opacity: 1, transform: 'translateX(0%)' }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'push' || type === 'pan') {
      deps.safeAnimate(prevEl, [
        { transform: 'translate(0%,0%)' },
        { transform: 'translate(' + (-vx) + '%,' + (-vy) + '%)' }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { transform: 'translate(' + vx + '%,' + vy + '%)' },
        { transform: 'translate(0%,0%)' }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'cover') {
      deps.safeAnimate(currEl, [
        { transform: 'translate(' + vx + '%,' + vy + '%)' },
        { transform: 'translate(0%,0%)' }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'pull') {
      prevEl.style.zIndex = '3';
      currEl.style.zIndex = '1';
      deps.safeAnimate(prevEl, [
        { transform: 'translate(0%,0%)' },
        { transform: 'translate(' + (-vx) + '%,' + (-vy) + '%)' }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'wipe') {
      var startClip = 'inset(0 0 0 100%)';
      if (dir === 'r') startClip = 'inset(0 100% 0 0)';
      else if (dir === 'u') startClip = 'inset(100% 0 0 0)';
      else if (dir === 'd') startClip = 'inset(0 0 100% 0)';
      else if (dir === 'lu') startClip = 'inset(100% 0 0 100%)';
      else if (dir === 'ru') startClip = 'inset(100% 100% 0 0)';
      else if (dir === 'ld') startClip = 'inset(0 0 100% 100%)';
      else if (dir === 'rd') startClip = 'inset(0 100% 100% 0)';
      deps.safeAnimate(currEl, [{ clipPath: startClip }, { clipPath: 'inset(0 0 0 0)' }], { duration: dur, easing: 'ease-out', fill: 'forwards' }, finish);
      return;
    }

    if (type === 'split') {
      if (inOut === 'in') {
        prevEl.style.zIndex = '3';
        currEl.style.zIndex = '1';
        var endSp = orient === 'vert' ? 'inset(0 50% 0 50%)' : 'inset(50% 0 50% 0)';
        deps.safeAnimate(prevEl, [{ clipPath: 'inset(0 0 0 0)' }, { clipPath: endSp }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      } else {
        var stSp = orient === 'vert' ? 'inset(0 50% 0 50%)' : 'inset(50% 0 50% 0)';
        deps.safeAnimate(currEl, [{ clipPath: stSp }, { clipPath: 'inset(0 0 0 0)' }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      }
      return;
    }

    if (type === 'circle' || type === 'diamond' || type === 'plus') {
      var shapeFrom = type === 'circle'
        ? 'circle(0% at 50% 50%)'
        : type === 'diamond'
          ? 'polygon(50% 50%, 50% 50%, 50% 50%, 50% 50%)'
          : 'polygon(48% 48%, 52% 48%, 52% 48%, 52% 52%, 52% 52%, 48% 52%, 48% 52%, 48% 48%)';
      var shapeTo = type === 'circle'
        ? 'circle(100% at 50% 50%)'
        : type === 'diamond'
          ? 'polygon(50% -50%, 150% 50%, 50% 150%, -50% 50%)'
          : 'polygon(0% 0%, 100% 0%, 100% 0%, 100% 100%, 100% 100%, 0% 100%, 0% 100%, 0% 0%)';
      if (inOut === 'in') {
        prevEl.style.zIndex = '3';
        currEl.style.zIndex = '1';
        deps.safeAnimate(prevEl, [{ clipPath: shapeTo }, { clipPath: shapeFrom }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      } else {
        deps.safeAnimate(currEl, [{ clipPath: shapeFrom }, { clipPath: shapeTo }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      }
      return;
    }

    if (type === 'flash') {
      if (flashEl) {
        flashEl.style.background = '#FFFFFF';
        deps.safeAnimate(flashEl, [{ opacity: 0 }, { opacity: 0.96, offset: 0.35 }, { opacity: 0 }], { duration: dur, easing: 'ease-out' });
      }
      deps.safeAnimate(currEl, [{ opacity: 0 }, { opacity: 1 }], { duration: dur, easing: 'ease-in-out', fill: 'forwards' }, finish);
      return;
    }

    if (type === 'fallOver') {
      prevEl.style.zIndex = '3';
      currEl.style.zIndex = '1';
      prevEl.style.transformOrigin = '50% 100%';
      deps.safeAnimate(prevEl, [
        { transform: 'rotateX(0deg) translateZ(0px)', opacity: 1 },
        { transform: 'rotateX(-88deg) translateY(15%)', opacity: 0.25 }
      ], { duration: dur, easing: 'cubic-bezier(0.55, 0.05, 0.75, 0.2)', fill: 'forwards' }, finish);
      return;
    }

    if (type === 'drape') {
      prevEl.style.zIndex = '3';
      currEl.style.zIndex = '1';
      var drSign = dir === 'r' ? 1 : -1;
      deps.safeAnimate(prevEl, [
        { transform: 'translateX(0%) skewY(0deg) scaleX(1)', opacity: 1 },
        { transform: 'translateX(' + (drSign * 105) + '%) skewY(' + (drSign * -12) + 'deg) scaleX(0.45)', opacity: 0.1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    // 4. CSS 3D Exciting & Dynamic Content Transitions
    if (type === 'cube' || type === 'box' || type === 'rotate' || type === 'prism') {
      var vertical = (dir === 'u' || dir === 'd');
      var sign = (dir === 'r' || dir === 'd') ? -1 : 1;
      if (isBackward) sign = -sign;
      var deg = type === 'prism' ? 120 : 90;
      if (vertical) {
        prevEl.style.transformOrigin = sign > 0 ? '50% 0%' : '50% 100%';
        currEl.style.transformOrigin = sign > 0 ? '50% 100%' : '50% 0%';
        deps.safeAnimate(prevEl, [
          { transform: 'rotateX(0deg)', opacity: 1 },
          { transform: 'rotateX(' + (sign * deg) + 'deg)', opacity: 0.2 }
        ], { duration: dur, easing: easing, fill: 'forwards' });
        deps.safeAnimate(currEl, [
          { transform: 'rotateX(' + (-sign * deg) + 'deg)', opacity: 0.2 },
          { transform: 'rotateX(0deg)', opacity: 1 }
        ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      } else {
        prevEl.style.transformOrigin = sign > 0 ? '100% 50%' : '0% 50%';
        currEl.style.transformOrigin = sign > 0 ? '0% 50%' : '100% 50%';
        deps.safeAnimate(prevEl, [
          { transform: 'translateX(0%) rotateY(0deg)', opacity: 1 },
          { transform: 'translateX(' + (-sign * 100) + '%) rotateY(' + (-sign * deg) + 'deg)', opacity: 0.2 }
        ], { duration: dur, easing: easing, fill: 'forwards' });
        deps.safeAnimate(currEl, [
          { transform: 'translateX(' + (sign * 100) + '%) rotateY(' + (sign * deg) + 'deg)', opacity: 0.2 },
          { transform: 'translateX(0%) rotateY(0deg)', opacity: 1 }
        ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      }
      return;
    }

    if (type === 'doors' || type === 'window') {
      var isVertD = orient === 'vert';
      deps.safeAnimate(prevEl, [
        { transform: 'scale(1)', opacity: 1 },
        { transform: isVertD ? 'scaleY(0.05) rotateX(65deg)' : 'scaleX(0.05) rotateY(65deg)', opacity: 0 }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { transform: 'scale(0.84) translateZ(-260px)', opacity: 0 },
        { transform: 'scale(1) translateZ(0px)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'flip' || type === 'orbit') {
      var flSign = dir === 'r' ? -1 : 1;
      deps.safeAnimate(prevEl, [
        { transform: 'rotateY(0deg) scale(1)', opacity: 1 },
        { transform: 'rotateY(' + (flSign * 90) + 'deg) scale(0.86)', opacity: 0, offset: 0.5 },
        { transform: 'rotateY(' + (flSign * 180) + 'deg) scale(0.86)', opacity: 0 }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { transform: 'rotateY(' + (-flSign * 180) + 'deg) scale(0.86)', opacity: 0 },
        { transform: 'rotateY(' + (-flSign * 90) + 'deg) scale(0.86)', opacity: 0, offset: 0.5 },
        { transform: 'rotateY(0deg) scale(1)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'switch') {
      var swS = dir === 'r' ? -1 : 1;
      deps.safeAnimate(prevEl, [
        { transform: 'translateX(0%) scale(1) rotateY(0deg)', opacity: 1 },
        { transform: 'translateX(' + (-swS * 48) + '%) scale(0.76) rotateY(' + (swS * 28) + 'deg)', opacity: 0.45, offset: 0.5 },
        { transform: 'translateX(0%) scale(0.7) rotateY(0deg)', opacity: 0 }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { transform: 'translateX(0%) scale(0.7) rotateY(0deg)', opacity: 0 },
        { transform: 'translateX(' + (swS * 48) + '%) scale(0.8) rotateY(' + (-swS * 28) + 'deg)', opacity: 0.7, offset: 0.5 },
        { transform: 'translateX(0%) scale(1) rotateY(0deg)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'gallery' || type === 'conveyor') {
      var gSign = dir === 'r' ? -1 : 1;
      var tilt = type === 'gallery' ? 28 : 10;
      deps.safeAnimate(prevEl, [
        { transform: 'translateX(0%) scale(1) rotateY(0deg)', opacity: 1 },
        { transform: 'translateX(' + (-gSign * 30) + '%) scale(0.82) rotateY(' + (gSign * tilt) + 'deg)', opacity: 0.85, offset: 0.35 },
        { transform: 'translateX(' + (-gSign * 115) + '%) scale(0.78) rotateY(' + (gSign * tilt) + 'deg)', opacity: 0 }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { transform: 'translateX(' + (gSign * 115) + '%) scale(0.78) rotateY(' + (-gSign * tilt) + 'deg)', opacity: 0 },
        { transform: 'translateX(' + (gSign * 26) + '%) scale(0.84) rotateY(' + (-gSign * tilt) + 'deg)', opacity: 0.9, offset: 0.65 },
        { transform: 'translateX(0%) scale(1) rotateY(0deg)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'ferris') {
      var feS = dir === 'r' ? -1 : 1;
      prevEl.style.transformOrigin = '50% 155%';
      currEl.style.transformOrigin = '50% 155%';
      deps.safeAnimate(prevEl, [
        { transform: 'rotate(0deg)', opacity: 1 },
        { transform: 'rotate(' + (-feS * 42) + 'deg)', opacity: 0 }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { transform: 'rotate(' + (feS * 42) + 'deg)', opacity: 0 },
        { transform: 'rotate(0deg)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'zoom' || type === 'flythrough') {
      var zoomIn = (inOut !== 'in');
      var big = type === 'flythrough' ? 2.1 : 1.38;
      var small = type === 'flythrough' ? 0.35 : 0.65;
      deps.safeAnimate(prevEl, [
        { transform: 'scale(1)', opacity: 1 },
        { transform: 'scale(' + (zoomIn ? big : small) + ')', opacity: 0 }
      ], { duration: dur, easing: easing, fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { transform: 'scale(' + (zoomIn ? small : big) + ')', opacity: 0 },
        { transform: 'scale(1)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    if (type === 'newsflash') {
      deps.safeAnimate(prevEl, [
        { transform: 'scale(1) rotate(0deg)', opacity: 1 },
        { transform: 'scale(0.1) rotate(-360deg)', opacity: 0 }
      ], { duration: dur * 0.55, easing: 'ease-in', fill: 'forwards' });
      deps.safeAnimate(currEl, [
        { transform: 'scale(0.08) rotate(540deg)', opacity: 0 },
        { transform: 'scale(1) rotate(0deg)', opacity: 1 }
      ], { duration: dur, easing: easing, fill: 'forwards' }, finish);
      return;
    }

    // Default smooth cross-fade
    deps.safeAnimate(prevEl, [{ opacity: 1 }, { opacity: 0 }], { duration: dur, easing: easing, fill: 'forwards' });
    deps.safeAnimate(currEl, [{ opacity: 0 }, { opacity: 1 }], { duration: dur, easing: easing, fill: 'forwards' }, finish);
  }

  window.PptxTransitionEngine = {
    play: play,
    playSoundPreset: playSoundPreset,
    stopCanvas: clearCanvas,
    cleanup: function(canvasEl) {
      clearCanvas(canvasEl);
      stopSynthSounds();
    }
  };
})();
"""
}
