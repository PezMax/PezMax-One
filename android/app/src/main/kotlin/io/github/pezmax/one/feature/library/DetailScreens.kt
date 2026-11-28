package io.github.pezmax.one.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.model.BookmarkPayload
import io.github.pezmax.one.core.model.EbookPayload
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.core.url.UrlNormalizer
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.nav.Dest
import io.github.pezmax.one.ui.component.KeyValueRow
import io.github.pezmax.one.ui.component.formatIcon
import io.github.pezmax.one.ui.component.formatSize
import io.github.pezmax.one.ui.component.openUrl
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.pezmax.one.ui.i18n.fileTypeName
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroDivider
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar
import kotlinx.coroutines.launch
import io.github.pezmax.one.data.DownloadManager
import io.github.pezmax.one.ui.component.mimeOf
import io.github.pezmax.one.ui.component.openLocalFile
import io.github.pezmax.one.ui.component.apiErrorText

/** 资料详情：元信息 + 阅读 / 下载 / 收藏。叶子 payload 直接来自树，不必再请求一次。 */
@Composable
fun FileDetailScreen(app: AppViewModel, file: FilePayload) {
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    var favorite by remember { mutableStateOf<Boolean?>(null) }
    val downloads by ServiceLocator.downloads.items.collectAsState()
    val item = downloads.firstOrNull { it.kind == "file" && it.id == file.key }
    val canPreview = file.extensionHint in setOf("pdf", "txt", "md", "jpg", "jpeg", "png", "webp")

    LaunchedEffect(file.key) {
        favorite = ServiceLocator.library.favoriteStatus("file", file.key)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomOverlayPadding()) {
        item {
            MetroAppBar(
                title = file.fileName,
                titleStyle = LocalMetroTypography.current.title,
                navigationIcon = {
                    MetroIconButton(onClick = app::back) {
                        MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
                    }
                },
            )
        }
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .aspectRatio(2.2f)
                    .background(LocalMetroColors.current.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                MetroIcon(
                    imageVector = formatIcon(file.extensionHint),
                    contentDescription = null,
                    tint = LocalMetroColors.current.primary,
                    sizeDp = 64.dp,
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetroButton(
                    kind = MetroButtonKind.Accent,
                    text = strings.read,
                    onClick = {
                        if (canPreview) {
                            app.open(Dest.Reader(file.key, file.fileName, file.extensionHint, "file"))
                        } else {
                            ServiceLocator.downloads.enqueue("file", file.key, file.fileName, file.extensionHint)
                            app.toast(strings.unsupportedPreview)
                        }
                    },
                    leadingIcon = Icons.Filled.PlayArrow,
                    modifier = Modifier.weight(1f),
                )
                MetroButton(
                    text = strings.download,
                    onClick = {
                        ServiceLocator.downloads.enqueue("file", file.key, file.fileName, file.extensionHint)
                        app.toast(strings.downloading)
                    },
                    leadingIcon = Icons.Filled.Download,
                    containerColor = LocalMetroColors.current.surfaceVariant,
                    contentColor = LocalMetroColors.current.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetroIconButton(onClick = {
                    scope.launch {
                        val next = !(favorite ?: false)
                        val userId = ServiceLocator.settings.userId
                        val result = ServiceLocator.library.toggleFavorite("file", file.key, userId, next)
                        if (result is ApiResult.Success) {
                            favorite = next
                            app.toast(if (next) strings.favorited else strings.unfavorite)
                        } else {
                            app.toast(apiErrorText(result) ?: strings.requestFailed)
                        }
                    }
                }) {
                    MetroIcon(
                        imageVector = if (favorite == true) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = strings.favorite,
                        tint = if (favorite == true) LocalMetroColors.current.primary else LocalMetroColors.current.onSurfaceVariant,
                        sizeDp = 22.dp,
                    )
                }
                MetroText(
                    text = if (favorite == true) strings.favorited else strings.favorite,
                    color = LocalMetroColors.current.onSurface,
                    style = LocalMetroTypography.current.body,
                    modifier = Modifier.weight(1f),
                )
                if (item != null) {
                    MetroText(
                        text = if (item.status == io.github.pezmax.one.data.DownloadManager.Status.Done) {
                            strings.downloaded
                        } else {
                            "${(item.progress * 100).toInt()}%"
                        },
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                    )
                }
            }
        }
        item { MetroDivider() }
        item { KeyValueRow(strings.subject, file.fileSubject) }
        item { KeyValueRow(strings.school, file.fileSchool) }
        item { KeyValueRow(strings.type, strings.fileTypeName(file.fileType)) }
        item { KeyValueRow(strings.year, file.fileYear.takeIf { it > 0 }?.toString().orEmpty()) }
        item { KeyValueRow(strings.format, file.extensionHint.uppercase()) }
        item { KeyValueRow(strings.size, formatSize(file.fileSize)) }
        if (file.remark.isNotBlank()) item { KeyValueRow("备注", file.remark) }
        if (file.fileStatus == 0) {
            item {
                MetroText(
                    text = "待审核：只有自己可见，审核通过后会出现在资料库里。",
                    color = LocalMetroColors.current.primary,
                    style = LocalMetroTypography.current.caption,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun EbookDetailScreen(app: AppViewModel, ebook: EbookPayload) {
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    var favorite by remember { mutableStateOf(false) }
    val downloads by ServiceLocator.downloads.items.collectAsState()
    val item = downloads.firstOrNull { it.kind == "ebook" && it.id == ebook.key }

    LaunchedEffect(ebook.key) {
        favorite = ServiceLocator.library.favoriteStatus("ebook", ebook.key)
    }

    Column(Modifier.fillMaxSize()) {
        MetroAppBar(
            title = ebook.ebookName,
            titleStyle = LocalMetroTypography.current.title,
            navigationIcon = {
                MetroIconButton(onClick = app::back) {
                    MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
                }
            },
        )
        LazyColumn(contentPadding = bottomOverlayPadding()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetroButton(
                        kind = MetroButtonKind.Accent,
                        text = strings.read,
                        onClick = {
                            ServiceLocator.downloads.enqueue("ebook", ebook.key, ebook.ebookName, ebook.ebookFormat)
                            app.open(Dest.Reader(ebook.key, ebook.ebookName, ebook.ebookFormat, "ebook"))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    MetroButton(
                        text = if (favorite) strings.unfavorite else strings.favorite,
                        onClick = {
                            scope.launch {
                                val next = !favorite
                                val userId = ServiceLocator.settings.userId
                                val result = ServiceLocator.library.toggleFavorite("ebook", ebook.key, userId, next)
                                if (result is ApiResult.Success) favorite = next
                                else app.toast(apiErrorText(result) ?: strings.requestFailed)
                            }
                        },
                        containerColor = LocalMetroColors.current.surfaceVariant,
                        contentColor = LocalMetroColors.current.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                val format = ebook.ebookFormat.uppercase()
                if (format == "PDF" || format == "EPUB" || format == "TXT") {
                    MetroText(
                        text = "在线阅读：$format",
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    MetroText(
                        text = strings.unsupportedPreview,
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            item { MetroDivider() }
            item { KeyValueRow(strings.subject, ebook.ebookSubject) }
            item { KeyValueRow("作者", ebook.author) }
            item { KeyValueRow("出版社", ebook.publisher) }
            item { KeyValueRow(strings.format, ebook.ebookFormat.uppercase()) }
            item { KeyValueRow(strings.size, formatSize(ebook.ebookSize)) }
            item {
                if (item?.localPath != null) {
                    MetroButton(
                        kind = MetroButtonKind.Accent,
                        text = "${strings.open} · ${item.localPath}",
                        onClick = {
                            val file = java.io.File(item.localPath)
                            io.github.pezmax.one.ui.component.openLocalFile(
                                ServiceLocator.appContext,
                                file,
                                io.github.pezmax.one.ui.component.mimeOf(ebook.ebookFormat),
                            )
                        },
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    )
                } else if (item != null) {
                    MetroText(
                        text = "下载中 ${(item.progress * 100).toInt()}%",
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    MetroButton(
                        kind = MetroButtonKind.Accent,
                        text = strings.download,
                        onClick = {
                            ServiceLocator.downloads.enqueue("ebook", ebook.key, ebook.ebookName, ebook.ebookFormat)
                        },
                        leadingIcon = Icons.Filled.Download,
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
fun BookmarkDetailScreen(app: AppViewModel, bookmark: BookmarkPayload) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        MetroAppBar(
            title = bookmark.title,
            navigationIcon = {
                MetroIconButton(onClick = app::back) {
                    MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, sizeDp = 22.dp)
                }
            },
        )
        LazyColumn(contentPadding = bottomOverlayPadding()) {
            item {
                MetroText(
                    text = bookmark.description.ifBlank { bookmark.url },
                    color = LocalMetroColors.current.onSurface,
                    style = LocalMetroTypography.current.body,
                    modifier = Modifier.padding(16.dp),
                )
            }
            item { KeyValueRow(strings.subject, bookmark.subject) }
            item { KeyValueRow("类型", bookmark.resourceType) }
            item { KeyValueRow("合集", bookmark.collection) }
            item { KeyValueRow("地址", bookmark.url) }
            item {
                MetroButton(
                    kind = MetroButtonKind.Accent,
                    text = "在浏览器打开",
                    onClick = {
                        openUrl(context, UrlNormalizer.normalize(bookmark.url, ServiceLocator.settings.baseUrl))
                    },
                    leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                )
            }
        }
    }
}
