package io.github.pezmax.one.ui.screen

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Upload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.download.DownloadDisplayStatus
import io.github.pezmax.one.core.download.LocalDownloadRecord
import io.github.pezmax.one.core.download.LocalDownloadStatus
import io.github.pezmax.one.core.download.MergedDownload
import io.github.pezmax.one.core.download.ServerDownload
import io.github.pezmax.one.core.download.mergeDownloads
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.core.model.ProfileStats
import io.github.pezmax.one.core.notification.Notice
import io.github.pezmax.one.core.url.UrlNormalizer
import io.github.pezmax.one.data.DownloadManager
import io.github.pezmax.one.data.SessionState
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.Dest
import io.github.pezmax.one.ui.component.EmptyState
import io.github.pezmax.one.ui.component.FileRow
import io.github.pezmax.one.ui.component.LoadingBox
import io.github.pezmax.one.ui.component.SectionLabel
import io.github.pezmax.one.ui.component.displayStatusText
import io.github.pezmax.one.ui.component.formatSize
import io.github.pezmax.one.ui.component.openLocalFile
import io.github.pezmax.one.ui.component.mimeOf
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroDialog
import io.github.takahashirinta.kanesumi.controls.MetroDivider
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.controls.MetroListRow
import io.github.takahashirinta.kanesumi.controls.MetroSurface
import io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 我的：资料、统计、收藏 / 下载 / 上传入口、设置与登出。 */
@Composable
fun MeScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    val session by app.sessionState.collectAsState()
    val stats by ServiceLocator.session.stats.collectAsState()
    val user = (session as? SessionState.LoggedIn)?.profile

    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomOverlayPadding()) {
        item { MetroAppBar(title = strings.me) }
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(56.dp)
                        .background(LocalMetroColors.current.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    val avatar = user?.avatar
                    if (!avatar.isNullOrBlank()) {
                        AsyncImage(
                            model = UrlNormalizer.normalize(avatar, ServiceLocator.settings.baseUrl),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        MetroIcon(Icons.Filled.Person, null, sizeDp = 30.dp)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    MetroText(
                        text = user?.displayName ?: strings.guest,
                        color = LocalMetroColors.current.onBackground,
                        style = LocalMetroTypography.current.title,
                    )
                    MetroText(
                        text = "ID ${user?.userId ?: 0}",
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                    )
                }
            }
        }
        item { StatsRow(stats) }
        item { MetroDivider() }
        item { MeEntry(strings.myFavorites, Icons.Filled.Star) { app.open(Dest.MyFavorites) } }
        item { MeEntry(strings.myDownloads, Icons.Filled.CloudDownload) { app.open(Dest.Downloads) } }
        item { MeEntry(strings.myUploads, Icons.Filled.Upload) { app.open(Dest.MyUploads) } }
        item { MeEntry(strings.settings, Icons.Filled.Settings) { app.open(Dest.Settings) } }
        item {
            Row(
                Modifier.fillMaxWidth().clickable { app.logout() }.padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetroIcon(Icons.AutoMirrored.Filled.Logout, null, tint = LocalMetroColors.current.onSurfaceVariant, sizeDp = 22.dp)
                Spacer(Modifier.width(16.dp))
                MetroText(strings.logout, color = LocalMetroColors.current.onSurface, style = LocalMetroTypography.current.body)
            }
        }
    }
}

@Composable
private fun StatsRow(stats: ProfileStats) {
    val strings = LocalStrings.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCell(strings.uploads, stats.uploadCount, Modifier.weight(1f))
        StatCell(strings.downloads, stats.downloadCount, Modifier.weight(1f))
        StatCell(strings.favorites, stats.favoriteCount, Modifier.weight(1f))
    }
}

@Composable
private fun StatCell(label: String, value: Int, modifier: Modifier = Modifier) {
    MetroSurface(modifier = modifier, color = LocalMetroColors.current.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MetroText(value.toString(), color = LocalMetroColors.current.onSurface, style = LocalMetroTypography.current.title)
            MetroText(label, color = LocalMetroColors.current.onSurfaceVariant, style = LocalMetroTypography.current.label)
        }
    }
}

@Composable
private fun MeEntry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetroIcon(icon, null, tint = LocalMetroColors.current.primary, sizeDp = 22.dp)
        Spacer(Modifier.width(16.dp))
        MetroText(label, color = LocalMetroColors.current.onSurface, style = LocalMetroTypography.current.body)
    }
    MetroDivider()
}

/**
 * 我的下载：服务端记录做骨架，本地记录挂上去（有本地路径才能打开）。
 * 本地有、服务端没有的追加在后，按 updatedAt 倒序——否则刚下完的东西会消失。
 */
@Composable
fun DownloadsScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    val context = LocalContext.current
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
                MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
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
                        title = row.fileName.ifBlank { "文件 ${row.fileId}" },
                        subtitle = listOfNotNull(
                            displayStatusText(row.displayStatus, strings),
                            item?.takeIf { it.status == DownloadManager.Status.Running && it.total > 0 }?.let { "${(it.progress * 100).toInt()}%" },
                            item?.takeIf { it.status == DownloadManager.Status.Failed }?.error,
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        leading = {
                            MetroIcon(
                                imageVector = if (row.localPath != null) Icons.Filled.Download else Icons.Filled.Folder,
                                contentDescription = null,
                                tint = LocalMetroColors.current.primary,
                                sizeDp = 24.dp,
                                modifier = Modifier.padding(start = 16.dp),
                            )
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                when {
                                    item?.status == DownloadManager.Status.Running -> MetroIconButton(onClick = {
                                        ServiceLocator.downloads.cancel("file", row.fileId)
                                    }) {
                                        MetroText("暂停", style = LocalMetroTypography.current.caption)
                                    }
                                    item?.status == DownloadManager.Status.Failed || item?.status == DownloadManager.Status.Paused -> MetroIconButton(onClick = {
                                        ServiceLocator.downloads.retry("file", row.fileId)
                                    }) {
                                        MetroText(strings.retry, style = LocalMetroTypography.current.caption)
                                    }
                                    row.localPath != null -> MetroIconButton(onClick = {
                                        // localPath 来自 core 模块的 val，跨模块不能智能转换。
                                        val file = java.io.File(row.localPath.orEmpty())
                                        openLocalFile(context, file, mimeOf(file.extension))
                                    }) {
                                        MetroIcon(Icons.AutoMirrored.Filled.OpenInNew, strings.open, sizeDp = 20.dp)
                                    }
                                }
                            }
                        },
                        onClick = {
                            val file = row.localPath?.let { path -> java.io.File(path) }
                            if (file != null && file.isFile) {
                                openLocalFile(context, file, mimeOf(file.extension))
                            } else {
                                ServiceLocator.downloads.enqueue("file", row.fileId, row.fileName, row.fileName.substringAfterLast('.', "pdf"))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun FavoritesScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    var files by remember { mutableStateOf<List<FilePayload>?>(null) }

    LaunchedEffect(Unit) {
        files = withContext(Dispatchers.IO) {
            ServiceLocator.library.myFavoriteFiles(ServiceLocator.settings.userId)
        }
    }

    Column(Modifier.fillMaxSize()) {
        MetroAppBar(title = strings.myFavorites, navigationIcon = {
            MetroIconButton(onClick = app::back) {
                MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
            }
        })
        val rows = files
        when {
            rows == null -> LoadingBox()
            rows.isEmpty() -> EmptyState(strings.empty)
            else -> LazyColumn(contentPadding = bottomOverlayPadding()) {
                items(rows, key = { it.key }) { file ->
                    FileRow(file, onClick = { app.open(Dest.FileDetail(file)) })
                }
            }
        }
    }
}

@Composable
fun UploadsScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    var files by remember { mutableStateOf<List<FilePayload>?>(null) }
    var total by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        val page = withContext(Dispatchers.IO) {
            ServiceLocator.library.myUploads(ServiceLocator.settings.userId)
        }
        files = page?.rows ?: emptyList()
        total = page?.total ?: 0
    }

    Column(Modifier.fillMaxSize()) {
        MetroAppBar(title = strings.myUploads, navigationIcon = {
            MetroIconButton(onClick = app::back) {
                MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
            }
        })
        val rows = files
        when {
            rows == null -> LoadingBox()
            rows.isEmpty() -> EmptyState(strings.empty)
            else -> LazyColumn(contentPadding = bottomOverlayPadding()) {
                item {
                    MetroText(
                        text = "共 $total 份（含待审）",
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                items(rows, key = { it.key }) { file ->
                    FileRow(file, onClick = { app.open(Dest.FileDetail(file)) })
                }
            }
        }
    }
}

@Composable
fun NoticeListScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    val rows by app.noticeRows.collectAsState()
    Column(Modifier.fillMaxSize()) {
        MetroAppBar(
            title = strings.notification,
            navigationIcon = {
                MetroIconButton(onClick = app::back) {
                    MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
                }
            },
            actions = {
                if (rows.isNotEmpty()) {
                    MetroText(
                        text = strings.markAllRead,
                        color = LocalMetroColors.current.primary,
                        style = LocalMetroTypography.current.caption,
                        modifier = Modifier.clickable { app.markAllNoticesRead() }.padding(8.dp),
                    )
                }
            },
        )
        if (rows.isEmpty()) {
            EmptyState(strings.noNotification)
        } else {
            LazyColumn(contentPadding = bottomOverlayPadding()) {
                items(rows, key = { it.notifyId }) { notice ->
                    NoticeRow(notice)
                }
            }
        }
    }
}

@Composable
private fun NoticeRow(notice: Notice) {
    val read = ServiceLocator.notices.state.isRead(ServiceLocator.settings.userId, notice.notifyId)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { ServiceLocator.notices.markRead(notice.notifyId) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!read) {
                Box(Modifier.size(6.dp).background(LocalMetroColors.current.primary))
                Spacer(Modifier.width(8.dp))
            }
            MetroText(
                text = notice.title.ifBlank { "通知" },
                color = LocalMetroColors.current.onSurface,
                style = LocalMetroTypography.current.body,
                modifier = Modifier.weight(1f),
            )
            MetroText(
                text = noticeTypeLabel(notice.notifyType),
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.label,
            )
        }
        if (notice.content.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            MetroText(
                text = notice.content,
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.caption,
            )
        }
    }
    MetroDivider()
}

fun noticeTypeLabel(type: String): String = when (type) {
    "1" -> "版本更新"
    "2" -> "系统故障"
    "3" -> "系统维护"
    "4" -> "资料下架"
    "5" -> "公告"
    else -> "通知"
}

/** 弹窗通知：type 1 / 4 确认后记「已弹过」，2 / 3 / 5 下次启动还会弹。 */
@Composable
fun NoticeDialog(notice: Notice, onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    MetroDialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            MetroText(
                text = notice.title.ifBlank { noticeTypeLabel(notice.notifyType) },
                color = LocalMetroColors.current.onSurface,
                style = LocalMetroTypography.current.title,
            )
            Spacer(Modifier.height(8.dp))
            MetroText(
                text = notice.content,
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.body,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                MetroButton(kind = MetroButtonKind.Accent, text = strings.moveOn, onClick = onDismiss)
            }
        }
    }
}




