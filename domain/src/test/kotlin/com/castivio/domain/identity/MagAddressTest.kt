package com.castivio.domain.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which address a MAG box is: only one in Infomir's block, whatever else the platform reports. */
class MagAddressTest {

    @Test
    fun `the first address in Infomir's block is the box's, in any spelling`() {
        val picked = MagAddress.pick(sequenceOf(null, "02:00:00:00:00:00", "00-1a-79-4c-21-9e\n", "00:1A:79:00:00:01"))
        assertEquals("00:1A:79:4C:21:9E", picked?.value)
    }

    @Test
    fun `a device with no MAG address keeps the derived one`() {
        assertNull(MagAddress.pick(sequenceOf("02:00:00:00:00:00", "", "not a mac", "3C:5A:B4:01:02:03", null)))
        assertNull(MagAddress.pick(emptySequence()))
    }

    @Test
    fun `an address is a MAG box's only in the block`() {
        assertTrue(MagAddress.isMag(MacAddress.parse("00:1A:79:4C:21:9E")!!))
        assertFalse(MagAddress.isMag(MacAddress.parse("02:1A:79:4C:21:9E")!!))
    }
}
