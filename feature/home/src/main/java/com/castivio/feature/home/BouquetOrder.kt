package com.castivio.feature.home

import com.castivio.domain.MediaGroup
import com.castivio.domain.SortOrder
import java.text.Collator
import java.util.Locale

/**
 * The rail's bouquets in the order the viewer asked the board for: the provider's own -- or the viewer's, where they arranged
 * them -- as they are given, or by name.
 *
 * **Names are compared as a reader orders them, not as code points.** Case and accents do not decide, so "fr| france hd"
 * stands with "FR| FRANCE HD", and a digit comes before a letter. Two names that compare equal stay in the order they were
 * given, which is the provider's, so one list always comes out the same. `Locale.ROOT`, so a device's language does not change
 * which bouquet comes first.
 *
 * Only the two orders by name move anything: the provider's order is the list as it is, and a bouquet has no date for
 * "recently added" to go by.
 */
internal fun List<MediaGroup>.inOrder(order: SortOrder): List<MediaGroup> = when (order) {
    SortOrder.NAME_ASC -> sortedWith(BY_NAME)
    SortOrder.NAME_DESC -> sortedWith(BY_NAME.reversed())
    SortOrder.PROVIDER, SortOrder.RECENTLY_ADDED -> this
}

/**
 * The order of the live board's channels for the order its control is in (owner, 2026-12-01). The control goes round the same
 * four orders as every board's: the two by name order the bouquets and leave the channels in the provider's order, which is
 * their numbers; a bouquet has no date, so the newest orders the channels within each one by the date they were added.
 */
internal fun SortOrder.liveRowOrder(): SortOrder =
    if (this == SortOrder.RECENTLY_ADDED) SortOrder.RECENTLY_ADDED else SortOrder.PROVIDER

/** Compared with the collator's primary strength -- the letters and nothing laid over them -- and one for all lists. */
private val BY_NAME: Comparator<MediaGroup> = Collator.getInstance(Locale.ROOT)
    .apply { strength = Collator.PRIMARY }
    .let { collator -> Comparator { a, b -> collator.compare(a.name, b.name) } }
