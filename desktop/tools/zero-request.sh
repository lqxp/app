#!/bin/sh
# Zero-request test: runs the packaged app for $2 seconds with every libc
# connect/sendto/sendmsg/getaddrinfo logged, once with the host network and
# once in an empty network namespace, then fails on any address that is not
# loopback or a Unix socket.
#   tools/zero-request.sh build/compose/binaries/main-release/app/qxchat/bin/qxchat 60
set -eu
app=$(realpath "$1")
secs=${2:-60}
out=${OUT:-$(mktemp -d)}
here=$(dirname "$(realpath "$0")")
cc -shared -fPIC -O2 -o "$out/netlog.so" "$here/netlog.c" -ldl

run() {
	log=$out/$1.log
	: > "$log"
	shift
	NETLOG=$log LD_PRELOAD=$out/netlog.so "$@" sh -c '
		[ "$(id -u)" = 0 ] && ip link set lo up
		"$0" & pid=$!
		sleep "$1"
		kill "$pid"
		wait "$pid" || true' "$app" "$secs" > "$log.stdout" 2>&1
}

run host env
run netns unshare -rn

# OpenJDK looks up the machine's own name for WM_CLIENT_MACHINE
# (XWindowPeer.postInit); nss files/myhostname answer it locally. A lookup
# that reaches systemd-resolved or avahi would show up as a socket below.
self=$(hostname)
fail=0
for log in "$out/host.log" "$out/netns.log"; do
	echo "== $log: $(wc -l < "$log") calls"
	cut -d' ' -f2- "$log" | sort | uniq -c
	foreign=$(grep -E ' (inet|inet6|family|getaddrinfo) | unix /run/(systemd/resolve|avahi-daemon)/' "$log" |
		grep -vE " inet 127\.| inet6 \[::1\]| getaddrinfo (localhost|$self)\$" || true)
	if [ -n "$foreign" ]; then
		echo "foreign: $foreign"
		fail=1
	fi
	grep 'checks epoch-ms' "$log.stdout" || { echo "core checks did not finish"; fail=1; }
done
exit $fail
