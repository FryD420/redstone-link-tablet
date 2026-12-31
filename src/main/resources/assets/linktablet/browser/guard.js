// Link Tablet wall sound guard (1.15.0). The mod injects this into EVERY
// frame of a wall page (the page and each of its iframes, cross-site ones
// included) when the frame starts and finishes loading and again with each
// sync, then hands it this viewer's mix(gain, pan) a few times a second.
// Every sound the frame makes goes through it:
//  - media elements (in the page, in shadow DOM, or never put in the page,
//    like new Audio()) start SILENT and play through a gain -> stereo pan
//    chain once they play. A page may still set volume and muted, but it
//    only reads its own values back: the real ones belong to the mod;
//  - Web Audio a page sends to its speakers is routed through the same
//    kind of chain, so it fades with distance too;
//  - speech synthesis is switched off.
// An empty same-origin frame a page writes into gets its own guard from
// here. Rules: no network calls; the only global is window.__linktabletGuard.
(function () {
  function install(win) {
    try {
      if (!win || win.__linktabletGuard) return win ? win.__linktabletGuard : null;
    } catch (e) {
      return null;   // a cross-site window: the mod injects that frame itself
    }
    var MP = win.HTMLMediaElement && win.HTMLMediaElement.prototype;
    if (!MP) return null;
    function desc(proto, name) { return Object.getOwnPropertyDescriptor(proto, name); }
    var volD = desc(MP, 'volume'), mutD = desc(MP, 'muted'), pausedD = desc(MP, 'paused');
    var autoD = desc(MP, 'autoplay'), connD = win.Node && desc(win.Node.prototype, 'isConnected');
    var realPlay = MP.play, realLoad = MP.load;
    var AC = win.AudioContext, Offline = win.OfflineAudioContext, Dest = win.AudioDestinationNode;
    var NP = win.AudioNode && win.AudioNode.prototype;
    var realConnect = NP && NP.connect, realDisconnect = NP && NP.disconnect;
    var realSource = AC && AC.prototype.createMediaElementSource;

    var gain = 0, pan = 0;       // silent until the mod's first mix
    var info = new WeakMap();    // element -> { vol, muted: what the page set; mode }
    var pending = new Set();     // elements still silent, or scaled: the mix reaches them
    var chains = [];             // one gain -> pan chain per live AudioContext that reached its speakers
    var children = [];           // guards of same-origin child frames: { win, g }
    var adopted = new WeakSet(); // child frame elements already watched for loads
    var own = null;              // this frame's own context for media elements

    // Modes: silent (not wired yet: really muted), graph (wired through our
    // chain), page (the page routed it into its own Web Audio graph, which
    // reaches the speakers through a chain), scaled (no Web Audio for it:
    // the element's volume carries the gain, no pan).
    function apply(el, s) {
      try {
        var m = s.mode === 'silent' || (s.mode === 'scaled' && gain <= 0);
        if (mutD.get.call(el) !== m) mutD.set.call(el, m);
        if (s.mode === 'silent') return;
        var v = s.mode === 'scaled' ? gain : 1;
        if (Math.abs(volD.get.call(el) - v) > 0.001) volD.set.call(el, v);
      } catch (e) { /* not a media element after all */ }
    }

    function track(el) {
      var s = info.get(el);
      if (!s) {
        s = { vol: volD.get.call(el), muted: mutD.get.call(el), mode: 'silent' };
        info.set(el, s);
      }
      if (s.mode === 'silent' || s.mode === 'scaled') {
        pending.add(el);
        apply(el, s);
      }
      return s;
    }

    function chainFor(ctx) {
      for (var i = 0; i < chains.length; i++) if (chains[i].ctx === ctx) return chains[i];
      var g = ctx.createGain(), p = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
      g.gain.value = gain;
      if (p) {
        p.pan.value = pan;
        realConnect.call(g, p);
        realConnect.call(p, ctx.destination);
      } else {
        realConnect.call(g, ctx.destination);
      }
      var c = { ctx: ctx, g: g, p: p };
      chains.push(c);
      return c;
    }

    function realtime(ctx) { return !(Offline && ctx instanceof Offline); }

    // Wired as late as possible (once it plays), so a page that builds its
    // own Web Audio graph for an element gets there first: an element can
    // only ever have ONE source node.
    function wire(el, s) {
      if (s.mode !== 'silent') return;
      try {
        if (!own) own = new AC();
        realConnect.call(realSource.call(own, el), chainFor(own).g);
        s.mode = 'graph';
        pending.delete(el);
      } catch (e) {
        s.mode = 'scaled';
      }
      apply(el, s);
    }

    // Web Audio: anything connected to a live context's speakers goes
    // through that context's chain instead (offline rendering is left alone)
    if (NP && realConnect && realDisconnect && Dest) {
      NP.connect = function (dest) {
        if (dest instanceof Dest && realtime(dest.context)) {
          var args = Array.prototype.slice.call(arguments);
          args[0] = chainFor(dest.context).g;
          realConnect.apply(this, args);
          return dest;
        }
        return realConnect.apply(this, arguments);
      };
      NP.disconnect = function (dest) {
        if (dest instanceof Dest && realtime(dest.context)) {
          var args = Array.prototype.slice.call(arguments);
          args[0] = chainFor(dest.context).g;
          return realDisconnect.apply(this, args);
        }
        return realDisconnect.apply(this, arguments);
      };
    }
    if (AC && realSource) {
      AC.prototype.createMediaElementSource = function (el) {
        var node = realSource.apply(this, arguments);
        try {
          var s = track(el);
          if (s.mode !== 'graph') {
            s.mode = 'page';
            pending.delete(el);
            apply(el, s);
          }
        } catch (e) { /* the node still works */ }
        return node;
      };
    }

    // Media elements: every way one starts making sound registers it
    MP.play = function () {
      try { track(this); } catch (e) { /* the browser's own error follows */ }
      return realPlay.apply(this, arguments);
    };
    MP.load = function () {
      try { track(this); } catch (e) { /* the browser's own error follows */ }
      return realLoad.apply(this, arguments);
    };
    ['src', 'srcObject', 'autoplay'].forEach(function (name) {
      var d = desc(MP, name);
      if (!d || !d.set) return;
      Object.defineProperty(MP, name, {
        configurable: true, enumerable: d.enumerable, get: d.get,
        set: function (v) {
          try { track(this); } catch (e) { /* the browser's own error follows */ }
          d.set.call(this, v);
        }
      });
    });
    function changed(el) {
      win.setTimeout(function () {
        try { el.dispatchEvent(new win.Event('volumechange')); } catch (e) { /* gone */ }
      }, 0);
    }
    Object.defineProperty(MP, 'volume', {
      configurable: true, enumerable: volD.enumerable,
      get: function () { return track(this).vol; },
      set: function (v) {
        var n = +v;
        if (!isFinite(n)) {
          throw new win.TypeError("Failed to set the 'volume' property on 'HTMLMediaElement': The provided double value is non-finite.");
        }
        if (n < 0 || n > 1) {
          throw new win.DOMException("Failed to set the 'volume' property on 'HTMLMediaElement': The volume provided ("
            + n + ") is outside the range [0, 1].", 'IndexSizeError');
        }
        var s = track(this);
        if (s.vol !== n) { s.vol = n; changed(this); }
      }
    });
    Object.defineProperty(MP, 'muted', {
      configurable: true, enumerable: mutD.enumerable,
      get: function () { return track(this).muted; },
      set: function (v) {
        var s = track(this), m = !!v;
        if (s.muted !== m) { s.muted = m; changed(this); }
      }
    });
    var RealAudio = win.Audio;
    if (RealAudio) {
      var Audio = function Audio(src) {
        var a = arguments.length ? new RealAudio(src) : new RealAudio();
        try { track(a); } catch (e) { /* still an element */ }
        return a;
      };
      Audio.prototype = RealAudio.prototype;
      try { win.Audio = Audio; } catch (e) { /* play() still registers it */ }
    }

    // Finding elements: the document, every shadow root (open or closed,
    // caught as it is attached), and empty same-origin child frames
    var MO = win.MutationObserver;
    var observer = MO ? new MO(function (records) {
      for (var i = 0; i < records.length; i++) {
        var added = records[i].addedNodes;
        for (var j = 0; j < added.length; j++) visit(added[j]);
      }
    }) : null;
    function watch(root) {
      if (observer) {
        try { observer.observe(root, { childList: true, subtree: true }); } catch (e) { /* not observable */ }
      }
      visit(root);
    }
    function visit(n) {
      if (!n || (n.nodeType !== 1 && n.nodeType !== 9 && n.nodeType !== 11)) return;
      if (n.nodeType === 1) {
        check(n);
        if (n.shadowRoot) watch(n.shadowRoot);
      }
      if (!n.querySelectorAll) return;
      var found = n.querySelectorAll('video,audio,iframe,frame,object');
      for (var i = 0; i < found.length; i++) check(found[i]);
    }
    function check(el) {
      var t = el.tagName;
      if (t === 'VIDEO' || t === 'AUDIO') {
        try { track(el); } catch (e) { /* not ours */ }
      } else if (windowOf[t]) {
        adopt(el);
      }
    }
    var EP = win.Element && win.Element.prototype, realAttach = EP && EP.attachShadow;
    if (realAttach) {
      EP.attachShadow = function () {
        var root = realAttach.apply(this, arguments);
        try { watch(root); } catch (e) { /* the root still works */ }
        return root;
      };
    }
    var windowOf = {};   // tag name -> the browser's own contentWindow getter
    [['IFRAME', 'HTMLIFrameElement'], ['FRAME', 'HTMLFrameElement'], ['OBJECT', 'HTMLObjectElement']].forEach(function (pair) {
      var P = win[pair[1]] && win[pair[1]].prototype;
      if (!P) return;
      var w = desc(P, 'contentWindow'), d = desc(P, 'contentDocument');
      if (w && w.get) {
        windowOf[pair[0]] = w.get;
        // a page reaching into a child frame gets the guard there first
        Object.defineProperty(P, 'contentWindow', {
          configurable: true, enumerable: w.enumerable,
          get: function () { var cw = w.get.call(this); adoptWindow(cw); return cw; }
        });
      }
      if (d && d.get) {
        Object.defineProperty(P, 'contentDocument', {
          configurable: true, enumerable: d.enumerable,
          get: function () { var cd = d.get.call(this); if (cd) adoptWindow(cd.defaultView); return cd; }
        });
      }
    });
    function adopt(el) {
      var get = windowOf[el.tagName];
      try { adoptWindow(get.call(el)); } catch (e) { /* no window yet */ }
      if (adopted.has(el)) return;
      adopted.add(el);
      el.addEventListener('load', function () {
        try { adoptWindow(get.call(el)); } catch (e) { /* cross-site now */ }
      });
    }
    function adoptWindow(cw) {
      if (!cw || cw === win) return;
      var g = install(cw);   // null for a cross-site frame: the mod injects that one itself
      if (!g) return;
      for (var i = 0; i < children.length; i++) if (children[i].g === g) return;
      children.push({ win: cw, g: g });
      try { g.mix(gain, pan); } catch (e) { /* gone */ }
    }

    function mix(g, p) {
      gain = Math.max(0, Math.min(1, +g || 0));
      pan = Math.max(-1, Math.min(1, +p || 0));
      for (var i = chains.length - 1; i >= 0; i--) {
        var c = chains[i];
        try {
          if (c.ctx.state === 'closed') { chains.splice(i, 1); continue; }
          c.g.gain.setTargetAtTime(gain, c.ctx.currentTime, 0.05);
          if (c.p) c.p.pan.setTargetAtTime(pan, c.ctx.currentTime, 0.05);
        } catch (e) { /* closed meanwhile */ }
      }
      try { if (own && own.state === 'suspended') own.resume(); } catch (e) { /* no context */ }
      pending.forEach(function (el) {
        try {
          var s = info.get(el), playing = !pausedD.get.call(el);
          if (s.mode === 'silent' && playing) wire(el, s);
          else if (s.mode === 'scaled') apply(el, s);
          // a paused element out of the page drops off; play() brings it back
          if (!playing && connD && !connD.get.call(el) && !autoD.get.call(el)) pending.delete(el);
        } catch (e) {
          pending.delete(el);
        }
      });
      for (var k = children.length - 1; k >= 0; k--) {
        try {
          if (children[k].win.closed) { children.splice(k, 1); continue; }
          children[k].g.mix(gain, pan);
        } catch (e) {
          children.splice(k, 1);
        }
      }
    }

    // speech synthesis plays outside the page's audio: walls stay quiet
    try {
      var SS = win.SpeechSynthesis && win.SpeechSynthesis.prototype;
      if (SS && SS.speak) SS.speak = function () {};
    } catch (e) { /* no speech */ }

    var api = Object.freeze({ mix: mix });
    try {
      Object.defineProperty(win, '__linktabletGuard', { value: api });
    } catch (e) {
      return null;
    }
    if (win.document) watch(win.document);
    return api;
  }
  install(window);
})();
