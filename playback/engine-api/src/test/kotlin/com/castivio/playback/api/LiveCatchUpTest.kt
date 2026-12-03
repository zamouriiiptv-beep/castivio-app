package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Test

/** How fast a live channel plays to stay its cushion behind the broadcast, and how the cushion follows the network. */
class LiveCatchUpTest {

    private val cushion = 1_500L

    @Test
    fun `twenty seconds behind plays a little faster`() {
        assertEquals(LiveCatchUp.FAST, LiveCatchUp.speedFor(20_000, LiveCatchUp.NORMAL, cushion), 0f)
    }

    @Test
    fun `three seconds behind is far enough to catch up`() {
        assertEquals(LiveCatchUp.FAST, LiveCatchUp.speedFor(3_000, LiveCatchUp.NORMAL, cushion), 0f)
    }

    @Test
    fun `at the cushion it plays at normal speed`() {
        assertEquals(LiveCatchUp.NORMAL, LiveCatchUp.speedFor(1_500, LiveCatchUp.FAST, cushion), 0f)
    }

    @Test
    fun `too near the broadcast plays a little slower, to build the cushion`() {
        assertEquals(LiveCatchUp.SLOW, LiveCatchUp.speedFor(300, LiveCatchUp.NORMAL, cushion), 0f)
        assertEquals(LiveCatchUp.NORMAL, LiveCatchUp.speedFor(1_600, LiveCatchUp.SLOW, cushion), 0f)
    }

    @Test
    fun `between the bounds it keeps what it was doing`() {
        assertEquals(LiveCatchUp.FAST, LiveCatchUp.speedFor(2_500, LiveCatchUp.FAST, cushion), 0f)
        assertEquals(LiveCatchUp.NORMAL, LiveCatchUp.speedFor(2_500, LiveCatchUp.NORMAL, cushion), 0f)
        assertEquals(LiveCatchUp.SLOW, LiveCatchUp.speedFor(1_000, LiveCatchUp.SLOW, cushion), 0f)
    }

    @Test
    fun `the speeds are ones the ear does not notice`() {
        assert(LiveCatchUp.FAST <= 1.08f)
        assert(LiveCatchUp.SLOW >= 0.94f)
    }

    @Test
    fun `a stop raises the cushion a level at a time, to twenty seconds at most`() {
        val c = LiveCushion("mobile", 0, CushionMemory())
        assertEquals(1_500, c.cushionMs)
        c.stalled(10)
        assertEquals(5_000, c.cushionMs)
        repeat(5) { c.stalled(20) }
        assertEquals(20_000, c.cushionMs)
    }

    @Test
    fun `three calm minutes bring it down a level`() {
        val c = LiveCushion("mobile", 0, CushionMemory())
        c.stalled(0)
        c.stalled(0)
        c.tick(LiveCushion.CALM_MS - 1)
        assertEquals(10_000, c.cushionMs)
        c.tick(LiveCushion.CALM_MS)
        assertEquals(5_000, c.cushionMs)
        c.tick(2 * LiveCushion.CALM_MS)
        assertEquals(1_500, c.cushionMs)
        c.tick(9 * LiveCushion.CALM_MS)
        assertEquals(1_500, c.cushionMs)
    }

    @Test
    fun `each kind of network starts where it last needed`() {
        val memory = CushionMemory()
        LiveCushion("mobile", 0, memory).apply { stalled(0); stalled(0) }
        assertEquals(10_000, LiveCushion("mobile", 0, memory).cushionMs)
        assertEquals(1_500, LiveCushion("wifi", 0, memory).cushionMs)
    }
}
