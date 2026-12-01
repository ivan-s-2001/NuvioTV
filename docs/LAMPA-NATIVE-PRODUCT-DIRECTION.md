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

## Implemented stage — recommendations on Home

The main-screen movie recommendation row now has a native repository path and uses [Lampa recomend.js](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/core/recomend.js) as its basis. Native watch progress and watched items supply the history. Up to five recent distinct resolved movie seeds, 24 recent IMDb conversions, and a 12-second total timeout bound work. Already known TMDB IDs and resolved IMDb history IDs are excluded; unknown IDs and IMDb IDs beyond the conversion cap cannot be guaranteed excluded. Recommendations are interleaved by seed rather than shuffled on every visit; future titles and adult results are removed, the 20-year cutoff is preserved, posters required, up to 100 results paginated in 20s. Public per-title API results are cached for 24 hours; no profile's personalized list is cached by the recommendation service. On profile switch Home clears and reloads rows; profile guards prevent the old service call returning data after a switch. The row is hidden if empty and refreshes through the normal Home refresh mechanism. This stage is movies only, like Lampa main(). No claim that every external history ID is resolved. No player or source-selection changes. Build and live device test pending.

## Implemented stage — library upcoming episodes

Actual donor: [timetable.js](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/core/timetable.js), favorites(), parse(), getNextEpisode(), lately(). Nuvio's existing Upcoming presentation is reused in Modern, Classic and Grid, supplemented by saved series, including never-started titles. Public latest regular season episode metadata is cached for three days, with periodic 10-minute reevaluation while Home ViewModel is active. Uses existing library provider and TMDB ID lookup; max 30 saved series scanned, four concurrent candidates, 20 schedule items. Date-only today is treated as aired (existing Nuvio policy); future dates restricted to this/next year as in donor. Explicit IMDb/TMDB mappings only. Real watch history remains separate and takes precedence in the merged presentation. Scheduled cards open series details and do not have a remove-from-history or manual play action. The 14-day recently() row is not yet ported; later work should add it separately using watched episode progress <60% per donor. No new player or provider changes. Compilation and TV interaction tests are not verified.

## Implemented stage — TV Status Color

Donor [levende/lampa-plugins/tv-status-color.js](https://github.com/levende/lampa-plugins/blob/master/tv-status-color.js), inspected blob d59fd5608dbc1c39ee704b43d9b0524115d6bc0f. Exact five-color palette and canonical TV status mapping carried into the existing Modern Home Hero and detail Hero. Use the existing compact status label's text accent (not the donor's full background fill), keeping the age badge neutral and preserving layout. No extra per-card API calls or invented status for missing metadata. Nuvio aliases continuing/current and cancelled are supported. Standard poster cards and Classic carousel are unchanged. Unit tests added; compile and visual contrast verification remain pending.

## Implemented stage — Hero rating information

Donor [levende/lampa-plugins/card_style.js](https://github.com/levende/lampa-plugins/blob/master/card_style.js), inspected blob 8d2012313313e9c3a75538dc41d8acc8fb563799, exact five RGB bands. Lampa core [ratting.js](https://github.com/yumata/lampa-source/blob/d5e729f76a37d440aabb2964300da93c3fc67336/src/interaction/card/module/ratting.js) formats vote_average to one decimal and omits unavailable ratings. The bylampa color_vote.js script is obfuscated; this patch uses the independently readable Card Style donor, not its unverified executable. Native Lampa rows and recommendation rows now keep TMDB ratings separate from IMDb, retain native rating sorting, and use existing Hero metadata lines in Modern and Classic. Actual IMDb takes priority over TMDB; missing/invalid scores are omitted, and the number receives the donor accent. Detail Hero also shows TMDB on a ten-point scale and uses the same accents. Existing MDBList multi-provider presentation, settings and ordinary poster layout remain intact. Other upstream TMDB-to-IMDb mapping sites outside the native source resolver still require a separate audit. No per-card requests added. Tests added, build and TV verification pending.

## Stabilization 1 — preserve native browsing and playback architecture

Home-only release filtering is explicitly scoped to the native Home repository path, not shared collection and Discover requests. Discover now distinguishes request errors from empty results, provides retry, preserves compatible filters on type changes, uses nonoverlapping year intervals and exposes popularity/newest/rating/vote-count sorting (rating requires at least 50 votes, an explicit quality heuristic). Country favorites are ordered first, multi-select summaries show counts, and sorting shares the existing type row. Grid now publishes completed rows progressively using the existing coalescing update path; this improves visibility but does not reduce its total request count. Cancellation is propagated in the Home full-load path. No new donor code or playback changes. Long-list search, full lazy Grid pagination, canonical ID integration tests, CI and device testing remain to be done.

## Stabilization 2 — metadata and presentation

Native Discover/feed, cast/crew and recommendation previews now populate genres directly from already-returned TMDB genre_ids using canonical names handled by Nuvio's existing localizedGenreLabel. No per-card requests are introduced; unknown IDs are omitted. Native discover previews reject explicitly adult results. Home-release metadata cache expires after one day even for nonempty dates so corrected dates can appear. Library timetable suppresses identical emissions while retaining its periodic refresh. Tests cover genre media separation, deduplication and cache expiry. Android build and UI verification are not yet confirmed.

## Visual donor integration candidates (source checked, not implemented)

- [prisma_collections.js](https://github.com/levende/lampa-plugins/blob/master/prisma_collections.js), blob 79d20d3f67ed5a385196063355c9a6208ad6561b: special artwork-bearing collection tiles, five discovery sections, lazy image handling. Reuse Nuvio CollectionFolderCardMedia / CollectionRowSection for curated themes. Do not copy the plugin's external Luno/CORS proxy dependency without validating API, availability and rights.
- [tmdb-networks.js](https://github.com/levende/lampa-plugins/blob/master/tmdb-networks.js), blob 7a44430a447f6f0c32bb790c397b35fbaf2a6727: compact logos, expandable list and provider/network browsing. Reuse CompanyLogosSection; distinguish original TV networks, production companies and region-specific streaming providers. Do not copy the US/RU-only region assumption.
- [quality.js](https://github.com/levende/lampa-plugins/blob/master/quality.js), blob 2ba667fc490dad7c9345fb86f70f09dbfd4a0497: cached quality annotations in cards and details. Do not promise playable quality from catalog metadata; only expose verified source information through existing stream pipeline.
- [remove-shots.js](https://github.com/levende/lampa-plugins/blob/master/remove-shots.js), blob 04c472ef76b4e95e13f2e3f7fa04be1d3090a55b: hide screenshots; evaluate as optional detail section visibility, not hardcoded removal.
- Obsidian is a minified loader/script; no verified behavior ported. Use Nuvio's own appearance system, not an external CSS theme.

Visual priority: enhance Hero metadata, collection cover art, studio/provider row, optionally compact progress/release indicators. Reuse native Nuvio composables and focus behavior; no new parallel rendering or playback system. Donor licenses must be checked before copying code or artwork. The source checks above do not establish license permission.

## Implemented stage — artwork-backed thematic folders

Reviewed Prisma Collections' actual visible()/image() implementation (blob 79d20d3f67ed5a385196063355c9a6208ad6561b). Native built-in Lampa collection folders with no user artwork now reuse backdrop/poster assets from already-loaded Home rows with matching TMDB recipes. The copy is presentation-only: no storage writes, external Luno/CORS dependency, new HTTP requests, or changes to saved IDs, shapes, order, custom covers, GIFs or titles. Existing Modern, Classic and Grid renderers crop these generated images rather than stretching them. Prefer the previous matching cover while still present; avoid repeat covers within the same collection. Folders without a matching loaded row retain their prior fallback artwork; platform folders are not guaranteed covered. This is native integration of the visual idea, not a port of Prisma's online collection service or social metrics. Added three unit tests; Android/device verification remains pending.

## Stabilization — Hero slot diversity and collection title contrast

The existing seven-slot Nuvio Hero now distributes slots among nonempty eligible rows, fills unused slots from short/duplicate rows, and uses media-type-qualified identity so a movie and a series with the same numeric TMDB ID remain distinct. Retains the selected row priority and stable candidate order; no new ranking service or extra network queries. This fixes an existing allocation weakness magnified by the larger native catalog set. Generated Classic collection covers receive the same kind of bottom gradient already used by Grid to protect title readability. Existing custom images retain their layout. Added focused allocation tests and included both artwork and slot tests in the CI workflow. Android build and TV validation remain pending.
