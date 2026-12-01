package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which of the screen's modes shows a channel's frames evenly. */
class RefreshMatchTest {

    private val tv60 = ScreenMode(1, 1920, 1080, 60f)
    private val tv50 = ScreenMode(2, 1920, 1080, 50f)
    private val tv24 = ScreenMode(3, 1920, 1080, 24f)
    private val uhd50 = ScreenMode(4, 3840, 2160, 50f)
    private val television = listOf(tv60, tv50, tv24, uhd50)

    @Test
    fun `a fifty-frame match on a sixty hertz set asks for fifty`() {
        assertEquals(tv50.id, RefreshMatch.pick(tv60, television, 50f))
    }

    @Test
    fun `a twenty-five frame channel is shown evenly at fifty`() {
        assertEquals(tv50.id, RefreshMatch.pick(tv60, television, 25f))
    }

    @Test
    fun `a mode that already shows the frames evenly is kept`() {
        assertEquals(tv60.id, RefreshMatch.pick(tv60, television, 30f))
        assertEquals(tv60.id, RefreshMatch.pick(tv60, television, 59.94f))
    }

    @Test
    fun `the size is never changed for a rate`() {
        val onlyUhd = listOf(tv60, uhd50)
        assertNull(RefreshMatch.pick(tv60, onlyUhd, 50f))
    }

    @Test
    fun `a phone with nothing to match is left alone`() {
        val phone = listOf(ScreenMode(1, 2340, 1080, 60f), ScreenMode(2, 2340, 1080, 120f))
        assertNull(RefreshMatch.pick(phone[0], phone, 50f))
        assertEquals(1, RefreshMatch.pick(phone[0], phone, 30f))
    }

    @Test
    fun `a film's twenty-four frames go to twenty-four hertz`() {
        assertEquals(tv24.id, RefreshMatch.pick(tv60, television, 23.976f))
    }

    @Test
    fun `a measured rate is read as the standard rate nearest it`() {
        assertEquals(50f, RefreshMatch.standardRate(49.6f)!!, 0f)
        assertEquals(25f, RefreshMatch.standardRate(25.4f)!!, 0f)
        assertNull(RefreshMatch.standardRate(40f))
        assertNull(RefreshMatch.standardRate(0f))
    }

    @Test
    fun `an even cadence is a whole number of refreshes a frame`() {
        assertTrue(RefreshMatch.even(50f, 25f))
        assertTrue(RefreshMatch.even(59.94f, 29.97f))
        assertFalse(RefreshMatch.even(60f, 50f))
        assertFalse(RefreshMatch.even(60f, 25f))
    }
}
