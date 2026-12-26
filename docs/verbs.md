# The verb table

Two native methods, thirty-five verbs. Inputs are UTF-8, `\n`-delimited fields; the
last field of a multi-line verb is "the rest of the buffer", so payloads (filter lists,
history, manifests) never need escaping. Outputs are `\n`-delimited fields, tab-separated
inside a record. A leading `U+0002` in the output means the core refused the input.

`dispatch(verb, in) -> out` returns the number of bytes written, `-1` if the buffer is
too small or the environment is unusable. `versionText()` returns the core version
(`3.0.0`).

| # | Verb | Input | Output |
| --- | --- | --- | --- |
| 1 | `url_wire` | `url` | `scheme host port path query fragment origin registrable favicon flags` (one per line) |
| 2 | `url_normalise` | `input` | absolute URL (`https://` added, localhost/private → `http://`, `/` appended) |
| 3 | `url_resolve` | `input \n template` | URL, or the template with `%s` replaced |
| 4 | `omnibox_classify` | `input` | `url\|search\|command\|empty \n target` |
| 5 | `omnibox_display` | `url` | the address-bar form (no scheme, no `www.`, no trailing `/`) |
| 6 | `search_engines` | — | `Name \t template` per line |
| 7 | `filter_compile` | list text | `networks \t cosmetics \t rules` |
| 8 | `filter_decide` | `url \n kind \n document \n list` | `block\|allow\|hide\|none` |
| 9 | `net_decide` | `url \n kind \n document \n allowlist(\|) \n list` | `block\|allow \n reason` |
| 10 | `net_cosmetic` | `document \n list` | CSS |
| 11 | `net_rule_count` | — | number of built-in tracker hosts |
| 12 | `safety_wire` | `url` | `risk \n reason \n filename` |
| 13 | `safety_name` | `url` | download file name |
| 14 | `ext_validate` | flat manifest wire | `ok\|error \t reason` |
| 15 | `ext_summary` | flat manifest wire | `ok \t id \t name \t version \t risk \t broad\|scoped \t popup` |
| 16 | `ext_match` | `pattern \n url` | `1` / `0` |
| 17 | `ext_inject` | `url \n manifests` | `id \t js \t css \t run_at` per matching script |
| 18 | `store_install` | `link \n prodversion` | `id \n crx \n detail` |
| 19 | `store_id` | `link` | extension id |
| 20 | `theme_list` | — | `id name accent background bg_alt surface text muted dark glass radius` per theme |
| 21 | `theme_derive` | `seed \n dark` | `key=value` lines (`accent`, `background`, `background_alt`, `surface`, `text`, `muted`, `dark`) |
| 22 | `theme_dominant` | colour samples | dominant colour as hex |
| 23 | `settings_default` | — | `key=value` lines |
| 24 | `settings_parse` | `key=value` lines | normalised, validated settings |
| 25 | `settings_get` | `key \n settings` | value |
| 26 | `history_suggest` | `query \n now \n limit \n entries` | `url \t title` per match |
| 27 | `history_record` | `url \n title \n stamp \n visits` | one history line |
| 28 | `history_top` | `limit \n entries` | registrable hosts, best first |
| 29 | `history_prune` | `cutoff \n keep \n entries` | pruned history |
| 30 | `bookmarks_html` | bookmark lines | Netscape bookmark document |
| 31 | `tabs_next` | `count \n active \n step` | index |
| 32 | `tabs_after_close` | `count \n closed \n active` | index to focus |
| 33 | `tabs_group` | `url` | group name (registrable host, or `New tab`) |
| 34 | `session_encode` | `id \t active \t pinned \t url \t title` rows | `rrf.session.v1` + rows |
| 35 | `session_decode` | session text | rows (or empty when corrupt) |
| 36 | `reader_html` | document HTML | `<article>` in semantic HTML, or empty when nothing reads |
| 37 | `reader_blocks` | document HTML | `rrf.reader.v1` + `title`/`words`/`minutes`/`nodes`/`blocks` then `kind \t text` |
| 38 | `reader_debug` | document HTML | the parse tree with the scorer's numbers (diagnostic) |

## Examples

Compile a list, then ask about one request:

```
in : "||doubleclick.net^\n##.ad-slot\n"
out: "1\t1\t2"

in : "https://ads.doubleclick.net/x.js\nscript\nhttps://news.example/\n\n||doubleclick.net^\n"
out: "block\ntracker"
```

Reader mode, verb 37 on a page with a nav sidebar and a cookie banner:

```
in : "<nav>…</nav><main><p>A flying disc is a wing…</p><h2>Why it curves</h2>…</main>"
out: "rrf.reader.v1\ntitle\tFrisbee physics & you\nwords\t89\nminutes\t1\nnodes\t47\nblocks\t9\n
      p\tA flying disc is a wing, not a plate…\nh2\tWhy it curves\n…\npre\tangle = atan2(lift, weight)"
```

Newlines inside a block are escaped as the two characters `\n`, so one line is always
one record.

A dangerous download:

```
in : "https://example.com/app.apk"
out: "dangerous\nthis link downloads a .apk file, which can install software\napp.apk"
```

The core never fetches anything for verb 18 — it only derives the CRX URL from a store
link, so a store page cannot cause a download on its own.

## Adding a verb

1. Write the logic and its tests in the owning module (`core/<module>.blood`).
2. Add `if verb == verb_x { … }` to `dispatch_impl` in `core/lib.blood`, and the constant.
3. Mirror it in `RrfCore.kt` (typed wrapper + a fallback), and add it to
   `RrfCoreFallbackTest` if a device without the `.so` must behave the same way.
4. Bump `Package.version` when the contract changes.
