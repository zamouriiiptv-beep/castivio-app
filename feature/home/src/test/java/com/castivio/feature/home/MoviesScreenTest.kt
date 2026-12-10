package com.castivio.feature.home

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.paging.PagingData
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.domain.CatalogPager
import com.castivio.domain.CatalogQuery
import com.castivio.domain.MediaGroup
import com.castivio.domain.MediaItem
import com.castivio.domain.MediaKind
import com.castivio.domain.Movie
import com.castivio.domain.SectionLoads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The films screen, composed with the channels board's own band and rail over the holder's state: the band's
 * search field narrows the films, the rail lists the categories with their totals beside the viewer's own
 * lists, a press chooses one, and the wall carries what the provider sent.
 *
 * What the lists hold, and in what order, is `BrowseSearchTest`'s and the data layer's.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land")
class MoviesScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun group(id: String, name: String, count: Int) =
        MediaGroup(id = id, name = name, kind = MediaKind.MOVIE, itemCount = count)

    private val action = group("action", "Action", 2_510)
    private val comedy = group("comedy", "Comedy", 1_920)

    /** A pager whose every list is [films], so the wall has something to draw. */
    private class WallPager(private val films: List<MediaItem>) : CatalogPager by FakePager() {
        override fun items(query: CatalogQuery): Flow<PagingData<MediaItem>> = flowOf(PagingData.from(films))
    }

    private fun holder(
        groups: List<MediaGroup> = listOf(action, comedy),
        films: List<MediaItem> = emptyList(),
    ): BrowseViewModel {
        val loads = SectionLoads(
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            flowOf(null),
            { _, _ -> emptyFlow() },
            monotonicMs = { 0L },
        )
        val pager: CatalogPager = if (films.isEmpty()) FakePager() else WallPager(films)
        return BrowseViewModel(FakeCatalogue(groups), pager, loads, FakeSources(), FakeOrder())
    }

    private val opened = mutableListOf<Movie>()

    private fun show(model: BrowseViewModel) {
        compose.setContent {
            CastivioTheme {
                MoviesScreen(onOpenMovie = { opened += it }, model = model)
            }
        }
        compose.waitForIdle()
    }

    private fun film(id: String, title: String, minutes: Int? = null, rating: Double? = null) = Movie(
        id = id,
        title = title,
        artworkUrl = null,
        streamUrl = "http://example.invalid/movie/u/p/$id.mp4",
        durationMinutes = minutes,
        rating = rating,
    )

    // ----------------------------------------------------------------------------- the band and the rail

    @Test
    fun `the band's field says what it searches`() {
        show(holder())

        // The band is the one every board has -- the product's name, the field, the order, the clock, the way back -- and does
        // not name the section: the rail says which list is open.
        compose.onNodeWithText("Search movies").assertIsDisplayed()
    }

    @Test
    fun `the rail lists the films, the viewer's own lists, and every category with its total`() {
        show(holder())

        // "All movies" is the rail's first entry.
        assertTrue(compose.onAllNodesWithText("All movies").fetchSemanticsNodes().size >= 1)
        compose.onNodeWithText("Favorites").assertIsDisplayed()
        compose.onNodeWithText("Recently Watched").assertIsDisplayed()
        compose.onNodeWithText("Action").assertIsDisplayed()
        compose.onNodeWithText("Total: 2,510", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Comedy").assertIsDisplayed()
        compose.onNodeWithText("Total: 1,920", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a press on a category chooses it`() {
        val model = holder()
        show(model)

        compose.onNodeWithText("Comedy").performClick()
        compose.waitForIdle()

        assertEquals("comedy", model.state.value.selectedGroup)
        // The band does not repeat the name: the rail's own entry is the one on the screen.
        assertTrue(compose.onAllNodesWithText("Comedy").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `a press on the favourites opens them, and one on all the films leaves them`() {
        val model = holder()
        show(model)

        compose.onNodeWithText("Favorites").performClick()
        compose.waitForIdle()
        assertTrue(model.state.value.favorites)

        compose.onAllNodesWithText("All movies").onFirst().performClick()
        compose.waitForIdle()
        assertTrue(!model.state.value.favorites)
        assertEquals(null, model.state.value.selectedGroup)
    }

    @Test
    fun `a press on recently watched opens the films played last`() {
        val model = holder()
        show(model)

        compose.onNodeWithText("Recently Watched").performClick()
        compose.waitForIdle()

        assertTrue(model.state.value.recent)
        assertTrue(!model.state.value.favorites)
    }

    // ----------------------------------------------------------------------------------- the field

    @Test
    fun `the band's field searches the films as it is typed`() {
        val model = holder()
        show(model)

        // The band's field is the first in the tree; the rail's own, which filters categories, is the second.
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("dune")
        compose.waitForIdle()

        assertEquals("dune", model.searchText.value)
    }

    @Test
    fun `the band says the order the films are in`() {
        show(holder())

        // The order sits in the band beside the clock, where the channels' have theirs.
        compose.onNodeWithText("Sort: Provider").assertIsDisplayed()
    }

    // ------------------------------------------------------------------------------------ the wall

    @Test
    fun `the wall draws each film's name and running time, and a press opens its page`() {
        val dune = film("m1", "Dune: Part Two", minutes = 166)
        show(holder(films = listOf(dune, film("m2", "Oppenheimer", minutes = 180))))

        // A card says its name and its tag as one description, so that is what a reader -- and this test --
        // finds it by.
        compose.onNodeWithContentDescription("Dune: Part Two", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("2h 46m", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Oppenheimer", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("3h", substring = true).assertIsDisplayed()

        compose.onNodeWithContentDescription("Dune: Part Two", substring = true).performClick()
        compose.waitForIdle()

        assertEquals(listOf(dune), opened)
    }

    @Test
    fun `a film with no running time draws no tag`() {
        show(holder(films = listOf(film("m1", "Untimed"))))

        // Exactly the name: no ", 0m", no ", null", nothing the provider did not send.
        compose.onNodeWithContentDescription("Untimed").assertIsDisplayed()
    }

    /**
     * The rating on a poster is the star and the figure, and the card says it in a sentence of its own after its name
     * and its tag, in the digits the film's page shows. The star is decoration and adds no word.
     */
    @Test
    fun `a film's rating is drawn on its poster and said with its name`() {
        show(
            holder(
                films = listOf(
                    film("m1", "Dune: Part Two", minutes = 166, rating = 8.5),
                    film("m2", "Oppenheimer", rating = 8.0),
                ),
            ),
        )

        compose.onNodeWithContentDescription("Dune: Part Two", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Rating: 8.5", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Oppenheimer, Rating: 8.0").assertIsDisplayed()
    }

    @Test
    fun `a film with no rating, or a rating of zero, says and draws none`() {
        show(holder(films = listOf(film("m1", "Unrated"), film("m2", "Zero", rating = 0.0))))

        // Exactly the name: a zero is no rating, and no "Rating: 0.0" is made of it.
        compose.onNodeWithContentDescription("Unrated").assertIsDisplayed()
        compose.onNodeWithContentDescription("Zero").assertIsDisplayed()
    }

    /** The remote opens on "All movies" and the D-pad walks the rail and leaves it (owner, 2026-12-10). */
    @Test
    fun `a voice search that found nothing offers the other letters, and anything typed takes the offer back`() {
        val model = holder()
        show(model)

        compose.runOnIdle { model.searchHeard(listOf("إنسبشن"), VoiceScript.Native) }
        compose.waitUntil(timeoutMillis = 3_000) { model.voiceRetry.value == VoiceScript.Latin }
        assertEquals("إنسبشن", model.searchText.value)

        compose.runOnIdle { model.search("dune") }
        compose.waitUntil(timeoutMillis = 3_000) { model.voiceRetry.value == null }
    }

    @Test
    fun `the remote opens on All movies and walks the rail`() {
        show(holder(films = listOf(film("m1", "Dune"), film("m2", "Oppenheimer"))))
        compose.walkTheRail("All movies")
    }
}
