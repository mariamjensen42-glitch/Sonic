package com.cycling.core.database.scanner

import android.content.Context
import com.cycling.core.database.mediastore.MediaStoreHelper
import com.cycling.core.database.mapper.toEntity
import com.cycling.core.model.ScanProgress
import com.cycling.core.model.ScanResult
import com.cycling.core.model.ScanStep
import com.cycling.core.domain.repository.ExcludedFolderRepository
import com.cycling.core.domain.repository.RecordingFilterRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaStoreHelper: MediaStoreHelper,
    private val songLibraryWriter: SongLibraryWriter,
    private val excludedFolderRepository: ExcludedFolderRepository,
    private val recordingFilterRepository: RecordingFilterRepository
) {
    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    suspend fun scanMusic(): Result<ScanResult> = withContext(Dispatchers.IO) {
        try {
            val startTime = System.currentTimeMillis()
            Timber.d("scanMusic: starting scan")
            
            _scanProgress.value = ScanProgress(
                isScanning = true,
                currentStep = ScanStep.QUERYING_MEDIASTORE
            )
            Timber.d("scanMediaStore: querying MediaStore for songs")
            
            val excludedPaths = excludedFolderRepository.getExcludedPaths()
            val excludeRecordings = recordingFilterRepository.isExcludeRecordingsEnabled()
            Timber.d("scanMediaStore: excluded paths = $excludedPaths, excludeRecordings = $excludeRecordings")
            val songs = mediaStoreHelper.queryAllSongs(excludedPaths, excludeRecordings)
            Timber.d("scanMediaStore: found ${songs.size} songs")
            
            _scanProgress.value = ScanProgress(
                isScanning = true,
                currentStep = ScanStep.SAVING_TO_DATABASE,
                totalSongs = songs.size
            )
            Timber.d("saveSongsToDatabase: starting to save ${songs.size} songs to database")
            
            // 已入库、且文件没被替换过的曲目不必再读一遍元数据：MediaMetadataRetriever 每首一次，
            // 全库重读是秒级开销，而回到前台的增量刷新每次启动都会跑。只有新歌、或者 dateModified
            // 变了的文件（被替换 / 重新编码）才真的去读。
            val knownFiles = songLibraryWriter.knownSongFiles()
            val songsWithBitrate = songs.map { song ->
                async {
                    val known = knownFiles[song.id]
                    val bitrate = if (known != null && known.dateModified == song.dateModified) {
                        known.bitrate
                    } else {
                        mediaStoreHelper.extractBitrate(song.path)
                    }
                    song.copy(bitrate = bitrate)
                }
            }.awaitAll()

            val written = songLibraryWriter.write(songsWithBitrate.map { it.toEntity() }) { processed, total ->
                Timber.d("saveSongsToDatabase: saved, progress = $processed/$total")
                _scanProgress.value = ScanProgress(
                    isScanning = true,
                    currentStep = ScanStep.SAVING_TO_DATABASE,
                    songsProcessed = processed,
                    totalSongs = total
                )
            }
            Timber.d("saveSongsToDatabase: completed saving $written songs")
            
            val albums = mediaStoreHelper.queryAllAlbums()
            val artists = mediaStoreHelper.queryAllArtists()
            Timber.d("scanMusic: found ${albums.size} albums, ${artists.size} artists")
            
            val duration = System.currentTimeMillis() - startTime
            
            _scanProgress.value = ScanProgress(
                isScanning = false,
                currentStep = ScanStep.COMPLETED,
                songsProcessed = songs.size,
                totalSongs = songs.size
            )
            
            Timber.d("scanMusic: completed in ${duration}ms")
            Result.success(
                ScanResult(
                    songsFound = songs.size,
                    albumsFound = albums.size,
                    artistsFound = artists.size,
                    duration = duration,
                    timestamp = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            Timber.e(e, "scanMusic: error during scan")
            _scanProgress.value = ScanProgress(
                isScanning = false,
                currentStep = ScanStep.ERROR
            )
            Result.failure(e)
        }
    }

    fun resetProgress() {
        Timber.d("resetProgress: resetting scan progress")
        _scanProgress.value = ScanProgress()
    }
}
