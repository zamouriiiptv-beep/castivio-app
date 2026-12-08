package com.castivio.core.common

/**
 * What the channel list tells the player's network before a press (owner, 2026-12-08): the wait of an opening was mostly
 * the provider's first address answering with its redirect, and its name being looked up for the first channel.
 *
 * A seam and not a dependency: the list knows nothing of the player, and the player's implementation decides what is
 * worth doing with what it is told. Nothing it does is seen, and nothing a viewer does waits on it.
 */
interface StreamLookahead {

    /** The list of channels was opened, and [url] is one of them: the provider's host is worth finding now. */
    fun warm(url: String)

    /** The remote is on the row of [url]: if it stays there, its redirect is worth asking for before the press. */
    fun rest(url: String)

    /** Nothing at all: a test's, and a build's with no player. */
    object None : StreamLookahead {
        override fun warm(url: String) = Unit
        override fun rest(url: String) = Unit
    }
}
