package com.nuvio.tv.data.trailer

import com.nuvio.tv.data.remote.api.VkTrailerVideo
import java.util.Locale

internal fun rankVkTrailerCandidates(
    videos: List<VkTrailerVideo>,
    title: String,
    year: String?
): List<VkTrailerVideo> {
    fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    val name = normalize(title)
    if (name.isBlank()) return emptyList()
    val releaseYear = year?.let { Regex("\\b(?:19|20)\\d{2}\\b").find(it)?.value }
    val rejected = setOf("обзор", "реакция", "разбор", "reaction", "review", "фанатский", "fanmade")
    return videos.mapNotNull { video ->
        val normalized = normalize(video.title)
        val words = normalized.split(" ").toSet()
        if (!(" $normalized ").contains(" $name ")) return@mapNotNull null
        if (words.none { it in setOf("трейлер", "тизер", "trailer", "teaser") }) return@mapNotNull null
        if (words.any { it in rejected }) return@mapNotNull null
        if (video.duration?.let { it !in 15..360 } == true) return@mapNotNull null
        val years = Regex("\\b(?:19|20)\\d{2}\\b").findAll(normalized).map { it.value }.toSet()
        if (releaseYear != null && years.isNotEmpty() && releaseYear !in years) return@mapNotNull null
        val score = (if (releaseYear != null && releaseYear in years) 4 else 0) +
            (if ("русский" in words || "дублированный" in words) 3 else 0) +
            (if ("официальный" in words || "official" in words) 2 else 0)
        video to score
    }.sortedByDescending { it.second }.map { it.first }
        .distinctBy { it.ownerId to it.id }
}
