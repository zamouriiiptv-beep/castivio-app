package com.castivio.domain

/**
 * How often the active subscription's lists are fetched again by themselves (owner, 2026-12-08,
 * `design/mockups/auto-refresh-ar.png`): each time Castivio opens, once a day, once a week, or only when Refresh is
 * pressed. Daily by default. Checked as Castivio opens and never while it is closed, so the device is not woken and the
 * line is not used at night.
 */
enum class RefreshEvery(val key: String, val periodMs: Long?) {
    ON_OPEN("on_open", 0L),
    DAILY("daily", DAY_MS),
    WEEKLY("weekly", 7 * DAY_MS),
    MANUAL("manual", null),
    ;

    companion object {
        val DEFAULT = DAILY

        /** The choice a key was kept under, or the default for one this build does not know. */
        fun of(key: String?): RefreshEvery = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

private const val DAY_MS = 24L * 60 * 60 * 1000

/** The viewer's choice of [RefreshEvery], between launches. */
interface RefreshSchedule {
    fun every(): RefreshEvery

    fun set(every: RefreshEvery)

    /** The default, kept nowhere: what a holder with nowhere to keep it -- a test -- has. */
    object Default : RefreshSchedule {
        override fun every(): RefreshEvery = RefreshEvery.DEFAULT
        override fun set(every: RefreshEvery) = Unit
    }

    /** Only by hand, kept nowhere: what a holder that must fetch nothing by itself -- a test of something else -- has. */
    object Manual : RefreshSchedule {
        override fun every(): RefreshEvery = RefreshEvery.MANUAL
        override fun set(every: RefreshEvery) = Unit
    }
}

/** Which of the sections on the device are due to be fetched again. Pure: the holder asks, the queue fetches. */
object AutoRefresh {

    /**
     * The sections in [loaded] -- each with when it last arrived -- that [every] says are due at [nowMs]. Only sections
     * already on the device: one never opened is fetched when it is opened, as always. A clock that went back is no
     * reason to fetch.
     */
    fun due(every: RefreshEvery, loaded: Map<MediaKind, Long>, nowMs: Long): Set<MediaKind> {
        val period = every.periodMs ?: return emptySet()
        return loaded.filterValues { at -> nowMs - at >= period }.keys
    }
}
