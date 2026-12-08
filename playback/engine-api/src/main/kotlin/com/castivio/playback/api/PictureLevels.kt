package com.castivio.playback.api

import kotlin.math.pow

/**
 * The viewer's own adjustment of the picture, made on the device's graphics chip and not on the television
 * (owner, 2026-12-04, `design/mockups/picture-adjust-ar.png`). **Every level at 0 is the provider's picture**, drawn as
 * it came: the default, and what the Reset row returns to.
 *
 * [brightness], [contrast] and [saturation] run from -[RANGE] to +[RANGE] about 0; [sharpness] from 0 to [SHARPNESS_MAX],
 * 0 being none; [gamma] from -[GAMMA_RANGE] to +[GAMMA_RANGE] about 0; [eyeCare] is 0 (none), 1 (light) or 2 (strong)
 * (owner, 2026-12-08, `design/mockups/picture-gamma-eye-ar.png`). The amounts the graphics chip applies are worked out here, so the engine draws numbers and decides none.
 */
data class PictureLevels(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val sharpness: Int = 0,
    val gamma: Int = 0,
    val eyeCare: Int = 0,
) {
    /** Anything other than the provider's picture: the graphics chip has work to do. */
    val adjusted: Boolean get() = this != PROVIDER

    /** The same levels held inside their ranges: a store or a key held down never asks for more than the chip is given. */
    fun clamped(): PictureLevels = PictureLevels(
        brightness = brightness.coerceIn(-RANGE, RANGE),
        contrast = contrast.coerceIn(-RANGE, RANGE),
        saturation = saturation.coerceIn(-RANGE, RANGE),
        sharpness = sharpness.coerceIn(0, SHARPNESS_MAX),
        gamma = gamma.coerceIn(-GAMMA_RANGE, GAMMA_RANGE),
        eyeCare = eyeCare.coerceIn(0, EYE_CARE_MAX),
    )

    /** Added to each colour, out of 1: a quarter of the range at either end, enough to lift a dark film without washing it. */
    val brightnessOffset: Float get() = brightness.toFloat() / RANGE * BRIGHTNESS_SPAN

    /** The contrast's factor about mid-grey: from half to one and a half. */
    val contrastFactor: Float get() = 1f + contrast.toFloat() / RANGE * CONTRAST_SPAN

    /** The saturation's factor: from grey (0) to twice the colour. */
    val saturationFactor: Float get() = 1f + saturation.toFloat() / RANGE

    /**
     * The power each colour is raised to: below 1 opens the shadows, above 1 deepens them, and white and black stay where
     * they are -- what brightness cannot do. From about two thirds to one and a half.
     */
    val gammaExponent: Float get() = 2f.pow(-gamma.toFloat() / GAMMA_RANGE * GAMMA_SPAN)

    /** What green and blue are multiplied by to take the blue out of the picture: warmer at each step, red untouched. */
    val eyeCareGreen: Float get() = 1f - eyeCare * EYE_CARE_GREEN_STEP
    val eyeCareBlue: Float get() = 1f - eyeCare * EYE_CARE_BLUE_STEP

    /** How hard a real edge is pushed from its surroundings: 5 is the strength the automatic sharpening had. */
    val sharpenAmount: Float get() = sharpness.toFloat() / SHARPNESS_MAX * SHARPEN_AT_MAX

    companion object {
        /** The provider's picture. */
        val PROVIDER = PictureLevels()

        const val RANGE = 50
        const val SHARPNESS_MAX = 10
        const val GAMMA_RANGE = 10
        const val EYE_CARE_MAX = 2

        private const val BRIGHTNESS_SPAN = 0.25f
        private const val CONTRAST_SPAN = 0.5f
        private const val SHARPEN_AT_MAX = 1.6f
        private const val GAMMA_SPAN = 0.6f
        private const val EYE_CARE_GREEN_STEP = 0.06f
        private const val EYE_CARE_BLUE_STEP = 0.19f
    }
}

/**
 * The ready-made pictures at the top of the Picture panel (owner, 2026-12-04, `design/mockups/picture-presets-ar.png`).
 * One press sets the five levels; a level moved after it leaves none of them chosen -- the viewer's own, "custom". Eye care
 * is apart from them (owner, 2026-12-08): a preset neither sets it nor is unset by it -- see [of] and [applied].
 * [STANDARD] is the provider's picture, the default. The levels are a first guess, to be set on the owner's screen.
 */
enum class PicturePreset(val levels: PictureLevels) {
    STANDARD(PictureLevels.PROVIDER),
    CINEMA(PictureLevels(brightness = -5, contrast = 10, saturation = -5, sharpness = 0, gamma = -2)),
    SPORTS(PictureLevels(brightness = 5, contrast = 8, saturation = 15, sharpness = 4, gamma = 3)),
    VIVID(PictureLevels(brightness = 0, contrast = 10, saturation = 25, sharpness = 2, gamma = 0)),
    ;

    /** This preset over [current], whose eye care it keeps. */
    fun applied(current: PictureLevels): PictureLevels = levels.copy(eyeCare = current.eyeCare)

    companion object {
        /** The preset these levels are, whatever their eye care, or null for levels of the viewer's own. */
        fun of(levels: PictureLevels): PicturePreset? = levels.copy(eyeCare = 0).let { bare -> entries.firstOrNull { it.levels == bare } }
    }
}
