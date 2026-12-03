package com.castivio.feature.home

import com.castivio.core.common.AppError
import com.castivio.domain.SectionLoad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Refresh is green once the provider answered, and the sections it fetches again come in behind it (owner, 2026-12-03): a
 * load still on its way says nothing on Refresh, and one that failed says so once none is still running.
 */
class RefreshBehindTest {

    private val failed = SectionLoad.Failed(AppError.TIMEOUT, retryable = true)
    private val loading = SectionLoad.Loading(items = 10, groups = 2)

    @Test
    fun `a section still loading behind says nothing`() {
        assertNull(refreshFaultWith(null, listOf(loading, SectionLoad.Queued)))
    }

    @Test
    fun `a section that failed behind is said once the others are in`() {
        assertEquals(RefreshFault.Unreachable, refreshFaultWith(null, listOf(failed, SectionLoad.Done(5))))
        assertNull(refreshFaultWith(null, listOf(failed, loading)))
    }

    @Test
    fun `the provider's own answer comes first`() {
        assertEquals(RefreshFault.NoProvider, refreshFaultWith(RefreshFault.NoProvider, listOf(loading)))
    }
}
