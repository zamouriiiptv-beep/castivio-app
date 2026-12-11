package com.castivio.domain

import com.castivio.core.common.FrameSize

/**
 * What a stream's picture is, in the four words the board uses for it: SD, HD, FHD and 4K.
 *
 * ## It is measured, never read
 *
 * There is no quality column and there should not be one. A provider's channel name may say
 * `HD` or `4K`, and a name is a claim somebody typed -- a channel called `UHD` that is a 576p
 * upscale, a `FHD` that was never anything of the kind. The board used to draw those claims as
 * a badge, which put a guess where a fact belongs. A badge is now only the size a decoder
 * actually produced: see [of].
 */
enum class StreamQuality(val label: String) {
    SD("SD"),
    HD("HD"),
    FHD("FHD"),

    /** The one a viewer looks for, written the way a viewer writes it. */
    UHD("4K");

    companion object {

        /**
         * The class of a decoded picture.
         *
         * By the **lines it has**, and a picture that is wide and short is still its width's
         * class: a cinema transfer broadcast at 1920x800 is a full-HD channel, not a lesser one
         * because the film is letterboxed. So the height is taken as the larger of what the
         * frame has and what a 16:9 frame of this width would have.
         *
         * | lines | class |
         * |---|---|
         * | 2140 and up | 4K |
         * | 1070 and up | FHD |
         * | 712 and up | HD |
         * | anything less | SD |
         *
         * **A cropped film keeps its class.** A cinema transfer trims a few pixels off each side as
         * well as the top and bottom: 4K arrives as 3832x1736, full HD as 1916x800. At exactly
         * 2160 lines that 4K film read 2155 and wore an FHD badge (owner, 2026-12-11), so each
         * boundary sits 1% under its nominal line count -- room for a crop, nowhere near the
         * next class down.
         */
        fun of(frame: FrameSize): StreamQuality {
            val lines = maxOf(frame.height, frame.width * 9 / 16)
            return when {
                lines >= 2_140 -> UHD
                lines >= 1_070 -> FHD
                lines >= 712 -> HD
                else -> SD
            }
        }

        /** The class stored under [name], or null for a value this build does not know. */
        fun named(name: String?): StreamQuality? = entries.firstOrNull { it.name == name }
    }
}
