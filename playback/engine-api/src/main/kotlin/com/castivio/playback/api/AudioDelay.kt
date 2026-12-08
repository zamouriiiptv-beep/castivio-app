package com.castivio.playback.api

/**
 * The sound's delay against the picture (owner, 2026-12-08, `design/mockups/audio-sync-ar.png`): from half a second early
 * to half a second late, in steps of 20 ms. Positive holds the sound back -- for a channel whose sound runs ahead of its
 * picture -- and negative brings it forward, for a soundbar or wireless headphones that hold it back themselves.
 *
 * Pure: the panel steps it, the player keeps it, the engine shifts its clock by it.
 */
object AudioDelay {
    const val MAX_MS = 500
    const val STEP_MS = 20

    /** How many steps there are each side of none: the panel's track runs from -[STEPS] to +[STEPS]. */
    const val STEPS = MAX_MS / STEP_MS

    /** [ms] on a step and within the range: what is kept and what the engine is given. */
    fun clamped(ms: Int): Int {
        val bounded = ms.coerceIn(-MAX_MS, MAX_MS)
        val steps = (bounded + STEP_MS / 2).floorDiv(STEP_MS)
        return (steps * STEP_MS).coerceIn(-MAX_MS, MAX_MS)
    }

    /** The delay as the panel writes it: `0 ms`, `+120 ms`, `-60 ms`. */
    fun label(ms: Int): String = if (ms > 0) "+$ms ms" else "$ms ms"
}
