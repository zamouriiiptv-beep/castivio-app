package com.castivio.feature.player

import com.castivio.playback.api.PlaybackSample
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the statistics panel warns about, from one reading. */
class StatWarningsTest {

    private val good = PlaybackSample(width = 1920, height = 1080, interlaced = false, bufferedMs = 9_000, droppedFrames = 0, startupMs = 1_200)

    @Test
    fun `a full HD channel playing well has nothing to warn about`() {
        assertEquals(emptyList<StatWarning>(), statWarnings(good))
        assertEquals(emptyList<StatWarning>(), statWarnings(null))
    }

    @Test
    fun `a 720 channel is warned about with its height`() {
        assertEquals(listOf(StatWarning.Low(720)), statWarnings(good.copy(width = 1280, height = 720)))
    }

    @Test
    fun `an interlaced picture is warned about, and an unknown one is not`() {
        assertEquals(listOf(StatWarning.Interlaced), statWarnings(good.copy(interlaced = true)))
        assertEquals(emptyList<StatWarning>(), statWarnings(good.copy(interlaced = null)))
    }

    @Test
    fun `dropped frames are warned about with their count`() {
        assertEquals(listOf(StatWarning.Dropped(12)), statWarnings(good.copy(droppedFrames = 12)))
    }

    @Test
    fun `a short buffer is warned about only once the picture has started`() {
        assertEquals(listOf(StatWarning.Starved), statWarnings(good.copy(bufferedMs = 400)))
        assertEquals(emptyList<StatWarning>(), statWarnings(good.copy(bufferedMs = 400, startupMs = null)))
    }

    /** The backup engine reports no buffer, and its 0 is unknown: no "slower than the stream" over a channel that plays. */
    @Test
    fun `a buffer the engine did not measure is not warned about`() {
        assertEquals(emptyList<StatWarning>(), statWarnings(good.copy(bufferedMs = 0, bufferKnown = false)))
    }

    @Test
    fun `one stop is not warned about, two are`() {
        assertEquals(emptyList<StatWarning>(), statWarnings(good.copy(stalls = 1)))
        assertEquals(listOf(StatWarning.Stalled(2)), statWarnings(good.copy(stalls = 2)))
    }

    @Test
    fun `the warnings come in the panel's order`() {
        val all = good.copy(height = 576, interlaced = true, droppedFrames = 3, stalls = 4, bufferedMs = 0)
        assertEquals(
            listOf(StatWarning.Low(576), StatWarning.Interlaced, StatWarning.Dropped(3), StatWarning.Stalled(4), StatWarning.Starved),
            statWarnings(all),
        )
    }
}
