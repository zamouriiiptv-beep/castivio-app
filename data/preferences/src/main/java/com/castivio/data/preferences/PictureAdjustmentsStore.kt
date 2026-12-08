package com.castivio.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.castivio.domain.PictureAdjustments
import com.castivio.domain.PictureChoice
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The viewer's four picture levels, between launches. Nothing kept is the provider's picture. */
@Singleton
class PictureAdjustmentsStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PictureAdjustments {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun load(): PictureChoice = PictureChoice(
        brightness = prefs.getInt(BRIGHTNESS, 0),
        contrast = prefs.getInt(CONTRAST, 0),
        saturation = prefs.getInt(SATURATION, 0),
        sharpness = prefs.getInt(SHARPNESS, 0),
        gamma = prefs.getInt(GAMMA, 0),
        eyeCare = prefs.getInt(EYE_CARE, 0),
    )

    override fun save(choice: PictureChoice) {
        prefs.edit()
            .putInt(BRIGHTNESS, choice.brightness)
            .putInt(CONTRAST, choice.contrast)
            .putInt(SATURATION, choice.saturation)
            .putInt(SHARPNESS, choice.sharpness)
            .putInt(GAMMA, choice.gamma)
            .putInt(EYE_CARE, choice.eyeCare)
            .apply()
    }

    override fun passKept(): Boolean = prefs.getBoolean(PASS_KEPT, false)

    override fun keepPass() {
        if (!passKept()) prefs.edit().putBoolean(PASS_KEPT, true).apply()
    }

    private companion object {
        const val FILE = "castivio_picture"
        const val BRIGHTNESS = "brightness"
        const val CONTRAST = "contrast"
        const val SATURATION = "saturation"
        const val SHARPNESS = "sharpness"
        const val GAMMA = "gamma"
        const val EYE_CARE = "eye_care"
        const val PASS_KEPT = "pass_kept"
    }
}
