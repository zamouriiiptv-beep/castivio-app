package com.castivio.playback.api

/**
 * The kinds of picture this device's own decoder has already failed on, so the primary engine stops paying for the
 * same failure with every film (owner, 2026-12-11).
 *
 * Scary Movie and Other Mommy are 4K HEVC 10-bit. The phone's decoder says it can do them, accepts them, and fails
 * two seconds later, and the film then plays on the backup engine. The first failure is the evidence; after it, a film
 * of the same kind is handed to the backup the moment its picture is known, before the decoder is even built.
 *
 * Only 4K pictures are learnt: a smaller one that fails is a broken stream far more often than a limit of the device.
 * The memory is kept per installed version of the app, so an update -- which is when the decoder list or Castivio's
 * own handling may have changed -- tries the decoder again.
 */
open class DeviceLimits {
    private val beyond = HashSet<String>()
    private var keeper: Keeper? = null
    private var loaded = false

    /** Where the learnt kinds live between starts of the app. */
    interface Keeper {
        fun load(): Set<String>
        fun save(kinds: Set<String>)
    }

    @Synchronized
    open fun keepIn(keeper: Keeper) {
        if (this.keeper != null) return
        this.keeper = keeper
    }

    private fun load() {
        if (loaded) return
        val kept = keeper ?: return
        beyond += kept.load()
        loaded = true
    }

    /** Whether the decoder already failed on a picture of this [kind]. */
    @Synchronized
    open fun isBeyond(kind: String): Boolean {
        load()
        return kind in beyond
    }

    /** The decoder failed on a picture of this [kind]. */
    @Synchronized
    open fun learn(kind: String) {
        load()
        if (!beyond.add(kind)) return
        keeper?.save(HashSet(beyond))
    }

    companion object Shared : DeviceLimits() {
        /** The long edge from which a picture is 4K: a cropped cinema transfer such as 3832×1736 included. */
        const val UHD_LONG_EDGE = 3_000

        /**
         * The kind of a picture, by codec, depth and size, or null for a picture that is not learnt: not video, or
         * smaller than 4K. An unknown depth is its own kind, so a 10-bit failure never stands for an 8-bit film.
         */
        fun kindOf(mime: String?, width: Int, height: Int, bitDepth: Int?): String? {
            if (mime == null || !mime.startsWith("video/")) return null
            if (maxOf(width, height) < UHD_LONG_EDGE) return null
            val depth = when {
                bitDepth == null || bitDepth <= 0 -> "?"
                bitDepth > 8 -> "10"
                else -> "8"
            }
            return "${mime.lowercase()}|$depth|uhd"
        }
    }
}
