package com.castivio.domain

/**
 * The sections a refresh asked for that have not finished yet, kept so a refresh cut off -- the app closed, the network
 * gone -- goes on from the section it stopped in the next time the app opens, rather than from the first (owner,
 * 2026-12-03: "if it is cut off or I leave the app, the refresh starts again from nought").
 *
 * A section is added when a refresh asks for it and taken away when its load ends with everything in. Per subscription,
 * because a refresh belongs to the subscription it was pressed for.
 */
interface PendingRefreshes {

    /** The sections of [sourceId] whose refresh has not finished. */
    fun of(sourceId: String): Set<MediaKind>

    /** A refresh of [kind] of [sourceId] was asked for. */
    fun add(sourceId: String, kind: MediaKind)

    /** The refresh of [kind] of [sourceId] ended with everything in. */
    fun remove(sourceId: String, kind: MediaKind)

    /** Keeps nothing: a refresh cut off is not gone on with. What a test that is not about this has. */
    object None : PendingRefreshes {
        override fun of(sourceId: String): Set<MediaKind> = emptySet()
        override fun add(sourceId: String, kind: MediaKind) = Unit
        override fun remove(sourceId: String, kind: MediaKind) = Unit
    }
}
