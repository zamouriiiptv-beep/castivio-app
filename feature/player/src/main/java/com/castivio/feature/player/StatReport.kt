package com.castivio.feature.player

/**
 * The statistics panel as words, for the viewer to send (owner, 2026-12-01): to the owner, or to support, in place of a
 * photograph of the screen. Pure: the panel resolves its labels and values, this lays them out.
 *
 * ```
 * Castivio · Playback statistics
 * AR| AL KASS SPORT 1 HD
 *
 * ! Channel at 720p
 *
 * Picture
 * Resolution: 1280×720
 * …
 * ```
 */
internal fun statReport(
    heading: String,
    channel: String?,
    warnings: List<String>,
    sections: List<Pair<String, List<Pair<String, String>>>>,
): String = buildString {
    append("Castivio · ").append(heading)
    channel?.takeIf { it.isNotBlank() }?.let { append('\n').append(it) }
    if (warnings.isNotEmpty()) {
        append("\n")
        for (warning in warnings) append("\n! ").append(warning)
    }
    for ((title, rows) in sections) {
        append("\n\n").append(title)
        for ((label, value) in rows) append('\n').append(label).append(": ").append(value)
    }
}

/**
 * The sound as a viewer reads it: its channels the way a receiver names them -- 2.0, 5.1 -- and its sample rate in kHz.
 * Null when the stream states neither.
 */
internal fun audioLine(channels: Int?, sampleRateHz: Int?): String? {
    val layout = channels?.let {
        when (it) {
            1 -> "1.0"
            2 -> "2.0"
            3 -> "2.1"
            6 -> "5.1"
            8 -> "7.1"
            else -> "$it ch"
        }
    }
    val rate = sampleRateHz?.let {
        val khz = it / 1000.0
        if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else "$khz kHz"
    }
    return listOfNotNull(layout, rate).joinToString(" · ").ifEmpty { null }
}
