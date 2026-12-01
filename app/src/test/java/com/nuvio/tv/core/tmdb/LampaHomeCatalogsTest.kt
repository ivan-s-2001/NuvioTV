package com.nuvio.tv.core.tmdb

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LampaHomeCatalogsTest {
    private fun date(): Calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(2026, Calendar.DECEMBER, 2)
    }

    @Test
    fun mainRetainsLampaEndpointOrder() {
        assertEquals(
            listOf("movie/now_playing", "trending/movie/day", "trending/movie/week",
                "movie/upcoming", "movie/popular", "trending/tv/week",
                "movie/top_rated", "tv/top_rated"),
            LampaHomeCatalogs.main(today = date()).map { it.path }
        )
    }

    @Test
    fun digitalReleaseWindowIsNinetyDaysAndDoesNotMutateInput() {
        val today = date()
        val before = today.timeInMillis
        val row = LampaHomeCatalogs.main(onlyReleased = true, today = today).first()
        assertEquals("discover/movie", row.path)
        assertEquals("4|5|6", row.query["with_release_type"])
        assertEquals("2026-09-03", row.query["release_date.gte"])
        assertEquals("2026-12-02", row.query["release_date.lte"])
        assertEquals(before, today.timeInMillis)
    }

    @Test
    fun timeRowsUseCorrectDateKeysForBothMediaTypes() {
        val rows = LampaHomeCatalogs.timeRows(date()).associateBy { it.id }
        assertEquals("2025", rows.getValue("last-year-movie").query["primary_release_year"])
        assertEquals("2025", rows.getValue("last-year-series").query["first_air_date_year"])
        assertEquals("2019-01-01", rows.getValue("rewatch-movie").query["primary_release_date.gte"])
        assertEquals("2024-12-31", rows.getValue("rewatch-series").query["first_air_date.lte"])
        assertEquals("8", rows.getValue("high-rated-series").query["vote_average.gte"])
        assertEquals("9", rows.getValue("high-rated-series").query["vote_average.lte"])
        assertFalse(rows.getValue("rewatch-series").query.containsKey("primary_release_date.gte"))
    }

    @Test
    fun rowIdentitiesAreUniqueAndMediaSpecific() {
        val rows = LampaHomeCatalogs.main(today = date()) +
            LampaHomeCatalogs.timeRows(date()) + LampaHomeCatalogs.thematicRows()
        assertEquals(rows.size, rows.map { it.id }.toSet().size)
        assertTrue(rows.filter { it.mediaType == "series" }.all { it.path.contains("/tv") || it.path.startsWith("tv/") })
        assertEquals("discover/tv", LampaHomeCatalogs.keyword("series", 9882, "Space").path)
        assertEquals("28", LampaHomeCatalogs.genre("movie", 28, "Action").query["with_genres"])
    }
}
