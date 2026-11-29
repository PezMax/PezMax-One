package io.github.pezmax.one.feature.downloads

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Folder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.download.LocalDownloadRecord
import io.github.pezmax.one.core.download.LocalDownloadStatus
import io.github.pezmax.one.core.download.MergedDownload
import io.github.pezmax.one.core.download.ServerDownload
import io.github.pezmax.one.core.download.mergeDownloads
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.data.DownloadManager
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.component.EmptyState
import io.github.pezmax.one.ui.component.LoadingBox
import io.github.pezmax.one.ui.component.displayStatusText
import io.github.pezmax.one.ui.component.downloadFailureText
import io.github.pezmax.one.ui.component.openLocalFile
import io.github.pezmax.one.ui.component.rememberNotificationPermissionAsk
import io.github.pezmax.one.ui.component.mimeOf
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.controls.MetroListRow
import io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 我的下载：服务端记录做骨架，本地记录挂上去（有本地路径才能打开）。
 * 本地有、服务端没有的追加在后，按 updatedAt 倒序——否则刚下完的东西会消失。
 */
@Composable
fun DownloadsScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val askNotificationPermission = rememberNotificationPermissionAsk()
    val items by ServiceLocator.downloads.items.collectAsState()
    var serverRows by remember { mutableStateOf<List<FilePayload>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        serverRows = withContext(Dispatchers.IO) {
            ServiceLocator.library.myDownloadRows(ServiceLocator.settings.userId)
        }
        loading = false
    }

    val localRecords: List<LocalDownloadRecord> = items.map { item ->
        LocalDownloadRecord(
            kind = item.kind,
            id = item.id,
            fileName = item.name,
            localPath = item.localPath.orEmpty(),
            size = item.total,
            bytesReceived = item.bytes,
            status = when (item.status) {
                DownloadManager.Status.Done -> LocalDownloadStatus.Done
                DownloadManager.Status.Failed -> LocalDownloadStatus.Failed
                else -> LocalDownloadStatus.Part
            },
            updatedAt = "",
        )
    }
    val merged: List<MergedDownload> = mergeDownloads(
        server = serverRows.map { ServerDownload(it.key, it.fileName, "") },
        records = localRecords,
    )

    Column(Modifier.fillMaxSize()) {
        MetroAppBar(title = strings.myDownloads, navigationIcon = {
            MetroIconButton(onClick = app::back) {
                MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, size = 22.dp)
            }
        })
        when {
            loading && merged.isEmpty() -> LoadingBox()
            merged.isEmpty() -> EmptyState(strings.empty)
            else -> LazyColumn(contentPadding = bottomOverlayPadding()) {
                items(merged, key = { it.fileId }) { row ->
                    val item = items.firstOrNull { it.id == row.fileId && it.kind == "file" }
                    MetroListRow(
                        titleMaxLines = Int.MAX_VALUE,
                        subtitleMaxLines = Int.MAX_VALUE,
                        title = row.fileName.ifBlank { strings.untitledFile.format(row.fileId) },
                        subtitle = listOfNotNull(
                            displayStatusText(row.displayStatus, strings),
                            item?.takeIf { it.status == DownloadManager.Status.Running && it.total > 0 }?.let { "${(it.progress * 100).toInt()}%" },
                            item?.takeIf { it.status == DownloadManager.Status.Failed }?.let { downloadFailureText(it, strings) },
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        leading = {
                            MetroIcon(
                                imageVector = if (row.localPath != null) Icons.Filled.Download else Icons.Filled.Folder,
                                contentDescription = null,
                                tint = LocalMetroColors.current.primary,
                                size = 24.dp,
                                modifier = Modifier.padding(start = 16.dp),
                            )
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                when {
                                    item?.status == DownloadManager.Status.Running -> MetroIconButton(onClick = {
                                        ServiceLocator.downloads.cancel("file", row.fileId)
                                    }) {
                                        MetroText(strings.pause, style = LocalMetroTypography.current.caption)
                                    }
                                    item?.status == DownloadManager.Status.Failed || item?.status == DownloadManager.Status.Paused -> MetroIconButton(onClick = {
                                        askNotificationPermission()
                                        ServiceLocator.downloads.retry("file", row.fileId)
                                    }) {
                                        MetroText(strings.retry, style = LocalMetroTypography.current.caption)
                                    }
                                    row.localPath != null -> MetroIconButton(onClick = {
                                        // localPath 来自 core 模块的 val，跨模块不能智能转换。
                                        val file = java.io.File(row.localPath.orEmpty())
                                        openLocalFile(context, file, mimeOf(file.extension))
                                    }) {
                                        MetroIcon(Icons.AutoMirrored.Filled.OpenInNew, strings.open, size = 20.dp)
                                    }
                                }
                            }
                        },
                        onClick = {
                            val file = row.localPath?.let { path -> java.io.File(path) }
                            if (file != null && file.isFile) {
                                openLocalFile(context, file, mimeOf(file.extension))
                            } else {
                                askNotificationPermission()
                                ServiceLocator.downloads.enqueue("file", row.fileId, row.fileName, row.fileName.substringAfterLast('.', "pdf"))
                            }
                        },
                    )
                }
            }
        }
    }
}
