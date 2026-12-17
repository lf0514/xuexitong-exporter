const fs = require('fs');
const path = require('path');
const vm = require('vm');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const ext = path.join(root, 'src', 'extension');
let failed = 0;
function check(label, actual, expected) {
  const ok = JSON.stringify(actual) === JSON.stringify(expected);
  if (!ok) { failed++; console.log(`✗ ${label}\n   期望: ${JSON.stringify(expected)}\n   实际: ${JSON.stringify(actual)}`); }
  else console.log(`✓ ${label}`);
}

(async () => {
  const manifest = JSON.parse(fs.readFileSync(path.join(ext, 'manifest.json'), 'utf8'));
  check('Manifest V3', manifest.manifest_version, 3);
  check('内容脚本匹配学习通', manifest.content_scripts[0].matches.includes('*://*.chaoxing.com/*'), true);
  check('主世界脚本顺序：PDF 库 → 垫片 → 导出脚本', manifest.content_scripts[0].js, ['vendor/html2pdf.bundle.min.js', 'gm-shim.js', 'exporter.user.js']);
  check('独立世界桥接脚本', manifest.content_scripts[1].js, ['bridge.js']);

  // background.js: inspect fetch behavior with a fake chrome runtime.
  let listener = null;
  const calls = [];
  const sandbox = {
    chrome: { runtime: { onMessage: { addListener(fn) { listener = fn; } } } },
    fetch: async (url, options) => {
      calls.push({ url, options });
      return {
        status: 200, statusText: 'OK', url,
        headers: new Map([['content-type', 'application/json']]),
        text: async () => '{"ok":true}'
      };
    },
    AbortController, URL, console, Map, String, Object
  };
  vm.createContext(sandbox);
  vm.runInContext(fs.readFileSync(path.join(ext, 'background.js'), 'utf8'), sandbox);
  check('后台消息监听已注册', typeof listener, 'function');
  const resp = await new Promise(resolve => listener({
    type: 'xxt-fetch', id: '1', method: 'POST',
    url: 'https://api.deepseek.com/v1/chat/completions',
    headers: { Authorization: 'Bearer sk-test' }, data: '{"x":1}'
  }, {}, resolve));
  check('后台返回响应体', resp.body, '{"ok":true}');
  check('后台请求发往 AI 地址', calls[0].url, 'https://api.deepseek.com/v1/chat/completions');
  check('后台是 POST', calls[0].options.method, 'POST');
  check('后台不带登录 Cookie', calls[0].options.credentials, 'omit');
  check('后台透传请求体', calls[0].options.body, '{"x":1}');

  // gm-shim.js in a browser-like window.
  const dom = new JSDOM('<!doctype html><html><body></body></html>', { url: 'https://mooc1.chaoxing.com/', runScripts: 'outside-only', pretendToBeVisual: true });
  const { window } = dom;
  // jsdom leaves MessageEvent.source as null; real browsers set it to the posting window.
  window.postMessage = function (data) {
    window.dispatchEvent(new window.MessageEvent('message', { data, source: window }));
  };
  window.eval(fs.readFileSync(path.join(ext, 'gm-shim.js'), 'utf8'));
  check('GM_getValue 默认值', window.GM_getValue('missing', 'fallback'), 'fallback');
  window.GM_setValue('demo', { a: 1 });
  check('GM_setValue/getValue 往返', window.GM_getValue('demo', null), { a: 1 });
  check('unsafeWindow 指向页面', window.unsafeWindow === window, true);

  let seen = null;
  window.addEventListener('message', ev => {
    const msg = ev.data;
    if (msg && msg.__xxtGmHttp === 'request') {
      seen = msg;
      window.postMessage({ __xxtGmHttp: 'response', id: msg.id, response: { status: 200, statusText: 'OK', body: '{"answer":"A"}', headers: 'content-type: application/json', url: msg.url } }, '*');
    }
  });
  const gmResp = await new Promise(resolve => {
    window.GM_xmlhttpRequest({
      method: 'POST', url: 'https://api.deepseek.com/v1/chat/completions',
      headers: { Authorization: 'Bearer sk-test' }, data: '{"x":1}',
      responseType: 'json', onload: resolve
    });
  });
  check('GM_xmlhttpRequest 桥接请求方法', seen.method, 'POST');
  check('GM_xmlhttpRequest 桥接请求头', seen.headers.Authorization, 'Bearer sk-test');
  check('GM_xmlhttpRequest 收到回调', gmResp.status, 200);
  check('GM_xmlhttpRequest 解析 JSON', gmResp.response, { answer: 'A' });

  console.log(failed ? `\n${failed} 项失败` : '\n全部通过');
  process.exit(failed ? 1 : 0);
})();
