package com.castivio.playback.api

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
}
