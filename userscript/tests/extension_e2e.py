#!/usr/bin/env python3
"""End-to-end test of the built MV3 extension in real Chromium (headless)."""
import json
import shutil
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
EXT = (ROOT / 'dist' / 'chrome-extension').resolve()
FIXTURE = (ROOT / 'vendor' / 'chaoxing-question-exporter' / '.test' / 'fixtures' / 'ceyan-work.html').read_text(encoding='utf-8')
PROFILE = Path('/tmp/xxt-ext-e2e-profile')

received = {}


class EchoHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get('Content-Length') or 0)
        received['path'] = self.path
        received['headers'] = {k.lower(): v for k, v in self.headers.items()}
        received['body'] = self.rfile.read(length).decode('utf-8', 'replace')
        payload = json.dumps({'ok': True, 'echo': received['body']}).encode()
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, *args):
        pass


server = ThreadingHTTPServer(('127.0.0.1', 0), EchoHandler)
port = server.server_address[1]
threading.Thread(target=server.serve_forever, daemon=True).start()

failed = []
def check(label, ok, detail=''):
    print(('✓ ' if ok else '✗ ') + label + (f' — {detail}' if detail else ''))
    if not ok:
        failed.append(label)

shutil.rmtree(PROFILE, ignore_errors=True)
try:
    with sync_playwright() as p:
        ctx = p.chromium.launch_persistent_context(
            str(PROFILE), executable_path='/usr/local/bin/chromium', headless=True,
            args=['--no-sandbox', '--disable-gpu', f'--disable-extensions-except={EXT}', f'--load-extension={EXT}']
        )
        # Serve the realistic fixture for mooc1.chaoxing.com; drop unrelated subresources.
        def router(route):
            url = route.request.url
            if url.startswith('https://mooc1.chaoxing.com/'):
                route.fulfill(status=200, content_type='text/html; charset=utf-8', body=FIXTURE)
            elif url.startswith(f'http://127.0.0.1:{port}/'):
                route.continue_()
            else:
                route.abort()
        ctx.route('**/*', router)
        page = ctx.pages[0] if ctx.pages else ctx.new_page()
        page.goto('https://mooc1.chaoxing.com/work', wait_until='domcontentloaded')
        try:
            page.wait_for_selector('#xxt-panel', timeout=12000)
            panel_ok = True
        except Exception:
            panel_ok = False
        check('扩展在真实页面自动注入并创建面板', panel_ok)
        if not panel_ok:
            print('PAGE TEXT:', page.locator('body').inner_text()[:400])
            raise SystemExit(1)
        check('页面有 GM 垫片', page.evaluate('window.__xxtExtGmShimInstalled === true'))
        check('页面已加载内置 html2pdf', page.evaluate('typeof window.html2pdf === "function"'))
        check('页面有 unsafeWindow', page.evaluate('window.unsafeWindow === window'))

        page.click('#xxt-btnExtract')
        page.wait_for_timeout(700)
        text = page.locator('#xxt-panel').inner_text()
        check('扩展提取示例页 4 道题', '成功提取 4 道题目' in text, text.replace('\n', ' | ')[:150])

        echo_url = f'http://127.0.0.1:{port}/echo'
        result = page.evaluate("""url => new Promise(resolve => {
          window.GM_xmlhttpRequest({
            url, method: 'POST',
            headers: {'Content-Type': 'application/json', 'X-Xxt-Test': 'bridge'},
            data: '{"hello":"world"}', timeout: 8000,
            onload: r => resolve({status: r.status, text: r.responseText}),
            onerror: e => resolve({error: e.error || 'error'})
          });
        })""", echo_url)
        check('页面 GM_xmlhttpRequest 经后台桥接成功', result.get('status') == 200 and '"ok": true' in result.get('text', ''), json.dumps(result, ensure_ascii=False)[:140])
        check('后台实际发出的请求体正确', received.get('body') == '{"hello":"world"}', repr(received.get('body')))
        check('后台转发不携带 Cookie', 'cookie' not in (received.get('headers') or {}), json.dumps(received.get('headers'), ensure_ascii=False)[:180])
        check('后台转发保留自定义头', (received.get('headers') or {}).get('x-xxt-test') == 'bridge')

        page.click('#xxt-settingsBtn')
        page.wait_for_selector('#xxt-ai-settings-btn', timeout=5000)
        page.click('#xxt-ai-settings-btn')
        page.wait_for_selector('[data-ai-field="preset"]', timeout=5000)
        check('扩展里共有 8 个服务商预设', page.locator('[data-ai-field="preset"] option').count() == 8)
        page.select_option('[data-ai-field="preset"]', 'qwen')
        page.wait_for_timeout(100)
        check('扩展内通义千问预设地址正确', page.input_value('[data-ai-field="baseUrl"]') == 'https://dashscope.aliyuncs.com/compatible-mode/v1')
        ctx.close()
finally:
    server.shutdown()

print('\n' + ('全部通过' if not failed else f'{len(failed)} 项失败: {failed}'))
sys.exit(1 if failed else 0)
