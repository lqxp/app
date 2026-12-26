#!/bin/sh
# Fails when a crate we patched without checking its code (third_party/README.md)
# gets compiled into any target of qxp-ffi, with any feature. Such a crate is
# in Cargo.lock only through a weak feature; if a feature change ever pulls
# it in for real, its code must be reviewed against the new versions first.
set -eu
cd "$(dirname "$0")/.."
status=0
for crate in ${UNVERIFIED_CRATES:-openmls_sqlite_storage}; do
    out=$(cargo tree --locked -p qxp-ffi --all-features --target all -e normal,build,dev -i "$crate" 2>&1 || true)
    if printf '%s\n' "$out" | grep -q "^$crate v"; then
        echo "error: $crate is compiled into qxp-ffi; review third_party/$crate before shipping:" >&2
        printf '%s\n' "$out" >&2
        status=1
    fi
done
# Also keep the AVX-512-only curve25519-dalek advisory outside every build.
sh scripts/check-crypto-backend.sh
exit $status
