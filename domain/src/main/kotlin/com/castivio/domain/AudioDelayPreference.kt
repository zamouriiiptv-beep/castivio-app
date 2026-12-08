package com.castivio.domain

/**
 * The sound's delay against the picture the viewer set, in milliseconds, kept for every channel and film (owner,
 * 2026-12-08): a soundbar or wireless headphones hold the sound back on everything, not on one channel.
 */
interface AudioDelayPreference {
    fun delayMs(): Int

    fun save(delayMs: Int)

    /** None, kept nowhere: what a player with nowhere to keep it -- a test -- has. */
    object None : AudioDelayPreference {
        override fun delayMs(): Int = 0
        override fun save(delayMs: Int) = Unit
    }
}
