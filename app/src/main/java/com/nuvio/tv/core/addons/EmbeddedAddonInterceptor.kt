package com.nuvio.tv.core.addons

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.BuildConfig
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.net.URLDecoder
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * In-process Stremio-compatible transport. The reserved .invalid hostname
 * never goes to DNS. Only our exact host is handled; other addons are unchanged.
 * Catalog recipes follow Lampa's TMDB source and New Category approach.
 */
class EmbeddedAddonInterceptor(
    private val upstream: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build(),
    private val apiKey: String = BuildConfig.TMDB_API_KEY,
    private val today: () -> LocalDate = { LocalDate.now() }
) : Interceptor {
    companion object {
        const val HOST = "ultimate.nuvio.invalid"
        const val DISCOVERY = "https://ultimate.nuvio.invalid/discovery"
        const val COLLECTIONS = "https://ultimate.nuvio.invalid/collections"
        const val STUDIOS = "https://ultimate.nuvio.invalid/studios"
        const val ANIME = "https://ultimate.nuvio.invalid/anime"
        val defaults = listOf(DISCOVERY, COLLECTIONS, STUDIOS, ANIME)
        fun isEmbeddedUrl(url: String): Boolean = defaults.any {
            it.equals(url.substringBefore('?').trimEnd('/').removeSuffix("/manifest.json"), ignoreCase = true)
        }
        private const val PAGE_SIZE = 20

        // Only a suggested order. Saved user order and Follow Addons Order win.
        val preferredHomeOrder = listOf(
            Triple("discovery", "movie", "digital"),
            Triple("discovery", "movie", "trending-week"),
            Triple("discovery", "series", "trending-week"),
            Triple("discovery", "series", "recent-episodes"),
            Triple("discovery", "movie", "recent"),
            Triple("discovery", "series", "recent"),
            Triple("discovery", "movie", "top"),
            Triple("discovery", "series", "top"),
            Triple("studios", "series", "network-213"),
            Triple("studios", "series", "network-49"),
            Triple("studios", "series", "network-2552"),
            Triple("collections", "movie", "russian"),
            Triple("collections", "series", "russian"),
            Triple("studios", "series", "provider-kinopoisk"),
            Triple("studios", "series", "provider-start"),
            Triple("studios", "series", "provider-wink"),
            Triple("studios", "movie", "provider-ivi"),
            Triple("studios", "movie", "provider-okko"),
            Triple("collections", "movie", "genre-16"),
            Triple("anime", "series", "popular"),
            Triple("collections", "movie", "genre-99")
        ).map { (group, type, id) ->
            com.nuvio.tv.core.sync.homeCatalogKey("local.nuvio.ultimate.$group", type, id)
        }

        fun suggestHomeOrder(keys: List<String>): List<String> {
            val available = keys.toSet()
            val preferred = preferredHomeOrder.filter { it in available }
            // Never move external rows to a different position. Only reorder our slots.
            val preferredSet = preferred.toSet()
            val iterator = preferred.iterator()
            return keys.map { if (it in preferredSet && iterator.hasNext()) iterator.next() else it }
        }
    }

    private data class Recipe(
        val group: String, val type: String, val id: String, val name: String,
        val endpoint: String, val filters: Map<String, String> = emptyMap(),
        val home: Boolean = true, val search: Boolean = false, val keyword: String? = null,
        val provider: String? = null, val region: String = "US",
        val options: Map<String, Map<String, String>> = emptyMap()
    )
    private val gson = com.google.gson.GsonBuilder().serializeNulls().create()
    private data class CacheEntry(val value: JsonObject, val expires: Long, val staleUntil: Long)
    private val cache = object : LinkedHashMap<String, CacheEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?) =
            size > 200
    }

    private fun recipes(): List<Recipe> = buildList {
        val date = today()
        fun addRow(group: String, type: String, id: String, name: String,
                   endpoint: String, filters: Map<String, String> = emptyMap(),
                   home: Boolean = true, search: Boolean = false, keyword: String? = null,
                   provider: String? = null, region: String = "US", options: Map<String, Map<String, String>> = emptyMap()) {
            add(Recipe(group, type, id, name, endpoint, filters, home, search, keyword, provider, region, options))
        }
        for (type in listOf("movie", "series")) {
            val tm = if (type == "movie") "movie" else "tv"
            val suffix = if (type == "movie") "фильмы" else "сериалы"
            val dateField = if (type == "movie") "primary_release_date" else "first_air_date"
            val released = mapOf("$dateField.lte" to date.toString(), "sort_by" to "popularity.desc")
            addRow("discovery", type, "trending-day", "В тренде сегодня · $suffix", "trending/$tm/day")
            addRow("discovery", type, "trending-week", "Популярное за неделю · $suffix", "trending/$tm/week")
            addRow("discovery", type, "popular", "Популярные $suffix", "$tm/popular", home = false)
            addRow("discovery", type, "top", "Лучшие $suffix", "$tm/top_rated")
            addRow("discovery", type, "recent", "Новинки · $suffix", "discover/$tm",
                released + ("$dateField.gte" to date.minusDays(90).toString()))
            val yearOptions = (date.year downTo 1950).associate { year ->
                year.toString() to mapOf("$dateField.gte" to "$year-01-01",
                    "$dateField.lte" to minOf(date, LocalDate.of(year, 12, 31)).toString())
            }
            addRow("collections", type, "by-year", "По году выпуска · $suffix", "discover/$tm", released,
                home = false, options = yearOptions)
            addRow("discovery", type, "search", "Поиск · $suffix", "search/$tm", home = false, search = true)
            for ((provider, label, region) in listOf(
                Triple("Netflix", "Netflix", "US"), Triple("Disney Plus", "Disney+", "US"),
                Triple("Amazon Prime Video", "Prime Video", "US"), Triple("Apple TV", "Apple TV", "US"),
                Triple("Max", "HBO Max", "US"), Triple("Hulu", "Hulu", "US"),
                Triple("Kinopoisk", "Кинопоиск", "RU"), Triple("Okko", "Okko", "RU"),
                Triple("ivi", "Иви", "RU"), Triple("Wink", "Wink", "RU"),
                Triple("KION", "KION", "RU"), Triple("Premier", "Premier", "RU"),
                Triple("START", "START", "RU"))) {
                addRow("studios", type, "provider-" + provider.lowercase(java.util.Locale.ROOT).replace(' ', '-'),
                    "$label · $suffix ($region)", "discover/$tm", released,
                    home = (region == "RU" && ((type == "series" && provider in setOf("Kinopoisk", "START", "Wink")) || (type == "movie" && provider in setOf("ivi", "Okko")))), provider = provider, region = region)
            }
            addRow("collections", type, "last-year", "Лучшее за прошлый год · $suffix", "discover/$tm",
                released + mapOf("$dateField.gte" to "${date.year - 1}-01-01",
                    "$dateField.lte" to "${date.year - 1}-12-31", "vote_count.gte" to "100",
                    "sort_by" to "vote_average.desc"), home = false)
            addRow("collections", type, "acclaimed", "Высокие оценки · $suffix", "discover/$tm",
                released + mapOf("vote_average.gte" to "8", "vote_count.gte" to "300",
                    "sort_by" to "vote_average.desc"), home = false)
            for ((lang, label) in listOf("ko" to "Корейские", "fr" to "Французские",
                "es" to "Испаноязычные", "de" to "Немецкоязычные", "hi" to "На хинди",
                "zh" to "Китайскоязычные", "tr" to "Турецкие", "ja" to "Японские")) {
                addRow("collections", type, "language-$lang", "$label $suffix", "discover/$tm",
                    released + ("with_original_language" to lang), home = false)
            }
            for ((keyword, label) in listOf("time travel" to "Путешествия во времени",
                "post-apocalyptic future" to "Постапокалипсис", "space travel" to "Космические путешествия",
                "superhero" to "Супергерои", "based on novel or book" to "По книгам",
                "based on true story" to "На реальных событиях", "heist" to "Ограбления",
                "artificial intelligence" to "Искусственный интеллект")) {
                addRow("collections", type, "theme-" + keyword.replace(' ', '-'), "$label · $suffix",
                    "discover/$tm", released + ("vote_count.gte" to "20"),
                    home = false, keyword = keyword)
            }
            addRow("collections", type, "russian", "Российские $suffix", "discover/$tm",
                released + ("with_original_language" to "ru"))
            addRow("collections", type, "hidden-gems", "Скрытые жемчужины · $suffix", "discover/$tm",
                released + mapOf("vote_average.gte" to "7.5", "vote_count.gte" to "100",
                    "vote_count.lte" to "1500", "sort_by" to "vote_average.desc"))
            addRow("collections", type, "rewatch", "Стоит пересмотреть · $suffix", "discover/$tm",
                released + mapOf("$dateField.gte" to date.minusYears(7).toString(),
                    "$dateField.lte" to date.minusYears(2).toString(), "vote_average.gte" to "7"))
            for ((id, name) in listOf(35 to "Комедии", 18 to "Драмы", 80 to "Криминал",
                16 to "Анимация", 9648 to "Детективы", 99 to "Документальные", 10751 to "Семейные")) {
                addRow("collections", type, "genre-$id", "$name · $suffix", "discover/$tm",
                    released + ("with_genres" to id.toString()), home = type == "movie" && id in setOf(16, 99))
            }
            val extraGenres = if (type == "movie") listOf(28 to "Боевики", 27 to "Ужасы", 878 to "Фантастика", 53 to "Триллеры", 12 to "Приключения", 14 to "Фэнтези", 36 to "Исторические", 10402 to "Музыка", 10749 to "Мелодрамы", 10752 to "Военные", 37 to "Вестерны")
                else listOf(10759 to "Приключения", 10765 to "Фантастика и фэнтези", 10768 to "Война и политика", 37 to "Вестерны", 10764 to "Реалити-шоу")
            for ((id, name) in extraGenres) {
                addRow("collections", type, "genre-$id", "$name · $suffix", "discover/$tm",
                    released + ("with_genres" to id.toString()), home = false)
            }
            for (year in listOf(1980, 1990, 2000, 2010, 2020)) {
                addRow("collections", type, "decade-$year", "${year}-е · $suffix", "discover/$tm",
                    released + mapOf("$dateField.gte" to "$year-01-01",
                        "$dateField.lte" to minOf(date, LocalDate.of(year + 9, 12, 31)).toString()),
                    home = false)
            }
            addRow("anime", type, "popular", "Популярное аниме · $suffix", "discover/$tm",
                released + mapOf("with_genres" to "16", "with_original_language" to "ja"))
            addRow("anime", type, "recent", "Новое аниме · $suffix", "discover/$tm",
                released + mapOf("with_genres" to "16", "with_original_language" to "ja",
                    "$dateField.gte" to date.minusDays(180).toString()))
            addRow("anime", type, "top", "Лучшее аниме · $suffix", "discover/$tm",
                released + mapOf("with_genres" to "16", "with_original_language" to "ja",
                    "vote_count.gte" to "100", "sort_by" to "vote_average.desc"), home = false)
        }
        addRow("discovery", "series", "recent-episodes", "Сериалы с новыми эпизодами", "discover/tv",
            mapOf("air_date.gte" to date.minusDays(7).toString(), "air_date.lte" to date.toString(),
                "sort_by" to "popularity.desc", "include_null_first_air_dates" to "false"))
        addRow("discovery", "movie", "digital", "Свежие цифровые релизы", "discover/movie",
            mapOf("with_release_type" to "4|5|6", "release_date.gte" to date.minusDays(90).toString(),
                "release_date.lte" to date.toString(), "sort_by" to "popularity.desc"))
        addRow("discovery", "movie", "upcoming", "Скоро в кино", "movie/upcoming", home = false)
        for ((id, name) in listOf(213 to "Netflix", 2739 to "Disney+", 1024 to "Prime Video",
            2552 to "Apple TV", 49 to "HBO", 453 to "Hulu")) {
            addRow("studios", "series", "network-$id", "Сериалы $name", "discover/tv",
                mapOf("with_networks" to id.toString(), "first_air_date.lte" to date.toString(),
                    "sort_by" to "popularity.desc"))
        }
        for ((id, name) in listOf(420 to "Marvel Studios", 2 to "Disney", 3 to "Pixar",
            174 to "Warner Bros.", 10342 to "Studio Ghibli")) {
            addRow("studios", "movie", "company-$id", "Фильмы $name", "discover/movie",
                mapOf("with_companies" to id.toString(), "primary_release_date.lte" to date.toString(),
                    "sort_by" to "popularity.desc"), home = false)
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != HOST) return chain.proceed(request)
        if (request.method != "GET") return reply(request, 405, mapOf("error" to "GET only"))
        val path = request.url.pathSegments
        val group = path.firstOrNull().orEmpty()
        if (group !in listOf("discovery", "collections", "studios", "anime"))
            return reply(request, 404, mapOf("error" to "Unknown addon"))
        return try {
            when {
                path.size == 2 && path[1] == "manifest.json" -> reply(request, 200, manifest(group))
                path.size in 4..5 && path[1] == "catalog" -> {
                    val recipe = recipes().firstOrNull {
                        it.group == group && it.type == path[2] && it.id == path[3].removeSuffix(".json")
                    } ?: return reply(request, 404, mapOf("error" to "Unknown catalog"))
                    val extra = request.url.encodedPathSegments.getOrNull(4).orEmpty().removeSuffix(".json")
                        .split('&').mapNotNull { item ->
                            val split = item.split('=', limit = 2)
                            if (split.size == 2) URLDecoder.decode(split[0], "UTF-8") to URLDecoder.decode(split[1], "UTF-8") else null
                        }.toMap()
                    val skip = (extra["skip"] ?: request.url.queryParameter("skip"))
                        ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val search = (extra["search"] ?: request.url.queryParameter("search")).orEmpty().trim()
                    val selection = extra["genre"] ?: request.url.queryParameter("genre")
                    reply(request, 200, catalog(recipe, skip, search, selection))
                }
                path.size == 4 && path[1] == "meta" ->
                    reply(request, 200, metadata(path[2], path[3].removeSuffix(".json")))
                else -> reply(request, 404, mapOf("error" to "Unknown resource"))
            }
        } catch (_: IOException) {
            reply(request, 502, mapOf("error" to "TMDB temporarily unavailable"))
        } catch (_: IllegalStateException) {
            reply(request, 502, mapOf("error" to "Invalid TMDB response"))
        } catch (_: com.google.gson.JsonParseException) {
            reply(request, 502, mapOf("error" to "Invalid TMDB response"))
        }
    }

    private fun manifest(group: String): Map<String, Any> {
        val name = when (group) {
            "discovery" -> "Главная и поиск"
            "collections" -> "Коллекции"
            "studios" -> "Студии и платформы"
            else -> "Аниме"
        }
        val resources = mutableListOf<Any>("catalog")
        resources.add(mapOf("name" to "meta",
            "types" to listOf("movie", "series"), "idPrefixes" to listOf("tmdb:")))
        return mapOf(
            "id" to "local.nuvio.ultimate.$group", "version" to "0.4.0", "name" to "Ultimate · $name",
            "description" to "Динамические каталоги TMDB, встроенные в Nuvio. Без внешнего сервера.",
            "language" to "ru", "types" to listOf("movie", "series"), "resources" to resources,
            "catalogs" to recipes().filter { it.group == group }.map { row ->
                val extra = mutableListOf(mapOf<String, Any>("name" to "skip"))
                if (row.search) extra.add(mapOf("name" to "search", "isRequired" to true))
                if (row.options.isNotEmpty()) extra.add(mapOf("name" to "genre", "options" to row.options.keys.toList()))
                mapOf("id" to row.id, "type" to row.type, "name" to row.name,
                    "pageSize" to PAGE_SIZE, "showInHome" to row.home, "extra" to extra)
            }
        )
    }

    private fun catalog(row: Recipe, skip: Int, search: String, selection: String?): Map<String, Any> {
        if (skip >= PAGE_SIZE * 500 || (row.search && search.isBlank()))
            return mapOf("metas" to emptyList<Any>())
        val keywordFilters = row.keyword?.let { keyword ->
            val matches = tmdb("search/keyword", mapOf("query" to keyword))
                .getAsJsonArray("results")?.filter { it.isJsonObject }.orEmpty()
            val id = matches.firstOrNull { it.asJsonObject.string("name").equals(keyword, ignoreCase = true) }
                ?.asJsonObject?.string("id") ?: return mapOf("metas" to emptyList<Any>())
            mapOf("with_keywords" to id)
        }.orEmpty()
        val providerFilters = row.provider?.let { provider ->
            val tm = if (row.type == "movie") "movie" else "tv"
            val aliases = when (provider) {
                "Max" -> listOf("Max", "HBO Max")
                "Apple TV" -> listOf("Apple TV", "Apple TV Plus", "Apple TV+")
                "Kinopoisk" -> listOf("Kinopoisk", "Кинопоиск")
                "ivi" -> listOf("ivi", "Иви")
                else -> listOf(provider)
            }
            val entries = tmdb("watch/providers/$tm", mapOf("watch_region" to row.region))
                .getAsJsonArray("results")?.filter { it.isJsonObject }.orEmpty()
            val ids = entries.mapNotNull { entry ->
                val item = entry.asJsonObject
                if (aliases.any { it.equals(item.string("provider_name"), ignoreCase = true) })
                    item.string("provider_id") else null
            }.distinct()
            if (ids.isEmpty()) return mapOf("metas" to emptyList<Any>())
            mapOf("with_watch_providers" to ids.joinToString("|"),
                "watch_region" to row.region, "with_watch_monetization_types" to "flatrate|free|ads")
        }.orEmpty()
        val selectedFilters = if (selection == null) emptyMap() else row.options[selection]
            ?: return mapOf("metas" to emptyList<Any>())
        val params = row.filters + keywordFilters + providerFilters + selectedFilters + ("page" to (skip / PAGE_SIZE + 1).toString()) +
            if (row.search) mapOf("query" to search.take(200)) else emptyMap()
        val data = tmdb(row.endpoint, params + ("include_adult" to "false"))
        if ((data.string("total_pages")?.toIntOrNull() ?: 500) < skip / PAGE_SIZE + 1)
            return mapOf("metas" to emptyList<Any>())
        val list = data.getAsJsonArray("results")?.map { element ->
            val item = element.takeIf { it.isJsonObject }?.asJsonObject
            if (item == null || item.string("adult") == "true") null else preview(item, row.type)
        }.orEmpty().drop(skip % PAGE_SIZE)
        // Preserve null slots so Nuvio's raw-count pagination does not repeat results.
        return mapOf("metas" to list)
    }

    private fun metadata(type: String, id: String): Map<String, Any?> {
        if (type !in listOf("movie", "series") || !Regex("tmdb:[0-9]+").matches(id))
            return mapOf("meta" to null)
        val tm = if (type == "movie") "movie" else "tv"
        val data = tmdb("$tm/${id.substringAfter(':')}", mapOf("append_to_response" to "external_ids,credits,videos,images", "include_image_language" to "ru,en,null"))
        val meta = preview(data, type)?.toMutableMap() ?: return mapOf("meta" to null)
        data.getAsJsonObject("external_ids")?.string("imdb_id")?.let { meta["imdb_id"] = it }
        data.getAsJsonArray("genres")?.let { genres ->
            meta["genres"] = genres.mapNotNull { it.asJsonObject.string("name") }
        }
        val extras = mutableMapOf<String, Any>()
        data.getAsJsonObject("credits")?.let { credits ->
            val cast = credits.getAsJsonArray("cast")?.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject }.orEmpty().take(20)
            meta["cast"] = cast.mapNotNull { it.string("name") }
            extras["cast"] = cast.mapNotNull { person ->
                val name = person.string("name") ?: return@mapNotNull null
                mutableMapOf<String, Any>("name" to name).apply {
                    person.string("character")?.let { put("character", it) }
                    person.string("profile_path")?.let { put("photo", "https://image.tmdb.org/t/p/w185$it") }
                    person.string("id")?.toIntOrNull()?.let { put("tmdbId", it) }
                }
            }
            val crew = credits.getAsJsonArray("crew")?.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject }.orEmpty()
            meta["director"] = crew.filter { it.string("job") == "Director" }.mapNotNull { it.string("name") }.distinct()
            meta["writer"] = crew.filter { it.string("department") == "Writing" }.mapNotNull { it.string("name") }.distinct()
        }
        data.string("status")?.let { meta["status"] = it }
        val logos = data.getAsJsonObject("images")?.getAsJsonArray("logos")
            ?.mapNotNull { it.takeIf { el -> el.isJsonObject }?.asJsonObject }.orEmpty()
        val logo = logos.sortedWith(compareBy<JsonObject> {
            when (it.string("iso_639_1")) { "ru" -> 0; "en" -> 1; else -> 2 }
        }.thenByDescending { it.string("vote_average")?.toDoubleOrNull() ?: 0.0 })
            .firstNotNullOfOrNull { it.string("file_path") }
        logo?.let { meta["logo"] = "https://image.tmdb.org/t/p/w500$it" }
        data.getAsJsonArray("production_countries")?.let { countries ->
            val names = countries.mapNotNull { it.asJsonObject.string("name") }
            if (names.isNotEmpty()) meta["country"] = names.joinToString(", ")
        }
        data.getAsJsonObject("videos")?.getAsJsonArray("results")?.let { trailers ->
            meta["trailers"] = trailers.mapNotNull { item ->
                val video = item.asJsonObject
                val key = video.string("key") ?: return@mapNotNull null
                if (video.string("site") != "YouTube" || video.string("type") != "Trailer" || !Regex("[A-Za-z0-9_-]{11}").matches(key)) return@mapNotNull null
                mapOf("source" to key, "ytId" to key, "type" to "Trailer", "name" to (video.string("name") ?: "Трейлер"))
            }
        }
        data.string("runtime")?.takeIf { it != "0" }?.let { meta["runtime"] = "$it min" }
        if (type == "series") {
            val videos = mutableListOf<Map<String, Any>>()
            val seasonPosters = mutableMapOf<String, String>()
            data.getAsJsonArray("seasons")?.forEach { el ->
                val season = el.asJsonObject
                val number = season.string("season_number")?.toIntOrNull() ?: return@forEach
                val count = season.string("episode_count")?.toIntOrNull() ?: return@forEach
                if (number < 0 || count !in 1..3000) return@forEach
                val poster = season.string("poster_path")?.let { "https://image.tmdb.org/t/p/w500$it" }
                poster?.let { seasonPosters[number.toString()] = it }
                for (episode in 1..count) {
                    if (videos.size >= 10000) break
                    videos.add(mutableMapOf<String, Any>("id" to "$id:$number:$episode", "season" to number,
                        "episode" to episode, "name" to "Серия $episode").apply {
                        poster?.let { put("seasonPoster", it) }
                        if (episode == 1) season.string("air_date")?.let { put("released", it + "T00:00:00Z") }
                    })
                }
            }
            meta["videos"] = videos
            extras["seasonPosters"] = seasonPosters
        }
        if (extras.isNotEmpty()) meta["app_extras"] = extras
        return mapOf("meta" to meta)
    }

    private fun preview(item: JsonObject, type: String): Map<String, Any>? {
        val id = item.string("id")?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val title = item.string(if (type == "movie") "title" else "name")
            ?: item.string(if (type == "movie") "original_title" else "original_name") ?: return null
        val date = item.string(if (type == "movie") "release_date" else "first_air_date")
        return mutableMapOf<String, Any>("id" to "tmdb:$id", "type" to type, "name" to title).apply {
            item.string("poster_path")?.let { put("poster", "https://image.tmdb.org/t/p/w500$it") }
            item.string("backdrop_path")?.let { put("background", "https://image.tmdb.org/t/p/w1280$it") }
            item.string("overview")?.let { put("description", it) }
            date?.let { put("releaseInfo", it.take(4)) }
        }
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    private fun tmdb(endpoint: String, params: Map<String, String>): JsonObject {
        if (apiKey.isBlank()) throw IOException("TMDB key not configured")
        val url: HttpUrl = ("https://api.themoviedb.org/3/" + endpoint).toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey).addQueryParameter("language", "ru-RU")
            .apply { params.toSortedMap().forEach { (key, value) -> addQueryParameter(key, value) } }.build()
        val key = endpoint + "?" + params.toSortedMap()
        val now = System.currentTimeMillis()
        synchronized(cache) { cache[key]?.takeIf { it.expires > now }?.let { return it.value } }
        val data = try {
            upstream.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("TMDB HTTP " + response.code)
                val body = response.body ?: throw IOException("Missing response")
                val source = body.source()
                if (source.request(4L * 1024 * 1024 + 1)) throw IOException("TMDB response too large")
                JsonParser.parseString(source.readUtf8()).asJsonObject
            }
        } catch (error: IOException) {
            synchronized(cache) { cache[key]?.takeIf { it.staleUntil > now }?.let { return it.value } }
            throw error
        }
        synchronized(cache) { cache[key] = CacheEntry(data, now + 15 * 60 * 1000L, now + 24 * 60 * 60 * 1000L) }
        return data
    }

    private fun reply(request: Request, code: Int, body: Any): Response =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code)
            .message(if (code == 200) "OK" else "Embedded addon error")
            .header("Content-Type", "application/json")
            .body(gson.toJson(body).toResponseBody("application/json".toMediaType())).build()
}
