package io.github.pezmax.one.ui.nav

import io.github.pezmax.one.core.model.BookmarkPayload
import io.github.pezmax.one.core.model.EbookPayload
import io.github.pezmax.one.core.model.FilePayload

/**
 * 页面栈的目的地。tab 根在栈底，详情 / 阅读器 / 设置压在它上面（不引 navigation-compose，
 * 见 android/AGENTS.md「布局」）。新增页面：在这里加一项，再到 PezMaxRoot 的 when 里接上。
 */
sealed interface Dest {
    data object Home : Dest
    data object Library : Dest
    data object Community : Dest
    data object Me : Dest
    data object Settings : Dest
    data object Downloads : Dest
    data object Notices : Dest
    data object MyFavorites : Dest
    data object MyUploads : Dest
    data class FileDetail(val file: FilePayload) : Dest
    data class EbookDetail(val ebook: EbookPayload) : Dest
    data class BookmarkDetail(val bookmark: BookmarkPayload) : Dest
    data class Reader(val fileId: Long, val title: String, val format: String, val kind: String = "file") : Dest
}
