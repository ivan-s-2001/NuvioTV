package com.nuvio.tv.core.tmdb

import com.nuvio.tv.domain.model.TmdbCollectionMediaType

/** Canonical genre names understood by Nuvio's existing localizedGenreLabel().
 * Use IDs already supplied by TMDB rather than requesting detail metadata for every card.
 */
internal object TmdbPreviewGenres {
    private val shared = mapOf(
        16 to "Animation", 35 to "Comedy", 80 to "Crime", 99 to "Documentary",
        18 to "Drama", 10751 to "Family", 9648 to "Mystery", 37 to "Western"
    )
    private val movies = shared + mapOf(
        28 to "Action", 12 to "Adventure", 14 to "Fantasy", 36 to "History",
        27 to "Horror", 10402 to "Music", 10749 to "Romance", 878 to "Science Fiction",
        10770 to "TV Movie", 53 to "Thriller", 10752 to "War"
    )
    private val series = shared + mapOf(
        10759 to "Action & Adventure", 10762 to "Kids", 10763 to "News",
        10764 to "Reality", 10765 to "Sci-Fi & Fantasy", 10766 to "Soap",
        10767 to "Talk", 10768 to "War & Politics"
    )

    fun labels(ids: List<Int>?, media: TmdbCollectionMediaType): List<String> {
        val lookup = if (media == TmdbCollectionMediaType.TV) series else movies
        return ids.orEmpty().mapNotNull(lookup::get).distinct()
    }
}
