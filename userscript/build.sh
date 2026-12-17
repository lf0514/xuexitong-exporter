#!/usr/bin/env bash
# 把 userscript/adapter 下的定制脚本同步到 android/scripts/（make.sh 构建时从这里打包进 APK）。
# 不依赖任何临时链接；本地和 CI 都用这一个入口。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/userscript/adapter/学习通题目导出.user.js"
OUT_DIR="$ROOT/android/scripts"
OUT="$OUT_DIR/学习通题目导出.user.js"

[ -f "$SRC" ] || { echo "找不到用户脚本: $SRC" >&2; exit 1; }
mkdir -p "$OUT_DIR"
cp "$SRC" "$OUT"

# 一致性检查：文件头 @version 必须与脚本内部 XXT_SCRIPT_VERSION 相同
HEAD_VER="$(sed -n 's|^// @version[[:space:]]*||p' "$SRC" | head -1 | tr -d '[:space:]')"
INNER_VER="$(sed -n "s|.*XXT_SCRIPT_VERSION = '\([^']*\)'.*|\1|p" "$SRC" | head -1)"
if [ -z "$HEAD_VER" ] || [ "$HEAD_VER" != "$INNER_VER" ]; then
    echo "脚本版本不一致: @version=$HEAD_VER, XXT_SCRIPT_VERSION=$INNER_VER" >&2
    exit 1
fi
if command -v node >/dev/null 2>&1; then
    node --check "$OUT"
fi
echo "userscript $HEAD_VER -> $OUT"
