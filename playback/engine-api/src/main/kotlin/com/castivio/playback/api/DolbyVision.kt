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

    /**
     * The HEVC access unit in [data] from [from] to [to], in Annex B form (start codes, as the player's readers hand it
     * on), without its Dolby Vision units: the RPU (NAL type 62) and the enhancement layer (63) (owner, 2026-12-08).
     *
     * Read as its base layer, a Dolby Vision stream still carried those units, and a decoder with no Dolby Vision in it
     * stopped on them (`c2.exynos.hevc.decoder`, error 0x80000000) where the base layer alone is the HDR10 picture it
     * plays. Every other unit is kept, byte for byte, with its own start code. Bytes before the first start code are
     * kept. An access unit with nothing but Dolby Vision units in it is returned as it was: an empty one is not a picture.
     */
    fun withoutDolbyVisionUnits(data: ByteArray, from: Int = 0, to: Int = data.size): ByteArray {
        val starts = ArrayList<Int>()
        var i = from
        while (i + 2 < to) {
            if (data[i].toInt() == 0 && data[i + 1].toInt() == 0 && data[i + 2].toInt() == 1) {
                // A four-byte start code belongs to the unit after it, not to the one before.
                starts += if (i > from && data[i - 1].toInt() == 0) i - 1 else i
                i += 3
            } else {
                i++
            }
        }
        if (starts.isEmpty()) return data.copyOfRange(from, to)
        val out = java.io.ByteArrayOutputStream(to - from)
        out.write(data, from, starts[0] - from)
        var dropped = false
        var kept = false
        starts.forEachIndexed { n, start ->
            val end = if (n + 1 < starts.size) starts[n + 1] else to
            val header = if (data[start].toInt() == 0 && data[start + 1].toInt() == 0 && data[start + 2].toInt() == 1) {
                start + 3
            } else {
                start + 4
            }
            val type = if (header < end) (data[header].toInt() shr 1) and 0x3F else -1
            if (type == RPU || type == ENHANCEMENT_LAYER) {
                dropped = true
            } else {
                kept = true
                out.write(data, start, end - start)
            }
        }
        return if (dropped && kept) out.toByteArray() else data.copyOfRange(from, to)
    }

    /** HEVC's unspecified NAL type 62: Dolby Vision's reference processing unit, its picture metadata. */
    const val RPU: Int = 62

    /** HEVC's unspecified NAL type 63: Dolby Vision's enhancement layer, in a single-track profile 7 stream. */
    const val ENHANCEMENT_LAYER: Int = 63
}
