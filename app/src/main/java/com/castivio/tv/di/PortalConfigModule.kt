package com.castivio.tv.di

import com.castivio.core.common.config.LicenceKey
import com.castivio.core.common.config.PortalConfig
import com.castivio.tv.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Where the application asks the Castivio portal for what its owner sent from the website.
 *
 * `:app` states it, and only `:app`, because it is the one module that knows which build it
 * is: a debug APK asks the test deployment the website is being built on, and a release APK
 * says nothing and gets the product's own address. See `PortalConfig`, and the block above
 * `android { }` in this module's build script, for how the two are chosen.
 */
@Module
@InstallIn(SingletonComponent::class)
object PortalConfigModule {

    @Provides
    @Singleton
    fun portalConfig(): PortalConfig =
        PortalConfig.of(System.getProperty(UNIT_TEST_PORTAL) ?: BuildConfig.PORTAL_BASE_URL)

    /**
     * Set by the build for JVM unit tests only, so that a test that starts the whole application never
     * registers with the real portal. A device has no way to set it: no one passes this process a property.
     */
    private const val UNIT_TEST_PORTAL = "castivio.unitTestPortal"

    /**
     * The licence server's public key. One for every build, because every build asks the same server:
     * the production key, pinned in `LicenceKey`.
     */
    @Provides
    @Singleton
    fun licenceKey(): LicenceKey = LicenceKey.of(null)
}
