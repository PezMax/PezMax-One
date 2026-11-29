package io.github.pezmax.one.data

import io.github.pezmax.one.core.model.LoginResult
import io.github.pezmax.one.core.model.ProfileStats
import io.github.pezmax.one.core.model.SessionUser
import io.github.pezmax.one.core.model.UserProfile
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.core.net.Endpoints
import io.github.pezmax.one.core.net.PezMaxClient
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 全局「会话失效」事件：HTTP 401 是唯一触发条件（403 不是）。
 * 并发 401 只发一次，界面据此清覆盖层、回登录页并记住当前位置。
 */
object SessionEvents {
    private val _expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val expired: SharedFlow<Unit> = _expired.asSharedFlow()

    fun notifyExpired() {
        _expired.tryEmit(Unit)
    }
}

/**
 * 客户端合成错误的稳定 code（负数，服务端信封不会用）：登录页按码翻译成界面文字，
 * 不显示 message；message 只放机器可读的 slug，留给 debug 诊断行。
 */
object ClientErrors {
    const val LOGIN_MISSING_TOKEN = -101
    const val LOGIN_INFO_CHECK_FAILED = -102
}

sealed interface SessionState {
    data object LoggedOut : SessionState
    data object Restoring : SessionState
    data class LoggedIn(val profile: UserProfile) : SessionState
}

class SessionRepository(
    private val client: PezMaxClient,
    private val settings: AppSettings,
    private val credentials: CredentialStore,
) {
    private val _state = MutableStateFlow<SessionState>(
        if (credentials.token != null) SessionState.Restoring else SessionState.LoggedOut,
    )
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(ProfileStats())
    val stats: StateFlow<ProfileStats> = _stats.asStateFlow()

    /** 启动时恢复会话：有 token 就拉 getInfo；失败按未登录处理，不弹错误。 */
    suspend fun restore() {
        if (credentials.token == null) {
            _state.value = SessionState.LoggedOut
            return
        }
        when (val result = client.get(Endpoints.USER_INFO)) {
            is ApiResult.Success -> {
                val session = SessionUser.fromJson(result.data)
                if (session != null) {
                    bind(session.profile)
                } else {
                    clearLocal()
                }
            }
            is ApiResult.SessionExpired -> clearLocal()
            else -> {
                // 网络抖动不代表登录失效：保留 token，界面按未登录处理但不清凭据。
                _state.value = SessionState.LoggedOut
            }
        }
    }

    suspend fun loadStats() {
        val userId = settings.userId
        if (userId <= 0) return
        val result = client.get(Endpoints.PROFILE_STATS)
        if (result is ApiResult.Success) {
            (result.data as? JsonObject)?.let { _stats.value = ProfileStats.fromJson(it) }
        }
    }

    suspend fun captcha(): ApiResult = client.anonymousCall("GET", Endpoints.CAPTCHA)

    suspend fun login(username: String, password: String, code: String, uuid: String): ApiResult {
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
            put("code", code)
            put("uuid", uuid)
        }
        val result = client.anonymousCall("POST", Endpoints.LOGIN, body)
        if (result is ApiResult.Success) {
            val login = LoginResult.fromJson(result.data)
                ?: return ApiResult.BusinessError(ClientErrors.LOGIN_MISSING_TOKEN, "login_missing_token", false)
            credentials.save(login.token, 0)
            // 登录成功后立即取 userId：`/datum/desktop/*/{userId}` 与会话用户必须一致。
            // 这一步失败不能静默——否则界面停在登录页、一个提示都没有。
            return when (val info = client.get(Endpoints.USER_INFO)) {
                is ApiResult.Success -> {
                    val session = SessionUser.fromJson(info.data)
                    if (session == null) {
                        clearLocal()
                        ApiResult.BusinessError(ClientErrors.LOGIN_INFO_CHECK_FAILED, "login_info_check_failed", false)
                    } else {
                        credentials.save(login.token, session.profile.userId)
                        bind(session.profile)
                        result
                    }
                }
                is ApiResult.SessionExpired -> {
                    clearLocal()
                    info
                }
                is ApiResult.BusinessError -> {
                    clearLocal()
                    info
                }
                is ApiResult.TransportError -> {
                    // 网络抖动：token 可能有效，保留凭据，让用户重试即可。
                    ApiResult.TransportError(info.status, info.message, retryable = true)
                }
                is ApiResult.ListSuccess, is ApiResult.State, is ApiResult.Stream -> {
                    clearLocal()
                    ApiResult.BusinessError(ClientErrors.LOGIN_INFO_CHECK_FAILED, "login_info_check_failed", false)
                }
            }
        }
        return result
    }

    suspend fun register(body: JsonObject): ApiResult = client.anonymousCall("POST", Endpoints.REGISTER, body)

    suspend fun securityQuestions(userName: String, uuid: String, code: String): ApiResult =
        client.anonymousCall(
            method = "GET",
            path = Endpoints.SECURITY_QUESTIONS,
            query = mapOf("userName" to userName, "uuid" to uuid, "code" to code),
        )

    suspend fun resetPassword(body: JsonObject): ApiResult =
        client.anonymousCall("POST", Endpoints.RESET_BY_SECURITY, body)

    suspend fun logout() {
        // 服务端作废失败也要清本地：用户点了登出就该回登录页。
        runCatching { client.post(Endpoints.LOGOUT) }
        clearLocal()
    }

    /** 只清本地（改服务器地址时用），不向旧服务器发登出请求。 */
    fun localLogout() { clearLocal() }

    fun onExpired() {
        clearLocal()
    }

    private fun bind(profile: UserProfile) {
        settings.userId = profile.userId
        settings.userName = profile.userName
        _state.value = SessionState.LoggedIn(profile)
    }

    private fun clearLocal() {
        credentials.clear()
        settings.clearSession()
        _stats.value = ProfileStats()
        _state.value = SessionState.LoggedOut
    }
}

