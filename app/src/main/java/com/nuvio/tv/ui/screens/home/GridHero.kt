package com.nuvio.tv.ui.screens.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.pluralStringResource
import com.nuvio.tv.R
import coil3.compose.AsyncImage
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.asStable
import com.nuvio.tv.ui.util.formatHeroRuntime
import com.nuvio.tv.ui.util.heroRating

@Composable
internal fun GridHero(item: MetaPreview, modifier: Modifier = Modifier, compact: Boolean = false) {
    val isSeries = item.apiType.lowercase() in setOf("series", "tv")
    val seasonCount = item.seasonCount?.takeIf { isSeries && it > 0 }
    val seasonLabel = if (seasonCount != null) pluralStringResource(R.plurals.hero_season_count, seasonCount, seasonCount) else null
    val episodeCount = item.episodeCount?.takeIf { isSeries && it > 0 }
    val episodeLabel = if (episodeCount != null) pluralStringResource(R.plurals.hero_episode_count, episodeCount, episodeCount) else null
    val preview = HeroPreview(
        title = item.name,
        logo = item.logo,
        description = if (compact) null else item.description,
        contentTypeText = null,
        isSeries = isSeries,
        secondaryHighlightText = listOfNotNull(seasonLabel, episodeLabel, item.networks.firstOrNull()?.name?.takeIf { isSeries && it.isNotBlank() }).joinToString(" · ").ifBlank { null },
        yearText = item.releaseInfo,
        runtimeText = formatHeroRuntime(item.runtime),
        imdbText = heroRating(item)?.text,
        ratingIsTmdb = heroRating(item)?.isTmdb == true,
        ageRatingText = item.ageRating,
        statusText = item.status,
        countryText = item.country,
        languageText = item.language,
        mdbListRatings = item.mdbListRatings,
        mdbListRatingOrder = item.mdbListRatingOrder,
        genres = item.genres.take(3).asStable(),
        poster = item.poster,
        backdrop = item.backdropUrl,
        imageUrl = item.backdropUrl ?: item.poster
    )
    BoxWithConstraints(modifier.fillMaxWidth()) {
    val expandedHeight = (maxWidth * 0.25f).coerceIn(140.dp, 220.dp)
    val heroHeight by animateDpAsState(if (compact) 112.dp else expandedHeight, label = "gridHeroHeight")
    Box(Modifier.fillMaxWidth().height(heroHeight)) {
        Crossfade(targetState = preview.imageUrl, modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.72f).fillMaxHeight()) { url ->
            AsyncImage(model = url, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        ModernHeroGradientLayer(NuvioTheme.colors.Background, { false }, Modifier.fillMaxSize())
        HeroTitleBlock(
            previewProvider = { preview },
            portraitMode = false,
            showImdbRatings = true,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(0.58f).padding(NuvioTheme.spacing.md)
        )
    }
}
}
