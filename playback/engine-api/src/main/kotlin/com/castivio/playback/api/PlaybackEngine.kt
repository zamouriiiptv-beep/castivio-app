package com.castivio.playback.api

import com.castivio.core.common.FrameSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The boundary between Castivio's player UI and whatever actually decodes video.
 *
 * IPTV streams are not well-behaved: providers ship broken HLS manifests, odd
 * audio codecs and MPEG-TS that one engine rejects and another plays happily.
 * Binding the UI to ExoPlayer directly would make that unfixable, so the player
 * screen talks only to this interface. Swapping engines — or falling back
 * per-stream when one fails — touches no UI code.
 */
interface PlaybackEngine {

    val state: StateFlow<PlaybackState>
    val tracks: StateFlow<TrackSet>

    /**
     * When the first frame reached the screen, on the platform's monotonic clock, or
     * null while none has.
     *
     * The single most important signal in the player, and the reason it is a first-class
     * part of the contract rather than something inferred. `Playing` is not it: a decoder
     * can report ready, and the surface can still be black for another two hundred
     * milliseconds. What the user calls "the channel opened" is this, so this is what the
     * loading overlay waits for and what the start-up figure in the statistics panel
     * reports. The fallback deadline is measured to [startedAtMs], which for most engines is
     * this same moment.
     */
    val firstFrameAtMs: StateFlow<Long?>

    /**
     * When the engine had the source open and running, on the same clock, or null while it
     * has not — which is not always when there is a picture.
     *
     * LibVLC reports its input running before it has buffered or decoded anything, and the
     * opening budget has always been measured to that moment for it. The picture is still
     * [firstFrameAtMs], and that is what the loading screen waits for; this is kept apart so
     * that a backup which is merely slow to draw is not timed out as if it had never
     * connected. An engine whose first sign of life is its first frame — Media3's is — has
     * nothing earlier to report, which is what the default says.
     */
    val startedAtMs: StateFlow<Long?> get() = firstFrameAtMs

    /**
     * The picture's width divided by its height, or null while there is no picture.
     *
     * Null for a music file, and null before the decoder has said — those are the same
     * thing to a screen that has to decide how big to make the surface, and both mean
     * "nothing to shape yet".
     *
     * Corrected for non-square pixels. Anamorphic sources declare a sample aspect ratio and
     * a player that ignores it shows a 4:3 picture of a 16:9 film, which is the same defect
     * as having no aspect handling at all, arrived at more carefully.
     *
     * On the contract because the screen cannot lay out a picture whose shape it does not
     * know, and [sample] is explicitly not the way to ask: that is a pull for a panel
     * nobody has opened, and this is needed on the first frame of every source.
     */
    val videoAspectRatio: StateFlow<Float?>

    /**
     * The decoded picture's size in pixels, or null while there is none.
     *
     * What the board's quality badge is measured from, and on the contract for the reason
     * [videoAspectRatio] is: the decoder reports it once, with the picture, and a screen that
     * had to ask [sample] for it would be asking a pull meant for a panel. Null for a sound, and
     * until the decoder has said. Cleared on every open, like every other flow here.
     *
     * Defaulted to nothing, so an engine that cannot say reports no quality rather than a
     * guessed one.
     */
    val videoSize: StateFlow<FrameSize?> get() = NO_FRAME_SIZE

    /**
     * The caption lines to show right now, and empty when there are none.
     *
     * ## Why the player draws its own captions
     *
     * Because it draws its own everything. There is no `PlayerView` on this screen — the
     * picture is a bare `SurfaceView`, chosen so that a television box is not laying out a
     * second set of hidden views on every frame — and `PlayerView` is what would ordinarily
     * bring a `SubtitleView` with it. Without one, a selected text track was decoded and
     * thrown away: the sheet listed the tracks, selecting one did select it, and nothing
     * appeared. This is the seam that fixes that, and it is on the contract because it is
     * the engine that knows.
     *
     * Plain strings rather than the decoder's own cue objects. A cue carries a position, an
     * anchor and a window that come from the source, and honouring them would mean the
     * source deciding where a caption sits on a phone held in a hand — over the very
     * controls the viewer is reaching for. The viewer's own choice of size and place wins,
     * so what crosses this boundary is the words.
     *
     * ## Empty is a valid answer, and one engine always gives it
     *
     * LibVLC draws captions into the video output itself, before the frame reaches the
     * surface. There is nothing for it to hand over and nothing for the screen to draw —
     * a second layer over the top would show every line twice.
     */
    val cues: StateFlow<List<String>>

    /**
     * Why the last failure happened, in full, or null while nothing has failed.
     *
     * Separate from [PlaybackState.Failed] because the two have different audiences. The
     * state carries a [PlaybackError] because that is what the screen branches on; this
     * carries the evidence, because an enum value is not a diagnosis and the difference
     * cost a real debugging round on a real device.
     *
     * Cleared on every open, so a report always describes the attempt in front of you.
     */
    val diagnosis: StateFlow<PlaybackDiagnosis?>

    /**
     * Where to draw. Null detaches, which is what leaving the screen must do before the
     * view goes away.
     */
    fun setVideoOutput(output: VideoOutput?)

    /**
     * The clock, polled rather than pushed.
     *
     * A position that moves every frame is 25 emissions a second through a `StateFlow`,
     * every one of which recomposes whatever reads it, in order to move a caption that
     * changes once a second. The screen ticks four times a second and reads these; the
     * engine keeps no timer of its own.
     */
    val positionMs: Long
    val bufferedPositionMs: Long

    /** Null for a live stream with no known end. */
    val durationMs: Long?

    /** False for live without a DVR window — the seek controls are not drawn at all. */
    val isSeekable: Boolean

    /**
     * Whether the engine has been *asked* to run.
     *
     * Intent, not motion, and the distinction is the whole reason this exists. [state] is a
     * report of the last transition the engine noticed, and it can be wrong about now: a
     * stall, a rebuffer or a transition it did not classify leaves the report saying
     * `Playing` while nothing is playing. A play/pause control that decides from the report
     * then calls `pause()` on something already paused — a no-op — and the control is dead
     * for as long as the report is stale.
     *
     * Intent rather than actual motion because that is what a play/pause control is about.
     * A film stalled mid-rebuffer is still a film the user has asked to play: the control
     * must offer to pause it, and the icon must stay a pause bar rather than flickering to
     * a triangle every time the network hiccups.
     */
    val isPlayRequested: Boolean

    /**
     * Whether this engine can be handed the next source while it holds this one, instead of
     * being released and another built.
     *
     * False unless an engine says otherwise, and saying true is a promise about [open]: that on
     * an engine already playing something it stops that cleanly and starts the next, that every
     * flow starts the next source as a fresh engine's would -- no frame, no tracks, no captions,
     * no shape, no diagnosis -- and that nothing the last source left in flight, a frame or an
     * error or a caption, is ever reported as the next one's. The player takes up the offer only
     * between two live channels on the engine the next one would be opened on anyway, and never
     * for an engine that has failed.
     */
    val reusable: Boolean get() = false

    fun open(media: MediaRequest)
    fun play()
    fun pause()
    fun stop()

    /** No-op for live streams without a seekable window. */
    fun seekTo(positionMs: Long)

    fun selectTrack(track: Track)
    fun setSpeed(speed: Float)
    fun setAspect(mode: AspectMode)

    /**
     * Everything the statistics panel shows, read at the moment it is asked for.
     *
     * A pull and not a flow, and that is the performance contract in one method
     * signature. A `StateFlow<PlaybackStats>` would have to be *maintained* — sampled on
     * a timer, updated on every renderer callback — from the moment the engine starts,
     * which puts codec strings, bitrate arithmetic and dropped-frame counters on the path
     * to the first frame in order to serve a panel almost nobody opens.
     *
     * Nothing calls this until the user opens the panel. Null before there is anything to
     * report.
     */
    fun sample(): PlaybackSample?

    /**
     * Where the open in progress has spent its time so far. See [OpeningMarks].
     *
     * A pull, like [sample], and for the same reason: the marks are timestamps the engine
     * takes as the platform tells it things, and nothing is computed until the player asks --
     * when the first frame arrives or the source is given up, and, for the primary, every tenth
     * of a second until it has drawn (see below). An engine that sees none of the steps answers
     * with empty marks, which is what the default does.
     *
     * **For the primary engine two of the marks are also what its opening budget is read from:**
     * [OpeningMarks.firstBytesMs] and [OpeningMarks.tracksKnownMs]. They decide whether it is
     * waited on or handed to the backup -- see [FallbackPolicy.primaryVerdict] -- so a primary
     * that reports neither is waited on for [FallbackPolicy.OPENING_CEILING_MS] and then given
     * a card, and is never handed over by the budget. Reading them is a few atomic loads and one
     * small object, which is why the player may ask this often.
     */
    fun openingMarks(): OpeningMarks = OpeningMarks()

    /**
     * How the stream is arriving, as far as the engine can say: bytes received, media held ahead, and data lost on
     * the way. See [QualityReading].
     *
     * A pull, like [sample] and [openingMarks], asked for once a second or so by the player's quality monitor while a
     * stream plays, and never otherwise. It reads what the engine already holds or counts as it plays: **nothing here
     * makes a request, probes the server or changes how the stream is buffered**, and an engine that can say nothing
     * answers null, which the monitor reads as "unknown" and never as "fine".
     */
    fun qualityReading(): QualityReading? = null

    /**
     * Lets go of everything the engine holds. Nothing may be called on it afterwards, and calling it again does nothing.
     *
     * Called on the main thread, each time a channel is left, so an engine whose source can take long to let go does
     * that elsewhere and returns without waiting for all of it: the backup engine's does -- LibVLC joins the thread that
     * reads the stream, and for a stream that never played that is when its read gives up -- and waits only a moment for
     * it. What the caller can rely on is that the engine has stopped reporting and stopped drawing when this returns;
     * what the next channel needs of the device, a decoder above all, is free by then when the teardown was quick, and a
     * moment later when it was not.
     */
    fun release()

    /**
     * The picture's frame rate: what the stream declares, or what the engine has measured rendering it. Null when it
     * does not know yet. Read by the player to match the screen to it; not a statistics reading, so it may be asked
     * while no panel is open.
     */
    fun frameRate(): Float? = null

    /**
     * The film's first and last bytes as the player read them, for the subtitle search's file hash -- see [FileEnds]. Null
     * for a channel, and for an engine that does not keep them.
     */
    val fileEnds: FileEnds? get() = null

    /**
     * Keeps a live channel near the broadcast: called by the player about once a second while one plays, and the
     * engine decides its own speed -- see [LiveCatchUp]. An engine that cannot change speed does nothing.
     */
    fun keepUpWithLive() {}

    /** Whether the source in hand is being played tunneled: asked for, and a decoder on this device that can. */
    val tunneled: Boolean get() = false

    /** Whether the picture is being adjusted on the graphics chip -- see [MediaRequest.picture]. */
    val pictureAdjusted: Boolean get() = false

    /**
     * Whether this engine, on this device, can adjust the picture at all: false where the graphics chip cannot be spared
     * the pass, and for an engine that draws its picture where no pass can reach it.
     */
    val canAdjustPicture: Boolean get() = false

    /**
     * The viewer moved a level while this source plays. True when the picture follows at once, on the pass already drawing
     * it; false when it cannot -- no pass is drawing, or the levels are back to the provider's picture, which needs none --
     * and the player opens the source again with [MediaRequest.picture] to have the pass set up or taken away.
     */
    fun adjustPicture(levels: PictureLevels): Boolean = false

    /** The viewer moved the sound's delay while this source plays: heard at once. See [MediaRequest.audioDelayMs]. */
    fun setAudioDelay(delayMs: Int) = Unit
}

/**
 * A reading of the engine, taken on demand.
 *
 * Every field is something the engine already knows — none of it is computed, fetched or
 * measured specially — so taking a reading is cheap and taking none costs nothing.
 * [startupMs] is the one figure that is not instantaneous: it is the gap between the open
 * call and the first frame, kept because it is the number this whole player is judged by.
 */
data class PlaybackSample(
    val width: Int? = null,
    val height: Int? = null,
    val frameRate: Float? = null,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val bitrateBps: Long? = null,
    val bufferedMs: Long = 0,
    /**
     * Whether [bufferedMs] was measured. An engine that cannot say how much it holds -- LibVLC does not report its cache
     * as a duration -- says so here, and its 0 is unknown rather than empty: never warned about, never shown as a figure.
     */
    val bufferKnown: Boolean = true,
    val droppedFrames: Int = 0,
    val startupMs: Long? = null,
    val engine: EngineId = EngineId.PRIMARY,
    val decoderName: String? = null,
    /**
     * Whether the picture is interlaced -- made of two half-pictures, as a satellite feed often is -- when the stream
     * says so in its own header; null when it does not, or the engine cannot read it.
     */
    val interlaced: Boolean? = null,
    /** How many times the picture stopped to load more since it first appeared, and for how long in all (ms). */
    val stalls: Int = 0,
    val stalledMs: Long = 0,
    /**
     * How fast the stream is arriving, in bits a second, measured over the last two seconds of what was received; null
     * before it knows. Against [bitrateBps] it says whether the server sends more than the stream needs (a margin) or
     * barely what it needs -- which is what a live stream that stops to load more looks like.
     */
    val networkBps: Long? = null,
    /**
     * How early, on average, the frames of the last reading were ready before they were due, in microseconds: a margin
     * near or under nothing is a device that is barely keeping up, which shows as uneven motion before any frame drops.
     */
    val frameMarginUs: Long? = null,
    /** The direct path to the device's chip: null when it was not asked for, true where the device can, false where not. */
    val tunneling: Boolean? = null,
    /** The picture adjusted on the graphics chip: null when it was not asked for, true when it is, false where the device cannot afford it. */
    val sharpening: Boolean? = null,
    /**
     * How far behind the newest the server has sent a live picture is, in ms: the live offset where the stream states the
     * time it was made, and otherwise what is held ahead, which for a single live stream is the same thing. The delay the
     * provider adds before sending is not in it: nothing here can see it. Null for a film.
     */
    val liveLatencyMs: Long? = null,
    /** How many loads failed and were tried again by themselves since the source was opened. */
    val reconnects: Int = 0,
    /** The sound's channels (2 for stereo, 6 for 5.1) and its sample rate in Hz, when the stream states them. */
    val audioChannels: Int? = null,
    val audioSampleRate: Int? = null,
)

data class MediaRequest(
    val url: String,
    val kind: MediaKind,
    val headers: Map<String, String> = emptyMap(),
    val userAgent: String? = null,
    /** Non-null only when the provider exposes an archive for this stream. */
    val timeshift: TimeshiftWindow? = null,
    /**
     * The viewer asked for the sound and nothing else -- a radio station -- whatever the stream declares.
     *
     * A station is often carried in a container that has a picture in its table: a transport stream with a
     * video entry, an HLS variant with cover art, a feed shared with a television channel. The screen that asked
     * has no surface to draw it on, so the picture never comes, and an engine that waits for one reports a
     * source that is sounding as one that never opened. With this set the engine neither selects nor decodes a
     * picture, and the sound being ready is the source being open -- the same moment it already was for a file
     * with no picture in it.
     */
    val audioOnly: Boolean = false,
    /**
     * A source offered at several qualities plays at its highest from the start, rather than beginning low and climbing
     * as the connection proves itself (Settings → Player, owner, 2026-12-01). A source with one quality is unchanged.
     */
    val highestQuality: Boolean = false,
    /**
     * The picture and the sound handed straight to the device's own chip (tunneled playback), where the device can
     * (Settings → Player, owner, 2026-12-01). Off by default: a few sets show nothing with it. A device that cannot
     * tunnel plays as it would without it.
     */
    val tunneling: Boolean = false,
    /**
     * The viewer's adjustment of the picture -- see [PictureLevels]. The provider's picture by default, which costs
     * nothing; anything else is one pass of the graphics chip a frame, which the engine sets up only where the device can
     * afford it, and never with [tunneling], which hands the picture past the chip.
     */
    val picture: PictureLevels = PictureLevels.PROVIDER,
    /**
     * The picture pass is set up even for the provider's picture, so that a later change of [picture] is made on it
     * through [PlaybackEngine.adjustPicture] rather than by opening again (owner, 2026-12-04). Its cost is the same as
     * an adjusted picture's: no tunneling.
     */
    val picturePass: Boolean = false,
    /**
     * A live channel opened as near the broadcast as it can be (owner, 2026-12-03): the seconds a provider's server sends
     * first, from before the moment of asking, are read and not shown, for at most [BurstSkip.BUDGET_MS] -- see
     * [BurstSkip]. Where the channel's server serves it as a playlist of segments it is opened that way instead, which has
     * no such seconds to read -- see [NearLiveHls]. The viewer's choice, for the channel it was made on.
     */
    val nearLive: Boolean = false,
    /**
     * How much later than the picture the sound is heard, in milliseconds: positive holds the sound back, negative brings
     * it forward (owner, 2026-12-08, `design/mockups/audio-sync-ar.png`). Within [AudioDelay.MAX_MS] either way. Never with
     * [tunneling], whose clock is the device's and cannot be moved.
     */
    val audioDelayMs: Int = 0,
)

enum class MediaKind { LIVE, VOD, SERIES_EPISODE }

/**
 * Present only when the provider genuinely supports catch-up. The player renders
 * no rewind affordance when this is null — Castivio never shows a disabled control.
 */
data class TimeshiftWindow(val durationMs: Long, val startEpochMs: Long)

sealed interface PlaybackState {
    data object Idle : PlaybackState
    data object Opening : PlaybackState
    /** [bufferedMs] and [bitrateBps] are surfaced to the user; support asks for them. */
    data class Buffering(val bufferedMs: Long, val bitrateBps: Long) : PlaybackState
    data class Playing(val positionMs: Long, val durationMs: Long?, val bitrateBps: Long) : PlaybackState
    data class Paused(val positionMs: Long) : PlaybackState
    data class Failed(val reason: PlaybackError, val cause: Throwable? = null) : PlaybackState
    data object Ended : PlaybackState
}

/**
 * Why playback stopped, at the granularity the product can actually act on.
 *
 * ## Why this list grew
 *
 * It used to be six values, and one of them — `DECODER` — was doing the work of five. The
 * consequence was found on a device: a real MP4 failed, and the card said "format not
 * supported" because the taxonomy had nowhere else to put it. It had not been established
 * that anything was unsupported; that was simply the label the last branch reached.
 *
 * So every distinct thing that can go wrong now has a name, and the rule is:
 *
 * > nothing is called [UNSUPPORTED_FORMAT] unless the platform said so.
 *
 * [UNKNOWN] stays unknown. An unclassified failure relabelled as a codec problem sends the
 * user looking for a different file when the fault may be a permission, a timeout or a
 * data source — and sends whoever reads the report looking in the wrong place.
 */
enum class PlaybackError {
    /** The transport failed: no route, a refused connection, a timeout in the stack. */
    NETWORK,

    /** The host or the file answered "not here". */
    NOT_FOUND,

    /**
     * The provider's server answered, and said it cannot serve now: a 5xx, most often 503 (owner, 2026-12-09).
     *
     * Kept apart from [NOT_FOUND] because the link is right and the viewer's next move is to wait, not to doubt the
     * address, and apart from [NETWORK] because the viewer's own connection worked. Asking again at once is what a provider
     * that is refusing reads as a misbehaving client, so it is asked once more, later, and then left alone.
     */
    PROVIDER_UNAVAILABLE,

    /**
     * The provider's server answered and turned this request down: a 4xx other than 404 and 410 -- a 403, or the private
     * 460 some providers send (owner, 2026-12-11). The address is right, so "nothing at that address" was the wrong card. A
     * provider can refuse one client and serve another, so it is given to the backup by itself (owner, 2026-12-11: "a
     * second chance for the film"): one request more, and no retry beyond it.
     */
    REFUSED,

    /**
     * The bytes could not be opened for reading — as distinct from not existing.
     *
     * A `content://` URI whose grant was revoked, a file the process may not read, a
     * cleartext link on a network-security config that forbids one. The stream is there and
     * we are not allowed to have it.
     */
    PERMISSION,

    /**
     * A data source failed for a reason that is neither the network nor a permission.
     *
     * A scheme nothing claims, a local read that failed mid-file, a provider that closed
     * the descriptor. Kept apart from [NETWORK] because the user's next move differs: one
     * is "check the connection" and the other is "this file is not readable".
     */
    SOURCE,

    /** The container or manifest could not be parsed. The bytes arrived and made no sense. */
    CONTAINER,

    /**
     * A decoder exists for this format and would not start.
     *
     * `MediaCodec` configure or start failed — a busy decoder, an out-of-resources device,
     * a profile the codec advertises and does not honour. **This is not "unsupported"**:
     * the platform listed a decoder, and the decoder refused. It is the case where trying
     * the next decoder in the device's list is worth doing, which is exactly what the
     * backup engine changes.
     */
    DECODER_INIT,

    /** A decoder started and then failed on the stream. */
    DECODING,

    /**
     * The platform has no decoder for this format at all.
     *
     * Only ever set from a platform answer that says so — `ERROR_CODE_DECODING_FORMAT_
     * UNSUPPORTED`, or a decoder query that came back empty. Never a default.
     */
    UNSUPPORTED_FORMAT,

    /**
     * The device has a decoder for this format and says the picture is beyond it: a 4K or 10-bit picture on a phone
     * whose video chip stops at 1080 (owner, 2026-12-11).
     *
     * Only from the decoder's own verdict on the stream's format, read when its tracks are known and before a frame is
     * asked of it -- never inferred from a name or a failure. Not switched to the backup by the machine: the backup
     * decodes it in software, and on such a device that is a picture that stutters. The viewer is told, and chooses.
     */
    BEYOND_DEVICE,

    /** Protected content this device cannot get keys for. */
    DRM,

    /**
     * No frame arrived inside the opening budget, and nothing reported an error.
     *
     * Its own reason because it is its own situation: the engine said nothing at all. It
     * used to be reported as a decoder failure, which meant a slow source was described to
     * the user as an unplayable one.
     */
    TIMEOUT,

    /** Something failed and did not identify itself. Left exactly that way. */
    UNKNOWN,
}

data class TrackSet(
    val audio: List<Track> = emptyList(),
    val subtitle: List<Track> = emptyList(),
    val video: List<Track> = emptyList(),
)

data class Track(
    val id: String,
    val type: TrackType,
    val label: String,
    val language: String? = null,
    val channels: Int? = null,
    val selected: Boolean = false,
)

enum class TrackType { AUDIO, SUBTITLE, VIDEO }

enum class AspectMode { FIT, FILL, RATIO_16_9, RATIO_4_3, ZOOM }

/** The default answer to [PlaybackEngine.videoSize]: no picture measured. */
private val NO_FRAME_SIZE: StateFlow<FrameSize?> = MutableStateFlow(null)
