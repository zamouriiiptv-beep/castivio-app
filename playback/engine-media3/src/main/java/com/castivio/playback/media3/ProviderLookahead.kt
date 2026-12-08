package com.castivio.playback.media3

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.castivio.core.common.StreamLookahead
import com.castivio.playback.api.AheadAddresses
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * The player's side of [StreamLookahead] (owner, 2026-12-08), on one quiet thread of its own:
 *
 * - **warm**: the provider's host name looked up once, so the first channel of the list does not pay for it (0.8 s on
 *   the owner's first channel).
 * - **rest**: a row the remote stays on for [AheadAddresses.REST_MS] has its first address asked, with redirects not
 *   followed: the answer -- where the stream really is -- is kept in [book] for the press, and the response is closed
 *   without its body. A host that answers with the stream itself is noted and not asked again.
 *
 * Its connections are the players' own ([Media3Engine.sharedConnections]), so the connection opened to ask is the one
 * the press then uses.
 */
@Singleton
class ProviderLookahead @Inject constructor(
    /** The application's client, for its name lookups alone, as the engines use it. Null in a test. */
    appHttp: OkHttpClient?,
) : StreamLookahead {

    private val dns: Dns = appHttp?.dns ?: Dns.SYSTEM

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(Media3Engine.sharedConnections)
            .dns(dns)
            .connectTimeout(Media3Engine.CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(ASK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(ASK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val thread: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { work ->
            Thread(work, THREAD).apply {
                priority = Thread.MIN_PRIORITY
                isDaemon = true
            }
        }
    }

    private val warmed = HashSet<String>()

    @Volatile
    private var pending: ScheduledFuture<*>? = null

    override fun warm(url: String) {
        val host = url.toHttpUrlOrNull()?.host ?: return
        synchronized(warmed) { if (!warmed.add(host)) return }
        runCatching { thread.execute { runCatching { dns.lookup(host) } } }
    }

    override fun rest(url: String) {
        pending?.cancel(false)
        val parsed = url.toHttpUrlOrNull() ?: return
        if (!book.worthAsking(parsed.host) || book.has(url)) return
        pending = runCatching {
            thread.schedule({ ask(url) }, AheadAddresses.REST_MS, TimeUnit.MILLISECONDS)
        }.getOrNull()
    }

    private fun ask(url: String) {
        val request = runCatching { Request.Builder().url(url).get().build() }.getOrNull() ?: return
        try {
            client.newCall(request).execute().use { response ->
                val location = response.header("Location")
                when {
                    response.isRedirect && location != null -> {
                        val target = response.request.url.resolve(location)?.toString() ?: return
                        book.redirected(url, target)
                    }
                    response.isSuccessful -> book.answersDirectly(request.url.host)
                }
            }
        } catch (failure: IOException) {
            // Nothing is lost: the press asks the first address, as it always did.
            Log.i(TAG, "asking ahead failed: ${failure.javaClass.simpleName}")
        }
    }

    companion object {
        private const val TAG = "ProviderLookahead"
        private const val THREAD = "castivio-lookahead"

        /** Longer than the slowest redirect the owner measured (3.2 s), and no longer: nobody is waiting on it. */
        private const val ASK_TIMEOUT_MS = 5_000L

        /** The answers, for whichever engine opens the channel. One for the process, as the connections are. */
        internal val book = AheadAddresses(SystemClock::elapsedRealtime)
    }
}

/**
 * The stream's source, opened at the address asked ahead of the press when there is one -- see [ProviderLookahead] --
 * and at the address it was given when there is not, or when that one is refused: a refused answer costs one request,
 * and the press then waits as it always did.
 */
@OptIn(UnstableApi::class)
internal class AheadDataSource(
    private val upstream: DataSource,
    private val book: AheadAddresses = ProviderLookahead.book,
) : DataSource by upstream {

    override fun open(dataSpec: DataSpec): Long {
        val ahead = if (dataSpec.position == 0L) book.take(dataSpec.uri.toString()) else null
        if (ahead == null) return upstream.open(dataSpec)
        return try {
            upstream.open(dataSpec.withUri(Uri.parse(ahead)))
        } catch (refused: IOException) {
            Log.i(TAG, "the address asked ahead was refused: ${refused.javaClass.simpleName}")
            runCatching { upstream.close() }
            upstream.open(dataSpec)
        }
    }

    private companion object {
        const val TAG = "AheadDataSource"
    }
}
