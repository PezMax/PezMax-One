package io.github.pezmax.one.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.ui.component.apiErrorText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * 账号功能：验证码、登录、注册、两步找回、测试连接。
 * 登录成功后的会话切换由 SessionRepository 发 SessionState，根层自己会切到外壳，这里不碰页面栈。
 */
class AuthViewModel : ViewModel() {
    private val session = ServiceLocator.session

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
                    text = if (reachable) "可达 · ${elapsed}ms" else "${apiErrorText(result) ?: "不可达"} · ${elapsed}ms",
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
            AuthReport(apiErrorText(result), detailOf(result, elapsed), clientCodeOf(result))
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

    /** 客户端合成错误的稳定 code（负数，见 SessionRepository.ClientErrors）；页面按码翻译。 */
    private fun clientCodeOf(result: ApiResult): Int? =
        (result as? ApiResult.BusinessError)?.code?.takeIf { it < 0 }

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
}

/**
 * 一次认证尝试的结论。`message` 非空即失败，直接显示给用户；`clientCode` 非空时
 * 页面优先按码翻译（见 SessionRepository.ClientErrors），不显示原始 message；
 * `detail` 是给实机排查的原始线索（状态码 / 耗时 / 异常类名），只在 debug 构建展示。
 */
data class AuthReport(val message: String?, val detail: String? = null, val clientCode: Int? = null)

/** 「测试连接」的结果。 */
data class ProbeResult(val reachable: Boolean, val text: String)
