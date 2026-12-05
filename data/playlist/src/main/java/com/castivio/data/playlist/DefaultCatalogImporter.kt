package com.castivio.data.playlist

import android.os.Build
import android.os.Debug
import android.os.Process
import android.util.Log
import com.castivio.core.common.AppError
import com.castivio.core.common.AppDispatchers
import com.castivio.core.platform.FrameWatch
import com.castivio.core.platform.CallTimes
import com.castivio.core.platform.DevDiagnostics
import com.castivio.core.platform.PassTimes
import com.castivio.core.platform.PerfPhase
import com.castivio.core.platform.PerfSection
import com.castivio.core.platform.PerformanceLog
import com.castivio.core.platform.ProcParsers
import com.castivio.core.platform.ProcStats
import com.castivio.core.platform.RecordCounts
import com.castivio.core.platform.RoomThreadSampler
import com.castivio.data.networking.CallMetrics
import com.castivio.data.networking.HttpStatusException
import com.castivio.data.networking.HttpStreamSource
import com.castivio.data.networking.PictureHostWarmUp
import com.castivio.data.networking.Received
import com.castivio.data.networking.RemoteRequest
import com.castivio.data.networking.RemoteResult
import com.castivio.data.parsing.CatalogImportEngine
import com.castivio.data.parsing.PortalReport
import com.castivio.data.parsing.SourceIds
import com.castivio.data.parsing.StalkerImportEngine
import com.castivio.data.parsing.XtreamImportEngine
import com.castivio.domain.CatalogImporter
import com.castivio.domain.CatalogItem
import com.castivio.domain.CatalogWriter
import com.castivio.domain.EarlyCategories
import com.castivio.domain.FetchDiagnosis
import com.castivio.domain.FetchRoute
import com.castivio.domain.FetchStage
import com.castivio.domain.ImportMode
import com.castivio.domain.MediaGroup
import com.castivio.domain.MediaKind
import com.castivio.domain.ImportProgress
import com.castivio.domain.ImportSummary
import com.castivio.domain.PlaylistSource
import com.castivio.domain.ProviderSource
import com.castivio.domain.SourceRepository
import com.castivio.domain.SyncState
import com.castivio.domain.panelFailureAllowsPlaylist
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import java.io.Reader

/**
 * Turns a configured provider into rows on disk.
 *
 * This is where the three source kinds converge. Each has a different cheapest
 * path and the differences are the point:
 *
 *  - **M3U URL** — a conditional GET. If the provider answers `304`, the import is
 *    over in one request. If it has no validators, the stream is hashed as it is
 *    read, so an unchanged playlist still skips the *import* even though the
 *    download could not be skipped. A section is downloaded once and the playlist
 *    kept, so the sections after it are read from the device — see [PlaylistCopyStore].
 *  - **Local file** — no validators exist at all, so the hash is the only signal.
 *  - **Xtream** — no full download in the first place: categories, then only what
 *    is asked for.
 *
 * Progress is emitted as it happens, because the UI shows content while the import
 * is still running. Cancellation propagates into the engines, which stop reading
 * the source rather than draining it.
 */
class DefaultCatalogImporter(
    private val http: HttpStreamSource,
    private val writerFactory: () -> CatalogWriter,
    private val sources: SourceRepository,
    private val localFiles: LocalPlaylistReader,
    private val xtreamApiFactory: (PlaylistSource.Xtream) -> XtreamImportEngine.Api,
    /**
     * Where a playlist's download is kept for the sections after the first. Null keeps
     * nothing: every section is then downloaded, and still written alone.
     */
    private val copies: KeptPlaylists? = null,
    /**
     * A portal's channel list, behind the engine's contract.
     *
     * Nullable, and null in a build that cannot supply the device address a portal
     * handshake needs. A portal then reports [AppError.NOT_CONFIGURED] instead of
     * failing somewhere further in, and no other kind of source is affected.
     */
    private val portalApiFactory: ((PlaylistSource.Portal) -> StalkerImportEngine.Api?)? = null,
    private val dispatchers: AppDispatchers,
    private val clock: () -> Long = System::currentTimeMillis,
    /**
     * Where the playlist import's one-line outcome goes. Logcat, under the tag the
     * network tally already uses; a parameter so a test can read what was written and
     * prove that no address or credential is in it.
     */
    private val log: (String) -> Unit = { Log.i(CallMetrics.TAG, it) },
    /**
     * Told that a section's import is starting: `PerformanceLog.importStarted`, which opens a
     * run for a load nobody pressed for. A parameter because the stopwatch reads Android's
     * clock, which a unit test of this class does not have.
     */
    private val importStarted: (PerfSection) -> Unit = PerformanceLog::importStarted,
    /**
     * The categories a viewer asks for while a section is still arriving: a load takes its asks from here for as
     * long as it runs. Nobody asks by default, which is every test of this class.
     */
    private val early: EarlyCategories = EarlyCategories.None,
    /**
     * Opens the posters' host's connection as a section of films or shows begins to load: see [PictureHostWarmUp]. Null opens
     * nothing, which is every test of this class that is not about it.
     */
    private val pictureHost: PictureHostWarmUp? = null,
    /**
     * Which categories of a section an unfinished load committed, so the next load of it goes on from there: see
     * [SectionResume]. Keeps nothing by default, which is every test of this class that is not about it.
     */
    private val resume: SectionResume = SectionResume.None,
    /**
     * Where the films and the shows of no listed category are fetched once their section is in: see
     * [XtreamImportEngine.importStrays]. A scope of the process's, because nobody waits for it and the load that asks for
     * it has ended. Null fetches none, which is every test of this class that is not about it.
     */
    private val strays: CoroutineScope? = null,
    /** How long after its section the strays are asked for: [STRAYS_AFTER_MS], and nothing in a test that waits for them. */
    private val straysAfterMs: Long = STRAYS_AFTER_MS,
) : CatalogImporter {

    /** The fetch of each section's strays that is running, so a load of the section again replaces it rather than doubling it. */
    private val strayFetches = ConcurrentHashMap<Pair<String, MediaKind>, Job>()

    override fun import(source: PlaylistSource): Flow<ImportProgress> = channelFlow {
        val sourceId = SourceIds.of(source)
        val stored = sources.get(sourceId)
        val cancelled = { !isActive }
        val onProgress: (ImportProgress) -> Unit = { trySend(it) }

        when (source) {
            is PlaylistSource.M3u -> {
                val panel = source.xtream
                if (panel == null) {
                    importM3uUrl(source, sourceId, stored, onProgress, cancelled)
                } else {
                    // The whole catalogue through the panel, as for an Xtream subscription,
                    // and the playlist once when the panel's API says no.
                    importXtream(panel, sourceId, onProgress, cancelled)
                        ?.let { playlistAfter(it, source, sourceId, stored, onProgress, cancelled) }
                }
            }
            is PlaylistSource.LocalFile -> importLocalFile(source, sourceId, onProgress, cancelled)
            is PlaylistSource.Xtream -> importXtream(source, sourceId, onProgress, cancelled)?.let(onProgress)
            // The whole catalogue: every section the portal serves, one call each.
            is PlaylistSource.Portal -> for (kind in MediaKind.entries) {
                if (cancelled()) break
                importPortal(
                    source = source,
                    sourceId = sourceId,
                    kind = kind,
                    // The first section replaces what was there; the three after it add
                    // to the same generation. A replacing write per kind would prune
                    // the previous one at `finish()`.
                    mode = if (kind == MediaKind.entries.first()) ImportMode.REPLACE else ImportMode.APPEND,
                    onProgress = onProgress,
                    cancelled = cancelled,
                )
            }
        }
        // No awaitClose: the work here is synchronous and finishes, so the flow
        // must complete when it returns. Keeping the channel open would leave every
        // collector waiting forever for a "done" that already happened.
    }.flowOn(dispatchers.io)

    /**
     * One kind, for a section that was just opened for the first time.
     *
     * Only Xtream can honour it. Live, VOD and series are three separate endpoints
     * there, so asking for one is a smaller *download* and not merely a smaller
     * write — which is the whole point of fetching a section when it is opened.
     *
     * Everything else falls through to [import], and that is not a shortcut: an M3U
     * playlist is one file holding all three kinds, and there is no request that asks
     * it for only the films. The caller is told as much by
     * [com.castivio.domain.carriesEveryKind], so the first section opened marks the
     * others as fetched too instead of downloading the same file three times.
     *
     * [ImportMode.APPEND], necessarily. A replacing write prunes every row of another
     * generation at `finish()`, which after a per-kind import is every row of every
     * other kind — the films would delete the channels.
     *
     * An M3U read through its panel — see [PlaylistSource.M3u.xtream] — takes the Xtream
     * path, under its own id, and falls back to its playlist once when the panel's API
     * says no.
     */
    override fun importKind(source: PlaylistSource, kind: MediaKind, fresh: Boolean): Flow<ImportProgress> =
        importKindUnmeasured(source, kind, fresh)
            // Every section import is a load of its own on the panel: one started by a
            // press already has its run, and one that started on its own -- a section
            // opened again after Refresh forgot its marks -- gets one, from zero.
            .onStart {
                importStarted(kind.perfSection)
                // The films' and the shows' posters are asked for on TMDB as soon as their wall draws, and the provider is
                // seconds from beginning its reply: the connection is opened now, while the line is still quiet.
                if (kind == MediaKind.MOVIE || kind == MediaKind.SERIES) pictureHost?.warm()
            }

    private fun importKindUnmeasured(source: PlaylistSource, kind: MediaKind, fresh: Boolean): Flow<ImportProgress> =
        when (source) {
            is PlaylistSource.Xtream -> channelFlow {
                importXtreamKind(
                    account = source,
                    sourceId = SourceIds.of(source),
                    kind = kind,
                    mode = ImportMode.APPEND,
                    onProgress = { trySend(it) },
                    cancelled = { !isActive },
                )?.let { trySend(it) }
            }.flowOn(dispatchers.io)

            is PlaylistSource.M3u -> channelFlow {
                val sourceId = SourceIds.of(source)
                val stored = sources.get(sourceId)
                val onProgress: (ImportProgress) -> Unit = { trySend(it) }
                val cancelled = { !isActive }
                val panel = source.xtream
                if (panel == null) {
                    importM3uSection(source, sourceId, stored, kind, fresh, onProgress, cancelled)
                } else {
                    importXtreamKind(
                        account = panel,
                        sourceId = sourceId,
                        kind = kind,
                        mode = firstReadingMode(stored),
                        onProgress = onProgress,
                        cancelled = cancelled,
                    )?.let { failure ->
                        playlistAfter(failure, source, sourceId, stored, onProgress, cancelled, sections = setOf(kind))
                    }
                }
            }.flowOn(dispatchers.io)

            // A portal answers `itv`, `vod`, `series` and `radio` on separate calls, so
            // a section here is a real request rather than a filter over one download —
            // which is what lets Films be fetched when Films is opened and the rest be
            // left alone. `APPEND` for the reason stated above: a replacing write would
            // prune every row of every other kind at `finish()`.
            is PlaylistSource.Portal -> channelFlow {
                importPortal(
                    source = source,
                    sourceId = SourceIds.of(source),
                    kind = kind,
                    mode = ImportMode.APPEND,
                    onProgress = { trySend(it) },
                    cancelled = { !isActive },
                )
            }.flowOn(dispatchers.io)

            else -> import(source)
        }

    /**
     * Whether a refresh can be skipped entirely.
     *
     * Asks the provider with one small conditional request rather than trusting a
     * timestamp: a playlist that changed an hour ago should be picked up, and one
     * that has not changed in a month should never be downloaded again.
     */
    override suspend fun isUpToDate(source: PlaylistSource): Boolean {
        val stored = sources.get(SourceIds.of(source)) ?: return false
        if (stored.sync.lastImportAtMs == null || stored.sync.itemCount == 0) return false
        val url = when (source) {
            // Read through its panel, a playlist is the Xtream case below.
            is PlaylistSource.M3u -> if (source.xtream != null) return false else source.url
            // Xtream is category-addressable, so "up to date" is not a useful
            // question: nothing was downloaded wholesale to begin with.
            else -> return false
        }
        if (!stored.sync.hasValidators) return false

        return when (
            http.hasChanged(
                RemoteRequest(
                    url = url,
                    etag = stored.sync.etag,
                    lastModified = stored.sync.lastModified,
                    userAgent = stored.userAgent ?: (source as? PlaylistSource.M3u)?.userAgent,
                    noCache = true,
                ),
            )
        ) {
            is RemoteResult.NotModified -> true
            else -> false
        }
    }

    /**
     * One section of a playlist: read from the copy this device keeps of it, or downloaded
     * -- once, and kept for the sections after it -- when there is no copy, or when [fresh]
     * asks for the provider's latest. Either way only [kind]'s rows are written, and only
     * they are replaced.
     */
    private suspend fun importM3uSection(
        source: PlaylistSource.M3u,
        sourceId: String,
        stored: ProviderSource?,
        kind: MediaKind,
        fresh: Boolean,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
    ) {
        val sections = setOf(kind)
        if (!fresh) {
            val kept = copies?.open(sourceId)
            if (kept != null && readCopy(kept, sourceId, stored, sections, onProgress, cancelled)) return
        }
        importM3uUrl(source, sourceId, stored, onProgress, cancelled, sections = sections)
    }

    /**
     * @param after the panel's failure, when this is the playlist read in its place — see
     *   [playlistAfter]. Carried into this import's own failure, so the screen can say
     *   both.
     * @param sections what is written and replaced: the whole catalogue, or the section a
     *   screen asked for -- and then the download is kept for the sections after it.
     */
    private suspend fun importM3uUrl(
        source: PlaylistSource.M3u,
        sourceId: String,
        stored: ProviderSource?,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
        after: FetchDiagnosis? = null,
        sections: Set<MediaKind> = MediaKind.entries.toSet(),
    ) {
        onProgress(ImportProgress.CheckingForChanges)
        // The figures the Xtream path gives the on-device panel, for the same window: one
        // request, what it cost and how much arrived. A playlist panel that stayed on the
        // previous subscription's numbers was showing figures nobody had measured. Nothing
        // here changes what is requested.
        CallMetrics.reset()
        PerformanceLog.importConcurrency(1)
        PerformanceLog.phase(PerfPhase.IMPORT)
        PerformanceLog.requestStarted(PLAYLIST_ACTION)

        val writer = WatchedWriter(writerFactory())
        // A section's download is kept for the sections after it. And it asks whether the
        // playlist changed only when there is a copy to read if it did not: "not modified"
        // with nothing kept would leave the section nothing to read from.
        val oneSection = sections.size < MediaKind.entries.size
        var kept = if (oneSection) copies?.open(sourceId) else null
        val copy = if (oneSection) copies?.begin(sourceId) else null
        val conditional = !oneSection || kept != null
        val request = RemoteRequest(
            url = source.url,
            etag = stored?.sync?.etag?.takeIf { conditional },
            lastModified = stored?.sync?.lastModified?.takeIf { conditional },
            userAgent = source.userAgent ?: stored?.userAgent,
        )
        val startedAt = clock()
        var answer: Received? = null
        // How far a failure had got, for the screen that reports it: entries read off the
        // stream, and rows the engine had committed when it last reported.
        var read = 0
        var saved = 0

        val result: RemoteResult<ImportSummary> = try {
            http.streamCounting(request) { reader, received ->
                answer = received
                runImport(
                    writer = writer,
                    sourceId = sourceId,
                    reader = copy?.tee(reader) ?: reader,
                    onProgress = { progress ->
                        if (progress is ImportProgress.Importing) {
                            saved = progress.itemsImported
                            // The playlist engine reports after each committed batch, so
                            // its first report is its first commit.
                            PerformanceLog.phase(PerfPhase.FIRST_COMMIT)
                            PerformanceLog.importProgress(progress.groupsReady, progress.itemsImported)
                            onProgress(progress.copy(bytes = received.bytes))
                        } else {
                            if (progress is ImportProgress.Done) PerformanceLog.phase(PerfPhase.FINISHED)
                            onProgress(progress)
                        }
                    },
                    cancelled = cancelled,
                    onEntryRead = {
                        read++
                        // Told to the development strip every so often, not for every line of a playlist.
                        if (read % RECORDS_READ_EVERY == 0) PerformanceLog.recordsRead(read)
                    },
                    sections = sections,
                )
            }
        } catch (e: CancellationException) {
            copy?.drop()
            kept?.close()
            throw e
        } catch (e: Exception) {
            // Not the network: what arrived could not be turned into rows -- the parser or
            // the writer threw. It used to escape this flow and take the screen's scope
            // with it; it is now a failure the user can read and retry, the way the Xtream
            // path has always treated the same thing.
            RemoteResult.Failure(
                error = AppError.UNKNOWN,
                statusCode = answer?.statusCode,
                cause = e,
                contentType = answer?.contentType,
                stage = RemoteResult.Stage.BODY,
            )
        }

        try {
            when (result) {
                is RemoteResult.NotModified -> {
                    // Nothing downloaded, nothing parsed, nothing written.
                    writer.abort(null)
                    copy?.drop()
                    val unchanged = kept
                    kept = null
                    if (unchanged == null) {
                        onProgress(ImportProgress.UpToDate)
                    } else if (!readCopy(unchanged, sourceId, stored, sections, onProgress, cancelled, ownWindow = false)) {
                        // The provider says the copy is the playlist, and the copy could not
                        // be read: it is gone now, and the next press downloads it whole.
                        onProgress(
                            ImportProgress.Failed(
                                AppError.UNKNOWN,
                                FetchDiagnosis(stage = FetchStage.READ, route = FetchRoute.M3U, after = after),
                            ),
                        )
                    }
                }

                is RemoteResult.Failure -> {
                    copy?.drop()
                    PerformanceLog.requestFailed(
                        PLAYLIST_ACTION,
                        result.statusCode?.let { "HTTP $it" } ?: result.cause?.javaClass?.simpleName ?: result.error.name,
                    )
                    writer.abort(result.cause)
                    onProgress(
                        ImportProgress.Failed(
                            error = result.error,
                            diagnosis = M3uImportReport.diagnosisOf(
                                failure = result,
                                savingFailed = writer.threw,
                                receivedBytes = answer?.bytes,
                                itemsRead = read,
                                itemsSaved = saved,
                                after = after,
                            ),
                        ),
                    )
                }

                is RemoteResult.Success -> {
                    val summary = result.value
                    // Kept only when read to its end: a cancelled download is not the playlist.
                    if (summary.cancelled) copy?.drop() else if (copy?.keep() == true) log("M3U kept for the next sections")
                    // The hash is only meaningful for a stream read to the end.
                    val hash = if (summary.cancelled) stored?.sync?.contentHash else result.contentHash
                    record(sourceId, summary, result.etag, result.lastModified, hash)
                    PerformanceLog.recordsRead(read)
                    PerformanceLog.phase(PerfPhase.RECORDED)
                }
            }
        } finally {
            kept?.close()
            // One line saying how it ended -- see `M3uImportReport` for what it may and
            // may not contain -- then the window's tally, both under the tag the Xtream
            // summary already uses, so one `adb logcat -s CastivioNet` shows either.
            log(M3uImportReport.line(result, M3uImportReport.schemeOf(source.url), clock() - startedAt, answer?.bytes))
            CallMetrics.report("import m3u").forEach(log)
            PerformanceLog.network(
                requests = CallMetrics.totalCalls().toInt(),
                serverMs = CallMetrics.callTimeMs(),
                cacheHits = CallMetrics.cacheHits().toInt(),
                waitMs = CallMetrics.waitTimeMs(),
            )
        }
    }

    /**
     * A section read from the copy this device kept of the playlist: the parse a download
     * gets, and no request.
     *
     * The download's validators and hash are recorded again as they were -- nothing was
     * downloaded, so nothing about the download changed -- and the playlist stays a
     * playlist: its hash is what says so, see `asPlaylistSource`.
     *
     * @param ownWindow whether this read is the run's measurement on its own. False after a
     *   provider's "not modified": the request is the run's, and its figures stay in it.
     * @return false when the copy could not be read, after discarding it: the caller
     *   downloads in its place. True otherwise, a database that would not keep the rows
     *   included -- that failure is reported here, like any import's, because the copy was
     *   not the problem and downloading would meet the same database.
     */
    private suspend fun readCopy(
        kept: Reader,
        sourceId: String,
        stored: ProviderSource?,
        sections: Set<MediaKind>,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
        ownWindow: Boolean = true,
    ): Boolean {
        if (ownWindow) {
            // The window a download opens, so the run is measured as a run of its own: no
            // calls, and whatever the section before it counted is not this one's.
            CallMetrics.reset()
            PerformanceLog.importConcurrency(1)
            PerformanceLog.phase(PerfPhase.IMPORT)
        }
        // Said at once, as a download says it is asking: a section with few rows in a long
        // playlist commits its first batch near the end, and its card would wait until then.
        onProgress(ImportProgress.Importing(itemsImported = 0, groupsReady = 0, kind = sections.first()))
        val writer = WatchedWriter(writerFactory())
        val startedAt = clock()
        var read = 0
        var saved = 0
        return try {
            val summary = kept.use { reader ->
                runImport(
                    writer = writer,
                    sourceId = sourceId,
                    reader = reader,
                    onProgress = { progress ->
                        if (progress is ImportProgress.Importing) {
                            saved = progress.itemsImported
                            PerformanceLog.phase(PerfPhase.FIRST_COMMIT)
                            PerformanceLog.importProgress(progress.groupsReady, progress.itemsImported)
                        } else if (progress is ImportProgress.Done) {
                            PerformanceLog.phase(PerfPhase.FINISHED)
                        }
                        onProgress(progress)
                    },
                    cancelled = cancelled,
                    onEntryRead = {
                        read++
                        // Told to the development strip every so often, not for every line of a playlist.
                        if (read % RECORDS_READ_EVERY == 0) PerformanceLog.recordsRead(read)
                    },
                    sections = sections,
                )
            }
            record(sourceId, summary, stored?.sync?.etag, stored?.sync?.lastModified, stored?.sync?.contentHash)
            PerformanceLog.recordsRead(read)
            PerformanceLog.phase(PerfPhase.RECORDED)
            log("M3U ${sections.joinToString()} read from the kept copy: ${summary.items} rows in ${clock() - startedAt} ms")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (writer.threw) {
                log("M3U ${sections.joinToString()} from the kept copy could not be saved: ${FetchDiagnosis.nameOf(e)}")
                onProgress(
                    ImportProgress.Failed(
                        AppError.UNKNOWN,
                        FetchDiagnosis(
                            stage = FetchStage.SAVE,
                            exception = FetchDiagnosis.nameOf(e),
                            itemsRead = read,
                            itemsSaved = saved,
                            route = FetchRoute.M3U,
                        ),
                    ),
                )
                true
            } else {
                copies?.discard(sourceId)
                log("M3U kept copy unreadable (${FetchDiagnosis.nameOf(e)}): downloading instead")
                false
            }
        } finally {
            if (ownWindow) {
                PerformanceLog.network(
                    requests = CallMetrics.totalCalls().toInt(),
                    serverMs = CallMetrics.callTimeMs(),
                    cacheHits = CallMetrics.cacheHits().toInt(),
                    waitMs = CallMetrics.waitTimeMs(),
                )
            }
        }
    }

    private suspend fun importLocalFile(
        source: PlaylistSource.LocalFile,
        sourceId: String,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
    ) {
        val writer = writerFactory()
        val opened = localFiles.open(source.uri)
        if (opened == null) {
            writer.abort(null)
            // A file the user picked and later moved or deleted: not a network
            // problem, and worth saying so.
            onProgress(ImportProgress.Failed(AppError.NOT_FOUND))
            return
        }
        try {
            val summary = opened.reader.use { reader ->
                runImport(writer, sourceId, reader, onProgress, cancelled)
            }
            record(sourceId, summary, etag = null, lastModified = null, contentHash = opened.fingerprint())
        } catch (e: Exception) {
            writer.abort(e)
            onProgress(ImportProgress.Failed(AppError.MALFORMED_PLAYLIST))
        }
    }

    /**
     * A portal's channels, written as they arrive.
     *
     * One kind, and that is the honest shape of it: a Stalker `itv` list is television,
     * and the film and series calls are answered by so few installations, and so
     * differently, that importing a guess would fill a library with rows that fail when
     * pressed. `carriesEveryKind` reports that, so a section that a portal has nothing
     * for says it has nothing rather than spinning.
     */
    private fun importPortal(
        source: PlaylistSource.Portal,
        sourceId: String,
        kind: MediaKind,
        mode: ImportMode,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
    ) {
        val api = portalApiFactory?.invoke(source)
        if (api == null) {
            onProgress(ImportProgress.Failed(AppError.NOT_CONFIGURED))
            return
        }
        val writer = writerFactory()
        // The same window the other two paths open, so a portal's load is measured in the
        // same terms instead of showing whatever the previous section's import left behind.
        // One page at a time, which is what the engine does.
        CallMetrics.reset()
        PerformanceLog.importConcurrency(1)
        PerformanceLog.phase(PerfPhase.IMPORT)
        val startedAt = clock()
        try {
            var report: PortalReport? = null
            val written = StalkerImportEngine().importKind(
                sourceId = sourceId,
                kind = kind,
                api = api,
                writer = writer,
                mode = mode,
                onProgress = onProgress,
                isCancelled = cancelled,
                onReport = { report = it },
            )
            if (cancelled()) {
                writer.abort(null)
                return
            }
            // Counts only, so a library short of what the portal states shows in the log: the
            // figures the import had no way to give before.
            report?.let { log("import portal $kind: $it") }
            writer.finish(
                ImportSummary(
                    sourceId = sourceId,
                    items = written,
                    groups = 0,
                    skipped = report?.unplayable ?: 0,
                    byKind = mapOf(kind to written),
                    durationMs = clock() - startedAt,
                ),
            )
            PerformanceLog.phase(PerfPhase.FINISHED)
            onProgress(ImportProgress.Done(written, clock() - startedAt))
        } catch (e: Exception) {
            writer.abort(e)
            onProgress(ImportProgress.Failed(AppError.UNKNOWN))
        } finally {
            CallMetrics.report("import portal $kind").forEach(log)
            PerformanceLog.network(
                requests = CallMetrics.totalCalls().toInt(),
                serverMs = CallMetrics.callTimeMs(),
                cacheHits = CallMetrics.cacheHits().toInt(),
                waitMs = CallMetrics.waitTimeMs(),
            )
        }
    }

    /**
     * The whole catalogue from a panel's API, written under [sourceId].
     *
     * @return null when it arrived or was cancelled; otherwise the failure, with its
     *   diagnosis, for the caller to report — or, for a playlist read through its panel,
     *   to fall back from.
     */
    private suspend fun importXtream(
        account: PlaylistSource.Xtream,
        sourceId: String,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
    ): ImportProgress.Failed? {
        val writer = WatchedWriter(writerFactory(), tellsRead = true)
        CallMetrics.reset()
        val startedAt = clock()
        var saved = 0
        return try {
            val summary = XtreamImportEngine(writer, clock = clock).importCatalogue(
                sourceId = sourceId,
                api = xtreamApiFactory(account),
                kinds = XtreamImportEngine.DEFAULT_KINDS,
                onProgress = { progress ->
                    if (progress is ImportProgress.Importing) saved = progress.itemsImported
                    onProgress(progress)
                },
                isCancelled = cancelled,
            )
            // No validators to store: an Xtream catalogue is assembled from many
            // responses, so freshness is the import timestamp and nothing else.
            record(sourceId, summary, etag = null, lastModified = null, contentHash = null)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            xtreamFailure(e, writer, saved, clock() - startedAt)
        }
    }

    /**
     * One section from a panel's API, written under [sourceId].
     *
     * The Xtream subscription's own path, and the one a playlist read through its panel
     * takes too: under the playlist's id, so its rows, favourites and history stay with
     * the subscription the user added.
     *
     * @return null when the section arrived or was cancelled; otherwise the failure, with
     *   its diagnosis, for the caller to report or to fall back from.
     */
    /**
     * The films, or the shows, that the panel files under no category it lists, fetched after their section is in and
     * written beside it (owner, 2026-12-03: "هناك منافسة بين التطبيقات" -- a library short of the subscription's count reads
     * as the app's fault). By itself: the section is on the screen and the next can load. One fetch per section at a time.
     */
    private fun fetchStrays(account: PlaylistSource.Xtream, sourceId: String, kind: MediaKind) {
        val scope = strays ?: return
        val key = sourceId to kind
        strayFetches.remove(key)?.cancel()
        val job = scope.launch(dispatchers.io) {
            // Not on the heels of the walk, nor of the next section's load that follows it: a panel that blocks a network
            // for asking too much at once is asked the most right then. See [FILM_CONCURRENCY].
            delay(straysAfterMs)
            val writer = writerFactory()
            // Nobody is waiting for these rows: the screens keep the processor, and are told once, at the end.
            writer.yieldToScreens()
            val startedAt = clock()
            try {
                val written = XtreamImportEngine(writer, clock = clock)
                    .importStrays(sourceId, xtreamApiFactory(account), kind, isCancelled = { !isActive })
                log("import $kind: $written rows under no listed category, added in ${clock() - startedAt} ms")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The section stays as the walk made it, which is all of what its categories list.
                log("import $kind: the rows under no listed category could not be fetched (${e.javaClass.simpleName})")
            }
        }
        strayFetches[key] = job
        job.invokeOnCompletion { strayFetches.remove(key, job) }
    }

    private suspend fun importXtreamKind(
        account: PlaylistSource.Xtream,
        sourceId: String,
        kind: MediaKind,
        mode: ImportMode,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
    ): ImportProgress.Failed? {
        val writer = WatchedWriter(writerFactory(), tellsRead = true)
        // **A refresh, or a first load.** The rows of this section are here already when the viewer pressed it again -- or
        // pressed Refresh, or came back to a section whose mark was forgotten -- and they have something on the screen and
        // want the load to end. Its one reply is then taken to a file before it is read, so that it is over in the time the
        // connection takes and not in the time the writer takes, and the screens are told rarely instead of every second.
        // A first load is neither: its viewer is waiting for the first category, and the rows arrive as they are read. The
        // radio has no reply of its own to take.
        // A read that fails is a first load: the import it was before.
        val refresh = kind != MediaKind.RADIO && runCatching { writer.holdsRows(sourceId, kind) }.getOrDefault(false)
        if (refresh) writer.tellRarely()
        // Phase B instrumentation, and the only reason these two lines exist: how many
        // requests one section costs is a property of the *user's* provider, so it cannot
        // be learned from this repository or from a fixture -- only from a real
        // subscription on a real device. The window is this import; the tally is printed
        // at the end of it.
        //
        // Nothing here changes what is requested, in what order, or with what headers.
        // See `CallMetrics`.
        CallMetrics.reset()
        // The limit actually in force, read from the engine rather than restated, so the
        // panel cannot claim a concurrency the import is not using.
        PerformanceLog.importConcurrency(XtreamImportEngine.DEFAULT_CONCURRENCY)
        PerformanceLog.phase(PerfPhase.IMPORT)
        // The categories a viewer asks for while this section arrives: served beside the one reply, or by moving the
        // category to the front of the walk -- the radio's own few categories included. The channel is closed when this
        // load ends.
        val asks = early.open(kind)
        // Development builds only: how much of the import's wall time the processor spent on it, in all, and what
        // the runtime's collector did meanwhile. Read here and in the `finally` below, twice and never in between.
        val probing = DevDiagnostics.enabled
        val cpuStartedMs = if (probing) Process.getElapsedCpuTime() else 0L
        val gcBefore = if (probing) GcCounters.read() else null
        // And who spent it: every thread's processor time by name, now and in the `finally` below.
        val threadsBefore = if (probing) ThreadCpu.read() else null
        // And what the threads of Room's pool were doing, looked at a few times a second, and what the load asked of the storage.
        val sampler = if (probing) RoomThreadSampler().also { it.start() } else null
        // And the main thread's frames meanwhile: whether a load, one that runs by itself above all, makes the screens stutter.
        val frames = if (probing) FrameWatch.start() else null
        val ioBefore = if (probing) ProcStats.ioOfThisProcess() else null
        // The reader's own CPU time, from its thread's clock; nothing in the import reads it.
        val readerCpuClock: () -> Long = if (probing) {
            { Debug.threadCpuTimeNanos() }
        } else {
            { 0L }
        }
        val startedAt = clock()
        var saved = 0
        val passes = ArrayList<XtreamImportEngine.PassReport>(2)
        // Whether the one reply's rows are part of the catalogue: they are not when it was
        // refused or broke, and the walk after it wrote every row again.
        var replyUsed = false
        // What an earlier load of this section committed before it was cut off, gone on from rather than fetched again.
        // Only for an appending write: a replacing one prunes the rows of the load before it. See [SectionResume].
        val alreadyDone = if (mode == ImportMode.APPEND) resume.done(sourceId, kind, clock()) else emptySet()
        if (alreadyDone.isNotEmpty()) log("import $kind: going on from ${alreadyDone.size} categories already in")
        // **A refresh is quiet** (owner, 2026-12-03): the section is here, and a refresh is for what the provider added or
        // took out since, so it is one request -- the section's one reply -- and not the walk of a first load, hundreds of
        // requests a panel can answer by refusing the network. Its rows replace this section's and only this section's, so
        // what the provider took out goes, at the end and only when every row came in; until then the rows stay as they
        // were. A first load cut off is not a refresh: it goes on with its walk from the categories it has.
        val quiet = refresh && alreadyDone.isEmpty()
        val writeMode = if (quiet) ImportMode.REPLACE else mode
        return try {
            // The walk's pace, when there is a walk: for films and shows, the panel's refusal of their one reply.
            val concurrency = if (kind in WALKED_BY_CATEGORY) FILM_CONCURRENCY else XtreamImportEngine.DEFAULT_CONCURRENCY
            val summary = XtreamImportEngine(writer, clock = clock, concurrency = concurrency, cpuClock = readerCpuClock).importCatalogue(
                sourceId = sourceId,
                api = xtreamApiFactory(account),
                kinds = setOf(kind),
                // The channels, the films and the shows in one reply where the panel serves that --
                // and a playlist read through its panel comes through here too, so it gets the
                // same. Films above all: asked category by category, a film whose category the
                // panel does not list is never asked for, and the library came up short of what
                // the subscription holds. The shows are the longest walk of the three, a request
                // per category. The radio is its own few categories, asked for one by one rather
                // than inside the whole live list. The engine falls back to the walk by itself;
                // see `wholeSection`.
                //
                // **Films and shows too, a first load as much as a refresh** (owner, 2026-12-05). Walked category by
                // category from 2026-12-03, a first load asked a panel for hundreds of replies in a few minutes, and from
                // then on panels cut the owner's network off -- the wifi's, then the 4G's, in the middle of the shows -- as
                // they never had while each section was one request. The viewer's category does not wait for the reply: it
                // is asked for beside it ([earlyAsks]), so what is opened comes in seconds and the rest in the background.
                // The walk is what is left for a panel that refuses the one reply, or for the categories it left empty.
                wholeSection = if (kind == MediaKind.RADIO) emptySet() else setOf(kind),
                downloadFirst = if (refresh) setOf(kind) else emptySet(),
                onStreams = { report ->
                    replyUsed = report.strategy == XtreamImportEngine.StreamStrategy.WHOLE_SECTION
                    PerformanceLog.note(NOTE_STREAMS, report.toString())
                    log("import $kind: $report")
                },
                onPhase = { phase -> PerformanceLog.phase(phase.perf) },
                onPass = { pass ->
                    passes += pass
                    PerformanceLog.pass(pass.times())
                    log("import $kind: ${pass.times()}")
                },
                onProgress = { progress ->
                    // The importer's own running totals, forwarded to the panel as they
                    // arrive. Counting them a second time here is how the progress line
                    // and the panel end up disagreeing.
                    //
                    // The byte count is added *here* rather than in the engine, and that
                    // is the layering rather than a convenience: the engine is pure Kotlin
                    // and takes plain `Reader`s, so it has no idea how much came down the
                    // socket. This class is the one place that sees both the parser's
                    // progress and the HTTP counters, so it is where the two meet.
                    if (progress is ImportProgress.Importing) {
                        saved = progress.itemsImported
                        PerformanceLog.importProgress(progress.groupsReady, progress.itemsImported)
                        onProgress(progress.copy(bytes = CallMetrics.totalBytes()))
                    } else {
                        onProgress(progress)
                    }
                },
                isCancelled = cancelled,
                mode = writeMode,
                earlyAsks = asks,
                resume = alreadyDone,
                // A refresh keeps no list: cut off, it is asked again whole, which is its one request.
                onCommitted = { ids -> if (!quiet) resume.add(sourceId, kind, ids, clock()) },
            )
            // Every category in, and not stopped: the next load of this section starts afresh. A load that was stopped, or
            // that lost categories, keeps its list, so the next one asks only for what is missing.
            if (!cancelled() && summary.failedCategories == 0) resume.clear(sourceId, kind)
            val counts = countsOf(passes.filter { replyUsed || !it.oneReply }, summary)
            PerformanceLog.recordCounts(counts)
            log("import $kind: $counts")
            // A library short of what the panel carries is said, with how much of it is missing
            // that the second asking could not recover: the figure that was nowhere before.
            if (summary.failedCategories > 0) {
                log("import $kind: ${summary.failedCategories} categories could not be loaded, their rows are missing")
            }
            // No validators for Xtream, and none to preserve: `record` reads the stored
            // row and writes back what this pass learned.
            record(sourceId, summary, etag = null, lastModified = null, contentHash = null)
            PerformanceLog.phase(PerfPhase.RECORDED)
            // The walk asked only for the categories the panel lists: the rows it files under none come after, by themselves, a
            // minute later -- see [STRAYS_AFTER_MS].
            // A refresh read from the one reply has them: the reply carries every row, filed or not.
            if (kind in WALKED_BY_CATEGORY && !cancelled() && !replyUsed) fetchStrays(account, sourceId, kind)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            xtreamFailure(e, writer, saved, clock() - startedAt)
        } finally {
            // The viewer's asks end with the load: one made after this finds no channel and is dropped.
            early.close(kind, asks)
            if (probing) {
                sampler?.stop()?.let { PerformanceLog.note(NOTE_ROOM_THREADS, it) }
                frames?.stop()?.let { line ->
                    PerformanceLog.note(NOTE_FRAMES, line)
                }
                val ioAfter = ProcStats.ioOfThisProcess()
                if (ioBefore != null && ioAfter != null) {
                    PerformanceLog.note(NOTE_PROCESS_IO, ProcParsers.describe(ioBefore, ioAfter))
                }
                // The threads first and the process after, so the process's total is never the smaller of the two.
                val threadsAfter = ThreadCpu.read()
                val processCpuMs = Process.getElapsedCpuTime() - cpuStartedMs
                if (threadsBefore != null && threadsAfter != null) {
                    ThreadCpu.report(threadsBefore, threadsAfter, ThreadCpu.tickMs(), processCpuMs)
                        ?.let { PerformanceLog.note(NOTE_THREAD_CPU, it) }
                }
                val gcAfter = GcCounters.read()
                val gcText = if (gcBefore != null && gcAfter != null) {
                    " · gc ${gcAfter.runs - gcBefore.runs} runs, blocking ${secondsText(gcAfter.blockingMs - gcBefore.blockingMs)}" +
                        ", in all ${secondsText(gcAfter.totalMs - gcBefore.totalMs)}"
                } else {
                    ""
                }
                PerformanceLog.note(
                    NOTE_PROCESS_CPU,
                    "process cpu ${secondsText(processCpuMs)} over ${secondsText(clock() - startedAt)}" +
                        " wall (${Runtime.getRuntime().availableProcessors()} cores)$gcText",
                )
            }
            // `finally`, so a cancelled or failed section still reports what it managed
            // to ask for -- which is the interesting case for a user whose first open
            // times out. Through [log], which is `Log.i` under the same tag on a device.
            CallMetrics.report("import $kind").forEach(log)
            // And the same figures to the on-device panel. Published from here rather
            // than read from a screen because this is what owns the window: the counters
            // were reset above, and this is where they stop being about this section.
            PerformanceLog.network(
                requests = CallMetrics.totalCalls().toInt(),
                serverMs = CallMetrics.callTimeMs(),
                cacheHits = CallMetrics.cacheHits().toInt(),
                waitMs = CallMetrics.waitTimeMs(),
                calls = CallMetrics.snapshot().map { tally ->
                    CallTimes(
                        action = tally.action,
                        count = tally.count.toInt(),
                        failed = tally.failed.toInt(),
                        totalMs = tally.totalMs.toLong(),
                        waitMs = tally.waitMs.toLong(),
                        bytes = tally.byteCount,
                        wire = tally.wireFigures(),
                    )
                },
            )
        }
    }

    /**
     * The import's records, stage by stage: parsed out of the replies, filed under a
     * category, left as orphans, and written -- from the engine's own counts.
     *
     * [passes] are the ones whose rows make the catalogue: the reply and the walk of its
     * gaps, or the walk alone when the reply was refused or broke. A reply that broke had
     * handed rows over that the walk then wrote again, and counting both passes would count
     * those rows twice.
     */
    private fun countsOf(passes: List<XtreamImportEngine.PassReport>, summary: ImportSummary): RecordCounts {
        val orphanIds = LinkedHashMap<String, Int>()
        for (pass in passes) {
            for ((id, count) in pass.orphanCategories) orphanIds[id] = (orphanIds[id] ?: 0) + count
        }
        val categories = LinkedHashMap<String, Int>()
        // The first pass covers every category; a later one is the gaps, already counted.
        passes.firstOrNull()?.categories?.forEach { (kind, count) -> categories[kind.name] = count }
        return RecordCounts(
            parsed = passes.sumOf { it.parsed },
            filed = passes.sumOf { it.filed },
            orphans = passes.sumOf { it.orphans },
            elsewhere = passes.sumOf { it.elsewhere },
            written = summary.byKind.entries.associate { it.key.name to it.value },
            categories = categories,
            orphanCategories = orphanIds.entries.sortedByDescending { it.value }.map { it.key to it.value },
        )
    }

    /**
     * A panel's failure as the screen and the log are told it: the error, and the figures
     * — see [XtreamImportReport] for what they may and may not contain.
     */
    private fun xtreamFailure(e: Exception, writer: WatchedWriter, saved: Int, tookMs: Long): ImportProgress.Failed {
        val error = e.toAppError()
        val diagnosis = XtreamImportReport.diagnosisOf(
            error = e,
            savingFailed = writer.threw,
            receivedBytes = CallMetrics.totalBytes().takeIf { CallMetrics.totalCalls() > 0 },
            itemsRead = writer.written,
            itemsSaved = saved,
        )
        log(XtreamImportReport.line(error, diagnosis, tookMs))
        return ImportProgress.Failed(error, diagnosis)
    }

    /**
     * After a playlist's panel said no: the playlist itself, once — or the failure as it is.
     *
     * Once, because the panel already had its try and this is the other one: no loop, and
     * a press of Retry is a new attempt from the panel. Not at all when the network is the
     * reason or the database is — see [panelFailureAllowsPlaylist], which the refresh obeys
     * too. The playlist's own failure, if it has one, carries the panel's beside it, so the
     * screen can say what both said.
     *
     * And only while the panel has delivered nothing. The playlist arrives whole and keys
     * its channels by stream URL, so reading it after the panel has delivered a section
     * would replace that section's rows — and leave the favourites and history made on
     * them pointing at channels that are gone — to make up for another section the panel
     * refused. A panel that answered once has said what it serves; its refusal of the next
     * section is reported as it is.
     */
    private suspend fun playlistAfter(
        failure: ImportProgress.Failed,
        source: PlaylistSource.M3u,
        sourceId: String,
        stored: ProviderSource?,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
        sections: Set<MediaKind> = MediaKind.entries.toSet(),
    ) {
        val panelDelivered = stored?.sync?.lastImportAtMs != null
        if (panelDelivered || !panelFailureAllowsPlaylist(failure.error, failure.diagnosis?.stage)) {
            onProgress(failure)
            return
        }
        log("M3U fallback after Xtream failed error=${failure.error.name}: reading the playlist once")
        importM3uUrl(source, sourceId, stored, onProgress, cancelled, after = failure.diagnosis, sections = sections)
    }

    /**
     * How the first section a playlist reads through its panel is written: replacing.
     *
     * A subscription whose playlist was read to the end is never read through its panel
     * — see `asPlaylistSource` — but one whose playlist import was cut short can be, and
     * the rows that import left are keyed differently from the API's: the same channel
     * twice on screen. A replacing write prunes every row of an older generation when it
     * commits, which is exactly those. From the second section on, nothing is left over
     * and the write appends, for the reason [importKind] gives.
     *
     * The first is the one with no import recorded yet: the Xtream path records one when a
     * section arrives, and a playlist import that was cut short records nothing.
     */
    private fun firstReadingMode(stored: ProviderSource?): ImportMode =
        if (stored?.sync?.lastImportAtMs == null) ImportMode.REPLACE else ImportMode.APPEND

    /**
     * @param onEntryRead told of every entry line as it passes on its way to the parser, so
     *   a failure can say how much of the playlist had been read. Counted out here rather
     *   than in the parser, which is left exactly as it is; null costs nothing per line.
     * @param sections the kinds written and replaced -- see [CatalogImportEngine.importM3u].
     */
    private fun runImport(
        writer: CatalogWriter,
        sourceId: String,
        reader: Reader,
        onProgress: (ImportProgress) -> Unit,
        cancelled: () -> Boolean,
        onEntryRead: (() -> Unit)? = null,
        sections: Set<MediaKind> = MediaKind.entries.toSet(),
    ): ImportSummary = CatalogImportEngine(writer, clock = clock).importM3u(
        sourceId = sourceId,
        // Line by line: the whole point is that the playlist is never a String.
        lines = reader.buffered().lineSequence().let { lines ->
            if (onEntryRead == null) lines else lines.onEach { if (it.startsWith(M3U_ENTRY)) onEntryRead() }
        },
        onProgress = onProgress,
        isCancelled = cancelled,
        sections = sections,
    )

    private suspend fun record(
        sourceId: String,
        summary: ImportSummary,
        etag: String?,
        lastModified: String?,
        contentHash: String?,
    ) {
        // A cancelled import leaves a partial catalogue, so it must not be recorded
        // as a complete one — the next launch has to finish the job.
        if (summary.cancelled) return
        sources.recordCatalogueImport(
            sourceId,
            SyncState(
                etag = etag,
                lastModified = lastModified,
                contentHash = contentHash,
                lastImportAtMs = clock(),
                itemCount = summary.items,
            ),
        )
    }

    private fun Exception.toAppError(): AppError = when (this) {
        // A status the panel answered with says what it meant. It is an IOException too,
        // so without this line a 403 read as "no network" -- the one reading that rules
        // out trying the playlist, and the sentence that sends a user to check their Wi-Fi.
        is HttpStatusException -> error
        is java.net.SocketTimeoutException -> AppError.TIMEOUT
        is java.net.UnknownHostException -> AppError.NETWORK_UNAVAILABLE
        is com.castivio.data.parsing.JsonFormatException -> AppError.MALFORMED_PLAYLIST
        is java.io.IOException -> AppError.NETWORK_UNAVAILABLE
        else -> AppError.UNKNOWN
    }
}

/**
 * The line an M3U entry starts with, as the parser reads it — counted on the way past,
 * never parsed here.
 */
/**
 * How many film or show categories are asked for at once: four (owner, 2026-12-04). Six brought the shows in 64 s and the
 * films in 78 s on 4G. Eight was tried, and two panels then stopped taking connections from the owner's network until it
 * changed address -- after dozens of loads in a short time, which a viewer does not do, but a first install loads every
 * section in a row and nobody knows where a panel's limit is. Six then blocked a panel too, on a first load that walked the
 * films and the shows one after the other (2026-12-04): four, and no section loads before the viewer opens it, so the
 * time spent on Home and in a section is the pause between two walks.
 */
internal const val FILM_CONCURRENCY = 4

/** How long after a section is in its rows of no listed category are asked for: a minute, the owner's choice (2026-12-03). */
internal const val STRAYS_AFTER_MS = 60_000L

/**
 * The sections that, when they are walked -- their one reply refused or broken -- are walked [FILM_CONCURRENCY] at once, and
 * whose rows of no listed category are then asked for after the walk ([fetchStrays]). Asked in one reply first like the others.
 */
private val WALKED_BY_CATEGORY = setOf(MediaKind.MOVIE, MediaKind.SERIES)

private const val M3U_ENTRY = "#EXTINF:"

/** Which way a section's streams came, as the engine reported it. */
private const val NOTE_STREAMS = "streams"

/** How many entries of a playlist pass between two tellings of the count read. */
private const val RECORDS_READ_EVERY = 1_000

/** A playlist download's name in the request counters, where a panel's is its action. */
private const val PLAYLIST_ACTION = "playlist"

/**
 * The engine's moments, as the panel names them. The engine is in a module that may not
 * see the platform's stopwatch, so it reports its own and they are translated here.
 */
private val XtreamImportEngine.Phase.perf: PerfPhase
    get() = when (this) {
        XtreamImportEngine.Phase.CATEGORIES -> PerfPhase.CATEGORIES
        XtreamImportEngine.Phase.GROUPS -> PerfPhase.GROUPS
        XtreamImportEngine.Phase.FIRST_COMMIT -> PerfPhase.FIRST_COMMIT
        XtreamImportEngine.Phase.STREAMS -> PerfPhase.STREAMS
        XtreamImportEngine.Phase.FINISHED -> PerfPhase.FINISHED
    }

/** The section a kind's import is filed under on the panel, as the screens file it. */
private val MediaKind.perfSection: PerfSection
    get() = when (this) {
        MediaKind.LIVE -> PerfSection.CHANNELS
        MediaKind.MOVIE -> PerfSection.MOVIES
        MediaKind.SERIES -> PerfSection.SERIES
        MediaKind.RADIO -> PerfSection.RADIO
    }

/** A pass as the panel reads it: the engine's nanoseconds, in milliseconds. */
private fun XtreamImportEngine.PassReport.times(): PassTimes = PassTimes(
    kind = kind.name,
    oneReply = oneReply,
    parallelReaders = parallelReaders,
    requests = requests,
    windowMs = windowNanos.ms(),
    readerMs = readerNanos.ms(),
    askMs = askNanos.ms(),
    readMs = readNanos.ms(),
    handOverMs = handOverNanos.ms(),
    writeMs = writeNanos.ms(),
    commitMs = commitNanos.ms(),
    idleMs = idleNanos.ms(),
    readerCpuMs = readerCpuNanos.ms(),
    // -1 stays -1: a moment that did not come is not a moment at no time.
    replyReadyMs = replyReadyNanos.msOrNone(),
    firstHandedMs = firstHandedNanos.msOrNone(),
    firstWrittenMs = firstWrittenNanos.msOrNone(),
)

private fun Long.ms(): Long = this / 1_000_000

private fun Long.msOrNone(): Long = if (this < 0) -1 else this / 1_000_000

/** Milliseconds as seconds to a hundredth, with a point whatever the device's language. */
private fun secondsText(ms: Long): String {
    val hundredths = ms / 10
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')} s"
}

/**
 * The runtime's collection counters: how many runs, how long they blocked the application, and how long they took in
 * all. Null where the platform does not keep them (before API 23) or will not say. Read only by a measuring build.
 */
private class GcCounters(val runs: Long, val blockingMs: Long, val totalMs: Long) {
    companion object {
        fun read(): GcCounters? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
            return runCatching {
                GcCounters(
                    runs = Debug.getRuntimeStat("art.gc.gc-count").toLong(),
                    blockingMs = Debug.getRuntimeStat("art.gc.blocking-gc-time").toLong(),
                    totalMs = Debug.getRuntimeStat("art.gc.gc-time").toLong(),
                )
            }.getOrNull()
        }
    }
}

/** The process's CPU time and the collector's work over the import, read by the load strip under the same name. */
private const val NOTE_PROCESS_CPU = "process cpu"

/** Each thread name's processor time over the import, read by the load strip under the same name. */
private const val NOTE_THREAD_CPU = "thread cpu"

/** What the threads of Room's pool were doing during the import, from their stacks, read by the load strip under the same name. */
private const val NOTE_ROOM_THREADS = "room threads"

/** The main thread's frames during the import, read by the load strip under the same name. */
private const val NOTE_FRAMES = "frames"

/** What the import asked of the storage, read by the load strip under the same name. */
private const val NOTE_PROCESS_IO = "process io"

/**
 * The writer, with a note of whether it was the one that threw.
 *
 * An exception out of a playlist import has two possible authors — the download and the
 * parser on one side, SQLite on the other — and they are different things to report: a
 * playlist that could not be read, and one that could not be kept. The class name does
 * not always say which (an `IllegalStateException` can come from either), so the writer
 * is asked directly. Every call goes through to the real writer unchanged.
 */
private class WatchedWriter(
    private val delegate: CatalogWriter,
    /**
     * Whether the items handed over are the count of records read, for the development strip: a panel import's are,
     * and a playlist counts the entries that pass instead -- see `onEntryRead` -- so it must not be overwritten.
     */
    private val tellsRead: Boolean = false,
) : CatalogWriter by delegate {

    var threw = false
        private set

    /**
     * Items handed to the database, committed or not: what a panel import had read when
     * it stopped. A playlist import counts its entries as they pass instead.
     */
    var written = 0
        private set

    override fun begin(sourceId: String, mode: ImportMode, sections: Set<MediaKind>) =
        watched { delegate.begin(sourceId, mode, sections) }

    override fun writeGroups(groups: List<MediaGroup>) = watched { delegate.writeGroups(groups) }

    override fun writeItems(items: List<CatalogItem>) = watched {
        written += items.size
        // The records read so far, for the development strip: a batch at a time, never a row.
        if (tellsRead) PerformanceLog.recordsRead(written)
        delegate.writeItems(items)
    }

    override fun commit() = watched { delegate.commit() }

    override fun finish(summary: ImportSummary) = watched { delegate.finish(summary) }

    private inline fun watched(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            threw = true
            throw e
        }
    }
}
