package com.castivio.domain.portal

import com.castivio.core.common.AppError
import com.castivio.core.common.Outcome
import com.castivio.domain.PlaylistSource
import com.castivio.domain.ProviderSource
import com.castivio.domain.SourceKind
import com.castivio.domain.SourceRepository
import com.castivio.domain.SyncState
import com.castivio.domain.entitlement.EntitlementRepository
import com.castivio.domain.entitlement.EntitlementState
import com.castivio.domain.entitlement.LicenceReason
import com.castivio.domain.entitlement.RedemptionCredential
import com.castivio.domain.entitlement.StartDestination
import com.castivio.domain.identity.DeviceIdentityRecord
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * How the app opens: the licence server first, then what is on the device. The website is not
 * asked by itself (owner, 2026-12-02): a subscription sent from it arrives when Refresh is pressed.
 */
class AppOpeningTest {

    // --------------------------------------------------------------- the harness

    private val trial = EntitlementState.TrialActive(expiresAtMs = 1_800_000_000_000L, daysRemaining = 7)

    private class Entitlements(var granted: EntitlementState) : EntitlementRepository {
        var established = 0
        var refreshed = 0

        /** What the licence server answers, and how long it takes. By default there is nobody to ask. */
        var server: Outcome<EntitlementState> = Outcome.Failure(AppError.NOT_CONFIGURED)
        var serverDelayMs = 0L
        var serverThrows: Exception? = null
        override val state: Flow<EntitlementState> = emptyFlow()
        override suspend fun current(): EntitlementState = granted
        override suspend fun establish(): EntitlementState {
            established++
            return granted
        }

        override suspend fun refresh(): Outcome<EntitlementState> {
            if (serverDelayMs > 0) delay(serverDelayMs)
            refreshed++
            serverThrows?.let { throw it }
            val answer = server
            if (answer is Outcome.Success) granted = answer.value
            return answer
        }

        override suspend fun redeem(credential: RedemptionCredential): Outcome<EntitlementState> =
            throw UnsupportedOperationException()

        override suspend fun identity(): DeviceIdentityRecord = throw UnsupportedOperationException()
    }

    /** Only what the opening asks of it: whether something is on the device. */
    private class Sources(var active: ProviderSource? = null) : SourceRepository {
        override suspend fun activeNow(): ProviderSource? = active

        override suspend fun register(source: PlaylistSource, label: String?): ProviderSource =
            throw UnsupportedOperationException()

        override fun sources(): Flow<List<ProviderSource>> = throw UnsupportedOperationException()
        override fun active(): Flow<ProviderSource?> = throw UnsupportedOperationException()
        override suspend fun get(id: String): ProviderSource? = throw UnsupportedOperationException()
        override suspend fun save(source: ProviderSource) = throw UnsupportedOperationException()
        override suspend fun setActive(id: String) = throw UnsupportedOperationException()
        override suspend fun recordCatalogueImport(id: String, sync: SyncState) = throw UnsupportedOperationException()
        override suspend fun recordEpgImport(id: String, atMs: Long) = throw UnsupportedOperationException()
        override suspend fun delete(id: String) = throw UnsupportedOperationException()
    }

    private val sent = ProviderSource(id = "x:line.example.com:8080:bob", kind = SourceKind.XTREAM, label = "Sent", url = null)
    private val existing = ProviderSource(id = "m:https://list.example.com/old.m3u8", kind = SourceKind.M3U_URL, label = "Old", url = null)

    private val entitlements = Entitlements(trial)
    private val sources = Sources()

    private fun appOpening() = AppOpening(entitlements, sources)

    // ------------------------------------------------------- the licence comes first

    @Test
    fun `a device that may not be used goes to the licence screen`() = runTest {
        entitlements.granted = EntitlementState.TrialExpired

        val shown = appOpening().opening().toList()

        assertEquals(listOf<StartDestination>(StartDestination.Licence(LicenceReason.TRIAL_EXPIRED)), shown)
    }

    @Test
    fun `a device that may not be used is sent to the licence screen even with a subscription on it`() = runTest {
        sources.active = existing
        entitlements.granted = EntitlementState.TrialExpired

        assertEquals(
            listOf<StartDestination>(StartDestination.Licence(LicenceReason.TRIAL_EXPIRED)),
            appOpening().opening().toList(),
        )
    }

    // ----------------------------------------------------------------- the device

    @Test
    fun `a device with a subscription opens on Home at once`() = runTest {
        sources.active = existing

        val shown = appOpening().opening().toList()

        assertEquals(listOf<StartDestination>(StartDestination.Home), shown)
        assertEquals("no waiting", 0L, currentTime)
    }

    @Test
    fun `nothing here opens the activation screen at once, and nothing follows it`() = runTest {
        val shown = appOpening().opening().toList()

        assertEquals(listOf<StartDestination>(StartDestination.Activation), shown)
        assertEquals("no waiting", 0L, currentTime)
    }

    // ------------------------------------------------------------------ settled

    @Test
    fun `settled answers from what the device holds`() = runTest {
        val opening = appOpening()

        assertEquals(StartDestination.Activation, opening.settled())
        sources.active = sent
        assertEquals(StartDestination.Home, opening.settled())
        assertEquals("the licence is established, as it always was", 2, entitlements.established)
    }

    // --------------------------------------------------------- the licence server at launch

    @Test
    fun `a licence the owner revoked closes the app at the next launch`() = runTest {
        sources.active = existing
        entitlements.server = Outcome.Success(EntitlementState.Revoked(revokedAtMs = 1L))

        val shown = appOpening().opening().toList()

        assertEquals(1, entitlements.refreshed)
        assertEquals(listOf<StartDestination>(StartDestination.Licence(LicenceReason.REVOKED)), shown)
    }

    @Test
    fun `a year bought in the panel for a device whose trial had ended opens it at the next launch`() = runTest {
        sources.active = existing
        entitlements.granted = EntitlementState.TrialExpired
        entitlements.server = Outcome.Success(EntitlementState.AnnualActive(expiresAtMs = 1_900_000_000_000L, daysRemaining = 365))

        assertEquals(listOf<StartDestination>(StartDestination.Home), appOpening().opening().toList())
    }

    /**
     * A fresh install's `establish` asks the server itself, so asking it first and again after
     * was two waits in front of the first screen. An answer is taken as it is, and the device's
     * own state is read only when the server is silent.
     */
    @Test
    fun `an answering licence server is asked once and nothing else is waited for`() = runTest {
        entitlements.server = Outcome.Success(trial)

        assertEquals(listOf<StartDestination>(StartDestination.Activation), appOpening().opening().toList())
        assertEquals(1, entitlements.refreshed)
        assertEquals("the server's answer is the licence", 0, entitlements.established)
    }

    @Test
    fun `a silent licence server falls back to what the device establishes`() = runTest {
        entitlements.server = Outcome.Failure(AppError.NETWORK_UNAVAILABLE)

        assertEquals(listOf<StartDestination>(StartDestination.Activation), appOpening().opening().toList())
        assertEquals(1, entitlements.established)
    }

    @Test
    fun `an unreachable licence server is silence and the device opens on what it holds`() = runTest {
        sources.active = existing
        entitlements.server = Outcome.Failure(AppError.NETWORK_UNAVAILABLE)

        assertEquals(listOf<StartDestination>(StartDestination.Home), appOpening().opening().toList())
    }

    @Test
    fun `a slow licence server is waited for a moment, and no longer`() = runTest {
        sources.active = existing
        entitlements.server = Outcome.Success(EntitlementState.Revoked(revokedAtMs = 1L))
        entitlements.serverDelayMs = 60_000L

        val shown = appOpening().opening().toList()

        assertEquals(AppOpening.LICENCE_PATIENCE_MS, currentTime)
        assertEquals(listOf<StartDestination>(StartDestination.Home), shown)
    }

    @Test
    fun `a fault in the licence ask does not stop the app opening`() = runTest {
        sources.active = existing
        entitlements.serverThrows = IllegalStateException("the licence client broke")

        assertEquals(listOf<StartDestination>(StartDestination.Home), appOpening().opening().toList())
    }
}
