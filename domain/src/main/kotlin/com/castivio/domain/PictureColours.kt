package com.castivio.domain

/**
 * The picture's colours: vivid -- saturation and contrast up a little -- by default (owner, 2026-12-02), or the provider's
 * own when the viewer chooses it in the player's settings. The default is the store's; [Natural] is what a test has.
 */
interface PictureColours {
    fun vivid(): Boolean
    fun setVivid(vivid: Boolean)

    /** The provider's own, always: what a player with nowhere to keep the choice -- a test -- has. */
    object Natural : PictureColours {
        override fun vivid(): Boolean = false
        override fun setVivid(vivid: Boolean) = Unit
    }
}
