package com.castivio.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** The ways to draw a heading too long for its row, longest first. */
class HeadingShorteningsTest {

    @Test
    fun `a heading loses one mark a side at a time, then all of them`() {
        assertEquals(
            listOf(
                "##### BEIN ENTERTAINMENT #####",
                "#### BEIN ENTERTAINMENT ####",
                "### BEIN ENTERTAINMENT ###",
                "## BEIN ENTERTAINMENT ##",
                "# BEIN ENTERTAINMENT #",
                "BEIN ENTERTAINMENT",
            ),
            headingShortenings("##### BEIN ENTERTAINMENT #####"),
        )
    }

    @Test
    fun `uneven sides shorten together`() {
        assertEquals(
            listOf("####### NBA #####", "###### NBA #####", "##### NBA #####", "#### NBA ####", "### NBA ###", "## NBA ##", "# NBA #", "NBA"),
            headingShortenings("####### NBA #####"),
        )
    }

    @Test
    fun `a mark on one side only`() {
        assertEquals(listOf("=== SPORT", "== SPORT", "= SPORT", "SPORT"), headingShortenings("=== SPORT"))
    }

    @Test
    fun `a channel or a heading that is only marks has one way`() {
        assertEquals(listOf("FR| TF1 HD"), headingShortenings("FR| TF1 HD"))
        assertEquals(listOf("##########"), headingShortenings("##########"))
    }
}
