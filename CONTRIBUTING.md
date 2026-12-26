# Contributing to app

Thank you for helping. This repository holds QxChat for Android and computers, in Kotlin with Compose.

## Branches and commits

- `main` is the stable version. `alpha` is where all work lands: start your branch from it and open your pull request to it.
- Versions are numbered `2.0.0-alpha.N` until 2.0.0 is out.
- Keep commits small, with one subject each. The message says what changes and why.
- No advertising in a commit, and no line added by a tool.

## Set up

You need Rust 1.99.1, JDK 21 and JDK 25, and the Android SDK with NDK 29.0.14206865. For Android, also:

```sh
rustup target add aarch64-linux-android x86_64-linux-android
cargo install --locked cargo-ndk
```

The app uses the core of [lqxp](https://github.com/lqxp/lqxp). Put both repositories side by side, with lqxp at the commit written in `LQXP_COMMIT`:

```sh
git clone -b alpha https://github.com/lqxp/lqxp
git clone -b alpha https://github.com/lqxp/app
git -C lqxp checkout "$(cat app/LQXP_COMMIT)"
cd app
cargo build --locked -p qxp-ffi
(cd desktop && ./gradlew run)                    # the computer app
(cd android && ./gradlew :app:assembleDebug)     # the Android app
```

The emoji pictures are not in git. This, run in a clone of [client](https://github.com/lqxp/client) beside this folder, fetches them from Google (Noto Emoji, CC BY 4.0 and OFL 1.1) and checks them against the sums in its `scripts/data/`. It needs ImageMagick 7:

```sh
mkdir -p ../assets-cache/noto-anim
bun scripts/gen-emoji.ts fetch
bun scripts/gen-emoji.ts pack app
```

If Gradle does not find a JDK, add `-Porg.gradle.java.installations.paths=JDK21,JDK25` with the two folders.

## Check before you send

```sh
cargo clippy --locked -p qxp-ffi --all-targets --features tor,direct -- -D warnings
cargo deny check advisories bans licenses sources
(cd android && ./gradlew :ui:jvmTest)
(cd desktop && ./gradlew jvmTest)
```

While you work, run one class: `./gradlew :ui:jvmTest --tests "*MarkdownAppTest*"` in `android/`.

If you touch `crates/qxp-ffi`, run its tests too. They need PostgreSQL and the `qxp` program built from the same lqxp:

```sh
cargo build --locked --manifest-path ../lqxp/Cargo.toml -p qxp-planes --bin qxp --target-dir target/lqxp
QXP_BIN=$PWD/target/lqxp/debug/qxp QXP_TEST_POSTGRES_URL=postgres://USER:PASS@127.0.0.1:5432/postgres \
  cargo test --locked -p qxp-ffi --features tor,direct --no-fail-fast
```

## Where things are

| Path | What it is |
|---|---|
| `android/ui/` | The screens, shared by Android and computers |
| `android/ui/src/commonMain/kotlin/com/getqxchat/ui/i18n/` | Every text |
| `android/ui/src/commonMain/kotlin/com/getqxchat/ui/theme/` | Colours, sizes, icons |
| `android/app/`, `desktop/` | What belongs to one system only |
| `crates/qxp-ffi/` | The bridge to the core |

## Tests

- A correction comes with a test that fails before it and passes after it.
- No test is removed, weakened or given a longer delay to hide a fault.
- A test that passes one time and fails the next shows a fault. Find it and explain it.

## Cryptography and formats

- No home-made cryptography. We use published standards and the libraries already in the project.
- Hybrid post-quantum stays everywhere it is today: a classical algorithm and a post-quantum one, together.
- A stored, signed or wire format changes only with a new version number, a decision by the maintainers, and fixtures that show the old and the new bytes. Open an issue before you write the code.

## Privacy

- Never use or log an IP address, not even to limit abuse.
- No request to a third party, and no analytics.
- Store nothing that ties an account to its activity.
- No secret in the repository or in the logs: no key, password, token or personal data.

## Interface

- Every text exists in English, French, Spanish, Russian and Polish. They are in the `i18n` folder of `android/ui`; a missing one stops the build.
- Speak to people informally: *tu*, *tú*, *ты*, *ty*.
- Use our own components and icons, and SN Pro for text.
- Everything works with the keyboard and a screen reader. Text has a contrast of at least 4.5:1, icons and outlines 3:1. With reduced motion, nothing moves that does not have to.
- Check each screen in light and in dark.
- Write only the text people need. Say what happened and what to do, without exclamation marks or emoji.
- Avoid violet and pink, gradients, glows, coloured shadows, blurred glass, sparkles and magic wands, a shape behind an icon, and cards inside cards.

## Security faults

Never report a security fault in an issue, a pull request or on Discord. Write to [contact@qxch.at](mailto:contact@qxch.at) with "Security" in the subject, in English or French. [What to send, and what happens next](https://getqxchat.com/security/report).

## Licence

Your contribution is published under the [AGPL-3.0](./LICENSE) licence. Third-party material is welcome only with a licence that allows it.

## Discussions

Be kind and patient, and discuss the work, never the person. Insults and harassment have no place here.
