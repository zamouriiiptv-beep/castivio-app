package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceLimitsTest {

    private class MemoryKeeper(var kinds: Set<String> = emptySet()) : DeviceLimits.Keeper {
        var saves = 0
        override fun load(): Set<String> = kinds
        override fun save(kinds: Set<String>) {
            saves++
            this.kinds = kinds
        }
    }

    @Test
    fun `a 4K picture has a kind by codec and depth`() {
        assertEquals("video/hevc|10|uhd", DeviceLimits.kindOf("video/hevc", 3840, 1608, 10))
        assertEquals("video/hevc|8|uhd", DeviceLimits.kindOf("video/hevc", 3840, 2160, 8))
        assertEquals("video/hevc|?|uhd", DeviceLimits.kindOf("video/hevc", 3832, 1736, null))
    }

    @Test
    fun `a picture under 4K, or no picture, is never learnt`() {
        assertNull(DeviceLimits.kindOf("video/hevc", 1920, 1080, 10))
        assertNull(DeviceLimits.kindOf("audio/eac3", 3840, 2160, 10))
        assertNull(DeviceLimits.kindOf(null, 3840, 2160, 10))
    }

    @Test
    fun `a failure of one kind sends only that kind on`() {
        val limits = DeviceLimits()
        limits.learn("video/hevc|10|uhd")
        assertTrue(limits.isBeyond("video/hevc|10|uhd"))
        assertFalse(limits.isBeyond("video/hevc|8|uhd"))
    }

    @Test
    fun `what was learnt is kept for the next start, once`() {
        val device = MemoryKeeper()
        DeviceLimits().apply { keepIn(device) }.run {
            learn("video/hevc|10|uhd")
            learn("video/hevc|10|uhd")
        }
        assertEquals(1, device.saves)
        val nextStart = DeviceLimits().apply { keepIn(device) }
        assertTrue(nextStart.isBeyond("video/hevc|10|uhd"))
    }
}
