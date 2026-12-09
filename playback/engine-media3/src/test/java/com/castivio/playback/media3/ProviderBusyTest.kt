package com.castivio.playback.media3

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderBusyTest {

    @Test
    fun `a server error is a busy provider`() {
        listOf(500, 502, 503, 504).forEach { assertTrue("$it", ProviderBusy.isBusyStatus(it)) }
    }

    @Test
    fun `a missing or refused address is not`() {
        listOf(200, 302, 401, 403, 404, 410, 429).forEach { assertFalse("$it", ProviderBusy.isBusyStatus(it)) }
    }

    @Test
    fun `a failure with no status in its chain is not`() {
        assertFalse(ProviderBusy.isBusy(java.net.SocketException("reset") as Throwable))
        assertFalse(ProviderBusy.isBusy(RuntimeException(java.io.IOException("x")) as Throwable))
    }
}
