package io.github.pezmax.one.ui.screen

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.MenuBook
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pezmax.one.BuildConfig
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.auth.AuthValidation
import io.github.pezmax.one.core.auth.LoginDraft
import io.github.pezmax.one.core.auth.RegisterDraft
import io.github.pezmax.one.core.auth.ResetDraft
import io.github.pezmax.one.core.model.CaptchaInfo
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.AuthReport
import io.github.pezmax.one.ui.ProbeResult
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroDialog
import io.github.takahashirinta.kanesumi.controls.MetroDivider
import io.github.takahashirinta.kanesumi.controls.MetroProgressIndicator
import io.github.takahashirinta.kanesumi.controls.MetroResponsiveContent
import io.github.takahashirinta.kanesumi.controls.MetroTabItem
import io.github.takahashirinta.kanesumi.controls.MetroTabRow
import io.github.takahashirinta.kanesumi.controls.MetroTextField
import io.github.takahashirinta.kanesumi.core.insets.metroSystemBarsPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private enum class AuthMode { Login, Register, Reset }

/** 表单区的一条提示：成功也和错误一样占一行，避免「点了没反应」。 */
private data class AuthNotice(val text: String, val error: Boolean = true, val detail: String? = null)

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
fun LoginScreen(app: AppViewModel) {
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
        app.captcha { result ->
            captchaLoading = false
            captcha = (result as? ApiResult.Success)?.data?.let(CaptchaInfo::fromJson)
            captchaError = if (captcha == null) app.errorText(result) ?: strings.captchaFailed else null
        }
    }

    fun submit(call: (onDone: (AuthReport) -> Unit) -> Unit) {
        notice = null
        busy = true
        call { report ->
            busy = false
            if (report.message != null) {
                notice = AuthNotice(report.message, error = true, detail = report.detail)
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
        MetroResponsiveContent(maxWidthDp = 480.dp) {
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
                        selectedTabIndex = mode.ordinal,
                        onTabSelected = { index -> mode = AuthMode.entries[index] },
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
                                        app.login(username, password, code, captcha?.uuid.orEmpty(), done)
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
                            app = app,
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
                            MetroProgressIndicator(sizeDp = 16.dp, strokeDp = 2.dp)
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
                            app.probeServer { result ->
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
                                    ServiceLocator.settings.baseUrl = trimmed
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

@Composable
private fun Wordmark() {
    val strings = LocalStrings.current
    val colors = LocalMetroColors.current
    val typography = LocalMetroTypography.current
    Column {
        MetroText(
            text = strings.appName,
            color = colors.onBackground,
            style = typography.pageHeading,
        )
        Spacer(Modifier.height(6.dp))
        MetroText(
            text = "PEZMAX ONE",
            color = colors.primary,
            style = typography.label.copy(letterSpacing = 3.sp),
        )
        Spacer(Modifier.height(12.dp))
        MetroText(
            text = strings.loginTagline,
            color = colors.onSurfaceVariant,
            style = typography.caption,
        )
    }
}

/** 首屏的三个内容块：Metro 的色块语言，同时把「这应用能干什么」提前交代掉。 */
@Composable
private fun ContentTags() {
    val strings = LocalStrings.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ContentTag(Icons.Filled.Assignment, strings.tagPapers, Modifier.weight(1f))
        ContentTag(Icons.Filled.MenuBook, strings.ebooks, Modifier.weight(1f))
        ContentTag(Icons.Filled.Leaderboard, strings.tagRank, Modifier.weight(1f))
    }
}

@Composable
private fun ContentTag(icon: ImageVector, label: String, modifier: Modifier) {
    val colors = LocalMetroColors.current
    Column(
        modifier = modifier.background(colors.surfaceVariant).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MetroIcon(icon, null, tint = colors.primary, sizeDp = 20.dp)
        Spacer(Modifier.height(8.dp))
        MetroText(text = label, color = colors.onSurface, style = LocalMetroTypography.current.caption)
    }
}

@Composable
private fun NoticeBlock(notice: AuthNotice) {
    val colors = LocalMetroColors.current
    val typography = LocalMetroTypography.current
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(colors.surfaceVariant),
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(if (notice.error) colors.primary else colors.divider),
            )
            MetroText(
                text = notice.text,
                color = if (notice.error) colors.primary else colors.onSurface,
                style = typography.body,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        // debug 构建才显示：实机上出问题时，这一行就是唯一能说清「卡在哪一步」的线索。
        if (BuildConfig.DEBUG && notice.detail != null) {
            Spacer(Modifier.height(6.dp))
            MetroText(
                text = "${LocalStrings.current.diagnostic}：${notice.detail}",
                color = colors.onSurfaceVariant,
                style = typography.label,
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    MetroText(
        text = text,
        color = LocalMetroColors.current.onSurfaceVariant,
        style = LocalMetroTypography.current.label.copy(letterSpacing = 1.sp),
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun AuthField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    password: Boolean = false,
) {
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(label)
        MetroTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun CaptchaBlock(
    captcha: CaptchaInfo?,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
) {
    val strings = LocalStrings.current
    Row(verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            FieldLabel(strings.captcha)
            MetroTextField(
                value = code,
                onValueChange = onCodeChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        CaptchaImage(captcha, loading, error, onRefresh)
    }
}

@Composable
private fun CaptchaImage(captcha: CaptchaInfo?, loading: Boolean, error: String?, onRefresh: () -> Unit) {
    val strings = LocalStrings.current
    val colors = LocalMetroColors.current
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
            .size(width = 96.dp, height = 48.dp)
            .background(colors.surfaceVariant)
            .clickable(onClick = onRefresh),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(bitmap = bitmap, contentDescription = strings.captcha, modifier = Modifier.fillMaxSize())
            loading -> MetroProgressIndicator(sizeDp = 16.dp, strokeDp = 2.dp)
            else -> MetroText(
                // 96dp 宽的格子里放不下整句失败原因，失败时只给「重试」，原因留给提交后的提示行。
                text = if (error == null) strings.captchaRefresh else strings.retry,
                color = colors.onSurfaceVariant,
                style = LocalMetroTypography.current.label,
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun LoginForm(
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
private fun RegisterForm(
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
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = answers[index],
            onValueChange = { value -> answers = answers.toMutableList().also { it[index] = value } },
            singleLine = true,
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
private fun ResetForm(
    app: AppViewModel,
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
                            setNotice(AuthNotice(app.errorText(result) ?: strings.requestFailed))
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
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(4.dp))
        AuthField(strings.newPassword, newPassword, { newPassword = it }, password = true)
        Spacer(Modifier.height(12.dp))
        AuthField(strings.confirmPassword, confirm, { confirm = it }, password = true)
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

/**
 * 底部固定的服务器区：地址可点改，「测试连接」当连通性探针用。
 * 手机连不上服务器时，这一行能在输账号之前就把原因说清楚。
 */
@Composable
private fun ServerFooter(
    probe: ProbeResult?,
    probing: Boolean,
    onProbe: () -> Unit,
    onOpenDialog: () -> Unit,
) {
    val strings = LocalStrings.current
    val colors = LocalMetroColors.current
    val typography = LocalMetroTypography.current
    Column(Modifier.fillMaxWidth().background(colors.surface)) {
        MetroDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).clickable(onClick = onOpenDialog)) {
                MetroText(text = strings.server, color = colors.onSurfaceVariant, style = typography.label)
                Spacer(Modifier.height(2.dp))
                MetroText(
                    text = ServiceLocator.settings.baseUrl,
                    color = colors.onSurface,
                    style = typography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            MetroButton(
                text = if (probing) strings.checking else strings.connectTest,
                onClick = onProbe,
                enabled = !probing,
                containerColor = colors.surfaceVariant,
                contentColor = colors.onSurface,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                textStyle = typography.caption,
            )
        }
        probe?.let {
            MetroText(
                text = it.text,
                color = if (it.reachable) colors.primary else colors.onSurfaceVariant,
                style = typography.label,
                maxLines = 2,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp),
            )
        }
    }
}
