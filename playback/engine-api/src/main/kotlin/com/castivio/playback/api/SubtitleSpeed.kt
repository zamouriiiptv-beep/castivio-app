package com.castivio.playback.api

import kotlin.math.abs

/**
 * A downloaded subtitle timed to a copy that ran at another speed, and the correction (owner, 2026-12-09,
 * `design/mockups/subtitle-auto-sync-ar.png`).
 *
 * The common case is the PAL speed-up: a film shown at 25 frames a second runs 4% faster than its 23.976 or 24 cinema
 * copy, so a subtitle timed to one drifts against the other by a second every 25 -- in step at the start, two minutes
 * out at the end. The subtitle service says the rate each subtitle was timed to and the engine says the film's, so the
 * lookup is stretched by their ratio and the viewer never has to chase it.
 *
 * Only the known pairs are believed. The service's rate is an uploader's word and is often a default; corrected for a
 * pair nobody makes -- 23.976 against 24, which is a few seconds over a film -- the cure would be worse than the drift.
 */
data class SubtitleSpeed(val subtitleFps: Double, val filmFps: Double) {

    /** The two rates as people write them -- 25, 24, 23.976 -- worked out once, for the subtitle sheet to print. */
    val subtitleRate: String = written(subtitleFps)
    val filmRate: String = written(filmFps)

    /** Where in the subtitle's own time [filmMs] of the film falls. */
    fun subtitleTimeOf(filmMs: Long): Long = Math.round(filmMs * filmFps / subtitleFps)

    companion object {
        private const val PAL = 25.0
        private val CINEMA = doubleArrayOf(23.976, 24.0)
        private const val CLOSE = 0.02

        /**
         * The correction for a subtitle timed to [subtitleFps] over a film at [filmFps], or null where none is due: a
         * rate unknown on either side, the same rate, or a pair that is not 25 against a cinema rate.
         */
        fun between(subtitleFps: Double?, filmFps: Double?): SubtitleSpeed? {
            if (subtitleFps == null || filmFps == null || subtitleFps <= 0 || filmFps <= 0) return null
            val subtitle = known(subtitleFps) ?: return null
            val film = known(filmFps) ?: return null
            val palOnce = (subtitle == PAL) != (film == PAL)
            return if (palOnce) SubtitleSpeed(subtitle, film) else null
        }

        /** A rate with no trailing zeros, in the same digits in every language. */
        private fun written(fps: Double): String =
            java.math.BigDecimal(fps).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

        /** The rate [fps] is close to, of 25 and the cinema's two, or null for any other. */
        private fun known(fps: Double): Double? {
            if (abs(fps - PAL) < CLOSE * 5) return PAL
            return CINEMA.firstOrNull { abs(fps - it) < CLOSE }
        }
    }
}
