package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleSpeedTest {

    @Test
    fun `a subtitle timed to 25 over a 23_976 film is stretched`() {
        val speed = SubtitleSpeed.between(25.0, 23.976)!!
        // An hour of the film is 57.5 minutes of a subtitle timed to the faster copy.
        assertEquals(3_452_544L, speed.subtitleTimeOf(3_600_000L))
        assertEquals("25", speed.subtitleRate)
        assertEquals("23.976", speed.filmRate)
    }

    @Test
    fun `a subtitle timed to 23_976 over a 25 film is shrunk`() {
        val speed = SubtitleSpeed.between(23.976, 25.0)!!
        assertEquals(3_753_754L, speed.subtitleTimeOf(3_600_000L))
    }

    @Test
    fun `the film's measured rate is taken for the rate it is close to`() {
        assertNotNull(SubtitleSpeed.between(25.0, 23.98))
        assertNotNull(SubtitleSpeed.between(24.0, 25.03))
    }

    @Test
    fun `nothing is corrected without both rates, at the same rate, or for a pair nobody makes`() {
        assertNull(SubtitleSpeed.between(null, 23.976))
        assertNull(SubtitleSpeed.between(25.0, null))
        assertNull(SubtitleSpeed.between(0.0, 25.0))
        assertNull(SubtitleSpeed.between(25.0, 25.0))
        assertNull(SubtitleSpeed.between(23.976, 24.0))
        assertNull(SubtitleSpeed.between(30.0, 25.0))
        assertNull(SubtitleSpeed.between(25.0, 29.97))
    }
}
