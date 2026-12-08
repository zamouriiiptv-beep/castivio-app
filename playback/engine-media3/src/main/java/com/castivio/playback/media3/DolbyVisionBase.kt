package com.castivio.playback.media3

import androidx.media3.common.Format
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.TrackOutput
import com.castivio.playback.api.DolbyVision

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

    private class BaseTrack(private val inner: TrackOutput) : TrackOutput by inner {
        override fun format(format: Format) = inner.format(asBaseLayer(format))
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
