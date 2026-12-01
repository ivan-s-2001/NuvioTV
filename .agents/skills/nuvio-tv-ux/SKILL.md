---
name: nuvio-tv-ux
description: Design, implement and audit Nuvio Android TV screens, catalog filters, library lists, D-pad focus, scrolling, accessibility and performance using native Nuvio Compose components.
---

# Nuvio TV UX

## Sources
- https://developer.android.com/design/ui/tv/guides/styles/focus-system
- https://developer.android.com/training/tv/get-started/navigation
- https://developer.android.com/training/tv/playback/compose/layouts
- https://developer.android.com/docs/quality-guidelines/tv-app-quality

## Product constraints
Preserve original Nuvio theme, player, cards, typography, focus styling and motion. Reuse existing components before adding new ones. Lampa supplies functional inspiration, not a replacement visual system. Home retains shelves; Catalog and Library use vertical poster grids, not shelves. Library has one list selector, not duplicated navigation.

## Interaction
- Every control reachable with five-way D-pad, predictable directional transitions, visible focus distinct from selected state.
- Hero is informational, does not intercept focus, uses debounced focused media, no trailer autoplay in grids.
- Compact control panel outside scrolling grid. Provide a clear path between controls and results. Back closes popup first, then returns to controls or previous screen as appropriate; never trap focus.
- Restore item identity (type + id), scroll position and control focus after returning from detail. Preserve separate list positions where feasible. Reset catalog position on actual filter change.
- Keep focused cards fully visible, including scale and border; fade only nonfocused clipped content. Avoid expensive full-screen blur.
- Catalog: multi-select genres/languages with removable chips, clear all, explicit values, searchable long pickers where keyboard support is practical, distinct year/rating/sort controls. Preserve valid filters when switching media.
- Library: one selector for actual available lists, current selection visible, secondary type/sort controls, context actions in existing poster menu. Do not invent unsupported list types or remove tracking/cloud/server functionality.
- Loading, empty, error, retry and pagination states retain reachable focus. Never steal focus during background refresh.
- Use localized strings and existing spacing/color tokens. No web-style tiny controls, decorative badges or arbitrary themes.

## Validation gate
Inspect current code and callers before edits. Compile the affected Gradle module, run relevant unit tests, then verify on TV emulator/device if available. Exercise D-pad all directions, select, long-select, back, rapid scroll, empty results, filter changes, list switches, pagination, return from detail, 720p/1080p layouts. Check that the panel leaves useful poster space and focused artwork is never obscured. Capture screenshots or recordings if available. Report actual test commands and outcomes; do not claim device verification without it. If build/device unavailable, explicitly report blockers and keep implementation status distinct from verified behavior.
