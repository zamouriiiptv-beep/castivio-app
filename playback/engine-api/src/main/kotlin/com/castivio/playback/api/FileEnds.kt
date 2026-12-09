package com.castivio.playback.api

/**
 * The first and last [WINDOW] bytes of a film, and its size, kept from the reads the player makes anyway (owner,
 * 2026-12-09, `design/mockups/subtitle-auto-sync-ar.png`).
 *
 * They are what OpenSubtitles' file hash is made of, and the hash is what finds the subtitle timed to this very copy. A
 * film is opened by reading its start, and a film whose index is at its end -- most of them -- is read at its end too,
 * so both windows usually pass through the player before the viewer has asked for a subtitle at all. Nothing is ever
 * asked for to fill them: a film whose end was not read has no [complete] ends, and the search falls back to the name.
 *
 * One per open of a film. Pure and thread-safe: the reads arrive on the loader's thread and the hash is asked for on
 * another, and the copying rule is tested without a player.
 */
class FileEnds {

    private val head = ByteArray(WINDOW)
    private val tail = ByteArray(WINDOW)
    private var headFilled = 0
    private var tailFilled = 0
    private var headSeen = BooleanArray(0)
    private var tailSeen = BooleanArray(0)

    /** The film's whole size in bytes, once an answer has said it; null until then. */
    @get:Synchronized
    var size: Long? = null
        private set

    /** An answer said the film is [total] bytes. A different size later is another file: what was kept is dropped. */
    @Synchronized
    fun sized(total: Long) {
        if (total <= 0) return
        if (size == total) return
        size = total
        headFilled = 0
        tailFilled = 0
        headSeen = BooleanArray(WINDOW)
        tailSeen = BooleanArray(WINDOW)
    }

    /** [length] bytes of [bytes] from [offset] were read at [position] of the film. Only what falls in a window is kept. */
    @Synchronized
    fun read(position: Long, bytes: ByteArray, offset: Int, length: Int) {
        val total = size ?: return
        if (length <= 0 || total < 2L * WINDOW) return
        val end = position + length
        // The head: [0, WINDOW).
        if (position < WINDOW) {
            val from = position.toInt()
            val to = minOf(end, WINDOW.toLong()).toInt()
            for (at in from until to) {
                if (!headSeen[at]) {
                    head[at] = bytes[offset + (at - from)]
                    headSeen[at] = true
                    headFilled++
                }
            }
        }
        // The tail: [total - WINDOW, total).
        val tailStart = total - WINDOW
        if (end > tailStart) {
            val from = maxOf(position, tailStart)
            val to = minOf(end, total)
            var at = from
            while (at < to) {
                val inTail = (at - tailStart).toInt()
                if (!tailSeen[inTail]) {
                    tail[inTail] = bytes[offset + (at - position).toInt()]
                    tailSeen[inTail] = true
                    tailFilled++
                }
                at++
            }
        }
    }

    /** Whether both windows are whole: only then is there a hash to take. */
    @get:Synchronized
    val complete: Boolean get() = size != null && headFilled == WINDOW && tailFilled == WINDOW

    /** The first [WINDOW] bytes, or null until they are all kept. A copy. */
    @Synchronized
    fun head(): ByteArray? = if (complete) head.copyOf() else null

    /** The last [WINDOW] bytes, or null until they are all kept. A copy. */
    @Synchronized
    fun tail(): ByteArray? = if (complete) tail.copyOf() else null

    companion object {
        /** 64 KiB: OpenSubtitles' window, fixed by its specification. */
        const val WINDOW: Int = 64 * 1024
    }
}
