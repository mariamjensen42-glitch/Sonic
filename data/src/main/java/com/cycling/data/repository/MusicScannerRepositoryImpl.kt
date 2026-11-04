package com.cycling.data.repository

import com.cycling.core.database.scanner.MusicScanner
import com.cycling.core.model.ScanProgress
import com.cycling.core.model.ScanResult
import com.cycling.core.domain.repository.MusicScannerRepository
import kotlinx.coroutines.flow.Flow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicScannerRepositoryImpl @Inject constructor(
    private val musicScanner: MusicScanner
) : MusicScannerRepository {
    override val scanProgress: Flow<ScanProgress> = musicScanner.scanProgress

    override fun resetProgress() {
        musicScanner.resetProgress()
    }

    override suspend fun scanMusic(): Result<ScanResult> {
        Timber.d("scanMusic: starting scan")
        val startTime = System.currentTimeMillis()
        return musicScanner.scanMusic().also { result ->
            val duration = System.currentTimeMillis() - startTime
            result.getOrNull()?.let {
                Timber.d("scanMusic: completed in ${duration}ms, found ${it.songsFound} songs, ${it.albumsFound} albums, ${it.artistsFound} artists")
            } ?: result.exceptionOrNull()?.let {
                Timber.e(it, "scanMusic: failed after ${duration}ms")
            }
        }
    }
}
