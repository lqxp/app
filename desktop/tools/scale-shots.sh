#!/bin/sh
# Starts the app in a headless session at each given display scale, waits for the first frame
# and the core checks, captures the window as Xwayland holds it and records its geometry.
#
#   APP=<app launcher> scale-shots.sh <out dir> 1.25 1.5 1.75 ...
#
# Extra environment for the app (e.g. GDK_SCALE=1 to see the uncorrected case) passes through.
set -eu
out=$1
shift
here=$(cd "$(dirname "$0")" && pwd)
: "${APP:?app launcher}"
mkdir -p "$out"
out=$(cd "$out" && pwd)
for scale in "$@"; do
    # Mutter offers a scale only when it divides the mode into whole logical pixels.
    case $scale in
        1.75) mode=2240x1400 ;;
        *) mode=1920x1200 ;;
    esac
    tag=${SHOT_TAG:+$SHOT_TAG-}$scale
    cat >"$out/inner-$tag.sh" <<EOF
#!/bin/sh
"$APP" >"$out/app-$tag.log" 2>&1 &
app=\$!
i=0
until grep -q "spike shell" "$out/app-$tag.log" || [ \$i -gt 600 ] || ! kill -0 \$app 2>/dev/null; do i=\$((i + 1)); sleep 0.1; done
sleep 1
# mutter manages Xwayland windows and lists them on the root window.
win=\$(xprop -root _NET_CLIENT_LIST | grep -o '0x[0-9a-f]*' | head -n 1)
import -window \$win "$out/shot-$tag.png"
echo "window \$(magick identify -format '%wx%h' "$out/shot-$tag.png")" >"$out/geometry-$tag.txt"
kill \$app
EOF
    HEADLESS_MODE=$mode HEADLESS_DIR="$out/session-$tag" timeout 180 sh "$here/headless-session.sh" "$scale" sh "$out/inner-$tag.sh" \
        2>"$out/session-$tag.log" || echo "scale $scale: session failed, see $out/session-$tag.log" >&2
    echo "$tag: $(grep -o 'render: .*' "$out/app-$tag.log" | head -n 1) | $(cat "$out/geometry-$tag.txt" 2>/dev/null)"
done
