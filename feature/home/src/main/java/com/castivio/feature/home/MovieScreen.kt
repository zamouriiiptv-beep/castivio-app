package com.castivio.feature.home

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castivio.core.common.artwork.ArtworkShown
import com.castivio.core.common.artwork.PageOpen
import com.castivio.core.common.artwork.PageOpenLine
import com.castivio.core.common.artwork.PageOpenTimes
import com.castivio.core.design.components.ButtonWeight
import com.castivio.core.design.components.CastivioButton
import com.castivio.core.design.components.CastivioNoticeDialog
import com.castivio.core.design.components.PosterFrame
import com.castivio.core.design.components.RatingBadge
import com.castivio.core.design.components.ShowBackdrop
import com.castivio.core.design.components.castivioBodyStyle
import com.castivio.core.design.components.castivioChipStyle
import com.castivio.core.design.components.castivioTitleStyle
import com.castivio.core.design.components.ltrToken
import com.castivio.core.design.components.startEdgeAlign
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.core.design.theme.Radius
import com.castivio.core.design.theme.castivioBackdrop
import com.castivio.core.design.theme.castivioStage
import com.castivio.core.platform.PerformanceLog
import com.castivio.domain.Movie
import com.castivio.domain.externalIdsLine

/**
 * One film's page: its poster, its name, what the provider said about it, and the two things a viewer
 * does here -- play it, and keep it among their favourites.
 *
 * A poster that does nothing was a defect of its own: a press on a card used to start the film at once,
 * with no way to see which film it had picked or to mark it for later. This is the somewhere the press
 * lands, and the film starts from the button that says so.
 *
 * ## Only what the provider sent
 *
 * The name, the poster, the category, the year, the running time and the genres in one bar; the IMDb rating
 * and the day the film was added; the plot, the director and the cast. Each is drawn where the provider sent
 * it -- from its list, or from the details asked for when the page opens -- and a fact it did not send is
 * no part of the page: nothing here is a placeholder.
 *
 * ## One screen, no scrolling
 *
 * Beside the poster the text column fits the height it is given: the plot takes the lines left between the
 * buttons and the credits and is cut with an ellipsis where it runs on, and the director and the cast take a
 * line each and are cut the same way. A text that was cut offers "Show all" -- at the end of the plot's heading,
 * at the end of a credit's line -- which opens the whole of it in a small dialog; one that fits offers nothing.
 * Only a surface too narrow to put the poster beside the text stacks them, and scrolls: there nothing is cut.
 *
 * ## The direction
 *
 * The page follows the language's: in Arabic the poster stands at the right, the text beside it begins at the right, the
 * way back is at the left and its arrow points right, and every row begins where the language does. The provider's words
 * -- the name, the category, the genres, the plot, the people's names -- are not the page's language and are not turned
 * round: each keeps its own order and is set against the start edge ([startEdgeAlign]), a person's name stands as a unit
 * in a list, and the figures (the year, the running time, the day it was added) are left-to-right tokens.
 *
 * ## The favourite
 *
 * The button and the heart are drawn from the one set the channels board uses -- every favourite of any
 * kind, shown from the press and written behind it -- so a film marked here is in the films' Favourites
 * list the moment the viewer goes back.
 *
 * ## The remote
 *
 * Focus opens on Play, the action the page is for. Back returns to the wall as it was left, and Back out
 * of the player returns here -- see the shell.
 */
@Composable
fun MovieScreen(
    movie: Movie,
    onPlay: (CatalogSelection) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** The films' own holder, for the category's name. Keyed as the wall keys it. */
    model: BrowseViewModel = hiltViewModel(key = CatalogSection.Movies.name),
    /** Every favourite, of whatever kind -- the same set the channels' star is drawn from. */
    favorites: ChannelFavoritesViewModel = hiltViewModel(),
    /** What the provider says about this film beyond its list row. Asked for once, when the page opens. */
    detailsModel: MovieDetailsViewModel = hiltViewModel(),
) {
    BackHandler(onBack = onBack)
    val colors = CastivioTheme.colors
    val ids by favorites.ids.collectAsStateWithLifecycle()
    val known by detailsModel.details.collectAsStateWithLifecycle()
    // What asking the provider for the details cost, printed in a debuggable APK only -- a property of the package --
    // so a wait for the plot can be told apart: the provider answering, the answer arriving, how many times it was asked.
    val cost by detailsModel.times.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val instrumented = remember(context) { PerformanceLog.isVisibleIn(context) }
    // The line that cost reads as, or null: a user's build has none to draw. It is drawn on the poster -- see `PagePoster`.
    // It ends with the ids the provider gave the film at TMDB and IMDb, once its details are here -- whether they were asked of
    // the provider now or kept from before, which has no cost to print -- for a tester to read whether this provider says them.
    // The page's opening, counted from the press that asked for it (`PageOpen`) -- or from its first drawing when it was
    // reached another way: the page on screen, the details, and its two pictures. Told in the same line as the cost.
    val firstDrawn = remember(movie.id) { SystemClock.elapsedRealtime() }
    val pressedAt = remember(movie.id) { PageOpen.take(firstDrawn) }
    val start = pressedAt ?: firstDrawn
    var openMs by remember(movie.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(movie.id) {
        if (instrumented && pressedAt != null) {
            withFrameNanos { }
            openMs = SystemClock.elapsedRealtime() - pressedAt
        }
    }
    var detailsMs by remember(movie.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(movie.id, known != null) {
        if (instrumented && known != null && detailsMs == null) detailsMs = SystemClock.elapsedRealtime() - start
    }
    var posterShown by remember(movie.id) { mutableStateOf<ArtworkShown?>(null) }
    var backdropShown by remember(movie.id) { mutableStateOf<ArtworkShown?>(null) }
    val costLine = remember(cost, known, instrumented, openMs, detailsMs, posterShown, backdropShown) {
        if (instrumented) {
            listOfNotNull(
                cost?.line(),
                known?.let { externalIdsLine(it.tmdbId, it.imdbId, it.idsRead) },
                PageOpenLine.describe(
                    PageOpenTimes(
                        open = openMs,
                        details = detailsMs,
                        detailsPending = known == null && cost == null,
                        poster = posterShown?.since(start),
                        posterAsked = !movie.artworkUrl.isNullOrBlank(),
                        backdrop = backdropShown?.since(start),
                        backdropAsked = known?.backdropUrl != null,
                    ),
                ),
            )
                .takeIf { it.isNotEmpty() }
                ?.joinToString(" · ")
        } else {
            null
        }
    }
    val favorite = movie.id in ids
    val state by model.state.collectAsStateWithLifecycle()
    val selection = remember(movie) { movie.asSelection() }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(movie.id) { runCatching { playFocus.requestFocus() } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val credits = remember(known?.director) { movieCredits(known?.director) }
    val directorNames = remember(credits) { listOfNotNull(credits.director) }
    val directorText = remember(directorNames, rtl) { creditNames(directorNames, rtl) }
    val crew = credits.crew
    val crewText = remember(crew, rtl) { creditNames(crew, rtl) }
    val displayTitle = remember(movie.title, known?.cast) { movieDisplayTitle(movie.title, known?.cast.orEmpty()) }
    val cast = known?.cast.orEmpty()
    val castText = remember(cast, rtl) { creditNames(cast, rtl) }
    // The page's long texts, whole: the plot has a link at the end of its heading, and the director and the cast one at
    // the end of their lines, and one small dialog holds whichever was pressed -- offered only where the page had to cut it.
    var plotCut by remember(known?.plot) { mutableStateOf(false) }
    var whole by remember { mutableStateOf<WholeText?>(null) }
    var wholeClosed by remember { mutableStateOf<WholeText?>(null) }
    val moreFocus = remember { FocusRequester() }
    val directorFocus = remember { FocusRequester() }
    val castFocus = remember { FocusRequester() }
    val crewFocus = remember { FocusRequester() }
    val closeWhole: () -> Unit = {
        wholeClosed = whole
        whole = null
    }
    // Back closes the dialog before it leaves the page: registered after the page's own, so it is asked first.
    BackHandler(enabled = whole != null, onBack = closeWhole)
    // The remote's place is the link the dialog was opened from once it is gone, and not nowhere.
    LaunchedEffect(wholeClosed) {
        val from = wholeClosed
        if (from != null) {
            val link = when (from) {
                WholeText.Plot -> moreFocus
                WholeText.Director -> directorFocus
                WholeText.Cast -> castFocus
                WholeText.Crew -> crewFocus
            }
            runCatching { link.requestFocus() }
            wholeClosed = null
        }
    }
    LaunchedEffect(movie.id) { detailsModel.load(movie) }

    // Laid out as in every other language (owner, 2026-12-10): the poster at the left and the way back at the right, in
    // Arabic too. The words keep their own direction, and the dialogs the reader's ([reading]).
    val reading = LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            // This page is drawn over the still-composed movies wall. A pointer input here takes the touches no control
            // of the page handles, so they cannot reach a poster underneath and replace the open film. It is not
            // `clickable`: that would merge the page's texts into one item for a screen reader, and give the remote a
            // focus stop with no ring on it.
            .pointerInput(Unit) {}
            // Drawn over the wall beneath it, so it brings the application's own ground: see `ShowScreen`.
            .castivioBackdrop()
            .statusBarsPadding(),
    ) {
        val m = catalogMetricsFor(tv = CastivioTheme.device.isTv, width = maxWidth, height = maxHeight)
        val side = maxWidth >= SIDE_BY_SIDE

        val shown = movie.withDetails(known)
        val category = movie.groupId?.let { state.categoryNames[it] }

        val info: @Composable (Modifier, Boolean, (@Composable () -> Unit)?) -> Unit = { infoModifier, fit, titleEnd ->
            val iconSize = m.frame.fsBody * ICON_OF_BODY
            val bodyStyle = castivioBodyStyle(m.frame.fsBody)
            val genres = shown.genres.filter { it.isNotBlank() }.joinToString(" | ")
            val year = shown.year?.takeIf { it > 0 }?.toString()
            val duration = movieDuration(shown.durationMinutes)

            // Everything above the plot: the name, the facts in one bar, the two buttons, the rating and
            // the day the film was added, and the plot's heading. A row is drawn only where there is
            // something to put in it, and a fact the provider did not send is no part of it.
            val top: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(m.bandGap)) {
                    // The name, and at the end of the same row the way back when the poster stands beside the
                    // page: in the corner it is the top of the page, and under no other row. The way back is
                    // smaller than a touch target on a handset (see `back`) so that the row is little taller
                    // than the name, and a gap of one row's width keeps it off the facts bar below -- the bar
                    // had touched it, and the gap is paid for by the height the smaller button gives back.
                    Column(verticalArrangement = Arrangement.spacedBy(if (titleEnd != null) m.rowGap else m.bandGap)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(m.rowGap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = displayTitle,
                                style = castivioTitleStyle(m.frame.fsTitle),
                                color = colors.onBackground,
                                maxLines = PAGE_TITLE_LINES,
                                overflow = TextOverflow.Clip,
                                textAlign = startEdgeAlign(movie.title),
                                modifier = Modifier.weight(1f),
                            )
                            titleEnd?.invoke()
                        }
                        FactsBar(category, year?.let(::ltrToken), duration?.let(::ltrToken), genres, iconSize, m)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(m.rowGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CastivioButton(
                            text = stringResource(R.string.movie_play),
                            onClick = { selection?.let(onPlay) },
                            weight = ButtonWeight.Primary,
                            icon = Icons.Rounded.PlayArrow,
                            enabled = selection != null,
                            modifier = Modifier.focusRequester(playFocus),
                        )
                        PageFavorite(
                            favorite = favorite,
                            text = stringResource(
                                if (favorite) R.string.movie_favorite_remove else R.string.movie_favorite_add,
                            ),
                            onClick = { favorites.flip(movie.id) },
                        )
                    }
                    val rating = known?.rating
                    val added = known?.addedEpochSeconds
                    if (rating != null || added != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(m.rowGap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            rating?.let {
                                RatingBadge(
                                    rating = ratingText(it),
                                    labelStyle = castivioChipStyle(m.frame.fsChip),
                                    iconSize = iconSize,
                                    padH = m.entryPadH,
                                    padV = m.entryPadV,
                                    modifier = Modifier.clip(RoundedCornerShape(Radius.pill)).background(detailsGround()),
                                )
                            }
                            added?.let {
                                Fact(
                                    text = stringResource(R.string.movie_added, ltrToken(addedDateText(it))),
                                    m = m,
                                    icon = Icons.Rounded.CalendarMonth,
                                    iconSize = iconSize,
                                )
                            }
                        }
                    }
                    if (known?.plot != null) {
                        // The end of this row is empty, so the link to the whole plot costs the page no height.
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.movie_plot_title),
                                style = castivioChipStyle(m.frame.fsLabel).copy(fontWeight = FontWeight.Bold),
                                color = colors.onBackground,
                            )
                            if (plotCut) PlotMore(m, onClick = { whole = WholeText.Plot }, modifier = Modifier.focusRequester(moreFocus))
                        }
                    }
                }
            }

            // The plot takes the lines the height has left, and is cut with an ellipsis where it runs on:
            // the page does not scroll. On a surface too narrow to sit beside the poster it is whole.
            // Where it was cut, a press on it opens the whole plot, as the link in the heading does; the
            // press is for a thumb, and the remote reaches the link, so the plot itself takes no focus.
            val plot: (@Composable (Int) -> Unit)? = known?.plot?.let { text ->
                { lines ->
                    val more = stringResource(R.string.movie_plot_more)
                    Text(
                        text = text,
                        // Provider plot text is laid out as its own LTR paragraph. Left alignment
                        // is physical here: the Arabic page must not pull an English paragraph to its right edge.
                        style = bodyStyle.copy(textDirection = TextDirection.Ltr),
                        // The strong ink: the plot is read over the wide picture (details-template-ar.html).
                        color = colors.onBackground,
                        maxLines = lines,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Left,
                        onTextLayout = { plotCut = it.hasVisualOverflow },
                        modifier = if (plotCut) {
                            Modifier.focusProperties { canFocus = false }.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = more,
                                onClick = { whole = WholeText.Plot },
                            )
                        } else {
                            Modifier
                        },
                    )
                }
            }

            // A line takes one line where the page is fitted to its height, and is cut with an ellipsis, with a link at
            // its end to the whole of it; where the page scrolls anyway the names are all there, on as many lines as
            // they need.
            val bottom: (@Composable () -> Unit)? = if (directorNames.isNotEmpty() || crew.isNotEmpty() || cast.isNotEmpty()) {
                {
                    Column(verticalArrangement = Arrangement.spacedBy(m.rowGap)) {
                        if (directorNames.isNotEmpty()) {
                            Credit(
                                Icons.Rounded.Person, stringResource(R.string.movie_director), directorText,
                                creditLines(fit, DIRECTOR_LINES), iconSize, bodyStyle, m,
                                onShowAll = { whole = WholeText.Director }, linkFocus = directorFocus,
                            )
                        }
                        if (crew.isNotEmpty()) {
                            Credit(
                                Icons.Rounded.Groups, stringResource(R.string.movie_crew), crewText,
                                creditLines(fit, CREW_LINES), iconSize, bodyStyle, m,
                                onShowAll = { whole = WholeText.Crew }, linkFocus = crewFocus,
                            )
                        }
                        if (cast.isNotEmpty()) {
                            Credit(
                                Icons.Rounded.Groups, stringResource(R.string.movie_cast), castText,
                                creditLines(fit, CAST_LINES), iconSize, bodyStyle, m,
                                onShowAll = { whole = WholeText.Cast }, linkFocus = castFocus,
                            )
                        }
                    }
                }
            } else {
                null
            }

            if (fit) {
                val lineHeight = with(LocalDensity.current) { bodyStyle.lineHeight.toPx() }
                FitInfo(infoModifier, m.bandGap, lineHeight, top, plot, bottom)
            } else {
                Column(infoModifier, verticalArrangement = Arrangement.spacedBy(m.bandGap)) {
                    top()
                    plot?.invoke(Int.MAX_VALUE)
                    bottom?.invoke()
                }
            }
        }

        // The way back sits in the top corner opposite the poster, as the reference has it: at the end of
        // the name's row beside the poster, and in the page's corner when the page is a column. The show's page
        // draws the same arrow in the same corner: `PageBack` is the one function that draws it.
        val back: @Composable (Modifier) -> Unit = { backModifier ->
            // The arrow points the reader's way (owner, 2026-12-11), on a page laid out as in every other language.
            CompositionLocalProvider(LocalLayoutDirection provides reading) { PageBack(onBack, backModifier) }
        }

        // The film's wide picture behind the whole page, under its scrim -- the show's page's own (`ShowBackdrop`,
        // design/mockups/details-backdrop-ar.html). Nothing until it comes; the page never waits for it.
        known?.backdropUrl?.let { url -> ShowBackdrop(url, Modifier.fillMaxSize(), onShown = { backdropShown = it }) }

        if (side) {
            Box(Modifier.fillMaxSize().castivioStage(m.frame)) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(m.paneGap),
            ) {
                PagePoster(
                    url = movie.artworkUrl,
                    cost = costLine,
                    costStyle = castivioChipStyle(m.frame.fsLabel),
                    onShown = { posterShown = it },
                    modifier = Modifier.fillMaxHeight()
                        .aspectRatio(CATALOG_POSTER_ASPECT, matchHeightConstraintsFirst = true),
                )
                info(Modifier.weight(1f).fillMaxHeight(), true, { back(Modifier) })
            }
            }
        } else {
            // A narrow surface stacks them, the poster first and at a width that leaves the buttons
            // on the screen with it; the page scrolls where the name is long.
            Box(Modifier.fillMaxSize().castivioStage(m.frame)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(m.bandGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PagePoster(
                    url = movie.artworkUrl,
                    cost = costLine,
                    costStyle = castivioChipStyle(m.frame.fsLabel),
                    onShown = { posterShown = it },
                    modifier = Modifier.fillMaxWidth(STACKED_POSTER).aspectRatio(CATALOG_POSTER_ASPECT),
                )
                info(Modifier.fillMaxWidth(), false, null)
            }
            back(Modifier.align(Alignment.TopEnd).padding(m.paneGap))
            }
        }

        // The dialog is the application's own, and follows its language as the page does -- the plot inside it takes the
        // direction of its words and is set against the start edge.
        whole?.let { open ->
            CompositionLocalProvider(LocalLayoutDirection provides reading) {
            CastivioNoticeDialog(
                title = movie.title,
                body = when (open) {
                    WholeText.Plot -> AnnotatedString(known?.plot.orEmpty())
                    WholeText.Director -> creditText(stringResource(R.string.movie_director), directorText)
                    WholeText.Cast -> creditText(stringResource(R.string.movie_cast), castText)
                    WholeText.Crew -> creditText(stringResource(R.string.movie_crew), crewText)
                },
                closeLabel = stringResource(R.string.movie_plot_close),
                onClose = closeWhole,
                maxFraction = PLOT_DIALOG_FRACTION,
                bodyIsLtr = open == WholeText.Plot,
            )
            }
        }
    }
    }
}

/** What the page's small dialog can hold: the plot, or a credit line the page had to cut. */
private enum class WholeText { Plot, Director, Crew, Cast }

/**
 * The film's poster, and on a debuggable build the line its request cost over its lower edge.
 *
 * That line used to stand in the page's own corner, over whatever was last there -- the cast -- and read as the page
 * overlapping itself. On the poster it covers a picture and no text, takes no height, and leaves the page the size a
 * user's has; a user's build has no line ([cost] is null) and draws the poster alone.
 */
@Composable
private fun PagePoster(
    url: String?,
    cost: String?,
    costStyle: TextStyle,
    modifier: Modifier = Modifier,
    onShown: ((ArtworkShown) -> Unit)? = null,
) {
    val colors = CastivioTheme.colors
    Box(modifier) {
        // A film with no poster shows the film strip its card had on the wall (owner, 2026-12-05).
        PosterFrame(url = url, seed = 0, modifier = Modifier.fillMaxSize(), onShown = onShown, cinematic = true)
        if (cost != null) {
            Text(
                text = cost,
                style = costStyle,
                color = colors.onBackgroundVariant,
                maxLines = COST_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(COST_INSET)
                    .clip(RoundedCornerShape(Radius.sm))
                    .background(colors.scrim.copy(alpha = COST_GROUND))
                    .padding(horizontal = COST_PAD_H, vertical = COST_PAD_V),
            )
        }
    }
}

/**
 * The link to the whole of a text the page had to cut, at the end of its line: the words and an arrow, in the heading's own
 * step so the row is no taller than it was. A text link and not a pill -- a pill would make the row taller than its heading
 * and take half a line from the plot -- which a remote reaches with Down from the buttons and shows with the focus ring.
 *
 * The plot's heading carries it, and so does each credit line the page cut: the same words and the same arrow, so the page
 * has one kind of "more". Where there are several, [subject] says what this one is the whole of -- the label of its line --
 * for a reader that would otherwise meet "Show all" three times and not know which.
 */
@Composable
internal fun PlotMore(m: CatalogMetrics, onClick: () -> Unit, modifier: Modifier = Modifier, subject: String? = null) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.xs)
    val more = stringResource(R.string.movie_plot_more)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .clip(shape)
            .then(if (focused) Modifier.border(2.dp, colors.focusRing, shape) else Modifier)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .then(if (subject != null) Modifier.semantics { contentDescription = "$more, $subject" } else Modifier)
            .padding(start = m.rowGap / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = more,
            style = castivioChipStyle(m.frame.fsLabel).copy(fontWeight = FontWeight.Bold),
            color = colors.primary,
            maxLines = 1,
        )
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(m.frame.fsLabel * PLOT_MORE_ARROW),
        )
    }
}

/** One fact about the film, as a pill: a year, a running time, a category -- with its mark when it has one. */
@Composable
private fun Fact(text: String, m: CatalogMetrics, icon: ImageVector? = null, iconSize: Dp = Dp.Unspecified) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.pill)
    Row(
        Modifier
            .clip(shape)
            .background(detailsGround())
            .border(1.dp, colors.glassBorderSoft, shape)
            .padding(horizontal = m.entryPadH, vertical = m.entryPadV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(m.rowGap / 2),
    ) {
        if (icon != null) Icon(icon, null, tint = colors.onBackgroundVariant, modifier = Modifier.size(iconSize))
        Text(
            text = text,
            style = castivioChipStyle(m.frame.fsChip),
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The facts of a film in one bar, divided by rules: its category, its year, its running time, its genres.
 * A fact that is not there is not drawn, nor its rule. The year and the time are short and keep their
 * width; the category and the genres are the words a provider chose, and share what is left, so a long
 * list of genres is cut where it meets the bar's edge and moves nothing else.
 */
@Composable
private fun FactsBar(
    category: String?,
    year: String?,
    duration: String?,
    genres: String,
    iconSize: Dp,
    m: CatalogMetrics,
) {
    val facts = listOfNotNull(
        category?.let { Triple(it, Icons.Rounded.Category, true) },
        year?.let { Triple(it, Icons.Rounded.CalendarMonth, false) },
        duration?.let { Triple(it, Icons.Rounded.Schedule, false) },
        genres.takeIf { it.isNotEmpty() }?.let { Triple(it, Icons.Rounded.TheaterComedy, true) },
    )
    if (facts.isEmpty()) return
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.pill)
    // One flag per child below, the rules between facts included, so the layout knows which may be cut.
    val shrinks = buildList {
        facts.forEachIndexed { index, fact ->
            if (index > 0) add(false)
            add(fact.third)
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(detailsGround())
            .border(1.dp, colors.glassBorderSoft, shape)
            .padding(horizontal = m.entryPadH, vertical = m.entryPadV),
    ) {
        FactsRow(shrinks, Modifier.fillMaxWidth()) {
            facts.forEachIndexed { index, (text, icon, _) ->
                if (index > 0) {
                    Box(
                        Modifier
                            .padding(horizontal = m.rowGap)
                            .width(1.dp)
                            .height(iconSize)
                            .background(colors.glassBorderSoft),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(m.rowGap / 2),
                ) {
                    Icon(icon, null, tint = colors.onBackgroundVariant, modifier = Modifier.size(iconSize))
                    Text(
                        text = text,
                        style = castivioChipStyle(m.frame.fsChip),
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The facts in a line, each at the width it needs, and where they do not all fit the words a provider chose are cut
 * and the rest keep theirs. A `Row` with weights could not do it: it gives each weighted child an equal share of what
 * is left whether the child needs it or not, so a short category kept room it did not use and the genres were cut with
 * empty bar beside them.
 *
 * [shrinks] has one flag for each child, in order. The widths are worked out by [shareWidths].
 */
@Composable
private fun FactsRow(shrinks: List<Boolean>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val natural = measurables.map { it.maxIntrinsicWidth(0) }
        val widths = shareWidths(natural, shrinks, constraints.maxWidth)
        val placeables = measurables.mapIndexed { index, measurable ->
            measurable.measure(Constraints(maxWidth = widths[index], maxHeight = constraints.maxHeight))
        }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, constraints.constrainHeight(height)) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(x, (height - placeable.height) / 2)
                x += placeable.width
            }
        }
    }
}

/**
 * The width each fact is given: the ones that may not be cut keep their own, and what is left is shared among the
 * ones that may -- equally, except that one that needs less than its share keeps only what it needs and the rest is
 * shared again among the others. So the longest is cut first and no bar is left with room in it that a cut word wanted.
 *
 * [natural] is each child's width uncut and [shrinks] says which may be cut. A bar too narrow for even the fixed
 * ones gives the cuttable ones none.
 */
internal fun shareWidths(natural: List<Int>, shrinks: List<Boolean>, available: Int): List<Int> {
    val widths = natural.toMutableList()
    var room = available - natural.indices.filter { !shrinks[it] }.sumOf { natural[it] }
    val open = natural.indices.filter { shrinks[it] }.toMutableList()
    while (open.isNotEmpty()) {
        val share = room.coerceAtLeast(0) / open.size
        val fits = open.filter { natural[it] <= share }
        if (fits.isEmpty()) {
            open.forEach { widths[it] = share }
            break
        }
        fits.forEach { room -= natural[it] }
        open.removeAll(fits.toSet())
    }
    return widths
}

/**
 * A credit as the page's line and the dialog both set it: its label in bold, and the names after it.
 */
@Composable
internal fun creditText(label: String, names: String): AnnotatedString {
    // The label a step quieter than the names, so the names stand out over the wide picture (details-template-ar.html).
    val ink = CastivioTheme.colors.onBackgroundVariant
    return remember(label, names, ink) {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ink)) { append(label) }
            // Keep the Arabic label, its colon, and the first name together in RTL.
            // A regular space can be reordered at the bidi boundary before the isolated LTR names.
            append('\u00A0')
            append(names)
        }
    }
}

/**
 * A credit line -- the director, the cast: a mark, its label in bold, and the names after it.
 *
 * Cut at [lines] with an ellipsis where the page does not scroll, and where it was cut a link at the line's end to the whole
 * of it -- the plot's own link, in the line itself because a credit has no heading row to put it in. The names are given what
 * the link leaves, so the line is no taller than it was and the plot keeps its lines. A line that fits has no link, and one
 * given as many lines as it needs is never cut.
 */
@Composable
private fun Credit(
    icon: ImageVector,
    label: String,
    names: String,
    lines: Int,
    iconSize: Dp,
    style: TextStyle,
    m: CatalogMetrics,
    onShowAll: () -> Unit,
    linkFocus: FocusRequester,
) {
    val colors = CastivioTheme.colors
    // Found out from the text's own layout, as the plot's is: only a line that really ran on offers more.
    var cut by remember(names, lines) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(m.rowGap)) {
        Icon(icon, null, tint = colors.onBackground, modifier = Modifier.size(iconSize))
        Text(
            text = creditText(label, names),
            style = style,
            color = colors.onBackground,
            maxLines = lines,
            overflow = TextOverflow.Clip,
            onTextLayout = { cut = it.hasVisualOverflow },
            modifier = Modifier.weight(1f),
        )
        if (cut) {
            PlotMore(
                m,
                onClick = onShowAll,
                // The label as a word: the line's own carries the colon that introduces its names.
                subject = label.trimEnd { !it.isLetterOrDigit() },
                modifier = Modifier.align(Alignment.CenterVertically).focusRequester(linkFocus),
            )
        }
    }
}

/**
 * The film's text column, laid out to the height it is given and never taller: what stands above the plot
 * and what stands below it are measured first, and the plot is given the whole lines that are left between
 * them. A page that scrolled to reach its cast has become a page that shows the cast and cuts the plot.
 */
@Composable
private fun FitInfo(
    modifier: Modifier,
    gap: Dp,
    lineHeight: Float,
    top: @Composable () -> Unit,
    plot: (@Composable (Int) -> Unit)?,
    bottom: (@Composable () -> Unit)?,
) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gapPx = gap.roundToPx()
        val topPlaced = subcompose("top", top).map { it.measure(loose) }
        val bottomPlaced = bottom?.let { content -> subcompose("bottom", content).map { it.measure(loose) } }.orEmpty()
        val topHeight = topPlaced.sumOf { it.height }
        val bottomHeight = bottomPlaced.sumOf { it.height }
        val gaps = (if (plot != null) 1 else 0) + (if (bottom != null) 1 else 0)
        val room = constraints.maxHeight - topHeight - bottomHeight - gaps * gapPx
        val lines = (room / lineHeight).toInt().coerceAtLeast(1)
        // First try giving the plot one more line. Use it only when the measured text still fits
        // above the credits; this spends the otherwise-unused fractional line space safely.
        val extraPlot = plot?.let { content ->
            subcompose("plot-extra") { content(lines + 1) }.map { it.measure(loose) }
        }.orEmpty()
        val extraHeight = extraPlot.sumOf { it.height }
        val useExtraLine = plot != null && extraHeight <= room
        val plotPlaced = if (useExtraLine) {
            extraPlot
        } else {
            plot?.let { content -> subcompose("plot") { content(lines) }.map { it.measure(loose) } }.orEmpty()
        }
        val plotHeight = plotPlaced.sumOf { it.height }

        layout(constraints.maxWidth, constraints.maxHeight) {
            var y = 0
            topPlaced.forEach { it.placeRelative(0, y) }
            y += topHeight
            if (plot != null) {
                y += gapPx
                plotPlaced.forEach { it.placeRelative(0, y) }
            }
            if (bottom != null) {
                // Keep the credits at the bottom of the text pane instead of leaving spare space below them.
                val bottomY = (constraints.maxHeight - bottomHeight).coerceAtLeast(y + plotHeight + gapPx)
                bottomPlaced.forEach { it.placeRelative(0, bottomY) }
            }
        }
    }
}

/** From here the poster stands beside the page; narrower, the page is a column under it. */
private val SIDE_BY_SIDE = 600.dp

/** How much of a narrow page's width the poster takes. */
private const val STACKED_POSTER = 0.5f

private const val PAGE_TITLE_LINES = 1

/**
 * The cast takes one line, and a longer list is cut with an ellipsis: the plot has first call on the height, and a
 * second line of names was the line it was cut for. The rest of the names are one press away -- see [Credit] -- and on a
 * page that scrolls anyway they are all there: [creditLines].
 */
private const val CAST_LINES = 1

/** Supporting crew gets its own line; the plot yields height first through FitInfo. */
private const val CREW_LINES = 1

/** The director's line is held to one as the cast's is, for the same reason, and by the same rule. */
private const val DIRECTOR_LINES = 1

/** The most lines the debuggable build's request line takes over the poster: a long breakdown wraps, and is never cut short. */
private const val COST_LINES = 4

/** How far the request line stands in from the poster's edges, and the room round its words. */
private val COST_INSET = 6.dp
private val COST_PAD_H = 7.dp
private val COST_PAD_V = 4.dp

/** How dark the request line's ground is: the poster's tags' own, enough to read over any picture. */
private const val COST_GROUND = 0.78f

/** How much of the height the plot's dialog may take: a note a user reads and closes, not a page. */
internal const val PLOT_DIALOG_FRACTION = 0.7f

/** The arrow after "Show all", as a share of the heading's step. */
private const val PLOT_MORE_ARROW = 1.2f

/** A mark's size as a share of the body type, so the marks scale with the page's own type. */
private const val ICON_OF_BODY = 1.4f
