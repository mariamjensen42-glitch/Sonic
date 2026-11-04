package com.cycling.core.domain.repository

import com.cycling.core.model.ScanProgress
import com.cycling.core.model.ScanResult
import kotlinx.coroutines.flow.Flow

interface MusicScannerRepository {
    suspend fun scanMusic(): Result<ScanResult>

    val scanProgress: Flow<ScanProgress>

    fun resetProgress()
}
