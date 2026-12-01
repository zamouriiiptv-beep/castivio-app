package com.castivio.feature.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rail's field: a bouquet is found by the start of a word in its name, not by letters inside one. */
class RailFilterTest {

    @Test
    fun `a country tag finds its bouquets and not the words that hold its letters`() {
        assertTrue("|AR| SPORTS".matchesTyped("AR"))
        assertTrue("ARABIC MOVIES".matchesTyped("ar"))
        assertFalse("|EN| DOCUMENTARIES".matchesTyped("AR"))
        assertFalse("|EN| HALLMARK SERIES".matchesTyped("AR"))
        assertFalse("|FR| STARZ PLAY".matchesTyped("AR"))
    }

    @Test
    fun `every word typed has to start a word of the name, in any order`() {
        assertTrue("|FR| STARZ PLAY".matchesTyped("play fr"))
        assertFalse("|FR| STARZ PLAY".matchesTyped("play en"))
    }

    @Test
    fun `case and the marks between words do not decide`() {
        assertTrue("beIN SPORTS-HD".matchesTyped("sports hd"))
        assertTrue("|EN| CBS/PARAMOUNT+".matchesTyped("paramount"))
    }

    @Test
    fun `nothing typed finds everything`() {
        assertTrue("|EN| WAR".matchesTyped(""))
        assertTrue("|EN| WAR".matchesTyped("  |  "))
    }

    @Test
    fun `arabic names are words too`() {
        assertTrue("|AR| قنوات رياضية".matchesTyped("ريا"))
    }
}
