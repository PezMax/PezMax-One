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

    fun captcha(onDone: (ApiResult) -> Unit) {
        viewModelScope.launch { onDone(authCall("获取验证码") { session.captcha() }.first) }
    }

    fun login(username: String, password: String, code: String, uuid: String, onDone: (AuthReport) -> Unit) {
        viewModelScope.launch { onDone(attempt("登录") { session.login(username, password, code, uuid) }) }
    }

    fun register(body: JsonObject, onDone: (AuthReport) -> Unit) {
        viewModelScope.launch { onDone(attempt("注册") { session.register(body) }) }
    }

    fun securityQuestions(userName: String, uuid: String, code: String, onDone: (ApiResult) -> Unit) {
        viewModelScope.launch {
            onDone(withContext(Dispatchers.IO) { runCatchingAuth { session.securityQuestions(userName, uuid, code) } })
        }
    }

    fun resetPassword(body: JsonObject, onDone: (AuthReport) -> Unit) {
        viewModelScope.launch { onDone(attempt("重置密码") { session.resetPassword(body) }) }
    }

    /**
     * 登录页的「测试连接」：借一次验证码请求当连通性探针。
     * 手机连不上服务器时，用户在这里一眼能看到「不可达」，不必先输完账号密码再去猜。
     */
    fun probeServer(onDone: (ProbeResult) -> Unit) {
        viewModelScope.launch {
            val (result, elapsed) = authCall("测试连接") { session.captcha() }
            val reachable = result is ApiResult.Success
            onDone(
                ProbeResult(
                    reachable = reachable,
                    text = if (reachable) "可达 · ${elapsed}ms" else "${errorText(result) ?: "不可达"} · ${elapsed}ms",
                ),
            )
        }
    }

    /**
     * 一次认证请求的收口。异常绝不允许逃出 `viewModelScope`：逃出去就是界面永远转圈，
     * 而用户什么都看不到（实机上「按了登录一直转」的观感就是这么来的）。
     */
    private suspend fun attempt(action: String, call: suspend () -> ApiResult): AuthReport {
        val started = android.os.SystemClock.elapsedRealtime()
        return try {
            val result = withContext(Dispatchers.IO) { call() }
            val elapsed = android.os.SystemClock.elapsedRealtime() - started
            AuthReport(errorText(result), detailOf(result, elapsed))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - started
            AuthReport(
                message = "${action}时发生异常：${t.javaClass.simpleName}",
                detail = "${t.message.orEmpty()} · ${elapsed}ms",
            )
        }
    }

    private suspend fun authCall(action: String, call: suspend () -> ApiResult): Pair<ApiResult, Long> {
        val started = android.os.SystemClock.elapsedRealtime()
        val result = try {
            withContext(Dispatchers.IO) { call() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            ApiResult.TransportError(0, "${action}时发生异常：${t.javaClass.simpleName}", true)
        }
        return result to (android.os.SystemClock.elapsedRealtime() - started)
    }

    private suspend fun runCatchingAuth(call: suspend () -> ApiResult): ApiResult =
        try {
            call()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            ApiResult.TransportError(0, t.message.orEmpty(), true)
        }

    /** 给实机排查看的一行线索：状态码 + 耗时。只在 debug 构建显示。 */
    private fun detailOf(result: ApiResult, elapsedMs: Long): String = when (result) {
        is ApiResult.Success -> "HTTP 200 · ${elapsedMs}ms"
        is ApiResult.BusinessError -> "code ${result.code} · ${elapsedMs}ms"
        is ApiResult.SessionExpired -> "401 · ${elapsedMs}ms"
        is ApiResult.TransportError ->
            if (result.status == 0) "${result.message.ifBlank { "网络错误" }} · ${elapsedMs}ms"
            else "HTTP ${result.status} · ${elapsedMs}ms"
        is ApiResult.ListSuccess -> "rows ${result.rows.size} · ${elapsedMs}ms"
        is ApiResult.State -> "state · ${elapsedMs}ms"
        is ApiResult.Stream -> "stream · ${elapsedMs}ms"
    }

    /** 启动恢复会话卡住时的逃生口：清掉本地凭据，直接回登录页。 */
    fun skipRestore() {
        session.localLogout()
        _stack.value = listOf(Dest.Home)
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
        settings.baseUrl = url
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
        is ApiResult.Success, is ApiResult.ListSuccess, is ApiResult.State, is ApiResult.Stream -> null
        // 空消息绝不能直接显示：空的错误行等于「点了没反应」。
        is ApiResult.BusinessError -> result.message.ifBlank { "服务器返回错误（code=${result.code}）" }
        is ApiResult.SessionExpired -> result.message.ifBlank { "会话已过期，请重新登录" }
        is ApiResult.TransportError -> when {
            result.status == 0 -> transportText(result.message)
            result.status >= 500 -> "服务暂不可用（HTTP ${result.status}）"
            else -> "请求有误（HTTP ${result.status}）"
        }
    }

    /**
     * 网络层异常原样是英文（`failed to connect to /10.0.0.1 …`），直接摆给用户看既不礼貌
     * 也没信息量。这里只挑最常见的几种翻成人话，剩下的原样保留，别把线索吃掉。
     */
    private fun transportText(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return "连不上服务器，请检查网络与服务器地址"
        val lower = text.lowercase()
        return when {
            lower.contains("cleartext") -> "系统禁止明文 HTTP 连接，请换 https:// 地址"
            lower.contains("unknownhost") || lower.contains("unable to resolve") || lower.contains("nodename") ->
                "无法解析服务器地址"
            lower.contains("timeout") || lower.contains("timed out") -> "连接超时，服务器没有响应"
            lower.contains("failed to connect") || lower.contains("econnrefused") || lower.contains("connection refused") ->
                "连不上服务器：端口未开放或被拒绝"
            lower.contains("ssl") || lower.contains("certificate") -> "TLS 握手失败"
            else -> "连不上服务器：$text"
        }
    }
}

/**
 * 一次认证尝试的结论。`message` 非空即失败，直接显示给用户；
 * `detail` 是给实机排查的原始线索（状态码 / 耗时 / 异常类名），只在 debug 构建展示。
 */
data class AuthReport(val message: String?, val detail: String? = null)

/** 「测试连接」的结果。 */
data class ProbeResult(val reachable: Boolean, val text: String)
