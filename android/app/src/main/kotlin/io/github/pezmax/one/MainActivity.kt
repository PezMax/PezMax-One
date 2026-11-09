package io.github.pezmax.one

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import io.github.pezmax.one.ui.PezMaxRoot
import io.github.pezmax.one.ui.theme.AppearanceState
import io.github.pezmax.one.ui.theme.PezMaxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppearanceState.bind()
        setContent {
            val accent by AppearanceState.accent.collectAsState()
            val darkTheme = io.github.pezmax.one.ui.theme.resolveDarkTheme()
            // 状态栏 / 导航栏图标跟着应用主题走。应用的深浅是设置里的选择，不一定等于系统主题，
            // 只靠 enableEdgeToEdge() 的 auto 会在深色界面里留一排看不见的黑图标。
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            PezMaxTheme(darkTheme = darkTheme, accent = accent) {
                PezMaxRoot()
            }
        }
    }
}
