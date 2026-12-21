package com.georgesak.customapplauncher

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Persisted destination metadata for routing Home presses to either a personal
 * direct-launch component or a specific profile's launchable activity.
 */
data class SavedLaunchTarget(
    val packageName: String,
    val className: String?,
    val userSerialNumber: Long?
)

internal interface KeyValueEditor {
    fun putString(key: String, value: String)
    fun remove(key: String)
}

/**
 * Simple key-value storage abstraction to allow unit testing without Android framework mocks.
 */
internal interface KeyValueStore : KeyValueEditor {
    fun getString(key: String): String?

    fun edit(block: KeyValueEditor.() -> Unit) {
        this.block()
    }
}

internal class SharedPreferencesKeyValueStore(
    private val prefs: SharedPreferences
) : KeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit { putString(key, value) }
    }

    override fun remove(key: String) {
        prefs.edit { remove(key) }
    }

    override fun edit(block: KeyValueEditor.() -> Unit) {
        prefs.edit {
            val editor = object : KeyValueEditor {
                override fun putString(key: String, value: String) {
                    this@edit.putString(key, value)
                }

                override fun remove(key: String) {
                    this@edit.remove(key)
                }
            }
            editor.block()
        }
    }
}

/**
 * Single source of truth for persisting the user's selected home-replacement app package,
 * migrating any legacy entry previously stored in MainActivity's activity-scoped preferences.
 */
class LauncherPreferences internal constructor(
    private val primaryStore: KeyValueStore,
    legacyStoreProvider: () -> KeyValueStore?
) {
    private val legacyStore: KeyValueStore? by lazy { legacyStoreProvider() }

    internal constructor(
        primaryStore: KeyValueStore,
        legacyStore: KeyValueStore? = null
    ) : this(primaryStore, { legacyStore })

    constructor(context: Context) : this(
        primaryStore = SharedPreferencesKeyValueStore(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ),
        legacyStoreProvider = {
            SharedPreferencesKeyValueStore(
                context.applicationContext.getSharedPreferences(
                    LEGACY_ACTIVITY_PREFS_NAME,
                    Context.MODE_PRIVATE
                )
            )
        }
    )

    fun getLastLaunchedApp(): String? {
        val current = primaryStore.getString(KEY_LAST_LAUNCHED_APP)
        if (!current.isNullOrBlank()) {
            return current
        }

        val legacy = legacyStore?.getString(KEY_LAST_LAUNCHED_APP)
        if (!legacy.isNullOrBlank()) {
            primaryStore.putString(KEY_LAST_LAUNCHED_APP, legacy)
            legacyStore?.remove(KEY_LAST_LAUNCHED_APP)
            return legacy
        }

        return null
    }

    fun getLastLaunchedClass(): String? {
        val cls = primaryStore.getString(KEY_LAST_LAUNCHED_CLASS)
        return if (!cls.isNullOrBlank()) cls else null
    }

    fun getLastLaunchedUserSerial(): Long? {
        return primaryStore.getString(KEY_LAST_LAUNCHED_USER_SERIAL)?.trim()?.toLongOrNull()
    }

    fun getSavedTarget(): SavedLaunchTarget? {
        val pkg = getLastLaunchedApp() ?: return null
        return SavedLaunchTarget(
            packageName = pkg,
            className = getLastLaunchedClass(),
            userSerialNumber = getLastLaunchedUserSerial()
        )
    }

    fun setLastLaunchedApp(
        packageName: String,
        className: String? = null,
        userSerialNumber: Long? = null
    ) {
        primaryStore.edit {
            putString(KEY_LAST_LAUNCHED_APP, packageName)
            if (!className.isNullOrBlank()) {
                putString(KEY_LAST_LAUNCHED_CLASS, className)
            } else {
                remove(KEY_LAST_LAUNCHED_CLASS)
            }
            if (userSerialNumber != null) {
                putString(KEY_LAST_LAUNCHED_USER_SERIAL, userSerialNumber.toString())
            } else {
                remove(KEY_LAST_LAUNCHED_USER_SERIAL)
            }
        }
        legacyStore?.remove(KEY_LAST_LAUNCHED_APP)
    }

    fun clearLastLaunchedApp() {
        primaryStore.edit {
            remove(KEY_LAST_LAUNCHED_APP)
            remove(KEY_LAST_LAUNCHED_CLASS)
            remove(KEY_LAST_LAUNCHED_USER_SERIAL)
        }
        legacyStore?.remove(KEY_LAST_LAUNCHED_APP)
    }

    companion object {
        const val PREFS_NAME = "app_launcher_prefs"
        const val LEGACY_ACTIVITY_PREFS_NAME = "MainActivity"
        const val KEY_LAST_LAUNCHED_APP = "last_launched_app"
        const val KEY_LAST_LAUNCHED_CLASS = "last_launched_class"
        const val KEY_LAST_LAUNCHED_USER_SERIAL = "last_launched_user_serial"
    }
}
