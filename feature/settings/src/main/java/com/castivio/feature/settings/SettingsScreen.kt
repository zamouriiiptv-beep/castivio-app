package com.castivio.feature.settings

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castivio.core.design.components.ButtonWeight
import com.castivio.core.design.components.CastivioBackButton
import com.castivio.core.design.components.CastivioButton
import com.castivio.core.design.components.QrPlate
import com.castivio.core.design.components.castivioBodyStyle
import com.castivio.core.design.components.castivioChipStyle
import com.castivio.core.design.components.castivioTitleStyle
import com.castivio.core.design.theme.CastivioMetrics
import com.castivio.core.design.theme.CastivioTheme
import com.castivio.core.design.theme.MotionLevel
import com.castivio.core.design.theme.Radius
import com.castivio.core.design.theme.Spacing
import com.castivio.core.design.theme.castivioBackdrop
import com.castivio.core.design.theme.castivioStage
import com.castivio.core.design.theme.rememberMetrics
import com.castivio.domain.RefreshEvery
import com.castivio.domain.TrackLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A row only a development build draws -- the design board, the device's class -- handed in by the application, which
 * alone knows which build it is. A null [onClick] is a line of information.
 */
data class DeveloperRow(val label: String, val value: String? = null, val onClick: (() -> Unit)? = null)

/**
 * Settings, as `design/mockups/settings-ideas-ar.png` draws it (layout B): one page, two columns of section cards.
 *
 * Only what has no other place, and does something. Theme and language are at the top of Home; the subscriptions and the
 * device are on Home; the player's speed, picture shape, quality, sound and subtitles' look are in its own gear panel; a
 * channel is locked from the channels board. What is here:
 *  - **Player**: the language preferred for the sound and for subtitles, picked from a list over the page. The player takes
 *    the track in that language when a film or channel has one (see `PlayerViewModel.preferLanguages`). And the screen
 *    at the channel's frame rate, automatic or off (see `ScreenRateMatching`).
 *  - **Library**: how often the lists are fetched again by themselves, with when they last arrived. **Hidden items**: bringing back the bouquets and the channels hidden on the channels board, with how many; none
 *    hidden is a line of information with nothing to press.
 *  - **Channel lock**: the lock's password.
 *  - **Application**: the motion level, emptying the pictures' cache (with its size), and About -- the licence screen.
 *  - **Help**: support, the privacy policy and the terms, which are pages of Castivio's site ([SettingsLinks]). A
 *    television opens no link, so each is a QR code a phone scans, with the address written out; a phone opens them.
 *
 * Everything the application owns -- the motion level, the hidden items, the password, the licence -- comes in as values
 * and callbacks; what is Settings' own is [SettingsViewModel]'s.
 */
@Composable
fun SettingsScreen(
    motion: MotionLevel,
    onMotion: (MotionLevel) -> Unit,
    hiddenBouquets: Int,
    hiddenChannels: Int,
    onRestoreBouquets: () -> Unit,
    onRestoreChannels: () -> Unit,
    onChangePin: () -> Unit,
    onAbout: () -> Unit,
    version: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    developerTitle: String? = null,
    developer: List<DeveloperRow> = emptyList(),
    /**
     * The measurement panels are drawn in this build -- a development or a measurement build, never a viewer's
     * (`PerformanceLog.isVisibleIn`): Settings then offers the smoothness panel.
     */
    measuring: Boolean = false,
    model: SettingsViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    // What is open over the page, if anything: a list of languages, or a page of the site. Back closes it first.
    var choosing by rememberSaveable { mutableStateOf<LanguageKind?>(null) }
    var reading by rememberSaveable { mutableStateOf<SitePage?>(null) }
    var smoothness by rememberSaveable { mutableStateOf(false) }
    var fonts by rememberSaveable { mutableStateOf(false) }
    val firstRow = remember { FocusRequester() }
    val tv = CastivioTheme.device.isTv

    BoxWithConstraints(modifier.fillMaxSize().castivioBackdrop()) {
        val m = rememberMetrics(maxWidth, maxHeight)
        val twoColumns = maxWidth >= TWO_COLUMNS_FROM
        // Left out while a page of the site covers it, so the remote cannot wander into rows nobody can see.
        //
        // **One page, two columns** (owner, 2026-12-08, design/mockups/settings-ideas-ar.png, layout B): every setting at
        // once, each section a name in the chosen hue over one card whose rows are parted by hairlines. No side list: the
        // settings are few enough to be seen together, and any of them is one press away. A narrow screen stacks the columns.
        if (reading == null && !smoothness && !fonts) Column(
            Modifier
                .fillMaxSize()
                .castivioStage(m),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            TitleRow(stringResource(R.string.prefs_title), Icons.Rounded.Settings, m, onBack)
            val player: @Composable () -> Unit = {
                Section(stringResource(R.string.prefs_player), m,
                    {
                        SettingRow(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            stringResource(R.string.prefs_audio_language),
                            state.audio?.endonym ?: stringResource(R.string.prefs_audio_original),
                            m,
                            onClick = { choosing = LanguageKind.AUDIO },
                            modifier = Modifier.focusRequester(firstRow),
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.ClosedCaption,
                            stringResource(R.string.prefs_subtitle_language),
                            state.subtitle?.endonym ?: stringResource(R.string.prefs_subtitles_none),
                            m,
                            onClick = { choosing = LanguageKind.SUBTITLE },
                        )
                    },
                    { ScreenRateRow(state.screenRate, model::setScreenRate, m) },
                )
            }
            val library: @Composable () -> Unit = {
                Section(stringResource(R.string.prefs_library), m,
                    { RefreshRow(state.refreshEvery, state.lastRefresh, model::setRefreshEvery, m) },
                    {
                        SettingRow(
                            Icons.AutoMirrored.Rounded.ListAlt,
                            stringResource(R.string.prefs_restore_bouquets),
                            hiddenBouquets.toString(),
                            m,
                            onClick = onRestoreBouquets.takeIf { hiddenBouquets > 0 },
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Tv,
                            stringResource(R.string.prefs_restore_channels),
                            hiddenChannels.toString(),
                            m,
                            onClick = onRestoreChannels.takeIf { hiddenChannels > 0 },
                        )
                    },
                )
            }
            val lock: @Composable () -> Unit = {
                Section(stringResource(R.string.prefs_lock), m,
                    {
                        SettingRow(Icons.Rounded.Key, stringResource(R.string.prefs_change_pin), null, m, onClick = onChangePin)
                    },
                )
            }
            val application: @Composable () -> Unit = {
                Section(stringResource(R.string.prefs_application), m,
                    {
                        MotionRow(motion, onMotion, m)
                    },
                    {
                        val context = LocalContext.current
                        SettingRow(
                            Icons.Rounded.Image,
                            stringResource(R.string.prefs_clear_pictures),
                            state.pictureBytes?.let { Formatter.formatShortFileSize(context, it) },
                            m,
                            onClick = if (state.clearing) null else model::clearPictures,
                            ltrValue = true,
                        )
                    },
                    {
                        SettingRow(Icons.Rounded.Info, stringResource(R.string.prefs_about), version, m, onClick = onAbout, ltrValue = true)
                    },
                    {
                        SettingRow(Icons.Rounded.TextFields, stringResource(R.string.prefs_font_licences), null, m, onClick = { fonts = true })
                    },
                )
            }
            val help: @Composable () -> Unit = {
                Section(stringResource(R.string.prefs_help), m,
                    {
                        SettingRow(Icons.Rounded.HeadsetMic, stringResource(R.string.prefs_support), null, m, onClick = { reading = SitePage.SUPPORT })
                    },
                    {
                        SettingRow(Icons.Rounded.Shield, stringResource(R.string.prefs_privacy), null, m, onClick = { reading = SitePage.PRIVACY })
                    },
                    {
                        SettingRow(Icons.Rounded.Description, stringResource(R.string.prefs_terms), null, m, onClick = { reading = SitePage.TERMS })
                    },
                )
            }
            val extra: @Composable () -> Unit = {
                // A measurement tool, in English like the strips it sits beside: never in a viewer's build.
                if (measuring) {
                    Section(SMOOTHNESS_TITLE, m,
                        {
                            SettingRow(Icons.Rounded.Timeline, SMOOTHNESS_ROW, null, m, onClick = { smoothness = true })
                        },
                    )
                }
                if (developerTitle != null && developer.isNotEmpty()) {
                    Section(developerTitle, m,
                        {
                            developer.forEach { SettingRow(Icons.Rounded.Code, it.label, it.value, m, onClick = it.onClick) }
                        },
                    )
                }
            }
            val page = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .testTag(SETTINGS_PAGE_TAG)
            if (twoColumns) {
                Row(page, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        player(); library(); lock()
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        application(); help(); extra()
                    }
                }
            } else {
                Column(page, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    player(); library(); lock(); application(); help(); extra()
                }
            }
        }
        // The remote starts on the first row, as every screen of the application starts on its first control.
        LaunchedEffect(tv, reading, smoothness, fonts) {
            if (tv && reading == null && !smoothness && !fonts) runCatching { firstRow.requestFocus() }
        }

        choosing?.let { kind ->
            LanguageSheet(
                kind = kind,
                chosen = if (kind == LanguageKind.AUDIO) state.audio else state.subtitle,
                m = m,
                onChoose = { language ->
                    if (kind == LanguageKind.AUDIO) model.setAudio(language) else model.setSubtitle(language)
                    choosing = null
                },
                onClose = { choosing = null },
            )
        }
        reading?.let { page -> SitePageView(page, tv, m, onClose = { reading = null }) }
        if (smoothness) SmoothnessPanel(m, onClose = { smoothness = false })
        if (fonts) FontLicencesView(tv, m, onClose = { fonts = false })
    }
}

/** The two lists of languages a viewer can prefer: the sound's, whose "none" is the original sound, and the subtitles'. */
internal enum class LanguageKind { AUDIO, SUBTITLE }

/** The way back, the screen's mark and its name. */
@Composable
private fun TitleRow(title: String, icon: ImageVector, m: CastivioMetrics, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        CastivioBackButton(
            contentDescription = stringResource(R.string.prefs_back),
            onClick = onBack,
            // The one way back's size (owner, 2026-12-10): the circle every header draws, the touch target the floor's.
            drawnSize = m.backCircle,
        )
        Icon(icon, null, tint = CastivioTheme.colors.onBackground, modifier = Modifier.size(m.fsTitle))
        Text(title, style = castivioTitleStyle(m.fsTitle), color = CastivioTheme.colors.onBackground, maxLines = 1)
    }
}

/**
 * A section: its name in the chosen hue above one card, and its rows on that card parted by hairlines -- the rows carry no
 * frame of their own, so the page reads as a few calm cards rather than a stack of boxes.
 */
@Composable
private fun Section(title: String, m: CastivioMetrics, vararg rows: @Composable () -> Unit) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.md)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            title,
            style = castivioChipStyle(m.fsChip).copy(fontWeight = FontWeight.Bold),
            color = colors.secondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = Spacing.sm),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.homeCardSurface)
                .border(1.dp, colors.glassBorderSoft, shape),
        ) {
            rows.forEachIndexed { index, row ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.glassBorderSoft))
                row()
            }
        }
    }
}

/**
 * One row: its mark, its name, what it is now, and the arrow into it. With nothing to press ([onClick] null) it is a line of
 * information -- quieter, without the arrow, and the remote passes over it.
 */
@Composable
private fun SettingRow(
    icon: ImageVector,
    label: String,
    value: String?,
    m: CastivioMetrics,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    ltrValue: Boolean = false,
) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.sm)
    var focused by remember { mutableStateOf(false) }
    val live = onClick != null
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clip(shape)
            // No frame at rest: the section's card is the frame, and its hairlines part the rows. The remote's row lights.
            .background(if (focused) colors.glassFillStrong else colors.glassFill.copy(alpha = 0f))
            .border(2.dp, if (focused) colors.focusRing else colors.glassFill.copy(alpha = 0f), shape)
            .then(
                if (onClick != null) {
                    Modifier
                        .onFocusChanged { focused = it.isFocused }
                        .clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(
            icon,
            null,
            tint = if (live) colors.onBackgroundVariant else colors.onBackgroundMuted,
            modifier = Modifier.size(ROW_ICON),
        )
        Text(
            label,
            style = castivioBodyStyle(m.fsBody),
            color = if (live) colors.onBackground else colors.onBackgroundMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        value?.let {
            Text(
                it,
                style = castivioBodyStyle(m.fsBody).let { style -> if (ltrValue) style.copy(textDirection = TextDirection.Ltr) else style },
                color = if (live) colors.onBackgroundVariant else colors.onBackgroundMuted,
                maxLines = 1,
            )
        }
        if (live) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                null,
                tint = if (focused) colors.onBackground else colors.onBackgroundVariant,
                modifier = Modifier.size(ROW_ICON),
            )
        }
    }
}

/** The motion level: its name, and its three levels in the row itself; left and right on the remote move between them. */
@Composable
private fun MotionRow(motion: MotionLevel, onMotion: (MotionLevel) -> Unit, m: CastivioMetrics) {
    val colors = CastivioTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(Icons.Rounded.Waves, null, tint = colors.onBackgroundVariant, modifier = Modifier.size(ROW_ICON))
        Text(
            stringResource(R.string.prefs_motion),
            style = castivioBodyStyle(m.fsBody),
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MotionLevel.entries.forEach { level ->
            LevelChip(
                label = stringResource(level.labelRes()),
                selected = level == motion,
                m = m,
                onClick = { onMotion(level) },
            )
        }
    }
}

/**
 * The screen at the channel's frame rate, automatic or off (owner, 2026-12-08): its name, a line on when to turn it off,
 * and the two choices in the row itself, as the motion level has them.
 */
@Composable
private fun ScreenRateRow(on: Boolean, onChange: (Boolean) -> Unit, m: CastivioMetrics) {
    ChoiceRow(
        icon = Icons.Rounded.DesktopWindows,
        title = stringResource(R.string.prefs_screen_rate),
        hint = stringResource(R.string.prefs_screen_rate_hint),
        choices = listOf(
            stringResource(R.string.prefs_screen_rate_auto) to on,
            stringResource(R.string.prefs_screen_rate_off) to !on,
        ),
        onPick = { index -> onChange(index == 0) },
        m = m,
        modifier = Modifier.testTag(SETTINGS_SCREEN_RATE_TAG),
    )
}

/**
 * How often the lists are fetched again by themselves (owner, 2026-12-08, `design/mockups/auto-refresh-ar.png`): its
 * name, when they last arrived, and the four choices in the row itself.
 */
@Composable
private fun RefreshRow(every: RefreshEvery, last: RefreshedAt?, onChange: (RefreshEvery) -> Unit, m: CastivioMetrics) {
    val hint = last?.let {
        if (it.today) stringResource(R.string.prefs_refresh_last_today, it.time)
        else stringResource(R.string.prefs_refresh_last_on, it.date, it.time)
    }
    ChoiceRow(
        icon = Icons.Rounded.Sync,
        title = stringResource(R.string.prefs_refresh),
        hint = hint,
        choices = RefreshEvery.entries.map { stringResource(it.labelRes()) to (it == every) },
        onPick = { index -> onChange(RefreshEvery.entries[index]) },
        m = m,
        modifier = Modifier.testTag(SETTINGS_REFRESH_TAG),
    )
}

private fun RefreshEvery.labelRes(): Int = when (this) {
    RefreshEvery.ON_OPEN -> R.string.prefs_refresh_on_open
    RefreshEvery.DAILY -> R.string.prefs_refresh_daily
    RefreshEvery.WEEKLY -> R.string.prefs_refresh_weekly
    RefreshEvery.MANUAL -> R.string.prefs_refresh_manual
}

/** A setting whose few choices are in its row: its icon, its name over a quiet line, and a chip for each choice. */
@Composable
private fun ChoiceRow(
    icon: ImageVector,
    title: String,
    hint: String?,
    choices: List<Pair<String, Boolean>>,
    onPick: (Int) -> Unit,
    m: CastivioMetrics,
    modifier: Modifier = Modifier,
) {
    val colors = CastivioTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(icon, null, tint = colors.onBackgroundVariant, modifier = Modifier.size(ROW_ICON))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = castivioBodyStyle(m.fsBody),
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hint != null) {
                Text(
                    hint,
                    style = castivioChipStyle(m.fsChip),
                    color = colors.onBackgroundVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        choices.forEachIndexed { index, (label, selected) ->
            LevelChip(label, selected = selected, m = m, onClick = { onPick(index) })
        }
    }
}

@Composable
private fun LevelChip(label: String, selected: Boolean, m: CastivioMetrics, onClick: () -> Unit) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.xs)
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .heightIn(min = CHIP_HEIGHT)
            .clip(shape)
            .background(if (selected) colors.primary else colors.glassFillStrong)
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.focusRing else colors.glassBorderSoft, shape)
            .onFocusChanged { focused = it.isFocused }
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = castivioChipStyle(m.fsChip).copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) colors.onPrimary else colors.onBackgroundVariant,
            maxLines = 1,
        )
    }
}

private fun MotionLevel.labelRes(): Int = when (this) {
    MotionLevel.FULL -> R.string.prefs_motion_full
    MotionLevel.REDUCED -> R.string.prefs_motion_reduced
    MotionLevel.DISABLED -> R.string.prefs_motion_none
}

/**
 * The languages to prefer, as a list over the page at its end edge: "none" first -- the original sound, or no subtitles
 * -- then each language named in itself, the one in use ticked and under the remote when the list opens.
 */
@Composable
private fun LanguageSheet(
    kind: LanguageKind,
    chosen: TrackLanguage?,
    m: CastivioMetrics,
    onChoose: (TrackLanguage?) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val colors = CastivioTheme.colors
    val current = remember { FocusRequester() }
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.scrim)
            // Over the page: a touch outside the list closes it, and nothing underneath is reached.
            .pointerInput(Unit) { detectTapAnywhere(onClose) },
        // At the end edge, as the mockup draws it: the page's titles and first rows stay readable at the start.
        contentAlignment = Alignment.TopEnd,
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .width(SHEET_WIDTH)
                // The page's own ground first: the well alone is see-through, and the rows of the page behind showed
                // through the list (owner, 2026-12-08).
                .background(colors.backdrop)
                .background(colors.surfaceWell)
                .border(1.dp, colors.glassBorder)
                .pointerInput(Unit) { detectTapAnywhere {} }
                .verticalScroll(rememberScrollState())
                .padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                stringResource(if (kind == LanguageKind.AUDIO) R.string.prefs_audio_language else R.string.prefs_subtitle_language),
                style = castivioTitleStyle(m.fsLabel),
                color = colors.onBackground,
            )
            Text(
                stringResource(if (kind == LanguageKind.AUDIO) R.string.prefs_audio_detail else R.string.prefs_subtitle_detail),
                style = castivioBodyStyle(m.fsBody),
                color = colors.onBackgroundMuted,
            )
            val none = stringResource(if (kind == LanguageKind.AUDIO) R.string.prefs_audio_original else R.string.prefs_subtitles_none)
            (listOf<TrackLanguage?>(null) + TrackLanguage.entries).forEach { language ->
                val on = language == chosen
                LanguageOption(
                    label = language?.endonym ?: none,
                    on = on,
                    m = m,
                    onClick = { onChoose(language) },
                    modifier = if (on) Modifier.focusRequester(current) else Modifier,
                )
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { current.requestFocus() } }
}

@Composable
private fun LanguageOption(label: String, on: Boolean, m: CastivioMetrics, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.sm)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clip(shape)
            .background(if (on) colors.selectedFill else colors.glassFill)
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.focusRing else colors.glassFill.copy(alpha = 0f), shape)
            .onFocusChanged { focused = it.isFocused }
            .semantics { selected = on }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = castivioBodyStyle(m.fsBody).copy(textDirection = TextDirection.Content),
            color = colors.onBackground,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (on) Icon(Icons.Rounded.Check, null, tint = colors.primary, modifier = Modifier.size(ROW_ICON))
    }
}

/**
 * A page of Castivio's site. On a television, its QR code to scan with a phone, and the address -- and for support, the
 * e-mail -- written out beside it. On a phone, a button that opens the browser, and for support one that opens the mail
 * application.
 */
@Composable
private fun SitePageView(page: SitePage, tv: Boolean, m: CastivioMetrics, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val colors = CastivioTheme.colors
    val uri = LocalUriHandler.current
    val title = stringResource(
        when (page) {
            SitePage.SUPPORT -> R.string.prefs_support
            SitePage.PRIVACY -> R.string.prefs_privacy
            SitePage.TERMS -> R.string.prefs_terms
        },
    )
    val icon = when (page) {
        SitePage.SUPPORT -> Icons.Rounded.HeadsetMic
        SitePage.PRIVACY -> Icons.Rounded.Shield
        SitePage.TERMS -> Icons.Rounded.Gavel
    }
    val detail = stringResource(if (page == SitePage.SUPPORT) R.string.prefs_support_detail else R.string.prefs_on_site)
    Column(
        Modifier
            .fillMaxSize()
            .castivioBackdrop()
            .pointerInput(Unit) { detectTapAnywhere {} }
            .castivioStage(m)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        TitleRow(title, icon, m, onClose)
        val shape = RoundedCornerShape(Radius.lg)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.glassFill)
                .border(1.dp, colors.glassBorderSoft, shape)
                .padding(Spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxl),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tv) QrSymbol(page.url, QR_SIDE)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                if (tv) {
                    Text(stringResource(R.string.prefs_scan), style = castivioTitleStyle(m.fsLabel), color = colors.onBackground)
                    Text(detail, style = castivioBodyStyle(m.fsBody), color = colors.onBackgroundVariant)
                    Address(Icons.Rounded.Language, SettingsLinks.shown(page.url), m)
                    if (page == SitePage.SUPPORT) Address(Icons.Rounded.Email, SettingsLinks.EMAIL, m)
                } else {
                    Text(detail, style = castivioBodyStyle(m.fsBody), color = colors.onBackgroundVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        CastivioButton(
                            text = stringResource(R.string.prefs_open_browser),
                            onClick = { runCatching { uri.openUri(page.url) } },
                            weight = ButtonWeight.Primary,
                            icon = Icons.Rounded.Language,
                        )
                        if (page == SitePage.SUPPORT) {
                            CastivioButton(
                                text = SettingsLinks.EMAIL,
                                onClick = { runCatching { uri.openUri(SettingsLinks.MAIL) } },
                                icon = Icons.Rounded.Email,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The licences of the typefaces Castivio carries, in full (`RELEASE_CHECKLIST.md`, owner 2026-12-03).
 *
 * IBM Plex Sans, IBM Plex Sans Arabic and Inter are under the SIL Open Font License 1.1, which lets them be bundled in a
 * commercial application only if the licence text travels with it: these are those texts, unaltered, read from the raw
 * resources this module carries (copies of `core/design/licenses/`). English, as the licences are written: a translation
 * would not be the licence. A paragraph at a time, each one a stop for the remote, so a television can scroll through them.
 */
@Composable
private fun FontLicencesView(tv: Boolean, m: CastivioMetrics, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val colors = CastivioTheme.colors
    val context = LocalContext.current
    val families = remember { FONT_LICENCES }
    // Read off the main thread, once: three files of a few kilobytes.
    val texts by produceState<List<Pair<String, List<String>>>>(emptyList(), context) {
        value = withContext(Dispatchers.IO) {
            families.map { (name, raw) ->
                val text = context.resources.openRawResource(raw).bufferedReader().use { it.readText() }
                name to text.split(PARAGRAPH).map(String::trim).filter(String::isNotEmpty)
            }
        }
    }
    val first = remember { FocusRequester() }
    Column(
        Modifier
            .fillMaxSize()
            .castivioBackdrop()
            .pointerInput(Unit) { detectTapAnywhere {} }
            .castivioStage(m)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        TitleRow(stringResource(R.string.prefs_font_licences), Icons.Rounded.TextFields, m, onClose)
        texts.forEachIndexed { index, (name, paragraphs) ->
            Text(
                name,
                style = castivioTitleStyle(m.fsLabel).copy(textDirection = TextDirection.Ltr),
                color = colors.onBackground,
                modifier = Modifier.padding(top = if (index == 0) 0.dp else Spacing.lg),
            )
            paragraphs.forEachIndexed { at, paragraph ->
                Text(
                    paragraph,
                    style = castivioBodyStyle(m.fsBody).copy(textDirection = TextDirection.Ltr),
                    color = colors.onBackgroundVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (index == 0 && at == 0) Modifier.focusRequester(first) else Modifier)
                        // Read, not pressed: a stop for the remote, so the page scrolls under it.
                        .focusable(),
                )
            }
        }
    }
    LaunchedEffect(tv, texts.isNotEmpty()) { if (tv && texts.isNotEmpty()) runCatching { first.requestFocus() } }
}

/** The typefaces Castivio carries and their licences, in the order the About page lists them. */
private val FONT_LICENCES = listOf(
    "IBM Plex Sans" to R.raw.licence_plex_sans,
    "IBM Plex Sans Arabic" to R.raw.licence_plex_sans_arabic,
    "Inter" to R.raw.licence_inter,
)

/** A blank line between two paragraphs of a licence. */
private val PARAGRAPH = Regex("""\n\s*\n""")

/** An address written out to be typed or read: what a viewer who will not scan has. */
@Composable
private fun Address(icon: ImageVector, text: String, m: CastivioMetrics) {
    val colors = CastivioTheme.colors
    val shape = RoundedCornerShape(Radius.sm)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clip(shape)
            .background(colors.glassFill)
            .border(1.dp, colors.glassBorderSoft, shape)
            // Read, not pressed: the remote may still rest on it, so the address can be read under the focus.
            .focusable()
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(icon, null, tint = colors.secondary, modifier = Modifier.size(ROW_ICON))
        Text(
            text,
            style = castivioTitleStyle(m.fsLabel).copy(textDirection = TextDirection.Ltr),
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A page's QR code on the shared white plate (`QrPlate`), at the size the screen gives it. */
@Composable
private fun QrSymbol(url: String, side: Dp) {
    val pixels = with(LocalDensity.current) { side.roundToPx() }
    val code = remember(url, pixels) { siteQrBitmap(url, pixels).asImageBitmap() }
    QrPlate(code = code, plate = side, padding = Spacing.md)
}

/** Takes every tap in this area: to close what is open over the page, or ([onTap] doing nothing) to keep it from the page. */
private suspend fun PointerInputScope.detectTapAnywhere(onTap: () -> Unit) {
    detectTapGestures(onTap = { onTap() })
}

/** The page's scrolling column, for a test to find and scroll. */
const val SETTINGS_PAGE_TAG = "castivio.settings.page"

/** The row of the screen's rate matching, for a test to find. */
const val SETTINGS_SCREEN_RATE_TAG = "castivio.settings.screen_rate"

/** The row of the lists' automatic refresh, for a test to find. */
const val SETTINGS_REFRESH_TAG = "castivio.settings.refresh"

private val ROW_HEIGHT: Dp = 48.dp

/** From this width the page is two columns; below it, the sections stack in one. */
private val TWO_COLUMNS_FROM: Dp = 600.dp

private val CHIP_HEIGHT: Dp = 36.dp
private val ROW_ICON: Dp = 20.dp
private val SHEET_WIDTH: Dp = 360.dp
private val QR_SIDE: Dp = 220.dp
