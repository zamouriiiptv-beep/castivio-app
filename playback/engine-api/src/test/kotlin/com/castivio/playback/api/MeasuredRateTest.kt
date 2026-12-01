package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The figures a stream does not declare, measured from two readings. */
class MeasuredRateTest {

    @Test
    fun `nothing is reported before the span has passed`() {
        val rate = MeasuredRate(minSpan = 1_000)
        assertNull(rate.read(count = 0, span = 0))
        assertNull(rate.read(count = 12, span = 500))
    }

    @Test
    fun `twenty-five frames a second reads as twenty-five`() {
        val rate = MeasuredRate(minSpan = 1_000)
        rate.read(count = 100, span = 10_000)
        assertEquals(25.0, rate.read(count = 150, span = 12_000)!!.perSecond(), 0.01)
    }

    @Test
    fun `the bitrate is the bytes over the media time they carry`() {
        val rate = MeasuredRate(minSpan = 1_000)
        rate.read(count = 0, span = 0)
        // Four seconds of media arrived in 2.5 MB: five megabits a second.
        assertEquals(5_000_000L, rate.read(count = 2_500_000, span = 4_000)!!.bytesPerMsToBps())
    }

    @Test
    fun `the last rate is kept between measurements`() {
        val rate = MeasuredRate(minSpan = 1_000)
        rate.read(count = 0, span = 0)
        val first = rate.read(count = 30, span = 1_000)
        assertEquals(first, rate.read(count = 40, span = 1_400))
    }

    @Test
    fun `a counter that goes back is a new stream and forgets the old figure`() {
        val rate = MeasuredRate(minSpan = 1_000)
        rate.read(count = 0, span = 0)
        rate.read(count = 50, span = 2_000)
        assertNull(rate.read(count = 3, span = 2_100))
        assertNull(rate.read(count = 10, span = 2_500))
    }

    @Test
    fun `a reset starts again`() {
        val rate = MeasuredRate(minSpan = 1_000)
        rate.read(count = 0, span = 0)
        rate.read(count = 50, span = 2_000)
        rate.reset()
        assertNull(rate.read(count = 60, span = 2_100))
    }
}
