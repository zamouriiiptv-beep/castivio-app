package com.castivio.data.preferences

import android.content.Context
import com.castivio.domain.PictureChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The viewer's picture levels and the device's verdict, between launches. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PictureAdjustmentsStoreTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun freshInstall() {
        context.getSharedPreferences("castivio_picture", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("castivio_sharpening", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `a fresh install is the provider's picture`() {
        assertEquals(PictureChoice(), PictureAdjustmentsStore(context).load())
    }

    @Test
    fun `the levels the viewer left are there after the app is started again`() {
        val levels = PictureChoice(brightness = 5, contrast = -8, saturation = 15, sharpness = 3, gamma = -4, eyeCare = 1)
        PictureAdjustmentsStore(context).save(levels)
        assertEquals(levels, PictureAdjustmentsStore(context).load())
    }

    /** The pass is kept once a viewer chose a picture of their own, and stays kept after the app is started again. */
    @Test
    fun `the picture pass is kept once chosen, across launches`() {
        assertFalse(PictureAdjustmentsStore(context).passKept())
        PictureAdjustmentsStore(context).keepPass()
        assertTrue(PictureAdjustmentsStore(context).passKept())
    }

    @Test
    fun `a verdict the automatic sharpening reached is not one on the viewer's levels`() {
        context.getSharedPreferences("castivio_sharpening", Context.MODE_PRIVATE).edit().putBoolean("refused", true).commit()
        val store = PictureSharpeningStore(context)
        assertTrue(store.allowed())
        store.refuse()
        assertFalse(PictureSharpeningStore(context).allowed())
    }
}
