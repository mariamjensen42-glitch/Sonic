package com.cycling.feature.square

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycling.core.model.online.SquareCategory
import com.cycling.core.model.online.SquareCategoryKind
import com.cycling.core.domain.repository.PlaylistSquareRepository
import com.cycling.core.designsystem.R
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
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

/**
 * 歌单广场的 ViewModel。
 *
 * 缓存与网络的先后顺序在仓库层（见 `PlaylistSquareRepository`），这一层只做三件事：
 * 选中的分类、每个分类各自的展示状态、以及「命中过期缓存后补一次静默刷新」。
 */
@HiltViewModel
class SquareViewModel @Inject constructor(
    private val repository: PlaylistSquareRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SquareUiState())
    val uiState: StateFlow<SquareUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<SquareEffect>()
    val uiEffect: SharedFlow<SquareEffect> = _uiEffect.asSharedFlow()

    /**
     * 已经静默刷新过一次的分类。
     *
     * 缓存可能一直停在过期态（比如刷新失败），没有这道闸每次进页面都会多打一次网络；
     * 一个分类一次会话只补刷一次，用户主动下拉刷新不受限制。
     */
    private val silentlyRefreshed = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            val categories = repository.categories()
            _uiState.update {
                it.copy(categories = categories, selectedId = categories.firstOrNull()?.id.orEmpty())
            }
            loadSelected(force = false)
        }
    }

    fun handleIntent(intent: SquareIntent) {
        when (intent) {
            is SquareIntent.SelectCategory -> select(intent.id)
            SquareIntent.Refresh, SquareIntent.Retry -> loadSelected(force = true)
            is SquareIntent.OpenCard -> viewModelScope.launch {
                _uiEffect.emit(SquareEffect.NavigateToDetail(intent.card.toDestination()))
            }
        }
    }

    private fun select(id: String) {
        val state = _uiState.value
        if (id == state.selectedId || state.categories.none { it.id == id }) return
        _uiState.update { it.copy(selectedId = id) }
        // 切回来过就直接用内存里的那份：不闪空、不重复取数。
        if ((state.tabs[id] ?: SquareTabState()).hasLoaded) return
        loadSelected(force = false)
    }

    private fun loadSelected(force: Boolean) {
        val category = _uiState.value.selectedCategory ?: return
        val current = _uiState.value.tabs[category.id] ?: SquareTabState()
        val hasContent = current.cards.isNotEmpty()

        updateTab(category.id) {
            it.copy(
                // 没有内容才画整页转圈；有内容时刷新只走那个小指示器。
                isLoading = !hasContent,
                isRefreshing = hasContent && force,
                // 重试时先把上一轮的错误清掉，否则失败文案会一直挂在那儿。
                errorMessage = if (hasContent) it.errorMessage else null
            )
        }

        viewModelScope.launch {
            try {
                val result = fetch(category, force)
                updateTab(category.id) {
                    it.copy(
                        cards = result.cards,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        hasLoaded = true
                    )
                }
                // 过期缓存先显示，再补一次静默刷新（ADR-0002 的 TTL 语义）。
                if (result.stale && silentlyRefreshed.add(category.id)) {
                    loadSelected(force = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "SquareViewModel: %s 加载失败", category.id)
                val hadContent = updateTab(category.id) { tab ->
                    tab.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = if (tab.cards.isEmpty()) R.string.square_load_failed else tab.errorMessage
                    )
                }
                // 有内容时失败不打断展示，但下拉刷新是用户主动动作，得给个交代。
                if (hadContent && force) {
                    _uiEffect.emit(SquareEffect.ShowToast(R.string.square_refresh_failed))
                }
            }
        }
    }

    private suspend fun fetch(category: SquareCategory, force: Boolean): FetchResult =
        when (category.kind) {
            SquareCategoryKind.RECOMMEND -> {
                val page = repository.playlists(category, page = 1, forceRefresh = force)
                FetchResult(page.items.map { SquareCard.Playlist(it) }, page.stale)
            }

            SquareCategoryKind.CHARTS -> {
                val page = repository.charts(forceRefresh = force)
                FetchResult(page.items.map { SquareCard.Chart(it) }, page.stale)
            }
        }

    /**
     * 更新某个分类的状态，并返回「更新前是否已有内容」。
     *
     * 失败分支要靠这个布尔值决定是「清屏 + 重试按钮」还是「只弹提示」——
     * 所以只能拿更新前的快照判断，不能事后再读一遍。
     */
    private fun updateTab(id: String, block: (SquareTabState) -> SquareTabState): Boolean {
        var hasContent = false
        _uiState.update { state ->
            val tab = state.tabs[id] ?: SquareTabState()
            hasContent = tab.cards.isNotEmpty()
            state.copy(tabs = state.tabs + (id to block(tab)))
        }
        return hasContent
    }

    private class FetchResult(val cards: List<SquareCard>, val stale: Boolean)
}
