package io.github.pezmax.one.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.update.UpdateInfo
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.pezmax.one.ui.theme.AccentPresets
import io.github.pezmax.one.ui.theme.AppearanceState
import io.github.pezmax.one.ui.theme.accentColor
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroDivider
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.controls.MetroSwitch
import io.github.takahashirinta.kanesumi.controls.MetroTextField
import io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pezmax.one.BuildConfig

/**
 * 设置：服务器地址（改后清会话，D13）、强调色（D11 五色）、深浅色、更新镜像（D12）、
 * 缓存、关于与更新检查。所有值都是唯一来源：版本读 BuildConfig，不写死常量。
 *
 * 构图按「分组标题 + 一块连着的设置行」排：行与行之间只隔 1dp 分隔线，动作贴右，
 * 不在页面左侧堆一串大小不一的按钮——那是之前最不像 Metro 的地方。
 */
@Composable
fun SettingsScreen(app: AppViewModel, updater: UpdateViewModel = viewModel()) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = ServiceLocator.settings
    var server by remember { mutableStateOf(settings.baseUrl) }
    var mirrorBase by remember { mutableStateOf(settings.mirrorBase) }
    var mirrorEnabled by remember { mutableStateOf(settings.mirrorEnabled) }
    val accent by AppearanceState.accent.collectAsState()
    val themeMode by AppearanceState.themeMode.collectAsState()
    var cacheSize by remember { mutableStateOf(ServiceLocator.localStore.cacheSizeBytes()) }
    val update by updater.update.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    val bottomInset = bottomOverlayPadding().calculateBottomPadding()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        MetroAppBar(
            title = strings.settings,
            navigationIcon = {
                MetroIconButton(onClick = app::back) {
                    MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
                }
            },
        )

        SectionHeader(strings.server)
        SettingGroup {
            MetroTextField(
                value = server,
                onValueChange = { server = it },
                placeholder = strings.serverHint,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            )
            GroupDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                MetroButton(
                    kind = MetroButtonKind.Accent,
                    text = strings.confirm,
                    onClick = {
                        val trimmed = server.trim().trimEnd('/')
                        if (trimmed.isNotBlank() && trimmed != settings.baseUrl) {
                            app.changeServer(trimmed)
                        } else {
                            app.toast(strings.serverChanged)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    textStyle = LocalMetroTypography.current.titleMedium,
                )
            }
        }

        SectionHeader(strings.appearance)
        SettingGroup {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                MetroText(
                    text = strings.theme,
                    color = LocalMetroColors.current.onSurface,
                    style = LocalMetroTypography.current.body,
                    modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                )
                ThemeSegments(
                    options = listOf(
                        "dark" to strings.themeDark,
                        "light" to strings.themeLight,
                        "system" to strings.themeSystem,
                    ),
                    selected = themeMode,
                    onSelect = {
                        settings.themeMode = it
                        AppearanceState.themeMode.value = it
                    },
                )
            }
            GroupDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                MetroText(
                    text = strings.accent,
                    color = LocalMetroColors.current.onSurface,
                    style = LocalMetroTypography.current.body,
                    modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                )
                AccentSwatches(accent) {
                    settings.accent = it
                    AppearanceState.accent.value = it
                }
            }
        }

        SectionHeader(strings.updateSection)
        SettingGroup {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    MetroText(
                        text = strings.mirror,
                        color = LocalMetroColors.current.onSurface,
                        style = LocalMetroTypography.current.body,
                    )
                    MetroText(
                        text = strings.mirrorHint,
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                    )
                }
                MetroSwitch(
                    checked = mirrorEnabled,
                    onCheckedChange = {
                        mirrorEnabled = it
                        settings.mirrorEnabled = it
                    },
                )
            }
            if (mirrorEnabled) {
                GroupDivider()
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    MetroTextField(
                        value = mirrorBase,
                        onValueChange = { mirrorBase = it },
                        placeholder = strings.mirrorHint,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    MetroButton(
                        kind = MetroButtonKind.Accent,
                        text = strings.confirm,
                        onClick = {
                            settings.mirrorBase = mirrorBase.trim()
                            app.toast(strings.copied)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        textStyle = LocalMetroTypography.current.titleMedium,
                    )
                }
            }
        }

        SectionHeader(strings.storage)
        SettingGroup {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                MetroText(
                    text = "${strings.cacheSize} ${formatBytes(cacheSize)}",
                    color = LocalMetroColors.current.onSurface,
                    style = LocalMetroTypography.current.body,
                    modifier = Modifier.weight(1f),
                )
                MetroButton(
                    text = strings.clearCache,
                    onClick = {
                        ServiceLocator.localStore.clearCache()
                        cacheSize = ServiceLocator.localStore.cacheSizeBytes()
                        app.toast(strings.cacheCleared)
                    },
                    containerColor = LocalMetroColors.current.surfaceVariant,
                    contentColor = LocalMetroColors.current.onSurface,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    textStyle = LocalMetroTypography.current.body,
                )
            }
        }

        SectionHeader(strings.about)
        SettingGroup {
            SettingRow(strings.version, BuildConfig.VERSION_NAME)
            GroupDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                MetroButton(
                    text = if (checking) strings.loading else strings.checkUpdate,
                    onClick = {
                        checking = true
                        updater.check(force = true) { info ->
                            checking = false
                            if (info == null) app.toast(strings.upToDate)
                        }
                    },
                    enabled = !checking,
                    containerColor = LocalMetroColors.current.surfaceVariant,
                    contentColor = LocalMetroColors.current.onSurface,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    textStyle = LocalMetroTypography.current.body,
                )
                Spacer(Modifier.width(12.dp))
                update?.let { info ->
                    MetroText(
                        text = strings.updateAvailable.format(info.version.normalized),
                        color = LocalMetroColors.current.primary,
                        style = LocalMetroTypography.current.caption,
                    )
                }
            }
            update?.let { info ->
                GroupDivider()
                UpdateActions(
                    info = info,
                    downloading = downloading,
                    onDownload = {
                        downloading = true
                        scope.launch {
                            val url = info.assets["apk"]
                            if (url == null) {
                                downloading = false
                                app.toast(strings.requestFailed)
                            } else {
                                val file = withContext(Dispatchers.IO) {
                                    ServiceLocator.updates.downloadApk(url) { _, _ -> }
                                }
                                downloading = false
                                if (file != null) installApk(context, file) else app.toast(strings.failed)
                            }
                        }
                    },
                    onLater = { updater.skip() },
                )
            }
        }

        MetroText(
            text = strings.aboutText,
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.label,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
        )
        Spacer(Modifier.height(bottomInset + 32.dp))
    }
}

/** 分组标题：小字、放大字距，靠留白分组，不靠卡片和阴影。 */
@Composable
private fun SectionHeader(text: String) {
    MetroText(
        text = text,
        color = LocalMetroColors.current.onSurfaceVariant,
        style = LocalMetroTypography.current.label.copy(letterSpacing = 1.sp),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** 一组设置行：共用一块 surface 底，行间只走 1dp 分隔线。 */
@Composable
private fun SettingGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(LocalMetroColors.current.surface), content = content)
}

@Composable
private fun GroupDivider() {
    MetroDivider(Modifier.padding(start = 16.dp, end = 16.dp))
}

@Composable
private fun SettingRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        MetroText(
            text = label,
            color = LocalMetroColors.current.onSurface,
            style = LocalMetroTypography.current.body,
            modifier = Modifier.weight(1f),
        )
        MetroText(
            text = value,
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.body,
        )
    }
}

/** 主题选择：三段连体方块，选中段走强调色底 —— UWP 的选择器就是这种「色块 + 文字」。 */
@Composable
private fun ThemeSegments(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val colors = LocalMetroColors.current
    Row(Modifier.background(colors.surfaceVariant)) {
        options.forEach { (id, label) ->
            val active = id == selected
            Box(
                Modifier
                    .clickable { onSelect(id) }
                    .background(if (active) colors.primary else colors.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                MetroText(
                    text = label,
                    color = if (active) colors.onPrimary else colors.onSurfaceVariant,
                    style = LocalMetroTypography.current.caption,
                )
            }
        }
    }
}

/** 强调色：选中项下方一条 2dp 底线，而不是把对勾压在色块上。首位是「跟随系统」（D11）。 */
@Composable
private fun AccentSwatches(selected: String, onSelect: (String) -> Unit) {
    val strings = LocalStrings.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        // 跟随系统没有固定色值：中性底 + 中性示意方块，避免伪装成某个具体颜色。
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(28.dp)
                    .background(LocalMetroColors.current.surfaceVariant)
                    .clickable { onSelect("system") },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(LocalMetroColors.current.onSurfaceVariant),
                )
            }
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .width(28.dp)
                    .height(2.dp)
                    .background(if ("system" == selected) LocalMetroColors.current.primary else LocalMetroColors.current.surfaceVariant),
            )
            Spacer(Modifier.height(2.dp))
            MetroText(
                text = strings.accentSystem,
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.label,
            )
        }
        AccentPresets.forEach { (id, _) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(28.dp)
                        .background(accentColor(id))
                        .clickable { onSelect(id) },
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .width(28.dp)
                        .height(2.dp)
                        .background(if (id == selected) LocalMetroColors.current.primary else LocalMetroColors.current.surfaceVariant),
                )
            }
        }
    }
}

@Composable
private fun UpdateActions(
    info: UpdateInfo,
    downloading: Boolean,
    onDownload: () -> Unit,
    onLater: () -> Unit,
) {
    val strings = LocalStrings.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetroButton(
            kind = MetroButtonKind.Accent,
            text = if (downloading) strings.downloading else strings.download,
            onClick = onDownload,
            enabled = !downloading,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            textStyle = LocalMetroTypography.current.body,
        )
        MetroButton(
            text = strings.later,
            onClick = onLater,
            containerColor = LocalMetroColors.current.surfaceVariant,
            contentColor = LocalMetroColors.current.onSurface,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            textStyle = LocalMetroTypography.current.body,
        )
        MetroText(
            text = info.releaseTag,
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.label,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
}

/** 安装更新 APK；Android 8+ 需要用户先授予「安装未知应用」。 */
private fun installApk(context: android.content.Context, file: File) {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
        !context.packageManager.canRequestPackageInstalls()
    ) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}
