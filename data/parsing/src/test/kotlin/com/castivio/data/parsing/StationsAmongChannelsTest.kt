package com.castivio.data.parsing

import com.castivio.domain.CatalogItem
import com.castivio.domain.CatalogWriter
import com.castivio.domain.ImportMode
import com.castivio.domain.ImportSummary
import com.castivio.domain.MediaGroup
import com.castivio.domain.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The stations a provider files among its channels reach the radio too (owner, 2026-12-03: "AR| MOROCCO" held Cap Radio,
 * Med Radio and Chada FM among the Moroccan channels, and the radio showed none of them).
 */
class StationsAmongChannelsTest {

    private val inner = Recording()
    private val writer = StationsAmongChannels(inner)
    private val morocco = MediaGroup("g-ma", "AR| MOROCCO", MediaKind.LIVE)

    @Test
    fun `a station among the channels is a channel still, and a station in a radio category of the same name`() {
        writer.begin("src", ImportMode.APPEND, setOf(MediaKind.LIVE))
        writer.writeGroups(listOf(morocco))
        writer.writeItems(listOf(channel("1", "2M MONDE"), channel("2", "CAP RADIO MAROC"), channel("3", "CHADA FM MAROC")))

        assertEquals(listOf("2M MONDE", "CAP RADIO MAROC", "CHADA FM MAROC"), inner.items.filter { it.kind == MediaKind.LIVE }.map { it.title })
        val stations = inner.items.filter { it.kind == MediaKind.RADIO }
        assertEquals(listOf("CAP RADIO MAROC", "CHADA FM MAROC"), stations.map { it.title })
        val radio = inner.groups.single { it.kind == MediaKind.RADIO }
        assertEquals("AR| MOROCCO", radio.name)
        assertTrue(stations.all { it.groupId == radio.id })
        assertNotEquals("a station is not its channel's row", "2", stations.first().id)
        assertEquals("the same address", "http://panel/2", stations.first().streamUrl)
    }

    @Test
    fun `the radio category is written once, before the stations that point at it`() {
        writer.begin("src", ImportMode.APPEND, setOf(MediaKind.LIVE))
        writer.writeGroups(listOf(morocco))
        writer.writeItems(listOf(channel("1", "MED RADIO")))
        writer.writeItems(listOf(channel("2", "HIT RADIO")))

        assertEquals(1, inner.groups.count { it.kind == MediaKind.RADIO })
        assertEquals("the channels' category, then the radio's, then the rows", listOf("begin", "group", "group", "items", "items"), inner.calls)
    }

    @Test
    fun `the same station is the same row on every load`() {
        writer.begin("src", ImportMode.APPEND, setOf(MediaKind.LIVE))
        writer.writeGroups(listOf(morocco))
        writer.writeItems(listOf(channel("2", "CAP RADIO")))
        val first = inner.items.single { it.kind == MediaKind.RADIO }.id
        inner.items.clear()
        writer.begin("src", ImportMode.REPLACE, setOf(MediaKind.LIVE))
        writer.writeGroups(listOf(morocco))
        writer.writeItems(listOf(channel("2", "CAP RADIO")))

        assertEquals(first, inner.items.single { it.kind == MediaKind.RADIO }.id)
    }

    @Test
    fun `a load of anything but the channels writes what it was given`() {
        writer.begin("src", ImportMode.APPEND, setOf(MediaKind.MOVIE))
        writer.writeItems(listOf(channel("1", "RADIO DAYS").copy(kind = MediaKind.MOVIE)))

        assertEquals(1, inner.items.size)
        assertFalse(inner.groups.any { it.kind == MediaKind.RADIO })
    }

    @Test
    fun `radio is known in the languages providers write in, and only as a word`() {
        for (name in listOf(
            "HIT RADIO", "Chada FM", "راديو مارس", "إذاعة القرآن", "رادیو جوان", "TRT RADYO 1", "Rádio Comercial",
            "Радио Рекорд", "Радіо Рокс", "רדיו תל אביב", "ラジオ日本", "KBS 라디오", "中国之声电台", "วิทยุ 1",
        )) assertTrue(name, MediaClassifier.isRadioLabel(name))
        for (name in listOf("RADIOACTIVE MAN", "AFMC", "2M MONDE", "SKYROCK")) assertFalse(name, MediaClassifier.isRadioLabel(name))
    }

    private fun channel(id: String, title: String) =
        CatalogItem(id = id, sourceId = "src", kind = MediaKind.LIVE, title = title, streamUrl = "http://panel/$id", groupId = morocco.id)

    private class Recording : CatalogWriter {
        val items = mutableListOf<CatalogItem>()
        val groups = mutableListOf<MediaGroup>()
        val calls = mutableListOf<String>()
        override fun begin(sourceId: String, mode: ImportMode, sections: Set<MediaKind>) { calls += "begin" }
        override fun writeGroups(groups: List<MediaGroup>) { this.groups += groups; calls += "group" }
        override fun writeItems(items: List<CatalogItem>) { this.items += items; calls += "items" }
        override fun commit() = Unit
        override fun finish(summary: ImportSummary) = Unit
        override fun abort(cause: Throwable?) = Unit
    }
}
