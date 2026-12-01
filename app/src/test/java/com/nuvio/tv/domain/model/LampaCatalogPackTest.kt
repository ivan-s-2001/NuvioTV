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
    fun `all Lampa keyword IDs and upgrade folder IDs are preserved`() {
        val folders = LampaCatalogPack.keywordFolders()
        val sources = folders.flatMap { it.sources }.map { it as TmdbCollectionSource }
        val common = listOf("9882", "10349", "12377", "10873", "9748", "703", "14544",
            "3133", "9951", "6149", "5484", "470", "10617")
        assertEquals(listOf("9663", "9717") + common,
            sources.filter { it.mediaType == TmdbCollectionMediaType.MOVIE }.map { it.filters.withKeywords })
        assertEquals(common, sources.filter { it.mediaType == TmdbCollectionMediaType.TV }.map { it.filters.withKeywords })
        assertEquals(6, folders.size)
        assertTrue(folders.all { it.sources.size <= 5 })
        assertTrue(LampaCatalogPack.isCurrent(listOf(pack)))
        assertFalse(LampaCatalogPack.isCurrent(listOf(pack.copy(folders = pack.folders - folders.last()))))
    }

    @Test
    fun `actor folders are persisted as dynamic recipes rather than hardcoded people`() {
        val folders = LampaCatalogPack.actorFolders()
        assertEquals(2, folders.size)
        val sources = folders.map { it.sources.single() as TmdbCollectionSource }
        assertEquals(listOf(TmdbCollectionMediaType.MOVIE, TmdbCollectionMediaType.TV),
            sources.map { it.mediaType })
        assertTrue(sources.all { it.tmdbId == null && it.filters.catalogFeed == TmdbCatalogFeed.POPULAR_ACTORS })
        assertTrue(LampaCatalogPack.UPDATE_FOLDER_IDS.containsAll(folders.map { it.id }))
        assertFalse(LampaCatalogPack.isCurrent(listOf(pack.copy(folders = pack.folders - folders.last()))))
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
