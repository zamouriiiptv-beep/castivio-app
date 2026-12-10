package com.castivio.feature.home

import com.castivio.domain.MediaKind

/**
 * Which letters the listening window writes what it hears in (owner, 2026-12-10, `design/mockups/voice-retry-language-ar.png`).
 *
 * [Latin] is a language written in Latin letters, as channel names and the world's film titles are; [Native] is the
 * app's own language, as a show the provider titled in Arabic is. Where the app is itself in Latin letters the two are
 * the same language, and there is nothing to try again in.
 */
enum class VoiceScript {
    Latin,
    Native,
    ;

    /** The other one: what the retry offers after a reading in this one found nothing. */
    val other: VoiceScript get() = if (this == Latin) Native else Latin
}

/**
 * What a section listens in first: the channels and the radio in Latin letters, the names their providers give them;
 * the films and the shows in the app's own, the only letters a title written in Arabic can be matched with.
 */
internal fun voiceScriptFor(kind: MediaKind): VoiceScript = when (kind) {
    MediaKind.MOVIE, MediaKind.SERIES -> VoiceScript.Native
    else -> VoiceScript.Latin
}

/**
 * The language the listening window is asked to hear in (owner, 2026-12-08): for [VoiceScript.Latin], the app's own where
 * it is written in Latin letters; French where the app is in Arabic, Persian or Urdu -- the language its viewers name
 * their channels in most -- and English where it is in another script. For [VoiceScript.Native], the app's own. Pure, so
 * it is tested without a device.
 */
internal fun listeningLanguage(appLanguage: String, appLanguageTag: String, script: VoiceScript = VoiceScript.Latin): String =
    when {
        script == VoiceScript.Native -> appLanguageTag
        appLanguage in FRENCH_FOR -> FRENCH
        appLanguage in ENGLISH_FOR -> ENGLISH
        else -> appLanguageTag
    }

/** Whether the app's language is written in other letters than Latin ones: only then is there another script to try. */
internal fun hasOtherScript(appLanguage: String): Boolean = appLanguage in FRENCH_FOR || appLanguage in ENGLISH_FOR

/**
 * What was heard, blank and repeated readings dropped. In [VoiceScript.Latin] the readings in Latin letters come first, in
 * the system's order among themselves, so the ones a name written in Latin letters can match are tried first; in
 * [VoiceScript.Native] the system's own order is kept.
 */
internal fun heardInOrder(readings: List<String>, script: VoiceScript = VoiceScript.Latin): List<String> {
    val kept = readings.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (script == VoiceScript.Native) return kept
    val (latin, other) = kept.partition { reading -> reading.any { it in 'a'..'z' || it in 'A'..'Z' || it.isDigit() } }
    return latin + other
}

internal const val FRENCH = "fr-FR"
internal const val ENGLISH = "en-US"
internal const val ARABIC = "ar"

private val FRENCH_FOR = setOf("ar", "fa", "ur")
private val ENGLISH_FOR = setOf("ru", "uk", "bg", "sr", "el", "zh", "ja", "ko", "hi", "bn", "th", "he", "iw")

/** How long the other readings of what was heard are tried before the first one, already in the field, is left as it is. */
internal const val HEARD_TRY_MS = 1_500L
