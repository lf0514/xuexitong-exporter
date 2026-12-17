// Isolated-world half of the GM_xmlhttpRequest bridge.
// It forwards requests from the page script to the background service worker
// and returns the result with window.postMessage. No cookies or page tokens
// are read here.
(function () {
  'use strict';
  window.addEventListener('message', function (event) {
    if (event.source !== window) return;
    var msg = event.data;
    if (!msg || msg.__xxtGmHttp !== 'request') return;
    var id = msg.id;
    try {
      chrome.runtime.sendMessage({
        type: 'xxt-fetch',
        id: id,
        method: msg.method,
        url: msg.url,
        headers: msg.headers,
        data: msg.data
      }, function (resp) {
        var err = chrome.runtime.lastError;
        window.postMessage({
          __xxtGmHttp: 'response',
          id: id,
          response: err ? { error: err.message || 'extension bridge error' } : (resp || { error: 'empty response' })
        }, '*');
      });
    } catch (e) {
      window.postMessage({
        __xxtGmHttp: 'response',
        id: id,
        response: { error: String((e && e.message) || e) }
      }, '*');
    }
  });
  window.addEventListener('message', function (event) {
    if (event.source !== window) return;
    var msg = event.data;
    if (!msg || msg.__xxtGmHttp !== 'abort') return;
    try { chrome.runtime.sendMessage({ type: 'xxt-abort', id: msg.id }); } catch (e) {}
  });
})();
