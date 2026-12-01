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
        val feeds = original.catalogs.map {
            NativeLampaHomeCatalogs.source(it.id, it.apiType, false)!!.filters.catalogFeed
        }
        assertEquals(listOf(TmdbCatalogFeed.NOW_PLAYING, TmdbCatalogFeed.TRENDING_DAY,
            TmdbCatalogFeed.TRENDING_WEEK, TmdbCatalogFeed.UPCOMING, TmdbCatalogFeed.POPULAR,
            TmdbCatalogFeed.TRENDING_WEEK, TmdbCatalogFeed.TOP_RATED, TmdbCatalogFeed.TOP_RATED), feeds)
        val first = original.catalogs.first()
        assertEquals(TmdbCatalogFeed.HOME_RELEASES,
            NativeLampaHomeCatalogs.source(first.id, first.apiType, true)!!.filters.catalogFeed)
        assertNull(NativeLampaHomeCatalogs.source(first.id, "series", true))
        assertEquals(8, original.catalogs.map { it.id }.distinct().size)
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
