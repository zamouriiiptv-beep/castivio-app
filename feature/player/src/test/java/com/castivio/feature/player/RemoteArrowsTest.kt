package com.castivio.feature.player

import com.castivio.playback.api.MediaKind
import com.castivio.playback.api.PlaybackError
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An arrow on the bare picture brings the controls back; anywhere else it is left to what the arrows
 * already walk.
 */
class RemoteArrowsTest {

    private val bare = PlayerState(
        request = PlayerRequest(url = "u", title = "t", kind = MediaKind.LIVE),
        picture = Picture.Playing,
        controls = false,
    )

    @Test
    fun `an arrow on the bare picture brings the controls back`() {
        assertTrue(arrowsReveal(bare))
        assertTrue(arrowsReveal(bare.copy(picture = Picture.Paused)))
    }

    @Test
    fun `an arrow among the controls walks them instead`() {
        assertFalse(arrowsReveal(bare.copy(controls = true)))
    }

    @Test
    fun `a lock, a sheet or the statistics keep their arrows`() {
        assertFalse(arrowsReveal(bare.copy(locked = true)))
        assertFalse(arrowsReveal(bare.copy(sheet = Sheet.Settings)))
        assertFalse(arrowsReveal(bare.copy(statistics = true)))
    }

    @Test
    fun `the card of an opening or stopped stream keeps its arrows`() {
        assertFalse(arrowsReveal(bare.copy(picture = Picture.Opening)))
        assertFalse(arrowsReveal(bare.copy(picture = Picture.Failed(PlaybackError.DECODER_INIT, canTryBackup = false))))
    }
}
