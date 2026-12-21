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
        val profiles = runCatching { userManager.userProfiles }.getOrNull()
        if (profiles.isNullOrEmpty() || (profiles.size == 1 && profiles[0] == myUser)) {
            return listOf(myUser)
        }
        val ordered = ArrayList<UserHandle>(profiles.size + 1)
        ordered.add(myUser)
        for (profile in profiles) {
            if (profile != myUser && !ordered.contains(profile)) {
                ordered.add(profile)
            }
        }
        return ordered
    }

    fun nonPrimaryUserSerialOrNull(userHandle: UserHandle): Long? {
        if (userHandle == Process.myUserHandle()) return null
        return runCatching { userManager.getSerialNumberForUser(userHandle) }
            .getOrDefault(-1L)
            .takeIf { it >= 0L }
    }

    fun resolveExistingUserHandle(userSerialNumber: Long): UserHandle? {
        return runCatching { userManager.getUserForSerialNumber(userSerialNumber) }.getOrNull()
    }

    fun isPackageLaunchableInProfile(packageName: String, profile: UserHandle): Boolean {
        return runCatching {
            launcherApps.getActivityList(packageName, profile).isNotEmpty()
        }.getOrDefault(false)
    }

    fun findLaunchableProfileForPackage(packageName: String): UserHandle? {
        return orderedProfiles().firstOrNull { isPackageLaunchableInProfile(packageName, it) }
    }

    fun isPackageLaunchable(packageName: String): Boolean {
        return findLaunchableProfileForPackage(packageName) != null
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

    fun tryLaunchSavedTarget(
        target: SavedLaunchTarget,
        launchContext: Context = appContext,
        onTargetResolved: ((packageName: String, className: String?, userSerialNumber: Long?) -> Unit)? = null
    ): Boolean {
        val serial = target.userSerialNumber
        if (serial != null) {
            val targetUser = resolveExistingUserHandle(serial) ?: return false
            if (!target.className.isNullOrBlank() &&
                tryLaunchComponent(
                    ComponentName(target.packageName, target.className),
                    targetUser,
                    launchContext
                )
            ) {
                return true
            }
            val info = runCatching {
                launcherApps.getActivityList(target.packageName, targetUser).firstOrNull()
            }.getOrNull() ?: return false
            if (tryLaunchComponent(info.componentName, targetUser, launchContext)) {
                onTargetResolved?.invoke(
                    info.componentName.packageName,
                    info.componentName.className,
                    nonPrimaryUserSerialOrNull(targetUser)
                )
                return true
            }
            return false
        }

        return tryLaunchPackage(
            packageName = target.packageName,
            launchContext = launchContext,
            onTargetResolved = onTargetResolved
        )
    }

    fun tryLaunchPackage(
        packageName: String,
        launchContext: Context = appContext,
        onTargetResolved: ((packageName: String, className: String?, userSerialNumber: Long?) -> Unit)? = null
    ): Boolean {
        for (profile in orderedProfiles()) {
            val info = runCatching {
                launcherApps.getActivityList(packageName, profile).firstOrNull()
            }.getOrNull()
            if (info != null &&
                tryLaunchComponent(info.componentName, profile, launchContext)
            ) {
                onTargetResolved?.invoke(
                    info.componentName.packageName,
                    info.componentName.className,
                    nonPrimaryUserSerialOrNull(profile)
                )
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
            fallbackIntent.component?.let {
                onTargetResolved?.invoke(it.packageName, it.className, null)
            }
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
