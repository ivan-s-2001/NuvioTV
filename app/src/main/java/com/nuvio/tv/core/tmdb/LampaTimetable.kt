package com.nuvio.tv.core.tmdb

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbEpisode
import com.nuvio.tv.data.remote.api.TmdbSeasonSummary
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** Port of timetable.js parse(), filter() and getNextEpisode(). */
internal object LampaTimetableRules {
    fun latestSeason(seasons: List<TmdbSeasonSummary>): Int? =
        seasons.mapNotNull { it.seasonNumber }.filter { it > 0 }.maxOrNull()

    fun nextEpisode(episodes: List<TmdbEpisode>, today: LocalDate): TmdbEpisode? =
        episodes.mapNotNull { episode ->
            val date = episode.airDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: return@mapNotNull null
            // Match Nuvio's date-only release rule: today is already aired.
            if (!date.isAfter(today) || date.year > today.year + 1 ||
                (episode.episodeNumber ?: 0) <= 0) null else date to episode
        }.minWithOrNull(compareBy<Pair<LocalDate, TmdbEpisode>> { it.first }
            .thenBy { it.second.episodeNumber ?: Int.MAX_VALUE })?.second
}

internal data class LampaSeasonTimetable(val season: Int, val episodes: List<TmdbEpisode>)

/** Cache public metadata, never a user's library or schedule. */
internal class LampaTimetableApi(private val api: TmdbApi) {
    private data class Key(val id: Int, val language: String)
    private data class Entry(val loadedAt: Long, val data: LampaSeasonTimetable)
    private val cache = LinkedHashMap<Key, Entry>(32, 0.75f, true)
    private val cacheLock = Mutex()
    private val stripes = Array(16) { Mutex() }

    suspend fun load(id: Int, language: String): LampaSeasonTimetable? {
        if (id <= 0 || BuildConfig.TMDB_API_KEY.isBlank()) return null
        val key = Key(id, language)
        return stripes[(key.hashCode() and Int.MAX_VALUE) % stripes.size].withLock {
            val now = System.currentTimeMillis()
            val cached = cacheLock.withLock { cache[key] }
            if (cached != null && now - cached.loadedAt in 0L until 259_200_000L) return@withLock cached.data
            val show = api.getTvDetails(id, BuildConfig.TMDB_API_KEY, language)
            val details = show.body()?.takeIf { show.isSuccessful } ?: return@withLock null
            val season = LampaTimetableRules.latestSeason(details.seasons.orEmpty()) ?: return@withLock null
            val response = api.getTvSeasonDetails(id, season, BuildConfig.TMDB_API_KEY, language)
            val episodes = response.body()?.takeIf { response.isSuccessful }?.episodes ?: return@withLock null
            val data = LampaSeasonTimetable(season, episodes)
            cacheLock.withLock {
                cache[key] = Entry(now, data)
                while (cache.size > 128) cache.remove(cache.keys.first())
            }
            data
        }
    }
}
