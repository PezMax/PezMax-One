package io.github.pezmax.one

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
            PezMaxTheme(darkTheme = darkTheme, accent = accent) {
                PezMaxRoot()
            }
        }
    }
}
