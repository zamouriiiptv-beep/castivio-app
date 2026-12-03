package com.castivio.data.playlist

import android.content.Context
import com.castivio.domain.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A refresh cut off is found again by the next launch, per subscription, and forgotten once its section is in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PendingRefreshStoreTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private fun store() = PendingRefreshStore { context.getSharedPreferences("pending_test", Context.MODE_PRIVATE) }

    @Test
    fun `what one launch kept the next one reads`() {
        store().add("a", MediaKind.MOVIE)
        store().add("a", MediaKind.SERIES)
        store().add("b", MediaKind.LIVE)

        assertEquals(setOf(MediaKind.MOVIE, MediaKind.SERIES), store().of("a"))
        assertEquals(setOf(MediaKind.LIVE), store().of("b"))
    }

    @Test
    fun `a section that ended is forgotten, and only that one`() {
        val store = store()
        store.add("a", MediaKind.MOVIE)
        store.add("a", MediaKind.SERIES)

        store.remove("a", MediaKind.MOVIE)
        assertEquals(setOf(MediaKind.SERIES), store.of("a"))

        store.remove("a", MediaKind.SERIES)
        store.remove("a", MediaKind.SERIES)
        assertEquals(emptySet<MediaKind>(), store.of("a"))
    }
}
