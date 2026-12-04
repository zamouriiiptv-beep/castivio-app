package com.castivio.playback.api

/**
 * A live channel asked for nearer the broadcast is opened as segments where its server offers them (owner, 2026-12-04).
 *
 * A transport stream starts with the seconds its server holds -- twenty, on the owner's subscription -- and [BurstSkip] can
 * only drop them by reading them: on a line barely faster than the channel that takes as long as the seconds themselves, and
 * the channel stays behind. The same channel as a playlist of segments (HLS) has no such seconds: the player asks for the
 * newest segment and starts there. An Xtream server serves every live channel both ways, at the same address with
 * `.m3u8` in place of `.ts`, unless its operator turned that off.
 *
 * So the player tries the playlist first and goes back to the transport stream when the server refuses it, does not
 * answer in [ANSWER_MS], or gives no picture in [TRIAL_MS] after answering. Each server's answer is remembered in
 * [HlsVerdicts] -- a refusal for good, on the device, and a slow answer for as long as the app runs -- so it is paid
 * once and an acceptance opens the next channel straight on its playlist. Nothing to set: the player decides.
 *
 * Pure: the engine asks for the twin and reports how the trial went.
 */
object NearLiveHls {

    /**
     * How long a playlist is given to show its first picture, **counted from its server's answer**, before the transport
     * stream is opened in its place (owner, 2026-12-04). Counted from the press it was spent on a server slow to answer --
     * three seconds and more on the owner's subscription, for the transport stream as well -- and the playlist was
     * called slow for what was the server's wait.
     */
    const val TRIAL_MS = 2_500L

    /** How long the playlist's server is given to answer at all, from the open, before the transport stream is opened. */
    const val ANSWER_MS = 5_000L

    /**
     * The playlist address of a live channel's transport stream, or null where there is none to guess: an address outside
     * an Xtream `/live/` path, one already a playlist, or one ending in something other than `.ts` or a bare stream id.
     */
    fun twinOf(url: String): String? {
        val queryAt = url.indexOfAny(charArrayOf('?', '#')).let { if (it < 0) url.length else it }
        val path = url.substring(0, queryAt)
        val rest = url.substring(queryAt)
        if (!path.contains("/live/", ignoreCase = true)) return null
        val name = path.substringAfterLast('/')
        if (name.isEmpty()) return null
        val dot = name.lastIndexOf('.')
        return when {
            dot < 0 -> if (name.all { it.isDigit() }) "$path.m3u8$rest" else null
            name.substring(dot + 1).equals("ts", ignoreCase = true) -> path.substring(0, path.length - 2) + "m3u8" + rest
            else -> null
        }
    }

    /** The server an address belongs to, which is what a verdict is remembered by: its scheme, host and port. */
    fun serverOf(url: String): String {
        val schemeEnd = url.indexOf("://")
        val hostStart = if (schemeEnd < 0) 0 else schemeEnd + 3
        val hostEnd = url.indexOfAny(charArrayOf('/', '?', '#'), hostStart).let { if (it < 0) url.length else it }
        return url.substring(0, hostEnd).lowercase()
    }
}

/**
 * What each server answered when its channels were asked for as playlists.
 *
 * A server that **refused** one -- an error for the playlist, not a slow answer -- is kept in [Keeper], on the device, so
 * the trial is not paid again with every start of the app (owner, 2026-12-04). One that was only slow is kept for as
 * long as the app runs: on a better network it may well answer in time, and a slow moment must not cost a server its
 * playlists for good.
 */
open class HlsVerdicts {
    private val refused = HashSet<String>()
    private var keeper: Keeper? = null

    /** Where the lasting refusals are kept: the platform's own storage, given once by the engine. */
    interface Keeper {
        fun load(): Set<String>
        fun save(servers: Set<String>)
    }

    private var loaded = false

    /**
     * Keeps every new lasting refusal in [keeper], and reads the ones it holds when they are first asked about -- not
     * here, so the platform's storage has had the time to read its file. The first keeper given is the one kept.
     */
    @Synchronized
    open fun keepIn(keeper: Keeper) {
        if (this.keeper != null) return
        this.keeper = keeper
    }

    private fun load() {
        if (loaded) return
        val kept = keeper ?: return
        refused += kept.load()
        loaded = true
    }

    /** Whether to try [server]'s playlists: yes, unless it refused one. */
    @Synchronized
    open fun worthTrying(server: String): Boolean {
        load()
        return server !in refused
    }

    /**
     * [server] gave no playlist picture in time, or refused it: its transport streams are opened from now on -- for good,
     * on the device, when [lasting], and otherwise for as long as the app runs.
     */
    @Synchronized
    open fun refuse(server: String, lasting: Boolean = false) {
        load()
        refused += server
        if (lasting) {
            val kept = keeper ?: return
            kept.save(kept.load() + server)
        }
    }

    companion object Shared : HlsVerdicts()
}
