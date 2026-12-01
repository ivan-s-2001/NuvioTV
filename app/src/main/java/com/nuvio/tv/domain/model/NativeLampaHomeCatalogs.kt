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
    const val RECOMMENDATIONS_ID = "movie-history-recommendations"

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

    private val tvGenres = listOf(
        "10759" to "Боевик и Приключения",
        "16" to "Мультфильм",
        "35" to "Комедия",
        "80" to "Криминал",
        "99" to "Документальный",
        "18" to "Драма",
        "10751" to "Семейный",
        "10762" to "Детский",
        "9648" to "Детектив",
        "10763" to "Новости",
        "10764" to "Реалити-шоу",
        "10765" to "НФ и Фэнтези",
        "10766" to "Мыльная опера",
        "10767" to "Ток-шоу",
        "10768" to "Война и Политика",
        "37" to "Вестерн"
    )

    private fun genresFor(media: TmdbCollectionMediaType) =
        if (media == TmdbCollectionMediaType.TV) tvGenres else movieGenres

    fun genreOptions(media: TmdbCollectionMediaType): Map<String, String> = genresFor(media).toMap()

    private fun genreRecipesFor(media: TmdbCollectionMediaType) = genresFor(media).map { (id, title) ->
        TmdbCollectionSource(TmdbCollectionSourceType.DISCOVER, title,
            mediaType = media,
            filters = TmdbCollectionFilters(withGenres = id))
    }

    private val keywordRecipes = LampaCatalogPack.keywordFolders()
        .flatMap { it.sources }.filterIsInstance<TmdbCollectionSource>()
        .filter { it.mediaType == TmdbCollectionMediaType.MOVIE }

    // Lampa shuffles the tail on each visit. Keep a reproducible mixed order
    // instead, so TV focus and persisted Home ordering are not disrupted.
    private val tailRecipes = genreRecipesFor(TmdbCollectionMediaType.MOVIE) + keywordRecipes

    private val recipes = mainRecipes + tailRecipes.shuffled(kotlin.random.Random(0x4C414D50))

    /** Stable within a supplied refresh period; callers must retain focus by catalog ID. */
    fun rotatedCatalogs(settings: TmdbSettings, rotationSeed: Int): List<CatalogDescriptor> {
        val catalogs = descriptor(settings).catalogs
        return catalogs.take(9) + catalogs.drop(9).shuffled(kotlin.random.Random(rotationSeed))
    }

    // Native Discover only: source IDs from Podborki and ordering modes
    // from New Category. Keep the 42 existing Home rows unchanged.
    private val networkRecipes = listOf(
        "3871" to "Okko",
        "3827" to "Кинопоиск",
        "3923" to "ИВИ",
        "5806" to "Wink",
        "4085" to "KION",
        "2452" to "Premier",
        "2493" to "START",
        "2581" to "Amediateka",
        "213" to "Netflix",
        "49" to "HBO",
        "2739" to "Disney+",
        "2552" to "Apple TV+",
        "1024" to "Prime Video",
        "13" to "Nickelodeon"
    ).flatMap { (id, title) ->
        val source = TmdbCollectionSource(TmdbCollectionSourceType.DISCOVER, title,
            mediaType = TmdbCollectionMediaType.TV, filters = TmdbCollectionFilters(withNetworks = id))
        listOf(source, source.copy(title = "$title — по дате премьеры",
            sortBy = TmdbCollectionSort.FIRST_AIR_DATE_DESC.value))
    }

    private val browseRecipes = listOf(
        TmdbCollectionSource(TmdbCollectionSourceType.DISCOVER, "Все фильмы"),
        TmdbCollectionSource(TmdbCollectionSourceType.DISCOVER, "Все сериалы",
            mediaType = TmdbCollectionMediaType.TV)
    ) + mainRecipes + networkRecipes +
        genreRecipesFor(TmdbCollectionMediaType.MOVIE) + genreRecipesFor(TmdbCollectionMediaType.TV) +
        LampaCatalogPack.keywordFolders().flatMap { it.sources }.filterIsInstance<TmdbCollectionSource>()

    private fun catalogId(source: TmdbCollectionSource): String {
        val suffix = source.filters.catalogFeed?.name?.lowercase(java.util.Locale.ROOT)
            ?: source.filters.withGenres?.let { "genre-$it" }
            ?: source.filters.withKeywords?.let { "keyword-$it" }
            ?: source.filters.withNetworks?.let { "network-$it-" + if (source.sortBy == TmdbCollectionSort.FIRST_AIR_DATE_DESC.value) "new" else "popular" }
            ?: "all"
        return "${source.mediaType.value}-$suffix"
    }

    fun isNative(baseUrl: String): Boolean = baseUrl == BASE

    fun source(id: String, type: String, onlyHomeReleased: Boolean, genre: String? = null,
        filters: NativeDiscoverFilters = NativeDiscoverFilters(), kind: NativeDiscoverKind? = null): TmdbCollectionSource? {
        val recipe = (recipes + browseRecipes).firstOrNull {
            val expected = if (it.mediaType == TmdbCollectionMediaType.TV) ContentType.SERIES else ContentType.MOVIE
            catalogId(it) == id && ContentType.fromString(type) == expected
        } ?: return null
        if (!filters.isEmpty || kind != null) {
            if (genre != null || (kind != null && !id.endsWith("-all"))) return null
            return NativeDiscoverOptions.apply(recipe, filters, kind)
        }
        if (genre != null) {
            if (!supportsGenre(recipe)) return null
            val genreId = genresFor(recipe.mediaType).firstOrNull { it.second == genre || it.first == genre }?.first
                ?: return null
            return recipe.copy(filters = recipe.filters.copy(withGenres = genreId))
        }
        return if (onlyHomeReleased && recipe.filters.catalogFeed == TmdbCatalogFeed.NOW_PLAYING) {
            recipe.copy(filters = recipe.filters.copy(catalogFeed = TmdbCatalogFeed.HOME_RELEASES))
        } else recipe
    }

    private fun supportsGenre(source: TmdbCollectionSource): Boolean =
        source.filters.catalogFeed == null && source.filters.withGenres == null

    fun networkOptions(): Map<String, String> = networkRecipes.filter { it.sortBy == TmdbCollectionSort.POPULAR_DESC.value }
        .associate { it.filters.withNetworks!! to it.title }

    /** Global browsing uses only the two base endpoints, never a catalog picker. */
    fun unifiedDiscoverDescriptor(): Addon = discoverDescriptor().let { addon ->
        addon.copy(catalogs = addon.catalogs.filter { it.id == "movie-all" || it.id == "tv-all" })
    }

    /** Internal recipes for direct deep links and compatibility. */
    fun discoverDescriptor(): Addon = descriptor().copy(catalogs = browseRecipes.map { source ->
        val type = if (source.mediaType == TmdbCollectionMediaType.TV) ContentType.SERIES else ContentType.MOVIE
        val extras = buildList {
            add(CatalogExtra(name = "skip"))
            if (supportsGenre(source)) add(CatalogExtra(name = "genre", options = genresFor(source.mediaType).map { it.second }))
        }
        CatalogDescriptor(type = type, id = catalogId(source), name = source.title,
            extra = extras, pageSize = PAGE_SIZE, showInHome = false, hasExplicitShowInHome = true)
    })

    fun descriptor(settings: TmdbSettings = TmdbSettings()): Addon {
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
            }.toMutableList().apply {
                add(1, CatalogDescriptor(type = ContentType.MOVIE, id = RECOMMENDATIONS_ID,
                    name = "Рекомендуем вам", extra = listOf(CatalogExtra(name = "skip")),
                    pageSize = PAGE_SIZE, showInHome = true, hasExplicitShowInHome = true))
            }
        )
    }

    fun appendTo(addons: List<Addon>, settings: TmdbSettings = TmdbSettings()): List<Addon> =
        listOf(descriptor(settings)) + addons.filterNot { it.id == ID || isNative(it.baseUrl) }
}
