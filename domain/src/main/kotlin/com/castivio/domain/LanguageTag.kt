package com.castivio.domain

/**
 * The provider's language tag on a bouquet or on a title: `EN` of `|EN| WAR`, of `EN - Water For Elephants`, of `[FR] Dune`
 * (owner, 2026-12-02). Two or three capitals at the head, closed by a bar or a bracket, or followed by a dash; not a colon,
 * because *IT: Chapter Two* is a film and `IT` its name. Null when there is none.
 */
fun languageTagOf(name: String): String? = LANGUAGE_TAG.find(name)?.let { found ->
    found.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
}

/**
 * This title as a film's or a show's card shows it inside a bouquet tagged [bouquetTag] (owner, 2026-12-02): without its own
 * tag when the two are the same -- every film in `|EN| WAR` is in English, and "EN - " in front of each says nothing -- and
 * whole everywhere else: in a bouquet with no tag, in "all films", and where the film's language differs from its bouquet's,
 * which is worth saying. A title that is nothing but its tag keeps it.
 */
fun titleInBouquet(title: String, bouquetTag: String?): String {
    if (bouquetTag == null) return title
    val found = LANGUAGE_TAG.find(title) ?: return title
    val tag = found.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: return title
    if (!tag.equals(bouquetTag, ignoreCase = true)) return title
    return title.substring(found.range.last + 1).trim().ifEmpty { title }
}

private val LANGUAGE_TAG =
    Regex("""^\s*(?:[|\[(]\s*([A-Z]{2,3})\s*[|\])]|([A-Z]{2,3})\s*\||([A-Z]{2,3})\s+[-–—])\s*""")
