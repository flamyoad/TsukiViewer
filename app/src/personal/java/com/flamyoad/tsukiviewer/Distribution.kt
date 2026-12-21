package com.flamyoad.tsukiviewer

import androidx.preference.PreferenceManager
import com.flamyoad.tsukiviewer.ui.settings.preferences.MainPreferences

internal const val USE_SAF = false

internal fun LauncherActivity.homeActivity(): Class<*> {
    val prefs = PreferenceManager.getDefaultSharedPreferences(this)
    return if (prefs.getBoolean(MainPreferences.USE_COMPOSE_UI, true)) {
        ComposeMainActivity::class.java
    } else MainActivity::class.java
}
