/*
 * FLOCK web demo.
 * Runs the project's real Python code in the browser (Pyodide) and connects it to the real
 * operator dashboard and the real phone screen of the Android app.
 * This file only plays the parts that need hardware or a network: the server transport,
 * the phone's Java side (EvacuationController) and the demo controls.
 */
'use strict';

(function () {
  var PYODIDE_URL = 'https://cdn.jsdelivr.net/pyodide/v0.27.7/full/';
  var TICK_MS = 500;

  var py = null, rt = null;                 // Pyodide and the runtime module
  var readyResolve;
  var ready = new Promise(function (r) { readyResolve = r; });
  var $ = function (id) { return document.getElementById(id); };

  // ------------------------------------------------------------------ boot
  function loadScript(src) {
    return new Promise(function (ok, fail) {
      var s = document.createElement('script');
      s.src = src; s.onload = ok; s.onerror = fail;
      document.head.appendChild(s);
    });
  }

  // ------------------------------------------------------------------ view tabs (small screens only)
  function initTabs() {
    var tabs = document.querySelectorAll('.tabs [role="tab"]');
    tabs.forEach(function (tab) {
      tab.addEventListener('click', function () {
        $('main').dataset.view = tab.dataset.view;
        tabs.forEach(function (t) { t.setAttribute('aria-selected', String(t === tab)); });
      });
    });
  }

  async function boot() {
    initTabs();
    var base = window.FLOCK_PYODIDE_URL || PYODIDE_URL;
    status('Loading Python…');
    await loadScript(base + 'pyodide.js');
    py = await loadPyodide({ indexURL: base });

    status('Loading FLOCK code…');
    var files = (await (await fetch('py/files.txt')).text()).split('\n').filter(Boolean);
    for (var i = 0; i < files.length; i++) {
      var text = await (await fetch('py/' + files[i])).text();
      var path = '/flock/' + files[i];
      py.FS.mkdirTree(path.substring(0, path.lastIndexOf('/')));
      py.FS.writeFile(path, text);
    }
    py.runPython("import sys; sys.path[:0] = ['/flock/s5', '/flock']");
    rt = py.pyimport('runtime');
    readyResolve();
    status('');
    await phone.start();
    setInterval(tick, TICK_MS);
  }

  function status(text) {
    $('loading').hidden = !text;
    $('loading-text').textContent = text;
  }

  async function tick() {
    try { await rt.world.tick(); } catch (e) { console.error(e); }
    phone.render();
  }

  // ------------------------------------------------------------------ server transport (HTTP)
  async function api(method, path, body) {
    await ready;
    var out = JSON.parse(await rt.api(method, path, body ? JSON.stringify(body) : ''));
    if (out.status !== 200) throw new Error(out.status + ' ' + JSON.stringify(out.body));
    return out.body;
  }

  /* used by the dashboard (dashboard-shim.js): behaves like fetch() against the real server */
  window.flockFetch = async function (url, options) {
    await ready;
    var u = new URL(url, location.href);
    var path = u.pathname.replace(/^.*?(\/buildings)/, '$1');
    var out = JSON.parse(await rt.api((options.method || 'GET').toUpperCase(), path, options.body || ''));
    return new Response(JSON.stringify(out.body),
      { status: out.status, headers: { 'Content-Type': 'application/json' } });
  };

  // ------------------------------------------------------------------ the phone (plays EvacuationController)
  var phone = {
    bid: 'office_tower',
    userId: crypto.randomUUID(),
    zone: null,
    wheelchair: false,
    online: true,
    alarm: false,
    trappedSent: false,
    serverRoute: null,
    model: null,
    nodes: {},
    socket: null,
    autoWalk: false,
    nextWalkAt: 0,
    route: null,

    async start() {
      await this.useBuilding(this.bid);
    },

    async useBuilding(bid) {
      if (this.socket) rt.disconnect(this.bid, this.socket);
      this.bid = bid;
      this.zone = null; this.serverRoute = null; this.trappedSent = false; this.route = null;
      this.model = rt.PhoneModel(bid);                         // offline copy of the map
      this.nodes = {};
      JSON.parse(this.model.nodes()).forEach(function (n) { phone.nodes[n.id] = n; });
      var info = await api('GET', '/buildings/' + bid);       // what the app downloads on entry
      this.alarm = info.live.alarm;
      this.buildingName = info.name;
      this.connect();
      fillZonePicker();
      syncDashboard(bid);
      this.render();
    },

    connect() {
      if (this.socket) rt.disconnect(this.bid, this.socket);
      this.socket = this.online ? rt.connect(this.bid, this.userId, function (text) { phone.onEvent(text); }) : null;
    },

    onEvent(text) {
      if (!this.online) return;
      var e = JSON.parse(text);
      this.model.on_event(text);                               // keep the offline map fresh
      if (e.type === 'ALARM_RAISED') this.alarm = true;
      if (e.type === 'ALARM_CLEARED') { this.alarm = false; this.serverRoute = null; this.trappedSent = false; }
      if (e.type === 'ROUTE_UPDATE' && e.value && e.value.user_id === this.userId) {
        this.serverRoute = e.value.path ? e.value : null;
      }
      this.render();
    },

    async moveTo(node) {
      this.zone = node;
      this.serverRoute = null;
      if (this.online) {
        var res = await api('POST', '/buildings/' + this.bid + '/location', {
          user_id: this.userId, node: node, floor: this.nodes[node].floor,
          profile: this.wheelchair ? 'wheelchair' : 'standard'
        });
        if (res.route) this.serverRoute = res.route;
      }
      this.render();
    },

    /* server route if it is still safe on the phone's own map, otherwise route on the phone */
    chooseRoute() {
      if (this.zone === null) return null;
      if (this.online && this.serverRoute &&
          this.model.is_usable(JSON.stringify(this.serverRoute), this.zone)) {
        return Object.assign({ source: 'server' }, this.serverRoute);
      }
      var local = JSON.parse(this.model.local_route(this.zone, this.wheelchair ? 'wheelchair' : 'standard'));
      return local ? Object.assign({ source: 'phone' }, local) : null;
    },

    screenState() {
      var s = {
        mode: 'IDLE', alarm: this.alarm, online: this.online, building: this.buildingName,
        zone: this.zone === null ? null : this.nodes[this.zone].name,
        floor: this.zone === null ? null : this.nodes[this.zone].floor,
        wheelchair: this.wheelchair, trappedSent: this.trappedSent,
        demoZones: Object.values(this.nodes).map(function (n) { return { id: n.id, name: n.name }; })
      };
      this.route = null;
      if (!this.alarm) return s;
      if (this.zone === null) { s.mode = 'LOCATING'; return s; }
      if (this.nodes[this.zone].type === 'exit') { s.mode = 'AT_EXIT'; return s; }
      var r = this.chooseRoute();
      this.route = r;
      if (!r || !r.path || r.path.length < 2) { s.mode = 'NO_ROUTE'; return s; }
      var from = this.nodes[r.path[0]], to = this.nodes[r.path[1]];
      s.mode = 'GUIDE';
      s.guidance = {
        next: to.name,
        metres: Math.round(this.model.length(from.id, to.id)),
        exit: this.nodes[r.exit].name,
        eta: Math.round(r.eta_s),
        angle: arrowDegrees(from, to)
      };
      return s;
    },

    render() {
      if (!this.model) return;
      var frame = $('phone').contentWindow;
      var st = this.screenState();
      if (frame.flock) frame.flock.render(st);
      $('route-source').textContent = !this.route ? '–'
        : (this.route.source === 'server' ? 'server (capacity-aware)' : 'phone (offline routing)');
      $('zone-select').value = this.zone === null ? '' : String(this.zone);
      if (this.autoWalk && this.route && this.route.path.length > 1 && Date.now() >= this.nextWalkAt) {
        this.nextWalkAt = Date.now() + 2500;
        this.moveTo(this.route.path[1]);
      }
    }
  };

  /* same formula as Guidance.arrowDegrees in the app: 0 = up, 90 = right (plan y grows downwards) */
  function arrowDegrees(from, to) {
    var deg = Math.atan2(to.x - from.x, from.y - to.y) * 180 / Math.PI;
    return Math.round((deg + 360) % 360);
  }

  /* the app's Java bridge, as seen by app.js (phone-bridge.js) */
  window.flockPhoneBridge = {
    ready: function () { ready.then(function () { phone.render(); }); },
    trapped: async function () {
      if (phone.zone === null || !phone.online) return;
      await api('POST', '/buildings/' + phone.bid + '/trapped', { user_id: phone.userId });
      phone.trappedSent = true;
      phone.render();
    },
    setWheelchair: function (on) { phone.wheelchair = on === true; if (phone.zone !== null) phone.moveTo(phone.zone); },
    pickZone: function (id) { if (phone.nodes[id]) phone.moveTo(id); }
  };

  // ------------------------------------------------------------------ demo controls
  function fillZonePicker() {
    var zones = Object.values(phone.nodes);
    [$('zone-select'), $('hazard-zone')].forEach(function (sel, i) {
      sel.replaceChildren();
      if (i === 0) sel.appendChild(new Option('– not in a zone –', ''));
      zones.forEach(function (n) { sel.appendChild(new Option(n.name, String(n.id))); });
    });
  }

  function syncDashboard(bid) {
    var doc = $('dashboard').contentDocument;
    var sel = doc && doc.getElementById('building');
    if (sel && sel.options.length) { sel.value = bid; if (sel.onchange) sel.onchange(); }
    else setTimeout(function () { syncDashboard(bid); }, 300);
  }

  function on(id, ev, fn) { $(id).addEventListener(ev, fn); }

  on('building-select', 'change', function (e) { phone.useBuilding(e.target.value); });
  on('zone-select', 'change', function (e) { if (e.target.value !== '') phone.moveTo(Number(e.target.value)); });
  on('walk', 'click', function () { if (phone.route && phone.route.path.length > 1) phone.moveTo(phone.route.path[1]); });
  on('autowalk', 'change', function (e) { phone.autoWalk = e.target.checked; });
  on('online', 'change', function (e) { phone.online = e.target.checked; phone.connect(); phone.render(); });
  on('fire', 'click', function () { ready.then(function () { rt.world.sensors.get(phone.bid).start(Number($('hazard-zone').value), 'fire'); }); });
  on('smoke', 'click', function () { ready.then(function () { rt.world.sensors.get(phone.bid).start(Number($('hazard-zone').value), 'smoke'); }); });
  on('clear-hazards', 'click', function () { ready.then(function () { rt.world.sensors.get(phone.bid).clear(); }); });
  on('crowd', 'click', function () { ready.then(function () { rt.world.occupants.get(phone.bid).spawn(40, 2, 2); }); });
  on('alarm', 'click', function () { api('POST', '/buildings/' + phone.bid + '/alarm', { reason: 'fire' }); });
  on('clear-alarm', 'click', function () {
    api('POST', '/buildings/' + phone.bid + '/alarm/clear').then(function () {
      rt.world.occupants.get(phone.bid).clear();
      phone.zone = null; phone.render();
    });
  });

  boot().catch(function (e) { status('Could not start the demo: ' + e.message); console.error(e); });
})();