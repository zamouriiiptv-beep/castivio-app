package com.castivio.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The statistics panel as words to send, and the sound as a viewer reads it. */
class StatReportTest {

    @Test
    fun `the report carries the channel, the warnings and every row in order`() {
        val report = statReport(
            heading = "إحصاءات التشغيل",
            channel = "AR| AL KASS SPORT 1 HD",
            warnings = listOf("القناة بدقة 720"),
            sections = listOf(
                "الصورة" to listOf("الدقة" to "1280×720", "الإطارات" to "50 f/s"),
                "الشبكة" to listOf("معدّل البث" to "4.2 Mb/s"),
            ),
        )
        assertEquals(
            "Castivio · إحصاءات التشغيل\nAR| AL KASS SPORT 1 HD\n\n! القناة بدقة 720" +
                "\n\nالصورة\nالدقة: 1280×720\nالإطارات: 50 f/s\n\nالشبكة\nمعدّل البث: 4.2 Mb/s",
            report,
        )
    }

    @Test
    fun `no channel and no warnings leave no empty lines`() {
        assertEquals("Castivio · Stats\n\nPicture\nResolution: —", statReport("Stats", null, emptyList(), listOf("Picture" to listOf("Resolution" to "—"))))
    }

    @Test
    fun `the sound reads the way a receiver names it`() {
        assertEquals("2.0 · 48 kHz", audioLine(2, 48_000))
        assertEquals("5.1 · 48 kHz", audioLine(6, 48_000))
        assertEquals("2.0 · 44.1 kHz", audioLine(2, 44_100))
        assertEquals("2.0", audioLine(2, null))
        assertEquals("4 ch", audioLine(4, null))
        assertNull(audioLine(null, null))
    }
}
