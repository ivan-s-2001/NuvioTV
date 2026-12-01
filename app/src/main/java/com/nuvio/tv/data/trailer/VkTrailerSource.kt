package com.nuvio.tv.data.trailer

import java.net.URI

/**
 * Selects playable files from an authorized VK video API response.
 * Embed pages are deliberately excluded from native playback.
 */
internal fun selectVkTrailerSource(
    files: Map<String, String>,
    maxHeight: Int
): TrailerPlaybackSource? {
    fun validUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)

    val progressive = files.mapNotNull { (key, url) ->
        val height = Regex("^mp4_(\\d+)$").matchEntire(key)
            ?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
        if (height <= 0 || height > maxHeight || !validUrl(url)) null
        else height to url
    }.maxByOrNull { it.first }

    if (progressive != null) return TrailerPlaybackSource(videoUrl = progressive.second)
    // An adaptive manifest may exceed a finite height cap. Until the player
    // enforces that cap for VK manifests, only use it for an unrestricted request.
    if (maxHeight == Int.MAX_VALUE) {
        return listOf("hls", "hls_live", "hls_live_ondemand", "hls_live_playback")
            .firstNotNullOfOrNull { key -> files[key]?.takeIf(::validUrl) }
            ?.let { TrailerPlaybackSource(videoUrl = it) }
    }
    return null
}
