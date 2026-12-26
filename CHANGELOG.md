# Changelog

## 3.1.1

- The About panel reports the core's own version instead of a hard-coded string, and
  says which path is live when the native library is missing. No behaviour change.

## 3.1.0

Reader mode, decided in Blood.

- `core/reader.blood`: an HTML reader for the page the WebView already holds.
  Tokeniser (comments, void elements, raw-text elements, quoted attributes, entity
  decoding), chrome pruning by tag/role/`class`/`id`/`aria-hidden`, main-content
  selection by aggregated subtree statistics — prose over link text, paragraph
  bonus, density weighting, semantic boost, teaser fallback — then block extraction
  (`h1`–`h6`, `p`, `li`, `quote`, `pre`, `caption`).
- Verbs **36** `reader_html`, **37** `reader_blocks`, **38** `reader_debug`.
- Host: reader view styled from the active theme, `:reader` / `:page` commands, a
  Reader row in the menu, and an opt-in auto reader for articles of 400 words or more.
- Tests: 14 new Blood tests (92 total) and 2 new JVM tests for the wire and the
  Kotlin fallback.
- The algorithm follows the shape of the extraction in
  [`context-dot-dev/blood-browser`](https://github.com/context-dot-dev/blood-browser)
  (`pkg/extract/main_content.blood`), cut down to what a 6,000-node document needs.

## 3.0.0

First release of RRF Browser rebuilt on a Blood core.

- 17 Blood modules: URL parsing, omnibox, filter engine, request verdicts, cosmetic
  CSS, download safety, manifest-v3 extension policy, store links, themes, settings,
  history ranking, bookmarks, tab ordering, sessions, dispatch.
- Two JNI exports, 35 verbs, a Kotlin mirror for devices without the `.so`.
- Compose host: tab strip, omnibox with suggestions, per-tab WebViews with request
  interception, three bundled extensions with working popups, ten themes, panels,
  downloads, session restore, deep links.
- CI: Blood suite → NDK build of `librrf_core.so` → JVM tests → signed release →
  `apksigner verify`.
