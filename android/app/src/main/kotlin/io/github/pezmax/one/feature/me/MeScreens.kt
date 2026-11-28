package io.github.pezmax.one.feature.me

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.core.model.ProfileStats
import io.github.pezmax.one.core.url.UrlNormalizer
import io.github.pezmax.one.data.SessionState
import io.github.pezmax.one.ui.AppViewModel
import io.github.pezmax.one.ui.nav.Dest
import io.github.pezmax.one.ui.component.EmptyState
import io.github.pezmax.one.ui.component.FileRow
import io.github.pezmax.one.ui.component.LoadingBox
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.takahashirinta.kanesumi.controls.MetroDivider
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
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
