package com.cycling.core.domain.usecase

import com.cycling.core.model.LibraryStats
import com.cycling.core.domain.repository.SongRepository
import javax.inject.Inject

class GetLibraryStatsUseCase @Inject constructor(
    private val repository: SongRepository
) {
    suspend operator fun invoke(): LibraryStats {
        return repository.getLibraryStats()
    }
}
