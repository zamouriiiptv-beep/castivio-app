package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.RefreshEvery
import com.castivio.domain.RefreshSchedule
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** How often the lists are fetched again by themselves, between launches. Daily until the viewer chooses. */
@Singleton
class RefreshScheduleStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : RefreshSchedule {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun every(): RefreshEvery = RefreshEvery.of(prefs.getString(EVERY, null))

    override fun set(every: RefreshEvery) {
        prefs.edit().putString(EVERY, every.key).apply()
    }

    private companion object {
        const val FILE = "castivio_refresh_schedule"
        const val EVERY = "every"
    }
}
