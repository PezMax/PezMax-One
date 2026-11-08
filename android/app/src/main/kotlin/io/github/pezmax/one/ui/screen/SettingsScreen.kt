package io.github.pezmax.one.ui.screen

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.update.UpdateInfo
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.pezmax.one.ui.theme.AccentPresets
import io.github.pezmax.one.ui.theme.AppearanceState
import io.github.pezmax.one.ui.theme.accentColor
import io.github.takahashirinta.kanesumi.controls.MetroButton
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

/**
 * 设置：服务器地址（改后清会话，D13）、强调色（D11 五色）、深浅色、更新镜像（D12）、
 * 缓存、关于与更新检查。所有值都是唯一来源：版本读 BuildConfig，不写死常量。
 */
@Composable
fun SettingsScreen(app: AppViewModel) {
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
    val update by app.update.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    val bottomInset = io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding().calculateBottomPadding()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        MetroAppBar(
            title = strings.settings,
            navigationIcon = {
                MetroIconButton(onClick = app::back) {
                    MetroIcon(Icons.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
                }
            },
        )

        SettingLabel(strings.server)
        Column(Modifier.padding(horizontal = 16.dp)) {
            MetroTextField(
                value = server,
                onValueChange = { server = it },
                placeholder = strings.serverHint,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            MetroButton(
                text = strings.confirm,
                onClick = {
                    val trimmed = server.trim().trimEnd('/')
                    if (trimmed.isNotBlank() && trimmed != settings.baseUrl) {
                        settings.baseUrl = trimmed
                        app.changeServer(trimmed)
                    } else {
                        app.toast(strings.serverChanged)
                    }
                },
            )
        }

        SettingLabel(strings.appearance)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ThemeChoice(strings.themeDark, themeMode == "dark") {
                settings.themeMode = "dark"
                AppearanceState.themeMode.value = "dark"
            }
            ThemeChoice(strings.themeLight, themeMode == "light") {
                settings.themeMode = "light"
                AppearanceState.themeMode.value = "light"
            }
            ThemeChoice(strings.themeSystem, themeMode == "system") {
                settings.themeMode = "system"
                AppearanceState.themeMode.value = "system"
            }
        }

        SettingLabel(strings.accent)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccentPresets.forEach { (id, _) ->
                val selected = accent == id
                Box(
                    Modifier
                        .size(36.dp)
                        .background(accentColor(id))
                        .clickable {
                            settings.accent = id
                            AppearanceState.accent.value = id
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        MetroText("✓", color = LocalMetroColors.current.onPrimary, style = LocalMetroTypography.current.body)
                    }
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            AccentPresets.forEach { (id, _) ->
                if (id == accent) {
                    MetroText(
                        text = accentLabel(id),
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                    )
                }
            }
        }

        SettingLabel(strings.mirror)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            MetroText(
                text = strings.mirrorHint,
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.caption,
                modifier = Modifier.weight(1f),
            )
            MetroSwitch(
                checked = mirrorEnabled,
                onCheckedChange = {
                    mirrorEnabled = it
                    settings.mirrorEnabled = it
                },
            )
        }
        if (mirrorEnabled) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                MetroTextField(
                    value = mirrorBase,
                    onValueChange = { mirrorBase = it },
                    placeholder = strings.mirrorHint,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                MetroButton(text = strings.confirm, onClick = {
                    settings.mirrorBase = mirrorBase.trim()
                    app.toast(strings.copied)
                })
            }
        }

        SettingLabel(strings.clearCache)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            MetroText(
                text = "${strings.cacheSize} ${formatBytes(cacheSize)}",
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.caption,
                modifier = Modifier.weight(1f),
            )
            MetroButton(
                text = strings.clearCache,
                onClick = {
                    ServiceLocator.localStore.clearCache()
                    cacheSize = ServiceLocator.localStore.cacheSizeBytes()
                    app.toast(strings.cacheCleared)
                },
            )
        }

        SettingLabel(strings.about)
        SettingRow(strings.version, app.versionName)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            MetroButton(
                text = if (checking) strings.loading else strings.checkUpdate,
                onClick = {
                    checking = true
                    app.checkUpdate(force = true) { info ->
                        checking = false
                        if (info == null) app.toast(strings.upToDate)
                    }
                },
                enabled = !checking,
            )
            Spacer(Modifier.size(12.dp))
            update?.let { info ->
                MetroText(
                    text = strings.updateAvailable.format(info.version.normalized),
                    color = LocalMetroColors.current.primary,
                    style = LocalMetroTypography.current.caption,
                )
            }
        }
        update?.let { info ->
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
                onLater = { app.skipUpdate() },
            )
        }
        MetroText(
            text = strings.aboutText,
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.caption,
            modifier = Modifier.padding(16.dp),
        )
        Spacer(Modifier.height(bottomInset + 32.dp))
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetroButton(
            text = if (downloading) strings.downloading else strings.download,
            onClick = onDownload,
            enabled = !downloading,
        )
        MetroButton(
            text = strings.later,
            onClick = onLater,
            containerColor = LocalMetroColors.current.surfaceVariant,
            contentColor = LocalMetroColors.current.onSurface,
        )
        MetroText(
            text = info.releaseTag,
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.label,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }
}

@Composable
private fun SettingLabel(text: String) {
    Spacer(Modifier.height(16.dp))
    MetroText(
        text = text,
        color = LocalMetroColors.current.onSurfaceVariant,
        style = LocalMetroTypography.current.caption,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun SettingRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        MetroText(label, color = LocalMetroColors.current.onSurfaceVariant, style = LocalMetroTypography.current.body, modifier = Modifier.weight(1f))
        MetroText(value, color = LocalMetroColors.current.onSurface, style = LocalMetroTypography.current.body)
    }
}

@Composable
private fun ThemeChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    MetroText(
        text = label,
        color = if (selected) LocalMetroColors.current.primary else LocalMetroColors.current.onSurfaceVariant,
        style = LocalMetroTypography.current.body,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 8.dp),
    )
}

private fun accentLabel(id: String): String = when (id) {
    "spruce" -> "云杉"
    "crimson" -> "绯红"
    "amber" -> "琥珀"
    "violet" -> "堇紫"
    else -> "钴蓝"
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


