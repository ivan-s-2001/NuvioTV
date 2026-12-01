package com.nuvio.tv.core.tmdb

import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.TmdbCollectionMediaType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TmdbHomeReleaseFilterTest {
    @Test
    fun `confirmed future home date can be corrected after cache expiry`() = runTest {
        var clock = 0L
        var date = "2026-12-10"
        val filter = TmdbHomeReleaseFilter(fetch = { date }, nowMillis = { clock })
        val input = listOf(item(9, "2026-11-01"))
        assertEquals(emptyList<MetaPreview>(), filter.filter(input, TmdbCollectionMediaType.MOVIE, today, false))
        date = "2026-11-25"
        clock += 86_400_001L
        assertEquals(input, filter.filter(input, TmdbCollectionMediaType.MOVIE, today, false))
    }

    private val today = LocalDate.of(2026, 12, 1)
    private fun item(id: Int, date: String?) = MetaPreview(
        id = "tmdb:$id", type = ContentType.MOVIE, name = "Movie $id",
        poster = null, posterShape = PosterShape.POSTER, background = null,
        logo = null, description = null, releaseInfo = date?.take(4),
        imdbRating = null, genres = emptyList(), released = date
    )

    @Test
    fun `recent movie home dates preserve donor fail open behavior and order`() = runTest {
        val calls = mutableListOf<Int>()
        val filter = TmdbHomeReleaseFilter(fetch = { id ->
            calls.add(id)
            when (id) {
                1 -> "2026-11-25"
                2 -> ""
                3 -> "2026-12-05"
                else -> null
            }
        })
        val input = listOf(item(1, "2026-11-01"), item(2, "2026-11-01"),
            item(3, "2026-11-01"), item(4, "2026-11-01"),
            item(5, "2025-01-01"), item(6, "2026-12-10"), item(7, null))
        assertEquals(listOf("tmdb:1", "tmdb:4", "tmdb:5"),
            filter.filter(input, TmdbCollectionMediaType.MOVIE, today, false).map { it.id })
        assertEquals(setOf(1, 2, 3, 4), calls.toSet())
        calls.clear()
        filter.filter(input, TmdbCollectionMediaType.MOVIE, today, false)
        assertEquals(listOf(4), calls)
    }

    @Test
    fun `tv and prefiltered home feeds do not perform per title lookup`() = runTest {
        var lookups = 0
        val filter = TmdbHomeReleaseFilter(fetch = { lookups++; null })
        val input = listOf(item(1, "2026-11-01"), item(2, "2026-12-02"))
        assertEquals(listOf("tmdb:1"), filter.filter(input, TmdbCollectionMediaType.TV, today, false).map { it.id })
        assertEquals(listOf("tmdb:1"), filter.filter(input, TmdbCollectionMediaType.MOVIE, today, true).map { it.id })
        assertEquals(0, lookups)
    }
}
