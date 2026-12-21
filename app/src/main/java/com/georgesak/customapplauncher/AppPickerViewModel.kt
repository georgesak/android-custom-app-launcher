package com.georgesak.customapplauncher

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates installed app loading, icon caching, and default home-app selection state.
 */
class AppPickerViewModel(
    private val repository: InstalledAppsRepository,
    private val preferences: LauncherPreferences
) : ViewModel() {

    val apps: StateFlow<List<AppItem>> = repository.apps
    val isLoading: StateFlow<Boolean> = repository.isLoading

    private val _selectedPackageName = MutableStateFlow<String?>(null)
    val selectedPackageName: StateFlow<String?> = _selectedPackageName.asStateFlow()

    init {
        syncSelectedPackage()
    }

    fun syncSelectedPackage(): String? {
        val saved = preferences.getLastLaunchedApp()
        if (saved != null && !repository.isPackageLaunchable(saved)) {
            preferences.clearLastLaunchedApp()
            _selectedPackageName.value = null
            return null
        }
        _selectedPackageName.value = saved
        return saved
    }

    fun setDefaultItem(item: AppItem) {
        val className = if (item.userHandle == android.os.Process.myUserHandle()) {
            item.componentName.className
        } else {
            null
        }
        preferences.setLastLaunchedApp(item.packageName, className)
        _selectedPackageName.value = item.packageName
    }

    fun setDefaultPackage(packageName: String) {
        preferences.setLastLaunchedApp(packageName, null)
        _selectedPackageName.value = packageName
    }

    fun clearDefaultPackage() {
        preferences.clearLastLaunchedApp()
        _selectedPackageName.value = null
    }

    fun getCachedIcon(stableKey: String): ImageBitmap? = repository.getCachedIcon(stableKey)

    suspend fun loadIcon(item: AppItem, sizePx: Int): ImageBitmap? =
        repository.loadIcon(item, sizePx)

    fun tryLaunchItem(item: AppItem, launchContext: Context? = null): Boolean =
        if (launchContext != null) {
            repository.tryLaunchItem(item, launchContext = launchContext)
        } else {
            repository.tryLaunchItem(item)
        }

    fun tryLaunchPackage(packageName: String): Boolean = repository.tryLaunchPackage(packageName)

    fun refreshApps() = repository.refreshApps()

    override fun onCleared() {
        super.onCleared()
        repository.close()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(AppPickerViewModel::class.java)) {
                        return AppPickerViewModel(
                            repository = InstalledAppsRepository(appContext),
                            preferences = LauncherPreferences(appContext)
                        ) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}
