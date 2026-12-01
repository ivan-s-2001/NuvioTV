package com.nuvio.tv.domain.model

import org.junit.Assert.*
import org.junit.Test

class NativeLampaHomeCatalogsTest {
    private val pack = listOf(LampaCatalogPack.create())

    @Test
    fun `main feed order and IDs stay stable across home release preference`() {
        val original = NativeLampaHomeCatalogs.descriptor(pack)!!
        val filtered = NativeLampaHomeCatalogs.descriptor(pack, TmdbSettings(onlyHomeReleasedCatalogs = true))!!
        assertEquals(original.catalogs, filtered.catalogs)
        assertNotEquals(original.configVersion, filtered.configVersion)
        val feeds = original.catalogs.take(8).map {
            NativeLampaHomeCatalogs.source(it.id, it.apiType, false)!!.filters.catalogFeed
        }
        assertEquals(listOf(TmdbCatalogFeed.NOW_PLAYING, TmdbCatalogFeed.TRENDING_DAY,
            TmdbCatalogFeed.TRENDING_WEEK, TmdbCatalogFeed.UPCOMING, TmdbCatalogFeed.POPULAR,
            TmdbCatalogFeed.TRENDING_WEEK, TmdbCatalogFeed.TOP_RATED, TmdbCatalogFeed.TOP_RATED), feeds)
        val first = original.catalogs.first()
        assertEquals(TmdbCatalogFeed.HOME_RELEASES,
            NativeLampaHomeCatalogs.source(first.id, first.apiType, true)!!.filters.catalogFeed)
        assertNull(NativeLampaHomeCatalogs.source(first.id, "series", true))
        assertEquals(42, original.catalogs.map { it.id }.distinct().size)
    }

    @Test
    fun `main tail includes all original genre and movie keyword recipes with stable identities`() {
        val descriptor = NativeLampaHomeCatalogs.descriptor(pack)!!
        val tail = descriptor.catalogs.drop(8)
        val sources = tail.map { NativeLampaHomeCatalogs.source(it.id, it.apiType, false)!! }
        assertEquals(34, tail.size)
        assertEquals(setOf("28", "12", "16", "35", "80", "99", "18", "10751", "14", "36", "27", "10402", "9648", "10749", "878", "10770", "53", "10752", "37"),
            sources.mapNotNull { it.filters.withGenres }.toSet())
        assertEquals(setOf("9663", "9717", "9882", "10349", "12377", "10873", "9748", "703",
            "14544", "3133", "9951", "6149", "5484", "470", "10617"),
            sources.mapNotNull { it.filters.withKeywords }.toSet())
        assertTrue(sources.all { it.mediaType == TmdbCollectionMediaType.MOVIE &&
            it.filters.withOriginalLanguage == null })
        assertEquals(descriptor.catalogs, NativeLampaHomeCatalogs.descriptor(pack)!!.catalogs)
    }

    @Test
    fun `native feed exists only after pack activation and never exposes stream or metadata resources`() {
        assertNull(NativeLampaHomeCatalogs.descriptor(emptyList()))
        val addon = NativeLampaHomeCatalogs.descriptor(pack)!!
        assertEquals(listOf("catalog"), addon.resources.map { it.name })
        assertEquals(listOf(addon), NativeLampaHomeCatalogs.appendTo(listOf(addon), pack))
        assertTrue(NativeLampaHomeCatalogs.appendTo(listOf(addon), emptyList()).isEmpty())
    }
}
