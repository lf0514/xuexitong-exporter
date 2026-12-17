// Cookie-less network relay for AI provider requests, font table and remote images.
// The exporter script never needs the user's learning-platform login state here.
const controllers = new Map();

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  if (!msg || typeof msg !== 'object') return undefined;
  if (msg.type === 'xxt-abort') {
    const controller = controllers.get(msg.id);
    if (controller) {
      controller.abort();
      controllers.delete(msg.id);
    }
    return undefined;
  }
  if (msg.type !== 'xxt-fetch') return undefined;

  let target;
  try {
    target = new URL(String(msg.url || ''));
  } catch (e) {
    sendResponse({ error: 'invalid URL' });
    return undefined;
  }
  if (target.protocol !== 'http:' && target.protocol !== 'https:') {
    sendResponse({ error: 'only http and https are allowed' });
    return undefined;
  }

  const controller = new AbortController();
  controllers.set(msg.id, controller);
  const method = String(msg.method || 'GET').toUpperCase();
  const options = {
    method,
    headers: (msg.headers && typeof msg.headers === 'object') ? msg.headers : {},
    signal: controller.signal,
    credentials: 'omit',
    redirect: 'follow'
  };
  if (method !== 'GET' && method !== 'HEAD' && msg.data != null && msg.data !== '') {
    options.body = String(msg.data);
  }

  fetch(target.toString(), options)
    .then(async (res) => {
      const body = await res.text();
      const headers = [];
      res.headers.forEach((value, key) => headers.push(key + ': ' + value));
      sendResponse({
        status: res.status,
        statusText: res.statusText,
        body,
        headers: headers.join('\r\n'),
        url: res.url
      });
    })
    .catch((err) => {
      sendResponse({ error: String((err && err.message) || err) });
    })
    .finally(() => {
      controllers.delete(msg.id);
    });
  return true;
});
