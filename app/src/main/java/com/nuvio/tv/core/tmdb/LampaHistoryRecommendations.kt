package com.nuvio.tv.core.tmdb

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbRecommendationResult
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.repository.WatchProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

internal data class HistorySeed(val id: String, val timestamp: Long)

/** Lampa recomend.js, adapted to the native history and TMDB models. */
internal object LampaRecommendationRules {
    fun canonicalTmdbId(id: String): Int? =
        id.trim().takeIf { it.startsWith("tmdb:") }
            ?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull()?.takeIf { it > 0 }

    fun imdbId(id: String): String? =
        id.trim().substringBefore(':').takeIf { it.matches(Regex("tt[0-9]+")) }

    fun seeds(history: List<HistorySeed>): List<HistorySeed> =
        history.sortedByDescending { it.timestamp }
            .distinctBy { it.id }

    /** Round-robin across seeds, so the latest title cannot monopolize the row. */
    fun select(
        results: List<List<TmdbRecommendationResult>>,
        seen: Set<Int>,
        today: LocalDate,
        limit: Int = 100
    ): List<TmdbRecommendationResult> {
        val accepted = linkedMapOf<Int, TmdbRecommendationResult>()
        val maxSize = results.maxOfOrNull { it.size } ?: 0
        for (index in 0 until maxSize) {
            for (list in results) {
                val item = list.getOrNull(index) ?: continue
                val date = item.releaseDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
                    ?: continue
                if (item.id <= 0 || item.id in seen || item.adult == true ||
                    (item.mediaType != null && item.mediaType != "movie") ||
                    date.year <= today.year - 20 || date.isAfter(today) ||
                    item.posterPath.isNullOrBlank() ||
                    (item.title.isNullOrBlank() && item.originalTitle.isNullOrBlank())) continue
                accepted.putIfAbsent(item.id, item)
                if (accepted.size >= limit) return accepted.values.toList()
            }
        }
        return accepted.values.toList()
    }
}

@Singleton
class LampaHistoryRecommendations @Inject constructor(
    private val watchProgressRepository: WatchProgressRepository,
    private val profileManager: ProfileManager,
    private val tmdbService: TmdbService,
    private val tmdbApi: TmdbApi
) {
    private data class CacheKey(val id: Int, val language: String)
    private data class Entry(val loadedAt: Long, val items: List<TmdbRecommendationResult>)
    // Only public per-title API responses are cached, never a profile's history or personalized list.
    private val cache = LinkedHashMap<CacheKey, Entry>(32, 0.75f, true)
    private val cacheLock = Mutex()
    private val stripes = Array(16) { Mutex() }

    private suspend fun recommendations(id: Int, language: String): List<TmdbRecommendationResult> {
        val key = CacheKey(id, language)
        return stripes[(key.hashCode() and Int.MAX_VALUE) % stripes.size].withLock {
            val now = System.currentTimeMillis()
            val cached = cacheLock.withLock { cache[key] }
            if (cached != null && now - cached.loadedAt in 0L until 86_400_000L) return@withLock cached.items
            val response = tmdbApi.getMovieRecommendations(id, BuildConfig.TMDB_API_KEY, language, 1)
            val items = response.body()?.takeIf { response.isSuccessful }?.results ?: return@withLock emptyList()
            cacheLock.withLock {
                cache[key] = Entry(now, items)
                while (cache.size > 128) cache.remove(cache.keys.first())
            }
            items
        }
    }

    suspend fun load(language: String, onlyHomeReleased: Boolean): List<MetaPreview> = withContext(Dispatchers.IO) {
        val profile = profileManager.activeProfileId.value
        if (!profileManager.activeProfileReady.value || BuildConfig.TMDB_API_KEY.isBlank()) return@withContext emptyList()
        val result = withTimeoutOrNull(12_000L) {
            val history = combine(watchProgressRepository.allProgress, watchProgressRepository.watchedItems) { progress, watched ->
                val movies = progress.filter { ContentType.fromString(it.contentType) == ContentType.MOVIE &&
                    (it.position > 0L || it.progressPercentage > 0f) }
                    .map { HistorySeed(it.contentId, it.lastWatched) }
                val completed = watched.filter { ContentType.fromString(it.contentType) == ContentType.MOVIE }
                    .map { HistorySeed(it.contentId, it.watchedAt) }
                LampaRecommendationRules.seeds(movies + completed)
            }.first()
            if (profileManager.activeProfileId.value != profile) return@withTimeoutOrNull emptyList()
            val seen = history.mapNotNull { LampaRecommendationRules.canonicalTmdbId(it.id) }.toMutableSet()
            // Bound IMDb ID conversions; native TMDB history is all excluded without network work.
            val resolved = mutableMapOf<String, Int>()
            for (batch in history.mapNotNull { LampaRecommendationRules.imdbId(it.id) }.distinct().take(24).chunked(4)) {
                val mapped = coroutineScope { batch.map { imdb -> async {
                    imdb to safe { tmdbService.imdbToTmdb(imdb, "movie") }
                } }.awaitAll() }
                mapped.forEach { (imdb, id) -> if (id != null && id > 0) { resolved[imdb] = id; seen.add(id) } }
            }
            val seeds = history.mapNotNull { LampaRecommendationRules.canonicalTmdbId(it.id)
                ?: LampaRecommendationRules.imdbId(it.id)?.let(resolved::get) }.distinct().take(5)
            val lists = coroutineScope { seeds.map { id -> async {
                safe { recommendations(id, language) }.orEmpty()
            } }.awaitAll() }
            val today = LocalDate.now()
            val items = LampaRecommendationRules.select(lists, seen, today).map { item ->
                MetaPreview(id = "tmdb:${item.id}", type = ContentType.MOVIE,
                    name = item.title?.takeIf { it.isNotBlank() } ?: item.originalTitle.orEmpty(),
                    poster = image(item.posterPath, "w500"), posterShape = PosterShape.POSTER,
                    background = image(item.backdropPath, "w1280"), logo = null,
                    description = item.overview, releaseInfo = item.releaseDate?.take(4),
                    released = item.releaseDate, imdbRating = null, tmdbRating = item.voteAverage?.toFloat(),
                    genres = TmdbPreviewGenres.labels(item.genreIds, com.nuvio.tv.domain.model.TmdbCollectionMediaType.MOVIE),
                    voteCount = item.voteCount)
            }
            if (onlyHomeReleased) homeReleaseFilter.filter(items, com.nuvio.tv.domain.model.TmdbCollectionMediaType.MOVIE,
                today, false) else items
        }.orEmpty()
        if (profileManager.activeProfileId.value == profile) result else emptyList()
    }

    private val homeReleaseFilter = TmdbHomeReleaseFilter(fetch = { id ->
        val response = tmdbApi.getMovieReleaseDates(id, BuildConfig.TMDB_API_KEY)
        val countries = response.body()?.results?.takeIf { response.isSuccessful }
        countries?.flatMap { it.releaseDates.orEmpty() }
            ?.filter { (it.type ?: 0) >= 4 }
            ?.mapNotNull { it.releaseDate?.take(10)?.let { date ->
                runCatching { LocalDate.parse(date).toString() }.getOrNull()
            } }?.minOrNull().let { date -> if (countries == null) null else date.orEmpty() }
    })

    private fun image(path: String?, size: String): String? =
        path?.takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/$size$it" }

    private suspend fun <T> safe(block: suspend () -> T): T? = try { block() }
        catch (ce: CancellationException) { throw ce }
        catch (_: Exception) { null }
}
