package com.nuvio.tv.ui.util

import org.junit.Assert.*
import org.junit.Test

class TvStatusAccentTest {
    @Test
    fun `donor colors are retained for actual TV statuses only`() {
        assertEquals(0xFFFF5722L, tvStatusAccentArgb(" Canceled ", true))
        assertEquals(0xFF607D8BL, tvStatusAccentArgb("Rumored", true))
        assertEquals(0xFFFFA000L, tvStatusAccentArgb("Returning Series", true))
        assertEquals(0xFFFFA000L, tvStatusAccentArgb("Pilot", true))
        assertEquals(0xFF42A5F5L, tvStatusAccentArgb("In Production", true))
        assertEquals(0xFF38A564L, tvStatusAccentArgb("Ended", true))
        assertNull(tvStatusAccentArgb("Released", false))
        assertNull(tvStatusAccentArgb("Unknown", true))
        assertNull(tvStatusAccentArgb(null, true))
    }
}
