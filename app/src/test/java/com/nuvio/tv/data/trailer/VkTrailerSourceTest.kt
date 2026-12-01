package com.nuvio.tv.data.trailer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VkTrailerSourceTest {
    @Test
    fun selectsHighestAllowedProgressiveQuality() {
        val files = mapOf(
            "mp4_360" to "https://example.com/360.mp4",
            "mp4_720" to "https://example.com/720.mp4",
            "mp4_1080" to "https://example.com/1080.mp4"
        )
        assertEquals(files["mp4_720"], selectVkTrailerSource(files, 720)?.videoUrl)
    }

    @Test
    fun ignoresEmbedAndInvalidUrls() {
        assertNull(selectVkTrailerSource(mapOf(
            "external" to "https://vkvideo.ru/video_ext.php",
            "mp4_720" to "http://example.com/video.mp4",
            "mp4_480" to "https://user@example.com/video.mp4"
        ), 1080))
    }

    @Test
    fun adaptiveFallbackRequiresUnrestrictedHeight() {
        val files = mapOf("hls" to "https://example.com/master.m3u8")
        assertNull(selectVkTrailerSource(files, 720))
        assertEquals(files["hls"], selectVkTrailerSource(files, Int.MAX_VALUE)?.videoUrl)
    }
}
