package com.nuvio.tv.ui.screens.home

/** Keep real watch history authoritative; saved shows supplement, not replace, it. */
internal fun HomeUiState.displayUpcomingItems(): List<ContinueWatchingItem> {
    if (libraryUpcomingItems.isEmpty()) return upcomingItems
    val existingIds = (continueWatchingItems + upcomingItems).map {
        when (it) {
            is ContinueWatchingItem.InProgress -> it.progress.contentId
            is ContinueWatchingItem.NextUp -> it.info.contentId
        }
    }.toSet()
    val scheduled = libraryUpcomingItems.filter { item ->
        val info = item.info
        info.contentId !in existingIds &&
            (info.scheduleTmdbId?.let { "tmdb:$it" in existingIds } != true) &&
            (info.scheduleImdbId?.let { it in existingIds } != true)
    }
    return (upcomingItems + scheduled).sortedBy {
        (it as? ContinueWatchingItem.NextUp)?.info?.releaseTimestamp ?: Long.MAX_VALUE
    }
}
