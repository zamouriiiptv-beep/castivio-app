package com.castivio.playback.media3

import android.content.Context
import android.os.Build
import com.castivio.playback.api.DeviceLimits

/**
 * The kinds of picture this device's decoder failed on, kept on the device: see [DeviceLimits]. Read back only by the
 * version of the app that wrote them, so an update tries the decoder again.
 */
internal class PreferencesDeviceLimitsKeeper(private val context: Context) : DeviceLimits.Keeper {
    // Asked for now, so the file is read in the background before the first film asks about it.
    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun load(): Set<String> {
        if (preferences.getLong(VERSION, -1L) != version()) return emptySet()
        return preferences.getStringSet(BEYOND, null)?.toSet().orEmpty()
    }

    override fun save(kinds: Set<String>) {
        preferences.edit().putLong(VERSION, version()).putStringSet(BEYOND, HashSet(kinds)).apply()
    }

    @Suppress("DEPRECATION")
    private fun version(): Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }.getOrDefault(0L)

    private companion object {
        const val FILE = "device_limits"
        const val BEYOND = "beyond"
        const val VERSION = "version"
    }
}
