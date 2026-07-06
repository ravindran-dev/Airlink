package com.android.airlink.core.crypto

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class CryptoModule {

    @Binds
    abstract fun bindCryptoEngine(
        cryptoEngineImpl: CryptoEngineImpl
    ): CryptoEngine
}
