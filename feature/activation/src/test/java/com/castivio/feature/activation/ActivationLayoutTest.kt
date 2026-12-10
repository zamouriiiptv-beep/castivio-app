package com.castivio.feature.activation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
// DpRect carries its height as an extension property in this package, not as a
// member, so without this import the bounds have no size to read -- a small
// irony in a file whose whole subject is elements with no size.
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.domain.activation.ActivationUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every mandatory element of the activation screen is on screen, at a real size.
 *
 * ## Why this exists
 *
 * The entire middle band of this screen — address, device key, both copy
 * controls, Add playlist, Refresh, the status line, the QR and its caption —
 * measured **zero** on a real phone, and shipped. The screen rendered as a header
 * sitting directly on the legal line.
 *
 * Every gate the project had stayed green while that was true:
 *
 * - It compiled. Nothing about the bug is a type error.
 * - The strings resolved in all 39 locales. The text was fine; it had no height.
 * - The HTML mockup measured 27/27 and 96/96 — **and could never have caught
 *   this**, because it measures a different layout engine. `flex: 1 1 auto`
 *   works in the mockup because the flex container has a definite height. The
 *   Compose equivalent, `weight(1f)`, divides *remaining* space, and the screen
 *   had been composed inside a vertically scrolling column, where the height
 *   constraint is infinite and there is no remaining space to divide.
 *
 * The lesson is narrow and worth keeping: **a mockup measurement is a claim about
 * the design, never a claim about the implementation.** Only Compose can be asked
 * what Compose placed.
 *
 * ## What this file had to fix about itself first
 *
 * The first version of this gate was wrong in two ways, and both are the same
 * mistake as the bug it was written to catch — measuring something adjacent to
 * the thing being claimed.
 *
 * 1. **It measured the wrong window.** It let Robolectric's default activity
 *    decide the height, and that activity keeps a 48dp navigation bar. Castivio
 *    calls `enableEdgeToEdge`, so the real screen has no such bar and the gate was
 *    testing a phone 48dp shorter than any Castivio ships to. The frame is now
 *    stated in [Frame] and applied with `requiredSize`, so the size under test is
 *    a decision in this file rather than a property of the harness.
 * 2. **It measured the wrong node.** `Add playlist` finds the label inside the
 *    button. A label keeps its line height while the control around it is crushed,
 *    so "placed, 1dp or more" passed a button too small to press. The fixed-size
 *    controls are asserted against [MIN_TARGET] through their own tags now.
 *
 * ## What it does not claim, and cannot
 *
 * **Anything that depends on the size of text.** Robolectric does not lay text
 * out: every `Text` here measures 35.0dp tall whatever its declared style — the
 * 32dp headline, the 20dp legal line and the 18dp overline all identical — and
 * `GraphicsMode.NATIVE` was tried, changes nothing, and is not left switched on
 * to imply otherwise. Widths are worse still; the title comes back 21dp wide.
 *
 * That inflates the identity column by about 40dp, which is more than the margin
 * the shortest frame has, so **fit is not assertable here** and the two action
 * buttons cannot be held to a touch target in this file — they are what a squeezed
 * column crushes first, and the squeeze would be the harness's. That claim lives
 * in `ActivationBudgetTest`, which computes the same column from the same
 * [Metrics] and the line heights `CastivioType` declares, on the JVM, where the
 * numbers are the device's.
 *
 * What is left here is the claim worth having and the one that failed on a real
 * phone: **Compose places every mandatory element, and none of them is zero.**
 * Appearance stays a device question — `design/activation-spec.md` §12.0 keeps
 * this as one gate among several.
 */
@RunWith(RobolectricTestRunner::class)
// Deliberately larger than every frame in [Frame], and deliberately not equal to
// any of them. The qualifiers configure the *resource table* -- orientation, and
// `television` for the set the TV draws from -- and nothing else. The size under
// test comes from `requiredSize`, so a window big enough to contain any frame
// means no composition is ever clipped by the harness, and nobody reading this
// can mistake a qualifier for the device being tested.
@Config(qualifiers = "w1280dp-h800dp-land")
class ActivationLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `every mandatory element is placed on a landscape phone`() {
        compose.setContent { Screen(Frame.Phone) }
        compose.assertActivationIsWhole(Frame.Phone)
    }

    @Config(qualifiers = "w1280dp-h800dp-land-television")
    @Test
    fun `every mandatory element is placed on a television`() {
        compose.setContent { Screen(Frame.Television) }
        compose.assertActivationIsWhole(Frame.Television, television = true)
    }

    /** The shortest phone Castivio ships to, where the band has least to spare. */
    @Test
    fun `every mandatory element is placed on the shortest phone`() {
        compose.setContent { Screen(Frame.ShortPhone) }
        compose.assertActivationIsWhole(Frame.ShortPhone)
    }

    /**
     * The band claims real height, not a few stray dp.
     *
     * Stated as its own assertion because it is the specific thing that broke: a
     * band between two hairlines that is 0dp tall is a band that is not there.
     */
    @Test
    fun `the field band takes the height the header and footer leave`() {
        compose.setContent { Screen(Frame.Phone) }
        val field = compose.onNodeWithTag(ActivationTags.FIELD).getUnclippedBoundsInRoot()
        assertTrue(
            "the field band is ${field.height}, which is not a band",
            field.height > 150.dp,
        )
    }

    /** Each of the three kinds opens its own form (owner, 2026-12-08). */
    @Test
    fun `the three kinds each go where they say`() {
        val pressed = mutableListOf<String>()
        compose.setContent {
            CastivioTheme {
                Stage(Frame.Phone) {
                    MacActivationScreen(
                        identity = restingIdentity(),
                        onPlaylistUrl = { pressed += "m3u" },
                        onXtream = { pressed += "xtream" },
                        onPortal = { pressed += "stalker" },
                        onRefresh = { pressed += "refresh" },
                        onCopied = {},
                        onOpenLanguage = { pressed += "language" },
                        onExit = { pressed += "exit" },
                    )
                }
            }
        }
        compose.onNodeWithTag(ActivationTags.ACT_M3U).performClick()
        compose.onNodeWithTag(ActivationTags.ACT_XTREAM).performClick()
        compose.onNodeWithTag(ActivationTags.ACT_STALKER).performClick()
        compose.onNodeWithTag(ActivationTags.ACT_EXIT).performClick()
        compose.waitForIdle()
        assertEquals(listOf("m3u", "xtream", "stalker", "exit"), pressed)
    }

    /**
     * The gate itself, checked against the bug it exists for.
     *
     * A regression test that has only ever passed is not evidence of anything —
     * that is precisely the position the HTML measurements were in. So the
     * original defect is reconstructed here, through the real container, by asking
     * [ActivationSurface] for the frame the **forms** use. That is not a
     * hypothetical: it is the frame the address screen was wrongly given, and the
     * assertion helper is required to **fail** in it.
     *
     * If someone makes this test pass, the helper has stopped detecting a missing
     * band and needs fixing before it is trusted again.
     */
    @Test
    fun `the gate fails when the screen is given the scrolling form frame`() {
        compose.setContent {
            CastivioTheme {
                Stage(Frame.Phone) {
                    ActivationSurface(fixedViewport = false) { ActivationScreenUnderTest() }
                }
            }
        }
        val failed = runCatching { compose.assertActivationIsWhole(Frame.Phone) }.isFailure
        if (!failed) {
            fail(
                "The screen was composed in the scrolling form frame -- the exact " +
                    "arrangement that made the middle band measure 0dp on a real device " +
                    "-- and the gate reported it whole. The gate is broken.",
            )
        }
    }
}

/**
 * The three sizes the design was drawn at, in dp of usable screen.
 *
 * **Usable, meaning all of it.** `:app` calls `enableEdgeToEdge`, so activation
 * gets the whole display; these are not "screen minus the system bars". Reading
 * the size off Robolectric's default activity instead is what had this file
 * testing a 312dp-tall phone against a design drawn for 360.
 */
private enum class Frame(val width: Dp, val height: Dp) {
    /** The reference frame the mockup is measured at, and the reviewed device. */
    Phone(873.dp, 393.dp),

    /** The shortest Castivio ships to. The band has about 9dp to spare here. */
    ShortPhone(800.dp, 360.dp),

    Television(960.dp, 540.dp),
}

/**
 * The screen in the container the device actually builds around it.
 *
 * Composing `MacActivationScreen` into a bare `Box` is what the first version of
 * this file did, and it would have passed on the day the bug shipped: the screen
 * was never the broken part. [ActivationSurface] was, and the frame it hands out
 * is decided by [isFixedViewport], so both are in the path under test here rather
 * than assumed correct around it.
 */
@Composable
private fun Screen(frame: Frame, identity: MutableState<ActivationIdentityState>? = null) {
    CastivioTheme {
        Stage(frame) {
            ActivationSurface(
                fixedViewport = isFixedViewport(ActivationUiState(), ActivationStep.Mac),
            ) {
                ActivationScreenUnderTest(identity)
            }
        }
    }
}

/**
 * A window of a stated size.
 *
 * `requiredSize` rather than `size`: the point is to impose the frame on the
 * composition whatever the harness would otherwise have offered, which is the
 * whole correction being made here.
 */
@Composable
private fun Stage(frame: Frame, content: @Composable () -> Unit) {
    Box(Modifier.requiredSize(frame.width, frame.height)) { content() }
}

/**
 * The screen with a resolved identity, as a device shows it.
 *
 * Not the view model: this is a test about layout, and a state holder that reads
 * a keystore would make it a test about two things.
 */
@Composable
private fun ActivationScreenUnderTest(state: MutableState<ActivationIdentityState>? = null) {
    MacActivationScreen(
        identity = state?.value ?: restingIdentity(),
        onPlaylistUrl = {},
        onXtream = {},
        onPortal = {},
        onRefresh = {},
        onCopied = {},
        onOpenLanguage = {},
        onExit = {},
    )
}

/** A device that has resolved its identity and has nothing to say yet. */
private fun restingIdentity() = ActivationIdentityState(
    address = "2F:19:EB:20:44:7C",
    deviceKey = "482731",
    qr = activationQrBitmap(256),
    // A trial with days on it, because the chip is only composed when there is
    // one -- and this file's job is to check that everything §14 requires is
    // placed, which means handing it a state where all of it exists.
    trialDaysRemaining = 7,
    licenceBadge = LicenceBadge.Trial(7, endsAtMs = 1_827_000_000_000L),
)

/**
 * Large enough to press, which is the only size a control is allowed to be.
 *
 * `Sizing.minTouchTarget` is 48dp and the television draws bigger, so one floor
 * serves every frame. It applies to the controls whose size is fixed by a
 * modifier -- the two copy boxes -- and deliberately not to anything a squeezed
 * column can crush, because in this harness the squeeze is the harness. See the
 * note on the actions row.
 */
private val MIN_TARGET = 48.dp

/**
 * Everything §14 of the approved contract requires, present and at a real size.
 *
 * Collected rather than asserted one at a time, so a failure names every missing
 * element instead of the first one — when a whole band goes, that is the
 * difference between "the QR is missing" and "the band is missing".
 */
private fun ComposeContentTestRule.assertActivationIsWhole(
    /**
     * The surface the screen was actually composed into — the `requiredSize` box, not
     * the `@Config` qualifier, which configures only the resource table.
     *
     * It has to be a parameter now. Every size on this screen is derived from the
     * surface, so an assertion about a drawn size has to be computed from the same
     * surface the drawing was given; taking it from the qualifier compares a screen
     * drawn at 393dp against numbers computed for 800, which is the same class of
     * fault as reading a height 48dp short of the display and landing on the wrong
     * row of a table.
     */
    frame: Frame,
    television: Boolean = false,
) {
    val missing = mutableListOf<String>()

    fun check(what: String, finder: () -> Unit) {
        runCatching(finder).onFailure {
            missing += "$what — ${it.message?.lineSequence()?.firstOrNull().orEmpty()}"
        }
    }

    fun placed(what: String, min: Dp = 1.dp, node: () -> SemanticsNodeInteraction) = check(what) {
        val bounds = node().getUnclippedBoundsInRoot()
        // Both dimensions in the message even though only height is asserted: a
        // node with zero *width* reports a degenerate rectangle, whose height
        // reads zero too, and telling those two cases apart from a CI log is the
        // difference between one round trip and four.
        if (bounds.height < min) {
            error("placed ${bounds.width} x ${bounds.height}, wanted height >= $min")
        }
    }

    fun byText(what: String, text: String, min: Dp = 1.dp) =
        placed(what, min) { onNodeWithText(text, substring = true) }

    /** The whole text and nothing else: the welcome line on a television says "Add your playlist" inside a sentence. */
    fun byWholeText(what: String, text: String, min: Dp = 1.dp) =
        placed(what, min) { onNodeWithText(text) }

    fun byDescription(what: String, description: String, min: Dp = 1.dp) =
        placed(what, min) { onNodeWithContentDescription(description, substring = true) }

    fun byTag(what: String, tag: String, min: Dp = 1.dp) =
        placed(what, min) { onNodeWithTag(tag) }

    // The sizes that decide everything else, printed whether or not anything
    // fails. Working out why an element measured zero without knowing what the
    // band and the columns measured is guesswork, and guesswork here costs a
    // seven-minute round trip each time.
    fun size(tag: String) = runCatching {
        onNodeWithTag(tag).getUnclippedBoundsInRoot().let { "${it.width} x ${it.height}" }
    }.getOrElse { "absent" }
    fun textSize(text: String) = runCatching {
        onNodeWithText(text, substring = true).getUnclippedBoundsInRoot()
            .let { "${it.width} x ${it.height}" }
    }.getOrElse { "absent" }
    println(
        "activation bands — stage ${size(ActivationTags.STAGE)} | " +
            "header ${size(ActivationTags.HEADER)} | " +
            "field ${size(ActivationTags.FIELD)} | " +
            "footer ${size(ActivationTags.FOOTER)}",
    )
    println(
        "activation inside — identity ${size(ActivationTags.IDENTITY)} | " +
            "code ${size(ActivationTags.CODE_ZONE)} | " +
            "mac ${size(ActivationTags.MAC_CAPSULE)} | " +
            "key ${size(ActivationTags.KEY_CAPSULE)} | " +
            "stalker ${size(ActivationTags.ACT_STALKER)} | " +
            "qr ${size(ActivationTags.QR)}",
    )
    println(
        "activation text — title ${textSize("Set up a viewing source")} | " +
            "legal ${textSize("Castivio is a multimedia player")}",
    )

    // The three bands first. A band with no height is the failure this file
    // exists for, and naming it first makes the report read the way the screen
    // broke.
    val target = if (television) 56.dp else MIN_TARGET
    byTag("the field band", ActivationTags.FIELD, min = 150.dp)
    byTag("the identifiers", ActivationTags.IDENTITY)
    byTag("the send card", ActivationTags.CODE_ZONE, min = 100.dp)

    byTag("the MAC address", ActivationTags.MAC_CAPSULE)
    byTag("the device key", ActivationTags.KEY_CAPSULE)
    byText("the MAC label", "Mac")
    byText("the device key label", "Device key")
    byDescription("the MAC address, spoken", "MAC address 2F 19 EB 20 44 7C")
    // A television has nothing to paste into, so it draws no copy buttons (owner, 2026-12-08).
    if (!television) {
        byDescription("the copy-MAC control", "Copy MAC address", min = MIN_TARGET)
        byDescription("the copy-key control", "Copy device key", min = MIN_TARGET)
    }

    byText("the screen's name", "Set up a viewing source")
    byTag("Refresh", ActivationTags.ACT_REFRESH, min = target)
    byTag("Language", ActivationTags.ACT_LANGUAGE, min = target)
    byTag("Exit", ActivationTags.ACT_EXIT, min = target)

    byWholeText("the heading", "Add your playlist")
    byTag("the M3U kind", ActivationTags.ACT_M3U, min = target)
    byTag("the Xtream kind", ActivationTags.ACT_XTREAM, min = target)
    byTag("the Stalker kind", ActivationTags.ACT_STALKER, min = target)
    byTag("the page a subscription is sent from", ActivationTags.SITE)
    byTag("the licence card", ActivationTags.TRIAL)
    byText("the licence card's state", "Trial")
    byText("the trial's days", "7 days left")

    byText("the send card's title", "Activate it from your phone")
    byTag("the QR fixture", ActivationTags.QR, min = 100.dp)
    byTag("the send address", ActivationTags.ADDRESS)

    byTag("the legal line", ActivationTags.FOOTER)

    if (missing.isNotEmpty()) {
        val report = "The approved activation composition is incomplete. " +
            "${missing.size} mandatory element(s) missing or not placed:\n  " +
            missing.joinToString("\n  ")
        // Printed as well as thrown: Gradle's console gives the exception type and
        // a line number and puts the message in an HTML report nobody on a CI
        // runner can open.
        println(report)
        fail(report)
    }
}
