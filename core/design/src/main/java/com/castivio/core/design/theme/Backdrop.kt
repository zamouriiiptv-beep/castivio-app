package com.castivio.core.design.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * **The Castivio background. The only one.**
 *
 * One colour, [CastivioColors.backdrop] -- the portal's indigo a step darker -- with nothing drawn on it and nothing
 * moving (owner, 2026-12-01). It used to be four layers: a gradient, two aurora glows, a mesh of contour waves and
 * drifting motes, redrawn thirty times a second behind every screen. The owner asked for one colour with no gradient,
 * and the animation had a cost nobody saw until the player was measured: a window that redraws under a video keeps the
 * display at its highest refresh and makes the system compose the picture with a layer that changes every frame, so
 * the video's frames were shown unevenly -- the judder a phone showed in Castivio and not in another player. A ground
 * that never changes is drawn once, costs nothing afterwards, and leaves the display to the video.
 *
 * ## The architecture, in one line
 *
 * [CastivioTheme] wraps the application in [CastivioBackdrop], which paints [castivioBackdrop]. There is one
 * `setContent` in Castivio and one `CastivioTheme` call in it, so every screen in the product is already standing on
 * this and almost none of them should say anything at all about a background.
 *
 * A screen drawn **over** another one is the exception that needs an entry point: an overlay whose destination shows
 * through is not translucent, it is broken. It asks for [castivioBackdrop] by name rather than painting a colour of its
 * own, so the day the ground changes, it changes with it.
 *
 * ## Everything else in the product that fills a region, and why none of it is this
 *
 * | What | Where | Why it is not a page background |
 * |---|---|---|
 * | The letterbox | `PlayerScreen` | What surrounds a picture is black, in every player ever made. |
 * | A fade from black | `CastivioIntro` | A transition, not a ground: its alpha is `1 - appAlpha`, so it *is* the handover to this. |
 * | Scrims and panels | `CastivioDialog`, `LanguagePicker`, `CrashReportSheet` | A dialog sits over a page. It dims what is behind it and lifts a panel above it; neither is a background. |
 * | Badge and subtitle plates | `StateMarks`, `PlayerSubtitles` | A pill behind two words, so the words survive whatever is under them. |
 * | `android:windowBackground` | `app/res/values/themes.xml` | Before Compose exists, and during every activity teardown. It cannot be a composable, so it is a colour resource in this module, kept next to this ground. |
 *
 * Anything not in that table which paints a page is a defect, and `check-invariants.sh` fails the build on the shape
 * it took last time.
 */
@Composable
fun CastivioBackdrop(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().castivioBackdrop()) { content() }
}

/**
 * The ground, behind whatever this is applied to: for an overlay drawn over a destination, which genuinely needs one
 * of its own. Opaque, so it covers what is behind it.
 *
 * A screen that is *not* covering another one should use neither this nor [CastivioBackdrop]: the theme has already
 * put the ground behind it.
 */
@Composable
fun Modifier.castivioBackdrop(): Modifier = background(CastivioTheme.colors.backdrop)
