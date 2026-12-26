# Contributing

## The one rule

Logic belongs in `core/` (Blood). The host renders and drives the platform. If you find
yourself writing a decision in Kotlin — "is this a tracker", "what does this address
bar input mean", "how long is this article" — it belongs behind a verb.

## Working on the core

```sh
cd core
blood check                     # typecheck & ownership
blood test --engine vm          # 92 tests, no Clang needed, ~9 s
```

Adding a verb:

1. write the logic and its tests in `core/<module>.blood` + `core/<module>_tests.blood`;
2. add the constant and the branch to `core/lib.blood`;
3. mirror it in `android/.../core/RrfCore.kt` (typed wrapper *and* a fallback);
4. document the wire format in `docs/verbs.md`.

`docs/verbs.md` is the contract. A verb whose wire format changes is a breaking change
and bumps `Package.version`.

## Working on the host

```sh
./scripts/build-core.sh                      # needs NDK + Clang
cd android && ./gradlew assembleDebug
```

Kotlin style: no hard-coded colours (they come from `Pal`), no string policy (it comes
from Blood), and panels stay boring so the engine work is what people notice.

## Tests before a PR

- `blood check` and `blood test --engine vm` are green;
- `./gradlew testDebugUnitTest` is green;
- the JNI harness still answers: build the cdylib and call a verb or two from a JVM.

## Commits

One change per commit, a sentence that says what changed and why, and no build
artefacts. CI is the reviewer for anything that compiles.
