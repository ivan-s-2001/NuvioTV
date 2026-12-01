package com.nuvio.tv.core.tmdb

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbDiscoverResult
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.CatalogDescriptor
import com.nuvio.tv.domain.model.CatalogExtra
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Local catalog provider; it is not an installed addon or a stream source. */
internal object LampaNativeHome {
    const val ID = "nuvio.native.lampa"
    const val BASE_URL = "native://lampa-home"
    const val PAGE_SIZE = 20

    private val _people = MutableStateFlow<List<LampaHomeCatalogs.Row>>(emptyList())
    val people = _people.asStateFlow()

    fun publishPeople(rows: List<LampaHomeCatalogs.Row>) {
        _people.value = rows
    }

    fun rows(people: List<LampaHomeCatalogs.Row> = _people.value) = LampaHomeCatalogs.main() +
        LampaHomeCatalogs.main(onlyReleased = true).first().copy(
            id = "digital-releases", title = "Digital releases"
        ) + LampaHomeCatalogs.timeRows() + LampaHomeCatalogs.thematicRows() + people

    fun addon(people: List<LampaHomeCatalogs.Row> = _people.value): Addon? {
        if (BuildConfig.TMDB_API_KEY.isBlank()) return null
        return Addon(
            id = ID, name = "Lampa / TMDB", version = "1.0",
            description = null, logo = null, baseUrl = BASE_URL,
            catalogs = rows(people).map { row ->
                val paged = !row.id.startsWith("person-")
                CatalogDescriptor(
                    type = ContentType.fromString(row.mediaType),
                    rawType = row.mediaType, id = row.id, name = title(row),
                    extra = if (paged) listOf(CatalogExtra(name = "skip")) else emptyList(),
                    pageSize = PAGE_SIZE, showInHome = true,
                    hasExplicitShowInHome = true, extraSupported = if (paged) listOf("skip") else emptyList()
                )
            },
            types = listOf(ContentType.fromString("movie"), ContentType.fromString("series")),
            resources = emptyList()
        )
    }

    private fun title(row: LampaHomeCatalogs.Row): String {
        if (Locale.getDefault().language != "ru") return row.title
        return when (row.id) {
            "now-playing" -> "Сейчас смотрят"
            "movie-day" -> "Сегодня в тренде"
            "movie-week" -> "В тренде за неделю"
            "upcoming" -> "Скоро в кино"
            "popular-movie" -> "Популярные фильмы"
            "popular-tv" -> "Популярные сериалы"
            "top-movie" -> "Лучшие фильмы"
            "top-tv" -> "Лучшие сериалы"
            "digital-releases" -> "Цифровые новинки"
            "last-year-movie" -> "Фильмы прошлого года"
            "last-year-series" -> "Сериалы прошлого года"
            "rewatch-movie" -> "Фильмы, которые стоит пересмотреть"
            "rewatch-series" -> "Сериалы, которые стоит пересмотреть"
            "high-rated-movie" -> "Фильмы с высокой оценкой"
            "high-rated-series" -> "Сериалы с высокой оценкой"
            "genre-movie-28" -> "Боевики"
            "genre-movie-35" -> "Комедии"
            "genre-movie-878" -> "Фантастика"
            "genre-movie-53" -> "Триллеры"
            "genre-series-18" -> "Драматические сериалы"
            "genre-series-10765" -> "Фантастика и фэнтези"
            "keyword-movie-9882" -> "Космос"
            "keyword-movie-10349" -> "Выживание"
            "keyword-movie-703" -> "Детективы"
            else -> row.title
        }
    }

    fun withCatalogs(addons: List<Addon>, people: List<LampaHomeCatalogs.Row> = _people.value): List<Addon> =
        listOfNotNull(addon(people)) + addons.filterNot { it.id == ID }
}

@Singleton
class LampaNativeCatalogSource @Inject constructor(
    private val api: TmdbApi,
    private val tmdbService: TmdbService,
    private val settings: TmdbSettingsDataStore
) {
    // Shared across concurrently loaded rows, not one semaphore per row.
    private val identityRequests = Semaphore(5)

    suspend fun catalog(
        catalogId: String,
        catalogName: String,
        type: String,
        skip: Int
    ): CatalogRow = coroutineScope {
        val definition = LampaNativeHome.rows().firstOrNull {
            it.id == catalogId && it.mediaType == type
        } ?: error("Unknown native catalog")
        val page = skip.coerceAtLeast(0) / LampaNativeHome.PAGE_SIZE + 1
        val language = settings.settings.value.language.ifBlank { "en" }
        val personId = definition.id.removePrefix("person-movie-").toIntOrNull()
            ?.takeIf { definition.id.startsWith("person-movie-") }
        val results: List<TmdbDiscoverResult>
        val totalPages: Int
        if (personId != null) {
            val response = api.getPersonCombinedCredits(personId, tmdbService.apiKey(), language)
            check(response.isSuccessful) { "TMDB credits HTTP " + response.code() }
            val credits = checkNotNull(response.body()).cast.orEmpty()
                .filter { it.mediaType == "movie" && it.adult != true &&
                    !it.backdropPath.isNullOrBlank() && (it.voteCount ?: 0) > 20 }
                .distinctBy { it.id }
                .sortedByDescending { it.releaseDate.orEmpty() }
            results = if (credits.size > 5 && page == 1) credits.take(20).map {
                TmdbDiscoverResult(
                    id = it.id, title = it.title, name = it.name,
                    originalTitle = it.originalTitle, originalName = it.originalName,
                    posterPath = it.posterPath, backdropPath = it.backdropPath,
                    overview = it.overview, releaseDate = it.releaseDate,
                    firstAirDate = it.firstAirDate, voteCount = it.voteCount
                )
            } else emptyList()
            totalPages = 1
        } else {
            val response = api.getHomeCatalog(
                definition.path, tmdbService.apiKey(), language, page,
                if (definition.path.startsWith("discover/")) definition.query + ("include_adult" to "false")
                else definition.query
            )
            check(response.isSuccessful) { "TMDB catalog HTTP " + response.code() }
            val body = checkNotNull(response.body()) { "Empty TMDB response" }
            results = body.results.orEmpty().filter { it.adult != true }
            totalPages = body.totalPages ?: page
        }
        val items = results.map { result ->
            async {
                val name = (result.title ?: result.name ?: result.originalTitle ?: result.originalName)
                    ?.takeIf { it.isNotBlank() } ?: return@async null
                // Keep the same canonical IMDb IDs as regular Stremio addons.
                val imdb = identityRequests.withPermit {
                    tmdbService.tmdbToImdb(result.id, type)
                } ?: return@async null
                val date = result.releaseDate ?: result.firstAirDate
                MetaPreview(
                    id = imdb, type = ContentType.fromString(type), rawType = type,
                    name = name,
                    poster = result.posterPath?.let { "https://image.tmdb.org/t/p/w500" + it },
                    posterShape = PosterShape.POSTER,
                    background = result.backdropPath?.let { "https://image.tmdb.org/t/p/w1280" + it },
                    logo = null, description = result.overview,
                    releaseInfo = date?.take(4), imdbRating = null, genres = emptyList(),
                    released = date, imdbId = imdb, voteCount = result.voteCount
                )
            }
        }.awaitAll().filterNotNull().distinctBy { it.id }

        CatalogRow(
            addonId = LampaNativeHome.ID, addonName = "Lampa / TMDB",
            addonBaseUrl = LampaNativeHome.BASE_URL,
            catalogId = catalogId, catalogName = catalogName,
            type = ContentType.fromString(type), rawType = type, items = items,
            hasMore = results.isNotEmpty() && page < totalPages.coerceAtMost(500),
            currentPage = page - 1, supportsSkip = personId == null,
            skipStep = LampaNativeHome.PAGE_SIZE, nextSkip = page * LampaNativeHome.PAGE_SIZE
        )
    }
}
