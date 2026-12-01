package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.PictureColours
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The viewer's colours, between launches: the provider's own until they choose vivid. */
@Singleton
class PictureColoursStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PictureColours {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun vivid(): Boolean = prefs.getBoolean(VIVID, false)

    override fun setVivid(vivid: Boolean) {
        prefs.edit().putBoolean(VIVID, vivid).apply()
    }

    private companion object {
        const val FILE = "castivio_colours"
        const val VIVID = "vivid"
    }
}
