package com.nuvio.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text

@Composable
internal fun HeroRatingSourceLabel(
    isTmdb: Boolean,
    logoModifier: Modifier,
    textStyle: TextStyle,
    textColor: Color
) {
    if (isTmdb) {
        Text(text = "TMDB", style = textStyle, color = textColor,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    } else {
        ImdbRatingSourceLabel(logoModifier = logoModifier, textStyle = textStyle, textColor = textColor)
    }
}
