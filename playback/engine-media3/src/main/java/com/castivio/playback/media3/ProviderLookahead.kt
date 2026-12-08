package com.castivio.playback.media3

import com.castivio.core.common.StreamLookahead
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * The player's side of [StreamLookahead] (owner, 2026-12-08): the provider's host name looked up once, on a quiet thread
 * of its own, when the list of channels opens -- with the lookups the engines use, so the first channel's open finds the
 * answer already there (0.8 s on the owner's first channel). Only a name is asked: no request reaches the provider.
 */
@Singleton
class ProviderLookahead @Inject constructor(
    /** The application's client, for its name lookups alone, as the engines use it. Null in a test. */
    appHttp: OkHttpClient?,
) : StreamLookahead {

    private val dns: Dns = appHttp?.dns ?: Dns.SYSTEM

    private val thread: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { work ->
            Thread(work, THREAD).apply {
                priority = Thread.MIN_PRIORITY
                isDaemon = true
            }
        }
    }

    private val warmed = HashSet<String>()

    override fun warm(url: String) {
        val host = url.toHttpUrlOrNull()?.host ?: return
        synchronized(warmed) { if (!warmed.add(host)) return }
        runCatching { thread.execute { runCatching { dns.lookup(host) } } }
    }

    private companion object {
        const val THREAD = "castivio-lookahead"
    }
}
