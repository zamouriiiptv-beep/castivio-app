package com.castivio.playback.api

/**
 * The picture under a Dolby Vision stream, for a device with no Dolby Vision decoder (owner, 2026-12-08).
 *
 * A Dolby Vision profile 7, 8 or 9 stream carries an ordinary picture -- HEVC for 7 and 8, AVC for 9 -- with the Dolby
 * Vision layer beside it. A phone without a Dolby Vision decoder was handed the stream as Dolby Vision anyway, its HEVC
 * decoder refused it (`c2.exynos.hevc.decoder`, `dvhe.08.07`, error 0x80000000), and the film went to the second player,
 * which could not keep up with the picture at 4K. Read as its base layer, it is the HDR10 (or SDR, or HLG) picture the
 * decoder plays. Profile 5 has no such picture -- its colours are Dolby Vision's own -- and is left as it is.
 */
object DolbyVision {

    /** What the stream is underneath. */
    enum class Base { HEVC, AVC }

    /**
     * The base layer of a stream whose codecs string is [codecs] (`dvhe.08.07`, `dvh1.08.06`, `dvav.09.05`), or null
     * where there is none to play: profile 5, an unknown profile, a string that is not Dolby Vision's.
     */
    fun baseLayer(codecs: String?): Base? {
        val parts = codecs?.trim()?.split('.') ?: return null
        if (parts.size < 2) return null
        val profile = parts[1].toIntOrNull() ?: return null
        return when (parts[0].lowercase()) {
            "dvhe", "dvh1" -> if (profile == 7 || profile == 8) Base.HEVC else null
            "dvav", "dva1" -> if (profile == 9) Base.AVC else null
            else -> null
        }
    }
}
