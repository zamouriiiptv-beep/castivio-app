package com.castivio.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** The title a film's or a show's card shows: without the provider's tag inside a bouquet, whole everywhere else. */
class LanguageTagTest {

    @Test
    fun `inside a bouquet the tag at the head is left off`() {
        assertEquals("Water For Elephants (2011)", titleInBouquet("EN - Water For Elephants (2011)", inBouquet = true))
        assertEquals("Dune", titleInBouquet("|EN| Dune", inBouquet = true))
        assertEquals("Dune", titleInBouquet("[FR] Dune", inBouquet = true))
        assertEquals("حريم السلطان", titleInBouquet("AR - حريم السلطان", inBouquet = true))
        assertEquals("The Irishman (2019)", titleInBouquet("NF - The Irishman (2019)", inBouquet = true))
    }

    @Test
    fun `a film's own name is not a tag`() {
        assertEquals("IT: Chapter Two", titleInBouquet("IT: Chapter Two", inBouquet = true))
        assertEquals("Dune", titleInBouquet("Dune", inBouquet = true))
        assertEquals("Up - The Story", titleInBouquet("Up - The Story", inBouquet = true))
        assertEquals("EN -", titleInBouquet("EN -", inBouquet = true))
    }

    @Test
    fun `outside a bouquet the title is whole`() {
        assertEquals("NF - The Irishman (2019)", titleInBouquet("NF - The Irishman (2019)", inBouquet = false))
        assertEquals("EN - Dune", titleInBouquet("EN - Dune", inBouquet = false))
    }
}
