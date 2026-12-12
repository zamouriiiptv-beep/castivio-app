package com.castivio.feature.activation

import kotlin.math.roundToInt
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import com.castivio.core.design.components.ltrIsolate
import com.castivio.core.common.format.CastivioDates
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.castivio.core.common.config.ActivationDestination
import com.castivio.core.design.components.CastivioClock
import com.castivio.core.design.components.CastivioFittedText
import com.castivio.core.design.components.CastivioHeaderAction
import com.castivio.core.design.components.CastivioHeaderRule
import com.castivio.core.design.components.CastivioLockup
import com.castivio.core.design.components.CopyButton
import com.castivio.core.design.components.QrPlate
import com.castivio.core.design.components.castivioFocusScale
import com.castivio.core.design.components.emphasiseNumber
import com.castivio.core.design.theme.castivioHomeHeaderInset
import com.castivio.core.design.theme.CastivioMetrics
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.core.design.theme.CastivioType
import com.castivio.core.design.theme.Motion
import com.castivio.core.design.theme.castivioMetrics
import com.castivio.core.design.theme.castivioStage
import com.castivio.domain.identity.IdentityProvenance

/**
 * Every number on the first screen, for one frame.
 *
 * ## One unit, from the drawing
 *
 * The approved drawing is `design/mockups/add-playlist-qr-panel-ar.png`, 2340×1080 pixels
 * — a landscape phone — and the screen is that drawing (owner, 2026-12-08). Every size
 * below is the drawing's own pixel count times [unit], one drawing pixel in dp on this
 * frame: by the height (1080 pixels), unless the row (the QR's panel, the gap and the
 * right-hand side, [ROW_WIDTH] pixels) or what is under the header ([CONTENT] pixels) is
 * the tighter fit. The header is Home's band at Home's numbers, so the two screens wear
 * one header — the licence screen's arrangement.
 */
internal data class Metrics(
    val frame: CastivioMetrics,
    val unit: Dp,
    /** The header's own height: the frame's, never under the touch target. */
    val header: Dp,
    val headerBand: Dp,
    val titleSize: Dp,
    val titleIcon: Dp,

    val cardsTop: Dp,
    val cardHeight: Dp,
    val cardGap: Dp,
    val radius: Dp,

    /* the QR's panel, left */
    val sendPadV: Dp,
    val sendPadH: Dp,
    val sendTitleSize: Dp,
    val sendIcon: Dp,
    val plateTop: Dp,
    val plate: Dp,
    val urlTop: Dp,
    val urlSize: Dp,
    val howTop: Dp,
    val howPad: Dp,
    val howSize: Dp,
    val stepSize: Dp,
    val stepGap: Dp,
    val stepBadge: Dp,
    val stepNumber: Dp,

    /* the identifiers, right, top */
    val idsHeight: Dp,
    /** One identifier's line: the copy button's height, or on a television the value's. */
    val idRow: Dp,
    val idRowGap: Dp,
    val idIcon: Dp,
    val idLabelSize: Dp,
    val idValueSize: Dp,
    val copy: Dp,
    /**
     * Whether the two copy buttons are drawn: on a phone and a tablet, where a provider
     * is a message away, and not on a television, which has nothing to paste into
     * (owner, 2026-12-08).
     */
    val copyShown: Boolean,

    /* the licence's chip, on the identifiers' line */
    val trialHeight: Dp,
    val trialSize: Dp,
    /** How much larger the licence badge is drawn: read from across a room on a television. */
    val trialScale: Float,

    /**
     * The welcome under the identifiers (owner, 2026-12-10, `design/mockups/setup-welcome-tv-ar.png`): on a television,
     * where the column has room to spare at its foot, and only where it fits there. Nothing on a phone or a tablet.
     */
    val welcomeShown: Boolean,
    val welcomeTop: Dp,
    val welcomeSize: Dp,
    val welcomePad: Dp,

    /* adding here, right, below */
    val headingTop: Dp,
    val headingInset: Dp,
    val headingSize: Dp,
    val headingIcon: Dp,
    val subTop: Dp,
    val subSize: Dp,
    val kindsTop: Dp,
    val kindHeight: Dp,
    val kindGap: Dp,
    val kindDisc: Dp,
    val kindIcon: Dp,
    val kindNameSize: Dp,
    val kindSubSize: Dp,
    val kindPad: Dp,
    val siteTop: Dp,
    val siteSize: Dp,

    /* the line at the foot */
    val noteTop: Dp,
    val noteSize: Dp,
) {
    val target: Dp get() = frame.touchTarget
}

internal fun metricsFor(tv: Boolean, width: Dp, height: Dp): Metrics {
    val frame = castivioMetrics(width, height, tv)
    val header = maxOf(frame.header, frame.touchTarget)
    val headerBand = header + frame.stageTop
    val below = height - headerBand - frame.stageBottom
    val unit = minOf(height / DRAWING_HEIGHT, (width - frame.edge * 2) / ROW_WIDTH, below / CONTENT)
    fun px(drawing: Float): Dp = unit * drawing
    val copy = maxOf(px(66f), frame.touchTarget)
    val idRow = if (tv) line(px(56f)) else copy
    val badge = if (tv) TV_BADGE else PHONE_BADGE
    val metrics = Metrics(
        frame = frame,
        unit = unit,
        header = header,
        headerBand = headerBand,
        titleSize = px(54f),
        titleIcon = px(56f),
        cardsTop = px(CARDS_TOP),
        cardHeight = px(CARD_HEIGHT),
        cardGap = px(CARD_GAP),
        radius = px(30f),
        sendPadV = px(24f),
        sendPadH = px(30f),
        sendTitleSize = px(40f),
        sendIcon = px(46f),
        plateTop = px(12f),
        plate = px(PLATE),
        urlTop = px(10f),
        urlSize = px(28f),
        howTop = px(14f),
        howPad = px(12f),
        howSize = px(31f),
        stepSize = px(27f),
        stepGap = px(8f),
        stepBadge = px(40f),
        stepNumber = px(23f),
        idsHeight = maxOf(px(232f), idRow * 2 + px(14f)),
        idRow = idRow,
        idRowGap = px(14f),
        idIcon = px(44f),
        idLabelSize = px(40f),
        idValueSize = px(56f),
        copy = copy,
        copyShown = !tv,
        trialHeight = px(56f) * badge,
        trialSize = px(26f) * badge,
        trialScale = badge,
        welcomeShown = false,
        welcomeTop = px(WELCOME_TOP),
        welcomeSize = px(WELCOME_SIZE),
        welcomePad = px(WELCOME_PAD),
        headingTop = px(36f),
        headingInset = px(150f),
        headingSize = px(52f),
        headingIcon = px(56f),
        // More air under the heading on a television, where the column had room to spare at its foot (owner, 2026-12-10).
        subTop = px(if (tv) 30f else 8f),
        subSize = px(32f),
        kindsTop = px(44f),
        kindHeight = maxOf(px(120f), frame.touchTarget),
        kindGap = px(26f),
        kindDisc = px(76f),
        kindIcon = px(38f),
        kindNameSize = px(34f),
        kindSubSize = px(23f),
        kindPad = px(24f),
        siteTop = px(30f),
        siteSize = px(46f),
        noteTop = px(NOTE_TOP),
        noteSize = px(26f),
    )
    // The welcome where the column has the room for it under everything it already stacks.
    return metrics.copy(welcomeShown = tv && metrics.rightColumnHeight() + metrics.welcomeHeight() <= metrics.cardHeight)
}

/** What the welcome adds to the right-hand column: its gap above, its band and its line. */
internal fun Metrics.welcomeHeight(): Dp = welcomeTop + welcomePad * 2 + line(welcomeSize)

/** What the content under the header stacks: the cards, the gap, the note's line. */
internal fun Metrics.contentHeight(): Dp = cardsTop + cardHeight + noteTop + line(noteSize)

/** The row: the QR's panel, the gap, and the right-hand side. */
internal fun Metrics.rowWidth(): Dp = unit * ROW_WIDTH

/** What the right-hand side stacks, which must fit the panel's height. */
internal fun Metrics.rightColumnHeight(): Dp =
    idsHeight + (if (welcomeShown) welcomeHeight() else 0.dp) + headingTop + line(headingSize) + subTop + line(subSize) +
        kindsTop + kindHeight + siteTop + line(siteSize)

/** What the QR's panel stacks inside its padding, which must fit its height. */
internal fun Metrics.sendColumnHeight(): Dp =
    sendPadV * 2 + line(sendTitleSize) + plateTop + plate + urlTop + line(urlSize) +
        howTop + 1.dp + howPad + line(howSize) + stepGap / 2 + stepBadge * 3 + stepGap * 2

private fun line(size: Dp): Dp = (size.value * LEADING).dp

private const val DRAWING_HEIGHT = 1080f
internal const val SEND_WIDTH = 580f
internal const val ADD_WIDTH = 1432f
private const val CARD_GAP = 112f
private const val ROW_WIDTH = SEND_WIDTH + CARD_GAP + ADD_WIDTH
private const val CARDS_TOP = 40f
private const val CARD_HEIGHT = 756f
private const val NOTE_TOP = 40f
private const val WELCOME_TOP = 14f
private const val WELCOME_SIZE = 28f
private const val WELCOME_PAD = 6f

/**
 * The QR: the size a phone camera reads at the distance it always has, 380 drawing pixels
 * -- the drawing shows it smaller, and `ActivationQrTest` holds the symbol to three dp a
 * module on every frame, which the drawing's 240 would not.
 */
private const val PLATE = 380f

/** Cards from the header, the panel, the note: 40 + 756 + 40 + 35. */
internal const val CONTENT = 871f

private const val LEADING = 1.35f

/** The plate's white margin round the symbol, as the activation screen has always drawn it. */
internal const val QUIET_ZONE = 0.062f

/**
 * The first screen, where a source is set up: "Set up a viewing source".
 *
 * ## The drawing (owner, 2026-12-08)
 *
 *  - **Home's header band**, with the screen's name in its middle: the lockup,
 *    Refresh, Language, Exit, a rule and the clock.
 *  - **Activate it from your phone**, a panel on the left by itself: the QR — the
 *    portal's activation page, and nothing else — its address under it, then "How to
 *    activate" and three numbered steps.
 *  - **On the right**, with no frame round it: the MAC address and, under it, the device
 *    key at the right-hand edge, each with its copy button, for a provider
 *    far from the television to send to, and the licence's chip on their line at the
 *    left; then "Add your playlist", its sentence starting under the end of the
 *    heading's second word, the three kinds — M3U, Xtream and Stalker, each opening its
 *    own form — and the page a subscription is sent from, written large.
 *  - The player-only line at the foot.
 *
 * Every size is the drawing's own, through one unit — see [Metrics].
 */
@Composable
internal fun MacActivationScreen(
    identity: ActivationIdentityState,
    onPlaylistUrl: () -> Unit,
    onXtream: () -> Unit,
    onPortal: () -> Unit,
    onRefresh: () -> Unit,
    onCopied: (Copied) -> Unit,
    onOpenLanguage: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    /** The language list has just closed: the remote returns to its control. */
    backToLanguage: Boolean = false,
    onBackAtLanguage: () -> Unit = {},
) {
    val tv = CastivioTheme.device.isTv

    // Where the kinds end and the foot begins, so the page a subscription is sent from sits midway between them
    // (owner, 2026-12-08).
    var kinds by remember { mutableStateOf<Rect?>(null) }
    var foot by remember { mutableStateOf<Rect?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        // Home's margins on the whole page, not on its header alone (owner, 2026-12-11): the display's cut-out *and* the
        // frame's edge at each side, so the page lines up with Home and the room in its middle closes up. The drawing is
        // measured in the width that leaves.
        val cut = WindowInsets.displayCutout.asPaddingValues()
        val direction = LocalLayoutDirection.current
        val frameEdge = metricsFor(tv, maxWidth, maxHeight).frame.edge
        val homeExtra = minOf(frameEdge, cut.calculateStartPadding(direction)) +
            minOf(frameEdge, cut.calculateEndPadding(direction))
        val m = metricsFor(tv, maxWidth - homeExtra, maxHeight)
        Column(
            Modifier
                .fillMaxSize()
                .testTag(ActivationTags.STAGE)
                .castivioStage(m.frame)
                .castivioHomeHeaderInset(m.frame),
        ) {
            Header(
                m = m,
                refresh = identity.refresh,
                onRefresh = onRefresh,
                onOpenLanguage = onOpenLanguage,
                onExit = onExit,
                backToLanguage = backToLanguage,
                onBackAtLanguage = onBackAtLanguage,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(m.header)
                    .testTag(ActivationTags.HEADER),
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                // The same arrangement in every language: the QR's panel on the left, the
                // identifiers and the choice on the right, as the Arabic screen draws them.
                // The row is pinned right to left; what is read inside each side still runs
                // in the interface's own direction.
                val reading = LocalLayoutDirection.current
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Row(
                        Modifier
                            // The gap above the band is the note's gap below it (CARDS_TOP ==
                            // NOTE_TOP), so in this centred box the band sits exactly midway
                            // between the header and the note (owner, 2026-12-10).
                            .padding(top = m.cardsTop)
                            .fillMaxWidth()
                            .height(m.cardHeight)
                            .testTag(ActivationTags.FIELD),
                        horizontalArrangement = Arrangement.spacedBy(m.cardGap),
                    ) {
                        AddHere(
                            reading = reading,
                            identity = identity,
                            m = m,
                            onPlaylistUrl = onPlaylistUrl,
                            onXtream = onXtream,
                            onPortal = onPortal,
                            onCopied = onCopied,
                            onKindsPlaced = { kinds = it },
                            startOnXtream = !backToLanguage,
                            modifier = Modifier
                                .weight(ADD_WIDTH)
                                .fillMaxHeight(),
                        )
                        SendCard(
                            identity = identity,
                            m = m,
                            reading = reading,
                            modifier = Modifier
                                .weight(SEND_WIDTH)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
            Note(
                m,
                Modifier
                    .fillMaxWidth()
                    .padding(top = m.noteTop)
                    .onGloballyPositioned { foot = it.boundsInRoot() },
            )
        }
        val k = kinds
        val f = foot
        if (k != null && f != null) SiteLine(m, kinds = k, footTop = f.top, origin = origin)
    }
}

/**
 * The page a subscription is sent from, large, as wide as the kinds and midway between their foot and the screen's
 * (owner, 2026-12-08). On a television it is an address to type on a phone; on a phone or a tablet, a press opens it in
 * the browser.
 */
@Composable
private fun BoxScope.SiteLine(m: Metrics, kinds: Rect, footTop: Float, origin: Offset) {
    val colors = CastivioTheme.colors
    val uri = LocalUriHandler.current
    val density = LocalDensity.current
    var height by remember { mutableIntStateOf(0) }
    Text(
        text = ActivationDestination.CONNECT_URL,
        style = text(CastivioType.headlineMedium, m.siteSize, FontWeight.Bold)
            .copy(brush = colors.primaryBrush, letterSpacing = 0.04.em, textAlign = TextAlign.Center),
        maxLines = 1,
        modifier = Modifier
            // Pinned to the box's left edge before the offset. In Arabic the box's start is its right edge, so a line
            // left at the start was placed at the right and then pushed a whole column further right, off the screen
            // (owner, 2026-12-09).
            .align(AbsoluteAlignment.TopLeft)
            // Absolute on purpose: the place is read from the root's coordinates, which are left to right in every
            // language, so a mirrored offset would put the line under the QR's panel in Arabic.
            .absoluteOffset {
                IntOffset(
                    (kinds.left - origin.x).roundToInt(),
                    ((kinds.bottom + footTop) / 2f - height / 2f - origin.y).roundToInt(),
                )
            }
            .width(with(density) { kinds.width.toDp() })
            .onSizeChanged { height = it.height }
            .then(
                if (m.copyShown) {
                    Modifier.clickable(role = Role.Button) { runCatching { uri.openUri(ActivationDestination.CONNECT_URL) } }
                } else {
                    Modifier
                },
            )
            .testTag(ActivationTags.SITE),
    )
}

/* -------------------------------------------------------------------- header */

/**
 * Home's band, with the screen's name in the middle of it. Pinned left to right as
 * Home's is: the lockup at the left edge, the clock at the right, each word still read
 * in its own direction.
 *
 * Refresh asks the portal whether something was sent from a phone, and says on itself
 * how that went: a ring while it asks, the success green when a source arrived, the
 * failure red when the portal could not be reached.
 */
@Composable
private fun Header(
    m: Metrics,
    refresh: RefreshState,
    onRefresh: () -> Unit,
    onOpenLanguage: () -> Unit,
    onExit: () -> Unit,
    backToLanguage: Boolean,
    onBackAtLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val frame = m.frame
    val language = remember { FocusRequester() }
    LaunchedEffect(backToLanguage) {
        if (backToLanguage) {
            runCatching { language.requestFocus() }
            onBackAtLanguage()
        }
    }
    val colors = CastivioTheme.colors
    val reading = LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier) {
            Row(
                // The one header (owner, 2026-12-10, video): the logo, the title and the clock drawn with their middle
                // where every screen's header has its middle, so they do not jump on the way to the next screen.
                // Nothing below moves.
                Modifier
                    .fillMaxSize()
                    .offset(y = frame.bandShift(m.header)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(frame.chipPad),
            ) {
                CastivioLockup(markSize = frame.brand, wordSize = (frame.fsTitle.value * LOCKUP_WORD_RATIO).sp)
                // The name, in the middle of the room the lockup and the buttons leave, and
                // never across either: a longer language's name shrinks to fit rather than
                // running into Refresh on a short phone (2026-12-01).
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides reading) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(m.unit * TITLE_GAP),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = colors.hueViolet,
                                modifier = Modifier.size(m.titleIcon),
                            )
                            CastivioFittedText(
                                text = stringResource(R.string.setup_title),
                                style = text(CastivioType.headlineMedium, m.titleSize, FontWeight.Bold),
                                color = colors.onBackgroundStrong,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
                CastivioHeaderRule(frame)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(frame.chipPad / 4),
                ) {
                    CastivioHeaderAction(
                        icon = when (refresh) {
                            RefreshState.Found -> Icons.Rounded.CheckCircle
                            RefreshState.Error -> Icons.Rounded.ErrorOutline
                            else -> Icons.Rounded.Refresh
                        },
                        label = stringResource(R.string.refresh),
                        labelled = true,
                        frame = frame,
                        onClick = onRefresh,
                        busy = refresh == RefreshState.Checking,
                        hue = when (refresh) {
                            RefreshState.Found -> colors.success
                            RefreshState.Error -> colors.danger
                            else -> null
                        },
                        spoken = stringResource(
                            when (refresh) {
                                RefreshState.Found -> R.string.refresh_found
                                RefreshState.Error -> R.string.refresh_error
                                RefreshState.None -> R.string.refresh_none
                                RefreshState.Checking -> R.string.refresh_checking
                                RefreshState.Idle -> R.string.refresh
                            },
                        ),
                        modifier = Modifier.testTag(ActivationTags.ACT_REFRESH),
                    )
                    CastivioHeaderAction(
                        icon = Icons.Rounded.Language,
                        label = stringResource(R.string.language),
                        labelled = true,
                        frame = frame,
                        onClick = onOpenLanguage,
                        modifier = Modifier
                            .focusRequester(language)
                            .testTag(ActivationTags.ACT_LANGUAGE),
                    )
                    CastivioHeaderAction(
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        label = stringResource(R.string.activation_exit),
                        labelled = true,
                        frame = frame,
                        onClick = onExit,
                        modifier = Modifier.testTag(ActivationTags.ACT_EXIT),
                    )
                }
                CastivioHeaderRule(frame)
                CastivioClock(fsTime = frame.fsTitle, fsDate = frame.fsChip)
            }
        }
    }
}

private const val LOCKUP_WORD_RATIO = 0.75f
private const val TITLE_GAP = 22f

/* ------------------------------------------------------------------ add here */

/**
 * The identifiers, then adding a source on this device — with no frame round it, so
 * the three kinds are the surface's own (owner, 2026-12-08).
 */
@Composable
private fun AddHere(
    reading: LayoutDirection,
    identity: ActivationIdentityState,
    m: Metrics,
    onPlaylistUrl: () -> Unit,
    onXtream: () -> Unit,
    onPortal: () -> Unit,
    onCopied: (Copied) -> Unit,
    onKindsPlaced: (Rect) -> Unit,
    /** False when the screen comes back from the language list: the remote is wanted there instead. */
    startOnXtream: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = CastivioTheme.colors
    CompositionLocalProvider(LocalLayoutDirection provides reading) {
    Column(modifier) {
        Identifiers(identity, m, reading, onCopied)

        if (identity.provenance == IdentityProvenance.INSTALLATION) {
            CastivioFittedText(
                text = stringResource(R.string.mac_installation_note),
                style = text(CastivioType.bodySmall, m.kindSubSize, FontWeight.Normal),
                color = colors.onBackgroundMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ActivationTags.MAC_INSTALLATION_NOTE),
            )
        }

        if (m.welcomeShown) Welcome(m)

        Heading(m)

        // M3U on the right, then Xtream, then Stalker, in every language, as drawn.
        // On a television the remote starts on Xtream, the kind most subscriptions are
        // (owner, 2026-12-08), and not on Refresh at the far end of the header. Once, on arrival; a phone
        // is left alone, where a focus ring a thumb did not ask for is noise.
        val start = remember { FocusRequester() }
        val tv = CastivioTheme.device.isTv
        LaunchedEffect(tv) { if (tv && startOnXtream) runCatching { start.requestFocus() } }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Row(
                Modifier
                    .padding(top = m.kindsTop)
                    .fillMaxWidth()
                    .height(m.kindHeight)
                    .onGloballyPositioned { onKindsPlaced(it.boundsInRoot()) },
                horizontalArrangement = Arrangement.spacedBy(m.kindGap),
            ) {
                Kind(
                    name = "M3U",
                    sub = stringResource(R.string.kind_m3u_sub),
                    icon = Icons.Rounded.VideoFile,
                    m = m,
                    reading = reading,
                    onClick = onPlaylistUrl,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(ActivationTags.ACT_M3U),
                )
                Kind(
                    name = "Xtream",
                    sub = stringResource(R.string.kind_xtream_sub),
                    icon = Icons.Rounded.Dns,
                    m = m,
                    reading = reading,
                    onClick = onXtream,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(start)
                        .testTag(ActivationTags.ACT_XTREAM),
                )
                Kind(
                    name = "Stalker",
                    sub = stringResource(R.string.kind_stalker_sub),
                    icon = Icons.Rounded.DesktopWindows,
                    m = m,
                    reading = reading,
                    onClick = onPortal,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(ActivationTags.ACT_STALKER),
                )
            }
        }

    }
    }
}

/**
 * "Add your playlist", in from the side by [Metrics.headingInset], and its sentence on the
 * line under it starting where the heading's second word ends (owner, 2026-12-08) -- so the
 * two lines between them fill the width rather than leaving the same gap at both ends.
 */
@Composable
private fun Heading(m: Metrics) {
    val colors = CastivioTheme.colors
    val density = LocalDensity.current
    val heading = stringResource(R.string.add_heading)
    var wordEnd by remember(heading) { mutableStateOf(0.dp) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = m.headingTop, start = m.headingInset),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(m.unit * TITLE_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.PlaylistAdd,
                contentDescription = null,
                tint = colors.hueViolet,
                modifier = Modifier.size(m.headingIcon),
            )
            Text(
                text = heading,
                style = text(CastivioType.headlineMedium, m.headingSize, FontWeight.Bold),
                color = colors.onBackgroundStrong,
                maxLines = 1,
                onTextLayout = { layout -> wordEnd = with(density) { secondWordEnd(layout, heading).toDp() } },
            )
        }
        CastivioFittedText(
            text = stringResource(R.string.add_sub),
            style = text(CastivioType.bodyLarge, m.subSize, FontWeight.Normal),
            color = colors.onBackgroundVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = m.subTop, start = m.headingIcon + m.unit * TITLE_GAP + wordEnd),
        )
    }
}

/**
 * How far from the start of the heading its second word ends, in pixels; zero for a
 * heading of one word, so the sentence then starts under the heading itself.
 */
private fun secondWordEnd(layout: TextLayoutResult, heading: String): Float {
    val first = heading.indexOf(' ')
    if (first < 0) return 0f
    val second = heading.indexOf(' ', first + 1).let { if (it < 0) heading.length else it }
    val x = layout.getHorizontalPosition(second, usePrimaryDirection = true)
    val rtl = layout.layoutInput.layoutDirection == LayoutDirection.Rtl
    return if (rtl) layout.size.width - x else x
}

/**
 * The device's licence, beside the identifiers: a trial in amber, an active licence in
 * green, one that has ended in red. The days left are the largest thing on it.
 */
@Composable
private fun LicenceChip(m: Metrics, badge: LicenceBadge, height: Dp) {
    val colors = CastivioTheme.colors
    val tone = when (badge) {
        is LicenceBadge.Trial -> colors.hueAmber
        is LicenceBadge.Active, LicenceBadge.Lifetime -> colors.success
        is LicenceBadge.Ended -> colors.danger
    }
    val title = stringResource(
        when (badge) {
            is LicenceBadge.Trial -> R.string.licence_card_trial
            is LicenceBadge.Active, LicenceBadge.Lifetime -> R.string.licence_card_active
            is LicenceBadge.Ended -> R.string.licence_card_ended
        },
    )
    val strong = colors.onBackgroundStrong
    val dayCount = when (badge) {
        is LicenceBadge.Trial -> badge.days
        is LicenceBadge.Active -> badge.days
        else -> null
    }
    val bigNumber = with(LocalDensity.current) { (m.trialSize * CARD_DAYS).toSp() }
    val days: AnnotatedString? = dayCount?.let { count ->
        val plain = emphasiseNumber(
            pluralStringResource(R.plurals.licence_card_days_left, count, count),
            count,
            tone,
            FontWeight.Bold,
        )
        buildAnnotatedString {
            append(plain)
            plain.spanStyles.forEach { addStyle(SpanStyle(fontSize = bigNumber), it.start, it.end) }
        }
    }
    val date: AnnotatedString? = when (badge) {
        is LicenceBadge.Trial -> badge.endsAtMs?.let { datedLine(R.string.licence_card_until, it, strong) }
        is LicenceBadge.Active -> datedLine(R.string.licence_card_until, badge.endsAtMs, strong)
        LicenceBadge.Lifetime -> AnnotatedString(
            stringResource(R.string.licence_card_lifetime),
            SpanStyle(color = strong, fontWeight = FontWeight.Bold),
        )
        is LicenceBadge.Ended -> badge.endedAtMs?.let { datedLine(R.string.licence_card_ended_on, it, strong) }
    }
    // Closer lines on a television, where the card's four lines must fit the Mac's and the key's height (owner, 2026-12-12).
    val leading = if (m.copyShown) LEADING else TV_CARD_LEADING
    val lineStyle = text(CastivioType.bodyMedium, m.trialSize, FontWeight.Normal, leading)
    // No frame and no wash (owner, 2026-12-10, `design/mockups/licence-card-days-ar.png`): the
    // state, the days left, the day it ends and a bar of what is left, centred in the space
    // between the activation card and the Mac. The bar is as wide as the widest line.
    Column(
        Modifier
            // At least that height, and taller rather than cut: the day it ends was cut off on a television.
            .heightIn(min = height)
            .width(IntrinsicSize.Max)
            .testTag(ActivationTags.TRIAL),
        verticalArrangement = Arrangement.spacedBy(m.unit * CARD_LINE_GAP * m.trialScale, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(m.unit * TRIAL_GAP * m.trialScale),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(m.unit * TRIAL_DOT * m.trialScale)
                    .clip(CircleShape)
                    .background(tone),
            )
            Text(
                text = title,
                style = text(CastivioType.bodyMedium, m.trialSize * CARD_TITLE, FontWeight.Bold, leading),
                color = tone,
                maxLines = 1,
            )
        }
        days?.let {
            Text(text = it, style = lineStyle, color = colors.onBackgroundVariant, maxLines = 1)
        }
        date?.let {
            Text(text = it, style = lineStyle, color = colors.onBackgroundVariant, maxLines = 1)
        }
        val bar = m.unit * CARD_BAR * m.trialScale
        Box(
            Modifier
                .fillMaxWidth()
                .height(bar)
                .clip(RoundedCornerShape(bar))
                .background(colors.onBackgroundStrong.copy(alpha = BAR_TRACK)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(badge.left)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(bar))
                    .background(tone),
            )
        }
    }
}

/**
 * The welcome (owner, 2026-12-10, `design/mockups/setup-welcome-tv-ar.png`): one line on a band that fades in and out at
 * its ends, the app's name in the accent. Only where [Metrics.welcomeShown].
 */
@Composable
private fun Welcome(m: Metrics) {
    val colors = CastivioTheme.colors
    val line = stringResource(R.string.setup_welcome)
    val accent = colors.primary
    val words = remember(line, accent) {
        buildAnnotatedString {
            append(line)
            val at = line.indexOf(APP_NAME)
            if (at >= 0) addStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold), at, at + APP_NAME.length)
        }
    }
    Box(
        Modifier
            .padding(top = m.welcomeTop)
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.unit * CARD_RADIUS))
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0f), accent.copy(alpha = WELCOME_WASH), accent.copy(alpha = 0f)),
                ),
            )
            .padding(vertical = m.welcomePad)
            .testTag(ActivationTags.WELCOME),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = words,
            style = text(CastivioType.bodyMedium, m.welcomeSize, FontWeight.Normal),
            color = colors.onBackgroundStrong,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val APP_NAME = "Castivio"
private const val WELCOME_WASH = 0.16f

/** A sentence with a date in it, the date in [tone] and bold, isolated left to right. */
@Composable
private fun datedLine(sentence: Int, atMs: Long, tone: androidx.compose.ui.graphics.Color): AnnotatedString {
    val date = remember(atMs) { CastivioDates.date(atMs) }
    val shown = ltrIsolate(date)
    val line = stringResource(sentence, shown)
    return buildAnnotatedString {
        append(line)
        val at = line.indexOf(shown)
        if (at >= 0) addStyle(SpanStyle(color = tone, fontWeight = FontWeight.Bold), at, at + shown.length)
    }
}

private const val TRIAL_GAP = 12f
private const val TRIAL_DOT = 12f
private const val CARD_RADIUS = 22f
private const val CARD_LINE_GAP = 5f
/** The days left against the line around it: the number a reader looks for. */
private const val CARD_DAYS = 1.35f
private const val CARD_BAR = 6f
private const val BAR_TRACK = 0.12f
/** The card's first line against its second: the state, read first. */
private const val CARD_TITLE = 1.15f

/**
 * The licence card on a television, 25% larger than the drawing (owner, 2026-12-12: at 40% the day it ends was cut off),
 * with its lines closer: four lines of about 157 of the drawing's units, inside the Mac's and the key's 165.
 */
private const val TV_BADGE = 1.25f

/**
 * The card's line height on a television: closer than the screen's other lines, so its four lines fit the Mac's and the
 * key's height (about 125 of the drawing's units at 1x) and the day it ends is not cut (owner, 2026-12-12).
 */
private const val TV_CARD_LEADING = 1.15f

/**
 * The licence card on a phone, half as large again as the drawing (owner, 2026-12-11): at the drawing's size it read small
 * beside the Mac. Its four lines (about 185 of the drawing's units) still fit the identifiers' height (232).
 */
private const val PHONE_BADGE = 1.5f

/**
 * The MAC address above and the device key under it, at the right-hand edge with no
 * frame, each read left to right in every language: the mark, the name, the value, and
 * the copy button at the right-hand end, so the two buttons stand one above the other
 * (owner, 2026-12-08). The licence's chip is on their line, at the left. The marks are
 * the first screen's own -- the chip in the muted ink, the key in amber. Selectable as
 * well, so a long press copies on a phone without the button.
 */
@Composable
private fun Identifiers(
    identity: ActivationIdentityState,
    m: Metrics,
    reading: LayoutDirection,
    onCopied: (Copied) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val address = identity.address
    val colors = CastivioTheme.colors
    // The identifiers on the right in every language, as they were, and the licence on the
    // left, on the Mac's line, so that side of the band is not left empty (owner, 2026-12-10).
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(m.idsHeight)
                .testTag(ActivationTags.IDENTITY),
            verticalAlignment = Alignment.Top,
        ) {
            val badge = identity.licenceBadge
            if (badge != null) {
                // In the middle of the space between the QR card and the Mac, its words in the reading direction: the
                // column starts a card gap after the QR card, so the card is drawn half a gap back (owner, 2026-12-11).
                Box(Modifier.weight(1f).offset(x = -m.cardGap / 2), contentAlignment = Alignment.TopCenter) {
                    CompositionLocalProvider(LocalLayoutDirection provides reading) {
                        // As tall as the Mac's line and the key's together, so the side across from the key is not
                        // left empty (owner, 2026-12-10, `design/mockups/licence-card-days-ar.png`).
                        val span = if (identity.deviceKey != null) m.idRow * 2 + m.idRowGap else m.idRow
                        LicenceChip(m, badge, span)
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(m.idRowGap),
            ) {
                Identifier(
                    label = MAC_LABEL,
                    value = address ?: ADDRESS_PLACEHOLDER,
                    valueTint = colors.onBackgroundStrong,
                    icon = Icons.Rounded.Memory,
                    iconTint = colors.onBackgroundMuted,
                    copyLabel = stringResource(R.string.copy_mac),
                    spoken = address?.let { stringResource(R.string.mac_spoken, spaced(it)) },
                    isCopied = identity.addressCopied,
                    enabled = address != null,
                    m = m,
                    onCopy = {
                        clipboard.setText(AnnotatedString(address.orEmpty()))
                        onCopied(Copied.Address)
                    },
                    modifier = Modifier.testTag(ActivationTags.MAC_CAPSULE),
                )
                identity.deviceKey?.let { key ->
                    Identifier(
                        label = stringResource(R.string.id_key_name),
                        value = key,
                        valueTint = colors.hueAmber,
                        icon = Icons.Rounded.VpnKey,
                        iconTint = colors.hueAmber,
                        copyLabel = stringResource(R.string.copy_key),
                        spoken = null,
                        isCopied = identity.keyCopied,
                        enabled = true,
                        m = m,
                        onCopy = {
                            clipboard.setText(AnnotatedString(key))
                            onCopied(Copied.Key)
                        },
                        modifier = Modifier.testTag(ActivationTags.KEY_CAPSULE),
                    )
                }
            }
        }
    }
}

/** "Mac" is the same word in every language; the key's name is translated, as on the portal's form. */
private const val MAC_LABEL = "Mac"

@Composable
private fun Identifier(
    label: String,
    value: String,
    valueTint: androidx.compose.ui.graphics.Color,
    icon: ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    copyLabel: String,
    spoken: String?,
    isCopied: Boolean,
    enabled: Boolean,
    m: Metrics,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CastivioTheme.colors
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(m.unit * ID_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Selectable only where it can be copied. On a television a selection area is a
        // stop for the remote with nothing drawn on it -- focus that seems lost.
        val row: @Composable () -> Unit = {
            Row(
                Modifier.then(
                    if (spoken != null) Modifier.semantics(mergeDescendants = true) { contentDescription = spoken } else Modifier,
                ),
                horizontalArrangement = Arrangement.spacedBy(m.unit * ID_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(m.unit * ID_MARK_GAP),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(m.idIcon))
                    Text(
                        text = label,
                        style = text(CastivioType.titleMedium, m.idLabelSize, FontWeight.Normal),
                        color = colors.onBackgroundVariant,
                        maxLines = 1,
                    )
                }
                Text(
                    text = value,
                    style = text(CastivioType.titleLarge, m.idValueSize, FontWeight.Bold).copy(letterSpacing = 0.02.em),
                    color = valueTint,
                    maxLines = 1,
                )
            }
        }
        if (m.copyShown) SelectionContainer { row() } else row()
        if (m.copyShown) CopyButton(
            size = m.copy,
            label = copyLabel,
            isCopied = isCopied,
            onClick = { if (enabled) onCopy() },
            // The glyph in a quiet round edge, so a remote can see where the control is;
            // focus still draws its ring.
            ring = colors.edgeQuiet,
            iconTint = colors.onBackgroundStrong,
            disc = m.copy * COPY_DISC,
        )
    }
}

private const val ID_GAP = 22f
private const val ID_MARK_GAP = 14f

/** The copy disc against its press target: a small grey disc, the press target stays the floor. */
private const val COPY_DISC = 0.72f

/**
 * One kind of source: its mark in a disc at the start, its name and what it asks for
 * beside it. It opens that kind's form.
 */
@Composable
private fun Kind(
    name: String,
    sub: String,
    icon: ImageVector,
    m: Metrics,
    reading: LayoutDirection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CastivioTheme.colors
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(m.radius * KIND_RADIUS)
    Row(
        modifier
            .fillMaxHeight()
            .castivioFocusScale(Motion.focusScaleCard, interaction)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(colors.homeCardSurface)
            .background(colors.primaryBrush, alpha = if (focused) KIND_TINT_FOCUSED else KIND_TINT)
            // A very thin line in the brand's violet into blue at rest; the focus ring,
            // heavier, under the remote.
            .border(
                if (focused) BorderStroke(m.unit * 5f, colors.focusRing) else BorderStroke(FRAME_LINE, colors.brandBrush),
                shape,
            )
            .clickable(interaction, indication = null, onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .padding(horizontal = m.kindPad),
        horizontalArrangement = Arrangement.spacedBy(m.kindPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(m.kindDisc)
                .clip(CircleShape)
                .background(colors.primaryBrush),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(m.kindIcon))
        }
        CompositionLocalProvider(LocalLayoutDirection provides reading) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                CastivioFittedText(
                    text = name,
                    style = text(CastivioType.titleLarge, m.kindNameSize, FontWeight.Bold),
                    color = colors.onBackgroundStrong,
                    textAlign = TextAlign.Center,
                )
                CastivioFittedText(
                    text = sub,
                    style = text(CastivioType.bodyMedium, m.kindSubSize, FontWeight.Normal),
                    color = colors.onBackgroundVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private const val KIND_TINT = 0.18f

/** Under the remote the card lights up as well as taking the ring, so it is seen from the sofa. */
private const val KIND_TINT_FOCUSED = 0.5f

/** A kind's corners against the panel's: the drawing's 24 to its 30. */
private const val KIND_RADIUS = 0.8f

/* ---------------------------------------------------------------- send card */

/**
 * Activate it from your phone (owner, 2026-12-08): the title with a phone's mark, the QR
 * on the portal's activation page, its address under it for a phone without a camera, a
 * rule, then "How to activate" and three numbered steps. A thin violet line round it.
 */
@Composable
private fun SendCard(identity: ActivationIdentityState, m: Metrics, reading: LayoutDirection, modifier: Modifier = Modifier) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(m.radius)
    CompositionLocalProvider(LocalLayoutDirection provides reading) {
    Column(
        modifier
            .clip(shape)
            .background(colors.homeCardSurface)
            .background(colors.primaryBrush, alpha = SEND_TINT)
            .border(BorderStroke(FRAME_LINE, colors.brandBrush), shape)
            .padding(horizontal = m.sendPadH, vertical = m.sendPadV)
            .testTag(ActivationTags.CODE_ZONE),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(m.unit * SEND_TITLE_GAP, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.PhoneAndroid,
                contentDescription = null,
                tint = colors.hueViolet,
                modifier = Modifier.size(m.sendIcon),
            )
            CastivioFittedText(
                text = stringResource(R.string.activate_title),
                style = text(CastivioType.headlineMedium, m.sendTitleSize, FontWeight.Bold),
                color = colors.onBackgroundStrong,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        val bitmap = remember(identity.qr) { identity.qr?.asImageBitmap() }
        if (bitmap != null) {
            QrPlate(
                code = bitmap,
                plate = m.plate,
                padding = m.plate * QUIET_ZONE,
                modifier = Modifier
                    .padding(top = m.plateTop)
                    .testTag(ActivationTags.QR),
            )
        } else {
            Spacer(Modifier.padding(top = m.plateTop).size(m.plate))
        }
        // Under the code, the same page as an address: pressed on a phone or a tablet, it opens there.
        val uri = LocalUriHandler.current
        Text(
            text = ActivationDestination.URL_DISPLAY,
            style = text(CastivioType.titleMedium, m.urlSize, FontWeight.Normal),
            color = colors.onBackgroundVariant,
            maxLines = 1,
            modifier = Modifier
                .padding(top = m.urlTop)
                .then(
                    if (m.copyShown) {
                        Modifier.clickable(role = Role.Button) { runCatching { uri.openUri(ActivationDestination.URL) } }
                    } else {
                        Modifier
                    },
                )
                .testTag(ActivationTags.ADDRESS),
        )
        Box(
            Modifier
                .padding(top = m.howTop)
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.edgeQuiet),
        )
        Text(
            text = stringResource(R.string.activate_how),
            style = text(CastivioType.titleLarge, m.howSize, FontWeight.Bold),
            color = colors.onBackgroundStrong,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(top = m.howPad),
        )
        // The three steps from the card's start edge to its end edge, each one line, its words
        // written long enough to fill the width rather than sitting as a centred block
        // (owner, 2026-12-10).
        Column(
            Modifier.fillMaxWidth().padding(top = m.stepGap / 2),
            verticalArrangement = Arrangement.spacedBy(m.stepGap),
        ) {
            Step(1, stringResource(R.string.activate_step_scan), m)
            Step(2, stringResource(R.string.activate_step_plan), m)
            Step(3, stringResource(R.string.activate_step_auto), m)
        }
    }
    }
}

private const val SEND_TINT = 0.22f
private const val SEND_TITLE_GAP = 18f

/** The frames' line: very thin, violet into blue (owner, 2026-12-01). */
private val FRAME_LINE = 1.dp

@Composable
private fun Step(number: Int, words: String, m: Metrics) {
    val colors = CastivioTheme.colors
    Row(
        Modifier.fillMaxWidth().height(m.stepBadge),
        horizontalArrangement = Arrangement.spacedBy(m.unit * STEP_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(m.stepBadge)
                .clip(CircleShape)
                .background(colors.primaryBrush),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = text(CastivioType.labelLarge, m.stepNumber, FontWeight.Bold, 1f),
                color = colors.onPrimary,
                maxLines = 1,
            )
        }
        CastivioFittedText(
            text = words,
            style = text(CastivioType.bodyLarge, m.stepSize, FontWeight.Normal),
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
    }
}

private const val STEP_GAP = 18f

/* -------------------------------------------------------------------- footer */

/** The player-only line at the foot, on its own with no rules (owner, 2026-12-08). */
@Composable
private fun Note(m: Metrics, modifier: Modifier = Modifier) {
    val colors = CastivioTheme.colors
    CastivioFittedText(
        text = stringResource(R.string.legal_player_only),
        style = text(CastivioType.bodyMedium, m.noteSize, FontWeight.Normal),
        color = colors.onBackgroundVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.testTag(ActivationTags.FOOTER),
    )
}

/** A step of the type scale at the drawing's size, weight and leading. */
private fun text(base: TextStyle, size: Dp, weight: FontWeight, leading: Float = LEADING): TextStyle =
    base.copy(fontSize = size.value.sp, lineHeight = (size.value * leading).sp, fontWeight = weight)

/** `2F:19:EB:20:44:7C` read as separated pairs rather than one long number. */
private fun spaced(address: String): String = address.replace(":", " ")

/** Shown for the instant before the identity resolves. Never a real address. */
private const val ADDRESS_PLACEHOLDER = "··:··:··:··:··:··"
