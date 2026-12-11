package com.castivio.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** Inside a bouquet a channel's leading country code goes, in every shape providers write it, and nothing else does. */
class ChannelTitlePrefixTest {

    private fun inBouquet(title: String) = displayChannelTitle(title, hideCountryPrefix = true)

    @Test
    fun `every shape of the country code goes`() {
        assertEquals("TF1 4K", inBouquet("FR| TF1 4K"))
        assertEquals("TF1 UHD/4K", inBouquet("[FR] TF1 UHD/4K"))
        assertEquals("M6 HD", inBouquet("|FR| M6 HD"))
        assertEquals("France 2", inBouquet("FR: France 2"))
        assertEquals("Canal+", inBouquet("FR - Canal+"))
        assertEquals("MBC", inBouquet("AR: MBC"))
        assertEquals("DAZN PPV 1:", inBouquet("BE ★ DAZN PPV 1:"))
    }

    @Test
    fun `a channel's own name is not a code`() {
        assertEquals("M6 - Music", inBouquet("M6 - Music"))
        assertEquals("FRANCE 2 - live", inBouquet("FRANCE 2 - live"))
        assertEquals("beIN SPORTS 1", inBouquet("beIN SPORTS 1"))
        assertEquals("4K: x", inBouquet("4K: x"))
    }

    @Test
    fun `a title that is only its code keeps it`() {
        assertEquals("FR|", inBouquet("FR|"))
    }

    @Test
    fun `all channels keeps the provider's whole title`() {
        assertEquals("[FR] TF1 FHD", displayChannelTitle("[FR] TF1 FHD", hideCountryPrefix = false))
    }

    @Test
    fun `a code followed by any sign is a tag, and a word is not`() {
        assertEquals("beIN SPORTS 1", displayChannelTitle("FR \u27a4 beIN SPORTS 1", hideCountryPrefix = true))
        assertEquals("The #1 Show", displayChannelTitle("The #1 Show", hideCountryPrefix = true))
        assertEquals("AC/DC TV", displayChannelTitle("AC/DC TV", hideCountryPrefix = true))
    }
}
