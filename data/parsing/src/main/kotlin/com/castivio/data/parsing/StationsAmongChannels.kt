package com.castivio.data.parsing

import com.castivio.domain.CatalogItem
import com.castivio.domain.CatalogWriter
import com.castivio.domain.ImportMode
import com.castivio.domain.MediaGroup
import com.castivio.domain.MediaKind

/**
 * The stations a provider files among its television channels, put in the radio as well (owner, 2026-12-03: a panel's
 * "AR| MOROCCO" holds Cap Radio, Hit Radio, Med Radio and Chada FM beside the Moroccan channels, and the radio showed none
 * of them, because a category is radio only when its own name says so).
 *
 * A channel whose name says it is a station -- see [MediaClassifier.isRadioLabel] -- is written twice: as the channel it
 * is, where the provider put it, and as a station, in a radio category of the same name as its channel category. Nothing
 * else of the channels changes, and no request is made: the stations are in the reply the channels are read from.
 *
 * The station's copy has an id of its own, so a favourite or a place in the history of either is the one it was made on.
 * The name is all there is to go by: a station named for itself alone, "Aswat", is not recognised.
 */
class StationsAmongChannels(private val inner: CatalogWriter) : CatalogWriter by inner {

    private var sourceId: String? = null
    private var live = false

    /** The channel categories written by this load, by id: the name a station's radio category takes. */
    private val liveNames = HashMap<String, String>()

    /** The radio categories already written for stations, so each is written once a load. */
    private val radioGroups = HashSet<String>()

    override fun begin(sourceId: String, mode: ImportMode, sections: Set<MediaKind>) {
        this.sourceId = sourceId
        live = MediaKind.LIVE in sections
        liveNames.clear()
        radioGroups.clear()
        inner.begin(sourceId, mode, sections)
    }

    override fun writeGroups(groups: List<MediaGroup>) {
        if (live) for (group in groups) if (group.kind == MediaKind.LIVE) liveNames[group.id] = group.name
        inner.writeGroups(groups)
    }

    override fun writeItems(items: List<CatalogItem>) {
        val source = sourceId
        if (!live || source == null || items.none { it.isStation() }) {
            inner.writeItems(items)
            return
        }
        val stations = ArrayList<CatalogItem>()
        val newGroups = ArrayList<MediaGroup>()
        for (item in items) {
            if (!item.isStation()) continue
            val radioGroup = item.groupId?.let { liveId ->
                val name = liveNames[liveId] ?: return@let null
                StableIds.group(source, MediaKind.RADIO, name).also { id ->
                    if (radioGroups.add(id)) newGroups += MediaGroup(id, name, MediaKind.RADIO)
                }
            }
            stations += item.copy(
                id = StableIds.item(source, STATION_KEY + item.id),
                kind = MediaKind.RADIO,
                groupId = radioGroup,
            )
        }
        // The categories before the rows that point at them.
        if (newGroups.isNotEmpty()) inner.writeGroups(newGroups)
        inner.writeItems(items + stations)
    }

    private fun CatalogItem.isStation(): Boolean = kind == MediaKind.LIVE && MediaClassifier.isRadioLabel(title)

    private companion object {
        /** What a station's id is made from, beside its channel's: never a key the import gives a row of its own. */
        const val STATION_KEY = "station-of:"
    }
}
