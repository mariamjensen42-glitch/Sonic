package com.cycling.core.domain.usecase

import com.cycling.core.model.Artist
import com.cycling.core.domain.repository.ArtistRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetAllArtistsUseCase @Inject constructor(
    private val repository: ArtistRepository
) {
    operator fun invoke(): Flow<List<Artist>> {
        return repository.getAllArtists()
    }
}
