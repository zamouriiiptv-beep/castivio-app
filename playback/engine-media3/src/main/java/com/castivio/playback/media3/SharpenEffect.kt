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
 * The picture sharpened on the graphics chip (owner, 2026-12-01): an unsharp mask, one pass a frame.
 *
 * Each pixel is pushed away from the average of its four neighbours by [amount] of the difference, so an edge -- a
 * letter of the news ticker, a line of the pitch, a face in the crowd -- gains contrast and a flat area is left as it
 * was. It adds nothing the provider did not send; it makes what was sent read crisper, the way a television's own
 * picture processor does. A picture already Full HD or larger is passed through untouched: it does not need it, and a
 * sharpened 4K picture shows its compression rather than its detail.
 *
 * **Enlarged first, then sharpened** (owner's report, 2026-12-01). Sharpened at its own size, a 576-line picture's
 * edges were pushed one source pixel at a time and the screen then stretched each of those three times over: the
 * letters of the score came out stepped. So the pass draws the picture at [targetHeight] -- the screen's own, at most
 * 1080 -- sampling the source smoothly, and pushes the edge there, where it is a fine line rather than a magnified step.
 */
@UnstableApi
internal class SharpenEffect(private val amount: Float, private val targetHeight: Int) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        SharpenProgram(useHdr, amount, targetHeight)
}

@UnstableApi
private class SharpenProgram(
    useHdr: Boolean,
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

    /** Full HD or taller, or a screen no taller than the picture: drawn as it is, and not sharpened. */
    private var passThrough = false

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth.coerceAtLeast(1)
        height = inputHeight.coerceAtLeast(1)
        passThrough = height >= FULL_HD || targetHeight <= height
        if (passThrough) return Size(inputWidth, inputHeight)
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
            program.setFloatUniform("uAmount", if (passThrough) 0f else amount)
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
        /** A picture this tall or taller is passed through. */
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

        /**
         * A Gaussian 3x3 blur of the pixel and its eight neighbours, and the pixel pushed away from it -- but only where
         * the difference is an edge. Below [EDGE_FROM] in luma nothing is touched: the small steps between a
         * compressed picture's blocks and the bands of a mown pitch are exactly what a plain unsharp mask turns into
         * lines (owner's report, 2026-12-01). Between [EDGE_FROM] and twice it the push fades in, so no edge appears
         * where there was none.
         */
        const val FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uAmount;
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
              float luma = abs(dot(detail, vec3(0.299, 0.587, 0.114)));
              float edge = smoothstep(0.035, 0.07, luma);
              vec3 sharp = centre.rgb + uAmount * edge * detail;
              gl_FragColor = vec4(clamp(sharp, 0.0, 1.0), centre.a);
            }
        """
    }
}
