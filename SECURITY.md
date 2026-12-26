# Security

RRF Browser puts the user's browsing history, bookmarks and session on the device and
nothing else anywhere. There is no analytics endpoint, no crash reporter and no
account.

## Reporting

Open a private security advisory on this repository, or mail the maintainer listed in
the commit history. Please do not file a public issue for anything that lets a page
escape the protections below.

## What the core guarantees

- **Navigation is never blocked by a tracker rule.** A rule that blocks a host as a
  subresource will not stop the user from typing that host. `core/net_tests.blood`
  enforces this.
- **Filter exceptions win.** `@@` rules and the per-site allowlist outrank blocks and
  are checked before the built-in host list.
- **Dangerous downloads ask first.** `core/safety.blood` classifies by extension and
  the host shows an interstitial before the download manager is invoked.
- **Extension scripts run only where a manifest allows.** `core/ext.blood` matches
  each URL against the declared match patterns; injection is a plan the core returns,
  not a decision the host improvises.
- **The core never fetches.** Verbs take bytes and return text. Store links resolve to
  a CRX URL; nothing is downloaded by the core, and no verb opens a socket.
- **Reader mode escapes everything it emits.** Text from the DOM is HTML-escaped by
  `rrf.reader.escape_html`; a page cannot inject markup into the reader view.

## Supply chain

- The APK is built from a tagged commit by CI; the release job attaches only the
  artefacts that `apksigner verify` accepted.
- `librrf_core.so` is built from `core/` in the same run, and the build fails if
  either JNI symbol is missing from the `.so`.
- `THIRD-PARTY.md` notes the one external inspiration (an extraction algorithm shape,
  not code) and the filter list's licence position.
