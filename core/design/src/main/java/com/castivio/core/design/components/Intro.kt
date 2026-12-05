package com.castivio.core.design.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.castivio.core.design.theme.CastivioType

/* =============================================================================
   Castivio's startup mark: 1.2 seconds, silent, and the same on every screen.

   ## It lives in :core:design rather than in :app

   Because it is the brand, and the brand belongs to the design system.
   Everything it draws — the wordmark's gradient and the type — is a design decision, and invariants 1 and 2 say those
   live in one module. `:app` composes it and decides *when*; it does not decide
   what violet is.

   ## Approved as a rendered film, so it is reproduced as one

   The timeline was signed off frame by frame at 1920×1080/60. [introFrame] is
   that film as arithmetic — pure, so every number in it can be checked without
   a device — and [CastivioIntro] only draws what it returns.

   ## No sound

   Deliberate and final. Castivio's startup makes no noise: there is no asset,
   no player, and nothing that asks the audio system for anything.
   ========================================================================== */

/** The mark arrives. */
private const val ENTER_FROM = 200L
private const val ENTER_TO = 800L

/** …and is legible before it has finished settling, which is the point. */
private const val OPACITY_MS = 420L

/** Into the application. */
private const val HANDOVER_FROM = 2100L
private const val HANDOVER_TO = 2300L

/** The whole of it. Nothing composes after this. */
const val INTRO_MS = HANDOVER_TO

/**
 * Material 3's emphasised-decelerate. Fast out, long settle — the shape that
 * makes the mark read as *arriving* rather than as *growing*, and the one Apple,
 * Material and the PlayStation boot all share.
 */
private val Decelerate = CubicBezierEasing(0.05f, 0.70f, 0.10f, 1.00f)

/** The handover, which is a crossfade and wants to be even at both ends. */
private val Smooth = CubicBezierEasing(0.40f, 0.00f, 0.20f, 1.00f)

/**
 * Where every animated property is at a given moment. Alphas arrive already clamped to 0..1.
 *
 * The violet glow that stood behind the word is gone (owner, 2026-12-05): the name alone, clean, on black -- above all on a large
 * screen, where the field was a lit cloud around it.
 */
data class IntroFrame(
    val markAlpha: Float,
    val markScale: Float,
    val appAlpha: Float,
) {
    /** True once there is nothing left drawn over the application. */
    val finished: Boolean get() = appAlpha >= 1f
}

private fun span(t: Long, from: Long, to: Long): Float =
    ((t - from).toFloat() / (to - from).toFloat()).coerceIn(0f, 1f)

/**
 * The film, as arithmetic. Pure: no clock, no composition, no device.
 *
 * [elapsedMs] is clamped to the film's length first. `withFrameNanos` does not
 * promise to land on the film's end — a dropped frame delivers 16ms past it — and the
 * clamp keeps the last frame the same however busy the device was.
 */
fun introFrame(elapsedMs: Long): IntroFrame {
    val t = elapsedMs.coerceIn(0L, INTRO_MS)
    val arriving = Decelerate.transform(span(t, ENTER_FROM, ENTER_FROM + OPACITY_MS))
    val settling = Decelerate.transform(span(t, ENTER_FROM, ENTER_TO))
    val out = Smooth.transform(span(t, HANDOVER_FROM, HANDOVER_TO))

    return IntroFrame(
        markAlpha = (arriving * (1f - out)).coerceIn(0f, 1f),
        markScale = 0.96f + 0.04f * settling,
        appAlpha = out,
    )
}

/**
 * The mark, over whatever is behind it, until it is done.
 *
 * @param onFinished called once, when the handover completes. The caller stops
 *   composing this; it does not hide itself, because a transparent full-screen
 *   `Box` still eats every touch that lands on it.
 */
@Composable
fun CastivioIntro(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    var elapsed by remember { mutableLongStateOf(0L) }

    // Driven off the frame clock rather than three `Animatable`s, because the
    // timeline is three properties on three curves: a single elapsed time keeps
    // them exactly as coupled as the approved film had them, and cannot drift
    // apart the way separate animations can.
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (elapsed < INTRO_MS) {
            elapsed = (withFrameNanos { it } - start) / 1_000_000L
        }
        onFinished()
    }

    val frame = introFrame(elapsed)

    // Pinned left-to-right. The wordmark is a Latin lockup and does not mirror
    // in Arabic, and pinning it is also what lets the optical centring below be
    // a start-ward offset with an unambiguous direction.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier
                .fillMaxSize()
                // The application shows through as the black clears. `1 - appAlpha`
                // rather than a second animation, so the two halves of the
                // handover can never disagree about where they are.
                .background(Color.Black.copy(alpha = 1f - frame.appAlpha))
                // Announced as nothing at all: a screen reader has no use for a
                // logo that is gone in a second, and reading the wordmark aloud
                // would delay the first announcement that matters.
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            // The composition is preserved by scaling off the frame's width. The
            // approved film is 1920 wide, so the mark takes the same share of any
            // screen it takes there — which is the part of this design that has
            // to survive a phone, unlike its pixel sizes.
            val k = maxWidth / REFERENCE_WIDTH

            Wordmark(frame = frame, k = k)
        }
    }
}

@Composable
private fun Wordmark(frame: IntroFrame, k: Float) {
    val density = LocalDensity.current
    val size = MARK_SIZE * k
    val tracking = MARK_TRACKING * k

    Text(
        text = MARK,
        style = CastivioType.displayLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = with(density) { size.toSp() },
            lineHeight = with(density) { size.toSp() },
            letterSpacing = with(density) { tracking.toSp() },
            brush = Brush.horizontalGradient(MARK_COLOURS),
        ),
        maxLines = 1,
        modifier = Modifier
            // Tracking is applied after the last glyph as well as between them,
            // so a centred run sits half a gap to the left of true centre. Half
            // the tracking back is what puts it where the eye expects it.
            .offset(x = tracking / 2f)
            // One layer for both, rather than `scale` then `alpha`: two layers
            // composite twice, and the mark is the one thing on screen.
            .graphicsLayer {
                scaleX = frame.markScale
                scaleY = frame.markScale
                alpha = frame.markAlpha
            },
    )
}

/** The frame the film was approved at. Everything scales off its width. */
private val REFERENCE_WIDTH = 1920.dp

/**
 * The mark as data, so a second surface can draw it without defining it again.
 *
 * The startup is no longer the only place Castivio signs its name — the source
 * choice puts the word in its corner — and the failure mode when two surfaces
 * each keep their own copy is not that one is wrong the day it is written. It is
 * that one of them is corrected later. Invariant 1 already forbids a feature
 * from spelling a colour out; this is the other half of the same rule, which is
 * that the thing being reused has to exist somewhere to be reused.
 *
 * Deliberately not a composable. [CastivioIntro] animates its draw across a
 * 1.2-second timeline and a corner mark is a static line of type; what the two
 * share is the definition, not the drawing, and a shared composable here would
 * be a second declaration of something that only looks like one component.
 *
 * The size is not here for the same reason: it is the one part that is genuinely
 * local. 104dp when the mark is the whole screen, 11sp when it is a corner.
 */
object CastivioMark {
    const val TEXT: String = "CASTIVIO"

    /** Violet into azure — the wordmark's fill everywhere Castivio draws it. */
    val colours: List<Color> = listOf(Color(0xFF9B6BFF), Color(0xFF4C9BFF))

    /**
     * Tracking as a fraction of the size, which is what makes it portable.
     *
     * The startup draws 26dp of it at 104dp. A corner mark at 11sp wants the
     * same *proportion* and not the same number of pixels, so the ratio is what
     * is written down and each caller multiplies by its own size.
     */
    const val TRACKING_RATIO: Float = 0.25f
}

private val MARK_SIZE = 104.dp

/** 104 × 0.25 = the 26dp this file has always tracked at, now stated as the ratio. */
private val MARK_TRACKING = MARK_SIZE * CastivioMark.TRACKING_RATIO
private const val MARK = CastivioMark.TEXT
private val MARK_COLOURS = CastivioMark.colours
