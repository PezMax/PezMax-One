package io.github.pezmax.one.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.model.BookmarkPayload
import io.github.pezmax.one.core.model.EbookPayload
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.core.model.SubjectCount
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.core.tree.FileTree
import io.github.pezmax.one.core.tree.TreeRow
import io.github.pezmax.one.core.tree.TreeNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryState(
    val tab: Int = 0,
    val path: List<String> = emptyList(),
    val rows: List<TreeRow> = emptyList(),
    val treeLoading: Boolean = false,
    val treeError: String? = null,
    val usingCache: Boolean = false,
    val keyword: String = "",
    val searchResults: List<FilePayload>? = null,
    val searching: Boolean = false,
    val ebooks: List<EbookPayload> = emptyList(),
    val bookmarks: List<BookmarkPayload> = emptyList(),
    val listLoading: Boolean = false,
    val subjects: List<SubjectCount> = emptyList(),
    val subjectFilter: String? = null,
    val yearFilter: String? = null,
)

/**
 * 资料库：文件树导航 + 全库搜索 + 电子书 / 书签页签。
 * 树是一次给全量的；这里只保存树与当前标签路径，行由 core 的 [FileTree.rowsAt] 算。
 */
class LibraryViewModel : ViewModel() {
    private val library = ServiceLocator.library
    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    private var tree: List<TreeNode> = emptyList()

    init {
        loadTree(force = false)
    }

    fun selectTab(index: Int) {
        _state.update { it.copy(tab = index) }
        when (index) {
            1 -> if (_state.value.ebooks.isEmpty()) loadEbooks()
            2 -> if (_state.value.bookmarks.isEmpty()) loadBookmarks()
        }
    }

    fun loadTree(force: Boolean) {
        _state.update { it.copy(treeLoading = true, treeError = null) }
        viewModelScope.launch {
            val load = withContext(Dispatchers.IO) { library.loadTree(force) }
            tree = load.nodes
            val rows = FileTree.rowsAt(tree, _state.value.path)
            _state.update {
                it.copy(
                    treeLoading = false,
                    rows = rows.rows,
                    path = if (rows.notFound) emptyList() else it.path,
                    treeError = load.error?.let(::describe),
                    usingCache = load.fromCache,
                )
            }
            if (_state.value.subjects.isEmpty()) loadSubjects()
        }
    }

    fun openFolder(label: String) {
        val path = _state.value.path + label
        val rows = FileTree.rowsAt(tree, path)
        if (rows.notFound) return
        _state.update { it.copy(path = path, rows = rows.rows, keyword = "", searchResults = null) }
    }

    fun up() {
        val path = _state.value.path.dropLast(1)
        val rows = FileTree.rowsAt(tree, path)
        _state.update { it.copy(path = path, rows = rows.rows) }
    }

    fun jumpTo(index: Int) {
        // 0 是根「全部」。
        val path = _state.value.path.take(index)
        val rows = FileTree.rowsAt(tree, path)
        _state.update { it.copy(path = path, rows = rows.rows, searchResults = null) }
    }

    fun onKeywordChange(value: String) {
        _state.update { it.copy(keyword = value) }
    }

    fun search() {
        val keyword = _state.value.keyword.trim()
        if (keyword.isEmpty()) {
            _state.update { it.copy(searchResults = null) }
            return
        }
        _state.update { it.copy(searching = true) }
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) { library.search(keyword) }
            _state.update { it.copy(searching = false, searchResults = results) }
        }
    }

    fun clearSearch() {
        _state.update { it.copy(searchResults = null, keyword = "") }
    }

    fun loadEbooks() {
        _state.update { it.copy(listLoading = true) }
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) { library.ebooks(_state.value.keyword.takeIf { it.isNotBlank() }) }
            _state.update { it.copy(ebooks = rows, listLoading = false) }
        }
    }

    fun loadBookmarks() {
        _state.update { it.copy(listLoading = true) }
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) { library.bookmarks(_state.value.keyword.takeIf { it.isNotBlank() }) }
            _state.update { it.copy(bookmarks = rows, listLoading = false) }
        }
    }

    private fun loadSubjects() {
        viewModelScope.launch {
            val subjects = withContext(Dispatchers.IO) { library.subjects() }
            _state.update { it.copy(subjects = subjects) }
        }
    }

    private fun describe(result: ApiResult): String = when (result) {
        is ApiResult.TransportError -> if (result.status == 0) "网络不可用，已显示本地缓存" else "服务暂不可用（HTTP ${result.status}）"
        is ApiResult.BusinessError -> result.message
        is ApiResult.SessionExpired -> "会话已过期"
        else -> "加载失败"
    }
}
