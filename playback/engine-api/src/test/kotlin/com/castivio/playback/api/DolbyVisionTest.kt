package com.castivio.playback.api

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DolbyVisionTest {

    @Test
    fun `profiles 7 and 8 are HEVC underneath, and 9 AVC`() {
        assertEquals(DolbyVision.Base.HEVC, DolbyVision.baseLayer("dvhe.08.07"))
        assertEquals(DolbyVision.Base.HEVC, DolbyVision.baseLayer("dvh1.08.06"))
        assertEquals(DolbyVision.Base.HEVC, DolbyVision.baseLayer("DVHE.07.06"))
        assertEquals(DolbyVision.Base.AVC, DolbyVision.baseLayer("dvav.09.05"))
    }

    @Test
    fun `profile 5 and what is not Dolby Vision have no base layer`() {
        assertNull(DolbyVision.baseLayer("dvhe.05.06"))
        assertNull(DolbyVision.baseLayer("hvc1.2.4.L153.B0"))
        assertNull(DolbyVision.baseLayer("dvhe"))
        assertNull(DolbyVision.baseLayer(null))
    }

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test
    fun `the RPU and the enhancement layer leave an access unit, and nothing else does`() {
        val vps = intArrayOf(0, 0, 0, 1, 0x40, 0x01, 0x0C)
        val rpu = intArrayOf(0, 0, 1, 0x7C, 0x01, 0x19, 0x08)
        val slice = intArrayOf(0, 0, 0, 1, 0x26, 0x01, 0xAF, 0x00, 0x05)
        val el = intArrayOf(0, 0, 0, 1, 0x7E, 0x01, 0x44)
        val unit = bytes(*(vps + slice + rpu + el))
        assertArrayEquals(bytes(*(vps + slice)), DolbyVision.withoutDolbyVisionUnits(unit))
    }

    @Test
    fun `a unit with no Dolby Vision in it is returned byte for byte`() {
        val unit = bytes(0, 0, 0, 1, 0x40, 0x01, 0, 0, 1, 0x26, 0x01, 0x00, 0x00, 0x03, 0x01)
        assertArrayEquals(unit, DolbyVision.withoutDolbyVisionUnits(unit))
    }

    @Test
    fun `only the range asked for is read, and an RPU alone is not emptied`() {
        val data = bytes(9, 9, 0, 0, 1, 0x26, 0x01, 0, 0, 1, 0x7C, 0x01, 7)
        assertArrayEquals(bytes(0, 0, 1, 0x26, 0x01), DolbyVision.withoutDolbyVisionUnits(data, 2, 12).let { it })
        val rpuOnly = bytes(0, 0, 1, 0x7C, 0x01)
        assertArrayEquals(rpuOnly, DolbyVision.withoutDolbyVisionUnits(rpuOnly))
        assertArrayEquals(bytes(5, 6), DolbyVision.withoutDolbyVisionUnits(bytes(5, 6)))
    }
}
