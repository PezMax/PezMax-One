package io.github.pezmax.one.feature.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.reading.PdfGeometry
import io.github.pezmax.one.data.DownloadManager
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.nav.Dest
import io.github.pezmax.one.ui.component.EmptyState
import io.github.pezmax.one.ui.component.LoadingBox
import io.github.pezmax.one.ui.component.downloadFailureText
import io.github.pezmax.one.ui.component.openLocalFile
import io.github.pezmax.one.ui.component.mimeOf
import io.github.pezmax.one.ui.component.rememberNotificationPermissionAsk
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.controls.MetroProgressIndicator
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class ReaderMode { Continuous, Grid }

/**
 * 阅读器：PDF 走 `PdfRenderer`（连续 / 网格两视图），图片、TXT / Markdown 原生渲染；
 * EPUB / MOBI / AZW3 交给系统阅读器（M0 的 A3 结论确定前不做内嵌解析）。
 * 所有格式都先下载到应用私有目录：离线可读，且与「我的下载」是同一份文件。
 */
@Composable
fun ReaderScreen(app: AppViewModel, dest: Dest.Reader) {
    val strings = LocalStrings.current
    val downloads by ServiceLocator.downloads.items.collectAsState()
    val item = downloads.firstOrNull { it.kind == dest.kind && it.id == dest.fileId }
    val context = LocalContext.current
    val askNotificationPermission = rememberNotificationPermissionAsk()

    LaunchedEffect(dest.fileId) {
        val done = item?.status == DownloadManager.Status.Done && item.localPath != null
        if (!done) {
            askNotificationPermission()
            ServiceLocator.downloads.enqueue(dest.kind, dest.fileId, dest.title, dest.format)
        }
    }

    val path = item?.localPath
    if (path == null) {
        Column(Modifier.fillMaxSize()) {
            MetroAppBar(
                title = dest.title,
                navigationIcon = {
                    MetroIconButton(onClick = app::back) {
                        MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, size = 22.dp)
                    }
                },
            )
            when (item?.status) {
                DownloadManager.Status.Failed -> EmptyState(downloadFailureText(item, strings)) {
                    MetroButton(kind = MetroButtonKind.Accent, text = strings.retry, onClick = {
                        ServiceLocator.downloads.retry(dest.kind, dest.fileId)
                    })
                }
                else -> {
                    LoadingBox()
                    val percent = ((item?.progress ?: 0f) * 100).toInt()
                    MetroText(
                        text = "${strings.downloading} $percent%",
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.caption,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
        }
        return
    }

    val file = File(path)
    when (dest.format.lowercase()) {
        "pdf" -> PdfReader(app, dest, file)
        "txt", "md" -> TextReader(app, dest, file)
        "jpg", "jpeg", "png", "webp" -> ImageReader(app, dest, file)
        else -> {
            LaunchedEffect(file) {
                openLocalFile(context, file, mimeOf(dest.format))
            }
            Column(Modifier.fillMaxSize()) {
                MetroAppBar(title = dest.title, navigationIcon = {
                    MetroIconButton(onClick = app::back) {
                        MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, size = 22.dp)
                    }
                })
                EmptyState(strings.unsupportedPreview) {
                    MetroButton(kind = MetroButtonKind.Accent, text = strings.open, onClick = { openLocalFile(context, file, mimeOf(dest.format)) })
                }
            }
        }
    }
}

@Composable
private fun PdfReader(app: AppViewModel, dest: Dest.Reader, file: File) {
    val strings = LocalStrings.current
    var mode by remember { mutableStateOf(ReaderMode.Continuous) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val cache = remember(file) {
        PdfPageCache(file, ServiceLocator.localStore.pdfCacheDir(dest.fileId))
    }
    DisposableEffect(cache) { onDispose { cache.close() } }
    val pageCount = cache.pageCount
    val listState = rememberLazyListState()
    val bottomInset = io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding().calculateBottomPadding()

    Column(Modifier.fillMaxSize()) {
        MetroAppBar(
            title = dest.title,
            titleStyle = LocalMetroTypography.current.title,
            navigationIcon = {
                MetroIconButton(onClick = app::back) {
                    MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, size = 22.dp)
                }
            },
            actions = {
                MetroIconButton(onClick = {
                    mode = if (mode == ReaderMode.Continuous) ReaderMode.Grid else ReaderMode.Continuous
                }) {
                    MetroIcon(
                        imageVector = if (mode == ReaderMode.Continuous) Icons.Filled.GridView else Icons.Filled.ViewAgenda,
                        contentDescription = if (mode == ReaderMode.Continuous) strings.grid else strings.continuous,
                        size = 22.dp,
                    )
                }
                MetroIconButton(onClick = { zoom = PdfGeometry.stepZoom(zoom, -1) }) {
                    MetroIcon(Icons.Filled.ZoomOut, strings.zoomOut, size = 22.dp)
                }
                MetroIconButton(onClick = { zoom = PdfGeometry.stepZoom(zoom, 1) }) {
                    MetroIcon(Icons.Filled.ZoomIn, strings.zoomIn, size = 22.dp)
                }
            },
        )
        if (pageCount <= 0) {
            EmptyState(strings.fileNotFound)
            return@Column
        }
        Box(Modifier.weight(1f)) {
            if (mode == ReaderMode.Continuous) {
                ContinuousPages(cache, pageCount, zoom, listState)
            } else {
                PdfGrid(cache, pageCount) { page ->
                    mode = ReaderMode.Continuous
                    // 连续视图复用同一个 listState：先请求定位，LazyColumn 挂载后落在该页。
                    // requestScrollToItem 不要求列表已挂载，正适合「先切模式再挂列表」的时序。
                    listState.requestScrollToItem(page)
                }
            }
        }
        val current by remember { derivedCurrentPage(listState, pageCount) }
        Row(
            Modifier.fillMaxWidth().background(LocalMetroColors.current.surface).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MetroText(
                text = strings.pageOf.format(current + 1, pageCount),
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.caption,
            )
            MetroText(
                text = "x${"%.2f".format(zoom)}",
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.caption,
            )
        }
        // MetroShell 的底部导航是叠层，阅读器自己让出这一块，否则页码条被盖住。
        Spacer(Modifier.height(bottomInset))
    }
}

private fun derivedCurrentPage(state: LazyListState, pageCount: Int): androidx.compose.runtime.State<Int> =
    androidx.compose.runtime.derivedStateOf {
        state.firstVisibleItemIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    }

@Composable
private fun ContinuousPages(
    cache: PdfPageCache,
    pageCount: Int,
    zoom: Float,
    listState: LazyListState,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportPx = with(density) { maxWidth.toPx() }
        val renderWidth = (viewportPx * zoom).coerceIn(160f, 2400f)
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            items(pageCount) { index ->
                val pageSize = remember(index) { cache.size(index) }
                val heightPx = PdfGeometry.pageHeight(pageSize, renderWidth)
                val gapDp = 8.dp
                PdfPageImage(
                    cache = cache,
                    index = index,
                    widthPx = renderWidth.toInt(),
                    scale = zoom,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(density) { (heightPx / density.density).dp.coerceAtLeast(40.dp) })
                        .padding(vertical = gapDp / 2),
                )
            }
        }
    }
}

@Composable
private fun PdfPageImage(
    cache: PdfPageCache,
    index: Int,
    widthPx: Int,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, index, widthPx, scale) {
        value = cache.load(index, widthPx, scale)
    }
    Box(modifier.background(LocalMetroColors.current.surfaceVariant), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = LocalStrings.current.pageLabel.format(index + 1),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            MetroProgressIndicator(size = 24.dp, strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun PdfGrid(
    cache: PdfPageCache,
    pageCount: Int,
    onSelect: (Int) -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthDp = maxWidth
        val columns = PdfGeometry.gridColumns(widthDp.value)
        val tileDp = PdfGeometry.gridTileWidth(widthDp.value, columns).dp
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(PdfGeometry.GRID_GAP.dp),
            verticalArrangement = Arrangement.spacedBy(PdfGeometry.GRID_GAP.dp),
        ) {
            items(pageCount) { index ->
                val pageSize = remember(index) { cache.size(index) }
                val heightDp = (tileDp.value * pageSize.safeHeight / pageSize.safeWidth).dp
                val widthPx = with(density) { tileDp.toPx() }.toInt()
                Column(Modifier.clickable { onSelect(index) }) {
                    PdfPageImage(
                        cache = cache,
                        index = index,
                        widthPx = widthPx,
                        scale = 0.5f,
                        modifier = Modifier.width(tileDp).height(heightDp),
                    )
                    MetroText(
                        text = "${index + 1}",
                        color = LocalMetroColors.current.onSurfaceVariant,
                        style = LocalMetroTypography.current.label,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TextReader(app: AppViewModel, dest: Dest.Reader, file: File) {
    val strings = LocalStrings.current
    val text by produceState<String?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching { file.readText().take(2_000_000) }.getOrNull()
        }
    }
    Column(Modifier.fillMaxSize()) {
        MetroAppBar(
            title = dest.title,
            titleStyle = LocalMetroTypography.current.title,
            navigationIcon = {
                MetroIconButton(onClick = app::back) {
                    MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, size = 22.dp)
                }
            },
        )
        val content = text
        if (content == null) {
            LoadingBox()
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                MetroText(
                    text = content,
                    color = LocalMetroColors.current.onSurface,
                    style = LocalMetroTypography.current.body.copy(fontSize = 16.sp, lineHeight = 26.sp),
                )
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}

@Composable
private fun ImageReader(app: AppViewModel, dest: Dest.Reader, file: File) {
    val strings = LocalStrings.current
    val density = LocalDensity.current
    Column(Modifier.fillMaxSize()) {
        MetroAppBar(
            title = dest.title,
            titleStyle = LocalMetroTypography.current.title,
            navigationIcon = {
                MetroIconButton(onClick = app::back) {
                    MetroIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.back, size = 22.dp)
                }
            },
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val targetWidth = with(density) { maxWidth.toPx() }.toInt()
            val bitmap by produceState<Bitmap?>(initialValue = null, file) {
                value = withContext(Dispatchers.IO) { decodeSampledBitmap(file, targetWidth) }
            }
            val image = bitmap
            if (image == null) {
                LoadingBox()
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Image(bitmap = image.asImageBitmap(), contentDescription = dest.title, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
