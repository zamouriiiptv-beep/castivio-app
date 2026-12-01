package com.castivio.domain

/**
 * Whether the picture is sharpened on the device's graphics chip (owner, 2026-12-01).
 *
 * [on] is the viewer's: automatic until they turn it off in the player's settings, to compare with their own eyes.
 * [allowed] is the device's: true until a sharpened picture was found dropping frames on it, after which every opening
 * plays the picture as it comes -- a sharper picture is not worth a jerky one. The two are kept apart so that a viewer
 * who turns it back on is not turning back on a device that could not keep up.
 */
interface PictureSharpening {
    fun on(): Boolean
    fun setOn(on: Boolean)
    fun allowed(): Boolean
    fun refuse()

    /** Never sharpens: what a player with nowhere to keep it -- a test -- has. */
    object Never : PictureSharpening {
        override fun on(): Boolean = false
        override fun setOn(on: Boolean) = Unit
        override fun allowed(): Boolean = false
        override fun refuse() = Unit
    }
}
