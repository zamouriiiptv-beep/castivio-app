package com.castivio.playback.media3

import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.TrackOutput
import com.castivio.playback.api.DolbyVision
import java.io.EOFException

/**
 * The readers of a file, with a Dolby Vision picture told to the player as the picture under it on a device that has no
 * Dolby Vision decoder (owner, 2026-12-08): see [DolbyVision]. A film the HEVC decoder refused as Dolby Vision is the
 * HDR10 film it plays. Where the device has a Dolby Vision decoder, or the stream has no base layer, nothing changes; and
 * a decoder that refuses the base layer too still sends the film to the second player, as before.
 *
 * The readers' settings are the delegate's: whatever the media source factory sets on this is set on it.
 */
@OptIn(UnstableApi::class)
internal class DolbyVisionBaseExtractors(private val inner: ExtractorsFactory) : ExtractorsFactory by inner {

    override fun createExtractors(): Array<Extractor> = inner.createExtractors().map(::wrap).toTypedArray()

    override fun createExtractors(
        uri: android.net.Uri,
        responseHeaders: Map<String, List<String>>,
    ): Array<Extractor> = inner.createExtractors(uri, responseHeaders).map(::wrap).toTypedArray()

    private fun wrap(extractor: Extractor): Extractor = if (noDolbyVisionDecoder) BaseExtractor(extractor) else extractor

    private class BaseExtractor(private val inner: Extractor) : Extractor by inner {
        override fun init(output: ExtractorOutput) = inner.init(BaseOutput(output))
    }

    private class BaseOutput(private val inner: ExtractorOutput) : ExtractorOutput by inner {
        override fun track(id: Int, type: Int): TrackOutput = BaseTrack(inner.track(id, type))
    }

    /**
     * A track told as its base layer, and handed its access units without their Dolby Vision units (owner, 2026-12-08):
     * see [DolbyVision.withoutDolbyVisionUnits]. Telling the decoder "HEVC" was not enough: the RPU still reached it, and
     * the Exynos decoder stopped on it as it had on the Dolby Vision name.
     *
     * A unit is held here until its metadata says where it ends, and then written on, shorter. Any other track, and an
     * encrypted or supplemental sample, is written on as it comes, untouched.
     */
    private class BaseTrack(private val inner: TrackOutput) : TrackOutput by inner {
        private var stripping = false
        private var held = ByteArray(0)
        private var heldSize = 0

        override fun format(format: Format) {
            val base = asBaseLayer(format)
            val strips = base !== format
            if (!strips) release()
            stripping = strips
            inner.format(base)
        }

        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean): Int =
            sampleData(input, length, allowEndOfInput, TrackOutput.SAMPLE_DATA_PART_MAIN)

        override fun sampleData(data: ParsableByteArray, length: Int) =
            sampleData(data, length, TrackOutput.SAMPLE_DATA_PART_MAIN)

        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
            if (!holds(sampleDataPart)) return inner.sampleData(input, length, allowEndOfInput, sampleDataPart)
            room(length)
            val read = input.read(held, heldSize, length)
            if (read == C.RESULT_END_OF_INPUT) {
                if (allowEndOfInput) return C.RESULT_END_OF_INPUT
                throw EOFException()
            }
            heldSize += read
            return read
        }

        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            if (!holds(sampleDataPart)) return inner.sampleData(data, length, sampleDataPart)
            room(length)
            data.readBytes(held, heldSize, length)
            heldSize += length
        }

        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
            val start = heldSize - offset - size
            if (!stripping || start < 0) {
                release()
                return inner.sampleMetadata(timeUs, flags, size, offset, cryptoData)
            }
            val unit = if (cryptoData == null) {
                DolbyVision.withoutDolbyVisionUnits(held, start, start + size)
            } else {
                held.copyOfRange(start, start + size)
            }
            inner.sampleData(ParsableByteArray(unit), unit.size, TrackOutput.SAMPLE_DATA_PART_MAIN)
            inner.sampleMetadata(timeUs, flags, unit.size, 0, cryptoData)
            // What came after the unit is the next one's beginning, held for it.
            System.arraycopy(held, start + size, held, 0, offset)
            heldSize = offset
        }

        /** Whether this part is held to be stripped; anything else first sends on what is held, as it was. */
        private fun holds(sampleDataPart: Int): Boolean {
            if (stripping && sampleDataPart == TrackOutput.SAMPLE_DATA_PART_MAIN) return true
            if (stripping) {
                release()
                stripping = false
            }
            return false
        }

        /** Sends on what is held, untouched. */
        private fun release() {
            if (heldSize == 0) return
            inner.sampleData(ParsableByteArray(held.copyOf(heldSize)), heldSize, TrackOutput.SAMPLE_DATA_PART_MAIN)
            heldSize = 0
        }

        private fun room(length: Int) {
            if (heldSize + length <= held.size) return
            held = held.copyOf(maxOf(heldSize + length, held.size * 2, 64 * 1024))
        }
    }

    companion object {
        /** Asked once: the device's decoders do not change while the app runs. */
        private val noDolbyVisionDecoder: Boolean by lazy {
            runCatching { MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_DOLBY_VISION, false, false).isEmpty() }
                .getOrDefault(false)
        }

        /** [format] as its base layer where it is Dolby Vision with one; otherwise itself. */
        fun asBaseLayer(format: Format): Format {
            if (format.sampleMimeType != MimeTypes.VIDEO_DOLBY_VISION) return format
            val mime = when (DolbyVision.baseLayer(format.codecs)) {
                DolbyVision.Base.HEVC -> MimeTypes.VIDEO_H265
                DolbyVision.Base.AVC -> MimeTypes.VIDEO_H264
                null -> return format
            }
            // No codecs string: Dolby Vision's would be read as the profile of a decoder that has none of it.
            return format.buildUpon().setSampleMimeType(mime).setCodecs(null).build()
        }
    }
}
