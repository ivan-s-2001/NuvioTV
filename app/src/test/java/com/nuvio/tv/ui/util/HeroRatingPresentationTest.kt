package com.nuvio.tv.ui.util

import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import org.junit.Assert.*
import org.junit.Test

class HeroRatingPresentationTest {
    private val item = MetaPreview(id = "tmdb:1", type = ContentType.MOVIE,
        name = "Test", poster = null, posterShape = PosterShape.POSTER, background = null,
        logo = null, description = null, releaseInfo = null, imdbRating = null, genres = emptyList())

    @Test fun `native TMDB is labelled as such and IMDb wins only if valid`() {
        val tmdb = item.copy(tmdbRating = 7.7f)
        assertTrue(heroRating(tmdb)!!.isTmdb)
        assertFalse(heroRating(tmdb.copy(imdbRating = 8.1f))!!.isTmdb)
        assertTrue(heroRating(tmdb.copy(imdbRating = 0f))!!.isTmdb)
        assertNull(heroRating(item.copy(tmdbRating = Float.NaN)))
        assertNull(heroRating(item.copy(imdbRating = 11f)))
    }

    @Test fun `donor bands work at boundaries and with decimal comma`() {
        assertEquals(0xFFE74C3CL, heroVoteAccentArgb("3.0"))
        assertEquals(0xFFE67E22L, heroVoteAccentArgb("5.0"))
        assertEquals(0xFFF1C40FL, heroVoteAccentArgb("6,5"))
        assertEquals(0xFF3498DBL, heroVoteAccentArgb("7.9"))
        assertEquals(0xFF2ECC71L, heroVoteAccentArgb("8.0"))
        assertNull(heroVoteAccentArgb("0"))
        assertNull(heroVoteAccentArgb("77"))
        assertNull(heroVoteAccentArgb("NaN"))
    }
}
