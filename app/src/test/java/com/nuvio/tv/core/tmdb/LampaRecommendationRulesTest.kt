package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbRecommendationResult
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LampaRecommendationRulesTest {
    private val today = LocalDate.of(2026, 12, 1)
    private fun movie(id: Int, year: Int = 2020) = TmdbRecommendationResult(id = id,
        title = "Movie $id", releaseDate = "$year-01-01", mediaType = "movie", posterPath = "/test.jpg")

    @Test
    fun `recommendations omit seen duplicates future and donor age cutoff`() {
        val items = LampaRecommendationRules.select(listOf(
            listOf(movie(1), movie(2), movie(3, 2006), movie(4, 2027), movie(5)),
            listOf(movie(6), movie(2), movie(7).copy(adult = true), movie(8).copy(mediaType = "tv"))
        ), setOf(1), today)
        assertEquals(listOf(6, 2, 5), items.map { it.id })
    }

    @Test
    fun `history resolves only explicit TMDB and IMDb identifiers`() {
        assertEquals(42, LampaRecommendationRules.canonicalTmdbId("tmdb:42"))
        assertNull(LampaRecommendationRules.canonicalTmdbId("server:42"))
        assertEquals("tt1234567", LampaRecommendationRules.imdbId("tt1234567"))
        assertNull(LampaRecommendationRules.imdbId("1234"))
        assertEquals(listOf(HistorySeed("a", 9), HistorySeed("b", 2)),
            LampaRecommendationRules.seeds(listOf(HistorySeed("a", 1), HistorySeed("b", 2), HistorySeed("a", 9))))
    }
}
