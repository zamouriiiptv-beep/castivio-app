package com.castivio.playback.api

/**
 * How fast a live channel plays so that it stays the right distance behind the broadcast (owner, 2026-12-01; the distance
 * chosen by the network, owner, 2026-12-03 -- see [LiveCushion]).
 *
 * A provider's server answers a new connection with the last seconds it holds -- twenty, on the streams measured -- and a
 * live transport stream cannot be jumped forward inside its own buffer, so the distance is kept the only way it can be:
 * by playing a little faster than real time, [FAST], when too far behind, and a little slower, [SLOW], when too near --
 * neither of which the eye or the ear notices, the sound keeping its pitch. Slower is how a cushion is built: a live
 * stream comes at the broadcast's pace, and only a player that takes it more slowly holds more of it.
 *
 * Pure: the engine reads how far behind it is and the cushion it is to keep, and sets what this returns.
 */
object LiveCatchUp {
    const val NORMAL = 1f
    const val FAST = 1.06f
    const val SLOW = 0.95f

    /** How far past the cushion a channel may drift before it catches up: so that it does not flutter. */
    const val CATCH_UP_PAST_MS = 1_500L

    /** How far short of the cushion it may fall before it slows to build it. */
    const val BUILD_UNDER_MS = 1_000L

    fun speedFor(behindMs: Long, current: Float, cushionMs: Long): Float = when {
        behindMs >= cushionMs + CATCH_UP_PAST_MS -> FAST
        behindMs <= cushionMs - BUILD_UNDER_MS -> SLOW
        current == FAST && behindMs <= cushionMs -> NORMAL
        current == SLOW && behindMs >= cushionMs -> NORMAL
        else -> current
    }
}

/**
 * The seconds a live channel holds against the network failing it, chosen by the network itself (owner, 2026-12-03:
 * "the app decides by itself").
 *
 * Held seconds are seconds behind the broadcast -- a live stream cannot be held ahead of what has happened -- so the
 * cushion starts small, [LEVELS_MS] first, near the broadcast; a stop to load more says the network needs more, and the
 * cushion goes up a level; [CALM_MS] without one says it needs less, and it comes down a level. What a network needed is
 * remembered for that kind of network -- see [CushionMemory] -- so a mobile line that needed ten seconds yesterday starts
 * at ten today, and the Wi-Fi at home stays near the broadcast.
 */
class LiveCushion(private val network: String, startedAtMs: Long, private val memory: CushionMemory = CushionMemory) {

    private var level = memory.levelFor(network)
    private var changedAtMs = startedAtMs

    /** The seconds to hold now. */
    val cushionMs: Long get() = LEVELS_MS[level]

    /** The picture stopped to load more, at [nowMs]: the network needs a bigger cushion. */
    fun stalled(nowMs: Long) {
        if (level < LEVELS_MS.lastIndex) level++
        changedAtMs = nowMs
        memory.remember(network, level)
    }

    /** Time went by with the picture playing: after [CALM_MS] of it the cushion comes down a level. */
    fun tick(nowMs: Long) {
        if (level > 0 && nowMs - changedAtMs >= CALM_MS) {
            level--
            changedAtMs = nowMs
            memory.remember(network, level)
        }
    }

    companion object {
        /** A second and a half near the broadcast, then five, ten and twenty seconds for a network that keeps failing. */
        val LEVELS_MS = longArrayOf(1_500L, 5_000L, 10_000L, 20_000L)

        /** Three minutes without a stop, and the cushion comes down a level. */
        const val CALM_MS = 3L * 60 * 1000
    }
}

/** The cushion each kind of network last needed, for as long as the app runs. */
open class CushionMemory {
    private val levels = HashMap<String, Int>()

    @Synchronized
    open fun levelFor(network: String): Int = levels[network] ?: 0

    @Synchronized
    open fun remember(network: String, level: Int) {
        levels[network] = level
    }

    companion object Shared : CushionMemory()
}
