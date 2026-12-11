package com.castivio.feature.player

import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyEvent
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import com.castivio.domain.TimeShiftChoice
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.playback.api.EngineId
import com.castivio.playback.api.AspectMode
import com.castivio.playback.api.PictureLevels
import com.castivio.playback.api.VideoOutput

/**
 * The player, laid out left to right in every language.
 *
 * **Set above the root box, and that is the whole reason this is a wrapper.** The reference is drawn that
 * way and a video player is read that way: the bar fills from the left, the back arrow points left, the
 * title is at the left and the settings hang from the right. The direction an `align(TopEnd)` resolves
 * against is the one its *parent box* was composed in, so a direction set inside the box left the sheets
 * and the statistics at the Arabic side of a screen whose controls were laid out the other way round. Set
 * here, once, for the chrome and the sheets and the statistics together, so no control below has to ask
 * which way round it is; the words inside the controls keep their own direction -- see `ltr` in
 * `PlayerControls`.
 */
@Composable
fun PlayerScreen(
    state: PlayerState,
    actions: PlayerActions,
    mode: PlayerMode = PlayerMode.Expanded,
    modifier: Modifier = Modifier,
    /** The rows of the list of channels, when the shell has a list to give. See [ChannelListContent]. */
    channelList: ChannelListContent? = null,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        PlayerStage(state, actions, mode, modifier, channelList)
    }
}

/**
 * The player.
 *
 * ## The one rule this screen does not share with any other
 *
 * Every screen before it is a composition inside a glass container. This one has no
 * container at all: the picture is the screen, edge to edge, and everything else is drawn
 * *over* it and disappears. A container here would be a frame around a film.
 *
 * That changes what the design system means. `glassFill` is 7.8% white, which is invisible
 * over a bright frame and a grey smear over a dark one, so the bars take a scrim from
 * `:core:design` instead and only the controls keep the glass.
 *
 * ## Two bands, and the picture between them
 *
 * Top and bottom, inside one safe-area box. `SpaceBetween` rather than absolute
 * positions, so the bands find their own places on a 360dp handset and a 540dp television
 * from the same composition — and so the gate can assert they do not overlap rather than
 * assert two magic numbers. Nothing is drawn in the middle: the reference leaves the picture
 * its whole centre, and the play control sits with the rest of the transport at the foot.
 *
 * ## What is composed before the first frame
 *
 * The surface, the player's ground over it, the title — and a spinner, once the opening has
 * taken two seconds (see `OpeningCover` and `OpeningOverlay`). That is the whole of
 * [Picture.Opening], and it is
 * the reason the loading state is a separate branch rather than the ordinary chrome with
 * things hidden: chrome that is composed and then hidden is chrome that was measured, laid
 * out and skipped — cheap, but not free, and the point of the rule is that nothing which is
 * not needed happens at all.
 */
@Composable
private fun PlayerStage(
    state: PlayerState,
    actions: PlayerActions,
    /**
     * Which of the two shapes this composition is drawn in.
     *
     * Defaulted to [PlayerMode.Expanded] so that every existing caller — and the thirty
     * compositions the layout gates render — mean exactly what they meant before.
     */
    mode: PlayerMode = PlayerMode.Expanded,
    modifier: Modifier = Modifier,
    channelList: ChannelListContent? = null,
) {
    val colors = CastivioTheme.colors
    val tv = CastivioTheme.device.isTv
    val expanded = mode == PlayerMode.Expanded

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            // The one surface in Castivio that keeps a flat background, and it is
            // a decision rather than an oversight.
            //
            // What surrounds a picture here is letterbox, and letterbox is black
            // — an aurora in the bars would be a second thing moving beside a
            // film, which is the one place in an application where nothing else
            // may move. The backdrop is also a full-screen canvas redrawn every
            // frame, and this is the screen with the least fill rate to spare on
            // the sticks Castivio targets. Nothing of it would be visible in any
            // case: the video covers the middle and the chrome covers the rest.
            .background(colors.background)
            .then(if (expanded) Modifier.onPreviewKeyEvent { remoteKey(it, state, actions) } else Modifier)
            .testTag(PlayerTags.ROOT),
        contentAlignment = Alignment.Center,
    ) {
        // Every size the chrome uses, from the surface the player was actually given.
        // Provided once here rather than threaded through twenty private composables —
        // see `PlayerMetrics` for why, and for what the eight device branches this
        // replaces were choosing.
        val m = playerMetricsFor(tv = tv, width = maxWidth, height = maxHeight)
        val inset = m.inset

        // **The list of channels is a column of its own, and the film is given the rest.**
        //
        // It was a panel over the end of the picture, and what it covered was what a viewer came to see: the end of
        // the film, the controls under it, the "next" button at its edge. Beside the film it covers nothing -- the
        // picture keeps its own shape in what the list leaves, and is neither stretched to fill it nor hidden under it.
        //
        // Only the list, and only where the film keeps at least half of the width -- `playlistBeside`. Every other
        // sheet is still a panel over the picture, which is what a sheet is, and a window too narrow for the column's
        // floor keeps the list over the picture, as it was.
        val beside = expanded && state.sheet == Sheet.Playlist && channelList != null && m.playlistBeside
        val area = if (beside) maxWidth - m.playlist else maxWidth

        // Where the film actually is. Computed once, here, and used twice: the surface is
        // drawn at this size and the chrome is laid out inside it.
        val picture = surfaceSize(area, maxHeight, state)

        // What the controls are laid out in: the picture's own box or, with the list beside, the film's whole region.
        // Not the picture there, which is the shorter of the two: a 16:9 picture in a region that is nearly square has
        // bars above and below it, and a bar, a timeline and a transport squeezed into the picture's height would be a
        // screen of controls with the film between them.
        val chromeBox = if (beside) DpSize(area, maxHeight) else picture

        // The film's region: the whole window, or what the list leaves of it, at the start edge. Everything that
        // belongs to the film is laid out in it -- the surface, the cover, the opening, the captions, the chrome, the
        // spinner -- so each finds its own centre and its own edges in the region it is drawn in, and none of them has
        // to know there is a list.
        val region = Modifier.align(Alignment.CenterStart).width(area).fillMaxHeight()

        CompositionLocalProvider(LocalPlayerMetrics provides m) {
            Box(region, contentAlignment = Alignment.Center) {
                VideoSurface(state, actions, picture, mode)

                // Before every branch, the lock's included: whatever else is drawn over an opening, the
                // frame the surface still holds is not. See `OpeningCover`.
                if (state.picture is Picture.Opening) OpeningCover(dimmed = state.request.face != null && state.request.isLive)

                // Locked hides everything but the way out of it, and it does so before the
                // opening branch: a screen that is locked while a channel opens must not draw a
                // spinner the user cannot dismiss.
                when {
                    state.locked -> LockPill(state, actions, inset)

                    state.picture is Picture.Opening -> OpeningOverlay(state, actions, inset)

                    else -> {
                        // Inside the picture's box like the chrome, and outside the `controls`
                        // branch unlike it: captions are part of the film, and a film does not
                        // stop having words in it because the controls hid four seconds ago.
                        //
                        // Not in the compact shape. A caption line set for a 1080p screen is
                        // unreadable in a 300dp well, and shrinking it to fit would be a second
                        // caption design — the mode draws less of the same player, never a
                        // different one.
                        if (expanded) Box(Modifier.size(picture)) { SubtitleLayer(state) }

                        // **The compact shape draws no chrome of its own.**
                        //
                        // It drew a band along the foot of the picture: the title, a LIVE pill, the
                        // channel number. That band is only ever seen in one place — the well on the
                        // Channels board — and the well draws what belongs there already: its own
                        // live badge over the picture, the name and the quality tag in the panel
                        // underneath, and the number in the row of the list. So the picture carried each of them twice, one
                        // set overlapping the other, and the channel's name was printed across
                        // moving video a few millimetres above the same name set properly on a
                        // ground of its own.
                        //
                        // Removed rather than reconciled, because the board's copies are the ones
                        // that belong: they are laid out with the column, they follow its metrics,
                        // and they are what the approved reference draws. A preview of a channel
                        // does not need to caption itself when its caption is directly below it.
                        //
                        // Nothing else changes about this shape — same surface, same press, same
                        // engine. The expanded player keeps its own chrome in full.

                        if (expanded && state.controls) {
                            // The chrome belongs to the film, not to the window.
                            //
                            // It filled the whole screen, so on a 21:9 phone showing a 16:9 film
                            // the clock at each end of the timeline sat in the black pillar beside
                            // the picture — text floating in the letterbox, pointing at nothing.
                            //
                            // Sized to the picture and centred with it, everything reads as part
                            // of the film. When there are no bars — fill, or a source whose shape
                            // matches the screen — this is the whole frame and nothing moves.
                            // With the list beside it is the film's region instead: see `chromeBox`.
                            Box(Modifier.size(chromeBox)) {
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        // The plates sit near the picture's top and bottom edges (owner, 2026-12-04,
                                        // design/mockups/player-no-scrim-ar.png); a television keeps its overscan inset.
                                        .padding(horizontal = inset, vertical = chromeEdge(tv, inset))
                                        .testTag(PlayerTags.SAFE),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    TopBar(state, actions)
                                    // Not drawn under a panel: see `Sheet.isPanel`.
                                    if (state.sheet?.isPanel != true) BottomBar(state, actions)
                                }
                            }
                        }

                        // Over the chrome, because they are about the picture rather than part of
                        // the frame: a buffering spinner belongs in the middle of what is stalling.
                        Transients(state, actions, inset)
                    }
                }
            }

            // The sheet reaches the screen edge by design — it is a surface, not a control —
            // so it sits outside the safe-area column rather than inside it, and outside the film's
            // region: the list's column is the window's end, and the others are over the picture.
            //
            // Expanded only, and not because a sheet could not be drawn small: the state that
            // opens one is shared with the expanded shape through a single view model, so a
            // sheet opened in the large player and left open would otherwise be composed over
            // a 300dp well the moment it collapsed.
            if (expanded) {
                state.sheet?.let { sheet ->
                    // The settings hang from their gear, so they are laid out in the picture's own box -- the one
                    // the top bar is in -- rather than the window's; everything else is a panel at the end edge.
                    when (sheet) {
                        Sheet.Settings -> Box(Modifier.size(picture)) { SettingsPopover(state, actions) }
                        // Beside the film rather than over it, so the picture being adjusted is the one being watched.
                        Sheet.Picture -> Box(Modifier.size(picture)) { PicturePanel(state, actions) }
                        // In the settings' place, as the Picture panel is (owner, 2026-12-04, player-engine-pick-ar.png).
                        Sheet.Engine -> Box(Modifier.size(picture)) { EnginePanel(state, actions) }
                        Sheet.Aspect -> Box(Modifier.size(picture)) { AspectPanel(state, actions) }
                        Sheet.Live -> Box(Modifier.size(picture)) { LivePanel(state, actions) }
                        // The shell's rows in the player's column. Nothing without them: a list nobody gave rows to
                        // is not a sheet to draw empty.
                        Sheet.Playlist -> channelList?.let { PlaylistPanel(it, actions) }
                        // In the picture's box with the others, so it hangs under the top plate's end as they do.
                        else -> Box(Modifier.size(picture)) { PlayerSheet(sheet, state, actions) }
                    }
                }

                // In the film's region, like everything of the film's, so that with the list beside it the statistics
                // keep to the film's end edge and are not drawn over the list.
                if (state.statistics) Box(region) { StatisticsPanel(state, actions, inset) }
            }
        }
    }
}

/**
 * Where the picture goes.
 *
 * A bare `SurfaceView`, not `PlayerView` from `media3-ui`. That library brings its own
 * control layout, its own timeline and its own idea of what a player looks like, all of
 * which would be composed and hidden underneath Castivio's — a second set of views laid
 * out on every frame to render nothing. It is also, on this screen, a dependency added to
 * throw away.
 *
 * `SurfaceView` and not `TextureView`: a surface goes straight to the compositor and is
 * the cheaper of the two by a wide margin on the low-memory boxes this product is sized
 * for. The cost is that it cannot be animated or transformed, which this screen never does
 * to it.
 *
 * The view is created once and remembered. Recreating it on recomposition would detach the
 * decoder from its output every time the chrome appeared.
 */
@Composable
private fun VideoSurface(
    state: PlayerState,
    actions: PlayerActions,
    picture: DpSize,
    mode: PlayerMode,
) {
    val taps = remember { MutableInteractionSource() }
    val videoFocusRequester = remember { FocusRequester() }
    val covered = state.statistics || state.sheet != null
    val videoCanFocus = !state.controls &&
        !state.locked &&
        state.sheet == null &&
        !state.statistics &&
        state.picture !is Picture.Opening

    // The picture owns the remote only while the chrome is hidden. Once the controls
    // appear, focus belongs to the transport instead of this full-screen click target.
    LaunchedEffect(videoCanFocus) {
        if (videoCanFocus) runCatching { videoFocusRequester.requestFocus() }
    }
    val label = stringResource(
        when {
            mode == PlayerMode.Compact -> R.string.player_expand
            covered -> R.string.player_close
            else -> R.string.player_reveal_controls
        },
    )

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(videoFocusRequester)
            .focusProperties { canFocus = videoCanFocus }
            .testTag(PlayerTags.VIDEO)
            // A tap on the picture is how the controls come back, and there was no such
            // tap: `onToggleControls` existed on the contract and nothing on this screen
            // ever called it, so once the chrome auto-hid after four seconds there was no
            // way left to reach play/pause at all.
            //
            // What that tap means depends on what is over the picture, and the ladder is
            // deliberately the same one `PlayerRoute` gives the back button: a panel first,
            // then a sheet, then the chrome. A sheet used to have exactly one way out — the
            // close icon — because a tap on the film beside it toggled the chrome behind it
            // and left the sheet exactly where it was. Innermost first, and nothing on this
            // ladder touches playback: dismissing a panel must never pause a film.
            //
            // Not while locked — the lock pill is the only way out of a lock, and a tap
            // that dismissed it would make the lock protect nothing.
            //
            // `clickable` and not a raw gesture, so the same press works from a remote
            // and from a screen reader. No indication: a ripple across a film is noise.
            .then(
                if (state.locked) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = taps,
                        indication = null,
                        onClickLabel = label,
                        onClick = {
                            when {
                                // The compact shape's one gesture, and the reason it has
                                // no others: a press on the picture is what makes it the
                                // large player. Toggling chrome here would spend the only
                                // press a preview gets on the one thing a preview does
                                // not need.
                                mode == PlayerMode.Compact -> actions.onExpand()
                                state.statistics -> actions.onStatistics(false)
                                state.sheet != null -> actions.onSheet(null)
                                else -> actions.onToggleControls()
                            }
                        },
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Detaching on the way out is not tidiness: a surface that is destroyed while the
        // engine still holds it is a crash on some devices and a black frame on the rest.
        //
        // **This surface's picture, and only this surface's.** The compact player and the
        // large one swap surfaces in one frame; a release that detached whatever was attached
        // took the picture from the surface that had just been given it whenever the old one
        // happened to go second. See `PlayerViewModel.releaseOutput`.
        AndroidView(
            factory = { context -> SurfaceView(context) },
            modifier = Modifier
                .size(picture)
                .testTag(PlayerTags.SURFACE),
            onRelease = { view -> actions.releaseOutput(VideoOutput.Platform(view)) },
            update = { view -> actions.setOutput(VideoOutput.Platform(view)) },
        )
    }
}

/**
 * How big to make the drawing surface inside the frame.
 *
 * This is where the aspect ratio is actually applied, and it has to be here. A
 * `SurfaceView` scales whatever the decoder writes into it to whatever size the view is,
 * so a surface told to fill a 21:9 phone shows a 16:9 film stretched across it — which is
 * what "zoomed and cropped" looked like, and no amount of setting a mode on the engine
 * could have changed it. Sizing the view *is* sizing the surface; the letterbox is the
 * part of the region the surface does not cover.
 *
 * [AspectMode.FIT] is relative to the source and needs [PlayerState.videoAspectRatio];
 * the fixed ratios are not, and answer the same whatever arrives. A null ratio — a sound
 * file, or a frame that has not been decoded — falls through to the frame, because there
 * is nothing yet to letterbox against and black bars around nothing would be a defect of
 * their own.
 *
 * [AspectMode.ZOOM] is deliberately not offered. Cropping means drawing the surface larger
 * than the frame and clipping it, and a `SurfaceView` is composited by the system rather
 * than drawn by Compose — the clip would not reliably hold. A mode that works on some
 * devices is worse than a mode that is not in the list.
 */
private fun surfaceSize(frameWidth: Dp, frameHeight: Dp, state: PlayerState): DpSize {
    val target = when (state.aspect) {
        AspectMode.FILL, AspectMode.ZOOM -> null
        AspectMode.RATIO_16_9 -> WIDE
        AspectMode.RATIO_4_3 -> ACADEMY
        AspectMode.FIT -> state.videoAspectRatio
    }
    if (target == null || target <= 0f || frameHeight.value <= 0f) {
        return DpSize(frameWidth, frameHeight)
    }

    // A frame wider than the picture runs out of height first, so the height is the one
    // to keep and the width is whatever the ratio makes of it. The other way round when
    // the frame is the taller of the two.
    return if (frameWidth / frameHeight > target) {
        DpSize(frameHeight * target, frameHeight)
    } else {
        DpSize(frameWidth, frameWidth / target)
    }
}

private const val WIDE = 16f / 9f
private const val ACADEMY = 4f / 3f

/**
 * The loading state, in full.
 *
 * A title, a spinner, and nothing else — which is the design constraint made visible. Any
 * element added here has to be defensible as something that needs no work to draw, and
 * almost nothing is: a poster is a fetch, a programme is a query, a track count is a parse.
 *
 * The ground under it is [OpeningCover], drawn for every opening whatever else is over it.
 *
 * ## The spinner waits two seconds
 *
 * Only once [PlayerState.longWait] says so, which the state holder sets two seconds after the
 * press if no frame has come. A channel that opens inside that time is a title and then a
 * picture, with nothing turning in between.
 */
@Composable
private fun OpeningOverlay(state: PlayerState, actions: PlayerActions, inset: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(inset)
            .testTag(PlayerTags.OVERLAY),
    ) {
        val face = state.request.face?.takeIf { state.request.isLive }
        if (face != null) {
            // A channel that came with its logo and its programme: all of it centred. No bar along the top (owner, 2026-12-04).
            OpeningFaceContent(state, face, Modifier.align(Alignment.Center)) {
                // The face already says the provider is slow when the server has not answered; the offer does not say it twice.
                if (state.slowOffer) SlowOffer(state, actions, saysSlow = !state.providerSlow)
            }
        } else {
            OpeningTitle(state, Modifier.align(Alignment.TopStart))
            if (state.longWait) {
                androidx.compose.foundation.layout.Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(com.castivio.core.design.theme.Spacing.lg),
                ) {
                    OpeningSpinner()
                    if (state.slowOffer) SlowOffer(state, actions, saysSlow = true)
                }
            }
        }
    }
}

/**
 * No picture until there is one.
 *
 * Opening has no frame behind it, and the surface does not know that: it goes on showing the
 * last frame it was given, which on a channel change is the channel the viewer just left —
 * frozen, under the new channel's name. So the player's own ground is laid over it. Over it,
 * and not instead of it: hiding a `SurfaceView` destroys its surface, which is the one thing
 * the engine is drawing into and the one thing a kept engine keeps. The ground goes the moment
 * the first frame of this opening arrives, because that is when the picture stops being one.
 */
@Composable
private fun OpeningCover(dimmed: Boolean) {
    Box(
        Modifier
            .fillMaxSize()
            .background(if (dimmed) CastivioTheme.colors.background.copy(alpha = COVER_DIMMED) else CastivioTheme.colors.background)
            .testTag(PlayerTags.COVER),
    )
}

/**
 * How much of the player's ground lies over the channel that was on, for a channel that brings its own face: enough that it is
 * plainly the one that has gone, little enough that it is still a picture and not a black screen. The picture is not blurred,
 * because a `SurfaceView` cannot be.
 */
private const val COVER_DIMMED = 0.66f

/** The band weights, read off the drawing. 38% and 46%, with the film between them. */

/**
 * Everything the screen can do, gathered so the composition can be rendered without a
 * view model.
 *
 * That is the whole reason for the type. The layout gates compose this screen 30 times
 * across three frames and two directions, and a screen that reached for `hiltViewModel()`
 * would need a Hilt graph, an ExoPlayer and a decoder to answer a question about where a
 * button is.
 */
data class PlayerActions(
    val onBack: () -> Unit = {},
    val onPlayPause: () -> Unit = {},
    val onSeekBy: (Long) -> Unit = {},
    val onSeekTo: (Long) -> Unit = {},
    val onToggleControls: () -> Unit = {},
    /** A key of the remote went down while the controls are drawn: they stay while they are walked. */
    val onActivity: () -> Unit = {},
    val onAspect: (AspectMode) -> Unit = {},
    /** The settings' Player row: the next of automatic, the main engine and the second, and the channel again on it. */
    /** The engine chosen on the engine panel: null is automatic. */
    val onEngine: (EngineId?) -> Unit = {},
    /** A level moved on the Picture panel: kept for every channel and film, and on the screen at once. */
    val onPicture: (PictureLevels) -> Unit = {},
    /** The sound's delay moved on the sound panel: kept for every channel and film, and heard at once. */
    val onAudioDelay: (Int) -> Unit = {},
    /** The settings' Live row: as it comes, or nearer the broadcast, for this channel, and the channel again. */
    val onNearLive: () -> Unit = {},
    val onSubtitleStyle: (SubtitleStyle) -> Unit = {},
    val onFindSubtitles: (SubtitleLanguage) -> Unit = {},
    /** What the viewer typed in the search box. Held; not searched with until they ask. */
    val onSubtitleQuery: (String) -> Unit = {},
    val onUseSubtitle: (com.castivio.data.subtitles.SubtitleOffer) -> Unit = {},
    val onClearSubtitle: () -> Unit = {},
    val onNudgeSubtitles: (Long) -> Unit = {},
    val onLock: (Boolean) -> Unit = {},
    val onSheet: (Sheet?) -> Unit = {},
    val onStatistics: (Boolean) -> Unit = {},
    val onSpeed: (Float) -> Unit = {},
    val onSelectTrack: (com.castivio.playback.api.Track) -> Unit = {},
    val onReturnToLive: () -> Unit = {},
    /** Open or close the strip of places a channel can be rewound to. Pressed on the pill that is drawn only where one is offered. */
    val onTimeShift: (Boolean) -> Unit = {},
    /** Put the picture at one of those places, from the provider's archive. */
    val onShiftTo: (TimeShiftChoice) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onTryBackup: () -> Unit = {},
    val onShare: () -> Unit = {},
    /**
     * One channel after this one or before it, and null where there is no list to step through.
     *
     * Null is "no previous and no next": the two controls are drawn only for a channel that was pressed in a
     * list -- see `Zapping` in the shell -- because Castivio does not draw a control it cannot act on.
     */
    val onStep: ((Int) -> Unit)? = null,
    /**
     * Look for another copy of this film, by its name: the catalogue's search, opened on it. Offered by the card of a film
     * whose picture is beyond the device, where a copy in HD is the way on (owner, 2026-12-11). Null where nothing hosts
     * a search.
     */
    val onFindCopy: ((String) -> Unit)? = null,
    /**
     * Open the list of channels, or close it where it is open, or null where there is none to open.
     *
     * The playlist pill is this press and is drawn only where it can act: a film has no list, and a channel
     * with none to read has no pill. Back does what it always did and is the one way back to the board.
     * See [ChannelListContent].
     */
    val onPlaylist: (() -> Unit)? = null,
    /** The favourite pressed, or null where there is nothing to mark. See [PlayerState.favorite]. */
    val onFavorite: (() -> Unit)? = null,
    /** Compact only: the press that makes this the large player. See [PlayerMode]. */
    val onExpand: () -> Unit = {},
    val setOutput: (VideoOutput?) -> Unit = {},
    /** A surface going away: it gives the picture up only if it still holds it. */
    val releaseOutput: (VideoOutput) -> Unit = {},
)

/**
 * The two shapes one player is drawn in.
 *
 * ## Why this is a mode and not a second screen
 *
 * A separate `MiniPlayer` would be a second composition reading the same state, and every
 * change to the real one after that would be a change somebody has to remember to make
 * twice — the surface's lifecycle, the failure card, the opening branch, the aspect
 * arithmetic. Worse, it would need a player of its own to show a picture, and two players
 * mean two engines, two decoders and two claims on the one output the device has.
 *
 * So there is one [PlayerScreen], one [PlayerRoute], and one `PlayerViewModel` — which is
 * scoped to the activity and therefore outlives either composition. The shape decides how
 * much of the same chrome is drawn and what a press on the picture means. Nothing else
 * differs, and nothing about playback does at all: collapsing and expanding moves the
 * output from one surface to another while the engine goes on decoding.
 */
enum class PlayerMode {
    /** Inside another screen's layout — the Channels board's preview. Title, and a press. */
    Compact,

    /** The whole viewport, with everything. The player as it has always been. */
    Expanded,
}

/**
 * What the player does with a key of the remote before the focus sees it (owner, 2026-12-08).
 *
 * **While the controls are drawn**, every press keeps them: walking from Play to the picture
 * settings is using them, and they used to hide four seconds after the last press that *acted*,
 * under a remote still travelling. The key itself goes on to the focus.
 *
 * **While only the picture is drawn**, an arrow brings the controls back and does nothing else --
 * there is nothing for it to walk, and a viewer pressing one is looking for them. Up and down on a
 * channel never get here: they are the channel keys, taken by the activity first.
 */
internal fun remoteKey(event: KeyEvent, state: PlayerState, actions: PlayerActions): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (state.controls) {
        actions.onActivity()
        return false
    }
    val arrow = event.key == Key.DirectionLeft || event.key == Key.DirectionRight ||
        event.key == Key.DirectionUp || event.key == Key.DirectionDown
    if (arrow && arrowsReveal(state)) {
        actions.onToggleControls()
        return true
    }
    return false
}

/**
 * Whether an arrow on the picture brings the controls back.
 *
 * Only over the bare picture: not when they are already up, not on a locked screen, a sheet or the
 * statistics, and not over the card an opening or stopped stream shows -- its buttons are what the
 * arrows walk there.
 */
internal fun arrowsReveal(state: PlayerState): Boolean =
    !state.controls && !state.locked && state.sheet == null && !state.statistics &&
        state.picture !is Picture.Opening && state.picture !is Picture.Failed
