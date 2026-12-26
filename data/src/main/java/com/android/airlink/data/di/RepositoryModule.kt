package com.android.airlink.data.di

import com.android.airlink.data.apps.AppInstallerImpl
import com.android.airlink.data.repository.*
import com.android.airlink.data.update.ReleaseClient
import com.android.airlink.data.update.UpdateRepositoryImpl
import com.android.airlink.domain.repository.*
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindDiscoveryRepository(
        impl: DiscoveryRepositoryImpl
    ): DiscoveryRepository

    @Binds
    abstract fun bindConnectionRepository(
        impl: ConnectionRepositoryImpl
    ): ConnectionRepository

    @Binds
    abstract fun bindTransferRepository(
        impl: TransferRepositoryImpl
    ): TransferRepository

    @Binds
    abstract fun bindHistoryRepository(
        impl: HistoryRepositoryImpl
    ): HistoryRepository

    @Binds
    abstract fun bindProfileRepository(
        impl: ProfileRepositoryImpl
    ): ProfileRepository

    @Binds
    abstract fun bindUpdateRepository(
        impl: UpdateRepositoryImpl
    ): UpdateRepository

    @Binds
    abstract fun bindAppInstaller(
        impl: AppInstallerImpl
    ): AppInstaller

    companion object {
        @Provides
        fun provideReleaseClient() =
            ReleaseClient("https://api.github.com/repos/ravindran-dev/Airlink/releases/latest")
    }
}
