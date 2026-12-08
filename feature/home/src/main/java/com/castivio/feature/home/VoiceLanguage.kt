package com.castivio.feature.home

/**
 * The language the listening window is asked to hear in (owner, 2026-12-08): the app's own where it is written in Latin
 * letters, as channel names are; French where the app is in Arabic, Persian or Urdu -- the language its viewers name
 * their channels in most -- and English where it is in another script. Pure, so it is tested without a device.
 */
internal fun listeningLanguage(appLanguage: String, appLanguageTag: String): String = when (appLanguage) {
    in FRENCH_FOR -> FRENCH
    in ENGLISH_FOR -> ENGLISH
    else -> appLanguageTag
}

/**
 * What was heard, the readings in Latin letters first and in the system's order among themselves, blank and repeated ones
 * dropped: the ones a name written in Latin letters can match are tried first.
 */
internal fun heardInOrder(readings: List<String>): List<String> {
    val kept = readings.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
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
