package com.georgesak.customapplauncher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/**
 * Lightweight launcher helper shared by the translucent [MainActivity] trampoline
 * and [InstalledAppsRepository].
 */
class AppLauncher(context: Context) {
    private val appContext = context.applicationContext
    private val launcherApps: LauncherApps by lazy {
        appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    }
    private val userManager: UserManager by lazy {
        appContext.getSystemService(Context.USER_SERVICE) as UserManager
    }

    fun orderedProfiles(): List<UserHandle> {
        val myUser = Process.myUserHandle()
        val profiles = runCatching { userManager.userProfiles }.getOrNull().orEmpty()
        if (profiles.isEmpty()) return listOf(myUser)
        return listOf(myUser) + profiles.filter { it != myUser }
    }

    fun isPackageLaunchable(packageName: String): Boolean {
        return orderedProfiles().any { profile ->
            runCatching {
                launcherApps.getActivityList(packageName, profile).isNotEmpty()
            }.getOrDefault(false)
        }
    }

    fun tryLaunchItem(item: AppItem, launchContext: Context = appContext): Boolean =
        tryLaunchComponent(item.componentName, item.userHandle, launchContext)

    fun tryLaunchComponent(
        componentName: ComponentName,
        userHandle: UserHandle,
        launchContext: Context = appContext
    ): Boolean {
        if (userHandle == Process.myUserHandle() &&
            tryLaunchDirectComponent(
                launchContext = launchContext,
                packageName = componentName.packageName,
                className = componentName.className
            )
        ) {
            return true
        }

        return try {
            launcherApps.startMainActivity(componentName, userHandle, null, null)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun tryLaunchPackage(
        packageName: String,
        launchContext: Context = appContext,
        onPrimaryComponentResolved: ((ComponentName) -> Unit)? = null
    ): Boolean {
        for (profile in orderedProfiles()) {
            val info = runCatching {
                launcherApps.getActivityList(packageName, profile).firstOrNull()
            }.getOrNull()
            if (info != null &&
                tryLaunchComponent(info.componentName, profile, launchContext)
            ) {
                if (profile == Process.myUserHandle()) {
                    onPrimaryComponentResolved?.invoke(info.componentName)
                }
                return true
            }
        }

        val fallbackIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            ?: return false
        fallbackIntent.flags = LauncherRouting.directLaunchFlags()
        fallbackIntent.setPackage(null)
        fallbackIntent.removeCategory(Intent.CATEGORY_LAUNCHER)
        return try {
            launchContext.startActivity(fallbackIntent)
            fallbackIntent.component?.let { onPrimaryComponentResolved?.invoke(it) }
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        fun tryLaunchDirectComponent(
            launchContext: Context,
            packageName: String,
            className: String
        ): Boolean {
            val intent = LauncherRouting.createDirectLaunchIntent(packageName, className)
            return try {
                launchContext.startActivity(intent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }
        }
    }
}
