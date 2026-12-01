package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbDiscoverResult
import com.nuvio.tv.data.remote.api.TmdbPersonCreditCast
import com.nuvio.tv.data.remote.api.TmdbPopularPerson
import com.nuvio.tv.domain.model.TmdbCollectionMediaType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LampaActorRecipesTest {
    @Test
    fun `popular actors use donor department order and ten limit`() {
        val people = (1..15).reversed().map {
            TmdbPopularPerson(id = it, name = "Actor $it", popularity = it.toDouble(),
                knownForDepartment = "Acting", knownFor = listOf(TmdbDiscoverResult(id = it)))
        } + TmdbPopularPerson(id = 100, name = "Director", popularity = 0.0,
            knownForDepartment = "Directing", knownFor = listOf(TmdbDiscoverResult(id = 100)))
        assertEquals((1..10).toList(), LampaActorRecipes.candidates(people).map { it.id })
    }

    @Test
    fun `filmographies enforce minimum votes backdrop media date and adult filtering`() {
        val cast = (1..25).map { id ->
            TmdbPersonCreditCast(id = id, name = "Show $id", mediaType = "tv",
                backdropPath = "/test.jpg", firstAirDate = "2024-01-" + id.toString().padStart(2, '0'),
                voteCount = 21)
        }
        val invalid = listOf(cast[0].copy(id = 50, voteCount = 20),
            cast[0].copy(id = 51, genreIds = listOf(10763)),
            cast[0].copy(id = 52, genreIds = listOf(10767)),
            cast[0].copy(id = 53, adult = true), cast[0].copy(id = 54, backdropPath = null))
        assertEquals((25 downTo 6).toList(),
            LampaActorRecipes.credits(cast + invalid + cast[0], TmdbCollectionMediaType.TV).map { it.id })
        assertTrue(LampaActorRecipes.credits(cast.take(5), TmdbCollectionMediaType.TV).isEmpty())
    }

    @Test
    fun `batch processing skips empty rows and consumes all candidates once`() = runTest {
        val rows = LampaActorRecipes.loadBatches((1..10).toList()) { if (it <= 6) null else it }
        assertEquals(listOf(7, 8, 9, 10), rows)
    }
}
