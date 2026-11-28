package io.github.pezmax.one.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.Dest
import io.github.pezmax.one.ui.LibraryViewModel
import io.github.pezmax.one.ui.component.BookmarkRow
import io.github.pezmax.one.ui.component.DownloadAction
import io.github.pezmax.one.ui.component.EbookRow
import io.github.pezmax.one.ui.component.EmptyState
import io.github.pezmax.one.ui.component.ErrorState
import io.github.pezmax.one.ui.component.FileRow
import io.github.pezmax.one.ui.component.LoadingBox
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.controls.MetroTabItem
import io.github.takahashirinta.kanesumi.controls.MetroTabRow
import io.github.takahashirinta.kanesumi.controls.MetroTextField
import io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding
import io.github.takahashirinta.kanesumi.core.insets.metroStatusBarsPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind

/**
 * 资料库：文件树（科目 → 学校 → 类型 → 年份 → remark 目录）+ 全库搜索 + 电子书 / 书签。
 * 树是一次给全量的，导航只在本地算；行的顺序（文件夹在前、年份 DESC）由 core 决定。
 */
@Composable
fun LibraryScreen(app: AppViewModel) {
    val vm: LibraryViewModel = viewModel()
    val state by vm.state.collectAsState()
    val strings = LocalStrings.current

    Column(Modifier.fillMaxSize()) {
        MetroAppBar(
            title = strings.library,
            actions = {
                MetroIconButton(onClick = { vm.loadTree(force = true) }) {
                    MetroIcon(Icons.Filled.Refresh, strings.refresh, sizeDp = 20.dp)
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            MetroTextField(
                value = state.keyword,
                onValueChange = vm::onKeywordChange,
                placeholder = strings.search,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            MetroIconButton(onClick = { vm.search() }) {
                MetroIcon(Icons.Filled.Search, strings.search, sizeDp = 22.dp)
            }
        }
        MetroTabRow(
            items = listOf(MetroTabItem(strings.files), MetroTabItem(strings.ebooks), MetroTabItem(strings.bookmarks)),
            selectedTabIndex = state.tab,
            onTabSelected = vm::selectTab,
        )

        when (state.tab) {
            0 -> FileTab(app, vm, state.path, state.rows, state.treeLoading, state.treeError, state.searchResults, state.searching)
            1 -> EbookTab(app, state.ebooks, state.listLoading)
            else -> BookmarkTab(app, state.bookmarks, state.listLoading)
        }
    }
}

@Composable
private fun FileTab(
    app: AppViewModel,
    vm: LibraryViewModel,
    path: List<String>,
    rows: List<io.github.pezmax.one.core.tree.TreeRow>,
    loading: Boolean,
    error: String?,
    searchResults: List<FilePayload>?,
    searching: Boolean,
) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxSize()) {
        if (searchResults == null) {
            Breadcrumb(path = path, onJump = vm::jumpTo)
        }
        when {
            searching -> LoadingBox()
            searchResults != null -> {
                if (searchResults.isEmpty()) {
                    EmptyState(strings.noResults) {
                        io.github.takahashirinta.kanesumi.controls.MetroButton(
                            kind = MetroButtonKind.Accent,
                            text = strings.back,
                            onClick = vm::clearSearch,
                        )
                    }
                } else {
                    LazyColumn(contentPadding = bottomOverlayPadding()) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MetroText(
                                    text = "${strings.searchResults} · ${searchResults.size}",
                                    style = LocalMetroTypography.current.caption,
                                    color = LocalMetroColors.current.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                MetroText(
                                    text = strings.back,
                                    style = LocalMetroTypography.current.caption,
                                    color = LocalMetroColors.current.primary,
                                    modifier = Modifier.clickable { vm.clearSearch() },
                                )
                            }
                        }
                        items(searchResults, key = { it.key }) { file ->
                            FileRow(file, onClick = { app.open(Dest.FileDetail(file)) }) {
                                DownloadAction(file)
                            }
                        }
                    }
                }
            }
            loading -> LoadingBox()
            error != null && rows.isEmpty() -> ErrorState(error) { vm.loadTree(force = true) }
            rows.isEmpty() -> EmptyState(strings.treeEmpty)
            else -> LazyColumn(contentPadding = bottomOverlayPadding()) {
                items(rows, key = { it.node.id.ifBlank { it.label + it.kind } }) { row ->
                    if (row.kind == io.github.pezmax.one.core.tree.RowKind.Folder) {
                        FolderRow(row.label) { vm.openFolder(row.label) }
                    } else {
                        val payload = row.node.payload
                        if (payload != null) {
                            val file = FilePayload.fromJson(payload)
                            FileRow(file, onClick = { app.open(Dest.FileDetail(file)) }) {
                                DownloadAction(file)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Breadcrumb(path: List<String>, onJump: (Int) -> Unit) {
    val strings = LocalStrings.current
    val labels = listOf(strings.root) + path
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val isLast = index == labels.lastIndex
            MetroText(
                text = label,
                color = if (isLast) LocalMetroColors.current.onSurface else LocalMetroColors.current.primary,
                style = LocalMetroTypography.current.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(enabled = !isLast) { onJump(index) },
            )
            if (!isLast) {
                MetroIcon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = LocalMetroColors.current.onSurfaceVariant,
                    sizeDp = 14.dp,
                )
            }
        }
    }
}

@Composable
private fun FolderRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetroIcon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = LocalMetroColors.current.primary,
            sizeDp = 24.dp,
        )
        Spacer(Modifier.width(16.dp))
        MetroText(
            text = label,
            color = LocalMetroColors.current.onSurface,
            style = LocalMetroTypography.current.body,
            modifier = Modifier.weight(1f),
        )
        MetroIcon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = LocalMetroColors.current.onSurfaceVariant,
            sizeDp = 18.dp,
        )
    }
}

@Composable
private fun EbookTab(app: AppViewModel, ebooks: List<io.github.pezmax.one.core.model.EbookPayload>, loading: Boolean) {
    val strings = LocalStrings.current
    when {
        loading && ebooks.isEmpty() -> LoadingBox()
        ebooks.isEmpty() -> EmptyState(strings.empty)
        else -> LazyColumn(contentPadding = bottomOverlayPadding()) {
            items(ebooks, key = { it.key }) { ebook ->
                EbookRow(ebook, onClick = { app.open(Dest.EbookDetail(ebook)) })
            }
        }
    }
}

@Composable
private fun BookmarkTab(app: AppViewModel, bookmarks: List<io.github.pezmax.one.core.model.BookmarkPayload>, loading: Boolean) {
    val strings = LocalStrings.current
    when {
        loading && bookmarks.isEmpty() -> LoadingBox()
        bookmarks.isEmpty() -> EmptyState(strings.empty)
        else -> LazyColumn(contentPadding = bottomOverlayPadding()) {
            items(bookmarks, key = { it.key }) { bookmark ->
                BookmarkRow(bookmark, onClick = { app.open(Dest.BookmarkDetail(bookmark)) })
            }
        }
    }
}

