#!/usr/bin/env python3
"""Assemble desktop packages; pass --apk to also rebuild and copy the Android APK."""
import hashlib
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DIST = ROOT / 'dist'
EXT = DIST / 'chrome-extension'
SRC_SCRIPT = ROOT / 'src' / '学习通题目导出.user.js'


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def copy(src: Path, dst: Path):
    dst.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(src, dst)


def build_desktop():
    DIST.mkdir(exist_ok=True)
    # Android WebView reads its injected userscript from android/scripts.
    copy(SRC_SCRIPT, ROOT / 'android' / 'scripts' / SRC_SCRIPT.name)
    copy(SRC_SCRIPT, DIST / SRC_SCRIPT.name)

    if EXT.exists():
        shutil.rmtree(EXT)
    (EXT / 'vendor').mkdir(parents=True)
    (EXT / 'icons').mkdir(parents=True)
    for name in ('manifest.json', 'background.js', 'bridge.js', 'gm-shim.js'):
        copy(ROOT / 'src' / 'extension' / name, EXT / name)
    copy(SRC_SCRIPT, EXT / 'exporter.user.js')
    vendor = ROOT / 'android' / 'src' / 'assets' / 'vendor'
    copy(vendor / 'html2pdf.bundle.min.js', EXT / 'vendor' / 'html2pdf.bundle.min.js')
    lic = vendor / 'html2pdf.bundle.min.js.LICENSE.txt'
    if lic.exists():
        copy(lic, EXT / 'vendor' / lic.name)

    from PIL import Image
    src_icon = Image.open(ROOT / 'android' / 'icon.png').convert('RGBA')
    for size in (16, 32, 48, 128):
        src_icon.resize((size, size), Image.LANCZOS).save(EXT / 'icons' / f'icon{size}.png')

    zip_path = DIST / 'xuexitong-exporter-chrome.zip'
    with zipfile.ZipFile(zip_path, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for dp, _, fs in os.walk(EXT):
            for f in fs:
                p = Path(dp) / f
                z.write(p, p.relative_to(DIST))
    print('extension zip:', zip_path, zip_path.stat().st_size)


def build_apk():
    subprocess.run(['./make.sh', 'build', 'webapk.conf'], cwd=ROOT / 'android', check=True)
    apk = ROOT / 'android' / 'xxtkit.apk'
    copy(apk, DIST / '学习通整理助手-v1.2.3.apk')


if __name__ == '__main__':
    build_desktop()
    if '--apk' in sys.argv:
        build_apk()
    for p in sorted(DIST.iterdir()):
        if p.is_file() and p.suffix in ('.apk', '.zip', '.js'):
            print(sha256(p), p.name)
