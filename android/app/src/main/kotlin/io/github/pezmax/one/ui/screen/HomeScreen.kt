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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.model.RankEntry
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.Dest
import io.github.pezmax.one.ui.component.EmptyState
import io.github.pezmax.one.ui.component.SectionLabel
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.pezmax.one.ui.i18n.Strings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.controls.MetroListRow
import io.github.takahashirinta.kanesumi.controls.MetroSurface
import io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar

/**
 * 首页：欢迎块 + 快速入口 + 上传排行。
 * 排行有 Redis 503 的历史问题，失败时显示上次缓存 / 空态，**不让首屏等排行**。
 */
@Composable
fun HomeScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    val rank by app.rank.collectAsState()
    val unread by app.unread.collectAsState()
    val scrollNotice by app.scrollNotice.collectAsState()
    val session by app.sessionState.collectAsState()
    val user = (session as? io.github.pezmax.one.data.SessionState.LoggedIn)?.profile

    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomOverlayPadding()) {
        item {
            MetroAppBar(
                title = strings.appName,
                actions = {
                    Box {
                        MetroIconButton(onClick = { app.openNoticeList() }) {
                            MetroIcon(Icons.Filled.Notifications, strings.notification, sizeDp = 22.dp)
                        }
                        if (unread > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 8.dp, end = 8.dp)
                                    .size(16.dp)
                                    .background(LocalMetroColors.current.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                MetroText(
                                    text = if (unread > 9) "9+" else unread.toString(),
                                    color = LocalMetroColors.current.onPrimary,
                                    style = LocalMetroTypography.current.label,
                                )
                            }
                        }
                    }
                },
            )
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                MetroText(
                    text = if (user != null) "${user.displayName}，${strings.welcome}" else strings.welcome,
                    color = LocalMetroColors.current.onBackground,
                    style = LocalMetroTypography.current.title,
                )
                Spacer(Modifier.height(4.dp))
                MetroText(
                    text = strings.welcomeSub,
                    color = LocalMetroColors.current.onSurfaceVariant,
                    style = LocalMetroTypography.current.caption,
                )
            }
        }
        scrollNotice?.let { notice ->
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .background(LocalMetroColors.current.surfaceVariant)
                        .clickable {
                            app.openNoticeList()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MetroIcon(Icons.Filled.Campaign, null, tint = LocalMetroColors.current.primary, sizeDp = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    MetroText(
                        text = ServiceLocator.notices.scrollText(notice),
                        color = LocalMetroColors.current.onSurface,
                        style = LocalMetroTypography.current.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    MetroIcon(Icons.AutoMirrored.Filled.ArrowForward, null, sizeDp = 16.dp)
                }
            }
        }
        item {
            MetroButton(
                kind = MetroButtonKind.Accent,
                text = strings.browse,
                onClick = { app.selectTab(1) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                textStyle = LocalMetroTypography.current.titleMedium,
            )
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                QuickEntry(strings.myFavorites, Icons.Filled.Star, Modifier.weight(1f)) { app.open(Dest.MyFavorites) }
                QuickEntry(strings.myDownloads, Icons.Filled.Download, Modifier.weight(1f)) { app.open(Dest.Downloads) }
                QuickEntry(strings.settings, Icons.Filled.Settings, Modifier.weight(1f)) { app.open(Dest.Settings) }
            }
        }
        item { SectionLabel(strings.rank) }
        if (rank.isEmpty()) {
            item {
                EmptyState(strings.empty)
            }
        } else {
            itemsIndexed(rank.take(50), key = { _, entry -> entry.userId }) { index, entry ->
                MetroListRow(
                    titleMaxLines = Int.MAX_VALUE,
                    subtitleMaxLines = Int.MAX_VALUE,
                    title = entry.userName,
                    subtitle = rankSubtitle(entry, strings),
                    leading = {
                        // 名次用大号字排在行首，前三名走强调色——排行榜的层次靠字，不靠卡片。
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

/** 排行副标题：上传量为主；两个数字一致时不把同一个数写两遍。 */
private fun rankSubtitle(entry: RankEntry, strings: Strings): String {
    val base = "${strings.uploads} ${entry.uploads}"
    return if (entry.count == entry.uploads) base else "$base · ${strings.files} ${entry.count}"
}

@Composable
private fun QuickEntry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    MetroSurface(
        modifier = modifier.clickable(onClick = onClick),
        color = LocalMetroColors.current.surfaceVariant,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MetroIcon(icon, null, tint = LocalMetroColors.current.primary, sizeDp = 22.dp)
            Spacer(Modifier.height(8.dp))
            MetroText(
                text = label,
                color = LocalMetroColors.current.onSurface,
                style = LocalMetroTypography.current.caption,
            )
        }
    }
}

/** 社区：上传排行（Top 50）。目前只有排行可用；「TA 的公开文件列表」上游没有端点。 */
@Composable
fun CommunityScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    val rank by app.rank.collectAsState()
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



