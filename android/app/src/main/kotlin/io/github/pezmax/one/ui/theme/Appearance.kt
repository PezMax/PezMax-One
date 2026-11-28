package io.github.pezmax.one.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.pezmax.one.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow

/** 外观状态：设置页改动立即生效（不靠重启或重新读 SharedPreferences）。 */
object AppearanceState {
    val accent = MutableStateFlow("system")
    val themeMode = MutableStateFlow("system")
    private var bound = false

    fun bind() {
        if (bound) return
        bound = true
        accent.value = ServiceLocator.settings.accent
        themeMode.value = ServiceLocator.settings.themeMode
    }
}

@Composable
fun resolveDarkTheme(): Boolean {
    val mode by AppearanceState.themeMode.collectAsState()
    return when (mode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
}
