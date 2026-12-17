package com.georgesak.customapplauncher

import android.content.Intent

/**
 * Pure intent-routing logic deciding whether to open the app picker or auto-launch
 * the user's selected home-replacement app.
 */
object LauncherRouting {
    const val EXTRA_SHOW_APP_PICKER = "show_app_picker"
    const val ACTION_SHOW_APP_PICKER = "com.georgesak.customapplauncher.ACTION_SHOW_APP_PICKER"

    fun shouldShowAppPicker(hasShowPickerExtra: Boolean, action: String?): Boolean {
        return hasShowPickerExtra ||
            action == Intent.ACTION_APPLICATION_PREFERENCES ||
            action == ACTION_SHOW_APP_PICKER
    }

    fun shouldShowAppPicker(intent: Intent?): Boolean {
        if (intent == null) return false
        return shouldShowAppPicker(
            hasShowPickerExtra = intent.getBooleanExtra(EXTRA_SHOW_APP_PICKER, false),
            action = intent.action
        )
    }

    fun shouldAutoLaunchDefaultApp(showAppPicker: Boolean, lastLaunchedPackage: String?): Boolean {
        return !showAppPicker && !lastLaunchedPackage.isNullOrBlank()
    }
}
