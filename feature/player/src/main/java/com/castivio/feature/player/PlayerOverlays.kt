package com.castivio.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.castivio.core.design.components.rememberIsFocused
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.castivio.core.design.theme.MotionLevel
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.castivio.core.design.components.CastivioTextField
import com.castivio.core.design.components.ProviderArtwork
import com.castivio.core.design.components.ltrToken
import com.castivio.core.design.icons.CastivioIcons
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.core.design.theme.CastivioType
import com.castivio.core.design.theme.Radius
import com.castivio.core.design.theme.Sizing
import com.castivio.core.design.theme.Spacing
import com.castivio.data.subtitles.SubtitleQuery
import com.castivio.playback.api.AspectMode
import com.castivio.playback.api.EngineId
import com.castivio.playback.api.MediaKind
import com.castivio.playback.api.PlaybackDiagnosis
import com.castivio.playback.api.PlaybackError
import com.castivio.playback.api.RefreshMatch
import com.castivio.playback.api.Track
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * The title on the loading screen, and nothing beside it.
 *
 * Composed from [PlayerRequest.title], which the opener already had. No artwork, no
 * programme, no channel logo — each of those is a fetch, and a fetch here is a fetch in
 * front of the picture.
 */
@Composable
internal fun OpeningTitle(state: PlayerState, modifier: Modifier = Modifier) {
    Text(
        text = state.request.title,
        style = CastivioType.titleMedium,
        color = CastivioTheme.colors.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.testTag(PlayerTags.TITLE),
    )
}

@Composable
internal fun OpeningSpinner(modifier: Modifier = Modifier) {
    val colors = CastivioTheme.colors
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        CircularProgressIndicator(
            color = colors.focusRing,
            trackColor = colors.glassFillStrong,
            modifier = Modifier.size(LocalPlayerMetrics.current.spinner),
        )
        Text(
            // "Opening…", and nothing about which engine has the source: the hand-over to the other one is the
            // application's business, and the viewer cannot act on it.
            text = stringResource(R.string.player_opening),
            style = CastivioType.labelMedium,
            color = colors.onBackgroundVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(PlayerTags.TOAST),
        )
    }
}

/**
 * What a channel's loading screen says, for a channel that came with a [OpeningFace]: its logo beside its name, what is on it, and
 * -- as the wait goes on -- the spinner and its line and, if the server is the slow part, a sentence
 * that says so.
 *
 * Everything in it was handed to the player with the press and is already laid out: the logo is the one the row drew, the
 * programme is the one the board held, and nothing here asks for either. It is drawn over the player's ground ([OpeningCover]),
 * which lets the channel that was on show through, dimmed, until the new one's first frame takes its place.
 *
 * The name is the title of the request, so it is the screen's one [PlayerTags.TITLE] here as it is without a face.
 */
@Composable
internal fun OpeningFaceContent(
    state: PlayerState,
    face: OpeningFace,
    modifier: Modifier = Modifier,
    extra: @Composable () -> Unit = {},
) {
    val colors = CastivioTheme.colors
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterVertically),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            face.artworkUrl?.let { url ->
                val shape = RoundedCornerShape(Radius.md)
                val tall = LocalPlayerMetrics.current.spinner * FACE_LOGO_OF_SPINNER
                // A wide frame (owner, 2026-12-11): most channels' logos are wider than they are tall, and a square left them
                // small. The same frame for every channel; the logo is fitted inside it whole, at the largest size that fits.
                Box(
                    Modifier
                        .size(width = tall * FACE_FRAME_ASPECT, height = tall)
                        .loadingRing(state.longWait, Radius.md)
                        .clip(shape)
                        .background(colors.glassFillStrong)
                        .border(BorderStroke(1.dp, colors.cardSurfaceEdge), shape)
                        .padding(Spacing.sm)
                        .testTag(PlayerTags.LOGO_FRAME),
                ) {
                    ProviderArtwork(url = url, description = null, modifier = Modifier.fillMaxSize())
                }
            }
            Column {
                Text(
                    text = state.request.title,
                    style = CastivioType.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(PlayerTags.TITLE),
                )
                state.request.channelNumber?.let { number ->
                    Text(
                        text = number,
                        style = CastivioType.labelMedium,
                        color = colors.onBackgroundVariant,
                    )
                }
            }
        }
        face.programme?.let { programme ->
            // Each cell is its own text, so a word, a title and a pair of clock figures never share a line the bidirectional
            // algorithm has to order; the hours are read left to right whatever the language around them.
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.player_opening_now),
                    style = CastivioType.labelMedium,
                    color = colors.onBackgroundVariant,
                )
                Text(
                    text = programme,
                    style = CastivioType.labelMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                face.programmeHours?.let { hours ->
                    Text(
                        text = hours,
                        style = CastivioType.labelMedium.copy(textDirection = TextDirection.Ltr),
                        color = colors.onBackgroundVariant,
                    )
                }
            }
        }
        if (state.longWait) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                // With a logo, its frame is what turns; the separate spinner is for a channel that came without one.
                if (face.artworkUrl == null) {
                    CircularProgressIndicator(
                        color = colors.focusRing,
                        trackColor = colors.glassFillStrong,
                        modifier = Modifier.size(LocalPlayerMetrics.current.spinner).testTag(PlayerTags.SPINNER),
                    )
                }
                Text(
                    text = stringResource(R.string.player_connecting),
                    style = CastivioType.labelMedium,
                    color = colors.onBackgroundVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(PlayerTags.TOAST),
                )
            }
        }
        if (state.providerSlow) {
            // True of this wait and of no other: the server has said nothing, so the time is the provider's.
            val shape = RoundedCornerShape(Radius.md)
            Text(
                text = stringResource(R.string.player_provider_slow),
                style = CastivioType.labelMedium,
                color = colors.warning,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(shape)
                    .background(colors.warning.copy(alpha = FACE_HINT_FILL))
                    .border(BorderStroke(1.dp, colors.warning.copy(alpha = FACE_HINT_EDGE)), shape)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                    .testTag(PlayerTags.PROVIDER_SLOW),
            )
        }
        extra()
    }
}

/**
 * What a long opening offers (owner, 2026-12-11): after [PlayerViewModel.SLOW_OFFER_MS] without a frame, a line that says
 * the provider is slow and, on a channel that can be stepped from, the next channel -- focused, so a remote's OK takes it.
 *
 * The wait goes on behind it: nothing here gives up on the channel, and the line and the button go the moment its first
 * frame arrives. A film has no next one to offer, so it is told only why it is waiting; its way out is the back it already has.
 */
@Composable
internal fun SlowOffer(state: PlayerState, actions: PlayerActions, saysSlow: Boolean) {
    val colors = CastivioTheme.colors
    val step = actions.onStep.takeIf { state.request.isLive && !state.request.isCatchUp }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (saysSlow) {
            Text(
                text = stringResource(R.string.player_slow_source),
                style = CastivioType.labelMedium,
                color = colors.warning,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(PlayerTags.SLOW_LINE),
            )
        }
        if (step != null) {
            val focus = remember { FocusRequester() }
            CardButton(
                icon = CastivioIcons.Next,
                text = stringResource(R.string.player_next_channel),
                tag = PlayerTags.SLOW_NEXT,
                onClick = { step(1) },
                modifier = Modifier.focusRequester(focus),
            )
            LaunchedEffect(focus) { runCatching { focus.requestFocus() } }
        }
    }
}

/** The logo's frame as a multiple of the spinner's size, and the slow-provider sentence's fill and edge. */
private const val FACE_LOGO_OF_SPINNER = 2.2f

/** The logo frame's width over its height: wide, because most channels' logos are. */
private const val FACE_FRAME_ASPECT = 1.6f

/** The share of the frame's edge the loading ring's lit part covers, and how long it takes to go round once. */
private const val RING_SHARE = 0.25f
private const val RING_LAP_MS = 1_600

/**
 * The loading ring (owner, 2026-12-11): a lit stroke going round the frame's edge while [turning], in place of a spinner of its
 * own. Drawn just outside the frame, over a faint track of the whole edge.
 *
 * At [MotionLevel.DISABLED] nothing moves, so the whole edge is lit instead: still a frame that says it is waiting, without
 * anything travelling round it.
 */
@Composable
private fun Modifier.loadingRing(turning: Boolean, corner: Dp): Modifier {
    if (!turning) return this
    val colors = CastivioTheme.colors
    val moves = CastivioTheme.motionLevel != MotionLevel.DISABLED
    val phase = if (moves) {
        val transition = rememberInfiniteTransition(label = "ring")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(RING_LAP_MS, easing = LinearEasing)),
            label = "lap",
        )
        value
    } else {
        null
    }
    val track = colors.glassBorder
    val lit = colors.focusRing
    return this
        .drawWithContent {
            drawContent()
            val stroke = RING_STROKE.toPx()
            val inset = -stroke / 2
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = inset,
                        top = inset,
                        right = size.width - inset,
                        bottom = size.height - inset,
                        cornerRadius = CornerRadius(corner.toPx() + stroke / 2),
                    ),
                )
            }
            drawPath(path, track, style = Stroke(stroke))
            if (phase == null) {
                drawPath(path, lit, style = Stroke(stroke))
            } else {
                val measure = PathMeasure().apply { setPath(path, false) }
                val length = measure.length
                val start = phase * length
                val end = start + length * RING_SHARE
                val segment = Path()
                measure.getSegment(start, minOf(end, length), segment, true)
                if (end > length) measure.getSegment(0f, end - length, segment, true)
                drawPath(segment, lit, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
}

private val RING_STROKE = 3.dp
private const val FACE_HINT_FILL = 0.12f
private const val FACE_HINT_EDGE = 0.38f

/**
 * Everything that appears over a picture that already exists.
 *
 * Separated from the opening overlay because the difference is whether there is a frame
 * behind it: buffering dims the film and keeps it, opening has nothing to dim.
 */
@Composable
internal fun BoxScope.Transients(state: PlayerState, actions: PlayerActions, inset: Dp) {
    when (val picture = state.picture) {
        is Picture.Buffering -> CentredSpinner(stringResource(R.string.player_buffering))

        is Picture.Reconnecting -> CentredSpinner(
            stringResource(R.string.player_reconnecting) + "  ·  " +
                stringResource(R.string.player_attempt, picture.attempt, picture.of),
        )

        is Picture.Failed -> FailureCard(
            picture,
            state.diagnosis,
            actions,
            catchUp = state.request.isCatchUp,
            live = state.request.isLive,
            title = state.request.title,
            kind = state.request.kind,
        )

        else -> Unit
    }

    JumpMark(state)
}

/**
 * "+10 s", for about a second, in the middle of the picture.
 *
 * ## Why a jump needs to announce itself and a pause does not
 *
 * Pressing pause changes the picture into a still one, and there is nothing to explain. A
 * ten-second jump inside a long take changes almost nothing on screen and moves the head on
 * the bar by a hair, so a viewer who presses it and looks at the picture — which is where
 * they are looking — has no way to tell whether anything happened. That is most of what
 * "the buttons do nothing" felt like on a device even where the seek was being performed.
 *
 * Keyed on [PlayerState.seekRequests] rather than on the distance, so pressing the same
 * control twice shows the mark twice. Keyed on the counter and not on a time, because a
 * time would make this composable ask what the clock says, and nothing in a composition may.
 *
 * It draws over the picture and takes no touches: a mark that could be pressed would be a
 * mark that swallows the next press of the control that raised it.
 */
@Composable
private fun BoxScope.JumpMark(state: PlayerState) {
    val distance = state.lastJumpMs ?: return
    val colors = CastivioTheme.colors

    var shown by remember(state.seekRequests) { mutableStateOf(true) }
    LaunchedEffect(state.seekRequests) {
        delay(JUMP_MARK_MS)
        shown = false
    }
    if (!shown) return

    Text(
        text = stringResource(
            if (distance >= 0) R.string.player_jump_ahead else R.string.player_jump_back,
            jumpDistance(abs(distance)),
        ),
        style = CastivioType.titleMedium,
        color = colors.onBackground,
        modifier = Modifier
            .align(Alignment.Center)
            .clip(RoundedCornerShape(Radius.pill))
            .background(colors.chromePlate)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .testTag(PlayerTags.JUMP_MARK),
    )
}

/** Long enough to read at a glance, short enough not to sit over the film. */
private const val JUMP_MARK_MS = 900L

/**
 * How far a run of presses has moved, written the way a person would say it.
 *
 * Seconds while it is seconds, and minutes once it is minutes: "+90 s" is a figure a reader
 * has to divide, and by the fourth press of a control that is what the mark had become.
 * Under a minute the unit is spelled out because a bare number beside a plus sign could be
 * anything; over one, `m:ss` is the form the timeline beside it already uses.
 */
@Composable
private fun jumpDistance(distanceMs: Long): String {
    val seconds = distanceMs / 1000L
    return if (seconds < SECONDS_IN_MINUTE) {
        stringResource(R.string.player_jump_seconds, seconds.toInt())
    } else {
        clock(distanceMs)
    }
}

private const val SECONDS_IN_MINUTE = 60L

@Composable
private fun BoxScope.CentredSpinner(label: String) {
    val colors = CastivioTheme.colors
    Column(
        Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        CircularProgressIndicator(
            color = colors.focusRing,
            trackColor = colors.glassFillStrong,
            modifier = Modifier.size(LocalPlayerMetrics.current.spinner),
        )
        Text(label, style = CastivioType.labelMedium, color = colors.onBackgroundVariant)
    }
}

/**
 * The three failures, as one card with different buttons.
 *
 * ## What differs, and why it is not cosmetic
 *
 * The shape is identical. What changes is **what can be done about it**, and that is the
 * whole design:
 *
 * - A codec the main engine refused is worth handing to the other one. Two buttons.
 * - A codec *neither* engine can read is not. One button.
 * - Protected content is neither engine's to fix — the device lacks the keys, and a
 *   different decoder on the same device lacks them identically. One button.
 *
 * Offering "try the other player" where it cannot help is worse than offering nothing: it
 * spends the user's time on a second failure and teaches them the button is a lie.
 *
 * The decision is not made here. [Picture.Failed.canTryBackup] arrives already computed by
 * `FallbackPolicy`, which is the same function the automatic fallback consults — so the
 * card and the machine can never disagree about whether the backup is worth trying.
 */
@Composable
private fun BoxScope.FailureCard(
    failure: Picture.Failed,
    diagnosis: PlaybackDiagnosis?,
    actions: PlayerActions,
    catchUp: Boolean = false,
    live: Boolean = false,
    title: String = "",
    kind: MediaKind = MediaKind.VOD,
) {
    val colors = CastivioTheme.colors
    val copy = failureCopy(failure.reason, catchUp, kind)
    // A picture beyond the device (owner, 2026-12-11): a film looks for another copy of itself and a channel goes on to the
    // next; either can still be played, stuttering, by the backup. Nothing else -- the same source asked again is the
    // same picture, and the device's answer is the same.
    val beyond = failure.reason == PlaybackError.BEYOND_DEVICE
    val findCopy = actions.onFindCopy.takeIf { beyond && !live }
    val copyName = remember(title) { SubtitleQuery.parse(title).title.ifBlank { title } }
    // The way on, first and focused (owner, 2026-12-11): a channel offers the next one, a film or a programme goes back to
    // where it was chosen. Retrying the same dead source is the second choice, not the first.
    val step = actions.onStep.takeIf { live && !catchUp }
    val goesBack = (!live || catchUp) && findCopy == null
    val first = remember { FocusRequester() }

    Column(
        Modifier
            .align(Alignment.Center)
            .fillMaxWidth(CARD_WIDTH)
            .clip(RoundedCornerShape(Radius.xl))
            .background(colors.chromePlate)
            .border(HAIRLINE, colors.chromePlateEdge, RoundedCornerShape(Radius.xl))
            .padding(horizontal = Spacing.xl, vertical = Spacing.lg)
            .testTag(PlayerTags.ERROR_CARD),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = stringResource(copy.title),
            style = CastivioType.titleMedium,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(copy.detail),
            style = CastivioType.bodySmall,
            color = colors.onBackgroundVariant,
            textAlign = TextAlign.Center,
        )
        Row(
            Modifier.padding(top = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (findCopy != null) {
                CardButton(
                    icon = CastivioIcons.Search,
                    text = stringResource(R.string.player_find_copy),
                    tag = PlayerTags.ERROR_FIND_COPY,
                    onClick = { findCopy(copyName) },
                    modifier = Modifier.focusRequester(first),
                )
            } else if (step != null) {
                CardButton(
                    icon = CastivioIcons.Next,
                    text = stringResource(R.string.player_next_channel),
                    tag = PlayerTags.ERROR_NEXT,
                    onClick = { step(1) },
                    modifier = Modifier.focusRequester(first),
                )
            } else if (goesBack) {
                CardButton(
                    icon = CastivioIcons.ArrowBack,
                    text = stringResource(R.string.player_error_back),
                    tag = PlayerTags.ERROR_BACK,
                    onClick = actions.onBack,
                    modifier = Modifier.focusRequester(first),
                    mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl,
                )
            }
            if (failure.canTryBackup) {
                CardButton(
                    icon = if (beyond) CastivioIcons.Play else CastivioIcons.Engine,
                    text = stringResource(if (beyond) R.string.player_play_anyway else R.string.player_error_backup),
                    tag = PlayerTags.ERROR_BACKUP,
                    onClick = actions.onTryBackup,
                )
            }
            if (!beyond) {
                CardButton(
                    icon = CastivioIcons.Retry,
                    text = stringResource(R.string.player_error_retry),
                    tag = PlayerTags.ERROR_RETRY,
                    onClick = actions.onRetry,
                )
            }
        }
        if (findCopy != null || step != null || goesBack) LaunchedEffect(first) { runCatching { first.requestFocus() } }

        DiagnosisBlock(diagnosis)
    }
}

/**
 * The evidence, under the card, in a debug build only.
 *
 * ## Why it is on the card rather than behind a menu
 *
 * Because the person who needs it is looking at the card. A diagnostic two taps away is a
 * diagnostic that gets described from memory instead of pasted, and the last round of this
 * bug was lost to exactly that: the information existed in `logcat`, `logcat` needed a
 * cable, and what came back was a screenshot of a sentence the app had made up.
 *
 * Compiled out of a release build entirely — `BuildConfig.DEBUG` is a constant the compiler
 * folds, so this is absent rather than merely hidden.
 */
@Composable
private fun ColumnScope.DiagnosisBlock(diagnosis: PlaybackDiagnosis?) {
    if (!BuildConfig.DEBUG || diagnosis == null) return
    val colors = CastivioTheme.colors
    val clipboard = LocalClipboardManager.current
    val text = remember(diagnosis) { diagnosis.render() }

    Text(
        text = text,
        style = CastivioType.codeSmall,
        color = colors.onBackgroundVariant,
        modifier = Modifier
            .padding(top = Spacing.sm)
            .fillMaxWidth()
            .heightIn(max = LocalPlayerMetrics.current.reportHeight)
            .verticalScroll(rememberScrollState())
            .testTag(PlayerTags.DIAGNOSIS),
    )
    // No copying on a television: there is nowhere on it to paste (owner, 2026-12-10).
    if (!CastivioTheme.device.isTv) CardButton(
        icon = CastivioIcons.Engine,
        text = stringResource(R.string.player_copy_report),
        tag = PlayerTags.DIAGNOSIS_COPY,
        onClick = { clipboard.setText(AnnotatedString(text)) },
    )
}

/** Tall enough for a decoder failure with its chain, short enough to leave the card a card. */


/** Which sentences the card carries. One place, so the three stay distinguishable. */
private data class FailureCopy(val title: Int, val detail: Int)

/**
 * One sentence per reason, and no reason borrowing another's.
 *
 * Several reasons share a card where the user's next move is the same — a permission and a
 * source failure are both "this file could not be opened" to somebody holding a phone — but
 * none of them borrows the *codec* card. That sharing is what produced a report saying a
 * perfectly ordinary MP4 was an unsupported format, and the diagnosis under the card keeps
 * the distinction the copy compresses.
 */
private fun failureCopy(reason: PlaybackError, catchUp: Boolean = false, kind: MediaKind = MediaKind.VOD): FailureCopy = when (reason) {
    PlaybackError.UNSUPPORTED_FORMAT ->
        FailureCopy(R.string.player_unsupported_title, R.string.player_unsupported_detail)
    // Named for what is on screen (owner, 2026-12-11): a film, a channel, an episode.
    PlaybackError.BEYOND_DEVICE -> when (kind) {
        MediaKind.LIVE -> FailureCopy(R.string.player_beyond_channel_title, R.string.player_beyond_channel_detail)
        MediaKind.SERIES_EPISODE -> FailureCopy(R.string.player_beyond_episode_title, R.string.player_beyond_episode_detail)
        MediaKind.VOD -> FailureCopy(R.string.player_beyond_title, R.string.player_beyond_detail)
    }
    PlaybackError.DRM ->
        FailureCopy(R.string.player_drm_title, R.string.player_drm_detail)
    PlaybackError.NETWORK ->
        FailureCopy(R.string.player_network_title, R.string.player_network_detail)
    // A programme of a channel's archive that the server does not know is not a link that moved: the provider lists the
    // programme and keeps no recording of it, and the card says that -- in Catch-up's own words, of the programme and not of
    // the channel, whose other programmes may play.
    PlaybackError.NOT_FOUND ->
        if (catchUp) {
            FailureCopy(R.string.player_archive_missing_title, R.string.player_archive_missing_detail)
        } else {
            FailureCopy(R.string.player_not_found_title, R.string.player_not_found_detail)
        }
    // The provider answered and cannot serve now: the link is right, and the move is to wait (owner, 2026-12-09).
    PlaybackError.PROVIDER_UNAVAILABLE ->
        FailureCopy(R.string.player_provider_busy_title, R.string.player_provider_busy_detail)
    // The provider turned this request down: the link is right, and the second engine asks differently (owner, 2026-12-11).
    PlaybackError.REFUSED ->
        FailureCopy(R.string.player_refused_title, R.string.player_refused_detail)
    PlaybackError.PERMISSION, PlaybackError.SOURCE ->
        FailureCopy(R.string.player_source_title, R.string.player_source_detail)
    PlaybackError.TIMEOUT ->
        FailureCopy(R.string.player_timeout_title, R.string.player_timeout_detail)
    PlaybackError.DECODER_INIT, PlaybackError.DECODING, PlaybackError.CONTAINER ->
        FailureCopy(R.string.player_decoder_title, R.string.player_decoder_detail)
    PlaybackError.UNKNOWN ->
        FailureCopy(R.string.player_error_title, R.string.player_error_detail)
}

@Composable
private fun CardButton(
    icon: ImageVector,
    text: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    mirrored: Boolean = false,
) {
    val colors = CastivioTheme.colors
    val target = Sizing.minTarget(CastivioTheme.device.isTv)
    Row(
        modifier
            .defaultMinSize(minWidth = target, minHeight = target)
            .clip(RoundedCornerShape(Radius.pill))
            .background(colors.glassFillStrong)
            .border(HAIRLINE, colors.glassBorder, RoundedCornerShape(Radius.pill))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg)
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.onBackground,
            modifier = Modifier.scale(scaleX = if (mirrored) -1f else 1f, scaleY = 1f).size(Sizing.iconMd),
        )
        Text(text, style = CastivioType.labelMedium, color = colors.onBackground, maxLines = 1)
    }
}

/**
 * Locked: the picture, and the one way out of it.
 *
 * Everything else is gone — not dimmed, not disabled, gone. A lock that leaves the controls
 * visible is a lock that gets pressed against.
 */
@Composable
internal fun BoxScope.LockPill(state: PlayerState, actions: PlayerActions, inset: Dp) {
    val colors = CastivioTheme.colors
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(inset)
            .defaultMinSize(minHeight = Sizing.minTarget(CastivioTheme.device.isTv))
            .clip(RoundedCornerShape(Radius.pill))
            .background(colors.chromePlate)
            .border(HAIRLINE, colors.chromePlateEdge, RoundedCornerShape(Radius.pill))
            .clickable(role = Role.Button) { actions.onLock(false) }
            .padding(horizontal = Spacing.lg)
            .testTag(PlayerTags.LOCK_PILL),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            CastivioIcons.Lock,
            contentDescription = null,
            tint = colors.onBackground,
            modifier = Modifier.size(Sizing.iconMd),
        )
        Text(
            stringResource(R.string.player_locked),
            style = CastivioType.labelMedium,
            color = colors.onBackground,
            maxLines = 1,
        )
    }
}

/**
 * Statistics, as a panel and not a sheet.
 *
 * It is read *while* watching, and a sheet would cover the picture it is describing. It
 * sits at the end edge — which mirrors, so in Arabic it is on the left and the title stays
 * readable, and in English it is on the right for the same reason. That correction came out
 * of the drawing: at the start edge it covered the title in RTL.
 *
 * ## The rule this panel is the test of
 *
 * Nothing here is computed until it is composed. The view model starts a one-second sampler
 * when this opens and cancels it when it closes, and [PlaybackEngine.sample] reads what the
 * engine already holds: its few counters (frames dropped, stops to load more, the network
 * meter's estimate), the decoder's own sums, and -- for a stream that does not declare its
 * frame rate or bitrate -- a measurement from two of those readings.
 */
@Composable
internal fun BoxScope.StatisticsPanel(state: PlayerState, actions: PlayerActions, inset: Dp) {
    val colors = CastivioTheme.colors
    val sample = state.sample
    val unknown = stringResource(R.string.stat_unknown)
    val context = LocalContext.current

    // Every row as words first, so the panel and the report it sends say the same thing.
    val picture = listOf(
        stringResource(R.string.stat_resolution) to (sample?.let { s ->
            if (s.width != null && s.height != null) "${s.width}×${s.height}" else null
        } ?: unknown),
        stringResource(R.string.stat_frame_rate) to (sample?.frameRate?.let { "%.0f f/s".format(it) } ?: unknown),
        stringResource(R.string.stat_scan_type) to stringResource(
            when (sample?.interlaced) {
                true -> R.string.stat_scan_interlaced
                false -> R.string.stat_scan_progressive
                null -> R.string.stat_unknown
            },
        ),
        stringResource(R.string.stat_codec) to listOfNotNull(sample?.videoCodec, sample?.audioCodec)
            .map { it.substringAfterLast('/').uppercase() }
            .joinToString(" · ")
            .ifEmpty { unknown },
        stringResource(R.string.stat_audio) to (audioLine(sample?.audioChannels, sample?.audioSampleRate) ?: unknown),
        stringResource(R.string.stat_decoder) to (sample?.decoderName ?: unknown),
        stringResource(R.string.stat_screen) to (screenLine(sample?.frameRate) ?: unknown),
        stringResource(R.string.stat_tunneling) to stringResource(
            when (sample?.tunneling) {
                null -> R.string.stat_tunnel_off
                true -> R.string.stat_tunnel_on
                false -> R.string.stat_tunnel_unsupported
            },
        ),
        stringResource(R.string.player_picture) to stringResource(
            when (sample?.sharpening) {
                null -> R.string.stat_tunnel_off
                true -> R.string.stat_tunnel_on
                false -> R.string.stat_tunnel_unsupported
            },
        ),
        stringResource(R.string.stat_dropped) to (sample?.droppedFrames?.toString() ?: unknown),
        stringResource(R.string.stat_frame_timing) to (sample?.frameMarginUs?.let { us ->
            val ms = (abs(us) / 1_000).toInt()
            if (us >= 0) stringResource(R.string.stat_frame_early, ms) else stringResource(R.string.stat_frame_late, ms)
        } ?: unknown),
    )
    val network = listOf(
        stringResource(R.string.stat_bitrate) to (sample?.bitrateBps?.let { "%.1f Mb/s".format(it / 1_000_000f) } ?: unknown),
        stringResource(R.string.stat_network_speed) to (sample?.networkBps?.let { net ->
            val speed = "%.1f Mb/s".format(net / 1_000_000f)
            val stream = sample.bitrateBps?.takeIf { it > 0 }
            if (stream == null) speed else "$speed · ×%.1f".format(net.toFloat() / stream)
        } ?: unknown),
        stringResource(R.string.stat_buffer) to (sample?.takeIf { it.bufferKnown }?.let { "%.1f s".format(it.bufferedMs / 1000f) } ?: unknown),
        stringResource(R.string.stat_latency) to (sample?.liveLatencyMs?.let { "%.1f s".format(it / 1000f) } ?: unknown),
        stringResource(R.string.stat_stalls) to (sample?.let { "${it.stalls} · %.1f s".format(it.stalledMs / 1000f) } ?: unknown),
        stringResource(R.string.stat_reconnects) to (sample?.reconnects?.toString() ?: unknown),
        stringResource(R.string.stat_startup) to (sample?.startupMs?.let { "%.1f s".format(it / 1000f) } ?: unknown),
        stringResource(R.string.stat_engine) to if (state.engine == EngineId.BACKUP) {
            stringResource(R.string.player_engine_backup)
        } else {
            stringResource(R.string.stat_engine_main)
        },
        // The two rows that make a jump control diagnosable from a photograph.
        //
        // It can do nothing for three unrelated reasons and they look identical on a device: the press never reaching
        // the state holder, the source refusing to be sought, or the engine taking a position and staying where it was.
        // The count is taken before every check, so a zero here after pressing the control rules out the last two
        // outright -- which is the difference between reading the code and guessing at it.
        stringResource(R.string.stat_seek) to stringResource(
            if (state.seekable) R.string.stat_seek_allowed else R.string.stat_seek_refused,
        ),
        stringResource(R.string.stat_seek_asked) to (state.lastSeekMs
            ?.let { "${state.seekRequests} · %.1f s".format(it / 1000f) }
            ?: state.seekRequests.toString()),
    )
    val warnings = remember(sample) { statWarnings(sample) }
    val warningWords = warnings.map { warningWords(it) }
    val heading = stringResource(R.string.player_statistics)
    val pictureTitle = stringResource(R.string.stat_picture)
    val networkTitle = stringResource(R.string.stat_network)
    val chooser = stringResource(R.string.stat_share)

    Column(
        Modifier
            .align(Alignment.TopEnd)
            .padding(inset)
            .fillMaxWidth(STATS_WIDTH)
            .clip(RoundedCornerShape(Radius.lg))
            .background(colors.chromePlate)
            .border(HAIRLINE, colors.chromePlateEdge, RoundedCornerShape(Radius.lg))
            .verticalScroll(rememberScrollState())
            .padding(Spacing.md)
            .testTag(PlayerTags.STATISTICS),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                CastivioIcons.Quality,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(Sizing.iconSm),
            )
            Text(
                heading,
                style = CastivioType.labelMedium,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            // The panel as words, to send instead of a photograph (owner, 2026-12-01).
            ShareReportButton(chooser) {
                context.shareText(
                    statReport(
                        heading = heading,
                        channel = state.request.title,
                        warnings = warningWords.map { it.first },
                        sections = listOf(pictureTitle to picture, networkTitle to network),
                    ),
                    chooser,
                )
            }
            Icon(
                CastivioIcons.Close,
                contentDescription = stringResource(R.string.player_close),
                tint = colors.onBackgroundVariant,
                modifier = Modifier
                    .size(Sizing.iconMd)
                    .clickable(role = Role.Button) { actions.onStatistics(false) },
            )
        }

        // The weak points first, in words, two to a line (owner, 2026-12-01, design/mockups/player-stats-panel-ar.png).
        for (pair in warningWords.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                for ((title, detail) in pair) StatWarningCard(title, detail, Modifier.weight(1f))
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // Two columns: what is drawn, and how it arrives.
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                StatHeading(pictureTitle)
                for ((label, value) in picture) StatRow(label, value)
            }
            Box(Modifier.width(HAIRLINE).fillMaxHeight().background(colors.glassBorder))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                StatHeading(networkTitle)
                for ((label, value) in network) StatRow(label, value)
            }
        }
    }
}

/** "Share the report": a pill a remote can reach and a thumb can press. */
@Composable
private fun ShareReportButton(label: String, onClick: () -> Unit) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .clip(shape)
            .background(colors.primary.copy(alpha = if (focused) SHARE_FOCUSED else SHARE_WASH))
            .border(HAIRLINE, if (focused) colors.focusRing else colors.primary.copy(alpha = SHARE_EDGE), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(CastivioIcons.Share, contentDescription = null, tint = colors.onBackground, modifier = Modifier.size(Sizing.iconSm))
        Text(label, style = CastivioType.labelSmall, color = colors.onBackground, maxLines = 1)
    }
}

/**
 * Hands [text] to whatever the viewer picks. Wrapped, as the player's other share is: a device with nothing to receive it
 * throws, and the right outcome is a button that did nothing this once.
 */
private fun android.content.Context.shareText(text: String, chooserTitle: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
    }
    runCatching { startActivity(android.content.Intent.createChooser(intent, chooserTitle)) }
}

private const val SHARE_WASH = 0.22f
private const val SHARE_FOCUSED = 0.45f
private const val SHARE_EDGE = 0.6f

/**
 * The screen's refresh now, and whether it shows the channel's frames evenly: the proof, on a television, that matching
 * the frame rate took. Read from the window's display as the panel draws, which it does every second.
 */
@Composable
private fun screenLine(frameRate: Float?): String? {
    val hz = LocalView.current.display?.refreshRate?.takeIf { it > 0f } ?: return null
    val shown = "%.0f Hz".format(hz)
    val rate = frameRate?.let { RefreshMatch.standardRate(it) } ?: return shown
    val even = stringResource(if (RefreshMatch.even(hz, rate)) R.string.stat_screen_matched else R.string.stat_screen_unmatched)
    return "$shown · $even"
}

@Composable
private fun StatHeading(label: String) {
    Text(label, style = CastivioType.labelSmall, color = CastivioTheme.colors.primary, maxLines = 1)
}

/** A warning in words: what it is, and what can be done about it. */
@Composable
private fun warningWords(warning: StatWarning): Pair<String, String> = when (warning) {
    is StatWarning.Low -> stringResource(R.string.stat_warn_low, warning.height) to stringResource(R.string.stat_warn_low_detail)
    StatWarning.Interlaced -> stringResource(R.string.stat_warn_interlaced) to stringResource(R.string.stat_warn_interlaced_detail)
    is StatWarning.Dropped ->
        stringResource(R.string.stat_warn_dropped, warning.frames) to stringResource(R.string.stat_warn_dropped_detail)
    is StatWarning.Stalled ->
        stringResource(R.string.stat_warn_stalled, warning.times) to stringResource(R.string.stat_warn_stalled_detail)
    StatWarning.Starved -> stringResource(R.string.stat_warn_starved) to stringResource(R.string.stat_warn_starved_detail)
}

/** One weak point, in the amber of a caution. */
@Composable
private fun StatWarningCard(title: String, detail: String, modifier: Modifier = Modifier) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.sm)
    Row(
        modifier
            .padding(bottom = Spacing.xxs)
            .clip(shape)
            .background(colors.hueAmber.copy(alpha = WARNING_WASH))
            .border(HAIRLINE, colors.hueAmber.copy(alpha = WARNING_EDGE), shape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Spacing.sm).clip(CircleShape).background(colors.hueAmber))
        Column(Modifier.weight(1f)) {
            Text(title, style = CastivioType.labelMedium, color = colors.onBackground)
            Text(detail, style = CastivioType.bodySmall, color = colors.onBackgroundVariant)
        }
    }
}

/** The amber's wash behind a warning, and its edge. */
private const val WARNING_WASH = 0.13f
private const val WARNING_EDGE = 0.55f

@Composable
private fun StatRow(label: String, value: String) {
    val colors = CastivioTheme.colors
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            label,
            style = CastivioType.bodySmall,
            color = colors.onBackgroundVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Text(value, style = CastivioType.labelSmall, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The panels that slide in from the end edge.
 *
 * A panel rather than a dialog in the middle, because the film keeps playing and the thumb
 * that opened it is already on that side.
 *
 * ## What is in them, and when it was found out
 *
 * The track lists are whatever the container has already declared — read from the engine's
 * `tracks` flow, which is filled by the player's own `onTracksChanged`. Nothing here asks
 * for tracks, and nothing asked for them before the first frame. A stream with one audio
 * track and no subtitles shows a sentence saying so, which is the honest answer and not an
 * empty list.
 */
@Composable
internal fun BoxScope.PlayerSheet(sheet: Sheet, state: PlayerState, actions: PlayerActions) {
    val colors = CastivioTheme.colors
    val m = LocalPlayerMetrics.current
    val shape = RoundedCornerShape(Radius.lg)
    val rows = sheetRows(sheet, state)
    // The row in force takes the remote, as on the shape's panel; with none in force, the first that can be pressed.
    val focusAt = rows.indexOfFirst { it.selected && !it.heading }.takeIf { it >= 0 } ?: rows.indexOfFirst { !it.heading }
    val first = remember(sheet) { FocusRequester() }
    LaunchedEffect(sheet) { if (focusAt >= 0) runCatching { first.requestFocus() } }

    // The panel of the shape of the picture, for every sheet (owner, 2026-12-08, `design/mockups/player-panels-all-ar.png`):
    // under the top plate at the end edge, a back control rather than a cross, the row in force in the brand's ramp.
    Column(
        Modifier
            .align(Alignment.TopEnd)
            .padding(panelPlace())
            .width(m.popover)
            .clip(shape)
            .background(colors.chromePlate)
            .border(HAIRLINE, colors.chromePlateEdge, shape)
            .keepsFocus()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.sm)
            .testTag(PlayerTags.SHEET),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        PanelHead(stringResource(sheetTitle(sheet)), actions, back = sheet.backTo)

        if (sheet == Sheet.SubtitleSearch) {
            SubtitleQueryField(state.subtitleSearch, actions, 0.dp)
        }

        if (rows.isEmpty()) {
            Text(
                text = stringResource(R.string.player_no_tracks),
                style = CastivioType.bodySmall,
                color = colors.onBackgroundVariant,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
            )
        } else {
            rows.forEachIndexed { index, row ->
                SheetOption(
                    row,
                    if (index == focusAt) Modifier.focusRequester(first) else Modifier,
                ) { row.onPick(actions) }
            }
        }

        // Under the sound's tracks, the sound's delay (owner, 2026-12-08, `design/mockups/audio-sync-ar.png`).
        if (sheet == Sheet.Audio) {
            AudioSyncBlock(state, actions, Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm))
        }
    }
}

/** Where the back control of a sheet goes: the sheet that opened it, or nowhere for those the top plate opens. */
private val Sheet.backTo: Sheet?
    get() = when (this) {
        Sheet.Quality -> Sheet.Settings
        Sheet.SubtitleLook, Sheet.SubtitleSearch -> Sheet.Subtitles
        else -> null
    }

/**
 * What is being searched for, and the key that searches for it.
 *
 * ## Why there is a box here at all
 *
 * Because the guess is a guess. The name is derived from the title the player was opened
 * with, and that title is whatever a provider's playlist happened to say — a release name, a
 * transliteration, an Arabic title for a film catalogued in English. When the guess is
 * right, which is most of the time, the box is a label that happens to be editable and the
 * results are already on screen underneath it. When it is wrong, this is the difference
 * between a feature that works and a feature that does not, and no amount of parsing
 * replaces being able to type the name.
 *
 * The keyboard's action key is Search rather than Done, so the run is one press from the
 * last letter, and it does not close the sheet: the results appear below the box the viewer
 * is still looking at, and a second attempt is an edit rather than a journey.
 */
@Composable
private fun SubtitleQueryField(search: SubtitleSearch, actions: PlayerActions, inset: Dp) {
    val colors = CastivioTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = inset)
            .padding(bottom = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Bottom,
    ) {
        CastivioTextField(
            value = search.query,
            onValueChange = actions.onSubtitleQuery,
            label = stringResource(R.string.player_subtitle_query),
            placeholder = stringResource(R.string.player_subtitle_query_hint),
            enabled = search.available,
            imeAction = ImeAction.Search,
            onImeAction = { if (search.askable) actions.onFindSubtitles(search.language) },
            modifier = Modifier
                .weight(1f)
                .testTag(PlayerTags.SUBTITLE_QUERY),
        )
        Icon(
            CastivioIcons.Search,
            contentDescription = stringResource(R.string.player_subtitle_search_action),
            tint = if (search.askable) colors.onBackground else colors.onBackgroundMuted,
            modifier = Modifier
                .size(Sizing.minTarget(CastivioTheme.device.isTv))
                .clip(RoundedCornerShape(Radius.md))
                .background(colors.glassFillStrong)
                .clickable(enabled = search.askable, role = Role.Button) {
                    actions.onFindSubtitles(search.language)
                }
                .padding(Spacing.md)
                .testTag(PlayerTags.SUBTITLE_SEARCH),
        )
    }
}

/**
 * One line of a sheet, drawn as a row of the shape's panel (owner, 2026-12-08, `design/mockups/player-panels-all-ar.png`):
 * a name, a figure at the end, the row in force in the brand's ramp with a tick, and a chevron on a row that opens another.
 */
@Composable
private fun SheetOption(row: SheetRow, modifier: Modifier, onClick: () -> Unit) {
    val colors = CastivioTheme.colors
    if (row.heading) {
        Text(
            text = row.name,
            style = CastivioType.overline,
            color = colors.onBackgroundVariant,
            modifier = Modifier.padding(start = Spacing.md, end = Spacing.md, top = Spacing.sm, bottom = Spacing.xxs),
        )
        return
    }
    val shape = RoundedCornerShape(Radius.md)
    val (focused, focusModifier) = rememberIsFocused()
    val lit = focused.value
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Sizing.minTarget(CastivioTheme.device.isTv))
            .clip(shape)
            .then(
                if (row.selected) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(colors.hueAzure.copy(alpha = ENGINE_LIT_ALPHA), colors.hueViolet.copy(alpha = ENGINE_LIT_ALPHA)),
                        ),
                    )
                } else {
                    Modifier
                },
            )
            .border(if (lit) ENGINE_RING else HAIRLINE, if (lit) colors.focusRing else colors.glassBorder, shape)
            .then(focusModifier)
            .semantics { selected = row.selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            row.name,
            style = CastivioType.bodyLarge,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        row.detail?.let {
            Text(
                it,
                style = CastivioType.bodySmall,
                color = if (row.selected) colors.onBackground else colors.onBackgroundVariant,
                maxLines = 1,
            )
        }
        when {
            row.selected -> Icon(
                CastivioIcons.Tick,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(Sizing.iconMd),
            )
            row.opens -> Icon(
                CastivioIcons.Chevron,
                contentDescription = null,
                tint = colors.onBackgroundVariant,
                modifier = Modifier.size(Sizing.iconSm),
            )
        }
    }
}

private data class SheetRow(
    val icon: ImageVector,
    val name: String,
    val detail: String? = null,
    val selected: Boolean = false,
    /**
     * A group's name rather than a choice in it.
     *
     * The look sheet asks four questions and each has its own answers, so the rows have to
     * be told apart by something more than spacing. A heading is drawn quieter, carries no
     * icon and takes no press — the last of those matters most, because a heading that
     * looked pressable in a list of pressable things is a control that does nothing.
     */
    val heading: Boolean = false,
    /** Mirrored in Arabic, for the two rows whose icon is a direction rather than a thing. */
    val mirror: Boolean = false,
    /** Opens another sheet rather than making a choice: drawn with a chevron. */
    val opens: Boolean = false,
    val onPick: (PlayerActions) -> Unit = {},
)

private fun sheetTitle(sheet: Sheet): Int = when (sheet) {
    Sheet.Subtitles -> R.string.player_sheet_subtitles
    Sheet.Audio -> R.string.player_sheet_audio
    Sheet.Settings -> R.string.player_sheet_settings
    Sheet.Picture -> R.string.player_picture
    Sheet.Engine -> R.string.stat_engine
    Sheet.Aspect -> R.string.player_aspect
    Sheet.Live -> R.string.player_near_live
    Sheet.More -> R.string.player_more
    Sheet.Playlist -> R.string.player_playlist
    Sheet.Quality -> R.string.player_sheet_quality
    Sheet.SubtitleLook -> R.string.player_subtitle_look
    Sheet.SubtitleSearch -> R.string.player_find_subtitles
}

/**
 * What a sheet lists, built from the stream rather than from a fixture.
 *
 * The quality sheet lists the video renditions the container declared — an HLS ladder has
 * several, a plain transport stream has one — plus "Automatic", which is what the selector
 * does when nothing is overridden. A player that invented 1080p/720p/480p rows regardless
 * of what the stream carries would offer three buttons where two do nothing.
 */
@Composable
private fun sheetRows(sheet: Sheet, state: PlayerState): List<SheetRow> = when (sheet) {
    Sheet.Subtitles -> buildList {
        add(
            SheetRow(
                icon = CastivioIcons.Subtitles,
                name = stringResource(R.string.player_subtitles_off),
                selected = state.subtitleTracks.none { it.selected },
            ),
        )
        state.subtitleTracks.forEach { track -> add(trackRow(CastivioIcons.Subtitles, track)) }

        // A downloaded subtitle is a row of its own, above the search that found it: it is
        // what is showing, and the way back to the film's own is to press it.
        state.downloadedSubtitle?.let { name ->
            add(
                SheetRow(
                    icon = CastivioIcons.Subtitles,
                    name = name,
                    detail = stringResource(R.string.player_subtitle_downloaded),
                    selected = true,
                    onPick = { it.onClearSubtitle() },
                ),
            )
        }

        // Only where it can work. An APK built without credentials says so on this row
        // rather than offering a control whose every press ends in a refusal.
        add(
            SheetRow(
                icon = CastivioIcons.Search,
                name = stringResource(R.string.player_find_subtitles),
                detail = if (state.subtitleSearch.available) null else {
                    stringResource(R.string.player_subtitles_not_set_up)
                },
                opens = state.subtitleSearch.available,
                onPick = { if (state.subtitleSearch.available) it.onSheet(Sheet.SubtitleSearch) },
            ),
        )

        // The sync, and only with something to sync. A film's own subtitles are timed by
        // the engine and neither engine can shift them after the fact, so a control offered
        // before there is a downloaded track would be a control that does nothing.
        if (state.downloadedSubtitle != null) {
            add(heading(R.string.player_subtitle_sync))
            // Stretched to the film's speed, where the subtitle was timed to a copy at another (owner, 2026-12-09,
            // design/mockups/subtitle-auto-sync-ar.png). Said, not offered: the half-second rows below stay the correction.
            state.subtitleSpeed?.let { speed ->
                add(
                    SheetRow(
                        icon = CastivioIcons.Speed,
                        name = stringResource(R.string.player_subtitle_speed),
                        detail = stringResource(R.string.player_subtitle_speed_fixed, speed.subtitleRate, speed.filmRate),
                    ),
                )
            }
            add(
                SheetRow(
                    icon = CastivioIcons.Replay10,
                    name = stringResource(R.string.player_subtitle_earlier),
                    detail = shift(state.subtitleOffsetMs),
                    mirror = true,
                    onPick = { it.onNudgeSubtitles(-PlayerViewModel.SUBTITLE_STEP_MS) },
                ),
            )
            add(
                SheetRow(
                    icon = CastivioIcons.Forward10,
                    name = stringResource(R.string.player_subtitle_later),
                    mirror = true,
                    onPick = { it.onNudgeSubtitles(PlayerViewModel.SUBTITLE_STEP_MS) },
                ),
            )
        }

        // Last, because it is the one row that is not about which subtitle. Choosing what
        // to read comes before choosing how it looks.
        add(
            SheetRow(
                icon = CastivioIcons.Quality,
                name = stringResource(R.string.player_subtitle_look),
                opens = true,
                onPick = { it.onSheet(Sheet.SubtitleLook) },
            ),
        )
    }

    /**
     * The search: the name in the box above, four languages, then what they found.
     *
     * One sheet rather than two screens, because a viewer whose first language returns
     * nothing wants to try another without going back anywhere. The languages stay at the
     * top and the results replace themselves underneath.
     *
     * Pressing a language searches with it rather than only selecting it, which is why there
     * is no fifth button between the two: choosing Arabic and then having to confirm Arabic
     * is a step that exists to serve the state machine and not the viewer.
     */
    Sheet.SubtitleSearch -> buildList {
        val search = state.subtitleSearch
        add(heading(R.string.player_subtitle_language))
        SubtitleLanguage.entries.forEach { language ->
            add(
                SheetRow(
                    icon = CastivioIcons.Subtitles,
                    name = stringResource(language.label()),
                    selected = search.language == language,
                    onPick = { if (search.askable) it.onFindSubtitles(language) },
                ),
            )
        }

        when (val stage = search.hunt) {
            // Reached only when there is nothing to search with — the sheet runs the search
            // itself on the way in — so the sentence is about the box and not the languages.
            SubtitleHunt.Idle -> add(note(R.string.player_subtitle_needs_a_name))

            SubtitleHunt.Searching -> add(note(R.string.player_subtitle_searching))

            is SubtitleHunt.Fetching -> add(note(R.string.player_subtitle_fetching))

            is SubtitleHunt.Failed -> {
                add(note(stage.reason.label()))
                // A development build's line under it: which step refused, and how.
                stage.detail?.let { add(SheetRow(icon = CastivioIcons.Subtitles, name = ltrToken(it), heading = true)) }
            }

            is SubtitleHunt.Offers -> {
                add(heading(R.string.player_subtitle_results))
                // What is left of the day, from the stored count, whenever any of it has
                // been used. Shown because the alternative was what this replaced: a
                // sentence about the allowance that no number on the screen could contradict.
                when {
                    search.spent -> add(note(R.string.player_subtitle_spent))
                    search.spentToday > 0 -> add(
                        note(R.string.player_subtitle_downloads_today, search.spentToday, search.dailyLimit),
                    )
                }
                if (stage.offers.isEmpty()) {
                    // Empty because nothing matched what is playing — results for other
                    // programmes were removed before this list was built, and saying so
                    // plainly is the answer. A row for another series would be worse than
                    // this sentence: it costs a download from a daily allowance to discover.
                    add(note(R.string.player_subtitle_none))
                } else {
                    stage.offers.take(MOST_RESULTS).forEach { offer -> add(offerRow(offer)) }
                }
            }
        }
    }

    // Four questions, each with its answers on one line. A viewer adjusting captions is
    // asking "can I read that from here", and four steps they can try in a second answer it
    // better than a slider they have to nudge while a film plays.
    Sheet.SubtitleLook -> buildList {
        val look = state.subtitleStyle
        add(heading(R.string.player_subtitle_size))
        SubtitleSize.entries.forEach { size ->
            add(
                SheetRow(
                    icon = CastivioIcons.Subtitles,
                    name = stringResource(size.label()),
                    selected = look.size == size,
                    onPick = { it.onSubtitleStyle(look.copy(size = size)) },
                ),
            )
        }
        add(heading(R.string.player_subtitle_colour))
        SubtitleInk.entries.forEach { ink ->
            add(
                SheetRow(
                    icon = CastivioIcons.Subtitles,
                    name = stringResource(ink.label()),
                    selected = look.ink == ink,
                    onPick = { it.onSubtitleStyle(look.copy(ink = ink)) },
                ),
            )
        }
        add(heading(R.string.player_subtitle_backdrop))
        SubtitleBackdrop.entries.forEach { backdrop ->
            add(
                SheetRow(
                    icon = CastivioIcons.Subtitles,
                    name = stringResource(backdrop.label()),
                    selected = look.backdrop == backdrop,
                    onPick = { it.onSubtitleStyle(look.copy(backdrop = backdrop)) },
                ),
            )
        }
        add(heading(R.string.player_subtitle_place))
        SubtitlePlace.entries.forEach { place ->
            add(
                SheetRow(
                    icon = CastivioIcons.Subtitles,
                    name = stringResource(place.label()),
                    selected = look.place == place,
                    onPick = { it.onSubtitleStyle(look.copy(place = place)) },
                ),
            )
        }
    }

    Sheet.Audio -> state.audioTracks.map { track ->
        trackRow(CastivioIcons.AudioTrack, track)
    }

    Sheet.Quality -> buildList {
        add(
            SheetRow(
                icon = CastivioIcons.Quality,
                name = stringResource(R.string.player_quality_auto),
                selected = state.videoTracks.none { it.selected },
            ),
        )
        state.videoTracks.forEach { track -> add(trackRow(CastivioIcons.Quality, track)) }
    }

    // The settings are the popover that hangs from the gear -- see `SettingsPopover` -- and are never
    // listed as a sheet. The value is here because `Sheet` is one enum and a `when` over it is exhaustive.
    Sheet.Settings -> emptyList()

    // The Picture panel is its own -- see `PicturePanel` -- with levels, not choices.
    Sheet.Picture -> emptyList()

    // The engine, the shape and the Live row are chosen on their own panels -- see `ChoicePanel` -- in the settings' place.
    Sheet.Engine -> emptyList()
    Sheet.Aspect -> emptyList()
    Sheet.Live -> emptyList()

    // The list of channels is the shell's to fill -- see `ChannelListContent` -- and is a panel of its own.
    Sheet.Playlist -> emptyList()

    // What the three dots hold, and what the settings used to end with: the two things that are about the
    // player rather than about the film. No picture in picture: the row asked the system for a window the
    // activity never declared it could have, the system refused, and the refusal was swallowed -- a row that
    // did nothing on every device.
    Sheet.More -> buildList {
        add(
            SheetRow(
                icon = CastivioIcons.Quality,
                name = stringResource(R.string.player_statistics),
                onPick = {
                    it.onSheet(null)
                    it.onStatistics(true)
                },
            ),
        )
        add(
            SheetRow(
                icon = CastivioIcons.Share,
                name = stringResource(R.string.player_share),
                onPick = {
                    it.onSheet(null)
                    it.onShare()
                },
            ),
        )
    }
}

/**
 * A line of a sheet that names a group rather than offering a choice.
 *
 * [SheetRow.onPick] is left at its default, which does nothing, so a heading pressed by
 * accident is a press that changed nothing rather than one that changed something the
 * viewer cannot see.
 */
/**
 * One result.
 *
 * Three facts and no more: what it is called, whether it was matched against this exact
 * file, and how many people have used it. The API returns thirty fields per result and a
 * row showing thirty fields is a row nobody reads.
 */
@Composable
private fun offerRow(offer: com.castivio.data.subtitles.SubtitleOffer): SheetRow = SheetRow(
    icon = CastivioIcons.Subtitles,
    name = offer.name,
    detail = if (offer.matchesThisFile) {
        stringResource(R.string.player_subtitle_exact)
    } else {
        stringResource(R.string.player_subtitle_downloads, offer.downloads)
    },
    onPick = { it.onUseSubtitle(offer) },
)

/** A sentence rather than a choice: "searching", "nothing found", why it could not be done. */
@Composable
private fun note(label: Int): SheetRow = SheetRow(
    icon = CastivioIcons.Subtitles,
    name = stringResource(label),
    heading = true,
)

/**
 * The same, for the one sentence that has numbers in it.
 *
 * Two fixed parameters rather than a `vararg`, which would have made `note(id)` ambiguous
 * between the two of these and stopped the file compiling.
 */
@Composable
private fun note(label: Int, of: Int, outOf: Int): SheetRow = SheetRow(
    icon = CastivioIcons.Subtitles,
    name = stringResource(label, of, outOf),
    heading = true,
)

/** The current shift, as a signed figure a viewer can read while pressing the buttons. */
@Composable
private fun shift(offsetMs: Long): String? = when {
    offsetMs == 0L -> null
    else -> stringResource(R.string.player_subtitle_shift, offsetMs / 1000f)
}

private fun SubtitleLanguage.label(): Int = when (this) {
    SubtitleLanguage.Arabic -> R.string.player_subtitle_arabic
    SubtitleLanguage.English -> R.string.player_subtitle_english
    SubtitleLanguage.French -> R.string.player_subtitle_french
    SubtitleLanguage.Any -> R.string.player_subtitle_any_language
}

/**
 * Why a search or a download could not be done, as a sentence.
 *
 * Every one of these is a different thing for the viewer to do — check the setup, check the
 * connection, check the account, wait until tomorrow — which is the whole reason the client
 * distinguishes them rather than reporting one error.
 */
private fun com.castivio.data.subtitles.SubtitleFailure.label(): Int = when (this) {
    com.castivio.data.subtitles.SubtitleFailure.NOT_CONFIGURED -> R.string.player_subtitles_not_set_up
    com.castivio.data.subtitles.SubtitleFailure.NETWORK -> R.string.player_subtitle_no_network
    com.castivio.data.subtitles.SubtitleFailure.REFUSED -> R.string.player_subtitle_refused
    com.castivio.data.subtitles.SubtitleFailure.OUT_OF_DOWNLOADS -> R.string.player_subtitle_spent
    // Its own sentence, and the reason this enum grew a value. A throttle used to be
    // reported as a spent daily allowance — "try again tomorrow" for something that clears
    // in seconds, said to people who had downloaded nothing.
    com.castivio.data.subtitles.SubtitleFailure.RATE_LIMITED -> R.string.player_subtitle_busy
    com.castivio.data.subtitles.SubtitleFailure.UNREADABLE -> R.string.player_subtitle_unreadable
}

/** More than this in one sheet is a list to scroll rather than a choice to make. */
private const val MOST_RESULTS = 20

@Composable
private fun heading(label: Int): SheetRow = SheetRow(
    icon = CastivioIcons.Quality,
    name = stringResource(label),
    heading = true,
)

private fun SubtitleSize.label(): Int = when (this) {
    SubtitleSize.Small -> R.string.player_subtitle_size_small
    SubtitleSize.Medium -> R.string.player_subtitle_size_medium
    SubtitleSize.Large -> R.string.player_subtitle_size_large
    SubtitleSize.Huge -> R.string.player_subtitle_size_huge
}

private fun SubtitleInk.label(): Int = when (this) {
    SubtitleInk.White -> R.string.player_subtitle_white
    SubtitleInk.Amber -> R.string.player_subtitle_amber
}

private fun SubtitleBackdrop.label(): Int = when (this) {
    SubtitleBackdrop.None -> R.string.player_subtitle_backdrop_none
    SubtitleBackdrop.Shadow -> R.string.player_subtitle_backdrop_shadow
    SubtitleBackdrop.Soft -> R.string.player_subtitle_backdrop_soft
    SubtitleBackdrop.Solid -> R.string.player_subtitle_backdrop_solid
}

private fun SubtitlePlace.label(): Int = when (this) {
    SubtitlePlace.Bottom -> R.string.player_subtitle_place_bottom
    SubtitlePlace.Raised -> R.string.player_subtitle_place_raised
    SubtitlePlace.Top -> R.string.player_subtitle_place_top
}

private fun trackRow(icon: ImageVector, track: Track): SheetRow = SheetRow(
    icon = icon,
    name = track.label,
    detail = track.channels?.let { "$it ch" },
    selected = track.selected,
    onPick = { it.onSelectTrack(track) },
)

/**
 * The speeds, cycled rather than listed.
 *
 * A row that steps through the five useful values is one target; a sub-sheet of five rows
 * is six. On a remote the cycle is the faster of the two by a wide margin, and the label
 * says where you are.
 */
internal fun nextSpeed(current: Float): Float {
    val ladder = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    val index = ladder.indexOfFirst { it > current - SPEED_EPSILON && it < current + SPEED_EPSILON }
    return ladder[(index + 1).mod(ladder.size)]
}

private const val SPEED_EPSILON = 0.01f

private const val CARD_WIDTH = 0.62f
private const val STATS_WIDTH = 0.74f

/**
 * The four fits offered, in the order the row steps through them.
 *
 * [AspectMode.ZOOM] is absent on purpose: cropping needs the surface drawn larger than the
 * frame and clipped, and a `SurfaceView` is composited by the system rather than drawn by
 * Compose, so the clip would not reliably hold. Four modes that work beat five that
 * mostly do.
 */
internal val ASPECT_CYCLE = listOf(
    AspectMode.FIT,
    AspectMode.RATIO_16_9,
    AspectMode.RATIO_4_3,
    AspectMode.FILL,
)

internal fun nextAspect(current: AspectMode): AspectMode {
    val at = ASPECT_CYCLE.indexOf(current)
    return ASPECT_CYCLE[(at + 1) % ASPECT_CYCLE.size]
}

@Composable
internal fun aspectLabel(mode: AspectMode): String = stringResource(
    when (mode) {
        AspectMode.FIT -> R.string.player_aspect_fit
        AspectMode.FILL -> R.string.player_aspect_fill
        AspectMode.RATIO_16_9 -> R.string.player_aspect_16_9
        AspectMode.RATIO_4_3 -> R.string.player_aspect_4_3
        AspectMode.ZOOM -> R.string.player_aspect_zoom
    },
)

/**
 * The card a stopped stream shows, for [reason], alone on the page's ground: a development build's preview of it from
 * Settings (owner, 2026-12-08), so it can be seen without a stream failing. Both its buttons close it.
 */
@Composable
fun PlayerFailurePreview(reason: PlaybackError, canTryBackup: Boolean, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(CastivioTheme.colors.backdrop)) {
        FailureCard(Picture.Failed(reason, canTryBackup), null, PlayerActions(onRetry = onClose, onTryBackup = onClose))
    }
}
