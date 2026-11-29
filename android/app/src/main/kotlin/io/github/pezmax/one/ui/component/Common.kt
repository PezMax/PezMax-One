package io.github.pezmax.one.ui.component

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.download.DownloadDisplayStatus
import io.github.pezmax.one.core.model.BookmarkPayload
import io.github.pezmax.one.core.model.EbookPayload
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.data.DownloadManager
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.pezmax.one.ui.i18n.Strings
import io.github.pezmax.one.ui.i18n.fileTypeName
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroDivider
import io.github.takahashirinta.kanesumi.controls.MetroListRow
import io.github.takahashirinta.kanesumi.controls.MetroProgressIndicator
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.core.theme.MetroTheme
import io.github.takahashirinta.kanesumi.core.theme.MetroColors
import io.github.takahashirinta.kanesumi.controls.MetroSurface
import java.io.File

/** 文件格式的图标；未知格式给通用文档图标。 */
fun formatIcon(format: String): ImageVector = when (format.lowercase()) {
    "pdf" -> Icons.Filled.PictureAsPdf
    "jpg", "jpeg", "png", "webp" -> Icons.Filled.Image
    "txt", "md" -> Icons.AutoMirrored.Filled.TextSnippet
    "epub", "mobi", "azw3" -> Icons.AutoMirrored.Filled.MenuBook
    else -> Icons.Filled.Description
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MetroProgressIndicator()
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MetroText(
            text = text,
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.body,
        )
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@Composable
fun ErrorState(text: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MetroText(text = text, color = LocalMetroColors.current.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        MetroButton(kind = MetroButtonKind.Accent, text = LocalStrings.current.retry, onClick = onRetry)
    }
}

fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.0f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else -> "%.2f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
}

@Composable
fun FileRow(
    file: FilePayload,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val strings = LocalStrings.current
    MetroListRow(
        titleMaxLines = Int.MAX_VALUE,
        subtitleMaxLines = Int.MAX_VALUE,
        title = file.fileName,
        subtitle = listOf(
            file.fileSubject.ifBlank { strings.unknownSubject },
            file.fileSchool.ifBlank { strings.unknownSchool },
            strings.fileTypeName(file.fileType),
            file.fileYear.takeIf { it > 0 }?.toString(),
        ).filterNotNull().joinToString(" · "),
        leading = {
            MetroIcon(
                imageVector = formatIcon(file.extensionHint),
                contentDescription = null,
                tint = LocalMetroColors.current.primary,
                size = 26.dp,
                modifier = Modifier.padding(start = 16.dp),
            )
        },
        trailing = trailing,
        onClick = onClick,
        contentPadding = PaddingValues(start = 0.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
    )
}

@Composable
fun EbookRow(ebook: EbookPayload, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    MetroListRow(
        titleMaxLines = Int.MAX_VALUE,
        subtitleMaxLines = Int.MAX_VALUE,
        title = ebook.ebookName,
        subtitle = listOf(ebook.ebookSubject, ebook.author, ebook.publisher)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { ebook.ebookFormat.uppercase() },
        leading = {
            MetroIcon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = LocalMetroColors.current.primary,
                size = 26.dp,
                modifier = Modifier.padding(start = 16.dp),
            )
        },
        trailing = trailing,
        onClick = onClick,
        contentPadding = PaddingValues(start = 0.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
    )
}

@Composable
fun BookmarkRow(bookmark: BookmarkPayload, onClick: () -> Unit) {
    MetroListRow(
        titleMaxLines = Int.MAX_VALUE,
        subtitleMaxLines = Int.MAX_VALUE,
        title = bookmark.title,
        subtitle = listOf(bookmark.subject, bookmark.description)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { bookmark.url },
        leading = {
            MetroIcon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                tint = LocalMetroColors.current.primary,
                size = 26.dp,
                modifier = Modifier.padding(start = 16.dp),
            )
        },
        onClick = onClick,
        contentPadding = PaddingValues(start = 0.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
    )
}

@Composable
fun SectionLabel(text: String) {
    MetroText(
        text = text,
        color = LocalMetroColors.current.onSurfaceVariant,
        style = LocalMetroTypography.current.caption,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
fun KeyValueRow(key: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        MetroText(
            text = key,
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.caption,
            modifier = Modifier.width(88.dp),
        )
        MetroText(
            text = value.ifBlank { "—" },
            color = LocalMetroColors.current.onSurface,
            style = LocalMetroTypography.current.body,
            modifier = Modifier.weight(1f),
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 下载状态到文案；core 给了默认中文，i18n 扩语言时在这里换。 */
fun downloadStatusText(item: DownloadManager.Item, strings: Strings): String = when (item.status) {
    DownloadManager.Status.Queued -> strings.queued
    DownloadManager.Status.Running -> strings.downloading
    DownloadManager.Status.Paused -> {
        if (item.bytes > 0) strings.paused else strings.failed
    }
    DownloadManager.Status.Done -> strings.downloaded
    DownloadManager.Status.Failed -> downloadFailureText(item, strings)
}

/**
 * 下载失败文案：数据层只报 [DownloadManager.Failure] 代码与可选细节（HTTP 状态码、
 * 原始异常信息），这里统一翻译，数据层不写界面文字。
 */
fun downloadFailureText(item: DownloadManager.Item, strings: Strings): String = when (item.failure) {
    null -> strings.failed
    DownloadManager.Failure.Network -> strings.networkError
    DownloadManager.Failure.SessionExpired -> strings.sessionExpired
    DownloadManager.Failure.Http -> strings.downloadFailedHttp.format(item.failureDetail ?: "?")
    DownloadManager.Failure.NoBody -> strings.downloadNoBody
    DownloadManager.Failure.Write -> item.failureDetail?.let { strings.downloadWriteFailedWith.format(it) }
        ?: strings.downloadWriteFailed
    DownloadManager.Failure.Rename -> strings.downloadRenameFailed
    DownloadManager.Failure.Interrupted -> strings.downloadInterrupted
    DownloadManager.Failure.UntrustedLength -> strings.downloadUntrusted
    DownloadManager.Failure.Retries -> strings.downloadRetries
    DownloadManager.Failure.Unknown -> item.failureDetail?.let { strings.downloadFailedWith.format(it) }
        ?: strings.downloadFailed
}

@Composable
fun DownloadStatusTrailing(item: DownloadManager.Item?) {
    if (item == null) return
    when (item.status) {
        DownloadManager.Status.Done -> MetroIcon(
            imageVector = Icons.Filled.Download,
            contentDescription = LocalStrings.current.downloaded,
            tint = LocalMetroColors.current.primary,
            size = 20.dp,
        )
        DownloadManager.Status.Running -> Box(Modifier.size(20.dp)) { MetroProgressIndicator(size = 20.dp, strokeWidth = 2.dp) }
        else -> MetroText(
            text = downloadStatusText(item, LocalStrings.current),
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.label,
        )
    }
}

/**
 * 通知权限（33+）：只在用户主动发起下载时问一次，拒绝不影响下载本身——
 * 前台服务照跑，只是通知栏看不到进度。33 之前的版本不需要运行时请求。
 */
@Composable
fun rememberNotificationPermissionAsk(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return remember(launcher) {
        {
            if (Build.VERSION.SDK_INT >= 33 && !ServiceLocator.settings.notificationAsked) {
                ServiceLocator.settings.notificationAsked = true
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }
}

/** 文件行右侧的下载动作。 */
@Composable
fun DownloadAction(file: FilePayload) {
    val items by ServiceLocator.downloads.items.collectAsState()
    val askNotificationPermission = rememberNotificationPermissionAsk()
    val item = items.firstOrNull { it.kind == "file" && it.id == file.key }
    if (item != null) {
        DownloadStatusTrailing(item)
        return
    }
    if (file.fileStatus != 1 && file.fileStatus != 0) return
    Box(
        Modifier
            .size(40.dp)
            .clickable {
                askNotificationPermission()
                ServiceLocator.downloads.enqueue("file", file.key, file.fileName, file.extensionHint)
            },
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(
            imageVector = Icons.Filled.Download,
            contentDescription = LocalStrings.current.download,
            tint = LocalMetroColors.current.onSurfaceVariant,
            size = 20.dp,
        )
    }
}

/** 本地说得清的状态文本（供「我的下载」用）。 */
fun displayStatusText(status: DownloadDisplayStatus, strings: Strings): String = when (status) {
    DownloadDisplayStatus.Cloud -> "云端记录"
    DownloadDisplayStatus.Done -> strings.downloaded
    DownloadDisplayStatus.Partial -> strings.downloading
    DownloadDisplayStatus.Failed -> strings.failed
}

fun openUrl(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** 用 FileProvider 把本地文件交给系统阅读器（MOBI / AZW3 等本端不解析的格式）。 */
fun openLocalFile(context: Context, file: File, mime: String) {
    if (!file.isFile) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

fun mimeOf(format: String): String = when (format.lowercase()) {
    "pdf" -> "application/pdf"
    "epub" -> "application/epub+zip"
    "txt", "md" -> "text/plain"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    else -> "application/octet-stream"
}

