package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AheadAddressesTest {

    private var now = 1_000L
    private val book = AheadAddresses { now }

    @Test
    fun `an answer is given once, to the press that follows`() {
        book.redirected("http://p/live/1.ts", "http://1.2.3.4/x?token=a")
        assertTrue(book.has("http://p/live/1.ts"))
        assertEquals("http://1.2.3.4/x?token=a", book.take("http://p/live/1.ts"))
        assertNull("a second open asks the first address again", book.take("http://p/live/1.ts"))
    }

    @Test
    fun `an answer older than a minute is not used`() {
        book.redirected("http://p/live/1.ts", "http://1.2.3.4/x")
        now += AheadAddresses.TTL_MS - 1
        assertTrue(book.has("http://p/live/1.ts"))
        now += 1
        assertNull(book.take("http://p/live/1.ts"))
    }

    @Test
    fun `a host that sends the stream itself is not asked again, and a redirect to the same address is no answer`() {
        assertTrue(book.worthAsking("p"))
        book.answersDirectly("p")
        assertFalse(book.worthAsking("p"))
        book.redirected("http://p/a", "http://p/a")
        assertNull(book.take("http://p/a"))
    }

    @Test
    fun `only the latest few are kept`() {
        repeat(AheadAddresses.MAX_KEPT + 5) { book.redirected("http://p/$it", "http://s/$it") }
        assertEquals("http://s/${AheadAddresses.MAX_KEPT + 4}", book.take("http://p/${AheadAddresses.MAX_KEPT + 4}"))
    }
}
