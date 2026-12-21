package com.georgesak.customapplauncher

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Immutable display and launch metadata for an installed launchable activity.
 */
@Immutable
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
    private val appLauncher = AppLauncher(appContext)

    private val iconCacheMaxBytes: Int = run {
        val maxHeap = Runtime.getRuntime().maxMemory().coerceAtLeast(16L * 1024L * 1024L)
        (maxHeap / 16L).coerceIn(4L * 1024L * 1024L, 16L * 1024L * 1024L).toInt()
    }
    private val iconCache = object : LruCache<String, ImageBitmap>(iconCacheMaxBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 4).coerceAtLeast(1)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val iconLoadDispatcher = Dispatchers.IO.limitedParallelism(4)

    private val refreshPending = AtomicBoolean(false)
    private val refreshRunning = AtomicBoolean(false)

    @Volatile
    private var activityInfoByKey: Map<String, LauncherActivityInfo> = emptyMap()

    @Volatile
    private var loadedPackages: Set<String>? = null

    @Volatile
    private var loadedTargets: Set<Pair<String, UserHandle>>? = null

    @Volatile
    private var lastLoadedLocale: Locale? = null

    @Volatile
    private var lastLoadedProfiles: List<UserHandle>? = null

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

    private val componentCallbacks = object : ComponentCallbacks2 {
        override fun onConfigurationChanged(newConfig: Configuration) {
            if (Locale.getDefault() != lastLoadedLocale) {
                refreshApps()
            }
        }

        override fun onLowMemory() {
            iconCache.evictAll()
        }

        @Suppress("DEPRECATION")
        override fun onTrimMemory(level: Int) {
            when {
                level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                    level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                    iconCache.evictAll()
                }
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                    level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                    iconCache.trimToSize(iconCache.maxSize() / 2)
                }
            }
        }
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        appContext.registerComponentCallbacks(componentCallbacks)
        refreshApps()
    }

    fun refreshApps() {
        refreshPending.set(true)
        if (refreshRunning.compareAndSet(false, true)) {
            startRefreshLoop()
        }
    }

    fun refreshAppsIfNeeded() {
        if (_isLoading.value) {
            if (!refreshRunning.get()) {
                refreshApps()
            }
            return
        }
        scope.launch {
            if (Locale.getDefault() != lastLoadedLocale || orderedProfiles() != lastLoadedProfiles) {
                refreshApps()
            }
        }
    }

    private fun startRefreshLoop() {
        scope.launch {
            try {
                while (refreshPending.getAndSet(false)) {
                    performRefresh()
                }
            } finally {
                refreshRunning.set(false)
                if (refreshPending.get() && refreshRunning.compareAndSet(false, true)) {
                    startRefreshLoop()
                }
            }
        }
    }

    private fun performRefresh() {
        val currentLocale = Locale.getDefault()
        val profiles = orderedProfiles()
        val seenInProfile = HashSet<String>()
        val loaded = ArrayList<AppItem>()
        val newActivityInfoByKey = HashMap<String, LauncherActivityInfo>()
        val newLoadedPackages = HashSet<String>()
        val newLoadedTargets = HashSet<Pair<String, UserHandle>>()

        for (profile in profiles) {
            seenInProfile.clear()
            val activities = runCatching {
                launcherApps.getActivityList(null, profile)
            }.getOrDefault(emptyList())

            for (activityInfo in activities) {
                val pkgName = activityInfo.applicationInfo.packageName
                if (pkgName == appContext.packageName) continue
                if (!seenInProfile.add(pkgName)) continue

                val item = AppItem(
                    label = activityInfo.label.toString(),
                    packageName = pkgName,
                    componentName = activityInfo.componentName,
                    userHandle = profile
                )
                loaded.add(item)
                newActivityInfoByKey[item.stableKey] = activityInfo
                newLoadedPackages.add(pkgName)
                newLoadedTargets.add(pkgName to profile)
            }
        }

        loaded.sortWith { a, b ->
            val labelCmp = String.CASE_INSENSITIVE_ORDER.compare(a.label, b.label)
            if (labelCmp != 0) labelCmp else a.packageName.compareTo(b.packageName)
        }

        activityInfoByKey = newActivityInfoByKey
        loadedPackages = newLoadedPackages
        loadedTargets = newLoadedTargets
        lastLoadedLocale = currentLocale
        lastLoadedProfiles = profiles
        _apps.value = loaded
        _isLoading.value = false
    }

    fun getCachedIcon(stableKey: String): ImageBitmap? = iconCache.get(stableKey)

    suspend fun loadIcon(item: AppItem, sizePx: Int): ImageBitmap? {
        val targetPx = sizePx.coerceAtLeast(1)
        iconCache.get(item.stableKey)?.takeIf { it.width == targetPx }?.let { return it }

        return withContext(iconLoadDispatcher) {
            iconCache.get(item.stableKey)?.takeIf { it.width == targetPx }?.let {
                return@withContext it
            }

            val bitmap = try {
                val cachedInfoDrawable = activityInfoByKey[item.stableKey]?.getBadgedIcon(0)
                val drawable = cachedInfoDrawable ?: run {
                    val activities = launcherApps.getActivityList(item.packageName, item.userHandle)
                    (activities.firstOrNull { it.componentName == item.componentName }
                        ?: activities.firstOrNull())
                        ?.getBadgedIcon(0)
                        ?: appContext.packageManager.getApplicationIcon(item.packageName)
                }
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

    fun isPackageLaunchable(packageName: String): Boolean =
        loadedPackages?.contains(packageName) ?: appLauncher.isPackageLaunchable(packageName)

    fun isSavedTargetLaunchable(target: SavedLaunchTarget): Boolean {
        val serial = target.userSerialNumber ?: return isPackageLaunchable(target.packageName)
        val user = appLauncher.resolveExistingUserHandle(serial) ?: return false
        return loadedTargets?.contains(target.packageName to user)
            ?: appLauncher.isPackageLaunchableInProfile(target.packageName, user)
    }

    fun resolveUserHandleForTarget(target: SavedLaunchTarget): UserHandle? {
        if (target.userSerialNumber != null) {
            return appLauncher.resolveExistingUserHandle(target.userSerialNumber)
        }
        if (!target.className.isNullOrBlank()) {
            return Process.myUserHandle()
        }
        return _apps.value.firstOrNull { it.packageName == target.packageName }?.userHandle
            ?: if (!_isLoading.value) {
                null
            } else {
                appLauncher.findLaunchableProfileForPackage(target.packageName)
            }
    }

    fun nonPrimaryUserSerialOrNull(userHandle: UserHandle): Long? =
        appLauncher.nonPrimaryUserSerialOrNull(userHandle)

    fun tryLaunchItem(
        item: AppItem,
        launchContext: Context = appContext
    ): Boolean = appLauncher.tryLaunchItem(item, launchContext)

    fun close() {
        runCatching { appContext.unregisterComponentCallbacks(componentCallbacks) }
        runCatching { launcherApps.unregisterCallback(callback) }
        scope.cancel()
    }

    private fun orderedProfiles(): List<UserHandle> = appLauncher.orderedProfiles()

    private fun evictPackageFromCache(packageName: String) {
        val prefix = "$packageName:"
        for (key in iconCache.snapshot().keys) {
            if (key.startsWith(prefix)) {
                iconCache.remove(key)
            }
        }
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: InstalledAppsRepository? = null

        fun getInstance(context: Context): InstalledAppsRepository {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: InstalledAppsRepository(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
