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
 * Which engine plays this channel, chosen from three rows in the settings' place (owner, 2026-12-04,
 * `design/mockups/player-engine-pick-ar.png`): automatic, Player 1 or Player 2, each with a line saying what it is for.
 *
 * The settings row used to step to the next engine on each press, and the channel opened again on each step: a viewer
 * who wanted the second engine from automatic went through the first. Here one press is one choice. The chosen row is
 * drawn in the brand's ramp with a check; back goes to the settings without a change, as the Picture panel does.
 *
 * No engine is named by its library: the viewer reads "Player 2", and what it is for.
 */
@Composable
internal fun BoxScope.EnginePanel(state: PlayerState, actions: PlayerActions) {
    val colors = CastivioTheme.colors
    val m = LocalPlayerMetrics.current
    val shape = RoundedCornerShape(Radius.lg)
    val first = remember { FocusRequester() }
    val options = listOf(
        EngineOption("auto", null, R.string.player_engine_auto, R.string.player_engine_auto_detail),
        EngineOption("primary", EngineId.PRIMARY, R.string.player_engine_primary, R.string.player_engine_primary_detail),
        EngineOption("backup", EngineId.BACKUP, R.string.player_engine_backup, R.string.player_engine_backup_detail),
    )
    val chosenIndex = options.indexOfFirst { it.engine == state.engineChoice }.coerceAtLeast(0)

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
            .testTag(PlayerTags.ENGINE),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.stat_engine),
            style = CastivioType.titleMedium,
            color = colors.onBackground,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
        )
        options.forEachIndexed { index, option ->
            EngineRow(
                name = stringResource(option.name),
                detail = stringResource(option.detail),
                on = index == chosenIndex,
                onPick = { actions.onEngine(option.engine) },
                modifier = Modifier
                    .then(if (index == chosenIndex) Modifier.focusRequester(first) else Modifier)
                    .testTag(PlayerTags.engineOption(option.key)),
            )
        }
    }
}

private class EngineOption(val key: String, val engine: EngineId?, val name: Int, val detail: Int)

@Composable
private fun EngineRow(name: String, detail: String, on: Boolean, onPick: () -> Unit, modifier: Modifier) {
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
            Text(
                text = detail,
                style = CastivioType.bodySmall,
                color = if (on) colors.onBackground else colors.onBackgroundVariant,
                maxLines = 2,
            )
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
