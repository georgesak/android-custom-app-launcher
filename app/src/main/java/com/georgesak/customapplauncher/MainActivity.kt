package com.georgesak.customapplauncher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import java.util.concurrent.Executors

/**
 * Lightweight translucent routing trampoline for HOME, launcher, shortcut, and
 * settings entry points using a zero-IPC direct component launch fast path.
 */
class MainActivity : Activity() {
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
        val preferences = LauncherPreferences(appContext)
        val showPicker = LauncherRouting.shouldShowAppPicker(currentIntent)
        val targetPackage = preferences.getLastLaunchedApp()

        if (LauncherRouting.shouldAutoLaunchDefaultApp(showPicker, targetPackage) &&
            targetPackage != null
        ) {
            val cachedClass = preferences.getLastLaunchedClass()
            val launchedFast = !cachedClass.isNullOrBlank() &&
                AppLauncher.tryLaunchDirectComponent(this, targetPackage, cachedClass)
            val launched = launchedFast || AppLauncher(appContext).tryLaunchPackage(
                packageName = targetPackage,
                launchContext = this,
                onPrimaryComponentResolved = { resolved ->
                    preferences.setLastLaunchedApp(resolved.packageName, resolved.className)
                }
            )
            if (launched) {
                finish()
                ensureNotificationAsync(appContext)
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
        ensureNotificationAsync(appContext)
    }

    companion object {
        private val notificationExecutor = Executors.newSingleThreadExecutor()

        private fun ensureNotificationAsync(appContext: Context) {
            notificationExecutor.execute {
                AppPickerNotificationHelper.showNotification(appContext, onlyIfMissing = true)
            }
        }
    }
}
