package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioDelayTest {

    @Test
    fun `a delay is kept on a step of 20 ms`() {
        assertEquals(120, AudioDelay.clamped(120))
        assertEquals(120, AudioDelay.clamped(129))
        assertEquals(140, AudioDelay.clamped(131))
        assertEquals(-60, AudioDelay.clamped(-61))
        assertEquals(0, AudioDelay.clamped(-9))
    }

    @Test
    fun `a delay never passes half a second either way`() {
        assertEquals(500, AudioDelay.clamped(900))
        assertEquals(-500, AudioDelay.clamped(-2_000))
        assertEquals(25, AudioDelay.STEPS)
    }

    @Test
    fun `a delay is written with its sign and its unit`() {
        assertEquals("0 ms", AudioDelay.label(0))
        assertEquals("+120 ms", AudioDelay.label(120))
        assertEquals("-60 ms", AudioDelay.label(-60))
    }
}
