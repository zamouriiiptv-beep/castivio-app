package com.castivio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The country a provider's heading names. */
class HeadingFlagTest {

    @Test
    fun `a heading that names a country has its flag`() {
        assertEquals("fr", headingFlag("##### FRANCE 4K #####"))
        assertEquals("gb", headingFlag("#### UK SPORTS ####"))
        assertEquals("us", headingFlag("===== USA ENTERTAINMENT ====="))
        assertEquals("es", headingFlag("*** ESPAÑA ***"))
        assertEquals("ma", headingFlag("##### MAROC #####"))
    }

    @Test
    fun `arabic is the arab league, not a country`() {
        assertEquals("arab", headingFlag("###### ARABIC ######"))
    }

    @Test
    fun `two-word names are found before their words`() {
        assertEquals("za", headingFlag("#### SOUTH AFRICA ####"))
        assertEquals("sa", headingFlag("#### SAUDI ARABIA ####"))
    }

    @Test
    fun `a heading with no country has none`() {
        assertNull(headingFlag("####### NBA PASS #######"))
        assertNull(headingFlag("##### OTHERS #####"))
        assertNull(headingFlag("##### UHD 3840P #####"))
        assertNull(headingFlag("##########"))
    }

    @Test
    fun `a code that is also an ordinary word is not read as a country`() {
        assertNull(headingFlag("#### MADE IN HEAVEN ####"))
        assertNull(headingFlag("#### BE AT HOME ####"))
    }

    @Test
    fun `every flag has words, and no word names two flags`() {
        val seen = mutableMapOf<String, String>()
        for ((flag, names) in FLAG_NAMES) {
            assert(names.isNotEmpty()) { flag }
            for (name in names) {
                val before = seen.put(name, flag)
                assertNull("$name names $before and $flag", before)
            }
        }
    }
}
