package io.github.pezmax.one.feature.auth

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pezmax.one.BuildConfig
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.model.CaptchaInfo
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroDivider
import io.github.takahashirinta.kanesumi.controls.MetroProgressIndicator
import io.github.takahashirinta.kanesumi.controls.MetroTextField
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText

@Composable
internal fun Wordmark() {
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
internal fun ContentTags() {
    val strings = LocalStrings.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ContentTag(Icons.AutoMirrored.Filled.Assignment, strings.tagPapers, Modifier.weight(1f))
        ContentTag(Icons.AutoMirrored.Filled.MenuBook, strings.ebooks, Modifier.weight(1f))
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
internal fun NoticeBlock(notice: AuthNotice) {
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
internal fun FieldLabel(text: String) {
    MetroText(
        text = text,
        color = LocalMetroColors.current.onSurfaceVariant,
        style = LocalMetroTypography.current.label.copy(letterSpacing = 1.sp),
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
internal fun AuthField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    password: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
) {
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(label)
        MetroTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
                imeAction = imeAction,
            ),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        )
    }
}

@Composable
internal fun CaptchaBlock(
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
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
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

/**
 * 底部固定的服务器区：地址可点改，「测试连接」当连通性探针用。
 * 手机连不上服务器时，这一行能在输账号之前就把原因说清楚。
 */
@Composable
internal fun ServerFooter(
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
