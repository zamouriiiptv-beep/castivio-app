package com.castivio.feature.home

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertAny
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.onAllNodes

/**
 * The remote on a section's board (owner, 2026-12-10): it opens on the section's "All" entry, and the D-pad walks
 * the rail and leaves it as a remote expects. One walk, run by the films, the series and the stations alike, so the
 * four boards are held to the same answer.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeContentTestRule.walkTheRail(all: String, leaves: Boolean = true) {
    waitForIdle()
    onAllNodesWithText(all).assertAny(isFocused())

    press(Key.DirectionDown)
    onNodeWithText("Favorites").assertIsFocused()

    press(Key.DirectionUp)
    onAllNodesWithText(all).assertAny(isFocused())

    if (!leaves) return
    press(Key.DirectionRight)
    onAllNodes(isFocused()).assertCountEquals(1)
    onAllNodesWithText(all).assertAll(isNotFocusedMatcher())
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeContentTestRule.press(key: Key) {
    onAllNodes(isFocused()).assertCountEquals(1)
    onAllNodes(isFocused())[0].performKeyInput { pressKey(key) }
    waitForIdle()
}

private fun isNotFocusedMatcher() = androidx.compose.ui.test.isNotFocused()
