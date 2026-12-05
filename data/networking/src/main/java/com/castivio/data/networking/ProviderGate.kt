package com.castivio.data.networking

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Response
import okhttp3.ResponseBody
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * At most [permits] calls at once to the provider's server, whatever they are for (owner, 2026-12-05).
 *
 * A panel that is asked too much at once stops answering the network that asked: not a refusal, its firewall drops the
 * connections, and the viewer's home is cut off from their subscription until its address changes. The import was held to four
 * categories at once, but the pictures had twelve to a host of their own, and a poster wall on a panel that serves its own
 * posters asked it for sixteen at a time. So the limit is the server's and not the caller's: one count for a host, shared by
 * the import, the details, the guide and the pictures.
 *
 * **Only the provider's hosts.** A host is the provider's once one of its API clients names it ([register]); every other host
 * -- a film database's pictures, a logo on a public site -- is not counted here and keeps the limits it had. Playback is not
 * counted either: the player has a client of its own, and a picture must never stand between a viewer and their channel.
 *
 * **A call holds its place until its reply is closed,** not until its headers arrive: a catalogue is read as it streams, and
 * the panel counts the connection for as long as it is open.
 *
 * **Never forever.** A call waits at most [waitMs] for a place and then goes anyway: a reply that somebody forgot to close
 * must cost a pause, not the application's every later call.
 */
class ProviderGate(
    private val permits: Int = PER_HOST,
    private val waitMs: Long = WAIT_MS,
) : Interceptor {

    private val hosts = ConcurrentHashMap<String, Semaphore>()

    init {
        require(permits > 0) { "permits $permits" }
    }

    /** [base], a provider's address as the viewer typed it, is the provider's: its calls are counted from now on. */
    fun register(base: String) {
        val host = base.trim().let { if ("://" in it) it else "http://$it" }.toHttpUrlOrNull()?.host ?: return
        hosts.putIfAbsent(host, Semaphore(permits, true))
    }

    /** Whether [host] is counted. */
    fun counts(host: String): Boolean = hosts.containsKey(host)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val gate = hosts[request.url.host] ?: return chain.proceed(request)
        val held = try {
            gate.tryAcquire(waitMs, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("interrupted waiting for a place on ${request.url.host}")
        }
        if (!held) return chain.proceed(request)

        val released = AtomicBoolean(false)
        val release = { if (released.compareAndSet(false, true)) gate.release() }
        val response = try {
            chain.proceed(request)
        } catch (t: Throwable) {
            release()
            throw t
        }
        val body = response.body ?: return response.also { release() }
        return response.newBuilder().body(ReleasingBody(body, release)).build()
    }

    /** The reply's body, which gives the place back the first time it is closed -- by its source or by itself. */
    private class ReleasingBody(private val inner: ResponseBody, private val release: () -> Unit) : ResponseBody() {
        private val source: BufferedSource by lazy {
            object : ForwardingSource(inner.source()) {
                override fun close() {
                    try {
                        super.close()
                    } finally {
                        release()
                    }
                }
            }.buffer()
        }

        override fun contentType(): MediaType? = inner.contentType()

        override fun contentLength(): Long = inner.contentLength()

        override fun source(): BufferedSource = source

        override fun close() {
            try {
                inner.close()
            } finally {
                release()
            }
        }
    }

    companion object {
        /** Four, the import's own number: the limit under which no panel has yet cut the owner's network off. */
        const val PER_HOST = 4

        /** The longest a call waits for a place before it goes regardless. */
        const val WAIT_MS = 30_000L

        /**
         * The application's one gate: on its shared client ([HttpClientProvider]), and told the provider's hosts by the API
         * clients that talk to them. One for the process, as the server it protects is one.
         */
        val SHARED = ProviderGate()
    }
}
