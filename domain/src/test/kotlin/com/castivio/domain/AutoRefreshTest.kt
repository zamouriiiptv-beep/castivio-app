package com.castivio.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoRefreshTest {

    private val hour = 60L * 60 * 1000
    private val now = 1_000L * 24 * hour
    private val loaded = mapOf(
        MediaKind.LIVE to now - 30 * hour,
        MediaKind.MOVIE to now - 2 * hour,
        MediaKind.SERIES to now - 8 * 24 * hour,
    )

    @Test
    fun `daily fetches what arrived a day ago or more`() {
        assertEquals(setOf(MediaKind.LIVE, MediaKind.SERIES), AutoRefresh.due(RefreshEvery.DAILY, loaded, now))
    }

    @Test
    fun `weekly fetches only what is a week old`() {
        assertEquals(setOf(MediaKind.SERIES), AutoRefresh.due(RefreshEvery.WEEKLY, loaded, now))
    }

    @Test
    fun `on open fetches everything on the device, and manual nothing`() {
        assertEquals(loaded.keys, AutoRefresh.due(RefreshEvery.ON_OPEN, loaded, now))
        assertEquals(emptySet<MediaKind>(), AutoRefresh.due(RefreshEvery.MANUAL, loaded, now))
    }

    @Test
    fun `a clock that went back fetches nothing, and a section never opened is not fetched`() {
        assertEquals(emptySet<MediaKind>(), AutoRefresh.due(RefreshEvery.DAILY, mapOf(MediaKind.LIVE to now + hour), now))
        assertEquals(emptySet<MediaKind>(), AutoRefresh.due(RefreshEvery.DAILY, emptyMap(), now))
    }

    @Test
    fun `a kept key is read back, and an unknown one is the default`() {
        RefreshEvery.entries.forEach { assertEquals(it, RefreshEvery.of(it.key)) }
        assertEquals(RefreshEvery.DAILY, RefreshEvery.of("hourly"))
        assertEquals(RefreshEvery.DAILY, RefreshEvery.of(null))
    }
}
