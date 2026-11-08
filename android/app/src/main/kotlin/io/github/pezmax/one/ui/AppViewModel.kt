package io.github.pezmax.one.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.pezmax.one.BuildConfig
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.data.SessionEvents
import io.github.pezmax.one.data.SessionState
import io.github.pezmax.one.core.model.BookmarkPayload
import io.github.pezmax.one.core.model.EbookPayload
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.core.model.RankEntry
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.core.notification.Notice
import io.github.pezmax.one.core.update.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/** 页面栈。tab 根在栈底，详情 / 阅读器 / 设置压在它上面。 */
sealed interface Dest {
    data object Home : Dest
    data object Library : Dest
    data object Community : Dest
    data object Me : Dest
    data object Settings : Dest
    data object Downloads : Dest
    data object Notices : Dest
    data object MyFavorites : Dest
    data object MyUploads : Dest
    data class FileDetail(val file: FilePayload) : Dest
    data class EbookDetail(val ebook: EbookPayload) : Dest
    data class BookmarkDetail(val bookmark: BookmarkPayload) : Dest
    data class Reader(val fileId: Long, val title: String, val format: String, val kind: String = "file") : Dest
}

/**
 * 根状态机：会话、页面栈、通知与更新。业务判定在 core，这里只编排状态。
 * 无 DI 框架，仓库从 [ServiceLocator] 取；与 Ncrust 的做法一致。
 */
class AppViewModel : ViewModel() {
    private val session = ServiceLocator.session
    private val library = ServiceLocator.library
    private val notices = ServiceLocator.notices
    private val updates = ServiceLocator.updates
    private val settings = ServiceLocator.settings

    val sessionState: StateFlow<SessionState> = session.state

    private val _stack = MutableStateFlow<List<Dest>>(listOf(Dest.Home))
    val stack: StateFlow<List<Dest>> = _stack.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _popupQueue = MutableStateFlow<List<Notice>>(emptyList())
    val popupQueue: StateFlow<List<Notice>> = _popupQueue.asStateFlow()

    private val _scrollNotice = MutableStateFlow<Notice?>(null)
    val scrollNotice: StateFlow<Notice?> = _scrollNotice.asStateFlow()

    private val _unread = MutableStateFlow(0)
    val unread: StateFlow<Int> = _unread.asStateFlow()

    private val _noticeRows = MutableStateFlow<List<Notice>>(emptyList())
    val noticeRows: StateFlow<List<Notice>> = _noticeRows.asStateFlow()

    private val _rank = MutableStateFlow<List<RankEntry>>(emptyList())
    val rank: StateFlow<List<RankEntry>> = _rank.asStateFlow()

    private val _update = MutableStateFlow<UpdateInfo?>(null)
    val update: StateFlow<UpdateInfo?> = _update.asStateFlow()

    val versionName: String = BuildConfig.VERSION_NAME

    init {
        viewModelScope.launch {
            SessionEvents.expired.collect {
                session.onExpired()
                _stack.value = listOf(Dest.Home)
                _toast.value = "会话已过期，请重新登录"
            }
        }
        viewModelScope.launch { session.restore() }
        viewModelScope.launch {
            sessionState.collect { state ->
                if (state is SessionState.LoggedIn) {
                    refreshNotices()
                    session.loadStats()
                    viewModelScope.launch { _rank.value = withContext(Dispatchers.IO) { library.rank() } }
                    checkUpdate(force = false)
                }
            }
        }
    }

    val current: Dest get() = _stack.value.last()

    fun open(dest: Dest) {
        _stack.value = _stack.value + dest
    }

    fun selectTab(index: Int) {
        val dest = when (index) {
            0 -> Dest.Home
            1 -> Dest.Library
            2 -> Dest.Community
            else -> Dest.Me
        }
        _stack.value = listOf(dest)
    }

    val tabIndex: Int
        get() = when (_stack.value.firstOrNull()) {
            Dest.Library -> 1
            Dest.Community -> 2
            Dest.Me -> 3
            else -> 0
        }

    fun back() {
        _stack.value = _stack.value.dropLast(1).ifEmpty { listOf(Dest.Home) }
    }

    fun toast(message: String?) {
        _toast.value = message
    }

    fun clearToast() {
        _toast.value = null
    }

    // ---------- 会话 ----------

    fun captcha(onLoaded: (io.github.pezmax.one.core.model.CaptchaInfo?) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { session.captcha() }
            onLoaded(
                (result as? ApiResult.Success)?.data?.let(io.github.pezmax.one.core.model.CaptchaInfo::fromJson),
            )
        }
    }

    fun login(username: String, password: String, code: String, uuid: String, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { session.login(username, password, code, uuid) }
            onDone(errorText(result))
        }
    }

    fun register(body: JsonObject, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { session.register(body) }
            onDone(errorText(result))
        }
    }

    fun securityQuestions(userName: String, uuid: String, code: String, onDone: (ApiResult) -> Unit) {
        viewModelScope.launch {
            onDone(withContext(Dispatchers.IO) { session.securityQuestions(userName, uuid, code) })
        }
    }

    fun resetPassword(body: JsonObject, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { session.resetPassword(body) }
            onDone(errorText(result))
        }
    }

    fun logout() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { session.logout() }
            _stack.value = listOf(Dest.Home)
            _popupQueue.value = emptyList()
            _update.value = null
        }
    }

    /** 改服务器地址（D13）：保存后清会话并回登录页；旧站点的缓存不再命中。 */
    fun changeServer(url: String) {
        session.localLogout()
        _stack.value = listOf(Dest.Home)
        _popupQueue.value = emptyList()
        _noticeRows.value = emptyList()
        _rank.value = emptyList()
        _unread.value = 0
        toast("服务器地址已保存，请重新登录")
    }

    // ---------- 通知 ----------

    fun refreshNotices() {
        viewModelScope.launch {
            val popup = withContext(Dispatchers.IO) { notices.popupFeed() }
            val scroll = withContext(Dispatchers.IO) { notices.scrollFeed() }
            val plan = io.github.pezmax.one.core.notification.NotificationLogic.popupPlan(
                rows = popup,
                seen = notices.state.popups,
                userId = settings.userId,
            )
            _popupQueue.value = popup.filter { it.notifyId in plan }
            _scrollNotice.value = scroll.firstOrNull {
                io.github.pezmax.one.core.notification.NotificationLogic.shouldShow(
                    it,
                    io.github.pezmax.one.core.notification.NoticeChannel.Scroll,
                    settings.userId,
                )
            }
            _unread.value = notices.unreadCount(popup + scroll)
        }
    }

    fun confirmNotice(notice: Notice) {
        if (notices.isPopupOneShot(notice)) notices.markPopped(notice.notifyId)
        notices.markRead(notice.notifyId)
        _popupQueue.value = _popupQueue.value.filterNot { it.notifyId == notice.notifyId }
        _unread.value = notices.unreadCount(_noticeRows.value)
    }

    fun openNoticeList() {
        viewModelScope.launch {
            _noticeRows.value = withContext(Dispatchers.IO) { notices.list() }
            open(Dest.Notices)
        }
    }

    fun markAllNoticesRead() {
        notices.markAllRead(_noticeRows.value)
        _unread.value = 0
    }

    // ---------- 更新 ----------

    fun checkUpdate(force: Boolean, onDone: ((UpdateInfo?) -> Unit)? = null) {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { updates.check(force) }
            if (info != null && info.version.normalized == settings.skippedVersion) {
                onDone?.invoke(null)
                return@launch
            }
            _update.value = info
            onDone?.invoke(info)
        }
    }

    fun skipUpdate() {
        _update.value?.let { settings.skippedVersion = it.version.normalized }
        _update.value = null
    }

    fun errorText(result: ApiResult): String? = when (result) {
        is ApiResult.BusinessError -> result.message
        is ApiResult.SessionExpired -> result.message
        is ApiResult.TransportError -> if (result.status >= 500 || result.status == 0) "服务暂不可用" else "请求有误"
        else -> null
    }
}
