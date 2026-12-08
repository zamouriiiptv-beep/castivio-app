package com.castivio.feature.settings

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class RefreshedAtTest {

    private val utc = TimeZone.getTimeZone("UTC")
    // 8 December 2026, 09:08 UTC.
    private val now = 1_796_720_880_000L

    @Test
    fun `this morning is the time alone`() {
        assertEquals(RefreshedAt(today = true, time = "06:12", date = "8-12-2026"), refreshedAt(now - (2 * 60 + 56) * 60_000L, now, utc))
    }

    @Test
    fun `yesterday evening is a date and a time`() {
        assertEquals(RefreshedAt(today = false, time = "21:08", date = "7-12-2026"), refreshedAt(now - 12 * 60 * 60_000L, now, utc))
    }
}
