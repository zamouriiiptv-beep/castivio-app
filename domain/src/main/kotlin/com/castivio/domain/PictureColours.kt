package com.castivio.domain

/**
 * The picture's colours: the provider's own (the default, owner 2026-12-01), or vivid -- saturation and contrast up a
 * little -- when the viewer chooses it in the player's settings.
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
