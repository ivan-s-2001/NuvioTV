package com.nuvio.tv.domain.model

/**
 * Internal catalog descriptor adapter for Nuvio's existing Home pipeline.
 * This is not an installed add-on or a network endpoint. The repository
 * handles this namespace locally and only calls the native TMDB resolver.
 */
object NativeLampaHomeCatalogs {
    const val ID = "nuvio.native.lampa.catalogs"
    const val BASE = "native://lampa-catalogs"
    const val PAGE_SIZE = 20

    // Exact main() order from Lampa's TMDB provider. Home release filtering
    // switches the first source only; it does not change the row identity.
    private val recipes = LampaCatalogPack.currentFolder().sources
        .filterIsInstance<TmdbCollectionSource>()
        .filterNot { it.filters.catalogFeed == TmdbCatalogFeed.HOME_RELEASES }

    private fun catalogId(source: TmdbCollectionSource): String =
        "${source.mediaType.value}-${source.filters.catalogFeed!!.name.lowercase(java.util.Locale.ROOT)}"

    fun isNative(baseUrl: String): Boolean = baseUrl == BASE

    fun source(id: String, type: String, onlyHomeReleased: Boolean): TmdbCollectionSource? {
        val recipe = recipes.firstOrNull {
            val expected = if (it.mediaType == TmdbCollectionMediaType.TV) ContentType.SERIES else ContentType.MOVIE
            catalogId(it) == id && ContentType.fromString(type) == expected
        } ?: return null
        return if (onlyHomeReleased && recipe.filters.catalogFeed == TmdbCatalogFeed.NOW_PLAYING) {
            recipe.copy(filters = recipe.filters.copy(catalogFeed = TmdbCatalogFeed.HOME_RELEASES))
        } else recipe
    }

    fun descriptor(collections: List<Collection>, settings: TmdbSettings = TmdbSettings()): Addon? {
        if (collections.none { it.id == LampaCatalogPack.ID }) return null
        return Addon(
            id = ID, name = "TMDB", version = "1", description = null,
            logo = null, baseUrl = BASE, types = listOf(ContentType.MOVIE, ContentType.SERIES),
            resources = listOf(AddonResource("catalog", listOf("movie", "series"), null)),
            manifestLanguage = settings.language,
            configVersion = if (settings.onlyHomeReleasedCatalogs) 2L else 1L,
            catalogs = recipes.map { source ->
                val type = if (source.mediaType == TmdbCollectionMediaType.TV) ContentType.SERIES else ContentType.MOVIE
                CatalogDescriptor(
                    type = type, id = catalogId(source),
                    name = if (source.filters.catalogFeed == TmdbCatalogFeed.NOW_PLAYING) "Сейчас смотрят" else source.title,
                    extra = listOf(CatalogExtra(name = "skip")), pageSize = PAGE_SIZE,
                    showInHome = true, hasExplicitShowInHome = true
                )
            }
        )
    }

    fun appendTo(addons: List<Addon>, collections: List<Collection>, settings: TmdbSettings = TmdbSettings()): List<Addon> =
        listOfNotNull(descriptor(collections, settings)) + addons.filterNot { it.id == ID || isNative(it.baseUrl) }
}
