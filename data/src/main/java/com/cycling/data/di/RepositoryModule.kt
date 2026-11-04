package com.cycling.data.di

import com.cycling.data.repository.AiRepositoryImpl
import com.cycling.data.repository.AlbumRepositoryImpl
import com.cycling.data.repository.ArtistRepositoryImpl
import com.cycling.data.repository.AudioMetadataRepositoryImpl
import com.cycling.data.repository.AutoEqRepositoryImpl
import com.cycling.data.repository.CacheRepositoryImpl
import com.cycling.data.repository.CoverRepositoryImpl
import com.cycling.data.repository.DownloadRepositoryImpl
import com.cycling.data.repository.PlayUrlCacheRepositoryImpl
import com.cycling.data.repository.QQMusicAccountRepositoryImpl
import com.cycling.data.repository.ExcludedFolderRepositoryImpl
import com.cycling.data.repository.LibraryTransferRepositoryImpl
import com.cycling.data.repository.ListeningStatsRepositoryImpl
import com.cycling.data.repository.LyricsRepositoryImpl
import com.cycling.data.repository.LyricsAlignmentRepositoryImpl
import com.cycling.data.repository.MetadataScraperRepositoryImpl
import com.cycling.data.repository.MusicScannerRepositoryImpl
import com.cycling.data.repository.OnlinePlaylistRepositoryImpl
import com.cycling.data.repository.PlaylistRepositoryImpl
import com.cycling.data.repository.PlaylistSquareRepositoryImpl
import com.cycling.data.repository.RecordingFilterRepositoryImpl
import com.cycling.data.repository.SearchHistoryRepositoryImpl
import com.cycling.data.repository.SettingsRepositoryImpl
import com.cycling.data.repository.SongRepositoryImpl
import com.cycling.data.repository.SongsPreferencesRepositoryImpl
import com.cycling.core.domain.repository.AiRepository
import com.cycling.core.domain.repository.AlbumRepository
import com.cycling.core.domain.repository.ArtistRepository
import com.cycling.core.domain.repository.AudioMetadataRepository
import com.cycling.core.domain.repository.AutoEqRepository
import com.cycling.core.domain.repository.CacheRepository
import com.cycling.core.domain.repository.CoverRepository
import com.cycling.core.domain.repository.DownloadRepository
import com.cycling.core.domain.repository.PlayUrlCacheRepository
import com.cycling.core.domain.repository.QQMusicAccountRepository
import com.cycling.core.domain.repository.ExcludedFolderRepository
import com.cycling.core.domain.repository.LibraryTransferRepository
import com.cycling.core.domain.repository.ListeningStatsRepository
import com.cycling.core.domain.repository.LyricsRepository
import com.cycling.core.domain.repository.LyricsAlignmentRepository
import com.cycling.core.domain.repository.MetadataScraperRepository
import com.cycling.core.domain.repository.MusicScannerRepository
import com.cycling.core.domain.online.OnlinePlaylistRepository
import com.cycling.core.domain.repository.PlaylistRepository
import com.cycling.core.domain.repository.PlaylistSquareRepository
import com.cycling.core.domain.repository.RecordingFilterRepository
import com.cycling.core.domain.repository.SearchHistoryRepository
import com.cycling.core.domain.repository.SettingsRepository
import com.cycling.core.domain.repository.SongRepository
import com.cycling.core.domain.repository.SongsPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import com.cycling.data.repository.AudioReactiveRepositoryImpl
import com.cycling.data.repository.EqualizerRepositoryImpl
import com.cycling.core.domain.repository.AudioReactiveRepository
import com.cycling.core.domain.repository.EqualizerRepository

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSongRepository(
        songRepositoryImpl: SongRepositoryImpl
    ): SongRepository

    @Binds
    @Singleton
    abstract fun bindAlbumRepository(
        albumRepositoryImpl: AlbumRepositoryImpl
    ): AlbumRepository

    @Binds
    @Singleton
    abstract fun bindArtistRepository(
        artistRepositoryImpl: ArtistRepositoryImpl
    ): ArtistRepository

    @Binds
    @Singleton
    abstract fun bindPlaylistRepository(
        playlistRepositoryImpl: PlaylistRepositoryImpl
    ): PlaylistRepository

    @Binds
    @Singleton
    abstract fun bindOnlinePlaylistRepository(
        onlinePlaylistRepositoryImpl: OnlinePlaylistRepositoryImpl
    ): OnlinePlaylistRepository

    @Binds
    @Singleton
    abstract fun bindMusicScannerRepository(
        musicScannerRepositoryImpl: MusicScannerRepositoryImpl
    ): MusicScannerRepository

    @Binds
    @Singleton
    abstract fun bindExcludedFolderRepository(
        excludedFolderRepositoryImpl: ExcludedFolderRepositoryImpl
    ): ExcludedFolderRepository

    @Binds
    @Singleton
    abstract fun bindRecordingFilterRepository(
        recordingFilterRepositoryImpl: RecordingFilterRepositoryImpl
    ): RecordingFilterRepository

    @Binds
    @Singleton
    abstract fun bindSongsPreferencesRepository(
        songsPreferencesRepositoryImpl: SongsPreferencesRepositoryImpl
    ): SongsPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAiRepository(
        aiRepositoryImpl: AiRepositoryImpl
    ): AiRepository

    @Binds
    @Singleton
    abstract fun bindSearchHistoryRepository(
        searchHistoryRepositoryImpl: SearchHistoryRepositoryImpl
    ): SearchHistoryRepository

    @Binds
    @Singleton
    abstract fun bindLyricsRepository(
        lyricsRepositoryImpl: LyricsRepositoryImpl
    ): LyricsRepository

    @Binds
    @Singleton
    abstract fun bindLyricsAlignmentRepository(
        lyricsAlignmentRepositoryImpl: LyricsAlignmentRepositoryImpl
    ): LyricsAlignmentRepository

    @Binds
    @Singleton
    abstract fun bindAudioMetadataRepository(
        audioMetadataRepositoryImpl: AudioMetadataRepositoryImpl
    ): AudioMetadataRepository

    @Binds
    @Singleton
    abstract fun bindCoverRepository(
        coverRepositoryImpl: CoverRepositoryImpl
    ): CoverRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        settingsRepositoryImpl: SettingsRepositoryImpl
    ): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindLibraryTransferRepository(
        libraryTransferRepositoryImpl: LibraryTransferRepositoryImpl
    ): LibraryTransferRepository

    @Binds
    @Singleton
    abstract fun bindEqualizerRepository(
        equalizerRepositoryImpl: EqualizerRepositoryImpl
    ): EqualizerRepository

    @Binds
    @Singleton
    abstract fun bindAutoEqRepository(
        autoEqRepositoryImpl: AutoEqRepositoryImpl
    ): AutoEqRepository

    @Binds
    @Singleton
    abstract fun bindAudioReactiveRepository(
        audioReactiveRepositoryImpl: AudioReactiveRepositoryImpl
    ): AudioReactiveRepository

    @Binds
    @Singleton
    abstract fun bindListeningStatsRepository(
        listeningStatsRepositoryImpl: ListeningStatsRepositoryImpl
    ): ListeningStatsRepository

    @Binds
    @Singleton
    abstract fun bindCacheRepository(
        cacheRepositoryImpl: CacheRepositoryImpl
    ): CacheRepository

    @Binds
    @Singleton
    abstract fun bindDownloadRepository(
        downloadRepositoryImpl: DownloadRepositoryImpl
    ): DownloadRepository

    @Binds
    @Singleton
    abstract fun bindPlayUrlCacheRepository(
        playUrlCacheRepositoryImpl: PlayUrlCacheRepositoryImpl
    ): PlayUrlCacheRepository

    @Binds
    @Singleton
    abstract fun bindMetadataScraperRepository(
        metadataScraperRepositoryImpl: MetadataScraperRepositoryImpl
    ): MetadataScraperRepository

    @Binds
    @Singleton
    abstract fun bindQQMusicAccountRepository(
        qqMusicAccountRepositoryImpl: QQMusicAccountRepositoryImpl
    ): QQMusicAccountRepository

    @Binds
    @Singleton
    abstract fun bindPlaylistSquareRepository(
        playlistSquareRepositoryImpl: PlaylistSquareRepositoryImpl
    ): PlaylistSquareRepository
}
