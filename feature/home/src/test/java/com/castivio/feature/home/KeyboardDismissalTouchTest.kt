package com.castivio.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.castivio.core.design.input.KeyboardDismissal
import com.castivio.core.design.input.typingArea
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A touch off the field while typing puts the keyboard away and does nothing else: the row under it is not pressed
 * (owner, 2026-12-10). The next touch, with nothing being typed, presses it as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w800dp-h400dp-land")
class KeyboardDismissalTouchTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the touch that puts the keyboard away presses nothing`() {
        var presses = 0
        val field = FocusRequester()
        compose.setContent {
            KeyboardDismissal {
                Column {
                    var text by remember { mutableStateOf("") }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.size(200.dp, 40.dp).typingArea().focusRequester(field).testTag("field"),
                    )
                    Box(Modifier.size(200.dp, 80.dp).testTag("row").clickable { presses++ })
                }
            }
        }
        // A phone is in touch mode: out of it, a cleared focus is handed straight back to the first field it finds.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        compose.runOnIdle { field.requestFocus() }
        compose.onNodeWithTag("field").assertIsFocused()

        compose.onNodeWithTag("row").performClick()
        compose.runOnIdle { assertEquals(0, presses) }
        // The field's focus is not read here: Robolectric hands a cleared focus straight back. That the touch let it go
        // shows in the next one, which is not taken: a field still typing would have it taken too.

        compose.onNodeWithTag("row").performClick()
        compose.runOnIdle { assertEquals(1, presses) }
    }
}
