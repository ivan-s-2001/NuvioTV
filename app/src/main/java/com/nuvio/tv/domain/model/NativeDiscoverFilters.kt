package com.nuvio.tv.domain.model

import java.time.LocalDate
import java.util.Locale

/** User-facing content types, independent of the internal TMDB endpoint. */
enum class NativeDiscoverKind(val apiType: String, val media: TmdbCollectionMediaType) {
    MOVIES("movie", TmdbCollectionMediaType.MOVIE),
    SERIES("series", TmdbCollectionMediaType.TV),
    ANIMATED_MOVIES("movie", TmdbCollectionMediaType.MOVIE),
    ANIMATED_SERIES("series", TmdbCollectionMediaType.TV),
    ANIME("series", TmdbCollectionMediaType.TV)
}

data class NativeDiscoverFilters(
    val genres: Set<String> = emptySet(),
    val languages: Set<String> = emptySet(),
    val year: String? = null,
    val rating: String? = null,
    val country: String? = null,
    val network: String? = null,
    val sort: String? = null
) {
    val isEmpty: Boolean get() = genres.isEmpty() && languages.isEmpty() &&
        year == null && rating == null && country == null && network == null && sort == null

    fun toArgs(): Map<String, String> = buildMap {
        if (genres.isNotEmpty()) put("native_genres", genres.sorted().joinToString(","))
        if (languages.isNotEmpty()) put("native_languages", languages.sorted().joinToString(","))
        year?.let { put("native_year", it) }
        rating?.let { put("native_rating", it) }
        country?.let { put("native_country", it) }
        network?.let { put("native_network", it) }
        sort?.let { put("native_sort", it) }
    }

    fun forKind(kind: NativeDiscoverKind): NativeDiscoverFilters = copy(
        genres = genres.intersect(NativeLampaHomeCatalogs.genreOptions(kind.media).keys) - "16",
        languages = if (kind == NativeDiscoverKind.ANIME) emptySet() else languages,
        network = network.takeIf { kind.media == TmdbCollectionMediaType.TV }
    )

    companion object {
        fun fromArgs(args: Map<String, String>) = NativeDiscoverFilters(
            genres = args["native_genres"]?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty(),
            languages = args["native_languages"]?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty(),
            year = args["native_year"], rating = args["native_rating"], country = args["native_country"],
            network = args["native_network"], sort = args["native_sort"]
        )
    }
}

object NativeDiscoverOptions {
    // All language entries from Lampa content_filter/data.js and lang/ru.js.
    val languages = linkedMapOf(
        "ru" to "Русский",
        "uk" to "Украинский",
        "en" to "Английский",
        "be" to "Белорусский",
        "zh|cn" to "Китайский",
        "ja" to "Японский",
        "ko" to "Корейский",
        "af" to "Африкаанс",
        "sq" to "Албанский",
        "ar" to "Арабский",
        "az" to "Азербайджанский",
        "hy" to "Армянский",
        "ba" to "Башкирский",
        "bg" to "Болгарский",
        "bn" to "Бенгальский",
        "bs" to "Боснийский",
        "ca" to "Каталанский",
        "ce" to "Чеченский",
        "cs" to "Чешский",
        "da" to "Датский",
        "ka" to "Грузинский",
        "de" to "Немецкий",
        "el" to "Греческий",
        "es" to "Испанский",
        "et" to "Эстонский",
        "fa" to "Персидский",
        "fi" to "Финский",
        "fr" to "Французский",
        "ga" to "Ирландский",
        "gl" to "Галисийский",
        "gn" to "Гуарани",
        "he" to "Иврит",
        "hi" to "Хинди",
        "hr" to "Хорватский",
        "hu" to "Венгерский",
        "id" to "Индонезийский",
        "is" to "Исландский",
        "it" to "Итальянский",
        "kk" to "Казахский",
        "ks" to "Кашмири",
        "ku" to "Курдский",
        "ky" to "Киргизский",
        "lt" to "Литовский",
        "lv" to "Латышский",
        "mi" to "Маори",
        "mk" to "Македонский",
        "mn" to "Монгольский",
        "mt" to "Мальтийский",
        "no|nb|nn" to "Норвежский",
        "ne" to "Непальский",
        "nl" to "Нидерландский",
        "pa" to "Панджаби",
        "pl" to "Польский",
        "ps" to "Пушту",
        "pt" to "Португальский",
        "ro" to "Румынский",
        "si" to "Сингальский",
        "sk" to "Словацкий",
        "sl" to "Словенский",
        "sm" to "Самоанский",
        "so" to "Сомалийский",
        "sr" to "Сербский",
        "sv" to "Шведский",
        "sw" to "Суахили",
        "ta" to "Тамильский",
        "tg" to "Таджикский",
        "th" to "Тайский",
        "tk" to "Туркменский",
        "tr" to "Турецкий",
        "tt" to "Татарский",
        "ur" to "Урду",
        "uz" to "Узбекский",
        "vi" to "Вьетнамский",
        "yi" to "Идиш"
    )
    val ratings = listOf("8", "6", "4", "2", "1-3", "3-6", "6-8", "8-9")
    fun years(today: LocalDate = LocalDate.now()): List<String> = buildList {
        val y = today.year
        repeat(5) { add((y - it).toString()) }
        for (offset in 5..95 step 5) {
            val upper = y - offset
            add("${upper - 4}:$upper")
        }
    }
    val sorts = setOf("popular", "newest", "rating", "votes")
    val countries: Set<String> = Locale.getISOCountries().toSet()
    fun countryLabel(code: String): String = Locale("", code).getDisplayCountry(Locale.forLanguageTag("ru"))

    fun apply(base: TmdbCollectionSource, selected: NativeDiscoverFilters, kind: NativeDiscoverKind? = null): TmdbCollectionSource? {
        if (kind == null && selected.isEmpty) return base
        if (kind != null && kind.media != base.mediaType) return null
        if (base.filters.catalogFeed != null || base.filters.withGenres != null) return null
        val allowedGenres = NativeLampaHomeCatalogs.genreOptions(base.mediaType).keys
        if (!allowedGenres.containsAll(selected.genres) || !languages.keys.containsAll(selected.languages) ||
            selected.rating?.let { it !in ratings } == true ||
            selected.sort?.let { it !in sorts } == true ||
            selected.country?.let { it !in countries } == true ||
            selected.year?.let { it !in years() } == true) return null
        if (selected.network != null && (base.mediaType != TmdbCollectionMediaType.TV ||
            selected.network !in NativeLampaHomeCatalogs.networkOptions().keys ||
            (base.filters.withNetworks != null && base.filters.withNetworks != selected.network))) return null
        val ordinary = kind == NativeDiscoverKind.MOVIES || kind == NativeDiscoverKind.SERIES
        if (ordinary && "16" in selected.genres) return null
        val genres = if (kind == NativeDiscoverKind.ANIMATED_MOVIES ||
            kind == NativeDiscoverKind.ANIMATED_SERIES || kind == NativeDiscoverKind.ANIME)
            selected.genres + "16" else selected.genres
        val originalLanguages = if (kind == NativeDiscoverKind.ANIME) listOf("ja")
            else selected.languages.flatMap { it.split("|") }.distinct().sorted()
        val f = base.filters
        val years = selected.year?.split(":")
        val rating = selected.rating?.split("-")
        val sortBy = when (selected.sort) {
            "popular" -> TmdbCollectionSort.POPULAR_DESC.value
            "newest" -> if (base.mediaType == TmdbCollectionMediaType.TV) TmdbCollectionSort.FIRST_AIR_DATE_DESC.value else TmdbCollectionSort.RELEASE_DATE_DESC.value
            "rating" -> TmdbCollectionSort.VOTE_AVERAGE_DESC.value
            "votes" -> TmdbCollectionSort.VOTE_COUNT_DESC.value
            else -> base.sortBy
        }
        return base.copy(sortBy = sortBy, filters = f.copy(
            withGenres = genres.sorted().joinToString(",").takeIf { it.isNotBlank() } ?: f.withGenres,
            withoutGenres = if (ordinary) listOfNotNull(f.withoutGenres, "16").flatMap { it.split(",") }.distinct().joinToString(",") else f.withoutGenres,
            withOriginalLanguage = originalLanguages
                .joinToString("|").takeIf { it.isNotBlank() } ?: f.withOriginalLanguage,
            year = years?.singleOrNull()?.toInt() ?: f.year,
            releaseDateGte = if (years?.size == 2) "${years[0]}-01-01" else f.releaseDateGte,
            releaseDateLte = if (years?.size == 2) "${years[1]}-12-31" else f.releaseDateLte,
            voteAverageGte = rating?.firstOrNull()?.toDouble() ?: f.voteAverageGte,
            voteAverageLte = rating?.getOrNull(1)?.toDouble() ?: f.voteAverageLte,
            voteCountGte = if (selected.sort == "rating") maxOf(f.voteCountGte ?: 0, 50) else f.voteCountGte,
            withOriginCountry = selected.country ?: f.withOriginCountry,
            withNetworks = selected.network ?: f.withNetworks
        ))
    }
}
