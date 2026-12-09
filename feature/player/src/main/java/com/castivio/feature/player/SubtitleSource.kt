package com.castivio.feature.player

import android.content.Context
import com.castivio.data.subtitles.OpenSubtitlesApi
import com.castivio.data.subtitles.PortalSubtitleFiles
import com.castivio.data.subtitles.SubtitleDevice
import com.castivio.data.subtitles.SubtitleHash
import com.castivio.data.subtitles.SubtitleOffer
import com.castivio.data.subtitles.SubtitleQuery
import com.castivio.data.subtitles.SubtitleResult
import com.castivio.data.subtitles.SubtitleTrack
import com.castivio.domain.identity.DeviceIdentity
import com.castivio.playback.api.FileEnds
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.ByteArrayInputStream
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where the player gets subtitles it does not already have.
 *
 * ## Why the player does not simply take an `OpenSubtitlesApi`
 *
 * A narrower type makes a class of mistake impossible. The API can be asked to log in at any moment,
 * and having it in the player's constructor is an invitation to warm a session at startup —
 * which would send the viewer's password to a server because they opened a film, for a
 * feature they may never touch.
 *
 * It also makes the whole flow testable with no credentials, no network and no device. The
 * view model's tests hand it a source that answers from a literal.
 */
interface SubtitleSource {

    /**
     * Whether this build can search at all.
     *
     * False on every APK built by CI and on any clone without credentials, and the sheet
     * says so rather than offering a control that leads to a refusal.
     */
    val available: Boolean

    /**
     * What is offered for this file.
     *
     * [url] is the source the player was opened with, and it is used for one thing only: the
     * file hash, when there are local bytes to hash. It is emphatically **not** where the
     * name comes from — that was the defect this signature exists to prevent. A URL is a
     * route to bytes and says nothing about what they are, so an IPTV address ending in
     * `/502` produced a search for "502" and results for five unrelated series.
     *
     * [query] is what is being looked for, and it comes from the title the player was
     * opened with, or from what the viewer typed over it.
     *
     * [fileHash] is the hash of a streamed film, taken from the bytes the player already read
     * of it (owner, 2026-12-09, `design/mockups/subtitle-auto-sync-ar.png`) -- see `FileEnds`.
     * Null where the player did not read both ends, and the search goes by the name.
     */
    suspend fun search(
        url: String,
        query: SubtitleQuery,
        languages: List<String>,
        fileHash: Long? = null,
    ): SubtitleResult<List<SubtitleOffer>>

    /** One of them, downloaded and parsed. Nothing is written to disk. */
    suspend fun download(offer: SubtitleOffer): SubtitleResult<SubtitleTrack>

    /** The step the service last refused and how, for a development build to show -- see `OpenSubtitlesApi.lastRefusal`. */
    val lastRefusal: String? get() = null
}

/**
 * The real one: OpenSubtitles, with the file hash taken through the `ContentResolver`.
 *
 * ## Why the hash is computed here and not in `:data:subtitles`
 *
 * Because it needs a `ContentResolver`, and the hash itself must not. `SubtitleHash` takes a
 * function that opens a stream at an offset, so it stays a piece of arithmetic that can be
 * tested against a byte array; this class is the half that knows what a `content://` URI is.
 * The seam is the reason the arithmetic has tests at all.
 */
@Singleton
class OpenSubtitles @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val api: OpenSubtitlesApi,
    credentials: com.castivio.data.subtitles.OpenSubtitlesCredentials,
    /** Where a chosen file comes from: the portal, which keeps what OpenSubtitles gave it -- see [PortalSubtitleFiles]. */
    private val files: PortalSubtitleFiles,
) : SubtitleSource {

    override val available: Boolean = credentials.configured

    override val lastRefusal: String? get() = files.lastRefusal

    override suspend fun search(
        url: String,
        query: SubtitleQuery,
        languages: List<String>,
        fileHash: Long?,
    ): SubtitleResult<List<SubtitleOffer>> = api.search(
        // A streamed film's hash, from the bytes the player read of it; a file on the device is hashed here.
        hash = fileHash ?: hash(url),
        query = query,
        languages = languages,
    )

    /**
     * The file, from the portal: kept there after the first device asked for it, or fetched from OpenSubtitles then (owner,
     * 2026-12-02). A `406` -- the portal's account out of downloads for the day -- is still [SubtitleFailure.OUT_OF_DOWNLOADS],
     * and every other refusal comes back with its reason.
     */
    override suspend fun download(offer: SubtitleOffer): SubtitleResult<SubtitleTrack> = files.fetch(offer.fileId)

    /**
     * The file's hash, or null when there is no file to hash.
     *
     * Null for a stream — an IPTV channel has no bytes on this device to identify — and null
     * for a file the resolver will not open, which is an ordinary outcome for a URI whose
     * permission grant has lapsed. Either way the search falls back to the name, so this
     * never fails outward.
     */
    private suspend fun hash(url: String): Long? = withContext(Dispatchers.IO) {
        if (!url.startsWith(CONTENT_SCHEME, ignoreCase = true)) return@withContext null

        runCatching {
            val uri = android.net.Uri.parse(url)
            context.contentResolver.openFileDescriptor(uri, READ)?.use { descriptor ->
                val size = descriptor.statSize
                if (size <= 0) return@use null
                SubtitleHash.of(size) { at ->
                    // A fresh stream per window, positioned by the channel. `skip` is not
                    // used: it is allowed to skip fewer bytes than asked and a short skip
                    // would hash the wrong 64 KiB, which produces a stable hash that
                    // matches nothing.
                    FileInputStream(descriptor.fileDescriptor).apply { channel.position(at) }
                }
            }
        }.getOrNull()
    }

    private companion object {
        const val CONTENT_SCHEME = "content://"
        const val READ = "r"
    }
}

/**
 * OpenSubtitles' hash of a streamed film, from the first and last bytes the player kept of it -- see [FileEnds]. Null until
 * both are whole: the search then goes by the name, as it always did for a stream.
 */
internal fun hashOf(ends: FileEnds): Long? {
    val size = ends.size ?: return null
    val head = ends.head() ?: return null
    val tail = ends.tail() ?: return null
    return runCatching { SubtitleHash.of(size) { at -> ByteArrayInputStream(if (at == 0L) head else tail) } }.getOrNull()
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SubtitleSourceModule {
    @Binds
    abstract fun source(real: OpenSubtitles): SubtitleSource

    companion object {
        /** The address and key the portal asks for, from the one place that derives them. */
        @Provides
        fun subtitleDevice(identity: DeviceIdentity): SubtitleDevice =
            SubtitleDevice { identity.current().macAddress.value to identity.key().value }
    }
}
