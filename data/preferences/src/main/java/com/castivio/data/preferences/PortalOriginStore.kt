package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.portal.PortalOrigins
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which subscriptions on this device came from the website: the portal's id for each, and the
 * subscription it became here.
 *
 * Preferences and not a column, for the reason [SectionCatalogueStore] gives. Only what was
 * received from the portal is in here, so only that can ever be removed because the website
 * deleted it; a subscription typed on the device is never touched (owner, 2026-12-08).
 */
@Singleton
class PortalOriginStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PortalOrigins {

    private val prefs: SharedPreferences
        get() = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun all(): Map<String, String> =
        prefs.all.mapNotNull { (key, value) ->
            val sourceId = value as? String ?: return@mapNotNull null
            if (!key.startsWith(PREFIX)) return@mapNotNull null
            key.removePrefix(PREFIX) to sourceId
        }.toMap()

    override fun remember(portalId: String, sourceId: String) {
        prefs.edit().putString(PREFIX + portalId, sourceId).apply()
    }

    override fun forget(portalId: String) {
        prefs.edit().remove(PREFIX + portalId).apply()
    }

    private companion object {
        const val FILE = "castivio_portal_origins"
        const val PREFIX = "portal."
    }
}
