package com.android.airlink.core.storage.di

import android.content.Context
import androidx.room.Room
import com.android.airlink.core.storage.db.AirLinkDao
import com.android.airlink.core.storage.db.AirLinkDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context
    ): AirLinkDatabase {
        return Room.databaseBuilder(
            context,
            AirLinkDatabase::class.java,
            "airlink_database"
        ).fallbackToDestructiveMigration()
         .build()
    }

    @Provides
    @Singleton
    fun provideAirLinkDao(
        database: AirLinkDatabase
    ): AirLinkDao {
        return database.airLinkDao()
    }
}
