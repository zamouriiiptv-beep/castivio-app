package com.castivio.domain

/**
 * The country a provider's heading names, for the board to draw its flag before it (owner, 2026-12-01).
 *
 * `##### FRANCE 4K #####`, `###### ARABIC ######`, `#### UK SPORTS ####`: a heading row divides a bouquet by
 * country more often than by anything else, and the flag says which at a glance. Read from the heading's own
 * words -- a country's name in English or its own language, or a code where a code cannot be an ordinary word
 * (`FR`, `UK`, `DE`; not `IN`, `AT`, `BE`, `NO`, which are). Names of two words are looked for first, so
 * `SOUTH AFRICA` is South Africa and not nothing. `ARABIC` is the Arab League's flag: a bouquet in Arabic is
 * for many countries, not one.
 *
 * Null when the heading names no country -- `NBA PASS`, `OTHERS` -- and the board then draws the logo of the
 * first channel under it instead. Pure, so it is tested without a device.
 *
 * @return the flag's key: an ISO 3166 code in lower case, or `arab`.
 */
fun headingFlag(title: String): String? {
    val words = title.uppercase().split(NOT_A_LETTER).filter { it.isNotEmpty() }
    if (words.isEmpty()) return null
    val text = words.joinToString(" ")
    for ((flag, names) in FLAG_NAMES) {
        for (name in names) if (' ' in name && " $text ".contains(" $name ")) return flag
    }
    for (word in words) {
        for ((flag, names) in FLAG_NAMES) if (word in names) return flag
    }
    return null
}

/** Every flag the board carries, and the words that name it. Keep in step with the drawables `flag_<key>`. */
val FLAG_NAMES: List<Pair<String, List<String>>> = listOf(
    "fr" to listOf("FRANCE", "FR", "FRENCH", "FRANCAIS", "FRANÇAIS"),
    "gb" to listOf("UK", "GB", "ENGLAND", "BRITISH", "UNITED KINGDOM", "BRITAIN"),
    "us" to listOf("USA", "US", "AMERICA", "UNITED STATES"),
    "ca" to listOf("CANADA", "CA", "QUEBEC"),
    "de" to listOf("GERMANY", "DEUTSCHLAND", "DE", "GERMAN"),
    "it" to listOf("ITALY", "ITALIA", "IT", "ITALIAN"),
    "es" to listOf("SPAIN", "ESPANA", "ESPAÑA", "ES", "SPANISH"),
    "pt" to listOf("PORTUGAL", "PT"),
    "br" to listOf("BRAZIL", "BRASIL", "BR"),
    "nl" to listOf("NETHERLANDS", "HOLLAND", "NL", "DUTCH", "NEDERLAND"),
    "be" to listOf("BELGIUM", "BELGIQUE", "BELGIE"),
    "ch" to listOf("SWITZERLAND", "SUISSE", "SCHWEIZ", "CH"),
    "at" to listOf("AUSTRIA", "OSTERREICH", "ÖSTERREICH"),
    "pl" to listOf("POLAND", "POLSKA", "PL"),
    "tr" to listOf("TURKEY", "TURKIYE", "TÜRKIYE", "TURK", "TR"),
    "gr" to listOf("GREECE", "GR"),
    "ro" to listOf("ROMANIA", "RO"),
    "bg" to listOf("BULGARIA", "BG"),
    "rs" to listOf("SERBIA", "RS"),
    "hr" to listOf("CROATIA", "HR"),
    "al" to listOf("ALBANIA"),
    "se" to listOf("SWEDEN", "SE"),
    "no" to listOf("NORWAY"),
    "dk" to listOf("DENMARK", "DK"),
    "fi" to listOf("FINLAND", "FI"),
    "ru" to listOf("RUSSIA", "RU"),
    "ua" to listOf("UKRAINE", "UA"),
    "ie" to listOf("IRELAND", "IE"),
    "ma" to listOf("MOROCCO", "MAROC", "MA"),
    "dz" to listOf("ALGERIA", "ALGERIE", "ALGÉRIE", "DZ"),
    "tn" to listOf("TUNISIA", "TUNISIE", "TN"),
    "eg" to listOf("EGYPT", "EG"),
    "sa" to listOf("SAUDI", "KSA", "SA", "SAUDI ARABIA"),
    "ae" to listOf("UAE", "EMIRATES"),
    "qa" to listOf("QATAR", "QA"),
    "kw" to listOf("KUWAIT", "KW"),
    "lb" to listOf("LEBANON", "LIBAN", "LB"),
    "jo" to listOf("JORDAN"),
    "iq" to listOf("IRAQ", "IQ"),
    "sy" to listOf("SYRIA", "SY"),
    "ps" to listOf("PALESTINE"),
    "ly" to listOf("LIBYA", "LY"),
    "sd" to listOf("SUDAN"),
    "om" to listOf("OMAN"),
    "bh" to listOf("BAHRAIN"),
    "ye" to listOf("YEMEN"),
    "ir" to listOf("IRAN", "IR"),
    "af" to listOf("AFGHANISTAN"),
    "pk" to listOf("PAKISTAN", "PK"),
    "in" to listOf("INDIA", "INDIAN"),
    "bd" to listOf("BANGLADESH"),
    "cn" to listOf("CHINA"),
    "jp" to listOf("JAPAN"),
    "kr" to listOf("KOREA"),
    "ph" to listOf("PHILIPPINES"),
    "id" to listOf("INDONESIA"),
    "my" to listOf("MALAYSIA"),
    "th" to listOf("THAILAND"),
    "vn" to listOf("VIETNAM"),
    "mx" to listOf("MEXICO", "MX"),
    "ar" to listOf("ARGENTINA"),
    "co" to listOf("COLOMBIA"),
    "cl" to listOf("CHILE"),
    "au" to listOf("AUSTRALIA", "AU"),
    "nz" to listOf("NEW ZEALAND"),
    "za" to listOf("SOUTH AFRICA"),
    "ng" to listOf("NIGERIA"),
    "sn" to listOf("SENEGAL"),
    "arab" to listOf("ARABIC", "ARAB", "ARABIA", "AR"),
    "cz" to listOf("CZECH"),
    "sk" to listOf("SLOVAKIA"),
    "hu" to listOf("HUNGARY"),
    "si" to listOf("SLOVENIA"),
    "ba" to listOf("BOSNIA"),
    "mk" to listOf("MACEDONIA"),
    "am" to listOf("ARMENIA"),
    "az" to listOf("AZERBAIJAN"),
    "ge" to listOf("GEORGIA"),
)

private val NOT_A_LETTER = Regex("[^\\p{L}]+")
