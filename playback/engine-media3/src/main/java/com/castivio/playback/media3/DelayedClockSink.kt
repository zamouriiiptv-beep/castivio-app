package com.castivio.playback.media3

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink

/**
 * The sound's delay against the picture (owner, 2026-12-08), made by moving the clock the picture follows.
 *
 * The picture is shown by the sound's clock: a frame goes up when the sound reaches its time. Reading that clock
 * [delayUs] ahead shows each frame that much sooner than its sound -- the sound heard later than the picture -- and
 * reading it behind does the opposite. The sound itself is untouched, so it works the same for sound the device decodes
 * and for sound passed whole to a receiver. Not with tunneled playback, whose clock is the device's: the player never
 * asks for tunneling while a delay is set.
 */
@OptIn(UnstableApi::class)
internal class DelayedClockSink(sink: AudioSink) : ForwardingAudioSink(sink) {

    /** Written by the engine's thread when the viewer moves the delay, read by the playback thread. */
    @Volatile
    var delayUs: Long = 0

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val at = super.getCurrentPositionUs(sourceEnded)
        return if (at == AudioSink.CURRENT_POSITION_NOT_SET) at else at + delayUs
    }
}
