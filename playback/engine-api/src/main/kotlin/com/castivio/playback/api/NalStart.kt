package com.castivio.playback.api

/**
 * Where a NAL unit's header byte is, in a parameter set as a container hands it over.
 *
 * A transport stream's reader keeps the start code in front of it (`00 00 01`), an MP4's keeps a four-byte one
 * (`00 00 00 01`), and some keep none. The header is the byte after the first start code, or the first byte when there is
 * none; null when the bytes are too short to hold a header at all.
 */
object NalStart {
    fun headerOf(bytes: ByteArray): Int? {
        if (bytes.isEmpty()) return null
        var zeros = 0
        for (i in bytes.indices) {
            val b = bytes[i].toInt()
            when {
                b == 0 -> zeros++
                b == 1 && zeros >= 2 -> return (i + 1).takeIf { it < bytes.size }
                else -> return if (i == 0) 0 else null
            }
        }
        return null
    }
}
