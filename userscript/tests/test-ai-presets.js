// Patched userscript: multi-provider presets in the AI settings dialog.
const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');

const SRC = path.join(__dirname, '..', 'src', '学习通题目导出.user.js');
const src = fs.readFileSync(SRC, 'utf8');
let failed = 0;
function check(label, actual, expected) {
  const ok = JSON.stringify(actual) === JSON.stringify(expected);
  if (!ok) { failed++; console.log(`✗ ${label}\n   期望: ${JSON.stringify(expected)}\n   实际: ${JSON.stringify(actual)}`); }
  else console.log(`✓ ${label}`);
}
const wait = ms => new Promise(r => setTimeout(r, ms));

const dom = new JSDOM('<!doctype html><html><head></head><body></body></html>', {
  url: 'https://mooc1.chaoxing.com/mycourse/studentstudy?chapterId=1',
  pretendToBeVisual: true,
  runScripts: 'outside-only'
});
const { window } = dom;
window.Element.prototype.getBoundingClientRect = function () {
  return { width: 360, height: 200, top: 80, left: 900, right: 1260, bottom: 280, x: 900, y: 80, toJSON() { return this; } };
};
window.GM_getValue = () => '';
window.GM_setValue = () => {};
window.GM_xmlhttpRequest = () => {};
window.GM_getResourceText = () => '';
window.html2pdf = () => ({ set: () => ({ from: () => ({ toCanvas: async () => {}, get: async () => null, toPdf: () => ({ save: async () => {} }) }) }) });
window.matchMedia = window.matchMedia || (() => ({ matches: false, addEventListener: () => {} }));
window.__xxtBrowserPkg = '';
window.__xxtOpenedBrowser = null;
window.WebToApk = {
  getExternalBrowsers: () => JSON.stringify([
    { package: 'com.android.chrome', label: 'Chrome', isDefault: true },
    { package: 'com.vivo.browser', label: 'vivo 浏览器', isDefault: false },
    { package: 'com.microsoft.emmx', label: 'Edge', isDefault: false }
  ]),
  getSelectedBrowser: () => window.__xxtBrowserPkg,
  setSelectedBrowser: pkg => {
    if (pkg && pkg !== '__system__' && !/^com\./.test(pkg)) return false;
    window.__xxtBrowserPkg = pkg;
    return true;
  },
  openExternalWithBrowser: (url, pkg) => { window.__xxtOpenedBrowser = [url, pkg]; }
};

const body = src.replace(/^[\s\S]*?\(function \(\) \{/, '(function () {');
let loadErr = null;
try { window.eval(body); } catch (e) { loadErr = e; }
check('脚本加载不抛错', loadErr ? String(loadErr.message) : null, null);
window.document.dispatchEvent(new window.Event('DOMContentLoaded'));

(async () => {
  await wait(700);
  const settingsBtn = window.document.getElementById('xxt-settingsBtn');
  check('主面板已创建', !!settingsBtn, true);
  settingsBtn.dispatchEvent(new window.MouseEvent('click', { bubbles: true }));
  await wait(120);
  const aiEntry = window.document.getElementById('xxt-ai-settings-btn');
  check('设置里有 AI 配置入口', !!aiEntry, true);
  const browserRow = window.document.getElementById('xxt-external-browser-row');
  const browserSelect = window.document.getElementById('xxt-external-browser');
  check('App 内显示外部链接浏览器选择', !!browserRow && browserRow.style.display !== 'none', true);
  check('浏览器列表含 3 个浏览器 + 未选择/系统默认', browserSelect ? browserSelect.options.length : 0, 5);
  if (browserSelect) {
    browserSelect.value = 'com.vivo.browser';
    browserSelect.dispatchEvent(new window.Event('change', { bubbles: true }));
  }
  check('选择浏览器后保存到原生桥', window.__xxtBrowserPkg, 'com.vivo.browser');
  check('未选择时点击外部链接会弹出 App 内浏览器选择器', window.__xxtChooseExternalBrowser('https://example.com/x') === true, true);
  await wait(30);
  const pickBtn = window.document.querySelector('[data-xxt-pick-browser="com.vivo.browser"]');
  check('App 内选择器列出已安装浏览器', !!pickBtn, true);
  if (pickBtn) pickBtn.dispatchEvent(new window.MouseEvent('click', { bubbles: true }));
  check('选择后通知原生桥打开外部链接', JSON.stringify(window.__xxtOpenedBrowser), JSON.stringify(['https://example.com/x', 'com.vivo.browser']));
  aiEntry.dispatchEvent(new window.MouseEvent('click', { bubbles: true }));
  await wait(120);
  const preset = window.document.querySelector('[data-ai-field="preset"]');
  check('AI 弹窗含服务商预设', !!preset, true);
  check('预设数量为 8', preset ? preset.options.length : 0, 8);
  const labels = preset ? Array.from(preset.options).map(o => o.textContent) : [];
  check('含 DeepSeek 预设', labels.some(x => x.includes('DeepSeek')), true);
  check('含通义千问预设', labels.some(x => x.includes('通义千问')), true);
  check('含 Kimi 预设', labels.some(x => x.includes('Kimi')), true);

  const base = window.document.querySelector('[data-ai-field="baseUrl"]');
  const model = window.document.querySelector('[data-ai-field="modelManual"]');
  const manualToggle = window.document.querySelector('[data-ai-manual-toggle]');
  check('AI 弹窗有手动填写模型开关', !!manualToggle, true);
  preset.value = 'deepseek';
  preset.dispatchEvent(new window.Event('change', { bubbles: true }));
  check('选 DeepSeek 自动填 Base URL', base.value, 'https://api.deepseek.com/v1');
  check('选 DeepSeek 自动带默认模型', model.value, 'deepseek-chat');
  check('下拉已选中模型时默认收起手填框', model.style.display, 'none');

  preset.value = 'zhipu';
  preset.dispatchEvent(new window.Event('change', { bubbles: true }));
  check('选智谱自动填 v4 地址', base.value, 'https://open.bigmodel.cn/api/paas/v4');
  check('选智谱自动带默认模型', model.value, 'glm-4-flash');

  preset.value = 'kimi';
  preset.dispatchEvent(new window.Event('change', { bubbles: true }));
  check('选 Kimi 自动填地址', base.value, 'https://api.moonshot.cn/v1');
  check('换 Kimi 清掉上一家的模型名', model.value, '');
  setTimeout(() => {
    manualToggle.dispatchEvent(new window.MouseEvent('click', { bubbles: true }));
    check('点开关后展开手填框', model.style.display === 'none', false);
    preset.value = 'custom';
    base.value = 'https://my-proxy.example.com/v1';
    preset.dispatchEvent(new window.Event('change', { bubbles: true }));
    check('切自定义不覆盖手填地址', base.value, 'https://my-proxy.example.com/v1');
    check('切自定义自动展开手填框', model.style.display === 'none', false);
    console.log(failed ? `\n${failed} 项失败` : '\n全部通过');
    process.exit(failed ? 1 : 0);
  }, 10);
})();
