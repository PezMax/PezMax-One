package io.github.pezmax.one.ui.screen

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.auth.AuthValidation
import io.github.pezmax.one.core.auth.RegisterDraft
import io.github.pezmax.one.core.auth.ResetDraft
import io.github.pezmax.one.core.model.CaptchaInfo
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroDialog
import io.github.takahashirinta.kanesumi.controls.MetroProgressIndicator
import io.github.takahashirinta.kanesumi.controls.MetroResponsiveContent
import io.github.takahashirinta.kanesumi.controls.MetroTabItem
import io.github.takahashirinta.kanesumi.controls.MetroTabRow
import io.github.takahashirinta.kanesumi.controls.MetroTextField
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private enum class AuthMode { Login, Register, Reset }

/**
 * 登录 / 注册 / 两步找回。客户端先按 [AuthValidation] 拦一遍，文案与上游逐字一致；
 * 验证码一次性：任何一次提交（失败也算）之后都要换图（auth.md §1）。
 */
@Composable
fun LoginScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    var mode by remember { mutableStateOf(AuthMode.Login) }
    var captcha by remember { mutableStateOf<CaptchaInfo?>(null) }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun refreshCaptcha() {
        captcha = null
        app.captcha { captcha = it }
    }

    LaunchedEffect(mode) { refreshCaptcha() }

    Box(Modifier.fillMaxSize().background(LocalMetroColors.current.background)) {
        MetroResponsiveContent(maxWidthDp = 420.dp) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
            ) {
                MetroText(
                    text = strings.appName,
                    color = LocalMetroColors.current.onBackground,
                    style = LocalMetroTypography.current.pageHeading,
                )
                MetroText(
                    text = strings.aboutText,
                    color = LocalMetroColors.current.onSurfaceVariant,
                    style = LocalMetroTypography.current.caption,
                )
                Spacer(Modifier.height(24.dp))
                MetroTabRow(
                    items = listOf(MetroTabItem(strings.login), MetroTabItem(strings.register), MetroTabItem(strings.forgotPassword)),
                    selectedTabIndex = mode.ordinal,
                    onTabSelected = { index ->
                        mode = AuthMode.entries[index]
                        error = null
                    },
                )
                Spacer(Modifier.height(16.dp))

                // 错误放在表单上方：实机上键盘弹起会盖住按钮下方的提示，看起来像「点了没反应」。
                error?.let {
                    MetroText(
                        text = it,
                        color = LocalMetroColors.current.primary,
                        style = LocalMetroTypography.current.body,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }

                when (mode) {
                    AuthMode.Login -> LoginForm(
                        busy = busy,
                        captcha = captcha,
                        onRefreshCaptcha = ::refreshCaptcha,
                        code = code,
                        onCodeChange = { code = it },
                        onSubmit = { username, password ->
                            error = null
                            busy = true
                            app.login(username, password, code, captcha?.uuid.orEmpty()) { message ->
                                busy = false
                                if (message != null) {
                                    error = message
                                    code = ""
                                    refreshCaptcha()
                                }
                            }
                        },
                    )

                    AuthMode.Register -> RegisterForm(
                        busy = busy,
                        captcha = captcha,
                        onRefreshCaptcha = ::refreshCaptcha,
                        code = code,
                        onCodeChange = { code = it },
                        onSubmit = { draft ->
                            val localError = AuthValidation.validateRegister(draft.copy(code = code, uuid = captcha?.uuid.orEmpty()))
                            if (localError != null) {
                                error = localError
                            } else {
                                error = null
                                busy = true
                                app.register(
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
                                ) { message ->
                                    busy = false
                                    if (message == null) {
                                        error = strings.registerSuccess
                                        mode = AuthMode.Login
                                    } else {
                                        error = message
                                    }
                                    code = ""
                                    refreshCaptcha()
                                }
                            }
                        },
                    )

                    AuthMode.Reset -> ResetForm(
                        app = app,
                        busy = busy,
                        captcha = captcha,
                        onRefreshCaptcha = ::refreshCaptcha,
                        code = code,
                        onCodeChange = { code = it },
                        setBusy = { busy = it },
                        setError = { error = it },
                    )
                }

                if (busy) {
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MetroProgressIndicator() }
                }
                Spacer(Modifier.height(32.dp))
                var serverDialog by remember { mutableStateOf(false) }
                MetroText(
                    text = "服务器：${ServiceLocator.settings.baseUrl}（点此修改）",
                    color = LocalMetroColors.current.onSurfaceVariant,
                    style = LocalMetroTypography.current.label,
                    modifier = Modifier.clickable { serverDialog = true },
                )
                if (serverDialog) {
                    var serverText by remember { mutableStateOf(ServiceLocator.settings.baseUrl) }
                    MetroDialog(onDismissRequest = { serverDialog = false }) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            MetroText(
                                text = strings.server,
                                color = LocalMetroColors.current.onSurface,
                                style = LocalMetroTypography.current.title,
                            )
                            Spacer(Modifier.height(12.dp))
                            MetroTextField(
                                value = serverText,
                                onValueChange = { serverText = it },
                                placeholder = strings.serverHint,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                MetroButton(
                                    text = strings.confirm,
                                    onClick = {
                                        val trimmed = serverText.trim().trimEnd('/')
                                        if (trimmed.isNotBlank()) {
                                            ServiceLocator.settings.baseUrl = trimmed
                                            error = null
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
    }
}

@Composable
private fun CaptchaBlock(
    captcha: CaptchaInfo?,
    onRefresh: () -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
) {
    val strings = LocalStrings.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        MetroTextField(
            value = code,
            onValueChange = onCodeChange,
            placeholder = strings.captcha,
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        CaptchaImage(captcha, onRefresh)
    }
}

@Composable
private fun CaptchaImage(captcha: CaptchaInfo?, onRefresh: () -> Unit) {
    val bitmap = remember(captcha?.img) {
        captcha?.img?.takeIf { it.isNotBlank() }?.let {
            runCatching {
                val bytes = Base64.decode(it, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .size(width = 96.dp, height = 40.dp)
            .background(LocalMetroColors.current.surfaceVariant)
            .clickable(onClick = onRefresh),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = "验证码", modifier = Modifier.fillMaxSize())
        } else {
            MetroText(
                text = "换一张",
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.label,
            )
        }
    }
}

@Composable
private fun LoginForm(
    busy: Boolean,
    captcha: CaptchaInfo?,
    onRefreshCaptcha: () -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    onSubmit: (String, String) -> Unit,
) {
    val strings = LocalStrings.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    MetroTextField(username, { username = it }, placeholder = strings.username, singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    MetroTextField(
        value = password,
        onValueChange = { password = it },
        placeholder = strings.password,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    CaptchaBlock(captcha, onRefreshCaptcha, code, onCodeChange)
    Spacer(Modifier.height(16.dp))
    MetroButton(
        text = strings.login,
        onClick = { onSubmit(username, password) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RegisterForm(
    busy: Boolean,
    captcha: CaptchaInfo?,
    onRefreshCaptcha: () -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    onSubmit: (RegisterDraft) -> Unit,
) {
    val strings = LocalStrings.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    // 必须是 State：mutableListOf 的赋值不会触发重组，输入框会一直显示 placeholder
    // 而列表里其实已经有值——实机上「注册填不进密保答案」就是这么来的。
    var questions by remember {
        mutableStateOf(listOf("母亲的姓名？", "第一所学校？", "最喜欢的城市？"))
    }
    var answers by remember { mutableStateOf(List(3) { "" }) }

    MetroTextField(username, { username = it }, placeholder = strings.username, singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    MetroTextField(password, { password = it }, placeholder = strings.password, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    MetroTextField(confirm, { confirm = it }, placeholder = strings.confirmPassword, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(16.dp))
    repeat(3) { index ->
        MetroTextField(
            value = questions[index],
            onValueChange = { value -> questions = questions.toMutableList().also { it[index] = value } },
            placeholder = "${strings.securityQuestion} ${index + 1}",
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = answers[index],
            onValueChange = { value -> answers = answers.toMutableList().also { it[index] = value } },
            placeholder = "${strings.securityAnswer} ${index + 1}",
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
    }
    CaptchaBlock(captcha, onRefreshCaptcha, code, onCodeChange)
    Spacer(Modifier.height(16.dp))
    MetroButton(
        text = strings.register,
        onClick = {
            onSubmit(
                RegisterDraft(
                    username = username,
                    password = password,
                    confirmPassword = confirm,
                    securityQuestionOne = questions[0],
                    securityQuestionTwo = questions[1],
                    securityQuestionThree = questions[2],
                    securityAnswerOne = answers[0],
                    securityAnswerTwo = answers[1],
                    securityAnswerThree = answers[2],
                ),
            )
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ResetForm(
    app: AppViewModel,
    busy: Boolean,
    captcha: CaptchaInfo?,
    onRefreshCaptcha: () -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    setBusy: (Boolean) -> Unit,
    setError: (String?) -> Unit,
) {
    val strings = LocalStrings.current
    var step by remember { mutableIntStateOf(1) }
    var username by remember { mutableStateOf("") }
    var questions by remember { mutableStateOf<List<String>>(emptyList()) }
    var answers by remember { mutableStateOf(List(3) { "" }) }
    var newPassword by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    if (step == 1) {
        MetroTextField(username, { username = it }, placeholder = strings.username, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        CaptchaBlock(captcha, onRefreshCaptcha, code, onCodeChange)
        Spacer(Modifier.height(16.dp))
        MetroButton(
            text = strings.next,
            onClick = {
                setBusy(true)
                setError(null)
                app.securityQuestions(username, captcha?.uuid.orEmpty(), code) { result ->
                    setBusy(false)
                    when (result) {
                        is ApiResult.Success -> {
                            questions = (result.data as? JsonArray)?.mapNotNull { row ->
                                (row as? JsonObject)?.get("question")?.let { (it as? JsonPrimitive)?.content }
                            }?.takeIf { it.isNotEmpty() } ?: listOf("母亲的姓名？", "第一所学校？", "最喜欢的城市？")
                            step = 2
                        }
                        else -> {
                            setError(app.errorText(result) ?: strings.requestFailed)
                            onRefreshCaptcha()
                        }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        questions.forEachIndexed { index, question ->
            MetroText(question, color = LocalMetroColors.current.onSurfaceVariant, style = LocalMetroTypography.current.body)
            Spacer(Modifier.height(4.dp))
            MetroTextField(
                value = answers.getOrElse(index) { "" },
                onValueChange = { value -> answers = answers.toMutableList().also { it[index] = value } },
                placeholder = strings.securityAnswer,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        MetroTextField(newPassword, { newPassword = it }, placeholder = strings.newPassword, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        MetroTextField(confirm, { confirm = it }, placeholder = strings.confirmPassword, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        MetroButton(
            text = strings.confirm,
            onClick = {
                val draft = ResetDraft(
                    username = username,
                    code = code,
                    uuid = captcha?.uuid.orEmpty(),
                    securityAnswerOne = answers[0],
                    securityAnswerTwo = answers[1],
                    securityAnswerThree = answers[2],
                    newPassword = newPassword,
                    confirmPassword = confirm,
                )
                val localError = AuthValidation.validateReset(draft)
                if (localError != null) {
                    setError(localError)
                    return@MetroButton
                }
                setBusy(true)
                app.resetPassword(
                    buildJsonObject {
                        put("username", username)
                        put("code", code)
                        put("uuid", captcha?.uuid.orEmpty())
                        put("securityAnswerOne", answers[0])
                        put("securityAnswerTwo", answers[1])
                        put("securityAnswerThree", answers[2])
                        put("newPassword", newPassword)
                        put("confirmPassword", confirm)
                    },
                ) { message ->
                    setBusy(false)
                    if (message == null) {
                        setError(strings.resetSuccess)
                        step = 1
                    } else {
                        setError(message)
                    }
                    onRefreshCaptcha()
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}



