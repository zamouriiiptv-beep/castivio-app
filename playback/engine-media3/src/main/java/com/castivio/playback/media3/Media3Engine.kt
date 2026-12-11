package com.castivio.playback.media3

import android.content.Context
import android.media.MediaCodec
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.NalUnitUtil
import androidx.media3.datasource.DataSink
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TeeDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import com.castivio.core.common.FrameSize
import com.castivio.core.platform.DevDiagnostics
import com.castivio.playback.api.AspectMode
import com.castivio.playback.api.AudioDelay
import com.castivio.playback.api.DecoderHealth
import com.castivio.playback.api.DecoderHealthLog
import com.castivio.playback.api.DecoderReport
import com.castivio.playback.api.DeviceLimits
import com.castivio.playback.api.EngineId
import com.castivio.playback.api.FallbackPolicy
import com.castivio.playback.api.FileEnds
import com.castivio.playback.api.FinalAddresses
import com.castivio.playback.api.FormatReport
import com.castivio.playback.api.HlsVerdicts
import com.castivio.playback.api.HopLog
import com.castivio.playback.api.HttpHops
import com.castivio.playback.api.LiveCatchUp
import com.castivio.playback.api.LiveCushion
import com.castivio.playback.api.MeasuredRate
import com.castivio.playback.api.MediaKind
import com.castivio.playback.api.MediaRequest
import com.castivio.playback.api.NalStart
import com.castivio.playback.api.NearLiveHls
import com.castivio.playback.api.OpenAttemptLog
import com.castivio.playback.api.OpenAttempts
import com.castivio.playback.api.OpeningMarks
import com.castivio.playback.api.PictureLevels
import com.castivio.playback.api.PlaybackDiagnosis
import com.castivio.playback.api.PlaybackEngine
import com.castivio.playback.api.PlaybackError
import com.castivio.playback.api.PlaybackSample
import com.castivio.playback.api.PlaybackState
import com.castivio.playback.api.PlaybackTuning
import com.castivio.playback.api.QualityReading
import com.castivio.playback.api.SourceRedaction
import com.castivio.playback.api.StreamIntegrity
import com.castivio.playback.api.Track
import com.castivio.playback.api.TrackSet
import com.castivio.playback.api.TrackType
import com.castivio.playback.api.TsScanner
import com.castivio.playback.api.VideoOutput
import com.castivio.playback.api.bytesPerMsToBps
import com.castivio.playback.api.perSecond
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Call
import okhttp3.Connection
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request

/**
 * ExoPlayer, behind Castivio's engine contract.
 *
 * ## The whole file is about one number
 *
 * The time between a URL arriving and a frame appearing. Everything below is either on
 * that path and made as short as possible, or off it and kept off it. Where a choice
 * exists between a feature and a millisecond, the millisecond wins — that is not a
 * preference, it is the product's stated contract, and the places it is exercised are
 * marked so a later change has to argue with a comment rather than with nothing.
 *
 * The three that matter most:
 *
 * **`bufferForPlaybackMs` is 500, not ExoPlayer's 2500.** This single figure is most of
 * the perceived difference between a fast player and a slow one. The buffer fills behind
 * the picture instead of in front of it.
 *
 * **No track enumeration before the first frame.** The track lists are built from
 * `onTracksChanged`, which the player raises when it already knows — nothing here asks.
 *
 * **No statistics until [sample] is called.** There is no timer and no listener maintaining
 * a bitrate. `sample` reads what the player is already holding. **One counter is kept, and
 * it is the exception that is written down:** the bytes received off the network and the
 * loads that failed, which the stream-quality monitor reads once a second through
 * [qualityReading]. It is one `AtomicLong` add per read of the body, in the transfer listener
 * that is already there, and nothing else: no clock is read, nothing is allocated, and it is
 * not on the way to the first frame.
 *
 * ## Two profiles, one class
 *
 * [EngineProfile.PRIMARY] and [EngineProfile.BACKUP] differ only in how they are
 * constructed — decoders, extractors and how forgiving the reader is. They are not two
 * classes because they are not two behaviours: the same code plays the stream, and what
 * changes is what it is willing to accept. A second class would be a second place for the
 * state mapping to drift.
 *
 * The product's backup engine is LibVLC now -- see `Media3EngineFactory` -- so the backup
 * profile here, with its forgiving transport-stream reader, is constructed by tests and
 * nothing else. The primary reads transport streams strictly; see `buildPlayer` for why it
 * stays that way for now.
 */
@OptIn(UnstableApi::class)
class Media3Engine(
    context: Context,
    private val profile: EngineProfile,
    private val tuning: PlaybackTuning,
    /**
     * How the stream's host name becomes an address: the application's own, which remembers what it found (owner,
     * 2026-12-05: on a café's weak Wi-Fi a channel stopped with "Unable to resolve host" for a host it had played from a
     * moment before). A name server that drops one answer is then a lookup answered from memory, not a channel that stops.
     */
    dns: Dns = Dns.SYSTEM,
) : PlaybackEngine {

    private val appContext = context.applicationContext

    private val _state = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _tracks = MutableStateFlow(TrackSet())
    override val tracks: StateFlow<TrackSet> = _tracks.asStateFlow()

    private val _firstFrameAtMs = MutableStateFlow<Long?>(null)
    override val firstFrameAtMs: StateFlow<Long?> = _firstFrameAtMs.asStateFlow()

    private val _videoAspectRatio = MutableStateFlow<Float?>(null)
    override val videoAspectRatio: StateFlow<Float?> = _videoAspectRatio.asStateFlow()

    private val _videoSize = MutableStateFlow<FrameSize?>(null)
    override val videoSize: StateFlow<FrameSize?> = _videoSize.asStateFlow()

    private val _cues = MutableStateFlow<List<String>>(emptyList())
    override val cues: StateFlow<List<String>> = _cues.asStateFlow()

    private val _diagnosis = MutableStateFlow<PlaybackDiagnosis?>(null)
    override val diagnosis: StateFlow<PlaybackDiagnosis?> = _diagnosis.asStateFlow()

    /** The source currently open, already stripped of its query. For the report only. */
    private var openedSource: String? = null

    /** When [open] was called, so the start-up figure is a measurement and not a guess. */
    private var openedAtMs: Long = 0

    /**
     * The server's half of the open in progress: when it answered, and when its first bytes
     * arrived. See [openingMarks].
     *
     * One object per open, written by the loader's thread -- the HTTP source reports from
     * wherever it is reading -- and replaced, never cleared, by the next open. A report that
     * is still on its way for the source before lands in that source's object, which nothing
     * reads any more, rather than in this one.
     */
    @Volatile
    private var transferMarks: TransferMarks? = null

    /**
     * Whether what the player reports now is about the source open now.
     *
     * An engine kept for the next channel is handed it while the last one is still in flight on
     * the playback thread, and what the player had already said about it -- a frame rendered,
     * an error, a caption, its tracks -- is on its way to this thread when the next source is
     * set. Each of those would be read as the new channel's: a frame lifting the loading overlay
     * over a picture that is not there yet, an error sending a healthy channel to the backup.
     *
     * So an open closes this before it sets the source, and a message sent through the player
     * behind the new source opens it again. The playback thread handles its messages in order,
     * so everything it said about the old source arrives before the message and everything about
     * the new one after it. Every callback below that reports on the source checks it.
     */
    private var current = true

    /** Which open closed the gate last, so a message from an earlier open cannot open it. */
    private var generation = 0

    /** The device's half, which the player reports on this thread with its other callbacks. */
    private var tracksCallbackAt: Long = 0
    private var tracksProcessingMs: Long? = null
    private var tracksKnownAt: Long = 0
    private var decoderReuseResult: Int? = null
    private var decoderReuseDiscardReasons: Int? = null
    private var readyAt: Long = 0
    private var decoderReadyAt: Long = 0
    private var decoderInitMs: Long? = null
    private var decoderKept = false

    /** The last video decoder the player built for this source, by the platform's name: evidence for a failure report. */
    private var videoDecoderName: String? = null

    /** Whether the source open now is a live one: the live window can be fallen behind. */
    private var liveRequest = false

    /** The live channel's cushion, or null for anything else: see [LiveCushion]. */
    private var cushion: LiveCushion? = null

    /** Where the film open now was redirected to, for its later requests; null for a channel. See [FinalAddresses]. */
    @Volatile
    private var finalAddresses: FinalAddresses? = null

    /** The film open now's first and last bytes, kept from its own reads for the subtitle hash; null for a channel. */
    @Volatile
    private var ends: FileEnds? = null

    /** The address [ends] watches: the film's own, as the player asks for it. */
    @Volatile
    private var endsUrl: String? = null

    override val fileEnds: FileEnds? get() = ends

    /** The address of the live channel opened nearer the broadcast, or null: see [BurstSkippingDataSource]. */
    @Volatile
    private var nearLiveTarget: String? = null

    /**
     * The channel asked for nearer the broadcast and opened as its playlist twin, until its first picture says the server
     * serves one -- see [NearLiveHls]. Null once the picture is up, and for every other open.
     */
    @Volatile
    private var playlistTrial: MediaRequest? = null

    /** The source open now is a live channel's playlist twin: its distance from the broadcast is the player's own to keep. */
    private var playingTwin = false

    /** Where the trial's deadline is posted: the player's own thread, where everything else about an open happens. */
    private val trialClock = Handler(Looper.getMainLooper())

    init {
        // The servers that refused a playlist, kept on the device: see [HlsVerdicts]. Read when first asked about, by
        // which time the storage has read its file off the main thread.
        HlsVerdicts.keepIn(PreferencesHlsKeeper(appContext))
        // The kinds of picture this device's decoder already failed on: see [DeviceLimits].
        DeviceLimits.keepIn(PreferencesDeviceLimitsKeeper(appContext))
    }

    private var videoFormat: Format? = null

    /**
     * Whether the device's own decoder said the chosen picture is more than it can do (owner, 2026-12-11): a 4K HEVC
     * Main 10 film on a phone whose decoder stops at 1080p. Read from the track support Media3 already worked out, so
     * a decoding failure that follows is named for what it is -- beyond this device -- and not as a broken stream.
     */
    private var videoBeyondDevice = false

    /** The device's decoder refused the picture beforehand, or the picture is too heavy to be decoded in software. */
    private fun pictureBeyondDevice(): Boolean =
        videoBeyondDevice || videoFormat?.let { FallbackPolicy.tooHeavyForSoftware(it.width, it.height) } == true

    /**
     * The same question asked of the failure itself, which carries the picture the video renderer had and what the device
     * said of it. Other Mommy reached the backup by itself, with no card (owner, 2026-12-11): the decoder can fail before
     * the tracks are reported, so neither of the fields above was set yet -- the exception was the only witness.
     */
    private fun failureBeyondDevice(error: PlaybackException): Boolean {
        val renderer = (error as? ExoPlaybackException)?.takeIf { it.type == ExoPlaybackException.TYPE_RENDERER } ?: return false
        val format = renderer.rendererFormat ?: return false
        if (format.sampleMimeType?.startsWith("video/") != true) return false
        return renderer.rendererFormatSupport == C.FORMAT_EXCEEDS_CAPABILITIES ||
            FallbackPolicy.tooHeavyForSoftware(format.width, format.height)
    }

    /** A video picture this device cannot do, by what was learnt while opening or by what the failure says. */
    private fun beyondDevice(error: PlaybackException): Boolean =
        profile == EngineProfile.PRIMARY && (pictureBeyondDevice() || failureBeyondDevice(error))
    private var audioFormat: Format? = null

    /**
     * The picture as the viewer sees it, which is not what the format says.
     *
     * A phone records portrait by writing a landscape frame plus a rotation in the
     * container, so the coded size of the file on screen was 720×1280 while every pixel of
     * it was drawn 1280×720. `onVideoSizeChanged` is the callback that has already applied
     * that rotation; the format has not. The statistics panel is read by someone looking at
     * the picture, so it is given the size of the picture.
     */
    private var displayWidth: Int? = null
    private var displayHeight: Int? = null

    /**
     * Whether this source has a picture at all. Null until the container has said.
     *
     * It exists because "the first frame" is a video idea and a music file does not have
     * one. See [markOpened].
     */
    private var hasVideoTrack: Boolean? = null

    /**
     * Whether the source in hand was asked for as a sound and nothing else: see [MediaRequest.audioOnly].
     *
     * Set by every open, so a kept engine that played a station and is handed a channel next draws the channel.
     */
    private var audioOnlyOpen = false

    /**
     * The HTTP source, kept so that an open can give it the request's own headers.
     *
     * Providers redirect http to https and back, sometimes twice. Refusing to follow is the
     * single most common cause of a stream that "does not exist" and plays perfectly in every
     * other application.
     */
    private val networkEvents = EventListener.Factory { call ->
        val marks = transferMarks
        if (marks == null || marks.generation != generation || transferMarks !== marks ||
            marks.url != call.request().url.toString()
        ) {
            EventListener.NONE
        } else {
            object : EventListener() {
                private var dnsStartedAt = 0L
                private var connectStartedAt = 0L
                private var tlsStartedAt = 0L
                private var requestHeadersEndedAt = 0L
                private var pendingTtfbMs = -1L

                /** Each response of the chain on its own, for a measuring build: see [HopLog]. Null in any other. */
                private val hops = marks.hops

                override fun callStart(call: Call) {
                    hops?.callStarted()
                }

                override fun dnsStart(call: Call, domainName: String) {
                    dnsStartedAt = SystemClock.elapsedRealtime()
                    hops?.dnsStarted()
                }

                override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<java.net.InetAddress>) {
                    addElapsed(marks.dnsMs, dnsStartedAt)
                    dnsStartedAt = 0L
                    hops?.dnsEnded()
                }

                override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
                    connectStartedAt = SystemClock.elapsedRealtime()
                    hops?.connectStarted()
                }

                override fun connectEnd(
                    call: Call,
                    inetSocketAddress: InetSocketAddress,
                    proxy: Proxy,
                    protocol: Protocol?,
                ) {
                    addElapsed(marks.tcpMs, connectStartedAt)
                    connectStartedAt = 0L
                    hops?.connectEnded()
                }

                override fun connectFailed(
                    call: Call,
                    inetSocketAddress: InetSocketAddress,
                    proxy: Proxy,
                    protocol: Protocol?,
                    ioe: IOException,
                ) {
                    connectStartedAt = 0L
                    tlsStartedAt = 0L
                    hops?.connectFailed()
                }

                override fun secureConnectStart(call: Call) {
                    tlsStartedAt = SystemClock.elapsedRealtime()
                    hops?.secureStarted()
                }

                override fun secureConnectEnd(call: Call, handshake: Handshake?) {
                    addElapsed(marks.tlsMs, tlsStartedAt)
                    tlsStartedAt = 0L
                    hops?.secureEnded()
                }

                override fun connectionAcquired(call: Call, connection: Connection) {
                    hops?.connectionAcquired()
                }

                override fun requestHeadersEnd(call: Call, request: Request) {
                    requestHeadersEndedAt = SystemClock.elapsedRealtime()
                    // The host is compared with the last hop's and forgotten: nothing of it reaches the panel.
                    hops?.requestSent(request.url.host, request.url.isHttps)
                }

                override fun responseHeadersStart(call: Call) {
                    pendingTtfbMs = if (requestHeadersEndedAt != 0L) {
                        (SystemClock.elapsedRealtime() - requestHeadersEndedAt).coerceAtLeast(0L)
                    } else {
                        -1L
                    }
                    requestHeadersEndedAt = 0L
                    hops?.responseBegan()
                }

                override fun responseHeadersEnd(call: Call, response: okhttp3.Response) {
                    // OkHttp emits these callbacks for every response in a redirect chain.
                    // Keep the latest response's TTFB so the final value replaces any
                    // intermediate 3xx response measurement.
                    if (pendingTtfbMs >= 0L) marks.ttfbMs.set(pendingTtfbMs)
                    pendingTtfbMs = -1L
                    // The address only to fingerprint where the chain ended; see [HopLog.answered].
                    hops?.answered(response.code, response.request.url.toString())
                }

                override fun requestFailed(call: Call, ioe: IOException) {
                    hops?.failed(OpenAttemptProbes.describeFailure(ioe))
                }

                override fun responseFailed(call: Call, ioe: IOException) {
                    hops?.failed(OpenAttemptProbes.describeFailure(ioe))
                }

                override fun callFailed(call: Call, ioe: IOException) {
                    hops?.failed(OpenAttemptProbes.describeFailure(ioe))
                }
            }
        }
    }

    private val httpClient = OkHttpClient.Builder()
        // The process's connections, not this engine's: see [sharedConnections].
        .connectionPool(sharedConnections)
        .dns(dns)
        .connectTimeout(CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
        .readTimeout(READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
        // ExoPlayer owns load retries; do not add invisible transport retries underneath it.
        .retryOnConnectionFailure(false)
        .followRedirects(true)
        .followSslRedirects(true)
        .eventListenerFactory(networkEvents)
        .build()

    private val http = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(httpClient)

    /** How the stream's host is looked up: the one given, for a test to see it is the application's. */
    internal val nameLookups: Dns get() = httpClient.dns

    /**
     * The HTTP source the player reads the stream through. In a measuring build, each source it makes is read in passing by
     * the transport-stream scanner of the open that asked for it -- see [TsProbeSink] -- and in any other it is the plain
     * source, which is all it ever was.
     *
     * Made for each load, and so after the open has set [transferMarks]: a load that begins before there are marks, or for a
     * source other than the one open, reads nothing. Declared here, before the player, because the player is built from it.
     */
    private val probedHttp = DataSource.Factory {
        // A film's requests after its first go to where the first was redirected: see [FinalAddressDataSource].
        val redirected = http.createDataSource().let { source -> finalAddresses?.let { FinalAddressDataSource(source, it) } ?: source }
        // Outside the redirect, so it sees the film's own address: its ends are kept for the subtitle hash -- see [FileEnds].
        val watched = ends
        val watchedUrl = endsUrl
        val plain = if (watched != null && watchedUrl != null) FileEndsDataSource(redirected, watched, watchedUrl) else redirected
        val marks = transferMarks
        // The channel asked for nearer the broadcast: its held seconds are read and not shown. See [BurstSkip].
        val source = nearLiveTarget?.let { target ->
            BurstSkippingDataSource(
                plain,
                target,
                onSkipped = { skipped, took -> Log.i(TAG, "near live: skipped ${skipped} ms of the stream in ${took} ms") },
                onHolding = { holding -> marks?.holding?.set(holding) },
            )
        } ?: plain
        val scanner = marks?.scanner
        if (marks == null || scanner == null) source else TeeDataSource(source, TsProbeSink(marks, scanner))
    }

    /**
     * Built eagerly with the engine, because the first thing that happens to an engine is
     * that something opens a URL on it. Deferring construction would move the renderer and
     * decoder setup — tens of milliseconds of it — from where nobody is waiting to the
     * exact moment somebody is.
     */
    /**
     * The sound's sink, wrapped so the picture's clock can be read early or late by the viewer's delay -- see
     * [DelayedClockSink]. Declared before [player], whose building sets it.
     */
    @Volatile
    private var delaySink: DelayedClockSink? = null

    private val player: ExoPlayer = buildPlayer()

    private fun buildPlayer(): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink? = super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
                ?.let { sink -> DelayedClockSink(sink).also { delaySink = it } }
        }.apply {
            when (profile) {
                // Hardware only, and fail rather than crawl: a software fallback that
                // engages silently turns a fast channel into a hot phone at four frames a
                // second, and the user has no way to know why. When hardware refuses, the
                // backup engine is the answer, and it is chosen deliberately.
                EngineProfile.PRIMARY -> {
                    setEnableDecoderFallback(false)
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                }
                // Everything the primary refused. Decoder fallback walks down the device's
                // decoder list instead of giving up on the first one, which is what plays
                // the odd profiles providers ship.
                EngineProfile.BACKUP -> {
                    setEnableDecoderFallback(true)
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                }
            }
        }

        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                tuning.minBufferMs,
                tuning.maxBufferMs,
                tuning.bufferForPlaybackMs,
                tuning.bufferForPlaybackAfterRebufferMs,
            )
            .setPrioritizeTimeOverSizeThresholds(tuning.prioritizeTimeOverSizeThresholds)
            .apply { if (tuning.targetBufferBytes > 0) setTargetBufferBytes(tuning.targetBufferBytes) }
            .build()

        val extractors = DefaultExtractorsFactory().apply {
            if (profile == EngineProfile.BACKUP) {
                // An IPTV transport stream frequently declares nothing useful in its PMT.
                // The strict reader believes the declaration and finds no tracks; this one
                // looks for the streams that are actually there.
                setTsExtractorFlags(
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                        DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                        DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS,
                )
                setConstantBitrateSeekingEnabled(true)
            }
            // **Not on the primary until a television has said so.**
            //
            // The primary opens every channel, and it keeps the strict reader the channels
            // that play today are played with. `FLAG_DETECT_ACCESS_UNITS` is documented as a
            // flag to leave off for a stream that carries access unit delimiters -- many IPTV
            // channels do -- and on one it splits every picture into a delimiter-only sample
            // and the picture. Whether a box's decoder minds is a question for the box. The
            // channels the strict reader cannot open still go to the backup engine, as they
            // always have.
        }

        val sources = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(appContext, probedHttp),
            // Dolby Vision read as the picture under it where the device cannot decode Dolby Vision (owner, 2026-12-08).
            DolbyVisionBaseExtractors(extractors),
        )
            // A provider that answers 5xx is asked once more, two seconds later, and then left alone (owner, 2026-12-09).
            .setLoadErrorHandlingPolicy(ProviderBusyPolicy())

        return ExoPlayer.Builder(appContext)
            .setRenderersFactory(renderers)
            .setLoadControl(load)
            .setMediaSourceFactory(sources)
            .setTrackSelector(DefaultTrackSelector(appContext))
            .build()
        // The listener is attached in the `init` block at the bottom of this class, not
        // here. See the comment there — attaching it here is what stopped this engine from
        // ever being constructible.
    }

    override fun setVideoOutput(output: VideoOutput?) {
        when (output) {
            null -> player.clearVideoSurface()
            is VideoOutput.Platform -> {
                val view = output.view
                require(view is SurfaceView) {
                    "Media3Engine draws into a SurfaceView; it was handed a ${view.javaClass.name}"
                }
                player.setVideoSurfaceView(view)
            }
        }
    }

    /**
     * The critical path, in full.
     *
     * Six statements, and nothing in them touches the network except the player itself.
     * No metadata lookup, no guide, no artwork, no probe of the URL to decide anything —
     * a HEAD request "just to check" would put a whole round trip in front of the picture
     * to learn something the player is about to find out anyway.
     */
    override fun open(media: MediaRequest) = openGuarded(media, tryPlaylist = true)

    private fun openGuarded(media: MediaRequest, tryPlaylist: Boolean) {
        // Wrapped, because everything below can throw on a real device and none of it is
        // worth ending the process for: a content URI whose permission was revoked while
        // the list was on screen, a scheme no data source claims, a malformed link out of
        // a provider. Each of those is a card the user can act on, and a crash is not.
        runCatching { openInternal(media, tryPlaylist) }.onFailure { error ->
            // Classified from the throwable rather than defaulted. A SecurityException on a
            // content URI and an unknown scheme are different problems with different
            // answers, and both used to arrive here as UNKNOWN and leave as "unsupported".
            val reason = classify(error)
            Log.e(TAG, "$reason opening ${safeSource(media.url)}", error)
            _diagnosis.value = PlaybackDiagnosis(
                engine = profile.id,
                reason = reason,
                causes = chain(error),
                source = safeSource(media.url),
            )
            _state.value = PlaybackState.Failed(reason, error)
        }
    }

    private fun openInternal(media: MediaRequest, tryPlaylist: Boolean = true) {
        // Closed before anything else, so nothing the player says about the source before
        // this one is taken as being about this one. See [current].
        current = false
        val mine = ++generation
        openedAtMs = SystemClock.elapsedRealtime()
        // **A channel asked for nearer the broadcast is tried as its playlist first**, where its server has not refused
        // one -- see [NearLiveHls]. The deadline is posted now and stands only for this open.
        val twin = if (tryPlaylist && media.nearLive && media.kind == MediaKind.LIVE) {
            NearLiveHls.twinOf(media.url)?.takeIf { HlsVerdicts.worthTrying(NearLiveHls.serverOf(media.url)) }
        } else {
            null
        }
        val address = twin ?: media.url
        playlistTrial = if (twin != null) media else null
        playingTwin = twin != null
        trialClock.removeCallbacksAndMessages(null)
        if (twin != null) {
            // The server is given [NearLiveHls.ANSWER_MS] to answer; its answer starts the trial's own time: [trialAnswered].
            trialClock.postDelayed({
                if (generation == mine && playlistTrial != null && _firstFrameAtMs.value == null) {
                    backToTransportStream("no answer in ${NearLiveHls.ANSWER_MS} ms")
                }
            }, NearLiveHls.ANSWER_MS)
        }
        frameMeter.reset()
        bitMeter.reset()
        receiveMeter.reset()
        // The tries at the address are kept only by a measuring build: a release build has no log, and the listener below
        // does what it did before.
        transferMarks = TransferMarks(
            url = address,
            generation = mine,
            attempts = if (DevDiagnostics.enabled) OpenAttemptLog(openedAtMs, SystemClock::elapsedRealtime) else null,
            hops = if (DevDiagnostics.enabled) HopLog(openedAtMs, SystemClock::elapsedRealtime, address) else null,
            scanner = if (DevDiagnostics.enabled) TsScanner() else null,
            health = if (DevDiagnostics.enabled) DecoderHealthLog() else null,
            epochMs = openedAtMs,
        )
        droppedFrames = 0
        stalls = 0
        stalledMs = 0
        stallStartedAt = 0
        marginTotalRead = 0
        marginCountRead = 0
        lastMargin = null
        tunnelAsked = media.tunneling && media.audioDelayMs == 0 && !((media.picture.adjusted || media.picturePass) && !media.audioOnly)
        setAudioDelay(media.audioDelayMs)
        tracksCallbackAt = 0
        tracksProcessingMs = null
        tracksKnownAt = 0
        decoderReuseResult = null
        decoderReuseDiscardReasons = null
        readyAt = 0
        decoderReadyAt = 0
        decoderInitMs = null
        decoderKept = false
        videoDecoderName = null
        openedSource = safeSource(address)
        _diagnosis.value = null
        _firstFrameAtMs.value = null
        _tracks.value = TrackSet()
        videoFormat = null
        videoBeyondDevice = false
        audioFormat = null
        hasVideoTrack = null
        audioOnlyOpen = media.audioOnly
        _videoAspectRatio.value = null
        _videoSize.value = null
        // A fresh engine starts with these empty, and a kept one has to: the caption on screen
        // when the channel changed is the last channel's, and the callback that would have
        // cleared it is one of the ones the gate turns away.
        _cues.value = emptyList()
        displayWidth = null
        displayHeight = null
        _state.value = PlaybackState.Opening
        liveRequest = media.kind == MediaKind.LIVE
        // A film's own, for its later requests. Never a channel's: its server refuses a final address asked again.
        finalAddresses = if (liveRequest) null else FinalAddresses(SystemClock::elapsedRealtime)
        // A film's ends, kept from the reads it makes anyway; a channel has no file to hash.
        ends = if (liveRequest) null else FileEnds()
        endsUrl = if (liveRequest) null else address
        // The seconds this channel holds against the network, starting where this kind of network last needed: see [LiveCushion].
        cushion = if (liveRequest) LiveCushion(networkKind(), SystemClock.elapsedRealtime()) else null
        // A playlist of segments (HLS) has no held seconds to skip: its own live offset already places it.
        nearLiveTarget = media.url.takeIf { twin == null && media.nearLive && liveRequest && !it.contains(".m3u8", ignoreCase = true) }

        // The request's headers and user agent, which the backup engine was always given and
        // this one was not, so that both honour the same request. Nothing in the catalogue
        // fills either yet, so today both are empty and the platform's default agent is
        // sent, as before.
        val agent = media.headers.entries.firstOrNull { it.key.equals(USER_AGENT, ignoreCase = true) }
        // Never OkHttp's own agent (owner, 2026-12-11): a provider refused every film with its private code 460 to this
        // engine while it served the same films to other players, and the catalogue -- asked with the app's agent -- loads.
        http.setUserAgent(media.userAgent ?: agent?.value ?: DEFAULT_USER_AGENT)
        http.setDefaultRequestProperties(media.headers.filterKeys { !it.equals(USER_AGENT, ignoreCase = true) })

        val item = MediaItem.Builder()
            .setUri(address)
            .apply { if (twin != null) setMimeType(MimeTypes.APPLICATION_M3U8) }
            // Live wants the edge, not the start of the window. Without this a channel
            // with a long DVR window opens minutes behind and the user thinks the app is
            // showing them the wrong programme.
            .apply {
                if (media.kind == MediaKind.LIVE) {
                    setLiveConfiguration(
                        MediaItem.LiveConfiguration.Builder()
                            .setTargetOffsetMs(LIVE_TARGET_OFFSET_MS)
                            .build(),
                    )
                }
            }
            .build()

        // **The picture adjusted on the graphics chip**, where the viewer asked and the device can afford it -- see
        // [PictureEffect]. The pass is set up before the source, and only when it is to come or go: an engine kept for the
        // next channel keeps it, and the levels it draws with are the knobs', which follow the request.
        adjustAsked = (media.picture.adjusted || media.picturePass) && !media.audioOnly
        val adjustOn = adjustAsked
        knobs.levels = media.picture
        if (adjustOn != effectsOn) {
            player.setVideoEffects(if (adjustOn) listOf(PictureEffect(knobs, sharpenHeight)) else emptyList())
            effectsOn = adjustOn
        }
        player.setMediaItem(item)
        // A track chosen on the last channel was a choice about that channel. A fresh engine
        // has none, and this one is handed the next channel as if it were fresh.
        val choices = player.trackSelectionParameters
        // **A channel plays without subtitles, entirely.** Text is a track type switched off for it: nothing selects a
        // text track, nothing decodes one and nothing is drawn, whatever the stream declares in its table -- teletext,
        // DVB subtitles, captions. Anything else gets text back, so an engine kept across kinds is never left without.
        val textOff = media.kind == MediaKind.LIVE
        val textWasOff = C.TRACK_TYPE_TEXT in choices.disabledTrackTypes
        // **A station plays without a picture, entirely.** Video is a track type switched off for it, like text for a
        // channel: whatever picture the stream declares is neither selected nor decoded -- there is nowhere to draw it,
        // and a decoder fed for nothing is battery spent on a screen that is not there. Anything else gets video back.
        val videoOff = media.audioOnly
        val videoWasOff = C.TRACK_TYPE_VIDEO in choices.disabledTrackTypes
        // **The highest quality from the start**, when the viewer asked for it (Settings → Player): a source offered at
        // several qualities is not begun low and climbed, and a source with one is unchanged.
        val highest = media.highestQuality
        val highestWas = choices.forceHighestSupportedBitrate
        // **Tunneled**, when the viewer asked for it (Settings → Player): the picture and the sound handed to the device's
        // own chip. The track selector turns it on only where the device's decoders can tunnel this source.
        // Not with an adjusted picture: tunneling hands the picture past the graphics chip that would adjust it.
        val tunnel = media.tunneling && media.audioDelayMs == 0 && !effectsOn
        val tunnelWas = (choices as? DefaultTrackSelector.Parameters)?.tunnelingEnabled ?: false
        if (choices.overrides.isNotEmpty() || textWasOff != textOff || videoWasOff != videoOff ||
            highestWas != highest || tunnelWas != tunnel
        ) {
            val chosen = choices.buildUpon()
                .clearOverrides()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, textOff)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, videoOff)
                .setForceHighestSupportedBitrate(highest)
                .build()
            player.trackSelectionParameters =
                (chosen as? DefaultTrackSelector.Parameters)?.buildUpon()?.setTunnelingEnabled(tunnel)?.build() ?: chosen
        }
        // Behind the new source on the playback thread, so it arrives here after everything
        // the player said about the old one and before anything it says about this one.
        player.createMessage { _, payload ->
            if (payload != mine) return@createMessage
            current = true
            // The last source can fail in the moment it is replaced, and an error stops the
            // player -- after `prepare` below had already been turned away, because the stop had
            // not reached this thread yet. Everything about the old source has arrived by now,
            // so a player left idle by it is prepared here, for this one.
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        }
            .setPayload(mine)
            .setLooper(player.applicationLooper)
            .send()
        player.prepare()
        player.playWhenReady = true
    }

    /**
     * The playlist twin gave no picture -- refused, or slow -- so the server is remembered as one whose transport streams are
     * opened, and this channel's is, as it would have been without the trial: see [NearLiveHls].
     */
    /**
     * The playlist's server answered, on the loader's thread: from now the trial is the playlist's own -- [NearLiveHls.TRIAL_MS]
     * for a picture -- and not the server's wait, which is what it was measured on before.
     */
    private fun trialAnswered(of: Int) {
        trialClock.post {
            if (generation != of || playlistTrial == null || _firstFrameAtMs.value != null) return@post
            trialClock.removeCallbacksAndMessages(null)
            trialClock.postDelayed({
                if (generation == of && playlistTrial != null && _firstFrameAtMs.value == null) {
                    backToTransportStream("no picture ${NearLiveHls.TRIAL_MS} ms after the answer")
                }
            }, NearLiveHls.TRIAL_MS)
        }
    }

    /** [lasting]: the server refused the playlist, which is kept on the device; a slow one is kept while the app runs. */
    private fun backToTransportStream(why: String, lasting: Boolean = false) {
        val media = playlistTrial ?: return
        playlistTrial = null
        HlsVerdicts.refuse(NearLiveHls.serverOf(media.url), lasting)
        Log.i(TAG, "near live: no playlist ($why) -- the transport stream instead")
        openGuarded(media, tryPlaylist = false)
    }

    /**
     * Kept for the next channel, rather than released and built again. See
     * [PlaybackEngine.reusable] for what that promises, and [current] for how it is kept.
     *
     * Setting a new source is what ExoPlayer is built for: the playback thread stops the old
     * one, disables the renderers and keeps their decoders, and a decoder that can take the
     * next stream's format is used again rather than built. None of that waits on the main
     * thread, which is where releasing a player and building one both do their waiting.
     */
    override val reusable: Boolean get() = true

    override fun play() {
        player.playWhenReady = true
    }

    override fun pause() {
        player.playWhenReady = false
    }

    override fun stop() {
        player.stop()
        player.clearMediaItems()
        _state.value = PlaybackState.Idle
        _firstFrameAtMs.value = null
        hasVideoTrack = null
        _videoAspectRatio.value = null
        _videoSize.value = null
        _cues.value = emptyList()
    }

    override fun seekTo(positionMs: Long) {
        if (player.isCurrentMediaItemSeekable) player.seekTo(positionMs)
    }

    override fun selectTrack(track: Track) {
        val groups = player.currentTracks.groups
        for (group in groups) {
            for (i in 0 until group.length) {
                if (trackId(group, i) != track.id) continue
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                    .build()
                return
            }
        }
    }

    override fun setAudioDelay(delayMs: Int) {
        delaySink?.delayUs = AudioDelay.clamped(delayMs) * 1_000L
    }

    override fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
    }

    override fun setAspect(mode: AspectMode) {
        // The scaling a `SurfaceView` does is the view's, not the player's, so this is
        // recorded and read by the composition rather than pushed into ExoPlayer.
        aspect = mode
    }

    /** Read by the player screen to size its surface. */
    @Volatile
    var aspect: AspectMode = AspectMode.FIT
        private set

    /**
     * One reading, from what the player already holds.
     *
     * Every line is a field access, except the frame rate and the bitrate a stream does not
     * declare: those are measured from two readings of counters the engine already keeps
     * (owner, 2026-12-01). Nothing here runs unless the user has opened the panel.
     */
    override fun sample(): PlaybackSample? {
        if (_state.value is PlaybackState.Idle) return null
        val video = videoFormat
        val audio = audioFormat
        val started = _firstFrameAtMs.value
        return PlaybackSample(
            width = shownSize(displayWidth, video?.width),
            height = shownSize(displayHeight, video?.height),
            frameRate = video?.frameRate?.takeIf { it > 0f } ?: measuredFrameRate(),
            videoCodec = video?.sampleMimeType,
            audioCodec = audio?.sampleMimeType,
            bitrateBps = currentBitrate() ?: measuredBitrate(),
            bufferedMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0),
            droppedFrames = droppedFrames,
            startupMs = started?.let { it - openedAtMs },
            engine = profile.id,
            decoderName = videoDecoderName,
            interlaced = interlaced(video),
            stalls = stalls,
            stalledMs = stalledMs + (stallStartedAt.takeIf { it != 0L }?.let { SystemClock.elapsedRealtime() - it } ?: 0L),
            networkBps = receiveRate(),
            frameMarginUs = frameMargin(),
            tunneling = if (tunnelAsked) canTunnel(video?.sampleMimeType) else null,
            sharpening = if (adjustAsked) effectsOn else null,
            liveLatencyMs = if (liveRequest) liveLatency() else null,
            reconnects = transferMarks?.loadErrors?.get()?.toInt() ?: 0,
            audioChannels = audio?.channelCount?.takeIf { it > 0 },
            audioSampleRate = audio?.sampleRate?.takeIf { it > 0 },
        )
    }

    override fun frameRate(): Float? = videoFormat?.frameRate?.takeIf { it > 0f } ?: measuredFrameRate()

    override val tunneled: Boolean
        get() = tunnelAsked && canTunnel(videoFormat?.sampleMimeType)

    /**
     * A live channel a few per cent fast while it is far behind the broadcast, and normal once it is near -- see
     * [LiveCatchUp]. Only a live source opened as one, with its picture up; the speed is the player's own, so a viewer's
     * speed on a film is never touched here.
     */
    override fun keepUpWithLive() {
        if (!liveRequest || !current || _firstFrameAtMs.value == null) return
        // A playlist twin is placed by its own live offset, which the player keeps: see [NearLiveHls].
        if (playingTwin) return
        val keeping = cushion ?: return
        keeping.tick(SystemClock.elapsedRealtime())
        val now = player.playbackParameters.speed
        val speed = LiveCatchUp.speedFor(liveLatency(), now, keeping.cushionMs)
        if (speed != now) player.setPlaybackSpeed(speed)
    }

    /** The kind of network the device is on now, which is what a cushion is remembered by: see [CushionMemory]. */
    private fun networkKind(): String {
        val connectivity = appContext.getSystemService(android.net.ConnectivityManager::class.java) ?: return NETWORK_OTHER
        val caps = runCatching { connectivity.getNetworkCapabilities(connectivity.activeNetwork) }.getOrNull() ?: return NETWORK_OTHER
        return when {
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            else -> NETWORK_OTHER
        }
    }

    /** Behind the newest a live stream has sent: the stated live offset, or what is held ahead. */
    private fun liveLatency(): Long {
        val offset = player.currentLiveOffset
        if (offset != C.TIME_UNSET && offset >= 0) return offset
        return (player.bufferedPosition - player.currentPosition).coerceAtLeast(0)
    }

    /** The frames' average margin since the last reading, from the decoder's own sums. */
    private fun frameMargin(): Long? {
        val counters = player.videoDecoderCounters ?: return null
        counters.ensureUpdated()
        val total = counters.totalVideoFrameProcessingOffsetUs
        val count = counters.videoFrameProcessingOffsetCount
        val frames = count - marginCountRead
        val margin = if (frames > 0) (total - marginTotalRead) / frames else lastMargin
        marginTotalRead = total
        marginCountRead = count
        lastMargin = margin
        return margin
    }

    /** Whether the device has a decoder that can tunnel [mime]. The platform's list is cached by Media3. */
    private fun canTunnel(mime: String?): Boolean {
        if (mime == null) return false
        return runCatching { MediaCodecUtil.getDecoderInfos(mime, false, true).isNotEmpty() }.getOrDefault(false)
    }

    /**
     * Whether an H.264 picture is interlaced, from its own sequence header: a picture coded in frames only is not. Read
     * from the header the container already handed over -- nothing is fetched or decoded for it -- and only while the
     * statistics panel reads. Null for another codec, or a header that cannot be read.
     */
    private fun interlaced(format: Format?): Boolean? {
        if (format?.sampleMimeType != MimeTypes.VIDEO_H264) return null
        val sps = format.initializationData.firstOrNull() ?: return null
        val header = NalStart.headerOf(sps) ?: return null
        return runCatching { !NalUnitUtil.parseSpsNalUnit(sps, header, sps.size).frameMbsOnlyFlag }.getOrNull()
    }

    /**
     * The open in progress, step by step, from what the player and its HTTP source reported.
     *
     * Read once by the player, when the first frame arrives or the source is given up. Every
     * step is timed where it happened -- the server's on the loader's thread, the decoder's on
     * the playback thread -- except the tracks, which are timed as their callback arrives here.
     */
    override fun openingMarks(): OpeningMarks {
        fun since(at: Long): Long? = if (at == 0L) null else at - openedAtMs
        val transfer = transferMarks
        return OpeningMarks(
            serverAnsweredMs = transfer?.let { since(it.answeredAt.get()) },
            firstBytesMs = transfer?.let { since(it.firstBytesAt.get()) },
            bytesReceived = transfer?.received?.get() ?: 0L,
            holdingBytes = transfer?.holding?.get() ?: false,
            dnsMs = transfer?.let { it.dnsMs.get().takeIf { value -> value >= 0L } },
            tcpMs = transfer?.let { it.tcpMs.get().takeIf { value -> value >= 0L } },
            tlsMs = transfer?.let { it.tlsMs.get().takeIf { value -> value >= 0L } },
            ttfbMs = transfer?.let { it.ttfbMs.get().takeIf { value -> value >= 0L } },
            tracksCallbackMs = since(tracksCallbackAt),
            tracksProcessingMs = tracksProcessingMs,
            tracksKnownMs = since(tracksKnownAt),
            decoderReuseResult = decoderReuseResult,
            decoderReuseDiscardReasons = decoderReuseDiscardReasons,
            decoderReadyMs = since(decoderReadyAt),
            decoderInitMs = decoderInitMs,
            decoderKept = decoderKept,
            firstFrameMs = _firstFrameAtMs.value?.let { it - openedAtMs },
            readyMs = since(readyAt),
            attempts = transfer?.attempts?.snapshot() ?: OpenAttempts.NONE,
            hops = transfer?.hops?.snapshot() ?: HttpHops.NONE,
            integrity = transfer?.scanner?.snapshot(SystemClock.elapsedRealtime() - openedAtMs) ?: StreamIntegrity.NONE,
            decoder = decoderHealth(),
        )
    }

    /**
     * What the video decoder did with the frames since the source was opened: its own counters, which the player keeps, and the
     * events the analytics listener counted. Read where the player is read -- on its own thread -- and only in a measuring build,
     * which is the only one that has a log.
     */
    private fun decoderHealth(): DecoderHealth {
        val log = transferMarks?.health ?: return DecoderHealth.NONE
        val counters = player.videoDecoderCounters ?: return log.snapshotEvents()
        counters.ensureUpdated()
        return log.snapshot(
            rendered = counters.renderedOutputBufferCount,
            dropped = counters.droppedBufferCount,
            skipped = counters.skippedOutputBufferCount,
            toKeyFrame = counters.droppedToKeyframeCount,
            longestRun = counters.maxConsecutiveDroppedBufferCount,
        )
    }

    /**
     * How the stream is arriving, from what the player and its HTTP source already hold.
     *
     * The bytes are the count the transfer listener keeps, the buffer is the player's own, and the faults are the loads that
     * failed and were tried again. Three field reads, called once a second or so by the monitor while a stream plays: it
     * starts nothing, asks the server nothing and changes nothing about how the stream is buffered. Read on the playback
     * thread, the way [sample] is, because the buffered position is the player's and is only read there.
     */
    override fun qualityReading(): QualityReading? {
        if (_state.value is PlaybackState.Idle) return null
        val marks = transferMarks ?: return null
        return QualityReading(
            bytesReceived = marks.received.get(),
            bufferedAheadMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0),
            dataFaults = marks.loadErrors.get(),
        )
    }

    override fun release() {
        trialClock.removeCallbacksAndMessages(null)
        playlistTrial = null
        player.removeListener(listener)
        player.removeAnalyticsListener(analytics)
        player.release()
        _state.value = PlaybackState.Idle
    }

    /* ------------------------------------------------------------------- the player */

    private var droppedFrames: Int = 0

    /* The stops to load more once the picture is up, the meter's estimate and the frames' margin: read by [sample]. */
    private var stalls: Int = 0
    private var stalledMs: Long = 0
    private var stallStartedAt: Long = 0
    private var marginTotalRead: Long = 0
    private var marginCountRead: Int = 0
    private var lastMargin: Long? = null
    private var tunnelAsked = false
    private var adjustAsked = false
    private var effectsOn = false

    /** The levels the picture pass draws with: one set for the engine's life, so a kept engine's pass follows the next. */
    private val knobs = PictureKnobs()

    /** The height the sharpening pass draws at: the screen's short side, never above Full HD. */
    private val sharpenHeight: Int by lazy {
        val metrics = appContext.resources.displayMetrics
        minOf(metrics.widthPixels, metrics.heightPixels, SHARPEN_MAX_HEIGHT).coerceAtLeast(1)
    }

    override val pictureAdjusted: Boolean get() = effectsOn

    /** On every device: the picture is the viewer's to adjust, whatever the device (owner, 2026-12-04). */
    override val canAdjustPicture: Boolean get() = true

    /**
     * On the pass already drawing, and only there -- the provider's picture included, which the pass then draws as it
     * comes: setting a pass up or taking it away is the player's, by opening again.
     */
    override fun adjustPicture(levels: PictureLevels): Boolean {
        if (!effectsOn) return false
        knobs.levels = levels
        return true
    }

    /*
     * What the stream does not declare, measured while the statistics panel reads (owner,
     * 2026-12-01): frames rendered against the clock, and bytes received against the media
     * time they carry. Read only from [sample], so nothing is measured while nobody looks.
     */
    private val frameMeter = MeasuredRate(MEASURE_SPAN_MS)
    private val bitMeter = MeasuredRate(MEASURE_SPAN_MS)

    private fun measuredFrameRate(): Float? {
        val counters = player.videoDecoderCounters ?: return null
        counters.ensureUpdated()
        // Frames rendered per second of the clock, at the speed the player is running -- a live channel catching up
        // plays a few per cent fast, and the channel's own rate is what is asked.
        val speed = player.playbackParameters.speed.takeIf { it > 0f } ?: 1f
        return frameMeter.read(counters.renderedOutputBufferCount.toLong(), SystemClock.elapsedRealtime())
            ?.perSecond()?.div(speed)?.toFloat()?.takeIf { it > 0f }
    }

    /**
     * How fast the bytes are arriving, over the last two seconds: the transfer's own count against the clock. Not the
     * player's bandwidth meter, which reports when a transfer ends -- and a live stream is one transfer that does not
     * (owner's report, 2026-12-01: a dash, or a speed below the stream it was playing without a stop).
     */
    private val receiveMeter = MeasuredRate(MEASURE_SPAN_MS)

    private fun receiveRate(): Long? {
        val received = transferMarks?.received?.get() ?: return null
        return receiveMeter.read(received, SystemClock.elapsedRealtime())?.bytesPerMsToBps()?.takeIf { it > 0L }
    }

    private fun measuredBitrate(): Long? {
        val received = transferMarks?.received?.get() ?: return null
        return bitMeter.read(received, player.bufferedPosition)?.bytesPerMsToBps()?.takeIf { it > 0L }
    }

    private fun currentBitrate(): Long? {
        val declared = videoFormat?.bitrate ?: Format.NO_VALUE
        if (declared != Format.NO_VALUE) return declared.toLong()
        val estimate = player.currentTracks.groups.firstOrNull()?.mediaTrackGroup
            ?.getFormat(0)?.averageBitrate ?: Format.NO_VALUE
        return estimate.takeIf { it != Format.NO_VALUE }?.toLong()
    }

    private val listener = object : Player.Listener {

        /**
         * The moment that matters. Everything the loading state is waiting for happens
         * here, and it is the platform telling us rather than us inferring it.
         */
        override fun onRenderedFirstFrame() {
            if (current) markOpened()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!current) return
            when (playbackState) {
                Player.STATE_BUFFERING ->
                    // Opening and rebuffering are the same ExoPlayer state and two
                    // different screens: one has no picture behind it and one does. The
                    // first frame is what separates them, so it is what is asked.
                    _state.value = if (_firstFrameAtMs.value == null) {
                        PlaybackState.Opening
                    } else {
                        // A stop to load more, with the picture already up: counted, and timed until it is ready again.
                        if (stallStartedAt == 0L) {
                            stalls++
                            stallStartedAt = SystemClock.elapsedRealtime()
                            // The network needs a bigger cushion: see [LiveCushion].
                            cushion?.stalled(stallStartedAt)
                        }
                        PlaybackState.Buffering(
                            bufferedMs = (player.bufferedPosition - player.currentPosition)
                                .coerceAtLeast(0),
                            bitrateBps = currentBitrate() ?: 0,
                        )
                    }

                // Audio-only has no first frame to wait for, so ready *is* opened. For
                // video this stays exactly as it was: ready without a frame is still a
                // black screen, and the overlay stays up until the picture arrives.
                Player.STATE_READY -> {
                    // Noted for the opening panel, and for that alone: ready is the engine's word that its input is
                    // running -- see [OpeningMarks.readyMs] -- and is never taken for the picture.
                    if (readyAt == 0L) readyAt = SystemClock.elapsedRealtime()
                    if (stallStartedAt != 0L) {
                        stalledMs += SystemClock.elapsedRealtime() - stallStartedAt
                        stallStartedAt = 0
                    }
                    when {
                        _firstFrameAtMs.value != null -> pushPlaying()
                        isAudioOnly() -> markOpened()
                    }
                }

                Player.STATE_ENDED -> _state.value = PlaybackState.Ended
                Player.STATE_IDLE -> Unit
            }
        }

        /**
         * Started, or stopped — and which of the two kinds of stopping it was.
         *
         * The old guard recorded a pause only when the last thing announced was `Playing`.
         * A rebuffer announces `Buffering`, so a pause during one was never recorded at
         * all: the screen went on showing a pause bar over a film that was not running,
         * and pressing it called `pause()` on something already paused. A no-op, a control
         * that appeared dead, and no way out of it but leaving the player.
         *
         * `playWhenReady` is what separates the two: a stall keeps it true and the user
         * setting it false is the only thing that does not. So a stop with it false is a
         * pause, whatever the engine happened to be announcing a moment earlier, and a
         * stop with it true is a stall — which the buffering state already covers.
         */
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!current || _firstFrameAtMs.value == null) return
            when {
                isPlaying -> pushPlaying()
                !player.playWhenReady -> _state.value = PlaybackState.Paused(player.currentPosition)
            }
        }

        /**
         * The track lists, built from what the player has already parsed.
         *
         * This is the callback and not a query: `onTracksChanged` fires when the container
         * has declared its tracks, so reading them here costs nothing, whereas asking for
         * them earlier would either block or return nothing.
         */
        override fun onTracksChanged(tracks: Tracks) {
            if (!current) return
            val callbackStartedAt = SystemClock.elapsedRealtime()
            if (tracksCallbackAt == 0L) tracksCallbackAt = callbackStartedAt
            val audio = mutableListOf<Track>()
            val subtitle = mutableListOf<Track>()
            val video = mutableListOf<Track>()

            for (group in tracks.groups) {
                // A channel offers no subtitle track: the stream may declare some, and none of them is a choice.
                if (liveRequest && group.type == C.TRACK_TYPE_TEXT) continue
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    val selected = group.isTrackSelected(i)
                    val entry = Track(
                        id = trackId(group, i),
                        type = when (group.type) {
                            C.TRACK_TYPE_AUDIO -> TrackType.AUDIO
                            C.TRACK_TYPE_TEXT -> TrackType.SUBTITLE
                            else -> TrackType.VIDEO
                        },
                        // A picture is named by its height and rate (owner, 2026-12-08): "en" named nothing anyone chooses by.
                        label = if (group.type == C.TRACK_TYPE_VIDEO) {
                            pictureLabel(format)
                        } else {
                            format.label ?: format.language ?: describe(format)
                        },
                        language = format.language,
                        channels = format.channelCount.takeIf { it != Format.NO_VALUE },
                        selected = selected,
                    )
                    when (entry.type) {
                        TrackType.AUDIO -> audio += entry
                        TrackType.SUBTITLE -> subtitle += entry
                        TrackType.VIDEO -> video += entry
                    }
                    // Selected first, but any format is better than none: a decoder that
                    // would not initialise never got its track selected, and that is
                    // precisely the failure whose format the report has to carry.
                    when (group.type) {
                        C.TRACK_TYPE_AUDIO -> if (selected || audioFormat == null) audioFormat = format
                        C.TRACK_TYPE_VIDEO -> {
                            if (selected || videoFormat == null) videoFormat = format
                            if (selected && group.getTrackSupport(i) == C.FORMAT_EXCEEDS_CAPABILITIES) videoBeyondDevice = true
                        }
                    }
                }
            }
            _tracks.value = TrackSet(audio = audio, subtitle = subtitle, video = video)
            val callbackFinishedAt = SystemClock.elapsedRealtime()
            if (tracksProcessingMs == null) tracksProcessingMs = (callbackFinishedAt - callbackStartedAt).coerceAtLeast(0)
            if (tracksKnownAt == 0L && tracks.groups.isNotEmpty()) tracksKnownAt = callbackFinishedAt

            // Now we know whether there is a picture to wait for. The two callbacks can
            // arrive in either order, so the audio-only case is completed from whichever
            // of them lands second: `STATE_READY` checks this flag, and this checks the
            // state. Without the second half, a container that declares its tracks after
            // becoming ready would sit on the loading overlay until the budget expired.
            hasVideoTrack = video.isNotEmpty()
            if (isAudioOnly() && player.playbackState == Player.STATE_READY) markOpened()
        }

        /**
         * The caption lines for this moment, as words.
         *
         * Everything the cue carries about *where* it should go is dropped, deliberately.
         * A source's cue positions were authored for a cinema screen or a television, and
         * honouring them on a phone in a hand puts a caption over the controls the viewer
         * is reaching for. Where a caption sits is the viewer's setting.
         *
         * Blank cues are dropped rather than rendered: a subtitle track that carries empty
         * lines to clear the screen would otherwise draw an empty backdrop over the film.
         */
        override fun onCues(cueGroup: CueGroup) {
            // Never on a channel, which has its text track switched off: a cue that arrives anyway is not drawn.
            if (!current || liveRequest) return
            _cues.value = cueGroup.cues
                .mapNotNull { it.text?.toString()?.trim() }
                .filter { it.isNotEmpty() }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (!current) return
            // The shape the surface has to be given. Reported here rather than read off
            // the format, because this is the callback that also carries the pixel aspect
            // ratio — an anamorphic source declares square dimensions and a correction,
            // and a player that takes only the dimensions shows the film squashed.
            _videoAspectRatio.value = if (videoSize.width > 0 && videoSize.height > 0) {
                videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            } else {
                null
            }

            transferMarks?.health?.sized(videoSize.width, videoSize.height)
            if (videoSize.width > 0 && videoSize.height > 0) {
                displayWidth = videoSize.width
                displayHeight = videoSize.height
                // The size as it is drawn -- rotation applied -- which is what a quality is a
                // class of. Null again on the next open, so a kept engine never reports the
                // last channel's picture as the next one's. Through the picture pass the size
                // drawn is the pass's output, enlarged to the screen: the quality is the source's.
                _videoSize.value = if (effectsOn) sourceSize() ?: FrameSize.of(videoSize.width, videoSize.height)
                else FrameSize.of(videoSize.width, videoSize.height)
            }

            // Kept so a container that declared no format at all still has one to read a
            // codec name from.
            val current = videoFormat
            if (current == null && videoSize.width > 0) {
                videoFormat = Format.Builder()
                    .setWidth(videoSize.width)
                    .setHeight(videoSize.height)
                    .build()
            }
        }

        /**
         * Where the whole diagnosis is assembled.
         *
         * Everything below is read out of the exception and the player at the one moment
         * it all still exists — the engine is released as soon as the fallback switches,
         * and a report gathered afterwards would be a report of nothing.
         */
        override fun onPlayerError(error: PlaybackException) {
            // The last source's error is not this one's: see [current].
            if (!current) return
            // A playlist twin the server refused is not a failure of the channel: its transport stream is opened instead.
            if (playlistTrial != null && _firstFrameAtMs.value == null) {
                backToTransportStream(error.errorCodeName, lasting = true)
                return
            }
            // **Behind the live window is a position, not a failure.**
            //
            // A live playlist moves on while the player waits -- a rebuffer, a slow segment,
            // a phone put down -- and the position the player holds falls out of it. That is
            // what this code means, and it arrived here as an unidentified failure: a card
            // over a channel that was working, offering the backup engine for a problem of
            // where to stand. The answer is the one the platform documents: go back to the
            // live edge and prepare again, on the same engine.
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && liveRequest) {
                Log.i(TAG, "${profile.id} fell behind the live window -- back to the edge")
                player.seekToDefaultPosition()
                player.prepare()
                return
            }
            val decoderFailure = error.findCause<MediaCodecRenderer.DecoderInitializationException>()
            val reason = map(error, decoderFailure)
            // Development builds only: the extra evidence is read out of the exception and the decoder list, which a
            // release build has no use for. See [failureExtras].
            val extras = if (DevDiagnostics.enabled) failureExtras(error, decoderFailure) else FailureExtras()

            val report = PlaybackDiagnosis(
                engine = profile.id,
                reason = reason,
                errorCode = error.errorCode,
                errorCodeName = error.errorCodeName,
                rendererName = (error as? ExoPlaybackException)?.takeIf {
                    it.type == ExoPlaybackException.TYPE_RENDERER
                }?.rendererName,
                causes = chain(error),
                decoder = decoderFailure?.let {
                    DecoderReport(
                        codecName = it.codecInfo?.name,
                        mimeType = it.mimeType,
                        diagnosticInfo = it.diagnosticInfo,
                        secureDecoderRequired = it.secureDecoderRequired,
                        // Non-null means the renderer already walked on to another decoder
                        // and that one failed too -- which is precisely the evidence for
                        // whether the backup engine's one real difference can help here.
                        triedAnotherDecoder = it.fallbackDecoderInitializationException != null,
                    )
                },
                video = videoFormat?.asReport(),
                audio = audioFormat?.asReport(),
                source = openedSource,
                decoderName = extras.decoderName,
                formatSupport = extras.formatSupport,
                notes = extras.notes,
            )
            _diagnosis.value = report

            // A 4K picture the decoder failed on is a limit of this device: the next film of its kind goes to the
            // backup as soon as its picture is known. See [DeviceLimits].
            if (reason == PlaybackError.BEYOND_DEVICE && profile == EngineProfile.PRIMARY) {
                val failed = (error as? ExoPlaybackException)?.rendererFormat
                    ?.takeIf { it.sampleMimeType?.startsWith("video/") == true } ?: videoFormat
                failed?.let(::pictureKind)?.let(DeviceLimits::learn)
            }

            Log.w(TAG, "${profile.id} failed: ${error.errorCodeName} -> $reason\n${report.render()}", error)
            _state.value = PlaybackState.Failed(reason, error)
        }
    }

    /** The kind of [format]'s picture, as [DeviceLimits] learns it. */
    private fun pictureKind(format: Format): String? = DeviceLimits.kindOf(
        format.sampleMimeType,
        format.width,
        format.height,
        format.colorInfo?.lumaBitdepth,
    )

    /**
     * A picture of a kind this device's decoder already failed on: handed to the backup now, before the decoder is
     * built, instead of two seconds from now when it fails again (owner, 2026-12-11). The connection is closed at once,
     * so the provider is asked nothing more by this engine.
     */
    private fun leaveForKnownLimit(format: Format) {
        current = false
        player.stop()
        val reason = PlaybackError.BEYOND_DEVICE
        _diagnosis.value = PlaybackDiagnosis(
            engine = profile.id,
            reason = reason,
            causes = listOf("this device's decoder already failed on ${pictureKind(format)}"),
            video = format.asReport(),
            source = openedSource,
        )
        Log.i(TAG, "${profile.id} leaves ${pictureKind(format)}: a known limit of this device")
        _state.value = PlaybackState.Failed(reason)
    }

    /**
     * Timing events from the same OkHttp calls Media3 uses for its HTTP data source.
     * Each listener captures the current opening's marks when its call is created. Late callbacks
     * therefore update that opening's object, never whichever channel happens to be current later.
     * Only the exact original media URL is measured; HLS manifests and segments are excluded.
     */
    private fun addElapsed(total: AtomicLong, startedAt: Long) {
        if (startedAt != 0L) {
            total.addAndGet((SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L))
        }
    }

    /**
     * The HTTP source's account of each transfer, for the two marks that are the server's.
     *
     * It reports every transfer it makes -- an HLS playlist's segments as well as the address
     * itself -- and the marks are about the first answer to the address that was opened, so a
     * transfer for anything else is not one. After the first bytes each report costs one read
     * of an atomic: this is called for every read the source makes, and it must not be what
     * makes reading slower.
     */
    private val transfers = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            // A try at the address begins here: the connection, any redirect and the request come after. Development
            // builds only -- a release build has no log, and nothing is read.
            val marks = transferMarks ?: return
            val attempts = marks.attempts ?: return
            if (marks.isFor(dataSpec)) attempts.started()
        }

        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            val marks = transferMarks ?: return
            val first = marks.answeredAt.get() == 0L && marks.isFor(dataSpec) &&
                marks.answeredAt.compareAndSet(0, SystemClock.elapsedRealtime())
            // The first answer starts a playlist trial's own time: see [trialAnswered]. It does nothing for any other open.
            if (first) trialAnswered(marks.generation)
            val attempts = marks.attempts ?: return
            // Every try that is answered is kept, not only the first: the mark above is the last try's.
            if (!marks.isFor(dataSpec)) return
            attempts.answered()
            lookUpHostOnce(marks)
        }

        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
            val marks = transferMarks ?: return
            // The stream's byte count, for the quality reading: one add to one atomic per read of the body, and nothing
            // else -- no clock is read and nothing is allocated. Only what came off the network.
            if (isNetwork) marks.received.addAndGet(bytesTransferred.toLong())
            if (marks.firstBytesAt.get() == 0L && bytesTransferred > 0 && marks.isFor(dataSpec)) {
                marks.firstBytesAt.compareAndSet(0, SystemClock.elapsedRealtime())
            }
            // The first bytes of each try. After them this is one read of one volatile field per read of the body.
            val attempts = marks.attempts ?: return
            if (bytesTransferred > 0 && attempts.awaitingBytes() && marks.isFor(dataSpec)) attempts.bytes()
        }

        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            val marks = transferMarks ?: return
            val attempts = marks.attempts ?: return
            if (marks.isFor(dataSpec)) attempts.closed()
        }
    }

    /**
     * The player's account of its video decoder, for the marks that are the device's.
     *
     * A decoder that has to be built reports when it was ready and how long building it took,
     * both timed on the playback thread. A decoder that is kept reports nothing of its own: the
     * new format reaching it, with the verdict that it can be kept, is the moment it is ready.
     */
    private val analytics = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            if (!current) return
            videoDecoderName = decoderName
            if (decoderReadyAt != 0L) return
            decoderReadyAt = initializedTimestampMs
            decoderInitMs = initializationDurationMs
        }

        /**
         * Frames the decoder dropped for being late: counted for the statistics panel, which has always shown this figure and
         * which nothing was writing, and for the decoder's health in a measuring build.
         */
        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            if (!current) return
            this@Media3Engine.droppedFrames += droppedFrames
            transferMarks?.health?.dropped(droppedFrames)
        }

        /** An error the decoder raised and the player went on from: kept by the name of its class, and never its message. */
        override fun onVideoCodecError(eventTime: AnalyticsListener.EventTime, videoCodecError: Exception) {
            if (!current) return
            transferMarks?.health?.codecError(videoCodecError.javaClass.simpleName)
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            // A kind of picture this device already failed on: the backup, before a decoder is built for it.
            if (current && profile == EngineProfile.PRIMARY &&
                pictureKind(format)?.let(DeviceLimits::isBeyond) == true
            ) {
                leaveForKnownLimit(format)
                return
            }
            // Null when there was no decoder to keep: one is being built, and says so above.
            val verdict = decoderReuseEvaluation ?: return
            if (!current) return
            decoderReuseResult = verdict.result
            decoderReuseDiscardReasons = verdict.discardReasons
            if (decoderReadyAt != 0L || verdict.result == DecoderReuseEvaluation.REUSE_RESULT_NO) return
            decoderReadyAt = eventTime.realtimeMs
            decoderKept = true
        }

        /**
         * A load of the address failed: the engine's account of a try that did not get through, for the record of
         * the open's tries. The player retries by itself after this; nothing here changes that.
         *
         * Reported on this thread after the loader's has closed the connection. Development builds only -- without a
         * log there is nothing to write -- and only for the source open now: the gate keeps the last one's out.
         */
        override fun onLoadError(
            eventTime: AnalyticsListener.EventTime,
            loadEventInfo: LoadEventInfo,
            mediaLoadData: MediaLoadData,
            error: IOException,
            wasCanceled: Boolean,
        ) {
            // A cancelled load is a source that was let go, which is not a failure of the try.
            if (!current || wasCanceled) return
            val marks = transferMarks ?: return
            // Counted in every build, for the quality reading: a load that failed and was tried again is data that did not
            // arrive, and is rare, so this is not on any path that is hot.
            marks.loadErrors.incrementAndGet()
            val attempts = marks.attempts ?: return
            if (!marks.isFor(loadEventInfo.dataSpec)) return
            attempts.failed(loadEventInfo.elapsedRealtimeMs, OpenAttemptProbes.describeFailure(error))
            lookUpHostOnce(marks)
        }
    }

    /**
     * One lookup of the host's address families for an open, made after the open has said something -- an answer, or
     * a failure -- and on a thread of its own, so it is not on the path and cannot make the open's own lookup earlier.
     */
    private fun lookUpHostOnce(marks: TransferMarks) {
        val attempts = marks.attempts ?: return
        if (!attempts.claimLookup()) return
        OpenAttemptProbes.lookUpHostLater(marks.url) { attempts.lookedUp(it) }
    }

    /**
     * One open's server marks. Zero is "not yet", which `elapsedRealtime` never is on a running device.
     *
     * [attempts] is the record of the tries at the address, and [hops] the record of the responses the latest try
     * followed to reach the stream; both are kept by a measuring build and null in any other.
     */
    private class TransferMarks(
        val url: String,
        val generation: Int,
        val attempts: OpenAttemptLog? = null,
        val hops: HopLog? = null,
        /** Reads the bytes of the stream as they arrive, for whether they arrived whole. A measuring build only. */
        val scanner: TsScanner? = null,
        /** The decoder's events, counted. A measuring build only. */
        val health: DecoderHealthLog? = null,
        /** The engine's clock when it was asked to open: what every instant in [scanner] is after. */
        val epochMs: Long = 0,
    ) {
        val answeredAt = AtomicLong(0)
        val firstBytesAt = AtomicLong(0)
        val dnsMs = AtomicLong(-1)
        val tcpMs = AtomicLong(-1)
        val tlsMs = AtomicLong(-1)
        val ttfbMs = AtomicLong(-1)

        /** Bytes received off the network since this open, and loads that failed without being cancelled: the quality reading's. */
        val received = AtomicLong(0)

        /** The first bytes are being read and not shown: see [OpeningMarks.holdingBytes]. */
        val holding = AtomicBoolean(false)
        val loadErrors = AtomicLong(0)

        fun isFor(dataSpec: DataSpec): Boolean = dataSpec.uri.toString() == url
    }

    /**
     * Hands the transport-stream scanner the bytes a transfer of the address being opened delivers, as the HTTP source delivers
     * them to the player and not before: so the scanner sees what the extractor sees, and any piece a reconnection skipped is
     * not in it. A load for any other address -- a playlist's segment, say -- is not read.
     */
    private class TsProbeSink(private val marks: TransferMarks, private val scanner: TsScanner) : DataSink {
        private var reading = false

        override fun open(dataSpec: DataSpec) {
            reading = marks.isFor(dataSpec)
            if (reading) scanner.opened(since())
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            if (reading) scanner.feed(buffer, offset, length, since())
        }

        override fun close() {
            reading = false
        }

        private fun since(): Long = SystemClock.elapsedRealtime() - marks.epochMs
    }

    /**
     * The listener is attached here, below its own declaration, and that is not tidiness —
     * it is the fix for a crash that made this engine impossible to construct.
     *
     * Kotlin initialises properties in declaration order. `player` is declared near the
     * top and runs `buildPlayer()` during construction, while `listener` is declared
     * above this block -- with `transfers` and `analytics`, which are attached here for the
     * same reason -- and is therefore still null at that moment.
     * `buildPlayer()` used to end with `addListener(listener)`, which handed ExoPlayer a
     * null and died inside `Assertions.checkNotNull`. **Every** `Media3Engine(...)` threw.
     *
     * It did not present as a crash, because `PlayerViewModel.start` builds the engine
     * inside `runCatching` and turns a failure into an error card. So every source failed
     * on both engines with one unexplained reason — which is the symptom the whole codec
     * investigation began from, and the file's format was never involved at all.
     *
     * An `init` block here cannot have that problem: everything above it is initialised by
     * the time it runs. Nothing is missed in the gap, because a player with no media
     * loaded emits nothing. `EngineProfileTest` constructs both profiles and the factory's
     * two engines, so a return to the old order fails there rather than on a device.
     */
    init {
        player.addListener(listener)
        player.addAnalyticsListener(analytics)
        // `http` is built before `transfers` exists, so handing it over in the builder would
        // have handed it a null -- which this setter accepts without a word, and the server's
        // marks would simply never have been taken.
        http.setTransferListener(transfers)
    }

    /**
     * The source is open and playing — the moment the whole opening budget is measured to.
     *
     * For video that is [Player.Listener.onRenderedFirstFrame], and nothing else will do:
     * a decoder can be ready while the surface is still black, and the black is what the
     * user is looking at.
     *
     * **A music file never fires it.** There is no video renderer, so there is no first
     * frame, so this used to stay null forever — the loading overlay never lifted, the
     * three-second budget always expired, and *every* audio file was handed to the backup
     * engine as a timeout. Nothing was wrong with the file or the decoder; the player was
     * waiting for a picture that a sound file is never going to produce.
     *
     * So for audio-only sources the equivalent moment is `STATE_READY`: the container is
     * parsed, the decoder is fed and the audio is about to be heard. That is the same
     * promise the first frame makes for video — "it has started" — and it is only ever
     * used where there is genuinely no picture to wait for.
     */
    /** The source's own picture size, from its format: what a quality is a class of, whatever the pass draws it at. */
    private fun sourceSize(): FrameSize? {
        val format = videoFormat ?: return null
        if (format.width <= 0 || format.height <= 0) return null
        return FrameSize.of(format.width, format.height)
    }

    /**
     * The size and shape from the source's format, where the player has reported neither by the first picture. Through the
     * picture pass a size report is not certain to come (owner's video, 2026-12-04: the HD and 16:9 words went once the
     * channel opened on the pass), and the words above the title are read from these two.
     */
    private fun shapeFromFormat() {
        val format = videoFormat ?: return
        if (format.width <= 0 || format.height <= 0) return
        if (_videoSize.value == null) _videoSize.value = FrameSize.of(format.width, format.height)
        if (_videoAspectRatio.value == null) {
            val ratio = if (format.pixelWidthHeightRatio > 0f) format.pixelWidthHeightRatio else 1f
            _videoAspectRatio.value = format.width * ratio / format.height
        }
    }

    private fun markOpened() {
        shapeFromFormat()
        // The playlist gave its picture: this server serves them, and the trial is over.
        if (playlistTrial != null) {
            playlistTrial = null
            trialClock.removeCallbacksAndMessages(null)
            Log.i(TAG, "near live: opened as a playlist")
        }
        if (_firstFrameAtMs.value == null) {
            _firstFrameAtMs.value = SystemClock.elapsedRealtime()
        }
        pushPlaying()
    }

    /**
     * True when there is no picture to wait for: the source was asked for as a sound ([MediaRequest.audioOnly]), or
     * its container has declared its tracks and none of them is a picture.
     */
    private fun isAudioOnly(): Boolean = audioOnlyOpen || hasVideoTrack == false

    private fun pushPlaying() {
        _state.value = PlaybackState.Playing(
            positionMs = player.currentPosition,
            durationMs = player.duration.takeIf { it != C.TIME_UNSET },
            bitrateBps = currentBitrate() ?: 0,
        )
    }

    override val positionMs: Long get() = player.currentPosition
    override val bufferedPositionMs: Long get() = player.bufferedPosition
    override val durationMs: Long? get() = player.duration.takeIf { it != C.TIME_UNSET }
    override val isSeekable: Boolean get() = player.isCurrentMediaItemSeekable
    override val isPlayRequested: Boolean get() = player.playWhenReady

    /** "1080p · 6.1 Mb/s", or as much of it as the stream declares. */
    private fun pictureLabel(format: Format): String {
        val height = format.height.takeIf { it != Format.NO_VALUE && it > 0 }?.let { "${it}p" }
        val rate = format.bitrate.takeIf { it != Format.NO_VALUE && it > 0 }
            ?.let { String.format(java.util.Locale.US, "%.1f Mb/s", it / 1_000_000.0) }
        return listOfNotNull(height, rate).joinToString(" · ").ifEmpty { format.label ?: describe(format) }
    }

    private fun describe(format: Format): String =
        format.sampleMimeType?.substringAfterLast('/')?.uppercase() ?: UNKNOWN_TRACK

    private fun trackId(group: Tracks.Group, index: Int): String =
        "${group.type}:${group.mediaTrackGroup.id}:$index"

    /**
     * ExoPlayer's error, as one of the reasons the product reasons about.
     *
     * ## The rule
     *
     * **Nothing becomes [PlaybackError.UNSUPPORTED_FORMAT] unless the platform said so.**
     * Two codes say it and nothing else does. Everything unrecognised stays
     * [PlaybackError.UNKNOWN] and is reported as unknown, because a wrong name on a failure
     * is worse than no name: it sends the user looking for a different file and whoever
     * reads the report looking in the wrong subsystem.
     *
     * A [MediaCodecRenderer.DecoderInitializationException] anywhere in the chain outranks
     * the code, because it is the more specific fact: the platform listed a decoder and the
     * decoder refused, which is a different situation from having no decoder at all and is
     * the one case the backup engine is actually built for.
     */
    @androidx.annotation.VisibleForTesting
    internal fun map(
        error: PlaybackException,
        decoderFailure: MediaCodecRenderer.DecoderInitializationException?,
    ): PlaybackError {
        if (decoderFailure != null) {
            // A video decoder that would not even start on a picture it had already said is beyond it.
            val beyond = decoderFailure.mimeType?.startsWith("video/") == true && beyondDevice(error)
            return if (beyond) PlaybackError.BEYOND_DEVICE else PlaybackError.DECODER_INIT
        }
        // The provider answered and said it cannot serve now, which is not "nothing at that address" (owner, 2026-12-09).
        if (ProviderBusy.isBusy(error)) return PlaybackError.PROVIDER_UNAVAILABLE
        // The provider said no to this request -- a 403, the private 460 -- which is not "nothing at that address" (owner, 2026-12-11).
        if (ProviderBusy.isTurnedDown(error)) return PlaybackError.REFUSED
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            -> PlaybackError.NOT_FOUND

            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
            -> PlaybackError.PERMISSION

            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> PlaybackError.NETWORK

            // Deliberately not NETWORK. `IO_UNSPECIFIED` is what a ContentDataSource
            // failure arrives as, and telling a user to check their connection because a
            // local file would not open is the kind of wrong advice this pass exists to
            // remove.
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            -> PlaybackError.SOURCE

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            -> PlaybackError.CONTAINER

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            -> if (failureBeyondDevice(error) && profile == EngineProfile.PRIMARY) PlaybackError.BEYOND_DEVICE else PlaybackError.DECODER_INIT

            // The decoder never refused anything: it decoded the frame, and the platform's
            // AudioTrack refused to take the result. On a real device this is overwhelmingly
            // a passthrough codec — AC-3, E-AC-3 — with no receiver downstream to decode it,
            // which `MediaCodecRenderer.DecoderInitializationException` never sees because
            // nothing about the decoder failed. `findCause` correctly returns null for this,
            // and before this pass that null sent every such failure straight to `UNKNOWN`,
            // which is also the one classification this exact case does not deserve: the
            // backup engine's `EXTENSION_RENDERER_MODE_PREFER` is the one thing in this file
            // built specifically to fix it, by decoding the same bitstream to PCM in software
            // instead of asking AudioTrack to take the encoded format again.
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
            -> PlaybackError.DECODER_INIT

            // The device's own decoder could not do the picture -- it said so beforehand, or it is heavier than the
            // processor decodes smoothly (owner, 2026-12-11): no other copy of the same decoder helps, and the backup can
            // only decode it in software, stuttering. A lighter picture still goes to the backup by itself.
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            -> if (beyondDevice(error) && (error as? ExoPlaybackException)?.rendererFormat?.sampleMimeType?.startsWith("audio/") != true) {
                PlaybackError.BEYOND_DEVICE
            } else {
                PlaybackError.DECODING
            }

            // The only code that means what the word means.
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            -> {
                val isAudioTrack = decoderFailure?.mimeType?.startsWith("audio/") == true ||
                    (error as? ExoPlaybackException)?.rendererFormat?.sampleMimeType?.startsWith("audio/") == true ||
                    audioFormat?.sampleMimeType?.startsWith("audio/") == true
                if (profile == EngineProfile.PRIMARY && isFfmpegAvailable && isAudioTrack) {
                    PlaybackError.DECODER_INIT
                } else {
                    PlaybackError.UNSUPPORTED_FORMAT
                }
            }

            PlaybackException.ERROR_CODE_DRM_UNSPECIFIED,
            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
            PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
            PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
            PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION,
            PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR,
            PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED,
            PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED,
            -> PlaybackError.DRM

            else -> PlaybackError.UNKNOWN
        }
    }

    /**
     * A throwable from [open], classified.
     *
     * These are the failures that happen before ExoPlayer has an error code of its own: a
     * revoked content URI, a scheme nothing claims. Previously all of them were UNKNOWN.
     */
    private fun classify(error: Throwable): PlaybackError = when {
        error.chainHas<SecurityException>() -> PlaybackError.PERMISSION
        error.chainHas<java.io.FileNotFoundException>() -> PlaybackError.NOT_FOUND
        error.chainHas<java.io.IOException>() -> PlaybackError.SOURCE
        else -> PlaybackError.UNKNOWN
    }

    /**
     * The chain, outermost first.
     *
     * The answer is almost never in the top frame. `ExoPlaybackException` says "a renderer
     * failed"; four links down is a `MediaCodec.CodecException` with a vendor string that
     * names the actual problem. Bounded, because a cyclic `cause` is a real thing and a
     * report that never finishes rendering is a report nobody reads.
     */
    private fun chain(error: Throwable): List<String> = buildList {
        var current: Throwable? = error
        var depth = 0
        val seen = mutableSetOf<Throwable>()
        while (current != null && depth < MAX_CAUSES && seen.add(current)) {
            add("${current.javaClass.name}: ${current.message ?: "(no message)"}")
            current = current.cause
            depth++
        }
    }

    private inline fun <reified T : Throwable> Throwable.findCause(): T? {
        var current: Throwable? = this
        var depth = 0
        while (current != null && depth < MAX_CAUSES) {
            if (current is T) return current
            current = current.cause
            depth++
        }
        return null
    }

    private inline fun <reified T : Throwable> Throwable.chainHas(): Boolean = findCause<T>() != null

    /** A format, flattened for the report. Nothing here is computed; it is all declared. */
    private fun Format.asReport() = FormatReport(
        sampleMimeType = sampleMimeType,
        codecs = codecs,
        width = width.takeIf { it != Format.NO_VALUE },
        height = height.takeIf { it != Format.NO_VALUE },
        frameRate = frameRate.takeIf { it != Format.NO_VALUE.toFloat() && it > 0f },
        channelCount = channelCount.takeIf { it != Format.NO_VALUE },
        sampleRateHz = sampleRate.takeIf { it != Format.NO_VALUE },
        bitrate = bitrate.takeIf { it != Format.NO_VALUE },
        // Only what the stream declared: a format with no colour information has no bit depth to report.
        bitDepth = colorInfo?.lumaBitdepth?.takeIf { it > 0 },
    )

    /**
     * What a failure's report adds in a development build: the decoder by name, what the platform said about the
     * failing format, and the `MediaCodec.CodecException` fields.
     *
     * Every value is either read out of the exception and the device's own decoder list, or says in its words where
     * it came from or why it is missing; nothing is filled in to make a line complete. Nothing here changes how the
     * error is classified or handled -- the report is evidence, and the decision was made before this is called.
     */
    private fun failureExtras(
        error: PlaybackException,
        decoderFailure: MediaCodecRenderer.DecoderInitializationException?,
    ): FailureExtras {
        val renderer = (error as? ExoPlaybackException)?.takeIf { it.type == ExoPlaybackException.TYPE_RENDERER }
        // The format the failing renderer was given; only a video one has a decoder worth looking up here.
        val failing = renderer?.rendererFormat?.takeIf { it.sampleMimeType?.startsWith("video/") == true }

        val named = decoderFailure?.codecInfo?.name ?: error.findCause<MediaCodecDecoderException>()?.codecInfo?.name
        val name = when {
            named != null -> named
            // Not the exception's own word: the last decoder this source had built, which was the one running.
            failing != null && videoDecoderName != null -> "$videoDecoderName (last initialized)"
            else -> null
        }

        val support = buildList {
            renderer?.let { add("renderer ${rendererSupportName(it.rendererFormatSupport)}") }
            if (failing != null) add(decoderSupport(named ?: videoDecoderName, failing))
        }.joinToString(" · ").ifEmpty { null }

        val notes = buildList {
            val codec = error.findCause<MediaCodec.CodecException>()
            when {
                codec != null -> {
                    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) codec.errorCode.toString() else "n/a"
                    add("CodecException errorCode=$code recoverable=${codec.isRecoverable} transient=${codec.isTransient}")
                    codec.diagnosticInfo?.let { add("diagnosticInfo: $it") }
                }
                renderer != null -> add("no MediaCodec.CodecException in the chain")
            }
        }
        return FailureExtras(decoderName = name, formatSupport = support, notes = notes)
    }

    /** The renderer's own verdict on the format, in its constant's name. */
    private fun rendererSupportName(support: Int): String = when (support) {
        C.FORMAT_HANDLED -> "HANDLED"
        C.FORMAT_EXCEEDS_CAPABILITIES -> "EXCEEDS_CAPABILITIES"
        C.FORMAT_UNSUPPORTED_DRM -> "UNSUPPORTED_DRM"
        C.FORMAT_UNSUPPORTED_SUBTYPE -> "UNSUPPORTED_SUBTYPE"
        C.FORMAT_UNSUPPORTED_TYPE -> "UNSUPPORTED_TYPE"
        else -> "code $support"
    }

    /**
     * The decoder's own answer about [format], from the device's decoder list -- already built by the renderer, so this
     * is a lookup and not a second query of the hardware. "n/a" with the reason wherever it cannot be asked.
     */
    private fun decoderSupport(decoder: String?, format: Format): String {
        val mime = format.sampleMimeType ?: return "decoder n/a (no mime type)"
        if (decoder == null) return "decoder n/a (none named)"
        return try {
            val info = MediaCodecUtil.getDecoderInfos(mime, false, false).firstOrNull { it.name == decoder }
                ?: return "decoder $decoder n/a (not in the device's list for $mime)"
            // Media3 1.11 asks for a Context here; 1.4 took the format alone.
            val formatOk = info.isFormatSupported(appContext, format)
            val sizeOk = if (format.width > 0 && format.height > 0) {
                val rate = if (format.frameRate > 0f) format.frameRate.toDouble() else Format.NO_VALUE.toDouble()
                info.isVideoSizeAndRateSupportedV21(format.width, format.height, rate)
            } else {
                null
            }
            "decoder $decoder: format supported=$formatOk" + (sizeOk?.let { " · size/rate supported=$it" } ?: "")
        } catch (e: MediaCodecUtil.DecoderQueryException) {
            "decoder $decoder n/a (${e.javaClass.simpleName})"
        } catch (e: RuntimeException) {
            "decoder $decoder n/a (${e.javaClass.simpleName})"
        }
    }

    private class FailureExtras(
        val decoderName: String? = null,
        val formatSupport: String? = null,
        val notes: List<String> = emptyList(),
    )

    /**
     * A source, safe to put in a report.
     *
     * An Xtream URL carries the subscriber's username and password in its path and a session
     * token in its query, and a diagnostic the user is invited to copy and paste to somebody
     * else must not carry credentials out of the device -- see [SourceRedaction].
     */
    private fun safeSource(url: String): String = SourceRedaction.safe(url)

    // `internal`, not `private`: `isFfmpegAvailable` below is a claim about the classpath
    // that EngineProfileTest checks, and a member of a private companion cannot be read
    // even from the same module. Everything here stays inside :playback:engine-media3.
    internal companion object {
        const val TAG = "CastivioEngine"
        const val NETWORK_OTHER = "other"

        /** The tallest the sharpening pass draws: a 4K set's own processor enlarges the rest of the way. */
        const val SHARPEN_MAX_HEIGHT = 1080

        /** The least span a measured frame rate or bitrate is worked out over: two of the panel's readings. */
        const val MEASURE_SPAN_MS = 2_000L

        /**
         * Which of the two sizes a person is actually looking at.
         *
         * The displayed one whenever the decoder has reported it, because that is the one
         * with the container's rotation applied: a phone records portrait by writing a
         * landscape frame plus a rotation, so a file whose format says 720×1280 is drawn
         * 1280×720 and the panel said the wrong pair of numbers. The format is the fallback
         * and not the other way round, which is the whole rule and the reason it is a named
         * function rather than an `?:` buried in a builder.
         */
        internal fun shownSize(displayed: Int?, coded: Int?): Int? =
            displayed?.takeIf { it > 0 } ?: coded?.takeIf { it > 0 }

        const val USER_AGENT = "User-Agent"

        /** The agent the catalogue is asked with (see NetworkingModule), so a provider sees one player, not two. */
        const val DEFAULT_USER_AGENT = "Castivio/1.0 (Android TV)"

        /**
         * Short on purpose, and shorter than the fallback deadline.
         *
         * A host that has not completed a TCP handshake in two seconds is not busy, it is
         * gone, and the default thirty would hold a channel change hostage for half a
         * minute. The read timeout is longer because a stream that has started arriving
         * and paused is a different situation from one that never began.
         */
        const val CONNECT_TIMEOUT_MS = 2_500
        const val READ_TIMEOUT_MS = 8_000

        /** How far behind the live edge to sit. Low enough to feel live, high enough not to stall. */
        const val LIVE_TARGET_OFFSET_MS = 3_000L

        const val UNKNOWN_TRACK = "—"

        /** Deep enough for any real chain, shallow enough that a cycle cannot hang it. */
        const val MAX_CAUSES = 12

        val isFfmpegAvailable: Boolean by lazy {
            runCatching {
                Class.forName("androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer")
            }.isSuccess
        }

        /**
         * The connections every engine's HTTP client keeps open, shared by all of them.
         *
         * Each engine built its own client, and with it its own pool, so an engine built again -- a film after a
         * channel, the primary after the backup, the first channel after the player was left -- began with no
         * connection at all and paid for a new one to the provider's first address, the lookup included, on its first
         * open. One pool for the process keeps what the last engine had open for the next. A pool is made to be shared:
         * each client keeps its own listener, timeouts and redirects, and a connection a client cannot use is not given
         * to it.
         */
        internal val sharedConnections = ConnectionPool()

        /**
         * The formats channels and films arrive in, whose decoders the platform is asked for ahead of the first open:
         * see [warmDecoderList].
         */
        private val WARM_MIMES = listOf(
            MimeTypes.VIDEO_H264,
            MimeTypes.VIDEO_H265,
            MimeTypes.VIDEO_MPEG2,
            MimeTypes.AUDIO_AAC,
            MimeTypes.AUDIO_AC3,
            MimeTypes.AUDIO_E_AC3,
            MimeTypes.AUDIO_MPEG,
            MimeTypes.AUDIO_MPEG_L2,
        )

        /**
         * Asks the platform, once, which decoders it has for the formats channels arrive in.
         *
         * Media3 asks the same question when an open's tracks are known -- which decoder for this stream, and can it play
         * it -- and keeps the answer for the life of the process. The first time, the answer is a walk of the platform's
         * whole codec list, which on a stick is tens of milliseconds a format: on the way to the first picture of the
         * first channel, and on no other. Asked here, on the caller's thread -- which must not be the main one -- the
         * answers are in Media3's own cache before that open asks for them. Each format is asked on its own, so one the
         * device cannot be questioned about does not stop the rest; nothing is decided here, and nothing is held.
         */
        @OptIn(UnstableApi::class)
        fun warmDecoderList() {
            for (mime in WARM_MIMES) {
                runCatching { MediaCodecUtil.getDecoderInfos(mime, /* secure= */ false, /* tunneling= */ false) }
            }
        }
    }
}

/**
 * The two ways this engine can be built.
 *
 * Not a boolean, because the pair is named everywhere else in the product and a
 * `isBackup: Boolean` at a construction site says nothing about which one is which.
 */
enum class EngineProfile(val id: EngineId) {
    PRIMARY(EngineId.PRIMARY),
    BACKUP(EngineId.BACKUP),
}
