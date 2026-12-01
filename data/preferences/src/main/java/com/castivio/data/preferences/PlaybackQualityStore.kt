package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.PlaybackQualitySettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The two picture settings (Settings → Player), between launches. Both on until the viewer turns them off. */
@Singleton
class PlaybackQualityStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PlaybackQualitySettings {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun matchFrameRate(): Boolean = prefs.getBoolean(MATCH, true)

    override fun highestQuality(): Boolean = prefs.getBoolean(HIGHEST, true)

    override fun setMatchFrameRate(on: Boolean) {
        prefs.edit().putBoolean(MATCH, on).apply()
    }

    override fun setHighestQuality(on: Boolean) {
        prefs.edit().putBoolean(HIGHEST, on).apply()
    }

    private companion object {
        const val FILE = "castivio_playback_quality"
        const val MATCH = "match_frame_rate"
        const val HIGHEST = "highest_quality"
    }
}
