package com.castivio.data.subtitles.di

import com.castivio.core.common.config.PortalConfig
import com.castivio.data.subtitles.BuildConfig
import com.castivio.data.subtitles.OpenSubtitlesApi
import com.castivio.data.subtitles.OpenSubtitlesCredentials
import com.castivio.data.subtitles.PortalSubtitleFiles
import com.castivio.data.subtitles.SubtitleAllowance
import com.castivio.data.subtitles.SubtitleDevice
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.OkHttpClient

/**
 * The one place `BuildConfig` is read, and therefore the one place a credential exists.
 *
 * Everything downstream takes an [OpenSubtitlesCredentials] value, which a test can build
 * from literals. That is the point of the indirection: a class that read `BuildConfig`
 * itself could only be tested by a build that had credentials in it, which would mean either
 * committing them or having no test.
 */
@Module
@InstallIn(SingletonComponent::class)
object SubtitlesModule {

    @Provides
    @Singleton
    fun credentials(): OpenSubtitlesCredentials = OpenSubtitlesCredentials(
        apiKey = BuildConfig.OPENSUBTITLES_API_KEY,
    )

    /**
     * Its own client, not the one the playlists use, and [Subtitles]-qualified so that the
     * two can coexist — an unqualified second `OkHttpClient` is a duplicate binding and
     * Dagger will not build the graph at all.
     *
     * A subtitle search is a handful of small JSON calls to one host, and it is the least
     * important thing in the application: it must not be able to occupy a connection in the
     * pool that a stream is waiting for, and its timeouts should be short enough that a
     * viewer gives up on the search rather than on the film. Ten seconds is generous for a
     * 60 KB file and far shorter than the ninety a video read is given.
     */
    @Provides
    @Singleton
    @Subtitles
    fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun api(
        @Subtitles client: OkHttpClient,
        credentials: OpenSubtitlesCredentials,
    ): OpenSubtitlesApi = OpenSubtitlesApi(client, credentials)

    /** The files, asked of the portal rather than of OpenSubtitles: see [PortalSubtitleFiles]. */
    @Provides
    @Singleton
    fun portalFiles(
        @Subtitles client: OkHttpClient,
        config: PortalConfig,
        device: SubtitleDevice,
    ): PortalSubtitleFiles = PortalSubtitleFiles(client, { config.api("device/subtitle") }, device::credentials)

    /** No count on the device: the portal limits each device itself -- see [SubtitleAllowance.Unmetered]. */
    @Provides
    fun allowance(): SubtitleAllowance = SubtitleAllowance.Unmetered

    private const val TIMEOUT_SECONDS = 10L
}
