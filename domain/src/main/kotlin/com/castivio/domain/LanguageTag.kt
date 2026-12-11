package com.castivio.domain

/**
 * This title as a film's or a show's card shows it (owner, 2026-12-02, 2026-12-11): inside a bouquet without the short tag a
 * provider puts at its head -- the language of `EN - Water For Elephants`, of `[FR] Dune`, or the platform of
 * `NF - The Irishman` -- because the bouquet already says what the tag would; and whole in "all films" and the viewer's own
 * lists, where the tag is the one thing that tells two copies of a film apart.
 *
 * A tag is two or three capitals at the head, closed by a bar or a bracket, or followed by a dash; not a colon, because
 * *IT: Chapter Two* is a film and `IT` its name. A title that is nothing but its tag keeps it.
 */
fun titleInBouquet(title: String, inBouquet: Boolean): String {
    if (!inBouquet) return title
    val found = TITLE_TAG.find(title) ?: return title
    return title.substring(found.range.last + 1).trim().ifEmpty { title }
}

private val TITLE_TAG =
    Regex("""^\s*(?:[|\[(]\s*[A-Z]{2,3}\s*[|\])]|[A-Z]{2,3}\s*\||[A-Z]{2,3}\s+[-–—])\s*""")
