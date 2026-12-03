package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The held seconds a server sends first are read and not shown, and the broadcast after them is. */
class BurstSkipTest {

    @Test
    fun `seconds arriving faster than they play are skipped, and the broadcast's pace ends it`() {
        val skip = BurstSkip(startedAtMs = 0)
        // Twenty seconds of stream in the first second: the held seconds.
        var now = 0L
        for (streamMs in 0L..20_000L step 100) {
            now = streamMs / 20
            assertTrue("still the held seconds at $now", skip.read(pcrPacket(streamMs), 0, BurstSkip.PACKET, now))
        }
        // Then a second of stream a second.
        var stopped = false
        var streamMs = 20_000L
        while (!stopped && now < 1_900) {
            now += 50
            streamMs += 50
            stopped = !skip.read(pcrPacket(streamMs), 0, BurstSkip.PACKET, now)
        }
        assertTrue("stopped at the broadcast's pace, before the budget", stopped && now < BurstSkip.BUDGET_MS)
        assertTrue(skip.skippedMs >= 20_000)
    }

    @Test
    fun `a slow line stops at the budget`() {
        val skip = BurstSkip(startedAtMs = 0)
        var now = 0L
        var streamMs = 0L
        var going = true
        while (going) {
            now += 50
            streamMs += 100
            going = skip.read(pcrPacket(streamMs), 0, BurstSkip.PACKET, now)
        }
        assertEquals(BurstSkip.BUDGET_MS, now)
    }

    @Test
    fun `a stream with no clock is shown as it comes`() {
        val skip = BurstSkip(startedAtMs = 0)
        val plain = ByteArray(BurstSkip.PACKET).also { it[0] = 0x47 }
        assertTrue(skip.read(plain, 0, plain.size, 100))
        assertFalse(skip.read(plain, 0, plain.size, BurstSkip.NO_CLOCK_MS))
    }

    @Test
    fun `a packet split across two reads is read whole, and what is left of it is known`() {
        val skip = BurstSkip(startedAtMs = 0)
        val bytes = pcrPacket(1_000)
        skip.read(bytes, 0, 100, 0)
        assertEquals(100, skip.partial)
        skip.read(bytes, 100, BurstSkip.PACKET - 100, 10)
        assertEquals(0, skip.partial)
        skip.read(pcrPacket(5_000), 0, BurstSkip.PACKET, 20)
        assertEquals(4_000, skip.skippedMs)
    }

    /** A transport-stream packet on PID 0x100 whose adaptation field carries a PCR of [ms]. */
    private fun pcrPacket(ms: Long): ByteArray {
        val p = ByteArray(BurstSkip.PACKET)
        p[0] = 0x47
        p[1] = 0x01
        p[2] = 0x00
        p[3] = 0x30 // adaptation field and payload
        p[4] = 7
        p[5] = 0x10 // PCR present
        val base = ms * 90
        p[6] = (base shr 25).toByte()
        p[7] = (base shr 17).toByte()
        p[8] = (base shr 9).toByte()
        p[9] = (base shr 1).toByte()
        p[10] = ((base and 1) shl 7).toByte()
        return p
    }
}
