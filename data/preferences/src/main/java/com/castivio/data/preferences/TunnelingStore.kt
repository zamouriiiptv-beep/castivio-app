package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.TunnelingVerdict
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Whether this device has been found not to show a tunneled picture, between launches. */
@Singleton
class TunnelingStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : TunnelingVerdict {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun allowed(): Boolean = !prefs.getBoolean(REFUSED, false)

    override fun refuse() {
        prefs.edit().putBoolean(REFUSED, true).apply()
    }

    private companion object {
        const val FILE = "castivio_tunneling"
        const val REFUSED = "refused"
    }
}
