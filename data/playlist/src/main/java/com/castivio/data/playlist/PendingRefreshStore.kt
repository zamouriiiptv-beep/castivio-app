package com.castivio.data.playlist

import android.content.SharedPreferences
import com.castivio.domain.MediaKind
import com.castivio.domain.PendingRefreshes

/**
 * [PendingRefreshes] in `SharedPreferences`: per subscription, the names of the sections whose refresh has not finished.
 * Written with `apply()` when a refresh is asked for and when a section's ends -- a few times per press -- so the next
 * launch reads what the last one left.
 */
class PendingRefreshStore(private val prefs: () -> SharedPreferences) : PendingRefreshes {

    override fun of(sourceId: String): Set<MediaKind> =
        prefs().getStringSet(key(sourceId), null).orEmpty()
            .mapNotNullTo(HashSet()) { name -> MediaKind.entries.firstOrNull { it.name == name } }

    @Synchronized
    override fun add(sourceId: String, kind: MediaKind) {
        val names = HashSet(prefs().getStringSet(key(sourceId), null).orEmpty())
        if (names.add(kind.name)) prefs().edit().putStringSet(key(sourceId), names).apply()
    }

    @Synchronized
    override fun remove(sourceId: String, kind: MediaKind) {
        val names = HashSet(prefs().getStringSet(key(sourceId), null).orEmpty())
        if (!names.remove(kind.name)) return
        prefs().edit().apply { if (names.isEmpty()) remove(key(sourceId)) else putStringSet(key(sourceId), names) }.apply()
    }

    private fun key(sourceId: String) = "$sourceId|pending"
}
