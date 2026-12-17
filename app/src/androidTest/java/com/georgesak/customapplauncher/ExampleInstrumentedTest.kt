package com.georgesak.customapplauncher

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    private lateinit var appContext: Context

    @Before
    fun setUp() {
        appContext = InstrumentationRegistry.getInstrumentation().targetContext
        clearAllLauncherPrefs()
    }

    @After
    fun tearDown() {
        clearAllLauncherPrefs()
    }

    @Test
    fun useAppContext() {
        assertEquals("com.georgesak.customapplauncher", appContext.packageName)
    }

    @Test
    fun launcherPreferences_setGetAndClear_persistAcrossInstances() {
        val writer = LauncherPreferences(appContext)
        assertNull(writer.getLastLaunchedApp())

        writer.setLastLaunchedApp("com.android.settings")

        val reader = LauncherPreferences(appContext)
        assertEquals("com.android.settings", reader.getLastLaunchedApp())

        reader.clearLastLaunchedApp()
        assertNull(LauncherPreferences(appContext).getLastLaunchedApp())
    }

    @Test
    fun launcherPreferences_migratesLegacyActivityPreferences() {
        val legacyPrefs = appContext.getSharedPreferences(
            LauncherPreferences.LEGACY_ACTIVITY_PREFS_NAME,
            Context.MODE_PRIVATE
        )
        legacyPrefs.edit()
            .putString(LauncherPreferences.KEY_LAST_LAUNCHED_APP, "com.legacy.launcher")
            .commit()

        val prefs = LauncherPreferences(appContext)
        assertEquals("com.legacy.launcher", prefs.getLastLaunchedApp())

        val primaryPrefs = appContext.getSharedPreferences(
            LauncherPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        assertEquals(
            "com.legacy.launcher",
            primaryPrefs.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP, null)
        )
        assertNull(legacyPrefs.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP, null))
    }

    private fun clearAllLauncherPrefs() {
        appContext.getSharedPreferences(LauncherPreferences.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        appContext.getSharedPreferences(
            LauncherPreferences.LEGACY_ACTIVITY_PREFS_NAME,
            Context.MODE_PRIVATE
        )
            .edit()
            .clear()
            .commit()
    }
}
