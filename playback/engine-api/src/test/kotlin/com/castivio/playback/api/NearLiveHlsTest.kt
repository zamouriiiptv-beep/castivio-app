package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearLiveHlsTest {

    @Test
    fun `an Xtream transport stream has a playlist twin at the same address`() {
        assertEquals(
            "http://host.example:8080/live/user/pass/1234.m3u8",
            NearLiveHls.twinOf("http://host.example:8080/live/user/pass/1234.ts"),
        )
    }

    @Test
    fun `a bare stream id gets the playlist extension, and a query is kept`() {
        assertEquals("http://h/live/u/p/77.m3u8", NearLiveHls.twinOf("http://h/live/u/p/77"))
        assertEquals("http://h/live/u/p/77.m3u8?token=a", NearLiveHls.twinOf("http://h/live/u/p/77.TS?token=a"))
    }

    @Test
    fun `nothing is guessed outside a live path or for a playlist already`() {
        assertNull(NearLiveHls.twinOf("http://h/movie/u/p/5.mp4"))
        assertNull(NearLiveHls.twinOf("http://h/live/u/p/5.m3u8"))
        assertNull(NearLiveHls.twinOf("http://h/live/u/p/channel-name"))
        assertNull(NearLiveHls.twinOf("http://h/stream/5.ts"))
    }

    @Test
    fun `a server is its scheme, host and port`() {
        assertEquals("http://host.example:8080", NearLiveHls.serverOf("http://Host.Example:8080/live/u/p/1.ts"))
        assertEquals("https://h", NearLiveHls.serverOf("https://h?x=1"))
    }

    @Test
    fun `a server that refused is not tried again, and another still is`() {
        val verdicts = HlsVerdicts()
        assertTrue(verdicts.worthTrying("http://a"))
        verdicts.refuse("http://a")
        assertFalse(verdicts.worthTrying("http://a"))
        assertTrue(verdicts.worthTrying("http://b"))
    }
}
