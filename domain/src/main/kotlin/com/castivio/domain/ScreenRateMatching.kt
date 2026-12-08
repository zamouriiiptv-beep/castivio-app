package com.castivio.domain

/**
 * Whether the player sets the screen to the channel's frame rate -- 50 Hz for a 50-frame match, 60 for 60, 24 for a film.
 *
 * On by default: the motion is even for it. Some televisions go black for a second or two at every change of rate, and
 * their owner turns it off (Settings → Player, owner, 2026-12-08); the screen then stays at the rate the system set.
 */
interface ScreenRateMatching {
    fun on(): Boolean

    fun set(on: Boolean)

    /** Always on, kept nowhere: what a player or a screen with nowhere to keep the choice -- a test -- has. */
    object Always : ScreenRateMatching {
        override fun on(): Boolean = true
        override fun set(on: Boolean) = Unit
    }
}
