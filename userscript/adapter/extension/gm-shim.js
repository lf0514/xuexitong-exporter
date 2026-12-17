// Minimal GM_* compatibility layer for running the exporter as a Chromium
// extension in the page's MAIN world. Values live in page localStorage, so the
// extension never needs a server. Network calls are relayed through bridge.js
// and background.js, which deliberately omit cookies.
(function () {
  'use strict';
  if (window.__xxtExtGmShimInstalled) return;
  window.__xxtExtGmShimInstalled = true;

  var PREFIX = '__xxt_ext_gm__:';
  window.GM_getValue = function (key, fallback) {
    try {
      var raw = localStorage.getItem(PREFIX + key);
      if (raw === null) return fallback;
      try { return JSON.parse(raw); } catch (e) { return raw; }
    } catch (e) { return fallback; }
  };
  window.GM_setValue = function (key, value) {
    localStorage.setItem(PREFIX + key, JSON.stringify(value === undefined ? null : value));
    return true;
  };
  window.GM_deleteValue = function (key) {
    try { localStorage.removeItem(PREFIX + key); } catch (e) {}
  };
  window.GM_listValues = function () {
    var keys = [];
    try {
      for (var i = 0; i < localStorage.length; i++) {
        var k = localStorage.key(i);
        if (k && k.indexOf(PREFIX) === 0) keys.push(k.slice(PREFIX.length));
      }
    } catch (e) {}
    return keys;
  };
  // The font table is fetched through GM_xmlhttpRequest when no bundled resource exists.
  window.GM_getResourceText = function () { return ''; };
  window.unsafeWindow = window;
  window.GM_info = {
    script: { name: '学习通整理助手', version: '1.0.0', description: '学习通题目提取与导出' },
    scriptHandler: 'xxt-exporter-extension'
  };

  var pending = Object.create(null);
  var seq = 0;

  window.addEventListener('message', function (event) {
    if (event.source !== window) return;
    var msg = event.data;
    if (!msg || msg.__xxtGmHttp !== 'response') return;
    var item = pending[msg.id];
    if (!item) return;
    delete pending[msg.id];
    if (item.timer) clearTimeout(item.timer);
    var d = item.details;
    var r = msg.response;
    if (!r || r.error) {
      try {
        if (typeof d.onerror === 'function') d.onerror({ error: (r && r.error) || 'network error', status: 0, responseText: '' });
      } catch (e) { console.error(e); }
      return;
    }
    var out = {
      status: r.status,
      statusText: r.statusText || '',
      responseText: r.body || '',
      responseHeaders: r.headers || '',
      finalUrl: r.url || d.url || ''
    };
    if (d.responseType === 'json') {
      try { out.response = JSON.parse(out.responseText); } catch (e) {}
    }
    try {
      if (typeof d.onload === 'function') d.onload(out);
    } catch (e) { console.error(e); }
  });

  window.GM_xmlhttpRequest = function (details) {
    var d = details || {};
    var id = 'xxt_' + (++seq) + '_' + Date.now();
    var item = { details: d, timer: null };
    pending[id] = item;
    if (d.timeout && d.timeout > 0) {
      item.timer = setTimeout(function () {
        if (!pending[id]) return;
        delete pending[id];
        window.postMessage({ __xxtGmHttp: 'abort', id: id }, '*');
        try { if (typeof d.ontimeout === 'function') d.ontimeout(); } catch (e) { console.error(e); }
      }, d.timeout);
    }
    window.postMessage({
      __xxtGmHttp: 'request',
      id: id,
      method: String(d.method || 'GET').toUpperCase(),
      url: String(d.url || ''),
      headers: d.headers || {},
      data: d.data == null ? '' : String(d.data)
    }, '*');
    return {
      abort: function () {
        if (!pending[id]) return;
        delete pending[id];
        if (item.timer) clearTimeout(item.timer);
        window.postMessage({ __xxtGmHttp: 'abort', id: id }, '*');
        try { if (typeof d.onabort === 'function') d.onabort(); } catch (e) {}
      }
    };
  };
})();
