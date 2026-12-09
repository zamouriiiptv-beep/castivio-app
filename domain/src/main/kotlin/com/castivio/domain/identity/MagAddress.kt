package com.castivio.domain.identity

/**
 * A MAG set-top box's own address, picked out of whatever the platform could read.
 *
 * On a MAG box the address the provider registers is the box's own: the one printed on its
 * label and in its settings, in Infomir's block `00:1A:79` (owner, 2026-12-09,
 * design/mockups/stalker-mac-field-ar.png). Castivio then uses that address rather than one
 * it derives, so the user gives their provider the number they already know.
 *
 * Only an address in that block is taken. Anything else a device reports -- a phone's
 * randomised Wi-Fi address, the `02:00:00:00:00:00` Android hands apps since Marshmallow, an
 * empty string -- is not a MAG box's, and the derived address stays. Pure, so the rule is
 * tested without a box.
 */
object MagAddress {

    /** Infomir's assigned block, the first three octets of every MAG box's address. */
    const val BLOCK = "00:1A:79"

    /** The first candidate that is a MAG box's address, in the order given; null when none is. */
    fun pick(candidates: Sequence<String?>): MacAddress? =
        candidates
            .mapNotNull { text -> text?.let(MacAddress::parse) }
            .firstOrNull(::isMag)

    /** True when the address is in Infomir's block: what the screens say "found in this MAG box" of. */
    fun isMag(address: MacAddress): Boolean = address.value.startsWith(BLOCK)
}
