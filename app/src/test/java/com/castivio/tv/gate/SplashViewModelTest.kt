package com.castivio.tv.gate

import com.castivio.core.common.AppError
import com.castivio.core.common.Outcome
import com.castivio.domain.PlaylistSource
import com.castivio.domain.ProviderSource
import com.castivio.domain.SourceKind
import com.castivio.domain.SourceRepository
import com.castivio.domain.SyncState
import com.castivio.domain.entitlement.EntitlementRepository
import com.castivio.domain.entitlement.EntitlementState
import com.castivio.domain.entitlement.RedemptionCredential
import com.castivio.domain.entitlement.StartDestination
import com.castivio.domain.identity.DeviceIdentityRecord
import com.castivio.domain.portal.AppOpening
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * The gate's view model: the join between [AppOpening] and the screen.
 *
 * What the opening *decides* — the licence first, then the device — is `AppOpeningTest`'s. What
 * is here is what the view model itself does with the answer: it shows nothing until there is one,
 * and it moves on when told an activation finished. The website is not asked by itself any more
 * (owner, 2026-12-02): a subscription sent from it arrives when Refresh is pressed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SplashViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    // --------------------------------------------------------------- the harness

    private val trial = EntitlementState.TrialActive(expiresAtMs = 0L, daysRemaining = 5)

    private class Entitlements(private val granted: EntitlementState) : EntitlementRepository {
        override val state: Flow<EntitlementState> = emptyFlow()
        override suspend fun current(): EntitlementState = granted
        override suspend fun establish(): EntitlementState = granted
        // No licence server in these tests: the launch asks, hears nothing, and goes on with what it holds.
        override suspend fun refresh(): Outcome<EntitlementState> = Outcome.Failure(AppError.NOT_CONFIGURED)
        override suspend fun redeem(credential: RedemptionCredential): Outcome<EntitlementState> =
            throw UnsupportedOperationException()

        override suspend fun identity(): DeviceIdentityRecord = throw UnsupportedOperationException()
    }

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

    private val sources = Sources()

    private fun viewModel(): SplashViewModel = SplashViewModel(AppOpening(Entitlements(trial), sources))

    // ------------------------------------------------------------------ the opening

    @Test
    fun `nothing is shown until the gates have answered`() = runTest(dispatcher) {
        val model = viewModel()

        assertNull(model.state.value.destination)

        advanceUntilIdle()

        assertEquals(StartDestination.Activation, model.state.value.destination)
    }

    @Test
    fun `a device with a subscription opens on Home`() = runTest(dispatcher) {
        sources.active = sent

        val model = viewModel()
        advanceUntilIdle()

        assertEquals(StartDestination.Home, model.state.value.destination)
    }

    // ------------------------------------------------------------------ refresh

    @Test
    fun `an activation that finished moves the app on without asking the website again`() = runTest(dispatcher) {
        val model = viewModel()
        advanceUntilIdle()
        assertEquals(StartDestination.Activation, model.state.value.destination)

        sources.active = sent // added by hand, on this device
        model.refresh()
        advanceUntilIdle()

        assertEquals(StartDestination.Home, model.state.value.destination)
    }
}
