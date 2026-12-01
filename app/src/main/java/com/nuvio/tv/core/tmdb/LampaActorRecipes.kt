package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbPersonCreditCast
import com.nuvio.tv.data.remote.api.TmdbPopularPerson
import com.nuvio.tv.domain.model.TmdbCollectionMediaType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Rules ported from Lampa api.js partPersons and tmdb.js person/only_credits. */
internal object LampaActorRecipes {
    fun candidates(people: List<TmdbPopularPerson>): List<TmdbPopularPerson> = people
        .sortedBy { it.popularity ?: 0.0 }
        .filter { it.knownForDepartment.equals("acting", ignoreCase = true) &&
            !it.knownFor.isNullOrEmpty() && !it.name.isNullOrBlank() && it.adult != true }
        .distinctBy { it.id }
        .take(10)

    fun credits(
        cast: List<TmdbPersonCreditCast>,
        mediaType: TmdbCollectionMediaType
    ): List<TmdbPersonCreditCast> = cast
        .filter { it.mediaType == mediaType.value &&
            !it.backdropPath.isNullOrBlank() && (it.voteCount ?: 0) > 20 &&
            it.adult != true && it.softcore != true &&
            (mediaType != TmdbCollectionMediaType.TV ||
                it.genreIds.orEmpty().none { genre -> genre == 10767 || genre == 10763 }) }
        .distinctBy { it.id }
        .sortedByDescending { it.releaseDate ?: it.firstAirDate.orEmpty() }
        .takeIf { it.size > 5 }.orEmpty()
        .take(20)

    /**
     * Native batch adaptation of partNext: consume each candidate once, skip empty
     * results, continue through the remaining batches rather than leaving holes.
     * Results retain their scheduled order. Cancellation propagates to all children.
     */
    suspend fun <T, R : Any> loadBatches(
        candidates: List<T>,
        batchSize: Int = 6,
        load: suspend (T) -> R?
    ): List<R> = coroutineScope {
        require(batchSize > 0)
        val rows = mutableListOf<R>()
        for (batch in candidates.chunked(batchSize)) {
            rows += batch.map { candidate -> async { load(candidate) } }.awaitAll().filterNotNull()
        }
        rows
    }
}
