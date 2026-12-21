package com.georgesak.customapplauncher

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/**
 * Lightweight launcher helper shared by the translucent [MainActivity] trampoline
 * and [InstalledAppsRepository].
 */
class AppLauncher(context: Context) {
    private val appContext = context.applicationContext
    private val launcherApps =
        appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager =
        appContext.getSystemService(Context.USER_SERVICE) as UserManager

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

    fun tryLaunchItem(
        item: AppItem,
        launchContext: Context = appContext,
        animate: Boolean = true
    ): Boolean = tryLaunchComponent(item.componentName, item.userHandle, launchContext, animate)

    fun tryLaunchComponent(
        componentName: ComponentName,
        userHandle: UserHandle,
        launchContext: Context = appContext,
        animate: Boolean = true
    ): Boolean {
        val options = createLaunchOptions(launchContext, animate)

        if (userHandle == Process.myUserHandle()) {
            val intent = LauncherRouting.createMainLaunchIntent(componentName, animate)
            val startedDirectly = try {
                launchContext.startActivity(intent, options)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }
            if (startedDirectly) return true
        }

        return try {
            launcherApps.startMainActivity(componentName, userHandle, null, options)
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
        animate: Boolean = true
    ): Boolean {
        for (profile in orderedProfiles()) {
            val info = runCatching {
                launcherApps.getActivityList(packageName, profile).firstOrNull()
            }.getOrNull()
            if (info != null &&
                tryLaunchComponent(info.componentName, profile, launchContext, animate)
            ) {
                return true
            }
        }

        val fallbackIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            ?: return false
        fallbackIntent.addFlags(LauncherRouting.mainLaunchFlags(animate))
        val options = createLaunchOptions(launchContext, animate)
        return try {
            launchContext.startActivity(fallbackIntent, options)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun createLaunchOptions(launchContext: Context, animate: Boolean): Bundle? {
        if (animate) return null
        return runCatching {
            ActivityOptions.makeCustomAnimation(launchContext, 0, 0).toBundle()
        }.getOrNull()
    }
}
