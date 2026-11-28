package io.github.pezmax.one.feature.notice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.notification.Notice
import io.github.pezmax.one.core.notification.NoticeChannel
import io.github.pezmax.one.core.notification.NotificationLogic
import io.github.pezmax.one.data.SessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 通知：服务端弹窗队列、滚动提醒、未读数与通知列表。可见性判定在 core 的 NotificationLogic。
 * 登录后自己拉一次；登出（含改服务器）时自己清空，不需要别处来通知它。
 */
class NoticeViewModel : ViewModel() {
    private val notices = ServiceLocator.notices
    private val settings = ServiceLocator.settings

    private val _popupQueue = MutableStateFlow<List<Notice>>(emptyList())
    val popupQueue: StateFlow<List<Notice>> = _popupQueue.asStateFlow()

    private val _scrollNotice = MutableStateFlow<Notice?>(null)
    val scrollNotice: StateFlow<Notice?> = _scrollNotice.asStateFlow()

    private val _unread = MutableStateFlow(0)
    val unread: StateFlow<Int> = _unread.asStateFlow()

    private val _rows = MutableStateFlow<List<Notice>>(emptyList())
    val rows: StateFlow<List<Notice>> = _rows.asStateFlow()

    init {
        viewModelScope.launch {
            ServiceLocator.session.state.collect { state ->
                when (state) {
                    is SessionState.LoggedIn -> refresh()
                    SessionState.LoggedOut -> clear()
                    SessionState.Restoring -> Unit
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val popup = withContext(Dispatchers.IO) { notices.popupFeed() }
            val scroll = withContext(Dispatchers.IO) { notices.scrollFeed() }
            val plan = NotificationLogic.popupPlan(rows = popup, seen = notices.state.popups, userId = settings.userId)
            _popupQueue.value = popup.filter { it.notifyId in plan }
            _scrollNotice.value = scroll.firstOrNull {
                NotificationLogic.shouldShow(it, NoticeChannel.Scroll, settings.userId)
            }
            _unread.value = notices.unreadCount(popup + scroll)
        }
    }

    fun confirm(notice: Notice) {
        if (notices.isPopupOneShot(notice)) notices.markPopped(notice.notifyId)
        notices.markRead(notice.notifyId)
        _popupQueue.value = _popupQueue.value.filterNot { it.notifyId == notice.notifyId }
        _unread.value = notices.unreadCount(_rows.value)
    }

    /** 先拉列表再进页：进页时列表已就绪，不闪空态。导航由调用方做。 */
    fun loadList(onReady: () -> Unit) {
        viewModelScope.launch {
            _rows.value = withContext(Dispatchers.IO) { notices.list() }
            onReady()
        }
    }

    fun markAllRead() {
        notices.markAllRead(_rows.value)
        _unread.value = 0
    }

    private fun clear() {
        _popupQueue.value = emptyList()
        _scrollNotice.value = null
        _rows.value = emptyList()
        _unread.value = 0
    }
}
