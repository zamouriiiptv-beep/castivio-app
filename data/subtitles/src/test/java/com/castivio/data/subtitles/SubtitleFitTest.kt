package com.castivio.data.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleFitTest {

    private var id = 0L

    private fun offer(release: String, fps: Double? = null, matches: Boolean = false, downloads: Int = 0) =
        SubtitleOffer(fileId = ++id, language = "ar", name = release, downloads = downloads, matchesThisFile = matches, release = release, fps = fps)

    private fun order(offers: List<SubtitleOffer>, fps: Double? = 23.976, width: Int? = 1920) =
        SubtitleFit.ranked(offers, fps, width).map { it.release }

    @Test
    fun `the hash match stays first whatever its name`() {
        val offers = listOf(offer("Get.Out.2017.1080p.BluRay", 23.976), offer("Get.Out.2017.HC.WEB", 25.0, matches = true))
        assertEquals("Get.Out.2017.HC.WEB", order(offers).first())
    }

    @Test
    fun `other edits go to the end`() {
        val offers = listOf(
            offer("Get.Out.2017.HC.WEBRip"),
            offer("Gladiator.EXTENDED.Cut"),
            offer("Film.Directors.Cut.1080p"),
            offer("Film.Director's.Cut"),
            offer("Film.2017.CAM"),
            offer("Get.Out.2017"),
        )
        assertEquals("Get.Out.2017", order(offers).first())
        assertEquals(5, order(offers).drop(1).size)
    }

    @Test
    fun `the same rate comes before the same resolution`() {
        val offers = listOf(offer("A.1080p.BluRay", 25.0), offer("B.720p", 23.976))
        assertEquals(listOf("B.720p", "A.1080p.BluRay"), order(offers))
    }

    @Test
    fun `the same resolution comes before an ordinary source`() {
        val offers = listOf(offer("A.720p.BluRay"), offer("B.1080p"))
        assertEquals(listOf("B.1080p", "A.720p.BluRay"), order(offers))
    }

    @Test
    fun `an ordinary source comes before an unnamed one and ties keep their order`() {
        val offers = listOf(offer("A", downloads = 9), offer("B.WEB-DL"), offer("C"), offer("D.BluRay"))
        assertEquals(listOf("B.WEB-DL", "D.BluRay", "A", "C"), order(offers))
    }

    @Test
    fun `resolution is read from the width so a wide film is still 1080p`() {
        assertEquals("1080P", SubtitleFit.resolutionOf(1920))
        assertEquals("720P", SubtitleFit.resolutionOf(1280))
        assertEquals("2160P", SubtitleFit.resolutionOf(3840))
    }

    @Test
    fun `unknown rate and width change nothing but the edits and sources`() {
        val offers = listOf(offer("A", 23.976), offer("B.1080p"))
        assertEquals(listOf("A", "B.1080p"), order(offers, fps = null, width = null))
    }

    @Test
    fun `words split the release name and ignore case`() {
        assertTrue(SubtitleFit.isOtherEdit(SubtitleFit.words(offer("get.out.2017.hc.web"))))
        assertFalse(SubtitleFit.isOtherEdit(SubtitleFit.words(offer("Hachi.2009.1080p"))))
    }
}
