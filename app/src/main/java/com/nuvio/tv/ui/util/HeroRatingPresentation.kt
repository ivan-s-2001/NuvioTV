package com.nuvio.tv.ui.util

import com.nuvio.tv.domain.model.MetaPreview
import java.util.Locale

internal data class HeroRating(val text: String, val isTmdb: Boolean)

/** Prefer the real IMDb score if present; never relabel a TMDB score. */
internal fun heroRating(item: MetaPreview): HeroRating? {
    fun valid(value: Float?): Float? = value?.takeIf { it.isFinite() && it > 0f && it <= 10f }
    val imdb = valid(item.imdbRating)
    val tmdb = valid(item.tmdbRating)
    val value = imdb ?: tmdb ?: return null
    return HeroRating(String.format(Locale.getDefault(), "%.1f", value), imdb == null)
}

/** The five exact rating bands in levende/lampa-plugins/card_style.js,
 * blob 8d2012313313e9c3a75538dc41d8acc8fb563799.
 * The input is the displayed ten-point score, as in the donor.
 */
internal fun heroVoteAccentArgb(text: String): Long? {
    val value = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return when {
        !value.isFinite() || value <= 0.0 || value > 10.0 -> null
        value <= 3.0 -> 0xFFE74C3CL
        value <= 5.0 -> 0xFFE67E22L
        value <= 6.5 -> 0xFFF1C40FL
        value < 8.0 -> 0xFF3498DBL
        else -> 0xFF2ECC71L
    }
}
