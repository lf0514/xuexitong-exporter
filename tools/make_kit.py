#!/usr/bin/env python3
"""Build the source + binaries kit archive (excludes toolchains/build caches)."""
import os
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'dist' / 'xuexitong-exporter-kit.zip'
TOP = 'xuexitong-exporter'
INCLUDE = [
    '使用说明.md', 'LICENSE', 'THIRD_PARTY_NOTICES', 'src', 'tests', 'tools', 'dist',
    'android/webapk.conf', 'android/icon.png', 'android/make.sh', 'android/LICENSE',
    'android/README.md', 'android/config.gradle', 'android/settings.gradle',
    'android/gradle.properties', 'android/gradlew', 'android/gradlew.bat', 'android/gradle',
    'android/defconf', 'android/confs', 'android/default.conf', 'android/src', 'android/scripts',
    'android/app/build.gradle', 'android/app/proguard-rules.pro', 'android/app/src/main',
    'android/my-release-key.jks', 'vendor/chaoxing-question-exporter', 'vendor/website-to-apk',
]
SKIP_DIRS = {'.git', 'node_modules', '__pycache__', '.gradle', '.gradle-cache', 'build', 'jvm', 'cmdline-tools'}

def skip(path: Path) -> bool:
    if path.name in SKIP_DIRS:
        return True
    if path == OUT:
        return True
    if path.name.endswith('.pyc') or path.name.endswith('.zip.part'):
        return True
    return False

with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for rel in INCLUDE:
        p = ROOT / rel
        if not p.exists():
            continue
        if p.is_file():
            z.write(p, f'{TOP}/{rel}')
            continue
        for dp, dns, fns in os.walk(p):
            dns[:] = [d for d in dns if d not in SKIP_DIRS]
            for fn in fns:
                fp = Path(dp) / fn
                if skip(fp):
                    continue
                z.write(fp, f'{TOP}/{fp.relative_to(ROOT)}')
print(OUT, OUT.stat().st_size)
