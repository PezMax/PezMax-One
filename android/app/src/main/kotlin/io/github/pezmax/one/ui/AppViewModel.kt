package io.github.pezmax.one.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.data.SessionEvents
import io.github.pezmax.one.data.SessionState
import io.github.pezmax.one.ui.nav.Dest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * toast 内容：页面传已翻译好的文本（[Text]）；外壳自己的事件传码，
 * 由 ToastHost 统一翻译——ViewModel 里拿不到 Strings，不许在这里拼界面文字。
 */
sealed interface AppToast {
    data class Text(val text: String) : AppToast
    data object SessionExpired : AppToast
    data object ServerChanged : AppToast
}

/**
 * 外壳状态：会话生命周期、页面栈、toast。只放「所有功能都要用」的东西。
 *
 * 功能自己的状态放各自的 ViewModel（feature/<功能>/），它们订阅 `SessionRepository.state`，
 * 登录时自己加载、登出时自己清空，不经过这里——这样两个人改两个功能不会撞在同一个文件上。
 * 无 DI 框架，仓库从 [ServiceLocator] 取；与 Ncrust 的做法一致。
 */
class AppViewModel : ViewModel() {
    private val session = ServiceLocator.session

    val sessionState: StateFlow<SessionState> = session.state

    private val _stack = MutableStateFlow<List<Dest>>(listOf(Dest.Home))
    val stack: StateFlow<List<Dest>> = _stack.asStateFlow()

    private val _toast = MutableStateFlow<AppToast?>(null)
    val toast: StateFlow<AppToast?> = _toast.asStateFlow()

    init {
        viewModelScope.launch {
            SessionEvents.expired.collect {
                session.onExpired()
                _stack.value = listOf(Dest.Home)
                _toast.value = AppToast.SessionExpired
            }
        }
        viewModelScope.launch { session.restore() }
        viewModelScope.launch {
            sessionState.collect { state ->
                if (state is SessionState.LoggedIn) session.loadStats()
            }
        }
    }

    // ---------- 页面栈 ----------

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

    // ---------- toast ----------

    /** 页面用的重载：文本必须已经过 Strings 翻译。 */
    fun toast(message: String?) {
        _toast.value = message?.let(AppToast::Text)
    }

    fun clearToast() {
        _toast.value = null
    }

    // ---------- 会话 ----------

    /** 启动恢复会话卡住时的逃生口：清掉本地凭据，直接回登录页。 */
    fun skipRestore() {
        session.localLogout()
        _stack.value = listOf(Dest.Home)
    }

    /** 登出。各功能 ViewModel 看到 LoggedOut 自己清状态（通知、排行、更新）。 */
    fun logout() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { session.logout() }
            _stack.value = listOf(Dest.Home)
        }
    }

    /** 改服务器地址（D13）：保存后清会话并回登录页；旧站点的缓存不再命中。 */
    fun changeServer(url: String) {
        ServiceLocator.settings.baseUrl = url
        session.localLogout()
        _stack.value = listOf(Dest.Home)
        _toast.value = AppToast.ServerChanged
    }
}
