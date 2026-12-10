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

    @Test
    fun `films and shows listen in the app's own letters, channels and radio in Latin ones`() {
        assertEquals(VoiceScript.Native, voiceScriptFor(com.castivio.domain.MediaKind.MOVIE))
        assertEquals(VoiceScript.Native, voiceScriptFor(com.castivio.domain.MediaKind.SERIES))
        assertEquals(VoiceScript.Latin, voiceScriptFor(com.castivio.domain.MediaKind.LIVE))
        assertEquals(VoiceScript.Latin, voiceScriptFor(com.castivio.domain.MediaKind.RADIO))
    }

    @Test
    fun `an app in Arabic listens in Arabic for its own letters and in French for Latin ones`() {
        assertEquals("ar", listeningLanguage("ar", "ar", VoiceScript.Native))
        assertEquals("fr-FR", listeningLanguage("ar", "ar", VoiceScript.Latin))
        assertEquals("ru-RU", listeningLanguage("ru", "ru-RU", VoiceScript.Native))
    }

    @Test
    fun `only an app in another script than Latin has letters to try again in`() {
        assertEquals(true, hasOtherScript("ar"))
        assertEquals(true, hasOtherScript("ru"))
        assertEquals(false, hasOtherScript("fr"))
        assertEquals(false, hasOtherScript("es"))
    }

    @Test
    fun `in the app's own letters the system's order is kept`() {
        assertEquals(
            listOf("المرضي", "al mardi"),
            heardInOrder(listOf("المرضي", " al mardi ", "", "المرضي"), VoiceScript.Native),
        )
        assertEquals(VoiceScript.Latin, VoiceScript.Native.other)
        assertEquals(VoiceScript.Native, VoiceScript.Latin.other)
    }
}
