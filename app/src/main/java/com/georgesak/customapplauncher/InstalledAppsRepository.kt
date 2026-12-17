package com.georgesak.customapplauncher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Immutable display and launch metadata for an installed launchable activity.
 */
data class AppItem(
    val label: String,
    val packageName: String,
    val componentName: ComponentName,
    val userHandle: UserHandle
) {
    val stableKey: String = "${packageName}:${componentName.className}:${userHandle.hashCode()}"
}

/**
 * Queries launchable apps across user/work profiles off the main thread, observes package
 * changes via [LauncherApps.Callback], and caches downsampled app icons.
 */
class InstalledAppsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val launcherApps =
        appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager =
        appContext.getSystemService(Context.USER_SERVICE) as UserManager

    private val iconCache = LruCache<String, ImageBitmap>(150)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val refreshMutex = Mutex()

    private val _apps = MutableStateFlow<List<AppItem>>(emptyList())
    val apps: StateFlow<List<AppItem>> = _apps.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            evictPackageFromCache(packageName)
            refreshApps()
        }

        override fun onPackageAdded(packageName: String, user: UserHandle) {
            evictPackageFromCache(packageName)
            refreshApps()
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            evictPackageFromCache(packageName)
            refreshApps()
        }

        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) {
            packageNames.forEach(::evictPackageFromCache)
            refreshApps()
        }

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) {
            packageNames.forEach(::evictPackageFromCache)
            refreshApps()
        }
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        refreshApps()
    }

    fun refreshApps() {
        scope.launch {
            refreshMutex.withLock {
                val profiles = orderedProfiles()
                val seen = HashSet<Pair<String, UserHandle>>()
                val loaded = ArrayList<AppItem>()

                for (profile in profiles) {
                    val activities = runCatching {
                        launcherApps.getActivityList(null, profile)
                    }.getOrDefault(emptyList())

                    for (activityInfo in activities) {
                        val pkgName = activityInfo.applicationInfo.packageName
                        if (pkgName == appContext.packageName) continue
                        if (!seen.add(pkgName to profile)) continue

                        loaded.add(
                            AppItem(
                                label = activityInfo.label.toString(),
                                packageName = pkgName,
                                componentName = activityInfo.componentName,
                                userHandle = profile
                            )
                        )
                    }
                }

                _apps.value = loaded
                _isLoading.value = false
            }
        }
    }

    fun getCachedIcon(stableKey: String): ImageBitmap? = iconCache.get(stableKey)

    suspend fun loadIcon(item: AppItem, sizePx: Int): ImageBitmap? {
        iconCache.get(item.stableKey)?.let { return it }

        return withContext(Dispatchers.Default) {
            iconCache.get(item.stableKey)?.let { return@withContext it }

            val targetPx = sizePx.coerceAtLeast(1)
            val bitmap = try {
                val drawable = launcherApps.getActivityList(item.packageName, item.userHandle)
                    .firstOrNull { it.componentName == item.componentName }
                    ?.getBadgedIcon(0)
                    ?: launcherApps.getActivityList(item.packageName, item.userHandle)
                        .firstOrNull()
                        ?.getBadgedIcon(0)
                    ?: appContext.packageManager.getApplicationIcon(item.packageName)
                drawable.toBitmap(width = targetPx, height = targetPx).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (_: Exception) {
                null
            }

            if (bitmap != null) {
                iconCache.put(item.stableKey, bitmap)
            }
            bitmap
        }
    }

    fun isPackageLaunchable(packageName: String): Boolean {
        return orderedProfiles().any { profile ->
            runCatching {
                launcherApps.getActivityList(packageName, profile).isNotEmpty()
            }.getOrDefault(false)
        }
    }

    fun tryLaunchItem(item: AppItem): Boolean {
        return try {
            launcherApps.startMainActivity(item.componentName, item.userHandle, null, null)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun tryLaunchPackage(packageName: String): Boolean {
        for (profile in orderedProfiles()) {
            val info = runCatching {
                launcherApps.getActivityList(packageName, profile).firstOrNull()
            }.getOrNull()
            if (info != null) {
                val launched = try {
                    launcherApps.startMainActivity(info.componentName, profile, null, null)
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                } catch (_: SecurityException) {
                    false
                } catch (_: IllegalArgumentException) {
                    false
                }
                if (launched) return true
            }
        }

        val fallbackIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            ?: return false
        fallbackIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )
        return try {
            appContext.startActivity(fallbackIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun close() {
        runCatching { launcherApps.unregisterCallback(callback) }
        scope.cancel()
    }

    private fun orderedProfiles(): List<UserHandle> {
        val myUser = Process.myUserHandle()
        val profiles = runCatching { userManager.userProfiles }.getOrNull().orEmpty()
        if (profiles.isEmpty()) return listOf(myUser)
        return listOf(myUser) + profiles.filter { it != myUser }
    }

    private fun evictPackageFromCache(packageName: String) {
        val prefix = "$packageName:"
        for (key in iconCache.snapshot().keys) {
            if (key.startsWith(prefix)) {
                iconCache.remove(key)
            }
        }
    }
}
