package com.georgesak.customapplauncher

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import com.georgesak.customapplauncher.ui.AppListScreen
import com.georgesak.customapplauncher.ui.theme.CustomAppLauncherTheme

/**
 * Jetpack Compose app picker UI, separated from [MainActivity] so pressing Home
 * never initializes Compose or draws an opaque window when redirecting to the default app.
 */
class AppPickerActivity : ComponentActivity() {
    private val viewModel: AppPickerViewModel by viewModels {
        AppPickerViewModel.factory(applicationContext)
    }
    private var notificationsEnabled by mutableStateOf(true)
    private var fromHomeIntent by mutableStateOf(false)
    private var isDefaultHomeApp by mutableStateOf(false)

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _: Boolean ->
            refreshNotificationState()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        fromHomeIntent = intent?.getBooleanExtra(LauncherRouting.EXTRA_FROM_HOME_INTENT, false) == true

        if (savedInstanceState == null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val apps by viewModel.apps.collectAsState()
            val isLoading by viewModel.isLoading.collectAsState()
            val selectedPackageName by viewModel.selectedPackageName.collectAsState()
            val selectedUserHandle by viewModel.selectedUserHandle.collectAsState()

            val getCachedIcon = remember(viewModel) { viewModel::getCachedIcon }
            val loadIcon = remember(viewModel) { viewModel::loadIcon }
            val onSelectDefaultApp = remember { ::handleSelectDefaultApp }
            val onLaunchAppOnce = remember { ::handleLaunchAppOnce }
            val onClearDefaultApp = remember { ::handleClearDefaultApp }
            val onChangeHomeLauncherClick = remember { ::openHomeSettings }
            val onEnableNotificationsClick = remember { ::handleEnableNotificationsClick }

            BackHandler(
                enabled = LauncherRouting.shouldConsumeBackOnPicker(
                    isDefaultHomeApp = isDefaultHomeApp,
                    fromHomeIntent = fromHomeIntent,
                    selectedPackageName = selectedPackageName
                )
            ) {}

            CustomAppLauncherTheme {
                AppListScreen(
                    apps = apps,
                    selectedPackageName = selectedPackageName,
                    selectedUserHandle = selectedUserHandle,
                    isLoading = isLoading,
                    notificationsEnabled = notificationsEnabled,
                    getCachedIcon = getCachedIcon,
                    loadIcon = loadIcon,
                    onSelectDefaultApp = onSelectDefaultApp,
                    onLaunchAppOnce = onLaunchAppOnce,
                    onClearDefaultApp = onClearDefaultApp,
                    onChangeHomeLauncherClick = onChangeHomeLauncherClick,
                    onEnableNotificationsClick = onEnableNotificationsClick
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        fromHomeIntent = intent.getBooleanExtra(LauncherRouting.EXTRA_FROM_HOME_INTENT, false)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            isDefaultHomeApp = isCurrentAppDefaultHome()
            refreshNotificationState()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return

        isDefaultHomeApp = isCurrentAppDefaultHome()
        refreshNotificationState()
        viewModel.syncSelectedPackage()
        viewModel.refreshAppsIfNeeded()
    }

    private fun refreshNotificationState() {
        notificationsEnabled = AppPickerNotificationHelper.showNotification(
            this,
            onlyIfMissing = true
        )
    }

    private fun isCurrentAppDefaultHome(): Boolean {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.resolveActivity(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()
        return resolveInfo?.activityInfo?.packageName == packageName
    }

    private fun handleSelectDefaultApp(item: AppItem) {
        if (viewModel.tryLaunchItem(item, launchContext = this)) {
            viewModel.setDefaultItem(item)
            AppPickerNotificationHelper.ensureNotificationAsync(applicationContext)
            finish()
        } else {
            Toast.makeText(this, R.string.error_cannot_launch_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleLaunchAppOnce(item: AppItem) {
        if (!viewModel.tryLaunchItem(item, launchContext = this)) {
            Toast.makeText(this, R.string.error_cannot_launch_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleClearDefaultApp() {
        viewModel.clearDefaultPackage()
        Toast.makeText(this, R.string.default_app_cleared, Toast.LENGTH_SHORT).show()
    }

    private fun tryStartSettingsIntent(intent: Intent): Boolean {
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun openHomeSettings() {
        if (tryStartSettingsIntent(Intent(Settings.ACTION_HOME_SETTINGS))) {
            return
        }
        if (tryStartSettingsIntent(Intent(Settings.ACTION_SETTINGS))) {
            return
        }
        Toast.makeText(this, R.string.error_cannot_open_settings, Toast.LENGTH_SHORT).show()
    }

    private fun handleEnableNotificationsClick() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED &&
            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        openNotificationSettings()
    }

    private fun openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationSettingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
            if (tryStartSettingsIntent(notificationSettingsIntent)) {
                return
            }
        }

        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        if (tryStartSettingsIntent(appDetailsIntent)) {
            return
        }

        Toast.makeText(this, R.string.error_cannot_open_settings, Toast.LENGTH_SHORT).show()
    }
}
