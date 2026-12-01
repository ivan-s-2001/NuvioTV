# Product direction: Lampa functionality, native Nuvio experience

## Non-negotiable playback contract

The intended viewing experience is a single Watch action, automatic source selection, and playback without requiring a release picker. Preserve Nuvio's existing working playback pipeline and existing user settings. Do not replace it with Lampa's JavaScript player or TorrServer UI just for parity. Manual source selection remains an optional action and a recovery path. Prefer high quality among compatible, actually available sources; neither a quality label nor a torrent health label guarantees playback.

Verified Nuvio source at cc8dfd4f5b03e5fbb7968b475345b45b5307cb9a:
- core/player/StreamAutoPlayPolicy.kt: MANUAL, FIRST_STREAM, REGEX_MATCH and reuse/binge-group preferences.
- core/player/StreamAutoPlaySelector.kt: scope filters, playable candidate selection, persisted binge group priority. FIRST_STREAM chooses the first playable candidate in the supplied order, not necessarily maximum quality.
- core/streams/StreamRankingPresets.kt: existing BEST_QUALITY, BALANCED, SMALLER_FILES, HD_SDR, ORIGINAL and CUSTOM profiles. BEST_QUALITY prefers 4K remux, 4K Blu-ray encode, then 1080p remux before 4K WEB-DL; it is not simply resolution descending.
- core/player/StreamFallbackSession.kt: candidate tracking, preparation budgets and cancellation propagation. Do not assume every stream type is eligible for fallback without checking the actual path.
- core/torrent/TorrentService.kt: native engine, file selection, startup/streaming statistics, buffer and cache lifecycle.

Acceptance target (not verified yet): fresh and returning sessions, authorized test media with multiple qualities, one-click playback, correct audio preference, next episode reuse, failed source recovery, explicit manual selection, no unnecessary source picker. Preserve prior configuration across upgrade. The exact configuration used in the user's successful earlier original-Nuvio session is not available in this repository; do not overwrite it with speculative defaults.

## Next donor mechanisms — actual source reviewed

Pinned Lampa revision: d5e729f76a37d440aabb2964300da93c3fc67336.

| Donor module | Confirmed behavior | Existing Nuvio capability | Decision |
|---|---|---|---|
| src/core/recomend.js | History-driven recommendations, one seed each 120s timer, excludes history, last 20 years, shuffled 20-item row, local paging | TMDB recommendation endpoints; post-play recommendation controller; profile watch history | Add a profile-aware Home recommendation service; reuse current TMDB metadata, deduplicate by media type and canonical IDs, exclude watched, do not copy endless timer or failed-scan behavior |
| src/core/timetable.js | Favorites-derived latest-season episode dates, nearest future episode and recent unwatched episodes, two ContentRows | Continue Watching upcomingItems, release refresh, library repository, TMDB season endpoints | Reuse existing episode/date/cache primitives; extend coverage to saved series that were never started; dedicated schedule view or rows; avoid duplicating Next Up |
| src/interaction/card/module/watched.js | On-focus history and up to five episode entries, progress, next release date | Continue Watching and detail episode progress | Compact progress/next episode indicator in native card or Hero only where currently missing; no request per focus movement |
| src/core/favorite.js continues | History minus fully viewed and dropped titles, media type split, 19 entries | Mature Continue Watching pipeline, dropped tracking and upcoming behavior | Keep existing Nuvio implementation, audit gap only |
| src/interaction/menu/editor.js | Saved menu order and visibility | Existing Home row ordering and layout preferences | Investigate navigation-level customization separately; no new parallel settings model |
| src/components/full/start/options.js | Recommendations, facts and extra actions | Native detail screen, similar titles, comments, company logos | Inspect feature gaps, preserve detail hierarchy |

Do not confuse technical catalogs with user-facing navigation. Browse uses unified content types and filters, not a catalog selector. Existing Home/Details visual language remains the target. Donor references: https://github.com/yumata/lampa-source/tree/d5e729f76a37d440aabb2964300da93c3fc67336/src

Status: source review and design constraints, not implementation or a successful device test. No playback code changed by this document.
