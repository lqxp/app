# Patched crates.io packages

These are copies of crates.io releases, wired in through
`[patch.crates-io]` in the root `Cargo.toml`. Each copy matches its
`.crate` file exactly except for the dependency bounds listed here.

Why: RUSTSEC-2026-0459, CVE-2026-119375. SQLite before 3.54.0 can
return uninitialised page-cache memory when it opens a database together
with a crafted `-wal` file of another page size. The fix is
libsqlite3-sys 0.39 (SQLite 3.54), which comes with rusqlite 0.41.
Arti 0.49 accepts rusqlite 0.41 directly and needs no local copy.

Locked result: rusqlite 0.41.1, libsqlite3-sys 0.39.1 (SQLite 3.54.1),
refinery 0.10.0 and refinery-core 0.10.1.

## openmls_sqlite_storage 0.3.0

- Source: crates.io `openmls_sqlite_storage-0.3.0.crate`, sha256
  `e7a48acaffbed1bbed61c5030193e374ff4914331ed5f4a604bd5a4692c0a713`.
- Path: qxp-core → openmls 0.9 with the feature
  `draft-ietf-mls-pq-ciphersuites`. That feature lists the weak feature
  `openmls_sqlite_storage?/draft-ietf-mls-pq-ciphersuites`, and a weak
  feature is enough to put the optional dependency in Cargo.lock's
  resolution. **It is never compiled**: the `sqlite-provider` feature
  stays off. Its pin on rusqlite ^0.37 and refinery ^0.9 (refinery-core
  0.9 allows rusqlite up to 0.39) still blocks the single libsqlite3-sys
  that `links = "sqlite3"` allows.
- Diff (`Cargo.toml`):

  ```diff
   [dependencies.refinery]
  -version = "0.9"
  +version = "0.10"
   features = ["rusqlite", "enums"]
   ...
   [dependencies.rusqlite]
  -version = "0.37"
  +version = "0.41"
   features = ["bundled"]
  ```

- Its code is **not** checked against rusqlite 0.41 and refinery 0.10.
  `scripts/check-unverified-crates.sh` fails if any qxp-ffi target or
  feature compiles it. The `:ui:jvmTest` gate runs that script
  (`checkUnverifiedCrates`). If it ever fails, review this crate against
  the new versions before going further.
- Remove when openmls_sqlite_storage accepts rusqlite ≥ 0.41 (or openmls
  stops listing it in a weak feature of a feature we use). Then delete
  this copy and its `[patch]` line.
