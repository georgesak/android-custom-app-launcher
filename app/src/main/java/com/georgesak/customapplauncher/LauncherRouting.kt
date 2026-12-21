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

    fun directLaunchFlags(): Int = Intent.FLAG_ACTIVITY_NEW_TASK

    fun createDirectLaunchIntent(packageName: String, className: String): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            addFlags(directLaunchFlags())
            setClassName(packageName, className)
        }
    }

    fun createDirectLaunchIntent(componentName: ComponentName): Intent {
        return createDirectLaunchIntent(
            packageName = componentName.packageName,
            className = componentName.className
        )
    }
}
