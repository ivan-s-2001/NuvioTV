package com.nuvio.tv.data.repository

import android.content.Context
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.tmdb.TmdbCollectionSourceResolver
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.domain.model.*
import io.mockk.every
import io.mockk.mockk
import io.mockk.coVerify
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class NativeLampaHomeRepositoryTest {
    @Test
    fun `native pagination uses TMDB pages and never calls the addon API`() = runTest {
        val provider = NativeLampaHomeCatalogs
        val api = mockk<AddonApi>()
        val settings = mockk<TmdbSettingsDataStore> {
            every { this@mockk.settings } returns MutableStateFlow(TmdbSettings(onlyHomeReleasedCatalogs = true))
        }
        val preferences = mockk<LayoutPreferenceDataStore> {
            every { customPosterUrlPattern } returns flowOf("")
            every { customPosterEnabledScreens } returns flowOf(emptySet())
        }
        val source = provider.source("movie-now_playing", "movie", true)!!
        val resolver = mockk<TmdbCollectionSourceResolver>()
        every { resolver.resolve(source, 2, true) } returns flowOf(NetworkResult.Success(
            CatalogRow(addonId = "tmdb", addonName = "TMDB", addonBaseUrl = "",
                catalogId = "ignored", catalogName = "ignored", type = ContentType.MOVIE,
                items = emptyList(), currentPage = 4, hasMore = true)
        ))
        val repository = CatalogRepositoryImpl(mockk<Context>(relaxed = true), api, preferences,
            mockk(relaxed = true), resolver, settings, mockk(relaxed = true))
        val result = repository.getCatalog(addonBaseUrl = provider.BASE, addonId = provider.ID,
            addonName = "TMDB", catalogId = "movie-now_playing", catalogName = "Now", type = "movie",
            skip = 20, skipStep = 20, supportsSkip = true).last() as NetworkResult.Success
        assertEquals(80, result.data.nextSkip)
        assertEquals(3, result.data.currentPage)
        assertEquals("movie-now_playing", result.data.catalogId)
        assertEquals(provider.ID, result.data.addonId)
        verify(exactly = 1) { resolver.resolve(source, 2, true) }
        coVerify(exactly = 0) { api.getCatalog(any()) }
    }
}
