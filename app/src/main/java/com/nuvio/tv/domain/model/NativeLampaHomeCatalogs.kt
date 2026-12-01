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
    private val mainRecipes = LampaCatalogPack.currentFolder().sources
        .filterIsInstance<TmdbCollectionSource>()
        .filterNot { it.filters.catalogFeed == TmdbCatalogFeed.HOME_RELEASES }

    // Exact movie genre IDs and Russian strings extracted from tmdb.js / lang/ru.js.
    private val movieGenres = listOf(
        "28" to "Боевик",
        "12" to "Приключения",
        "16" to "Мультфильм",
        "35" to "Комедия",
        "80" to "Криминал",
        "99" to "Документальный",
        "18" to "Драма",
        "10751" to "Семейный",
        "14" to "Фэнтези",
        "36" to "История",
        "27" to "Ужасы",
        "10402" to "Музыка",
        "9648" to "Детектив",
        "10749" to "Мелодрама",
        "878" to "Фантастика",
        "10770" to "Телевизионный фильм",
        "53" to "Триллер",
        "10752" to "Военный",
        "37" to "Вестерн"
    )

    private val genreRecipes = movieGenres.map { (id, title) ->
        TmdbCollectionSource(TmdbCollectionSourceType.DISCOVER, title,
            mediaType = TmdbCollectionMediaType.MOVIE,
            filters = TmdbCollectionFilters(withGenres = id))
    }

    private val keywordRecipes = LampaCatalogPack.keywordFolders()
        .flatMap { it.sources }.filterIsInstance<TmdbCollectionSource>()
        .filter { it.mediaType == TmdbCollectionMediaType.MOVIE }

    // Lampa shuffles the tail on each visit. Keep a reproducible mixed order
    // instead, so TV focus and persisted Home ordering are not disrupted.
    private val recipes = mainRecipes +
        (genreRecipes + keywordRecipes).shuffled(kotlin.random.Random(0x4C414D50))

    private fun catalogId(source: TmdbCollectionSource): String {
        val suffix = source.filters.catalogFeed?.name?.lowercase(java.util.Locale.ROOT)
            ?: source.filters.withGenres?.let { "genre-$it" }
            ?: source.filters.withKeywords?.let { "keyword-$it" }
            ?: error("Unknown native recipe")
        return "${source.mediaType.value}-$suffix"
    }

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
            id = ID, name = "TMDB", version = "2", description = null,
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
