# Third-party

## Filter list

`android/app/src/main/assets/filters/easylist-mini.txt` is a hand-written subset in
Adblock Plus syntax. The syntax is EasyList's; the rules in this file were written for
this project. Before bundling upstream EasyList, its licence (CC BY-SA 3.0) must be
honoured: attribution and share-alike for the list file itself.

## Reader extraction

`core/reader.blood` implements an approach to main-content selection that follows the
shape of `pkg/extract/main_content.blood` in
[`context-dot-dev/blood-browser`](https://github.com/context-dot-dev/blood-browser)
(MIT): aggregate subtree statistics on the way back up, weigh prose against link text,
boost semantic containers, keep the document when the winner is a teaser. The code here
was written for this project against a much smaller node model — no DOM, no CSS, no
layout — and is not a copy. The reference was read to avoid inventing a worse heuristic.

## Icons and fonts

Material Icons (Apache 2.0) through Compose. Reader view uses the platform's serif;
nothing is bundled.

## AndroidX / Compose

Apache 2.0, through Gradle. See `android/app/build.gradle.kts` for the versions.
