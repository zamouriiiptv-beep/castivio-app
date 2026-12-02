package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.PictureColours
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The viewer's colours, between launches: vivid until they choose the provider's own (owner, 2026-12-02, after comparing
 * the two on a match, a garden and faces: vivid was better on each, and the faces stayed natural). A viewer who chose
 * either keeps it -- only one who never chose starts on vivid.
 */
@Singleton
class PictureColoursStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PictureColours {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun vivid(): Boolean = prefs.getBoolean(VIVID, true)

    override fun setVivid(vivid: Boolean) {
        prefs.edit().putBoolean(VIVID, vivid).apply()
    }

    private companion object {
        const val FILE = "castivio_colours"
        const val VIVID = "vivid"
    }
}
