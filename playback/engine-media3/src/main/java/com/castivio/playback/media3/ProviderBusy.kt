package com.castivio.playback.media3

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * A provider's server that answers 5xx: it is there, and it says it cannot serve now (owner, 2026-12-09).
 *
 * The device report that started this: a channel whose server answered 503 three times in a row was asked three more times
 * within five seconds, by the player's default policy, and the viewer was then told the link led nowhere. Both were wrong. The
 * link was right, and asking a refusing server again at once is what a provider reads as a client to limit or to ban.
 */
internal object ProviderBusy {

    /** Whether [code] is a server saying "not now" rather than "not here". */
    fun isBusyStatus(code: Int): Boolean = code in FIRST_SERVER_ERROR..LAST_SERVER_ERROR

    /** Whether anything in [error]'s chain is such an answer. */
    fun isBusy(error: Throwable): Boolean {
        var cause: Throwable? = error
        var depth = 0
        while (cause != null && depth < MAX_DEPTH) {
            if (cause is HttpDataSource.InvalidResponseCodeException && isBusyStatus(cause.responseCode)) return true
            cause = cause.cause
            depth++
        }
        return false
    }

    /** Whether a playback error is one. The code alone does not say: ExoPlayer files every bad status under one. */
    fun isBusy(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && isBusy(error as Throwable)

    /** How long to wait before the one more request a busy server is given. */
    const val RETRY_AFTER_MS = 2_000L

    private const val FIRST_SERVER_ERROR = 500
    private const val LAST_SERVER_ERROR = 599
    private const val MAX_DEPTH = 8
}

/**
 * ExoPlayer's own retry rules, except for a busy server: one more request after [ProviderBusy.RETRY_AFTER_MS], and none after
 * that. Every other failure keeps the default it had.
 *
 * Counted per load, by the task id ExoPlayer gives each one, so a busy answer on one channel does not spend the next one's
 * retry; the count is dropped when the load concludes.
 */
internal class ProviderBusyPolicy : DefaultLoadErrorHandlingPolicy() {

    private val busyAnswers = HashMap<Long, Int>()

    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        if (!ProviderBusy.isBusy(info.exception)) return super.getRetryDelayMsFor(info)
        val id = info.loadEventInfo.loadTaskId
        val seen = synchronized(busyAnswers) { (busyAnswers[id] ?: 0).also { busyAnswers[id] = it + 1 } }
        return if (seen == 0) ProviderBusy.RETRY_AFTER_MS else C.TIME_UNSET
    }

    override fun onLoadTaskConcluded(loadTaskId: Long) {
        synchronized(busyAnswers) { busyAnswers.remove(loadTaskId) }
    }
}
