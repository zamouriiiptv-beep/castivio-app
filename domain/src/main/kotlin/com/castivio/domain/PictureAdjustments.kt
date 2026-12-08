package com.castivio.domain

/**
 * The viewer's own adjustment of the picture, kept between launches and applied to every channel and film
 * (owner, 2026-12-04): the four levels of the player's Picture panel. Every level at 0 is the provider's picture, the
 * default. The ranges are the playback contract's (`PictureLevels`); a store hands back what it was given.
 */
interface PictureAdjustments {
    fun load(): PictureChoice
    fun save(choice: PictureChoice)

    /**
     * Whether the picture pass stays set up on every opening, the provider's picture included (owner, 2026-12-04): once a
     * viewer has chosen anything but the provider's picture, every later change is made on the pass already drawing,
     * without the channel opening again. A viewer who never did keeps the device's own path, tunneling and all.
     */
    fun passKept(): Boolean = false

    /** A level other than the provider's was chosen: the pass is kept from now on. See [passKept]. */
    fun keepPass() = Unit

    /** The provider's picture, always: what a player with nowhere to keep the levels -- a test -- has. */
    object Provider : PictureAdjustments {
        override fun load(): PictureChoice = PictureChoice()
        override fun save(choice: PictureChoice) = Unit
    }
}

/** The levels as the viewer left them, and their eye care. All 0: the provider's picture. */
data class PictureChoice(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val sharpness: Int = 0,
    val gamma: Int = 0,
    val eyeCare: Int = 0,
)
