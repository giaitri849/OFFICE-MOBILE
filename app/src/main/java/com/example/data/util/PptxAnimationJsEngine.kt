package com.example.data.util

import androidx.annotation.Keep

/**
 * 100% offline 60fps JavaScript Animation Engine for Edu Office PowerPoint.
 * Supports all 4 Microsoft PowerPoint PC Animation Groups:
 * 1. Entrance (35+ presets + `<p:animEffect filter="...">` parser)
 * 2. Emphasis (18+ presets: Pulse, Color Pulse, Teeter, Spin, Grow/Shrink, Desaturate, Darken,
 *    Lighten, Transparency, Fill/Object Color, Font Color, Underline, Bold Flash, Bold Reveal,
 *    Wave, Blink, Shimmer, Blast)
 * 3. Exit (exact reverse counterparts of Entrance presets)
 * 4. Motion Paths (RAF Cubic Bezier + Line + Close interpolator with `autoRev`, `autoRot` tangent
 *    rotation, and cumulative `motionDx`/`motionDy`)
 *
 * Also handles:
 * - Word / Letter iteration (`<p:iterate type="wd|lt">`) via inline `<span class="anim-unit">`
 * - After-Effects (`dim`, `hide`, `hideOnNextClick`)
 * - Smooth `accel`/`decel` and `bounceEnd` easing
 * - Repeat counts (`N`, `indefinite`, `untilNextClick`)
 * - Synchronized Media commands (`play`, `pause`, `stop`) including native Android embedded video bridge
 */
@Keep
object PptxAnimationJsEngine {

  val JS_CODE: String = """
(function() {
  function baseTransformOf(el) {
    var rot = parseFloat(el.getAttribute('data-base-rot') || '0') || 0;
    var flipH = el.getAttribute('data-flip-h') === '1';
    var flipV = el.getAttribute('data-flip-v') === '1';
    var dx = parseFloat(el.getAttribute('data-motion-dx') || '0') || 0;
    var dy = parseFloat(el.getAttribute('data-motion-dy') || '0') || 0;
    var extraRot = parseFloat(el.getAttribute('data-extra-rot') || '0') || 0;
    var extraSx = parseFloat(el.getAttribute('data-extra-sx') || '1') || 1;
    var extraSy = parseFloat(el.getAttribute('data-extra-sy') || '1') || 1;
    var parts = [];
    if (dx !== 0 || dy !== 0) parts.push('translate(' + dx.toFixed(1) + 'px,' + dy.toFixed(1) + 'px)');
    if (rot + extraRot !== 0) parts.push('rotate(' + (rot + extraRot).toFixed(2) + 'deg)');
    if (flipH || extraSx !== 1) parts.push('scaleX(' + ((flipH ? -1 : 1) * extraSx).toFixed(3) + ')');
    if (flipV || extraSy !== 1) parts.push('scaleY(' + ((flipV ? -1 : 1) * extraSy).toFixed(3) + ')');
    return parts.length > 0 ? parts.join(' ') : 'none';
  }

  function composeTransform(baseT, deltaT) {
    if (!baseT || baseT === 'none') return deltaT || 'none';
    if (!deltaT || deltaT === 'none') return baseT;
    return deltaT + ' ' + baseT;
  }

  function resolveEasing(fx) {
    if (fx.bounceEnd && fx.bounceEnd > 0.05) {
      return 'cubic-bezier(0.22, 1.32, 0.36, 1)';
    }
    var a = fx.accel || 0;
    var d = fx.decel || 0;
    if (a > 0.05 && d > 0.05) return 'ease-in-out';
    if (a > 0.05) return 'cubic-bezier(0.55, 0.06, 0.68, 0.19)';
    if (d > 0.05) return 'cubic-bezier(0.22, 1, 0.36, 1)';
    return 'cubic-bezier(0.25, 0.85, 0.25, 1)';
  }

  function resolveTargets(container, fx) {
    var box = container.querySelector('.el-box[data-spid="' + fx.spid + '"]');
    if (!box) return [];
    if (fx.paraStart != null) {
      var st = fx.paraStart;
      var en = (fx.paraEnd != null) ? fx.paraEnd : st;
      var paras = box.querySelectorAll('.para');
      var matched = [];
      for (var i = 0; i < paras.length; i++) {
        var idx = parseInt(paras[i].getAttribute('data-para-idx') || paras[i].getAttribute('data-pidx') || String(i), 10);
        if (idx >= st && idx <= en) matched.push(paras[i]);
      }
      if (matched.length > 0) return matched;
    }
    return [box];
  }

  // Split text nodes into inline-block word or letter spans for <p:iterate type="wd|lt">
  function splitTargetUnits(el, iterType) {
    var existing = el.querySelectorAll('.anim-unit');
    if (existing.length > 0) return Array.prototype.slice.call(existing);

    var textTargets = el.classList.contains('para') ? [el] : Array.prototype.slice.call(el.querySelectorAll('.para'));
    if (textTargets.length === 0) return [];
    var units = [];
    for (var t = 0; t < textTargets.length; t++) {
      var container = textTargets[t];
      var walker = document.createTreeWalker(container, NodeFilter.SHOW_TEXT, null, false);
      var textNodes = [];
      var node;
      while ((node = walker.nextNode())) {
        if (node.nodeValue && node.nodeValue.length > 0) textNodes.push(node);
      }
      for (var n = 0; n < textNodes.length; n++) {
        var tn = textNodes[n];
        var str = tn.nodeValue;
        var frag = document.createDocumentFragment();
        var parts = iterType === 'lt' ? str.split('') : str.split(/(\s+)/);
        for (var p = 0; p < parts.length; p++) {
          var part = parts[p];
          if (!part) continue;
          if (/^\s+$/.test(part)) {
            frag.appendChild(document.createTextNode(part));
          } else {
            var sp = document.createElement('span');
            sp.className = 'anim-unit';
            sp.style.display = 'inline-block';
            sp.textContent = part;
            frag.appendChild(sp);
            units.push(sp);
          }
        }
        if (tn.parentNode) tn.parentNode.replaceChild(frag, tn);
      }
    }
    return units;
  }

  function applyAfterEffect(targets, fx, state) {
    if (!fx.afterMode) return;
    if (fx.afterMode === 'hide') {
      for (var i = 0; i < targets.length; i++) {
        targets[i].style.visibility = 'hidden';
        targets[i].style.opacity = '0';
      }
    } else if (fx.afterMode === 'dim') {
      var dimClr = fx.afterClr || '#94A3B8';
      for (var j = 0; j < targets.length; j++) {
        targets[j].style.opacity = '0.52';
        targets[j].style.filter = 'saturate(0.35)';
        var spans = targets[j].querySelectorAll('span');
        for (var s = 0; s < spans.length; s++) spans[s].style.color = dimClr;
      }
    } else if (fx.afterMode === 'hideOnNextClick' && state && state.pendingHideOnNextClick) {
      for (var k = 0; k < targets.length; k++) {
        state.pendingHideOnNextClick.push(targets[k]);
      }
    }
  }

  function getFlyOffset(sub, canvasW, canvasH) {
    var dx = 0, dy = canvasH * 0.88;
    if (sub === 1) { dx = 0; dy = -canvasH * 0.88; }
    else if (sub === 2) { dx = canvasW * 0.92; dy = 0; }
    else if (sub === 4) { dx = 0; dy = canvasH * 0.88; }
    else if (sub === 8) { dx = -canvasW * 0.92; dy = 0; }
    else if (sub === 3) { dx = canvasW * 0.72; dy = -canvasH * 0.72; }
    else if (sub === 6) { dx = canvasW * 0.72; dy = canvasH * 0.72; }
    else if (sub === 9) { dx = -canvasW * 0.72; dy = -canvasH * 0.72; }
    else if (sub === 12) { dx = -canvasW * 0.72; dy = canvasH * 0.72; }
    return { dx: dx, dy: dy };
  }

  function buildEntranceKeyframes(el, fx, isExit, canvasW, canvasH) {
    var baseT = baseTransformOf(el);
    var pid = fx.pid || 10;
    var sub = fx.sub || 0;
    var flt = (fx.filter || '').toLowerCase();
    var kf = null;

    // 1. Explicit <p:animEffect filter="..."> mapping first
    if (flt.indexOf('wipe') === 0) {
      var startW = 'inset(100% 0 0 0)';
      if (flt.indexOf('down') >= 0 || sub === 1) startW = 'inset(0 0 100% 0)';
      else if (flt.indexOf('left') >= 0 || sub === 2) startW = 'inset(0 0 0 100%)';
      else if (flt.indexOf('right') >= 0 || sub === 8) startW = 'inset(0 100% 0 0)';
      kf = [
        { clipPath: startW, opacity: 1 },
        { clipPath: 'inset(0 0 0 0)', opacity: 1 }
      ];
    } else if (flt.indexOf('barn') === 0) {
      var isHorzB = flt.indexOf('horizontal') >= 0;
      var stB = isHorzB ? 'inset(50% 0 50% 0)' : 'inset(0 50% 0 50%)';
      kf = [{ clipPath: stB, opacity: 1 }, { clipPath: 'inset(0 0 0 0)', opacity: 1 }];
    } else if (flt.indexOf('circle') === 0) {
      kf = [{ clipPath: 'circle(0% at 50% 50%)', opacity: 1 }, { clipPath: 'circle(85% at 50% 50%)', opacity: 1 }];
    } else if (flt.indexOf('diamond') === 0) {
      kf = [
        { clipPath: 'polygon(50% 50%, 50% 50%, 50% 50%, 50% 50%)', opacity: 1 },
        { clipPath: 'polygon(50% -40%, 140% 50%, 50% 140%, -40% 50%)', opacity: 1 }
      ];
    } else if (flt.indexOf('plus') === 0) {
      kf = [
        { clipPath: 'polygon(48% 48%, 52% 48%, 52% 52%, 48% 52%)', opacity: 1 },
        { clipPath: 'polygon(0% 0%, 100% 0%, 100% 100%, 0% 100%)', opacity: 1 }
      ];
    } else if (flt.indexOf('wheel') === 0 || flt.indexOf('wedge') === 0) {
      kf = [
        { clipPath: 'polygon(50% 50%, 50% 0%, 50% 0%, 50% 50%)', opacity: 0.2 },
        { clipPath: 'polygon(50% 50%, 50% 0%, 100% 0%, 100% 50%)', opacity: 1, offset: 0.25 },
        { clipPath: 'polygon(50% 50%, 50% 0%, 100% 0%, 100% 100%, 0% 100%)', opacity: 1, offset: 0.65 },
        { clipPath: 'polygon(0% 0%, 100% 0%, 100% 100%, 0% 100%)', opacity: 1 }
      ];
    } else if (flt.indexOf('blinds') === 0 || flt.indexOf('randombar') === 0 || flt.indexOf('checkerboard') === 0) {
      kf = [
        { opacity: 0, clipPath: 'inset(0 0 100% 0)', filter: 'blur(2px)' },
        { opacity: 0.7, clipPath: 'inset(0 0 35% 0)', filter: 'blur(0.5px)', offset: 0.5 },
        { opacity: 1, clipPath: 'inset(0 0 0 0)', filter: 'blur(0px)' }
      ];
    } else if (flt.indexOf('strips') === 0) {
      kf = [
        { clipPath: 'polygon(0 0, 0 0, 0 0)', opacity: 0.4 },
        { clipPath: 'polygon(0 0, 200% 0, 0 200%)', opacity: 1 }
      ];
    } else if (flt.indexOf('dissolve') === 0) {
      kf = [
        { opacity: 0, filter: 'contrast(1.6) blur(4px)' },
        { opacity: 1, filter: 'contrast(1) blur(0px)' }
      ];
    }

    // 2. Preset ID mapping (all 35+ PC Entrance / Exit presets)
    if (!kf) {
      if (pid === 1) { // Appear / Disappear
        kf = [{ opacity: 0 }, { opacity: 1 }];
      } else if (pid === 2) { // Fly In / Fly Out (8 directions)
        var off = getFlyOffset(sub || 4, canvasW, canvasH);
        kf = [
          { transform: composeTransform(baseT, 'translate(' + off.dx.toFixed(0) + 'px,' + off.dy.toFixed(0) + 'px)'), opacity: 0.9 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 12) { // Peek In / Peek Out
        var pOff = sub === 1 ? 'translateY(-36px)' : sub === 2 ? 'translateX(44px)' : sub === 8 ? 'translateX(-44px)' : 'translateY(36px)';
        var pClip = sub === 1 ? 'inset(0 0 100% 0)' : sub === 2 ? 'inset(0 0 0 100%)' : sub === 8 ? 'inset(0 100% 0 0)' : 'inset(100% 0 0 0)';
        kf = [
          { transform: composeTransform(baseT, pOff), clipPath: pClip, opacity: 0.6 },
          { transform: baseT, clipPath: 'inset(0 0 0 0)', opacity: 1 }
        ];
      } else if (pid === 42 || pid === 41) { // Float In / Rise Up / Sink Down
        var fy = (sub === 1) ? -54 : 54;
        kf = [
          { transform: composeTransform(baseT, 'translateY(' + fy + 'px)'), opacity: 0 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 16) { // Split
        var spClip = (sub === 10 || sub === 26) ? 'inset(50% 0 50% 0)' : 'inset(0 50% 0 50%)';
        kf = [{ clipPath: spClip, opacity: 1 }, { clipPath: 'inset(0 0 0 0)', opacity: 1 }];
      } else if (pid === 22) { // Wipe
        var wClip = sub === 1 ? 'inset(0 0 100% 0)' : sub === 2 ? 'inset(0 0 0 100%)' : sub === 8 ? 'inset(0 100% 0 0)' : 'inset(100% 0 0 0)';
        kf = [{ clipPath: wClip, opacity: 1 }, { clipPath: 'inset(0 0 0 0)', opacity: 1 }];
      } else if (pid === 6 || pid === 4) { // Shape Circle / Box
        kf = [{ clipPath: 'circle(0% at 50% 50%)', opacity: 1 }, { clipPath: 'circle(85% at 50% 50%)', opacity: 1 }];
      } else if (pid === 8) { // Diamond
        kf = [
          { clipPath: 'polygon(50% 50%, 50% 50%, 50% 50%, 50% 50%)', opacity: 1 },
          { clipPath: 'polygon(50% -40%, 140% 50%, 50% 140%, -40% 50%)', opacity: 1 }
        ];
      } else if (pid === 13) { // Plus
        kf = [
          { clipPath: 'polygon(48% 48%, 52% 48%, 52% 52%, 48% 52%)', opacity: 1 },
          { clipPath: 'polygon(0% 0%, 100% 0%, 100% 100%, 0% 100%)', opacity: 1 }
        ];
      } else if (pid === 21 || pid === 19) { // Wheel / Wedge
        kf = [
          { clipPath: 'polygon(50% 50%, 50% 0%, 50% 0%, 50% 50%)', opacity: 0.25 },
          { clipPath: 'polygon(50% 50%, 50% 0%, 100% 0%, 100% 100%, 0% 100%)', opacity: 1, offset: 0.65 },
          { clipPath: 'polygon(0% 0%, 100% 0%, 100% 100%, 0% 100%)', opacity: 1 }
        ];
      } else if (pid === 3 || pid === 5 || pid === 14 || pid === 17) { // Blinds / Checker / RandomBars / Strips
        kf = [
          { clipPath: 'inset(0 0 100% 0)', opacity: 0.2 },
          { clipPath: 'inset(0 0 0 0)', opacity: 1 }
        ];
      } else if (pid === 9) { // Dissolve
        kf = [{ opacity: 0, filter: 'blur(5px)' }, { opacity: 1, filter: 'blur(0px)' }];
      } else if (pid === 23 || pid === 53 || pid === 32) { // Zoom / Magnify
        kf = [
          { transform: composeTransform(baseT, 'scale(0.18)'), opacity: 0 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 31) { // Grow & Turn
        kf = [
          { transform: composeTransform(baseT, 'scale(0.22) rotate(-90deg)'), opacity: 0 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 18) { // Swivel
        kf = [
          { transform: composeTransform(baseT, 'rotateY(-90deg)'), opacity: 0 },
          { transform: composeTransform(baseT, 'rotateY(22deg)'), opacity: 1, offset: 0.65 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 26) { // Bounce
        kf = [
          { transform: composeTransform(baseT, 'translateY(-110px) scale(0.72)'), opacity: 0, offset: 0 },
          { transform: composeTransform(baseT, 'translateY(0px) scale(1.04, 0.94)'), opacity: 1, offset: 0.44 },
          { transform: composeTransform(baseT, 'translateY(-36px) scale(0.98, 1.03)'), opacity: 1, offset: 0.64 },
          { transform: composeTransform(baseT, 'translateY(0px) scale(1.02, 0.98)'), opacity: 1, offset: 0.78 },
          { transform: composeTransform(baseT, 'translateY(-12px)'), opacity: 1, offset: 0.9 },
          { transform: baseT, opacity: 1, offset: 1 }
        ];
      } else if (pid === 55) { // Expand / Collapse
        kf = [
          { transform: composeTransform(baseT, 'scaleX(0.12)'), opacity: 0 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 34) { // Compress
        kf = [
          { transform: composeTransform(baseT, 'scaleX(2.1)'), opacity: 0 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 15) { // Spiral In
        kf = [
          { transform: composeTransform(baseT, 'translate(-160px,-110px) scale(0.15) rotate(-540deg)'), opacity: 0 },
          { transform: composeTransform(baseT, 'translate(55px,40px) scale(0.65) rotate(-180deg)'), opacity: 0.85, offset: 0.6 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 39 || pid === 47) { // Pinwheel / Spinner
        kf = [
          { transform: composeTransform(baseT, 'scale(0.1) rotate(-720deg)'), opacity: 0 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 49) { // Whip
        kf = [
          { transform: composeTransform(baseT, 'translateX(140px) skewX(-28deg) scaleX(0.4)'), opacity: 0 },
          { transform: composeTransform(baseT, 'translateX(-10px) skewX(8deg)'), opacity: 1, offset: 0.78 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 37) { // Drop
        kf = [
          { transform: composeTransform(baseT, 'translateY(-130px)'), opacity: 0, offset: 0 },
          { transform: composeTransform(baseT, 'translateY(0px)'), opacity: 1, offset: 0.65 },
          { transform: composeTransform(baseT, 'translateY(-18px)'), opacity: 1, offset: 0.82 },
          { transform: baseT, opacity: 1, offset: 1 }
        ];
      } else if (pid === 51) { // Flip (Text)
        kf = [
          { transform: composeTransform(baseT, 'rotateX(-90deg) scale(0.8)'), opacity: 0 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 25 || pid === 45) { // Boomerang / Sling
        kf = [
          { transform: composeTransform(baseT, 'translate(-180px,-70px) rotate(-35deg) scale(0.4)'), opacity: 0 },
          { transform: composeTransform(baseT, 'translate(35px,12px) rotate(8deg) scale(1.06)'), opacity: 1, offset: 0.72 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 38) { // Light Speed
        kf = [
          { transform: composeTransform(baseT, 'translateX(-260px) skewX(-34deg)'), opacity: 0 },
          { transform: composeTransform(baseT, 'translateX(16px) skewX(12deg)'), opacity: 1, offset: 0.72 },
          { transform: baseT, opacity: 1 }
        ];
      } else if (pid === 28) { // Credits
        kf = [
          { transform: composeTransform(baseT, 'translateY(' + (canvasH * 0.65).toFixed(0) + 'px)'), opacity: 0.2 },
          { transform: baseT, opacity: 1 }
        ];
      } else { // Default Fade (pid=10 & fallback)
        kf = [{ opacity: 0 }, { opacity: 1 }];
      }
    }

    return isExit ? kf.slice().reverse() : kf;
  }

  function applyColorHighlight(el, clr, attrName) {
    var isObject = attrName === 'object';
    var isFont = attrName && (attrName.indexOf('color') >= 0 && attrName.indexOf('fill') < 0);
    if (isObject) {
      var objSvg = el.querySelector('svg path, svg rect, svg ellipse, svg polygon');
      if (objSvg) objSvg.setAttribute('fill', clr);
      else el.style.backgroundColor = clr;
      var objSpans = el.querySelectorAll('span, .para');
      for (var oi = 0; oi < objSpans.length; oi++) objSpans[oi].style.color = '#FFFFFF';
      el.style.color = '#FFFFFF';
    } else if (isFont) {
      var spans = el.querySelectorAll('span, .para');
      for (var i = 0; i < spans.length; i++) spans[i].style.color = clr;
      el.style.color = clr;
    } else {
      var shapeSvg = el.querySelector('svg path, svg rect, svg ellipse, svg polygon');
      if (shapeSvg) {
        shapeSvg.setAttribute('fill', clr);
      } else {
        el.style.backgroundColor = clr;
      }
    }
  }

  // Parse OOXML <p:animMotion path="M ... L ... C ... Z E"> into normalized segments
  function parseMotionPathSegments(pathStr, canvasW, canvasH) {
    if (!pathStr) return [];
    var tokens = pathStr.trim().match(/[MLCZmlczEe]|[-+]?\d*\.?\d+(?:[eE][-+]?\d+)?/g) || [];
    var segs = [];
    var cx = 0, cy = 0, sx = 0, sy = 0;
    var i = 0, cmd = 'M';
    while (i < tokens.length) {
      var tk = tokens[i];
      if (/^[MLCZmlczEe]$/.test(tk)) {
        cmd = tk;
        i++;
        if (cmd === 'Z' || cmd === 'z') {
          segs.push({ t: 'L', x0: cx, y0: cy, x1: sx, y1: sy });
          cx = sx; cy = sy;
        }
        continue;
      }
      if (cmd === 'M' || cmd === 'm') {
        var nx = parseFloat(tokens[i++]) * canvasW;
        var ny = parseFloat(tokens[i++]) * canvasH;
        if (cmd === 'm') { nx += cx; ny += cy; }
        cx = sx = nx; cy = sy = ny;
        cmd = (cmd === 'm') ? 'l' : 'L';
      } else if (cmd === 'L' || cmd === 'l') {
        var lx = parseFloat(tokens[i++]) * canvasW;
        var ly = parseFloat(tokens[i++]) * canvasH;
        if (cmd === 'l') { lx += cx; ly += cy; }
        segs.push({ t: 'L', x0: cx, y0: cy, x1: lx, y1: ly });
        cx = lx; cy = ly;
      } else if (cmd === 'C' || cmd === 'c') {
        var x1 = parseFloat(tokens[i++]) * canvasW;
        var y1 = parseFloat(tokens[i++]) * canvasH;
        var x2 = parseFloat(tokens[i++]) * canvasW;
        var y2 = parseFloat(tokens[i++]) * canvasH;
        var x3 = parseFloat(tokens[i++]) * canvasW;
        var y3 = parseFloat(tokens[i++]) * canvasH;
        if (cmd === 'c') {
          x1 += cx; y1 += cy; x2 += cx; y2 += cy; x3 += cx; y3 += cy;
        }
        segs.push({ t: 'C', x0: cx, y0: cy, x1: x1, y1: y1, x2: x2, y2: y2, x3: x3, y3: y3 });
        cx = x3; cy = y3;
      } else {
        i++;
      }
    }
    return segs;
  }

  function evalMotionPath(segs, u) {
    if (!segs || segs.length === 0) return { x: 0, y: 0, angle: 0 };
    var clamped = Math.max(0, Math.min(1, u));
    var total = segs.length;
    var fIdx = Math.min(total - 1, Math.floor(clamped * total));
    var t = (clamped * total) - fIdx;
    if (clamped >= 1) { fIdx = total - 1; t = 1; }
    var s = segs[fIdx];
    if (s.t === 'L') {
      var x = s.x0 + (s.x1 - s.x0) * t;
      var y = s.y0 + (s.y1 - s.y0) * t;
      return { x: x, y: y, angle: Math.atan2(s.y1 - s.y0, s.x1 - s.x0) * 180 / Math.PI };
    }
    var mt = 1 - t;
    var bx = mt*mt*mt*s.x0 + 3*mt*mt*t*s.x1 + 3*mt*t*t*s.x2 + t*t*t*s.x3;
    var by = mt*mt*mt*s.y0 + 3*mt*mt*t*s.y1 + 3*mt*t*t*s.y2 + t*t*t*s.y3;
    var dx = 3*mt*mt*(s.x1 - s.x0) + 6*mt*t*(s.x2 - s.x1) + 3*t*t*(s.x3 - s.x2);
    var dy = 3*mt*mt*(s.y1 - s.y0) + 6*mt*t*(s.y2 - s.y1) + 3*t*t*(s.y3 - s.y2);
    return { x: bx, y: by, angle: Math.atan2(dy, dx) * 180 / Math.PI };
  }

  function playSingleEffect(container, fx, instant, deps, state, onDone) {
    var targets = resolveTargets(container, fx);
    if (targets.length === 0) {
      if (onDone) onDone();
      return;
    }

    if (!instant) {
      if (fx.sound && deps.playSoundFile) deps.playSoundFile(fx.sound);
      else if (fx.soundPreset && window.PptxTransitionEngine) {
        window.PptxTransitionEngine.playSoundPreset(fx.soundPreset);
      }
    }

    // 1. Media Call (<p:cmd>)
    if (fx.cls === 'mediacall') {
      var act = fx.media || 'play';
      for (var mi = 0; mi < targets.length; mi++) {
        var boxM = targets[mi];
        var mEl = boxM.querySelector('audio, video');
        if (mEl) {
          try {
            if (act === 'pause') mEl.pause();
            else if (act === 'stop') { mEl.pause(); mEl.currentTime = 0; }
            else if (!instant) { var pr = mEl.play(); if (pr && pr.catch) pr.catch(function() {}); }
          } catch (e) {}
        } else if (!instant && act === 'play' && boxM.classList.contains('media-video-box')) {
          var vFile = boxM.getAttribute('data-video-file') || '';
          var vLoop = boxM.getAttribute('data-video-loop') === '1';
          var vMute = boxM.getAttribute('data-video-mute') === '1';
          if (vFile && window.AndroidBridge && window.AndroidBridge.onPlayEmbeddedVideo) {
            window.AndroidBridge.onPlayEmbeddedVideo(vFile, vLoop, vMute);
          }
        }
      }
      if (onDone) onDone();
      return;
    }

    var dur = Math.max(10, fx.dur || 500);
    var repStr = fx.rep || '1';
    var isUntilNextClick = (repStr === 'untilNextClick');
    var isIndefinite = (repStr === 'indefinite' || isUntilNextClick);
    var iterations = isIndefinite ? Infinity : Math.max(1, Math.min(20, parseFloat(repStr) || 1));
    var easing = resolveEasing(fx);

    // 2. Motion Path (Cubic Bezier RAF)
    if (fx.cls === 'path' && fx.path) {
      var segs = parseMotionPathSegments(fx.path, deps.CANVAS_W, deps.CANVAS_H);
      if (segs.length === 0) { if (onDone) onDone(); return; }
      var endPt = fx.autoRev ? evalMotionPath(segs, 0) : evalMotionPath(segs, 1);
      if (instant || isIndefinite) {
        for (var pi = 0; pi < targets.length; pi++) {
          var tEl = targets[pi];
          var curDx = parseFloat(tEl.getAttribute('data-motion-dx') || '0') || 0;
          var curDy = parseFloat(tEl.getAttribute('data-motion-dy') || '0') || 0;
          tEl.setAttribute('data-motion-dx', String(curDx + endPt.x));
          tEl.setAttribute('data-motion-dy', String(curDy + endPt.y));
          tEl.style.transform = baseTransformOf(tEl);
        }
        applyAfterEffect(targets, fx, state);
        if (instant) { if (onDone) onDone(); return; }
      }
      var remainingM = targets.length;
      var finishOneM = function() {
        remainingM--;
        if (remainingM <= 0) {
          applyAfterEffect(targets, fx, state);
          if (onDone) onDone();
        }
      };
      for (var m2 = 0; m2 < targets.length; m2++) {
        (function(elM) {
          var initDx = parseFloat(elM.getAttribute('data-motion-dx') || '0') || 0;
          var initDy = parseFloat(elM.getAttribute('data-motion-dy') || '0') || 0;
          var initRot = parseFloat(elM.getAttribute('data-extra-rot') || '0') || 0;
          var startT = performance.now();
          function tick(now) {
            var elapsed = now - startT;
            var cycle = elapsed / dur;
            if (!isIndefinite && cycle >= iterations) {
              elM.setAttribute('data-motion-dx', String(initDx + endPt.x));
              elM.setAttribute('data-motion-dy', String(initDy + endPt.y));
              elM.setAttribute('data-extra-rot', String(initRot));
              elM.style.transform = baseTransformOf(elM);
              finishOneM();
              return;
            }
            var frac = cycle - Math.floor(cycle);
            var u = fx.autoRev ? (frac < 0.5 ? frac * 2 : (1 - frac) * 2) : frac;
            var eased = u < 0.5 ? 2*u*u : 1 - Math.pow(-2*u + 2, 2)/2;
            var pt = evalMotionPath(segs, eased);
            elM.setAttribute('data-motion-dx', String(initDx + pt.x));
            elM.setAttribute('data-motion-dy', String(initDy + pt.y));
            if (fx.autoRot) elM.setAttribute('data-extra-rot', String(initRot + pt.angle));
            elM.style.transform = baseTransformOf(elM);
            var rafId = requestAnimationFrame(tick);
            if (deps.registerRaf) deps.registerRaf(rafId, isUntilNextClick);
          }
          var firstRaf = requestAnimationFrame(tick);
          if (deps.registerRaf) deps.registerRaf(firstRaf, isUntilNextClick);
        })(targets[m2]);
      }
      if (isIndefinite && onDone) onDone();
      return;
    }

    // 3. Emphasis (all 18+ PC presets)
    if (fx.cls === 'emph') {
      var pidE = fx.pid || 26;
      if (instant) {
        for (var ei = 0; ei < targets.length; ei++) {
          var elE = targets[ei];
          if (pidE === 8 || fx.rot != null) {
            var curR = parseFloat(elE.getAttribute('data-extra-rot') || '0') || 0;
            elE.setAttribute('data-extra-rot', String(curR + (fx.rot != null ? fx.rot : 360)));
            elE.style.transform = baseTransformOf(elE);
          } else if (pidE === 6 || fx.sx != null || fx.sy != null) {
            var curSx = parseFloat(elE.getAttribute('data-extra-sx') || '1') || 1;
            var curSy = parseFloat(elE.getAttribute('data-extra-sy') || '1') || 1;
            elE.setAttribute('data-extra-sx', String(curSx * (fx.sx || 1.3)));
            elE.setAttribute('data-extra-sy', String(curSy * (fx.sy || fx.sx || 1.3)));
            elE.style.transform = baseTransformOf(elE);
          } else if (pidE === 28) elE.style.filter = 'saturate(0.12)';
          else if (pidE === 29) elE.style.filter = 'brightness(0.62)';
          else if (pidE === 30) elE.style.filter = 'brightness(1.32)';
          else if (pidE === 9) elE.style.opacity = '0.45';
          else if (pidE === 35) elE.style.textDecoration = 'underline';
          else if (pidE === 15) elE.style.fontWeight = 'bold';
          else if (fx.clr) applyColorHighlight(elE, fx.clr, fx.clrAttr);
        }
        applyAfterEffect(targets, fx, state);
        if (onDone) onDone();
        return;
      }

      var remE = targets.length;
      var doneE = function() {
        remE--;
        if (remE <= 0) {
          applyAfterEffect(targets, fx, state);
          if (onDone) onDone();
        }
      };

      for (var ej = 0; ej < targets.length; ej++) {
        (function(elEm) {
          var baseT = baseTransformOf(elEm);
          var kfE = null;
          var persistTransform = null;

          // Word/Letter emphasis (Wave, Shimmer, Bold Reveal)
          if (fx.iter && (pidE === 36 || pidE === 23 || pidE === 15)) {
            var unitsE = splitTargetUnits(elEm, fx.iter);
            if (unitsE.length > 0) {
              var stepDelay = fx.iterAbs || Math.max(25, Math.round(dur * (fx.iterPct || 0.1)));
              var uLeft = unitsE.length;
              for (var ui = 0; ui < unitsE.length; ui++) {
                var ukf = pidE === 36
                  ? [{ transform: 'translateY(0px)' }, { transform: 'translateY(-14px)', offset: 0.45 }, { transform: 'translateY(0px)' }]
                  : pidE === 23
                    ? [{ opacity: 1, transform: 'scale(1)' }, { opacity: 0.45, transform: 'scale(1.22) rotate(5deg)', offset: 0.5 }, { opacity: 1, transform: 'scale(1)' }]
                    : [{ fontWeight: '400', transform: 'scale(1)' }, { fontWeight: '800', transform: 'scale(1.08)' }];
                deps.safeAnimate(unitsE[ui], ukf, {
                  duration: Math.max(220, Math.round(dur * 0.65)),
                  delay: ui * stepDelay,
                  iterations: iterations,
                  easing: easing,
                  fill: pidE === 15 ? 'forwards' : 'none',
                  untilNextClick: isUntilNextClick
                }, function() {
                  uLeft--;
                  if (uLeft <= 0) doneE();
                });
              }
              return;
            }
          }

          if (pidE === 8 || fx.rot != null) { // Spin
            var rotDeg = fx.rot != null ? fx.rot : 360;
            kfE = [
              { transform: baseT },
              { transform: composeTransform(baseT, 'rotate(' + rotDeg + 'deg)') }
            ];
            persistTransform = function() {
              if (!fx.autoRev && !isIndefinite) {
                var r0 = parseFloat(elEm.getAttribute('data-extra-rot') || '0') || 0;
                elEm.setAttribute('data-extra-rot', String(r0 + rotDeg));
                elEm.style.transform = baseTransformOf(elEm);
              }
            };
          } else if (pidE === 6 || fx.sx != null || fx.sy != null) { // Grow/Shrink
            var sxE = fx.sx || 1.3;
            var syE = fx.sy || sxE;
            kfE = [
              { transform: baseT },
              { transform: composeTransform(baseT, 'scale(' + sxE + ',' + syE + ')') }
            ];
            persistTransform = function() {
              if (!fx.autoRev && !isIndefinite) {
                var s0x = parseFloat(elEm.getAttribute('data-extra-sx') || '1') || 1;
                var s0y = parseFloat(elEm.getAttribute('data-extra-sy') || '1') || 1;
                elEm.setAttribute('data-extra-sx', String(s0x * sxE));
                elEm.setAttribute('data-extra-sy', String(s0y * syE));
                elEm.style.transform = baseTransformOf(elEm);
              }
            };
          } else if (pidE === 33) { // Teeter
            kfE = [
              { transform: baseT },
              { transform: composeTransform(baseT, 'rotate(-7deg)'), offset: 0.2 },
              { transform: composeTransform(baseT, 'rotate(7deg)'), offset: 0.45 },
              { transform: composeTransform(baseT, 'rotate(-5deg)'), offset: 0.7 },
              { transform: composeTransform(baseT, 'rotate(4deg)'), offset: 0.85 },
              { transform: baseT }
            ];
          } else if (pidE === 27) { // Color Pulse
            var pulseC = fx.clr || '#F59E0B';
            kfE = [
              { filter: 'drop-shadow(0 0 0px transparent) saturate(1)' },
              { filter: 'drop-shadow(0 0 18px ' + pulseC + ') saturate(1.85) brightness(1.12)', offset: 0.5 },
              { filter: 'drop-shadow(0 0 0px transparent) saturate(1)' }
            ];
          } else if (pidE === 28) { // Desaturate
            kfE = [{ filter: 'saturate(1)' }, { filter: 'saturate(0.1)' }];
          } else if (pidE === 29) { // Darken
            kfE = [{ filter: 'brightness(1)' }, { filter: 'brightness(0.62)' }];
          } else if (pidE === 30) { // Lighten
            kfE = [{ filter: 'brightness(1)' }, { filter: 'brightness(1.35)' }];
          } else if (pidE === 9) { // Transparency
            kfE = [{ opacity: 1 }, { opacity: 0.45 }];
          } else if (pidE === 3 || pidE === 19 || pidE === 20 || fx.clr) { // Fill / Font / Object Color
            var targetClr = fx.clr || (pidE === 19 ? '#DC2626' : (pidE === 20 ? '#2563EB' : '#F97316'));
            var clrAttr = fx.clrAttr || (pidE === 19 ? 'style.color' : (pidE === 20 ? 'object' : 'fillcolor'));
            applyColorHighlight(elEm, targetClr, clrAttr);
            kfE = [{ opacity: 0.55 }, { opacity: 1 }];
          } else if (pidE === 35) { // Underline
            elEm.style.textDecoration = 'underline';
            kfE = [{ opacity: 0.55 }, { opacity: 1 }];
          } else if (pidE === 14 || pidE === 15) { // Bold Flash / Reveal
            kfE = pidE === 14
              ? [{ fontWeight: '400', transform: baseT }, { fontWeight: '800', transform: composeTransform(baseT, 'scale(1.06)'), offset: 0.5 }, { fontWeight: '400', transform: baseT }]
              : [{ fontWeight: '400' }, { fontWeight: '800' }];
          } else if (pidE === 13) { // Blink
            kfE = [{ opacity: 1 }, { opacity: 0.08, offset: 0.25 }, { opacity: 1, offset: 0.5 }, { opacity: 0.08, offset: 0.75 }, { opacity: 1 }];
          } else if (pidE === 16) { // Blast
            kfE = [
              { transform: baseT, opacity: 1 },
              { transform: composeTransform(baseT, 'scale(1.35)'), opacity: 0.55, offset: 0.45 },
              { transform: baseT, opacity: 1 }
            ];
          } else { // Default Pulse (pid=26)
            kfE = [
              { transform: baseT, opacity: 1 },
              { transform: composeTransform(baseT, 'scale(1.1)'), opacity: 0.82, offset: 0.5 },
              { transform: baseT, opacity: 1 }
            ];
          }

          deps.safeAnimate(elEm, kfE, {
            duration: dur,
            iterations: iterations,
            direction: fx.autoRev ? 'alternate' : 'normal',
            easing: easing,
            fill: (pidE === 28 || pidE === 29 || pidE === 30 || pidE === 9 || pidE === 15) ? 'forwards' : 'none',
            untilNextClick: isUntilNextClick
          }, function() {
            if (persistTransform) persistTransform();
            doneE();
          });
        })(targets[ej]);
      }
      if (isIndefinite && onDone) onDone();
      return;
    }

    // 4. Entrance & Exit (supporting word/letter iteration)
    var isExit = (fx.cls === 'exit');
    if (instant) {
      for (var ii = 0; ii < targets.length; ii++) {
        targets[ii].style.visibility = isExit ? 'hidden' : 'visible';
        targets[ii].style.opacity = isExit ? '0' : '1';
        targets[ii].style.clipPath = '';
        targets[ii].style.filter = '';
        targets[ii].style.transform = baseTransformOf(targets[ii]);
      }
      applyAfterEffect(targets, fx, state);
      if (onDone) onDone();
      return;
    }

    var rem = targets.length;
    var doneOne = function() {
      rem--;
      if (rem <= 0) {
        applyAfterEffect(targets, fx, state);
        if (onDone) onDone();
      }
    };

    for (var ti = 0; ti < targets.length; ti++) {
      (function(el) {
        el.style.visibility = 'visible';

        // Word / Letter staggered animation (<p:iterate type="wd|lt">)
        if (fx.iter && (fx.iter === 'wd' || fx.iter === 'lt')) {
          var units = splitTargetUnits(el, fx.iter);
          if (units.length > 0) {
            el.style.opacity = '1';
            var unitDelay = fx.iterAbs || Math.max(22, Math.round(dur * (fx.iterPct || 0.1)));
            var uRem = units.length;
            for (var ui2 = 0; ui2 < units.length; ui2++) {
              (function(uEl, idxU) {
                if (!isExit) uEl.style.opacity = '0';
                var uKf = buildEntranceKeyframes(uEl, fx, isExit, deps.CANVAS_W * 0.35, deps.CANVAS_H * 0.35);
                deps.safeAnimate(uEl, uKf, {
                  duration: Math.max(140, Math.round(dur * 0.55)),
                  delay: idxU * unitDelay,
                  easing: easing,
                  fill: 'forwards',
                  untilNextClick: isUntilNextClick
                }, function() {
                  uEl.style.opacity = isExit ? '0' : '1';
                  uRem--;
                  if (uRem <= 0) {
                    if (isExit) { el.style.visibility = 'hidden'; el.style.opacity = '0'; }
                    doneOne();
                  }
                });
              })(units[ui2], ui2);
            }
            return;
          }
        }

        var kf = buildEntranceKeyframes(el, fx, isExit, deps.CANVAS_W, deps.CANVAS_H);
        deps.safeAnimate(el, kf, {
          duration: dur,
          iterations: iterations,
          direction: fx.autoRev ? 'alternate' : 'normal',
          easing: easing,
          fill: 'forwards',
          untilNextClick: isUntilNextClick
        }, function() {
          if (isExit) {
            el.style.visibility = 'hidden';
            el.style.opacity = '0';
          } else {
            el.style.visibility = 'visible';
            el.style.opacity = '1';
            el.style.clipPath = '';
            el.style.filter = '';
            el.style.transform = baseTransformOf(el);
          }
          doneOne();
        });
      })(targets[ti]);
    }
  }

  window.PptxAnimationEngine = {
    baseTransformOf: baseTransformOf,
    resolveTargets: resolveTargets,
    playSingleEffect: playSingleEffect
  };
})();
"""
}
