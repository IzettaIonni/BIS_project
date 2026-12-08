#!/bin/sh
# Renders the SVG diagrams to PNG (2x) with headless Chrome.
cd "$(dirname "$0")"
CHROME="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
for f in swot use-case er-diagram; do
  size=$(sed -n 's/.*width="\([0-9]*\)" height="\([0-9]*\)" viewBox.*/\1,\2/p' "$f.svg" | head -1)
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=2 \
    --window-size="$size" --screenshot="$PWD/$f.png" "file://$PWD/$f.svg" >/dev/null 2>&1
  echo "$f.png $size"
done
