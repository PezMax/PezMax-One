package io.github.pezmax.one.feature.community

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.component.EmptyState
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroListRow
import io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar
import io.github.pezmax.one.feature.home.rankSubtitle
import androidx.lifecycle.viewmodel.compose.viewModel

/** 社区：上传排行（Top 50）。目前只有排行可用；「TA 的公开文件列表」上游没有端点。 */
@Composable
fun CommunityScreen(community: CommunityViewModel = viewModel()) {
    val strings = LocalStrings.current
    val rank by community.rank.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomOverlayPadding()) {
        item { MetroAppBar(title = strings.community) }
        item {
            MetroText(
                text = "按上传量排行；公开文件列表端点上游尚未提供。",
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.caption,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (rank.isEmpty()) {
            item { EmptyState(strings.empty) }
        } else {
            itemsIndexed(rank, key = { _, entry -> entry.userId }) { index, entry ->
                MetroListRow(
                    titleMaxLines = Int.MAX_VALUE,
                    subtitleMaxLines = Int.MAX_VALUE,
                    title = entry.userName,
                    subtitle = rankSubtitle(entry, strings),
                    leading = {
                        MetroText(
                            text = "${index + 1}",
                            color = if (index < 3) LocalMetroColors.current.primary else LocalMetroColors.current.onSurfaceVariant,
                            style = LocalMetroTypography.current.title,
                            modifier = Modifier.width(36.dp).padding(start = 16.dp),
                        )
                    },
                    onClick = null,
                    contentPadding = PaddingValues(start = 0.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                )
            }
        }
    }
}
