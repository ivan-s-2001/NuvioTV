package com.nuvio.tv.core.tmdb

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.remote.api.TmdbApi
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

    fun rows() = LampaHomeCatalogs.main() +
        LampaHomeCatalogs.main(onlyReleased = true).first().copy(
            id = "digital-releases", title = "Digital releases"
        ) + LampaHomeCatalogs.thematicRows()

    fun addon(): Addon? {
        if (BuildConfig.TMDB_API_KEY.isBlank()) return null
        return Addon(
            id = ID, name = "Lampa / TMDB", version = "1.0",
            description = null, logo = null, baseUrl = BASE_URL,
            catalogs = rows().map { row ->
                CatalogDescriptor(
                    type = ContentType.fromString(row.mediaType),
                    rawType = row.mediaType, id = row.id, name = title(row),
                    extra = listOf(CatalogExtra(name = "skip")),
                    pageSize = PAGE_SIZE, showInHome = true,
                    hasExplicitShowInHome = true, extraSupported = listOf("skip")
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

    fun withCatalogs(addons: List<Addon>): List<Addon> =
        listOfNotNull(addon()) + addons.filterNot { it.id == ID }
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
        val response = api.getHomeCatalog(
            definition.path, tmdbService.apiKey(),
            settings.settings.value.language.ifBlank { "en" }, page, definition.query
        )
        check(response.isSuccessful) { "TMDB catalog HTTP " + response.code() }
        val body = checkNotNull(response.body()) { "Empty TMDB response" }
        val results = body.results.orEmpty()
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
            hasMore = results.isNotEmpty() && page < (body.totalPages ?: page).coerceAtMost(500),
            currentPage = page - 1, supportsSkip = true,
            skipStep = LampaNativeHome.PAGE_SIZE, nextSkip = page * LampaNativeHome.PAGE_SIZE
        )
    }
}
