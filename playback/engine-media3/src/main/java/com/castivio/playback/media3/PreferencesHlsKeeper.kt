package com.castivio.playback.media3

import android.content.Context
import com.castivio.playback.api.HlsVerdicts

/**
 * The servers that refused a live channel's playlist, kept on the device so the trial is not paid again with every start
 * of the app: see [HlsVerdicts]. A handful of addresses, written once each.
 */
internal class PreferencesHlsKeeper(context: Context) : HlsVerdicts.Keeper {
    // Asked for now, so the file is read in the background before the first channel asks about it.
    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun load(): Set<String> = preferences.getStringSet(REFUSED, null)?.toSet().orEmpty()

    override fun save(servers: Set<String>) {
        preferences.edit().putStringSet(REFUSED, HashSet(servers)).apply()
    }

    private companion object {
        const val FILE = "near_live_hls"
        const val REFUSED = "refused"
    }
}
