// Link Tablet wall page agent (1.15.0). The mod injects this into every
// wall page and calls sync(state) a few times a second: every viewer's copy
// shows the same scroll spot and follows the same video timeline, and the
// sound is mixed for where THIS viewer stands. Rules: no network calls, and
// the only global is window.__linktablet. Reports go back on the console.
window.__linktablet = (function () {
  var lastReport = 0;

  // the document plus one level of same-origin iframes
  function docs() {
    var out = [document];
    var frames = document.querySelectorAll('iframe');
    for (var i = 0; i < frames.length; i++) {
      try {
        var d = frames[i].contentDocument;
        if (d) out.push(d);
      } catch (e) { /* cross-origin frame */ }
    }
    return out;
  }

  function mediaElements() {
    var all = [];
    docs().forEach(function (d) {
      var found = d.querySelectorAll('video, audio');
      for (var i = 0; i < found.length; i++) all.push(found[i]);
    });
    return all;
  }

  function onScreenArea(el) {
    var r = el.getBoundingClientRect();
    var w = Math.max(0, Math.min(r.right, innerWidth) - Math.max(r.left, 0));
    var h = Math.max(0, Math.min(r.bottom, innerHeight) - Math.max(r.top, 0));
    return w * h;
  }

  // the largest on-screen video, else the first audio element
  function primary(list) {
    var best = null, area = 0, audio = null;
    for (var i = 0; i < list.length; i++) {
      var el = list[i];
      if (el.tagName === 'VIDEO') {
        var a = onScreenArea(el);
        if (a > area) { area = a; best = el; }
      } else if (!audio) {
        audio = el;
      }
    }
    return best || audio;
  }

  // YouTube watch page (walls load it: the embeds don't play without a
  // referrer): make the player fill the whole wall
  function youtubeFill() {
    if (!/(^|\.)youtube\.com$/.test(location.hostname) || location.pathname !== '/watch') return;
    if (document.getElementById('linktablet-fill')) return;
    var s = document.createElement('style');
    s.id = 'linktablet-fill';
    s.textContent = 'html,body{overflow:hidden!important;background:#000!important}'
      + '#movie_player,.html5-video-player{position:fixed!important;left:0!important;top:0!important;'
      + 'width:100vw!important;height:100vh!important;z-index:2147483647!important;background:#000!important}'
      + '.html5-main-video{left:0!important;top:0!important;width:100vw!important;height:100vh!important;'
      + 'object-fit:contain!important}';
    (document.head || document.documentElement).appendChild(s);
    window.dispatchEvent(new Event('resize'));
  }

  function report(list) {
    var now = Date.now();
    if (now - lastReport < 1000) return;
    lastReport = now;
    var el = primary(list);
    var root = document.documentElement, body = document.body;
    var sw = Math.max(root.scrollWidth, body ? body.scrollWidth : 0);
    var sh = Math.max(root.scrollHeight, body ? body.scrollHeight : 0);
    console.log('linktablet:' + JSON.stringify({
      m: !!el,
      d: el && isFinite(el.duration) ? el.duration : -1,
      c: el ? el.currentTime : 0,
      p: el ? el.paused : true,
      sx: Math.max(0, sw - innerWidth),
      sy: Math.max(0, sh - innerHeight)
    }));
  }

  // Watch together: follow the wall's timeline. Drift > 1 s re-seeks, at
  // most every 2 s (WallSync.DRIFT_SEEK_S / SEEK_COOLDOWN_MS). YouTube ads
  // differ per viewer, so sync waits until an ad is over. playbackRate is
  // never touched; live streams (no finite duration) only play/pause.
  var lastSeek = 0;
  function syncMedia(el, target) {
    if (!el || !target) return;
    if (document.querySelector('.ad-showing')) return;
    if (target.playing && el.paused) {
      var p = el.play();
      if (p && p.catch) p.catch(function () { /* the next sync tries again */ });
    } else if (!target.playing && !el.paused) {
      el.pause();
    }
    if (!isFinite(el.duration)) return;
    var pos = Math.min(target.pos, el.duration);
    if (Math.abs(el.currentTime - pos) > 1.0 && Date.now() - lastSeek >= 2000 && !(el.ended && pos >= el.duration - 0.25)) {
      lastSeek = Date.now();
      el.currentTime = pos;
    }
  }

  // Sound from the wall: every media element plays through ONE graph per
  // page — source -> gain -> stereo pan -> speakers — and the mod sets
  // gain and pan from where this viewer stands. If routing fails, the
  // element's own volume carries the gain (no pan).
  var ctx = null;
  var wired = new WeakSet();
  function wire(el) {
    if (wired.has(el)) return;
    wired.add(el);
    try {
      if (!ctx) ctx = new (window.AudioContext || window.webkitAudioContext)();
      var src = ctx.createMediaElementSource(el);
      var g = ctx.createGain(), p = ctx.createStereoPanner();
      g.gain.value = 0;
      src.connect(g); g.connect(p); p.connect(ctx.destination);
      el.__linktabletMix = { g: g, p: p };
    } catch (e) {
      el.__linktabletMix = null;
    }
  }
  function applyMix(list, gain, pan) {
    gain = Math.max(0, Math.min(1, +gain || 0));
    pan = Math.max(-1, Math.min(1, +pan || 0));
    if (ctx && ctx.state === 'suspended') ctx.resume();
    for (var i = 0; i < list.length; i++) {
      var el = list[i];
      wire(el);
      var mix = el.__linktabletMix;
      if (mix) {
        mix.g.gain.setTargetAtTime(gain, ctx.currentTime, 0.05);
        mix.p.pan.setTargetAtTime(pan, ctx.currentTime, 0.05);
        el.volume = 1;
      } else {
        el.volume = gain;
      }
      el.muted = false;
    }
  }

  function sync(state) {
    youtubeFill();
    // walls never open windows (the browser cancels them anyway)
    window.open = function () { return null; };
    var sx = state.sx | 0, sy = state.sy | 0;
    if (Math.abs(window.scrollX - sx) > 1 || Math.abs(window.scrollY - sy) > 1) window.scrollTo(sx, sy);
    var list = mediaElements();
    applyMix(list, state.gain, state.pan);
    syncMedia(primary(list), state.media);
    report(list);
  }

  return { sync: sync };
})();
