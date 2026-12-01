package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import org.junit.Assert.*
import org.junit.Test

class HeroSlotAllocationTest {
    private fun item(id: Int, type: ContentType = ContentType.MOVIE) =
        MetaPreview(id = "tmdb:$id", type = type, name = "Title $id",
            poster = null, posterShape = PosterShape.POSTER, background = null,
            logo = null, description = null, releaseInfo = null, imdbRating = null, genres = emptyList())

    @Test fun `empty and overlapping rows do not leave unused hero slots`() {
        val candidates = listOf(emptyList(), listOf(item(1)), listOf(item(1)),
            (2..12).map { item(it) }, emptyList())
        val result = allocateHeroSlots(candidates)
        assertEquals(7, result.size)
        assertEquals((1..7).map { "tmdb:$it" }, result.map { it.id })
    }

    @Test fun `movie and series sharing a numeric TMDB ID are distinct`() {
        val movie = item(42)
        val show = item(42, ContentType.SERIES)
        assertEquals(listOf(movie, show), allocateHeroSlots(listOf(listOf(movie), listOf(show))))
        assertTrue(allocateHeroSlots(listOf(emptyList())).isEmpty())
    }

    @Test fun `later rows can fill holes from duplicate early rows`() {
        val rows = List(7) { listOf(item(1)) } + (2..8).map { listOf(item(it)) }
        assertEquals((1..7).map { "tmdb:$it" }, allocateHeroSlots(rows).map { it.id })
    }
}
