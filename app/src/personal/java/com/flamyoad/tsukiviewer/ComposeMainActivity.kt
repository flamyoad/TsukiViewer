package com.flamyoad.tsukiviewer

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import com.flamyoad.tsukiviewer.security.LockableActivity
import androidx.activity.enableEdgeToEdge
import com.flamyoad.tsukiviewer.ui.installReaderUi

class ComposeMainActivity : LockableActivity() {
    private var readerVolumeHandler: ((KeyEvent) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isVolume = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (isVolume && !appLock.isLocked && readerVolumeHandler?.invoke(event) == true) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // AppCompat installs its own content view, so set the Activity owners
        // on the window before Navigation 3 looks up its Back dispatcher.
        initializeViewTreeOwners()
        installReaderUi(
            appLock.enabled, appLock.timeout, { getString(it.label) },
            ::restartApp, { readerVolumeHandler = it }, ::requestAppLockChange, ::showAppLockTimeoutPicker
        )
    }

    private fun restartApp() {
        val intent = Intent(this, LauncherActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
