package com.castivio.feature.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castivio.core.design.components.EmptyState
import com.castivio.core.design.theme.CastivioTheme

/**
 * Voice search (owner, 2026-12-08, `design/mockups/voice-search-ar.png`): the system's own listening window, asked for
 * with the platform's speech intent, and what it heard written into the field as if it had been typed.
 *
 * The app records nothing and sends nothing: the system listens and hands back text. Where the device has nothing that
 * answers the intent -- a box without Google's services -- there is no button at all, and null is returned. Nothing
 * understood, or the window closed, leaves the field as it was, with no message.
 */
@Composable
internal fun rememberVoiceSearch(
    /** The letters it listens in first: see [voiceScriptFor]. */
    primary: VoiceScript = VoiceScript.Latin,
    onHeard: (readings: List<String>, script: VoiceScript) -> Unit,
): VoiceSearch? {
    val context = LocalContext.current
    val available = remember(context) { voiceAvailable(context) }
    val heard by rememberUpdatedState(onHeard)
    // The letters the window now open was asked for, so what it hands back is ordered and judged by them.
    val asked = remember { mutableStateOf(primary) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val script = asked.value
        val alternatives = heardInOrder(result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty(), script)
        if (alternatives.isNotEmpty()) heard(alternatives, script)
    }
    if (!available) return null
    val prompt = stringResource(R.string.voice_search_prompt)
    val locale = LocalConfiguration.current.locales[0]
    // The same window from one drawing to the next, so what is keyed on it -- the retry, and the remote sent to it -- is not
    // made again each time the board is drawn.
    return remember(primary, locale, prompt, launcher) {
        VoiceSearch(primary = primary, canSwitch = hasOtherScript(locale.language)) { script ->
            asked.value = script
            runCatching { launcher.launch(voiceIntent(prompt, listeningLanguage(locale.language, locale.toLanguageTag(), script))) }
        }
    }
}

/**
 * The listening window of one field: [listen] opens it in [primary]'s letters, or in the other ones for the retry a
 * search that found nothing offers -- which only an app in another script than Latin has ([canSwitch]).
 */
internal class VoiceSearch(
    val primary: VoiceScript,
    val canSwitch: Boolean,
    private val open: (VoiceScript) -> Unit,
) {
    fun listen(script: VoiceScript = primary) = open(script)
}

/**
 * The system's listening window for one phrase, in [language] and not in the voice language of the viewer's account
 * (owner, 2026-12-08): channel names are written in Latin letters, and a window listening in Arabic writes them in Arabic
 * ones, which match nothing. A few alternatives are asked for, and where the system can tell the language spoken by
 * itself (Android 14 on) it chooses among French, English and Arabic.
 */
private fun voiceIntent(prompt: String, language: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, VOICE_ALTERNATIVES)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        .apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    arrayListOf(language, FRENCH, ENGLISH, ARABIC).distinct().let { ArrayList(it) },
                )
            }
        }

/** How many readings of the phrase the system is asked for: the holder tries them in order until one finds something. */
private const val VOICE_ALTERNATIVES = 5

/** Whether anything on the device answers the speech intent. Declared in the manifest's queries, so it can be seen. */
private fun voiceAvailable(context: Context): Boolean =
    runCatching {
        context.packageManager.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty()
    }.getOrDefault(false)

/**
 * The microphone at the end of a search field: a round plate the remote can stop on and a thumb can press, ringed while
 * the remote is on it.
 */
@Composable
internal fun VoiceButton(onClick: () -> Unit, size: Dp, modifier: Modifier = Modifier) {
    val colors = CastivioTheme.colors
    val (focused, focusModifier) = rememberFocusFlag()
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (focused) colors.primary else colors.primary.copy(alpha = VOICE_PLATE_ALPHA))
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.focusRing else colors.glassBorderSoft, CircleShape)
            .then(focusModifier)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(VOICE_SEARCH_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Mic,
            contentDescription = stringResource(R.string.voice_search),
            tint = if (focused) colors.onPrimary else colors.primary,
            modifier = Modifier.size(size * VOICE_ICON_OF_PLATE),
        )
    }
}

/** The microphone, for a test to find. */
const val VOICE_SEARCH_TAG = "castivio.search.voice"

private const val VOICE_PLATE_ALPHA = 0.18f
private const val VOICE_ICON_OF_PLATE = 0.6f

/**
 * The retry a board offers where a voice search found nothing (owner, 2026-12-10, `design/mockups/voice-retry-language-ar.png`):
 * the letters it would listen in, and the press that opens the window in them.
 */
internal class VoiceRetry(val script: VoiceScript, val onListen: () -> Unit)

/**
 * The retry the board shows, if any: provided by the screen around its board, read by the board's empty state. None
 * where the last voice search found something, the field says something else, or the app has no other letters.
 */
internal val LocalVoiceRetry = staticCompositionLocalOf<VoiceRetry?> { null }

/** [LocalVoiceRetry]'s value for a screen: the holder's [BrowseViewModel.voiceRetry], opened by its field's [voice]. */
@Composable
internal fun rememberVoiceRetry(model: BrowseViewModel, voice: VoiceSearch?): VoiceRetry? {
    val script = model.voiceRetry.collectAsStateWithLifecycle().value ?: return null
    if (voice == null || !voice.canSwitch) return null
    return remember(script, voice) { VoiceRetry(script) { voice.listen(script) } }
}

/**
 * A voice search that found nothing, where the other letters may (owner, 2026-12-10,
 * `design/mockups/voice-retry-language-ar.png`): it names what was heard, says why it may have missed, and its one
 * action opens the listening window again in the other letters. On a television the remote is sent to it at once, the
 * press the viewer is most likely to want next.
 */
@Composable
internal fun VoiceRetryEmpty(search: String, retry: VoiceRetry) {
    val focus = remember { FocusRequester() }
    val tv = CastivioTheme.device.isTv
    LaunchedEffect(retry, tv) {
        if (!tv) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    val latin = retry.script == VoiceScript.Latin
    EmptyState(
        title = stringResource(R.string.search_none_title, search),
        detail = stringResource(if (latin) R.string.voice_retry_latin_detail else R.string.voice_retry_native_detail),
        actionLabel = stringResource(if (latin) R.string.voice_retry_latin else R.string.voice_retry_native),
        onAction = retry.onListen,
        actionModifier = Modifier.focusRequester(focus).testTag(VOICE_RETRY_TAG),
    )
}

/** The retry's button, for a test to find. */
const val VOICE_RETRY_TAG = "castivio.search.voice.retry"
