package com.castivio.playback.api

/**
 * How fast a live channel plays so that it stays near the broadcast (owner, 2026-12-01).
 *
 * A provider's server answers a new connection with the last seconds it holds -- twenty, on the streams measured --
 * and a player that plays them from the start is that far behind the broadcast for as long as the channel is open:
 * the neighbours shout before the goal is on the screen. A live transport stream cannot be jumped forward inside its
 * own buffer, so the player catches up the only way it can: it plays a little faster than real time, [FAST], which
 * neither the eye nor the ear notices (the sound keeps its pitch), until it is [TARGET_MS] behind, and then plays at
 * [NORMAL] again. It starts again only past [START_MS], so it does not flutter around the target.
 *
 * And it stops for good on a connection that cannot keep up: after [STALLS_TO_STOP] stops to load more, the seconds
 * held ahead are what keeps the picture going, and they are left to grow -- not spent on being early.
 *
 * Pure: the engine reads how far behind it is and how often it stopped, and sets what this returns.
 */
object LiveCatchUp {
    const val NORMAL = 1f
    const val FAST = 1.06f
    const val TARGET_MS = 4_000L
    const val START_MS = 7_000L
    const val STALLS_TO_STOP = 2

    fun speedFor(behindMs: Long, current: Float, stalls: Int): Float = when {
        stalls >= STALLS_TO_STOP -> NORMAL
        behindMs >= START_MS -> FAST
        behindMs <= TARGET_MS -> NORMAL
        else -> current
    }
}
