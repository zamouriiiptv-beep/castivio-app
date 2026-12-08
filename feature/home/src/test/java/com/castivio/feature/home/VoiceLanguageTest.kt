package com.castivio.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceLanguageTest {

    @Test
    fun `an app in Arabic listens in French, one in Russian in English, and one in Spanish in Spanish`() {
        assertEquals("fr-FR", listeningLanguage("ar", "ar"))
        assertEquals("en-US", listeningLanguage("ru", "ru"))
        assertEquals("es-ES", listeningLanguage("es", "es-ES"))
    }

    @Test
    fun `readings in Latin letters are tried first, and blank or repeated ones are dropped`() {
        assertEquals(
            listOf("2M", "deux M", "دوزيم"),
            heardInOrder(listOf("دوزيم", " 2M ", "", "deux M", "2M")),
        )
    }
}
