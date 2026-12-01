package com.castivio.playback.api

import kotlin.math.abs
import kotlin.math.roundToInt

/** One of the screen's modes, as the platform lists them: its id, its size in pixels and its refresh rate. */
data class ScreenMode(val id: Int, val width: Int, val height: Int, val refreshHz: Float)

/**
 * Which of the screen's modes shows a channel's frames evenly (Settings → Player, owner, 2026-12-01).
 *
 * A frame is shown evenly when the screen refreshes a whole number of times per frame: 50 Hz for 25 or 50 frames a second,
 * 60 Hz for 30 or 60, 24 Hz (or 48) for a film's 24. A 50-frame match on a 60 Hz screen shows one frame in five twice, and
 * the ball moves in small jerks; on a 50 Hz screen it does not. The size is never changed: only modes the size of the one in
 * use are considered, so the picture is not rescaled and the television does not re-time its panel for nothing.
 *
 * Pure: the player hands it the platform's modes and the channel's rate, and sets what it returns.
 */
object RefreshMatch {

    /** The rates channels and films are made at. A measured rate is read as the nearest of these, or as none. */
    private val STANDARD = floatArrayOf(23.976f, 24f, 25f, 29.97f, 30f, 47.952f, 48f, 50f, 59.94f, 60f)

    /** How far a measured rate may stray from a standard one: a second's counting is never exact. */
    private const val MEASURE_TOLERANCE = 1.2f

    /** How close a refresh has to be to a whole number of frames: 59.94 Hz shows 60 frames evenly, 60.5 Hz does not. */
    private const val CADENCE_TOLERANCE = 0.0015f

    /** The refresh a television is happiest at; among equal choices the one nearest it is taken. */
    private const val PREFERRED_HZ = 60f

    /** The standard rate [measured] is, or null when it is none of them -- a stream still settling, or a strange one. */
    fun standardRate(measured: Float): Float? {
        if (measured <= 0f) return null
        val nearest = STANDARD.minBy { abs(it - measured) }
        return nearest.takeIf { abs(it - measured) <= MEASURE_TOLERANCE }
    }

    /**
     * The id of the mode to ask for, for frames at [frameRate] on a screen now in [current]: [current]'s own when it already
     * shows them evenly, another mode of the same size when one does, and null when none does -- the screen is then left
     * as the viewer's system set it.
     */
    fun pick(current: ScreenMode, modes: List<ScreenMode>, frameRate: Float): Int? {
        if (frameRate <= 0f) return null
        if (even(current.refreshHz, frameRate)) return current.id
        return modes
            .filter { it.width == current.width && it.height == current.height && even(it.refreshHz, frameRate) }
            .minByOrNull { abs(it.refreshHz - PREFERRED_HZ) }
            ?.id
    }

    /** Whether a screen at [refreshHz] shows every frame at [frameRate] for the same number of refreshes. */
    fun even(refreshHz: Float, frameRate: Float): Boolean {
        val ratio = refreshHz / frameRate
        val whole = ratio.roundToInt()
        return whole >= 1 && abs(ratio - whole) / whole <= CADENCE_TOLERANCE
    }
}
