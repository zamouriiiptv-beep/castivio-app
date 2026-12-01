package com.castivio.domain

/**
 * How the picture is brought to the screen (Settings → Player, owner, 2026-12-01). Both on until the viewer turns them off.
 *
 *  - [matchFrameRate]: the screen is set to the channel's own rate -- 50 for 25 or 50 frames a second, 60 for 30 or 60 -- so
 *    every frame is shown for the same time. A football match at 50 frames on a 60 Hz screen shows some frames twice and
 *    the ball moves in small jerks; this is what takes them away.
 *  - [highestQuality]: a channel offered at several qualities plays at its highest from the start, rather than beginning
 *    low and climbing as the connection proves itself.
 */
interface PlaybackQualitySettings {
    fun matchFrameRate(): Boolean
    fun highestQuality(): Boolean
    fun setMatchFrameRate(on: Boolean)
    fun setHighestQuality(on: Boolean)

    /** Neither: what a player with no Settings behind it -- a test -- has, which plays as it always did. */
    object Off : PlaybackQualitySettings {
        override fun matchFrameRate(): Boolean = false
        override fun highestQuality(): Boolean = false
        override fun setMatchFrameRate(on: Boolean) = Unit
        override fun setHighestQuality(on: Boolean) = Unit
    }
}
