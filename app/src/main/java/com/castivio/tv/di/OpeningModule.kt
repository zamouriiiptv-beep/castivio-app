package com.castivio.tv.di

import com.castivio.domain.SourceRepository
import com.castivio.domain.entitlement.EntitlementRepository
import com.castivio.domain.portal.AppOpening
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * How the app opens: the licence, then the device.
 *
 * In `:app` because it joins three things that live in three modules — the licence, the
 * subscriptions and the portal — and `:app` is the one place that sees all of them.
 */
@Module
@InstallIn(SingletonComponent::class)
object OpeningModule {

    @Provides
    @Singleton
    fun appOpening(
        entitlement: EntitlementRepository,
        sources: SourceRepository,
    ): AppOpening = AppOpening(entitlement, sources)
}
