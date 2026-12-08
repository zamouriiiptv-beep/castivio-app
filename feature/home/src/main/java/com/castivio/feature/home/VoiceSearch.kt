package com.castivio.feature.home

import android.app.Activity
import android.content.Context
import android.content.Intent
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
internal fun rememberVoiceSearch(onHeard: (String) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val available = remember(context) { voiceAvailable(context) }
    val heard by rememberUpdatedState(onHeard)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!text.isNullOrEmpty()) heard(text)
    }
    if (!available) return null
    val prompt = stringResource(R.string.voice_search_prompt)
    return { runCatching { launcher.launch(voiceIntent(prompt)) } }
}

/** The system's listening window, in the device's language, for one phrase. */
private fun voiceIntent(prompt: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)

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
