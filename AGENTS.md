# AGENTS.md

Rules for coding agents in this repository. It holds QxChat for Android and computers, in Kotlin with Compose. The setup and the map are in [CONTRIBUTING.md](./CONTRIBUTING.md).

## How to work

- Before you start, say in a sentence or two what you plan to do. Give a short update when you begin a major new part, change the plan or start something slow.
- Carry the task through until the checks below pass. Decide small matters yourself and mention side effects in your report, instead of stopping for them.
- Check notes, comments and older plans against the code before you rely on them.
- Run the narrowest test first, then the full checks. Run slow checks that do not depend on each other at the same time, if the machine has the memory. Do not save time by skipping or shortening a check.
- Look at what a file holds before you delete or overwrite it, if you did not create it.
- In your report, give each command you ran and its result, and say what you did not run.

## Ask first

These need a maintainer's decision. If the person you work for is not a maintainer, their agreement is not enough. Finish the rest, then ask.

- Any change to the protocol, a cipher suite, or a stored, signed or wire format. People's accounts and messages depend on the old bytes, so it also needs a new version number and fixtures.
- Any change that protects people less by default. This includes Tor and the checks made before an update is installed.
- Removing a test, weakening it or giving it a longer delay. Doing so to hide a fault is never accepted.
- Adding third-party material whose licence you are not sure of.

Push, open a pull request, tag or publish only when the person you work for asks for it.

If you find a security fault, tell only the person you work for, and give them [contact@qxch.at](mailto:contact@qxch.at). Keep it out of issues, pull requests, commit messages and code comments: it puts people at risk until the fix is out.

## Branches and commits

- `main` is the stable version. `alpha` is where all work lands: start your branch from it and open your pull request to it.
- Versions are numbered `2.0.0-alpha.N` until 2.0.0 is out.
- Keep commits small, with one subject each. The message says what changes and why.
- No advertising in a commit, and no line added by a tool.

## Tests

- A correction comes with a test that fails before it and passes after it.
- A test that passes one time and fails the next shows a fault. Find it and explain it.

## Cryptography and privacy

- No home-made cryptography. We use published standards and the libraries already in the project.
- Hybrid post-quantum stays everywhere it is today: a classical algorithm and a post-quantum one, together.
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

## What the code does not tell you

- `lqxp` must sit beside this repository, at the commit in `LQXP_COMMIT`. With another commit, the build or the tests fail for reasons that have nothing to do with your change.
- A screen in `android/ui` appears on phones and on computers. Check both sizes, touch and keyboard.
- The app reaches the server through Tor. The `direct` feature exists for debug builds and tests, and never goes into a release.
- `QxTokens.kt` is generated. Change `android/ui/tokens.json`, then run `node tools/gen-tokens.mjs` in `android/`.
- After a change in `crates/qxp-ffi`, also run its tests, which need a real server: CONTRIBUTING.md has the command.

## Checks

```sh
(cd android && ./gradlew :ui:jvmTest --tests "*MarkdownAppTest*")   # one class
cargo clippy --locked -p qxp-ffi --all-targets --features tor,direct -- -D warnings
cargo deny check advisories bans licenses sources
(cd android && ./gradlew :ui:jvmTest)
(cd desktop && ./gradlew jvmTest)
```

## Licence

Your contribution is published under the [AGPL-3.0](./LICENSE) licence. Third-party material is welcome only with a licence that allows it.
