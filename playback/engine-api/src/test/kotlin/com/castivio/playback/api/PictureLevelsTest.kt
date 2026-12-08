package com.castivio.playback.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The viewer's picture levels: 0 is the provider's picture, and the amounts the graphics chip is given. */
class PictureLevelsTest {

    @Test
    fun `every level at nought is the provider's picture, and changes nothing`() {
        val provider = PictureLevels.PROVIDER
        assertFalse(provider.adjusted)
        assertEquals(0f, provider.brightnessOffset, 0f)
        assertEquals(1f, provider.contrastFactor, 0f)
        assertEquals(1f, provider.saturationFactor, 0f)
        assertEquals(0f, provider.sharpenAmount, 0f)
        assertEquals(1f, provider.gammaExponent, 0f)
        assertEquals(1f, provider.eyeCareGreen, 0f)
        assertEquals(1f, provider.eyeCareBlue, 0f)
    }

    @Test
    fun `gamma opens the shadows above nought and deepens them below, and is held in its range`() {
        assertTrue(PictureLevels(gamma = 10).gammaExponent < 1f)
        assertTrue(PictureLevels(gamma = -10).gammaExponent > 1f)
        assertEquals(10, PictureLevels(gamma = 40).clamped().gamma)
        assertEquals(-10, PictureLevels(gamma = -40).clamped().gamma)
    }

    @Test
    fun `eye care takes more blue than green at each step, and red never`() {
        val light = PictureLevels(eyeCare = 1)
        val strong = PictureLevels(eyeCare = 2)
        assertTrue(light.eyeCareBlue < light.eyeCareGreen)
        assertTrue(strong.eyeCareBlue < light.eyeCareBlue)
        assertTrue(strong.eyeCareGreen < light.eyeCareGreen)
        assertTrue(light.adjusted)
        assertEquals(2, PictureLevels(eyeCare = 9).clamped().eyeCare)
        assertEquals(0, PictureLevels(eyeCare = -1).clamped().eyeCare)
    }

    @Test
    fun `any level moved is an adjusted picture`() {
        assertTrue(PictureLevels(sharpness = 1).adjusted)
        assertTrue(PictureLevels(brightness = -1).adjusted)
    }

    @Test
    fun `the levels are held inside their ranges`() {
        val held = PictureLevels(brightness = 80, contrast = -90, saturation = 51, sharpness = -2).clamped()
        assertEquals(PictureLevels(brightness = 50, contrast = -50, saturation = 50, sharpness = 0), held)
        assertEquals(10, PictureLevels(sharpness = 40).clamped().sharpness)
    }

    @Test
    fun `the ends of each range are the amounts the chip is given`() {
        assertEquals(0.25f, PictureLevels(brightness = 50).brightnessOffset, 1e-6f)
        assertEquals(-0.25f, PictureLevels(brightness = -50).brightnessOffset, 1e-6f)
        assertEquals(1.5f, PictureLevels(contrast = 50).contrastFactor, 1e-6f)
        assertEquals(0.5f, PictureLevels(contrast = -50).contrastFactor, 1e-6f)
        assertEquals(0f, PictureLevels(saturation = -50).saturationFactor, 1e-6f)
        assertEquals(2f, PictureLevels(saturation = 50).saturationFactor, 1e-6f)
    }

    @Test
    fun `sharpness five is the strength the automatic sharpening had`() {
        assertEquals(0.8f, PictureLevels(sharpness = 5).sharpenAmount, 1e-6f)
    }
}

/** The ready-made pictures: the provider's first, each within the ranges, and a level moved is the viewer's own. */
class PicturePresetTest {

    @Test
    fun `standard is the provider's picture, and the provider's picture is standard`() {
        assertEquals(PictureLevels.PROVIDER, PicturePreset.STANDARD.levels)
        assertEquals(PicturePreset.STANDARD, PicturePreset.of(PictureLevels.PROVIDER))
    }

    @Test
    fun `each preset is inside the ranges and differs from the others`() {
        PicturePreset.entries.forEach { assertEquals(it.levels, it.levels.clamped()) }
        assertEquals(PicturePreset.entries.size, PicturePreset.entries.map { it.levels }.toSet().size)
    }

    @Test
    fun `eye care is apart from the presets, kept by one and never the reason to lose one`() {
        val warm = PictureLevels(eyeCare = 2)
        val sports = PicturePreset.SPORTS.applied(warm)
        assertEquals(2, sports.eyeCare)
        assertEquals(PicturePreset.SPORTS, PicturePreset.of(sports))
        assertEquals(PicturePreset.STANDARD, PicturePreset.of(warm))
    }

    @Test
    fun `a level moved after a preset is the viewer's own`() {
        val moved = PicturePreset.SPORTS.levels.copy(saturation = 16)
        assertEquals(null, PicturePreset.of(moved))
        assertEquals(PicturePreset.SPORTS, PicturePreset.of(moved.copy(saturation = 15)))
    }
}
