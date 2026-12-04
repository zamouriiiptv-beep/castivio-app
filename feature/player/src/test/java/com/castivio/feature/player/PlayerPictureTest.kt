package com.castivio.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

/** How the Picture panel's keys and track read, in both directions of text: pure, so no screen is asked. */
class PlayerPictureTest {

    @Test
    fun `the key toward the end of the reading raises a level`() {
        assertEquals(1, stepFor(rightKey = true, rtl = false))
        assertEquals(-1, stepFor(rightKey = false, rtl = false))
        assertEquals(1, stepFor(rightKey = false, rtl = true))
        assertEquals(-1, stepFor(rightKey = true, rtl = true))
    }

    @Test
    fun `a level about nought is nought at the middle of its track`() {
        assertEquals(0, levelAtShare(0.5f, rtl = false, min = -50, max = 50))
        assertEquals(0, levelAtShare(0.5f, rtl = true, min = -50, max = 50))
    }

    @Test
    fun `the track rises toward the end of the reading`() {
        assertEquals(50, levelAtShare(1f, rtl = false, min = -50, max = 50))
        assertEquals(-50, levelAtShare(1f, rtl = true, min = -50, max = 50))
        assertEquals(10, levelAtShare(0f, rtl = true, min = 0, max = 10))
    }

    @Test
    fun `a finger past the track's ends is held at them`() {
        assertEquals(0, levelAtShare(-0.4f, rtl = false, min = 0, max = 10))
        assertEquals(10, levelAtShare(1.7f, rtl = false, min = 0, max = 10))
    }
}
