package com.castivio.playback.api

/**
 * Where a channel's address was redirected to, asked before the press (owner, 2026-12-08).
 *
 * A provider's first address answers a press with a redirect to the server that sends the stream, and on the owner's
 * reports that answer was most of the wait: 0.7 to 3.2 seconds of a 1.5 to 4.1 second opening, with the stream's own
 * server answering in a fifth of a second after it. A row the remote rests on is asked that question then, and the answer
 * is kept here for the press that follows.
 *
 * An answer is kept for [TTL_MS] -- the owner's reports show the provider's redirect changing within two minutes -- and
 * is given once: the address may carry a token the server will not honour twice, and an engine that opens the channel
 * again later asks the first address, as it always did. A host that answered with the stream itself rather than a
 * redirect is noted, and its channels are not asked ahead again: asking would open a stream to close it.
 *
 * Pure and thread-safe, so the rule is tested without a player.
 */
class AheadAddresses(private val clock: () -> Long) {

    private val answers = LinkedHashMap<String, Pair<String, Long>>()
    private val direct = HashSet<String>()

    /** [asked] was redirected to [target] at the clock's now. */
    @Synchronized
    fun redirected(asked: String, target: String) {
        if (target == asked) return
        answers[asked] = target to clock()
        if (answers.size > MAX_KEPT) answers.keys.firstOrNull()?.let(answers::remove)
    }

    /** [host] answered with the stream itself: nothing to ask ahead of a press there. */
    @Synchronized
    fun answersDirectly(host: String) {
        direct += host
    }

    /** Whether a row on [host] is worth asking ahead. */
    @Synchronized
    fun worthAsking(host: String): Boolean = host !in direct

    /** Whether [asked] has an answer still fresh, without using it: a row already asked is not asked again. */
    @Synchronized
    fun has(asked: String): Boolean = fresh(asked) != null

    /** The address [asked] was redirected to, if it was asked less than [TTL_MS] ago; given once, then forgotten. */
    @Synchronized
    fun take(asked: String): String? = fresh(asked).also { answers.remove(asked) }

    private fun fresh(asked: String): String? {
        val (target, at) = answers[asked] ?: return null
        if (clock() - at >= TTL_MS) {
            answers.remove(asked)
            return null
        }
        return target
    }

    companion object {
        /** How long an answer is trusted: under the two minutes the provider's redirect was seen to change within. */
        const val TTL_MS: Long = 60_000

        /** How long the remote rests on a row before it is asked: a row passed over on the way down is not. */
        const val REST_MS: Long = 500

        /** A list scrolled through slowly asks a few dozen; more than this is old and dropped. */
        const val MAX_KEPT: Int = 32
    }
}
