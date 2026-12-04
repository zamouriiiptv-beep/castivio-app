package com.castivio.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.castivio.core.design.components.rememberIsFocused
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.core.design.theme.CastivioType
import com.castivio.core.design.theme.Radius
import com.castivio.core.design.theme.Sizing
import com.castivio.core.design.theme.Spacing
import com.castivio.playback.api.PictureLevels
import kotlin.math.roundToInt

/* ============================================================================
 * The Picture panel (owner, 2026-12-04, `design/mockups/picture-adjust-ar.png`): four levels and a way back to the
 * provider's picture, where the settings hung, so the film stays in view while it changes. Up and down move between
 * the levels, the start and end keys move a level -- the end key always raises it, in either direction of text -- and a
 * thumb drags or taps a track. A level moved is on the screen at once; the view model keeps it for every channel.
 * ========================================================================= */

/** One level of the panel: what it is called, how it is read from and written to the levels, and its range. */
private data class Level(
    val key: String,
    val name: String,
    val min: Int,
    val max: Int,
    val read: (PictureLevels) -> Int,
    val write: (PictureLevels, Int) -> PictureLevels,
) {
    /** A level about 0 is drawn filled from the middle; one from 0 up, from its start. */
    val centred: Boolean get() = min < 0
}

@Composable
internal fun BoxScope.PicturePanel(state: PlayerState, actions: PlayerActions) {
    val colors = CastivioTheme.colors
    val m = LocalPlayerMetrics.current
    val shape = RoundedCornerShape(Radius.lg)
    val first = remember { FocusRequester() }
    val range = PictureLevels.RANGE
    val levels = listOf(
        Level("brightness", stringResource(R.string.player_brightness), -range, range, { it.brightness }, { l, v -> l.copy(brightness = v) }),
        Level("contrast", stringResource(R.string.player_contrast), -range, range, { it.contrast }, { l, v -> l.copy(contrast = v) }),
        Level("saturation", stringResource(R.string.player_saturation), -range, range, { it.saturation }, { l, v -> l.copy(saturation = v) }),
        Level("sharpness", stringResource(R.string.player_sharpness), 0, PictureLevels.SHARPNESS_MAX, { it.sharpness }, { l, v -> l.copy(sharpness = v) }),
    )

    // As the settings do: the first control takes the remote, and a first frame not yet attached is let be.
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Column(
        Modifier
            .align(Alignment.TopEnd)
            .padding(top = m.inset + Sizing.minTarget(CastivioTheme.device.isTv) + barGap(), end = m.inset)
            .width(m.popover)
            .clip(shape)
            .background(colors.background.copy(alpha = PANEL_ALPHA))
            .border(HAIRLINE, colors.glassBorder, shape)
            .verticalScroll(rememberScrollState())
            .padding(Spacing.sm)
            .testTag(PlayerTags.PICTURE),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.player_picture),
            style = CastivioType.titleMedium,
            color = colors.onBackground,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
        )
        if (!state.pictureAdjustable) {
            // Where no pass can reach the picture, the panel says so and offers nothing to move.
            Text(
                text = stringResource(R.string.player_picture_unavailable),
                style = CastivioType.bodyLarge,
                color = colors.onBackgroundVariant,
                modifier = Modifier
                    .focusRequester(first)
                    .focusable()
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            )
            return@Column
        }
        levels.forEachIndexed { index, level ->
            LevelRow(
                level = level,
                value = level.read(state.pictureLevels),
                onValue = { actions.onPicture(level.write(state.pictureLevels, it)) },
                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
            )
        }
        ResetRow(onReset = { actions.onPicture(PictureLevels.PROVIDER) })
    }
}

@Composable
private fun LevelRow(level: Level, value: Int, onValue: (Int) -> Unit, modifier: Modifier) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.md)
    val (focused, focusModifier) = rememberIsFocused()
    val lit = focused.value
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val current by rememberUpdatedState(value)
    val set by rememberUpdatedState(onValue)
    fun step(by: Int) = set((current + by).coerceIn(level.min, level.max))
    val shown = if (level.centred && value > 0) "+$value" else value.toString()

    Column(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Sizing.minTarget(CastivioTheme.device.isTv))
            .clip(shape)
            .then(
                if (lit) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(colors.hueAzure.copy(alpha = LIT_ALPHA), colors.hueViolet.copy(alpha = LIT_ALPHA)),
                        ),
                    )
                } else {
                    Modifier
                },
            )
            .then(if (lit) Modifier.border(LIT_RING, colors.focusRing, shape) else Modifier)
            .then(focusModifier)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                // The key toward the reading's end raises the level, as the track fills that way.
                when (event.key) {
                    Key.DirectionRight -> { step(stepFor(rightKey = true, rtl)); true }
                    Key.DirectionLeft -> { step(stepFor(rightKey = false, rtl)); true }
                    else -> false
                }
            }
            .focusable()
            .semantics {
                contentDescription = level.name
                stateDescription = shown
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), level.min.toFloat()..level.max.toFloat(), level.max - level.min - 1)
                setProgress { target ->
                    set(target.roundToInt().coerceIn(level.min, level.max))
                    true
                }
            }
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .testTag(PlayerTags.pictureLevel(level.key)),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = level.name,
                style = CastivioType.bodyLarge,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(text = shown, style = CastivioType.bodyLarge.ltr(), color = if (lit) colors.onBackground else colors.onBackgroundVariant)
        }
        Track(level, value, lit, rtl, onPick = { set(it) })
    }
}

/**
 * The level's track: filled from 0 to the level -- from the middle for a level about 0 -- with its knob at the level.
 * Laid out from the start edge, so in a right-to-left language it fills leftward without being told.
 */
@Composable
private fun Track(level: Level, value: Int, lit: Boolean, rtl: Boolean, onPick: (Int) -> Unit) {
    val colors = CastivioTheme.colors
    val span = (level.max - level.min).toFloat()
    val at = (value - level.min) / span
    val zero = (0 - level.min) / span
    val pick by rememberUpdatedState(onPick)
    fun levelAt(x: Float, width: Int): Int = levelAtShare(x / width.coerceAtLeast(1), rtl, level.min, level.max)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(KNOB)
            .pointerInput(level.key) {
                detectTapGestures { pick(levelAt(it.x, size.width)) }
            }
            .pointerInput(level.key) {
                detectHorizontalDragGestures { change, _ -> pick(levelAt(change.position.x, size.width)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val width = maxWidth
        val fill = if (lit) colors.onBackground else colors.primary
        Box(
            Modifier
                .fillMaxWidth()
                .height(TRACK)
                .clip(CircleShape)
                .background(colors.glassFillStrong),
        )
        val low = minOf(zero, at)
        val high = maxOf(zero, at)
        Box(
            Modifier
                .padding(start = width * low)
                .width(width * (high - low))
                .height(TRACK)
                .clip(CircleShape)
                .background(fill),
        )
        if (level.centred) {
            Box(Modifier.padding(start = width * zero - TICK / 2).width(TICK).fillMaxHeight().background(colors.onBackgroundVariant))
        }
        Box(
            Modifier
                .padding(start = (width * at - KNOB / 2).coerceIn(0.dp, width - KNOB))
                .size(KNOB)
                .clip(CircleShape)
                .background(colors.onBackground),
        )
    }
}

/** Every level back to 0: the provider's picture. */
@Composable
private fun ResetRow(onReset: () -> Unit) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.md)
    val (focused, focusModifier) = rememberIsFocused()
    val lit = focused.value
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Sizing.minTarget(CastivioTheme.device.isTv))
            .clip(shape)
            .border(if (lit) LIT_RING else HAIRLINE, if (lit) colors.focusRing else colors.glassBorder, shape)
            .then(if (lit) Modifier.background(colors.glassFillStrong) else Modifier)
            .then(focusModifier)
            .clickable(role = Role.Button, onClick = onReset)
            .padding(horizontal = Spacing.md)
            .testTag(PlayerTags.pictureLevel(RESET)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = stringResource(R.string.player_picture_provider),
            style = CastivioType.bodyLarge,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.player_picture_reset),
            style = CastivioType.bodySmall,
            color = colors.onBackgroundVariant,
            maxLines = 1,
        )
    }
}

/**
 * What a press of the left or right key does to a level: the key toward the end of the reading raises it, because the
 * track fills that way -- right in English, left in Arabic.
 */
internal fun stepFor(rightKey: Boolean, rtl: Boolean): Int = if (rightKey != rtl) 1 else -1

/** The level at a point of the track, given as its share of the track's width from the left, in either direction of text. */
internal fun levelAtShare(fromLeft: Float, rtl: Boolean, min: Int, max: Int): Int {
    val share = fromLeft.coerceIn(0f, 1f)
    val fromStart = if (rtl) 1f - share else share
    return (min + fromStart * (max - min)).roundToInt()
}

private const val RESET = "reset"

/** The line round the level the remote is on, as the settings draw theirs. */
private val LIT_RING = 2.dp

/** The share of the focused level's fill that is the brand's ramp, as the settings' rows. */
private const val LIT_ALPHA = 0.85f

/** How much of the film shows through the panel: a little, as through the settings. */
private const val PANEL_ALPHA = 0.94f

private val TRACK: Dp = 6.dp
private val KNOB: Dp = 20.dp
private val TICK: Dp = 2.dp
