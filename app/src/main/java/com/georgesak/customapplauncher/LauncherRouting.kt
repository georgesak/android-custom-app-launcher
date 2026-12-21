package com.georgesak.customapplauncher

import android.content.ComponentName
import android.content.Intent

/**
 * Pure intent-routing logic deciding whether to open the app picker or auto-launch
 * the user's selected home-replacement app.
 */
object LauncherRouting {
    const val EXTRA_SHOW_APP_PICKER = "show_app_picker"
    const val EXTRA_FROM_HOME_INTENT = "from_home_intent"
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

    fun isHomeIntent(categories: Set<String>?): Boolean {
        return categories?.contains(Intent.CATEGORY_HOME) == true
    }

    fun isHomeIntent(intent: Intent?): Boolean {
        return isHomeIntent(intent?.categories)
    }

    fun shouldConsumeBackOnPicker(
        isDefaultHomeApp: Boolean,
        fromHomeIntent: Boolean,
        selectedPackageName: String?
    ): Boolean {
        return isDefaultHomeApp && fromHomeIntent && selectedPackageName.isNullOrBlank()
    }

    fun shouldAutoLaunchDefaultApp(showAppPicker: Boolean, lastLaunchedPackage: String?): Boolean {
        return !showAppPicker && !lastLaunchedPackage.isNullOrBlank()
    }

    fun mainLaunchFlags(animate: Boolean): Int {
        val baseFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        return if (animate) baseFlags else baseFlags or Intent.FLAG_ACTIVITY_NO_ANIMATION
    }

    fun createMainLaunchIntent(componentName: ComponentName, animate: Boolean = true): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(componentName.packageName)
            component = componentName
            addFlags(mainLaunchFlags(animate))
        }
    }
}
