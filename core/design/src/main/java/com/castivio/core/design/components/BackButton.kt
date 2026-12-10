package com.castivio.core.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.castivio.core.design.icons.CastivioIcons
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.core.design.theme.Motion
import com.castivio.core.design.theme.Sizing

/**
 * The way back, the one drawing of it everywhere (owner, 2026-12-04, `design/mockups/back-unified-ar.png`): a glass circle
 * with the thin arrow the player draws, white, at the device's touch floor.
 *
 * The arrow points at the edge the button stands at -- left in a left-to-right layout, right in Arabic -- so a caller
 * never chooses a glyph; there were four buttons for this, in three shapes, with two arrows, before.
 *
 * @param atEnd the button stands at the end of its row rather than the start -- the channels' band, drawn left to right
 *   in every language with the way back at its right -- so the arrow points at the end edge.
 */
@Composable
fun CastivioBackButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    atEnd: Boolean = false,
    // The circle drawn smaller than the control (owner, 2026-12-10): the touch target and the focus stay the floor's,
    // the circle is as large as the header around it asks. Unspecified draws it at the target's size, as before.
    drawnSize: Dp = Dp.Unspecified,
    /**
     * The mark in the circle: the arrow by default, a cross where the control closes a window rather than leaving a
     * screen (the language picker, owner 2026-12-10). A cross is never mirrored.
     */
    icon: ImageVector? = null,
) {
    val colors = CastivioTheme.colors
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val border by animateColorAsState(
        if (focused) colors.focusRing else colors.glassBorder, Motion.focusSpec(), label = "backBorder",
    )
    val mirrored = (LocalLayoutDirection.current == LayoutDirection.Rtl) != atEnd
    Box(
        modifier = modifier
            .castivioFocusScale(Motion.focusScaleIcon, interaction)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .size(Sizing.minTarget(CastivioTheme.device.isTv))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .then(if (drawnSize == Dp.Unspecified) Modifier.fillMaxSize() else Modifier.size(drawnSize))
                .clip(CircleShape)
                .background(colors.glassFill)
                .border(BorderStroke(1.dp, border), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon ?: CastivioIcons.ArrowBack,
                contentDescription,
                tint = colors.onBackground,
                // Drawn pointing at the leading edge of a left-to-right page; turned round for a right-to-left one.
                modifier = Modifier
                    .size(Sizing.iconMd)
                    .scale(scaleX = if (mirrored && icon == null) -1f else 1f, scaleY = 1f),
            )
        }
    }
}
