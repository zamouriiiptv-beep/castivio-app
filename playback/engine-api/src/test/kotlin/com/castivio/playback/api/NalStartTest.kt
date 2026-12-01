package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a parameter set's header byte is, however the container kept it. */
class NalStartTest {

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun `a three-byte start code puts the header at three`() {
        assertEquals(3, NalStart.headerOf(bytes(0, 0, 1, 0x67, 0x64)))
    }

    @Test
    fun `a four-byte start code puts it at four`() {
        assertEquals(4, NalStart.headerOf(bytes(0, 0, 0, 1, 0x67, 0x64)))
    }

    @Test
    fun `no start code is a header at the first byte`() {
        assertEquals(0, NalStart.headerOf(bytes(0x67, 0x64, 0x00)))
    }

    @Test
    fun `bytes with nothing after the start code have no header`() {
        assertNull(NalStart.headerOf(bytes(0, 0, 1)))
        assertNull(NalStart.headerOf(bytes()))
        assertNull(NalStart.headerOf(bytes(0, 0, 2, 0x67)))
    }
}
