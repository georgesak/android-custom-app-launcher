package com.georgesak.customapplauncher

import android.content.Context
import android.os.Process
import android.os.UserHandle
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates installed app loading, icon caching, and default home-app selection state.
 */
class AppPickerViewModel(
    private val repository: InstalledAppsRepository,
    private val preferences: LauncherPreferences,
    private val closeRepositoryOnClear: Boolean = false
) : ViewModel() {

    val apps: StateFlow<List<AppItem>> = repository.apps
    val isLoading: StateFlow<Boolean> = repository.isLoading

    private val _selectedPackageName = MutableStateFlow<String?>(null)
    val selectedPackageName: StateFlow<String?> = _selectedPackageName.asStateFlow()

    private val _selectedUserHandle = MutableStateFlow<UserHandle?>(null)
    val selectedUserHandle: StateFlow<UserHandle?> = _selectedUserHandle.asStateFlow()

    init {
        syncSelectedPackage()
        viewModelScope.launch {
            repository.apps.collect {
                if (!repository.isLoading.value) {
                    syncSelectedPackage()
                }
            }
        }
    }

    fun syncSelectedPackage(): String? {
        val target = preferences.getSavedTarget()
        if (target == null) {
            _selectedPackageName.value = null
            _selectedUserHandle.value = null
            return null
        }

        if (!repository.isLoading.value) {
            if (!repository.isSavedTargetLaunchable(target)) {
                preferences.clearLastLaunchedApp()
                _selectedPackageName.value = null
                _selectedUserHandle.value = null
                return null
            }
            _selectedPackageName.value = target.packageName
            _selectedUserHandle.value = repository.resolveUserHandleForTarget(target)
            return target.packageName
        }

        _selectedPackageName.value = target.packageName
        _selectedUserHandle.value = if (target.userSerialNumber != null) {
            repository.resolveUserHandleForTarget(target)
        } else {
            Process.myUserHandle()
        }
        return target.packageName
    }

    fun setDefaultItem(item: AppItem) {
        val userSerial = repository.nonPrimaryUserSerialOrNull(item.userHandle)
        preferences.setLastLaunchedApp(
            packageName = item.packageName,
            className = item.componentName.className,
            userSerialNumber = userSerial
        )
        _selectedPackageName.value = item.packageName
        _selectedUserHandle.value = item.userHandle
    }

    fun clearDefaultPackage() {
        preferences.clearLastLaunchedApp()
        _selectedPackageName.value = null
        _selectedUserHandle.value = null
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

    fun refreshApps() = repository.refreshApps()

    fun refreshAppsIfNeeded() = repository.refreshAppsIfNeeded()

    override fun onCleared() {
        super.onCleared()
        if (closeRepositoryOnClear) {
            repository.close()
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(AppPickerViewModel::class.java)) {
                        return AppPickerViewModel(
                            repository = InstalledAppsRepository.getInstance(appContext),
                            preferences = LauncherPreferences(appContext),
                            closeRepositoryOnClear = false
                        ) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}
