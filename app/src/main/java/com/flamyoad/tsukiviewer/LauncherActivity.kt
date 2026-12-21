package com.flamyoad.tsukiviewer

import android.content.Intent
import com.flamyoad.tsukiviewer.security.LockableActivity

class LauncherActivity : LockableActivity() {
    override fun onAppUnlocked() {
        val intent = Intent(this, homeActivity())
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
