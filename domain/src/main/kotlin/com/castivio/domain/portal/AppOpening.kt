package com.castivio.domain.portal

import com.castivio.core.common.Outcome
import com.castivio.domain.SourceRepository
import com.castivio.domain.entitlement.EntitlementRepository
import com.castivio.domain.entitlement.EntitlementState
import com.castivio.domain.entitlement.StartDestination
import com.castivio.domain.entitlement.startDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How the app opens: the two gates of [startDestination], with the licence server asked first.
 *
 * ```
 *  licence says no ──────────────────────────► Licence
 *  licence says yes
 *    a subscription is already here ─────────► Home
 *    nothing here ───────────────────────────► Activation
 * ```
 *
 * ## The website is not asked by itself
 *
 * It was: on every launch and every return to the front, whether a subscription had been sent from
 * the website, and the first screen asked every fifteen seconds as well. Each ask is two writes on the
 * portal, and the portal has a daily allowance shared by every device, so a television left on the
 * first screen spent a tenth of it alone. A subscription sent from the website now arrives when
 * Refresh is pressed -- on the first screen, or on Home (owner, 2026-12-02).
 *
 * ## Why the licence server is asked on every launch
 *
 * A licence changes where the device is not: the owner activates it from the panel, a reseller
 * renews it, the owner revokes it, or it moves to the customer's new television. The device learns
 * of it by asking, so every launch asks, for at most [LICENCE_PATIENCE_MS]. A signed answer is the
 * licence; no answer in time, or no answer at all, is silence, and the launch goes on with what
 * the device already held, exactly as before. Nothing is taken away by a server that did not reply.
 * Kept when the website's ask was removed (owner, 2026-12-02): without it a licence bought or revoked
 * would never reach the device.
 */
class AppOpening(
    private val entitlement: EntitlementRepository,
    private val sources: SourceRepository,
) {

    /**
     * Where the app is when nothing remote is involved: after a subscription was added on this
     * device, by hand, and the gate has to move on for the right reason.
     */
    suspend fun settled(): StartDestination = startDestination(entitlement.establish(), sources.activeNow())

    /**
     * What this device holds, then what the licence server says of it if it says so in time.
     *
     * The server's word replaces the held state either way -- a licence bought for a device whose trial
     * had ended opens it, and a revoked one closes it -- while a failure or a slow answer leaves the held
     * state as it was.
     */
    private suspend fun licence(patienceMs: Long): EntitlementState {
        // The server first, and what the device holds only if it is silent. The other way round
        // asked twice on a fresh install -- `establish` with nothing stored asks the server
        // itself -- and the second ask was a wait in front of the first screen (owner,
        // 2026-12-01). A signed answer is stored by `refresh`, so it is everything `establish`
        // would have made of it.
        // A fault in the ask is not the reason the app does not open: it is silence, like no answer.
        // Cancellation is not a fault, and passes through.
        val told = try {
            withTimeoutOrNull(patienceMs) { entitlement.refresh() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (fault: Exception) {
            null
        }
        return (told as? Outcome.Success)?.value ?: entitlement.establish()
    }

    /**
     * Where the app opens: the licence server's word, then the destination it and the device decide.
     *
     * @param licencePatienceMs how long the launch waits for the licence server before it goes on
     *   with the licence the device already holds.
     */
    fun opening(licencePatienceMs: Long = LICENCE_PATIENCE_MS): Flow<StartDestination> = flow {
        val licence = licence(licencePatienceMs)
        emit(startDestination(licence, if (licence.allowsUse) sources.activeNow() else null))
    }

    companion object {
        /**
         * What a launch waits for the licence server. One small request, answered in well under a
         * second where there is a connection; where there is none the launch should not feel it, so
         * the figure is short and the device opens on what it holds.
         */
        const val LICENCE_PATIENCE_MS = 3_000L
    }
}
