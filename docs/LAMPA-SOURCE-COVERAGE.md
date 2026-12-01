# Lampa source coverage and visual audit

Pinned upstream: [d5e729f76a37d440aabb2964300da93c3fc67336](https://github.com/yumata/lampa-source/tree/d5e729f76a37d440aabb2964300da93c3fc67336). The machine-readable `lampa-core-inventory.json` contains every tracked blob at the pinned revision (1004 files). "selected_sections_reviewed" means code excerpts were inspected, not that every line or behavior is verified.

| Area | Files | Audit target |
|---|---:|---|
| Core | 57 | Provider contracts, lifecycle, persistence, profiles, events |
| Interactions | 243 | Focus, input, actions, dialogs, player |
| Components | 44 | Screens and compositions |
| Templates | 141 | Every visible element and its states |
| Sass | 102 | Dimensions, spacing, responsive rules, focus, transitions |
| Built-in plugins | 129 | collections, dlna, etor, halloween, iptv, online, online_prestige, radio, record, shots, snow, tmdb_proxy, tracks, twolines, view_plugin, womens-day |
| Languages | 16 | Localized wording |
| Services and utilities | 50 | Data processing and platform behavior |
| App entry | 1 | Bootstrap |
| Docs and other tracked files | 221 | Documentation, assets, tooling |

Third-party LampaGuide plugins are a separate inventory. The local archive of previously downloaded third-party sources is not available in this repository; do not mark those files as reviewed merely because a plugin description or loader is known.

## Porting rules

* Preserve original Nuvio visual composition, especially Home and Details. Record Lampa layout and focus as references, not as the target skin.
* Each source path must have a concrete behavior, Nuvio equivalent, data/API mapping, error and empty states, accessibility/focus rules, and status: indexed / inspected / mapped / implemented / tested / intentionally excluded.
* Inspect actual loader targets and runtime registration. No fake catalog substitutes, unverified credentials, arbitrary remote scripts or invented API IDs.
* Distinguish original language, production country, network, studio, regional watch provider and real playable availability.
* CSS em/rem are not physical pixels; record viewport, computed styles, platform, theme, zoom, focus state and screenshot when measuring. Do not equate static Sass values with measured Android DP or screen pixels.

## Confirmed core mechanisms for next stages

- [api.js partNext / partKeywords / partPersons](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/core/api/api.js#L279): batch size comes from the caller (TMDB main/category use 6); consumes scheduled functions, drops empty rows, recursively refills if fewer than 3 rows. Keyword recipes preserve category genre and original language. Person recipes query popular people, sort ascending by popularity, select acting department, first 10 with known_for; require backdrop and more than 20 votes, exclude talk/news TV, sort by date descending; return up to 20 items only if more than five survive. Ascending popularity is donor behavior, not necessarily desirable. Native Nuvio integration should verify cancellation, pagination and duplicate handling rather than reproduce bugs.
- [TMDB home releases](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/core/api/sources/tmdb.js#L120): exact rolling release date feed implemented in current branch; separate 180-day validation of individual release dates, cache and coalescing not yet implemented.
- [Card styles](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/sass/components/card.scss): width 12.75em, corner radius 1em. [Full start](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/sass/components/full/start_new.scss): 17em poster, 4em title with responsive variants. [Menu](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/sass/components/menu.scss): 0.9em vertical padding, 1em radius. [Select item](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/sass/components/selectbox/item.scss): 1.5em vertical and 2em horizontal padding. These are source-level measurements only; no new runtime screenshots in this session.

## Current implementation boundary

International pack and actual TMDB main feeds are committed. Build, live network, TV focus and pixel comparison are not confirmed. The existing Nuvio hide-unreleased option remains unchanged; home releases are not proof of playback availability. Full UI/UX and plugin audit remains open.
