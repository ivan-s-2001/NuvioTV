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

    /** Curated subset of Lampa's genre and keyword tables for the native home.
     * Full category browsing is intentionally separate from the initial home feed.
     */
    fun thematicRows(): List<Row> = listOf(
        genre("movie", 28, "Action movies"),
        genre("movie", 35, "Comedies"),
        genre("movie", 878, "Science fiction"),
        genre("movie", 53, "Thrillers"),
        genre("series", 18, "Drama series"),
        genre("series", 10765, "Sci-fi & fantasy series"),
        keyword("movie", 9882, "Space"),
        keyword("movie", 10349, "Survival"),
        keyword("movie", 703, "Detectives")
    )

    fun keyword(mediaType: String, keywordId: Int, title: String): Row {
        require(mediaType == "movie" || mediaType == "series")
        require(keywordId > 0)
        val tmdbType = if (mediaType == "series") "tv" else "movie"
        return Row("keyword-$mediaType-$keywordId", mediaType, title,
            "discover/$tmdbType", mapOf("with_keywords" to keywordId.toString()))
    }

    /** Time-based rows from Lampa tmdb.js category(), with year-relative bounds. */
    fun timeRows(today: Calendar = Calendar.getInstance()): List<Row> {
        val year = today.get(Calendar.YEAR)
        return listOf("movie", "series").flatMap { mediaType ->
            val movie = mediaType == "movie"
            val path = if (movie) "discover/movie" else "discover/tv"
            val yearKey = if (movie) "primary_release_year" else "first_air_date_year"
            val dateKey = if (movie) "primary_release_date" else "first_air_date"
            val dateRange = mapOf(
                "$dateKey.lte" to "${year - 2}-12-31",
                "$dateKey.gte" to "${year - 7}-01-01"
            )
            listOf(
                Row("last-year-$mediaType", mediaType,
                    if (movie) "Last year's movies" else "Last year's series",
                    path, mapOf(yearKey to (year - 1).toString())),
                Row("rewatch-$mediaType", mediaType,
                    if (movie) "Movies worth rewatching" else "Series worth rewatching",
                    path, dateRange),
                Row("high-rated-$mediaType", mediaType,
                    if (movie) "Highly rated movies" else "Highly rated series",
                    path, dateRange + mapOf("vote_average.gte" to "8", "vote_average.lte" to "9"))
            )
        }
    }

    fun genre(mediaType: String, genreId: Int, title: String): Row {
        require(mediaType == "movie" || mediaType == "series")
        require(genreId > 0)
        val tmdbType = if (mediaType == "series") "tv" else "movie"
        return Row("genre-$mediaType-$genreId", mediaType, title,
            "discover/$tmdbType", mapOf("with_genres" to genreId.toString()))
    }
}
