#!/usr/bin/env bash
# Renders the demo and its README preview into publicity/.
# Needs Node 20+, npm and ffmpeg with libwebp. Extra arguments go to `remotion render`.
# Set REMOTION_BROWSER to use an installed Chrome Headless Shell instead of downloading one.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"
OUT=".."
BROWSER=()
[ -n "${REMOTION_BROWSER:-}" ] && BROWSER=(--browser-executable="$REMOTION_BROWSER")

[ -d node_modules ] || npm ci
npx tsc --noEmit

npx remotion render src/index.ts Demo "$OUT/demo.mp4" --codec=h264 --crf=20 --muted "${BROWSER[@]}" "$@"

ffmpeg -v error -y -i "$OUT/demo.mp4" -vf "fps=15,scale=800:-1:flags=lanczos" \
  -c:v libwebp_anim -quality 62 -compression_level 5 -loop 0 -an "$OUT/demo-preview.webp"

ls -lh "$OUT/demo.mp4" "$OUT/demo-preview.webp"
