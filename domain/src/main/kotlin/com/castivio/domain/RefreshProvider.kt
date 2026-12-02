package com.castivio.domain

import com.castivio.core.common.Outcome

/**
 * Ask the active provider again what it says about the subscription.
 *
 * ## What it is not
 *
 * It is not a catalogue refresh. Nothing here downloads a channel, and that is the
 * whole reason it can be a button on Home: a "refresh" that re-imported 180,000 films
 * would be a four-minute wait behind a control the user pressed to update a date.
 * Sections are still brought onto the device by the section that was opened, which is
 * where a fetch belongs and where its progress can be shown.
 *
 * What it does is re-run the one cheap question — the validator — and write the answer
 * down. On a screen that now states "Active, expires 27 June 2027", this is the only
 * thing that can move those two facts, because they were recorded when the provider
 * was added and nothing goes back to the network to keep them fresh.
 *
 * ## Three answers, and none of them is a lie
 *
 * [Refreshed.Updated] is what the provider said, whatever it said: a subscription that
 * has since expired reports as expired and the header turns red, because that is
 * useful and hiding it is not. [Refreshed.NoProvider] and [Refreshed.Unreachable] are
 * kept apart because they need opposite sentences — one is "add a subscription", the
 * other is "your provider did not answer, try again" — and because collapsing them
 * would let a network blip look like a missing subscription.
 *
 * A failure writes nothing. The previous answer stays, stale but true, rather than
 * being replaced by our inability to ask.
 */
sealed interface Refreshed {

    /** The provider answered; the answer has been recorded. */
    data class Updated(val status: ProviderStatus) : Refreshed

    /** There is no active provider, so there was nobody to ask. */
    data object NoProvider : Refreshed

    /** The provider could not be asked. Whatever was recorded before still stands. */
    data class Unreachable(val error: com.castivio.core.common.AppError) : Refreshed
}

/**
 * Pure: it takes the instant it should stamp the answer with, opens no clock, and
 * touches no Android — the same shape as [com.castivio.domain.activation.ActivateProvider],
 * for the same reason.
 */
class RefreshProvider(
    private val sources: SourceRepository,
    private val validator: ProviderValidator,
    private val statuses: ProviderStatusCatalogue,
) {

    /**
     * Ask the active provider and record the answer. The sections are fetched again by the caller, at once.
     *
     * ## Why a refresh no longer forgets the section marks
     *
     * It did: a successful refresh cleared the marks that say which sections are on the device, and the next visit to
     * each one fetched it. The owner pressed Refresh and nothing visible happened; the films, the series and the channels
     * then started loading on their own, one by one, at whatever moment each was next opened or the background reached
     * it -- and a section whose load was cut off had lost its mark and started again on the next visit (owner,
     * 2026-12-02: "the refresh must be immediate"). Home now asks for every section on the device to be fetched again
     * the moment this answers, and a mark is only ever replaced by a load that succeeded; until then the section shows
     * what it had. A playlist's kept copy is not discarded either: a refresh asks the provider (`fresh`), and the copy
     * stays the answer offline until a new one has arrived.
     *
     * Only on success, and only for the source that answered. A provider that could not be reached has told us nothing
     * about whether its catalogue moved.
     */
    suspend fun refresh(nowMs: Long): Refreshed {
        val active = sources.activeNow() ?: return Refreshed.NoProvider
        // A registration with no address to go back to cannot be asked again. Reported as
        // "no provider to ask" rather than as a failure, because nothing went wrong and a
        // retry would reconstruct the same nothing. Through the panel a playlist's link
        // names, however its rows were read: see `asAccountSource`.
        val source = active.asAccountSource() ?: return Refreshed.NoProvider

        return when (val answer = validator.validate(source)) {
            is Outcome.Failure -> Refreshed.Unreachable(answer.error)
            is Outcome.Success -> {
                statuses.record(active.id, answer.value, nowMs)
                Refreshed.Updated(answer.value)
            }
        }
    }

    /**
     * Asks the active provider about the account, records the answer, and leaves the
     * sections as they are -- the question Home asks by itself each time Castivio is
     * opened on a subscription, and when another one is chosen.
     *
     * Each time, and not only the first. The answer is what Home says about the
     * subscription: its expiry date, and -- when the server does not answer, or answers
     * that the account has run out or been refused -- that something is wrong with it and
     * what to do. An answer recorded last week says nothing about whether the server
     * answers now, and a viewer whose channels will not open needs to know which of the
     * two is the reason. It is one small request, and nothing more: no section is
     * forgotten and no kept playlist discarded, which is what [refresh] adds.
     *
     * A playlist whose link names a panel is asked through it even when its rows were read
     * from the file, as [refresh] asks it -- see [asAccountSource].
     *
     * @return null when there was nothing to ask: no subscription, or a source with no
     *   account behind it -- a playlist with no panel and a file state no date. Otherwise
     *   what asking produced, recorded as [refresh] records it; a failure records nothing,
     *   so the answer from before stands.
     */
    suspend fun ask(nowMs: Long): Refreshed? {
        val active = sources.activeNow() ?: return null
        val source = active.asAccountSource() ?: return null
        if (!source.answersWithAnAccount) return null

        return when (val answer = validator.validate(source)) {
            is Outcome.Failure -> Refreshed.Unreachable(answer.error)
            is Outcome.Success -> {
                statuses.record(active.id, answer.value, nowMs)
                Refreshed.Updated(answer.value)
            }
        }
    }
}

/**
 * Whether asking this source is answered with an account -- a status, an expiry, a count
 * of connections: a panel's, a portal's, or a playlist's read through its panel. A playlist
 * on its own and a file only say whether they can be read, which the section loader learns
 * by reading them.
 */
private val PlaylistSource.answersWithAnAccount: Boolean
    get() = when (this) {
        is PlaylistSource.Xtream, is PlaylistSource.Portal -> true
        is PlaylistSource.M3u -> xtream != null
        is PlaylistSource.LocalFile -> false
    }
