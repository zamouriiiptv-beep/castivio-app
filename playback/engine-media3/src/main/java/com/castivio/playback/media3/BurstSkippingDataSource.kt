package com.castivio.playback.media3

import android.os.SystemClock
import androidx.media3.common.C
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.castivio.playback.api.BurstSkip

/**
 * A live channel's stream with the seconds its server sends first read and not handed on: see [BurstSkip]. Only the
 * channel it was made for, opened from its start, with no length -- a live stream; anything else is the plain source.
 *
 * The skipping is done in [open], on the loader's thread, before the extractor has seen a byte, so the player begins at
 * the broadcast: what it is handed starts on a packet boundary, and it waits for the next key frame as it does on any open.
 */
@OptIn(UnstableApi::class)
internal class BurstSkippingDataSource(
    private val upstream: DataSource,
    private val target: String,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val onSkipped: (skippedMs: Long, tookMs: Long) -> Unit = { _, _ -> },
    /** True while the first bytes are being read and not passed on, false once they are -- or once the skip failed. */
    private val onHolding: (Boolean) -> Unit = {},
) : DataSource by upstream {

    override fun open(dataSpec: DataSpec): Long {
        val length = upstream.open(dataSpec)
        if (dataSpec.uri.toString() != target || dataSpec.position != 0L || length != C.LENGTH_UNSET.toLong()) return length
        val started = clock()
        val rule = BurstSkip(started)
        val scratch = ByteArray(SCRATCH)
        onHolding(true)
        try {
            while (true) {
                val read = upstream.read(scratch, 0, scratch.size)
                if (read == C.RESULT_END_OF_INPUT) return length
                if (!rule.read(scratch, 0, read, clock())) break
            }
            // The rest of the packet in hand, so the extractor's first byte begins one.
            var left = if (rule.partial == 0) 0 else BurstSkip.PACKET - rule.partial
            while (left > 0) {
                val read = upstream.read(scratch, 0, left)
                if (read == C.RESULT_END_OF_INPUT) return length
                left -= read
            }
        } finally {
            onHolding(false)
        }
        onSkipped(rule.skippedMs, clock() - started)
        return length
    }

    private companion object {
        const val SCRATCH = 64 * 1024
    }
}
