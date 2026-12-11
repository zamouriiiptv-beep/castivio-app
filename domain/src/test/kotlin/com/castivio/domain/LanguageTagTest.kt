package com.castivio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A bouquet's country tag, and the title a card shows: without the provider's tag inside a bouquet that names its country. */
class LanguageTagTest {

    @Test
    fun `a bouquet's tag is read at its head or its end`() {
        assertEquals("EN", languageTagOf("|EN| WAR"))
        assertEquals("FR", languageTagOf("[FR] Cinéma"))
        assertEquals("AR", languageTagOf("AR| مسلسلات"))
        assertEquals("NL", languageTagOf("NL - Kinderen"))
        assertEquals("ES", languageTagOf("VOD - NETFLIX [ES]"))
        assertEquals("ES", languageTagOf("|ES| ✪ MOVISTAR + SERIES"))
        assertEquals("FR", languageTagOf("FR ◉ NETFLIX"))
        assertEquals("BE", languageTagOf("BE ❖ DAZN"))
    }

    @Test
    fun `a bouquet without one has none`() {
        assertNull(languageTagOf("TOP IMDB/OSCAR MOVIES"))
        assertNull(languageTagOf("4K NETFLIX MOVIES"))
        assertNull(languageTagOf("ENGLISH REALITY SERIES"))
        assertNull(languageTagOf("VOD - ACTION"))
        assertNull(languageTagOf("IT: Chapter Two"))
    }

    @Test
    fun `inside a bouquet that names its country the title's tag is left off`() {
        assertEquals("Water For Elephants (2011)", titleInBouquet("EN - Water For Elephants (2011)", countryBouquet = true))
        assertEquals("Dune", titleInBouquet("|EN| Dune", countryBouquet = true))
        assertEquals("حريم السلطان", titleInBouquet("AR - حريم السلطان", countryBouquet = true))
        assertEquals("The Irishman (2019)", titleInBouquet("NF - The Irishman (2019)", countryBouquet = true))
        assertEquals("Riot Police (2020)", titleInBouquet("Riot Police (2020) ES", countryBouquet = true))
        assertEquals("Blue Lights (2023)", titleInBouquet("Blue Lights (2023) ES ..", countryBouquet = true))
        assertEquals("La Révolte", titleInBouquet("FR ★ La Révolte", countryBouquet = true))
        assertEquals("The Outpost - 2020 [HD]", titleInBouquet("ES ★ The Outpost - 2020 [HD]", countryBouquet = true))
    }

    @Test
    fun `a title's own words are not a tag`() {
        assertEquals("IT: Chapter Two", titleInBouquet("IT: Chapter Two", countryBouquet = true))
        assertEquals("The Challenge UK (2023) (GB)", titleInBouquet("The Challenge UK (2023) (GB)", countryBouquet = true))
        assertEquals("EN -", titleInBouquet("EN -", countryBouquet = true))
    }

    @Test
    fun `all, the favourites and a bouquet without a country keep the whole title`() {
        assertEquals("EN - Dune", titleInBouquet("EN - Dune", countryBouquet = false))
        assertEquals("Riot Police (2020) ES", titleInBouquet("Riot Police (2020) ES", countryBouquet = false))
    }

    @Test
    fun `a tag followed by any sign is a tag, without listing the signs`() {
        assertEquals("Glass Onion", titleInBouquet("EN \u2605 Glass Onion", countryBouquet = true))
        assertEquals("Dune", titleInBouquet("EN \u00bb Dune", countryBouquet = true))
        assertEquals("Dune", titleInBouquet("EN \u27a4 Dune", countryBouquet = true))
        assertEquals("AC/DC: Live", titleInBouquet("AC/DC: Live", countryBouquet = true))
        assertEquals("AT&T", titleInBouquet("AT&T", countryBouquet = true))
        assertEquals("M*A*S*H", titleInBouquet("M*A*S*H", countryBouquet = true))
    }
}
