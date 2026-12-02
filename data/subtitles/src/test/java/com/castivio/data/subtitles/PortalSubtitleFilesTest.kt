package com.castivio.data.subtitles

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A subtitle file asked of the portal, against a real server on localhost: what is sent, how the file comes back, and
 * which sentence each refusal becomes. Robolectric for `org.json` and `android.util.Log`, as the search's tests.
 */
@RunWith(RobolectricTestRunner::class)
class PortalSubtitleFilesTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun files() = PortalSubtitleFiles(
        client = OkHttpClient(),
        endpoint = { server.url("/api/v1/device/subtitle").toString() },
        device = { "AA:BB:CC:00:11:22" to "482731" },
    )

    @Test
    fun `the file comes back as cues, asked for with the device and the file id`() = runTest {
        server.enqueue(MockResponse().setBody("1\n00:00:01,000 --> 00:00:02,000\nHello\n").setHeader("X-Castivio-Kept", "yes"))

        val result = files().fetch(71)

        val sent = server.takeRequest()
        assertEquals("POST", sent.method)
        assertTrue(sent.path.orEmpty().endsWith("/device/subtitle"))
        val body = JSONObject(sent.body.readUtf8())
        assertEquals("AA:BB:CC:00:11:22", body.getString("macAddress"))
        assertEquals("482731", body.getString("deviceKey"))
        assertEquals(71L, body.getLong("fileId"))
        assertTrue(result is SubtitleResult.Found)
        assertEquals(listOf("Hello"), (result as SubtitleResult.Found).value.cues.single().lines)
    }

    @Test
    fun `each refusal becomes the sentence it means, and the development line names it`() = runTest {
        val cases = listOf(
            503 to "not_configured" to SubtitleFailure.NOT_CONFIGURED,
            503 to "out_of_downloads" to SubtitleFailure.OUT_OF_DOWNLOADS,
            429 to "too_many" to SubtitleFailure.RATE_LIMITED,
            429 to "busy" to SubtitleFailure.RATE_LIMITED,
            403 to "device_not_verified" to SubtitleFailure.REFUSED,
            502 to "unavailable" to SubtitleFailure.NETWORK,
        )
        val files = files()
        for ((answer, expected) in cases) {
            val (status, reason) = answer
            server.enqueue(MockResponse().setResponseCode(status).setBody("""{"error":"$reason"}"""))

            assertEquals(reason, SubtitleResult.Refused(expected), files.fetch(1))
            assertEquals("portal · $status · $reason", files.lastRefusal)
        }
    }

    @Test
    fun `a body that is not a subtitle file is unreadable, not a crash`() = runTest {
        server.enqueue(MockResponse().setBody("not a subtitle file at all"))

        assertEquals(SubtitleResult.Refused(SubtitleFailure.UNREADABLE), files().fetch(1))
    }

    @Test
    fun `a portal that cannot be reached is the network, and says what was thrown`() = runTest {
        server.shutdown()
        val files = files()

        assertEquals(SubtitleResult.Refused(SubtitleFailure.NETWORK), files.fetch(1))
        assertTrue(files.lastRefusal.orEmpty().startsWith("portal · "))
    }
}
