# Native Extension API v1

The fork retains Stremio addons, QuickJS providers and CloudStream extensions. Native extensions are a separate compiled-in Kotlin allowlist, not a way to execute Lampa scripts or downloaded APK/DEX code.

## Implemented contracts

| Contract | Integration | Allowed changes |
|---|---|---|
| HomeOrderExtension | HomeViewModelCatalogUtils | Reorder unsaved visible rows only; no insertion/deletion |
| CatalogCardExtension | CatalogRepositoryImpl | Fill missing landscape artwork |
| DetailMetadataExtension | MetaRepositoryImpl | Fill missing landscape artwork before caching |

Existing saved home order and Follow Addons Order take precedence. External rows are untouched by UltimateHomeExtension. UltimateArtworkExtension handles only Ultimate addon URLs and uses TMDB artwork already returned in metadata. No extra network calls.

NativeExtensionRegistry rejects duplicate IDs and unsupported API versions. Hooks execute in deterministic priority/ID order. Declared capabilities are checked; exceptions are isolated and cancellation propagates. Invalid ordering outputs are rejected. Catalog decoration commits whole pages, retains identity and pagination. ExtensionEventBus emits best-effort typed events, no blocking or replay. Failure counters are available via failureCounts(). These measures are not a security sandbox: only reviewed APK code is trusted.

## Built-in modules

- ultimate.home: suggested layout via HomeOrderExtension.
- ultimate.artwork: catalog/detail artwork fallback via both metadata hooks.

## Next stages (not implemented)

1. Profile-scoped enable/disable, settings UI, diagnostics UI; automatic refresh on settings changes.
2. Catalog and search provider registration; shared content ID resolver; structured metadata patches with provenance.
3. Detail actions and trailer providers, rendered through native Compose controls; no arbitrary UI injection.
4. Filters and menu contributions, player events, theme tokens.
5. Native playback provider packaging, only for authorized content.

Sources of design ideas: Lampa Listener, Component, SettingsApi and manifest registration. API implementations are independent Kotlin, not a copy of Lampa's browser runtime.

No build or tests were run. Existing unit test source NativeExtensionRegistryTest covers ordering, duplicate IDs, API version, exceptions, cancellation and capability checks. Device behavior, per-profile controls, live provider compatibility and network availability are not verified.
