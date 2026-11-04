package com.cycling.core.domain.usecase

import com.cycling.core.model.SearchResult
import com.cycling.core.domain.repository.AlbumRepository
import com.cycling.core.domain.repository.ArtistRepository
import com.cycling.core.domain.repository.SongRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

class SearchAllUseCase @Inject constructor(
    private val songRepository: SongRepository,
    private val albumRepository: AlbumRepository,
    private val artistRepository: ArtistRepository
) {
    operator fun invoke(query: String): Flow<SearchResult> {
        if (query.isBlank()) {
            return flowOf(SearchResult())
        }
        return combine(
            songRepository.searchSongs(query),
            albumRepository.searchAlbums(query),
            artistRepository.searchArtists(query),
            songRepository.searchLyrics(query)
        ) { songs, albums, artists, lyricsMatches ->
            SearchResult(songs, albums, artists, lyricsMatches)
        }
    }
}
