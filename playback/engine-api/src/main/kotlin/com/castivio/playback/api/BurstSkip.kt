package com.castivio.playback.api

/**
 * Where the seconds a provider's server sends first end, so a live channel can be shown from the moment of asking rather
 * than from before it (owner, 2026-12-03).
 *
 * A server answers a new connection with the last seconds it holds -- twenty-six, measured on the owner's subscription --
 * and sends them as fast as the line takes them; then it sends as the broadcast goes, a second a second. A player that
 * shows what it is given from the first byte is those seconds behind the broadcast for as long as the channel is open,
 * and so was every player it was measured beside. Read and not shown, they are gone in the time the line takes them.
 *
 * The stream says how much of the broadcast each stretch of it is: a transport stream carries its own clock, the PCR, a
 * few times a second. While the clock read advances faster than the wall clock, what is arriving is the held seconds;
 * once it advances at the wall clock's pace, it is the broadcast. Skipping stops there, or at [BUDGET_MS] whatever has
 * arrived -- a heavy channel on a slow line would take longer than a viewer waits, and what is not skipped is caught up
 * by [LiveCatchUp] -- or at once when the stream shows no clock in [NO_CLOCK_MS], which is not a stream this can read.
 *
 * Pure: the engine feeds it what it read and when, and asks whether to go on.
 */
class BurstSkip(private val startedAtMs: Long) {

    private val packet = ByteArray(PACKET)
    private var held = 0
    private var pcrPid = -1
    private var latestPcrMs = -1L

    private var windowWallMs = startedAtMs
    private var windowPcrMs = -1L

    /** How much of the broadcast was read and not shown, by the stream's own clock. */
    var skippedMs = 0L
        private set

    private var firstPcrMs = -1L
    private var done = false

    /** Bytes into the packet in hand: what is still to be read, and not shown, for the next one to begin a packet. */
    val partial: Int get() = held

    /** [count] bytes of [bytes] from [offset] were read at [nowMs]. True while the skipping goes on. */
    fun read(bytes: ByteArray, offset: Int, count: Int, nowMs: Long): Boolean {
        if (done) return false
        feed(bytes, offset, count)
        val elapsed = nowMs - startedAtMs
        done = when {
            elapsed >= BUDGET_MS -> true
            latestPcrMs < 0 -> elapsed >= NO_CLOCK_MS
            else -> caughtUp(nowMs)
        }
        return !done
    }

    /** Whether the last full window brought the broadcast at the wall clock's pace, or slower: the held seconds are behind. */
    private fun caughtUp(nowMs: Long): Boolean {
        if (windowPcrMs < 0) {
            windowPcrMs = latestPcrMs
            windowWallMs = nowMs
            return false
        }
        val wall = nowMs - windowWallMs
        if (wall < WINDOW_MS) return false
        val stream = latestPcrMs - windowPcrMs
        windowPcrMs = latestPcrMs
        windowWallMs = nowMs
        // A clock that went backwards -- it wrapped, or the server joined two feeds -- is no measure: stop.
        if (stream < 0) return true
        return stream * PACE_DENOMINATOR < wall * PACE_NUMERATOR
    }

    private fun feed(bytes: ByteArray, offset: Int, count: Int) {
        var i = offset
        val end = offset + count
        while (i < end) {
            // Finding the packet's start: a byte that is not the sync byte is passed over until one is.
            if (held == 0 && bytes[i] != SYNC) {
                i++
                continue
            }
            val take = minOf(PACKET - held, end - i)
            System.arraycopy(bytes, i, packet, held, take)
            held += take
            i += take
            if (held == PACKET) {
                readPcr()
                held = 0
            }
        }
    }

    private fun readPcr() {
        val control = (packet[3].toInt() shr 4) and 0x3
        if (control != 2 && control != 3) return
        val length = packet[4].toInt() and 0xFF
        if (length < 7) return
        if (packet[5].toInt() and 0x10 == 0) return
        val pid = ((packet[1].toInt() and 0x1F) shl 8) or (packet[2].toInt() and 0xFF)
        if (pcrPid < 0) pcrPid = pid
        if (pid != pcrPid) return
        val base = ((packet[6].toLong() and 0xFF) shl 25) or
            ((packet[7].toLong() and 0xFF) shl 17) or
            ((packet[8].toLong() and 0xFF) shl 9) or
            ((packet[9].toLong() and 0xFF) shl 1) or
            ((packet[10].toLong() and 0xFF) shr 7)
        latestPcrMs = base / PCR_TICKS_PER_MS
        if (firstPcrMs < 0) firstPcrMs = latestPcrMs
        skippedMs = (latestPcrMs - firstPcrMs).coerceAtLeast(0)
    }

    companion object {
        /** The most a channel's opening waits for the held seconds to go: two seconds (owner, 2026-12-03). */
        const val BUDGET_MS = 2_000L

        /** A stream with no clock in this long is not one this can read, and is shown as it comes. */
        const val NO_CLOCK_MS = 500L

        /** How long a stretch the pace is measured over: long enough for a few clock readings. */
        const val WINDOW_MS = 250L

        /** The broadcast's pace: the stream's clock advancing less than 1.2 times the wall clock's. */
        private const val PACE_NUMERATOR = 6L
        private const val PACE_DENOMINATOR = 5L

        const val PACKET = 188
        private const val SYNC = 0x47.toByte()
        private const val PCR_TICKS_PER_MS = 90L
    }
}
