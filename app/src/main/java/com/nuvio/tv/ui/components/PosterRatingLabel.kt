package com.nuvio.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.util.heroRating
import com.nuvio.tv.ui.util.heroVoteAccentArgb

@Composable
internal fun PosterRatingLabel(item: MetaPreview, modifier: Modifier = Modifier) {
    val rating = heroRating(item) ?: return
    Text(
        text = (if (rating.isTmdb) "TMDB " else "IMDb ") + rating.text,
        style = MaterialTheme.typography.labelMedium,
        color = heroVoteAccentArgb(rating.text)?.let { Color(it.toInt()) } ?: Color.White,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    )
}
