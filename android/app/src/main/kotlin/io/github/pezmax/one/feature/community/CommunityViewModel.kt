package io.github.pezmax.one.feature.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.model.RankEntry
import io.github.pezmax.one.data.SessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 社区：目前只有上传排行（首页也展示前几名）。MVP 暂缓社区功能，这里只维持现状、不扩展。
 * 排行有 Redis 503 的历史问题，失败时 LibraryRepository 返回空表，不让首屏等它。
 */
class CommunityViewModel : ViewModel() {
    private val _rank = MutableStateFlow<List<RankEntry>>(emptyList())
    val rank: StateFlow<List<RankEntry>> = _rank.asStateFlow()

    init {
        viewModelScope.launch {
            ServiceLocator.session.state.collect { state ->
                when (state) {
                    is SessionState.LoggedIn -> viewModelScope.launch {
                        _rank.value = withContext(Dispatchers.IO) { ServiceLocator.library.rank() }
                    }
                    SessionState.LoggedOut -> _rank.value = emptyList()
                    SessionState.Restoring -> Unit
                }
            }
        }
    }
}
