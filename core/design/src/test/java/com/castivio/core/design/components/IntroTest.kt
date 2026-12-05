package com.castivio.core.design.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The startup mark, checked against the film that was approved.
 *
 * ## Why the arithmetic and not the frames
 *
 * Because the approval was of a timeline, and a timeline is numbers. Every
 * claim below is one of the beats the design states, and each is answered
 * in microseconds by a pure function that reads no clock and needs no device.
 *
 * What a rendered test would add on top is that the modifiers are attached,
 * which is one line of composition and the part that does not silently drift.
 * What it could not add is confidence about *timing* — this environment has no
 * device to iterate a frame-stepped animation against, and three attempts at
 * one on the licence screen's crossfade cost three CI rounds and proved
 * nothing.
 */
class IntroTest {

    /**
     * The first fifth of a second is black, and that is not "nearly black".
     *
     * It is the beat the whole thing rests on: a mark that begins fading up
     * from frame zero reads as a slow app, and one that arrives out of real
     * darkness reads as a deliberate one.
     */
    @Test
    fun `nothing at all is drawn for the first 200ms`() {
        for (t in 0L..200L step 20L) {
            val f = introFrame(t)
            assertEquals("the mark is visible at ${t}ms", 0f, f.markAlpha, 0f)
            assertEquals("the application shows at ${t}ms", 0f, f.appAlpha, 0f)
        }
    }

    /** 96% to 100%, and never past either end. */
    @Test
    fun `the mark scales from 96 to 100 percent and stops there`() {
        assertEquals(0.96f, introFrame(0L).markScale, 0.0005f)
        assertEquals(0.96f, introFrame(200L).markScale, 0.0005f)
        assertEquals(1.00f, introFrame(800L).markScale, 0.0005f)
        for (t in 800L..INTRO_MS step 25L) {
            assertEquals("the mark moved after it landed", 1f, introFrame(t).markScale, 0.0005f)
        }
    }

    /**
     * Full opacity at 620ms — before the scale settles, on purpose.
     *
     * Legible before it has finished moving is what stops a 600ms entrance
     * feeling like a 600ms wait.
     */
    @Test
    fun `the mark is fully opaque before it has finished settling`() {
        assertEquals(1f, introFrame(620L).markAlpha, 0.001f)
        assertTrue(
            "the mark reached full opacity at the same moment it stopped scaling",
            introFrame(620L).markScale < 1f,
        )
    }

    /**
     * The mark rises without ever going backwards.
     *
     * A decelerating curve should be monotonic; asserting it is how a future
     * change of easing to something with overshoot gets caught here rather than
     * on somebody's television, where an intro that flickers is unmissable.
     */
    @Test
    fun `the entrance never reverses`() {
        var previous = -1f
        for (t in 0L..800L step 10L) {
            val alpha = introFrame(t).markAlpha
            assertTrue("the mark dimmed at ${t}ms", alpha >= previous - 1e-6f)
            previous = alpha
        }
    }

    /** The mark is perfectly still through the hold: a logo that wobbles is not one. */
    @Test
    fun `the mark does not move or fade during the hold`() {
        for (t in 800L..2100L step 20L) {
            val f = introFrame(t)
            assertEquals("the mark faded at ${t}ms", 1f, f.markAlpha, 0.0005f)
            assertEquals("the mark moved at ${t}ms", 1f, f.markScale, 0.0005f)
        }
    }

    /**
     * The handover happens in the last tenth of a second and finishes exactly.
     *
     * `finished` is what the caller watches to stop composing the intro, so an
     * `appAlpha` that reached 0.999 and stopped would leave a transparent
     * full-screen box over the application eating every touch.
     */
    @Test
    fun `the application is handed over in the last 200ms, completely`() {
        assertEquals("the handover started early", 0f, introFrame(2100L).appAlpha, 0f)
        assertTrue("the handover had not begun by 2200ms", introFrame(2200L).appAlpha > 0f)
        assertEquals("the handover did not complete", 1f, introFrame(INTRO_MS).appAlpha, 0f)
        assertTrue("the intro never reports itself finished", introFrame(INTRO_MS).finished)
        assertTrue("the intro finished early", !introFrame(INTRO_MS - 1).finished)
    }

    /** And it takes the mark with it. */
    @Test
    fun `nothing of the intro is left when it is over`() {
        val f = introFrame(INTRO_MS)
        assertEquals(0f, f.markAlpha, 0f)
    }

    /**
     * A frame clock that overshoots does not produce a fifth beat.
     *
     * `withFrameNanos` is not guaranteed to land on 1200; a dropped frame can
     * deliver 1216 instead. Clamping is what makes that the same picture as
     * 1200 rather than an extrapolation past the end of the film.
     */
    @Test
    fun `an overshooting clock still lands on the last frame`() {
        assertEquals(introFrame(INTRO_MS), introFrame(INTRO_MS + 400L))
    }
}
