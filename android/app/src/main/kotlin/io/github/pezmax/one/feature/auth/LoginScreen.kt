package io.github.pezmax.one.feature.auth

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.auth.AuthValidation
import io.github.pezmax.one.core.auth.LoginDraft
import io.github.pezmax.one.core.model.CaptchaInfo
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.data.ClientErrors
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.pezmax.one.ui.i18n.Strings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroDialog
import io.github.takahashirinta.kanesumi.controls.MetroProgressIndicator
import io.github.takahashirinta.kanesumi.controls.MetroResponsiveContent
import io.github.takahashirinta.kanesumi.controls.MetroTabItem
import io.github.takahashirinta.kanesumi.controls.MetroTabRow
import io.github.takahashirinta.kanesumi.controls.MetroTextField
import io.github.takahashirinta.kanesumi.core.insets.metroSystemBarsPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pezmax.one.ui.component.apiErrorText

private enum class AuthMode { Login, Register, Reset }

/** 表单区的一条提示：成功也和错误一样占一行，避免「点了没反应」。 */
internal data class AuthNotice(val text: String, val error: Boolean = true, val detail: String? = null)

/** 数据层合成错误的翻译（负数 code，见 SessionRepository.ClientErrors）；未知码回落原始文案。 */
private fun clientErrorText(code: Int?, fallback: String, strings: Strings): String =
    when (code) {
        ClientErrors.LOGIN_MISSING_TOKEN -> strings.loginMissingToken
        ClientErrors.LOGIN_INFO_CHECK_FAILED -> strings.loginInfoCheckFailed
        else -> fallback
    }

/**
 * 登录 / 注册 / 两步找回。
 *
 * 构图按 Kanesumi 的「大字标 + 色块 + 直角 + 单一强调色」排：顶部 3dp 强调色条起手，
 * 字标下面跟一行内容标签块，再往下才是表单。之前一屏全是输入框 + 一个按钮，
 * 既没有层次也不像 Metro 应用的首屏。
 *
 * 交互约定：
 * - 验证码一次性，任何一次提交（失败也算）之后换图（auth.md §1）；
 * - 错误放表单上方，键盘弹起也看得见；
 * - 任何提交都必须有终局：异常、超时、空消息都要落到一行可见的提示，
 *   绝不允许「一直转圈」（这是实机上「按了登录进不去」的观感来源）。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(app: AppViewModel, auth: AuthViewModel = viewModel()) {
    val strings = LocalStrings.current
    val colors = LocalMetroColors.current
    val typography = LocalMetroTypography.current

    var mode by remember { mutableStateOf(AuthMode.Login) }
    var captcha by remember { mutableStateOf<CaptchaInfo?>(null) }
    var captchaError by remember { mutableStateOf<String?>(null) }
    var captchaLoading by remember { mutableStateOf(true) }
    var code by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<AuthNotice?>(null) }
    var busy by remember { mutableStateOf(false) }
    var elapsed by remember { mutableIntStateOf(0) }
    var serverDialog by remember { mutableStateOf(false) }
    var probe by remember { mutableStateOf<ProbeResult?>(null) }
    var probing by remember { mutableStateOf(false) }

    fun refreshCaptcha() {
        captcha = null
        captchaError = null
        captchaLoading = true
        auth.captcha { result ->
            captchaLoading = false
            captcha = (result as? ApiResult.Success)?.data?.let(CaptchaInfo::fromJson)
            captchaError = if (captcha == null) apiErrorText(result) ?: strings.captchaFailed else null
        }
    }

    fun submit(call: (onDone: (AuthReport) -> Unit) -> Unit) {
        notice = null
        busy = true
        call { report ->
            busy = false
            val message = report.message
            if (message != null) {
                // 数据层合成错误按码翻译（SessionRepository.ClientErrors），未知码回落原始 message。
                notice = AuthNotice(
                    clientErrorText(report.clientCode, message, strings),
                    error = true,
                    detail = report.detail,
                )
                code = ""
                refreshCaptcha()
            }
        }
    }

    LaunchedEffect(mode) {
        notice = null
        refreshCaptcha()
    }

    // 等待秒数：只有界面知道这次请求等了多久，用户看到数字在走才不会以为卡死。
    LaunchedEffect(busy) {
        if (!busy) {
            elapsed = 0
            return@LaunchedEffect
        }
        val start = SystemClock.elapsedRealtime()
        while (true) {
            elapsed = ((SystemClock.elapsedRealtime() - start) / 1000).toInt()
            kotlinx.coroutines.delay(500)
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        MetroResponsiveContent(maxWidth = 480.dp) {
            Column(
                Modifier
                    .fillMaxSize()
                    .metroSystemBarsPadding()
                    .imePadding(),
            ) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(colors.primary))

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp),
                ) {
                    Spacer(Modifier.height(28.dp))
                    // 键盘弹起时收掉字标与内容块：打字时它们帮不上忙，还会把「登录」顶出屏幕。
                    if (!WindowInsets.isImeVisible) {
                        Wordmark()
                        Spacer(Modifier.height(20.dp))
                        ContentTags()
                        Spacer(Modifier.height(28.dp))
                    }

                    MetroTabRow(
                        items = listOf(
                            MetroTabItem(strings.login),
                            MetroTabItem(strings.register),
                            MetroTabItem(strings.forgotPassword),
                        ),
                        selectedIndex = mode.ordinal,
                        onSelect = { index -> mode = AuthMode.entries[index] },
                    )
                    Spacer(Modifier.height(20.dp))

                    notice?.let { current ->
                        NoticeBlock(current)
                        Spacer(Modifier.height(16.dp))
                    }

                    when (mode) {
                        AuthMode.Login -> LoginForm(
                            busy = busy,
                            captcha = captcha,
                            captchaLoading = captchaLoading,
                            captchaError = captchaError,
                            onRefreshCaptcha = ::refreshCaptcha,
                            code = code,
                            onCodeChange = { code = it },
                            onSubmit = { username, password ->
                                val localError = AuthValidation.validateLogin(LoginDraft(username, password))
                                when {
                                    localError != null -> notice = AuthNotice(localError)
                                    captcha == null -> notice = AuthNotice(captchaError ?: strings.captchaFailed)
                                    code.isBlank() -> notice = AuthNotice(AuthValidation.ERR_CAPTCHA)
                                    else -> submit { done ->
                                        auth.login(username, password, code, captcha?.uuid.orEmpty(), done)
                                    }
                                }
                            },
                        )

                        AuthMode.Register -> RegisterForm(
                            busy = busy,
                            captcha = captcha,
                            captchaLoading = captchaLoading,
                            captchaError = captchaError,
                            onRefreshCaptcha = ::refreshCaptcha,
                            code = code,
                            onCodeChange = { code = it },
                            onSubmit = { draft ->
                                val localError = AuthValidation.validateRegister(
                                    draft.copy(code = code, uuid = captcha?.uuid.orEmpty()),
                                )
                                if (localError != null) {
                                    notice = AuthNotice(localError)
                                } else {
                                    notice = null
                                    busy = true
                                    auth.register(
                                        buildJsonObject {
                                            put("username", draft.username.trim())
                                            put("password", draft.password)
                                            put("confirmPassword", draft.confirmPassword)
                                            put("securityQuestionOne", draft.securityQuestionOne)
                                            put("securityQuestionTwo", draft.securityQuestionTwo)
                                            put("securityQuestionThree", draft.securityQuestionThree)
                                            put("securityAnswerOne", draft.securityAnswerOne)
                                            put("securityAnswerTwo", draft.securityAnswerTwo)
                                            put("securityAnswerThree", draft.securityAnswerThree)
                                            put("avatar", draft.avatar)
                                            put("code", code)
                                            put("uuid", captcha?.uuid.orEmpty())
                                        },
                                    ) { report ->
                                        busy = false
                                        if (report.message == null) {
                                            notice = AuthNotice(strings.registerSuccess, error = false)
                                            mode = AuthMode.Login
                                        } else {
                                            notice = AuthNotice(report.message, error = true, detail = report.detail)
                                        }
                                        code = ""
                                        refreshCaptcha()
                                    }
                                }
                            },
                        )

                        AuthMode.Reset -> ResetForm(
                            auth = auth,
                            busy = busy,
                            captcha = captcha,
                            captchaLoading = captchaLoading,
                            captchaError = captchaError,
                            onRefreshCaptcha = ::refreshCaptcha,
                            code = code,
                            onCodeChange = { code = it },
                            setBusy = { busy = it },
                            setNotice = { notice = it },
                        )
                    }

                    if (busy) {
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MetroProgressIndicator(size = 16.dp, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            MetroText(
                                text = strings.waiting.format(elapsed),
                                color = colors.onSurfaceVariant,
                                style = typography.caption,
                            )
                        }
                        if (elapsed >= 20) {
                            Spacer(Modifier.height(8.dp))
                            MetroText(text = strings.slowHint, color = colors.primary, style = typography.caption)
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                }

                // 键盘弹起时收起服务器区：它不是此刻要做的事，还会把「登录」挤到屏幕外。
                if (!WindowInsets.isImeVisible) {
                    ServerFooter(
                        probe = probe,
                        probing = probing,
                        onProbe = {
                            probing = true
                            probe = null
                            auth.probeServer { result ->
                                probing = false
                                probe = result
                            }
                        },
                        onOpenDialog = { serverDialog = true },
                    )
                }
            }
        }

        if (serverDialog) {
            var serverText by remember { mutableStateOf(ServiceLocator.settings.baseUrl) }
            MetroDialog(onDismissRequest = { serverDialog = false }) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    MetroText(
                        text = strings.server,
                        color = colors.onSurface,
                        style = typography.title,
                    )
                    Spacer(Modifier.height(4.dp))
                    MetroText(
                        text = strings.serverHint,
                        color = colors.onSurfaceVariant,
                        style = typography.caption,
                    )
                    Spacer(Modifier.height(12.dp))
                    MetroTextField(
                        value = serverText,
                        onValueChange = { serverText = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        MetroButton(
                            text = strings.cancel,
                            onClick = { serverDialog = false },
                            containerColor = colors.surfaceVariant,
                            contentColor = colors.onSurface,
                        )
                        Spacer(Modifier.width(8.dp))
                        MetroButton(
                            kind = MetroButtonKind.Accent,
                            text = strings.confirm,
                            onClick = {
                                val trimmed = serverText.trim().trimEnd('/')
                                if (trimmed.isNotBlank()) {
                                    app.changeServer(trimmed)
                                    notice = null
                                    probe = null
                                    code = ""
                                    refreshCaptcha()
                                }
                                serverDialog = false
                            },
                        )
                    }
                }
            }
        }
    }
}
