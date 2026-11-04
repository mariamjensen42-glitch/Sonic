package com.cycling.core.database.database

import androidx.room.Database
import androidx.room.RoomDatabase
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
import com.cycling.core.database.entity.AiInfoCacheEntity
import com.cycling.core.database.entity.DownloadTaskEntity
import com.cycling.core.database.entity.LyricsCacheEntity
import com.cycling.core.database.entity.LyricsIndexEntity
import com.cycling.core.database.entity.LyricsOverrideEntity
import com.cycling.core.database.entity.PlayEventEntity
import com.cycling.core.database.entity.PlayUrlCacheEntity
import com.cycling.core.database.entity.PlaylistEntity
import com.cycling.core.database.entity.PlaylistSongEntity
import com.cycling.core.database.entity.SearchHistoryEntity
import com.cycling.core.database.entity.SongEntity
import com.cycling.core.database.entity.SongMetadataEntity
import com.cycling.core.database.entity.SongStateEntity

@Database(
    entities = [
        SongEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        AiInfoCacheEntity::class,
        SearchHistoryEntity::class,
        SongStateEntity::class,
        LyricsCacheEntity::class,
        LyricsOverrideEntity::class,
        LyricsIndexEntity::class,
        SongMetadataEntity::class,
        PlayEventEntity::class,
        DownloadTaskEntity::class,
        PlayUrlCacheEntity::class
    ],
    version = 10,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun aiInfoCacheDao(): AiInfoCacheDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun songStateDao(): SongStateDao
    abstract fun lyricsCacheDao(): LyricsCacheDao
    abstract fun lyricsOverrideDao(): LyricsOverrideDao
    abstract fun lyricsIndexDao(): LyricsIndexDao
    abstract fun songMetadataDao(): SongMetadataDao
    abstract fun playEventDao(): PlayEventDao
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun playUrlCacheDao(): PlayUrlCacheDao
}
