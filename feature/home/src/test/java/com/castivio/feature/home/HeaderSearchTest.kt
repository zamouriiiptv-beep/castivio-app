package com.castivio.feature.home

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.core.design.theme.Sizing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The header's field, and what the list does around it: it takes text, it leaves the remote
 * alone, and the list neither takes the remote from it nor leaves a viewer with a blank where
 * the channels were.
 *
 * What the text *finds* is not here -- the holder's part is `BrowseSearchTest` and the index's
 * is `CatalogQueriesTest`. This is the half a viewer touches: the field, the focus, and the
 * words a search that matched nothing says.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land")
class HeaderSearchTest {

    @get:Rule
    val compose = createComposeRule()

    private var text by mutableStateOf("")
    private var typed = mutableListOf<String>()
    private var focusReports = mutableListOf<Boolean>()
    private var focus: FocusManager? = null

    /** The field over one row that can take focus, which is the list as far as the remote goes. */
    private fun show() {
        compose.setContent {
            CastivioTheme {
                val m = channelsMetricsFor(tv = true, width = 960.dp, height = 540.dp)
                focus = LocalFocusManager.current
                Column {
                    HeaderSearchField(
                        text = text,
                        m = m,
                        onType = { typed += it; text = it },
                        onFocusChange = { focusReports += it },
                    )
                    Box(Modifier.size(40.dp).testTag(ROW).focusable())
                }
            }
        }
        compose.waitForIdle()
    }

    private val field get() = compose.onNode(hasSetTextAction())

    /** Voice search (owner, 2026-12-08): the microphone is at the field's end only where there is something to hear with. */
    @Test
    fun `the microphone is drawn only for a field that can listen, and a press asks to listen`() {
        var asked = 0
        compose.setContent {
            CastivioTheme {
                val m = channelsMetricsFor(tv = true, width = 960.dp, height = 540.dp)
                Column {
                    HeaderSearchField(text = "", m = m, onType = {}, onVoice = { asked++ })
                    HeaderSearchField(text = "", m = m, onType = {})
                }
            }
        }

        compose.onAllNodesWithTag(VOICE_SEARCH_TAG).assertCountEquals(1)
        compose.onNodeWithTag(VOICE_SEARCH_TAG).performClick()
        assertEquals(1, asked)
    }

    @Test
    fun `an empty field says what it is for`() {
        show()

        compose.onNode(hasText("Search channels")).assertExists()
    }

    @Test
    fun `what is typed reaches the holder as it is typed`() {
        show()

        field.performTextInput("bein")

        assertEquals(listOf("bein"), typed)
        assertEquals("bein", text)
    }

    @Test
    fun `what was typed stays in the field exactly as typed`() {
        show()

        field.performTextInput("  BeIN  Sports ")

        // The field is the viewer's. Folding the words is the query's business, not the text's.
        assertEquals("  BeIN  Sports ", text)
        compose.onNode(hasText("  BeIN  Sports ")).assertExists()
        compose.onNode(hasText("Search channels")).assertDoesNotExist()
    }

    @Test
    fun `emptying the field says so, and the hint comes back`() {
        show()
        field.performTextInput("bein")

        field.performTextClearance()

        assertEquals("", text)
        compose.onNode(hasText("Search channels")).assertExists()
    }

    @Test
    fun `the field reports when it has the remote and when it gives it up`() {
        show()

        field.requestFocus()
        compose.waitForIdle()
        assertTrue(focusReports.last())

        focus!!.moveFocus(FocusDirection.Down)
        compose.waitForIdle()

        compose.onNodeWithTag(ROW).assertIsFocused()
        assertFalse(focusReports.last())
    }

    @Test
    fun `the remote leaves the field the way it leaves any row`() {
        show()
        field.requestFocus()

        focus!!.moveFocus(FocusDirection.Down)
        compose.waitForIdle()
        compose.onNodeWithTag(ROW).assertIsFocused()

        focus!!.moveFocus(FocusDirection.Up)
        compose.waitForIdle()
        field.assertIsFocused()
    }

    @Test
    fun `the keyboard's search key leaves the field focused, with its text, and does not move on`() {
        show()
        field.performTextInput("bein")
        field.requestFocus()

        field.performImeAction()
        compose.waitForIdle()

        field.assertIsFocused()
        compose.onNodeWithTag(ROW).assertIsNotFocused()
        assertEquals("bein", text)
    }

    @Test
    fun `a search that matched nothing names what was asked and how to leave it`() {
        var cleared = 0
        compose.setContent {
            CastivioTheme {
                ChannelListEmpty(loading = false, search = "zzz", onClearSearch = { cleared++ }, onRefresh = {})
            }
        }

        compose.onNode(hasText("Nothing matched “zzz”")).assertExists()
        compose.onNode(hasText("Clear")).performClick()

        assertEquals(1, cleared)
    }

    @Test
    fun `an empty category is not a search that matched nothing`() {
        compose.setContent {
            CastivioTheme {
                ChannelListEmpty(loading = false, search = "", onClearSearch = {}, onRefresh = {})
            }
        }

        compose.onNode(hasText("No channels here")).assertExists()
    }

    /**
     * A search field's mark and words against the end of its pill read as clipped, so both fields stand [FIELD_INSET] from
     * the ends -- the mark, then the gap, then the words, and the words' far end the same distance from the other. Measured
     * left to right, which is how the test runs; the language only decides which end the words start from.
     */
    private fun assertClearOfTheEnds(hint: String, pill: @Composable () -> Unit) {
        val m = channelsMetricsFor(tv = true, width = 960.dp, height = 540.dp)
        compose.setContent {
            CastivioTheme {
                Box(Modifier.testTag(PILL)) { pill() }
            }
        }
        compose.waitForIdle()

        val box = compose.onNodeWithTag(PILL).getUnclippedBoundsInRoot()
        val words = compose.onNode(hasText(hint)).getUnclippedBoundsInRoot()
        val startsAfter = FIELD_INSET.value + Sizing.iconSm.value + m.factGap.value
        assertEquals("the words start after the mark", startsAfter, (words.left - box.left).value, TOLERANCE)
        assertEquals("and end the same distance from the other end", FIELD_INSET.value, (box.right - words.right).value, TOLERANCE)
    }

    @Test
    fun `the band's field stands its mark and its words clear of the pill's ends`() {
        val m = channelsMetricsFor(tv = true, width = 960.dp, height = 540.dp)
        assertClearOfTheEnds("Search channels") { HeaderSearchField(text = "", m = m, onType = {}) }
    }

    @Test
    fun `the rail's field is drawn the same`() {
        val m = channelsMetricsFor(tv = true, width = 960.dp, height = 540.dp)
        assertClearOfTheEnds("Search categories") { RailSearch(text = "", m = m, onType = {}) }
    }

    private companion object {
        const val ROW = "test.row"
        const val PILL = "test.pill"
        const val TOLERANCE = 0.6f
    }
}
