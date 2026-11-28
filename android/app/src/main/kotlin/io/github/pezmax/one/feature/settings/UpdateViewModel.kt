package io.github.pezmax.one.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.update.UpdateInfo
import io.github.pezmax.one.data.SessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 更新检查（docs/RELEASES.md）：登录后按 24 小时节流查一次，设置页可强制查。
 * 资产挑选与版本比较在 core 的 UpdateChecker。
 */
class UpdateViewModel : ViewModel() {
    private val updates = ServiceLocator.updates
    private val settings = ServiceLocator.settings

    private val _update = MutableStateFlow<UpdateInfo?>(null)
    val update: StateFlow<UpdateInfo?> = _update.asStateFlow()

    init {
        viewModelScope.launch {
            ServiceLocator.session.state.collect { state ->
                when (state) {
                    is SessionState.LoggedIn -> check(force = false)
                    SessionState.LoggedOut -> _update.value = null
                    SessionState.Restoring -> Unit
                }
            }
        }
    }

    fun check(force: Boolean, onDone: ((UpdateInfo?) -> Unit)? = null) {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { updates.check(force) }
            if (info != null && info.version.normalized == settings.skippedVersion) {
                onDone?.invoke(null)
                return@launch
            }
            _update.value = info
            onDone?.invoke(info)
        }
    }

    fun skip() {
        _update.value?.let { settings.skippedVersion = it.version.normalized }
        _update.value = null
    }
}
