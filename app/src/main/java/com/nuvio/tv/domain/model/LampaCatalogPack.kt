package com.nuvio.tv.domain.model

/**
 * Native catalog recipes mapped from Lampa core, Podborki, New Category and
 * Likhtar. Source provenance and deliberate differences: docs/LAMPA-CATALOG-PACK.md.
 * Network membership is not a statement of streaming availability.
 */
object LampaCatalogPack {
    const val ID = "nuvio-lampa-catalogs-v1"
    const val NEWS_FOLDER_ID = "$ID-current"
    val UPDATE_FOLDER_IDS: Set<String> = setOf(NEWS_FOLDER_ID, "$ID-actors-movie", "$ID-actors-tv") +
        (1..3).flatMap { listOf("$ID-keywords-movie-$it", "$ID-keywords-tv-$it") }

    fun isCurrent(collections: List<Collection>): Boolean = collections.any { collection ->
        collection.id == ID && collection.folders.map { it.id }.containsAll(UPDATE_FOLDER_IDS)
    }

    private val movie = TmdbCollectionMediaType.MOVIE
    private val tv = TmdbCollectionMediaType.TV
    private val popular = TmdbCollectionSort.POPULAR_DESC.value
    private val newestTv = TmdbCollectionSort.FIRST_AIR_DATE_DESC.value
    private val top = TmdbCollectionSort.VOTE_AVERAGE_DESC.value

    private fun source(
        title: String,
        type: TmdbCollectionMediaType,
        filters: TmdbCollectionFilters = TmdbCollectionFilters(),
        sort: String = popular
    ) = TmdbCollectionSource(
        sourceType = TmdbCollectionSourceType.DISCOVER,
        title = title,
        mediaType = type,
        sortBy = sort,
        filters = filters
    )

    private fun folder(key: String, title: String, vararg sources: TmdbCollectionSource) =
        CollectionFolder(id = "$ID-$key", title = title, sources = sources.toList())

    private fun network(key: String, title: String, id: Int): CollectionFolder {
        val filter = TmdbCollectionFilters(withNetworks = id.toString())
        return folder(key, title,
            source("Популярное", tv, filter),
            source("По дате премьеры", tv, filter, newestTv))
    }

    private fun genreFolder(
        key: String, title: String, type: TmdbCollectionMediaType,
        genres: List<Pair<String, String>>
    ) = folder(key, title, *genres.map { (id, name) ->
        source(name, type, TmdbCollectionFilters(withGenres = id))
    }.toTypedArray())

    private fun era(start: Int): CollectionFolder {
        val end = start + 5
        val dates = TmdbCollectionFilters(
            releaseDateGte = "$start-01-01",
            releaseDateLte = "$end-12-31"
        )
        return folder("era-$start", "Кино $start–$end",
            source("Фильмы", movie, dates),
            source("Комедии", movie, dates.copy(withGenres = "35")),
            source("Сериалы", tv, dates),
            source("Комедийные сериалы", tv, dates.copy(withGenres = "35")))
    }

    private fun feed(title: String, type: TmdbCollectionMediaType, feed: TmdbCatalogFeed) =
        source(title, type, TmdbCollectionFilters(catalogFeed = feed))

    fun currentFolder(): CollectionFolder = folder(
        "current", "Актуальное",
        feed("Сейчас в кино", movie, TmdbCatalogFeed.NOW_PLAYING),
        feed("Домашние релизы за 90 дней", movie, TmdbCatalogFeed.HOME_RELEASES),
        feed("Тренды дня — фильмы", movie, TmdbCatalogFeed.TRENDING_DAY),
        feed("Тренды недели — фильмы", movie, TmdbCatalogFeed.TRENDING_WEEK),
        feed("Скоро — фильмы", movie, TmdbCatalogFeed.UPCOMING),
        feed("Популярные фильмы", movie, TmdbCatalogFeed.POPULAR),
        feed("Тренды недели — сериалы", tv, TmdbCatalogFeed.TRENDING_WEEK),
        feed("Лучшие фильмы TMDB", movie, TmdbCatalogFeed.TOP_RATED),
        feed("Лучшие сериалы TMDB", tv, TmdbCatalogFeed.TOP_RATED)
    )

    // Exact IDs and Russian labels from Lampa tmdb.js keywords and lang/ru.js.
    private val commonKeywords = listOf(
        "9882" to "Космос", "10349" to "Выживание", "12377" to "Зомби",
        "10873" to "Школа", "9748" to "Месть", "703" to "Детектив",
        "14544" to "Роботы", "3133" to "Вампиры", "9951" to "Инопланетяне",
        "6149" to "Полиция", "5484" to "Перерождение", "470" to "Шпион",
        "10617" to "Катастрофа"
    )

    fun keywordFolders(): List<CollectionFolder> =
        listOf(movie, tv).flatMap { media ->
            val keywords = if (media == movie)
                listOf("9663" to "Сиквел", "9717" to "По комиксам") + commonKeywords
            else commonKeywords
            val title = if (media == movie) "Фильмы по темам" else "Сериалы по темам"
            keywords.chunked(5).mapIndexed { index, group ->
                folder("keywords-${media.value}-${index + 1}", "$title · ${index + 1}",
                    *group.map { (id, name) ->
                        source(name, media, TmdbCollectionFilters(withKeywords = id))
                    }.toTypedArray())
            }
        }

    fun actorFolders(): List<CollectionFolder> = listOf(
        folder("actors-movie", "Фильмы по актёрам",
            feed("Популярные актёры", movie, TmdbCatalogFeed.POPULAR_ACTORS)),
        folder("actors-tv", "Сериалы по актёрам",
            feed("Популярные актёры", tv, TmdbCatalogFeed.POPULAR_ACTORS))
    )

    fun create(): Collection {
        val ordinary = TmdbCollectionFilters(withoutGenres = "16")
        val russian = ordinary.copy(withOriginalLanguage = "ru")
        return Collection(
            id = ID,
            title = "Кино и сериалы — расширенный каталог",
            pinToTop = false,
            showAllTab = false,
            folders = listOf(
                currentFolder(),
                folder("movies", "Фильмы",
                    source("Популярное", movie, ordinary),
                    source("По дате премьеры", movie, ordinary, TmdbCollectionSort.RELEASE_DATE_DESC.value)),
                folder("series", "Сериалы",
                    source("Популярное", tv, ordinary),
                    source("По дате премьеры", tv, ordinary, newestTv)),
                folder("animation", "Мультфильмы и мультсериалы",
                    source("Мультфильмы", movie, TmdbCollectionFilters(withGenres = "16")),
                    source("Мультсериалы", tv, TmdbCollectionFilters(withGenres = "16")),
                    source("Семейная анимация", movie, TmdbCollectionFilters(withGenres = "10751,16"))),
                folder("anime", "Аниме",
                    source("Аниме-фильмы", movie, TmdbCollectionFilters(withKeywords = "210024")),
                    source("Японская анимация — сериалы", tv, TmdbCollectionFilters(withGenres = "16", withOriginalLanguage = "ja")),
                    source("Studio Ghibli", movie, TmdbCollectionFilters(withCompanies = "10342"))),
                folder("documentary", "Документальное кино",
                    source("Фильмы", movie, TmdbCollectionFilters(withGenres = "99")),
                    source("Сериалы", tv, TmdbCollectionFilters(withGenres = "99"))),
                folder("russian", "Русскоязычное кино",
                    source("Фильмы", movie, russian),
                    source("Сериалы", tv, russian),
                    source("Фильмы 2023–2026", movie, russian.copy(releaseDateGte = "2023-01-01", releaseDateLte = "2026-12-31"))),
                folder("korean", "Дорамы",
                    source("Корейские сериалы", tv, ordinary.copy(withOriginalLanguage = "ko"))),
                genreFolder("movie-action", "Фильмы — приключения и фантастика", movie,
                    listOf("28" to "Боевики", "12" to "Приключения", "878" to "Фантастика", "14" to "Фэнтези")),
                genreFolder("movie-drama", "Фильмы — драмы и детективы", movie,
                    listOf("18" to "Драмы", "80" to "Криминал", "9648" to "Детективы", "53" to "Триллеры", "27" to "Ужасы")),
                genreFolder("movie-comedy", "Фильмы — комедии и семья", movie,
                    listOf("35" to "Комедии", "10749" to "Мелодрамы", "10751" to "Семейные", "10402" to "Музыка")),
                genreFolder("movie-history", "Фильмы — история и война", movie,
                    listOf("36" to "Исторические", "10752" to "Военные", "37" to "Вестерны", "10770" to "Телефильмы")),
                genreFolder("tv-genres", "Сериалы — жанры", tv,
                    listOf("18" to "Драмы", "35" to "Комедии", "80" to "Криминал", "9648" to "Детективы", "10759" to "Боевики и приключения", "10765" to "Фантастика и фэнтези")),
                genreFolder("tv-other", "Телешоу и другие сериалы", tv,
                    listOf("10764" to "Реалити-шоу", "10767" to "Ток-шоу", "10766" to "Мыльные оперы", "10768" to "Война и политика", "10762" to "Детские", "10751" to "Семейные")),
                network("netflix", "Netflix", 213),
                network("hbo", "HBO", 49),
                network("disney", "Disney+", 2739),
                network("apple", "Apple TV+", 2552),
                network("prime", "Prime Video", 1024),
                network("kinopoisk", "Кинопоиск", 3827),
                network("okko", "Okko", 3871),
                network("ivi", "Иви", 3923),
                network("wink", "Wink", 5806),
                network("kion", "KION", 4085),
                network("premier", "PREMIER", 2452),
                network("start", "START", 2493),
                network("amediateka", "Амедиатека", 2581),
                network("nickelodeon", "Nickelodeon", 13),
                era(2000), era(2010), era(2015),
                folder("netflix-genres", "Netflix — тематические подборки",
                    source("Фантастика и фэнтези", tv, TmdbCollectionFilters(withNetworks = "213", withGenres = "10765", voteCountGte = 200), top),
                    source("Криминальные драмы", tv, TmdbCollectionFilters(withNetworks = "213", withGenres = "80")),
                    source("Корейские сериалы", tv, TmdbCollectionFilters(withNetworks = "213", withOriginalLanguage = "ko"))),
                folder("hbo-genres", "HBO — тематические подборки",
                    source("Высокий рейтинг TMDB", tv, TmdbCollectionFilters(withNetworks = "49", voteCountGte = 500, voteAverageGte = 8.0), top),
                    source("Драмы без фантастики и фэнтези", tv, TmdbCollectionFilters(withNetworks = "49", withGenres = "18", withoutGenres = "10765"))),
                folder("studios", "Анимационные студии",
                    source("Disney — мультфильмы", movie, TmdbCollectionFilters(withGenres = "16", withCompanies = "2")),
                    source("Pixar", movie, TmdbCollectionFilters(withCompanies = "3")))
            ) + keywordFolders() + actorFolders()
        )
    }
}
