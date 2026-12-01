package com.castivio.feature.activation

import com.castivio.domain.entitlement.EntitlementState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The first screen's licence line: which one each licence gets, and with which fact. */
class LicenceBadgeTest {

    @Test
    fun `a trial shows its days, never fewer than none`() {
        assertEquals(LicenceBadge.Trial(5), licenceBadge(EntitlementState.TrialActive(expiresAtMs = 1, daysRemaining = 5)))
        assertEquals(LicenceBadge.Trial(0), licenceBadge(EntitlementState.TrialActive(expiresAtMs = 1, daysRemaining = -2)))
    }

    @Test
    fun `an active licence shows the day it ends, and lifetime says so`() {
        assertEquals(LicenceBadge.Active(END), licenceBadge(EntitlementState.AnnualActive(expiresAtMs = END, daysRemaining = 300)))
        assertEquals(LicenceBadge.Lifetime, licenceBadge(EntitlementState.Lifetime))
    }

    @Test
    fun `an ended licence shows when, and only a real date`() {
        assertEquals(LicenceBadge.Ended(END), licenceBadge(EntitlementState.AnnualExpired(expiredAtMs = END)))
        assertEquals(LicenceBadge.Ended(null), licenceBadge(EntitlementState.AnnualExpired(expiredAtMs = 0)))
        assertEquals(LicenceBadge.Ended(null), licenceBadge(EntitlementState.TrialExpired))
    }

    @Test
    fun `an epoch end is no date at all, and an unknown licence says nothing`() {
        assertNull(licenceBadge(EntitlementState.AnnualActive(expiresAtMs = 0, daysRemaining = 300)))
        assertNull(licenceBadge(EntitlementState.Unknown))
    }
}

private const val END = 1_827_000_000_000L
