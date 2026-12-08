package com.castivio.playback.api

/**
 * Where a film's address was last redirected to, for the requests of the same open (owner, 2026-12-08).
 *
 * A film whose index is at its end is asked for three times as it opens -- its start, its index, its start again -- and
 * each request went through the provider's redirect again: 0.15 to 0.4 s of every one of them, on the owner's reports.
 * The address the first answer ended at is asked directly by the ones after it, and so is every seek of the film. That
 * is fewer requests to the provider, not more; an address the server no longer honours is forgotten, and the request
 * goes through the redirect as it always did.
 *
 * Kept for [TTL_MS], so a film paused for an evening does not try an address its server has long since retired. One per
 * open: a new film begins with none. A channel's are kept for the process, for [LIVE_TTL_MS]: a channel returned to a
 * moment later goes straight to where it last played (owner, 2026-12-08). Pure and thread-safe, so the rule is tested
 * without a player.
 */
class FinalAddresses(private val clock: () -> Long, private val ttlMs: Long = TTL_MS) {

    private val finals = HashMap<String, Pair<String, Long>>()

    /** [asked] was answered from [final]; the same address is not a redirect, and is not kept. */
    @Synchronized
    fun answered(asked: String, final: String) {
        if (final == asked) return
        finals[asked] = final to clock()
    }

    /** The address [asked] last ended at, if it is fresh. */
    @Synchronized
    fun finalOf(asked: String): String? {
        val (final, at) = finals[asked] ?: return null
        if (clock() - at >= ttlMs) {
            finals.remove(asked)
            return null
        }
        return final
    }

    /** The server refused the address [asked] ended at: the next request goes through the redirect. */
    @Synchronized
    fun refused(asked: String) {
        finals.remove(asked)
    }

    companion object {
        /** Ten minutes: long enough for the opening and the seeks of a sitting, short of a token's usual life. */
        const val TTL_MS: Long = 10 * 60_000L

        /** A channel's: under the two minutes the owner's provider was seen to change a channel's address within. */
        const val LIVE_TTL_MS: Long = 90_000L
    }
}
