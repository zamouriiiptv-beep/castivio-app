package com.castivio.data.activation

import com.castivio.domain.identity.MacAddress
import com.castivio.domain.identity.MagAddress
import java.io.File
import java.net.NetworkInterface
import javax.inject.Inject

/**
 * The address of the MAG box the app runs on, when it runs on one and the box lets it be read.
 *
 * Android stopped handing apps hardware addresses, and how much a box still lets through is the
 * firmware's choice, so every place a box may keep its address is asked in turn -- the wired
 * interface first, then the system properties set-top firmware writes it to -- and the first answer
 * in Infomir's block is taken (see [MagAddress]). A phone, a television or a box that answers none
 * of them gives null, and the address Castivio derives is used, exactly as before.
 *
 * Every read is local and can only fail quietly: nothing here touches the network.
 */
open class MagBoxAddress @Inject constructor() {

    /** Open so a test can stand in for a box. */
    open fun address(): MacAddress? = runCatching { MagAddress.pick(candidates()) }.getOrNull()

    private fun candidates(): Sequence<String?> = sequence {
        for (name in INTERFACES) {
            yield(runCatching { NetworkInterface.getByName(name)?.hardwareAddress?.takeIf { it.size == 6 }?.let { MacAddress.of(it).value } }.getOrNull())
            yield(runCatching { File("/sys/class/net/$name/address").takeIf { it.canRead() }?.readText() }.getOrNull())
        }
        for (key in PROPERTIES) yield(property(key))
    }

    /** `android.os.SystemProperties` is hidden from apps but readable; reflection is the only way in. */
    private fun property(key: String): String? = runCatching {
        Class.forName("android.os.SystemProperties")
            .getMethod("get", String::class.java)
            .invoke(null, key) as? String
    }.getOrNull()

    private companion object {
        /** Wired first: a MAG box's label carries the Ethernet address. */
        val INTERFACES = listOf("eth0", "wlan0")

        /** Where set-top firmware writes the box's address. */
        val PROPERTIES = listOf("ro.boot.mac", "ro.boot.ethaddr", "ro.mac", "ro.ethernet.mac", "persist.sys.mac", "ro.boot.wifimac")
    }
}
