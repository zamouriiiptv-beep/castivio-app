package com.castivio.data.preferences.di

import com.castivio.data.preferences.CatchUpBackfillStore
import com.castivio.data.preferences.ChannelLockStore
import com.castivio.data.preferences.ChannelQualityStore
import com.castivio.data.preferences.PictureAdjustmentsStore
import com.castivio.data.preferences.PortalOriginStore
import com.castivio.data.preferences.PinStore
import com.castivio.data.preferences.ProviderStatusStore
import com.castivio.data.preferences.SectionCatalogueStore
import com.castivio.data.preferences.TrackLanguageStore
import com.castivio.data.preferences.AudioDelayStore
import com.castivio.data.preferences.RefreshScheduleStore
import com.castivio.data.preferences.ScreenRateStore
import com.castivio.data.preferences.TunnelingStore
import com.castivio.domain.CatchUpBackfillMarks
import com.castivio.domain.ChannelLocks
import com.castivio.domain.ChannelQualities
import com.castivio.domain.PictureAdjustments
import com.castivio.domain.PinVault
import com.castivio.domain.ProviderStatusCatalogue
import com.castivio.domain.SectionCatalogue
import com.castivio.domain.TrackLanguagePreferences
import com.castivio.domain.AudioDelayPreference
import com.castivio.domain.RefreshSchedule
import com.castivio.domain.ScreenRateMatching
import com.castivio.domain.TunnelingVerdict
import com.castivio.domain.portal.PortalOrigins
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * The bindings this module needs.
 *
 * Everything else in `:data:preferences` is a concrete class injected by its
 * constructor, which needs no module at all. These are different because they
 * are `:domain` contracts with implementations here — which is the point of them
 * being contracts: the code that reads them is pure, and the day these values move
 * from a preferences file into a column, these lines are the only ones that change.
 * The two newest are the channel lock's: which channels are locked, and the password.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class PreferencesModule {

    @Binds
    @Singleton
    abstract fun sectionCatalogue(store: SectionCatalogueStore): SectionCatalogue

    @Binds
    @Singleton
    abstract fun providerStatusCatalogue(store: ProviderStatusStore): ProviderStatusCatalogue

    @Binds
    @Singleton
    abstract fun channelQualities(store: ChannelQualityStore): ChannelQualities

    @Binds
    @Singleton
    abstract fun channelLocks(store: ChannelLockStore): ChannelLocks

    @Binds
    @Singleton
    abstract fun pinVault(store: PinStore): PinVault

    /** Which subscriptions have had their catch-up hours filled: see `CatchUpBackfill`. */
    @Binds
    @Singleton
    abstract fun catchUpBackfillMarks(store: CatchUpBackfillStore): CatchUpBackfillMarks

    /** The languages the viewer prefers for sound and subtitles: written by Settings, read by the player. */
    @Binds
    @Singleton
    abstract fun trackLanguages(store: TrackLanguageStore): TrackLanguagePreferences

    /** Whether this device shows a tunneled picture: found out by the player, and kept. */
    @Binds
    @Singleton
    abstract fun tunneling(store: TunnelingStore): TunnelingVerdict

    /** Whether the screen follows the channel's frame rate: written by Settings, read by the player. */
    @Binds
    @Singleton
    abstract fun screenRate(store: ScreenRateStore): ScreenRateMatching

    /** How often the lists are fetched again by themselves: written by Settings, read by Home as Castivio opens. */
    @Binds
    @Singleton
    abstract fun refreshSchedule(store: RefreshScheduleStore): RefreshSchedule

    /** The sound's delay against the picture: set on the player's sound panel, kept for every channel. */
    @Binds
    @Singleton
    abstract fun audioDelay(store: AudioDelayStore): AudioDelayPreference

    /** The viewer's picture levels: the provider's picture until they move one. */
    @Binds
    @Singleton
    abstract fun pictureAdjustments(store: PictureAdjustmentsStore): PictureAdjustments

    /** Which subscriptions came from the website, so one deleted there is removed here. */
    @Binds
    @Singleton
    abstract fun portalOrigins(store: PortalOriginStore): PortalOrigins
}
