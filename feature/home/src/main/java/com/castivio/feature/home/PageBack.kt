package com.castivio.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.castivio.core.design.components.CastivioBackButton

/**
 * The way back of a film's page and of a show's. Both pages put it in the same place -- at the end of the name's row, in
 * the top corner opposite the poster -- so its arrow points at that end: at the right in English, at the left in Arabic.
 * The button is the application's one way back (owner, 2026-12-04, `design/mockups/back-unified-ar.png`).
 */
@Composable
internal fun PageBack(onBack: () -> Unit, modifier: Modifier = Modifier, atEnd: Boolean = true) {
    CastivioBackButton(
        contentDescription = stringResource(R.string.show_back),
        onClick = onBack,
        modifier = modifier,
        atEnd = atEnd,
    )
}
