package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.PictureSharpening
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether this device was found unable to keep up with an adjusted picture. Its own key since the levels became the
 * viewer's (2026-12-04): a verdict reached on the automatic sharpening every device once had is not one on a pass the
 * viewer now asks for, so no device starts refused.
 */
@Singleton
class PictureSharpeningStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PictureSharpening {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun allowed(): Boolean = !prefs.getBoolean(REFUSED, false)

    override fun refuse() {
        prefs.edit().putBoolean(REFUSED, true).apply()
    }

    private companion object {
        const val FILE = "castivio_sharpening"
        const val REFUSED = "refused_adjusted"
    }
}
