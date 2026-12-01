package com.nuvio.tv.domain.model

import org.junit.Assert.*
import org.junit.Test

class NativeLampaHomeCatalogsTest {
    @Test
    fun `main feed order and IDs stay stable across home release preference`() {
        val original = NativeLampaHomeCatalogs.descriptor()
        val filtered = NativeLampaHomeCatalogs.descriptor(TmdbSettings(onlyHomeReleasedCatalogs = true))
        assertEquals(original.catalogs, filtered.catalogs)
        assertNotEquals(original.configVersion, filtered.configVersion)
        val feeds = original.catalogs.filterNot { it.id == NativeLampaHomeCatalogs.RECOMMENDATIONS_ID }.take(8).map {
            NativeLampaHomeCatalogs.source(it.id, it.apiType, false)!!.filters.catalogFeed
        }
        assertEquals(listOf(TmdbCatalogFeed.NOW_PLAYING, TmdbCatalogFeed.TRENDING_DAY,
            TmdbCatalogFeed.TRENDING_WEEK, TmdbCatalogFeed.UPCOMING, TmdbCatalogFeed.POPULAR,
            TmdbCatalogFeed.TRENDING_WEEK, TmdbCatalogFeed.TOP_RATED, TmdbCatalogFeed.TOP_RATED), feeds)
        val first = original.catalogs.first()
        assertEquals(TmdbCatalogFeed.HOME_RELEASES,
            NativeLampaHomeCatalogs.source(first.id, first.apiType, true)!!.filters.catalogFeed)
        assertNull(NativeLampaHomeCatalogs.source(first.id, "series", true))
        assertEquals(43, original.catalogs.map { it.id }.distinct().size)
    }

    @Test
    fun `main tail includes all original genre and movie keyword recipes with stable identities`() {
        val descriptor = NativeLampaHomeCatalogs.descriptor()
        val tail = descriptor.catalogs.filterNot { it.id == NativeLampaHomeCatalogs.RECOMMENDATIONS_ID }.drop(8)
        val sources = tail.map { NativeLampaHomeCatalogs.source(it.id, it.apiType, false)!! }
        assertEquals(34, tail.size)
        assertEquals(setOf("28", "12", "16", "35", "80", "99", "18", "10751", "14", "36", "27", "10402", "9648", "10749", "878", "10770", "53", "10752", "37"),
            sources.mapNotNull { it.filters.withGenres }.toSet())
        assertEquals(setOf("9663", "9717", "9882", "10349", "12377", "10873", "9748", "703",
            "14544", "3133", "9951", "6149", "5484", "470", "10617"),
            sources.mapNotNull { it.filters.withKeywords }.toSet())
        assertTrue(sources.all { it.mediaType == TmdbCollectionMediaType.MOVIE &&
            it.filters.withOriginalLanguage == null })
        assertEquals(descriptor.catalogs, NativeLampaHomeCatalogs.descriptor().catalogs)
    }

    @Test
    fun `discover uses original platform IDs and genre mapping without adding home rows`() {
        val catalogs = NativeLampaHomeCatalogs.discoverDescriptor().catalogs
        assertEquals(101, catalogs.size)
        assertEquals(catalogs.size, catalogs.map { it.id }.distinct().size)
        val genreCatalogs = catalogs.filter { "-genre-" in it.id }
        assertEquals(35, genreCatalogs.size)
        assertEquals(16, genreCatalogs.count { it.id.startsWith("tv-") })
        genreCatalogs.forEach { catalog ->
            val recipe = NativeLampaHomeCatalogs.source(catalog.id, catalog.apiType, false)!!
            assertEquals(catalog.id.substringAfter("-genre-"), recipe.filters.withGenres)
        }
        assertNull(NativeLampaHomeCatalogs.source("tv-genre-18", "movie", false))
        val network = catalogs.filter { "-network-" in it.id }
        assertEquals(28, network.size)
        assertEquals(setOf("3871", "3827", "3923", "5806", "4085", "2452", "2493", "2581", "213", "49", "2739", "2552", "1024", "13"),
            network.map { NativeLampaHomeCatalogs.source(it.id, it.apiType, false)!!.filters.withNetworks }.toSet())
        val tv = catalogs.single { it.id == "tv-all" }
        val movie = catalogs.single { it.id == "movie-all" }
        assertEquals(16, tv.extra.single { it.name == "genre" }.options!!.size)
        assertEquals(19, movie.extra.single { it.name == "genre" }.options!!.size)
        val selected = NativeLampaHomeCatalogs.source("tv-network-213-new", "series", false, "Драма")!!
        assertEquals("213", selected.filters.withNetworks)
        assertEquals("18", selected.filters.withGenres)
        assertEquals("first_air_date.desc", selected.sortBy)
        assertNull(NativeLampaHomeCatalogs.source("movie-trending_day", "movie", false, "Драма"))
        assertNull(NativeLampaHomeCatalogs.source("movie-all", "movie", false, "invalid"))
        assertEquals(43, NativeLampaHomeCatalogs.descriptor().catalogs.size)
    }

    @Test
    fun `native feeds are available to a fresh profile without collections or installed addons`() {
        val addon = NativeLampaHomeCatalogs.descriptor()
        assertEquals(43, addon.catalogs.size)
        assertEquals(listOf("catalog"), addon.resources.map { it.name })
        assertEquals(listOf(addon), NativeLampaHomeCatalogs.appendTo(emptyList()))
        assertEquals(listOf(addon), NativeLampaHomeCatalogs.appendTo(listOf(addon)))
    }
    @Test
    fun `rotation preserves pinned rows and catalog identities`() {
        val settings = TmdbSettings()
        val original = NativeLampaHomeCatalogs.descriptor(settings).catalogs
        val first = NativeLampaHomeCatalogs.rotatedCatalogs(settings, 1)
        val second = NativeLampaHomeCatalogs.rotatedCatalogs(settings, 2)
        assertEquals(original.take(9), first.take(9))
        assertEquals(original.take(9), second.take(9))
        assertEquals(original.toSet(), first.toSet())
        assertEquals(original.toSet(), second.toSet())
        assertEquals(original.size, first.size)
        assertEquals(first, NativeLampaHomeCatalogs.rotatedCatalogs(settings, 1))
        assertNotEquals(first.drop(9), second.drop(9))
    }
}
