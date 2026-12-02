package com.castivio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The language tag a provider puts on a bouquet and a title, and the title a card shows inside a tagged bouquet. */
class LanguageTagTest {

    @Test
    fun `a bouquet's tag is read in the forms providers write it`() {
        assertEquals("EN", languageTagOf("|EN| WAR"))
        assertEquals("FR", languageTagOf("[FR] Cinéma"))
        assertEquals("AR", languageTagOf("AR| مسلسلات"))
        assertEquals("NL", languageTagOf("NL - Kinderen"))
    }

    @Test
    fun `a bouquet without one has none`() {
        assertNull(languageTagOf("TOP IMDB/OSCAR MOVIES"))
        assertNull(languageTagOf("4K NETFLIX MOVIES"))
        assertNull(languageTagOf("IT: Chapter Two"))
    }

    @Test
    fun `inside a bouquet with the same tag the film's is left off`() {
        assertEquals("Water For Elephants (2011)", titleInBouquet("EN - Water For Elephants (2011)", "EN"))
        assertEquals("Dune", titleInBouquet("|EN| Dune", "EN"))
        assertEquals("حريم السلطان", titleInBouquet("AR - حريم السلطان", "AR"))
    }

    @Test
    fun `everywhere else the title is whole`() {
        // No bouquet: "all films", the favourites, a search.
        assertEquals("EN - Dune", titleInBouquet("EN - Dune", null))
        // A film in another language from its bouquet's, which is worth saying.
        assertEquals("EN - Dune", titleInBouquet("EN - Dune", "FR"))
        // A film with no tag.
        assertEquals("Dune", titleInBouquet("Dune", "EN"))
        // A title that is only its tag keeps it.
        assertEquals("EN -", titleInBouquet("EN -", "EN"))
    }
}
