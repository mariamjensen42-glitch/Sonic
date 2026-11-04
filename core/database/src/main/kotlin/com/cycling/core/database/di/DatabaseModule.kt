package com.cycling.core.database.di

import android.content.Context
import androidx.room.Room
import com.cycling.core.database.dao.AiInfoCacheDao
import com.cycling.core.database.dao.DownloadTaskDao
import com.cycling.core.database.dao.LyricsCacheDao
import com.cycling.core.database.dao.LyricsIndexDao
import com.cycling.core.database.dao.LyricsOverrideDao
import com.cycling.core.database.dao.PlayEventDao
import com.cycling.core.database.dao.PlayUrlCacheDao
import com.cycling.core.database.dao.PlaylistDao
import com.cycling.core.database.dao.SearchHistoryDao
import com.cycling.core.database.dao.SongDao
import com.cycling.core.database.dao.SongMetadataDao
import com.cycling.core.database.dao.SongStateDao
import com.cycling.core.database.database.AppDatabase
import com.cycling.core.database.database.MIGRATION_1_2
import com.cycling.core.database.database.MIGRATION_2_3
import com.cycling.core.database.database.MIGRATION_3_4
import com.cycling.core.database.database.MIGRATION_4_5
import com.cycling.core.database.database.MIGRATION_5_6
import com.cycling.core.database.database.MIGRATION_6_7
import com.cycling.core.database.database.MIGRATION_7_8
import com.cycling.core.database.database.MIGRATION_8_9
import com.cycling.core.database.database.MIGRATION_9_10
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context
    ): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "sonic_database"
        )
            .addMigrations(
                MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
                MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10
            )
            // Downgrades only happen on a sideloaded older build; there is nothing to preserve.
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }

    @Provides
    fun provideSongDao(database: AppDatabase): SongDao {
        return database.songDao()
    }

    @Provides
    fun provideSongMetadataDao(database: AppDatabase): SongMetadataDao {
        return database.songMetadataDao()
    }

    @Provides
    fun providePlaylistDao(database: AppDatabase): PlaylistDao {
        return database.playlistDao()
    }

    @Provides
    fun provideAiInfoCacheDao(database: AppDatabase): AiInfoCacheDao {
        return database.aiInfoCacheDao()
    }

    @Provides
    fun provideSearchHistoryDao(database: AppDatabase): SearchHistoryDao {
        return database.searchHistoryDao()
    }

    @Provides
    fun provideSongStateDao(database: AppDatabase): SongStateDao {
        return database.songStateDao()
    }

    @Provides
    fun provideLyricsCacheDao(database: AppDatabase): LyricsCacheDao {
        return database.lyricsCacheDao()
    }

    @Provides
    fun provideLyricsOverrideDao(database: AppDatabase): LyricsOverrideDao {
        return database.lyricsOverrideDao()
    }

    @Provides
    fun provideLyricsIndexDao(database: AppDatabase): LyricsIndexDao {
        return database.lyricsIndexDao()
    }

    @Provides
    fun providePlayEventDao(database: AppDatabase): PlayEventDao {
        return database.playEventDao()
    }

    @Provides
    fun provideDownloadTaskDao(database: AppDatabase): DownloadTaskDao {
        return database.downloadTaskDao()
    }

    @Provides
    fun providePlayUrlCacheDao(database: AppDatabase): PlayUrlCacheDao {
        return database.playUrlCacheDao()
    }
}
