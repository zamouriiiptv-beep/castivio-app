package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Test

/** How fast a live channel plays to stay near the broadcast. */
class LiveCatchUpTest {

    @Test
    fun `twenty seconds behind plays a little faster`() {
        assertEquals(LiveCatchUp.FAST, LiveCatchUp.speedFor(20_000, LiveCatchUp.NORMAL, stalls = 0), 0f)
    }

    @Test
    fun `at the target it plays at normal speed`() {
        assertEquals(LiveCatchUp.NORMAL, LiveCatchUp.speedFor(4_000, LiveCatchUp.FAST, stalls = 0), 0f)
        assertEquals(LiveCatchUp.NORMAL, LiveCatchUp.speedFor(2_000, LiveCatchUp.FAST, stalls = 0), 0f)
    }

    @Test
    fun `between the target and the start it keeps what it was doing`() {
        assertEquals(LiveCatchUp.FAST, LiveCatchUp.speedFor(5_500, LiveCatchUp.FAST, stalls = 0), 0f)
        assertEquals(LiveCatchUp.NORMAL, LiveCatchUp.speedFor(5_500, LiveCatchUp.NORMAL, stalls = 0), 0f)
    }

    @Test
    fun `a connection that stopped twice keeps its seconds`() {
        assertEquals(LiveCatchUp.NORMAL, LiveCatchUp.speedFor(20_000, LiveCatchUp.FAST, stalls = 2), 0f)
        assertEquals(LiveCatchUp.FAST, LiveCatchUp.speedFor(20_000, LiveCatchUp.NORMAL, stalls = 1), 0f)
    }

    @Test
    fun `the speed is one the ear does not notice`() {
        assert(LiveCatchUp.FAST <= 1.08f)
    }
}
