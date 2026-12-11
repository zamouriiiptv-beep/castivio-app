package com.castivio.domain

/**
 * The country or language a provider's bouquet is tagged with: `EN` of `|EN| WAR`, of `[FR] Cinéma`, of `NL - Kinderen`, and of
 * `VOD - NETFLIX [ES]`, where the tag closes the name rather than opening it (owner, 2026-12-02, 2026-12-11). Two or three
 * capitals, closed by a bar or a bracket, or followed by a dash or a symbol (`FR ★ `, `ES ✪ `, `BE ❖ `); not a colon, because *IT: Chapter Two* is a film and `IT` its
 * name. Null for a bouquet that has none.
 */
fun languageTagOf(name: String): String? =
    sequenceOf(TAIL_TAG.find(name), HEAD_TAG.find(name))
        .mapNotNull { found -> found?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } }
        .firstOrNull { it.uppercase() !in NOT_A_COUNTRY }

/** Short words providers open a bouquet's name with that say what it holds, not where it is from: `VOD - NETFLIX`. */
private val NOT_A_COUNTRY = setOf("VOD", "TOP", "NEW", "ALL", "HOT", "THE", "PPV")

/**
 * This title as a film's or a show's card shows it (owner, 2026-12-11): inside a bouquet that names its country, without the
 * short tag the provider puts on it -- at its head (`EN - Dune`, `[FR] Dune`, `NF - The Irishman`) or after its year
 * (`Riot Police (2020) ES ..`) -- because the bouquet already says it. Whole in the three places that do not: "all", the
 * favourites, and a bouquet with no country of its own. A title that is nothing but its tag keeps it.
 */
fun titleInBouquet(title: String, countryBouquet: Boolean): String {
    if (!countryBouquet) return title
    var shortened = HEAD_TAG.find(title)?.let { title.substring(it.range.last + 1) } ?: title
    shortened = AFTER_YEAR_TAG.replace(shortened.trim(), "$1")
    return shortened.trim().ifEmpty { title }
}

private val HEAD_TAG =
    Regex("""^\s*(?:[|\[(]\s*([A-Z]{2,3})\s*[|\])]|([A-Z]{2,3})\s*\||([A-Z]{2,3})\s+[-–—]|([A-Z]{2,3})\s*[^\p{L}\p{N}\s:/'’&.,!?()\[\]"#@$%*+=_-]+)\s*""")

/** A bouquet's tag at the end of its name, in a bracket or between bars: `VOD - NETFLIX [ES]`. */
private val TAIL_TAG = Regex("""\s*[|\[(]\s*([A-Z]{2,3})\s*[|\])]\s*$""")

/** A bare tag after a title's year, and the dots some providers leave after it: `Blue Lights (2023) ES ..`. */
private val AFTER_YEAR_TAG = Regex("""(\(\d{4}\))\s+[A-Z]{2,3}[\s.]*$""")
