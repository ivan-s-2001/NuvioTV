package com.nuvio.tv.domain.model

import org.junit.Assert.*
import org.junit.Test

class NativeCollectionArtworkTest {
    private val source = NativeLampaHomeCatalogs.source("movie-keyword-9882", "movie", false)!!
    private fun item(id: Int) = MetaPreview(id = "tmdb:$id", type = ContentType.MOVIE,
        name = "Movie $id", poster = "https://image.tmdb.org/t/p/w500/$id.jpg",
        posterShape = PosterShape.POSTER, background = "https://image.tmdb.org/t/p/w1280/$id.jpg",
        logo = null, description = null, releaseInfo = null, imdbRating = null, genres = emptyList())
    private fun row(vararg items: MetaPreview) = CatalogRow(addonId = NativeLampaHomeCatalogs.ID,
        addonName = "TMDB", addonBaseUrl = NativeLampaHomeCatalogs.BASE,
        catalogId = "movie-keyword-9882", catalogName = "Space", type = ContentType.MOVIE,
        items = items.toList())
    private val folder = CollectionFolder(id = "space", title = "Космос", sources = listOf(source),
        tileShape = PosterShape.LANDSCAPE)
    private val collection = Collection(id = LampaCatalogPack.ID, title = "Themes", folders = listOf(folder))

    @Test fun `art uses matching loaded recipe and leaves saved collection intact`() {
        val result = NativeCollectionArtwork.apply(collection, listOf(row(item(1))), false)
        val presented = result.folders.single()
        assertTrue(presented.generatedCover)
        assertEquals(item(1).background, presented.coverImageUrl)
        assertEquals(item(1).background, presented.heroBackdropUrl)
        assertNull(collection.folders.single().coverImageUrl)
        assertEquals(folder.id, presented.id)
        assertEquals(folder.sources, presented.sources)
        assertEquals(folder.tileShape, presented.tileShape)
    }

    @Test fun `manual artwork and nonmatching sources remain untouched`() {
        val custom = collection.copy(folders = listOf(folder.copy(coverImageUrl = "custom")))
        assertEquals(custom, NativeCollectionArtwork.apply(custom, listOf(row(item(1))), false))
        val mismatched = collection.copy(folders = listOf(folder.copy(
            sources = listOf(source.copy(filters = source.filters.copy(withKeywords = "3133"))))))
        assertEquals(mismatched, NativeCollectionArtwork.apply(mismatched, listOf(row(item(1))), false))
        assertEquals(collection, NativeCollectionArtwork.apply(collection, emptyList(), false))
    }

    @Test fun `stable cover remains selected when source order changes`() {
        val previous = NativeCollectionArtwork.apply(collection, listOf(row(item(1), item(2))), false)
        val result = NativeCollectionArtwork.apply(collection, listOf(row(item(2), item(1))), false, previous)
        assertEquals(previous, result)
    }
    @Test fun `generated covers avoid custom artwork regardless of folder order`() {
        val custom = folder.copy(id = "custom", coverImageUrl = item(1).background)
        for (folders in listOf(listOf(folder, custom), listOf(custom, folder))) {
            val result = NativeCollectionArtwork.apply(collection.copy(folders = folders),
                listOf(row(item(1), item(2))), false)
            assertEquals(item(2).background, result.folders.first { it.id == folder.id }.coverImageUrl)
            assertEquals(custom, result.folders.first { it.id == custom.id })
        }
    }
    @Test fun `previous artwork survives when matching recipes occur in multiple rows`() {
        val previous = NativeCollectionArtwork.apply(collection, listOf(row(item(1))), false)
        val result = NativeCollectionArtwork.apply(collection,
            listOf(row(item(1)), row(item(2))), false, previous)
        assertEquals(previous, result)
    }
}
