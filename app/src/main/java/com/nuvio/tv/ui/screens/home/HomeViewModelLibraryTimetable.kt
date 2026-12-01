package com.nuvio.tv.ui.screens.home

import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.tmdb.LampaTimetableRules
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.isSeriesLikeType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

private data class TimetableInput(
    val profile: Int,
    val entries: List<LibraryEntry>,
    val language: String,
    val today: LocalDate,
    val refreshSlot: Long
)

/** The timetable is a presentation-only extension of Upcoming, not watch progress. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun HomeViewModel.observeLibraryTimetable() {
    viewModelScope.launch {
        profileManager.activeProfileId.flatMapLatest { profile ->
            combine(
                libraryRepository.libraryItems,
                tmdbSettingsDataStore.settings,
                flow {
                    while (true) {
                        emit(LocalDate.now() to (System.currentTimeMillis() / 600_000L))
                        delay(600_000L)
                    }
                }
            ) { entries, settings, today ->
                TimetableInput(profile, entries.filter { isSeriesLikeType(it.type) }
                    .sortedByDescending { it.listedAt }.distinctBy { it.id }.take(30),
                    settings.language, today.first, today.second)
            }
        }.distinctUntilChanged().collectLatest { input ->
            if (profileManager.activeProfileId.value != input.profile) return@collectLatest
            val validIds = input.entries.map { it.id }.toSet()
            _uiState.update { state -> state.copy(libraryUpcomingItems =
                state.libraryUpcomingItems.filter { it.info.contentId in validIds &&
                    it.info.released?.let { date ->
                        runCatching { LocalDate.parse(date).isAfter(input.today) }.getOrDefault(false)
                    } == true }) }
            val items = mutableListOf<ContinueWatchingItem.NextUp>()
            for (batch in input.entries.chunked(4)) {
                val rows = coroutineScope { batch.map { entry -> async {
                    withTimeoutOrNull(12_000L) {
                        try {
                            buildLibraryTimetableItem(entry, input.language, input.today)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            null
                        }
                    }
                } }.awaitAll().filterNotNull() }
                items += rows
                if (profileManager.activeProfileId.value != input.profile) return@collectLatest
                // Publish completed batches without blocking Home or its focus pipeline.
                _uiState.update { it.copy(libraryUpcomingItems =
                    (items + it.libraryUpcomingItems.filter { old -> old.info.contentId !in items.map { item -> item.info.contentId } })
                        .distinctBy { item -> item.info.contentId }
                        .sortedBy { item -> item.info.releaseTimestamp }.take(20)) }
            }
            if (profileManager.activeProfileId.value == input.profile) {
                _uiState.update { it.copy(libraryUpcomingItems =
                    items.distinctBy { item -> item.info.contentId }
                        .sortedBy { item -> item.info.releaseTimestamp }.take(20)) }
            }
        }
    }
}

private suspend fun HomeViewModel.buildLibraryTimetableItem(
    entry: LibraryEntry,
    language: String,
    today: LocalDate
): ContinueWatchingItem.NextUp? {
    val id = entry.tmdbId?.takeIf { it > 0 }
        ?: entry.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull()
        ?: (entry.imdbId ?: entry.id).substringBefore(':').takeIf { it.matches(Regex("tt[0-9]+")) }
            ?.let { tmdbService.imdbToTmdb(it, "series") }
        ?: return null
    val timetable = tmdbService.libraryTimetable(id, language) ?: return null
    val episode = LampaTimetableRules.nextEpisode(timetable.episodes, today) ?: return null
    val number = episode.episodeNumber ?: return null
    val release = episode.airDate ?: return null
    val timestamp = LocalDate.parse(release).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return ContinueWatchingItem.NextUp(NextUpInfo(
        contentId = entry.id, contentType = entry.type, name = entry.name,
        poster = entry.poster, backdrop = entry.background, logo = entry.logo,
        videoId = "${entry.id}:${timetable.season}:$number", season = timetable.season,
        episode = number, episodeTitle = episode.name, episodeDescription = episode.overview,
        thumbnail = episode.stillPath?.takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w780$it" },
        released = release, hasAired = false, lastWatched = 0L,
        imdbRating = entry.imdbRating, genres = entry.genres, releaseInfo = entry.releaseInfo,
        sortTimestamp = timestamp, releaseTimestamp = timestamp, isLibrarySchedule = true,
        scheduleTmdbId = id, scheduleImdbId = entry.imdbId
    ))
}
