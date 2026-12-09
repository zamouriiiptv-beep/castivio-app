package com.castivio.feature.player

import com.castivio.data.subtitles.SubtitleHash
import com.castivio.playback.api.FileEnds
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A streamed film's hash, from the ends the player kept, is the hash of the file itself (subtitle-auto-sync-ar.png). */
class StreamSubtitleHashTest {

    private val w = FileEnds.WINDOW
    private val film = ByteArray(3 * w + 123) { (it * 13 + 5).toByte() }

    @Test
    fun `the ends the player read give the file's own hash`() {
        val ends = FileEnds()
        ends.sized(film.size.toLong())
        ends.read(0, film, 0, w)
        ends.read((film.size - w).toLong(), film, film.size - w, w)

        val whole = SubtitleHash.of(film.size.toLong()) { at -> ByteArrayInputStream(film, at.toInt(), film.size - at.toInt()) }
        assertEquals(whole, hashOf(ends))
    }

    @Test
    fun `a film whose end was not read has no hash`() {
        val ends = FileEnds()
        ends.sized(film.size.toLong())
        ends.read(0, film, 0, w)

        assertNull(hashOf(ends))
    }
}
