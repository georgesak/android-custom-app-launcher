package com.georgesak.customapplauncher

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Simple key-value storage abstraction to allow unit testing without Android framework mocks.
 */
internal interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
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
}

/**
 * Single source of truth for persisting the user's selected home-replacement app package,
 * migrating any legacy entry previously stored in MainActivity's activity-scoped preferences.
 */
class LauncherPreferences internal constructor(
    private val primaryStore: KeyValueStore,
    private val legacyStore: KeyValueStore? = null
) {
    constructor(context: Context) : this(
        primaryStore = SharedPreferencesKeyValueStore(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ),
        legacyStore = SharedPreferencesKeyValueStore(
            context.getSharedPreferences(LEGACY_ACTIVITY_PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    fun getLastLaunchedApp(): String? {
        val current = primaryStore.getString(KEY_LAST_LAUNCHED_APP)
        if (!current.isNullOrBlank()) {
            return current
        }

        val legacy = legacyStore?.getString(KEY_LAST_LAUNCHED_APP)
        if (!legacy.isNullOrBlank()) {
            primaryStore.putString(KEY_LAST_LAUNCHED_APP, legacy)
            legacyStore.remove(KEY_LAST_LAUNCHED_APP)
            return legacy
        }

        return null
    }

    fun getLastLaunchedClass(): String? {
        val cls = primaryStore.getString(KEY_LAST_LAUNCHED_CLASS)
        return if (!cls.isNullOrBlank()) cls else null
    }

    fun setLastLaunchedApp(packageName: String, className: String? = null) {
        primaryStore.putString(KEY_LAST_LAUNCHED_APP, packageName)
        if (!className.isNullOrBlank()) {
            primaryStore.putString(KEY_LAST_LAUNCHED_CLASS, className)
        } else {
            primaryStore.remove(KEY_LAST_LAUNCHED_CLASS)
        }
        legacyStore?.remove(KEY_LAST_LAUNCHED_APP)
    }

    fun clearLastLaunchedApp() {
        primaryStore.remove(KEY_LAST_LAUNCHED_APP)
        primaryStore.remove(KEY_LAST_LAUNCHED_CLASS)
        legacyStore?.remove(KEY_LAST_LAUNCHED_APP)
    }

    companion object {
        const val PREFS_NAME = "app_launcher_prefs"
        const val LEGACY_ACTIVITY_PREFS_NAME = "MainActivity"
        const val KEY_LAST_LAUNCHED_APP = "last_launched_app"
        const val KEY_LAST_LAUNCHED_CLASS = "last_launched_class"
    }
}
