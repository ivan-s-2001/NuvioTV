package com.nuvio.tv.core.tmdb

import com.nuvio.tv.domain.model.TmdbCollectionMediaType
import org.junit.Assert.*
import org.junit.Test

class TmdbPreviewGenresTest {
    @Test fun `native genre metadata respects media type and original order`() {
        assertEquals(listOf("Science Fiction", "Drama"), TmdbPreviewGenres.labels(
            listOf(878, 18, 10765, 18, 999999), TmdbCollectionMediaType.MOVIE))
        assertEquals(listOf("Sci-Fi & Fantasy", "Drama"), TmdbPreviewGenres.labels(
            listOf(10765, 18, 878), TmdbCollectionMediaType.TV))
        assertTrue(TmdbPreviewGenres.labels(null, TmdbCollectionMediaType.TV).isEmpty())
    }
}
