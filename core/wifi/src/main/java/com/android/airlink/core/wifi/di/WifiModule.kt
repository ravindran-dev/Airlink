package com.android.airlink.core.wifi.di

import android.content.Context
import com.android.airlink.core.wifi.LocalWifiHelper
import com.android.airlink.core.wifi.WifiDirectManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object WifiModule {

    @Provides
    @Singleton
    fun provideLocalWifiHelper(
        @ApplicationContext context: Context
    ): LocalWifiHelper {
        return LocalWifiHelper(context)
    }

    @Provides
    @Singleton
    fun provideWifiDirectManager(
        @ApplicationContext context: Context
    ): WifiDirectManager {
        return WifiDirectManager(context)
    }
}
