package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.ScreenRateMatching
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the viewer turned off the screen's matching of the channel's rate, between launches. On until they do. */
@Singleton
class ScreenRateStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ScreenRateMatching {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun on(): Boolean = prefs.getBoolean(MATCHING, true)

    override fun set(on: Boolean) {
        prefs.edit().putBoolean(MATCHING, on).apply()
    }

    private companion object {
        const val FILE = "castivio_screen_rate"
        const val MATCHING = "matching"
    }
}
