package com.castivio.playback.api

/**
 * The viewer's own adjustment of the picture, made on the device's graphics chip and not on the television
 * (owner, 2026-12-04, `design/mockups/picture-adjust-ar.png`). **Every level at 0 is the provider's picture**, drawn as
 * it came: the default, and what the Reset row returns to.
 *
 * [brightness], [contrast] and [saturation] run from -[RANGE] to +[RANGE] about 0; [sharpness] from 0 to [SHARPNESS_MAX],
 * 0 being none. The amounts the graphics chip applies are worked out here, so the engine draws numbers and decides none.
 */
data class PictureLevels(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val sharpness: Int = 0,
) {
    /** Anything other than the provider's picture: the graphics chip has work to do. */
    val adjusted: Boolean get() = this != PROVIDER

    /** The same levels held inside their ranges: a store or a key held down never asks for more than the chip is given. */
    fun clamped(): PictureLevels = PictureLevels(
        brightness = brightness.coerceIn(-RANGE, RANGE),
        contrast = contrast.coerceIn(-RANGE, RANGE),
        saturation = saturation.coerceIn(-RANGE, RANGE),
        sharpness = sharpness.coerceIn(0, SHARPNESS_MAX),
    )

    /** Added to each colour, out of 1: a quarter of the range at either end, enough to lift a dark film without washing it. */
    val brightnessOffset: Float get() = brightness.toFloat() / RANGE * BRIGHTNESS_SPAN

    /** The contrast's factor about mid-grey: from half to one and a half. */
    val contrastFactor: Float get() = 1f + contrast.toFloat() / RANGE * CONTRAST_SPAN

    /** The saturation's factor: from grey (0) to twice the colour. */
    val saturationFactor: Float get() = 1f + saturation.toFloat() / RANGE

    /** How hard a real edge is pushed from its surroundings: 5 is the strength the automatic sharpening had. */
    val sharpenAmount: Float get() = sharpness.toFloat() / SHARPNESS_MAX * SHARPEN_AT_MAX

    companion object {
        /** The provider's picture. */
        val PROVIDER = PictureLevels()

        const val RANGE = 50
        const val SHARPNESS_MAX = 10

        private const val BRIGHTNESS_SPAN = 0.25f
        private const val CONTRAST_SPAN = 0.5f
        private const val SHARPEN_AT_MAX = 1.6f
    }
}

/**
 * The ready-made pictures at the top of the Picture panel (owner, 2026-12-04, `design/mockups/picture-presets-ar.png`).
 * One press sets the four levels; a level moved after it leaves none of them chosen -- the viewer's own, "custom".
 * [STANDARD] is the provider's picture, the default. The levels are a first guess, to be set on the owner's screen.
 */
enum class PicturePreset(val levels: PictureLevels) {
    STANDARD(PictureLevels.PROVIDER),
    CINEMA(PictureLevels(brightness = -5, contrast = 10, saturation = -5, sharpness = 0)),
    SPORTS(PictureLevels(brightness = 5, contrast = 8, saturation = 15, sharpness = 4)),
    VIVID(PictureLevels(brightness = 0, contrast = 10, saturation = 25, sharpness = 2)),
    ;

    companion object {
        /** The preset these levels are exactly, or null for levels of the viewer's own. */
        fun of(levels: PictureLevels): PicturePreset? = entries.firstOrNull { it.levels == levels }
    }
}
