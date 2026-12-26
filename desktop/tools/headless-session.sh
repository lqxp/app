#!/bin/sh
# Runs a command inside a private, invisible GNOME display: headless mutter with one virtual
# monitor at a given scale, its own D-Bus session, dconf database and runtime directory, so
# nothing reaches the user's desktop or settings.
#
#   headless-session.sh <scale> <command> [args...]
#
# HEADLESS_MODE sets the virtual monitor (default 1920x1200; mutter only offers scales that
# divide it evenly, e.g. 1.75 needs 2240x1400). HEADLESS_DIR keeps the session files (default:
# a new directory under ${TMPDIR:-/tmp}). The command sees WAYLAND_DISPLAY, DISPLAY (Xwayland,
# started on first use) and XAUTHORITY.
set -eu
scale=$1
shift
dir=${HEADLESS_DIR:-$(mktemp -d "${TMPDIR:-/tmp}/qxchat-headless.XXXXXX")}
mkdir -p "$dir/config"

if [ "${HEADLESS_INNER:-}" != 1 ]; then
    # The variables must be set before dbus-daemon starts: services it activates (dconf)
    # inherit its environment, and with the user's XDG_CONFIG_HOME they would write the
    # user's own settings.
    # The runtime directory lives apart from HEADLESS_DIR: a Wayland socket path must fit in
    # 108 bytes, and soak output directories are often deeper than that.
    run=$(mktemp -d "${TMPDIR:-/tmp}/qxh.XXXXXX")
    env -u DISPLAY -u WAYLAND_DISPLAY -u XAUTHORITY \
        HEADLESS_INNER=1 HEADLESS_DIR="$dir" XDG_CONFIG_HOME="$dir/config" XDG_RUNTIME_DIR="$run" \
        XDG_SESSION_TYPE=wayland XDG_CURRENT_DESKTOP=GNOME GIO_USE_VFS=local GVFS_DISABLE_FUSE=1 \
        dbus-run-session -- sh "$0" "$scale" "$@" || status=$?
    # The document portal mounts a FUSE file system in it and may still be unmounting.
    fusermount3 -uz "$run/doc" 2>/dev/null || true
    rm -rf "$run" 2>/dev/null || echo "remove $run by hand" >&2
    exit ${status:-0}
fi

# mutter 51 dropped this key (fractional scaling is built in); set it only where it exists.
if gsettings list-keys org.gnome.mutter 2>/dev/null | grep -qx experimental-features; then
    gsettings set org.gnome.mutter experimental-features "['scale-monitor-framebuffer','xwayland-native-scaling']"
fi
mutter --headless --virtual-monitor "${HEADLESS_MODE:-1920x1200}@60" --wayland-display qxchat-headless \
    >"$dir/mutter.log" 2>&1 &
mutter=$!
trap 'kill $mutter 2>/dev/null || true'  EXIT INT TERM
i=0
until [ -S "$XDG_RUNTIME_DIR/qxchat-headless" ]; do
    i=$((i + 1))
    if [ $i -gt 100 ] || ! kill -0 $mutter 2>/dev/null; then
        echo "mutter did not start, see $dir/mutter.log" >&2
        exit 1
    fi
    sleep 0.1
done
gdctl set --logical-monitor --primary --monitor Meta-0 --scale "$scale" >>"$dir/mutter.log" 2>&1
export WAYLAND_DISPLAY=qxchat-headless
DISPLAY=$(sed -n 's/.*Using public X11 display \(:[0-9]*\),.*/\1/p' "$dir/mutter.log")
XAUTHORITY=$(ls "$XDG_RUNTIME_DIR"/.mutter-Xwaylandauth.* 2>/dev/null | head -n 1)
export DISPLAY XAUTHORITY
echo "headless session: scale $(gdctl show | sed -n 's/.*Scale: //p' | head -n 1), DISPLAY=$DISPLAY, dir $dir" >&2
status=0
"$@" || status=$?
exit $status
