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
 * So the player tries the playlist first, for [TRIAL_MS] at most, and goes back to the transport stream when the server
 * refuses it or is slow to give a picture. Each server's answer is remembered in [HlsVerdicts], so a refusal is paid once
 * and an acceptance opens the next channel straight on its playlist. Nothing to set: the player decides.
 *
 * Pure: the engine asks for the twin and reports how the trial went.
 */
object NearLiveHls {

    /** How long a playlist is given to show its first picture before the transport stream is opened in its place. */
    const val TRIAL_MS = 2_500L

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

/** What each server answered when its channels were asked for as playlists, for as long as the app runs. */
open class HlsVerdicts {
    private val refused = HashSet<String>()

    /** Whether to try [server]'s playlists: yes, unless it refused one. */
    @Synchronized
    open fun worthTrying(server: String): Boolean = server !in refused

    /** [server] gave no picture from a playlist in time, or refused it: its transport streams are opened from now on. */
    @Synchronized
    open fun refuse(server: String) {
        refused += server
    }

    companion object Shared : HlsVerdicts()
}
