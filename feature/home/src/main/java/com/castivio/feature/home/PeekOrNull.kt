package com.castivio.feature.home

import androidx.paging.compose.LazyPagingItems

/**
 * The row at [index] as it is held, without asking for it to be loaded -- or null where there is no such row.
 *
 * `LazyPagingItems.peek` throws for an index outside the list, and the indices asked here are not always inside it: the row
 * after a heading that is the list's last row, or a position read off the layout a frame before the list shrank. A crash on
 * the channels' board (owner, 2026-12-05) was the first of those. A row that is not there is a row with nothing to say.
 */
internal fun <T : Any> LazyPagingItems<T>.peekOrNull(index: Int): T? =
    if (index in 0 until itemCount) peek(index) else null
