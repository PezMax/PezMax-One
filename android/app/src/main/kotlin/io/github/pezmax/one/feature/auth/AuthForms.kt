package io.github.pezmax.one.feature.auth

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.core.auth.AuthValidation
import io.github.pezmax.one.core.auth.RegisterDraft
import io.github.pezmax.one.core.auth.ResetDraft
import io.github.pezmax.one.core.model.CaptchaInfo
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroTextField
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import io.github.pezmax.one.ui.component.apiErrorText

@Composable
internal fun LoginForm(
    busy: Boolean,
    captcha: CaptchaInfo?,
    captchaLoading: Boolean,
    captchaError: String?,
    onRefreshCaptcha: () -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    onSubmit: (String, String) -> Unit,
) {
    val strings = LocalStrings.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AuthField(strings.username, username, { username = it })
    Spacer(Modifier.height(14.dp))
    AuthField(strings.password, password, { password = it }, password = true)
    Spacer(Modifier.height(14.dp))
    CaptchaBlock(captcha, captchaLoading, captchaError, onRefreshCaptcha, code, onCodeChange)
    Spacer(Modifier.height(20.dp))
    MetroButton(
        kind = MetroButtonKind.Accent,
        text = if (busy) strings.loggingIn else strings.login,
        onClick = { onSubmit(username, password) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 15.dp),
        textStyle = LocalMetroTypography.current.titleMedium,
    )
}

@Composable
internal fun RegisterForm(
    busy: Boolean,
    captcha: CaptchaInfo?,
    captchaLoading: Boolean,
    captchaError: String?,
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

    AuthField(strings.username, username, { username = it })
    Spacer(Modifier.height(12.dp))
    AuthField(strings.password, password, { password = it }, password = true)
    Spacer(Modifier.height(12.dp))
    AuthField(strings.confirmPassword, confirm, { confirm = it }, password = true)
    Spacer(Modifier.height(20.dp))
    FieldLabel(strings.securityQuestion)
    repeat(3) { index ->
        MetroTextField(
            value = questions[index],
            onValueChange = { value -> questions = questions.toMutableList().also { it[index] = value } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = answers[index],
            onValueChange = { value -> answers = answers.toMutableList().also { it[index] = value } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(10.dp))
    }
    Spacer(Modifier.height(6.dp))
    CaptchaBlock(captcha, captchaLoading, captchaError, onRefreshCaptcha, code, onCodeChange)
    Spacer(Modifier.height(20.dp))
    MetroButton(
        kind = MetroButtonKind.Accent,
        text = if (busy) strings.registering else strings.register,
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
        contentPadding = PaddingValues(vertical = 15.dp),
        textStyle = LocalMetroTypography.current.titleMedium,
    )
}

@Composable
internal fun ResetForm(
    auth: AuthViewModel,
    busy: Boolean,
    captcha: CaptchaInfo?,
    captchaLoading: Boolean,
    captchaError: String?,
    onRefreshCaptcha: () -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    setBusy: (Boolean) -> Unit,
    setNotice: (AuthNotice?) -> Unit,
) {
    val strings = LocalStrings.current
    var step by remember { mutableIntStateOf(1) }
    var username by remember { mutableStateOf("") }
    var questions by remember { mutableStateOf<List<String>>(emptyList()) }
    var answers by remember { mutableStateOf(List(3) { "" }) }
    var newPassword by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    if (step == 1) {
        AuthField(strings.username, username, { username = it })
        Spacer(Modifier.height(14.dp))
        CaptchaBlock(captcha, captchaLoading, captchaError, onRefreshCaptcha, code, onCodeChange)
        Spacer(Modifier.height(20.dp))
        MetroButton(
            kind = MetroButtonKind.Accent,
            text = strings.next,
            onClick = {
                setBusy(true)
                setNotice(null)
                auth.securityQuestions(username, captcha?.uuid.orEmpty(), code) { result ->
                    setBusy(false)
                    when (result) {
                        is ApiResult.Success -> {
                            questions = (result.data as? JsonArray)?.mapNotNull { row ->
                                (row as? JsonObject)?.get("question")?.let { (it as? JsonPrimitive)?.content }
                            }?.takeIf { it.isNotEmpty() } ?: listOf("母亲的姓名？", "第一所学校？", "最喜欢的城市？")
                            step = 2
                        }
                        else -> {
                            setNotice(AuthNotice(apiErrorText(result) ?: strings.requestFailed))
                            onRefreshCaptcha()
                        }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 15.dp),
            textStyle = LocalMetroTypography.current.titleMedium,
        )
    } else {
        questions.forEachIndexed { index, question ->
            MetroText(
                text = question,
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.body,
            )
            Spacer(Modifier.height(6.dp))
            MetroTextField(
                value = answers.getOrElse(index) { "" },
                onValueChange = { value -> answers = answers.toMutableList().also { it[index] = value } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(4.dp))
        AuthField(strings.newPassword, newPassword, { newPassword = it }, password = true)
        Spacer(Modifier.height(12.dp))
        AuthField(strings.confirmPassword, confirm, { confirm = it }, password = true, imeAction = ImeAction.Done)
        Spacer(Modifier.height(20.dp))
        MetroButton(
            kind = MetroButtonKind.Accent,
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
                    setNotice(AuthNotice(localError))
                    return@MetroButton
                }
                setBusy(true)
                setNotice(null)
                auth.resetPassword(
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
                ) { report ->
                    setBusy(false)
                    if (report.message == null) {
                        setNotice(AuthNotice(strings.resetSuccess, error = false))
                        step = 1
                    } else {
                        setNotice(AuthNotice(report.message, error = true, detail = report.detail))
                    }
                    onRefreshCaptcha()
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 15.dp),
            textStyle = LocalMetroTypography.current.titleMedium,
        )
    }
}
