package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinalAddressesTest {

    private var now = 0L
    private val finals = FinalAddresses({ now })

    @Test
    fun `the requests after the first go to where the first ended`() {
        finals.answered("http://p/movie/1.mp4", "http://1.2.3.4/m.mp4?t=a")
        assertEquals("http://1.2.3.4/m.mp4?t=a", finals.finalOf("http://p/movie/1.mp4"))
        assertEquals("and again, for a seek", "http://1.2.3.4/m.mp4?t=a", finals.finalOf("http://p/movie/1.mp4"))
    }

    @Test
    fun `a refused address is forgotten, and an old one is not used`() {
        finals.answered("http://p/a", "http://s/a")
        finals.refused("http://p/a")
        assertNull(finals.finalOf("http://p/a"))

        finals.answered("http://p/b", "http://s/b")
        now += FinalAddresses.TTL_MS
        assertNull(finals.finalOf("http://p/b"))
    }

    @Test
    fun `an address that was not redirected is nothing to keep`() {
        finals.answered("http://p/c", "http://p/c")
        assertNull(finals.finalOf("http://p/c"))
    }

    @Test
    fun `a channel's address is kept for a minute and a half`() {
        val live = FinalAddresses({ now }, FinalAddresses.LIVE_TTL_MS)
        live.answered("http://p/live/1.ts", "http://s/1.ts?t=a")
        now += FinalAddresses.LIVE_TTL_MS - 1
        assertEquals("http://s/1.ts?t=a", live.finalOf("http://p/live/1.ts"))
        now += 1
        assertNull(live.finalOf("http://p/live/1.ts"))
    }
}
