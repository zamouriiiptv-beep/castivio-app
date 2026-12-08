package com.castivio.playback.media3

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.castivio.playback.api.PictureLevels

/**
 * The viewer's adjustment of the picture, drawn on the graphics chip (owner, 2026-12-04): one pass a frame. See
 * [PictureLevels] -- every level at 0 is the provider's picture, for which this pass is not set up at all.
 *
 *  1. **Sharpness.** Where the picture is flat -- grass, a wall, a face -- it takes a share of its neighbours' average,
 *     which melts the square steps a starved stream is made of; a dither under one level of eight-bit colour breaks the
 *     bands of a sky; and a real edge -- a luma step of 0.035 and more -- is pushed from its surroundings by
 *     [PictureLevels.sharpenAmount]. The smoothing and the dither are for a picture below Full HD, which is also drawn
 *     enlarged to the screen ([targetHeight], at most 1080) so the edge is pushed at the size it is seen.
 *  2. **Brightness, contrast, gamma and saturation**, after it, in that order; then **eye care**, which takes blue and a
 *     little green out of the picture (owner, 2026-12-08).
 *
 * [knobs] is read on every frame, so a level the viewer moves is on the next frame and the pass is never set up again.
 */
@UnstableApi
internal class PictureEffect(
    private val knobs: PictureKnobs,
    private val targetHeight: Int,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        PictureProgram(useHdr, knobs, targetHeight)
}

/** The levels the pass draws with, written by the engine when the viewer moves one and read by the pass every frame. */
internal class PictureKnobs(@Volatile var levels: PictureLevels = PictureLevels.PROVIDER)

@UnstableApi
private class PictureProgram(
    useHdr: Boolean,
    private val knobs: PictureKnobs,
    private val targetHeight: Int,
) : BaseGlShaderProgram(useHdr, 1) {

    private val program: GlProgram = try {
        GlProgram(VERTEX, FRAGMENT).also {
            it.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
        }
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }

    private var width = 1
    private var height = 1

    /** A picture below Full HD on a screen taller than it: drawn enlarged, and smoothed where it is sharpened. */
    private var improve = false

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth.coerceAtLeast(1)
        height = inputHeight.coerceAtLeast(1)
        improve = height < FULL_HD && targetHeight > height
        if (!improve) return Size(inputWidth, inputHeight)
        // The picture enlarged to the screen's height, its shape kept; even, as a video surface likes.
        val outHeight = targetHeight and 1.inv()
        val outWidth = ((width.toLong() * outHeight / height).toInt()) and 1.inv()
        return Size(outWidth, outHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            // The neighbours are read [REACH] of a *source* pixel away: the edge being sharpened is the source's.
            program.setFloatsUniform("uTexelSize", floatArrayOf(REACH / width, REACH / height))
            val levels = knobs.levels
            val sharpening = levels.sharpness > 0
            program.setFloatUniform("uAmount", levels.sharpenAmount)
            program.setFloatUniform("uClean", if (improve && sharpening) 1f else 0f)
            program.setFloatUniform("uBrightness", levels.brightnessOffset)
            program.setFloatUniform("uContrast", levels.contrastFactor)
            program.setFloatUniform("uSaturation", levels.saturationFactor)
            program.setFloatUniform("uGamma", levels.gammaExponent)
            program.setFloatsUniform("uWarm", floatArrayOf(1f, levels.eyeCareGreen, levels.eyeCareBlue))
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            program.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        /** A picture this tall or taller is not smoothed or enlarged; its edges are still sharpened when asked. */
        const val FULL_HD = 1080

        /** How far, in source pixels, the neighbours are read: under one, so the push stays a thin line once enlarged. */
        const val REACH = 0.75f

        const val VERTEX = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
              gl_Position = aFramePosition;
              vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        const val FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uAmount;
            uniform float uClean;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uGamma;
            uniform vec3 uWarm;
            varying vec2 vTexSamplingCoord;
            vec3 at(float x, float y) {
              return texture2D(uTexSampler, vTexSamplingCoord + vec2(x * uTexelSize.x, y * uTexelSize.y)).rgb;
            }
            void main() {
              vec4 centre = texture2D(uTexSampler, vTexSamplingCoord);
              vec3 edges = at(1.0, 0.0) + at(-1.0, 0.0) + at(0.0, 1.0) + at(0.0, -1.0);
              vec3 corners = at(1.0, 1.0) + at(-1.0, 1.0) + at(1.0, -1.0) + at(-1.0, -1.0);
              vec3 blur = (centre.rgb * 4.0 + edges * 2.0 + corners) / 16.0;
              vec3 detail = centre.rgb - blur;
              float edge = smoothstep(0.035, 0.07, abs(dot(detail, vec3(0.299, 0.587, 0.114))));
              // 1. Flat areas take a share of the average: the blocks melt, the edges are left alone.
              vec3 colour = mix(centre.rgb, blur, uClean * (1.0 - edge) * 0.6);
              // 3. A real edge pushed from the average.
              colour += uAmount * edge * detail;
              // 2. A dither under one level, so shading does not step into bands.
              float noise = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
              colour += uClean * (noise - 0.5) / 255.0;
              // 4. The viewer's brightness, contrast about mid-grey, and saturation about the pixel's own grey.
              colour = (colour + uBrightness - 0.5) * uContrast + 0.5;
              // 5. Gamma: the shadows opened or deepened, black and white where they were.
              colour = pow(clamp(colour, 0.0, 1.0), vec3(uGamma));
              float luma = dot(colour, vec3(0.299, 0.587, 0.114));
              colour = mix(vec3(luma), colour, uSaturation);
              // 6. Eye care: less blue, and a little less green.
              colour *= uWarm;
              gl_FragColor = vec4(clamp(colour, 0.0, 1.0), centre.a);
            }
        """
    }
}
