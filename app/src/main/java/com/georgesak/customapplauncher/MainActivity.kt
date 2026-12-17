package com.georgesak.customapplauncher

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.georgesak.customapplauncher.ui.AppListScreen
import com.georgesak.customapplauncher.ui.theme.CustomAppLauncherTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppPickerViewModel by viewModels {
        AppPickerViewModel.factory(applicationContext)
    }
    private var notificationsEnabled by mutableStateOf(true)

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _: Boolean ->
            notificationsEnabled = areAppPickerNotificationsEnabled()
            if (notificationsEnabled) {
                createNotificationChannel()
                showAppPickerNotification()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        createNotificationChannel()
        notificationsEnabled = areAppPickerNotificationsEnabled()
        if (notificationsEnabled) {
            showAppPickerNotification()
        }

        if (tryHandleAutoLaunch(intent)) {
            finish()
            return
        }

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

            CustomAppLauncherTheme {
                AppListScreen(
                    apps = apps,
                    selectedPackageName = selectedPackageName,
                    isLoading = isLoading,
                    notificationsEnabled = notificationsEnabled,
                    getCachedIcon = viewModel::getCachedIcon,
                    loadIcon = viewModel::loadIcon,
                    onSelectDefaultApp = ::handleSelectDefaultApp,
                    onLaunchAppOnce = ::handleLaunchAppOnce,
                    onClearDefaultApp = ::handleClearDefaultApp,
                    onChangeHomeLauncherClick = ::openHomeSettings,
                    onEnableNotificationsClick = ::handleEnableNotificationsClick
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        notificationsEnabled = areAppPickerNotificationsEnabled()
        if (notificationsEnabled) {
            showAppPickerNotification()
        }

        if (tryHandleAutoLaunch(intent)) {
            finish()
            return
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return

        notificationsEnabled = areAppPickerNotificationsEnabled()
        if (notificationsEnabled) {
            showAppPickerNotification()
        }
        viewModel.syncSelectedPackage()
        viewModel.refreshApps()
    }

    private fun tryHandleAutoLaunch(currentIntent: Intent?): Boolean {
        val showPicker = LauncherRouting.shouldShowAppPicker(currentIntent)
        val targetPackage = viewModel.syncSelectedPackage()
        if (!LauncherRouting.shouldAutoLaunchDefaultApp(showPicker, targetPackage)) {
            return false
        }

        val packageToLaunch = targetPackage ?: return false
        if (viewModel.tryLaunchPackage(packageToLaunch)) {
            return true
        }

        viewModel.clearDefaultPackage()
        Toast.makeText(this, R.string.error_saved_app_unavailable, Toast.LENGTH_SHORT).show()
        return false
    }

    private fun handleSelectDefaultApp(item: AppItem) {
        if (viewModel.tryLaunchItem(item)) {
            viewModel.setDefaultPackage(item.packageName)
            notificationsEnabled = areAppPickerNotificationsEnabled()
            if (notificationsEnabled) {
                showAppPickerNotification()
            }
            finish()
        } else {
            Toast.makeText(this, R.string.error_cannot_launch_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleLaunchAppOnce(item: AppItem) {
        if (!viewModel.tryLaunchItem(item)) {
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

    private fun areAppPickerNotificationsEnabled(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            return false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = notificationManager.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }

        return true
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = getString(R.string.notification_channel_name)
            val descriptionText = getString(R.string.notification_channel_description)
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(NOTIFICATION_CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun showAppPickerNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!areAppPickerNotificationsEnabled()) {
            return
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(LauncherRouting.EXTRA_SHOW_APP_PICKER, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setOngoing(true)

        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            notificationsEnabled = false
        }
    }

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "app_picker_channel"
        private const val NOTIFICATION_ID = 1
    }
}
