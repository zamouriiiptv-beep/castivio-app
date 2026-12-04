package com.castivio.domain

/**
 * Whether this device keeps up with the picture adjusted on its graphics chip (owner, 2026-12-01; the levels are the
 * viewer's since 2026-12-04, see [PictureAdjustments]).
 *
 * [allowed] is true until an adjusted picture was found dropping frames on the device, after which every opening plays
 * the provider's picture and the player's Picture panel says the device cannot adjust it -- a finer picture is not worth a
 * jerky one. Kept apart from the levels, so that a viewer who moves them again is not turning back on a device that could
 * not keep up.
 */
interface PictureSharpening {
    fun allowed(): Boolean
    fun refuse()

    /** Never adjusts: what a player with nowhere to keep the verdict -- a test -- has. */
    object Never : PictureSharpening {
        override fun allowed(): Boolean = false
        override fun refuse() = Unit
    }
}
