package com.nuvio.tv.core.tmdb

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Native catalog definitions adapted from Lampa src/core/api/sources/tmdb.js,
 * main() and nowPlaying(). Presentation and fetching belong to the host app.
 */
internal object LampaHomeCatalogs {
    data class Row(
        val id: String,
        val mediaType: String,
        val title: String,
        val path: String,
        val query: Map<String, String> = emptyMap()
    )

    fun main(onlyReleased: Boolean = false, today: Calendar = Calendar.getInstance()): List<Row> {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = today.timeZone
        }
        val start = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -90) }
        val nowPlaying = if (onlyReleased) {
            Row("now-playing", "movie", "Now watching", "discover/movie", mapOf(
                "with_release_type" to "4|5|6",
                "release_date.lte" to format.format(today.time),
                "release_date.gte" to format.format(start.time),
                "sort_by" to "popularity.desc"
            ))
        } else Row("now-playing", "movie", "Now watching", "movie/now_playing")

        return listOf(
            nowPlaying,
            Row("movie-day", "movie", "Trending today", "trending/movie/day"),
            Row("movie-week", "movie", "Trending this week", "trending/movie/week"),
            Row("upcoming", "movie", "Upcoming movies", "movie/upcoming"),
            Row("popular-movie", "movie", "Popular movies", "movie/popular"),
            Row("popular-tv", "series", "Popular series", "trending/tv/week"),
            Row("top-movie", "movie", "Top rated movies", "movie/top_rated"),
            Row("top-tv", "series", "Top rated series", "tv/top_rated")
        )
    }

    fun genre(mediaType: String, genreId: Int, title: String): Row {
        require(mediaType == "movie" || mediaType == "series")
        require(genreId > 0)
        val tmdbType = if (mediaType == "series") "tv" else "movie"
        return Row("genre-$mediaType-$genreId", mediaType, title,
            "discover/$tmdbType", mapOf("with_genres" to genreId.toString()))
    }
}
