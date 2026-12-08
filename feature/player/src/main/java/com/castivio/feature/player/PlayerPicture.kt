package com.castivio.feature.player

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.selected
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
import com.castivio.playback.api.AudioDelay
import com.castivio.playback.api.EngineId
import com.castivio.playback.api.PictureLevels
import com.castivio.playback.api.PicturePreset
import kotlin.math.roundToInt

/* ============================================================================
 * The Picture panel (owner, 2026-12-04, `design/mockups/picture-adjust-ar.png`, `picture-presets-ar.png`): four
 * ready-made pictures -- the first the provider's -- over four levels, where the settings hung, so the film stays in view while it changes. Up and down move between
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
    /** How the level's number is written, where it is not the bare step: the sound's delay is in milliseconds. */
    val shown: ((Int) -> String)? = null,
    /** The room the number keeps, whatever its sign and digits. */
    val numberWidth: Dp = NUMBER_WIDTH,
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
        // Between contrast and saturation, as drawn (owner, 2026-12-08, `design/mockups/picture-gamma-eye-ar.png`).
        Level(
            "gamma", stringResource(R.string.player_gamma), -PictureLevels.GAMMA_RANGE, PictureLevels.GAMMA_RANGE,
            { it.gamma }, { l, v -> l.copy(gamma = v) },
        ),
        Level("saturation", stringResource(R.string.player_saturation), -range, range, { it.saturation }, { l, v -> l.copy(saturation = v) }),
        Level("sharpness", stringResource(R.string.player_sharpness), 0, PictureLevels.SHARPNESS_MAX, { it.sharpness }, { l, v -> l.copy(sharpness = v) }),
    )

    // As the settings do: the first control takes the remote, and a first frame not yet attached is let be.
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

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
            .testTag(PlayerTags.PICTURE),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        // Back to the settings, a control as well as the remote's key (owner, 2026-12-04).
        PanelHead(stringResource(R.string.player_picture), actions)
        if (!state.pictureAdjustable) {
            // Where no pass can reach the picture, the panel says so and offers nothing to move.
            Text(
                // The backup engine draws where no pass reaches; the device is not to blame, and the primary would adjust it.
                text = stringResource(
                    if (state.engine == EngineId.BACKUP) R.string.player_picture_primary_only else R.string.player_picture_unavailable,
                ),
                style = CastivioType.bodyLarge,
                color = colors.onBackgroundVariant,
                modifier = Modifier
                    .focusRequester(first)
                    .focusable()
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            )
            return@Column
        }
        // The ready-made pictures first: one press sets the four levels under them. The first takes the remote.
        val chosen = PicturePreset.of(state.pictureLevels)
        Row(
            Modifier.fillMaxWidth().padding(bottom = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            PicturePreset.entries.forEachIndexed { index, preset ->
                PresetChip(
                    name = stringResource(presetName(preset)),
                    on = preset == chosen,
                    onPick = { actions.onPicture(preset.applied(state.pictureLevels)) },
                    modifier = Modifier
                        .weight(1f)
                        .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                        .testTag(PlayerTags.pictureLevel(preset.name.lowercase())),
                )
            }
        }
        levels.forEach { level ->
            LevelRow(
                level = level,
                value = level.read(state.pictureLevels),
                onValue = { actions.onPicture(level.write(state.pictureLevels, it)) },
                modifier = Modifier,
            )
        }
        // Eye care, last and apart from the ready-made pictures: none, light, strong (owner, 2026-12-08).
        // Its name and its three steps on one line, as the levels are (owner, 2026-12-08).
        Row(
            Modifier.fillMaxWidth().padding(start = Spacing.md, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                text = stringResource(R.string.player_eye_care),
                style = CastivioType.bodyLarge,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(NAME_SHARE).padding(end = Spacing.xs),
            )
            EYE_CARE_NAMES.forEachIndexed { step, name ->
                PresetChip(
                    name = stringResource(name),
                    on = state.pictureLevels.eyeCare == step,
                    onPick = { actions.onPicture(state.pictureLevels.copy(eyeCare = step)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag(PlayerTags.pictureLevel("eye_care_$step")),
                )
            }
        }
    }
}

/**
 * The sound's delay, under the sound tracks (owner, 2026-12-08, `design/mockups/audio-sync-ar.png`): its heading, one level
 * from half a second early to half a second late in steps of 20 ms, and a reset that is there only while there is
 * something to reset. Moved as the picture's levels are, with the remote's start and end keys or a thumb on the track.
 */
@Composable
internal fun AudioSyncBlock(state: PlayerState, actions: PlayerActions, modifier: Modifier = Modifier) {
    val colors = CastivioTheme.colors
    val row = remember { FocusRequester() }
    val level = Level(
        key = "audio_delay",
        name = stringResource(R.string.player_audio_delay),
        min = -AudioDelay.STEPS,
        max = AudioDelay.STEPS,
        read = { 0 },
        write = { l, _ -> l },
        shown = { AudioDelay.label(it * AudioDelay.STEP_MS) },
        numberWidth = DELAY_NUMBER_WIDTH,
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = stringResource(R.string.player_audio_sync),
            style = CastivioType.bodySmall,
            color = colors.secondary,
            modifier = Modifier.padding(horizontal = Spacing.md),
        )
        LevelRow(
            level,
            value = state.audioDelayMs / AudioDelay.STEP_MS,
            onValue = { actions.onAudioDelay(it * AudioDelay.STEP_MS) },
            modifier = Modifier.focusRequester(row),
        )
        if (state.audioDelayMs != 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PresetChip(
                    name = stringResource(R.string.player_audio_delay_reset),
                    on = false,
                    onPick = {
                        // The reset goes as it is pressed: the remote is given back to the level, not to nothing.
                        runCatching { row.requestFocus() }
                        actions.onAudioDelay(0)
                    },
                    modifier = Modifier
                        .widthIn(min = RESET_WIDTH)
                        .testTag(PlayerTags.AUDIO_DELAY_RESET),
                )
            }
        }
    }
}

/** Room for `+500 ms` and `-500 ms`. */
private val DELAY_NUMBER_WIDTH = 72.dp

/** A reset wide enough to read as a button and not as a word. */
private val RESET_WIDTH = 120.dp

/** The steps of eye care, in order: none, light, strong. */
private val EYE_CARE_NAMES = listOf(
    R.string.player_eye_care_off,
    R.string.player_eye_care_light,
    R.string.player_eye_care_strong,
)

/** A ready-made picture's name, as its chip and the settings' Picture row say it. */
internal fun presetName(preset: PicturePreset?): Int = when (preset) {
    PicturePreset.STANDARD -> R.string.player_picture_standard
    PicturePreset.CINEMA -> R.string.player_picture_cinema
    PicturePreset.SPORTS -> R.string.player_picture_sports
    PicturePreset.VIVID -> R.string.player_picture_vivid
    null -> R.string.player_picture_custom
}

/** One ready-made picture: lit in the brand's ramp while it is the picture on the screen, ringed while the remote is on it. */
@Composable
private fun PresetChip(name: String, on: Boolean, onPick: () -> Unit, modifier: Modifier) {
    val colors = CastivioTheme.colors
    val shape = CircleShape
    val (focused, focusModifier) = rememberIsFocused()
    val lit = focused.value
    Box(
        modifier
            .defaultMinSize(minHeight = Sizing.minTarget(CastivioTheme.device.isTv))
            .clip(shape)
            .then(
                if (on) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(colors.hueAzure.copy(alpha = LIT_ALPHA), colors.hueViolet.copy(alpha = LIT_ALPHA)),
                        ),
                    )
                } else {
                    Modifier.background(colors.glassFillStrong)
                },
            )
            .border(if (lit) LIT_RING else HAIRLINE, if (lit) colors.focusRing else colors.glassBorder, shape)
            .then(focusModifier)
            .semantics { selected = on }
            .clickable(role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = Spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            style = CastivioType.bodySmall,
            color = if (on || lit) colors.onBackground else colors.onBackgroundVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
    val shown = level.shown?.invoke(value) ?: if (level.centred && value > 0) "+$value" else value.toString()

    Row(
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
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            .testTag(PlayerTags.pictureLevel(level.key)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        // One line a level (owner, 2026-12-08, `design/mockups/picture-compact-ar.png`): its name, its track, its number --
        // so the whole panel is seen on a phone held sideways without scrolling.
        Text(
            text = level.name,
            style = CastivioType.bodyLarge,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(NAME_SHARE),
        )
        Track(level, value, lit, rtl, onPick = { set(it) }, modifier = Modifier.weight(1f))
        Text(
            text = shown,
            style = CastivioType.bodyLarge.ltr(),
            color = if (lit) colors.onBackground else colors.onBackgroundVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = level.numberWidth),
        )
    }
}

/** The share of a level's line its name takes, and the room its number keeps whatever its sign and digits. */
private const val NAME_SHARE = 0.32f
private val NUMBER_WIDTH = 36.dp

/**
 * The level's track: filled from 0 to the level -- from the middle for a level about 0 -- with its knob at the level.
 * Laid out from the start edge, so in a right-to-left language it fills leftward without being told.
 */
@Composable
private fun Track(level: Level, value: Int, lit: Boolean, rtl: Boolean, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = CastivioTheme.colors
    val span = (level.max - level.min).toFloat()
    val at = (value - level.min) / span
    val zero = (0 - level.min) / span
    val pick by rememberUpdatedState(onPick)
    fun levelAt(x: Float, width: Int): Int = levelAtShare(x / width.coerceAtLeast(1), rtl, level.min, level.max)
    BoxWithConstraints(
        modifier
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

/** The line round the level the remote is on, as the settings draw theirs. */
private val LIT_RING = 2.dp

/** The share of the focused level's fill that is the brand's ramp, as the settings' rows. */
private const val LIT_ALPHA = 0.85f

private val TRACK: Dp = 6.dp
private val KNOB: Dp = 20.dp
private val TICK: Dp = 2.dp
