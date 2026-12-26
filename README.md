# RRF Browser

[![Android CI & Release](https://github.com/4tea7/BLCCD/actions/workflows/android.yml/badge.svg)](https://github.com/4tea7/BLCCD/actions/workflows/android.yml)

**RetroRustFrisbee Browser** — a real Android browser whose logic core is written in
[Blood](https://github.com/anomalyco/blood) and compiled to a native library.

RRF Browser is the successor to `4tea7/rust-browser` v2.7.0, rebuilt from the ground
up: same product, same package (`com.ferris.browser`), same brand (*Frisbee*) — but
every decision the browser makes now lives in one place, in one language, behind one
JNI entry point.

<p align="center"><em>Tabs · one omnibox · per-site tracker blocking · manifest-v3
extensions with working popups · reader mode · ten themes · a Blood core with 92
tests.</em></p>

---

## Install

Download `RRF-Browser-3.1.0-arm64-v8a.apk` from the
[latest release](https://github.com/4tea7/BLCCD/releases) — signed release build,
arm64, Android 9 (API 28) or newer. `minSdk 28` is not arbitrary: Blood's Android target
is `aarch64-unknown-linux-android28`.

## What the Blood core owns

The Android host is deliberately thin. It draws pixels and drives `WebView`; it does
not decide anything.

| Module | Decides |
| --- | --- |
| `core/urlx.blood` | scheme/host/port/path parsing, registrable domain, origin, favicon, cleartext + local flags |
| `core/omnibox.blood` | is this input a URL, a search, or a `:` command; search-engine table; address-bar display form |
| `core/filter.blood` | Adblock-Plus rule parsing (`||`, `|`, `*`, `^`, `$domain=`, `$script`/`$image`, `@@`) and matching |
| `core/net.blood` | request verdicts (block/allow + reason), cosmetic CSS, ~100 built-in tracker hosts, allowlist exceptions |
| `core/safety.blood` | dangerous-download classification (`.apk`, `.exe`, `.dmg`, …), file naming, cleartext and punycode warnings |
| `core/ext.blood` | manifest-v3 validation, permission risk, match-pattern matching, content-script injection plan |
| `core/store.blood` | web-store link → extension id + CRX URL, without fetching anything |
| `core/themes.blood` | the palette catalogue (Aero, Graffiti, Win98, PS2, Wii, …) and palette derivation from a seed colour |
| `core/settings.blood` | the settings schema, wire format, validation and clamping |
| `core/history.blood` | visit recording, recency+frequency ranking, top-k suggestion scan, pruning, bookmark HTML export |
| `core/tabs.blood` | tab cycling, the neighbour to focus after a close, link→group assignment |
| `core/session.blood` | `rrf.session.v1` session encode/decode |
| `core/reader.blood` | HTML → article: chrome pruning, main-content scoring, block extraction, entity decoding, HTML escaping |
| `core/lib.blood` | the single dispatch table the JNI layer calls |

Everything above has tests next to it (`core/*_tests.blood`), run by `blood test`:

```
$ cd core && blood test --engine vm
listed=0 picked=92 executed=92 passed=92 failed=0 refused=0
```

## The JNI surface is two functions

```
Java_com_ferris_browser_core_RrfCore_dispatch(JNIEnv*, jclass, jint verb, jbyteArray in, jbyteArray out) -> jint
Java_com_ferris_browser_core_RrfCore_versionText(JNIEnv*, jclass, jbyteArray out) -> jint
```

Arguments arrive UTF-8, `\n`-delimited; the answer is written into a caller-supplied
buffer and the byte count returned. Thirty-eight verbs (1–38) cover every module
above; `docs/verbs.md` is the full contract. Adding a feature means adding a verb, not a second ABI.

`core/RrfCore.kt` mirrors those verbs and **also contains a Kotlin fallback** for each
one, so a device that cannot load `librrf_core.so` (wrong ABI, stripped build) still
opens pages instead of crashing — the About panel says which path is live.

## What the app does

- **Tabs** — a always-visible strip, single tap to switch (never a hidden drawer),
  per-tab back/forward state and blocked-request counters, `max_tabs` from settings.
- **Omnibox** — URL / search / `:`command classification from Blood; commands include
  `:themes`, `:tabs`, `:extensions`, `:history`, `:bookmarks`, `:downloads`,
  `:settings`, `:home`, `:reload`, `:close`, `:duplicate`, `:next`, `:prev`,
  `:search …`, `:goto …`, `:cleardata`.
- **Blocking** — EasyList-syntax rules shipped in the APK, compiled once into the core,
  verdicts cached per `(host, kind, site)`, request cancelled with a 204 so pages keep
  their layout; cosmetic rules injected as CSS; per-site allowlist.
- **Extensions** — manifest-v3 bundles inside the APK. Manifests are validated by the
  core (id, version, host permissions, risk), content scripts are injected only where
  a match pattern allows, and every popup renders in its own WebView with a `chrome.*`
  shim (storage, runtime, sendMessage) so real `chrome.storage.local` code runs.
- **Reader mode** — the page's own DOM goes back to the core, which decides what is
  chrome and what is the article, and returns blocks; the host styles them with the
  active theme. `:reader` toggles it, `:page` leaves it, and an opt-in setting opens
  articles of 400 words or more directly in reader view.
- **Themes** — ten palettes plus generated ones from a seed colour, applied app-wide
  including the start page and panels.
- **History, bookmarks, downloads** — recency-ranked suggestions and top sites from
  Blood; Netscape bookmark export; dangerous file types always ask first.
- **Privacy** — HTTPS-first upgrade, third-party cookies off, optional Do-Not-Track,
  no telemetry, no first-run wizard.

## Reader mode, measured

Verb 37 (`reader_blocks`) on this repo's own fixtures, x86-64 desktop, single thread,
JNI call included — not a phone, and not a Chromium comparison:

| Page | Time | Throughput |
| --- | ---: | ---: |
| 1 KB article | 32–36 µs | ~28,000 pages/s |
| 37 KB article, 220 paragraphs | 1.17 ms | ~850 pages/s |

The 37 KB case is a full parse: 1,800-odd nodes, statistics folded bottom-up, scoring,
then block extraction. The APK still ships at 2.1 MB.

## Where the ideas came from

Two references, read for shape rather than copied:

- [`4tea7/rust-browser`](https://github.com/4tea7/rust-browser) v2.7.0 — the product
  this is a remake of. `docs/PARITY.md` is the feature-by-feature checklist.
- [`context-dot-dev/blood-browser`](https://github.com/context-dot-dev/blood-browser) —
  a from-scratch engine written in Blood. Its extraction package is the model for
  `core/reader.blood`'s scoring (aggregate on the way back up, prose over links,
  density weighting, teaser fallback) and its repository conventions set the bar for
  this one's docs and CI.

## Build

Requirements: JDK 17, Android SDK 35, NDK 27, Clang, and `blood` on `PATH`.

```bash
# 1. core tests (no Clang needed)
cd core && blood check && blood test --engine vm && cd ..

# 2. native core for the device
./scripts/build-core.sh          # -> android/app/src/main/jniLibs/arm64-v8a/librrf_core.so

# 3. the APK
cd android && ./gradlew assembleDebug assembleRelease
```

Release signing uses `android/keystore/rrf-release.jks` (alias `rrf`); CI overrides the
passwords with `RRF_KEYSTORE_PASS` / `RRF_KEY_PASS`.

CI (`.github/workflows/android.yml`) runs the Blood suite, builds the core for
`android-arm64`, runs the JVM unit tests, assembles debug + signed release, verifies the
signature with `apksigner`, and attaches the APK to a GitHub release on `v*` tags.

## Layout

```
core/                 the browser's brain — Blood, 18 modules, 92 tests
vendor/jni/           JNI headers for the cdylib build
android/              the host
  app/src/main/java/com/ferris/browser/
    core/RrfCore.kt        verb table + typed wrappers + fallback
    Storage.kt             settings, history.tsv, bookmarks.tsv, session
    BrowserState.kt        tabs, navigation, panels, downloads
    engine/                WebView factory, request gate, extensions, downloads, reader
    ui/                    theme, chrome, panels, start page
  app/src/main/assets/
    filters/easylist-mini.txt
    ext/{rrf.reading_list,rrf.dark_pages,rrf.word_count,shim.js}
scripts/build-core.sh
docs/architecture.md
```

## License

MIT — see [LICENSE](LICENSE).
