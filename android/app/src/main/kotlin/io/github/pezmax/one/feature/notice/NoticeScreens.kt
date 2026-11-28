package io.github.pezmax.one.feature.notice

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.notification.Notice
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.component.EmptyState
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroDialog
import io.github.takahashirinta.kanesumi.controls.MetroDivider
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.core.insets.bottomOverlayPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroAppBar
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun NoticeListScreen(app: AppViewModel, notices: NoticeViewModel = viewModel()) {
    val strings = LocalStrings.current
    val rows by notices.rows.collectAsState()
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
                        modifier = Modifier.clickable { notices.markAllRead() }.padding(8.dp),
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
