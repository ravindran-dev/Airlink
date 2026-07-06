package com.android.airlink.core.bluetooth.di

import android.content.Context
import com.android.airlink.core.bluetooth.BleAdvertiser
import com.android.airlink.core.bluetooth.BleScanner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BluetoothModule {

    @Provides
    @Singleton
    fun provideBleAdvertiser(
        @ApplicationContext context: Context
    ): BleAdvertiser {
        return BleAdvertiser(context)
    }

    @Provides
    @Singleton
    fun provideBleScanner(
        @ApplicationContext context: Context
    ): BleScanner {
        return BleScanner(context)
    }
}
