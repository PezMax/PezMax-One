package io.github.pezmax.one.feature.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.data.DownloadManager
import io.github.pezmax.one.ui.component.downloadStatusText
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroProgressIndicator
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText

/** 底部下载叠层：只在有活动 / 失败任务时出现；点开进「我的下载」。 */
@Composable
internal fun DownloadBar(onOpen: () -> Unit) {
    val items by ServiceLocator.downloads.items.collectAsState()
    val active = items.filter {
        it.status == DownloadManager.Status.Running || it.status == DownloadManager.Status.Queued
    }
    val failed = items.count { it.status == DownloadManager.Status.Failed }
    val latest = active.lastOrNull()
    if (active.isEmpty() && failed == 0) return
    val strings = LocalStrings.current
    if (active.isEmpty() && failed == 0) return
    io.github.takahashirinta.kanesumi.core.insets.rememberBottomStackReservation(
        key = "pezmax.downloadBar",
        heightDp = 44.dp,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(LocalMetroColors.current.surfaceVariant)
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (latest != null) {
            MetroIcon(Icons.Filled.Download, null, tint = LocalMetroColors.current.primary, sizeDp = 20.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                MetroText(
                    text = latest.name,
                    style = LocalMetroTypography.current.body,
                    color = LocalMetroColors.current.onSurface,
                )
                val percent = if (latest.total > 0) (latest.progress * 100).toInt() else 0
                MetroText(
                    text = "${downloadStatusText(latest, strings)} · $percent%",
                    style = LocalMetroTypography.current.label,
                    color = LocalMetroColors.current.onSurfaceVariant,
                )
            }
            if (latest.total > 0) {
                MetroText(
                    text = "${(latest.progress * 100).toInt()}%",
                    style = LocalMetroTypography.current.caption,
                    color = LocalMetroColors.current.onSurfaceVariant,
                )
            } else {
                MetroProgressIndicator(sizeDp = 18.dp, strokeDp = 2.dp)
            }
        } else {
            MetroIcon(Icons.Filled.DownloadDone, null, tint = LocalMetroColors.current.primary, sizeDp = 20.dp)
            Spacer(Modifier.width(12.dp))
            MetroText(
                text = "${strings.downloads} · ${failed} 个失败",
                style = LocalMetroTypography.current.body,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
