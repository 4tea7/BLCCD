# Architecture

## Shape

```
┌──────────────────────────── Android host (Kotlin, Compose) ───────────────────────────┐
│ MainActivity → Root()          tab strip · toolbar · page · bottom bar                 │
│ BrowserState                   the only mutable state: tabs, panels, downloads         │
│ engine/PageFactory             one WebView per tab, clients, interception, injection   │
│ engine/RequestBlocker          shouldInterceptRequest → 204                             │
│ engine/Extensions              assets/ext/** → manifests → core → injected scripts      │
│ core/RrfCore.kt                verb table (1…35) + typed wrappers + Kotlin fallback    │
└───────────────────────────────────────────┬────────────────────────────────────────────┘
                                            │ JNI: dispatch(verb, in) -> out
┌───────────────────────────────────────────┴────────────────────────────────────────────┐
│ Blood core (cdylib, aarch64-linux-android28)                                            │
│ urlx · omnibox · filter · net · safety · ext · store · themes · settings ·             │
│ history · tabs · session · lib (dispatch)                                               │
└────────────────────────────────────────────────────────────────────────────────────────┘
```

The rule: **if a function has a correct answer independent of a pixel, it is in Blood.**
Rendering, focus, clipboard and the download manager stay on the Android side because
they *are* the platform.

## Why one dispatch table

A JNI method per feature ages badly: every new feature re-negotiates strings, arrays and
error handling. RRF has exactly two native methods, and a verb number that the Kotlin
side names. Inputs are `\n`-delimited UTF-8, outputs likewise; a failure is a leading
`\u0002` + reason, so the caller can distinguish "no answer" from "empty answer" from
"did not fit in your buffer".

Consequences:

- adding a verb is a change in two files (`lib.blood`, `RrfCore.kt`), never in the build;
- the test harness is a plain JVM `main()` — no instrumentation, no device;
- the fallback mirror is testable on the JVM (`app/src/test/.../RrfCoreFallbackTest.kt`),
  so a device with a missing `.so` behaves predictably and the build notices drift.

## Request path

1. `shouldInterceptRequest` → `RequestBlocker.kindFor(url, isMainFrame)` maps the request
   onto `document|script|image|style|font|xhr|media|other`.
2. `<url, kind, cacheKey>` is looked up; a miss calls verb 9 (`net_decide`) with the
   compiled filter list and the per-site allowlist.
3. Blocked → `WebResourceResponse(204)`. Allowed → `null`, i.e. normal loading.
4. Navigation itself is never blocked by a tracker rule — a user who types a blocked
   host gets the page, so the browser cannot become a trap.
5. After load, cosmetic rules become a `<style>` element and extension content scripts
   run once per frame with a `chrome.*` shim injected first.

The cache key is `host|kind|registrable-site`; changing the list or the allowlist clears
it. A page with 60 subrequests across 12 hosts parses the list twice, not 60 times.

## State

`BrowserState` is a Compose-friendly holder: `SnapshotStateList<BrowserTab>`, a
`mutableStateOf` panel enum, and three overlays (download prompt, confirmation,
link menu). WebView instances live on the tabs and are created lazily — a restored
session does not pay for twelve WebViews at launch. Sessions are written on tab changes
and on `onPause` through verb 34; the launch path restores through verb 35.

## Theming

`themes.blood` returns eleven fields per palette (`id name accent background bg_alt
surface text muted dark glass radius`). `ui/RrfTheme.kt` converts six hex strings into
Compose colours, derives a hairline by mixing background and text, and exposes the whole
thing as one `Pal.current`. Panels and chrome read that object; nothing hard-codes a
colour. Derived palettes come from verb 21 (`theme_derive`), so a seed colour produces a
complete, contrast-aware palette in Blood rather than a tint in the UI layer.

## Failure behaviour

| Failure | Behaviour |
| --- | --- |
| `librrf_core.so` missing | `RrfCore.available == false`, Kotlin mirror serves every verb, About warns |
| filter list missing | no rules compiled (0 rules), browsing unaffected |
| extension manifest invalid | core rejects it, extension is listed as `invalid` and never injected |
| download type dangerous | interstitial first; the file name comes from the core |
| session corrupt | decode returns empty, one fresh tab opens |

## Testing

- Blood: 78 tests over 12 modules, `blood test --engine vm` (no Clang required), ~8 s.
- JVM: fallback parity tests (`testDebugUnitTest`), run before the Android build in CI.
- Native: `scripts/build-core.sh` fails the build if either `Java_…_dispatch` or
  `Java_…_versionText` is missing from the `.so` — a stripped or mis-linked library can
  never ship.
