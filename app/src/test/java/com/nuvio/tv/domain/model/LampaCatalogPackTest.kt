package com.nuvio.tv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LampaCatalogPackTest {
    private val pack = LampaCatalogPack.create()

    @Test
    fun `pack is deterministic and includes international content without language restrictions`() {
        assertEquals(pack, LampaCatalogPack.create())
        assertEquals(pack.folders.size, pack.folders.map { it.id }.distinct().size)
        assertFalse(pack.pinToTop)
        assertFalse(pack.showAllTab)
        for (key in listOf("movies", "series", "animation", "documentary")) {
            assertTrue(pack.folders.single { it.id == "${pack.id}-$key" }.sources
                .map { it as TmdbCollectionSource }.all { it.filters.withOriginalLanguage == null })
        }
    }

    @Test
    fun `Podborki network IDs use the network namespace and New Category sorts`() {
        val expected = mapOf(
            "netflix" to "213", "hbo" to "49", "disney" to "2739", "apple" to "2552",
            "prime" to "1024", "kinopoisk" to "3827", "okko" to "3871", "ivi" to "3923",
            "wink" to "5806", "kion" to "4085", "premier" to "2452", "start" to "2493",
            "amediateka" to "2581", "nickelodeon" to "13"
        )
        expected.forEach { (key, id) ->
            val sources = pack.folders.single { it.id == "${pack.id}-$key" }.sources.map { it as TmdbCollectionSource }
            assertEquals(listOf("popularity.desc", "first_air_date.desc"), sources.map { it.sortBy })
            assertTrue(sources.all {
                it.mediaType == TmdbCollectionMediaType.TV &&
                it.filters.withNetworks == id &&
                it.filters.withCompanies == null &&
                it.filters.withWatchProviders == null
            })
        }
    }

    @Test
    fun `core date ranges and Likhtar thresholds are preserved`() {
        for (start in listOf(2000, 2010, 2015)) {
            val sources = pack.folders.single { it.id == "${pack.id}-era-$start" }.sources.map { it as TmdbCollectionSource }
            assertTrue(sources.all { it.filters.releaseDateGte == "$start-01-01" && it.filters.releaseDateLte == "${start + 5}-12-31" })
            assertEquals(listOf(null, "35", null, "35"), sources.map { it.filters.withGenres })
        }
        val netflix = pack.folders.single { it.id == "${pack.id}-netflix-genres" }.sources.first() as TmdbCollectionSource
        assertEquals("10765", netflix.filters.withGenres)
        assertEquals(200, netflix.filters.voteCountGte)
        assertEquals("vote_average.desc", netflix.sortBy)
        val hbo = pack.folders.single { it.id == "${pack.id}-hbo-genres" }.sources.first() as TmdbCollectionSource
        assertEquals(500, hbo.filters.voteCountGte)
        assertEquals(8.0, hbo.filters.voteAverageGte)
    }
}
