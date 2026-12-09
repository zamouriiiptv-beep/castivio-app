package com.castivio.feature.player

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the settings rows write: pure, so no screen is asked. */
class PlayerSettingsTest {

    @Test
    fun `the clock and the speed are in western digits whatever the language`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar"))
            assertEquals("2:17:27", clock(8_247_000))
            assertEquals("43:05", clock(2_585_000))
            assertEquals("1.5x", speedLabel(1.5f))
        } finally {
            Locale.setDefault(before)
        }
    }
}
