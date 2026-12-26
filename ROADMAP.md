# Roadmap

RRF Browser is a browser, not a demo, so the roadmap is what a browser still needs
rather than what would look impressive in a screenshot.

## Near

- **Find in page.** `WebView.findAllAsync` plus a core-side highlight term matcher so
  the count comes from Blood.
- **Reader typography controls.** Font size and measure are host constants today;
  they should come from `settings.blood` like every other preference.
- **Element picker for blocking.** Long-press a page element → propose a cosmetic rule,
  validate it with verb 8 before adding it to the list.

## Next

- **Filter list refresh.** The bundled EasyList subset is compiled into the APK. A
  signed list update path needs a signature check in the core before it is worth
  building.
- **Multiple profiles.** `Storage` is single-tenant; profiles mean keying the history,
  bookmarks, session and extension set per profile.
- **Reader for feeds.** The extractor already produces blocks; turning a feed's items
  into reader views is a UI exercise over verb 37.

## Later

- **Kernel work.** Blood Browser shows what a from-scratch engine looks like; RRF uses
  the platform engine on purpose. Replacing `WebView` would mean owning layout, CSS,
  JS and text shaping — a different project, and a much later one.
- **ARMv7 and x86_64 APKs.** `scripts/build-core.sh` builds `android-arm64` only;
  Blood targets the other ABIs, so this is packaging, not engineering.

## Not on the roadmap

Telemetry, accounts, sync through our servers, a first-run wizard, or a "features"
page that ships faster than the features.
