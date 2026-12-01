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

/**
 * How the picture is improved on the graphics chip (owner, 2026-12-01): one pass a frame, four steps in it.
 *
 *  1. **Blocks smoothed.** Where the picture is flat -- grass, a wall, a face -- it takes a share of its neighbours'
 *     average, which melts the square steps a starved stream is made of.
 *  2. **Bands broken.** A dither under one level of eight-bit colour, so a sky or a dark stand shades smoothly rather
 *     than in rings.
 *  3. **Edges sharpened**, on the picture already enlarged to the screen ([targetHeight], at most 1080): a letter, a
 *     line, a player gain a thin firm edge rather than a magnified step (owner's report, 2026-12-01). Only a real edge:
 *     below a luma step of 0.035 nothing is pushed.
 *  4. **Colours vivid**, when the viewer chose it: saturation up 18 per cent and contrast 8 -- the grass greener and the
 *     shirts stronger, short of faces turning orange. Off by default: the default is the provider's own colour.
 *
 * Steps 1 to 3 are for a picture below Full HD, and only when [sharpen] is on; a Full HD or 4K picture is drawn as it is
 * and only coloured if [vivid] asks. Adds nothing the provider did not send.
 */
@UnstableApi
internal class PictureEffect(
    private val sharpen: Boolean,
    private val vivid: Boolean,
    private val amount: Float,
    private val targetHeight: Int,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        PictureProgram(useHdr, sharpen, vivid, amount, targetHeight)
}

@UnstableApi
private class PictureProgram(
    useHdr: Boolean,
    private val sharpen: Boolean,
    private val vivid: Boolean,
    private val amount: Float,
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

    /** Steps 1 to 3 apply: sharpening asked for, and a picture below Full HD on a screen taller than it. */
    private var improve = false

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth.coerceAtLeast(1)
        height = inputHeight.coerceAtLeast(1)
        improve = sharpen && height < FULL_HD && targetHeight > height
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
            program.setFloatUniform("uAmount", if (improve) amount else 0f)
            program.setFloatUniform("uClean", if (improve) 1f else 0f)
            program.setFloatUniform("uVivid", if (vivid) 1f else 0f)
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
        /** A picture this tall or taller is not smoothed, enlarged or sharpened. */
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
            uniform float uVivid;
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
              // 4. Vivid: saturation 1.18, contrast 1.08, when asked for.
              float luma = dot(colour, vec3(0.299, 0.587, 0.114));
              vec3 vivid = (mix(vec3(luma), colour, 1.18) - 0.5) * 1.08 + 0.5;
              colour = mix(colour, vivid, uVivid);
              gl_FragColor = vec4(clamp(colour, 0.0, 1.0), centre.a);
            }
        """
    }
}
