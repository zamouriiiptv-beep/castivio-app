package com.castivio.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.castivio.core.design.components.rememberIsFocused
import com.castivio.core.design.icons.CastivioIcons
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.core.design.theme.CastivioType
import com.castivio.core.design.theme.Radius
import com.castivio.core.design.theme.Sizing
import com.castivio.core.design.theme.Spacing
import com.castivio.playback.api.EngineId

/**
 * A short list of choices in the settings' place (owner, 2026-12-04, `design/mockups/player-engine-pick-live-ar.png`): the
 * engine, the shape of the picture, and how near the broadcast a channel plays. A row opens it from the settings; one
 * press on a choice makes it and the settings come back; the back control at its top, or back, goes to the settings
 * without a change. The chosen row is drawn in the brand's ramp with a check, and takes the remote.
 */
@Composable
internal fun BoxScope.ChoicePanel(
    title: String,
    tag: String,
    options: List<Choice>,
    actions: PlayerActions,
) {
    val colors = CastivioTheme.colors
    val m = LocalPlayerMetrics.current
    val shape = RoundedCornerShape(Radius.lg)
    val first = remember { FocusRequester() }
    val chosenIndex = options.indexOfFirst { it.on }.coerceAtLeast(0)

    // The chosen row takes the remote, so OK on it changes nothing and a press away is one step.
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Column(
        Modifier
            .align(Alignment.TopEnd)
            .padding(top = m.inset + Sizing.minTarget(CastivioTheme.device.isTv) + barGap(), end = m.inset)
            .width(m.popover)
            .clip(shape)
            .background(colors.background.copy(alpha = ENGINE_PANEL_ALPHA))
            .border(HAIRLINE, colors.glassBorder, shape)
            .verticalScroll(rememberScrollState())
            .padding(Spacing.sm)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        PanelHead(title, actions)
        options.forEachIndexed { index, option ->
            EngineRow(
                name = option.name,
                detail = option.detail,
                on = option.on,
                onPick = option.onPick,
                modifier = Modifier
                    .then(if (index == chosenIndex) Modifier.focusRequester(first) else Modifier)
                    .testTag(PlayerTags.choice(option.key)),
            )
        }
    }
}

/** One row of a [ChoicePanel]: its words, whether it is the one in force, and what a press on it does. */
internal class Choice(val key: String, val name: String, val detail: String?, val on: Boolean, val onPick: () -> Unit)

/**
 * The top of a panel opened from the settings: back to them, and the panel's name (owner, 2026-12-04). Back is a control
 * a thumb can reach as well as the remote's key, on every panel the settings open.
 */
@Composable
internal fun PanelHead(title: String, actions: PlayerActions) {
    val colors = CastivioTheme.colors
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        PlayerButton(
            icon = CastivioIcons.ArrowBack,
            label = stringResource(R.string.player_back),
            tag = PlayerTags.PANEL_BACK,
            onClick = { actions.onSheet(Sheet.Settings) },
            shape = ControlShape.Round,
        )
        Text(
            text = title,
            style = CastivioType.titleMedium,
            color = colors.onBackground,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Which engine plays this channel (owner, 2026-12-04, `design/mockups/player-engine-pick-ar.png`): automatic, Player 1
 * or Player 2, each with a line saying what it is for. The settings row used to step to the next engine on each press,
 * and the channel opened again on each step. No engine is named by its library: the viewer reads "Player 2".
 */
@Composable
internal fun BoxScope.EnginePanel(state: PlayerState, actions: PlayerActions) {
    @Composable
    fun choice(engine: EngineId?, key: String, name: Int, detail: Int) = Choice(
        key = key,
        name = stringResource(name),
        detail = stringResource(detail),
        on = state.engineChoice == engine,
        onPick = { actions.onEngine(engine) },
    )
    val options = listOf(
        choice(null, "auto", R.string.player_engine_auto, R.string.player_engine_auto_detail),
        choice(EngineId.PRIMARY, "primary", R.string.player_engine_primary, R.string.player_engine_primary_detail),
        choice(EngineId.BACKUP, "backup", R.string.player_engine_backup, R.string.player_engine_backup_detail),
    )
    ChoicePanel(stringResource(R.string.stat_engine), PlayerTags.ENGINE, options, actions)
}

/** The shape of the picture, every shape the row used to step through, chosen in one press. */
@Composable
internal fun BoxScope.AspectPanel(state: PlayerState, actions: PlayerActions) {
    val options = ASPECT_CYCLE.map { mode ->
        Choice(
            key = mode.name.lowercase(),
            name = aspectLabel(mode),
            detail = null,
            on = state.aspect == mode,
            onPick = {
                actions.onAspect(mode)
                actions.onSheet(Sheet.Settings)
            },
        )
    }
    ChoicePanel(stringResource(R.string.player_aspect), PlayerTags.ASPECT_PANEL, options, actions)
}

/** As the channel comes, or nearer the broadcast: the row that toggled it, as two choices with what each costs. */
@Composable
internal fun BoxScope.LivePanel(state: PlayerState, actions: PlayerActions) {
    @Composable
    fun choice(near: Boolean, name: Int, detail: Int) = Choice(
        key = if (near) "near" else "asItComes",
        name = stringResource(name),
        detail = stringResource(detail),
        on = state.nearLive == near,
        onPick = {
            actions.onSheet(Sheet.Settings)
            if (state.nearLive != near) actions.onNearLive()
        },
    )
    val options = listOf(
        choice(false, R.string.player_near_live_off, R.string.player_near_live_off_detail),
        choice(true, R.string.player_near_live_on, R.string.player_near_live_on_detail),
    )
    ChoicePanel(stringResource(R.string.player_near_live), PlayerTags.LIVE_PANEL, options, actions)
}

@Composable
private fun EngineRow(name: String, detail: String?, on: Boolean, onPick: () -> Unit, modifier: Modifier) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.md)
    val (focused, focusModifier) = rememberIsFocused()
    val lit = focused.value
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Sizing.minTarget(CastivioTheme.device.isTv))
            .clip(shape)
            .then(
                if (on) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(colors.hueAzure.copy(alpha = ENGINE_LIT_ALPHA), colors.hueViolet.copy(alpha = ENGINE_LIT_ALPHA)),
                        ),
                    )
                } else {
                    Modifier
                },
            )
            .border(if (lit) ENGINE_RING else 0.dp, if (lit) colors.focusRing else colors.glassBorder, shape)
            .then(focusModifier)
            .semantics { selected = on }
            .clickable(role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = name, style = CastivioType.bodyLarge, color = colors.onBackground, maxLines = 1)
            if (detail != null) {
                Text(
                    text = detail,
                    style = CastivioType.bodySmall,
                    color = if (on) colors.onBackground else colors.onBackgroundVariant,
                    maxLines = 2,
                )
            }
        }
        if (on) {
            Icon(
                imageVector = CastivioIcons.Tick,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(Sizing.iconMd),
            )
        }
    }
}

/** As the Picture panel's ground: the film reads through it, a word on it does not. */
private const val ENGINE_PANEL_ALPHA = 0.94f

/** The chosen row's ramp, as the Picture panel's chosen chip. */
private const val ENGINE_LIT_ALPHA = 0.85f

/** The remote's ring round the row it is on. */
private val ENGINE_RING = 2.dp
