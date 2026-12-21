package com.georgesak.customapplauncher

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast

/**
 * Lightweight translucent, zero-animation routing trampoline for HOME, launcher,
 * shortcut, and settings entry points.
 */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        suppressActivityTransitions()
        routeAndFinish(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        suppressActivityTransitions()
        routeAndFinish(intent)
    }

    private fun routeAndFinish(currentIntent: Intent?) {
        AppPickerNotificationHelper.showNotification(this, onlyIfMissing = true)

        val preferences = LauncherPreferences(applicationContext)
        val showPicker = LauncherRouting.shouldShowAppPicker(currentIntent)
        val targetPackage = preferences.getLastLaunchedApp()

        if (LauncherRouting.shouldAutoLaunchDefaultApp(showPicker, targetPackage)) {
            if (targetPackage != null &&
                AppLauncher(applicationContext).tryLaunchPackage(
                    packageName = targetPackage,
                    launchContext = this,
                    animate = false
                )
            ) {
                finishWithoutAnimation()
                return
            }

            preferences.clearLastLaunchedApp()
            Toast.makeText(this, R.string.error_saved_app_unavailable, Toast.LENGTH_SHORT).show()
        }

        val pickerIntent = Intent(this, AppPickerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_ANIMATION
            putExtra(LauncherRouting.EXTRA_SHOW_APP_PICKER, true)
            putExtra(
                LauncherRouting.EXTRA_FROM_HOME_INTENT,
                LauncherRouting.isHomeIntent(currentIntent)
            )
        }
        val options = runCatching {
            ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
        }.getOrNull()
        startActivity(pickerIntent, options)
        finishWithoutAnimation()
    }

    private fun suppressActivityTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
    }

    private fun finishWithoutAnimation() {
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
