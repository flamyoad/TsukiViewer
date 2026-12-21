package com.flamyoad.tsukiviewer.ui

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.StateFlow

fun <T> ComponentActivity.installReaderUi(
    enabled: StateFlow<Boolean>,
    timeout: StateFlow<T>,
    timeoutLabel: (T) -> String,
    restart: () -> Unit,
    volumeHandler: (((KeyEvent) -> Boolean)?) -> Unit,
    changeLock: (Boolean) -> Unit,
    pickTimeout: () -> Unit
) {
    setContent {
        val locked by enabled.collectAsState()
        val duration by timeout.collectAsState()
        TsukiViewerApp(
            onRestartApp = restart,
            onQuitApp = ::finish,
            setReaderVolumeHandler = volumeHandler,
            appLockEnabled = locked,
            onAppLockChange = changeLock,
            appLockTimeoutLabel = timeoutLabel(duration),
            onAppLockTimeoutClick = pickTimeout
        )
    }
}
