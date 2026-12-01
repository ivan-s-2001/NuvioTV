package com.nuvio.tv.domain.model

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class NativeDiscoverFiltersTest {
    @Test
    fun `global browse exposes two technical endpoints and five user content types`() {
        assertEquals(setOf("movie-all", "tv-all"),
            NativeLampaHomeCatalogs.unifiedDiscoverDescriptor().catalogs.map { it.id }.toSet())
        for (kind in NativeDiscoverKind.entries) {
            val id = if (kind.media == TmdbCollectionMediaType.TV) "tv-all" else "movie-all"
            val source = NativeLampaHomeCatalogs.source(id, kind.apiType, false, kind = kind)!!
            when (kind) {
                NativeDiscoverKind.MOVIES, NativeDiscoverKind.SERIES ->
                    assertEquals("16", source.filters.withoutGenres)
                NativeDiscoverKind.ANIMATED_MOVIES, NativeDiscoverKind.ANIMATED_SERIES ->
                    assertEquals("16", source.filters.withGenres)
                NativeDiscoverKind.ANIME -> {
                    assertEquals("16", source.filters.withGenres)
                    assertEquals("ja", source.filters.withOriginalLanguage)
                }
            }
        }
        val source = NativeLampaHomeCatalogs.source("tv-all", "series", false,
            filters = NativeDiscoverFilters(network = "213", genres = setOf("18")),
            kind = NativeDiscoverKind.SERIES)!!
        assertEquals("213", source.filters.withNetworks)
        assertEquals("18", source.filters.withGenres)
        assertEquals("16", source.filters.withoutGenres)
    }

    @Test
    fun `filters preserve network and sort and use donor AND genre OR language syntax`() {
        val selected = NativeDiscoverFilters(genres = setOf("18","80"), languages = setOf("en","zh|cn"),
            year = NativeDiscoverOptions.years().first(), rating = "6-8", country = "US")
        val source = NativeLampaHomeCatalogs.source("tv-network-213-new", "series", false,
            filters = NativeDiscoverFilters.fromArgs(selected.toArgs()))!!
        assertEquals("213", source.filters.withNetworks)
        assertEquals("first_air_date.desc", source.sortBy)
        assertEquals("18,80", source.filters.withGenres)
        assertEquals("cn|en|zh", source.filters.withOriginalLanguage)
        assertEquals(LocalDate.now().year, source.filters.year)
        assertEquals(6.0, source.filters.voteAverageGte!!, 0.0)
        assertEquals(8.0, source.filters.voteAverageLte!!, 0.0)
        assertEquals("US", source.filters.withOriginCountry)
        assertEquals(selected, NativeDiscoverFilters.fromArgs(selected.toArgs()))
    }

    @Test
    fun `ranges follow the current year and preserve keyword constraints`() {
        val year = NativeDiscoverOptions.years().first { ":" in it }
        val s = NativeLampaHomeCatalogs.source("movie-keyword-9882", "movie", false,
            filters = NativeDiscoverFilters(year = year))!!
        assertEquals("9882", s.filters.withKeywords)
        assertEquals(year.substringBefore(":") + "-01-01", s.filters.releaseDateGte)
        assertEquals(year.substringAfter(":") + "-12-31", s.filters.releaseDateLte)
        assertEquals(74, NativeDiscoverOptions.languages.size)
        assertNull(NativeLampaHomeCatalogs.source("tv-all", "series", false,
            filters = NativeDiscoverFilters(genres = setOf("28"))))
        assertNull(NativeLampaHomeCatalogs.source("movie-trending_day", "movie", false,
            filters = NativeDiscoverFilters(rating = "8")))
    }
}
