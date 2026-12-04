package com.castivio.domain

/**
 * The viewer's own adjustment of the picture, kept between launches and applied to every channel and film
 * (owner, 2026-12-04): the four levels of the player's Picture panel. Every level at 0 is the provider's picture, the
 * default. The ranges are the playback contract's (`PictureLevels`); a store hands back what it was given.
 */
interface PictureAdjustments {
    fun load(): PictureChoice
    fun save(choice: PictureChoice)

    /** The provider's picture, always: what a player with nowhere to keep the levels -- a test -- has. */
    object Provider : PictureAdjustments {
        override fun load(): PictureChoice = PictureChoice()
        override fun save(choice: PictureChoice) = Unit
    }
}

/** The four levels as the viewer left them. All 0: the provider's picture. */
data class PictureChoice(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val sharpness: Int = 0,
)
