package com.nuvio.tv.ui.util

import java.util.Locale

/** Exact palette from levende/lampa-plugins tv-status-color.js (blob d59fd5608dbc1c39ee704b43d9b0524115d6bc0f).
 * Used as a compact text accent in the existing Nuvio Hero badge, rather than a new overlay.
 * Interpret canonical provider status, never guess from translated display text.
 */
internal fun tvStatusAccentArgb(status: String?, isSeries: Boolean): Long? {
    if (!isSeries) return null
    return when (status?.trim()?.lowercase(Locale.ROOT)) {
        "cancelled", "canceled" -> 0xFFFF5722L
        "rumored" -> 0xFF607D8BL
        "returning series", "continuing", "current", "pilot" -> 0xFFFFA000L
        "planned", "in production", "post production" -> 0xFF42A5F5L
        "released", "ended" -> 0xFF38A564L
        else -> null
    }
}
