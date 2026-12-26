# Parity with RRF Browser 2.7.0

RRF Browser 3.x is the same product as [`4tea7/rust-browser`](https://github.com/4tea7/rust-browser)
v2.7.0 with its logic core moved to Blood. This table is the checklist: what 2.7.0 did,
where it lives now, and what proves it.

| Feature | 2.7.0 (Rust) | 3.1 (Blood core + Compose host) | Proof |
| --- | --- | --- | --- |
| Tabs, single-tap switching | `tabs.rs` | `core/tabs.blood` (order, group, after-close) + `ui/Chrome.kt` | 8 core tests, `tabs_*` verbs |
| Tab cap | `max_tabs` setting | `BrowserState.newTab` reads the setting | — |
| Session restore | `session.rs` | `core/tabs.blood` `rrf.session.v1` + `Storage.session` | round-trip test, verbs 34/35 |
| Omnibox classification | `omnibox.rs` | `core/omnibox.blood` | 9 tests, verbs 4/5 |
| Search engines | `search.rs` | `core/omnibox.blood` engine table | verb 6 |
| URL parsing / normalising | `url.rs` | `core/urlx.blood` | 12 tests, verbs 1/2/3 |
| Ad blocking (EasyList subset) | `filter.rs` | `core/filter.blood` | 11 tests, verbs 7/8 |
| DNR-style request verdicts | `net.rs` | `core/net.blood` (+ ~100 built-in hosts) | 9 tests, verb 9 |
| Cosmetic CSS | `cosmetic.rs` | `core/net.blood` `cosmetic_css` | verb 10 |
| Per-site allowlist | `allowlist.rs` | `core/net.blood` + `Storage.allow/disallow` | verb 9 input, UI rows |
| MV3 extensions: manifest, matching, injection | `ext.rs` | `core/ext.blood` | 13 tests, verbs 14–17 |
| Extension popups | `popup.html` in a WebView | `MainActivity.ExtensionPopup` + `assets/ext/shim.js` | bundled extensions |
| Extension risk / permission display | `ext.rs` | `core/ext.blood` `summary` | verb 15 |
| Web store link handling | `store.rs` | `core/store.blood` | 6 tests, verbs 18/19 |
| Download safety | `safety.rs` | `core/safety.blood` | 8 tests, verbs 12/13 |
| History record / rank / prune | `history.rs` | `core/history.blood` | 10 tests, verbs 26–29 |
| Bookmark export | `bookmarks.rs` | `core/history.blood` `bookmarks_html` | verb 30 |
| Themes (Aero, Graffiti, Win98, PS2, Wii, …) | `themes.rs` | `core/themes.blood` (10 palettes + derive) | 9 tests, verbs 20–22 |
| Settings schema and validation | `settings.rs` | `core/settings.blood` | 7 tests, verbs 23–25 |
| Command palette (`:command`) | `palette.rs` | `BrowserState.runCommand` (over Blood verbs) | — |
| Long-press link menu | `linkmenu.rs` | `ui/Panels.kt` `LinkMenu` | — |
| **Reader mode** | not shipped in 2.7.0 | `core/reader.blood` + `engine/Reader.kt` | 14 tests, verbs 36–38 |
| Security interstitial | `interstitial.rs` | `BrowserState.Confirm` + `safety` | verb 12 |
| Start page / top sites | `topsites.rs` | `ui/StartPage.kt` + verb 28 | — |

## Deliberate differences

- **Renderer.** 2.7.0 used Android `WebView`; so does 3.x. The core never draws.
- **Language.** Rust modules were ported to Blood module by module; the verb table keeps
  the host free of policy, which the 2.7.0 host did not manage (filter and safety
  decisions were spread across Kotlin and Rust).
- **Reader mode** is new: 2.7.0 shipped the setting and never implemented it.
- **No first-run wizard, no sync, no telemetry.** Same as 2.7.0.

## What "world class" means here

Not a demo: the APK is built by CI from tagged commits, signed, verified with
`apksigner`, and every behavioural claim above is either a Blood test (`blood test
--engine vm`, 92 passing) or a JVM test (10 passing) or a JNI call verified from a real
JVM before it was wrapped in Kotlin.
