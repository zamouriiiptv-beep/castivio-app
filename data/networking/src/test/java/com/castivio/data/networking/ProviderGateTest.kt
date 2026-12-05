package com.castivio.data.networking

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class ProviderGateTest {

    private val server = MockWebServer()
    private val now = AtomicInteger()
    private val most = AtomicInteger()

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                most.accumulateAndGet(now.incrementAndGet(), ::maxOf)
                Thread.sleep(SERVE_MS)
                now.decrementAndGet()
                return MockResponse().setBody("ok")
            }
        }
        server.start()
    }

    @After
    fun stop() = server.shutdown()

    private fun tenAtOnce(gate: ProviderGate): Int {
        most.set(0)
        val client = OkHttpClient.Builder().addInterceptor(gate).build()
        (1..10).map {
            thread { client.newCall(Request.Builder().url(server.url("/x")).build()).execute().use { it.body!!.string() } }
        }.forEach { it.join() }
        return most.get()
    }

    @Test
    fun `the provider's server is never asked more than the limit at once`() {
        val gate = ProviderGate(permits = 2, waitMs = 60_000).also { it.register(server.url("/").toString()) }
        assertTrue(tenAtOnce(gate) <= 2)
    }

    @Test
    fun `a host nobody named as the provider's is not counted`() {
        val gate = ProviderGate(permits = 2, waitMs = 60_000)
        assertFalse(gate.counts(server.hostName))
        assertTrue(tenAtOnce(gate) > 2)
    }

    @Test
    fun `a closed reply gives its place back`() {
        val gate = ProviderGate(permits = 1, waitMs = 60_000).also { it.register("${server.hostName}:${server.port}") }
        val client = OkHttpClient.Builder().addInterceptor(gate).build()
        val started = System.nanoTime()
        repeat(5) { client.newCall(Request.Builder().url(server.url("/y")).build()).execute().use { it.body!!.string() } }
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 30_000)
        assertEquals(5, server.requestCount)
    }

    @Test
    fun `an address typed without a scheme names its host`() {
        val gate = ProviderGate()
        gate.register("panel.example.com:8080")
        assertTrue(gate.counts("panel.example.com"))
    }

    private companion object {
        const val SERVE_MS = 100L
    }
}
