package com.castivio.playback.vlc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The codec names the statistics panel shows for the backup engine. */
class VlcCodecNameTest {

    @Test
    fun `LibVLC's codes read as the panel writes them`() {
        assertEquals("AVC", vlcCodecName("h264", 100))
        assertEquals("HEVC", vlcCodecName("hevc", 1))
        assertEquals("AAC", vlcCodecName("mp4a", null))
        assertEquals("E-AC-3", vlcCodecName("eac3", null))
        assertEquals("OPUS", vlcCodecName("opus", null))
    }

    @Test
    fun `a 10-bit HEVC picture says so`() {
        assertEquals("HEVC Main 10", vlcCodecName("hevc", 2))
    }

    @Test
    fun `Dolby Vision is called by its name`() {
        assertEquals("Dolby Vision", vlcCodecName("dvhe", 5))
        assertEquals("Dolby Vision", vlcCodecName("dvh1", null))
    }

    @Test
    fun `no codec is no name`() {
        assertNull(vlcCodecName(null, null))
        assertNull(vlcCodecName("  ", 2))
    }
}
