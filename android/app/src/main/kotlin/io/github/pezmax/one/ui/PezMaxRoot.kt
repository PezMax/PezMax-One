package io.github.pezmax.one.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pezmax.one.data.SessionState
import io.github.pezmax.one.ui.i18n.LocalStrings
import io.github.pezmax.one.ui.i18n.Strings
import io.github.pezmax.one.feature.library.BookmarkDetailScreen
import io.github.pezmax.one.feature.community.CommunityScreen
import io.github.pezmax.one.feature.downloads.DownloadsScreen
import io.github.pezmax.one.feature.library.EbookDetailScreen
import io.github.pezmax.one.feature.me.FavoritesScreen
import io.github.pezmax.one.feature.library.FileDetailScreen
import io.github.pezmax.one.feature.home.HomeScreen
import io.github.pezmax.one.feature.library.LibraryScreen
import io.github.pezmax.one.feature.auth.LoginScreen
import io.github.pezmax.one.feature.me.MeScreen
import io.github.pezmax.one.feature.notice.NoticeDialog
import io.github.pezmax.one.feature.notice.NoticeListScreen
import io.github.pezmax.one.feature.reader.ReaderScreen
import io.github.pezmax.one.feature.settings.SettingsScreen
import io.github.pezmax.one.feature.me.UploadsScreen
import io.github.takahashirinta.kanesumi.controls.MetroButton
import io.github.takahashirinta.kanesumi.controls.MetroButtonKind
import io.github.takahashirinta.kanesumi.controls.MetroIconButton
import io.github.takahashirinta.kanesumi.controls.MetroProgressIndicator
import io.github.takahashirinta.kanesumi.core.insets.metroNavigationBarsPadding
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroColors
import io.github.takahashirinta.kanesumi.core.theme.LocalMetroTypography
import io.github.takahashirinta.kanesumi.core.theme.MetroIcon
import io.github.takahashirinta.kanesumi.core.theme.MetroText
import io.github.takahashirinta.kanesumi.structure.MetroShell
import io.github.takahashirinta.kanesumi.structure.bottomnav.MetroBottomNav
import io.github.takahashirinta.kanesumi.structure.bottomnav.MetroBottomNavItem
import io.github.pezmax.one.feature.downloads.DownloadBar
import io.github.pezmax.one.feature.community.CommunityViewModel
import io.github.pezmax.one.feature.notice.NoticeViewModel
import io.github.pezmax.one.feature.settings.UpdateViewModel
import io.github.pezmax.one.ui.nav.Dest

@Composable
fun PezMaxRoot() {
    val app: AppViewModel = viewModel()
    // 这几个功能 ViewModel 要在登录那一刻就订阅会话（弹窗、排行、更新检查），所以在根上先取一次；
    // 页面里再 viewModel() 拿到的是同一个 Activity 作用域实例。
    val notices: NoticeViewModel = viewModel()
    viewModel<CommunityViewModel>()
    viewModel<UpdateViewModel>()
    val strings = remember { Strings() }
    CompositionLocalProvider(LocalStrings provides strings) {
        val session by app.sessionState.collectAsState()
        when (session) {
            SessionState.LoggedOut -> LoginScreen(app)
            SessionState.Restoring -> RestoringScreen(app)
            is SessionState.LoggedIn -> Shell(app)
        }
        val popups by notices.popupQueue.collectAsState()
        popups.firstOrNull()?.let { notice ->
            NoticeDialog(notice = notice, onDismiss = { notices.confirm(notice) })
        }
        ToastHost(app)
    }
}

/**
 * 启动时的会话恢复：有 token 就先拉 getInfo。它同样可能因为网络卡住，
 * 所以这里不只是一个转圈——等久了给出「直接登录」的逃生口，谁也不会被关在启动页。
 */
@Composable
private fun RestoringScreen(app: AppViewModel) {
    val strings = LocalStrings.current
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            seconds++
        }
    }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MetroProgressIndicator()
        Spacer(Modifier.height(20.dp))
        MetroText(
            text = strings.restoring,
            color = LocalMetroColors.current.onSurfaceVariant,
            style = LocalMetroTypography.current.body,
        )
        if (seconds >= 8) {
            Spacer(Modifier.height(12.dp))
            MetroText(
                text = strings.restoreStuck,
                color = LocalMetroColors.current.onSurfaceVariant,
                style = LocalMetroTypography.current.caption,
            )
            Spacer(Modifier.height(16.dp))
            MetroButton(kind = MetroButtonKind.Accent, text = strings.skipRestore, onClick = app::skipRestore)
        }
    }
}

@Composable
private fun Shell(app: AppViewModel) {
    val stack by app.stack.collectAsState()
    val dest = stack.last()
    val strings = LocalStrings.current
    BackHandler(enabled = stack.size > 1) { app.back() }

    val navItems = listOf(
        MetroBottomNavItem(Icons.Filled.Home, strings.home),
        MetroBottomNavItem(Icons.AutoMirrored.Filled.MenuBook, strings.library),
        MetroBottomNavItem(Icons.Filled.Groups, strings.community),
        MetroBottomNavItem(Icons.Filled.Person, strings.me),
    )

    MetroShell(
        bottomBar = {
            Column {
                DownloadBar(onOpen = { app.open(Dest.Downloads) })
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(LocalMetroColors.current.surface)
                        .metroNavigationBarsPadding(),
                ) {
                    MetroBottomNav(
                        items = navItems,
                        selectedIndex = app.tabIndex,
                        onSelect = app::selectTab,
                    )
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            when (dest) {
                Dest.Home -> HomeScreen(app)
                Dest.Library -> LibraryScreen(app)
                Dest.Community -> CommunityScreen()
                Dest.Me -> MeScreen(app)
                Dest.Settings -> SettingsScreen(app)
                Dest.Downloads -> DownloadsScreen(app)
                Dest.Notices -> NoticeListScreen(app)
                Dest.MyFavorites -> FavoritesScreen(app)
                Dest.MyUploads -> UploadsScreen(app)
                is Dest.FileDetail -> FileDetailScreen(app, dest.file)
                is Dest.EbookDetail -> EbookDetailScreen(app, dest.ebook)
                is Dest.BookmarkDetail -> BookmarkDetailScreen(app, dest.bookmark)
                is Dest.Reader -> ReaderScreen(app, dest)
            }
        }
    }
}

@Composable
private fun ToastHost(app: AppViewModel) {
    val strings = LocalStrings.current
    val toast by app.toast.collectAsState()
    val current = toast ?: return
    // 外壳事件码在这里翻译；页面传来的 Text 已翻译过。
    val message = when (current) {
        is AppToast.Text -> current.text
        AppToast.SessionExpired -> strings.sessionExpired
        AppToast.ServerChanged -> strings.serverChanged
    }
    LaunchedEffect(current) {
        kotlinx.coroutines.delay(2600)
        app.clearToast()
    }
    Box(
        Modifier
            .fillMaxSize()
            .padding(bottom = 72.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier
                .padding(16.dp)
                .background(LocalMetroColors.current.surfaceVariant)
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetroText(
                text = message,
                style = LocalMetroTypography.current.body,
                color = LocalMetroColors.current.onSurface,
            )
            MetroIconButton(onClick = { app.clearToast() }) {
                MetroIcon(Icons.Filled.Close, strings.close, size = 16.dp)
            }
        }
    }
}
