package com.castivio.core.design.input

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

/**
 * Where the field being typed in is, in the window's coordinates, for as long as it has the focus: what a touch is
 * compared with to know whether it was on the field or somewhere else.
 */
class TypingArea internal constructor() {
    internal var field: Rect? = null
}

/** The window's [TypingArea], provided by [KeyboardDismissal]. Null outside it, where [typingArea] marks nothing. */
val LocalTypingArea = staticCompositionLocalOf<TypingArea?> { null }

/**
 * On a field that takes typing: says where it is while it has the focus, so a touch on it keeps the keyboard and a touch
 * anywhere else puts it away. Every field the application draws carries it -- one that did not would have its own keyboard
 * put away by a touch on itself.
 */
fun Modifier.typingArea(): Modifier = composed {
    val area = LocalTypingArea.current ?: return@composed Modifier
    val held = remember { TypingHold() }
    Modifier
        .onFocusChanged { state ->
            held.focused = state.isFocused
            area.field = if (state.isFocused) held.coordinates?.takeIf { it.isAttached }?.boundsInRoot() else null
        }
        .onGloballyPositioned { coordinates ->
            held.coordinates = coordinates
            if (held.focused) area.field = coordinates.boundsInRoot()
        }
}

/** What one field remembers between its callbacks: whether it has the focus, and where it was last laid out. */
private class TypingHold {
    var focused = false
    var coordinates: LayoutCoordinates? = null
}

/**
 * The keyboard goes when the viewer is done with it, however they say so (owner, 2026-12-05):
 *
 *  - **a touch anywhere but the field** on a phone or a tablet: the keyboard is put away and the field lets go of the focus,
 *    and that is all the touch does -- a row under it is not pressed (owner, 2026-12-10);
 *  - **OK anywhere but the field** on a television: the keyboard is put away, and the press is still the press it was;
 *  - **Back, or Exit**, on a remote whose keyboard hands the key on to the application: the keyboard is put away and the key
 *    is taken, so the screen is not left with it. A keyboard that answers Back itself does so before this sees it.
 *
 * Around the whole window, once: a screen does not have to remember it, and a field only says where it is ([typingArea]).
 * Nothing is done while there is no keyboard and no field typing, so every other touch and key is as it was.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardDismissal(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val area = remember { TypingArea() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible by rememberUpdatedState(WindowInsets.isImeVisible)
    // The Back whose press was taken to put the keyboard away: its release is taken too, so it is not a Back of its own.
    val backTaken = remember { booleanArrayOf(false) }

    CompositionLocalProvider(LocalTypingArea provides area) {
        Box(
            modifier
                .fillMaxSize()
                // Watched on the way in, before anything under it. A touch that puts the keyboard away does only that
                // (owner, 2026-12-10): it is taken, down to its last finger lifted, so a channel under it does not open
                // and a list under it does not scroll. Every other touch is left as it was.
                .pointerInput(area) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val typing = area.field
                        if (!imeVisible && typing == null) return@awaitEachGesture
                        if (typing?.contains(down.position) == true) return@awaitEachGesture
                        keyboard?.hide()
                        focus.clearFocus(force = true)
                        down.consume()
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .onPreviewKeyEvent { event ->
                    val back = event.key == Key.Back || event.key == Key.Escape
                    val select = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
                    when {
                        back && event.type == KeyEventType.KeyUp && backTaken[0] -> {
                            backTaken[0] = false
                            true
                        }
                        !imeVisible -> false
                        back && event.type == KeyEventType.KeyDown -> {
                            // Put away, and the focus left where it is: on a television the field is where the remote is.
                            keyboard?.hide()
                            backTaken[0] = true
                            true
                        }
                        select && event.type == KeyEventType.KeyUp && area.field == null -> {
                            keyboard?.hide()
                            false
                        }
                        else -> false
                    }
                },
        ) {
            content()
        }
    }
}
