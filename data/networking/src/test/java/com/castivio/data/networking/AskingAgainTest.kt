package com.castivio.data.networking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Which failures a request to the panel is made again for: the ones about the moment, and not a server that never took the
 * connection -- the 37 s the owner waited to be told the subscription's server was down (2026-12-03).
 */
class AskingAgainTest {

    @Test
    fun `a server that never took the connection is not asked again`() {
        assertFalse(isWorthAskingAgain(SocketTimeoutException("connect timed out")))
        assertFalse(isWorthAskingAgain(SocketTimeoutException("failed to connect to panel.example/10.0.0.1 (port 8080) after 5000ms")))
    }

    @Test
    fun `a reply that stalled after the connection is asked again`() {
        assertTrue(isWorthAskingAgain(SocketTimeoutException("timeout")))
        assertTrue(isWorthAskingAgain(SocketTimeoutException("Read timed out")))
        assertTrue(isWorthAskingAgain(SocketTimeoutException(null)))
        assertTrue(isWorthAskingAgain(IOException("unexpected end of stream")))
    }

    @Test
    fun `a name that does not resolve is not asked again`() {
        assertFalse(isWorthAskingAgain(UnknownHostException("panel.example")))
    }

    @Test
    fun `the connection is given five seconds`() {
        assertTrue(HttpClientProvider.create().connectTimeoutMillis == 5_000)
    }
}
