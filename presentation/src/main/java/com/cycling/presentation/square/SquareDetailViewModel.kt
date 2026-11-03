package com.cycling.presentation.square

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.cycling.domain.model.ImportedPlaylist
import com.cycling.domain.online.model.MusicInfo
import com.cycling.domain.online.model.toDownloadSong
import com.cycling.domain.repository.PlaylistRepository
import com.cycling.domain.repository.PlaylistSquareRepository
import com.cycling.domain.repository.PlayerRepository
import com.cycling.domain.repository.SongRepository
import com.cycling.domain.usecase.ImportOnlinePlaylistOutcome
import com.cycling.domain.usecase.ImportOnlinePlaylistUseCase
import com.cycling.presentation.R
import com.cycling.presentation.collectiondetail.CollectionDetailEffect
import com.cycling.presentation.collectiondetail.CollectionDetailViewModel
import com.cycling.presentation.navigation.Screen
import com.cycling.presentation.navigation.SquareDetailKind
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

/** 详情页自己的状态。曲目列表走基类的 [CollectionDetailUiState] 那条流，这里只放额外状态。 */
data class SquareDetailUiState(
    val isLoading: Boolean = true,
    @StringRes val errorMessage: Int? = null,
    val isImporting: Boolean = false,
    val importDone: Int = 0,
    val importTotal: Int = 0
)

sealed interface SquareDetailIntent {
    /** 把这张歌单整单写成本地歌单。 */
    data object ImportToLibrary : SquareDetailIntent

    data object Retry : SquareDetailIntent
}

sealed interface SquareDetailEffect {
    /** 导入完成：跳到新建的本地歌单。 */
    data class NavigateToPlaylist(val playlistId: Long) : SquareDetailEffect
}

/**
 * 广场歌单 / 榜单详情。
 *
 * 曲目一律转成**只带指针的在线 [com.cycling.domain.model.Song]**（`toDownloadSong`）：
 * 可播地址每次播放时才取，入队不预取（与「在线搜索里点一首就播」同一条路）。
 *
 * 没有「播放全部」：队列会把未解析的在线曲目过滤掉，那个按钮现在只能播响第一首（ADR-0003）。
 */
@HiltViewModel(assistedFactory = SquareDetailViewModel.Factory::class)
class SquareDetailViewModel @AssistedInject constructor(
    private val squareRepository: PlaylistSquareRepository,
    private val importOnlinePlaylistUseCase: ImportOnlinePlaylistUseCase,
    playlistRepository: PlaylistRepository,
    songRepository: SongRepository,
    playerRepository: PlayerRepository,
    @Assisted private val route: Screen.SquareDetail
) : CollectionDetailViewModel(playlistRepository, songRepository, playerRepository) {

    private val _screenState = MutableStateFlow(SquareDetailUiState())
    val screenState: StateFlow<SquareDetailUiState> = _screenState.asStateFlow()

    private val _detailEffect = MutableSharedFlow<SquareDetailEffect>()
    val detailEffect: SharedFlow<SquareDetailEffect> = _detailEffect.asSharedFlow()

    /** 详情抓到的歌单原件。导入时直接用，不再二次请求。榜单为 null（不可导入）。 */
    private var fetchedPlaylist: ImportedPlaylist? = null

    /** 页面形态：歌单带导入，榜单带位次。 */
    val kind: SquareDetailKind get() = route.kind

    init {
        loadCollection()
        observePlayerState()
    }

    fun handleIntent(intent: SquareDetailIntent) {
        when (intent) {
            SquareDetailIntent.ImportToLibrary -> importToLibrary()
            SquareDetailIntent.Retry -> loadCollection()
        }
    }

    override fun loadCollection() {
        // 头部先用上一页带过来的元数据渲染，曲目到了再补齐（不闪白）。
        _uiState.update {
            it.copy(
                title = route.title,
                // 歌单副标题是策展人，榜单副标题是更新频率（「每日更新」）。
                subtitle = route.creator.ifBlank { route.updateTip }.takeIf(String::isNotBlank),
                artwork = route.coverUrl,
                isLoading = true
            )
        }
        _screenState.update { it.copy(isLoading = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                val tracks = when (route.kind) {
                    SquareDetailKind.PLAYLIST -> loadPlaylist()
                    SquareDetailKind.CHART -> loadChart()
                }
                _uiState.update {
                    it.copy(songs = tracks.map { track -> track.toDownloadSong() }, isLoading = false)
                }
                _screenState.update { it.copy(isLoading = false, errorMessage = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "SquareDetail: %s/%s 加载失败", route.kind, route.id)
                _uiState.update { it.copy(isLoading = false) }
                _screenState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (route.kind == SquareDetailKind.PLAYLIST) {
                            R.string.square_detail_import_unavailable
                        } else {
                            R.string.square_detail_load_failed
                        }
                    )
                }
            }
        }
    }

    private suspend fun loadPlaylist(): List<MusicInfo> {
        val playlist = squareRepository.playlist(route.id) ?: throw IllegalStateException("歌单不可读")
        fetchedPlaylist = playlist
        _uiState.update {
            it.copy(
                title = playlist.name,
                artwork = playlist.coverUrl ?: it.artwork,
                description = playlist.description
            )
        }
        return playlist.tracks
    }

    /**
     * 榜单曲目分页拉全。
     *
     * 榜单最多几百首，一页 30 首；一次取全是为了「位次」连续 —— 只取第一页的话，
     * 用户滚到底部会发现榜单到 30 名就断了。
     */
    private suspend fun loadChart(): List<MusicInfo> {
        val all = mutableListOf<MusicInfo>()
        var page = 1
        while (page <= MAX_CHART_PAGES) {
            val result = squareRepository.chartTracks(route.id, page = page)
            all += result.items
            if (!result.hasMore || result.items.isEmpty()) break
            page++
        }
        return all
    }

    private fun importToLibrary() {
        if (_screenState.value.isImporting) return
        val playlist = fetchedPlaylist
        if (playlist == null) {
            // 榜单没有「导入」语义；歌单还没加载出来时也不该写库。
            viewModelScope.launch {
                _uiEffect.emit(
                    CollectionDetailEffect.ShowToast(R.string.square_detail_import_unavailable)
                )
            }
            return
        }

        _screenState.update {
            it.copy(isImporting = true, importDone = 0, importTotal = playlist.tracks.size)
        }
        viewModelScope.launch {
            try {
                val outcome = importOnlinePlaylistUseCase.importFetched(playlist) { done, total ->
                    _screenState.update { it.copy(importDone = done, importTotal = total) }
                }
                when (outcome) {
                    is ImportOnlinePlaylistOutcome.Imported -> {
                        _screenState.update { it.copy(isImporting = false) }
                        _detailEffect.emit(SquareDetailEffect.NavigateToPlaylist(outcome.playlistId))
                    }

                    ImportOnlinePlaylistOutcome.InvalidLink,
                    ImportOnlinePlaylistOutcome.NotAccessible -> {
                        _screenState.update { it.copy(isImporting = false) }
                        _uiEffect.emit(
                            CollectionDetailEffect.ShowToast(R.string.square_detail_import_unavailable)
                        )
                    }

                    is ImportOnlinePlaylistOutcome.Failed -> {
                        _screenState.update { it.copy(isImporting = false) }
                        _uiEffect.emit(
                            CollectionDetailEffect.ShowToast(R.string.square_detail_import_failed)
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "SquareDetail: 导入失败")
                _screenState.update { it.copy(isImporting = false) }
                _uiEffect.emit(CollectionDetailEffect.ShowToast(R.string.square_detail_import_failed))
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(route: Screen.SquareDetail): SquareDetailViewModel
    }

    private companion object {
        /** 一页 30 首、最多 10 页：够覆盖所有榜单，也能防服务端 hasMore 一直为 true 时死循环。 */
        const val MAX_CHART_PAGES = 10
    }
}
