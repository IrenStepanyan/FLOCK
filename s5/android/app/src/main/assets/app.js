/*
 * FLOCK app screen logic.  (Meri)
 * Java sends a ScreenState (JSON) to window.flock.render(); this file only draws it.
 * Security: all text goes through textContent (never innerHTML), every field is type-checked,
 * and the only way back to Java is the 4-method window.FlockBridge.
 */
'use strict';

(function () {
  var MODES = ['SEARCHING_BUILDING', 'IDLE', 'LOCATING', 'GUIDE', 'NO_ROUTE', 'AT_EXIT'];
  var LONG_PRESS_MS = 800;

  var bridge = window.FlockBridge || createPreviewBridge();
  var demoZones = [];

  function $(id) { return document.getElementById(id); }

  // ---- defensive readers: anything malformed becomes a safe default
  function str(v, fallback) { return typeof v === 'string' ? v : fallback; }
  function num(v, fallback) { return typeof v === 'number' && isFinite(v) ? v : fallback; }
  function bool(v) { return v === true; }

  function render(state) {
    var s = state && typeof state === 'object' ? state : {};
    var mode = MODES.indexOf(s.mode) >= 0 ? s.mode : 'SEARCHING_BUILDING';

    document.body.classList.toggle('alarm', bool(s.alarm));
    MODES.forEach(function (m) { $(m).hidden = (m !== mode); });

    var net = $('net');
    net.textContent = bool(s.online) ? '● online' : '● offline – saved map';
    net.classList.toggle('online', bool(s.online));

    var zone = str(s.zone, null);
    $('zone').textContent = zone ? zone + ' · floor ' + num(s.floor, '?') : 'no zone';
    $('wheelchair').checked = bool(s.wheelchair);
    $('idle-building').textContent = str(s.building, '');

    var trapped = $('trapped');
    trapped.hidden = !bool(s.alarm) || mode === 'AT_EXIT';
    trapped.disabled = bool(s.trappedSent);
    trapped.textContent = bool(s.trappedSent) ? 'Rescuers notified' : "I'M TRAPPED";

    if (mode === 'GUIDE' && s.guidance && typeof s.guidance === 'object') {
      var g = s.guidance;
      $('arrow').style.transform = 'rotate(' + num(g.angle, 0) + 'deg)';
      $('instruction').textContent = 'Go to ' + str(g.next, '?') + ' · ' + num(g.metres, 0) + ' m';
      $('exit-info').textContent = 'Exit: ' + str(g.exit, '?') + ' · ~' + num(g.eta, 0) + ' s';
    }

    demoZones = Array.isArray(s.demoZones) ? s.demoZones.filter(function (z) {
      return z && typeof z.id === 'number' && typeof z.name === 'string';
    }) : [];
  }

  // ---- user actions -> Java
  $('trapped').addEventListener('click', function () { bridge.trapped(); });
  $('wheelchair').addEventListener('change', function (e) { bridge.setWheelchair(e.target.checked); });

  // ---- demo fallback: long-press the zone name to pick a zone by hand (only if Java sent zones)
  var pressTimer = null;
  function startPress() { pressTimer = setTimeout(openPicker, LONG_PRESS_MS); }
  function cancelPress() { clearTimeout(pressTimer); }
  ['touchstart', 'mousedown'].forEach(function (ev) { $('zone').addEventListener(ev, startPress); });
  ['touchend', 'touchcancel', 'mouseup', 'mouseleave'].forEach(function (ev) { $('zone').addEventListener(ev, cancelPress); });

  function openPicker() {
    if (demoZones.length === 0) return;
    var list = $('picker-list');
    list.replaceChildren();
    demoZones.forEach(function (z) {
      var b = document.createElement('button');
      b.type = 'button';
      b.textContent = z.name;                         // text, never HTML
      b.addEventListener('click', function () { bridge.pickZone(z.id); closePicker(); });
      list.appendChild(b);
    });
    $('picker').hidden = false;
  }
  function closePicker() { $('picker').hidden = true; }
  $('picker-cancel').addEventListener('click', closePicker);

  // ---- public API for Java
  window.flock = Object.freeze({ render: render });

  bridge.ready();

  /*
   * Desktop-browser preview only. Inside the app, window.FlockBridge always exists, so this never runs there.
   * Open with:  python3 -m http.server 8080   (in app/src/main/assets)  ->  http://localhost:8080/index.html
   * In the browser console:  flockPreview('NO_ROUTE')  /  flockPreview('GUIDE', 90)
   */
  function createPreviewBridge() {
    var sample = {
      mode: 'GUIDE', alarm: true, online: true, building: 'Corporate Office Tower - Floor 3',
      zone: 'Spine Hall', floor: 3, wheelchair: false, trappedSent: false,
      guidance: { next: 'Stairs West', metres: 12, exit: 'EXIT West', eta: 25, angle: 270 },
      demoZones: [{ id: 8, name: 'Spine Hall' }, { id: 10, name: 'Office 201' }]
    };
    window.flockPreview = function (mode, angle) {
      sample.mode = mode || 'GUIDE';
      sample.alarm = sample.mode !== 'IDLE' && sample.mode !== 'SEARCHING_BUILDING';
      if (typeof angle === 'number') sample.guidance.angle = angle;
      render(sample);
    };
    return {
      ready: function () { setTimeout(function () { render(sample); }, 0); },
      trapped: function () { sample.trappedSent = true; render(sample); },
      setWheelchair: function (on) { sample.wheelchair = on; console.log('wheelchair', on); },
      pickZone: function (id) { console.log('picked zone', id); }
    };
  }
})();