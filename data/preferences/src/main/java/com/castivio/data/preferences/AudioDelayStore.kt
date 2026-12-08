package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.AudioDelayPreference
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The sound's delay the viewer set, between launches. None until they move it. */
@Singleton
class AudioDelayStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AudioDelayPreference {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun delayMs(): Int = prefs.getInt(DELAY_MS, 0)

    override fun save(delayMs: Int) {
        prefs.edit().putInt(DELAY_MS, delayMs).apply()
    }

    private companion object {
        const val FILE = "castivio_audio_delay"
        const val DELAY_MS = "delay_ms"
    }
}
