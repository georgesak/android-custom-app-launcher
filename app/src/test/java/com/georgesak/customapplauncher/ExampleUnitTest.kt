package com.georgesak.customapplauncher

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeKeyValueStore(
    initialValues: Map<String, String> = emptyMap()
) : KeyValueStore {
    private val data = initialValues.toMutableMap()

    override fun getString(key: String): String? = data[key]

    override fun putString(key: String, value: String) {
        data[key] = value
    }

    override fun remove(key: String) {
        data.remove(key)
    }
}

class ExampleUnitTest {
    @Test
    fun launcherPreferences_emptyStores_returnNull() {
        val primary = FakeKeyValueStore()
        val legacy = FakeKeyValueStore()
        val prefs = LauncherPreferences(primary, legacy)

        assertNull(prefs.getLastLaunchedApp())
    }

    @Test
    fun launcherPreferences_setLastLaunchedApp_writesPrimaryAndClearsLegacy() {
        val primary = FakeKeyValueStore()
        val legacy = FakeKeyValueStore(
            mapOf(LauncherPreferences.KEY_LAST_LAUNCHED_APP to "com.legacy.app")
        )
        val prefs = LauncherPreferences(primary, legacy)

        prefs.setLastLaunchedApp("com.target.app")

        assertEquals("com.target.app", prefs.getLastLaunchedApp())
        assertEquals("com.target.app", primary.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP))
        assertNull(legacy.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP))
    }

    @Test
    fun launcherPreferences_getLastLaunchedApp_migratesLegacyEntry() {
        val primary = FakeKeyValueStore()
        val legacy = FakeKeyValueStore(
            mapOf(LauncherPreferences.KEY_LAST_LAUNCHED_APP to "com.migrated.app")
        )
        val prefs = LauncherPreferences(primary, legacy)

        val loaded = prefs.getLastLaunchedApp()

        assertEquals("com.migrated.app", loaded)
        assertEquals("com.migrated.app", primary.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP))
        assertNull(legacy.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP))
    }

    @Test
    fun launcherPreferences_primaryTakesPrecedenceOverLegacy() {
        val primary = FakeKeyValueStore(
            mapOf(LauncherPreferences.KEY_LAST_LAUNCHED_APP to "com.primary.app")
        )
        val legacy = FakeKeyValueStore(
            mapOf(LauncherPreferences.KEY_LAST_LAUNCHED_APP to "com.legacy.app")
        )
        val prefs = LauncherPreferences(primary, legacy)

        assertEquals("com.primary.app", prefs.getLastLaunchedApp())
        assertEquals("com.legacy.app", legacy.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP))
    }

    @Test
    fun launcherPreferences_clearLastLaunchedApp_clearsBothStores() {
        val primary = FakeKeyValueStore(
            mapOf(LauncherPreferences.KEY_LAST_LAUNCHED_APP to "com.primary.app")
        )
        val legacy = FakeKeyValueStore(
            mapOf(LauncherPreferences.KEY_LAST_LAUNCHED_APP to "com.legacy.app")
        )
        val prefs = LauncherPreferences(primary, legacy)

        prefs.clearLastLaunchedApp()

        assertNull(prefs.getLastLaunchedApp())
        assertNull(primary.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP))
        assertNull(legacy.getString(LauncherPreferences.KEY_LAST_LAUNCHED_APP))
    }

    @Test
    fun launcherPreferences_blankValues_areTreatedAsNull() {
        val primary = FakeKeyValueStore(
            mapOf(LauncherPreferences.KEY_LAST_LAUNCHED_APP to "   ")
        )
        val legacy = FakeKeyValueStore(
            mapOf(LauncherPreferences.KEY_LAST_LAUNCHED_APP to "")
        )
        val prefs = LauncherPreferences(primary, legacy)

        assertNull(prefs.getLastLaunchedApp())
    }

    @Test
    fun launcherPreferences_className_persistsAndClearsProperly() {
        val primary = FakeKeyValueStore()
        val legacy = FakeKeyValueStore()
        val prefs = LauncherPreferences(primary, legacy)

        assertNull(prefs.getLastLaunchedClass())

        prefs.setLastLaunchedApp("com.target.app", "com.target.app.MainActivity")
        assertEquals("com.target.app", prefs.getLastLaunchedApp())
        assertEquals("com.target.app.MainActivity", prefs.getLastLaunchedClass())

        prefs.setLastLaunchedApp("com.other.app")
        assertEquals("com.other.app", prefs.getLastLaunchedApp())
        assertNull(prefs.getLastLaunchedClass())

        prefs.setLastLaunchedApp("com.target.app", "com.target.app.MainActivity")
        prefs.setLastLaunchedApp("com.third.app", "   ")
        assertEquals("com.third.app", prefs.getLastLaunchedApp())
        assertNull(prefs.getLastLaunchedClass())

        prefs.setLastLaunchedApp("com.target.app", "com.target.app.MainActivity")
        prefs.clearLastLaunchedApp()
        assertNull(prefs.getLastLaunchedApp())
        assertNull(prefs.getLastLaunchedClass())
    }

    @Test
    fun launcherRouting_shouldShowAppPicker_matchesExpectedTriggers() {
        assertTrue(LauncherRouting.shouldShowAppPicker(hasShowPickerExtra = true, action = Intent.ACTION_MAIN))
        assertTrue(
            LauncherRouting.shouldShowAppPicker(
                hasShowPickerExtra = false,
                action = Intent.ACTION_APPLICATION_PREFERENCES
            )
        )
        assertTrue(
            LauncherRouting.shouldShowAppPicker(
                hasShowPickerExtra = false,
                action = LauncherRouting.ACTION_SHOW_APP_PICKER
            )
        )
        assertFalse(LauncherRouting.shouldShowAppPicker(hasShowPickerExtra = false, action = Intent.ACTION_MAIN))
        assertFalse(LauncherRouting.shouldShowAppPicker(hasShowPickerExtra = false, action = null))
        assertFalse(LauncherRouting.shouldShowAppPicker(null))
    }

    @Test
    fun launcherRouting_shouldAutoLaunchDefaultApp_checksPickerFlagAndPackage() {
        assertTrue(LauncherRouting.shouldAutoLaunchDefaultApp(showAppPicker = false, lastLaunchedPackage = "com.app"))
        assertFalse(LauncherRouting.shouldAutoLaunchDefaultApp(showAppPicker = true, lastLaunchedPackage = "com.app"))
        assertFalse(LauncherRouting.shouldAutoLaunchDefaultApp(showAppPicker = false, lastLaunchedPackage = null))
        assertFalse(LauncherRouting.shouldAutoLaunchDefaultApp(showAppPicker = false, lastLaunchedPackage = "  "))
    }

    @Test
    fun launcherRouting_isHomeIntent_checksCategoryHome() {
        assertTrue(LauncherRouting.isHomeIntent(setOf(Intent.CATEGORY_HOME)))
        assertTrue(LauncherRouting.isHomeIntent(setOf(Intent.CATEGORY_DEFAULT, Intent.CATEGORY_HOME)))
        assertFalse(LauncherRouting.isHomeIntent(setOf(Intent.CATEGORY_LAUNCHER)))
        assertFalse(LauncherRouting.isHomeIntent(emptySet()))
        assertFalse(LauncherRouting.isHomeIntent(categories = null))
    }

    @Test
    fun launcherRouting_shouldConsumeBackOnPicker_requiresDefaultHomeFromHomeWithoutSelection() {
        assertTrue(
            LauncherRouting.shouldConsumeBackOnPicker(
                isDefaultHomeApp = true,
                fromHomeIntent = true,
                selectedPackageName = null
            )
        )
        assertTrue(
            LauncherRouting.shouldConsumeBackOnPicker(
                isDefaultHomeApp = true,
                fromHomeIntent = true,
                selectedPackageName = "   "
            )
        )
        assertFalse(
            LauncherRouting.shouldConsumeBackOnPicker(
                isDefaultHomeApp = false,
                fromHomeIntent = true,
                selectedPackageName = null
            )
        )
        assertFalse(
            LauncherRouting.shouldConsumeBackOnPicker(
                isDefaultHomeApp = true,
                fromHomeIntent = false,
                selectedPackageName = null
            )
        )
        assertFalse(
            LauncherRouting.shouldConsumeBackOnPicker(
                isDefaultHomeApp = true,
                fromHomeIntent = true,
                selectedPackageName = "com.app"
            )
        )
    }

    @Test
    fun launcherRouting_directLaunchFlags_usesPureNewTaskOnly() {
        val flags = LauncherRouting.directLaunchFlags()
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, flags)
        assertEquals(0, flags and Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        assertEquals(0, flags and Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }

    @Test
    fun appListFilter_pinsSelectedAppFirst_andSortsCaseInsensitively() {
        val entries = listOf(
            "com.zoom" to "Zoom",
            "com.calc" to "calculator",
            "com.alpha" to "Alpha"
        )

        val result = AppListFilter.filterAndSort(
            apps = entries,
            selectedPackageName = "com.zoom",
            query = "",
            packageNameSelector = { it.first },
            labelSelector = { it.second }
        )

        assertEquals(
            listOf(
                "com.zoom" to "Zoom",
                "com.alpha" to "Alpha",
                "com.calc" to "calculator"
            ),
            result
        )
    }

    @Test
    fun appListFilter_breaksLabelTiesByPackageName() {
        val entries = listOf(
            "com.z.browser" to "Browser",
            "com.a.browser" to "Browser"
        )

        val result = AppListFilter.filterAndSort(
            apps = entries,
            selectedPackageName = null,
            query = "",
            packageNameSelector = { it.first },
            labelSelector = { it.second }
        )

        assertEquals(listOf("com.a.browser", "com.z.browser"), result.map { it.first })
    }

    @Test
    fun appListFilter_trimsWhitespaceAndFiltersCaseInsensitively() {
        val entries = listOf(
            "com.movie" to "Movie Poster",
            "com.music" to "Music Player",
            "com.settings" to "Settings"
        )

        val result = AppListFilter.filterAndSort(
            apps = entries,
            selectedPackageName = null,
            query = "  poster  ",
            packageNameSelector = { it.first },
            labelSelector = { it.second }
        )

        assertEquals(listOf("com.movie" to "Movie Poster"), result)

        val emptyResult = AppListFilter.filterAndSort(
            apps = entries,
            selectedPackageName = "com.movie",
            query = "nonexistent",
            packageNameSelector = { it.first },
            labelSelector = { it.second }
        )
        assertTrue(emptyResult.isEmpty())
    }

    @Test
    fun launcherPreferences_doesNotInitializeLegacyStore_whenPrimaryHasValue() {
        val primary = FakeKeyValueStore(
            mapOf(
                LauncherPreferences.KEY_LAST_LAUNCHED_APP to "com.primary.app",
                LauncherPreferences.KEY_LAST_LAUNCHED_CLASS to "com.primary.app.MainActivity"
            )
        )
        var providerInvocations = 0
        val prefs = LauncherPreferences(
            primaryStore = primary,
            legacyStoreProvider = {
                providerInvocations++
                FakeKeyValueStore()
            }
        )

        assertEquals("com.primary.app", prefs.getLastLaunchedApp())
        assertEquals(
            SavedLaunchTarget(
                packageName = "com.primary.app",
                className = "com.primary.app.MainActivity",
                userSerialNumber = null
            ),
            prefs.getSavedTarget()
        )
        assertEquals(0, providerInvocations)
    }

    @Test
    fun launcherPreferences_userSerialAndSavedTarget_persistAndClearAtomically() {
        val primary = FakeKeyValueStore()
        val legacy = FakeKeyValueStore()
        val prefs = LauncherPreferences(primary, legacy)

        assertNull(prefs.getSavedTarget())

        prefs.setLastLaunchedApp("com.work.app", "com.work.app.Main", 10L)
        assertEquals(
            SavedLaunchTarget(
                packageName = "com.work.app",
                className = "com.work.app.Main",
                userSerialNumber = 10L
            ),
            prefs.getSavedTarget()
        )
        assertEquals(10L, prefs.getLastLaunchedUserSerial())

        prefs.setLastLaunchedApp("com.personal.app", "com.personal.app.Main", null)
        assertEquals(
            SavedLaunchTarget(
                packageName = "com.personal.app",
                className = "com.personal.app.Main",
                userSerialNumber = null
            ),
            prefs.getSavedTarget()
        )
        assertNull(prefs.getLastLaunchedUserSerial())

        prefs.clearLastLaunchedApp()
        assertNull(prefs.getSavedTarget())
        assertNull(prefs.getLastLaunchedUserSerial())
    }

    @Test
    fun appListFilter_isSelectedPredicate_pinsOnlyMatchingProfileWhenPackageDuplicated() {
        data class ProfileEntry(val pkg: String, val label: String, val profile: String)

        val entries = listOf(
            ProfileEntry("com.alpha", "Alpha", "personal"),
            ProfileEntry("com.android.chrome", "Chrome", "personal"),
            ProfileEntry("com.android.chrome", "Chrome", "work"),
            ProfileEntry("com.zoom", "Zoom", "personal")
        )

        val result = AppListFilter.filterAndSort(
            apps = entries,
            selectedPackageName = "com.android.chrome",
            query = "",
            packageNameSelector = { it.pkg },
            labelSelector = { it.label },
            isSelectedPredicate = { it.pkg == "com.android.chrome" && it.profile == "work" }
        )

        assertEquals(
            listOf(
                ProfileEntry("com.android.chrome", "Chrome", "work"),
                ProfileEntry("com.alpha", "Alpha", "personal"),
                ProfileEntry("com.android.chrome", "Chrome", "personal"),
                ProfileEntry("com.zoom", "Zoom", "personal")
            ),
            result
        )
    }
}
