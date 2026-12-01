package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.PictureSharpening
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The viewer's sharpening switch, and whether this device was found unable to keep up with it. */
@Singleton
class PictureSharpeningStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PictureSharpening {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun on(): Boolean = prefs.getBoolean(ON, true)

    override fun setOn(on: Boolean) {
        prefs.edit().putBoolean(ON, on).apply()
    }

    override fun allowed(): Boolean = !prefs.getBoolean(REFUSED, false)

    override fun refuse() {
        prefs.edit().putBoolean(REFUSED, true).apply()
    }

    private companion object {
        const val FILE = "castivio_sharpening"
        const val ON = "on"
        const val REFUSED = "refused"
    }
}
