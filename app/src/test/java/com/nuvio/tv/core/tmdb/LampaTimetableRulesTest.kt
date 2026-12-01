package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbEpisode
import com.nuvio.tv.data.remote.api.TmdbSeasonSummary
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LampaTimetableRulesTest {
    @Test
    fun `latest regular season ignores specials and chooses season number`() {
        assertEquals(4, LampaTimetableRules.latestSeason(listOf(
            TmdbSeasonSummary(0), TmdbSeasonSummary(4), TmdbSeasonSummary(1))))
        assertNull(LampaTimetableRules.latestSeason(listOf(TmdbSeasonSummary(0))))
    }

    @Test
    fun `nearest dated episode is selected without assuming API order`() {
        val today = LocalDate.of(2026, 12, 1)
        val episodes = listOf(TmdbEpisode(5, airDate = "2026-12-10"),
            TmdbEpisode(2, airDate = "2026-12-01"),
            TmdbEpisode(3, airDate = "2026-12-03"),
            TmdbEpisode(1, airDate = "2026-11-30"),
            TmdbEpisode(6, airDate = null),
            TmdbEpisode(7, airDate = "2028-01-01"))
        assertEquals(3, LampaTimetableRules.nextEpisode(episodes, today)?.episodeNumber)
        assertNull(LampaTimetableRules.nextEpisode(episodes.take(1), LocalDate.of(2026, 12, 11)))
    }
}
