package com.nuvio.tv.core.tmdb

import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.TmdbCollectionMediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

/**
 * Lampa releasedFilter/releaseDate semantics. Null means an unknown result;
 * an empty string means the server confirmed that no home release is recorded.
 * Bound memory and network concurrency for Android TV.
 */
internal class TmdbHomeReleaseFilter(
    private val fetch: suspend (Int) -> String?,
    private val nowMillis: () -> Long = System::currentTimeMillis
) {
    private data class Entry(val date: String, val timestamp: Long)
    private val cache = LinkedHashMap<Int, Entry>(128, 0.75f, true)
    private val stripes = Array(32) { Mutex() }
    private val requests = Semaphore(4)

    private suspend fun homeDate(id: Int): String? =
        stripes[(id and Int.MAX_VALUE) % stripes.size].withLock {
            val cached = synchronized(cache) { cache[id] }
            // Even known release dates can be corrected by TMDB. Never retain them forever.
            if (cached != null && nowMillis() - cached.timestamp in 0L until 86_400_000L) {
                return@withLock cached.date
            }
            val date = try {
                requests.withPermit { withTimeoutOrNull(10_000L) { fetch(id) } }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }
            if (date != null) synchronized(cache) {
                cache[id] = Entry(date, nowMillis())
                if (cache.size > 2048) cache.remove(cache.keys.first())
            }
            date
        }

    suspend fun filter(
        items: List<MetaPreview>,
        mediaType: TmdbCollectionMediaType,
        today: LocalDate,
        alreadyHomeFiltered: Boolean
    ): List<MetaPreview> = coroutineScope {
        val border = today.minusDays(180)
        items.map { item ->
            async {
                val premiere = item.released?.take(10)?.let {
                    runCatching { LocalDate.parse(it) }.getOrNull()
                } ?: return@async null
                if (premiere.isAfter(today)) return@async null
                if (mediaType == TmdbCollectionMediaType.TV ||
                    alreadyHomeFiltered || !premiere.isAfter(border)) return@async item
                val id = item.id.removePrefix("tmdb:").toIntOrNull() ?: return@async item
                val home = homeDate(id)
                // Fail open on request errors, as in Lampa. No date is not a request error.
                if (home == null || (home.isNotEmpty() && home <= today.toString())) item else null
            }
        }.awaitAll().filterNotNull()
    }
}
