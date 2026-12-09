package com.castivio.data.subtitles

import kotlin.math.abs

/**
 * Which of a film's subtitles is most likely timed to the copy being watched, when none matched its hash (owner, 2026-12-09).
 *
 * A name match is a subtitle for this film from *some* copy of it, and copies differ: a cut with extra scenes drifts from the
 * middle on, an early leak with burned-in subtitles is timed to its own edit, a cinema recording to nothing at all. What the
 * player knows of its own copy — the frame rate and the picture's width — and what the uploader wrote into the release name are
 * enough to put the likely ones first. Only the order changes: every result stays in the list, and the viewer still chooses.
 *
 * The sort is stable, so results these rules cannot separate keep the order they came in, which is already the right year and
 * then the most downloaded.
 */
object SubtitleFit {

    /** [offers] best first for a film playing at [filmFps] frames a second, [filmWidth] pixels wide. Either may be unknown. */
    fun ranked(offers: List<SubtitleOffer>, filmFps: Double?, filmWidth: Int?): List<SubtitleOffer> {
        val resolution = filmWidth?.let(::resolutionOf)
        return offers.sortedWith(
            compareByDescending<SubtitleOffer> { it.matchesThisFile }
                .thenBy { isOtherEdit(words(it)) }
                .thenByDescending { sameRate(it.fps, filmFps) }
                .thenByDescending { resolution != null && resolution in words(it) }
                .thenByDescending { isUsualSource(words(it)) },
        )
    }

    /** The resolution a release name would state for a picture this wide; by width, because a 2.40:1 film at 1080p is 800 high. */
    internal fun resolutionOf(width: Int): String? = when {
        width >= 3000 -> "2160P"
        width >= 1700 -> "1080P"
        width >= 1100 -> "720P"
        width >= 600 -> "480P"
        else -> null
    }

    /** A cut, a leak or a recording that is timed to something other than an ordinary release. */
    internal fun isOtherEdit(words: Set<String>): Boolean =
        words.any { it in OTHER_EDIT } || ("DIRECTORS" in words && "CUT" in words) || ("DIRECTOR" in words && "CUT" in words)

    private fun isUsualSource(words: Set<String>): Boolean = words.any { it in USUAL_SOURCE }

    private fun sameRate(subtitle: Double?, film: Double?): Boolean =
        subtitle != null && film != null && abs(subtitle - film) < RATE_TOLERANCE

    /** The release name, or the file name when none was given, as upper-case words: `Get.Out.2017.720p.BluRay` → GET, OUT, … */
    internal fun words(offer: SubtitleOffer): Set<String> =
        offer.release.ifBlank { offer.name }
            .uppercase()
            .replace("'", "")
            .split(Regex("[^A-Z0-9]+"))
            .filter { it.isNotEmpty() }
            .toSet()

    private const val RATE_TOLERANCE = 0.01

    private val OTHER_EDIT = setOf("HC", "EXTENDED", "UNCUT", "CAM", "HDCAM", "CAMRIP", "TS", "HDTS", "TELESYNC", "TC", "TELECINE")

    private val USUAL_SOURCE = setOf("BLURAY", "BDRIP", "BRRIP", "WEB", "WEBDL", "WEBRIP")
}
