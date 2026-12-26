#!/bin/sh
# curve25519-dalek 4.1.3 is affected by RUSTSEC-2026-0620 only on its AVX-512
# backend. Keep that backend unreachable while 4.1.3 remains in the lock.
set -eu
version=$(rustc -vV)
case "$version" in
    *nightly*|*dev*)
        echo "error: nightly/dev Rust may select the affected AVX-512 backend" >&2
        exit 1
        ;;
esac
if [ -n "${RUSTC_BOOTSTRAP:-}" ]; then
    echo "error: RUSTC_BOOTSTRAP may enable the affected AVX-512 backend" >&2
    exit 1
fi
flags="${RUSTFLAGS:-} ${CARGO_ENCODED_RUSTFLAGS:-} ${CARGO_BUILD_RUSTFLAGS:-} ${CARGO_TARGET_X86_64_UNKNOWN_LINUX_GNU_RUSTFLAGS:-}"
case "$flags" in
    *avx512*|*target-cpu=native*|*target_cpu=native*)
        echo "error: AVX-512 or native-CPU Rust flags may select the affected backend" >&2
        exit 1
        ;;
esac
echo "curve25519-dalek AVX-512 backend is not selectable"
