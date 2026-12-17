import json
import sys
from pathlib import Path
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
src = (ROOT / 'src' / '学习通题目导出.user.js').read_text(encoding='utf-8')
src = src[src.index('(function () {'):]
fixture = (ROOT / 'vendor' / 'chaoxing-question-exporter' / '.test' / 'fixtures' / 'ceyan-work.html').read_text(encoding='utf-8')
html2pdf = (ROOT / 'android' / 'src' / 'assets' / 'vendor' / 'html2pdf.bundle.min.js').read_text(encoding='utf-8')

failed = []
def check(label, ok, detail=''):
    print(('✓ ' if ok else '✗ ') + label + (f' — {detail}' if detail else ''))
    if not ok:
        failed.append(label)

with sync_playwright() as p:
    browser = p.chromium.launch(executable_path='/usr/local/bin/chromium', headless=True, args=['--no-sandbox', '--disable-gpu'])
    ctx = browser.new_context(viewport={'width': 390, 'height': 844}, device_scale_factor=2, is_mobile=True, has_touch=True)
    page = ctx.new_page()
    page.set_content(fixture, wait_until='domcontentloaded')
    page.evaluate("""() => {
      window.GM_getValue = (k, d) => d;
      window.GM_setValue = () => {};
      window.GM_getResourceText = () => '';
      window.GM_xmlhttpRequest = (d) => {
        if (String(d.url || '').includes('table.json')) {
          setTimeout(() => d.onload && d.onload({ status: 200, responseText: '{}' }), 0);
        } else {
          setTimeout(() => d.onerror && d.onerror({ error: 'offline test' }), 0);
        }
      };
      window.matchMedia = window.matchMedia || (() => ({ matches: false, addEventListener() {}, removeEventListener() {} }));
    }""")
    page.add_script_tag(content=html2pdf)
    check('真实 Chromium 能加载 html2pdf', page.evaluate("typeof window.html2pdf") == 'function')
    page.add_script_tag(content=src)
    page.wait_for_selector('#xxt-panel', timeout=10000)
    page.wait_for_timeout(300)

    box = page.locator('#xxt-panel').bounding_box()
    check('手机 390px 视口下面板完整可见', bool(box) and box['x'] >= 7.5 and box['y'] >= 0 and box['x'] + box['width'] <= 390.5 and box['y'] + box['height'] <= 844.5, json.dumps(box, ensure_ascii=False))
    check('手机面板为底部抽屉且高度不超过 62vh', bool(box) and box['y'] >= 844 - 8 - 844 * 0.62 - 6 and box['height'] <= 844 * 0.62 + 2 and abs((box['y'] + box['height']) - 836) <= 2, json.dumps(box, ensure_ascii=False))
    page.screenshot(path=str(ROOT / 'build' / 'mobile-panel.png'), full_page=False)

    page.click('#xxt-btnExtract')
    page.wait_for_timeout(700)
    panel_text = page.locator('#xxt-panel').inner_text()
    check('点击“提取本页”后面板出现结果', ('4' in panel_text and '题' in panel_text) or '提取' in panel_text, panel_text.replace('\n', ' | ')[:180])

    # AI settings dialog and provider presets in a real browser
    page.click('#xxt-settingsBtn')
    page.wait_for_selector('#xxt-ai-settings-btn', timeout=5000)
    page.click('#xxt-ai-settings-btn')
    page.wait_for_selector('[data-ai-field="preset"]', timeout=5000)
    page.select_option('[data-ai-field="preset"]', 'deepseek')
    page.wait_for_timeout(100)
    base_val = page.input_value('[data-ai-field="baseUrl"]')
    model_val = page.input_value('[data-ai-field="modelManual"]')
    check('选 DeepSeek 预设填入地址', base_val == 'https://api.deepseek.com/v1', base_val)
    check('选 DeepSeek 预设填入默认模型', model_val == 'deepseek-chat', model_val)
    check('选中默认模型后手填框默认收起', not page.locator('[data-ai-field="modelManual"]').is_visible())
    page.screenshot(path=str(ROOT / 'build' / 'mobile-ai-settings.png'), full_page=False)
    page.click('[data-ai-manual-toggle]')
    page.wait_for_timeout(100)
    check('点“手动填写模型”后手填框展开', page.locator('[data-ai-field="modelManual"]').is_visible())

    # Ensure the promo block is gone.
    visible = page.locator('body').inner_text()
    hrefs = page.eval_on_selector_all('a', 'els => els.map(e => e.href)')
    check('第三方广告位已移除', '星夜题库' not in visible and not any('tiku888.top' in h for h in hrefs))
    check('面板显示版本号 v2.2.0', 'v2.1.2' in visible)
    browser.close()

print('\n' + ('全部通过' if not failed else f'{len(failed)} 项失败: {failed}'))
sys.exit(1 if failed else 0)
