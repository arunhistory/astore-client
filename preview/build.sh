#!/usr/bin/env bash
# プレビュー（模擬データ）を組み立てる。本番ビルドとは別物で、GitHub Pages 専用。
# 使い方：preview/build.sh <ソースのリポジトリの場所> <出力先> <見出し>
# ソースの web・admin を一時領域に写し、preview/overlay で設定を差し替えて vite の mock モードで作る。
set -Eeuo pipefail
src=$(cd -- "$1" && pwd)
out=$2
title=$3
here=$(cd -- "$(dirname -- "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$out"
for d in web admin; do
  w="$work/$d"
  cp -r "$src/$d" "$w"
  rm -rf "$w/node_modules" "$w/build" "$w/.svelte-kit"
  (cd "$w" && npm ci --no-audit --no-fund --loglevel=error)
  # 本番の vite.config.ts が行うブランド素材の写しを、ここで行う
  mkdir -p "$w/static/brand"
  cp "$src/brand/astore-logo.svg" "$src/brand/astore-icon.svg" "$src/brand/astore-icon-180.png" \
    "$w/static/brand/"
  cp "$src/brand/favicon.ico" "$w/static/favicon.ico"
  cp "$src/brand/astore-icon.svg" "$w/static/favicon.svg"
  cp "$here/overlay/svelte.config.js" "$here/overlay/vite.config.ts" "$w/"
  cp "$here/overlay/__preview_nav.ts" "$w/src/lib/"
  cp "$here/overlay/browser.ts" "$w/src/mocks/browser.ts"
  sed -i '/^export const \(ssr\|prerender\|csr\|trailingSlash\)/d' "$w/src/routes/+layout.ts"
  if [[ $d == web ]]; then cp "$here/overlay/navigation.web.ts" "$w/src/mocks/navigation.ts"; fi
  (cd "$w" && npx svelte-kit sync >/dev/null && npx vite build --mode mock --logLevel error)
done
cp -r "$work/web/build/." "$out/"
mkdir -p "$out/admin"
cp -r "$work/admin/build/." "$out/admin/"
[[ -d $out/admin/brand ]] || cp -r "$out/brand" "$out/admin/brand"
for f in "$out/index.html" "$out/admin/index.html"; do
  sed -i 's#"/app/#"./app/#g; s#"/brand/#"./brand/#g; s#"/favicon#"./favicon#g' "$f"
done
python3 - "$out" "$title" <<'PY'
import sys
out, title = sys.argv[1], sys.argv[2]
tag = '<meta name="viewport" content="width=device-width, initial-scale=1" />'
for path, name in ((out + "/index.html", title), (out + "/admin/index.html", title + "（管理画面）")):
    s = open(path, encoding="utf-8").read()
    if "<title>" not in s:
        s = s.replace(tag, tag + f"\n    <title>{name}</title>", 1)
    open(path, "w", encoding="utf-8").write(s)
PY
echo "組み立て完了：$out（$(find "$out" -type f | wc -l) ファイル）"
