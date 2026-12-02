package com.castivio.data.playlist

import android.content.SharedPreferences
import com.castivio.domain.MediaKind

/**
 * The categories of a section that a load committed before it was cut off, kept so the next load of that section goes on
 * from there rather than from nought (owner, 2026-12-02: "the films start again from zero, not from where the last load
 * stopped").
 *
 * A section's load is cut off often: the app is closed, a channel starts playing and a load nobody pressed for gives way,
 * the network drops. Its categories are written and committed as they arrive, so what was committed is on the device; only
 * the list of which categories those were was lost, and the next load fetched every one again. That list is what is kept
 * here, per subscription and section, as each commit makes categories durable -- and forgotten when a load of the section
 * ends with every category in, so the next one fetches everything afresh.
 *
 * **It goes stale.** A list older than [MAX_AGE_MS] is not used: categories committed that long ago are not "the load that
 * was just cut off" but an old copy, and a refresh then fetches them again as it should.
 */
interface SectionResume {

    /** The group ids already committed by an unfinished load of [kind] of [sourceId], or none. */
    fun done(sourceId: String, kind: MediaKind, nowMs: Long): Set<String>

    /** [groupIds] were committed by the load of [kind] of [sourceId] that is running. */
    fun add(sourceId: String, kind: MediaKind, groupIds: Collection<String>, nowMs: Long)

    /** The load of [kind] of [sourceId] ended with everything in: the next one starts afresh. */
    fun clear(sourceId: String, kind: MediaKind)

    /** Keeps nothing: every load starts from nought. What a test of the importer that is not about this has. */
    object None : SectionResume {
        override fun done(sourceId: String, kind: MediaKind, nowMs: Long): Set<String> = emptySet()
        override fun add(sourceId: String, kind: MediaKind, groupIds: Collection<String>, nowMs: Long) = Unit
        override fun clear(sourceId: String, kind: MediaKind) = Unit
    }

    companion object {
        /** How long a cut-off load's list is gone on from: half a day. */
        const val MAX_AGE_MS = 12L * 60 * 60 * 1000
    }
}

/**
 * [SectionResume] in `SharedPreferences`: a set of group ids and the time the load began, per subscription and section.
 * Written with `apply()` on every commit of a load, which is a few times a minute at most -- a handful of strings, off the
 * main thread, that the next launch can read.
 */
class SectionResumeStore(private val prefs: () -> SharedPreferences) : SectionResume {

    override fun done(sourceId: String, kind: MediaKind, nowMs: Long): Set<String> {
        val p = prefs()
        val began = p.getLong(atKey(sourceId, kind), NEVER)
        if (began == NEVER || nowMs - began !in 0..SectionResume.MAX_AGE_MS) return emptySet()
        return p.getStringSet(idsKey(sourceId, kind), null)?.toSet().orEmpty()
    }

    @Synchronized
    override fun add(sourceId: String, kind: MediaKind, groupIds: Collection<String>, nowMs: Long) {
        if (groupIds.isEmpty()) return
        val p = prefs()
        val began = p.getLong(atKey(sourceId, kind), NEVER)
        val fresh = began == NEVER || nowMs - began !in 0..SectionResume.MAX_AGE_MS
        val ids = if (fresh) HashSet() else HashSet(p.getStringSet(idsKey(sourceId, kind), null).orEmpty())
        ids += groupIds
        p.edit()
            .putStringSet(idsKey(sourceId, kind), ids)
            .apply { if (fresh) putLong(atKey(sourceId, kind), nowMs) }
            .apply()
    }

    @Synchronized
    override fun clear(sourceId: String, kind: MediaKind) {
        prefs().edit().remove(idsKey(sourceId, kind)).remove(atKey(sourceId, kind)).apply()
    }

    private fun idsKey(sourceId: String, kind: MediaKind) = "$sourceId|${kind.name}|ids"
    private fun atKey(sourceId: String, kind: MediaKind) = "$sourceId|${kind.name}|at"

    private companion object {
        const val NEVER = -1L
    }
}
