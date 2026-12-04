package com.castivio.feature.player

import com.castivio.playback.api.PlaybackSample

/**
 * What the statistics panel warns about above its figures (owner, 2026-12-01): the weak point of the picture, said in words,
 * so a viewer who opens the panel learns where a poor picture comes from without reading the numbers.
 *
 * Pure, from one reading. Each warning is something the viewer can act on or take to the provider:
 *  - [Low]: the channel is sent below Full HD; the provider may have a Full HD copy of it.
 *  - [Interlaced]: the picture is made of two half-pictures, which some sets show with lines on moving edges.
 *  - [Dropped]: frames have been dropped since the channel opened.
 *  - [Stalled]: the picture stopped to load more [STALLS_WARNED] times or more since it appeared.
 *  - [Starved]: less than [LOW_BUFFER_MS] is held ahead, once the picture has started: the connection is barely keeping up.
 *    Only where the engine measured what it holds -- see `PlaybackSample.bufferKnown`.
 */
internal sealed interface StatWarning {
    data class Low(val height: Int) : StatWarning
    data object Interlaced : StatWarning
    data class Dropped(val frames: Int) : StatWarning
    data class Stalled(val times: Int) : StatWarning
    data object Starved : StatWarning
}

internal fun statWarnings(sample: PlaybackSample?): List<StatWarning> {
    if (sample == null) return emptyList()
    return buildList {
        sample.height?.takeIf { it in 1 until FULL_HD }?.let { add(StatWarning.Low(it)) }
        if (sample.interlaced == true) add(StatWarning.Interlaced)
        if (sample.droppedFrames > 0) add(StatWarning.Dropped(sample.droppedFrames))
        if (sample.stalls >= STALLS_WARNED) add(StatWarning.Stalled(sample.stalls))
        // Only from a buffer that was measured: the backup engine reports none, and its 0 is not a starved connection.
        if (sample.startupMs != null && sample.bufferKnown && sample.bufferedMs < LOW_BUFFER_MS) add(StatWarning.Starved)
    }
}

/** Full HD's height: anything shorter is warned about. */
private const val FULL_HD = 1080

/** One stop can be the server's moment; two is a connection that does not keep up. */
internal const val STALLS_WARNED = 2

/** Less than this held ahead, once playing, is a connection barely keeping up. */
internal const val LOW_BUFFER_MS = 1_000L
