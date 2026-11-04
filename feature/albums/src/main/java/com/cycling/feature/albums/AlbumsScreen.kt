@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.albums

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycling.core.designsystem.apple.appleBottomBarClearance
import com.cycling.core.designsystem.apple.AppleGlassCircleButton
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.apple.AppleTopBar
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.components.M3MediaCard
import com.cycling.core.designsystem.theme.SonLayout
import com.cycling.core.model.Album
import com.cycling.core.model.SortOrder
import com.cycling.core.designsystem.R
import com.cycling.core.ui.components.SonEmptyState
import com.cycling.core.ui.components.SortMenu
import com.cycling.core.ui.components.SonLoadingState

@Composable
fun AlbumsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToAlbumDetail: (Long) -> Unit,
    viewModel: AlbumsViewModel = hiltViewModel(),
    bottomPadding: Dp = 0.dp
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    var showSortMenu by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf(SortOrder.TITLE) }

    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is AlbumsEffect.NavigateToAlbumDetail -> onNavigateToAlbumDetail(effect.albumId)
            }
        }
    }

    val sortedAlbums = remember(uiState.albums, sortOrder) {
        sortAlbums(uiState.albums, sortOrder)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = AppleTheme.colors.pageBackground,
        topBar = {
            AppleTopBar(
                title = stringResource(R.string.albums_title),
                subtitle = stringResource(R.string.albums_count, sortedAlbums.size),
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.albums_back_desc),
                actions = {
                    Box {
                        AppleGlassCircleButton(
                            elevated = true,
                            icon = SymbolIconName.Sort,
                            contentDescription = stringResource(R.string.albums_sort_desc),
                            onClick = { showSortMenu = true }
                        )
                        SortMenu(
                            expanded = showSortMenu,
                            orders = listOf(SortOrder.TITLE, SortOrder.ARTIST),
                            selected = sortOrder,
                            label = { getSortOrderName(it) },
                            onSelect = { sortOrder = it },
                            onDismiss = { showSortMenu = false }
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        when {
            uiState.isLoading -> SonLoadingState(modifier = Modifier.padding(paddingValues))
            sortedAlbums.isEmpty() -> SonEmptyState(
                icon = SymbolIconName.Album,
                title = stringResource(R.string.albums_empty_title),
                subtitle = stringResource(R.string.albums_empty_subtitle),
                modifier = Modifier.padding(paddingValues)
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                state = gridState,
                contentPadding = PaddingValues(
                    start = SonLayout.screenMargin,
                    end = SonLayout.screenMargin,
                    top = SonLayout.contentTopPadding,
                    bottom = appleBottomBarClearance() + bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(SonLayout.gridGap),
                horizontalArrangement = Arrangement.spacedBy(SonLayout.gridGap)
            ) {
                items(sortedAlbums, key = { it.id }) { album ->
                    M3MediaCard(
                        title = album.name,
                        subtitle = album.artist,
                        artwork = album.albumArt,
                        onClick = { viewModel.handleIntent(AlbumsIntent.AlbumClick(album)) },
                        placeholderIcon = SymbolIconName.Album,
                        width = null
                    )
                }
            }
        }
    }
}

private fun sortAlbums(albums: List<Album>, sortOrder: SortOrder): List<Album> {
    return when (sortOrder) {
        SortOrder.TITLE -> albums.sortedBy { it.name.lowercase() }
        SortOrder.ARTIST -> albums.sortedBy { it.artist.lowercase() }
        else -> albums.sortedBy { it.name.lowercase() }
    }
}

@Composable
private fun getSortOrderName(sortOrder: SortOrder): String {
    return when (sortOrder) {
        SortOrder.TITLE -> stringResource(R.string.albums_sort_name)
        SortOrder.ARTIST -> stringResource(R.string.albums_sort_artist)
        else -> stringResource(R.string.albums_sort_name)
    }
}
