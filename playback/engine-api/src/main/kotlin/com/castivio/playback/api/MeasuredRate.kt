package com.castivio.playback.api

/**
 * A rate worked out from two readings of a counter that only goes up, for the figures a
 * stream does not declare (owner, 2026-12-01).
 *
 * Most IPTV channels are a transport stream that states neither its frame rate nor its
 * bitrate, so the statistics panel used to show a dash for both. They are measured instead,
 * from counters the engine already keeps, and only while the panel is open: each reading is
 * the counter and the span it is measured against, and the rate is the change in one over
 * the change in the other, across at least [minSpan].
 *
 *  - The **frame rate** is frames rendered against the clock.
 *  - The **bitrate** is bytes received against the *media* time they carry -- how far the
 *    buffered position moved -- not against the clock. A buffer still filling receives faster
 *    than it plays, and the clock would report the network's speed rather than the stream's.
 *
 * A counter that goes backwards, or a span that does, is a new stream: the reading becomes
 * the new start and the last rate is forgotten, so one channel's figure is never shown for the
 * next. Pure, and not thread-safe: the engine reads it where it reads the player.
 */
class MeasuredRate(private val minSpan: Long) {

    private var startCount = -1L
    private var startSpan = 0L
    private var last: Double? = null

    /**
     * Folds in one reading and returns the rate per unit of span -- per millisecond, as the
     * caller's span is milliseconds -- or null while nothing has been measured yet.
     */
    fun read(count: Long, span: Long): Double? {
        if (startCount < 0 || count < startCount || span < startSpan) {
            startCount = count
            startSpan = span
            last = null
            return null
        }
        val elapsed = span - startSpan
        if (elapsed >= minSpan) {
            last = (count - startCount).toDouble() / elapsed
            startCount = count
            startSpan = span
        }
        return last
    }

    /** Forgets everything: the next reading starts a new measurement. */
    fun reset() {
        startCount = -1L
        startSpan = 0L
        last = null
    }
}

/** Frames rendered per second, from [MeasuredRate.read] of a frame count against the clock in ms. */
fun Double.perSecond(): Double = this * 1_000.0

/** Bits per second, from [MeasuredRate.read] of a byte count against media time in ms. */
fun Double.bytesPerMsToBps(): Long = (this * 8_000.0).toLong()
