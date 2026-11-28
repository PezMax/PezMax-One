package io.github.pezmax.one.ui.component

import io.github.pezmax.one.core.net.ApiResult

/** 一次接口调用给用户看的一句话；成功返回 null。各功能页统一用它，不各自拼错误文案。 */
fun apiErrorText(result: ApiResult): String? = when (result) {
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
