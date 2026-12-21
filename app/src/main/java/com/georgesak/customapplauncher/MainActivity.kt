package com.georgesak.customapplauncher

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Lightweight translucent routing trampoline for HOME, launcher, shortcut, and
 * settings entry points using a zero-IPC direct component launch fast path.
 */
class MainActivity : Activity() {
    private val preferences by lazy(LazyThreadSafetyMode.NONE) {
        LauncherPreferences(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        routeAndFinish(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeAndFinish(intent)
    }

    private fun routeAndFinish(currentIntent: Intent?) {
        val appContext = applicationContext
        val showPicker = LauncherRouting.shouldShowAppPicker(currentIntent)
        val target = if (!showPicker) preferences.getSavedTarget() else null

        if (target != null &&
            LauncherRouting.shouldAutoLaunchDefaultApp(showPicker, target.packageName)
        ) {
            val launchedFast = target.userSerialNumber == null &&
                !target.className.isNullOrBlank() &&
                AppLauncher.tryLaunchDirectComponent(this, target.packageName, target.className)
            val launched = launchedFast || AppLauncher(appContext).tryLaunchSavedTarget(
                target = target,
                launchContext = this,
                onTargetResolved = preferences::setLastLaunchedApp
            )
            if (launched) {
                finish()
                AppPickerNotificationHelper.ensureNotificationAsync(appContext)
                return
            }

            preferences.clearLastLaunchedApp()
            Toast.makeText(this, R.string.error_saved_app_unavailable, Toast.LENGTH_SHORT).show()
        }

        val pickerIntent = Intent(this, AppPickerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(LauncherRouting.EXTRA_SHOW_APP_PICKER, true)
            putExtra(
                LauncherRouting.EXTRA_FROM_HOME_INTENT,
                LauncherRouting.isHomeIntent(currentIntent)
            )
        }
        startActivity(pickerIntent)
        finish()
        AppPickerNotificationHelper.ensureNotificationAsync(appContext)
    }
}
